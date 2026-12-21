package com.example.ui.components

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.outlined.FolderOpen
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.SettingsRepository
import com.example.tools.ApprovedDocument
import com.example.tools.ApprovedFolderAccess
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalMolysPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class FolderCrumb(val documentId: String, val name: String)

private const val MAX_LOCAL_PREVIEW_BYTES = 120 * 1024

@Composable
fun ApprovedFolderDialog(
    onAskAiAboutFile: ((fileName: String, content: String) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val palette = LocalMolysPalette.current
    val scope = rememberCoroutineScope()
    val settingsRepo = remember { SettingsRepository(context) }
    val folderAccess = remember { ApprovedFolderAccess(context.contentResolver) }

    var approvedTreeUri by remember { mutableStateOf<Uri?>(null) }
    var initialized by remember { mutableStateOf(false) }
    var folderStack by remember { mutableStateOf<List<FolderCrumb>>(emptyList()) }
    var documents by remember { mutableStateOf<List<ApprovedDocument>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var refreshTick by remember { mutableIntStateOf(0) }

    var previewDoc by remember { mutableStateOf<ApprovedDocument?>(null) }
    var previewText by remember { mutableStateOf<String?>(null) }
    var previewError by remember { mutableStateOf<String?>(null) }

    var errorMessage by remember { mutableStateOf<String?>(null) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    var showCreateDialog by remember { mutableStateOf(false) }
    var pendingDeleteDoc by remember { mutableStateOf<ApprovedDocument?>(null) }
    var confirmRelease by remember { mutableStateOf(false) }

    val folderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val data = result.data
            val uri = data?.data
            if (uri != null) {
                scope.launch {
                    try {
                        val oldUri = approvedTreeUri
                        val flags = data.flags
                        folderAccess.rememberGrant(uri, flags)
                        if (oldUri != null && oldUri != uri) {
                            runCatching { folderAccess.releaseGrant(oldUri) }
                        }
                        settingsRepo.setApprovedFolderUri(uri.toString())
                        approvedTreeUri = uri
                        val rootId = DocumentsContract.getTreeDocumentId(uri)
                        folderStack = listOf(FolderCrumb(rootId, friendlyFolderName(uri)))
                        previewDoc = null
                        previewText = null
                        previewError = null
                        errorMessage = null
                        statusMessage = "Folder access saved."
                        refreshTick++
                    } catch (e: Exception) {
                        errorMessage = e.message ?: "Could not save folder access."
                    }
                }
            }
        }
    }

    fun launchFolderPicker() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
            addFlags(
                Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                    Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
            )
        }
        folderPicker.launch(intent)
    }

    LaunchedEffect(Unit) {
        val saved = settingsRepo.approvedFolderUri.firstOrNull()
        val parsed = saved?.let { runCatching { Uri.parse(it) }.getOrNull() }
        if (parsed != null && folderAccess.hasPersistedAccess(parsed)) {
            approvedTreeUri = parsed
            val rootId = DocumentsContract.getTreeDocumentId(parsed)
            folderStack = listOf(FolderCrumb(rootId, friendlyFolderName(parsed)))
        } else if (saved != null) {
            settingsRepo.setApprovedFolderUri(null)
        }
        initialized = true
    }

    LaunchedEffect(approvedTreeUri, folderStack.lastOrNull()?.documentId, refreshTick) {
        val uri = approvedTreeUri ?: run {
            documents = emptyList()
            return@LaunchedEffect
        }
        val parentId = folderStack.lastOrNull()?.documentId ?: DocumentsContract.getTreeDocumentId(uri)
        loading = true
        errorMessage = null
        try {
            documents = withContext(Dispatchers.IO) {
                folderAccess.listChildren(uri, parentId)
            }
        } catch (e: Exception) {
            errorMessage = e.message ?: "Could not read this folder."
            documents = emptyList()
        } finally {
            loading = false
        }
    }

    fun openDocument(doc: ApprovedDocument) {
        val uri = approvedTreeUri ?: return
        if (doc.isDirectory) {
            folderStack = folderStack + FolderCrumb(doc.documentId, doc.name)
            previewDoc = null
            previewText = null
            previewError = null
            return
        }
        previewDoc = doc
        previewText = null
        previewError = null
        statusMessage = null
        scope.launch {
            if (!isLikelyTextFile(doc)) {
                previewError = context.getString(R.string.local_folder_no_preview)
                return@launch
            }
            loading = true
            try {
                val text = withContext(Dispatchers.IO) {
                    val stream = folderAccess.openForRead(uri, doc.documentId)
                        ?: throw IllegalStateException("Could not open file.")
                    stream.use { input ->
                        val buffer = ByteArray(MAX_LOCAL_PREVIEW_BYTES + 1)
                        var total = 0
                        while (total < buffer.size) {
                            val read = input.read(buffer, total, buffer.size - total)
                            if (read <= 0) break
                            total += read
                        }
                        val truncated = total > MAX_LOCAL_PREVIEW_BYTES
                        val count = if (truncated) MAX_LOCAL_PREVIEW_BYTES else total
                        val decoded = String(buffer, 0, count, Charsets.UTF_8)
                        if (truncated) "$decoded\n\n… [Preview truncated at 120 KB]" else decoded
                    }
                }
                previewText = text
            } catch (e: Exception) {
                previewError = e.message ?: "Could not read file."
            } finally {
                loading = false
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        BackHandler {
            when {
                previewDoc != null -> {
                    previewDoc = null
                    previewText = null
                    previewError = null
                }
                folderStack.size > 1 -> folderStack = folderStack.dropLast(1)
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
                    if (previewDoc != null || folderStack.size > 1) {
                        IconButton(
                            onClick = {
                                if (previewDoc != null) {
                                    previewDoc = null
                                    previewText = null
                                    previewError = null
                                } else {
                                    folderStack = folderStack.dropLast(1)
                                }
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("local_folder_back_button")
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
                            text = previewDoc?.name ?: stringResource(R.string.local_folder_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.foreground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (approvedTreeUri != null && previewDoc == null) {
                            Text(
                                text = folderStack.joinToString(" / ") { it.name },
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.muted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (approvedTreeUri != null && previewDoc == null) {
                        IconButton(
                            onClick = { refreshTick++ },
                            enabled = !loading,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("local_folder_refresh_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = stringResource(R.string.local_folder_refresh),
                                tint = palette.muted
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("local_folder_close_button")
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
                    !initialized -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = palette.accent)
                    }
                    approvedTreeUri == null -> Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.FolderOpen,
                            contentDescription = null,
                            tint = palette.accent,
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(Modifier.height(14.dp))
                        Text(
                            text = stringResource(R.string.local_folder_empty_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.foreground
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.local_folder_empty_desc),
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.muted
                        )
                        Spacer(Modifier.height(20.dp))
                        Button(
                            onClick = ::launchFolderPicker,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = palette.accent,
                                contentColor = palette.accentForeground
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("local_folder_choose_button")
                        ) {
                            Icon(Icons.Outlined.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.local_folder_choose))
                        }
                    }
                    previewDoc != null -> {
                        val doc = previewDoc!!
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
                                        doc.mimeType.ifBlank { null },
                                        doc.sizeBytes?.let(::formatFileSize)
                                    ).joinToString(" · ").ifBlank { "File" },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.muted,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                OutlinedButton(
                                    onClick = { pendingDeleteDoc = doc },
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, palette.danger.copy(alpha = 0.5f)),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("local_folder_delete_button")
                                ) {
                                    Icon(Icons.Outlined.Delete, contentDescription = null, tint = palette.danger, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(stringResource(R.string.local_folder_delete), color = palette.danger)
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
                                    loading -> CircularProgressIndicator(
                                        color = palette.accent,
                                        modifier = Modifier.align(Alignment.Center)
                                    )
                                    previewError != null -> Text(
                                        text = previewError.orEmpty(),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = palette.muted,
                                        modifier = Modifier.align(Alignment.Center)
                                    )
                                    else -> Text(
                                        text = previewText.orEmpty().ifEmpty { "(Empty file)" },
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
                            if (onAskAiAboutFile != null && !previewText.isNullOrBlank()) {
                                Button(
                                    onClick = { onAskAiAboutFile(doc.name, previewText.orEmpty()) },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = palette.accent,
                                        contentColor = palette.accentForeground
                                    ),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("local_folder_ask_ai_button")
                                ) {
                                    Icon(Icons.Outlined.ChatBubbleOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(stringResource(R.string.local_folder_ask_ai))
                                }
                            }
                        }
                    }
                    else -> Column(modifier = Modifier.fillMaxSize()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { showCreateDialog = true },
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.6f)),
                                contentPadding = PaddingValues(horizontal = 10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("local_folder_new_file_button")
                            ) {
                                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp), tint = palette.foreground)
                                Spacer(Modifier.width(4.dp))
                                Text(stringResource(R.string.local_folder_new_file), color = palette.foreground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            OutlinedButton(
                                onClick = ::launchFolderPicker,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, palette.line),
                                contentPadding = PaddingValues(horizontal = 10.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("local_folder_change_button")
                            ) {
                                Text(stringResource(R.string.local_folder_change), color = palette.foreground)
                            }
                            OutlinedButton(
                                onClick = { confirmRelease = true },
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, palette.line),
                                contentPadding = PaddingValues(horizontal = 10.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("local_folder_release_button")
                            ) {
                                Text(stringResource(R.string.local_folder_remove), color = palette.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        if (loading) {
                            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(color = palette.accent)
                            }
                        } else if (documents.isEmpty()) {
                            Box(
                                modifier = Modifier.weight(1f).fillMaxWidth().padding(24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = stringResource(R.string.local_folder_empty_dir),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = palette.muted
                                )
                            }
                        } else {
                            LazyColumn(
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f).fillMaxWidth()
                            ) {
                                items(documents, key = { it.documentId }) { doc ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(palette.card)
                                            .border(1.dp, palette.line, RoundedCornerShape(12.dp))
                                            .clickable { openDocument(doc) }
                                            .padding(horizontal = 12.dp, vertical = 12.dp)
                                            .testTag("local_doc_${doc.name}"),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (doc.isDirectory) Icons.Outlined.Folder else Icons.Outlined.Description,
                                            contentDescription = if (doc.isDirectory) "Folder" else "File",
                                            tint = if (doc.isDirectory) palette.accent else palette.muted,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = doc.name,
                                                style = MaterialTheme.typography.bodyMedium.copy(
                                                    fontWeight = if (doc.isDirectory) FontWeight.Medium else FontWeight.Normal
                                                ),
                                                color = palette.foreground,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (!doc.isDirectory && doc.sizeBytes != null) {
                                                Text(
                                                    text = formatFileSize(doc.sizeBytes),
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
                }
            }
        }
    }

    if (showCreateDialog && approvedTreeUri != null) {
        var nameField by remember { mutableStateOf(TextFieldValue("note.txt")) }
        var bodyField by remember { mutableStateOf(TextFieldValue("")) }
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            containerColor = palette.card,
            title = { Text("Create text file", color = palette.foreground) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = nameField,
                        onValueChange = { nameField = it },
                        label = { Text("File name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("local_folder_create_name_input")
                    )
                    OutlinedTextField(
                        value = bodyField,
                        onValueChange = { bodyField = it },
                        label = { Text("Initial text (optional)") },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth().testTag("local_folder_create_body_input")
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
                        val uri = approvedTreeUri ?: return@Button
                        val parentId = folderStack.lastOrNull()?.documentId ?: DocumentsContract.getTreeDocumentId(uri)
                        showCreateDialog = false
                        scope.launch {
                            loading = true
                            errorMessage = null
                            try {
                                withContext(Dispatchers.IO) {
                                    val created = folderAccess.createTextFile(uri, parentId, fileName)
                                    if (content.isNotEmpty()) {
                                        context.contentResolver.openOutputStream(created, "wt")?.use { out ->
                                            out.write(content.toByteArray(Charsets.UTF_8))
                                        }
                                    }
                                }
                                statusMessage = "Created '$fileName'."
                                refreshTick++
                            } catch (e: Exception) {
                                errorMessage = e.message ?: "Could not create file."
                            } finally {
                                loading = false
                            }
                        }
                    },
                    enabled = nameField.text.trim().isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.accent,
                        contentColor = palette.accentForeground
                    ),
                    modifier = Modifier.testTag("local_folder_confirm_create_button")
                ) {
                    Text("Create")
                }
            }
        )
    }

    pendingDeleteDoc?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDeleteDoc = null },
            containerColor = palette.card,
            title = { Text("Delete '${target.name}'?", color = palette.foreground) },
            text = { Text("This removes the file from your approved folder.", color = palette.muted) },
            dismissButton = {
                TextButton(onClick = { pendingDeleteDoc = null }) {
                    Text(stringResource(R.string.cancel), color = palette.muted)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingDeleteDoc = null
                        val uri = approvedTreeUri ?: return@Button
                        scope.launch {
                            loading = true
                            errorMessage = null
                            try {
                                val deleted = withContext(Dispatchers.IO) {
                                    folderAccess.delete(uri, target.documentId)
                                }
                                if (deleted) {
                                    previewDoc = null
                                    previewText = null
                                    previewError = null
                                    statusMessage = "Deleted '${target.name}'."
                                    refreshTick++
                                } else {
                                    errorMessage = "Could not delete '${target.name}'."
                                }
                            } catch (e: Exception) {
                                errorMessage = e.message ?: "Could not delete file."
                            } finally {
                                loading = false
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.danger,
                        contentColor = palette.foreground
                    ),
                    modifier = Modifier.testTag("local_folder_confirm_delete_button")
                ) {
                    Text(stringResource(R.string.local_folder_delete))
                }
            }
        )
    }

    if (confirmRelease) {
        AlertDialog(
            onDismissRequest = { confirmRelease = false },
            containerColor = palette.card,
            title = { Text("Release folder access?", color = palette.foreground) },
            text = {
                Text(
                    "MolysAI will forget this folder permission. Your files will stay untouched on your device.",
                    color = palette.muted
                )
            },
            dismissButton = {
                TextButton(onClick = { confirmRelease = false }) {
                    Text(stringResource(R.string.cancel), color = palette.muted)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmRelease = false
                        val uri = approvedTreeUri
                        scope.launch {
                            if (uri != null) {
                                runCatching { folderAccess.releaseGrant(uri) }
                            }
                            settingsRepo.setApprovedFolderUri(null)
                            approvedTreeUri = null
                            folderStack = emptyList()
                            documents = emptyList()
                            previewDoc = null
                            previewText = null
                            previewError = null
                            statusMessage = "Folder access released."
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.accent,
                        contentColor = palette.accentForeground
                    ),
                    modifier = Modifier.testTag("local_folder_confirm_release_button")
                ) {
                    Text(stringResource(R.string.local_folder_remove))
                }
            }
        )
    }
}

private fun friendlyFolderName(uri: Uri): String {
    val docId = runCatching { DocumentsContract.getTreeDocumentId(uri) }.getOrNull().orEmpty()
    val segment = docId.substringAfterLast(':').substringAfterLast('/').trim()
    return segment.ifBlank { "Folder" }
}

private fun isLikelyTextFile(doc: ApprovedDocument): Boolean {
    val mime = doc.mimeType.lowercase()
    if (mime.startsWith("text/") || mime in setOf(
            "application/json",
            "application/xml",
            "application/javascript",
            "application/x-yaml",
            "application/yaml",
            "application/markdown"
        )
    ) return true
    val ext = doc.name.substringAfterLast('.', "").lowercase()
    return ext in setOf(
        "txt", "md", "json", "xml", "yaml", "yml", "toml", "csv", "log",
        "kt", "kts", "java", "js", "ts", "tsx", "jsx", "py", "rs", "go",
        "html", "css", "sh", "sql", "gradle", "properties", "env", "ini"
    )
}

private fun formatFileSize(bytes: Long): String = when {
    bytes < 1024L -> "$bytes B"
    bytes < 1024L * 1024L -> "${"%.1f".format(bytes / 1024.0)} KB"
    else -> "${"%.1f".format(bytes / (1024.0 * 1024.0))} MB"
}
