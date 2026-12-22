package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalNexoraColors
import com.example.ui.theme.SuccessEmerald
import kotlinx.coroutines.delay

private sealed interface MarkdownBlock {
    data class Heading(val level: Int, val text: String) : MarkdownBlock
    data class CodeBlock(val language: String, val code: String) : MarkdownBlock
    data class MathBlock(val expression: String) : MarkdownBlock
    data class TableBlock(val headers: List<String>, val rows: List<List<String>>) : MarkdownBlock
    data class BulletItem(val indent: Int, val text: String) : MarkdownBlock
    data class NumberedItem(val number: String, val text: String) : MarkdownBlock
    data class BlockQuote(val text: String) : MarkdownBlock
    data object Divider : MarkdownBlock
    data class Paragraph(val text: String) : MarkdownBlock
}

private fun isTableSeparatorLine(trimmed: String): Boolean {
    if (!trimmed.contains("|")) return false
    val cleaned = trimmed.trim('|', ' ').replace("|", "").replace("-", "").replace(":", "").replace(" ", "")
    return cleaned.isEmpty() && trimmed.contains("-")
}

private fun splitTableRow(line: String): List<String> {
    var s = line.trim()
    if (s.startsWith("|")) s = s.substring(1)
    if (s.endsWith("|")) s = s.substring(0, s.length - 1)
    return s.split("|").map { it.trim() }
}

private fun prettifyMathSymbols(raw: String): String {
    var s = raw.trim()
    if (s.startsWith("$$") && s.endsWith("$$") && s.length > 4) {
        s = s.substring(2, s.length - 2).trim()
    } else if (s.startsWith("$") && s.endsWith("$") && s.length > 2) {
        s = s.substring(1, s.length - 1).trim()
    }
    s = s.replace(Regex("\\\\frac\\{([^{}]+)\\}\\{([^{}]+)\\}"), "($1)/($2)")
    s = s.replace(Regex("\\\\sqrt\\{([^{}]+)\\}"), "√($1)")
    val replacements = listOf(
        "\\times" to "×",
        "\\cdot" to "·",
        "\\div" to "÷",
        "\\pm" to "±",
        "\\leq" to "≤",
        "\\le" to "≤",
        "\\geq" to "≥",
        "\\ge" to "≥",
        "\\neq" to "≠",
        "\\ne" to "≠",
        "\\approx" to "≈",
        "\\rightarrow" to "→",
        "\\to" to "→",
        "\\Rightarrow" to "⇒",
        "\\pi" to "π",
        "\\theta" to "θ",
        "\\alpha" to "α",
        "\\beta" to "β",
        "\\gamma" to "γ",
        "\\Delta" to "Δ",
        "\\sum" to "∑",
        "\\infty" to "∞",
        "^2" to "²",
        "^3" to "³",
        "\\left" to "",
        "\\right" to "",
    )
    for ((from, to) in replacements) {
        s = s.replace(from, to)
    }
    return s
}

