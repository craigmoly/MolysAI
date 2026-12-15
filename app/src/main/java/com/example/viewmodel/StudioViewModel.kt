package com.example.viewmodel

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.util.Base64
import android.util.Log
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.MolysAiRepository
import com.example.data.ChatBackupManager
import com.example.data.ChatRepository
import com.example.data.FileAttachmentReader
import com.example.data.SettingsRepository
import com.example.data.local.MolysDatabase
import com.example.model.AppSettings
import com.example.model.AttachedFile
import com.example.model.ChatMessage
import com.example.model.ChatMode
import com.example.model.ChatThread
import com.example.model.ImageAttachment
import com.example.model.VoiceOption
import com.example.voice.VoiceController
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.charset.StandardCharsets
import java.time.LocalDate
import java.util.UUID

private const val TAG = "StudioViewModel"

data class StudioUiState(
    val threads: List<ChatThread> = emptyList(),
    val visibleThreads: List<ChatThread> = emptyList(),
    val activeThread: ChatThread? = null,
    val activeId: String? = null,
    val settings: AppSettings = AppSettings(),
    val query: String = "",
    val mode: ChatMode = ChatMode.ASK,
    val draft: String = "",
    val pendingImage: ImageAttachment? = null,
    val pendingFiles: List<AttachedFile> = emptyList(),
    val busy: Boolean = false,
    val busyMode: ChatMode? = null,
    val attaching: Boolean = false,
    val workingText: String = "",
    val error: String? = null,
    val listening: Boolean = false,
    val speakingId: String? = null,
    val editId: String? = null,
    val confirmDeleteId: String? = null,
    val confirmClear: Boolean = false,
    val transferNotice: String? = null,
    val expandedApps: Set<String> = emptySet(),
    val fullscreenAppHtml: String? = null,
    val fullscreenImageUrl: String? = null
)

class StudioViewModel(application: Application) : AndroidViewModel(application) {

    private val db = MolysDatabase.getInstance(application)
    private val chatRepo = ChatRepository(db.molysDao())
    private val settingsRepo = SettingsRepository(application)
    private val aiRepo = MolysAiRepository()
    private val fileReader = FileAttachmentReader(application)

    private var activeRunJob: Job? = null
    private var draftBeforeVoice: String = ""

    private data class DraftState(
        val query: String = "",
        val mode: ChatMode = ChatMode.ASK,
        val draft: String = "",
        val pendingImage: ImageAttachment? = null,
        val pendingFiles: List<AttachedFile> = emptyList(),
        val busy: Boolean = false,
        val busyMode: ChatMode? = null,
        val attaching: Boolean = false,
        val workingText: String = "",
        val error: String? = null,
        val listening: Boolean = false,
        val speakingId: String? = null,
        val editId: String? = null,
        val confirmDeleteId: String? = null,
        val confirmClear: Boolean = false,
        val transferNotice: String? = null,
        val expandedApps: Set<String> = emptySet(),
        val fullscreenAppHtml: String? = null,
        val fullscreenImageUrl: String? = null
    )

    private val draftFlow = MutableStateFlow(DraftState())

    private val voiceController = VoiceController(
        context = application,
        onPartialText = { partial ->
            val before = draftBeforeVoice.trim()
            val combined = if (before.isNotEmpty()) "$before $partial" else partial
            draftFlow.update { it.copy(draft = combined) }
        },
        onFinalText = { heard ->
            val before = draftBeforeVoice.trim()
            val text = if (before.isNotEmpty()) "$before $heard" else heard
            draftFlow.update { it.copy(draft = text, listening = false) }
            if (text.isNotBlank()) {
                submit(textOverride = text, fromVoice = true)
            }
        },
        onListeningChanged = { listening ->
            draftFlow.update { it.copy(listening = listening) }
        },
        onSpeechError = { message ->
            draftFlow.update { it.copy(error = message, draft = draftBeforeVoice, listening = false) }
        },
        onSpeakingIdChanged = { id ->
            draftFlow.update { it.copy(speakingId = id) }
        }
    )

