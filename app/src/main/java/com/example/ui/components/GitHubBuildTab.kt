package com.example.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.Android
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.HourglassTop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.connectors.GitHubBuildWorkflowTemplate
import com.example.connectors.GitHubConnectorRepository
import com.example.connectors.GitHubLatestRelease
import com.example.connectors.GitHubRepository
import com.example.connectors.GitHubWorkflow
import com.example.connectors.GitHubWorkflowRun
import com.example.ui.theme.LocalMolysPalette

@Composable
fun GitHubBuildTab(
    repo: GitHubRepository,
    branch: String,
    repository: GitHubConnectorRepository,
    canWrite: Boolean,
    onRequestEnableWrite: (() -> Unit)?,
    onRequestSetupWorkflow: () -> Unit,
    onRequestTriggerBuild: (workflow: GitHubWorkflow, ref: String) -> Unit,
    onOpenBuildStudio: (() -> Unit)? = null,
    refreshSignal: Int = 0,
    modifier: Modifier = Modifier
) {
    val palette = LocalMolysPalette.current
    val context = LocalContext.current

    var loading by remember { mutableStateOf(false) }
    var localRefresh by remember { mutableIntStateOf(0) }
    var workflows by remember { mutableStateOf<List<GitHubWorkflow>>(emptyList()) }
    var runs by remember { mutableStateOf<List<GitHubWorkflowRun>>(emptyList()) }
    var latestRelease by remember { mutableStateOf<GitHubLatestRelease?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var routesMissing by remember { mutableStateOf(false) }

    val activeBranch = branch.trim().ifBlank { repo.defaultBranch.ifBlank { "main" } }
    val selectedWorkflow = remember(workflows) {
        workflows.firstOrNull { it.path.endsWith("release-apk.yml", ignoreCase = true) }
            ?: workflows.firstOrNull { it.path.endsWith("build-apk.yml", ignoreCase = true) }
            ?: workflows.firstOrNull {
                "apk" in it.name.lowercase() || "android" in it.name.lowercase()
            }
            ?: workflows.firstOrNull()
    }

    LaunchedEffect(repo.fullName, localRefresh, refreshSignal) {
        loading = true
        errorMessage = null
        routesMissing = false
        val errors = mutableListOf<String>()

        runCatching { repository.workflows(repo.owner, repo.name) }
            .onSuccess { workflows = it }
            .onFailure { e ->
                val msg = e.message.orEmpty()
                if ("doesn't have the GitHub routes yet" in msg || "HTTP 404" in msg || "Not found" in msg) {
                    routesMissing = true
                } else {
                    errors += msg.ifBlank { "Could not load workflows." }
                }
            }

        runCatching { repository.workflowRuns(repo.owner, repo.name, limit = 8) }
            .onSuccess { runs = it }
            .onFailure { e ->
                val msg = e.message.orEmpty()
                if ("doesn't have the GitHub routes yet" in msg || "HTTP 404" in msg || "Not found" in msg) {
                    routesMissing = true
                } else if (errors.isEmpty()) {
                    errors += msg.ifBlank { "Could not load recent builds." }
                }
            }

        runCatching { repository.latestRelease(repo.owner, repo.name) }
            .onSuccess { latestRelease = it }
            .onFailure { /* optional */ }

        if (errors.isNotEmpty()) {
            errorMessage = errors.distinct().joinToString(" ")
        }
        loading = false
    }

    fun openUrl(url: String) {
        if (!url.startsWith("https://", ignoreCase = true)) return
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier.fillMaxSize()
    ) {
        item(key = "build_header_card") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.card)
                    .border(1.dp, palette.line, RoundedCornerShape(14.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Build,
                        contentDescription = null,
                        tint = palette.accent,
                        modifier = Modifier.size(22.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.github_build_card_title),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                            color = palette.foreground
                        )
                        Text(
                            text = "Branch: $activeBranch",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.muted
                        )
                    }
                    IconButton(
                        onClick = { localRefresh++ },
                        enabled = !loading,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("github_build_refresh_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = stringResource(R.string.github_build_refresh),
                            tint = palette.muted
                        )
                    }
                }

                if (routesMissing) {
                    Text(
                        text = stringResource(R.string.github_build_worker_update_needed),
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.danger
                    )
                    OutlinedButton(
                        onClick = { openUrl("https://github.com/${repo.fullName}/actions") },
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("github_open_actions_fallback_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.github_build_open_actions))
                    }
                } else if (!errorMessage.isNullOrBlank()) {
                    Text(
                        text = errorMessage.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.danger
                    )
                }

                if (!routesMissing) {
                    if (selectedWorkflow != null) {
                        Text(
                            text = "Workflow: ${selectedWorkflow.name} (${selectedWorkflow.path.ifBlank { "id ${selectedWorkflow.id}" }})",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.muted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Button(
                            onClick = {
                                if (canWrite) {
                                    onRequestTriggerBuild(selectedWorkflow, activeBranch)
                                } else {
                                    onRequestEnableWrite?.invoke()
                                }
                            },
                            enabled = !loading,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = palette.accent,
                                contentColor = palette.accentForeground
                            ),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("github_trigger_build_button")
                        ) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (canWrite) {
                                    stringResource(R.string.github_build_start_apk)
                                } else {
                                    stringResource(R.string.github_build_enable_to_run)
                                },
                                maxLines = 1
                            )
                        }
                    } else if (!loading) {
                        Text(
                            text = stringResource(R.string.github_build_no_workflow_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.muted
                        )
                        Button(
                            onClick = {
                                if (canWrite) {
                                    onRequestSetupWorkflow()
                                } else {
                                    onRequestEnableWrite?.invoke()
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = palette.accent,
                                contentColor = palette.accentForeground
                            ),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("github_setup_workflow_button")
                        ) {
                            Icon(Icons.Outlined.Android, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (canWrite) {
                                    stringResource(R.string.github_build_add_workflow)
                                } else {
                                    stringResource(R.string.github_build_enable_to_setup)
                                },
                                maxLines = 1
                            )
                        }
                        Text(
                            text = "Adds ${GitHubBuildWorkflowTemplate.WORKFLOW_PATH} with JDK 21, SDK 36, Gradle debug APK build, and GitHub Release publishing.",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.faint
                        )
                    }
                }

                if (onOpenBuildStudio != null) {
                    OutlinedButton(
                        onClick = onOpenBuildStudio,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, palette.line),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("github_open_molys_build_studio_button")
                    ) {
                        Icon(Icons.Outlined.Build, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.build_studio_open_from_github), maxLines = 1)
                    }
                }
            }
        }

        val release = latestRelease
        val apkAssets = release?.assets?.filter { it.isApk }.orEmpty()
        if (release != null && apkAssets.isNotEmpty()) {
            item(key = "latest_apks_card") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.accent.copy(alpha = 0.08f))
                        .border(1.dp, palette.accent.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Android,
                            contentDescription = null,
                            tint = palette.accent,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "${release.name} (${release.tagName})",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                            color = palette.foreground,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    apkAssets.forEach { asset ->
                        Surface(
                            color = palette.card,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, palette.line),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { openUrl(asset.downloadUrl) }
                                .testTag("github_download_apk_${asset.name}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Download,
                                    contentDescription = null,
                                    tint = palette.accent,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = asset.name,
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                    color = palette.foreground,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = formatApkSize(asset.size),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.muted
                                )
                            }
                        }
                    }
                }
            }
        }

        if (loading && runs.isEmpty()) {
            item(key = "build_loading") {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 28.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = palette.accent)
                }
            }
        } else if (runs.isNotEmpty()) {
            item(key = "runs_header") {
                Text(
                    text = stringResource(R.string.github_build_recent_runs),
                    style = MaterialTheme.typography.labelLarge,
                    color = palette.muted,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                )
            }
            items(runs, key = { it.id }) { run ->
                val isSuccess = run.conclusion.equals("success", ignoreCase = true)
                val isFailure = run.conclusion.equals("failure", ignoreCase = true)
                val badgeText = when {
                    isSuccess -> "Passed"
                    isFailure -> "Failed"
                    run.status.equals("in_progress", ignoreCase = true) -> "Building…"
                    run.status.equals("queued", ignoreCase = true) -> "Queued"
                    else -> (run.conclusion ?: run.status).replaceFirstChar { it.uppercase() }
                }
                val badgeColor = when {
                    isSuccess -> palette.accent
                    isFailure -> palette.danger
                    else -> palette.muted
                }
                val badgeIcon = when {
                    isSuccess -> Icons.Filled.CheckCircle
                    isFailure -> Icons.Filled.ErrorOutline
                    else -> Icons.Outlined.HourglassTop
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.card)
                        .border(1.dp, palette.line, RoundedCornerShape(12.dp))
                        .clickable { if (run.htmlUrl.isNotBlank()) openUrl(run.htmlUrl) }
                        .padding(12.dp)
                        .testTag("github_build_run_${run.id}"),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = badgeIcon,
                            contentDescription = badgeText,
                            tint = badgeColor,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = run.name,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                            color = palette.foreground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelSmall,
                            color = badgeColor
                        )
                    }
                    Text(
                        text = "${run.branch} · ${run.event} · ${run.createdAt.take(10)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.muted
                    )
                    if (!run.failedStep.isNullOrBlank()) {
                        Text(
                            text = "Failed step: ${run.failedStep}",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.danger,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (run.htmlUrl.isNotBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(top = 2.dp)
                        ) {
                            Text(
                                text = "Open in GitHub Actions",
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.accent
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                contentDescription = null,
                                tint = palette.accent,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun formatApkSize(bytes: Long): String = when {
    bytes <= 0L -> "APK"
    bytes < 1024L -> "$bytes B"
    bytes < 1024L * 1024L -> "${"%.1f".format(bytes / 1024.0)} KB"
    else -> "${"%.1f".format(bytes / (1024.0 * 1024.0))} MB"
}