private fun parseMarkdownBlocks(markdown: String): List<MarkdownBlock> {
    val lines = markdown.replace("\r\n", "\n").split("\n")
    val blocks = mutableListOf<MarkdownBlock>()
    val paragraphBuffer = mutableListOf<String>()

    fun flushParagraph() {
        if (paragraphBuffer.isNotEmpty()) {
            blocks.add(MarkdownBlock.Paragraph(paragraphBuffer.joinToString("\n")))
            paragraphBuffer.clear()
        }
    }

    var i = 0
    while (i < lines.size) {
        val line = lines[i]
        val trimmed = line.trim()

        // Fenced code blocks
        if (trimmed.startsWith("```")) {
            flushParagraph()
            val lang = trimmed.removePrefix("```").trim()
            val codeLines = mutableListOf<String>()
            i++
            while (i < lines.size && !lines[i].trim().startsWith("```")) {
                codeLines.add(lines[i])
                i++
            }
            blocks.add(MarkdownBlock.CodeBlock(lang, codeLines.joinToString("\n")))
            i++
            continue
        }

        // Display math block $$...$$
        if (trimmed.startsWith("$$")) {
            flushParagraph()
            if (trimmed.endsWith("$$") && trimmed.length > 4) {
                blocks.add(MarkdownBlock.MathBlock(prettifyMathSymbols(trimmed)))
                i++
            } else {
                val mathLines = mutableListOf<String>()
                val firstRemainder = trimmed.removePrefix("$$").trim()
                if (firstRemainder.isNotEmpty()) mathLines.add(firstRemainder)
                i++
                while (i < lines.size && !lines[i].trim().endsWith("$$")) {
                    mathLines.add(lines[i])
                    i++
                }
                if (i < lines.size) {
                    val lastPart = lines[i].trim().removeSuffix("$$").trim()
                    if (lastPart.isNotEmpty()) mathLines.add(lastPart)
                    i++
                }
                blocks.add(MarkdownBlock.MathBlock(prettifyMathSymbols(mathLines.joinToString("\n"))))
            }
            continue
        }

        // Markdown table
        if (trimmed.contains("|") && i + 1 < lines.size && isTableSeparatorLine(lines[i + 1].trim())) {
            flushParagraph()
            val headers = splitTableRow(trimmed)
            i += 2
            val rows = mutableListOf<List<String>>()
            while (i < lines.size && lines[i].trim().contains("|")) {
                val rowCells = splitTableRow(lines[i])
                if (rowCells.isNotEmpty()) rows.add(rowCells)
                i++
            }
            blocks.add(MarkdownBlock.TableBlock(headers, rows))
            continue
        }

        if (trimmed.isEmpty()) {
            flushParagraph()
            i++
            continue
        }

        if (trimmed == "---" || trimmed == "***" || trimmed == "___") {
            flushParagraph()
            blocks.add(MarkdownBlock.Divider)
            i++
            continue
        }

        val headingMatch = Regex("^(#{1,4})\\s+(.+)$").find(trimmed)
        if (headingMatch != null) {
            flushParagraph()
            blocks.add(
                MarkdownBlock.Heading(
                    level = headingMatch.groupValues[1].length,
                    text = headingMatch.groupValues[2],
                )
            )
            i++
            continue
        }

        if (trimmed.startsWith(">")) {
            flushParagraph()
            val quoteText = trimmed.removePrefix(">").trimStart()
            blocks.add(MarkdownBlock.BlockQuote(quoteText))
            i++
            continue
        }

        val bulletMatch = Regex("^(\\s*)[-*•]\\s+(.+)$").find(line)
        if (bulletMatch != null) {
            flushParagraph()
            val indentSpaces = bulletMatch.groupValues[1].length
            blocks.add(
                MarkdownBlock.BulletItem(
                    indent = (indentSpaces / 2).coerceAtMost(3),
                    text = bulletMatch.groupValues[2].trim(),
                )
            )
            i++
            continue
        }

        val numberedMatch = Regex("^(\\d+\\.)\\s+(.+)$").find(trimmed)
        if (numberedMatch != null) {
            flushParagraph()
            blocks.add(
                MarkdownBlock.NumberedItem(
                    number = numberedMatch.groupValues[1],
                    text = numberedMatch.groupValues[2],
                )
            )
            i++
            continue
        }

        paragraphBuffer.add(line)
        i++
    }

    flushParagraph()
    return blocks
}

