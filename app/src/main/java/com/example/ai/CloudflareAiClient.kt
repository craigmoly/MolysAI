package com.example.ai

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import android.util.Log
import com.example.BuildConfig
import com.example.model.ChatMessage
import com.example.model.ImageAttachment
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.Call
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit

private const val TAG = "CloudflareAiClient"
private const val PLACEHOLDER_ACCOUNT_ID = "CLOUDFLARE_ACCOUNT_ID_DEFAULT_VALUE"
private const val PLACEHOLDER_API_TOKEN = "CLOUDFLARE_API_TOKEN_DEFAULT_VALUE"

private const val CF_CHAT_MODEL_PRIMARY = "@cf/meta/llama-3.3-70b-instruct-fp8-fast"
private const val CF_CHAT_MODEL_FALLBACK = "@cf/meta/llama-3.1-8b-instruct-fast"
private const val CF_VISION_MODEL = "@cf/meta/llama-3.2-11b-vision-instruct"
private const val CF_IMAGE_MODEL = "@cf/black-forest-labs/flux-1-schnell"

private const val PRIMARY_TIMEOUT_MS = 30_000L
private const val FALLBACK_TIMEOUT_MS = 40_000L
private const val IMAGE_TIMEOUT_MS = 65_000L

private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

class CloudflareApiException(
    val statusCode: Int,
    message: String
) : IOException(message) {
    val isTransient: Boolean
        get() = statusCode == 429 || statusCode == 500 || statusCode == 502 || statusCode == 503 || statusCode == 504
}

