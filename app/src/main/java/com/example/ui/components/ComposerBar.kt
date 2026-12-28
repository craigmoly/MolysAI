package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AttachedFile
import com.example.model.ChatMode
import com.example.model.ImageAttachment
import com.example.model.ResponseSpeed
import com.example.ui.theme.LocalMolysPalette

@Composable
fun ComposerBar(
    mode: ChatMode,
    draft: String,
    draftRevision: Int,
    pendingImage: ImageAttachment?,
    pendingFiles: List<AttachedFile>,
    busy: Boolean,
    attaching: Boolean,
    listening: Boolean,
    editing: Boolean,
    error: String?,
    onModeChange: (ChatMode) -> Unit,
    onDraftChange: (String) -> Unit,
    onPickPhoto: () -> Unit,
    onTakePhoto: () -> Unit = {},
    onPickFiles: () -> Unit,
    onRemoveImage: () -> Unit,
    onRemoveFiles: () -> Unit,
    onCancelEdit: () -> Unit,
    onStartOrStopVoice: () -> Unit,
    onCancelVoice: () -> Unit,
    onSubmit: () -> Unit,
    onStopAll: () -> Unit,
    liveWebEnabled: Boolean = false,
    onToggleLiveWeb: () -> Unit = {},
    voiceLoopEnabled: Boolean = false,
    onToggleVoiceLoop: () -> Unit = {},
    responseSpeed: ResponseSpeed = ResponseSpeed.QUALITY,
    onCycleResponseSpeed: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val palette = LocalMolysPalette.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    var attachMenuOpen by remember { mutableStateOf(false) }
    var inputFocused by remember { mutableStateOf(false) }
    val imeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0

    val dismissKeyboard: () -> Unit = {
        focusManager.clearFocus()
        keyboardController?.hide()
    }

    LaunchedEffect(busy) {
        if (busy) {
            dismissKeyboard()
        }
    }

    // Keep IME state synchronous in the composable so async StateFlow emissions
    // never overwrite in-flight keystrokes or duplicate composing characters.
    var textFieldValue by remember {
        mutableStateOf(TextFieldValue(text = draft, selection = TextRange(draft.length)))
    }
    LaunchedEffect(draftRevision) {
        if (textFieldValue.text != draft) {
            textFieldValue = TextFieldValue(text = draft, selection = TextRange(draft.length))
        }
    }

    val canSend = !attaching && (
        textFieldValue.text.trim().isNotEmpty() || pendingImage != null || pendingFiles.isNotEmpty()
    )

    val placeholder = when (mode) {
        ChatMode.VOICE -> stringResource(R.string.placeholder_voice)
        ChatMode.APP -> stringResource(R.string.placeholder_app)
        ChatMode.ASK -> stringResource(R.string.placeholder_ask)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .border(width = 1.dp, color = palette.line, shape = RoundedCornerShape(topStart = 0.dp, topEnd = 0.dp))
            .background(palette.background)
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        if (!error.isNullOrBlank()) {
            Text(
                text = error,
                style = MaterialTheme.typography.bodyMedium,
                color = palette.danger,
                modifier = Modifier.padding(bottom = 8.dp)
            )
        }

        if (editing) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.editing_a_message),
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.muted
                )
                TextButton(onClick = onCancelEdit) {
                    Text(
                        text = stringResource(R.string.cancel),
                        color = palette.foreground
                    )
                }
            }
        }

        FrozenAskBoxOverlay(
            active = busy || listening,
            pausedForInput = inputFocused || imeVisible,
            cornerRadius = 20.dp,
            modifier = Modifier.testTag("composer_frozen_overlay")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 8.dp, end = 8.dp, top = 10.dp, bottom = 8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(start = 2.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    ChatMode.entries.forEach { item ->
                        val selected = mode == item
                        Surface(
                            color = if (selected) palette.accent else Color.Transparent,
                            contentColor = if (selected) palette.accentForeground else palette.foreground.copy(alpha = 0.85f),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onModeChange(item) }
                                .testTag("mode_${item.wireName}")
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = item.label,
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                    }
                    if (mode != ChatMode.APP) {
                        Spacer(modifier = Modifier.width(2.dp))
                        Surface(
                            color = if (liveWebEnabled) palette.accent.copy(alpha = 0.2f) else Color.Transparent,
                            contentColor = if (liveWebEnabled) palette.accent else palette.muted,
                            shape = RoundedCornerShape(8.dp),
                            border = androidx.compose.foundation.BorderStroke(
                                width = 1.dp,
                                color = if (liveWebEnabled) palette.accent else palette.line
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onToggleLiveWeb() }
                                .testTag("live_web_toggle")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Public,
                                    contentDescription = stringResource(R.string.web_toggle_desc),
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = stringResource(R.string.web_toggle_label),
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                    }
                    if (mode == ChatMode.VOICE) {
                        Spacer(modifier = Modifier.width(2.dp))
                        Surface(
                            color = if (voiceLoopEnabled) palette.accent.copy(alpha = 0.2f) else Color.Transparent,
                            contentColor = if (voiceLoopEnabled) palette.accent else palette.muted,
                            shape = RoundedCornerShape(8.dp),
                            border = androidx.compose.foundation.BorderStroke(
                                width = 1.dp,
                                color = if (voiceLoopEnabled) palette.accent else palette.line
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onToggleVoiceLoop() }
                                .testTag("voice_loop_toggle")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.RecordVoiceOver,
                                    contentDescription = stringResource(R.string.hands_free_desc),
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = stringResource(R.string.hands_free_label),
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    val speedIcon = when (responseSpeed) {
                        ResponseSpeed.FAST -> Icons.Outlined.Bolt
                        ResponseSpeed.QUALITY -> Icons.Outlined.AutoAwesome
                        ResponseSpeed.THINK -> Icons.Outlined.Psychology
                    }
                    val speedHighlighted = responseSpeed != ResponseSpeed.FAST
                    Surface(
                        color = if (responseSpeed == ResponseSpeed.THINK) {
                            palette.accent.copy(alpha = 0.2f)
                        } else {
                            Color.Transparent
                        },
                        contentColor = if (speedHighlighted) palette.accent else palette.muted,
                        shape = RoundedCornerShape(8.dp),
                        border = androidx.compose.foundation.BorderStroke(
                            width = 1.dp,
                            color = if (responseSpeed == ResponseSpeed.THINK) palette.accent else palette.line
                        ),
                        modifier = Modifier
                            .height(48.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onCycleResponseSpeed() }
                            .testTag("response_speed_toggle")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = speedIcon,
                                contentDescription = stringResource(
                                    R.string.response_speed_toggle_desc,
                                    responseSpeed.label
                                ),
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = responseSpeed.label,
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }

                if (pendingImage != null && pendingImage.dataUrl.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .padding(horizontal = 6.dp, vertical = 6.dp)
                ) {
                    DataUrlImage(
                        dataUrl = pendingImage.dataUrl,
                        contentDescription = pendingImage.name,
                        modifier = Modifier
                            .size(64.dp)
                            .clip(RoundedCornerShape(8.dp))
                    )
                    IconButton(
                        onClick = onRemoveImage,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .offset(x = 12.dp, y = (-12).dp)
                            .size(48.dp)
                            .testTag("remove_pending_image")
                    ) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(palette.accent),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = stringResource(R.string.remove_image),
                                tint = palette.accentForeground,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }

            if (pendingFiles.isNotEmpty()) {
                val label = if (pendingFiles.size == 1) {
                    val f = pendingFiles.first()
                    "${f.name}${if (f.truncated) " (first part only)" else ""}"
                } else {
                    val hasTrunc = pendingFiles.any { it.truncated }
                    "${pendingFiles.size} files attached${if (hasTrunc) " (some first part only)" else ""}"
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 4.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(palette.card2)
                        .padding(start = 12.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.foreground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = onRemoveFiles,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("remove_pending_files")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.remove_files),
                            tint = palette.muted,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp, max = 160.dp)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                if (textFieldValue.text.isEmpty()) {
                    ShimmerPlaceholderText(text = placeholder)
                }
                BasicTextField(
                    value = textFieldValue,
                    onValueChange = { updated ->
                        val previousText = textFieldValue.text
                        textFieldValue = updated
                        if (updated.text != previousText) {
                            onDraftChange(updated.text)
                        }
                    },
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = palette.foreground),
                    cursorBrush = SolidColor(palette.accent),
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { inputFocused = it.isFocused }
                        .testTag("composer_input")
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box {
                    Row(
                        modifier = Modifier
                            .height(48.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(enabled = !busy && !attaching) { attachMenuOpen = true }
                            .padding(horizontal = 8.dp)
                            .testTag("add_files_button"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AttachFile,
                            contentDescription = null,
                            tint = if (busy || attaching) palette.faint else palette.muted,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (attaching) stringResource(R.string.reading_files) else stringResource(R.string.add_files),
                            style = MaterialTheme.typography.labelLarge,
                            color = if (busy || attaching) palette.faint else palette.muted
                        )
                    }
                    DropdownMenu(
                        expanded = attachMenuOpen,
                        onDismissRequest = { attachMenuOpen = false },
                        modifier = Modifier.background(palette.card2)
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.take_photo), color = palette.foreground) },
                            leadingIcon = {
                                Icon(Icons.Outlined.PhotoCamera, contentDescription = null, tint = palette.muted)
                            },
                            onClick = {
                                attachMenuOpen = false
                                onTakePhoto()
                            },
                            modifier = Modifier.testTag("attach_take_photo_item")
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.pick_photo), color = palette.foreground) },
                            leadingIcon = {
                                Icon(Icons.Outlined.PhotoLibrary, contentDescription = null, tint = palette.muted)
                            },
                            onClick = {
                                attachMenuOpen = false
                                onPickPhoto()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.pick_document_zip), color = palette.foreground) },
                            leadingIcon = {
                                Icon(Icons.Outlined.Description, contentDescription = null, tint = palette.muted)
                            },
                            onClick = {
                                attachMenuOpen = false
                                onPickFiles()
                            }
                        )
                    }
                }

                IconButton(
                    onClick = onStartOrStopVoice,
                    enabled = !(busy || attaching) || listening,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (listening) palette.accent else Color.Transparent)
                        .testTag("voice_mic_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Mic,
                        contentDescription = if (listening) {
                            stringResource(R.string.stop_listening)
                        } else {
                            stringResource(R.string.voice_search)
                        },
                        tint = if (listening) palette.accentForeground else palette.muted,
                        modifier = Modifier.size(20.dp)
                    )
                }

                if (listening) {
                    TextButton(
                        onClick = onCancelVoice,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("cancel_voice_button")
                    ) {
                        Text(stringResource(R.string.cancel), color = palette.muted)
                    }
                }

                Spacer(modifier = Modifier.weight(1f))

                Text(
                    text = stringResource(R.string.molys_disclaimer),
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.faint,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(end = 8.dp)
                )

                if (busy) {
                    IconButton(
                        onClick = onStopAll,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.accent)
                            .testTag("stop_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Stop,
                            contentDescription = stringResource(R.string.stop),
                            tint = palette.accentForeground,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                } else {
                    IconButton(
                        onClick = {
                            dismissKeyboard()
                            onSubmit()
                        },
                        enabled = canSend,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (canSend) palette.accent else palette.accent.copy(alpha = 0.35f))
                            .testTag("send_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ArrowUpward,
                            contentDescription = stringResource(R.string.send),
                            tint = palette.accentForeground,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
    }
}

@Composable
private fun ShimmerPlaceholderText(text: String) {
    val palette = LocalMolysPalette.current
    val brush = rememberShimmerBrush(
        edgeColor = palette.faint,
        peakColor = palette.foreground,
        spanPx = 560f,
        highlightWidthPx = 140f
    )
    Text(
        text = text,
        style = MaterialTheme.typography.bodyLarge.copy(brush = brush)
    )
}