@Composable
private fun buildInlineMarkdown(
    text: String,
    inlineCodeBg: Color,
    inlineCodeFg: Color,
    linkColor: Color,
    mathColor: Color,
): AnnotatedString {
    return buildAnnotatedString {
        var idx = 0
        while (idx < text.length) {
            when {
                // Inline code `...`
                text[idx] == '`' -> {
                    val end = text.indexOf('`', idx + 1)
                    if (end != -1) {
                        pushStyle(
                            SpanStyle(
                                fontFamily = JetBrainsMonoFamily,
                                background = inlineCodeBg,
                                color = inlineCodeFg,
                                fontSize = 13.5.sp,
                            )
                        )
                        append(" ${text.substring(idx + 1, end)} ")
                        pop()
                        idx = end + 1
                    } else {
                        append(text[idx])
                        idx++
                    }
                }
                // Inline math $...$
                text[idx] == '$' && idx + 1 < text.length && text[idx + 1] != '$' -> {
                    val end = text.indexOf('$', idx + 1)
                    if (end != -1 && end > idx + 1) {
                        val mathText = prettifyMathSymbols(text.substring(idx + 1, end))
                        pushStyle(
                            SpanStyle(
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.Medium,
                                color = mathColor,
                            )
                        )
                        append(mathText)
                        pop()
                        idx = end + 1
                    } else {
                        append('$')
                        idx++
                    }
                }
                // Bold **...**
                text.startsWith("**", idx) -> {
                    val end = text.indexOf("**", idx + 2)
                    if (end != -1) {
                        pushStyle(SpanStyle(fontWeight = FontWeight.Bold))
                        append(text.substring(idx + 2, end))
                        pop()
                        idx = end + 2
                    } else {
                        append("**")
                        idx += 2
                    }
                }
                // Strikethrough ~~...~~
                text.startsWith("~~", idx) -> {
                    val end = text.indexOf("~~", idx + 2)
                    if (end != -1) {
                        pushStyle(SpanStyle(textDecoration = TextDecoration.LineThrough))
                        append(text.substring(idx + 2, end))
                        pop()
                        idx = end + 2
                    } else {
                        append("~~")
                        idx += 2
                    }
                }
                // Italic *...*
                text[idx] == '*' && (idx + 1 < text.length && text[idx + 1] != ' ') -> {
                    val end = text.indexOf('*', idx + 1)
                    if (end != -1) {
                        pushStyle(SpanStyle(fontStyle = FontStyle.Italic))
                        append(text.substring(idx + 1, end))
                        pop()
                        idx = end + 1
                    } else {
                        append('*')
                        idx++
                    }
                }
                // Link [label](url)
                text[idx] == '[' -> {
                    val closeBracket = text.indexOf(']', idx + 1)
                    if (closeBracket != -1 && closeBracket + 1 < text.length && text[closeBracket + 1] == '(') {
                        val closeParen = text.indexOf(')', closeBracket + 2)
                        if (closeParen != -1) {
                            val label = text.substring(idx + 1, closeBracket)
                            pushStyle(
                                SpanStyle(
                                    color = linkColor,
                                    textDecoration = TextDecoration.Underline,
                                    fontWeight = FontWeight.Medium,
                                )
                            )
                            append(label)
                            pop()
                            idx = closeParen + 1
                        } else {
                            append('[')
                            idx++
                        }
                    } else {
                        append('[')
                        idx++
                    }
                }
                else -> {
                    append(text[idx])
                    idx++
                }
            }
        }
    }
}

private val CODE_KEYWORDS = setOf(
    "fun", "val", "var", "class", "interface", "object", "data", "sealed", "enum",
    "return", "if", "else", "when", "for", "while", "import", "package", "private",
    "public", "protected", "suspend", "override", "try", "catch", "finally", "throw",
    "true", "false", "null", "None", "True", "False", "def", "async", "await",
    "const", "let", "function", "export", "from", "in", "is", "as", "with", "yield",
    "lambda", "SELECT", "FROM", "WHERE", "INSERT", "UPDATE", "DELETE", "JOIN", "GROUP",
    "ORDER", "BY", "switch", "case", "break", "continue", "struct", "new", "void", "int",
)

