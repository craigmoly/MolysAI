package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.CloseFullscreen
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Directions
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.OpenInFull
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Sms
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.ai.MolysAiRepository
import com.example.connectors.MapsDirectionsHelper
import com.example.connectors.PhoneActionsHelper
import com.example.model.ChatMessage
import com.example.ui.theme.LocalMolysPalette

@Composable
fun MessageListItem(
    message: ChatMessage,
    isLast: Boolean,
    isCopied: Boolean,
    isSpeaking: Boolean,
    isAppExpanded: Boolean,
    phoneAction: PhoneActionsHelper.PhoneAction? = null,
    suggestions: List<String> = emptyList(),
    onFollowUpClick: (String) -> Unit = {},
    onCopy: (String) -> Unit,
    onToggleSpeak: () -> Unit,
    onEdit: () -> Unit,
    onRetry: () -> Unit,
    onToggleAppExpand: () -> Unit,
    onOpenFullscreenApp: (String) -> Unit,
    onDownloadHtml: (String) -> Unit,
    onSavePicture: (String) -> Unit,
    onSharePicture: (String) -> Unit,
    onOpenFullscreenImage: (String) -> Unit
) {
    val palette = LocalMolysPalette.current

    Column(modifier = Modifier.fillMaxWidth()) {
        if (message.role == "user") {
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.CenterEnd
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(max = 320.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.card)
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                ) {
                    val att = message.attachment
                    if (att != null && att.dataUrl.isNotEmpty()) {
                        DataUrlImage(
                            dataUrl = att.dataUrl,
                            contentDescription = att.name,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 220.dp)
                                .clip(RoundedCornerShape(8.dp))
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                    } else if (att != null && att.name.isNotBlank()) {
                        Text(
                            text = att.name,
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.faint
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                    }

                    if (message.files.isNotEmpty()) {
                        Text(
                            text = message.files.joinToString(", ") { it.name },
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.faint
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                    }

                    if (message.content.isNotBlank()) {
                        Text(
                            text = message.content,
                            style = MaterialTheme.typography.bodyLarge,
                            color = palette.foreground
                        )
                    }
                }
            }
        } else {
            val appInfo = remember(message.content, message.appHtml, message.appTruncated, message.appDropped) {
                if (message.appHtml != null || message.appTruncated || message.appDropped) {
                    MolysAiRepository.extractAppHtml(message.content)
                } else {
                    null
                }
            }

            Column(modifier = Modifier.fillMaxWidth()) {
                if (!message.imageUrl.isNullOrBlank()) {
                    DataUrlOrRemoteImage(
                        imageUrl = message.imageUrl,
                        contentDescription = stringResource(R.string.generated_picture_desc),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 360.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .border(1.dp, palette.line, RoundedCornerShape(12.dp))
                            .clickable { onOpenFullscreenImage(message.imageUrl) }
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(
                            onClick = { onSavePicture(message.imageUrl) },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("save_picture_${message.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Download,
                                contentDescription = null,
                                tint = palette.muted,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.download),
                                color = palette.muted
                            )
                        }
                        TextButton(
                            onClick = { onSharePicture(message.imageUrl) },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("share_picture_${message.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Share,
                                contentDescription = null,
                                tint = palette.muted,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.share),
                                color = palette.muted
                            )
                        }
                    }
                } else if (message.imageDropped) {
                    Text(
                        text = stringResource(R.string.picture_unavailable),
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.muted
                    )
                }

                if (!message.appHtml.isNullOrBlank()) {
                    if (!appInfo?.note.isNullOrBlank()) {
                        MarkdownText(source = appInfo.note)
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(
                            onClick = onToggleAppExpand,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("expand_app_${message.id}")
                        ) {
                            Icon(
                                imageVector = if (isAppExpanded) {
                                    Icons.Outlined.CloseFullscreen
                                } else {
                                    Icons.Outlined.OpenInFull
                                },
                                contentDescription = null,
                                tint = palette.muted,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isAppExpanded) stringResource(R.string.shrink) else stringResource(R.string.expand),
                                color = palette.muted
                            )
                        }
                        TextButton(
                            onClick = { onOpenFullscreenApp(message.appHtml) },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("fullscreen_app_${message.id}")
                        ) {
                            Text(
                                text = stringResource(R.string.fullscreen),
                                color = palette.muted
                            )
                        }
                        TextButton(
                            onClick = { onDownloadHtml(message.appHtml) },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("download_html_${message.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Download,
                                contentDescription = null,
                                tint = palette.muted,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.save_html),
                                color = palette.muted
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    SandboxWebPreview(
                        html = message.appHtml,
                        height = if (isAppExpanded) 520.dp else 340.dp
                    )
                } else if (message.appTruncated || message.appDropped) {
                    if (!appInfo?.note.isNullOrBlank()) {
                        MarkdownText(source = appInfo.note)
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.card)
                            .border(BorderStroke(1.dp, palette.line), RoundedCornerShape(10.dp))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (message.appTruncated) {
                                stringResource(R.string.app_truncated_notice)
                            } else {
                                stringResource(R.string.app_dropped_notice)
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.muted,
                            modifier = Modifier.weight(1f)
                        )
                        if (isLast) {
                            TextButton(onClick = onRetry) {
                                Text(
                                    text = stringResource(R.string.try_again),
                                    color = palette.foreground,
                                    textDecoration = TextDecoration.Underline
                                )
                            }
                        }
                    }
                } else if (message.content.isNotBlank()) {
                    MarkdownText(source = message.content)
                }

                val safeSources = remember(message.sources) {
                    message.sources.filter { it.startsWith("https://", ignoreCase = true) }.distinct().take(8)
                }
                if (safeSources.isNotEmpty()) {
                    val openBrowser = LocalOpenBrowser.current
                    val context = LocalContext.current
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.sources_label),
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.muted
                        )
                        safeSources.forEach { url ->
                            val isMapsDir = remember(url) {
                                MapsDirectionsHelper.isGoogleMapsDirectionsUrl(url)
                            }
                            val label = remember(url, isMapsDir) {
                                if (isMapsDir) {
                                    context.getString(R.string.open_in_google_maps)
                                } else {
                                    runCatching { android.net.Uri.parse(url).host?.removePrefix("www.") }.getOrNull()
                                        ?.takeIf { it.isNotBlank() } ?: "Link"
                                }
                            }
                            Surface(
                                color = if (isMapsDir) palette.accent.copy(alpha = 0.16f) else palette.card,
                                contentColor = if (isMapsDir) palette.accent else palette.foreground,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(
                                    width = 1.dp,
                                    color = if (isMapsDir) palette.accent.copy(alpha = 0.65f) else palette.line
                                ),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        if (isMapsDir) {
                                            MapsDirectionsHelper.openGoogleMapsUrl(context, url)
                                        } else {
                                            openBrowser?.invoke(url)
                                        }
                                    }
                                    .testTag(if (isMapsDir) "open_google_maps_chip" else "message_source_chip")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isMapsDir) Icons.Outlined.Directions else Icons.Outlined.Public,
                                        contentDescription = null,
                                        tint = palette.accent,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }

                if (phoneAction != null) {
                    val context = LocalContext.current
                    val actionIcon = when (phoneAction) {
                        is PhoneActionsHelper.PhoneAction.SetTimer -> Icons.Outlined.Timer
                        is PhoneActionsHelper.PhoneAction.SetAlarm -> Icons.Outlined.Alarm
                        is PhoneActionsHelper.PhoneAction.AddCalendarEvent -> Icons.Outlined.CalendarToday
                        is PhoneActionsHelper.PhoneAction.DraftEmail -> Icons.Outlined.Email
                        is PhoneActionsHelper.PhoneAction.DraftText -> Icons.Outlined.Sms
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        color = palette.accent.copy(alpha = 0.16f),
                        contentColor = palette.accent,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.65f)),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .height(48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { PhoneActionsHelper.launch(context, phoneAction) }
                            .testTag("phone_action_chip_${message.id}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = actionIcon,
                                contentDescription = null,
                                tint = palette.accent,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = phoneAction.chipLabel,
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1
                            )
                        }
                    }
                }

                if (isLast && suggestions.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        suggestions.forEachIndexed { idx, prompt ->
                            Surface(
                                color = palette.card,
                                contentColor = palette.foreground,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, palette.line),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { onFollowUpClick(prompt) }
                                    .testTag("follow_up_chip_$idx")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.AutoAwesome,
                                        contentDescription = null,
                                        tint = palette.accent,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = prompt,
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
            horizontalArrangement = if (message.role == "user") Arrangement.End else Arrangement.Start,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (message.content.isNotBlank()) {
                IconButton(
                    onClick = { onCopy(message.content) },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("copy_msg_${message.id}")
                ) {
                    Icon(
                        imageVector = if (isCopied) Icons.Filled.Check else Icons.Outlined.ContentCopy,
                        contentDescription = if (isCopied) stringResource(R.string.copied) else stringResource(R.string.copy),
                        tint = if (isCopied) palette.accent else palette.faint,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            if (message.role == "assistant" && message.content.isNotBlank()) {
                IconButton(
                    onClick = onToggleSpeak,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("speak_msg_${message.id}")
                ) {
                    Icon(
                        imageVector = if (isSpeaking) Icons.Filled.Stop else Icons.AutoMirrored.Outlined.VolumeUp,
                        contentDescription = if (isSpeaking) {
                            stringResource(R.string.stop_reading_aloud)
                        } else {
                            stringResource(R.string.read_aloud)
                        },
                        tint = if (isSpeaking) palette.accent else palette.faint,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            if (message.role == "user") {
                IconButton(
                    onClick = onEdit,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("edit_msg_${message.id}")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Edit,
                        contentDescription = stringResource(R.string.edit_message),
                        tint = palette.faint,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            if (message.role == "assistant" && isLast) {
                IconButton(
                    onClick = onRetry,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("retry_msg_${message.id}")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Refresh,
                        contentDescription = stringResource(R.string.try_again),
                        tint = palette.faint,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun DataUrlOrRemoteImage(
    imageUrl: String,
    contentDescription: String,
    modifier: Modifier = Modifier
) {
    if (imageUrl.startsWith("data:", ignoreCase = true)) {
        DataUrlImage(dataUrl = imageUrl, contentDescription = contentDescription, modifier = modifier)
    } else {
        AsyncImage(
            model = imageUrl,
            contentDescription = contentDescription,
            contentScale = ContentScale.Fit,
            modifier = modifier
        )
    }
}

@Composable
fun DataUrlImage(
    dataUrl: String,
    contentDescription: String,
    modifier: Modifier = Modifier
) {
    val bitmap: Bitmap? = remember(dataUrl) {
        val comma = dataUrl.indexOf(',')
        if (comma < 0) null
        else runCatching {
            val raw = Base64.decode(dataUrl.substring(comma + 1), Base64.DEFAULT)
            BitmapFactory.decodeByteArray(raw, 0, raw.size)
        }.getOrNull()
    }
    if (bitmap != null) {
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = contentDescription,
            contentScale = ContentScale.Fit,
            modifier = modifier
        )
    }
}
