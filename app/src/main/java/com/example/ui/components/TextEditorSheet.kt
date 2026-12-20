package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.tools.WorkspaceStore
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalMolysPalette
import kotlinx.coroutines.delay
import java.io.File

@Composable
fun TextEditorDialog(
    initialFilePath: String? = null,
    onOpenTerminal: () -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalMolysPalette.current
    val context = LocalContext.current
    val workspace = remember(context) { WorkspaceStore(context) }

    var files by remember { mutableStateOf(workspace.listAllFiles()) }
    var activeFile by remember {
        mutableStateOf<File>(
            initialFilePath?.let { workspace.resolveSafe(workspace.rootDir, it) }
                ?.takeIf { it.isFile || !it.exists() }
                ?: files.firstOrNull()
                ?: File(workspace.rootDir, WorkspaceStore.DEFAULT_FILE_NAME)
        )
    }

    var editorValue by remember { mutableStateOf(TextFieldValue("")) }
    var savedContent by remember { mutableStateOf("") }
    var notice by remember { mutableStateOf<String?>(null) }
    var showLineNumbers by remember { mutableStateOf(true) }
    var wordWrap by remember { mutableStateOf(true) }
    var showFindBar by remember { mutableStateOf(false) }
    var findField by remember { mutableStateOf(TextFieldValue("")) }
    var moreMenuOpen by remember { mutableStateOf(false) }
    var showNewFileDialog by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var modalNameInput by remember { mutableStateOf("") }

    val loadFile: (File) -> Unit = { target ->
        if (!target.exists()) {
            workspace.writeText(target, "")
        }
        val text = workspace.readText(target).getOrElse {
            notice = it.message ?: "Could not open file."
            ""
        }
        activeFile = target
        savedContent = text
        editorValue = TextFieldValue(text = text, selection = TextRange(text.length))
        files = workspace.listAllFiles()
    }

    val saveCurrent: () -> Unit = {
        workspace.writeText(activeFile, editorValue.text).fold(
            onSuccess = {
                savedContent = editorValue.text
                files = workspace.listAllFiles()
                notice = context.getString(R.string.editor_saved)
            },
            onFailure = {
                notice = it.message ?: "Save failed."
            }
        )
    }

    LaunchedEffect(Unit) {
        loadFile(activeFile)
    }

    LaunchedEffect(notice) {
        if (notice != null) {
            delay(2200L)
            notice = null
        }
    }

    val isDirty = editorValue.text != savedContent

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val rawName = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                } ?: "imported_${System.currentTimeMillis()}.txt"
            val safeName = workspace.sanitizeFileName(rawName) ?: "imported.txt"
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: error("Could not read selected file.")
            if (bytes.size > WorkspaceStore.MAX_FILE_BYTES) error("File exceeds 2 MB editor limit.")
            val content = bytes.toString(Charsets.UTF_8)
            val target = workspace.resolveSafe(workspace.rootDir, safeName) ?: error("Invalid file name.")
            workspace.writeText(target, content).getOrThrow()
            loadFile(target)
            notice = "Imported $safeName"
        }.onFailure {
            notice = it.message ?: "Import failed."
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(editorValue.text.toByteArray(Charsets.UTF_8))
            } ?: error("Could not open destination.")
            notice = "Exported ${activeFile.name}"
        }.onFailure {
            notice = it.message ?: "Export failed."
        }
    }

    val lineCount = remember(editorValue.text) {
        if (editorValue.text.isEmpty()) 1 else editorValue.text.count { it == '\n' } + 1
    }
    val wordCount = remember(editorValue.text) {
        editorValue.text.trim().takeIf { it.isNotEmpty() }?.split(Regex("\\s+"))?.size ?: 0
    }
    val findCount = remember(editorValue.text, findField.text) {
        val q = findField.text
        if (q.isEmpty()) 0 else Regex(Regex.escape(q), RegexOption.IGNORE_CASE).findAll(editorValue.text).count()
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        BackHandler {
            if (showFindBar) {
                showFindBar = false
            } else {
                onDismiss()
            }
        }

        Surface(
            color = palette.background,
            modifier = Modifier.fillMaxSize()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
            ) {
                // Header toolbar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(palette.card)
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 10.dp)
                    ) {
                        Text(
                            text = (if (isDirty) "• " else "") + workspace.relativePath(activeFile).ifEmpty { activeFile.name },
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.foreground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = notice ?: stringResource(R.string.editor_title),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (notice != null) palette.accent else palette.muted,
                            maxLines = 1
                        )
                    }
                    IconButton(
                        onClick = { showFindBar = !showFindBar },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("editor_find_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = stringResource(R.string.editor_find),
                            tint = if (showFindBar) palette.accent else palette.muted
                        )
                    }
                    IconButton(
                        onClick = saveCurrent,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("editor_save_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Save,
                            contentDescription = stringResource(R.string.editor_save),
                            tint = if (isDirty) palette.accent else palette.foreground
                        )
                    }
                    IconButton(
                        onClick = {
                            if (isDirty) saveCurrent()
                            onOpenTerminal()
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("editor_open_terminal_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Terminal,
                            contentDescription = stringResource(R.string.tools_terminal),
                            tint = palette.muted
                        )
                    }
                    Box {
                        IconButton(
                            onClick = { moreMenuOpen = true },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("editor_more_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.MoreVert,
                                contentDescription = stringResource(R.string.editor_more),
                                tint = palette.muted
                            )
                        }
                        DropdownMenu(
                            expanded = moreMenuOpen,
                            onDismissRequest = { moreMenuOpen = false },
                            modifier = Modifier.background(palette.card2)
                        ) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.editor_new_file), color = palette.foreground) },
                                onClick = {
                                    moreMenuOpen = false
                                    modalNameInput = ""
                                    showNewFileDialog = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.editor_rename), color = palette.foreground) },
                                onClick = {
                                    moreMenuOpen = false
                                    modalNameInput = workspace.relativePath(activeFile)
                                    showRenameDialog = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.editor_import), color = palette.foreground) },
                                onClick = {
                                    moreMenuOpen = false
                                    importLauncher.launch(arrayOf("text/*", "application/json", "*/*"))
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.editor_export), color = palette.foreground) },
                                onClick = {
                                    moreMenuOpen = false
                                    exportLauncher.launch(activeFile.name)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.share), color = palette.foreground) },
                                onClick = {
                                    moreMenuOpen = false
                                    val share = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_SUBJECT, activeFile.name)
                                        putExtra(Intent.EXTRA_TEXT, editorValue.text)
                                    }
                                    runCatching { context.startActivity(Intent.createChooser(share, null)) }
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.copy), color = palette.foreground) },
                                onClick = {
                                    moreMenuOpen = false
                                    val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    cb?.setPrimaryClip(ClipData.newPlainText(activeFile.name, editorValue.text))
                                    notice = context.getString(R.string.copied)
                                }
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        "${stringResource(R.string.editor_line_numbers)}: ${if (showLineNumbers) "On" else "Off"}",
                                        color = palette.foreground
                                    )
                                },
                                onClick = {
                                    moreMenuOpen = false
                                    showLineNumbers = !showLineNumbers
                                }
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        "${stringResource(R.string.editor_wrap)}: ${if (wordWrap) "On" else "Off"}",
                                        color = palette.foreground
                                    )
                                },
                                onClick = {
                                    moreMenuOpen = false
                                    wordWrap = !wordWrap
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.editor_delete), color = palette.danger) },
                                onClick = {
                                    moreMenuOpen = false
                                    showDeleteDialog = true
                                }
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("editor_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.close),
                            tint = palette.foreground
                        )
                    }
                }

                // Workspace file switcher bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(palette.card)
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = palette.card2,
                        contentColor = palette.accent,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .height(48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                modalNameInput = ""
                                showNewFileDialog = true
                            }
                            .testTag("editor_new_file_chip")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Text(stringResource(R.string.new_chat_short), style = MaterialTheme.typography.labelLarge)
                        }
                    }
                    files.forEach { file ->
                        val selected = file.canonicalPath == activeFile.canonicalPath
                        val label = workspace.relativePath(file).ifEmpty { file.name }
                        Surface(
                            color = if (selected) palette.accent else palette.card2,
                            contentColor = if (selected) palette.accentForeground else palette.foreground,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .height(48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    if (isDirty && !selected) saveCurrent()
                                    loadFile(file)
                                }
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                if (showFindBar) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(palette.card2)
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(palette.composerSurface)
                                .border(1.dp, palette.line, RoundedCornerShape(10.dp))
                                .padding(horizontal = 12.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (findField.text.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.editor_find_placeholder),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = palette.faint
                                )
                            }
                            BasicTextField(
                                value = findField,
                                onValueChange = { findField = it },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyMedium.copy(color = palette.foreground),
                                cursorBrush = SolidColor(palette.accent),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("editor_find_input")
                            )
                        }
                        Text(
                            text = if (findField.text.isEmpty()) "" else "$findCount",
                            style = MaterialTheme.typography.labelLarge,
                            color = palette.muted
                        )
                        IconButton(
                            onClick = { showFindBar = false },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.close), tint = palette.muted)
                        }
                    }
                }

                HorizontalDivider(color = palette.line)

                // Scrollable monospace editor area
                val vScroll = rememberScrollState()
                val hScroll = rememberScrollState()
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(vScroll)
                        .padding(vertical = 12.dp)
                ) {
                    if (showLineNumbers) {
                        val nums = remember(lineCount) { (1..lineCount).joinToString("\n") }
                        Text(
                            text = nums,
                            style = TextStyle(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 14.sp,
                                lineHeight = 22.sp,
                                color = palette.faint,
                                textAlign = TextAlign.End
                            ),
                            modifier = Modifier
                                .padding(start = 10.dp, end = 10.dp)
                                .width(34.dp)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .then(if (wordWrap) Modifier else Modifier.horizontalScroll(hScroll))
                            .padding(end = 14.dp, start = if (showLineNumbers) 0.dp else 14.dp)
                    ) {
                        if (editorValue.text.isEmpty()) {
                            Text(
                                text = stringResource(R.string.editor_placeholder),
                                style = TextStyle(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 14.sp,
                                    lineHeight = 22.sp,
                                    color = palette.faint
                                )
                            )
                        }
                        BasicTextField(
                            value = editorValue,
                            onValueChange = { editorValue = it },
                            textStyle = TextStyle(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 14.sp,
                                lineHeight = 22.sp,
                                color = palette.foreground
                            ),
                            cursorBrush = SolidColor(palette.accent),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("editor_text_input")
                        )
                    }
                }

                HorizontalDivider(color = palette.line)

                // Footer metrics bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(palette.card)
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "$lineCount lines  ·  $wordCount words  ·  ${editorValue.text.length} chars",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = palette.muted
                    )
                    Text(
                        text = if (isDirty) "Unsaved" else "UTF-8",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = if (isDirty) palette.accent else palette.faint
                    )
                }
            }
        }
    }

    if (showNewFileDialog) {
        AlertDialog(
            onDismissRequest = { showNewFileDialog = false },
            containerColor = palette.card,
            title = { Text(stringResource(R.string.editor_new_file), color = palette.foreground) },
            text = {
                OutlinedTextField(
                    value = modalNameInput,
                    onValueChange = { modalNameInput = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.editor_file_name)) },
                    placeholder = { Text("script.py or notes/todo.md") }
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val safe = workspace.sanitizeFileName(modalNameInput)
                        if (safe == null) {
                            notice = "Invalid file name."
                        } else {
                            val target = workspace.resolveSafe(workspace.rootDir, safe)
                            if (target != null) {
                                if (isDirty) saveCurrent()
                                workspace.writeText(target, "")
                                loadFile(target)
                            }
                        }
                        showNewFileDialog = false
                    }
                ) {
                    Text(stringResource(R.string.editor_create), color = palette.accent)
                }
            },
            dismissButton = {
                TextButton(onClick = { showNewFileDialog = false }) {
                    Text(stringResource(R.string.cancel), color = palette.muted)
                }
            }
        )
    }

    if (showRenameDialog) {
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            containerColor = palette.card,
            title = { Text(stringResource(R.string.editor_rename), color = palette.foreground) },
            text = {
                OutlinedTextField(
                    value = modalNameInput,
                    onValueChange = { modalNameInput = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.editor_file_name)) }
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val safe = workspace.sanitizeFileName(modalNameInput)
                        val dest = safe?.let { workspace.resolveSafe(workspace.rootDir, it) }
                        if (dest == null) {
                            notice = "Invalid file name."
                        } else {
                            dest.parentFile?.mkdirs()
                            if (activeFile.renameTo(dest)) {
                                files = workspace.listAllFiles()
                                activeFile = dest
                                notice = "Renamed to ${dest.name}"
                            } else {
                                notice = "Rename failed."
                            }
                        }
                        showRenameDialog = false
                    }
                ) {
                    Text(stringResource(R.string.done), color = palette.accent)
                }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) {
                    Text(stringResource(R.string.cancel), color = palette.muted)
                }
            }
        )
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            containerColor = palette.card,
            title = { Text(stringResource(R.string.editor_delete), color = palette.foreground) },
            text = { Text("Delete '${activeFile.name}' from the workspace?", color = palette.muted) },
            confirmButton = {
                TextButton(
                    onClick = {
                        workspace.deletePath(activeFile, recursive = false)
                        files = workspace.listAllFiles()
                        val next = files.firstOrNull() ?: File(workspace.rootDir, WorkspaceStore.DEFAULT_FILE_NAME)
                        loadFile(next)
                        showDeleteDialog = false
                    }
                ) {
                    Text(stringResource(R.string.editor_delete), color = palette.danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text(stringResource(R.string.cancel), color = palette.muted)
                }
            }
        )
    }
}