    val uiState: StateFlow<StudioUiState> = combine(
        chatRepo.threads,
        settingsRepo.activeThreadId,
        settingsRepo.settings,
        draftFlow
    ) { threads, activeId, settings, local ->
        val resolvedActive = threads.firstOrNull { it.id == activeId }
        val q = local.query.trim().lowercase()
        val visible = if (q.isEmpty()) {
            threads
        } else {
            threads.filter { thread ->
                thread.title.lowercase().contains(q) ||
                    thread.messages.any { msg -> msg.content.lowercase().contains(q) }
            }
        }
        StudioUiState(
            threads = threads,
            visibleThreads = visible,
            activeThread = resolvedActive,
            activeId = resolvedActive?.id,
            settings = settings,
            query = local.query,
            mode = local.mode,
            draft = local.draft,
            pendingImage = local.pendingImage,
            pendingFiles = local.pendingFiles,
            busy = local.busy,
            busyMode = local.busyMode,
            attaching = local.attaching,
            workingText = local.workingText,
            error = local.error,
            listening = local.listening,
            speakingId = local.speakingId,
            editId = local.editId,
            confirmDeleteId = local.confirmDeleteId,
            confirmClear = local.confirmClear,
            transferNotice = local.transferNotice,
            expandedApps = local.expandedApps,
            fullscreenAppHtml = local.fullscreenAppHtml,
            fullscreenImageUrl = local.fullscreenImageUrl
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = StudioUiState()
    )

    fun setQuery(value: String) {
        draftFlow.update { it.copy(query = value) }
    }

    fun setMode(mode: ChatMode) {
        draftFlow.update { it.copy(mode = mode, error = null) }
    }

    fun setDraft(value: String) {
        draftFlow.update { it.copy(draft = value) }
    }

    fun clearError() {
        draftFlow.update { it.copy(error = null) }
    }

    fun clearTransferNotice() {
        draftFlow.update { it.copy(transferNotice = null) }
    }

    fun removePendingImage() {
        draftFlow.update { it.copy(pendingImage = null) }
    }

    fun removePendingFiles() {
        draftFlow.update { it.copy(pendingFiles = emptyList()) }
    }

    fun cancelEdit() {
        draftFlow.update { it.copy(editId = null) }
    }

    fun toggleAppExpanded(messageId: String) {
        draftFlow.update { state ->
            val next = state.expandedApps.toMutableSet()
            if (!next.add(messageId)) next.remove(messageId)
            state.copy(expandedApps = next)
        }
    }

    fun openFullscreenApp(html: String?) {
        draftFlow.update { it.copy(fullscreenAppHtml = html) }
    }

    fun openFullscreenImage(url: String?) {
        draftFlow.update { it.copy(fullscreenImageUrl = url) }
    }

    fun openThread(id: String) {
        if (uiState.value.busy) stopAll()
        voiceController.stopSpeaking()
        viewModelScope.launch {
            settingsRepo.setActiveThreadId(id)
        }
        draftFlow.update {
            it.copy(
                editId = null,
                error = null,
                draft = "",
                pendingImage = null,
                pendingFiles = emptyList(),
                confirmDeleteId = null
            )
        }
    }

    fun newChat() {
        if (uiState.value.busy) stopAll()
        voiceController.stopSpeaking()
        viewModelScope.launch {
            settingsRepo.setActiveThreadId(null)
        }
        draftFlow.update {
            it.copy(
                draft = "",
                pendingFiles = emptyList(),
                pendingImage = null,
                editId = null,
                error = null,
                confirmDeleteId = null
            )
        }
    }

    fun removeThread(id: String) {
        val state = uiState.value
        if (state.confirmDeleteId != id) {
            draftFlow.update { it.copy(confirmDeleteId = id) }
            return
        }
        draftFlow.update { it.copy(confirmDeleteId = null) }
        if (state.activeId == id) {
            if (state.busy) stopAll()
            voiceController.stopSpeaking()
            viewModelScope.launch {
                settingsRepo.setActiveThreadId(null)
            }
            draftFlow.update {
                it.copy(
                    draft = "",
                    pendingImage = null,
                    pendingFiles = emptyList(),
                    editId = null
                )
            }
        }
        viewModelScope.launch {
            val removed = chatRepo.getAllThreadsOnce().firstOrNull { it.id == id }
            chatRepo.deleteThread(id)
            removed?.messages?.forEach { msg -> deleteGeneratedImageIfLocal(msg.imageUrl) }
        }
    }

    fun startEditMessage(message: ChatMessage, index: Int) {
        val active = uiState.value.activeThread ?: return
        val inferredMode = inferMessageMode(active.messages, index, uiState.value.mode)
        draftFlow.update {
            it.copy(
                draft = message.content,
                mode = inferredMode,
                editId = message.id,
                pendingImage = message.attachment?.takeIf { att -> att.dataUrl.isNotEmpty() },
                pendingFiles = message.files.filter { f -> f.text.isNotEmpty() },
                error = null
            )
        }
    }

    fun onPickUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val state = uiState.value
        if (state.busy || state.attaching) {
            draftFlow.update { it.copy(error = "Wait for the current reply or file to finish first.") }
            return
        }

        viewModelScope.launch {
            draftFlow.update { it.copy(attaching = true, error = null) }
            val skipped = mutableListOf<String>()
            val notices = mutableListOf<String>()
            var nextImage = state.pendingImage
            var nextFiles = state.pendingFiles
            var nextMode: ChatMode? = if (state.mode == ChatMode.PICTURE) ChatMode.ASK else null
            var imageCount = 0

            for (uri in uris) {
                when (val result = fileReader.readUri(uri)) {
                    is FileAttachmentReader.PickedItem.Photo -> {
                        imageCount += 1
                        nextImage = result.attachment
                    }
                    is FileAttachmentReader.PickedItem.ZipBundle -> {
                        if (result.files.isEmpty()) {
                            skipped.add("That zip had no readable text files.")
                        } else {
                            nextMode = ChatMode.APP
                            nextFiles = result.files
                            if (result.omitted > 0) {
                                val word = if (result.omitted == 1) " was" else "s were"
                                notices.add(
                                    "${result.omitted} file$word left out of the zip (secrets, binaries, or over the size budget)."
                                )
                            }
                            val truncatedCount = result.files.count { it.truncated }
                            if (truncatedCount > 0) {
                                val suffix = if (truncatedCount == 1) "" else "s"
                                notices.add("Only the first part of $truncatedCount zip file$suffix will be sent.")
                            }
                        }
                    }
                    is FileAttachmentReader.PickedItem.Document -> {
                        if (nextFiles.size >= 4) {
                            notices.add("Only the first 4 attached files are kept.")
                        } else {
                            nextFiles = nextFiles + result.file
                            if (result.file.truncated) {
                                notices.add("Only the first part of ${result.file.name} will be sent.")
                            }
                        }
                    }
                    is FileAttachmentReader.PickedItem.Failure -> {
                        skipped.add(result.message)
                    }
                }
            }

            if (imageCount > 1) {
                notices.add("Only the latest photo is kept.")
            }

            val combinedMsg = (skipped + notices).joinToString(" ").ifBlank { null }
            draftFlow.update { current ->
                current.copy(
                    attaching = false,
                    pendingImage = nextImage,
                    pendingFiles = nextFiles,
                    mode = nextMode ?: current.mode,
                    error = combinedMsg
                )
            }
        }
    }

