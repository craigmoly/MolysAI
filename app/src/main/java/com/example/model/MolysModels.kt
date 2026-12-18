package com.example.model

import kotlinx.serialization.Serializable

@Serializable
enum class ChatMode(val wireName: String, val label: String) {
    ASK("ask", "Ask"),
    PICTURE("picture", "Picture"),
    VOICE("voice", "Voice"),
    APP("app", "App");

    companion object {
        fun fromWire(value: String?): ChatMode? = entries.firstOrNull { it.wireName == value }
    }
}

@Serializable
enum class VoiceOption(val id: String, val label: String) {
    EVE("eve", "Eve"),
    ARA("ara", "Ara"),
    ATLAS("atlas", "Atlas"),
    AURORA("aurora", "Aurora"),
    CELESTE("celeste", "Celeste"),
    NARRATOR("narrator", "Narrator");

    companion object {
        fun fromId(value: String?): VoiceOption =
            entries.firstOrNull { it.id == value } ?: NARRATOR
    }
}

@Serializable
enum class AiProvider(val id: String, val label: String) {
    WORKER("worker", "MolysAI Secure Service"),
    @Deprecated("Legacy setting only; Cloudflare Workers AI is no longer available.")
    CLOUDFLARE("cloudflare", "Cloudflare Workers AI");

    companion object {
        fun fromId(value: String?): AiProvider =
            entries.firstOrNull { it.id == value } ?: WORKER
    }
}

@Serializable
data class ImageAttachment(
    val name: String,
    val dataUrl: String
)

@Serializable
data class AttachedFile(
    val name: String,
    val text: String,
    val truncated: Boolean = false
)

@Serializable
data class ChatMessage(
    val id: String,
    val role: String,
    val content: String,
    val mode: ChatMode? = null,
    val attachment: ImageAttachment? = null,
    val files: List<AttachedFile> = emptyList(),
    val imageUrl: String? = null,
    val appHtml: String? = null,
    val appTruncated: Boolean = false,
    val appDropped: Boolean = false,
    val imageDropped: Boolean = false,
    val failed: Boolean = false,
    val sources: List<String> = emptyList(),
    val createdAt: Long
)

@Serializable
data class ChatThread(
    val id: String,
    val title: String,
    val updatedAt: Long,
    val messages: List<ChatMessage>
)

@Serializable
data class AppSettings(
    val speakReplies: Boolean = false,
    val voice: VoiceOption = VoiceOption.NARRATOR,
    val aiProvider: AiProvider = AiProvider.WORKER
)
