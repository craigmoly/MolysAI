package com.example.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.example.model.VoiceOption
import java.util.Locale
import java.util.UUID

class VoiceController(
    private val context: Context,
    private val onPartialText: (String) -> Unit,
    private val onFinalText: (String) -> Unit,
    private val onListeningChanged: (Boolean) -> Unit,
    private val onSpeechError: (String) -> Unit,
    private val onSpeakingIdChanged: (String?) -> Unit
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
                            activeSpeakingMessageId = null
                            onSpeakingIdChanged(null)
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

    private fun configureTtsVoice(engine: TextToSpeech, voice: VoiceOption) {
        val wantsUk = voice == VoiceOption.NARRATOR || voice == VoiceOption.ATLAS
        val ukStatus = if (wantsUk) engine.isLanguageAvailable(Locale.UK) else TextToSpeech.LANG_NOT_SUPPORTED
        val locale = if (wantsUk && ukStatus >= TextToSpeech.LANG_AVAILABLE) {
            Locale.UK
        } else {
            Locale.getDefault()
        }
        engine.language = locale
        when (voice) {
            VoiceOption.NARRATOR -> {
                // Calm, measured British narration for Molly's AI.
                engine.setSpeechRate(0.88f)
                engine.setPitch(0.90f)
            }
            VoiceOption.ATLAS -> {
                engine.setSpeechRate(0.98f)
                engine.setPitch(0.90f)
            }
            VoiceOption.EVE -> {
                engine.setSpeechRate(1.02f)
                engine.setPitch(1.06f)
            }
            VoiceOption.ARA -> {
                engine.setSpeechRate(1.0f)
                engine.setPitch(1.02f)
            }
            VoiceOption.AURORA -> {
                engine.setSpeechRate(0.97f)
                engine.setPitch(1.08f)
            }
            VoiceOption.CELESTE -> {
                engine.setSpeechRate(0.95f)
                engine.setPitch(1.0f)
            }
        }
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
