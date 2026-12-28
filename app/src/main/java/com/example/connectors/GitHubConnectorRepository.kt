package com.example.connectors

import com.example.BuildConfig
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.coroutines.suspendCoroutine

data class GitHubConnectionStatus(
    val connected: Boolean,
    val login: String? = null
)

data class GitHubRepository(
    val owner: String,
    val name: String,
    val fullName: String,
    val defaultBranch: String,
    val private: Boolean
)

data class GitHubFile(
    val path: String,
    val sha: String?,
    val text: String
)

data class GitHubEntry(
    val name: String,
    val path: String,
    val type: String,
    val size: Long = 0L
) {
    val isDirectory: Boolean get() = type == "dir"
}

sealed interface GitHubContentResult {
    data class Directory(val entries: List<GitHubEntry>) : GitHubContentResult
    data class File(val file: GitHubFile) : GitHubContentResult
    data class Other(val type: String, val path: String) : GitHubContentResult
}

data class GitHubWorkflowRun(
    val id: Long,
    val name: String,
    val status: String,
    val conclusion: String?,
    val branch: String,
    val event: String,
    val htmlUrl: String,
    val createdAt: String,
    val failedStep: String? = null
)

data class GitHubWorkflow(
    val id: Long,
    val name: String,
    val path: String,
    val state: String
)

data class GitHubReleaseAsset(
    val name: String,
    val size: Long,
    val downloadUrl: String,
    val contentType: String
) {
    val isApk: Boolean get() = name.endsWith(".apk", ignoreCase = true)
}

data class GitHubLatestRelease(
    val tagName: String,
    val name: String,
    val htmlUrl: String,
    val publishedAt: String,
    val assets: List<GitHubReleaseAsset>
)

class GitHubConnectorRepository {
    private val baseUrl: String
        get() = BuildConfig.MOLYSAI_API_BASE_URL.trim().trimEnd('/')

    private suspend fun idToken(): String {
        val user = Firebase.auth.currentUser
            ?: throw IllegalStateException("Please sign in again before connecting GitHub.")
        return suspendCoroutine { continuation ->
            user.getIdToken(false)
                .addOnSuccessListener { result ->
                    val token = result.token
                    if (token.isNullOrBlank()) {
                        continuation.resumeWithException(IllegalStateException("Could not verify your sign-in."))
                    } else continuation.resume(token)
                }
                .addOnFailureListener { continuation.resumeWithException(it) }
        }
    }

    private class RouteNotFoundException(message: String) : IllegalStateException(message)

    private suspend fun requestWithFallback(
        primaryPath: String,
        fallbackPath: String,
        method: String = "GET",
        body: String? = null
    ): String = try {
        request(primaryPath, method, body)
    } catch (_: RouteNotFoundException) {
        request(fallbackPath, method, body)
    }

    private suspend fun request(path: String, method: String = "GET", body: String? = null): String =
        withContext(Dispatchers.IO) {
            if (baseUrl.isBlank()) {
                throw IllegalStateException("The MolysAI secure service is not configured.")
            }
            val token = idToken()
            val connection = URL("$baseUrl$path").openConnection() as HttpURLConnection
            try {
                connection.requestMethod = method
                connection.connectTimeout = 15_000
                connection.readTimeout = 20_000
                connection.setRequestProperty("Authorization", "Bearer $token")
                connection.setRequestProperty("Accept", "application/json")
                if (body != null || method == "POST" || method == "PUT") {
                    connection.doOutput = true
                    connection.setRequestProperty("Content-Type", "application/json")
                    connection.outputStream.use { it.write((body ?: "{}").toByteArray(Charsets.UTF_8)) }
                }
                val status = connection.responseCode
                val stream = if (status in 200..299) connection.inputStream else connection.errorStream
                val rawBody = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                if (status !in 200..299) {
                    val serverError = runCatching {
                        val obj = JSONObject(rawBody)
                        obj.optJSONObject("error")?.optString("message")?.takeIf(String::isNotBlank)
                            ?: obj.optString("error").takeIf(String::isNotBlank)
                    }.getOrNull()
                    if (status == 404 && serverError.equals("Not found", ignoreCase = true)) {
                        throw RouteNotFoundException(
                            "The live MolysAI Worker doesn't have the GitHub routes yet. Deploy backend/groq-worker/src/index.js to Cloudflare Workers."
                        )
                    }
                    throw IllegalStateException(
                        when {
                            !serverError.isNullOrBlank() -> serverError
                            status == 401 || status == 403 -> "Your sign-in could not be verified. Please sign in again."
                            status == 404 -> "GitHub route or repository item was not found (HTTP 404)."
                            status == 503 -> "GitHub is not fully configured on the secure service yet."
                            else -> "GitHub connection request failed (HTTP $status)."
                        }
                    )
                }
                rawBody
            } finally {
                connection.disconnect()
            }
        }