class CloudflareAiClient(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()
) {
    private val systemPromptText =
        "You are MolysAI, the assistant in the MolysAI studio. Be precise, calm, and direct. " +
            "Do not claim to be another product. Use markdown when it helps. " +
            "If you are unsure, say so. Match the user's language. " +
            "Answer fully when the question needs it."

    fun isConfigured(): Boolean {
        val accountId = BuildConfig.CLOUDFLARE_ACCOUNT_ID.trim()
        val apiToken = BuildConfig.CLOUDFLARE_API_TOKEN.trim()
        return accountId.isNotEmpty() &&
            accountId != PLACEHOLDER_ACCOUNT_ID &&
            apiToken.isNotEmpty() &&
            apiToken != PLACEHOLDER_API_TOKEN
    }

    private fun requireCredentials(): Pair<String, String> {
        val accountId = BuildConfig.CLOUDFLARE_ACCOUNT_ID.trim()
        val apiToken = BuildConfig.CLOUDFLARE_API_TOKEN.trim()
        if (accountId.isEmpty() || accountId == PLACEHOLDER_ACCOUNT_ID ||
            apiToken.isEmpty() || apiToken == PLACEHOLDER_API_TOKEN
        ) {
            throw IllegalStateException(
                "Cloudflare Workers AI is not configured yet. Set CLOUDFLARE_ACCOUNT_ID and CLOUDFLARE_API_TOKEN in the Secrets panel."
            )
        }
        return accountId to apiToken
    }

    suspend fun streamReply(
        historyMessages: List<ChatMessage>,
        latestPromptText: String,
        latestImage: ImageAttachment?,
        isAppMode: Boolean,
        onAccumulatedText: (String) -> Unit
    ): String {
        val (accountId, apiToken) = requireCredentials()
        val primaryModel = if (latestImage != null) CF_VISION_MODEL else CF_CHAT_MODEL_PRIMARY
        val fallbackModel = if (latestImage != null) CF_VISION_MODEL else CF_CHAT_MODEL_FALLBACK
        val maxTokens = if (isAppMode) 8192 else 4096

        val output = try {
            withTimeout(PRIMARY_TIMEOUT_MS) {
                executeChatStream(
                    accountId = accountId,
                    apiToken = apiToken,
                    model = primaryModel,
                    historyMessages = historyMessages,
                    latestPromptText = latestPromptText,
                    latestImage = latestImage,
                    maxTokens = maxTokens,
                    onAccumulatedText = onAccumulatedText
                )
            }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Cloudflare primary model timed out; falling back", e)
            withTimeout(FALLBACK_TIMEOUT_MS) {
                executeChatStream(
                    accountId = accountId,
                    apiToken = apiToken,
                    model = fallbackModel,
                    historyMessages = historyMessages,
                    latestPromptText = latestPromptText,
                    latestImage = latestImage,
                    maxTokens = maxTokens,
                    onAccumulatedText = onAccumulatedText
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: CloudflareApiException) {
            if (!e.isTransient || primaryModel == fallbackModel) throw e
            Log.w(TAG, "Cloudflare primary model hit transient HTTP ${e.statusCode}; falling back", e)
            withTimeout(FALLBACK_TIMEOUT_MS) {
                executeChatStream(
                    accountId = accountId,
                    apiToken = apiToken,
                    model = fallbackModel,
                    historyMessages = historyMessages,
                    latestPromptText = latestPromptText,
                    latestImage = latestImage,
                    maxTokens = maxTokens,
                    onAccumulatedText = onAccumulatedText
                )
            }
        }

        val trimmed = output.trim()
        if (trimmed.isEmpty()) {
            throw IllegalStateException("Cloudflare Workers AI returned an empty reply.")
        }
        return trimmed
    }

    private suspend fun executeChatStream(
        accountId: String,
        apiToken: String,
        model: String,
        historyMessages: List<ChatMessage>,
        latestPromptText: String,
        latestImage: ImageAttachment?,
        maxTokens: Int,
        onAccumulatedText: (String) -> Unit
    ): String = withContext(Dispatchers.IO) {
        val messagesJson = JSONArray().apply {
            put(
                JSONObject().apply {
                    put("role", "system")
                    put("content", systemPromptText)
                }
            )
            for (msg in historyMessages) {
                val role = if (msg.role == "user") "user" else "assistant"
                val text = when {
                    msg.role == "assistant" && (msg.appHtml != null || msg.appTruncated || msg.appDropped) -> {
                        val note = MolysAiRepository.extractAppHtml(msg.content).note
                        listOf(note, "[App preview omitted from history.]")
                            .filter { it.isNotBlank() }
                            .joinToString("\n")
                    }
                    msg.role == "assistant" && (msg.imageUrl != null || msg.imageDropped) -> {
                        "[Picture omitted from history.]"
                    }
                    else -> msg.content.ifBlank { " " }
                }
                put(
                    JSONObject().apply {
                        put("role", role)
                        put("content", text)
                    }
                )
            }

            val promptBody = latestPromptText.ifBlank { "What is in this image?" }
            if (latestImage != null && latestImage.dataUrl.isNotBlank()) {
                put(
                    JSONObject().apply {
                        put("role", "user")
                        put(
                            "content",
                            JSONArray().apply {
                                put(
                                    JSONObject().apply {
                                        put("type", "text")
                                        put("text", promptBody)
                                    }
                                )
                                put(
                                    JSONObject().apply {
                                        put("type", "image_url")
                                        put(
                                            "image_url",
                                            JSONObject().apply {
                                                put("url", latestImage.dataUrl)
                                            }
                                        )
                                    }
                                )
                            }
                        )
                    }
                )
            } else {
                put(
                    JSONObject().apply {
                        put("role", "user")
                        put("content", promptBody)
                    }
                )
            }
        }

        val payload = JSONObject().apply {
            put("model", model)
            put("messages", messagesJson)
            put("max_tokens", maxTokens)
            put("stream", true)
        }

        val url = "https://api.cloudflare.com/client/v4/accounts/$accountId/ai/v1/chat/completions"
        val request = Request.Builder()
            .url(url)
            .addHeader("Authorization", "Bearer $apiToken")
            .addHeader("Content-Type", "application/json")
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        val call = httpClient.newCall(request)
        try {
            val response = executeCancellable(call)
            response.use { resp ->
                if (!resp.isSuccessful) {
                    val errBody = resp.body?.string().orEmpty()
                    throw CloudflareApiException(
                        statusCode = resp.code,
                        message = extractErrorMessage(resp.code, errBody)
                    )
                }

                val body = resp.body ?: throw CloudflareApiException(resp.code, "Empty response from Cloudflare.")
                val contentType = resp.header("Content-Type").orEmpty()
                if (contentType.contains("application/json", ignoreCase = true)) {
                    val raw = body.string()
                    val text = parseNonStreamingChatText(raw)
                    if (text.isNotBlank()) onAccumulatedText(text)
                    return@withContext text
                }

                val sb = StringBuilder()
                val source = body.source()
                while (!source.exhausted()) {
                    currentCoroutineContext().ensureActive()
                    val line = source.readUtf8Line() ?: break
                    val trimmedLine = line.trim()
                    if (trimmedLine.isEmpty() || !trimmedLine.startsWith("data:")) continue
                    val dataStr = trimmedLine.removePrefix("data:").trim()
                    if (dataStr == "[DONE]") break

                    val chunkText = parseSseDeltaText(dataStr)
                    if (chunkText.isNotEmpty()) {
                        sb.append(chunkText)
                        onAccumulatedText(sb.toString())
                    }
                }
                sb.toString()
            }
        } catch (e: CancellationException) {
            call.cancel()
            throw e
        }
    }

    suspend fun generatePictureDataUrl(prompt: String): String {
        val (accountId, apiToken) = requireCredentials()
        val rawBytes = withTimeout(IMAGE_TIMEOUT_MS) {
            withContext(Dispatchers.IO) {
                val payload = JSONObject().apply {
                    put("prompt", prompt.trim().take(2048))
                    put("steps", 4)
                }
                val url = "https://api.cloudflare.com/client/v4/accounts/$accountId/ai/run/$CF_IMAGE_MODEL"
                val request = Request.Builder()
                    .url(url)
                    .addHeader("Authorization", "Bearer $apiToken")
                    .addHeader("Content-Type", "application/json")
                    .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                    .build()

                val call = httpClient.newCall(request)
                try {
                    executeCancellable(call).use { resp ->
                        if (!resp.isSuccessful) {
                            val errBody = resp.body?.string().orEmpty()
                            throw CloudflareApiException(
                                statusCode = resp.code,
                                message = extractErrorMessage(resp.code, errBody)
                            )
                        }
                        val body = resp.body ?: throw IllegalStateException("Cloudflare picture came back empty.")
                        val contentType = resp.header("Content-Type").orEmpty()
                        if (contentType.startsWith("image/", ignoreCase = true)) {
                            body.bytes()
                        } else {
                            val jsonText = body.string()
                            val json = JSONObject(jsonText)
                            val b64 = json.optJSONObject("result")?.optString("image")
                                ?.takeIf { it.isNotBlank() }
                                ?: throw IllegalStateException(
                                    extractErrorMessage(resp.code, jsonText)
                                )
                            Base64.decode(b64, Base64.DEFAULT)
                        }
                    }
                } catch (e: CancellationException) {
                    call.cancel()
                    throw e
                }
            }
        }

        return compressToCloudJpegDataUrl(rawBytes)
    }

    private fun compressToCloudJpegDataUrl(rawBytes: ByteArray): String {
        val bitmap = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size)
            ?: throw IllegalStateException("Could not decode picture from Cloudflare.")
        return try {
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

    private suspend fun executeCancellable(call: Call): okhttp3.Response {
        currentCoroutineContext().ensureActive()
        return kotlinx.coroutines.suspendCancellableCoroutine { cont ->
            cont.invokeOnCancellation { call.cancel() }
            call.enqueue(object : okhttp3.Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (cont.isActive) {
                        cont.resumeWith(Result.failure(e))
                    }
                }

                override fun onResponse(call: Call, response: okhttp3.Response) {
                    if (cont.isActive) {
                        cont.resumeWith(Result.success(response))
                    } else {
                        response.close()
                    }
                }
            })
        }
    }

    private fun parseSseDeltaText(dataStr: String): String {
        return runCatching {
            val obj = JSONObject(dataStr)
            val choices = obj.optJSONArray("choices")
            if (choices != null && choices.length() > 0) {
                val first = choices.optJSONObject(0)
                val delta = first?.optJSONObject("delta")
                val deltaContent = delta?.opt("content") as? String
                if (!deltaContent.isNullOrEmpty()) return@runCatching deltaContent
                val msgContent = first?.optJSONObject("message")?.opt("content") as? String
                if (!msgContent.isNullOrEmpty()) return@runCatching msgContent
            }
            (obj.opt("response") as? String).orEmpty()
        }.getOrDefault("")
    }

    private fun parseNonStreamingChatText(raw: String): String {
        return runCatching {
            val obj = JSONObject(raw)
            val choices = obj.optJSONArray("choices")
            if (choices != null && choices.length() > 0) {
                val content = choices.optJSONObject(0)
                    ?.optJSONObject("message")
                    ?.opt("content") as? String
                if (!content.isNullOrEmpty()) return@runCatching content
            }
            val resultObj = obj.optJSONObject("result")
            (resultObj?.opt("response") as? String)
                ?: (obj.opt("response") as? String)
                ?: ""
        }.getOrDefault("")
    }

    private fun extractErrorMessage(statusCode: Int, rawBody: String): String {
        val parsed = runCatching {
            val obj = JSONObject(rawBody)
            val cfErrors = obj.optJSONArray("errors")
            if (cfErrors != null && cfErrors.length() > 0) {
                val first = cfErrors.optJSONObject(0)?.optString("message")
                if (!first.isNullOrBlank()) return@runCatching first
            }
            val openAiErr = obj.optJSONObject("error")?.optString("message")
            if (!openAiErr.isNullOrBlank()) return@runCatching openAiErr
            val msg = obj.optString("message")
            if (msg.isNotBlank()) return@runCatching msg
            null
        }.getOrNull()

        return when {
            !parsed.isNullOrBlank() -> "Cloudflare Workers AI ($statusCode): $parsed"
            statusCode == 401 || statusCode == 403 ->
                "Cloudflare Workers AI rejected your credentials ($statusCode). Check CLOUDFLARE_ACCOUNT_ID and CLOUDFLARE_API_TOKEN in Secrets."
            else -> "Cloudflare Workers AI request failed with HTTP $statusCode."
        }
    }
}
