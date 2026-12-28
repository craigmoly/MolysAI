package com.example.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import com.example.model.VoiceOption
import java.util.Locale
import java.util.UUID

class VoiceController(
    private val context: Context,
    private val onPartialText: (String) -> Unit,
    private val onFinalText: (String) -> Unit,
    private val onListeningChanged: (Boolean) -> Unit,
    private val onSpeechError: (String) -> Unit,
    private val onSpeakingIdChanged: (String?) -> Unit,
    private val onSpeakingComplete: (String) -> Unit = {}
) {
    private var speechRecognizer: SpeechRecognizer? = null
    private var cancelledByUser = false
    private var lastTranscript = ""

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var activeSpeakGeneration = 0L
    private var activeSpeakingMessageId: String? = null
    private var pendingChunks = emptyList<String>()
    private var pendingChunkIndex = 0
    private var pendingVoice = VoiceOption.NARRATOR

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            ttsReady = status == TextToSpeech.SUCCESS
            if (ttsReady) {
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) = Unit

                    override fun onDone(utteranceId: String?) {
                        val gen = utteranceId?.substringBefore(':')?.toLongOrNull() ?: return
                        if (gen != activeSpeakGeneration) return
                        val idx = utteranceId.substringAfter(':').toIntOrNull() ?: return
                        if (idx + 1 < pendingChunks.size) {
                            pendingChunkIndex = idx + 1
                            speakCurrentChunk(gen)
                        } else {
                            val finishedId = activeSpeakingMessageId
                            activeSpeakingMessageId = null
                            onSpeakingIdChanged(null)
                            if (finishedId != null && finishedId != VOICE_PREVIEW_ID) {
                                onSpeakingComplete(finishedId)
                            }
                        }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        val gen = utteranceId?.substringBefore(':')?.toLongOrNull() ?: return
                        if (gen == activeSpeakGeneration) {
                            activeSpeakingMessageId = null
                            onSpeakingIdChanged(null)
                            onSpeechError("Read-aloud stopped unexpectedly.")
                        }
                    }
                })
            }
        }
    }

    fun isRecognitionAvailable(): Boolean =
        SpeechRecognizer.isRecognitionAvailable(context)

    fun startListening() {
        if (!isRecognitionAvailable()) {
            onSpeechError("This device cannot hear speech right now. Type instead.")
            return
        }
        stopListeningInternal(cancel = true)
        cancelledByUser = false
        lastTranscript = ""

        val recognizer = SpeechRecognizer.createSpeechRecognizer(context)
        speechRecognizer = recognizer
        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                onListeningChanged(true)
            }

            override fun onBeginningOfSpeech() = Unit
            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() {
                onListeningChanged(false)
            }

            override fun onError(error: Int) {
                onListeningChanged(false)
                if (cancelledByUser) {
                    cancelledByUser = false
                    return
                }
                val msg = when (error) {
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                        "Microphone access was blocked. Allow it in Settings, or type instead."
                    SpeechRecognizer.ERROR_AUDIO ->
                        "No microphone was found. Type instead."
                    SpeechRecognizer.ERROR_NO_MATCH,
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
                        "I did not hear anything. Try again."
                    else -> "Could not hear that. Try again."
                }
                onSpeechError(msg)
            }

            override fun onResults(results: Bundle?) {
                onListeningChanged(false)
                if (cancelledByUser) {
                    cancelledByUser = false
                    return
                }
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val heard = matches?.firstOrNull()?.trim().orEmpty().ifEmpty { lastTranscript.trim() }
                if (heard.isNotEmpty()) {
                    onFinalText(heard)
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                if (cancelledByUser) return
                val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    ?.trim()
                    .orEmpty()
                if (partial.isNotEmpty()) {
                    lastTranscript = partial
                    onPartialText(partial)
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag())
        }
        try {
            recognizer.startListening(intent)
            onListeningChanged(true)
        } catch (_: Exception) {
            onListeningChanged(false)
            onSpeechError("Could not start the microphone.")
        }
    }

    fun cancelListening() {
        stopListeningInternal(cancel = true)
    }

    private fun stopListeningInternal(cancel: Boolean) {
        cancelledByUser = cancel
        speechRecognizer?.let {
            runCatching { it.cancel() }
            runCatching { it.destroy() }
        }
        speechRecognizer = null
        onListeningChanged(false)
    }

    fun toggleSpeak(messageId: String, markdownText: String, voice: VoiceOption) {
        if (activeSpeakingMessageId == messageId) {
            stopSpeaking()
            return
        }
        speak(messageId, markdownText, voice)
    }

    fun previewVoice(voice: VoiceOption) {
        if (activeSpeakingMessageId == VOICE_PREVIEW_ID && pendingVoice == voice) {
            stopSpeaking()
            return
        }
        val sample = "Hi, I'm ${voice.label}. Ready whenever you are."
        speak(VOICE_PREVIEW_ID, sample, voice)
    }

    fun speak(messageId: String, markdownText: String, voice: VoiceOption) {
        stopSpeaking()
        val chunks = spokenChunks(markdownText)
        if (chunks.isEmpty()) return
        val engine = tts
        if (engine == null || !ttsReady) {
            onSpeechError("Voice is unavailable on this device right now.")
            return
        }

        activeSpeakGeneration += 1L
        val generation = activeSpeakGeneration
        activeSpeakingMessageId = messageId
        pendingChunks = chunks
        pendingChunkIndex = 0
        pendingVoice = voice
        onSpeakingIdChanged(messageId)

        configureTtsVoice(engine, voice)
        speakCurrentChunk(generation)
    }

    private fun speakCurrentChunk(generation: Long) {
        val engine = tts ?: return
        if (generation != activeSpeakGeneration || pendingChunkIndex >= pendingChunks.size) return
        val text = pendingChunks[pendingChunkIndex]
        val utteranceId = "$generation:$pendingChunkIndex:${UUID.randomUUID()}"
        engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
    }

    private data class VoiceProfile(
        val locale: Locale,
        val speechRate: Float,
        val pitch: Float,
        val preferMale: Boolean,
        val variantSlot: Int
    )

    private fun profileFor(voice: VoiceOption): VoiceProfile = when (voice) {
        // Calm, measured British narration for Molly's AI.
        VoiceOption.NARRATOR -> VoiceProfile(Locale.UK, speechRate = 0.88f, pitch = 0.90f, preferMale = false, variantSlot = 0)
        VoiceOption.ATLAS -> VoiceProfile(Locale.UK, speechRate = 0.96f, pitch = 0.86f, preferMale = true, variantSlot = 0)
        VoiceOption.LIAM -> VoiceProfile(Locale.UK, speechRate = 1.02f, pitch = 0.82f, preferMale = true, variantSlot = 1)
        VoiceOption.STORYTELLER -> VoiceProfile(Locale.UK, speechRate = 0.80f, pitch = 0.88f, preferMale = true, variantSlot = 2)
        VoiceOption.EVE -> VoiceProfile(Locale.US, speechRate = 1.04f, pitch = 1.09f, preferMale = false, variantSlot = 0)
        VoiceOption.ARA -> VoiceProfile(Locale.US, speechRate = 0.98f, pitch = 1.00f, preferMale = false, variantSlot = 1)
        VoiceOption.AURORA -> VoiceProfile(Locale.US, speechRate = 0.94f, pitch = 1.15f, preferMale = false, variantSlot = 2)
        VoiceOption.CELESTE -> VoiceProfile(Locale.US, speechRate = 0.90f, pitch = 1.02f, preferMale = false, variantSlot = 3)
        VoiceOption.MARCUS -> VoiceProfile(Locale.US, speechRate = 0.92f, pitch = 0.78f, preferMale = true, variantSlot = 0)
        VoiceOption.CRISP -> VoiceProfile(Locale.US, speechRate = 1.18f, pitch = 1.03f, preferMale = true, variantSlot = 1)
        VoiceOption.OLIVIA -> VoiceProfile(LOCALE_AU, speechRate = 0.98f, pitch = 1.03f, preferMale = false, variantSlot = 0)
        VoiceOption.AOIFE -> VoiceProfile(LOCALE_IE, speechRate = 0.95f, pitch = 1.05f, preferMale = false, variantSlot = 0)
        VoiceOption.ARJUN -> VoiceProfile(LOCALE_IN, speechRate = 0.98f, pitch = 0.88f, preferMale = true, variantSlot = 0)
        VoiceOption.PRIYA -> VoiceProfile(LOCALE_IN, speechRate = 0.99f, pitch = 1.04f, preferMale = false, variantSlot = 0)
    }

    private fun configureTtsVoice(engine: TextToSpeech, voice: VoiceOption) {
        val profile = profileFor(voice)
        val matchedVoice = pickBestVoice(engine, profile)
        if (matchedVoice != null) {
            runCatching { engine.voice = matchedVoice }
        } else {
            val langStatus = engine.isLanguageAvailable(profile.locale)
            val fallbackLocale = when {
                langStatus >= TextToSpeech.LANG_AVAILABLE -> profile.locale
                engine.isLanguageAvailable(Locale.US) >= TextToSpeech.LANG_AVAILABLE -> Locale.US
                else -> Locale.getDefault()
            }
            engine.language = fallbackLocale
        }
        engine.setSpeechRate(profile.speechRate)
        engine.setPitch(profile.pitch)
    }

    /**
     * Picks a genuinely distinct installed Android TTS Voice matching the requested
     * region, quality, offline availability, gender heuristic, and variant slot so
     * different presets map to different real speakers whenever installed.
     */
    private fun pickBestVoice(engine: TextToSpeech, profile: VoiceProfile): Voice? {
        val allVoices = runCatching { engine.voices }.getOrNull()?.takeIf { it.isNotEmpty() } ?: return null
        val targetLang = profile.locale.language
        val targetCountry = profile.locale.country

        val exactLocale = allVoices.filter {
            it.locale.language.equals(targetLang, ignoreCase = true) &&
                it.locale.country.equals(targetCountry, ignoreCase = true)
        }
        val pool = when {
            exactLocale.isNotEmpty() -> exactLocale
            else -> {
                val sameLang = allVoices.filter { it.locale.language.equals(targetLang, ignoreCase = true) }
                if (sameLang.isNotEmpty()) sameLang else return null
            }
        }

        // Prefer local/offline voices first so playback starts reliably without waiting on network
        val offlinePool = pool.filter { !it.isNetworkConnectionRequired }
        val usable = (if (offlinePool.isNotEmpty()) offlinePool else pool)
            .sortedWith(compareByDescending<Voice> { it.quality }.thenBy { it.name })

        val genderMatched = usable.filter { matchesGenderHint(it.name, profile.preferMale) }
        val finalCandidates = if (genderMatched.isNotEmpty()) genderMatched else usable
        return finalCandidates[profile.variantSlot % finalCandidates.size]
    }

    private fun matchesGenderHint(voiceName: String, preferMale: Boolean): Boolean {
        val n = voiceName.lowercase(Locale.ROOT)
        // Common Google TTS & Android voice naming conventions across en-GB / en-US / en-AU / en-IN / en-IE
        val maleTokens = listOf("male", "-iom", "-iob", "-gbb", "-gbd", "-tpd", "-tpc", "-tpe", "-aub", "-aud", "-inb", "-ind", "#male", "_m")
        val femaleTokens = listOf("female", "-iol", "-iog", "-gba", "-gbc", "-sfg", "-tpf", "-tpa", "-aua", "-auc", "-ina", "-inc", "#female", "_f")
        val looksMale = maleTokens.any { n.contains(it) } && !n.contains("female")
        val looksFemale = femaleTokens.any { n.contains(it) }
        return if (preferMale) looksMale else looksFemale
    }

    fun stopSpeaking() {
        activeSpeakGeneration += 1L
        activeSpeakingMessageId = null
        pendingChunks = emptyList()
        pendingChunkIndex = 0
        runCatching { tts?.stop() }
        onSpeakingIdChanged(null)
    }

    fun release() {
        stopListeningInternal(cancel = true)
        stopSpeaking()
        runCatching { tts?.shutdown() }
        tts = null
    }

    companion object {
        const val VOICE_PREVIEW_ID = "__voice_preview__"

        private val LOCALE_AU = Locale.Builder().setLanguage("en").setRegion("AU").build()
        private val LOCALE_IE = Locale.Builder().setLanguage("en").setRegion("IE").build()
        private val LOCALE_IN = Locale.Builder().setLanguage("en").setRegion("IN").build()

        fun spokenText(text: String): String {
            return text
                .replace(Regex("```[\\s\\S]*?```"), " ")
                .replace(Regex("(?i)\\bMolys(?:['’]s?)?\\s*AI\\b"), "Molly's AI")
                .replace(Regex("[`*#>_\\[\\]]"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
        }

        fun spokenChunks(text: String): List<String> {
            val clean = spokenText(text)
            if (clean.isEmpty()) return emptyList()
            val sentences = Regex("[^.!?]+[.!?]+|[^.!?]+$")
                .findAll(clean)
                .map { it.value.trim() }
                .filter { it.isNotEmpty() }
                .toList()
                .ifEmpty { listOf(clean) }

            val chunks = mutableListOf<String>()
            var current = ""
            for (part in sentences) {
                if (part.length > 850) {
                    if (current.isNotEmpty()) chunks.add(current)
                    var i = 0
                    while (i < part.length) {
                        chunks.add(part.substring(i, minOf(i + 850, part.length)))
                        i += 850
                    }
                    current = ""
                } else if ("$current $part".trim().length > 850) {
                    chunks.add(current)
                    current = part
                } else {
                    current = "$current $part".trim()
                }
            }
            if (current.isNotEmpty()) chunks.add(current)
            return chunks
        }
    }
}
