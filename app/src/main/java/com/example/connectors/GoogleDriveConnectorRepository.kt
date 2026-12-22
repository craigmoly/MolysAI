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
import java.net.URLEncoder
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.coroutines.suspendCoroutine

data class GoogleDriveConnectionStatus(val connected: Boolean)

data class GoogleDriveFileItem(
    val id: String,
    val name: String,
    val mimeType: String,
    val sizeBytes: Long? = null,
    val modifiedTime: String? = null,
    val webViewLink: String? = null
) {
    val isFolder: Boolean get() = mimeType == "application/vnd.google-apps.folder"
}

data class GoogleDriveFileContent(
    val id: String,
    val name: String,
    val mimeType: String,
    val sizeBytes: Long? = null,
    val modifiedTime: String? = null,
    val webViewLink: String? = null,
    val previewable: Boolean,
    val text: String,
    val truncated: Boolean
)

class GoogleDriveConnectorRepository {
    private val baseUrl: String
        get() = BuildConfig.MOLYSAI_API_BASE_URL.trim().trimEnd('/')

    private suspend fun idToken(): String {
        val user = Firebase.auth.currentUser
            ?: throw IllegalStateException("Please sign in before connecting Google Drive.")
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
        jsonBody: String? = null
    ): String = try {
        request(primaryPath, method, jsonBody)
    } catch (_: RouteNotFoundException) {
        request(fallbackPath, method, jsonBody)
    }

    private suspend fun request(
        path: String,
        method: String = "GET",
        jsonBody: String? = null
    ): String = withContext(Dispatchers.IO) {
        if (baseUrl.isBlank()) throw IllegalStateException("The MolysAI secure service is not configured.")
        val connection = URL("$baseUrl$path").openConnection() as HttpURLConnection
        try {
            connection.requestMethod = method
            connection.connectTimeout = 15_000
            connection.readTimeout = 25_000
            connection.setRequestProperty("Authorization", "Bearer ${idToken()}")
            connection.setRequestProperty("Accept", "application/json")
            if (jsonBody != null || method == "POST") {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.outputStream.use { it.write((jsonBody ?: "{}").toByteArray(Charsets.UTF_8)) }
            }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (status !in 200..299) {
                val message = runCatching {
                    val obj = JSONObject(body)
                    obj.optJSONObject("error")?.optString("message")?.takeIf(String::isNotBlank)
                        ?: obj.optString("error").takeIf(String::isNotBlank)
                }.getOrNull()
                if (status == 404 && (message == null || message.equals("Not found", ignoreCase = true))) {
                    throw RouteNotFoundException(
                        "The live MolysAI Worker doesn't have the Google Drive routes yet. Deploy backend/groq-worker/src/index.js to Cloudflare Workers."
                    )
                }
                throw IllegalStateException(
                    when {
                        !message.isNullOrBlank() -> message
                        else -> "Google Drive request failed (HTTP $status)."
                    }
                )
            }
            body
        } finally {
            connection.disconnect()
        }
    }

    suspend fun start(): String {
        val response = Json.parseToJsonElement(request("/connect/google-drive/start")).jsonObject
        return response["authorization_url"]?.jsonPrimitive?.contentOrNull
            ?: throw IllegalStateException("The secure service did not return a Google sign-in link.")
    }

    suspend fun status(): GoogleDriveConnectionStatus {
        val response = Json.parseToJsonElement(request("/connect/google-drive/status")).jsonObject
        return GoogleDriveConnectionStatus(response["connected"]?.jsonPrimitive?.booleanOrNull == true)
    }

    suspend fun disconnect() {
        request("/connect/google-drive/disconnect", "POST")
    }

    suspend fun listFiles(query: String = ""): List<GoogleDriveFileItem> {
        val clean = query.trim()
        val suffix = if (clean.isEmpty()) {
            ""
        } else {
            val encoded = URLEncoder.encode(clean, "UTF-8").replace("+", "%20")
            "?q=$encoded"
        }
        val response = Json.parseToJsonElement(
            requestWithFallback("/v1/drive/files$suffix", "/google-drive/files$suffix")
        ).jsonObject
        return response["files"]?.jsonArray?.mapNotNull { element ->
            val obj = element.jsonObject
            val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            GoogleDriveFileItem(
                id = id,
                name = obj["name"]?.jsonPrimitive?.contentOrNull ?: "Untitled",
                mimeType = obj["mimeType"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                sizeBytes = obj["size"]?.jsonPrimitive?.longOrNull,
                modifiedTime = obj["modifiedTime"]?.jsonPrimitive?.contentOrNull,
                webViewLink = obj["webViewLink"]?.jsonPrimitive?.contentOrNull
            )
        }.orEmpty()
    }

    suspend fun readFile(fileId: String): GoogleDriveFileContent {
        val encodedId = URLEncoder.encode(fileId, "UTF-8").replace("+", "%20")
        val obj = Json.parseToJsonElement(
            requestWithFallback("/v1/drive/files/$encodedId", "/google-drive/files/$encodedId")
        ).jsonObject
        return GoogleDriveFileContent(
            id = obj["id"]?.jsonPrimitive?.contentOrNull ?: fileId,
            name = obj["name"]?.jsonPrimitive?.contentOrNull ?: "Untitled",
            mimeType = obj["mimeType"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            sizeBytes = obj["size"]?.jsonPrimitive?.longOrNull,
            modifiedTime = obj["modifiedTime"]?.jsonPrimitive?.contentOrNull,
            webViewLink = obj["webViewLink"]?.jsonPrimitive?.contentOrNull,
            previewable = obj["previewable"]?.jsonPrimitive?.booleanOrNull ?: false,
            text = obj["text"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            truncated = obj["truncated"]?.jsonPrimitive?.booleanOrNull ?: false
        )
    }

    suspend fun createTextFile(name: String, content: String): GoogleDriveFileItem {
        val payload = JSONObject()
            .put("name", name)
            .put("content", content)
            .put("mimeType", "text/plain")
        val response = Json.parseToJsonElement(
            requestWithFallback("/v1/drive/files", "/google-drive/files", "POST", payload.toString())
        ).jsonObject
        val obj = response["file"]?.jsonObject ?: response
        return GoogleDriveFileItem(
            id = obj["id"]?.jsonPrimitive?.contentOrNull
                ?: throw IllegalStateException("Google Drive did not return the created file ID."),
            name = obj["name"]?.jsonPrimitive?.contentOrNull ?: name,
            mimeType = obj["mimeType"]?.jsonPrimitive?.contentOrNull ?: "text/plain",
            sizeBytes = obj["size"]?.jsonPrimitive?.longOrNull,
            modifiedTime = obj["modifiedTime"]?.jsonPrimitive?.contentOrNull,
            webViewLink = obj["webViewLink"]?.jsonPrimitive?.contentOrNull
        )
    }

    suspend fun deleteFile(fileId: String) {
        val encodedId = URLEncoder.encode(fileId, "UTF-8").replace("+", "%20")
        requestWithFallback("/v1/drive/files/$encodedId", "/google-drive/files/$encodedId", "DELETE")
    }
}