    fun startVoiceInput() {
        val state = uiState.value
        if (state.listening) {
            cancelVoice()
            return
        }
        if (state.busy || state.attaching) return
        if (!voiceController.isRecognitionAvailable()) {
            draftFlow.update { it.copy(error = "This device cannot hear speech right now. Type instead.") }
            return
        }
        draftBeforeVoice = state.draft
        draftFlow.update { it.copy(mode = ChatMode.VOICE, error = null) }
        voiceController.startListening()
    }

    fun cancelVoice() {
        voiceController.cancelListening()
        draftFlow.update { it.copy(listening = false, draft = draftBeforeVoice) }
    }

    fun onMicrophonePermissionDenied() {
        draftFlow.update {
            it.copy(
                error = "Microphone access was blocked. Allow it in Android Settings, or type instead."
            )
        }
    }

    fun toggleSpeak(messageId: String, text: String) {
        voiceController.toggleSpeak(messageId, text, uiState.value.settings.voice)
    }

    fun stopSpeaking() {
        voiceController.stopSpeaking()
    }

    fun stopAll() {
        activeRunJob?.cancel()
        activeRunJob = null
        voiceController.stopSpeaking()
        if (uiState.value.listening) {
            voiceController.cancelListening()
            draftFlow.update { it.copy(listening = false, draft = draftBeforeVoice) }
        }
        draftFlow.update { it.copy(busy = false, busyMode = null, workingText = "") }
    }

