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
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.BuildConfig
import com.example.R
import com.example.ai.ensureDebugAppCheckToken
import com.example.model.AiProvider
import com.example.model.AppSettings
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
    onAiProviderSelected: (AiProvider) -> Unit,
    onVoiceSelected: (VoiceOption) -> Unit,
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
    var providerMenuExpanded by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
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
            Box {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .border(1.dp, palette.line, RoundedCornerShape(10.dp))
                        .clickable { voiceMenuExpanded = true }
                        .padding(horizontal = 12.dp)
                        .testTag("voice_selector_button"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = settings.voice.label,
                        style = MaterialTheme.typography.bodyLarge,
                        color = palette.foreground
                    )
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
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = voice.label,
                                    color = if (voice == settings.voice) palette.accent else palette.foreground
                                )
                            },
                            onClick = {
                                voiceMenuExpanded = false
                                onVoiceSelected(voice)
                            }
                        )
                    }
                }
            }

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
                onClick = onDismiss,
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

