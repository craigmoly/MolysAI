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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Android
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.buildstudio.LocalWorkspaceEntry
import com.example.buildstudio.LocalWorkspaceMeta
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalMolysPalette

@Composable
fun BuildStudioWorkspacePane(
    workspaces: List<LocalWorkspaceMeta>,
    selectedWorkspace: LocalWorkspaceMeta?,
    currentDirPath: String,
    dirEntries: List<LocalWorkspaceEntry>,
    editingFilePath: String?,
    editorText: String,
    cloneBusy: Boolean,
    cloneProgress: String?,
    onCloneRepo: (repoInput: String, branch: String) -> Unit,
    onOpenWorkspace: (LocalWorkspaceMeta) -> Unit,
    onDeleteWorkspace: (LocalWorkspaceMeta) -> Unit,
    onNavigateDir: (String) -> Unit,
    onOpenFile: (LocalWorkspaceEntry) -> Unit,
    onEditorTextChange: (String) -> Unit,
    onSaveFile: () -> Unit,
    onBuildWorkspace: (LocalWorkspaceMeta) -> Unit,
    onAskAiAboutFile: ((name: String, content: String) -> Unit)?,
    modifier: Modifier = Modifier
) {
    val palette = LocalMolysPalette.current
    var repoField by remember { mutableStateOf(TextFieldValue("")) }
    var branchField by remember { mutableStateOf(TextFieldValue("main")) }

    if (selectedWorkspace != null && editingFilePath != null) {
        Column(modifier = modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = editingFilePath,
                    style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = palette.foreground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (onAskAiAboutFile != null && editorText.isNotBlank()) {
                    IconButton(
                        onClick = {
                            onAskAiAboutFile("${selectedWorkspace.fullName}/$editingFilePath", editorText)
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("build_studio_ask_ai_file")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ChatBubbleOutline,
                            contentDescription = "Ask MolysAI about this file",
                            tint = palette.accent
                        )
                    }
                }
                Button(
                    onClick = onSaveFile,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.accent,
                        contentColor = palette.accentForeground
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("build_studio_save_file_button")
                ) {
                    Icon(Icons.Outlined.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Save")
                }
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
                    value = editorText,
                    onValueChange = onEditorTextChange,
                    textStyle = TextStyle(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                        color = palette.foreground
                    ),
                    cursorBrush = SolidColor(palette.accent),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("build_studio_file_editor")
                )
            }
        }
        return
    }

    if (selectedWorkspace != null) {
        Column(modifier = modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = selectedWorkspace.fullName,
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.foreground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${selectedWorkspace.branch} · ${selectedWorkspace.fileCount} files · ${formatStudioSize(selectedWorkspace.sizeBytes)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.muted
                    )
                }
                Button(
                    onClick = { onBuildWorkspace(selectedWorkspace) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.accent,
                        contentColor = palette.accentForeground
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("build_studio_build_local_button")
                ) {
                    Icon(Icons.Outlined.Build, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.build_studio_build_apk))
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = { onNavigateDir("") },
                    modifier = Modifier.height(48.dp)
                ) {
                    Text("root", color = if (currentDirPath.isEmpty()) palette.foreground else palette.accent)
                }
                val parts = currentDirPath.split('/').filter { it.isNotEmpty() }
                parts.forEachIndexed { idx, part ->
                    Text("/", color = palette.muted, style = MaterialTheme.typography.bodySmall)
                    val target = parts.take(idx + 1).joinToString("/")
                    TextButton(
                        onClick = { onNavigateDir(target) },
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text(part, color = if (idx == parts.lastIndex) palette.foreground else palette.accent)
                    }
                }
            }

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f).fillMaxWidth()
            ) {
                items(dirEntries, key = { it.relativePath }) { entry ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.card)
                            .border(1.dp, palette.line, RoundedCornerShape(12.dp))
                            .clickable {
                                if (entry.isDirectory) onNavigateDir(entry.relativePath)
                                else onOpenFile(entry)
                            }
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = if (entry.isDirectory) Icons.Outlined.Folder else Icons.Outlined.Description,
                            contentDescription = if (entry.isDirectory) "Folder" else "File",
                            tint = if (entry.isDirectory) palette.accent else palette.muted,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = entry.name,
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.foreground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (!entry.isDirectory) {
                            Text(
                                text = formatStudioSize(entry.sizeBytes),
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.muted
                            )
                        }
                    }
                }
            }
        }
        return
    }

    LazyColumn(
        contentPadding = PaddingValues(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier.fillMaxSize()
    ) {
        item(key = "clone_form") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.card)
                    .border(1.dp, palette.line, RoundedCornerShape(14.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Clone a GitHub repository",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                    color = palette.foreground
                )
                Text(
                    text = "Downloads the repo into MolysAI so you can browse, edit files offline, and upload straight to your own build server.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.muted
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = repoField,
                        onValueChange = { repoField = it },
                        label = { Text("owner/repo or URL") },
                        placeholder = { Text("craigmoly/MolysAI") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(0.68f)
                            .testTag("build_studio_clone_repo_input")
                    )
                    OutlinedTextField(
                        value = branchField,
                        onValueChange = { branchField = it },
                        label = { Text("Branch") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(0.32f)
                            .testTag("build_studio_clone_branch_input")
                    )
                }
                Button(
                    onClick = { onCloneRepo(repoField.text, branchField.text) },
                    enabled = !cloneBusy && repoField.text.trim().isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.accent,
                        contentColor = palette.accentForeground
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("build_studio_clone_button")
                ) {
                    if (cloneBusy) {
                        CircularProgressIndicator(
                            color = palette.accentForeground,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp)
                        )
                    } else {
                        Icon(Icons.Outlined.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(if (cloneBusy) cloneProgress ?: "Cloning…" else stringResource(R.string.build_studio_clone_button))
                }
            }
        }

        if (workspaces.isEmpty()) {
            item(key = "empty_workspaces") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 28.dp, horizontal = 16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.build_studio_no_workspaces),
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.muted
                    )
                }
            }
        } else {
            item(key = "workspaces_header") {
                Text(
                    text = "Local workspaces (${workspaces.size})",
                    style = MaterialTheme.typography.labelLarge,
                    color = palette.muted,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }
            items(workspaces, key = { it.id }) { ws ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.card)
                        .border(1.dp, palette.line, RoundedCornerShape(14.dp))
                        .clickable { onOpenWorkspace(ws) }
                        .padding(14.dp)
                        .testTag("build_studio_workspace_${ws.repo}"),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Android,
                            contentDescription = null,
                            tint = if (ws.hasGradlew) palette.accent else palette.muted,
                            modifier = Modifier.size(20.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = ws.fullName,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                                color = palette.foreground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${ws.branch} · ${ws.fileCount} files · ${formatStudioSize(ws.sizeBytes)}" +
                                    if (ws.hasGradlew) " · Gradle ready" else " · No gradlew",
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.muted
                            )
                        }
                        IconButton(
                            onClick = { onDeleteWorkspace(ws) },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("build_studio_delete_${ws.repo}")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline,
                                contentDescription = "Delete local copy of ${ws.fullName}",
                                tint = palette.muted
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { onOpenWorkspace(ws) },
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, palette.line),
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Text("Browse & edit", maxLines = 1)
                        }
                        Button(
                            onClick = { onBuildWorkspace(ws) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = palette.accent,
                                contentColor = palette.accentForeground
                            ),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Icon(Icons.Outlined.Build, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.build_studio_build_apk), maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

internal fun formatStudioSize(bytes: Long): String = when {
    bytes <= 0L -> "0 B"
    bytes < 1024L -> "$bytes B"
    bytes < 1024L * 1024L -> "${"%.1f".format(bytes / 1024.0)} KB"
    else -> "${"%.1f".format(bytes / (1024.0 * 1024.0))} MB"
}