    fun submit(textOverride: String? = null, fromVoice: Boolean = false) {
        val state = uiState.value
        if (state.busy || state.attaching) return

        var content = (textOverride ?: state.draft).trim()
        if (content.length > 18_000) {
            draftFlow.update {
                it.copy(error = "That message is too long to send in one go. Shorten it or split it into parts.")
            }
            return
        }

        val currentMode = state.mode
        val active = state.activeThread

        if (currentMode == ChatMode.PICTURE) {
            if (content.length < 2) {
                draftFlow.update { it.copy(error = "Describe the picture first.") }
                return
            }
            val base = editBaseThread(active, state.editId)
            runTurn(
                base = base,
                content = content,
                attachment = null,
                files = emptyList(),
                fromVoice = false,
                runMode = ChatMode.PICTURE
            )
            return
        }

        if (content.isEmpty() && currentMode == ChatMode.APP && state.pendingFiles.isNotEmpty()) {
            content = "Build a working app from these files."
        }
        if (content.isEmpty() && state.pendingImage == null && state.pendingFiles.isEmpty()) {
            return
        }

        val base = editBaseThread(active, state.editId)
        runTurn(
            base = base,
            content = content,
            attachment = state.pendingImage,
            files = state.pendingFiles,
            fromVoice = fromVoice,
            runMode = currentMode
        )
    }

    fun retry() {
        val state = uiState.value
        val active = state.activeThread ?: return
        if (state.busy) return

        val messages = active.messages
        val lastUserIdx = messages.indexOfLast { it.role == "user" }
        if (lastUserIdx < 0) return

        val userMsg = messages[lastUserIdx]
        val base = active.copy(messages = messages.subList(0, lastUserIdx))
        val originalMode = inferMessageMode(messages, lastUserIdx, state.mode)

        runTurn(
            base = base,
            content = userMsg.content,
            attachment = userMsg.attachment?.takeIf { it.dataUrl.isNotEmpty() },
            files = userMsg.files,
            fromVoice = originalMode == ChatMode.VOICE,
            runMode = originalMode
        )
    }

    private fun editBaseThread(active: ChatThread?, editId: String?): ChatThread? {
        if (active == null || editId == null) return active
        val idx = active.messages.indexOfFirst { it.id == editId }
        if (idx < 0) return active
        return active.copy(messages = active.messages.subList(0, idx))
    }