private fun highlightCodeSyntax(code: String): AnnotatedString {
    val keywordColor = Color(0xFFC084FC)
    val stringColor = Color(0xFF34D399)
    val commentColor = Color(0xFF64748B)
    val numberColor = Color(0xFF38BDF8)

    return buildAnnotatedString {
        val lines = code.split("\n")
        lines.forEachIndexed { lineIdx, line ->
            val trimmed = line.trimStart()
            if (trimmed.startsWith("//") || trimmed.startsWith("# ") || trimmed.startsWith("-- ")) {
                pushStyle(SpanStyle(color = commentColor, fontStyle = FontStyle.Italic))
                append(line)
                pop()
            } else {
                var i = 0
                while (i < line.length) {
                    val ch = line[i]
                    when {
                        ch == '"' || ch == '\'' -> {
                            val quote = ch
                            var j = i + 1
                            while (j < line.length) {
                                if (line[j] == '\\' && j + 1 < line.length) {
                                    j += 2
                                } else if (line[j] == quote) {
                                    j++
                                    break
                                } else {
                                    j++
                                }
                            }
                            pushStyle(SpanStyle(color = stringColor))
                            append(line.substring(i, j))
                            pop()
                            i = j
                        }
                        ch.isLetter() || ch == '_' -> {
                            var j = i + 1
                            while (j < line.length && (line[j].isLetterOrDigit() || line[j] == '_')) {
                                j++
                            }
                            val word = line.substring(i, j)
                            if (word in CODE_KEYWORDS) {
                                pushStyle(SpanStyle(color = keywordColor, fontWeight = FontWeight.Medium))
                                append(word)
                                pop()
                            } else {
                                append(word)
                            }
                            i = j
                        }
                        ch.isDigit() -> {
                            var j = i + 1
                            while (j < line.length && (line[j].isDigit() || line[j] == '.')) {
                                j++
                            }
                            pushStyle(SpanStyle(color = numberColor))
                            append(line.substring(i, j))
                            pop()
                            i = j
                        }
                        else -> {
                            append(ch)
                            i++
                        }
                    }
                }
            }
            if (lineIdx < lines.lastIndex) append("\n")
        }
    }
}

@Composable
fun MarkdownRenderer(
    markdown: String,
    copyCodeLabel: String,
    copiedLabel: String,
    modifier: Modifier = Modifier,
) {
    val blocks = remember(markdown) { parseMarkdownBlocks(markdown) }
    val nexoraColors = LocalNexoraColors.current
    val inlineCodeBg = MaterialTheme.colorScheme.surfaceVariant
    val inlineCodeFg = nexoraColors.accentCyan
    val linkColor = nexoraColors.accentCyan
    val mathColor = nexoraColors.accentPurple
    val bodyColor = MaterialTheme.colorScheme.onBackground

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        blocks.forEach { block ->
            when (block) {
                is MarkdownBlock.Heading -> {
                    val style = when (block.level) {
                        1 -> MaterialTheme.typography.headlineSmall
                        2 -> MaterialTheme.typography.titleLarge
                        else -> MaterialTheme.typography.titleMedium
                    }
                    Text(
                        text = buildInlineMarkdown(block.text, inlineCodeBg, inlineCodeFg, linkColor, mathColor),
                        style = style.copy(fontWeight = FontWeight.Bold),
                        color = bodyColor,
                    )
                }

                is MarkdownBlock.Paragraph -> {
                    Text(
                        text = buildInlineMarkdown(block.text, inlineCodeBg, inlineCodeFg, linkColor, mathColor),
                        style = MaterialTheme.typography.bodyLarge,
                        color = bodyColor,
                    )
                }

                is MarkdownBlock.BulletItem -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = (block.indent * 14).dp),
                    ) {
                        Text(
                            text = if (block.indent > 0) "◦" else "•",
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                            color = nexoraColors.accentCyan,
                            modifier = Modifier.padding(end = 8.dp),
                        )
                        Text(
                            text = buildInlineMarkdown(block.text, inlineCodeBg, inlineCodeFg, linkColor, mathColor),
                            style = MaterialTheme.typography.bodyLarge,
                            color = bodyColor,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                is MarkdownBlock.NumberedItem -> {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = block.number,
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = nexoraColors.accentPurple,
                            modifier = Modifier.padding(end = 8.dp),
                        )
                        Text(
                            text = buildInlineMarkdown(block.text, inlineCodeBg, inlineCodeFg, linkColor, mathColor),
                            style = MaterialTheme.typography.bodyLarge,
                            color = bodyColor,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                is MarkdownBlock.BlockQuote -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                shape = RoundedCornerShape(8.dp),
                            )
                            .padding(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .height(20.dp)
                                .background(nexoraColors.accentPurple, RoundedCornerShape(2.dp)),
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = buildInlineMarkdown(block.text, inlineCodeBg, inlineCodeFg, linkColor, mathColor),
                            style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic),
                            color = nexoraColors.subtleText,
                        )
                    }
                }

                is MarkdownBlock.MathBlock -> {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        border = BorderStroke(1.dp, nexoraColors.accentPurple.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        SelectionContainer {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = block.expression,
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontFamily = JetBrainsMonoFamily,
                                        fontWeight = FontWeight.Medium,
                                    ),
                                    color = nexoraColors.accentCyan,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                }

                is MarkdownBlock.TableBlock -> {
                    MarkdownTableCard(
                        headers = block.headers,
                        rows = block.rows,
                        inlineCodeBg = inlineCodeBg,
                        inlineCodeFg = inlineCodeFg,
                        linkColor = linkColor,
                        mathColor = mathColor,
                    )
                }

                is MarkdownBlock.Divider -> {
                    HorizontalDivider(
                        color = nexoraColors.cardBorder,
                        thickness = 1.dp,
                    )
                }

                is MarkdownBlock.CodeBlock -> {
                    CodeBlockCard(
                        language = block.language,
                        code = block.code,
                        copyCodeLabel = copyCodeLabel,
                        copiedLabel = copiedLabel,
                    )
                }
            }
        }
    }
}

