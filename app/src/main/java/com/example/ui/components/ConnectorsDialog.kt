package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.R
import com.example.connectors.ConnectorActivity
import com.example.ui.theme.LocalMolysPalette

@Composable
fun ConnectorsDialog(
    onDismiss: () -> Unit,
    githubLogin: String?,
    busy: Boolean,
    notice: String?,
    onGitHubConnect: () -> Unit,
    onGitHubDisconnect: () -> Unit,
    driveConnected: Boolean,
    githubReadEnabled: Boolean,
    githubWriteEnabled: Boolean,
    onGitHubReadChange: (Boolean) -> Unit,
    onGitHubWriteChange: (Boolean) -> Unit,
    webReadEnabled: Boolean,
    webSearchEnabled: Boolean,
    onWebReadChange: (Boolean) -> Unit,
    onWebSearchChange: (Boolean) -> Unit,
    onGoogleDriveConnect: () -> Unit,
    onGoogleDriveDisconnect: () -> Unit,
    driveReadEnabled: Boolean = true,
    driveWriteEnabled: Boolean = false,
    driveDeleteEnabled: Boolean = false,
    onDriveReadChange: (Boolean) -> Unit = {},
    onDriveChangesToggle: (Boolean) -> Unit = {},
    onBrowseGitHubRepos: () -> Unit = {},
    onBrowseGoogleDriveFiles: () -> Unit = {},
    onOpenBrowser: () -> Unit = {},
    onOpenLocalFolder: () -> Unit = {},
    onOpenBuildStudio: () -> Unit = {},
    activity: List<ConnectorActivity> = emptyList()
) {
    val palette = LocalMolysPalette.current
    var confirmEnableGitHubWrites by remember { mutableStateOf(false) }
    var confirmEnableDriveChanges by remember { mutableStateOf(false) }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(palette.card)
                .border(1.dp, palette.line, RoundedCornerShape(18.dp))
                .padding(20.dp)
        ) {
            Text(
                "Connectors",
                style = MaterialTheme.typography.headlineMedium,
                color = palette.foreground,
                fontWeight = FontWeight.SemiBold
            )
            if (!notice.isNullOrBlank()) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = notice,
                    color = palette.foreground,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.accent.copy(alpha = 0.14f))
                        .border(1.dp, palette.accent.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .testTag("connectors_notice_banner")
                )
            }
            Spacer(Modifier.height(10.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    "Personal Connect lets you choose which services MolysAI can access. Provider tokens stay on the secure service, and external changes require your confirmation.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.muted
                )
                Spacer(Modifier.height(16.dp))
            ConnectorService(
                title = "GitHub",
                subtitle = "Repositories, issues, pull requests and workflow status",
                account = githubLogin,
                busy = busy,
                onAction = if (githubLogin == null) onGitHubConnect else onGitHubDisconnect
            )
            Spacer(Modifier.height(8.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(enabled = !busy) { onGitHubReadChange(!githubReadEnabled) }
                    .padding(vertical = 4.dp)
                    .testTag("github_read_permission_row")
            ) {
                Checkbox(
                    checked = githubReadEnabled,
                    onCheckedChange = onGitHubReadChange,
                    enabled = !busy,
                    modifier = Modifier.testTag("github_read_checkbox")
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text("Read GitHub repositories", color = palette.foreground, style = MaterialTheme.typography.bodyMedium)
                    Text("Allow MolysAI to view repositories and files.", color = palette.muted, style = MaterialTheme.typography.bodySmall)
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(enabled = !busy) {
                        if (!githubWriteEnabled) confirmEnableGitHubWrites = true
                        else onGitHubWriteChange(false)
                    }
                    .padding(vertical = 4.dp)
                    .testTag("github_write_permission_row")
            ) {
                Checkbox(
                    checked = githubWriteEnabled,
                    onCheckedChange = { enabled ->
                        if (enabled) confirmEnableGitHubWrites = true
                        else onGitHubWriteChange(false)
                    },
                    enabled = !busy,
                    modifier = Modifier.testTag("github_write_checkbox")
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text("Allow GitHub changes", color = palette.foreground, style = MaterialTheme.typography.bodyMedium)
                    Text(
                        if (githubWriteEnabled) "Enabled. Each branch, commit, or PR still asks first."
                        else "Off by default. Each change still requires your confirmation.",
                        color = if (githubWriteEnabled) palette.accent else palette.muted,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
            if (githubLogin != null) {
                Spacer(Modifier.height(6.dp))
                OutlinedButton(
                    onClick = onBrowseGitHubRepos,
                    enabled = !busy && githubReadEnabled,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.6f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.foreground),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("browse_github_repos_button")
                ) {
                    Text(stringResource(R.string.github_browse_repos_button))
                }
            }
            Spacer(Modifier.height(10.dp))
            Text("Public Web", color = palette.foreground, style = MaterialTheme.typography.titleMedium)
            Text("Search the web and read public HTTPS webpages. Private accounts and saved passwords are not accessed by this feature.",
                color = palette.muted, style = MaterialTheme.typography.bodySmall)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(enabled = !busy) { onWebSearchChange(!webSearchEnabled) }
                    .padding(vertical = 4.dp)
            ) {
                Checkbox(checked = webSearchEnabled, onCheckedChange = onWebSearchChange, enabled = !busy)
                Column(modifier = Modifier.weight(1f)) {
                    Text("Search public websites", color = palette.foreground, style = MaterialTheme.typography.bodyMedium)
                    Text("Allow MolysAI to find current information online.", color = palette.muted, style = MaterialTheme.typography.bodySmall)
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(enabled = !busy) { onWebReadChange(!webReadEnabled) }
                    .padding(vertical = 4.dp)
            ) {
                Checkbox(checked = webReadEnabled, onCheckedChange = onWebReadChange, enabled = !busy)
                Column(modifier = Modifier.weight(1f)) {
                    Text("Read public webpages", color = palette.foreground, style = MaterialTheme.typography.bodyMedium)
                    Text("Allow MolysAI to open and summarise public HTTPS pages.", color = palette.muted, style = MaterialTheme.typography.bodySmall)
                }
            }
            Spacer(Modifier.height(6.dp))
            OutlinedButton(
                onClick = onOpenBrowser,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, palette.line),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.foreground),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("connectors_open_browser_button")
            ) {
                androidx.compose.material3.Icon(Icons.Outlined.Public, contentDescription = null, modifier = Modifier.width(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.connectors_open_browser))
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.connectors_local_folder_title),
                color = palette.foreground,
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                text = stringResource(R.string.connectors_local_folder_desc),
                color = palette.muted,
                style = MaterialTheme.typography.bodySmall
            )
            Spacer(Modifier.height(6.dp))
            OutlinedButton(
                onClick = onOpenLocalFolder,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, palette.line),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.foreground),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("connectors_open_local_folder_button")
            ) {
                androidx.compose.material3.Icon(Icons.Outlined.FolderOpen, contentDescription = null, modifier = Modifier.width(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.connectors_local_folder_open))
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.build_studio_section_title),
                color = palette.foreground,
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                text = stringResource(R.string.build_studio_section_desc),
                color = palette.muted,
                style = MaterialTheme.typography.bodySmall
            )
            Spacer(Modifier.height(6.dp))
            OutlinedButton(
                onClick = onOpenBuildStudio,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.6f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.foreground),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("connectors_open_build_studio_button")
            ) {
                androidx.compose.material3.Icon(Icons.Outlined.Build, contentDescription = null, modifier = Modifier.width(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.build_studio_open_button))
            }
            Spacer(Modifier.height(10.dp))
            ConnectorService(
                title = "Google Drive",
                subtitle = "Search, preview, create, and delete files in MolysAI’s Drive scope",
                account = if (driveConnected) "Google Drive" else null,
                busy = busy,
                onAction = if (driveConnected) onGoogleDriveDisconnect else onGoogleDriveConnect
            )
            Spacer(Modifier.height(6.dp))
            val driveChangesEnabled = driveWriteEnabled && driveDeleteEnabled
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(enabled = !busy) { onDriveReadChange(!driveReadEnabled) }
                    .padding(vertical = 4.dp)
                    .testTag("drive_read_permission_row")
            ) {
                Checkbox(
                    checked = driveReadEnabled,
                    onCheckedChange = onDriveReadChange,
                    enabled = !busy,
                    modifier = Modifier.testTag("drive_read_checkbox")
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text("Read Google Drive files", color = palette.foreground, style = MaterialTheme.typography.bodyMedium)
                    Text("Allow MolysAI to list and preview files in its Drive scope.", color = palette.muted, style = MaterialTheme.typography.bodySmall)
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(enabled = !busy) {
                        if (!driveChangesEnabled) confirmEnableDriveChanges = true
                        else onDriveChangesToggle(false)
                    }
                    .padding(vertical = 4.dp)
                    .testTag("drive_changes_permission_row")
            ) {
                Checkbox(
                    checked = driveChangesEnabled,
                    onCheckedChange = { enabled ->
                        if (enabled) confirmEnableDriveChanges = true
                        else onDriveChangesToggle(false)
                    },
                    enabled = !busy,
                    modifier = Modifier.testTag("drive_changes_checkbox")
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text("Allow Google Drive changes", color = palette.foreground, style = MaterialTheme.typography.bodyMedium)
                    Text(
                        if (driveChangesEnabled) "Enabled. Each create or delete still asks first."
                        else "Off by default. Lets you create and delete Drive files with confirmation.",
                        color = if (driveChangesEnabled) palette.accent else palette.muted,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
            if (driveConnected) {
                Spacer(Modifier.height(6.dp))
                OutlinedButton(
                    onClick = onBrowseGoogleDriveFiles,
                    enabled = !busy && driveReadEnabled,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.6f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.foreground),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("browse_google_drive_files_button")
                ) {
                    Text(stringResource(R.string.google_drive_browse_button))
                }
            }
            Spacer(Modifier.height(10.dp))
            ConnectorService(
                title = "Cloud storage",
                subtitle = "OneDrive, Dropbox and other supported storage providers",
                account = null,
                busy = false,
                onAction = {}
            )
            Spacer(Modifier.height(10.dp))
            ConnectorService(
                title = "Other services",
                subtitle = "Additional providers can be added through the connector framework",
                account = null,
                busy = false,
                onAction = {}
            )
            Spacer(Modifier.height(18.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.material3.Icon(Icons.Outlined.Lock, null, tint = palette.accent)
                Spacer(Modifier.width(8.dp))
                Text("Access and approvals", style = MaterialTheme.typography.titleMedium,
                    color = palette.foreground)
            }
            Spacer(Modifier.height(4.dp))
            Text(
                "Read and search permissions can be enabled separately. Creating drafts is allowed, while modifying, sending or deleting external content must always show a confirmation before execution. Google Drive and other providers require their own OAuth setup.",
                style = MaterialTheme.typography.bodySmall, color = palette.muted
            )
            if (activity.isNotEmpty()) {
                Spacer(Modifier.height(14.dp))
                Text(
                    text = stringResource(R.string.connectors_activity_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.foreground
                )
                Spacer(Modifier.height(6.dp))
                activity.take(5).forEach { item ->
                    val label = item.type.replace('_', ' ').replaceFirstChar { it.uppercaseChar() }
                    val source = item.connector?.replace('_', ' ') ?: "service"
                    val timestamp = item.at.take(16).replace('T', ' ')
                    Text(
                        text = "$label · $source · $timestamp",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.muted
                    )
                    Spacer(Modifier.height(2.dp))
                }
            }
            }
            Spacer(Modifier.height(14.dp))
            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth().height(48.dp),
                border = BorderStroke(1.dp, palette.line),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.foreground)
            ) { Text("Done") }
        }
    }

    if (confirmEnableGitHubWrites) {
        AlertDialog(
            onDismissRequest = { confirmEnableGitHubWrites = false },
            containerColor = palette.card,
            title = { Text("Enable GitHub changes?", color = palette.foreground) },
            text = {
                Text(
                    "MolysAI will be allowed to create branches, commit files, and open pull requests on your connected GitHub account. Every individual change will still ask for your confirmation first.",
                    color = palette.muted
                )
            },
            dismissButton = {
                TextButton(
                    onClick = { confirmEnableGitHubWrites = false },
                    modifier = Modifier.testTag("cancel_enable_github_writes")
                ) {
                    Text(stringResource(R.string.cancel), color = palette.muted)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmEnableGitHubWrites = false
                        onGitHubWriteChange(true)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.accent,
                        contentColor = palette.accentForeground
                    ),
                    modifier = Modifier.testTag("confirm_enable_github_writes")
                ) {
                    Text("Enable")
                }
            }
        )
    }

    if (confirmEnableDriveChanges) {
        AlertDialog(
            onDismissRequest = { confirmEnableDriveChanges = false },
            containerColor = palette.card,
            title = { Text("Enable Google Drive changes?", color = palette.foreground) },
            text = {
                Text(
                    "MolysAI will be allowed to create and delete files inside its Google Drive scope. Every individual change will still ask for your confirmation first.",
                    color = palette.muted
                )
            },
            dismissButton = {
                TextButton(
                    onClick = { confirmEnableDriveChanges = false },
                    modifier = Modifier.testTag("cancel_enable_drive_changes")
                ) {
                    Text(stringResource(R.string.cancel), color = palette.muted)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmEnableDriveChanges = false
                        onDriveChangesToggle(true)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.accent,
                        contentColor = palette.accentForeground
                    ),
                    modifier = Modifier.testTag("confirm_enable_drive_changes")
                ) {
                    Text("Enable")
                }
            }
        )
    }
}

@Composable
private fun ConnectorService(
    title: String,
    subtitle: String,
    account: String?,
    busy: Boolean,
    onAction: () -> Unit
) {
    val palette = LocalMolysPalette.current
    Row(
        modifier = Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(palette.card2)
            .border(1.dp, palette.line, RoundedCornerShape(12.dp))
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = palette.foreground, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(2.dp))
            Text(subtitle, color = palette.muted, style = MaterialTheme.typography.bodySmall)
            Text(
                text = if (account != null) "Connected as $account" else "Not connected",
                color = palette.muted, style = MaterialTheme.typography.labelSmall
            )
        }
        OutlinedButton(
            onClick = onAction,
            enabled = !busy && (title == "GitHub" || title == "Google Drive"),
        ) {
            Text(
                when {
                    busy -> "Please wait"
                    account != null -> "Disconnect"
                    title == "GitHub" || title == "Google Drive" -> "Connect"
                    else -> "Coming soon"
                }
            )
        }
    }
}