    private fun runTurn(
        base: ChatThread?,
        content: String,
        attachment: ImageAttachment?,
        files: List<AttachedFile>,
        fromVoice: Boolean,
        runMode: ChatMode
    ) {
        activeRunJob?.cancel()
        val threadId = base?.id ?: UUID.randomUUID().toString()
        val prior = base?.messages.orEmpty()
        val now = System.currentTimeMillis()

        val userMessage = ChatMessage(
            id = UUID.randomUUID().toString(),
            role = "user",
            content = content,
            mode = runMode,
            attachment = attachment,
            files = files,
            createdAt = now
        )
        val initialTitle = base?.title?.takeIf { it.isNotBlank() && prior.isNotEmpty() }
            ?: titleFrom(content.ifBlank { files.firstOrNull()?.name ?: attachment?.name ?: "New chat" })

        val seeded = ChatThread(
            id = threadId,
            title = initialTitle,
            updatedAt = now,
            messages = prior + userMessage
        )

        draftFlow.update {
            it.copy(
                busy = true,
                busyMode = runMode,
                error = null,
                workingText = "Working",
                draft = "",
                pendingImage = null,
                pendingFiles = emptyList(),
                editId = null
            )
        }

        val job = viewModelScope.launch {
            chatRepo.saveThread(seeded)
            settingsRepo.setActiveThreadId(threadId)

            val brief = if (runMode == ChatMode.APP) {
                "Build one self-contained HTML page. Start with two sentences, then one ```html fence with a complete document, inline CSS and script, and no network requests, localStorage, cookies, or external assets."
            } else {
                ""
            }

            val usableFiles = files.filter { it.text.isNotEmpty() }
            var attachBudget = (18_000 - content.length - brief.length).coerceIn(0, 12_000)
            val attachedText = usableFiles.mapIndexed { index, file ->
                val remainingCount = (usableFiles.size - index).coerceAtLeast(1)
                val share = attachBudget / remainingCount
                val part = file.text.take(share)
                attachBudget -= part.length
                val note = if (file.truncated || part.length < file.text.length) {
                    "\n[Only the first part of this file was sent.]"
                } else {
                    ""
                }
                "[Attached file: ${file.name}]\n$part$note"
            }.joinToString("\n\n")

            val modelText = listOf(content, brief, attachedText)
                .filter { it.isNotBlank() }
                .joinToString("\n\n")

            try {
                if (runMode == ChatMode.PICTURE) {
                    val outDir = File(getApplication<Application>().filesDir, "generated_images")
                    val imageUri = aiRepo.generatePictureFileUri(outDir, content)
                    val reply = ChatMessage(
                        id = UUID.randomUUID().toString(),
                        role = "assistant",
                        content = "",
                        mode = ChatMode.PICTURE,
                        imageUrl = imageUri,
                        createdAt = System.currentTimeMillis()
                    )
                    chatRepo.saveThread(
                        seeded.copy(
                            updatedAt = System.currentTimeMillis(),
                            messages = seeded.messages + reply
                        )
                    )
                    return@launch
                }

                val usableHistory = seeded.messages.dropLast(1).filterIndexed { index, msg ->
                    if (msg.failed) return@filterIndexed false
                    val next = seeded.messages.getOrNull(index + 1)
                    !(msg.role == "user" && next?.role == "assistant" && next.failed)
                }.takeLast(19)

                val replyId = UUID.randomUUID().toString()
                val assembled = aiRepo.streamReply(
                    historyMessages = usableHistory,
                    latestPromptText = modelText,
                    latestImage = attachment,
                    isAppMode = runMode == ChatMode.APP,
                    onAccumulatedText = { partial ->
                        draftFlow.update { it.copy(workingText = partial) }
                    }
                )

                val built = if (runMode == ChatMode.APP) {
                    MolysAiRepository.extractAppHtml(assembled)
                } else {
                    null
                }
                val appTruncated = runMode == ChatMode.APP && (built?.truncated == true)

                val reply = ChatMessage(
                    id = replyId,
                    role = "assistant",
                    content = assembled,
                    mode = runMode,
                    appHtml = if (appTruncated) null else built?.html?.takeIf { it.isNotEmpty() },
                    appTruncated = appTruncated,
                    createdAt = System.currentTimeMillis()
                )
                chatRepo.saveThread(
                    seeded.copy(
                        updatedAt = System.currentTimeMillis(),
                        messages = seeded.messages + reply
                    )
                )

                if ((fromVoice || uiState.value.settings.speakReplies) && reply.content.isNotBlank()) {
                    voiceController.speak(replyId, reply.content, uiState.value.settings.voice)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI request timed out", e)
                saveFailedReply(seeded, runMode, "MolysAI timed out waiting for a reply. Try again.")
            } catch (e: Exception) {
                Log.e(TAG, "AI request failed", e)
                val message = e.localizedMessage?.takeIf { it.isNotBlank() }
                    ?: "Something did not go through."
                saveFailedReply(seeded, runMode, message)
            } finally {
                if (activeRunJob === coroutineContext[Job]) {
                    activeRunJob = null
                    draftFlow.update { it.copy(busy = false, busyMode = null, workingText = "") }
                }
            }
        }
        activeRunJob = job
    }

    private suspend fun saveFailedReply(seeded: ChatThread, runMode: ChatMode, message: String) {
        draftFlow.update { it.copy(error = message) }
        val failed = ChatMessage(
            id = UUID.randomUUID().toString(),
            role = "assistant",
            content = message,
            mode = runMode,
            failed = true,
            createdAt = System.currentTimeMillis()
        )
        chatRepo.saveThread(
            seeded.copy(
                updatedAt = System.currentTimeMillis(),
                messages = seeded.messages + failed
            )
        )
    }

    fun updateVoice(voice: VoiceOption) {
        viewModelScope.launch {
            settingsRepo.updateVoice(voice)
        }
    }

    fun updateSpeakReplies(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepo.updateSpeakReplies(enabled)
        }
    }

