package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AiProvider
import com.example.model.AppSettings
import com.example.model.ResponseSpeed
import com.example.model.VoiceOption
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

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
    }

    val settings: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        AppSettings(
            speakReplies = prefs[Keys.SPEAK_REPLIES] ?: false,
            voice = VoiceOption.fromId(prefs[Keys.VOICE]),
            aiProvider = AiProvider.fromId(prefs[Keys.AI_PROVIDER]),
            responseSpeed = ResponseSpeed.fromId(prefs[Keys.RESPONSE_SPEED])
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

    val liveWebEnabled: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[Keys.LIVE_WEB_ENABLED] ?: false
    }

    val approvedFolderUri: Flow<String?> = context.dataStore.data.map { prefs ->
        prefs[Keys.APPROVED_FOLDER_URI]?.takeIf { it.isNotBlank() }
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

    suspend fun updateSettings(settings: AppSettings) {
        context.dataStore.edit { prefs ->
            prefs[Keys.SPEAK_REPLIES] = settings.speakReplies
            prefs[Keys.VOICE] = settings.voice.id
            prefs[Keys.AI_PROVIDER] = settings.aiProvider.id
            prefs[Keys.RESPONSE_SPEED] = settings.responseSpeed.id
        }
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
