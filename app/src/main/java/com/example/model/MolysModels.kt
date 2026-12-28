package com.example.model

import kotlinx.serialization.Serializable

@Serializable
enum class ChatMode(val wireName: String, val label: String) {
    ASK("ask", "Ask"),
    VOICE("voice", "Voice"),
    APP("app", "App");

    companion object {
        fun fromWire(value: String?): ChatMode? = entries.firstOrNull { it.wireName == value }
    }
}

@Serializable
enum class VoiceOption(
    val id: String,
    val label: String,
    val description: String
) {
    NARRATOR("narrator", "Molly's AI", "British · Calm narration"),
    EVE("eve", "Eve", "American · Bright & warm"),
    ARA("ara", "Ara", "American · Smooth & clear"),
    ATLAS("atlas", "Atlas", "British · Deep & steady"),
    AURORA("aurora", "Aurora", "American · Soft & airy"),
    CELESTE("celeste", "Celeste", "American · Measured & poetic"),
    OLIVIA("olivia", "Olivia", "Australian · Warm & relaxed"),
    LIAM("liam", "Liam", "British · Crisp baritone"),
    AOIFE("aoife", "Aoife", "Irish · Melodic & gentle"),
    ARJUN("arjun", "Arjun", "Indian · Clear & articulate"),
    PRIYA("priya", "Priya", "Indian · Smooth & friendly"),
    MARCUS("marcus", "Marcus", "American · Deep radio tone"),
    STORYTELLER("storyteller", "David", "British · Warm, measured documentary style"),
    CRISP("crisp", "Crisp", "American · Fast briefing");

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
enum class ResponseSpeed(val id: String, val label: String, val description: String) {
    FAST("fast", "Fast", "Quickest replies"),
    QUALITY("quality", "Smart", "Best balance & reasoning"),
    THINK("think", "Think", "Deeper step-by-step analysis");

    companion object {
        fun fromId(value: String?): ResponseSpeed =
            entries.firstOrNull { it.id == value } ?: QUALITY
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
    val messages: List<ChatMessage>,
    val pinned: Boolean = false
)

@Serializable
data class MemoryItem(
    val id: String,
    val text: String,
    val createdAt: Long
)

@Serializable
data class AppSettings(
    val speakReplies: Boolean = false,
    val voice: VoiceOption = VoiceOption.NARRATOR,
    val aiProvider: AiProvider = AiProvider.WORKER,
    val responseSpeed: ResponseSpeed = ResponseSpeed.QUALITY,
    val customInstructions: String = "",
    val memoryEnabled: Boolean = true
)
