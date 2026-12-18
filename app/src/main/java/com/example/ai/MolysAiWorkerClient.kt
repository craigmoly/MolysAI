package com.example.ai

import com.example.BuildConfig
import com.example.model.ChatMessage
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Sends chat requests to the MolysAI Cloudflare Worker.
 * The Firebase ID token is sent only to the Worker; the Gemini API key stays server-side.
 */
class MolysAiWorkerClient(
    private val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .callTimeout(100, TimeUnit.SECONDS)
        .build()
) {
    private val baseUrl = "https://molysai-api.craigmoly.workers.dev"
    private val jsonType = "application/json; charset=utf-8".toMediaType()

    suspend fun reply(
        history: List<ChatMessage>,
        prompt: String,
        onText: (String) -> Unit
    ): String = withContext(Dispatchers.IO) {
        val user = Firebase.auth.currentUser
            ?: throw IllegalStateException("Please sign in again before sending a message.")
        val token = withTimeout(15_000) { suspendCancellableCoroutine<String> { continuation ->
            user.getIdToken(false)
                .addOnSuccessListener { result ->
                    val value = result.token
                    if (value.isNullOrBlank()) {
                        continuation.resumeWithException(IOException("Could not refresh your sign-in. Please try again."))
                    } else if (continuation.isActive) {
                        continuation.resume(value)
                    }
                }
                .addOnFailureListener { error ->
                    if (continuation.isActive) continuation.resumeWithException(error)
                }
        } }

        val messages = JSONArray()
        messages.put(JSONObject().put("role", "system").put(
            "content",
            "You are MolysAI, a helpful assistant. Be precise, calm and direct. Use Markdown when useful. Match the user's language."
        ))
        history.takeLast(18).forEach { message ->
            val role = if (message.role == "user") "user" else "assistant"
            val content = when {
                message.role == "assistant" && (message.appHtml != null || message.appTruncated || message.appDropped) ->
                    MolysAiRepository.extractAppHtml(message.content).note + "\n[App preview omitted from history.]"
                message.role == "assistant" && (message.imageUrl != null || message.imageDropped) ->
                    "[Picture omitted from history.]"
                else -> message.content.ifBlank { " " }
            }
            messages.put(JSONObject().put("role", role).put("content", content))
        }
        // Keep the system instruction and latest prompt inside the Worker 20-message limit.
        while (messages.length() >= 20) messages.remove(1)
        messages.put(JSONObject().put("role", "user").put("content", prompt.ifBlank { "Hello" }))

        val body = JSONObject().put("messages", messages).toString()
            .toRequestBody(jsonType)
        val request = Request.Builder()
            .url("$baseUrl/v1/chat/completions")
            .header("Authorization", "Bearer $token")
            .header("Accept", "application/json")
            .post(body)
            .build()

        http.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val message = runCatching {
                    JSONObject(raw).optJSONObject("error")?.optString("message")
                }.getOrNull().orEmpty().ifBlank { "MolysAI service returned HTTP ${response.code}." }
                throw IOException(message)
            }
            val answer = runCatching {
                JSONObject(raw).getJSONArray("choices")
                    .getJSONObject(0).getJSONObject("message").getString("content")
            }.getOrElse { throw IOException("MolysAI received an invalid AI response.", it) }
            val trimmed = answer.trim()
            if (trimmed.isEmpty()) throw IOException("MolysAI returned an empty reply.")
            onText(trimmed)
            trimmed
        }
    }
}
