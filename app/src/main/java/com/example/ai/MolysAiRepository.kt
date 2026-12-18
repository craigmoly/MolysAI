package com.example.ai

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import android.util.Log
import com.example.model.AiProvider
import com.example.model.ChatMessage
import com.example.model.ImageAttachment
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.ByteArrayOutputStream

private const val TAG = "MolysAiRepo"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val IMAGE_TIMEOUT_MS = 60_000L

private val TRANSIENT_STATUS_RE = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_STATUS_RE = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

data class AppExtraction(
    val note: String,
    val html: String,
    val truncated: Boolean
)

class MolysAiRepository(
    private val cloudflareClient: CloudflareAiClient = CloudflareAiClient(),
    private val workerClient: MolysAiWorkerClient = MolysAiWorkerClient()
) {

    fun isCloudflareConfigured(): Boolean = cloudflareClient.isConfigured()

    private val systemPrompt = content("system") {
        text(
            "You are MolysAI, the assistant in the MolysAI studio. Be precise, calm, and direct. " +
                "Do not claim to be another product. Use markdown when it helps. " +
                "If you are unsure, say so. Match the user's language. " +
                "Answer fully when the question needs it."
        )
    }

    private fun buildTextModel(
        modelName: String,
        level: ThinkingLevel,
        maxTokens: Int
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            maxOutputTokens = maxTokens
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        },
        systemInstruction = systemPrompt
    )

    private val primaryChatModel by lazy {
        buildTextModel("gemini-4-hydrogen", ThinkingLevel.LOW, maxTokens = 4096)
    }

    private val fallbackChatModel by lazy {
        buildTextModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, maxTokens = 4096)
    }

    private val primaryAppModel by lazy {
        buildTextModel("gemini-4-hydrogen", ThinkingLevel.LOW, maxTokens = 8192)
    }

    private val fallbackAppModel by lazy {
        buildTextModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, maxTokens = 8192)
    }

    private val imageGenModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-nano-banana-2.1",
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.IMAGE)
            }
        )
    }

    private fun isTransientFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_STATUS_RE.containsMatchIn(msg)) {
                return false
            }
            return TRANSIENT_STATUS_RE.containsMatchIn(msg) ||
                TRANSIENT_PHRASES.any { phrase -> phrase in msg }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun streamReply(
        historyMessages: List<ChatMessage>,
        latestPromptText: String,
        latestImage: ImageAttachment?,
        isAppMode: Boolean,
        provider: AiProvider = AiProvider.FIREBASE,
        onAccumulatedText: (String) -> Unit
    ): String {
        if (latestImage != null) {
            throw IllegalStateException("Photo analysis is not yet supported by the secure OpenAI chat service.")
        }
        return workerClient.reply(
            history = historyMessages,
            prompt = latestPromptText,
            onText = onAccumulatedText
        )
        val historyContent = historyMessages.map { msg ->
            val role = if (msg.role == "user") "user" else "model"
            val text = when {
                msg.role == "assistant" && (msg.appHtml != null || msg.appTruncated || msg.appDropped) -> {
                    val note = extractAppHtml(msg.content).note
                    listOf(note, "[App preview omitted from history.]")
                        .filter { it.isNotBlank() }
                        .joinToString("\n")
                }
                msg.role == "assistant" && (msg.imageUrl != null || msg.imageDropped) -> {
                    "[Picture omitted from history.]"
                }
                else -> msg.content.ifBlank { " " }
            }
            content(role) { text(text) }
        }

        val bitmap = latestImage?.dataUrl?.let { decodeDataUrl(it) }
        val userTurn: Content = content("user") {
            if (bitmap != null) {
                image(bitmap)
            }
            text(latestPromptText.ifBlank { "What is in this image?" })
        }

        val primary = if (isAppMode) primaryAppModel else primaryChatModel
        val fallback = if (isAppMode) fallbackAppModel else fallbackChatModel

        try {
            val output = runWithFallback(primary, fallback) { model ->
                val sb = StringBuilder()
                val chat = model.startChat(history = historyContent)
                chat.sendMessageStream(userTurn).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        sb.append(delta)
                        onAccumulatedText(sb.toString())
                    }
                }
                sb.toString()
            }
            val trimmed = output.trim()
            if (trimmed.isEmpty()) {
                throw IllegalStateException("MolysAI returned an empty reply.")
            }
            return trimmed
        } finally {
            bitmap?.recycle()
        }
    }

    suspend fun generatePictureDataUrl(
        prompt: String,
        provider: AiProvider = AiProvider.FIREBASE
    ): String {
        if (provider == AiProvider.CLOUDFLARE) {
            return cloudflareClient.generatePictureDataUrl(prompt)
        }
        val bitmap = withTimeout(IMAGE_TIMEOUT_MS) {
            val response = imageGenModel.generateContent(prompt)
            val part = response.candidates.firstOrNull()
                ?.content?.parts?.filterIsInstance<ImagePart>()
                ?.firstOrNull()
            part?.image
        } ?: throw IllegalStateException("Picture came back empty.")

        return withContext(Dispatchers.IO) {
            try {
                val maxSide = 1024
                val largest = maxOf(bitmap.width, bitmap.height)
                val scaled = if (largest > maxSide) {
                    val ratio = maxSide.toFloat() / largest.toFloat()
                    Bitmap.createScaledBitmap(
                        bitmap,
                        maxOf(1, (bitmap.width * ratio).toInt()),
                        maxOf(1, (bitmap.height * ratio).toInt()),
                        true
                    )
                } else {
                    bitmap
                }
                try {
                    val stream = ByteArrayOutputStream()
                    scaled.compress(Bitmap.CompressFormat.JPEG, 86, stream)
                    if (stream.size() > 550_000) {
                        stream.reset()
                        scaled.compress(Bitmap.CompressFormat.JPEG, 74, stream)
                    }
                    if (stream.size() > 550_000) {
                        stream.reset()
                        scaled.compress(Bitmap.CompressFormat.JPEG, 60, stream)
                    }
                    val encoded = Base64.encodeToString(stream.toByteArray(), Base64.NO_WRAP)
                    "data:image/jpeg;base64,$encoded"
                } finally {
                    if (scaled !== bitmap) scaled.recycle()
                }
            } finally {
                bitmap.recycle()
            }
        }
    }

    private fun decodeDataUrl(dataUrl: String): Bitmap? {
        val idx = dataUrl.indexOf(',')
        if (idx < 0) return null
        return runCatching {
            val raw = Base64.decode(dataUrl.substring(idx + 1), Base64.DEFAULT)
            BitmapFactory.decodeByteArray(raw, 0, raw.size)
        }.getOrNull()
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
