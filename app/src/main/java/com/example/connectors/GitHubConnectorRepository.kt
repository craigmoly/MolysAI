package com.example.connectors

import com.example.BuildConfig
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.coroutines.suspendCoroutine

data class GitHubConnectionStatus(
    val connected: Boolean,
    val login: String? = null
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

    private suspend fun request(path: String, method: String = "GET"): String =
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
                if (method == "POST") {
                    connection.doOutput = true
                    connection.setRequestProperty("Content-Type", "application/json")
                    connection.outputStream.use { it.write("{}".toByteArray(Charsets.UTF_8)) }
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
}
