package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardReturn
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.BuildConfig
import com.example.R
import com.example.tools.TerminalAction
import com.example.tools.TerminalEngine
import com.example.tools.WorkspaceStore
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalMolysPalette
import com.example.ui.theme.ThinkingBorderBase
import com.example.ui.theme.ThinkingGreenAccent
import com.example.ui.theme.ThinkingLimeGlow
import com.example.ui.theme.ThinkingSurface
import com.example.ui.theme.ThinkingTextBright
import com.example.ui.theme.ThinkingTextMuted

private enum class LineKind { BANNER, COMMAND, OUTPUT, ERROR }

private data class TerminalLine(
    val id: Long,
    val text: String,
    val kind: LineKind
)

private val QUICK_COMMANDS = listOf("ls", "ls -l", "pwd", "tree", "help", "date", "sysinfo", "clear")
private const val MAX_BUFFER_LINES = 400

@Composable
fun TerminalDialog(
    onOpenEditor: (String?) -> Unit,
    onOpenBrowser: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalMolysPalette.current
    val context = LocalContext.current
    val workspace = remember(context) { WorkspaceStore(context) }
    val engine = remember(workspace) { TerminalEngine(workspace, BuildConfig.VERSION_NAME) }

    var nextId by remember { mutableStateOf(1L) }
    val lines = remember {
        mutableStateListOf(
            TerminalLine(
                id = 0L,
                text = "MolysAI Sandboxed Terminal v${BuildConfig.VERSION_NAME}\nFiles are shared with the Text Editor. Type 'help' for commands.",
                kind = LineKind.BANNER
            )
        )
    }

    var inputValue by remember { mutableStateOf(TextFieldValue("")) }
    var promptText by remember { mutableStateOf(engine.prompt()) }
    var historyCursor by remember { mutableIntStateOf(-1) }
    val listState = rememberLazyListState()
    val commandFocusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current

    val appendLine: (String, LineKind) -> Unit = { text, kind ->
        if (text.isNotEmpty()) {
            lines.add(TerminalLine(id = nextId++, text = text, kind = kind))
            while (lines.size > MAX_BUFFER_LINES) {
                lines.removeAt(0)
            }
        }
    }

    val runCommand: (String) -> Unit = { raw ->
        val cmd = raw.trim()
        if (cmd.isNotEmpty()) {
            appendLine("$promptText $cmd", LineKind.COMMAND)
            val result = engine.execute(cmd)
            promptText = engine.prompt()
            historyCursor = -1
            inputValue = TextFieldValue("")
            when (val action = result.action) {
                TerminalAction.Clear -> lines.clear()
                is TerminalAction.OpenEditor -> onOpenEditor(action.relativePath)
                is TerminalAction.OpenBrowser -> onOpenBrowser(action.url)
                null -> if (result.output.isNotEmpty()) {
                    appendLine(result.output, if (result.isError) LineKind.ERROR else LineKind.OUTPUT)
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        commandFocusRequester.requestFocus()
        keyboardController?.show()
    }

    LaunchedEffect(lines.size) {
        if (lines.isNotEmpty()) {
            listState.animateScrollToItem(lines.lastIndex)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        BackHandler(onBack = onDismiss)

        Surface(
            color = ThinkingSurface,
            modifier = Modifier.fillMaxSize()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
            ) {
                // Header bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(palette.card)
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.terminal_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.foreground
                        )
                        Text(
                            text = promptText,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = ThinkingLimeGlow
                        )
                    }
                    IconButton(
                        onClick = { onOpenEditor(null) },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("terminal_open_editor_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.EditNote,
                            contentDescription = stringResource(R.string.tools_editor),
                            tint = palette.muted
                        )
                    }
                    IconButton(
                        onClick = {
                            val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            val dump = lines.joinToString("\n") { it.text }
                            cb?.setPrimaryClip(ClipData.newPlainText("Terminal output", dump))
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("terminal_copy_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ContentCopy,
                            contentDescription = stringResource(R.string.terminal_copy_output),
                            tint = palette.muted,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("terminal_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.close),
                            tint = palette.foreground
                        )
                    }
                }

                HorizontalDivider(color = ThinkingBorderBase)

                // Scrollable terminal output buffer
                SelectionContainer(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(ThinkingSurface)
                ) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(lines, key = { it.id }) { line ->
                            val color = when (line.kind) {
                                LineKind.BANNER -> ThinkingTextMuted
                                LineKind.COMMAND -> ThinkingLimeGlow
                                LineKind.OUTPUT -> ThinkingTextBright
                                LineKind.ERROR -> Color(0xFFFCA5A5)
                            }
                            Text(
                                text = line.text,
                                style = TextStyle(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 13.sp,
                                    lineHeight = 19.sp,
                                    color = color
                                )
                            )
                        }
                    }
                }

                // Quick command & history accessory bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(palette.card)
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            val h = engine.commandHistory()
                            if (h.isNotEmpty()) {
                                val nextCursor = if (historyCursor == -1) h.lastIndex else (historyCursor - 1).coerceAtLeast(0)
                                historyCursor = nextCursor
                                val text = h[nextCursor]
                                inputValue = TextFieldValue(text = text, selection = TextRange(text.length))
                            }
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(palette.card2)
                            .testTag("terminal_history_prev")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ArrowUpward,
                            contentDescription = stringResource(R.string.terminal_history_prev),
                            tint = ThinkingTextBright,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = {
                            val h = engine.commandHistory()
                            if (historyCursor != -1) {
                                val nextCursor = historyCursor + 1
                                if (nextCursor >= h.size) {
                                    historyCursor = -1
                                    inputValue = TextFieldValue("")
                                } else {
                                    historyCursor = nextCursor
                                    val text = h[nextCursor]
                                    inputValue = TextFieldValue(text = text, selection = TextRange(text.length))
                                }
                            }
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(palette.card2)
                            .testTag("terminal_history_next")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ArrowDownward,
                            contentDescription = stringResource(R.string.terminal_history_next),
                            tint = ThinkingTextBright,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Surface(
                        color = palette.card2,
                        contentColor = ThinkingLimeGlow,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .height(48.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                val completed = engine.complete(inputValue.text)
                                inputValue = TextFieldValue(completed, selection = TextRange(completed.length))
                            }
                            .testTag("terminal_tab_button")
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Tab",
                                style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily)
                            )
                        }
                    }
                    QUICK_COMMANDS.forEach { cmd ->
                        Surface(
                            color = palette.card2,
                            contentColor = ThinkingTextBright,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .height(48.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { runCommand(cmd) }
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = cmd,
                                    style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily)
                                )
                            }
                        }
                    }
                }

                // Command input row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(palette.card)
                        .padding(start = 10.dp, end = 10.dp, bottom = 10.dp, top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(ThinkingSurface)
                            .border(1.dp, ThinkingBorderBase, RoundedCornerShape(10.dp))
                            .padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "$",
                            style = TextStyle(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 14.sp,
                                color = ThinkingGreenAccent
                            )
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (inputValue.text.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.terminal_input_placeholder),
                                    style = TextStyle(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 13.sp,
                                        color = ThinkingTextMuted
                                    ),
                                    maxLines = 1
                                )
                            }
                            BasicTextField(
                                value = inputValue,
                                onValueChange = { inputValue = it },
                                singleLine = true,
                                textStyle = TextStyle(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 14.sp,
                                    color = ThinkingTextBright
                                ),
                                cursorBrush = SolidColor(ThinkingLimeGlow),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                                keyboardActions = KeyboardActions(onSend = { runCommand(inputValue.text) }),
                                modifier = Modifier
                                    .focusRequester(commandFocusRequester)
                                    .fillMaxWidth()
                                    .testTag("terminal_command_input")
                            )
                        }
                    }
                    IconButton(
                        onClick = { runCommand(inputValue.text) },
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(ThinkingGreenAccent)
                            .testTag("terminal_run_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardReturn,
                            contentDescription = stringResource(R.string.terminal_run),
                            tint = Color(0xFF041008)
                        )
                    }
                }
            }
        }
    }
}
