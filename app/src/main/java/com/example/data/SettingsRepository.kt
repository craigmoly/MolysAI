package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AiProvider
import com.example.model.AppSettings
import com.example.model.MemoryItem
import com.example.model.ResponseSpeed
import com.example.model.VoiceOption
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

private val Context.dataStore by preferencesDataStore(name = "molys_prefs")

class SettingsRepository(private val context: Context) {
    private object Keys {
        val SPEAK_REPLIES = booleanPreferencesKey("speak_replies")
        val VOICE = stringPreferencesKey("voice")
        val ACTIVE_THREAD_ID = stringPreferencesKey("active_thread_id")
        val AI_PROVIDER = stringPreferencesKey("ai_provider")
        val RESPONSE_SPEED = stringPreferencesKey("response_speed")
        val LIVE_WEB_ENABLED = booleanPreferencesKey("live_web_enabled")
        val APPROVED_FOLDER_URI = stringPreferencesKey("approved_folder_uri")
        val CUSTOM_INSTRUCTIONS = stringPreferencesKey("custom_instructions")
        val MEMORY_ENABLED = booleanPreferencesKey("memory_enabled")
        val MEMORIES_JSON = stringPreferencesKey("memories_json")
        val PINNED_THREAD_IDS_JSON = stringPreferencesKey("pinned_thread_ids_json")
        val BUILD_RUNNER_URL = stringPreferencesKey("build_runner_url")
    }

    private val memoryJson = Json { ignoreUnknownKeys = true }

