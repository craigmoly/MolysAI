package com.example.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.ClickableText
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalMolysPalette
import com.example.ui.theme.NewsreaderFontFamily
import com.example.ui.theme.OutfitFontFamily

private sealed interface MdBlock {
    data class Heading(val level: Int, val text: String) : MdBlock
    data class Paragraph(val text: String) : MdBlock
    data class Quote(val text: String) : MdBlock
    data class BulletList(val items: List<String>) : MdBlock
    data class NumberList(val items: List<String>) : MdBlock
    data class CodeBlock(val language: String, val code: String) : MdBlock
    data class Table(val headers: List<String>, val rows: List<List<String>>) : MdBlock
}

@Composable
fun MarkdownText(
    source: String,
    modifier: Modifier = Modifier
) {
    val blocks = remember(source) { parseMarkdown(source) }
    SelectionContainer(modifier = modifier) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            blocks.forEach { block ->
                when (block) {
                    is MdBlock.Heading -> HeadingBlock(block)
                    is MdBlock.Paragraph -> RichTextLine(
                        text = block.text,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            color = LocalMolysPalette.current.foreground,
                            lineHeight = 25.sp
                        )
                    )
                    is MdBlock.Quote -> QuoteBlock(block.text)
                    is MdBlock.BulletList -> ListBlock(items = block.items, ordered = false)
                    is MdBlock.NumberList -> ListBlock(items = block.items, ordered = true)
                    is MdBlock.CodeBlock -> CodeBlockView(block)
                    is MdBlock.Table -> TableBlockView(block)
                }
            }
        }
    }
}

@Composable
private fun HeadingBlock(block: MdBlock.Heading) {
    val palette = LocalMolysPalette.current
    val style = when (block.level) {
        1 -> TextStyle(
            fontFamily = NewsreaderFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 24.sp,
            lineHeight = 30.sp,
            color = palette.foreground
        )
        2 -> TextStyle(
            fontFamily = NewsreaderFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 20.sp,
            lineHeight = 26.sp,
            color = palette.foreground
        )
        3 -> TextStyle(
            fontFamily = OutfitFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 17.sp,
            lineHeight = 23.sp,
            color = palette.foreground
        )
        else -> TextStyle(
            fontFamily = OutfitFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 15.sp,
            lineHeight = 20.sp,
            color = palette.foreground
        )
    }
    RichTextLine(
        text = block.text,
        style = style,
        modifier = Modifier.padding(top = 4.dp)
    )
}

@Composable
private fun QuoteBlock(text: String) {
    val palette = LocalMolysPalette.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .drawBehind {
                drawLine(
                    color = palette.line,
                    start = Offset(0f, 0f),
                    end = Offset(0f, size.height),
                    strokeWidth = 3.dp.toPx()
                )
            }
            .padding(start = 12.dp, top = 2.dp, bottom = 2.dp)
    ) {
        RichTextLine(
            text = text,
            style = MaterialTheme.typography.bodyLarge.copy(color = palette.muted)
        )
    }
}

@Composable
private fun ListBlock(items: List<String>, ordered: Boolean) {
    val palette = LocalMolysPalette.current
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        items.forEachIndexed { idx, item ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Start
            ) {
                Text(
                    text = if (ordered) "${idx + 1}." else "•",
                    style = MaterialTheme.typography.bodyLarge,
                    color = palette.muted,
                    modifier = Modifier.width(24.dp)
                )
                RichTextLine(
                    text = item,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        color = palette.foreground,
                        lineHeight = 24.sp
                    ),
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun CodeBlockView(block: MdBlock.CodeBlock) {
    val palette = LocalMolysPalette.current
    val clipboard = LocalClipboardManager.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(palette.card2)
            .border(1.dp, palette.line, RoundedCornerShape(10.dp))
            .padding(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = block.language.uppercase().ifBlank { "CODE" },
                style = MaterialTheme.typography.labelSmall,
                color = palette.faint
            )
            TextButton(
                onClick = { clipboard.setText(AnnotatedString(block.code)) },
                modifier = Modifier.height(48.dp)
            ) {
                Text(
                    text = "Copy",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.muted
                )
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Box(modifier = Modifier.horizontalScroll(rememberScrollState())) {
            Text(
                text = block.code,
                style = TextStyle(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 13.sp,
                    lineHeight = 20.sp,
                    color = palette.foreground
                )
            )
        }
    }
}

@Composable
private fun TableBlockView(block: MdBlock.Table) {
    val palette = LocalMolysPalette.current
    val scroll = rememberScrollState()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(scroll)
            .border(1.dp, palette.line, RoundedCornerShape(8.dp))
            .clip(RoundedCornerShape(8.dp))
    ) {
        Row(
            modifier = Modifier
                .background(palette.card)
                .height(IntrinsicSize.Min)
        ) {
            block.headers.forEach { cell ->
                Box(
                    modifier = Modifier
                        .width(140.dp)
                        .border(0.5.dp, palette.line)
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    RichTextLine(
                        text = cell,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                            color = palette.foreground
                        )
                    )
                }
            }
        }
        block.rows.forEach { row ->
            Row(modifier = Modifier.height(IntrinsicSize.Min)) {
                for (col in block.headers.indices) {
                    val cell = row.getOrElse(col) { "" }
                    Box(
                        modifier = Modifier
                            .width(140.dp)
                            .border(0.5.dp, palette.line)
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        RichTextLine(
                            text = cell,
                            style = MaterialTheme.typography.bodyMedium.copy(color = palette.foreground)
                        )
                    }
                }
            }
        }
    }
}

