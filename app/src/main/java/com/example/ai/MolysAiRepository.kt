package com.example.ai

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import android.util.Log
import com.example.model.AiProvider
import com.example.model.ChatMessage
import com.example.model.ImageAttachment
import com.example.model.ResponseSpeed
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout

private const val TAG = "MolysAiRepo"
private const val FAST_PRIMARY_TIMEOUT_MS = 15_000L
private const val QUALITY_PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val MAX_HISTORY_MESSAGES = 16
private const val MAX_HISTORY_CHARS = 24_000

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
    private val workerClient: MolysAiWorkerClient = MolysAiWorkerClient()
) {

    @Suppress("unused")
    fun isCloudflareConfigured(): Boolean = false

    private val systemPrompt = content("system") {
        text(
            "You are MolysAI, the assistant in the MolysAI studio. Be precise, calm, and direct. " +
                "Do not claim to be another product. Use markdown when it helps. " +
                "If you are unsure, say so. Match the user's language. " +
                "Answer fully when the question needs it. " +
                "For software tasks, inspect requirements before changing code, prefer small complete changes, " +
                "preserve existing behavior, and describe the exact files and verification for repository edits."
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
        primaryTimeoutMs: Long,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(primaryTimeoutMs) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${primaryTimeoutMs}ms; falling back", e)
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

    private fun trimHistory(historyMessages: List<ChatMessage>): List<Content> {
        val recent = historyMessages.takeLast(MAX_HISTORY_MESSAGES)
        val built = ArrayDeque<Content>()
        var charBudget = MAX_HISTORY_CHARS
        for (msg in recent.asReversed()) {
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
            val clipped = if (text.length > charBudget) {
                if (built.isEmpty()) text.takeLast(charBudget.coerceAtLeast(1000)) else break
            } else {
                text
            }
            charBudget -= clipped.length
            built.addFirst(content(role) { text(clipped) })
            if (charBudget <= 0) break
        }
        // Keep history starting on a user turn when possible for clean chat alternation.
        while (built.isNotEmpty() && built.first().role != "user") {
            built.removeFirst()
        }
        return built.toList()
    }

    suspend fun streamReply(
        historyMessages: List<ChatMessage>,
        latestPromptText: String,
        latestImage: ImageAttachment?,
        isAppMode: Boolean,
        provider: AiProvider = AiProvider.WORKER,
        responseSpeed: ResponseSpeed = ResponseSpeed.FAST,
        onAccumulatedText: (String) -> Unit
    ): String {
        val historyContent = trimHistory(historyMessages)

        val bitmap = latestImage?.dataUrl?.let { decodeDataUrl(it) }
        val userTurn: Content = content("user") {
            if (bitmap != null) {
                image(bitmap)
            }
            text(latestPromptText.ifBlank { "What is in this image?" })
        }

        val useFastFirst = responseSpeed == ResponseSpeed.FAST
        val primary = when {
            isAppMode && useFastFirst -> fallbackAppModel
            isAppMode -> primaryAppModel
            useFastFirst -> fallbackChatModel
            else -> primaryChatModel
        }
        val fallback = when {
            isAppMode && useFastFirst -> primaryAppModel
            isAppMode -> fallbackAppModel
            useFastFirst -> primaryChatModel
            else -> fallbackChatModel
        }
        val primaryTimeoutMs = if (useFastFirst) FAST_PRIMARY_TIMEOUT_MS else QUALITY_PRIMARY_TIMEOUT_MS

        try {
            val output = runWithFallback(primary, fallback, primaryTimeoutMs) { model ->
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
