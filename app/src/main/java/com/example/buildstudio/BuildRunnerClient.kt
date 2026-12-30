package com.example.buildstudio

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.URI
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class BuildRunnerHealth(
    val ok: Boolean,
    val jdk: String,
    val sdk: String,
    val authConfigured: Boolean,
    val busy: Boolean,
    val activeJobId: String?
)

data class BuildRunnerJob(
    val id: String,
    val source: String,
    val repo: String,
    val branch: String,
    val variant: String,
    val status: String,
    val phase: String,
    val createdAt: String,
    val startedAt: String?,
    val finishedAt: String?,
    val error: String?,
    val apkName: String?,
    val apkSize: Long,
    val apkSha256: String?,
    val logLength: Int
) {
    val isActive: Boolean get() = status == "queued" || status == "running"
    val isSucceeded: Boolean get() = status == "succeeded"
}

data class BuildRunnerLogChunk(
    val status: String,
    val phase: String,
    val nextOffset: Int,
    val chunk: String
)

class BuildRunnerClient(private val context: Context) {
    private val json = Json { ignoreUnknownKeys = true }
    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(180, TimeUnit.SECONDS)
        .build()

    val apksDir: File
        get() = File(context.filesDir, "built_apks").also { it.mkdirs() }

    private fun validateBaseUrl(rawUrl: String): String {
        val cleaned = rawUrl.trim().trimEnd('/')
        if (cleaned.isEmpty()) {
            throw IllegalStateException("Set your MolysAI Build Server URL in the Server tab first.")
        }
        val uri = runCatching { URI(cleaned) }.getOrNull()
            ?: throw IllegalStateException("Enter a valid build server URL.")
        val scheme = uri.scheme?.lowercase().orEmpty()
        val host = uri.host?.lowercase().orEmpty()
        if (host.isEmpty()) throw IllegalStateException("Build server URL is missing a hostname.")
        if (scheme == "http" && !isPrivateOrLocalHost(host)) {
            throw IllegalStateException("Use https:// for remote build servers (http:// is allowed only on local LAN).")
        }
        if (scheme != "https" && scheme != "http") {
            throw IllegalStateException("Build server URL must start with https:// or http://.")
        }
        return cleaned
    }

    private fun isPrivateOrLocalHost(host: String): Boolean =
        host == "localhost" ||
            host == "127.0.0.1" ||
            host == "10.0.2.2" ||
            host.startsWith("10.") ||
            host.startsWith("192.168.") ||
            Regex("^172\\.(1[6-9]|2\\d|3[0-1])\\.").containsMatchIn(host) ||
            host.endsWith(".local")

    private fun authorizedBuilder(url: String, token: String): Request.Builder {
        val b = Request.Builder().url(url)
        val cleanToken = token.trim()
        if (cleanToken.isNotEmpty()) {
            b.header("Authorization", "Bearer $cleanToken")
        }
        return b
    }

    private fun parseError(code: Int, body: String): String {
        val serverMsg = runCatching {
            json.parseToJsonElement(body).jsonObject["error"]?.jsonPrimitive?.contentOrNull
        }.getOrNull()
        return serverMsg?.takeIf { it.isNotBlank() } ?: "Build server returned HTTP $code."
    }

    private fun parseJob(obj: kotlinx.serialization.json.JsonObject): BuildRunnerJob = BuildRunnerJob(
        id = obj["id"]?.jsonPrimitive?.contentOrNull.orEmpty(),
        source = obj["source"]?.jsonPrimitive?.contentOrNull.orEmpty(),
        repo = obj["repo"]?.jsonPrimitive?.contentOrNull.orEmpty(),
        branch = obj["branch"]?.jsonPrimitive?.contentOrNull.orEmpty(),
        variant = obj["variant"]?.jsonPrimitive?.contentOrNull ?: "debug",
        status = obj["status"]?.jsonPrimitive?.contentOrNull.orEmpty(),
        phase = obj["phase"]?.jsonPrimitive?.contentOrNull.orEmpty(),
        createdAt = obj["createdAt"]?.jsonPrimitive?.contentOrNull.orEmpty(),
        startedAt = obj["startedAt"]?.jsonPrimitive?.contentOrNull,
        finishedAt = obj["finishedAt"]?.jsonPrimitive?.contentOrNull,
        error = obj["error"]?.jsonPrimitive?.contentOrNull,
        apkName = obj["apkName"]?.jsonPrimitive?.contentOrNull,
        apkSize = obj["apkSize"]?.jsonPrimitive?.longOrNull ?: 0L,
        apkSha256 = obj["apkSha256"]?.jsonPrimitive?.contentOrNull,
        logLength = obj["logLength"]?.jsonPrimitive?.intOrNull ?: 0
    )