@Suppress("DEPRECATION")
@Composable
private fun RichTextLine(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier
) {
    val palette = LocalMolysPalette.current
    val context = LocalContext.current
    val openYouTube = LocalOpenYouTube.current
    val openBrowser = LocalOpenBrowser.current
    val annotated = remember(text, palette) {
        buildInlineAnnotatedString(
            text = text,
            codeBg = palette.card2,
            codeColor = palette.foreground,
            linkColor = palette.accent
        )
    }
    ClickableText(
        text = annotated,
        style = style,
        modifier = modifier,
        onClick = { offset ->
            annotated.getStringAnnotations(tag = "URL", start = offset, end = offset)
                .firstOrNull()?.let { ann ->
                    when {
                        openYouTube != null && isYouTubeUrl(ann.item) -> openYouTube(ann.item)
                        openBrowser != null && isSafeWebUrl(ann.item) -> openBrowser(ann.item)
                        else -> runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(ann.item)))
                        }
                    }
                }
        }
    )
}

private fun buildInlineAnnotatedString(
    text: String,
    codeBg: androidx.compose.ui.graphics.Color,
    codeColor: androidx.compose.ui.graphics.Color,
    linkColor: androidx.compose.ui.graphics.Color
): AnnotatedString {
    val pattern = Regex(
        "(`[^`]+`)|(\\*\\*[^*]+\\*\\*)|(~~[^~]+~~)|(\\*[^*]+\\*)|(\\[[^\\]]+\\]\\(https?://[^)\\s]+\\))|(https?://[^\\s<)]+)"
    )
    return buildAnnotatedString {
        var last = 0
        for (match in pattern.findAll(text)) {
            val start = match.range.first
            if (start > last) {
                append(text.substring(last, start))
            }
            val token = match.value
            when {
                token.startsWith("`") -> {
                    withStyle(
                        SpanStyle(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 13.sp,
                            background = codeBg,
                            color = codeColor
                        )
                    ) {
                        append(" ${token.substring(1, token.length - 1)} ")
                    }
                }
                token.startsWith("**") -> {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                        append(token.substring(2, token.length - 2))
                    }
                }
                token.startsWith("~~") -> {
                    withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough)) {
                        append(token.substring(2, token.length - 2))
                    }
                }
                token.startsWith("*") -> {
                    withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                        append(token.substring(1, token.length - 1))
                    }
                }
                token.startsWith("[") -> {
                    val label = token.substring(1, token.indexOf(']'))
                    val href = token.substring(token.indexOf('(') + 1, token.length - 1)
                    pushStringAnnotation(tag = "URL", annotation = href)
                    withStyle(
                        SpanStyle(
                            color = linkColor,
                            textDecoration = TextDecoration.Underline
                        )
                    ) {
                        append(label)
                    }
                    pop()
                }
                else -> {
                    val href = token.replace(Regex("[.,;:!?]+$"), "")
                    val trailing = token.substring(href.length)
                    pushStringAnnotation(tag = "URL", annotation = href)
                    withStyle(
                        SpanStyle(
                            color = linkColor,
                            textDecoration = TextDecoration.Underline
                        )
                    ) {
                        append(href)
                    }
                    pop()
                    if (trailing.isNotEmpty()) append(trailing)
                }
            }
            last = match.range.last + 1
        }
        if (last < text.length) {
            append(text.substring(last))
        }
    }
}