    suspend fun start(): String {
        val response = Json.parseToJsonElement(request("/connect/github/start")).jsonObject
        return response["authorization_url"]?.jsonPrimitive?.contentOrNull
            ?: throw IllegalStateException("The secure service did not return a GitHub sign-in link.")
    }

    suspend fun status(): GitHubConnectionStatus {
        val response = Json.parseToJsonElement(request("/connect/github/status")).jsonObject
        return GitHubConnectionStatus(
            connected = response["connected"]?.jsonPrimitive?.booleanOrNull == true,
            login = response["login"]?.jsonPrimitive?.contentOrNull
        )
    }

    suspend fun disconnect() {
        request("/connect/github/disconnect", "POST")
    }

    suspend fun repositories(): List<GitHubRepository> {
        val response = Json.parseToJsonElement(
            requestWithFallback("/v1/github/repos", "/github/repos")
        ).jsonObject
        val items = response["repositories"]?.jsonArray ?: response["repos"]?.jsonArray
        return items?.mapNotNull { element ->
            val repo = element.jsonObject
            val fullName = repo["full_name"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val owner = repo["owner"]?.jsonPrimitive?.contentOrNull
                ?: fullName.substringBefore('/', missingDelimiterValue = "")
            val name = repo["name"]?.jsonPrimitive?.contentOrNull
                ?: fullName.substringAfter('/', missingDelimiterValue = "")
            GitHubRepository(
                owner = owner,
                name = name,
                fullName = fullName,
                defaultBranch = repo["default_branch"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                private = repo["private"]?.jsonPrimitive?.booleanOrNull == true
            )
        }.orEmpty().filter { it.fullName.isNotBlank() }
    }

    private fun encodeSegment(value: String): String =
        java.net.URLEncoder.encode(value, "UTF-8").replace("+", "%20")

    suspend fun listContents(
        owner: String,
        repo: String,
        branch: String,
        path: String = ""
    ): GitHubContentResult {
        val cleanPath = path.trim().trim('/')
        val encodedOwner = encodeSegment(owner)
        val encodedRepo = encodeSegment(repo)
        val pathSegment = if (cleanPath.isEmpty()) {
            ""
        } else {
            "/" + cleanPath.split('/').filter { it.isNotEmpty() }.joinToString("/") { encodeSegment(it) }
        }
        val query = if (branch.isBlank()) "" else "?ref=${encodeSegment(branch.trim())}"
        val url = "/github/repos/$encodedOwner/$encodedRepo/contents$pathSegment$query"
        val response = Json.parseToJsonElement(request(url)).jsonObject
        return when (response["type"]?.jsonPrimitive?.contentOrNull) {
            "directory" -> {
                val entries = response["entries"]?.jsonArray?.mapNotNull { element ->
                    val item = element.jsonObject
                    val entryPath = item["path"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                    val entryName = item["name"]?.jsonPrimitive?.contentOrNull ?: entryPath.substringAfterLast('/')
                    GitHubEntry(
                        name = entryName,
                        path = entryPath,
                        type = item["type"]?.jsonPrimitive?.contentOrNull ?: "file",
                        size = item["size"]?.jsonPrimitive?.longOrNull ?: 0L
                    )
                }.orEmpty().sortedWith(
                    compareByDescending<GitHubEntry> { it.isDirectory }
                        .thenBy { it.name.lowercase() }
                )
                GitHubContentResult.Directory(entries)
            }
            "file" -> GitHubContentResult.File(
                GitHubFile(
                    path = response["path"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    sha = response["sha"]?.jsonPrimitive?.contentOrNull,
                    text = response["text"]?.jsonPrimitive?.contentOrNull.orEmpty()
                )
            )
            else -> GitHubContentResult.Other(
                type = response["type"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                path = response["path"]?.jsonPrimitive?.contentOrNull ?: cleanPath
            )
        }
    }

    suspend fun readFile(owner: String, repo: String, branch: String, path: String): GitHubFile {
        return when (val result = listContents(owner, repo, branch, path)) {
            is GitHubContentResult.File -> result.file
            is GitHubContentResult.Directory -> throw IllegalStateException("'$path' is a folder. Open it in the Browse tab.")
            is GitHubContentResult.Other -> throw IllegalStateException("Cannot preview this GitHub item (${result.type.ifBlank { "unknown" }}).")
        }
    }

    suspend fun writeFile(owner: String, repo: String, branch: String, path: String, message: String, content: String, sha: String? = null): String {
        val body = JSONObject()
            .put("owner", owner)
            .put("repo", repo)
            .put("branch", branch)
            .put("path", path)
            .put("message", message)
            .put("content", content)
        if (!sha.isNullOrBlank()) body.put("sha", sha)
        val response = Json.parseToJsonElement(
            requestWithFallback("/v1/github/file", "/github/repos/write", "PUT", body.toString())
        ).jsonObject
        return response["sha"]?.jsonPrimitive?.contentOrNull
            ?: throw IllegalStateException("GitHub did not return the committed file SHA.")
    }

    suspend fun createBranch(owner: String, repo: String, branch: String, base: String): String {
        val body = JSONObject().put("owner", owner).put("repo", repo).put("branch", branch).put("base", base)
        val response = Json.parseToJsonElement(
            requestWithFallback("/v1/github/branches", "/github/repos/branch", "POST", body.toString())
        ).jsonObject
        return response["sha"]?.jsonPrimitive?.contentOrNull.orEmpty()
    }

    suspend fun createPullRequest(owner: String, repo: String, head: String, base: String, title: String, body: String): String {
        val payload = JSONObject()
            .put("owner", owner)
            .put("repo", repo)
            .put("head", head)
            .put("base", base)
            .put("title", title)
            .put("body", body)
        val response = Json.parseToJsonElement(
            requestWithFallback("/v1/github/pulls", "/github/repos/pull", "POST", payload.toString())
        ).jsonObject
        return response["url"]?.jsonPrimitive?.contentOrNull
            ?: throw IllegalStateException("GitHub did not return the pull request URL.")
    }

    suspend fun workflowRuns(owner: String, repo: String, limit: Int = 5): List<GitHubWorkflowRun> {
        val safeLimit = limit.coerceIn(1, 10)
        val encodedOwner = encodeSegment(owner)
        val encodedRepo = encodeSegment(repo)
        val raw = requestWithFallback(
            primaryPath = "/v1/github/runs?owner=$encodedOwner&repo=$encodedRepo&limit=$safeLimit",
            fallbackPath = "/github/repos/$encodedOwner/$encodedRepo/actions/runs?limit=$safeLimit"
        )
        val response = Json.parseToJsonElement(raw).jsonObject
        val items = response["runs"]?.jsonArray ?: response["workflow_runs"]?.jsonArray
        return items?.mapNotNull { element ->
            val obj = element.jsonObject
            val id = obj["id"]?.jsonPrimitive?.longOrNull ?: return@mapNotNull null
            GitHubWorkflowRun(
                id = id,
                name = obj["name"]?.jsonPrimitive?.contentOrNull.orEmpty().ifBlank { "Workflow" },
                status = obj["status"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                conclusion = obj["conclusion"]?.jsonPrimitive?.contentOrNull,
                branch = obj["branch"]?.jsonPrimitive?.contentOrNull
                    ?: obj["head_branch"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                event = obj["event"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                htmlUrl = obj["html_url"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                createdAt = obj["created_at"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                failedStep = obj["failed_step"]?.jsonPrimitive?.contentOrNull
            )
        }.orEmpty()
    }

    suspend fun workflows(owner: String, repo: String): List<GitHubWorkflow> {
        val encodedOwner = encodeSegment(owner)
        val encodedRepo = encodeSegment(repo)
        val raw = request("/v1/github/workflows?owner=$encodedOwner&repo=$encodedRepo")
        val response = Json.parseToJsonElement(raw).jsonObject
        val items = response["workflows"]?.jsonArray
        return items?.mapNotNull { element ->
            val obj = element.jsonObject
            val id = obj["id"]?.jsonPrimitive?.longOrNull ?: return@mapNotNull null
            GitHubWorkflow(
                id = id,
                name = obj["name"]?.jsonPrimitive?.contentOrNull.orEmpty().ifBlank { "Workflow" },
                path = obj["path"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                state = obj["state"]?.jsonPrimitive?.contentOrNull.orEmpty()
            )
        }.orEmpty()
    }

    suspend fun dispatchWorkflow(owner: String, repo: String, workflow: String, ref: String) {
        val payload = JSONObject()
            .put("owner", owner)
            .put("repo", repo)
            .put("workflow", workflow)
            .put("ref", ref)
        request("/v1/github/dispatch", "POST", payload.toString())
    }

    suspend fun latestRelease(owner: String, repo: String): GitHubLatestRelease? {
        val encodedOwner = encodeSegment(owner)
        val encodedRepo = encodeSegment(repo)
        val raw = request("/v1/github/releases/latest?owner=$encodedOwner&repo=$encodedRepo")
        val response = Json.parseToJsonElement(raw).jsonObject
        val rel = response["release"]?.let { element ->
            if (element is kotlinx.serialization.json.JsonNull) null else element.jsonObject
        } ?: return null
        val assets = rel["assets"]?.jsonArray?.mapNotNull { element ->
            val a = element.jsonObject
            val url = a["download_url"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                ?: return@mapNotNull null
            GitHubReleaseAsset(
                name = a["name"]?.jsonPrimitive?.contentOrNull.orEmpty().ifBlank { "asset" },
                size = a["size"]?.jsonPrimitive?.longOrNull ?: 0L,
                downloadUrl = url,
                contentType = a["content_type"]?.jsonPrimitive?.contentOrNull.orEmpty()
            )
        }.orEmpty()
        return GitHubLatestRelease(
            tagName = rel["tag_name"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            name = rel["name"]?.jsonPrimitive?.contentOrNull.orEmpty().ifBlank { "Latest release" },
            htmlUrl = rel["html_url"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            publishedAt = rel["published_at"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            assets = assets
        )
    }
}
