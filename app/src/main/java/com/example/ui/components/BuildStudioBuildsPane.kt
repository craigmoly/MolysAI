package com.example.ui.components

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.Android
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.HourglassTop
import androidx.compose.material.icons.outlined.OpenInBrowser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.buildstudio.BuildRunnerJob
import com.example.buildstudio.LocalWorkspaceMeta
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalMolysPalette
import java.io.File

@Composable
fun BuildStudioBuildsPane(
    serverConfigured: Boolean,
    workspaces: List<LocalWorkspaceMeta>,
    selectedWorkspace: LocalWorkspaceMeta?,
    activeJob: BuildRunnerJob?,
    recentJobs: List<BuildRunnerJob>,
    liveLogs: String,
    downloadedApk: File?,
    busy: Boolean,
    onOpenServerTab: () -> Unit,
    onStartLocalBuild: (workspace: LocalWorkspaceMeta, variant: String) -> Unit,
    onStartRepoBuild: (repoUrl: String, branch: String, variant: String) -> Unit,
    onSelectJob: (BuildRunnerJob) -> Unit,
    onCancelJob: (BuildRunnerJob) -> Unit,
    onDownloadApk: (BuildRunnerJob) -> Unit,
    onOpenApk: (File) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalMolysPalette.current
    var variant by remember { mutableStateOf("debug") }
    var useLocal by remember(selectedWorkspace) { mutableStateOf(selectedWorkspace != null) }
    var targetWorkspace by remember(workspaces, selectedWorkspace) {
        mutableStateOf(selectedWorkspace ?: workspaces.firstOrNull())
    }
    var repoUrlField by remember {
        mutableStateOf(TextFieldValue(selectedWorkspace?.let { "https://github.com/${it.fullName}" }.orEmpty()))
    }
    var branchField by remember { mutableStateOf(TextFieldValue(selectedWorkspace?.branch ?: "main")) }

    val logVScroll = rememberScrollState()
    LaunchedEffect(liveLogs.length) {
        logVScroll.animateScrollTo(logVScroll.maxValue)
    }

    LazyColumn(
        contentPadding = PaddingValues(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier.fillMaxSize()
    ) {
        if (!serverConfigured) {
            item(key = "server_missing_banner") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.accent.copy(alpha = 0.12f))
                        .border(1.dp, palette.accent.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Connect your MolysAI Build Server",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                        color = palette.foreground
                    )
                    Text(
                        text = "Add your Docker build runner URL and access token to compile APKs without GitHub Actions.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.muted
                    )
                    Button(
                        onClick = onOpenServerTab,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.accent,
                            contentColor = palette.accentForeground
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.height(48.dp).testTag("build_studio_goto_server_button")
                    ) {
                        Text("Configure Server")
                    }
                }
            }
        }

        item(key = "build_controls") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.card)
                    .border(1.dp, palette.line, RoundedCornerShape(14.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = useLocal,
                        onClick = { useLocal = true },
                        label = { Text("Local workspace") },
                        enabled = workspaces.isNotEmpty(),
                        modifier = Modifier.height(48.dp).testTag("build_source_local_chip")
                    )
                    FilterChip(
                        selected = !useLocal,
                        onClick = { useLocal = false },
                        label = { Text("GitHub URL") },
                        modifier = Modifier.height(48.dp).testTag("build_source_url_chip")
                    )
                }

                if (useLocal && workspaces.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        workspaces.forEach { ws ->
                            FilterChip(
                                selected = targetWorkspace?.id == ws.id,
                                onClick = { targetWorkspace = ws },
                                label = { Text(ws.repo, maxLines = 1) },
                                modifier = Modifier.height(48.dp)
                            )
                        }
                    }
                    Text(
                        text = targetWorkspace?.let {
                            "Uploads your local files from ${it.fullName} (including any edits made in MolysAI)."
                        }.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.muted
                    )
                } else {
                    OutlinedTextField(
                        value = repoUrlField,
                        onValueChange = { repoUrlField = it },
                        label = { Text("GitHub repository URL") },
                        placeholder = { Text("https://github.com/owner/repo") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("build_studio_url_input")
                    )
                    OutlinedTextField(
                        value = branchField,
                        onValueChange = { branchField = it },
                        label = { Text("Branch") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("build_studio_branch_input")
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    FilterChip(
                        selected = variant == "debug",
                        onClick = { variant = "debug" },
                        label = { Text("Debug APK") },
                        modifier = Modifier.height(48.dp).testTag("build_variant_debug_chip")
                    )
                    FilterChip(
                        selected = variant == "release",
                        onClick = { variant = "release" },
                        label = { Text("Release APK") },
                        modifier = Modifier.height(48.dp).testTag("build_variant_release_chip")
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    val canStart = serverConfigured && !busy && (activeJob?.isActive != true) &&
                        if (useLocal) targetWorkspace != null else repoUrlField.text.trim().isNotEmpty()
                    Button(
                        onClick = {
                            if (useLocal) {
                                targetWorkspace?.let { onStartLocalBuild(it, variant) }
                            } else {
                                onStartRepoBuild(repoUrlField.text, branchField.text, variant)
                            }
                        },
                        enabled = canStart,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.accent,
                            contentColor = palette.accentForeground
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("build_studio_start_button")
                    ) {
                        if (busy) {
                            CircularProgressIndicator(
                                color = palette.accentForeground,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                        } else {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.build_studio_build_apk))
                    }
                    if (activeJob?.isActive == true) {
                        OutlinedButton(
                            onClick = { onCancelJob(activeJob) },
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, palette.danger.copy(alpha = 0.7f)),
                            modifier = Modifier.height(48.dp).testTag("build_studio_cancel_button")
                        ) {
                            Icon(Icons.Filled.Stop, contentDescription = null, tint = palette.danger, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.build_studio_cancel_build), color = palette.danger)
                        }
                    }
                }
            }
        }

        if (activeJob != null) {
            item(key = "active_job_card") {
                val color = when {
                    activeJob.isSucceeded -> palette.accent
                    activeJob.status == "failed" -> palette.danger
                    else -> palette.muted
                }
                val icon = when {
                    activeJob.isSucceeded -> Icons.Filled.CheckCircle
                    activeJob.status == "failed" -> Icons.Filled.ErrorOutline
                    else -> Icons.Outlined.HourglassTop
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.card)
                        .border(1.dp, palette.line, RoundedCornerShape(14.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(icon, contentDescription = activeJob.status, tint = color, modifier = Modifier.size(20.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${activeJob.repo} (${activeJob.variant})",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                                color = palette.foreground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${activeJob.status.replaceFirstChar { it.uppercase() }} · ${activeJob.phase}",
                                style = MaterialTheme.typography.labelSmall,
                                color = color
                            )
                        }
                        if (activeJob.isActive) {
                            CircularProgressIndicator(
                                color = palette.accent,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    if (!activeJob.error.isNullOrBlank()) {
                        Text(
                            text = activeJob.error,
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.danger
                        )
                    }
                    if (activeJob.isSucceeded) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = { onDownloadApk(activeJob) },
                                enabled = !busy,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = palette.accent,
                                    contentColor = palette.accentForeground
                                ),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f).height(48.dp).testTag("build_studio_download_apk_button")
                            ) {
                                Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = if (activeJob.apkSize > 0L) {
                                        "Download (${formatStudioSize(activeJob.apkSize)})"
                                    } else {
                                        stringResource(R.string.build_studio_download_apk)
                                    },
                                    maxLines = 1
                                )
                            }
                            if (downloadedApk != null && downloadedApk.exists()) {
                                OutlinedButton(
                                    onClick = { onOpenApk(downloadedApk) },
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.6f)),
                                    modifier = Modifier.height(48.dp).testTag("build_studio_open_apk_button")
                                ) {
                                    Icon(Icons.Outlined.OpenInBrowser, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Open")
                                }
                            }
                        }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 120.dp, max = 280.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.background)
                            .border(1.dp, palette.line, RoundedCornerShape(10.dp))
                            .verticalScroll(logVScroll)
                            .horizontalScroll(rememberScrollState())
                            .padding(10.dp)
                    ) {
                        Text(
                            text = liveLogs.ifBlank { "Waiting for Gradle output…" },
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                            lineHeight = 16.sp,
                            color = palette.foreground
                        )
                    }
                }
            }
        }

        if (recentJobs.isNotEmpty()) {
            item(key = "recent_jobs_header") {
                Text(
                    text = "Recent builds",
                    style = MaterialTheme.typography.labelLarge,
                    color = palette.muted,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }
            items(recentJobs, key = { it.id }) { job ->
                val statusColor = when {
                    job.isSucceeded -> palette.accent
                    job.status == "failed" -> palette.danger
                    else -> palette.muted
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.card)
                        .border(1.dp, palette.line, RoundedCornerShape(12.dp))
                        .clickable { onSelectJob(job) }
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Outlined.Android, contentDescription = null, tint = statusColor, modifier = Modifier.size(18.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${job.repo} (${job.variant})",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                            color = palette.foreground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${job.source} · ${job.branch} · ${job.createdAt.take(10)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.muted
                        )
                    }
                    Text(
                        text = job.status.replaceFirstChar { it.uppercase() },
                        style = MaterialTheme.typography.labelSmall,
                        color = statusColor
                    )
                }
            }
        }
    }
}
