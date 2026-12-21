package com.example.connectors

import com.example.BuildConfig
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.coroutines.suspendCoroutine

data class PersonalConnector(
    val id: String,
    val name: String,
    val category: String,
    val status: String,
    val connected: Boolean,
    val permissions: ConnectorPermissions
)

data class ConnectorPermissions(
    val read: Boolean = true,
    val search: Boolean = true,
    val draft: Boolean = true,
    val write: Boolean = false,
    val send: Boolean = false,
    val delete: Boolean = false,
    val requireApprovalForWrites: Boolean = true
)

data class ConnectorActivity(
    val type: String,
    val connector: String?,
    val at: String
)

/**
 * Client for the Personal Connect control plane.
 * Provider access tokens are deliberately never returned to or stored by Android.
 */
class PersonalConnectRepository {
    private val baseUrl: String
        get() = BuildConfig.MOLYSAI_API_BASE_URL.trim().trimEnd('/')

    private suspend fun firebaseIdToken(): String {
        val user = Firebase.auth.currentUser
            ?: throw IllegalStateException("Please sign in again to manage connected services.")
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

    private suspend fun request(path: String, method: String = "GET", payload: JSONObject? = null): JSONObject =
        withContext(Dispatchers.IO) {
            if (baseUrl.isBlank()) throw IllegalStateException("The MolysAI secure service is not configured.")
            val connection = URL("$baseUrl$path").openConnection() as HttpURLConnection
            try {
                connection.requestMethod = method
                connection.connectTimeout = 15_000
                connection.readTimeout = 20_000
                connection.setRequestProperty("Authorization", "Bearer ${firebaseIdToken()}")
                connection.setRequestProperty("Accept", "application/json")
                if (payload != null) {
                    connection.doOutput = true
                    connection.setRequestProperty("Content-Type", "application/json")
                    connection.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
                }
                val status = connection.responseCode
                val stream = if (status in 200..299) connection.inputStream else connection.errorStream
                val raw = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                if (status !in 200..299) {
                    val message = runCatching { JSONObject(raw).optString("error") }.getOrNull()
                    throw IllegalStateException(message?.takeIf(String::isNotBlank)
                        ?: "Personal Connect request failed (HTTP $status).")
                }
                JSONObject(raw)
            } finally {
                connection.disconnect()
            }
        }

    suspend fun catalog(): List<PersonalConnector> {
        val root = request("/v1/connectors/catalog")
        val items = root.optJSONArray("connectors") ?: return emptyList()
        return (0 until items.length()).mapNotNull { index ->
            val item = items.optJSONObject(index) ?: return@mapNotNull null
            val grants = item.optJSONObject("permissions") ?: JSONObject()
            PersonalConnector(
                id = item.optString("id"),
                name = item.optString("name"),
                category = item.optString("category"),
                status = item.optString("status"),
                connected = item.optBoolean("connected"),
                permissions = ConnectorPermissions(
                    read = grants.optBoolean("read", true),
                    search = grants.optBoolean("search", true),
                    draft = grants.optBoolean("draft", true),
                    write = grants.optBoolean("write", false),
                    send = grants.optBoolean("send", false),
                    delete = grants.optBoolean("delete", false),
                    requireApprovalForWrites = grants.optBoolean("requireApprovalForWrites", true)
                )
            )
        }
    }

    suspend fun updatePermissions(connectorId: String, permissions: ConnectorPermissions) {
        val grants = JSONObject()
            .put("read", permissions.read)
            .put("search", permissions.search)
            .put("draft", permissions.draft)
            .put("write", permissions.write)
            .put("send", permissions.send)
            .put("delete", permissions.delete)
        request(
            "/v1/connectors/permissions",
            "PATCH",
            JSONObject().put("connector", connectorId).put("permissions", grants)
        )
    }

    suspend fun activity(): List<ConnectorActivity> {
        val items = request("/v1/connectors/activity").optJSONArray("activity") ?: return emptyList()
        return (0 until items.length()).mapNotNull { index ->
            val item = items.optJSONObject(index) ?: return@mapNotNull null
            ConnectorActivity(
                type = item.optString("type"),
                connector = item.optString("connector").takeIf(String::isNotBlank),
                at = item.optString("at")
            )
        }
    }
}
