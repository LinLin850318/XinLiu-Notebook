package com.notebook.dlam.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.moyun.ui.theme.MoyunTheme

/** Markdown 块类型 */
enum class MdKind { H1, H2, H3, QUOTE, CODE, BULLET, ORDERED, PARAGRAPH }

data class MdBlock(val kind: MdKind, val text: String)

private val ORDERED_REGEX = Regex("^\\d+[.)]\\s+")

/**
 * 极简 Markdown 分块解析：标题 / 引用 / 列表 / 代码块 / 段落。
 * 只做阅读渲染需要的结构，不实现完整 CommonMark。
 */
fun parseMarkdown(source: String): List<MdBlock> {
    val blocks = mutableListOf<MdBlock>()
    val paragraph = StringBuilder()
    var inCode = false
    val code = StringBuilder()

    fun flushParagraph() {
        if (paragraph.isNotBlank()) {
            blocks += MdBlock(MdKind.PARAGRAPH, paragraph.toString().trim())
        }
        paragraph.clear()
    }

    source.lines().forEach { rawLine ->
        val line = rawLine.trimEnd()
        val trimmed = line.trimStart()

        if (trimmed.startsWith("```")) {
            if (inCode) {
                blocks += MdBlock(MdKind.CODE, code.toString().trimEnd())
                code.clear()
                inCode = false
            } else {
                flushParagraph()
                inCode = true
            }
            return@forEach
        }
        if (inCode) {
            code.appendLine(line)
            return@forEach
        }

        when {
            trimmed.isEmpty() -> flushParagraph()
            trimmed.startsWith("### ") -> {
                flushParagraph()
                blocks += MdBlock(MdKind.H3, trimmed.removePrefix("### ").trim())
            }
            trimmed.startsWith("## ") -> {
                flushParagraph()
                blocks += MdBlock(MdKind.H2, trimmed.removePrefix("## ").trim())
            }
            trimmed.startsWith("# ") -> {
                flushParagraph()
                blocks += MdBlock(MdKind.H1, trimmed.removePrefix("# ").trim())
            }
            trimmed.startsWith("> ") -> {
                flushParagraph()
                blocks += MdBlock(MdKind.QUOTE, trimmed.removePrefix("> ").trim())
            }
            trimmed.startsWith("- ") || trimmed.startsWith("* ") -> {
                flushParagraph()
                blocks += MdBlock(MdKind.BULLET, trimmed.substring(2).trim())
            }
            ORDERED_REGEX.containsMatchIn(trimmed) -> {
                flushParagraph()
                blocks += MdBlock(MdKind.ORDERED, ORDERED_REGEX.replace(trimmed, "").trim())
            }
            else -> paragraph.appendLine(trimmed)
        }
    }
    if (inCode && code.isNotBlank()) blocks += MdBlock(MdKind.CODE, code.toString().trimEnd())
    flushParagraph()
    return blocks
}

/** 纯文本分块：按空行切段落，段内保留换行。 */
fun parsePlainText(source: String): List<MdBlock> {
    if (source.isBlank()) return emptyList()
    return source.split(Regex("\\n\\s*\\n"))
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .map { MdBlock(MdKind.PARAGRAPH, it) }
}

/** 行内样式：**粗体** 与 `代码`。 */
fun inlineMarkdown(raw: String, codeBackground: Color): AnnotatedString = buildAnnotatedString {
    var index = 0
    while (index < raw.length) {
        val char = raw[index]
        if (char == '*' && index + 1 < raw.length && raw[index + 1] == '*') {
            val end = raw.indexOf("**", index + 2)
            if (end > index + 2) {
                withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) {
                    append(raw.substring(index + 2, end))
                }
                index = end + 2
                continue
            }
        }
        if (char == '`') {
            val end = raw.indexOf('`', index + 1)
            if (end > index + 1) {
                withStyle(SpanStyle(fontFamily = FontFamily.Monospace, background = codeBackground)) {
                    append(raw.substring(index + 1, end))
                }
                index = end + 1
                continue
            }
        }
        append(char)
        index++
    }
}

/** 渲染单个 Markdown 块，字号与行距由阅读页设置决定。 */
@Composable
fun MdBlockView(block: MdBlock, fontSize: Float, lineSpacing: Float) {
    val c = MoyunTheme.colors
    val inline = remember(block.text, c.container8) { inlineMarkdown(block.text, c.container8) }
    val base = MaterialTheme.typography.bodyLarge.copy(
        fontSize = fontSize.sp,
        lineHeight = (fontSize * lineSpacing).sp,
        color = c.labelPrimary
    )

    when (block.kind) {
        MdKind.H1 -> Text(
            inline,
            style = base.copy(
                fontSize = (fontSize * 1.7f).sp,
                lineHeight = (fontSize * 1.7f * 1.3f).sp,
                fontWeight = FontWeight.Bold
            ),
            modifier = Modifier.padding(top = 18.dp, bottom = 8.dp)
        )
        MdKind.H2 -> Text(
            inline,
            style = base.copy(
                fontSize = (fontSize * 1.4f).sp,
                lineHeight = (fontSize * 1.4f * 1.3f).sp,
                fontWeight = FontWeight.Bold
            ),
            modifier = Modifier.padding(top = 14.dp, bottom = 6.dp)
        )
        MdKind.H3 -> Text(
            inline,
            style = base.copy(
                fontSize = (fontSize * 1.18f).sp,
                lineHeight = (fontSize * 1.18f * 1.35f).sp,
                fontWeight = FontWeight.SemiBold
            ),
            modifier = Modifier.padding(top = 12.dp, bottom = 5.dp)
        )
        MdKind.QUOTE -> Box(
            Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(c.container8)
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Text(inline, style = base.copy(color = c.labelSecondary))
        }
        MdKind.CODE -> Box(
            Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(c.container8)
                .padding(12.dp)
        ) {
            Text(
                block.text,
                style = base.copy(
                    fontFamily = FontFamily.Monospace,
                    fontSize = (fontSize * 0.86f).sp,
                    lineHeight = (fontSize * 0.86f * 1.5f).sp
                )
            )
        }
        MdKind.BULLET, MdKind.ORDERED -> Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
            Text("•", style = base.copy(color = c.accent))
            Spacer(Modifier.width(8.dp))
            Text(inline, style = base, modifier = Modifier.weight(1f))
        }
        MdKind.PARAGRAPH -> Text(
            inline,
            style = base,
            modifier = Modifier.padding(vertical = 5.dp)
        )
    }
}
