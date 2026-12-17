package com.example.data

import com.example.model.AiProvider
import com.example.model.AppSettings
import com.example.model.AttachedFile
import com.example.model.ChatMessage
import com.example.model.ChatMode
import com.example.model.ChatThread
import com.example.model.ImageAttachment
import com.example.model.VoiceOption
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

object ChatBackupManager {
    const val CHAT_EXPORT_KIND = "molysai-chat-export"
    const val CHAT_EXPORT_VERSION = 1
    const val MAX_SAVED_THREADS = 30

    private val DATA_IMAGE_RE = Regex("^data:image/(jpeg|png|webp);base64,", RegexOption.IGNORE_CASE)
    private val HTTP_URL_RE = Regex("^https?://", RegexOption.IGNORE_CASE)

    data class ParsedExport(
        val threads: List<ChatThread>,
        val settings: AppSettings?
    )

    data class ImportMergeResult(
        val addedThreads: List<ChatThread>,
        val addedCount: Int,
        val skippedDuplicates: Int,
        val skippedLimit: Int
    )

    fun serialize(
        threads: List<ChatThread>,
        settings: AppSettings,
        exportedAt: Instant = Instant.now()
    ): String {
        val root = JSONObject()
        root.put("app", "MolysAI")
        root.put("kind", CHAT_EXPORT_KIND)
        root.put("version", CHAT_EXPORT_VERSION)
        root.put("exportedAt", DateTimeFormatter.ISO_INSTANT.withZone(ZoneOffset.UTC).format(exportedAt))

        val threadArray = JSONArray()
        threads.filter { it.messages.isNotEmpty() }.forEach { thread ->
            val tObj = JSONObject()
            tObj.put("id", thread.id)
            tObj.put("title", thread.title)
            tObj.put("updatedAt", thread.updatedAt)

            val msgArray = JSONArray()
            thread.messages.forEach { msg ->
                val mObj = JSONObject()
                mObj.put("id", msg.id)
                mObj.put("role", msg.role)
                mObj.put("content", msg.content)
                msg.mode?.let { mObj.put("mode", it.wireName) }
                msg.attachment?.let { att ->
                    mObj.put(
                        "attachment",
                        JSONObject().apply {
                            put("name", att.name)
                            put("dataUrl", att.dataUrl)
                        }
                    )
                }
                if (msg.files.isNotEmpty()) {
                    val fArray = JSONArray()
                    msg.files.forEach { f ->
                        fArray.put(
                            JSONObject().apply {
                                put("name", f.name)
                                put("text", f.text)
                                if (f.truncated) put("truncated", true)
                            }
                        )
                    }
                    mObj.put("files", fArray)
                }
                if (msg.imageUrl != null) mObj.put("imageUrl", msg.imageUrl)
                if (msg.appHtml != null) mObj.put("appHtml", msg.appHtml)
                if (msg.appTruncated) mObj.put("appTruncated", true)
                if (msg.appDropped) mObj.put("appDropped", true)
                if (msg.imageDropped) mObj.put("imageDropped", true)
                if (msg.failed) mObj.put("failed", true)
                if (msg.sources.isNotEmpty()) {
                    val sArray = JSONArray()
                    msg.sources.forEach { sArray.put(it) }
                    mObj.put("sources", sArray)
                }
                mObj.put("createdAt", msg.createdAt)
                msgArray.put(mObj)
            }
            tObj.put("messages", msgArray)
            threadArray.put(tObj)
        }
        root.put("threads", threadArray)
        root.put(
            "settings",
            JSONObject().apply {
                put("speakReplies", settings.speakReplies)
                put("voice", settings.voice.id)
                put("aiProvider", settings.aiProvider.id)
            }
        )
        return root.toString(2)
    }

    fun parse(text: String): ParsedExport {
        val parsed = try {
            JSONObject(text)
        } catch (_: Exception) {
            throw IllegalArgumentException("That file is not a MolysAI chat export.")
        }

        val threadsArray = parsed.optJSONArray("threads")
            ?: throw IllegalArgumentException("That file is not a MolysAI chat export.")

        if (parsed.has("kind") && parsed.optString("kind") != CHAT_EXPORT_KIND) {
            throw IllegalArgumentException("That file is not a MolysAI chat export.")
        }

        val version = parsed.optDouble("version", Double.NaN)
        if (!version.isNaN() && version > CHAT_EXPORT_VERSION) {
            throw IllegalArgumentException(
                "That export was made by a newer version of MolysAI. Update MolysAI, then import it again."
            )
        }

        val seenThreadIds = HashSet<String>()
        val validThreads = mutableListOf<ChatThread>()
        for (i in 0 until threadsArray.length()) {
            val rawThread = threadsArray.optJSONObject(i) ?: continue
            val thread = validThread(rawThread) ?: continue
            if (seenThreadIds.add(thread.id)) {
                validThreads.add(thread.copy(messages = thread.messages.takeLast(200)))
            }
        }
        if (validThreads.isEmpty()) {
            throw IllegalArgumentException("That export has no readable chats in it.")
        }

        val settingsObj = parsed.optJSONObject("settings")
        val settings = if (settingsObj != null) {
            AppSettings(
                speakReplies = settingsObj.optBoolean("speakReplies", false),
                voice = VoiceOption.fromId(settingsObj.opt("voice") as? String),
                aiProvider = AiProvider.fromId(settingsObj.opt("aiProvider") as? String)
            )
        } else {
            null
        }

        return ParsedExport(threads = validThreads, settings = settings)
    }

