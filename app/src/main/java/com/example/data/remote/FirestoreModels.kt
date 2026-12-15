package com.example.data.remote

import androidx.annotation.Keep
import com.example.model.AppSettings
import com.example.model.AttachedFile
import com.example.model.ChatMessage
import com.example.model.ChatMode
import com.example.model.ChatThread
import com.example.model.ImageAttachment
import com.example.model.VoiceOption
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class FirestoreUserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String? = null,
    val photoUrl: String? = null,
    val voice: String = VoiceOption.NARRATOR.id,
    val speakReplies: Boolean = false,
    val activeThreadId: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toAppSettings(): AppSettings = AppSettings(
        speakReplies = speakReplies,
        voice = VoiceOption.fromId(voice)
    )
}

@Keep
@IgnoreExtraProperties
data class FirestoreThreadDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "New chat",
    val clientUpdatedAt: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toDomain(messages: List<ChatMessage>): ChatThread = ChatThread(
        id = id,
        title = title.ifBlank { "New chat" },
        updatedAt = if (clientUpdatedAt > 0L) clientUpdatedAt else (updatedAt?.toDate()?.time ?: 0L),
        messages = messages
    )
}

@Keep
@IgnoreExtraProperties
data class FirestoreMessageDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val threadId: String = "",
    val role: String = "user",
    val content: String = "",
    val mode: String? = null,
    val attachmentName: String? = null,
    val attachmentDataUrl: String? = null,
    val files: List<Map<String, Any>> = emptyList(),
    val imageUrl: String? = null,
    val appHtml: String? = null,
    val appTruncated: Boolean = false,
    val appDropped: Boolean = false,
    val imageDropped: Boolean = false,
    val failed: Boolean = false,
    val sources: List<String> = emptyList(),
    val clientCreatedAt: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toDomain(): ChatMessage {
        val parsedAttachment = if (!attachmentName.isNullOrBlank()) {
            ImageAttachment(
                name = attachmentName,
                dataUrl = attachmentDataUrl.orEmpty()
            )
        } else {
            null
        }
        val parsedFiles = files.mapNotNull { entry ->
            val name = entry["name"] as? String ?: return@mapNotNull null
            val text = entry["text"] as? String ?: return@mapNotNull null
            val truncated = entry["truncated"] as? Boolean ?: false
            AttachedFile(name = name, text = text, truncated = truncated)
        }
        val resolvedCreatedAt = if (clientCreatedAt > 0L) {
            clientCreatedAt
        } else {
            createdAt?.toDate()?.time ?: 0L
        }
        return ChatMessage(
            id = id,
            role = if (role == "assistant") "assistant" else "user",
            content = content,
            mode = ChatMode.fromWire(mode),
            attachment = parsedAttachment,
            files = parsedFiles,
            imageUrl = imageUrl,
            appHtml = appHtml,
            appTruncated = appTruncated,
            appDropped = appDropped,
            imageDropped = imageDropped,
            failed = failed,
            sources = sources,
            createdAt = resolvedCreatedAt
        )
    }
}
