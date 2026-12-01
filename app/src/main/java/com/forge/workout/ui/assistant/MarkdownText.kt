package com.forge.workout.ui.assistant

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import com.forge.workout.ui.theme.ForgeThemeTokens

@Composable
fun MarkdownText(
    markdown: String,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.bodyMedium,
    color: Color = ForgeThemeTokens.colors.inkPrimary,
) {
    val c = ForgeThemeTokens.colors
    val normalized = remember(markdown) { normalizeMarkdownLines(markdown) }
    val annotated = remember(normalized, c.canvas) {
        buildSimpleMarkdown(normalized, codeBg = c.canvas)
    }
    Text(
        text = annotated,
        style = style,
        color = color,
        modifier = modifier,
    )
}

private fun normalizeMarkdownLines(raw: String): String {
    val lines = raw.lines()
    val out = StringBuilder()
    var inFence = false
    lines.forEachIndexed { idx, line ->
        val trimmedStart = line.trimStart()
        if (trimmedStart.startsWith("```")) {
            inFence = !inFence
            return@forEachIndexed
        }
        val transformed = if (inFence) {
            "`$line`"
        } else {
            when {
                trimmedStart.startsWith("#### ") -> "**${trimmedStart.removePrefix("#### ").trim()}**"
                trimmedStart.startsWith("### ") -> "**${trimmedStart.removePrefix("### ").trim()}**"
                trimmedStart.startsWith("## ") -> "**${trimmedStart.removePrefix("## ").trim()}**"
                trimmedStart.startsWith("# ") -> "**${trimmedStart.removePrefix("# ").trim()}**"
                trimmedStart.startsWith("- ") -> "• ${trimmedStart.removePrefix("- ")}"
                trimmedStart.startsWith("* ") -> "• ${trimmedStart.removePrefix("* ")}"
                else -> line
            }
        }
        if (out.isNotEmpty() && idx > 0) out.append('\n')
        out.append(transformed)
    }
    return out.toString()
}

private fun buildSimpleMarkdown(text: String, codeBg: Color): AnnotatedString = buildAnnotatedString {
    var i = 0
    val len = text.length
    while (i < len) {
        when {
            text.startsWith("**", i) -> {
                val end = text.indexOf("**", i + 2)
                if (end > i + 2) {
                    val startIdx = length
                    append(text.substring(i + 2, end))
                    addStyle(SpanStyle(fontWeight = FontWeight.SemiBold), startIdx, length)
                    i = end + 2
                } else {
                    append("**")
                    i += 2
                }
            }
            text[i] == '`' -> {
                val end = text.indexOf('`', i + 1)
                if (end > i + 1) {
                    val startIdx = length
                    append(text.substring(i + 1, end))
                    addStyle(
                        SpanStyle(
                            fontFamily = FontFamily.Monospace,
                            background = codeBg,
                        ),
                        startIdx,
                        length,
                    )
                    i = end + 1
                } else {
                    append('`')
                    i += 1
                }
            }
            text[i] == '*' && (i + 1 >= len || text[i + 1] != ' ') -> {
                val end = text.indexOf('*', i + 1)
                if (end > i + 1 && !text.substring(i + 1, end).contains('\n')) {
                    val startIdx = length
                    append(text.substring(i + 1, end))
                    addStyle(SpanStyle(fontStyle = FontStyle.Italic), startIdx, length)
                    i = end + 1
                } else {
                    append('*')
                    i += 1
                }
            }
            else -> {
                append(text[i])
                i += 1
            }
        }
    }
}