    fun mergeThreads(existing: List<ChatThread>, imported: List<ChatThread>): ImportMergeResult {
        val existingIds = existing.map { it.id }.toSet()
        val room = maxOf(0, MAX_SAVED_THREADS - existing.size)
        val fresh = imported
            .sortedByDescending { it.updatedAt }
            .filter { it.id !in existingIds }
        val added = fresh.take(room)
        return ImportMergeResult(
            addedThreads = added,
            addedCount = added.size,
            skippedDuplicates = imported.size - fresh.size,
            skippedLimit = fresh.size - added.size
        )
    }

    private fun validThread(obj: JSONObject): ChatThread? {
        val id = obj.opt("id") as? String ?: return null
        val msgArray = obj.optJSONArray("messages") ?: return null
        val seenMsgIds = HashSet<String>()
        val messages = mutableListOf<ChatMessage>()
        for (i in 0 until msgArray.length()) {
            val rawMsg = msgArray.optJSONObject(i) ?: continue
            val msg = validMessage(rawMsg) ?: continue
            if (seenMsgIds.add(msg.id)) {
                messages.add(msg)
            }
        }
        if (messages.isEmpty()) return null
        val rawTitle = obj.opt("title") as? String
        val updatedAt = (obj.opt("updatedAt") as? Number)?.toLong() ?: 0L
        return ChatThread(
            id = id,
            title = if (!rawTitle.isNullOrEmpty()) rawTitle else "New chat",
            updatedAt = updatedAt,
            messages = messages
        )
    }

    private fun validMessage(obj: JSONObject): ChatMessage? {
        val id = obj.opt("id") as? String ?: return null
        val content = obj.opt("content") as? String ?: return null
        val role = obj.opt("role") as? String ?: return null
        if (role != "user" && role != "assistant") return null
        val createdAt = (obj.opt("createdAt") as? Number)?.toLong() ?: return null

        val mode = ChatMode.fromWire(obj.opt("mode") as? String)

        val attachmentObj = obj.optJSONObject("attachment")
        val attachment = if (attachmentObj != null) {
            val name = attachmentObj.opt("name") as? String
            val dataUrl = attachmentObj.opt("dataUrl") as? String
            if (name != null && dataUrl != null && (dataUrl.isEmpty() || DATA_IMAGE_RE.containsMatchIn(dataUrl))) {
                ImageAttachment(name = name, dataUrl = dataUrl)
            } else {
                null
            }
        } else {
            null
        }

        val files = mutableListOf<AttachedFile>()
        val filesArr = obj.optJSONArray("files")
        if (filesArr != null) {
            for (i in 0 until filesArr.length()) {
                val fObj = filesArr.optJSONObject(i) ?: continue
                val name = fObj.opt("name") as? String ?: continue
                val text = fObj.opt("text") as? String ?: continue
                val truncated = fObj.opt("truncated") == true
                files.add(AttachedFile(name = name, text = text, truncated = truncated))
            }
        }

        val rawImageUrl = obj.opt("imageUrl") as? String
        val imageUrl = if (
            rawImageUrl != null &&
            (rawImageUrl.isEmpty() || HTTP_URL_RE.containsMatchIn(rawImageUrl) || DATA_IMAGE_RE.containsMatchIn(rawImageUrl))
        ) {
            rawImageUrl
        } else {
            null
        }

        val appHtml = obj.opt("appHtml") as? String

        val sources = linkedSetOf<String>()
        val sourcesArr = obj.optJSONArray("sources")
        if (sourcesArr != null) {
            for (i in 0 until sourcesArr.length()) {
                val src = sourcesArr.opt(i) as? String ?: continue
                if (HTTP_URL_RE.containsMatchIn(src) && sources.size < 8) {
                    sources.add(src)
                }
            }
        }

        return ChatMessage(
            id = id,
            role = role,
            content = content,
            mode = mode,
            attachment = attachment,
            files = files,
            imageUrl = imageUrl,
            appHtml = appHtml,
            appTruncated = obj.opt("appTruncated") == true,
            appDropped = obj.opt("appDropped") == true,
            imageDropped = obj.opt("imageDropped") == true,
            failed = obj.opt("failed") == true,
            sources = sources.toList(),
            createdAt = createdAt
        )
    }
}
