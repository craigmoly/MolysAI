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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Search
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.connectors.GoogleDriveConnectorRepository
import com.example.connectors.GoogleDriveFileContent
import com.example.connectors.GoogleDriveFileItem
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalMolysPalette
import kotlinx.coroutines.launch

@Composable
fun GoogleDriveDialog(
    repository: GoogleDriveConnectorRepository,
    canRead: Boolean,
    canWrite: Boolean,
    canDelete: Boolean,
    onEnableChanges: (suspend () -> Unit)? = null,
    onAskAiAboutFile: ((fileName: String, content: String) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val palette = LocalMolysPalette.current
    val scope = rememberCoroutineScope()

    var searchField by remember { mutableStateOf(TextFieldValue("")) }
    var activeQuery by remember { mutableStateOf("") }
    var files by remember { mutableStateOf<List<GoogleDriveFileItem>>(emptyList()) }
    var loadingList by remember { mutableStateOf(false) }
    var refreshTick by remember { mutableIntStateOf(0) }

    var selectedFile by remember { mutableStateOf<GoogleDriveFileItem?>(null) }
    var fileContent by remember { mutableStateOf<GoogleDriveFileContent?>(null) }
    var loadingFile by remember { mutableStateOf(false) }

    var busy by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    var showCreateDialog by remember { mutableStateOf(false) }
    var pendingDeleteFile by remember { mutableStateOf<GoogleDriveFileItem?>(null) }
    var confirmEnableChanges by remember { mutableStateOf(false) }

    LaunchedEffect(canRead, activeQuery, refreshTick) {
        if (!canRead) {
            files = emptyList()
            return@LaunchedEffect
        }
        loadingList = true
        errorMessage = null
        try {
            files = repository.listFiles(activeQuery)
        } catch (e: Exception) {
            errorMessage = e.message ?: "Could not load Google Drive files."
        } finally {
            loadingList = false
        }
    }

    fun openFile(item: GoogleDriveFileItem) {
        if (item.isFolder) {
            statusMessage = "Folder browsing inside Drive isn't available yet; search by file name instead."
            return
        }
        selectedFile = item
        fileContent = null
        errorMessage = null
        statusMessage = null
        scope.launch {
            loadingFile = true
            try {
                fileContent = repository.readFile(item.id)
            } catch (e: Exception) {
                errorMessage = e.message ?: "Could not read Google Drive file."
            } finally {
                loadingFile = false
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        BackHandler {
            if (selectedFile != null) {
                selectedFile = null
                fileContent = null
                errorMessage = null
                statusMessage = null
            } else {
                onDismiss()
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
                    if (selectedFile != null) {
                        IconButton(
                            onClick = {
                                selectedFile = null
                                fileContent = null
                                errorMessage = null
                                statusMessage = null
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("drive_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.close),
                                tint = palette.foreground
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f).padding(horizontal = 6.dp)) {
                        Text(
                            text = selectedFile?.name ?: stringResource(R.string.google_drive_browser_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.foreground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (canWrite && canDelete) "Read & Write (approval required)" else "Read-only",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.muted,
                            maxLines = 1
                        )
                    }
                    if (canRead && selectedFile == null) {
                        IconButton(
                            onClick = { refreshTick++ },
                            enabled = !loadingList && !busy,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("drive_refresh_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = stringResource(R.string.google_drive_refresh),
                                tint = palette.muted
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("drive_close_button")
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
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(palette.accent.copy(alpha = 0.14f))
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = statusMessage.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.foreground
                        )
                    }
                }

                when {
                    !canRead -> Box(
                        modifier = Modifier.fillMaxSize().padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(R.string.google_drive_read_disabled),
                            style = MaterialTheme.typography.bodyLarge,
                            color = palette.muted
                        )
                    }
                    selectedFile != null -> {
                        val item = selectedFile!!
                        val loaded = fileContent
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = listOfNotNull(
                                        friendlyDriveMime(item.mimeType),
                                        item.sizeBytes?.let(::formatDriveSize),
                                        item.modifiedTime?.take(10)
                                    ).joinToString(" · "),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.muted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (canDelete) {
                                    OutlinedButton(
                                        onClick = { pendingDeleteFile = item },
                                        enabled = !busy,
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, palette.danger.copy(alpha = 0.5f)),
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("drive_delete_file_button")
                                    ) {
                                        Icon(Icons.Outlined.Delete, contentDescription = null, tint = palette.danger, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(stringResource(R.string.google_drive_delete), color = palette.danger)
                                    }
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(palette.card)
                                    .border(1.dp, palette.line, RoundedCornerShape(12.dp))
                                    .padding(12.dp)
                            ) {
                                when {
                                    loadingFile -> CircularProgressIndicator(
                                        color = palette.accent,
                                        modifier = Modifier.align(Alignment.Center)
                                    )
                                    loaded == null -> Text(
                                        text = "Could not load file content.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = palette.muted,
                                        modifier = Modifier.align(Alignment.Center)
                                    )
                                    !loaded.previewable -> Text(
                                        text = stringResource(R.string.google_drive_no_preview),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = palette.muted,
                                        modifier = Modifier.align(Alignment.Center)
                                    )
                                    else -> Text(
                                        text = buildString {
                                            append(loaded.text.ifEmpty { "(Empty file)" })
                                            if (loaded.truncated) append("\n\n… [Preview truncated at 512 KB]")
                                        },
                                        style = TextStyle(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 13.sp,
                                            lineHeight = 20.sp,
                                            color = palette.foreground
                                        ),
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .verticalScroll(rememberScrollState())
                                            .horizontalScroll(rememberScrollState())
                                    )
                                }
                            }
                            if (onAskAiAboutFile != null && loaded?.previewable == true && loaded.text.isNotBlank()) {
                                Button(
                                    onClick = { onAskAiAboutFile(loaded.name, loaded.text) },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = palette.accent,
                                        contentColor = palette.accentForeground
                                    ),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("drive_ask_ai_button")
                                ) {
                                    Icon(Icons.Outlined.ChatBubbleOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(stringResource(R.string.google_drive_ask_ai))
                                }
                            }
                        }
                    }
                    else -> Column(modifier = Modifier.fillMaxSize()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = searchField,
                                onValueChange = { searchField = it },
                                placeholder = { Text(stringResource(R.string.google_drive_search_placeholder)) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(onSearch = { activeQuery = searchField.text.trim() }),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("drive_search_input")
                            )
                            IconButton(
                                onClick = { activeQuery = searchField.text.trim() },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("drive_search_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Search,
                                    contentDescription = stringResource(R.string.browser_search),
                                    tint = palette.accent
                                )
                            }
                        }

                        if (canWrite) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 2.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { showCreateDialog = true },
                                    enabled = !busy,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.6f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("drive_new_file_button")
                                ) {
                                    Icon(Icons.Outlined.Add, contentDescription = null, tint = palette.foreground, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(stringResource(R.string.google_drive_new_file), color = palette.foreground)
                                }
                            }
                        } else {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.google_drive_readonly_note),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.muted,
                                    modifier = Modifier.weight(1f)
                                )
                                if (onEnableChanges != null) {
                                    Button(
                                        onClick = { confirmEnableChanges = true },
                                        enabled = !busy,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = palette.accent,
                                            contentColor = palette.accentForeground
                                        ),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("drive_enable_changes_button")
                                    ) {
                                        Text("Enable", maxLines = 1)
                                    }
                                }
                            }
                        }

                        if (loadingList || busy) {
                            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(color = palette.accent)
                            }
                        } else if (files.isEmpty()) {
                            Box(
                                modifier = Modifier.weight(1f).fillMaxWidth().padding(24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = stringResource(R.string.google_drive_empty),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = palette.muted
                                )
                            }
                        } else {
                            LazyColumn(
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f).fillMaxWidth()
                            ) {
                                items(files, key = { it.id }) { item ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(palette.card)
                                            .border(1.dp, palette.line, RoundedCornerShape(12.dp))
                                            .clickable { openFile(item) }
                                            .padding(horizontal = 12.dp, vertical = 12.dp)
                                            .testTag("drive_file_${item.id}"),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (item.isFolder) Icons.Outlined.Folder else Icons.Outlined.Description,
                                            contentDescription = if (item.isFolder) "Folder" else "File",
                                            tint = if (item.isFolder) palette.accent else palette.muted,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = item.name,
                                                style = MaterialTheme.typography.bodyMedium.copy(
                                                    fontWeight = FontWeight.Medium
                                                ),
                                                color = palette.foreground,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = listOfNotNull(
                                                    friendlyDriveMime(item.mimeType),
                                                    item.sizeBytes?.let(::formatDriveSize),
                                                    item.modifiedTime?.take(10)
                                                ).joinToString(" · "),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = palette.muted,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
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

    if (confirmEnableChanges) {
        AlertDialog(
            onDismissRequest = { confirmEnableChanges = false },
            containerColor = palette.card,
            title = { Text("Enable Google Drive changes?", color = palette.foreground) },
            text = {
                Text(
                    "Allow MolysAI to create and delete files within its Google Drive scope. Every individual change will still ask for your confirmation first.",
                    color = palette.muted
                )
            },
            dismissButton = {
                TextButton(onClick = { confirmEnableChanges = false }) {
                    Text(stringResource(R.string.cancel), color = palette.muted)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmEnableChanges = false
                        val action = onEnableChanges ?: return@Button
                        scope.launch {
                            busy = true
                            errorMessage = null
                            statusMessage = null
                            try {
                                action()
                                statusMessage = "Google Drive changes enabled. Each change still asks first."
                            } catch (e: Exception) {
                                errorMessage = e.message ?: "Could not enable Google Drive changes."
                            } finally {
                                busy = false
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.accent,
                        contentColor = palette.accentForeground
                    ),
                    modifier = Modifier.testTag("drive_confirm_enable_changes_button")
                ) {
                    Text("Enable")
                }
            }
        )
    }

    if (showCreateDialog) {
        var nameField by remember { mutableStateOf(TextFieldValue("molysai-note.txt")) }
        var bodyField by remember { mutableStateOf(TextFieldValue("")) }
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            containerColor = palette.card,
            title = { Text("Create Google Drive file", color = palette.foreground) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = nameField,
                        onValueChange = { nameField = it },
                        label = { Text("File name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("drive_create_name_input")
                    )
                    OutlinedTextField(
                        value = bodyField,
                        onValueChange = { bodyField = it },
                        label = { Text("Text content") },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth().testTag("drive_create_body_input")
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) {
                    Text(stringResource(R.string.cancel), color = palette.muted)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val fileName = nameField.text.trim()
                        val content = bodyField.text
                        showCreateDialog = false
                        scope.launch {
                            busy = true
                            errorMessage = null
                            try {
                                val created = repository.createTextFile(fileName, content)
                                statusMessage = "Created '${created.name}' in Google Drive."
                                refreshTick++
                            } catch (e: Exception) {
                                errorMessage = e.message ?: "Could not create Google Drive file."
                            } finally {
                                busy = false
                            }
                        }
                    },
                    enabled = nameField.text.trim().isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.accent,
                        contentColor = palette.accentForeground
                    ),
                    modifier = Modifier.testTag("drive_confirm_create_button")
                ) {
                    Text("Create")
                }
            }
        )
    }

    pendingDeleteFile?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDeleteFile = null },
            containerColor = palette.card,
            title = { Text("Delete '${target.name}'?", color = palette.foreground) },
            text = {
                Text(
                    "This permanently deletes the file from your Google Drive.",
                    color = palette.muted
                )
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteFile = null }) {
                    Text(stringResource(R.string.cancel), color = palette.muted)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingDeleteFile = null
                        scope.launch {
                            busy = true
                            errorMessage = null
                            try {
                                repository.deleteFile(target.id)
                                selectedFile = null
                                fileContent = null
                                statusMessage = "Deleted '${target.name}'."
                                refreshTick++
                            } catch (e: Exception) {
                                errorMessage = e.message ?: "Could not delete Google Drive file."
                            } finally {
                                busy = false
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.danger,
                        contentColor = palette.foreground
                    ),
                    modifier = Modifier.testTag("drive_confirm_delete_button")
                ) {
                    Text(stringResource(R.string.google_drive_delete))
                }
            }
        )
    }
}

private fun friendlyDriveMime(mimeType: String): String = when (mimeType) {
    "application/vnd.google-apps.document" -> "Google Doc"
    "application/vnd.google-apps.spreadsheet" -> "Google Sheet"
    "application/vnd.google-apps.presentation" -> "Google Slides"
    "application/vnd.google-apps.folder" -> "Folder"
    "text/plain" -> "Text"
    "application/json" -> "JSON"
    "text/markdown" -> "Markdown"
    "text/csv" -> "CSV"
    else -> mimeType.substringAfterLast('/').ifBlank { "File" }
}

private fun formatDriveSize(bytes: Long): String = when {
    bytes < 1024L -> "$bytes B"
    bytes < 1024L * 1024L -> "${"%.1f".format(bytes / 1024.0)} KB"
    else -> "${"%.1f".format(bytes / (1024.0 * 1024.0))} MB"
}
