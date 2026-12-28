package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.ChatThread
import com.example.ui.theme.LocalMolysPalette
import com.example.ui.theme.NewsreaderFontFamily
import com.example.viewmodel.StudioViewModel

@Composable
fun SidebarContent(
    threads: List<ChatThread>,
    activeId: String?,
    query: String,
    confirmDeleteId: String?,
    onQueryChange: (String) -> Unit,
    onOpenThread: (String) -> Unit,
    onNewChat: () -> Unit,
    onDeleteThread: (String) -> Unit,
    onTogglePinThread: (String) -> Unit = {},
    onOpenSettings: () -> Unit,
    onCloseDrawer: (() -> Unit)? = null,
    userDisplayName: String? = null,
    userEmail: String? = null,
    modifier: Modifier = Modifier
) {
    val palette = LocalMolysPalette.current

    Column(
        modifier = modifier
            .fillMaxHeight()
            .background(palette.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MolysMark(size = 32.dp)
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontFamily = NewsreaderFontFamily,
                    fontWeight = FontWeight.Medium
                ),
                color = palette.foreground
            )
            Spacer(modifier = Modifier.weight(1f))
            if (onCloseDrawer != null) {
                IconButton(
                    onClick = onCloseDrawer,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("close_drawer_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.close_navigation),
                        tint = palette.foreground
                    )
                }
            }
        }

        Button(
            onClick = onNewChat,
            colors = ButtonDefaults.buttonColors(
                containerColor = palette.accent,
                contentColor = palette.accentForeground
            ),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .height(48.dp)
                .testTag("start_new_chat_button")
        ) {
            Icon(
                imageVector = Icons.Filled.Add,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.start_new_chat),
                style = MaterialTheme.typography.labelLarge
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .height(48.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(palette.card)
                .border(1.dp, palette.line, RoundedCornerShape(10.dp))
                .padding(horizontal = 12.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            var searchFieldValue by remember {
                mutableStateOf(TextFieldValue(text = query, selection = TextRange(query.length)))
            }
            if (searchFieldValue.text.isEmpty()) {
                Text(
                    text = stringResource(R.string.search_placeholder),
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.faint
                )
            }
            BasicTextField(
                value = searchFieldValue,
                onValueChange = { updated ->
                    val previousText = searchFieldValue.text
                    searchFieldValue = updated
                    if (updated.text != previousText) {
                        onQueryChange(updated.text)
                    }
                },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = palette.foreground),
                cursorBrush = SolidColor(palette.accent),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("thread_search_input")
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (threads.isEmpty()) {
                item {
                    Text(
                        text = if (query.isNotBlank()) {
                            stringResource(R.string.no_matching_chats)
                        } else {
                            stringResource(R.string.no_chats_yet)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.faint,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 20.dp)
                    )
                }
            } else {
                val trimmedQuery = query.trim()
                val pinnedThreads = threads.filter { it.pinned }
                val regularThreads = threads.filterNot { it.pinned }

                if (pinnedThreads.isNotEmpty()) {
                    item(key = "pinned_header") {
                        Text(
                            text = stringResource(R.string.pinned_chats_header),
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.muted,
                            modifier = Modifier.padding(start = 12.dp, top = 4.dp, bottom = 2.dp)
                        )
                    }
                    items(pinnedThreads, key = { "pin_${it.id}" }) { thread ->
                        SidebarThreadRow(
                            thread = thread,
                            selected = thread.id == activeId,
                            confirming = confirmDeleteId == thread.id,
                            query = trimmedQuery,
                            onOpen = { onOpenThread(thread.id) },
                            onTogglePin = { onTogglePinThread(thread.id) },
                            onDelete = { onDeleteThread(thread.id) }
                        )
                    }
                    if (regularThreads.isNotEmpty()) {
                        item(key = "recent_header") {
                            Text(
                                text = stringResource(R.string.recent_chats_header),
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.muted,
                                modifier = Modifier.padding(start = 12.dp, top = 10.dp, bottom = 2.dp)
                            )
                        }
                    }
                }
                items(regularThreads, key = { it.id }) { thread ->
                    SidebarThreadRow(
                        thread = thread,
                        selected = thread.id == activeId,
                        confirming = confirmDeleteId == thread.id,
                        query = trimmedQuery,
                        onOpen = { onOpenThread(thread.id) },
                        onTogglePin = { onTogglePinThread(thread.id) },
                        onDelete = { onDeleteThread(thread.id) }
                    )
                }
            }
        }

        HorizontalDivider(color = palette.line)

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onOpenSettings() }
                .minimumInteractiveComponentSize()
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .testTag("sidebar_settings_button"),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val initial = (userDisplayName?.trim()?.firstOrNull()
                ?: userEmail?.trim()?.firstOrNull())?.uppercaseChar()?.toString()
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(palette.accent.copy(alpha = 0.16f))
                    .border(1.dp, palette.accent.copy(alpha = 0.35f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                if (initial != null) {
                    Text(
                        text = initial,
                        style = MaterialTheme.typography.labelLarge,
                        color = palette.accent
                    )
                } else {
                    Icon(
                        imageVector = Icons.Outlined.Person,
                        contentDescription = null,
                        tint = palette.accent,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = userDisplayName?.takeIf { it.isNotBlank() }
                        ?: userEmail?.takeIf { it.isNotBlank() }
                        ?: stringResource(R.string.settings_title),
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.foreground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!userDisplayName.isNullOrBlank() && !userEmail.isNullOrBlank()) {
                    Text(
                        text = userEmail,
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.faint,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Icon(
                imageVector = Icons.Outlined.Settings,
                contentDescription = stringResource(R.string.settings_title),
                tint = palette.muted,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun SidebarThreadRow(
    thread: ChatThread,
    selected: Boolean,
    confirming: Boolean,
    query: String,
    onOpen: () -> Unit,
    onTogglePin: () -> Unit,
    onDelete: () -> Unit
) {
    val palette = LocalMolysPalette.current
    val matchSnippet = remember(thread.messages, thread.title, query) {
        if (query.isBlank() || thread.title.contains(query, ignoreCase = true)) {
            null
        } else {
            val qLower = query.lowercase()
            val msg = thread.messages.firstOrNull { it.content.lowercase().contains(qLower) }?.content
            if (msg == null) null else {
                val idx = msg.lowercase().indexOf(qLower).coerceAtLeast(0)
                val start = (idx - 18).coerceAtLeast(0)
                val end = (idx + query.length + 42).coerceAtMost(msg.length)
                val prefix = if (start > 0) "…" else ""
                val suffix = if (end < msg.length) "…" else ""
                "$prefix${msg.substring(start, end).replace(Regex("\\s+"), " ").trim()}$suffix"
            }
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) palette.card else palette.background)
            .clickable { onOpen() }
            .minimumInteractiveComponentSize()
            .padding(start = 12.dp, end = 0.dp, top = 4.dp, bottom = 4.dp)
            .testTag("thread_item_${thread.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = thread.title,
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.foreground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = StudioViewModel.relativeTime(thread.updatedAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.faint
                )
            }
            if (!matchSnippet.isNullOrBlank()) {
                Text(
                    text = matchSnippet,
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
        }
        IconButton(
            onClick = onTogglePin,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("pin_thread_${thread.id}")
        ) {
            Icon(
                imageVector = if (thread.pinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                contentDescription = if (thread.pinned) {
                    stringResource(R.string.unpin_chat, thread.title)
                } else {
                    stringResource(R.string.pin_chat, thread.title)
                },
                tint = if (thread.pinned) palette.accent else palette.faint,
                modifier = Modifier.size(16.dp)
            )
        }
        IconButton(
            onClick = onDelete,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("delete_thread_${thread.id}")
        ) {
            Icon(
                imageVector = Icons.Outlined.Delete,
                contentDescription = if (confirming) {
                    "Tap again to delete ${thread.title}"
                } else {
                    "Delete ${thread.title}"
                },
                tint = if (confirming) palette.danger else palette.faint,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