private fun parseMarkdown(source: String): List<MdBlock> {
    val chunks = source.split("```")
    val blocks = mutableListOf<MdBlock>()
    chunks.forEachIndexed { index, chunk ->
        if (index % 2 == 1) {
            val nl = chunk.indexOf('\n')
            val lang = if (nl == -1) "" else chunk.substring(0, nl).trim()
            val code = (if (nl == -1) chunk else chunk.substring(nl + 1)).trimEnd('\n')
            blocks.add(MdBlock.CodeBlock(language = lang, code = code))
        } else {
            parseTextBlocks(chunk, blocks)
        }
    }
    return blocks
}

private fun tableCells(line: String): List<String> =
    line.trim().removePrefix("|").removeSuffix("|").split("|").map { it.trim() }

private fun isTableStart(lines: List<String>, index: Int): Boolean {
    val line = lines.getOrNull(index)?.trim().orEmpty()
    val next = lines.getOrNull(index + 1)?.trim().orEmpty()
    return line.startsWith("|") &&
        Regex("^\\|?[\\s:|-]+\\|?$").matches(next) &&
        next.contains("-") &&
        tableCells(line).size == tableCells(next).size
}

private fun parseTextBlocks(chunk: String, out: MutableList<MdBlock>) {
    val lines = chunk.split('\n')
    var i = 0
    while (i < lines.size) {
        val line = lines[i]
        if (line.isBlank()) {
            i += 1
            continue
        }
        val heading = Regex("^(#{1,6})\\s+(.*)$").find(line)
        if (heading != null) {
            out.add(MdBlock.Heading(level = heading.groupValues[1].length, text = heading.groupValues[2]))
            i += 1
            continue
        }
        if (isTableStart(lines, i)) {
            val headers = tableCells(line)
            i += 2
            val rows = mutableListOf<List<String>>()
            while (i < lines.size && lines[i].trim().startsWith("|")) {
                rows.add(tableCells(lines[i]))
                i += 1
            }
            out.add(MdBlock.Table(headers, rows))
            continue
        }
        if (Regex("^>\\s?").containsMatchIn(line)) {
            val quoted = mutableListOf<String>()
            while (i < lines.size && Regex("^>\\s?").containsMatchIn(lines[i])) {
                quoted.add(lines[i].replace(Regex("^>\\s?"), ""))
                i += 1
            }
            out.add(MdBlock.Quote(quoted.joinToString(" ")))
            continue
        }
        if (Regex("^\\s*[-*]\\s+").containsMatchIn(line)) {
            val items = mutableListOf<String>()
            while (i < lines.size && Regex("^\\s*[-*]\\s+").containsMatchIn(lines[i])) {
                items.add(lines[i].replace(Regex("^\\s*[-*]\\s+"), ""))
                i += 1
            }
            out.add(MdBlock.BulletList(items))
            continue
        }
        if (Regex("^\\s*\\d+\\.\\s+").containsMatchIn(line)) {
            val items = mutableListOf<String>()
            while (i < lines.size && Regex("^\\s*\\d+\\.\\s+").containsMatchIn(lines[i])) {
                items.add(lines[i].replace(Regex("^\\s*\\d+\\.\\s+"), ""))
                i += 1
            }
            out.add(MdBlock.NumberList(items))
            continue
        }
        val paragraph = mutableListOf<String>()
        while (
            i < lines.size &&
            lines[i].isNotBlank() &&
            !Regex("^#{1,6}\\s+").containsMatchIn(lines[i]) &&
            !isTableStart(lines, i) &&
            !Regex("^>\\s?").containsMatchIn(lines[i]) &&
            !Regex("^\\s*[-*]\\s+").containsMatchIn(lines[i]) &&
            !Regex("^\\s*\\d+\\.\\s+").containsMatchIn(lines[i])
        ) {
            paragraph.add(lines[i])
            i += 1
        }
        out.add(MdBlock.Paragraph(paragraph.joinToString(" ")))
    }
}