    private fun decodeMemories(raw: String?): List<MemoryItem> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching { memoryJson.decodeFromString<List<MemoryItem>>(raw) }
            .getOrDefault(emptyList())
    }

    val settings: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        AppSettings(
            speakReplies = prefs[Keys.SPEAK_REPLIES] ?: false,
            voice = VoiceOption.fromId(prefs[Keys.VOICE]),
            aiProvider = AiProvider.fromId(prefs[Keys.AI_PROVIDER]),
            responseSpeed = ResponseSpeed.fromId(prefs[Keys.RESPONSE_SPEED]),
            customInstructions = prefs[Keys.CUSTOM_INSTRUCTIONS].orEmpty(),
            memoryEnabled = prefs[Keys.MEMORY_ENABLED] ?: true
        )
    }

    val activeThreadId: Flow<String?> = context.dataStore.data.map { prefs ->
        prefs[Keys.ACTIVE_THREAD_ID]?.takeIf { it.isNotBlank() }
    }

    val aiProvider: Flow<AiProvider> = context.dataStore.data.map { prefs ->
        AiProvider.fromId(prefs[Keys.AI_PROVIDER])
    }

    val responseSpeed: Flow<ResponseSpeed> = context.dataStore.data.map { prefs ->
        ResponseSpeed.fromId(prefs[Keys.RESPONSE_SPEED])
    }

    val customInstructions: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[Keys.CUSTOM_INSTRUCTIONS].orEmpty()
    }

    val memoryEnabled: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[Keys.MEMORY_ENABLED] ?: true
    }

    val memories: Flow<List<MemoryItem>> = context.dataStore.data.map { prefs ->
        decodeMemories(prefs[Keys.MEMORIES_JSON])
    }

    val liveWebEnabled: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[Keys.LIVE_WEB_ENABLED] ?: false
    }

    val approvedFolderUri: Flow<String?> = context.dataStore.data.map { prefs ->
        prefs[Keys.APPROVED_FOLDER_URI]?.takeIf { it.isNotBlank() }
    }

    val pinnedThreadIds: Flow<Set<String>> = context.dataStore.data.map { prefs ->
        val raw = prefs[Keys.PINNED_THREAD_IDS_JSON]
        if (raw.isNullOrBlank()) emptySet()
        else runCatching { memoryJson.decodeFromString<Set<String>>(raw) }.getOrDefault(emptySet())
    }

    val buildRunnerUrl: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[Keys.BUILD_RUNNER_URL].orEmpty()
    }

    suspend fun updateSpeakReplies(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.SPEAK_REPLIES] = enabled
        }
    }

    suspend fun updateVoice(voice: VoiceOption) {
        context.dataStore.edit { prefs ->
            prefs[Keys.VOICE] = voice.id
        }
    }

    suspend fun updateAiProvider(provider: AiProvider) {
        context.dataStore.edit { prefs ->
            prefs[Keys.AI_PROVIDER] = provider.id
        }
    }

    suspend fun updateResponseSpeed(speed: ResponseSpeed) {
        context.dataStore.edit { prefs ->
            prefs[Keys.RESPONSE_SPEED] = speed.id
        }
    }

    suspend fun updateCustomInstructions(instructions: String) {
        val cleaned = instructions.trim().take(MAX_CUSTOM_INSTRUCTIONS_CHARS)
        context.dataStore.edit { prefs ->
            if (cleaned.isEmpty()) {
                prefs.remove(Keys.CUSTOM_INSTRUCTIONS)
            } else {
                prefs[Keys.CUSTOM_INSTRUCTIONS] = cleaned
            }
        }
    }

    suspend fun updateMemoryEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.MEMORY_ENABLED] = enabled
        }
    }

    suspend fun addMemories(texts: List<String>): List<MemoryItem> {
        val cleaned = texts
            .map { it.trim().replace(Regex("\\s+"), " ").take(MAX_MEMORY_ITEM_CHARS) }
            .filter { it.length >= 3 }
        if (cleaned.isEmpty()) return emptyList()
        val added = mutableListOf<MemoryItem>()
        context.dataStore.edit { prefs ->
            val current = decodeMemories(prefs[Keys.MEMORIES_JSON]).toMutableList()
            val existingLower = current.map { it.text.lowercase() }.toMutableSet()
            val now = System.currentTimeMillis()
            for (text in cleaned) {
                val key = text.lowercase()
                if (existingLower.add(key)) {
                    val item = MemoryItem(id = UUID.randomUUID().toString(), text = text, createdAt = now)
                    current.add(0, item)
                    added.add(item)
                }
            }
            if (added.isNotEmpty()) {
                prefs[Keys.MEMORIES_JSON] = memoryJson.encodeToString(current.take(MAX_MEMORIES))
            }
        }
        return added
    }

    suspend fun removeMemory(id: String) {
        context.dataStore.edit { prefs ->
            val updated = decodeMemories(prefs[Keys.MEMORIES_JSON]).filterNot { it.id == id }
            if (updated.isEmpty()) {
                prefs.remove(Keys.MEMORIES_JSON)
            } else {
                prefs[Keys.MEMORIES_JSON] = memoryJson.encodeToString(updated)
            }
        }
    }

    suspend fun clearMemories() {
        context.dataStore.edit { prefs ->
            prefs.remove(Keys.MEMORIES_JSON)
        }
    }

    suspend fun mergeMemories(remote: List<MemoryItem>): List<MemoryItem> {
        if (remote.isEmpty()) return emptyList()
        var mergedResult: List<MemoryItem> = emptyList()
        context.dataStore.edit { prefs ->
            val current = decodeMemories(prefs[Keys.MEMORIES_JSON])
            val byKey = LinkedHashMap<String, MemoryItem>()
            // Prefer remote entries when duplicate text/id exists, preserving order by createdAt desc.
            (remote + current)
                .sortedByDescending { it.createdAt }
                .forEach { item ->
                    val key = item.text.trim().lowercase()
                    if (key.length >= 3 && key !in byKey) {
                        byKey[key] = item
                    }
                }
            val merged = byKey.values.take(MAX_MEMORIES)
            mergedResult = merged
            prefs[Keys.MEMORIES_JSON] = memoryJson.encodeToString(merged)
        }
        return mergedResult
    }

    suspend fun togglePinThread(threadId: String): Boolean {
        var isPinnedNow = false
        context.dataStore.edit { prefs ->
            val raw = prefs[Keys.PINNED_THREAD_IDS_JSON]
            val current = if (raw.isNullOrBlank()) mutableSetOf()
            else runCatching { memoryJson.decodeFromString<MutableSet<String>>(raw) }.getOrDefault(mutableSetOf())
            isPinnedNow = if (current.add(threadId)) true else {
                current.remove(threadId)
                false
            }
            if (current.isEmpty()) {
                prefs.remove(Keys.PINNED_THREAD_IDS_JSON)
            } else {
                prefs[Keys.PINNED_THREAD_IDS_JSON] = memoryJson.encodeToString(current.toSet())
            }
        }
        return isPinnedNow
    }

    suspend fun removePinnedThread(threadId: String) {
        context.dataStore.edit { prefs ->
            val raw = prefs[Keys.PINNED_THREAD_IDS_JSON] ?: return@edit
            val current = runCatching { memoryJson.decodeFromString<MutableSet<String>>(raw) }.getOrNull() ?: return@edit
            if (current.remove(threadId)) {
                if (current.isEmpty()) {
                    prefs.remove(Keys.PINNED_THREAD_IDS_JSON)
                } else {
                    prefs[Keys.PINNED_THREAD_IDS_JSON] = memoryJson.encodeToString(current.toSet())
                }
            }
        }
    }

    suspend fun clearPinnedThreads() {
        context.dataStore.edit { prefs ->
            prefs.remove(Keys.PINNED_THREAD_IDS_JSON)
        }
    }

    suspend fun updateLiveWebEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.LIVE_WEB_ENABLED] = enabled
        }
    }

    suspend fun setApprovedFolderUri(uri: String?) {
        context.dataStore.edit { prefs ->
            if (uri.isNullOrBlank()) {
                prefs.remove(Keys.APPROVED_FOLDER_URI)
            } else {
                prefs[Keys.APPROVED_FOLDER_URI] = uri
            }
        }
    }

    suspend fun setBuildRunnerUrl(url: String) {
        val cleaned = url.trim().trimEnd('/')
        context.dataStore.edit { prefs ->
            if (cleaned.isEmpty()) {
                prefs.remove(Keys.BUILD_RUNNER_URL)
            } else {
                prefs[Keys.BUILD_RUNNER_URL] = cleaned
            }
        }
    }

    suspend fun updateSettings(settings: AppSettings) {
        val cleanedInstructions = settings.customInstructions.trim().take(MAX_CUSTOM_INSTRUCTIONS_CHARS)
        context.dataStore.edit { prefs ->
            prefs[Keys.SPEAK_REPLIES] = settings.speakReplies
            prefs[Keys.VOICE] = settings.voice.id
            prefs[Keys.AI_PROVIDER] = settings.aiProvider.id
            prefs[Keys.RESPONSE_SPEED] = settings.responseSpeed.id
            prefs[Keys.MEMORY_ENABLED] = settings.memoryEnabled
            if (cleanedInstructions.isEmpty()) {
                prefs.remove(Keys.CUSTOM_INSTRUCTIONS)
            } else {
                prefs[Keys.CUSTOM_INSTRUCTIONS] = cleanedInstructions
            }
        }
    }

    companion object {
        const val MAX_CUSTOM_INSTRUCTIONS_CHARS = 2_000
        const val MAX_MEMORY_ITEM_CHARS = 240
        const val MAX_MEMORIES = 50
    }

    suspend fun setActiveThreadId(threadId: String?) {
        context.dataStore.edit { prefs ->
            if (threadId.isNullOrBlank()) {
                prefs.remove(Keys.ACTIVE_THREAD_ID)
            } else {
                prefs[Keys.ACTIVE_THREAD_ID] = threadId
            }
        }
    }
}
