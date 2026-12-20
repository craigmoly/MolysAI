package com.example.connectors

import com.example.BuildConfig
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.jsonArray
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
                val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                if (status !in 200..299) {
                    throw IllegalStateException(
                        when (status) {
                            401, 403 -> "Your sign-in could not be verified. Please sign in again."
                            503 -> "GitHub is not fully configured on the secure service yet."
                            else -> "GitHub connection request failed (HTTP $status)."
                        }
                    )
                }
                body
            } finally {
                connection.disconnect()
            }
        }

    suspend fun start(): String {
        val response = Json.parseToJsonElement(request("/connect/github/start")).jsonObject
        return response["authorization_url"]?.jsonPrimitive?.content
            ?: throw IllegalStateException("The secure service did not return a GitHub sign-in link.")
    }

    suspend fun status(): GitHubConnectionStatus {
        val response = Json.parseToJsonElement(request("/connect/github/status")).jsonObject
        return GitHubConnectionStatus(
            connected = response["connected"]?.jsonPrimitive?.content == "true",
            login = response["login"]?.jsonPrimitive?.content
        )
    }

    suspend fun disconnect() {
        request("/connect/github/disconnect", "POST")
    }

    suspend fun repositories(): List<GitHubRepository> {
        val response = Json.parseToJsonElement(request("/github/repos")).jsonObject
        return response["repositories"]?.jsonArray?.map { element ->
            val repo = element.jsonObject
            GitHubRepository(
                owner = repo["owner"]?.jsonPrimitive?.content.orEmpty(),
                name = repo["name"]?.jsonPrimitive?.content.orEmpty(),
                fullName = repo["full_name"]?.jsonPrimitive?.content.orEmpty(),
                defaultBranch = repo["default_branch"]?.jsonPrimitive?.content.orEmpty(),
                private = repo["private"]?.jsonPrimitive?.content == "true"
            )
        }.orEmpty().filter { it.fullName.isNotBlank() }
    }

    suspend fun readFile(owner: String, repo: String, branch: String, path: String): GitHubFile {
        val encodedPath = path.trim('/').split('/').joinToString("/") { java.net.URLEncoder.encode(it, "UTF-8").replace("+", "%20") }
        val ref = java.net.URLEncoder.encode(branch, "UTF-8").replace("+", "%20")
        val url = "/github/repos/$owner/$repo/contents/${encodedPath}?ref=$ref"
        val response = Json.parseToJsonElement(request(url)).jsonObject
        return GitHubFile(
            path = response["path"]?.jsonPrimitive?.content.orEmpty(),
            sha = response["sha"]?.jsonPrimitive?.content,
            text = response["text"]?.jsonPrimitive?.content.orEmpty()
        )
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
        val response = Json.parseToJsonElement(request("/github/repos/write", "PUT", body.toString())).jsonObject
        return response["sha"]?.jsonPrimitive?.content
            ?: throw IllegalStateException("GitHub did not return the committed file SHA.")
    }

    suspend fun createBranch(owner: String, repo: String, branch: String, base: String): String {
        val body = JSONObject().put("owner", owner).put("repo", repo).put("branch", branch).put("base", base)
        val response = Json.parseToJsonElement(request("/github/repos/branch", "POST", body.toString())).jsonObject
        return response["sha"]?.jsonPrimitive?.content.orEmpty()
    }

    suspend fun createPullRequest(owner: String, repo: String, head: String, base: String, title: String, body: String): String {
        val payload = JSONObject()
            .put("owner", owner)
            .put("repo", repo)
            .put("head", head)
            .put("base", base)
            .put("title", title)
            .put("body", body)
        val response = Json.parseToJsonElement(request("/github/repos/pull", "POST", payload.toString())).jsonObject
        return response["url"]?.jsonPrimitive?.content
            ?: throw IllegalStateException("GitHub did not return the pull request URL.")
    }
}
