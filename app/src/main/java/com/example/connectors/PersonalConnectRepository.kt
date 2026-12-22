package com.example.connectors

import com.example.BuildConfig
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit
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
 * Uses OkHttp so HTTP PATCH requests work reliably on all Android versions.
 * Provider access tokens are deliberately never returned to or stored by Android.
 */
class PersonalConnectRepository {
    private val baseUrl: String
        get() = BuildConfig.MOLYSAI_API_BASE_URL.trim().trimEnd('/')

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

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
            val token = firebaseIdToken()
            val body = if (method == "GET" || method == "HEAD") {
                null
            } else {
                (payload?.toString() ?: "{}").toRequestBody(jsonMediaType)
            }
            val request = Request.Builder()
                .url("$baseUrl$path")
                .header("Authorization", "Bearer $token")
                .header("Accept", "application/json")
                .method(method, body)
                .build()
            client.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val message = runCatching {
                        val obj = JSONObject(raw)
                        obj.optJSONObject("error")?.optString("message")?.takeIf(String::isNotBlank)
                            ?: obj.optString("error").takeIf(String::isNotBlank)
                    }.getOrNull()
                    throw IllegalStateException(
                        when {
                            response.code == 404 -> "The live MolysAI Worker doesn't have the Personal Connect routes yet. Deploy backend/groq-worker/src/index.js to Cloudflare Workers."
                            !message.isNullOrBlank() -> message
                            else -> "Personal Connect request failed (HTTP ${response.code})."
                        }
                    )
                }
                if (raw.isBlank()) JSONObject() else JSONObject(raw)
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
