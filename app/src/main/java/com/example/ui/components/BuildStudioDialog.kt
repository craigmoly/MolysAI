package com.example.ui.components

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import com.example.R
import com.example.buildstudio.BuildRunnerClient
import com.example.buildstudio.BuildRunnerHealth
import com.example.buildstudio.BuildRunnerJob
import com.example.buildstudio.BuildRunnerTokenStore
import com.example.buildstudio.LocalWorkspaceEntry
import com.example.buildstudio.LocalWorkspaceManager
import com.example.buildstudio.LocalWorkspaceMeta
import com.example.data.SettingsRepository
import com.example.ui.theme.LocalMolysPalette
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

private enum class BuildStudioTab { REPOS, BUILD, SERVER }

@Composable
fun BuildStudioDialog(
    onAskAiAboutFile: ((name: String, content: String) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val palette = LocalMolysPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val workspaceManager = remember { LocalWorkspaceManager(context) }
    val runnerClient = remember { BuildRunnerClient(context) }
    val tokenStore = remember { BuildRunnerTokenStore(context) }
    val settingsRepo = remember { SettingsRepository(context) }
    val savedUrl by settingsRepo.buildRunnerUrl.collectAsState(initial = "")
    var savedToken by remember { mutableStateOf(tokenStore.getToken()) }

    var activeTab by remember { mutableStateOf(BuildStudioTab.REPOS) }
    var workspaces by remember { mutableStateOf<List<LocalWorkspaceMeta>>(emptyList()) }
    var selectedWorkspace by remember { mutableStateOf<LocalWorkspaceMeta?>(null) }
    var currentDirPath by remember { mutableStateOf("") }
    var dirEntries by remember { mutableStateOf<List<LocalWorkspaceEntry>>(emptyList()) }
    var editingFilePath by remember { mutableStateOf<String?>(null) }
    var editorText by remember { mutableStateOf("") }

    var cloneBusy by remember { mutableStateOf(false) }
    var cloneProgress by remember { mutableStateOf<String?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    var testingServer by remember { mutableStateOf(false) }
    var serverHealth by remember { mutableStateOf<BuildRunnerHealth?>(null) }
    var serverHealthError by remember { mutableStateOf<String?>(null) }

    var recentJobs by remember { mutableStateOf<List<BuildRunnerJob>>(emptyList()) }
    var activeJob by remember { mutableStateOf<BuildRunnerJob?>(null) }
    var liveLogs by remember { mutableStateOf("") }
    var logOffset by remember { mutableIntStateOf(0) }
    var buildBusy by remember { mutableStateOf(false) }
    var downloadedApk by remember { mutableStateOf<File?>(null) }
    var refreshTrigger by remember { mutableIntStateOf(0) }

    LaunchedEffect(refreshTrigger) {
        workspaces = workspaceManager.listWorkspaces()
    }

    LaunchedEffect(selectedWorkspace, currentDirPath) {
        val ws = selectedWorkspace ?: run {
            dirEntries = emptyList()
            return@LaunchedEffect
        }
        dirEntries = workspaceManager.listDirectory(ws.id, currentDirPath)
    }

    LaunchedEffect(savedUrl, savedToken, refreshTrigger) {
        if (savedUrl.isBlank()) {
            recentJobs = emptyList()
            return@LaunchedEffect
        }
        runCatching { runnerClient.listJobs(savedUrl, savedToken) }
            .onSuccess { list ->
                recentJobs = list
                if (activeJob == null) {
                    activeJob = list.firstOrNull { it.isActive } ?: list.firstOrNull()
                }
            }
    }

    LaunchedEffect(activeJob?.id, activeJob?.status, savedUrl, savedToken) {
        val job = activeJob ?: return@LaunchedEffect
        if (savedUrl.isBlank()) return@LaunchedEffect
        while (true) {
            runCatching {
                val chunk = runnerClient.getLogs(savedUrl, savedToken, job.id, logOffset)
                if (chunk.chunk.isNotEmpty()) {
                    liveLogs += chunk.chunk
                    logOffset = chunk.nextOffset
                }
                val updated = runnerClient.getJob(savedUrl, savedToken, job.id)
                activeJob = updated
                recentJobs = recentJobs.map { if (it.id == updated.id) updated else it }
                    .let { if (it.any { j -> j.id == updated.id }) it else listOf(updated) + it }
                updated
            }.onSuccess { updated ->
                if (!updated.isActive) return@LaunchedEffect
            }.onFailure {
                return@LaunchedEffect
            }
            delay(2_000L)
        }
    }

    fun selectJobForViewing(job: BuildRunnerJob) {
        if (activeJob?.id != job.id) {
            liveLogs = ""
            logOffset = 0
            downloadedApk = null
        }
        activeJob = job
        activeTab = BuildStudioTab.BUILD
    }

    fun openApkFile(file: File) {
        runCatching {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(intent, "Open or install APK")
            context.startActivity(chooser)
        }.onFailure { err ->
            errorMessage = err.message ?: "No app available to open this APK."
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        BackHandler {
            when {
                activeTab == BuildStudioTab.REPOS && editingFilePath != null -> editingFilePath = null
                activeTab == BuildStudioTab.REPOS && selectedWorkspace != null && currentDirPath.isNotEmpty() -> {
                    currentDirPath = currentDirPath.substringBeforeLast('/', "")
                }
                activeTab == BuildStudioTab.REPOS && selectedWorkspace != null -> {
                    selectedWorkspace = null
                    currentDirPath = ""
                }
                activeTab != BuildStudioTab.REPOS -> activeTab = BuildStudioTab.REPOS
                else -> onDismiss()
            }
        }

        Surface(
            color = palette.background,
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (activeTab == BuildStudioTab.REPOS && selectedWorkspace != null) {
                        IconButton(
                            onClick = {
                                when {
                                    editingFilePath != null -> editingFilePath = null
                                    currentDirPath.isNotEmpty() -> currentDirPath = currentDirPath.substringBeforeLast('/', "")
                                    else -> {
                                        selectedWorkspace = null
                                        currentDirPath = ""
                                    }
                                }
                            },
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("build_studio_back_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = palette.foreground)
                        }
                    }
                    Column(modifier = Modifier.weight(1f).padding(horizontal = 6.dp)) {
                        Text(
                            text = stringResource(R.string.build_studio_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.foreground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = stringResource(R.string.build_studio_subtitle),
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.muted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = { refreshTrigger++ },
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("build_studio_refresh_button")
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Refresh", tint = palette.muted)
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("build_studio_close_button")
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.close), tint = palette.foreground)
                    }
                }
                HorizontalDivider(color = palette.line)

                if (!errorMessage.isNullOrBlank()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(palette.danger.copy(alpha = 0.14f))
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(errorMessage.orEmpty(), style = MaterialTheme.typography.bodySmall, color = palette.danger, modifier = Modifier.weight(1f))
                        TextButton(onClick = { errorMessage = null }) {
                            Text(stringResource(R.string.close), color = palette.danger)
                        }
                    }
                }
                if (!statusMessage.isNullOrBlank()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(palette.accent.copy(alpha = 0.14f))
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(statusMessage.orEmpty(), style = MaterialTheme.typography.bodySmall, color = palette.foreground, modifier = Modifier.weight(1f))
                        TextButton(onClick = { statusMessage = null }) {
                            Text(stringResource(R.string.close), color = palette.accent)
                        }
                    }
                }

                Column(
                    modifier = Modifier.fillMaxSize().padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.card)
                            .border(1.dp, palette.line, RoundedCornerShape(12.dp))
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        BuildStudioTab.entries.forEach { tab ->
                            val selected = activeTab == tab
                            val label = when (tab) {
                                BuildStudioTab.REPOS -> stringResource(R.string.build_studio_tab_repos)
                                BuildStudioTab.BUILD -> stringResource(R.string.build_studio_tab_build)
                                BuildStudioTab.SERVER -> stringResource(R.string.build_studio_tab_server)
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(if (selected) palette.accent else Color.Transparent)
                                    .clickable { activeTab = tab }
                                    .testTag("build_studio_tab_${tab.name.lowercase()}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) palette.accentForeground else palette.muted
                                )
                            }
                        }
                    }

                    when (activeTab) {
                        BuildStudioTab.REPOS -> BuildStudioWorkspacePane(
                            workspaces = workspaces,
                            selectedWorkspace = selectedWorkspace,
                            currentDirPath = currentDirPath,
                            dirEntries = dirEntries,
                            editingFilePath = editingFilePath,
                            editorText = editorText,
                            cloneBusy = cloneBusy,
                            cloneProgress = cloneProgress,
                            onCloneRepo = { input, branch ->
                                val parsed = LocalWorkspaceManager.parseOwnerRepo(input)
                                if (parsed == null) {
                                    errorMessage = "Enter a valid GitHub repo like owner/repo or https://github.com/owner/repo."
                                    return@BuildStudioWorkspacePane
                                }
                                scope.launch {
                                    cloneBusy = true
                                    errorMessage = null
                                    statusMessage = null
                                    try {
                                        val meta = workspaceManager.cloneGitHubRepo(
                                            owner = parsed.first,
                                            repo = parsed.second,
                                            branch = branch.trim().ifBlank { "main" },
                                            onProgress = { cloneProgress = it }
                                        )
                                        workspaces = workspaceManager.listWorkspaces()
                                        selectedWorkspace = meta
                                        currentDirPath = ""
                                        statusMessage = "Cloned ${meta.fullName} locally (${meta.fileCount} files)."
                                    } catch (e: Exception) {
                                        errorMessage = e.message ?: "Could not clone repository."
                                    } finally {
                                        cloneBusy = false
                                        cloneProgress = null
                                    }
                                }
                            },
                            onOpenWorkspace = { ws ->
                                selectedWorkspace = ws
                                currentDirPath = ""
                                editingFilePath = null
                            },
                            onDeleteWorkspace = { ws ->
                                scope.launch {
                                    workspaceManager.deleteWorkspace(ws.id)
                                    if (selectedWorkspace?.id == ws.id) {
                                        selectedWorkspace = null
                                        currentDirPath = ""
                                        editingFilePath = null
                                    }
                                    workspaces = workspaceManager.listWorkspaces()
                                    statusMessage = "Deleted local copy of ${ws.fullName}."
                                }
                            },
                            onNavigateDir = { currentDirPath = it },
                            onOpenFile = { entry ->
                                val ws = selectedWorkspace ?: return@BuildStudioWorkspacePane
                                scope.launch {
                                    errorMessage = null
                                    runCatching { workspaceManager.readTextFile(ws.id, entry.relativePath) }
                                        .onSuccess { text ->
                                            editorText = text
                                            editingFilePath = entry.relativePath
                                        }
                                        .onFailure { errorMessage = it.message ?: "Could not open file." }
                                }
                            },
                            onEditorTextChange = { editorText = it },
                            onSaveFile = {
                                val ws = selectedWorkspace ?: return@BuildStudioWorkspacePane
                                val path = editingFilePath ?: return@BuildStudioWorkspacePane
                                scope.launch {
                                    runCatching { workspaceManager.writeTextFile(ws.id, path, editorText) }
                                        .onSuccess { statusMessage = "Saved $path locally." }
                                        .onFailure { errorMessage = it.message ?: "Could not save file." }
                                }
                            },
                            onBuildWorkspace = { ws ->
                                selectedWorkspace = ws
                                editingFilePath = null
                                activeTab = BuildStudioTab.BUILD
                            },
                            onAskAiAboutFile = onAskAiAboutFile,
                            modifier = Modifier.weight(1f).fillMaxWidth()
                        )

                        BuildStudioTab.BUILD -> BuildStudioBuildsPane(
                            serverConfigured = savedUrl.isNotBlank(),
                            workspaces = workspaces,
                            selectedWorkspace = selectedWorkspace,
                            activeJob = activeJob,
                            recentJobs = recentJobs,
                            liveLogs = liveLogs,
                            downloadedApk = downloadedApk,
                            busy = buildBusy,
                            onOpenServerTab = { activeTab = BuildStudioTab.SERVER },
                            onStartLocalBuild = { ws, variant ->
                                scope.launch {
                                    buildBusy = true
                                    errorMessage = null
                                    statusMessage = "Packing local workspace…"
                                    var zip: File? = null
                                    try {
                                        zip = workspaceManager.packWorkspaceZip(ws.id)
                                        statusMessage = "Uploading ${formatStudioSize(zip.length())} to build server…"
                                        val job = runnerClient.startWorkspaceUploadBuild(
                                            baseUrl = savedUrl,
                                            token = savedToken,
                                            workspaceName = ws.repo,
                                            branch = ws.branch,
                                            variant = variant,
                                            zipFile = zip
                                        )
                                        selectJobForViewing(job)
                                        recentJobs = listOf(job) + recentJobs.filterNot { it.id == job.id }
                                        statusMessage = "Build started on your MolysAI Build Server."
                                    } catch (e: Exception) {
                                        errorMessage = e.message ?: "Could not start local build."
                                    } finally {
                                        zip?.delete()
                                        buildBusy = false
                                    }
                                }
                            },
                            onStartRepoBuild = { repoUrl, branch, variant ->
                                scope.launch {
                                    buildBusy = true
                                    errorMessage = null
                                    statusMessage = null
                                    try {
                                        val job = runnerClient.startRepoBuild(
                                            baseUrl = savedUrl,
                                            token = savedToken,
                                            repoUrl = repoUrl,
                                            branch = branch,
                                            variant = variant
                                        )
                                        selectJobForViewing(job)
                                        recentJobs = listOf(job) + recentJobs.filterNot { it.id == job.id }
                                        statusMessage = "Build started on your MolysAI Build Server."
                                    } catch (e: Exception) {
                                        errorMessage = e.message ?: "Could not start build."
                                    } finally {
                                        buildBusy = false
                                    }
                                }
                            },
                            onSelectJob = ::selectJobForViewing,
                            onCancelJob = { job ->
                                scope.launch {
                                    runCatching { runnerClient.cancelJob(savedUrl, savedToken, job.id) }
                                        .onSuccess { updated ->
                                            activeJob = updated
                                            statusMessage = "Build cancellation requested."
                                        }
                                        .onFailure { errorMessage = it.message ?: "Could not cancel build." }
                                }
                            },
                            onDownloadApk = { job ->
                                scope.launch {
                                    buildBusy = true
                                    errorMessage = null
                                    try {
                                        val apk = runnerClient.downloadApk(savedUrl, savedToken, job)
                                        downloadedApk = apk
                                        statusMessage = "Saved ${apk.name}. Tap Open to save or install."
                                    } catch (e: Exception) {
                                        errorMessage = e.message ?: "Could not download APK."
                                    } finally {
                                        buildBusy = false
                                    }
                                }
                            },
                            onOpenApk = ::openApkFile,
                            modifier = Modifier.weight(1f).fillMaxWidth()
                        )

                        BuildStudioTab.SERVER -> BuildStudioServerPane(
                            initialUrl = savedUrl,
                            initialToken = savedToken,
                            testing = testingServer,
                            health = serverHealth,
                            healthError = serverHealthError,
                            onSave = { url, token ->
                                scope.launch {
                                    settingsRepo.setBuildRunnerUrl(url)
                                    tokenStore.setToken(token)
                                    savedToken = token.trim()
                                    statusMessage = "Build server settings saved securely."
                                    refreshTrigger++
                                }
                            },
                            onTest = { url, token ->
                                scope.launch {
                                    testingServer = true
                                    serverHealth = null
                                    serverHealthError = null
                                    runCatching {
                                        val health = runnerClient.checkHealth(url)
                                        if (health.authConfigured && token.trim().isNotEmpty()) {
                                            runnerClient.listJobs(url, token)
                                        }
                                        health
                                    }.onSuccess {
                                        serverHealth = it
                                    }.onFailure {
                                        serverHealthError = it.message ?: "Could not reach build server."
                                    }
                                    testingServer = false
                                }
                            },
                            modifier = Modifier.weight(1f).fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}
