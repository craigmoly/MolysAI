package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AiProvider
import com.example.model.AppSettings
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
    }

    val settings: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        AppSettings(
            speakReplies = prefs[Keys.SPEAK_REPLIES] ?: false,
            voice = VoiceOption.fromId(prefs[Keys.VOICE]),
            aiProvider = AiProvider.fromId(prefs[Keys.AI_PROVIDER])
        )
    }

    val activeThreadId: Flow<String?> = context.dataStore.data.map { prefs ->
        prefs[Keys.ACTIVE_THREAD_ID]?.takeIf { it.isNotBlank() }
    }

    val aiProvider: Flow<AiProvider> = context.dataStore.data.map { prefs ->
        AiProvider.fromId(prefs[Keys.AI_PROVIDER])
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

    suspend fun updateSettings(settings: AppSettings) {
        context.dataStore.edit { prefs ->
            prefs[Keys.SPEAK_REPLIES] = settings.speakReplies
            prefs[Keys.VOICE] = settings.voice.id
            prefs[Keys.AI_PROVIDER] = settings.aiProvider.id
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
