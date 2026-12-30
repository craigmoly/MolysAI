package com.example.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SmartDisplay
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.io.File
import com.example.R
import com.example.model.ChatMode
import com.example.connectors.ConnectorActivity
import com.example.connectors.ConnectorPermissions
import com.example.connectors.GitHubConnectorRepository
import com.example.connectors.GoogleDriveConnectorRepository
import com.example.connectors.PersonalConnectRepository
import com.example.voice.VoiceController
import com.example.ui.components.ApprovedFolderDialog
import com.example.ui.components.ConnectorsDialog
import com.example.ui.components.ComposerBar
import com.example.ui.components.DataUrlOrRemoteImage
import com.example.ui.components.MarkdownText
import com.example.ui.components.MessageListItem
import com.example.ui.components.MolysMark
import com.example.ui.components.SandboxWebPreview
import com.example.ui.components.SettingsDialog
import com.example.ui.components.SidebarContent
import com.example.ui.components.ThinkingBox
import com.example.ui.components.BROWSER_HOME_URL
import com.example.ui.components.BrowserDialog
import com.example.ui.components.BuildStudioDialog
import com.example.ui.components.GitHubRepoDialog
import com.example.ui.components.GoogleDriveDialog
import com.example.ui.components.LocalOpenBrowser
import com.example.ui.components.LocalOpenYouTube
import com.example.ui.components.YOUTUBE_HOME_URL
import com.example.ui.components.YouTubeDialog
import com.example.ui.theme.LocalMolysPalette
import com.example.ui.theme.NewsreaderFontFamily
import com.example.viewmodel.StudioUiState
import com.example.viewmodel.StudioViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun StudioScreen(
    viewModel: StudioViewModel,
    userDisplayName: String? = null,
    userEmail: String? = null,
    oauthReturnSignal: Int = 0,
    onSignOut: () -> Unit = {}
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val palette = LocalMolysPalette.current
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    var settingsOpen by remember { mutableStateOf(false) }
    var connectorsOpen by remember { mutableStateOf(false) }
    var githubBrowserOpen by remember { mutableStateOf(false) }
    var driveBrowserOpen by remember { mutableStateOf(false) }
    var localFolderOpen by remember { mutableStateOf(false) }
    var buildStudioOpen by remember { mutableStateOf(false) }
    var youtubeUrl by remember { mutableStateOf<String?>(null) }
    var browserUrl by remember { mutableStateOf<String?>(null) }
    var githubLogin by remember { mutableStateOf<String?>(null) }
    var googleDriveConnected by remember { mutableStateOf(false) }
    var githubReadEnabled by remember { mutableStateOf(true) }
    var githubWriteEnabled by remember { mutableStateOf(false) }
    var driveReadEnabled by remember { mutableStateOf(true) }
    var driveWriteEnabled by remember { mutableStateOf(false) }
    var driveDeleteEnabled by remember { mutableStateOf(false) }
    var webReadEnabled by remember { mutableStateOf(true) }
    var webSearchEnabled by remember { mutableStateOf(true) }
    var connectorBusy by remember { mutableStateOf(false) }
    var connectorNotice by remember { mutableStateOf<String?>(null) }
    var connectorActivity by remember { mutableStateOf<List<ConnectorActivity>>(emptyList()) }
    val githubRepository = remember { GitHubConnectorRepository() }
    val googleDriveRepository = remember { GoogleDriveConnectorRepository() }
    val personalConnectRepository = remember { PersonalConnectRepository() }

    LaunchedEffect(oauthReturnSignal) {
        if (oauthReturnSignal > 0) {
            connectorsOpen = true
        }
    }

    LaunchedEffect(connectorsOpen, oauthReturnSignal) {
        if (connectorsOpen) {
            connectorBusy = true
            connectorNotice = null
            val errors = mutableListOf<String>()
            runCatching { githubRepository.status() }
                .onSuccess { status ->
                    githubLogin = if (status.connected) status.login ?: "GitHub account" else null
                }
                .onFailure { error ->
                    errors += error.message ?: "Could not check GitHub connection."
                }
            runCatching { googleDriveRepository.status() }
                .onSuccess { status ->
                    googleDriveConnected = status.connected
                }
                .onFailure { error ->
                    errors += error.message ?: "Could not check Google Drive connection."
                }
            runCatching { personalConnectRepository.catalog() }
                .onSuccess { catalog ->
                    val githubGrants = catalog.firstOrNull { it.id == "github" }?.permissions
                    githubReadEnabled = githubGrants?.read ?: true
                    githubWriteEnabled = githubGrants?.write ?: false
                    val driveGrants = catalog.firstOrNull { it.id == "google_drive" }?.permissions
                    driveReadEnabled = driveGrants?.read ?: true
                    driveWriteEnabled = driveGrants?.write ?: false
                    driveDeleteEnabled = driveGrants?.delete ?: false
                    val webGrants = catalog.firstOrNull { it.id == "web" }?.permissions
                    webReadEnabled = webGrants?.read ?: true
                    webSearchEnabled = webGrants?.search ?: true
                }
                .onFailure { error ->
                    errors += error.message ?: "Could not load connector permissions."
                }
            connectorActivity = runCatching { personalConnectRepository.activity() }.getOrDefault(connectorActivity)
            if (errors.isNotEmpty()) {
                connectorNotice = errors.distinct().joinToString(" ")
            }
            connectorBusy = false
        }
    }
    var copiedMessageId by remember { mutableStateOf<String?>(null) }
    var pendingSaveImageUrl by remember { mutableStateOf<String?>(null) }
    var pendingSaveHtml by remember { mutableStateOf<String?>(null) }

    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.onPickUris(listOf(uri))
        }
    }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.onPickUris(uris)
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.startVoiceInput()
        } else {
            viewModel.onMicrophonePermissionDenied()
        }
    }

    var pendingCameraUri by remember { mutableStateOf<android.net.Uri?>(null) }
    var pendingCameraFile by remember { mutableStateOf<File?>(null) }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { saved ->
        val uri = pendingCameraUri
        val file = pendingCameraFile
        pendingCameraUri = null
        pendingCameraFile = null
        if (saved && uri != null) {
            viewModel.onPickUris(listOf(uri))
        } else {
            file?.delete()
        }
    }

    fun launchCameraCapture() {
        runCatching {
            val dir = File(context.cacheDir, "images").apply { mkdirs() }
            val photoFile = File(dir, "capture_${System.currentTimeMillis()}.jpg")
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", photoFile)
            pendingCameraFile = photoFile
            pendingCameraUri = uri
            takePictureLauncher.launch(uri)
        }.onFailure {
            pendingCameraFile?.delete()
            pendingCameraFile = null
            pendingCameraUri = null
            viewModel.onCameraUnavailable()
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            launchCameraCapture()
        } else {
            viewModel.onCameraPermissionDenied()
        }
    }

    fun requestCameraCapture() {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            launchCameraCapture()
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            viewModel.exportChatsToUri(uri)
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importChatsFromUri(uri)
        }
    }

    val savePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("image/jpeg")
    ) { uri ->
        val url = pendingSaveImageUrl
        pendingSaveImageUrl = null
        if (uri != null && url != null) {
            viewModel.saveDataUrlImageToUri(url, uri)
        }
    }

    val saveHtmlLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/html")
    ) { uri ->
        val html = pendingSaveHtml
        pendingSaveHtml = null
        if (uri != null && html != null) {
            viewModel.saveHtmlToUri(html, uri)
        }
    }

    fun requestVoiceInput() {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            viewModel.startVoiceInput()
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .drawBehind {
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(palette.accent.copy(alpha = 0.22f), Color.Transparent),
                        center = Offset(size.width * 0.85f, 0f),
                        radius = size.maxDimension * 0.7f
                    )
                )
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(palette.limeGlow.copy(alpha = 0.14f), Color.Transparent),
                        center = Offset(0f, size.height),
                        radius = size.maxDimension * 0.6f
                    )
                )
            }
    ) {
        CompositionLocalProvider(
            LocalOpenYouTube provides { url -> youtubeUrl = url },
            LocalOpenBrowser provides { url -> browserUrl = url }
        ) {
        val isWide = maxWidth >= 840.dp

        if (isWide) {
            Row(modifier = Modifier.fillMaxSize()) {
                SidebarContent(
                    threads = state.visibleThreads,
                    activeId = state.activeId,
                    query = state.query,
                    confirmDeleteId = state.confirmDeleteId,
                    onQueryChange = viewModel::setQuery,
                    onOpenThread = viewModel::openThread,
                    onNewChat = viewModel::newChat,
                    onDeleteThread = viewModel::removeThread,
                    onTogglePinThread = viewModel::togglePinThread,
                    onOpenSettings = { settingsOpen = true },
                    userDisplayName = userDisplayName,
                    userEmail = userEmail,
                    modifier = Modifier.width(288.dp)
                )
                VerticalDivider(color = palette.line)
                StudioMainPane(
                    state = state,
                    showMenuButton = false,
                    copiedMessageId = copiedMessageId,
                    onOpenDrawer = {},
                    onOpenBrowser = { browserUrl = BROWSER_HOME_URL },
                    onOpenYouTube = { youtubeUrl = YOUTUBE_HOME_URL },
                    onOpenLocalFolder = { localFolderOpen = true },
                    onOpenConnectors = { connectorsOpen = true },
                    onOpenSettings = { settingsOpen = true },
                    onNewChat = viewModel::newChat,
                    onModeChange = viewModel::setMode,
                    onToggleLiveWeb = viewModel::toggleLiveWeb,
                    onToggleVoiceLoop = viewModel::toggleVoiceLoop,
                    onCycleResponseSpeed = viewModel::cycleResponseSpeed,
                    onDismissMemoryNotice = viewModel::dismissMemoryNotice,
                    onDraftChange = viewModel::setDraft,
                    onPickPhoto = {
                        photoPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    onTakePhoto = ::requestCameraCapture,
                    onPickFiles = {
                        filePicker.launch(arrayOf("*/*"))
                    },
                    onRemoveImage = viewModel::removePendingImage,
                    onRemoveFiles = viewModel::removePendingFiles,
                    onCancelEdit = viewModel::cancelEdit,
                    onStartOrStopVoice = ::requestVoiceInput,
                    onCancelVoice = viewModel::cancelVoice,
                    onSubmit = { viewModel.submit() },
                    onFollowUpClick = { prompt -> viewModel.submit(textOverride = prompt) },
                    onStopAll = viewModel::stopAll,
                    onCopy = { id, text ->
                        clipboard.setText(AnnotatedString(text))
                        copiedMessageId = id
                        scope.launch {
                            delay(1200)
                            if (copiedMessageId == id) copiedMessageId = null
                        }
                    },
                    onToggleSpeak = viewModel::toggleSpeak,
                    onEdit = viewModel::startEditMessage,
                    onRetry = viewModel::retry,
                    onToggleAppExpand = viewModel::toggleAppExpanded,
                    onOpenFullscreenApp = { viewModel.openFullscreenApp(it) },
                    onDownloadHtml = { html ->
                        pendingSaveHtml = html
                        saveHtmlLauncher.launch("molysai-app.html")
                    },
                    onSavePicture = { url ->
                        pendingSaveImageUrl = url
                        val ext = if (url.startsWith("data:image/png", ignoreCase = true)) "png" else "jpg"
                        savePictureLauncher.launch("molysai-picture.$ext")
                    },
                    onSharePicture = { url ->
                        viewModel.createShareImageIntent(url)?.let { shareIntent ->
                            context.startActivity(Intent.createChooser(shareIntent, "Share picture"))
                        }
                    },
                    onOpenFullscreenImage = { viewModel.openFullscreenImage(it) },
                    modifier = Modifier.weight(1f)
                )
            }
        } else {
            BackHandler(enabled = drawerState.isOpen) {
                scope.launch { drawerState.close() }
            }
            ModalNavigationDrawer(
                drawerState = drawerState,
                drawerContent = {
                    ModalDrawerSheet(
                        drawerContainerColor = palette.background,
                        drawerContentColor = palette.foreground,
                        windowInsets = WindowInsets(0, 0, 0, 0),
                        modifier = Modifier.width(304.dp)
                    ) {
                        SidebarContent(
                            threads = state.visibleThreads,
                            activeId = state.activeId,
                            query = state.query,
                            confirmDeleteId = state.confirmDeleteId,
                            onQueryChange = viewModel::setQuery,
                            onOpenThread = { id ->
                                viewModel.openThread(id)
                                scope.launch { drawerState.close() }
                            },
                            onNewChat = {
                                viewModel.newChat()
                                scope.launch { drawerState.close() }
                            },
                            onDeleteThread = viewModel::removeThread,
                            onTogglePinThread = viewModel::togglePinThread,
                            onOpenSettings = {
                                scope.launch { drawerState.close() }
                                settingsOpen = true
                            },
                            onCloseDrawer = {
                                scope.launch { drawerState.close() }
                            },
                            userDisplayName = userDisplayName,
                            userEmail = userEmail,
                            modifier = Modifier.fillMaxHeight()
                        )
                    }
                }
            ) {
                StudioMainPane(
                    state = state,
                    showMenuButton = true,
                    copiedMessageId = copiedMessageId,
                    onOpenDrawer = { scope.launch { drawerState.open() } },
                    onOpenBrowser = { browserUrl = BROWSER_HOME_URL },
                    onOpenYouTube = { youtubeUrl = YOUTUBE_HOME_URL },
                    onOpenLocalFolder = { localFolderOpen = true },
                    onOpenConnectors = { connectorsOpen = true },
                    onOpenSettings = { settingsOpen = true },
                    onNewChat = viewModel::newChat,
                    onModeChange = viewModel::setMode,
                    onToggleLiveWeb = viewModel::toggleLiveWeb,
                    onToggleVoiceLoop = viewModel::toggleVoiceLoop,
                    onCycleResponseSpeed = viewModel::cycleResponseSpeed,
                    onDismissMemoryNotice = viewModel::dismissMemoryNotice,
                    onDraftChange = viewModel::setDraft,
                    onPickPhoto = {
                        photoPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    onTakePhoto = ::requestCameraCapture,
                    onPickFiles = {
                        filePicker.launch(arrayOf("*/*"))
                    },
                    onRemoveImage = viewModel::removePendingImage,
                    onRemoveFiles = viewModel::removePendingFiles,
                    onCancelEdit = viewModel::cancelEdit,
                    onStartOrStopVoice = ::requestVoiceInput,
                    onCancelVoice = viewModel::cancelVoice,
                    onSubmit = { viewModel.submit() },
                    onFollowUpClick = { prompt -> viewModel.submit(textOverride = prompt) },
                    onStopAll = viewModel::stopAll,
                    onCopy = { id, text ->
                        clipboard.setText(AnnotatedString(text))
                        copiedMessageId = id
                        scope.launch {
                            delay(1200)
                            if (copiedMessageId == id) copiedMessageId = null
                        }
                    },
                    onToggleSpeak = viewModel::toggleSpeak,
                    onEdit = viewModel::startEditMessage,
                    onRetry = viewModel::retry,
                    onToggleAppExpand = viewModel::toggleAppExpanded,
                    onOpenFullscreenApp = { viewModel.openFullscreenApp(it) },
                    onDownloadHtml = { html ->
                        pendingSaveHtml = html
                        saveHtmlLauncher.launch("molysai-app.html")
                    },
                    onSavePicture = { url ->
                        pendingSaveImageUrl = url
                        val ext = if (url.startsWith("data:image/png", ignoreCase = true)) "png" else "jpg"
                        savePictureLauncher.launch("molysai-picture.$ext")
                    },
                    onSharePicture = { url ->
                        viewModel.createShareImageIntent(url)?.let { shareIntent ->
                            context.startActivity(Intent.createChooser(shareIntent, "Share picture"))
                        }
                    },
                    onOpenFullscreenImage = { viewModel.openFullscreenImage(it) },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
        }
    }

    youtubeUrl?.let { targetUrl ->
        YouTubeDialog(
            initialUrl = targetUrl,
            onDismiss = { youtubeUrl = null }
        )
    }

    browserUrl?.let { targetUrl ->
        BrowserDialog(
            initialUrl = targetUrl,
            onAskAiAboutPage = { url ->
                browserUrl = null
                viewModel.askAboutUrl(url)
            },
            onDismiss = { browserUrl = null }
        )
    }

    if (settingsOpen) {
        SettingsDialog(
            settings = state.settings,
            cloudflareConfigured = state.cloudflareConfigured,
            userDisplayName = userDisplayName,
            userEmail = userEmail,
            busy = state.busy,
            attaching = state.attaching,
            listening = state.listening,
            confirmClear = state.confirmClear,
            transferNotice = state.transferNotice,
            isPreviewingVoice = state.speakingId == VoiceController.VOICE_PREVIEW_ID,
            onAiProviderSelected = viewModel::updateAiProvider,
            onResponseSpeedSelected = viewModel::updateResponseSpeed,
            onCustomInstructionsChanged = viewModel::updateCustomInstructions,
            memories = state.memories,
            onMemoryEnabledChanged = viewModel::updateMemoryEnabled,
            onAddMemory = viewModel::addMemory,
            onRemoveMemory = viewModel::removeMemory,
            onClearMemories = viewModel::clearMemories,
            onVoiceSelected = viewModel::updateVoice,
            onPreviewVoice = viewModel::previewVoice,
            onSpeakRepliesChanged = viewModel::updateSpeakReplies,
            onOpenConnectors = {
                settingsOpen = false
                connectorsOpen = true
            },
            onExportChats = {
                exportBackupLauncher.launch(viewModel.defaultBackupFilename())
            },
            onImportChats = {
                importBackupLauncher.launch(arrayOf("application/json", "*/*"))
            },
            onClearAll = {
                val wasConfirmed = state.confirmClear
                viewModel.clearAllConversations()
                if (wasConfirmed) settingsOpen = false
            },
            onSignOut = {
                settingsOpen = false
                viewModel.stopAll()
                onSignOut()
            },
            onDismiss = {
                if (state.speakingId == VoiceController.VOICE_PREVIEW_ID) {
                    viewModel.stopSpeaking()
                }
                viewModel.resetConfirmClear()
                viewModel.clearTransferNotice()
                settingsOpen = false
            }
        )
    }

    if (connectorsOpen) {
        ConnectorsDialog(
            onDismiss = { connectorsOpen = false },
            githubLogin = githubLogin,
            busy = connectorBusy,
            notice = connectorNotice,
            onGitHubConnect = {
                scope.launch {
                    connectorBusy = true
                    connectorNotice = null
                    try {
                        val authorizationUrl = githubRepository.start()
                        context.startActivity(
                            Intent(Intent.ACTION_VIEW, android.net.Uri.parse(authorizationUrl))
                        )
                        connectorNotice = "Complete GitHub authorization in your browser. Then close and reopen Connectors to refresh the status."
                    } catch (error: Exception) {
                        connectorNotice = error.message ?: "Could not start GitHub connection."
                    } finally {
                        connectorBusy = false
                    }
                }
            },
            driveConnected = googleDriveConnected,
            githubReadEnabled = githubReadEnabled,
            githubWriteEnabled = githubWriteEnabled,
            onGitHubReadChange = { enabled ->
                scope.launch {
                    connectorBusy = true
                    connectorNotice = "Saving GitHub read permission…"
                    try {
                        personalConnectRepository.updatePermissions("github", ConnectorPermissions(read = enabled, write = githubWriteEnabled))
                        githubReadEnabled = enabled
                        connectorNotice = "GitHub read permission updated."
                        connectorActivity = runCatching { personalConnectRepository.activity() }.getOrDefault(connectorActivity)
                    } catch (error: Exception) { connectorNotice = error.message ?: "Could not update GitHub permissions." }
                    finally { connectorBusy = false }
                }
            },
            onGitHubWriteChange = { enabled ->
                scope.launch {
                    connectorBusy = true
                    connectorNotice = if (enabled) "Enabling GitHub changes…" else "Disabling GitHub changes…"
                    try {
                        personalConnectRepository.updatePermissions("github", ConnectorPermissions(read = githubReadEnabled, write = enabled))
                        githubWriteEnabled = enabled
                        connectorNotice = if (enabled) "GitHub writes enabled. MolysAI will still ask before changes." else "GitHub writes disabled."
                        connectorActivity = runCatching { personalConnectRepository.activity() }.getOrDefault(connectorActivity)
                    } catch (error: Exception) { connectorNotice = error.message ?: "Could not update GitHub permissions." }
                    finally { connectorBusy = false }
                }
            },
            webReadEnabled = webReadEnabled,
            webSearchEnabled = webSearchEnabled,
            onWebReadChange = { enabled ->
                scope.launch {
                    connectorBusy = true
                    try {
                        personalConnectRepository.updatePermissions("web", ConnectorPermissions(read = enabled, search = webSearchEnabled))
                        webReadEnabled = enabled
                        connectorNotice = if (enabled) "Public webpage reading enabled." else "Public webpage reading disabled."
                        connectorActivity = runCatching { personalConnectRepository.activity() }.getOrDefault(connectorActivity)
                    } catch (error: Exception) { connectorNotice = error.message ?: "Could not update Public Web permissions." }
                    finally { connectorBusy = false }
                }
            },
            onWebSearchChange = { enabled ->
                scope.launch {
                    connectorBusy = true
                    try {
                        personalConnectRepository.updatePermissions("web", ConnectorPermissions(read = webReadEnabled, search = enabled))
                        webSearchEnabled = enabled
                        connectorNotice = if (enabled) "Public web search enabled." else "Public web search disabled."
                        connectorActivity = runCatching { personalConnectRepository.activity() }.getOrDefault(connectorActivity)
                    } catch (error: Exception) { connectorNotice = error.message ?: "Could not update Public Web permissions." }
                    finally { connectorBusy = false }
                }
            },
            onGoogleDriveConnect = {
                scope.launch {
                    connectorBusy = true
                    connectorNotice = null
                    try {
                        val authorizationUrl = googleDriveRepository.start()
                        context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(authorizationUrl)))
                        connectorNotice = "Complete Google consent in your browser, then return to MolysAI and reopen Connectors."
                    } catch (error: Exception) {
                        connectorNotice = error.message ?: "Could not start Google Drive connection."
                    } finally {
                        connectorBusy = false
                    }
                }
            },
            onGoogleDriveDisconnect = {
                scope.launch {
                    connectorBusy = true
                    connectorNotice = null
                    try {
                        googleDriveRepository.disconnect()
                        googleDriveConnected = false
                        connectorNotice = "Google Drive disconnected."
                    } catch (error: Exception) {
                        connectorNotice = error.message ?: "Could not disconnect Google Drive."
                    } finally {
                        connectorBusy = false
                    }
                }
            },
            onGitHubDisconnect = {
                scope.launch {
                    connectorBusy = true
                    connectorNotice = null
                    try {
                        githubRepository.disconnect()
                        githubLogin = null
                        connectorNotice = "GitHub disconnected."
                    } catch (error: Exception) {
                        connectorNotice = error.message ?: "Could not disconnect GitHub."
                    } finally {
                        connectorBusy = false
                    }
                }
            },
            driveReadEnabled = driveReadEnabled,
            driveWriteEnabled = driveWriteEnabled,
            driveDeleteEnabled = driveDeleteEnabled,
            onDriveReadChange = { enabled ->
                scope.launch {
                    connectorBusy = true
                    try {
                        personalConnectRepository.updatePermissions(
                            "google_drive",
                            ConnectorPermissions(read = enabled, write = driveWriteEnabled, delete = driveDeleteEnabled)
                        )
                        driveReadEnabled = enabled
                        connectorNotice = "Google Drive read permission updated."
                        connectorActivity = runCatching { personalConnectRepository.activity() }.getOrDefault(connectorActivity)
                    } catch (error: Exception) {
                        connectorNotice = error.message ?: "Could not update Google Drive permissions."
                    } finally {
                        connectorBusy = false
                    }
                }
            },
            onDriveChangesToggle = { enabled ->
                scope.launch {
                    connectorBusy = true
                    try {
                        personalConnectRepository.updatePermissions(
                            "google_drive",
                            ConnectorPermissions(read = driveReadEnabled, write = enabled, delete = enabled)
                        )
                        driveWriteEnabled = enabled
                        driveDeleteEnabled = enabled
                        connectorNotice = if (enabled) "Google Drive changes enabled. Each change still asks first." else "Google Drive changes disabled."
                        connectorActivity = runCatching { personalConnectRepository.activity() }.getOrDefault(connectorActivity)
                    } catch (error: Exception) {
                        connectorNotice = error.message ?: "Could not update Google Drive permissions."
                    } finally {
                        connectorBusy = false
                    }
                }
            },
            onBrowseGitHubRepos = {
                connectorsOpen = false
                githubBrowserOpen = true
            },
            onBrowseGoogleDriveFiles = {
                connectorsOpen = false
                driveBrowserOpen = true
            },
            onOpenBrowser = {
                connectorsOpen = false
                browserUrl = BROWSER_HOME_URL
            },
            onOpenLocalFolder = {
                connectorsOpen = false
                localFolderOpen = true
            },
            onOpenBuildStudio = {
                connectorsOpen = false
                buildStudioOpen = true
            },
            activity = connectorActivity
        )
    }

    if (driveBrowserOpen) {
        GoogleDriveDialog(
            repository = googleDriveRepository,
            canRead = driveReadEnabled,
            canWrite = driveWriteEnabled,
            canDelete = driveDeleteEnabled,
            onEnableChanges = {
                personalConnectRepository.updatePermissions(
                    "google_drive",
                    ConnectorPermissions(read = driveReadEnabled, write = true, delete = true)
                )
                driveWriteEnabled = true
                driveDeleteEnabled = true
                connectorNotice = "Google Drive changes enabled. Each change still asks first."
                connectorActivity = runCatching { personalConnectRepository.activity() }.getOrDefault(connectorActivity)
            },
            onAskAiAboutFile = { fileName, content ->
                driveBrowserOpen = false
                viewModel.askAboutSnippet("Google Drive/$fileName", content)
            },
            onDismiss = { driveBrowserOpen = false }
        )
    }

    if (localFolderOpen) {
        ApprovedFolderDialog(
            onAskAiAboutFile = { fileName, content ->
                localFolderOpen = false
                viewModel.askAboutSnippet(fileName, content)
            },
            onDismiss = { localFolderOpen = false }
        )
    }

    if (githubBrowserOpen) {
        GitHubRepoDialog(
            repository = githubRepository,
            canRead = githubReadEnabled,
            canWrite = githubWriteEnabled,
            onEnableWrite = {
                personalConnectRepository.updatePermissions(
                    "github",
                    ConnectorPermissions(read = githubReadEnabled, write = true)
                )
                githubWriteEnabled = true
                connectorNotice = "GitHub writes enabled. MolysAI will still ask before changes."
                connectorActivity = runCatching { personalConnectRepository.activity() }
                    .getOrDefault(connectorActivity)
            },
            onAskAiAboutFile = { repoFullName, path, content ->
                githubBrowserOpen = false
                viewModel.askAboutSnippet("$repoFullName/$path", content)
            },
            onOpenBuildStudio = {
                githubBrowserOpen = false
                buildStudioOpen = true
            },
            onDismiss = { githubBrowserOpen = false }
        )
    }

    if (buildStudioOpen) {
        BuildStudioDialog(
            onAskAiAboutFile = { name, content ->
                buildStudioOpen = false
                viewModel.askAboutSnippet(name, content)
            },
            onDismiss = { buildStudioOpen = false }
        )
    }

    state.fullscreenAppHtml?.let { html ->
        Dialog(
            onDismissRequest = { viewModel.openFullscreenApp(null) },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                color = palette.background,
                modifier = Modifier.fillMaxSize()
            ) {
                Column(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(R.string.app_preview_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.foreground
                        )
                        IconButton(
                            onClick = { viewModel.openFullscreenApp(null) },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = stringResource(R.string.close),
                                tint = palette.foreground
                            )
                        }
                    }
                    SandboxWebPreview(
                        html = html,
                        fillMax = true,
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }
        }
    }

    state.fullscreenImageUrl?.let { url ->
        Dialog(
            onDismissRequest = { viewModel.openFullscreenImage(null) },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                color = Color.Black,
                modifier = Modifier.fillMaxSize()
            ) {
                Box(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
                    DataUrlOrRemoteImage(
                        imageUrl = url,
                        contentDescription = stringResource(R.string.generated_picture_desc),
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp)
                    )
                    IconButton(
                        onClick = { viewModel.openFullscreenImage(null) },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(12.dp)
                            .minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.close),
                            tint = Color.White
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StudioMainPane(
    state: StudioUiState,
    showMenuButton: Boolean,
    copiedMessageId: String?,
    onOpenDrawer: () -> Unit,
    onOpenBrowser: () -> Unit,
    onOpenYouTube: () -> Unit,
    onOpenLocalFolder: () -> Unit,
    onOpenConnectors: () -> Unit,
    onOpenSettings: () -> Unit,
    onNewChat: () -> Unit,
    onModeChange: (ChatMode) -> Unit,
    onToggleLiveWeb: () -> Unit,
    onToggleVoiceLoop: () -> Unit,
    onCycleResponseSpeed: () -> Unit,
    onDismissMemoryNotice: () -> Unit,
    onDraftChange: (String) -> Unit,
    onPickPhoto: () -> Unit,
    onTakePhoto: () -> Unit,
    onPickFiles: () -> Unit,
    onRemoveImage: () -> Unit,
    onRemoveFiles: () -> Unit,
    onCancelEdit: () -> Unit,
    onStartOrStopVoice: () -> Unit,
    onCancelVoice: () -> Unit,
    onSubmit: () -> Unit,
    onFollowUpClick: (String) -> Unit,
    onStopAll: () -> Unit,
    onCopy: (String, String) -> Unit,
    onToggleSpeak: (String, String) -> Unit,
    onEdit: (com.example.model.ChatMessage, Int) -> Unit,
    onRetry: () -> Unit,
    onToggleAppExpand: (String) -> Unit,
    onOpenFullscreenApp: (String) -> Unit,
    onDownloadHtml: (String) -> Unit,
    onSavePicture: (String) -> Unit,
    onSharePicture: (String) -> Unit,
    onOpenFullscreenImage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalMolysPalette.current
    val listState = rememberLazyListState()
    val messages = state.activeThread?.messages.orEmpty()
    val showEmpty = messages.isEmpty()

    LaunchedEffect(messages.size, state.workingText, state.busy) {
        if (messages.isNotEmpty()) {
            val target = if (state.busy) messages.size else messages.lastIndex
            listState.animateScrollToItem(target.coerceAtLeast(0))
        }
    }

    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            Column(modifier = Modifier.statusBarsPadding()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (showMenuButton) {
                        IconButton(
                            onClick = onOpenDrawer,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("open_drawer_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Menu,
                                contentDescription = stringResource(R.string.show_navigation),
                                tint = palette.foreground
                            )
                        }
                        MolysMark(size = 28.dp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontFamily = NewsreaderFontFamily,
                                fontWeight = FontWeight.Medium
                            ),
                            color = palette.foreground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    var toolsMenuOpen by remember { mutableStateOf(false) }
                    Box {
                        IconButton(
                            onClick = { toolsMenuOpen = true },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("topbar_tools_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Apps,
                                contentDescription = stringResource(R.string.tools_menu),
                                tint = palette.muted
                            )
                        }
                        DropdownMenu(
                            expanded = toolsMenuOpen,
                            onDismissRequest = { toolsMenuOpen = false },
                            modifier = Modifier.background(palette.card2)
                        ) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.tools_browser), color = palette.foreground) },
                                leadingIcon = {
                                    Icon(Icons.Outlined.Public, contentDescription = null, tint = palette.muted)
                                },
                                onClick = {
                                    toolsMenuOpen = false
                                    onOpenBrowser()
                                },
                                modifier = Modifier.testTag("tools_browser_item")
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.tools_youtube), color = palette.foreground) },
                                leadingIcon = {
                                    Icon(Icons.Outlined.SmartDisplay, contentDescription = null, tint = palette.muted)
                                },
                                onClick = {
                                    toolsMenuOpen = false
                                    onOpenYouTube()
                                },
                                modifier = Modifier.testTag("tools_youtube_item")
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.tools_local_folder), color = palette.foreground) },
                                leadingIcon = {
                                    Icon(Icons.Outlined.FolderOpen, contentDescription = null, tint = palette.muted)
                                },
                                onClick = {
                                    toolsMenuOpen = false
                                    onOpenLocalFolder()
                                },
                                modifier = Modifier.testTag("tools_local_folder_item")
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.tools_connectors), color = palette.foreground) },
                                leadingIcon = {
                                    Icon(Icons.Outlined.Link, contentDescription = null, tint = palette.muted)
                                },
                                onClick = {
                                    toolsMenuOpen = false
                                    onOpenConnectors()
                                },
                                modifier = Modifier.testTag("tools_connectors_item")
                            )
                        }
                    }
                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("topbar_settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Settings,
                            contentDescription = stringResource(R.string.settings_title),
                            tint = palette.muted
                        )
                    }
                }
                HorizontalDivider(color = palette.line)
            }
        },
        bottomBar = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                val memoryNotice = state.memoryNotice
                if (!memoryNotice.isNullOrBlank()) {
                    Row(
                        modifier = Modifier
                            .widthIn(max = 768.dp)
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.accent.copy(alpha = 0.14f))
                            .border(1.dp, palette.accent.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                            .padding(start = 12.dp, end = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = memoryNotice,
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.foreground,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).padding(vertical = 8.dp)
                        )
                        IconButton(
                            onClick = onDismissMemoryNotice,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("dismiss_memory_notice_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = stringResource(R.string.memory_notice_dismiss),
                                tint = palette.muted,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
                ComposerBar(
                    mode = state.mode,
                    draft = state.draft,
                    draftRevision = state.draftRevision,
                    pendingImage = state.pendingImage,
                    pendingFiles = state.pendingFiles,
                    busy = state.busy,
                    attaching = state.attaching,
                    listening = state.listening,
                    editing = state.editId != null,
                    error = state.error,
                    onModeChange = onModeChange,
                    onDraftChange = onDraftChange,
                    onPickPhoto = onPickPhoto,
                    onTakePhoto = onTakePhoto,
                    onPickFiles = onPickFiles,
                    onRemoveImage = onRemoveImage,
                    onRemoveFiles = onRemoveFiles,
                    onCancelEdit = onCancelEdit,
                    onStartOrStopVoice = onStartOrStopVoice,
                    onCancelVoice = onCancelVoice,
                    onSubmit = onSubmit,
                    onStopAll = onStopAll,
                    liveWebEnabled = state.liveWebEnabled,
                    onToggleLiveWeb = onToggleLiveWeb,
                    voiceLoopEnabled = state.voiceLoopEnabled,
                    onToggleVoiceLoop = onToggleVoiceLoop,
                    responseSpeed = state.settings.responseSpeed,
                    onCycleResponseSpeed = onCycleResponseSpeed,
                    modifier = Modifier.widthIn(max = 768.dp)
                )
            }
        },
        modifier = modifier
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            if (showEmpty) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 768.dp)
                        .padding(horizontal = 20.dp, vertical = 24.dp),
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.labelLarge,
                        color = palette.faint
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.empty_headline),
                        style = MaterialTheme.typography.displayLarge,
                        color = palette.foreground
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = if (state.mode == ChatMode.APP) {
                            stringResource(R.string.empty_subtitle_app)
                        } else {
                            stringResource(R.string.empty_subtitle_default)
                        },
                        style = MaterialTheme.typography.bodyLarge,
                        color = palette.muted
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 768.dp)
                ) {
                    itemsIndexed(messages, key = { _, msg -> msg.id }) { index, msg ->
                        MessageListItem(
                            message = msg,
                            isLast = index == messages.lastIndex,
                            isCopied = copiedMessageId == msg.id,
                            isSpeaking = state.speakingId == msg.id,
                            isAppExpanded = msg.id in state.expandedApps,
                            phoneAction = state.phoneActionsByMessageId[msg.id],
                            suggestions = state.suggestionsByMessageId[msg.id].orEmpty(),
                            onFollowUpClick = onFollowUpClick,
                            onCopy = { text -> onCopy(msg.id, text) },
                            onToggleSpeak = { onToggleSpeak(msg.id, msg.content) },
                            onEdit = { onEdit(msg, index) },
                            onRetry = onRetry,
                            onToggleAppExpand = { onToggleAppExpand(msg.id) },
                            onOpenFullscreenApp = onOpenFullscreenApp,
                            onDownloadHtml = onDownloadHtml,
                            onSavePicture = onSavePicture,
                            onSharePicture = onSharePicture,
                            onOpenFullscreenImage = onOpenFullscreenImage
                        )
                    }

                    if (state.busy) {
                        item(key = "working_stream") {
                            if (state.workingText.isNotBlank() &&
                                state.busyMode != ChatMode.APP &&
                                state.workingText != "Working"
                            ) {
                                MarkdownText(source = state.workingText)
                            } else {
                                val thinkingLabel = when (state.busyMode) {
                                    ChatMode.APP -> "Building app…"
                                    else -> "Thinking…"
                                }
                                ThinkingBox(label = thinkingLabel)
                            }
                        }
                    }
                }
            }
        }
    }
}