@Composable
private fun MarkdownTableCard(
    headers: List<String>,
    rows: List<List<String>>,
    inlineCodeBg: Color,
    inlineCodeFg: Color,
    linkColor: Color,
    mathColor: Color,
) {
    val nexoraColors = LocalNexoraColors.current
    val columnCount = maxOf(headers.size, rows.maxOfOrNull { it.size } ?: 0).coerceAtLeast(1)

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = nexoraColors.cardSurface,
        border = BorderStroke(1.dp, nexoraColors.cardBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Box(modifier = Modifier.horizontalScroll(rememberScrollState())) {
            Column(modifier = Modifier.width(IntrinsicSize.Max)) {
                // Header Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)),
                ) {
                    for (col in 0 until columnCount) {
                        val headerText = headers.getOrNull(col).orEmpty()
                        Text(
                            text = buildInlineMarkdown(headerText, inlineCodeBg, inlineCodeFg, linkColor, mathColor),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier
                                .widthIn(min = 110.dp, max = 220.dp)
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                        )
                    }
                }

                rows.forEachIndexed { rowIndex, row ->
                    HorizontalDivider(color = nexoraColors.cardBorder, thickness = 0.5.dp)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                if (rowIndex % 2 == 1) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                                else Color.Transparent
                            ),
                    ) {
                        for (col in 0 until columnCount) {
                            val cellText = row.getOrNull(col).orEmpty()
                            Text(
                                text = buildInlineMarkdown(cellText, inlineCodeBg, inlineCodeFg, linkColor, mathColor),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier
                                    .widthIn(min = 110.dp, max = 220.dp)
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CodeBlockCard(
    language: String,
    code: String,
    copyCodeLabel: String,
    copiedLabel: String,
) {
    val nexoraColors = LocalNexoraColors.current
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(2000)
            copied = false
        }
    }

    val highlighted = remember(code) { highlightCodeSyntax(code) }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = nexoraColors.codeBackground,
        border = BorderStroke(1.dp, nexoraColors.cardBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(nexoraColors.codeHeaderBackground)
                    .padding(start = 14.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = language.ifBlank { "code" }.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = nexoraColors.accentCyan,
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = if (copied) copiedLabel else copyCodeLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (copied) SuccessEmerald else Color(0xFFCBD5E1),
                    )
                    IconButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(code))
                            copied = true
                        },
                    ) {
                        Icon(
                            imageVector = if (copied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                            contentDescription = copyCodeLabel,
                            tint = if (copied) SuccessEmerald else Color(0xFFCBD5E1),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            SelectionContainer {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(14.dp),
                ) {
                    Text(
                        text = highlighted,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 13.5.sp,
                            lineHeight = 20.sp,
                        ),
                        color = nexoraColors.codeText,
                    )
                }
            }
        }
    }
}
