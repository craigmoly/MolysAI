package com.example.connectors

import com.example.BuildConfig
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.coroutines.suspendCoroutine

data class GoogleDriveConnectionStatus(val connected: Boolean)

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

    private suspend fun request(path: String, method: String = "GET"): String =
        withContext(Dispatchers.IO) {
            if (baseUrl.isBlank()) throw IllegalStateException("The MolysAI secure service is not configured.")
            val connection = URL("$baseUrl$path").openConnection() as HttpURLConnection
            try {
                connection.requestMethod = method
                connection.connectTimeout = 15_000
                connection.readTimeout = 20_000
                connection.setRequestProperty("Authorization", "Bearer ${idToken()}")
                connection.setRequestProperty("Accept", "application/json")
                if (method == "POST") {
                    connection.doOutput = true
                    connection.setRequestProperty("Content-Type", "application/json")
                    connection.outputStream.use { it.write("{}".toByteArray(Charsets.UTF_8)) }
                }
                val status = connection.responseCode
                val stream = if (status in 200..299) connection.inputStream else connection.errorStream
                val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                if (status !in 200..299) {
                    val message = runCatching { JSONObject(body).optString("error") }.getOrNull()
                    throw IllegalStateException(message?.takeIf(String::isNotBlank)
                        ?: "Google Drive connection failed (HTTP $status).")
                }
                body
            } finally {
                connection.disconnect()
            }
        }

    suspend fun start(): String {
        val response = Json.parseToJsonElement(request("/connect/google-drive/start")).jsonObject
        return response["authorization_url"]?.jsonPrimitive?.content
            ?: throw IllegalStateException("The secure service did not return a Google sign-in link.")
    }

    suspend fun status(): GoogleDriveConnectionStatus {
        val response = Json.parseToJsonElement(request("/connect/google-drive/status")).jsonObject
        return GoogleDriveConnectionStatus(response["connected"]?.jsonPrimitive?.content == "true")
    }

    suspend fun disconnect() {
        request("/connect/google-drive/disconnect", "POST")
    }
}
