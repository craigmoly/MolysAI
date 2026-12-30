package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.AccountTree
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.connectors.GitHubBuildWorkflowTemplate
import com.example.connectors.GitHubConnectorRepository
import com.example.connectors.GitHubContentResult
import com.example.connectors.GitHubEntry
import com.example.connectors.GitHubRepository
import com.example.connectors.GitHubWorkflow
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalMolysPalette
import kotlinx.coroutines.launch

private sealed interface PendingGitHubMutation {
    data class CreateBranch(
        val repo: GitHubRepository,
        val branch: String,
        val base: String
    ) : PendingGitHubMutation

    data class CommitFile(
        val repo: GitHubRepository,
        val branch: String,
        val path: String,
        val message: String,
        val content: String,
        val sha: String?
    ) : PendingGitHubMutation

    data class OpenPullRequest(
        val repo: GitHubRepository,
        val head: String,
        val base: String,
        val title: String,
        val body: String
    ) : PendingGitHubMutation

    data class TriggerBuild(
        val repo: GitHubRepository,
        val workflow: GitHubWorkflow,
        val ref: String
    ) : PendingGitHubMutation
}

private enum class GitHubDraftSheet { BRANCH, COMMIT, PR }

private enum class GitHubRepoTab { BROWSE, FILE, BUILD }

