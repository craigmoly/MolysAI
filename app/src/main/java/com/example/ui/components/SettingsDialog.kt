package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.BuildConfig
import com.example.R
import com.example.ai.ensureDebugAppCheckToken
import com.example.data.SettingsRepository
import com.example.model.AiProvider
import com.example.model.AppSettings
import com.example.model.MemoryItem
import com.example.model.ResponseSpeed
import com.example.model.VoiceOption
import com.example.ui.theme.LocalMolysPalette
import kotlinx.coroutines.delay

@Composable
fun SettingsDialog(
    settings: AppSettings,
    cloudflareConfigured: Boolean,
    userDisplayName: String?,
    userEmail: String?,
    busy: Boolean,
    attaching: Boolean,
    listening: Boolean,
    confirmClear: Boolean,
    transferNotice: String?,
    isPreviewingVoice: Boolean,
    onAiProviderSelected: (AiProvider) -> Unit,
    onResponseSpeedSelected: (ResponseSpeed) -> Unit,
    onCustomInstructionsChanged: (String) -> Unit,
    memories: List<MemoryItem> = emptyList(),
    onMemoryEnabledChanged: (Boolean) -> Unit = {},
    onAddMemory: (String) -> Unit = {},
    onRemoveMemory: (String) -> Unit = {},
    onClearMemories: () -> Unit = {},
    onVoiceSelected: (VoiceOption) -> Unit,
    onPreviewVoice: (VoiceOption) -> Unit,
    onSpeakRepliesChanged: (Boolean) -> Unit,
    onOpenConnectors: () -> Unit,
    onExportChats: () -> Unit,
    onImportChats: () -> Unit,
    onClearAll: () -> Unit,
    onSignOut: () -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalMolysPalette.current
    var voiceMenuExpanded by remember { mutableStateOf(false) }
    var instructionsField by remember {
        mutableStateOf(
            TextFieldValue(
                text = settings.customInstructions,
                selection = TextRange(settings.customInstructions.length)
            )
        )
    }
    var instructionsSavedFlash by remember { mutableStateOf(false) }
    LaunchedEffect(settings.customInstructions) {
        if (settings.customInstructions != instructionsField.text.trim()) {
            instructionsField = TextFieldValue(
                text = settings.customInstructions,
                selection = TextRange(settings.customInstructions.length)
            )
        }
    }
    LaunchedEffect(instructionsSavedFlash) {
        if (instructionsSavedFlash) {
            delay(1_500L)
            instructionsSavedFlash = false
        }
    }
    val hasUnsavedInstructions = instructionsField.text.trim() != settings.customInstructions.trim()
    val closeWithSave: () -> Unit = {
        if (hasUnsavedInstructions) {
            onCustomInstructionsChanged(instructionsField.text)
        }
        onDismiss()
    }

    Dialog(
        onDismissRequest = closeWithSave,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(palette.card)
                .border(1.dp, palette.line, RoundedCornerShape(16.dp))
                .verticalScroll(rememberScrollState())
                .padding(20.dp)
        ) {
            Text(
                text = stringResource(R.string.settings_title),
                style = MaterialTheme.typography.headlineMedium,
                color = palette.foreground
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.chats_sync_to_account),
                style = MaterialTheme.typography.bodyMedium,
                color = palette.muted
            )

            Spacer(modifier = Modifier.height(14.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .border(1.dp, palette.line, RoundedCornerShape(10.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = stringResource(R.string.account_label),
                    style = MaterialTheme.typography.labelLarge,
                    color = palette.foreground
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val initial = (userDisplayName?.trim()?.firstOrNull()
                        ?: userEmail?.trim()?.firstOrNull())?.uppercaseChar()?.toString()
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(palette.accent.copy(alpha = 0.18f))
                            .border(1.dp, palette.accent.copy(alpha = 0.4f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        if (initial != null) {
                            Text(
                                text = initial,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = palette.accent
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Outlined.Person,
                                contentDescription = null,
                                tint = palette.accent,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        if (!userDisplayName.isNullOrBlank()) {
                            Text(
                                text = userDisplayName,
                                style = MaterialTheme.typography.bodyLarge,
                                color = palette.foreground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (!userEmail.isNullOrBlank()) {
                            Text(
                                text = userEmail,
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.muted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = onSignOut,
                        shape = RoundedCornerShape(10.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, palette.line),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.foreground),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("sign_out_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.Logout,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.sign_out),
                            maxLines = 1
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = stringResource(R.string.ai_engine_label),
                style = MaterialTheme.typography.labelLarge,
                color = palette.foreground
            )
            Spacer(modifier = Modifier.height(8.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .border(1.dp, palette.line, RoundedCornerShape(10.dp))
                    .padding(12.dp)
            ) {
                Text(
                    text = stringResource(R.string.ai_service_description),
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.muted
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = stringResource(R.string.response_speed_label),
                style = MaterialTheme.typography.labelLarge,
                color = palette.foreground
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ResponseSpeed.entries.forEach { speed ->
                    val selected = speed == settings.responseSpeed
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) palette.accent.copy(alpha = 0.16f) else palette.card2)
                            .border(
                                width = 1.dp,
                                color = if (selected) palette.accent else palette.line,
                                shape = RoundedCornerShape(10.dp)
                            )
                            .clickable { onResponseSpeedSelected(speed) }
                            .minimumInteractiveComponentSize()
                            .padding(horizontal = 8.dp, vertical = 10.dp)
                            .testTag("speed_${speed.id}"),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = speed.label,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = if (selected) palette.accent else palette.foreground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = null,
                                    tint = palette.accent,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                        Text(
                            text = speed.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.muted,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .border(1.dp, palette.line, RoundedCornerShape(10.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = stringResource(R.string.custom_instructions_label),
                    style = MaterialTheme.typography.labelLarge,
                    color = palette.foreground
                )
                Text(
                    text = stringResource(R.string.custom_instructions_helper),
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.muted
                )
                OutlinedTextField(
                    value = instructionsField,
                    onValueChange = { updated ->
                        val clipped = if (updated.text.length > SettingsRepository.MAX_CUSTOM_INSTRUCTIONS_CHARS) {
                            updated.copy(text = updated.text.take(SettingsRepository.MAX_CUSTOM_INSTRUCTIONS_CHARS))
                        } else {
                            updated
                        }
                        instructionsField = clipped
                    },
                    placeholder = {
                        Text(
                            text = stringResource(R.string.custom_instructions_placeholder),
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.faint
                        )
                    },
                    minLines = 2,
                    maxLines = 5,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = palette.accent,
                        unfocusedBorderColor = palette.line,
                        focusedTextColor = palette.foreground,
                        unfocusedTextColor = palette.foreground,
                        cursorColor = palette.accent,
                        focusedContainerColor = palette.card2,
                        unfocusedContainerColor = palette.card2
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_instructions_input")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "${instructionsField.text.length} / ${SettingsRepository.MAX_CUSTOM_INSTRUCTIONS_CHARS}",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.muted
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (instructionsField.text.isNotEmpty()) {
                            TextButton(
                                onClick = {
                                    instructionsField = TextFieldValue("")
                                    onCustomInstructionsChanged("")
                                    instructionsSavedFlash = true
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("custom_instructions_clear_button")
                            ) {
                                Text(
                                    text = stringResource(R.string.custom_instructions_clear),
                                    color = palette.muted
                                )
                            }
                        }
                        TextButton(
                            onClick = {
                                onCustomInstructionsChanged(instructionsField.text)
                                instructionsSavedFlash = true
                            },
                            enabled = hasUnsavedInstructions || instructionsSavedFlash,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("custom_instructions_save_button")
                        ) {
                            Text(
                                text = stringResource(
                                    if (instructionsSavedFlash && !hasUnsavedInstructions) {
                                        R.string.custom_instructions_saved
                                    } else {
                                        R.string.custom_instructions_save
                                    }
                                ),
                                color = if (hasUnsavedInstructions || instructionsSavedFlash) palette.accent else palette.faint
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            var newMemoryField by remember { mutableStateOf(TextFieldValue("")) }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .border(1.dp, palette.line, RoundedCornerShape(10.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.memory_section_title),
                            style = MaterialTheme.typography.labelLarge,
                            color = palette.foreground
                        )
                        Text(
                            text = stringResource(R.string.memory_section_helper_cloud),
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.muted
                        )
                    }
                    Switch(
                        checked = settings.memoryEnabled,
                        onCheckedChange = onMemoryEnabledChanged,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = palette.accentForeground,
                            checkedTrackColor = palette.accent,
                            uncheckedThumbColor = palette.muted,
                            uncheckedTrackColor = palette.card2
                        ),
                        modifier = Modifier.testTag("memory_enabled_switch")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = newMemoryField,
                        onValueChange = { updated ->
                            newMemoryField = if (updated.text.length > SettingsRepository.MAX_MEMORY_ITEM_CHARS) {
                                updated.copy(text = updated.text.take(SettingsRepository.MAX_MEMORY_ITEM_CHARS))
                            } else {
                                updated
                            }
                        },
                        placeholder = {
                            Text(
                                text = stringResource(R.string.memory_add_placeholder),
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.faint
                            )
                        },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = palette.accent,
                            unfocusedBorderColor = palette.line,
                            focusedTextColor = palette.foreground,
                            unfocusedTextColor = palette.foreground,
                            cursorColor = palette.accent,
                            focusedContainerColor = palette.card2,
                            unfocusedContainerColor = palette.card2
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("memory_add_input")
                    )
                    OutlinedButton(
                        onClick = {
                            val text = newMemoryField.text.trim()
                            if (text.length >= 3) {
                                onAddMemory(text)
                                newMemoryField = TextFieldValue("")
                            }
                        },
                        enabled = newMemoryField.text.trim().length >= 3,
                        shape = RoundedCornerShape(10.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, palette.line),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.foreground),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("memory_add_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.memory_add_button))
                    }
                }

                if (memories.isEmpty()) {
                    Text(
                        text = stringResource(R.string.memory_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.muted
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        memories.forEach { item ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(palette.card2)
                                    .padding(start = 10.dp, end = 2.dp, top = 2.dp, bottom = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = item.text,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.foreground,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = { onRemoveMemory(item.id) },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("memory_delete_${item.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.DeleteOutline,
                                        contentDescription = stringResource(R.string.memory_delete_desc),
                                        tint = palette.muted,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(
                            onClick = onClearMemories,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("memory_clear_all_button")
                        ) {
                            Text(
                                text = stringResource(R.string.memory_clear_all),
                                color = palette.danger
                            )
                        }
                    }
                }
            }

            if (BuildConfig.DEBUG) {
                Spacer(modifier = Modifier.height(12.dp))
                DebugAppCheckTokenCard()
            }

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = stringResource(R.string.voice_label),
                style = MaterialTheme.typography.labelLarge,
                color = palette.foreground
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .border(1.dp, palette.line, RoundedCornerShape(10.dp))
                            .clickable { voiceMenuExpanded = true }
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                            .testTag("voice_selector_button"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = settings.voice.label,
                                style = MaterialTheme.typography.bodyLarge,
                                color = palette.foreground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = settings.voice.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.muted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            imageVector = Icons.Filled.ArrowDropDown,
                            contentDescription = null,
                            tint = palette.muted
                        )
                    }
                    DropdownMenu(
                        expanded = voiceMenuExpanded,
                        onDismissRequest = { voiceMenuExpanded = false },
                        modifier = Modifier.background(palette.card2)
                    ) {
                        VoiceOption.entries.forEach { voice ->
                            val selected = voice == settings.voice
                            DropdownMenuItem(
                                text = {
                                    Column {
                                        Text(
                                            text = voice.label,
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = if (selected) palette.accent else palette.foreground
                                        )
                                        Text(
                                            text = voice.description,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = palette.muted
                                        )
                                    }
                                },
                                trailingIcon = if (selected) {
                                    {
                                        Icon(
                                            imageVector = Icons.Filled.Check,
                                            contentDescription = null,
                                            tint = palette.accent,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                } else {
                                    null
                                },
                                onClick = {
                                    voiceMenuExpanded = false
                                    onVoiceSelected(voice)
                                }
                            )
                        }
                    }
                }
                IconButton(
                    onClick = { onPreviewVoice(settings.voice) },
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isPreviewingVoice) palette.accent else palette.card2)
                        .border(1.dp, if (isPreviewingVoice) palette.accent else palette.line, RoundedCornerShape(10.dp))
                        .testTag("preview_voice_button")
                ) {
                    Icon(
                        imageVector = if (isPreviewingVoice) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                        contentDescription = stringResource(
                            if (isPreviewingVoice) R.string.voice_stop_preview else R.string.voice_preview
                        ),
                        tint = if (isPreviewingVoice) palette.accentForeground else palette.foreground,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.voice_picker_helper),
                style = MaterialTheme.typography.bodySmall,
                color = palette.muted
            )

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .border(1.dp, palette.line, RoundedCornerShape(10.dp))
                    .clickable { onSpeakRepliesChanged(!settings.speakReplies) }
                    .minimumInteractiveComponentSize()
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .testTag("speak_replies_row"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.speak_replies_label),
                    style = MaterialTheme.typography.labelLarge,
                    color = palette.foreground
                )
                Switch(
                    checked = settings.speakReplies,
                    onCheckedChange = onSpeakRepliesChanged,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = palette.accentForeground,
                        checkedTrackColor = palette.accent,
                        uncheckedThumbColor = palette.muted,
                        uncheckedTrackColor = palette.card2
                    ),
                    modifier = Modifier.testTag("speak_replies_switch")
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .border(1.dp, palette.line, RoundedCornerShape(10.dp))
                    .padding(12.dp)
            ) {
                Text(
                    text = stringResource(R.string.chat_backup_title),
                    style = MaterialTheme.typography.labelLarge,
                    color = palette.foreground
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.chat_backup_description),
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.muted
                )
                Spacer(modifier = Modifier.height(12.dp))
                val transferDisabled = busy || attaching || listening
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onExportChats,
                        enabled = !transferDisabled,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, palette.line),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.foreground),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("export_chats_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Download,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.export_chats),
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                        )
                    }
                    OutlinedButton(
                        onClick = onImportChats,
                        enabled = !transferDisabled,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, palette.line),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.foreground),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("import_chats_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Upload,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.import_chats),
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                        )
                    }
                }
                if (!transferNotice.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = transferNotice,
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.muted
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedButton(
                onClick = onOpenConnectors,
                shape = RoundedCornerShape(10.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, palette.line),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.foreground),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("open_connectors_button")
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("MolysAI Connectors")
                    Text(
                        "Connect GitHub and other services",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.muted
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedButton(
                onClick = onClearAll,
                shape = RoundedCornerShape(10.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, palette.line),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.danger),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("clear_all_button")
            ) {
                Text(
                    text = if (confirmClear) {
                        stringResource(R.string.tap_again_to_clear)
                    } else {
                        stringResource(R.string.clear_all_conversations)
                    }
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Button(
                onClick = closeWithSave,
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = palette.accent,
                    contentColor = palette.accentForeground
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("settings_done_button")
            ) {
                Text(stringResource(R.string.done))
            }
        }
    }
}

@Composable
private fun DebugAppCheckTokenCard() {
    val palette = LocalMolysPalette.current
    val context = LocalContext.current
    var debugToken by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }
    var copied by remember { mutableStateOf(false) }

    LaunchedEffect(context) {
        ensureDebugAppCheckToken(context) { token ->
            debugToken = token
            loading = false
        }
    }

    LaunchedEffect(copied) {
        if (copied) {
            delay(2_000L)
            copied = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .border(1.dp, palette.line, RoundedCornerShape(10.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = stringResource(R.string.app_check_debug_title),
            style = MaterialTheme.typography.labelLarge,
            color = palette.foreground
        )
        Text(
            text = stringResource(R.string.app_check_debug_description),
            style = MaterialTheme.typography.bodyMedium,
            color = palette.muted
        )
        val tokenValue = debugToken
        if (!tokenValue.isNullOrBlank()) {
            Text(
                text = tokenValue,
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                color = palette.foreground,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(palette.card2)
                    .padding(horizontal = 10.dp, vertical = 8.dp)
                    .testTag("app_check_debug_token_text")
            )
            OutlinedButton(
                onClick = {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    clipboard?.setPrimaryClip(ClipData.newPlainText("Firebase App Check debug token", tokenValue))
                    copied = true
                },
                shape = RoundedCornerShape(10.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, palette.line),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.foreground),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("copy_app_check_debug_token_button")
            ) {
                Icon(
                    imageVector = if (copied) Icons.Filled.Check else Icons.Outlined.ContentCopy,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (copied) {
                        stringResource(R.string.app_check_debug_copied)
                    } else {
                        stringResource(R.string.app_check_debug_copy)
                    }
                )
            }
        } else {
            Text(
                text = if (loading) {
                    stringResource(R.string.app_check_debug_pending)
                } else {
                    stringResource(R.string.app_check_debug_unavailable)
                },
                style = MaterialTheme.typography.bodySmall,
                color = palette.muted
            )
        }
    }
}

