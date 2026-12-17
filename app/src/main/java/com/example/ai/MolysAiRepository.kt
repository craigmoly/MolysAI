package com.example.ai

import android.util.Log
import com.example.BuildConfig
import com.example.model.ChatMessage
import com.example.model.ImageAttachment
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.coroutines.suspendCoroutine

private const val TAG = "MolysAiRepo"

data class AppExtraction(val note: String, val html: String, val truncated: Boolean)

class MolysAiRepository {
    private val systemPrompt = "You are MolysAI, the assistant in the MolysAI studio. Be precise, calm, and direct. Do not claim to be another product. Use markdown when it helps. If unsure, say so. Match the user's language. Answer fully when needed."

    suspend fun streamReply(
        historyMessages: List<ChatMessage>,
        latestPromptText: String,
        latestImage: ImageAttachment?,
        isAppMode: Boolean,
        onAccumulatedText: (String) -> Unit
    ): String {
        if (latestImage != null) throw IllegalStateException("Photo analysis is not currently supported by the OpenAI text service. You can still attach documents and text files.")
        val baseUrl = BuildConfig.MOLYSAI_API_BASE_URL.trim().trimEnd('/')
        if (baseUrl.isBlank()) throw IllegalStateException("The MolysAI AI service has not been connected yet. The app maintainer must finish the secure OpenAI service setup.")
        val user = Firebase.auth.currentUser ?: throw IllegalStateException("Please sign in again before sending a message.")
        val idToken = suspendCoroutine<String> { continuation ->
            user.getIdToken(false)
                .addOnSuccessListener { result ->
                    val token = result.token
                    if (token.isNullOrBlank()) continuation.resumeWithException(IllegalStateException("Could not verify your sign-in. Please sign in again."))
                    else continuation.resume(token)
                }
                .addOnFailureListener { continuation.resumeWithException(it) }
        }

        val messages = buildJsonArray {
            add(buildJsonObject {
                put("role", "system")
                put("content", if (isAppMode) "$systemPrompt Build one self-contained HTML page when asked to make an app. Put the complete document in one html code fence, with inline CSS and JavaScript. Do not use network requests or external assets." else systemPrompt)
            })
            historyMessages.takeLast(18).forEach { message ->
                val role = if (message.role == "assistant") "assistant" else "user"
                val text = when {
                    message.role == "assistant" && (message.appHtml != null || message.appTruncated || message.appDropped) -> extractAppHtml(message.content).note + "\n[App preview omitted from history.]"
                    message.role == "assistant" && (message.imageUrl != null || message.imageDropped) -> "[Older generated picture omitted from chat history.]"
                    else -> message.content.ifBlank { " " }
                }
                add(buildJsonObject { put("role", role); put("content", text) })
            }
            add(buildJsonObject { put("role", "user"); put("content", latestPromptText.ifBlank { "Please help me." }) })
        }
        val body = buildJsonObject { put("messages", messages) }.toString()
        val response = withContext(Dispatchers.IO) {
            val connection = URL("$baseUrl/v1/chat/completions").openConnection() as HttpURLConnection
            try {
                connection.requestMethod = "POST"
                connection.connectTimeout = 15_000
                connection.readTimeout = 75_000
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.setRequestProperty("Accept", "application/json")
                connection.setRequestProperty("Authorization", "Bearer $idToken")
                connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                val status = connection.responseCode
                val stream = if (status in 200..299) connection.inputStream else connection.errorStream
                val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                if (status !in 200..299) {
                    Log.w(TAG, "OpenAI gateway returned HTTP $status")
                    val message = when (status) {
                        401, 403 -> "Your sign-in could not be verified. Please sign out and sign in again."
                        429 -> "MolysAI has reached its current free usage limit. Please try again later."
                        502, 503, 504 -> "The AI service is temporarily unavailable. Please try again shortly."
                        else -> "MolysAI could not get a reply (HTTP $status). Please try again."
                    }
                    throw IllegalStateException(message)
                }
                text
            } finally { connection.disconnect() }
        }
        val answer = runCatching {
            Json.parseToJsonElement(response).jsonObject["choices"]!!.jsonArray.first()
                .jsonObject["message"]!!.jsonObject["content"]!!.jsonPrimitive.content
        }.getOrElse {
            Log.e(TAG, "The AI gateway returned an unreadable response", it)
            throw IllegalStateException("MolysAI received an unreadable reply. Please try again.")
        }.trim()
        if (answer.isBlank()) throw IllegalStateException("MolysAI returned an empty reply. Please try again.")
        onAccumulatedText(answer)
        return answer
    }

    companion object {
        fun extractAppHtml(source: String): AppExtraction {
            val fence = Regex("```html[^\\S\\n]*\\n?", RegexOption.IGNORE_CASE).find(source)
            if (fence != null) {
                val before = source.substring(0, fence.range.first)
                val rest = source.substring(fence.range.last + 1)
                val close = rest.indexOf("```")
                if (close < 0) {
                    return AppExtraction(note = before.trim(), html = "", truncated = true)
                }
                val html = rest.substring(0, close).trim()
                val note = "$before\n${rest.substring(close + 3)}".replace("```", "").trim()
                if (!Regex("<(html|body|div|main|button|style)", RegexOption.IGNORE_CASE).containsMatchIn(html)) {
                    return AppExtraction(note = source.trim(), html = "", truncated = false)
                }
                if (Regex("^(<!doctype|<html)", RegexOption.IGNORE_CASE).containsMatchIn(html) &&
                    !Regex("</html>", RegexOption.IGNORE_CASE).containsMatchIn(html)
                ) {
                    return AppExtraction(note = note, html = "", truncated = true)
                }
                return AppExtraction(note = note, html = html, truncated = false)
            }

            val docStartMatch = Regex("<!doctype html|<html[\\s>]", RegexOption.IGNORE_CASE).find(source)
            if (docStartMatch != null) {
                val docStart = docStartMatch.range.first
                val doc = source.substring(docStart)
                val endMatch = Regex("</html>", RegexOption.IGNORE_CASE).find(doc)
                if (endMatch == null) {
                    return AppExtraction(note = source.substring(0, docStart).trim(), html = "", truncated = true)
                }
                val endIdx = endMatch.range.last + 1
                val html = doc.substring(0, endIdx)
                val note = "${source.substring(0, docStart)}\n${doc.substring(endIdx)}".trim()
                return AppExtraction(note = note, html = html, truncated = false)
            }

            return AppExtraction(note = source.trim(), html = "", truncated = false)
        }

        fun injectSandboxCsp(html: String): String {
            val policy = listOf(
                "default-src 'none'",
                "script-src 'unsafe-inline'",
                "style-src 'unsafe-inline'",
                "img-src data: blob:",
                "media-src data: blob:",
                "font-src data:",
                "connect-src 'none'",
                "frame-src 'none'",
                "object-src 'none'",
                "base-uri 'none'",
                "form-action 'none'"
            ).joinToString("; ")
            val meta = "<meta http-equiv=\"Content-Security-Policy\" content=\"$policy\">"
            val headMatch = Regex("<head[^>]*>", RegexOption.IGNORE_CASE).find(html)
            if (headMatch != null) {
                return html.replaceRange(headMatch.range, "${headMatch.value}$meta")
            }
            val htmlMatch = Regex("<html[^>]*>", RegexOption.IGNORE_CASE).find(html)
            if (htmlMatch != null) {
                return html.replaceRange(htmlMatch.range, "${htmlMatch.value}<head>$meta</head>")
            }
            return "$meta$html"
        }
    }
}