@Composable
fun GitHubRepoDialog(
    repository: GitHubConnectorRepository,
    canRead: Boolean,
    canWrite: Boolean,
    onEnableWrite: (suspend () -> Unit)? = null,
    onAskAiAboutFile: ((repoFullName: String, path: String, content: String) -> Unit)? = null,
    onOpenBuildStudio: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val palette = LocalMolysPalette.current
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current

    var repos by remember { mutableStateOf<List<GitHubRepository>>(emptyList()) }
    var loadingRepos by remember { mutableStateOf(false) }
    var refreshTrigger by remember { mutableIntStateOf(0) }
    var selectedRepo by remember { mutableStateOf<GitHubRepository?>(null) }
    var repoTab by remember { mutableStateOf(GitHubRepoTab.BROWSE) }

    var currentDirPath by remember { mutableStateOf("") }
    var dirEntries by remember { mutableStateOf<List<GitHubEntry>>(emptyList()) }
    var loadingDir by remember { mutableStateOf(false) }
    var dirRefreshTrigger by remember { mutableIntStateOf(0) }
    var buildRefreshTrigger by remember { mutableIntStateOf(0) }

    var branchField by remember { mutableStateOf(TextFieldValue("")) }
    var pathField by remember { mutableStateOf(TextFieldValue("")) }
    var editorField by remember { mutableStateOf(TextFieldValue("")) }
    var loadedPath by remember { mutableStateOf<String?>(null) }
    var loadedSha by remember { mutableStateOf<String?>(null) }

    var busy by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var lastPrUrl by remember { mutableStateOf<String?>(null) }

    var activeDraftSheet by remember { mutableStateOf<GitHubDraftSheet?>(null) }
    var pendingMutation by remember { mutableStateOf<PendingGitHubMutation?>(null) }
    var confirmEnableWrite by remember { mutableStateOf(false) }

    LaunchedEffect(canRead, refreshTrigger) {
        if (!canRead) {
            repos = emptyList()
            return@LaunchedEffect
        }
        loadingRepos = true
        errorMessage = null
        try {
            repos = repository.repositories()
        } catch (e: Exception) {
            errorMessage = e.message ?: "Could not load repositories."
        } finally {
            loadingRepos = false
        }
    }

    LaunchedEffect(selectedRepo, currentDirPath, dirRefreshTrigger, canRead) {
        val repo = selectedRepo ?: return@LaunchedEffect
        if (!canRead) {
            dirEntries = emptyList()
            return@LaunchedEffect
        }
        val branch = branchField.text.trim().ifBlank { repo.defaultBranch.ifBlank { "main" } }
        loadingDir = true
        errorMessage = null
        try {
            when (val result = repository.listContents(repo.owner, repo.name, branch, currentDirPath)) {
                is GitHubContentResult.Directory -> dirEntries = result.entries
                is GitHubContentResult.File -> {
                    loadedPath = result.file.path
                    loadedSha = result.file.sha
                    pathField = TextFieldValue(result.file.path)
                    editorField = TextFieldValue(result.file.text)
                    repoTab = GitHubRepoTab.FILE
                }
                is GitHubContentResult.Other -> {
                    dirEntries = emptyList()
                    errorMessage = "Cannot browse this item (${result.type.ifBlank { "unknown" }})."
                }
            }
        } catch (e: Exception) {
            errorMessage = e.message ?: "Could not load folder contents."
            dirEntries = emptyList()
        } finally {
            loadingDir = false
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        BackHandler {
            when {
                selectedRepo != null && (repoTab == GitHubRepoTab.FILE || repoTab == GitHubRepoTab.BUILD) -> {
                    repoTab = GitHubRepoTab.BROWSE
                }
                selectedRepo != null && currentDirPath.isNotEmpty() -> {
                    currentDirPath = currentDirPath.substringBeforeLast('/', "")
                }
                selectedRepo != null -> {
                    selectedRepo = null
                    currentDirPath = ""
                    dirEntries = emptyList()
                    errorMessage = null
                    statusMessage = null
                }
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
                    if (selectedRepo != null) {
                        IconButton(
                            onClick = {
                                when {
                                    repoTab == GitHubRepoTab.FILE || repoTab == GitHubRepoTab.BUILD -> repoTab = GitHubRepoTab.BROWSE
                                    currentDirPath.isNotEmpty() -> currentDirPath = currentDirPath.substringBeforeLast('/', "")
                                    else -> {
                                        selectedRepo = null
                                        currentDirPath = ""
                                        dirEntries = emptyList()
                                        errorMessage = null
                                        statusMessage = null
                                    }
                                }
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("github_back_to_repos_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.github_browser_back),
                                tint = palette.foreground
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f).padding(horizontal = 4.dp)) {
                        Text(
                            text = selectedRepo?.fullName ?: stringResource(R.string.github_browser_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.foreground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (selectedRepo != null) {
                            Text(
                                text = if (canWrite) "Read & Write (approval required)" else "Read-only",
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.muted,
                                maxLines = 1
                            )
                        }
                    }
                    if (canRead && (selectedRepo == null || repoTab == GitHubRepoTab.BROWSE || repoTab == GitHubRepoTab.BUILD)) {
                        IconButton(
                            onClick = {
                                when {
                                    selectedRepo == null -> refreshTrigger++
                                    repoTab == GitHubRepoTab.BUILD -> buildRefreshTrigger++
                                    else -> dirRefreshTrigger++
                                }
                            },
                            enabled = !loadingRepos && !loadingDir && !busy,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("github_refresh_repos_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = stringResource(R.string.github_browser_refresh),
                                tint = palette.muted
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("github_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.close),
                            tint = palette.foreground
                        )
                    }
                }
                HorizontalDivider(color = palette.line)

                if (!errorMessage.isNullOrBlank()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(palette.danger.copy(alpha = 0.14f))
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = errorMessage.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.danger,
                            modifier = Modifier.weight(1f)
                        )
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
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = statusMessage.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.foreground,
                            modifier = Modifier.weight(1f)
                        )
                        val prUrl = lastPrUrl
                        if (!prUrl.isNullOrBlank()) {
                            IconButton(
                                onClick = {
                                    clipboard.setText(AnnotatedString(prUrl))
                                    statusMessage = "Pull request URL copied."
                                },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.ContentCopy,
                                    contentDescription = stringResource(R.string.copy),
                                    tint = palette.accent,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                if (!canRead) {
                    Box(
                        modifier = Modifier.fillMaxSize().padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(R.string.github_browser_read_disabled),
                            style = MaterialTheme.typography.bodyLarge,
                            color = palette.muted
                        )
                    }
                } else if (selectedRepo == null) {
                    if (loadingRepos) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = palette.accent)
                        }
                    } else if (repos.isEmpty()) {
                        Box(
                            modifier = Modifier.fillMaxSize().padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = stringResource(R.string.github_browser_empty),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = palette.muted
                                )
                                Spacer(Modifier.height(12.dp))
                                OutlinedButton(
                                    onClick = { refreshTrigger++ },
                                    modifier = Modifier.height(48.dp)
                                ) { Text(stringResource(R.string.github_browser_refresh)) }
                            }
                        }
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(repos, key = { it.fullName }) { repo ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(palette.card)
                                        .border(1.dp, palette.line, RoundedCornerShape(12.dp))
                                        .clickable {
                                            selectedRepo = repo
                                            repoTab = GitHubRepoTab.BROWSE
                                            currentDirPath = ""
                                            dirEntries = emptyList()
                                            branchField = TextFieldValue(repo.defaultBranch.ifBlank { "main" })
                                            pathField = TextFieldValue("")
                                            editorField = TextFieldValue("")
                                            loadedPath = null
                                            loadedSha = null
                                            errorMessage = null
                                            statusMessage = null
                                            lastPrUrl = null
                                        }
                                        .padding(14.dp)
                                        .testTag("github_repo_${repo.name}"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Icon(
                                        imageVector = if (repo.private) Icons.Outlined.Lock else Icons.Outlined.Public,
                                        contentDescription = if (repo.private) "Private repository" else "Public repository",
                                        tint = if (repo.private) palette.accent else palette.muted,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = repo.fullName,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = palette.foreground,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "Default branch: ${repo.defaultBranch.ifBlank { "main" }}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = palette.muted
                                        )
                                    }
                                    Text(
                                        text = if (repo.private) "Private" else "Public",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = palette.muted
                                    )
                                }
                            }
                        }
                    }
                } else {
                    val repo = selectedRepo!!
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(12.dp),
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
                            GitHubRepoTab.entries.forEach { tab ->
                                val selected = repoTab == tab
                                val label = when (tab) {
                                    GitHubRepoTab.BROWSE -> stringResource(R.string.github_browser_browse_tab)
                                    GitHubRepoTab.FILE -> stringResource(R.string.github_browser_file_tab)
                                    GitHubRepoTab.BUILD -> stringResource(R.string.github_browser_build_tab)
                                }
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .clip(RoundedCornerShape(9.dp))
                                        .background(if (selected) palette.accent else androidx.compose.ui.graphics.Color.Transparent)
                                        .clickable { repoTab = tab }
                                        .testTag("github_tab_${tab.name.lowercase()}"),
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

                        when (repoTab) {
                            GitHubRepoTab.BROWSE -> {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                TextButton(
                                    onClick = { currentDirPath = "" },
                                    modifier = Modifier.height(48.dp).testTag("github_crumb_root")
                                ) {
                                    Text(
                                        text = stringResource(R.string.github_browser_root),
                                        color = if (currentDirPath.isEmpty()) palette.foreground else palette.accent
                                    )
                                }
                                val parts = currentDirPath.split('/').filter { it.isNotEmpty() }
                                parts.forEachIndexed { idx, part ->
                                    Text("/", color = palette.muted, style = MaterialTheme.typography.bodySmall)
                                    val target = parts.take(idx + 1).joinToString("/")
                                    TextButton(
                                        onClick = { currentDirPath = target },
                                        modifier = Modifier.height(48.dp)
                                    ) {
                                        Text(
                                            text = part,
                                            color = if (idx == parts.lastIndex) palette.foreground else palette.accent
                                        )
                                    }
                                }
                            }

                            if (loadingDir || busy) {
                                Box(
                                    modifier = Modifier.weight(1f).fillMaxWidth(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(color = palette.accent)
                                }
                            } else if (dirEntries.isEmpty()) {
                                Box(
                                    modifier = Modifier.weight(1f).fillMaxWidth().padding(24.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = stringResource(R.string.github_browser_empty_folder),
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = palette.muted
                                    )
                                }
                            } else {
                                LazyColumn(
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f).fillMaxWidth()
                                ) {
                                    items(dirEntries, key = { it.path }) { entry ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(palette.card)
                                                .border(1.dp, palette.line, RoundedCornerShape(12.dp))
                                                .clickable {
                                                    if (entry.isDirectory) {
                                                        currentDirPath = entry.path
                                                    } else {
                                                        val branch = branchField.text.trim().ifBlank { repo.defaultBranch.ifBlank { "main" } }
                                                        scope.launch {
                                                            busy = true
                                                            errorMessage = null
                                                            statusMessage = null
                                                            try {
                                                                val file = repository.readFile(repo.owner, repo.name, branch, entry.path)
                                                                loadedPath = file.path.ifBlank { entry.path }
                                                                loadedSha = file.sha
                                                                pathField = TextFieldValue(loadedPath.orEmpty())
                                                                editorField = TextFieldValue(file.text)
                                                                statusMessage = "Loaded ${loadedPath} (${file.text.length} chars)"
                                                                repoTab = GitHubRepoTab.FILE
                                                            } catch (e: Exception) {
                                                                errorMessage = e.message ?: "Could not load file."
                                                            } finally {
                                                                busy = false
                                                            }
                                                        }
                                                    }
                                                }
                                                .padding(horizontal = 12.dp, vertical = 12.dp)
                                                .testTag("github_entry_${entry.name}"),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (entry.isDirectory) Icons.Outlined.Folder else Icons.Outlined.Description,
                                                contentDescription = if (entry.isDirectory) "Folder" else "File",
                                                tint = if (entry.isDirectory) palette.accent else palette.muted,
                                                modifier = Modifier.size(20.dp)
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = entry.name,
                                                    style = MaterialTheme.typography.bodyMedium.copy(
                                                        fontWeight = if (entry.isDirectory) FontWeight.Medium else FontWeight.Normal
                                                    ),
                                                    color = palette.foreground,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                if (!entry.isDirectory && entry.size > 0L) {
                                                    Text(
                                                        text = formatGitHubSize(entry.size),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = palette.muted
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            }
                            GitHubRepoTab.FILE -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = branchField,
                                    onValueChange = { branchField = it },
                                    label = { Text("Branch") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .weight(0.42f)
                                        .testTag("github_branch_input")
                                )
                                OutlinedTextField(
                                    value = pathField,
                                    onValueChange = { pathField = it },
                                    label = { Text("File path") },
                                    placeholder = { Text("README.md") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .weight(0.58f)
                                        .testTag("github_path_input")
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = {
                                        val branch = branchField.text.trim()
                                        val path = pathField.text.trim().trimStart('/')
                                        if (branch.isEmpty() || path.isEmpty()) {
                                            errorMessage = "Enter both a branch and a file path."
                                            return@Button
                                        }
                                        scope.launch {
                                            busy = true
                                            errorMessage = null
                                            statusMessage = null
                                            try {
                                                when (val result = repository.listContents(repo.owner, repo.name, branch, path)) {
                                                    is GitHubContentResult.Directory -> {
                                                        currentDirPath = path
                                                        dirEntries = result.entries
                                                        repoTab = GitHubRepoTab.BROWSE
                                                    }
                                                    is GitHubContentResult.File -> {
                                                        val file = result.file
                                                        loadedPath = file.path.ifBlank { path }
                                                        loadedSha = file.sha
                                                        editorField = TextFieldValue(file.text)
                                                        statusMessage = "Loaded ${loadedPath} (${file.text.length} chars)"
                                                    }
                                                    is GitHubContentResult.Other -> {
                                                        errorMessage = "Cannot preview this item (${result.type.ifBlank { "unknown" }})."
                                                    }
                                                }
                                            } catch (e: Exception) {
                                                errorMessage = e.message ?: "Could not load file."
                                            } finally {
                                                busy = false
                                            }
                                        }
                                    },
                                    enabled = !busy,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = palette.accent,
                                        contentColor = palette.accentForeground
                                    ),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("github_load_file_button")
                                ) {
                                    Icon(Icons.Outlined.Description, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(if (busy) "Loading…" else stringResource(R.string.github_browser_load_file))
                                }
                                if (onAskAiAboutFile != null && editorField.text.isNotBlank()) {
                                    IconButton(
                                        onClick = {
                                            val label = loadedPath ?: pathField.text.trim().ifBlank { "file" }
                                            onAskAiAboutFile(repo.fullName, label, editorField.text)
                                        },
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("github_ask_ai_file_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.ChatBubbleOutline,
                                            contentDescription = stringResource(R.string.github_ask_ai_file),
                                            tint = palette.accent
                                        )
                                    }
                                }
                                Text(
                                    text = loadedSha?.let { "SHA ${it.take(7)}" } ?: "Unsaved / new",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.muted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(palette.card)
                                    .border(1.dp, palette.line, RoundedCornerShape(12.dp))
                                    .verticalScroll(rememberScrollState())
                                    .horizontalScroll(rememberScrollState())
                                    .padding(12.dp)
                            ) {
                                BasicTextField(
                                    value = editorField,
                                    onValueChange = { if (canWrite) editorField = it },
                                    readOnly = !canWrite,
                                    textStyle = TextStyle(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 13.sp,
                                        lineHeight = 20.sp,
                                        color = palette.foreground
                                    ),
                                    cursorBrush = SolidColor(palette.accent),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("github_file_editor"),
                                    decorationBox = { inner ->
                                        if (editorField.text.isEmpty()) {
                                            Text(
                                                text = if (canWrite) {
                                                    "Select a file in Browse, or type content to create a new file."
                                                } else {
                                                    "Select a file in Browse or load a path above to inspect it."
                                                },
                                                style = TextStyle(
                                                    fontFamily = JetBrainsMonoFontFamily,
                                                    fontSize = 13.sp,
                                                    color = palette.muted
                                                )
                                            )
                                        }
                                        inner()
                                    }
                                )
                            }
                            }
                            GitHubRepoTab.BUILD -> {
                                GitHubBuildTab(
                                    repo = repo,
                                    branch = branchField.text,
                                    repository = repository,
                                    canWrite = canWrite,
                                    onRequestEnableWrite = onEnableWrite?.let { { confirmEnableWrite = true } },
                                    onRequestSetupWorkflow = {
                                        val targetBranch = branchField.text.trim().ifBlank { repo.defaultBranch.ifBlank { "main" } }
                                        pendingMutation = PendingGitHubMutation.CommitFile(
                                            repo = repo,
                                            branch = targetBranch,
                                            path = GitHubBuildWorkflowTemplate.WORKFLOW_PATH,
                                            message = "Add Android APK GitHub Actions workflow",
                                            content = GitHubBuildWorkflowTemplate.YAML_CONTENT,
                                            sha = null
                                        )
                                    },
                                    onRequestTriggerBuild = { workflow, ref ->
                                        pendingMutation = PendingGitHubMutation.TriggerBuild(repo, workflow, ref)
                                    },
                                    onOpenBuildStudio = onOpenBuildStudio,
                                    refreshSignal = buildRefreshTrigger,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth()
                                )
                            }
                        }

                        if (repoTab != GitHubRepoTab.BUILD) {
                        if (canWrite) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { activeDraftSheet = GitHubDraftSheet.BRANCH },
                                    enabled = !busy,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, palette.line),
                                    contentPadding = PaddingValues(horizontal = 10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("github_new_branch_button")
                                ) {
                                    Icon(Icons.Outlined.AccountTree, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Branch", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                OutlinedButton(
                                    onClick = {
                                        val path = pathField.text.trim().trimStart('/')
                                        val branch = branchField.text.trim()
                                        if (path.isEmpty() || branch.isEmpty()) {
                                            errorMessage = "Enter a branch and file path before committing."
                                        } else {
                                            activeDraftSheet = GitHubDraftSheet.COMMIT
                                        }
                                    },
                                    enabled = !busy,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.6f)),
                                    contentPadding = PaddingValues(horizontal = 10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("github_commit_button")
                                ) {
                                    Icon(Icons.Outlined.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Commit", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                OutlinedButton(
                                    onClick = { activeDraftSheet = GitHubDraftSheet.PR },
                                    enabled = !busy,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, palette.line),
                                    contentPadding = PaddingValues(horizontal = 10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("github_open_pr_button")
                                ) {
                                    Text("Open PR", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        } else {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 2.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.github_browser_readonly_note),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.muted,
                                    modifier = Modifier.weight(1f)
                                )
                                if (onEnableWrite != null) {
                                    Button(
                                        onClick = { confirmEnableWrite = true },
                                        enabled = !busy,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = palette.accent,
                                            contentColor = palette.accentForeground
                                        ),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("github_enable_changes_button")
                                    ) {
                                        Text("Enable changes", maxLines = 1)
                                    }
                                }
                            }
                        }
                        }
                    }
                }
            }
        }
    }

    if (confirmEnableWrite) {
        AlertDialog(
            onDismissRequest = { confirmEnableWrite = false },
            containerColor = palette.card,
            title = { Text("Enable GitHub changes?", color = palette.foreground) },
            text = {
                Text(
                    "Allow MolysAI to create branches, commit files, open pull requests, and trigger GitHub Actions builds on your connected GitHub account. Every individual change will still ask for your confirmation first.",
                    color = palette.muted
                )
            },
            dismissButton = {
                TextButton(onClick = { confirmEnableWrite = false }) {
                    Text(stringResource(R.string.cancel), color = palette.muted)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmEnableWrite = false
                        val action = onEnableWrite ?: return@Button
                        scope.launch {
                            busy = true
                            errorMessage = null
                            statusMessage = null
                            try {
                                action()
                                statusMessage = "GitHub changes enabled. Each change still asks first."
                            } catch (e: Exception) {
                                errorMessage = e.message ?: "Could not enable GitHub changes."
                            } finally {
                                busy = false
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.accent,
                        contentColor = palette.accentForeground
                    ),
                    modifier = Modifier.testTag("github_confirm_enable_changes_button")
                ) {
                    Text("Enable")
                }
            }
        )
    }

    val repoForSheet = selectedRepo
    if (repoForSheet != null && activeDraftSheet != null) {
        GitHubActionDraftDialog(
            sheet = activeDraftSheet!!,
            repo = repoForSheet,
            currentBranch = branchField.text.trim().ifBlank { repoForSheet.defaultBranch },
            currentPath = pathField.text.trim().trimStart('/'),
            onDismiss = { activeDraftSheet = null },
            onReviewBranch = { newBranch, base ->
                activeDraftSheet = null
                pendingMutation = PendingGitHubMutation.CreateBranch(repoForSheet, newBranch, base)
            },
            onReviewCommit = { message ->
                activeDraftSheet = null
                val path = pathField.text.trim().trimStart('/')
                val sha = if (loadedPath == path) loadedSha else null
                pendingMutation = PendingGitHubMutation.CommitFile(
                    repo = repoForSheet,
                    branch = branchField.text.trim(),
                    path = path,
                    message = message,
                    content = editorField.text,
                    sha = sha
                )
            },
            onReviewPullRequest = { head, base, title, body ->
                activeDraftSheet = null
                pendingMutation = PendingGitHubMutation.OpenPullRequest(
                    repo = repoForSheet,
                    head = head,
                    base = base,
                    title = title,
                    body = body
                )
            }
        )
    }

    pendingMutation?.let { mutation ->
        val (title, summary) = when (mutation) {
            is PendingGitHubMutation.CreateBranch ->
                "Confirm new branch" to
                    "Create branch '${mutation.branch}' from '${mutation.base}' in ${mutation.repo.fullName}?"
            is PendingGitHubMutation.CommitFile -> {
                val action = if (mutation.sha.isNullOrBlank()) "Create" else "Update"
                "Confirm GitHub commit" to
                    "$action '${mutation.path}' on branch '${mutation.branch}' in ${mutation.repo.fullName}?\n\nMessage: ${mutation.message}\nSize: ${mutation.content.length} chars"
            }
            is PendingGitHubMutation.OpenPullRequest ->
                "Confirm pull request" to
                    "Open pull request '${mutation.title}' in ${mutation.repo.fullName}?\n\n${mutation.head} → ${mutation.base}"
            is PendingGitHubMutation.TriggerBuild ->
                "Confirm APK build" to
                    "Trigger workflow '${mutation.workflow.name}' on branch '${mutation.ref}' in ${mutation.repo.fullName}?"
        }
        AlertDialog(
            onDismissRequest = { pendingMutation = null },
            containerColor = palette.card,
            title = { Text(title, color = palette.foreground) },
            text = { Text(summary, color = palette.muted) },
            dismissButton = {
                TextButton(
                    onClick = { pendingMutation = null },
                    modifier = Modifier.testTag("github_confirm_cancel_button")
                ) {
                    Text(stringResource(R.string.cancel), color = palette.muted)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingMutation = null
                        scope.launch {
                            busy = true
                            errorMessage = null
                            statusMessage = null
                            try {
                                when (mutation) {
                                    is PendingGitHubMutation.CreateBranch -> {
                                        repository.createBranch(
                                            mutation.repo.owner,
                                            mutation.repo.name,
                                            mutation.branch,
                                            mutation.base
                                        )
                                        branchField = TextFieldValue(mutation.branch)
                                        statusMessage = "Created and switched to branch '${mutation.branch}'."
                                    }
                                    is PendingGitHubMutation.CommitFile -> {
                                        val nextSha = repository.writeFile(
                                            owner = mutation.repo.owner,
                                            repo = mutation.repo.name,
                                            branch = mutation.branch,
                                            path = mutation.path,
                                            message = mutation.message,
                                            content = mutation.content,
                                            sha = mutation.sha
                                        )
                                        loadedPath = mutation.path
                                        loadedSha = nextSha
                                        if (mutation.path.equals(GitHubBuildWorkflowTemplate.WORKFLOW_PATH, ignoreCase = true) ||
                                            mutation.path.startsWith(".github/workflows/", ignoreCase = true)
                                        ) {
                                            buildRefreshTrigger++
                                        }
                                        statusMessage = "Committed ${mutation.path} (${nextSha.take(7)})."
                                    }
                                    is PendingGitHubMutation.OpenPullRequest -> {
                                        val prUrl = repository.createPullRequest(
                                            owner = mutation.repo.owner,
                                            repo = mutation.repo.name,
                                            head = mutation.head,
                                            base = mutation.base,
                                            title = mutation.title,
                                            body = mutation.body
                                        )
                                        lastPrUrl = prUrl
                                        statusMessage = "Pull request created: $prUrl"
                                    }
                                    is PendingGitHubMutation.TriggerBuild -> {
                                        val wfRef = mutation.workflow.path.substringAfterLast('/').ifBlank {
                                            mutation.workflow.id.toString()
                                        }
                                        repository.dispatchWorkflow(
                                            owner = mutation.repo.owner,
                                            repo = mutation.repo.name,
                                            workflow = wfRef,
                                            ref = mutation.ref
                                        )
                                        buildRefreshTrigger++
                                        statusMessage = "Build triggered on '${mutation.ref}'. Refresh in a few seconds to track progress."
                                    }
                                }
                            } catch (e: Exception) {
                                errorMessage = e.message ?: "GitHub action failed."
                            } finally {
                                busy = false
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.accent,
                        contentColor = palette.accentForeground
                    ),
                    modifier = Modifier.testTag("github_confirm_execute_button")
                ) {
                    Text("Confirm")
                }
            }
        )
    }
}

@Composable
private fun GitHubActionDraftDialog(
    sheet: GitHubDraftSheet,
    repo: GitHubRepository,
    currentBranch: String,
    currentPath: String,
    onDismiss: () -> Unit,
    onReviewBranch: (String, String) -> Unit,
    onReviewCommit: (String) -> Unit,
    onReviewPullRequest: (String, String, String, String) -> Unit
) {
    val palette = LocalMolysPalette.current
    var field1 by remember {
        mutableStateOf(
            TextFieldValue(
                when (sheet) {
                    GitHubDraftSheet.BRANCH -> ""
                    GitHubDraftSheet.COMMIT -> if (currentPath.isNotBlank()) "Update $currentPath" else "Update file"
                    GitHubDraftSheet.PR -> currentBranch
                }
            )
        )
    }
    var field2 by remember {
        mutableStateOf(
            TextFieldValue(
                when (sheet) {
                    GitHubDraftSheet.BRANCH -> currentBranch
                    GitHubDraftSheet.COMMIT -> ""
                    GitHubDraftSheet.PR -> repo.defaultBranch.ifBlank { "main" }
                }
            )
        )
    }
    var field3 by remember { mutableStateOf(TextFieldValue("")) }
    var field4 by remember { mutableStateOf(TextFieldValue("")) }

    val canSubmit = when (sheet) {
        GitHubDraftSheet.BRANCH -> field1.text.trim().isNotEmpty() && field2.text.trim().isNotEmpty()
        GitHubDraftSheet.COMMIT -> field1.text.trim().isNotEmpty()
        GitHubDraftSheet.PR -> field1.text.trim().isNotEmpty() && field2.text.trim().isNotEmpty() && field3.text.trim().isNotEmpty()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.card,
        title = {
            Text(
                text = when (sheet) {
                    GitHubDraftSheet.BRANCH -> "Create branch"
                    GitHubDraftSheet.COMMIT -> "Commit file"
                    GitHubDraftSheet.PR -> "Open pull request"
                },
                color = palette.foreground
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when (sheet) {
                    GitHubDraftSheet.BRANCH -> {
                        OutlinedTextField(
                            value = field1,
                            onValueChange = { field1 = it },
                            label = { Text("New branch name") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = field2,
                            onValueChange = { field2 = it },
                            label = { Text("Base branch") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    GitHubDraftSheet.COMMIT -> {
                        Text(
                            text = "Branch: $currentBranch\nPath: $currentPath",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.muted
                        )
                        OutlinedTextField(
                            value = field1,
                            onValueChange = { field1 = it },
                            label = { Text("Commit message") },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    GitHubDraftSheet.PR -> {
                        OutlinedTextField(
                            value = field1,
                            onValueChange = { field1 = it },
                            label = { Text("Head branch") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = field2,
                            onValueChange = { field2 = it },
                            label = { Text("Base branch") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = field3,
                            onValueChange = { field3 = it },
                            label = { Text("Title") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = field4,
                            onValueChange = { field4 = it },
                            label = { Text("Description (optional)") },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel), color = palette.muted)
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    when (sheet) {
                        GitHubDraftSheet.BRANCH -> onReviewBranch(field1.text.trim(), field2.text.trim())
                        GitHubDraftSheet.COMMIT -> onReviewCommit(field1.text.trim())
                        GitHubDraftSheet.PR -> onReviewPullRequest(
                            field1.text.trim(),
                            field2.text.trim(),
                            field3.text.trim(),
                            field4.text.trim()
                        )
                    }
                },
                enabled = canSubmit,
                colors = ButtonDefaults.buttonColors(
                    containerColor = palette.accent,
                    contentColor = palette.accentForeground
                )
            ) {
                Text("Review & confirm")
            }
        }
    )
}

private fun formatGitHubSize(bytes: Long): String = when {
    bytes < 1024L -> "$bytes B"
    bytes < 1024L * 1024L -> "${"%.1f".format(bytes / 1024.0)} KB"
    else -> "${"%.1f".format(bytes / (1024.0 * 1024.0))} MB"
}