    suspend fun checkHealth(baseUrl: String): BuildRunnerHealth = withContext(Dispatchers.IO) {
        val base = validateBaseUrl(baseUrl)
        val req = Request.Builder().url("$base/health").get().build()
        http.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw IllegalStateException(parseError(resp.code, raw))
            val obj = json.parseToJsonElement(raw).jsonObject
            BuildRunnerHealth(
                ok = obj["ok"]?.jsonPrimitive?.booleanOrNull == true,
                jdk = obj["jdk"]?.jsonPrimitive?.contentOrNull ?: "?",
                sdk = obj["sdk"]?.jsonPrimitive?.contentOrNull ?: "?",
                authConfigured = obj["authConfigured"]?.jsonPrimitive?.booleanOrNull == true,
                busy = obj["busy"]?.jsonPrimitive?.booleanOrNull == true,
                activeJobId = obj["activeJobId"]?.jsonPrimitive?.contentOrNull
            )
        }
    }

    suspend fun listJobs(baseUrl: String, token: String): List<BuildRunnerJob> = withContext(Dispatchers.IO) {
        val base = validateBaseUrl(baseUrl)
        val req = authorizedBuilder("$base/v1/jobs", token).get().build()
        http.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw IllegalStateException(parseError(resp.code, raw))
            val arr = json.parseToJsonElement(raw).jsonObject["jobs"]?.jsonArray.orEmpty()
            arr.map { parseJob(it.jsonObject) }
        }
    }

    suspend fun startRepoBuild(
        baseUrl: String,
        token: String,
        repoUrl: String,
        branch: String,
        variant: String
    ): BuildRunnerJob = withContext(Dispatchers.IO) {
        val base = validateBaseUrl(baseUrl)
        val payload = JSONObject()
            .put("repoUrl", repoUrl.trim())
            .put("branch", branch.trim().ifBlank { "main" })
            .put("variant", variant.lowercase())
            .toString()
        val req = authorizedBuilder("$base/v1/builds", token)
            .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()
        http.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw IllegalStateException(parseError(resp.code, raw))
            val jobObj = json.parseToJsonElement(raw).jsonObject["job"]?.jsonObject
                ?: throw IllegalStateException("Malformed build response.")
            parseJob(jobObj)
        }
    }

    suspend fun startWorkspaceUploadBuild(
        baseUrl: String,
        token: String,
        workspaceName: String,
        branch: String,
        variant: String,
        zipFile: File
    ): BuildRunnerJob = withContext(Dispatchers.IO) {
        val base = validateBaseUrl(baseUrl)
        val qName = URLEncoder.encode(workspaceName, "UTF-8")
        val qBranch = URLEncoder.encode(branch.ifBlank { "local" }, "UTF-8")
        val qVariant = URLEncoder.encode(variant.lowercase(), "UTF-8")
        val req = authorizedBuilder(
            "$base/v1/builds/upload?name=$qName&branch=$qBranch&variant=$qVariant",
            token
        )
            .post(zipFile.asRequestBody("application/zip".toMediaType()))
            .build()
        http.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw IllegalStateException(parseError(resp.code, raw))
            val jobObj = json.parseToJsonElement(raw).jsonObject["job"]?.jsonObject
                ?: throw IllegalStateException("Malformed build response.")
            parseJob(jobObj)
        }
    }

    suspend fun getJob(baseUrl: String, token: String, jobId: String): BuildRunnerJob = withContext(Dispatchers.IO) {
        val base = validateBaseUrl(baseUrl)
        val req = authorizedBuilder("$base/v1/jobs/$jobId", token).get().build()
        http.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw IllegalStateException(parseError(resp.code, raw))
            val jobObj = json.parseToJsonElement(raw).jsonObject["job"]?.jsonObject
                ?: throw IllegalStateException("Malformed job response.")
            parseJob(jobObj)
        }
    }

    suspend fun getLogs(baseUrl: String, token: String, jobId: String, offset: Int): BuildRunnerLogChunk =
        withContext(Dispatchers.IO) {
            val base = validateBaseUrl(baseUrl)
            val req = authorizedBuilder("$base/v1/jobs/$jobId/logs?offset=$offset", token).get().build()
            http.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw IllegalStateException(parseError(resp.code, raw))
                val obj = json.parseToJsonElement(raw).jsonObject
                BuildRunnerLogChunk(
                    status = obj["status"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    phase = obj["phase"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    nextOffset = obj["nextOffset"]?.jsonPrimitive?.intOrNull ?: offset,
                    chunk = obj["chunk"]?.jsonPrimitive?.contentOrNull.orEmpty()
                )
            }
        }

    suspend fun cancelJob(baseUrl: String, token: String, jobId: String): BuildRunnerJob = withContext(Dispatchers.IO) {
        val base = validateBaseUrl(baseUrl)
        val req = authorizedBuilder("$base/v1/jobs/$jobId/cancel", token)
            .post("".toRequestBody(null))
            .build()
        http.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw IllegalStateException(parseError(resp.code, raw))
            val jobObj = json.parseToJsonElement(raw).jsonObject["job"]?.jsonObject
                ?: throw IllegalStateException("Malformed cancel response.")
            parseJob(jobObj)
        }
    }

    suspend fun downloadApk(baseUrl: String, token: String, job: BuildRunnerJob): File = withContext(Dispatchers.IO) {
        val base = validateBaseUrl(baseUrl)
        val safeName = (job.apkName ?: "${job.repo}-${job.variant}.apk")
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
        val destFile = File(apksDir, "${job.id.take(8)}_$safeName")
        val req = authorizedBuilder("$base/v1/jobs/${job.id}/apk", token).get().build()
        http.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                val raw = resp.body?.string().orEmpty()
                throw IllegalStateException(parseError(resp.code, raw))
            }
            val body = resp.body ?: throw IllegalStateException("APK response was empty.")
            body.byteStream().use { input ->
                FileOutputStream(destFile).use { out ->
                    input.copyTo(out)
                }
            }
        }
        destFile
    }
}