    fun clearAllConversations() {
        val state = uiState.value
        if (!state.confirmClear) {
            draftFlow.update { it.copy(confirmClear = true) }
            return
        }
        stopAll()
        voiceController.stopSpeaking()
        viewModelScope.launch {
            chatRepo.clearAll()
            settingsRepo.setActiveThreadId(null)
            withContext(Dispatchers.IO) {
                File(getApplication<Application>().filesDir, "generated_images").deleteRecursively()
            }
        }
        draftFlow.update {
            it.copy(
                confirmClear = false,
                draft = "",
                pendingImage = null,
                pendingFiles = emptyList(),
                editId = null,
                error = null
            )
        }
    }

    fun resetConfirmClear() {
        draftFlow.update { it.copy(confirmClear = false) }
    }

    fun defaultBackupFilename(): String =
        "molysai-chats-${LocalDate.now()}.json"

    fun exportChatsToUri(uri: Uri) {
        viewModelScope.launch {
            val threads = chatRepo.getAllThreadsOnce()
            val count = threads.count { it.messages.isNotEmpty() }
            if (count == 0) {
                draftFlow.update { it.copy(transferNotice = "There are no chats to export yet.") }
                return@launch
            }
            val portableThreads = withContext(Dispatchers.IO) {
                threads.map { thread ->
                    thread.copy(
                        messages = thread.messages.map { msg ->
                            val url = msg.imageUrl
                            if (url != null && url.startsWith("file://")) {
                                val bytes = readStoredImageBytes(url)
                                if (bytes != null) {
                                    val encoded = Base64.encodeToString(bytes, Base64.NO_WRAP)
                                    msg.copy(imageUrl = "data:image/png;base64,$encoded")
                                } else {
                                    msg.copy(imageUrl = null, imageDropped = true)
                                }
                            } else {
                                msg
                            }
                        }
                    )
                }
            }
            val json = ChatBackupManager.serialize(portableThreads, uiState.value.settings)
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    getApplication<Application>().contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(json.toByteArray(StandardCharsets.UTF_8))
                    } ?: error("Could not open destination file.")
                }
            }
            if (result.isSuccess) {
                val plural = if (count == 1) "" else "s"
                draftFlow.update {
                    it.copy(
                        transferNotice = "Exported $count chat$plural. Keep the file private — it contains your chat text, files and pictures."
                    )
                }
            } else {
                draftFlow.update {
                    it.copy(transferNotice = "Could not save the backup file.")
                }
            }
        }
    }

    fun importChatsFromUri(uri: Uri) {
        viewModelScope.launch {
            try {
                val text = withContext(Dispatchers.IO) {
                    val bytes = getApplication<Application>().contentResolver.openInputStream(uri)?.use {
                        it.readBytes()
                    } ?: error("That file could not be opened.")
                    if (bytes.size > 25_000_000) {
                        error("That file is larger than 25 MB, so it was not imported.")
                    }
                    String(bytes, StandardCharsets.UTF_8)
                }
                val parsed = ChatBackupManager.parse(text)
                val existing = chatRepo.getAllThreadsOnce()
                val merged = ChatBackupManager.mergeThreads(existing, parsed.threads)
                if (merged.addedCount == 0) {
                    draftFlow.update {
                        it.copy(
                            transferNotice = if (merged.skippedLimit > 0) {
                                "Nothing was imported: this device already holds the maximum number of saved chats. Clear some first, then import again."
                            } else {
                                "Nothing was imported: those chats are already here."
                            }
                        )
                    }
                    return@launch
                }
                val materializedAdded = withContext(Dispatchers.IO) {
                    val outDir = File(getApplication<Application>().filesDir, "generated_images")
                    merged.addedThreads.map { thread ->
                        thread.copy(
                            messages = thread.messages.map { msg ->
                                val url = msg.imageUrl
                                if (url != null && url.startsWith("data:", ignoreCase = true)) {
                                    val bytes = readStoredImageBytes(url)
                                    if (bytes != null) {
                                        outDir.mkdirs()
                                        val file = File(outDir, "${UUID.randomUUID()}.png")
                                        file.writeBytes(bytes)
                                        msg.copy(imageUrl = "file://${file.absolutePath}")
                                    } else {
                                        msg
                                    }
                                } else {
                                    msg
                                }
                            }
                        )
                    }
                }
                chatRepo.insertThreads(materializedAdded)
                if (uiState.value.activeId == null) {
                    settingsRepo.setActiveThreadId(materializedAdded.firstOrNull()?.id)
                }
                if (parsed.settings != null) {
                    settingsRepo.updateSettings(parsed.settings)
                }
                val skipped = merged.skippedDuplicates + merged.skippedLimit
                val plural = if (merged.addedCount == 1) "" else "s"
                val skipNote = if (skipped > 0) "; skipped $skipped already here or over the saved-chat limit." else "."
                val voiceNote = if (parsed.settings != null) " Voice settings were restored too." else ""
                draftFlow.update {
                    it.copy(
                        transferNotice = "Imported ${merged.addedCount} chat$plural$skipNote$voiceNote"
                    )
                }
            } catch (e: Exception) {
                draftFlow.update {
                    it.copy(
                        transferNotice = e.message ?: "That file could not be imported."
                    )
                }
            }
        }
    }

    fun saveDataUrlImageToUri(imageUrl: String, uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val bytes = readStoredImageBytes(imageUrl) ?: return@launch
            getApplication<Application>().contentResolver.openOutputStream(uri)?.use { out ->
                out.write(bytes)
            }
        }
    }

    fun saveHtmlToUri(html: String, uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            getApplication<Application>().contentResolver.openOutputStream(uri)?.use { out ->
                out.write(html.toByteArray(StandardCharsets.UTF_8))
            }
        }
    }

    fun createShareImageIntent(imageUrl: String): Intent? {
        return runCatching {
            val app = getApplication<Application>()
            val bytes = readStoredImageBytes(imageUrl) ?: return null
            val dir = File(app.cacheDir, "images").apply { mkdirs() }
            val file = File(dir, "molysai-picture.png")
            file.writeBytes(bytes)
            val uri = FileProvider.getUriForFile(app, "${app.packageName}.fileprovider", file)
            Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }.getOrNull()
    }

    private fun readStoredImageBytes(imageUrl: String): ByteArray? {
        return when {
            imageUrl.startsWith("data:", ignoreCase = true) -> {
                val comma = imageUrl.indexOf(',')
                if (comma < 0) null
                else runCatching { Base64.decode(imageUrl.substring(comma + 1), Base64.DEFAULT) }.getOrNull()
            }
            imageUrl.startsWith("file://") -> {
                val path = Uri.parse(imageUrl).path ?: return null
                val file = File(path)
                if (file.exists()) file.readBytes() else null
            }
            else -> null
        }
    }

    private fun deleteGeneratedImageIfLocal(imageUrl: String?) {
        if (imageUrl == null || !imageUrl.startsWith("file://")) return
        val path = Uri.parse(imageUrl).path ?: return
        runCatching { File(path).delete() }
    }

    override fun onCleared() {
        super.onCleared()
        activeRunJob?.cancel()
        voiceController.release()
    }

    companion object {
        fun titleFrom(text: String): String {
            val clean = text.replace(Regex("\\s+"), " ").trim()
            if (clean.isEmpty()) return "New chat"
            return if (clean.length > 42) "${clean.take(42)}…" else clean
        }

        fun relativeTime(ts: Long): String {
            val seconds = maxOf(0L, (System.currentTimeMillis() - ts) / 1000L)
            if (seconds < 45L) return "Now"
            val minutes = seconds / 60L
            if (minutes < 60L) return "${minutes}m"
            val hours = minutes / 60L
            if (hours < 24L) return "${hours}h"
            val days = hours / 24L
            return "${days}d"
        }

        fun inferMessageMode(
            messages: List<ChatMessage>,
            index: Int,
            fallback: ChatMode
        ): ChatMode {
            val msg = messages.getOrNull(index)
            if (msg?.mode != null) return msg.mode
            for (i in (index + 1) until messages.size) {
                val reply = messages[i]
                if (reply.role != "assistant") break
                if (reply.mode != null) return reply.mode
                if (!reply.imageUrl.isNullOrEmpty() || reply.imageDropped) return ChatMode.PICTURE
                if (!reply.appHtml.isNullOrEmpty() || reply.appTruncated || reply.appDropped) return ChatMode.APP
                break
            }
            return fallback
        }
    }
}
