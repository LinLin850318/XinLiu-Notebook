package com.notebook.dlam.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.FormatBold
import androidx.compose.material.icons.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Title
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.moyun.ui.core.log.MoyunLog
import com.moyun.ui.scaffold.MoyunScaffold
import com.moyun.ui.theme.MoyunRadius
import com.moyun.ui.theme.MoyunTheme
import com.notebook.dlam.data.Document
import com.notebook.dlam.data.LiveIsland
import com.notebook.dlam.data.LocalNotify
import com.notebook.dlam.data.NotifyThrottle
import com.notebook.dlam.data.Store
import kotlinx.coroutines.delay

private const val TAG = "DocEditor"
private const val UNDO_LIMIT = 60
private const val AUTO_SAVE_DELAY = 800L

/**
 * 文档编辑页：txt / md 纯文本编辑。
 *
 * - 顶部：撤销 / 保存；
 * - 工具栏：标题 / 加粗 / 列表 / 引用 / 代码（简易 Markdown 语法插入）；
 * - 800ms 防抖自动保存回应用私有目录；
 * - 返回时若仍有未保存改动，弹窗确认是否保存。
 */
@Composable
fun DocEditorScreen(doc: Document, onBack: () -> Unit) {
    val c = MoyunTheme.colors
    val context = LocalContext.current

    var loaded by remember(doc.id) { mutableStateOf(false) }
    var value by remember(doc.id) { mutableStateOf(TextFieldValue("")) }
    var savedText by remember(doc.id) { mutableStateOf("") }
    var saving by remember(doc.id) { mutableStateOf(false) }
    var savedAt by remember(doc.id) { mutableLongStateOf(0L) }
    var showExitDialog by remember(doc.id) { mutableStateOf(false) }
    var discardOnExit by remember(doc.id) { mutableStateOf(false) }
    val undoStack = remember(doc.id) { mutableStateListOf<String>() }
    var lastPushAt by remember(doc.id) { mutableLongStateOf(0L) }

    val latestText = rememberUpdatedState(value.text)
    val latestDiscard = rememberUpdatedState(discardOnExit)
    val dirty = loaded && value.text != savedText

    // 读取原文
    LaunchedEffect(doc.id) {
        val text = Store.readTextFile(doc)
        value = TextFieldValue(text, TextRange(text.length))
        savedText = text
        loaded = true
        LiveIsland.noteEditing(doc.baseName.ifBlank { doc.name }, text.count { !it.isWhitespace() })
        NotifyThrottle.run {
            LocalNotify.editing(context, doc.baseName, text.count { !it.isWhitespace() }, true)
        }
    }

    // 防抖自动保存
    LaunchedEffect(value.text) {
        if (!loaded || value.text == savedText) return@LaunchedEffect
        saving = true
        delay(AUTO_SAVE_DELAY)
        if (Store.saveDocumentText(doc.id, value.text)) {
            savedText = value.text
            savedAt = System.currentTimeMillis()
        }
        saving = false
    }

    // 离开页面：兜底保存 + 撤岛 / 撤通知
    DisposableEffect(doc.id) {
        onDispose {
            val text = latestText.value
            if (!latestDiscard.value && text != savedText) Store.saveDocumentTextNow(doc.id, text)
            LiveIsland.noteEditingEnd()
            LocalNotify.cancel(context)
        }
    }

    fun pushUndo() {
        val now = System.currentTimeMillis()
        if (undoStack.size >= UNDO_LIMIT) undoStack.removeAt(0)
        undoStack.add(value.text)
        lastPushAt = now
    }

    fun insert(prefix: String, suffix: String = "", linePrefix: Boolean = false) {
        val text = value.text
        val start = value.selection.start.coerceIn(0, text.length)
        val end = value.selection.max.coerceIn(start, text.length)
        val selected = text.substring(start, end)
        pushUndo()
        if (linePrefix) {
            val lineStart = if (start == 0) 0 else text.lastIndexOf('\n', start - 1) + 1
            val newText = text.substring(0, lineStart) + prefix + text.substring(lineStart)
            value = TextFieldValue(newText, TextRange(start + prefix.length))
        } else {
            val newText = text.substring(0, start) + prefix + selected + suffix + text.substring(end)
            val cursor = if (selected.isEmpty()) {
                start + prefix.length
            } else {
                end + prefix.length + suffix.length
            }
            value = TextFieldValue(newText, TextRange(cursor))
        }
    }

    fun insertCodeBlock() {
        val text = value.text
        val start = value.selection.start.coerceIn(0, text.length)
        val end = value.selection.max.coerceIn(start, text.length)
        val selected = text.substring(start, end)
        pushUndo()
        val block = "```\n$selected\n```"
        val newText = text.substring(0, start) + block + text.substring(end)
        val cursor = start + 4 + selected.length
        value = TextFieldValue(newText, TextRange(cursor))
    }

    fun undo() {
        val previous = undoStack.removeLastOrNull() ?: return
        value = TextFieldValue(previous, TextRange(previous.length))
    }

    fun saveNow() {
        saving = true
        Store.saveDocumentTextNow(doc.id, value.text)
        savedText = value.text
        savedAt = System.currentTimeMillis()
        saving = false
        MoyunLog.i(TAG, "手动保存 ${doc.name}")
    }

    val requestBack: () -> Unit = {
        if (dirty) showExitDialog = true else onBack()
    }
    BackHandler(enabled = true) { requestBack() }

    val charCount = remember(value.text) { value.text.count { !it.isWhitespace() } }
    val lineCount = remember(value.text) { if (value.text.isEmpty()) 0 else value.text.count { it == '\n' } + 1 }

    MoyunScaffold(
        title = doc.baseName.ifBlank { doc.name },
        subtitle = when {
            saving -> "自动保存中…"
            savedAt > 0L -> "$charCount 字 · $lineCount 行 · 已保存 ${timeLabel(savedAt)}"
            else -> "$charCount 字 · $lineCount 行 · ${doc.ext.uppercase()} 可编辑"
        },
        onBack = requestBack,
        topBarActions = {
            IconButton(onClick = { undo() }) {
                Icon(
                    Icons.Rounded.Undo,
                    contentDescription = "撤销",
                    tint = if (undoStack.isNotEmpty()) c.accent else c.labelTertiary
                )
            }
            IconButton(onClick = { saveNow() }) {
                Icon(
                    Icons.Rounded.Save,
                    contentDescription = "保存",
                    tint = if (dirty) c.accent else c.labelSecondary
                )
            }
        }
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
        ) {
            MarkdownToolbar(
                onHeading = { insert("# ", linePrefix = true) },
                onBold = { insert("**", "**") },
                onList = { insert("- ", linePrefix = true) },
                onQuote = { insert("> ", linePrefix = true) },
                onCode = { insertCodeBlock() }
            )
            HorizontalDivider(color = c.divider, thickness = 0.5.dp)
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                BasicTextField(
                    value = value,
                    onValueChange = { newValue ->
                        val old = value
                        // 单字符输入不建快照（避免每个按键一条撤销记录），其余变更记一条
                        val simpleAppend = newValue.text.length == old.text.length + 1
                        if (!simpleAppend && old.text != newValue.text &&
                            System.currentTimeMillis() - lastPushAt > 1200L
                        ) {
                            if (undoStack.size >= UNDO_LIMIT) undoStack.removeAt(0)
                            undoStack.add(old.text)
                            lastPushAt = System.currentTimeMillis()
                        }
                        value = newValue
                        NotifyThrottle.run {
                            LocalNotify.editing(context, doc.baseName, newValue.text.count { !it.isWhitespace() }, true)
                        }
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 20.dp, vertical = 10.dp),
                    textStyle = TextStyle(
                        color = c.labelPrimary,
                        fontSize = 16.sp,
                        lineHeight = 27.sp
                    ),
                    cursorBrush = SolidColor(c.accent),
                    decorationBox = { inner ->
                        Box {
                            if (value.text.isEmpty()) {
                                Text(
                                    if (doc.isMarkdown) {
                                        "用 Markdown 编辑这篇文档…\n\n# 标题\n**重点**\n- 列表\n> 引用"
                                    } else {
                                        "这是纯文本文档，直接编辑即可。"
                                    },
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = c.labelTertiary
                                )
                            }
                            inner()
                        }
                    }
                )
            }
        }
    }

    if (showExitDialog) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showExitDialog = false },
            containerColor = c.surface,
            shape = RoundedCornerShape(MoyunRadius.dialog),
            title = { Text("保存修改？", style = MaterialTheme.typography.titleLarge, color = c.labelPrimary) },
            text = {
                Text(
                    "《${doc.name}》有未保存的修改，返回前是否保存？",
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.labelSecondary
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    Store.saveDocumentTextNow(doc.id, value.text)
                    savedText = value.text
                    showExitDialog = false
                    onBack()
                }) {
                    Text("保存并返回", color = c.accent, style = MaterialTheme.typography.labelLarge)
                }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        // 放弃修改：把文件恢复为上次保存的内容
                        Store.saveDocumentTextNow(doc.id, savedText)
                        discardOnExit = true
                        showExitDialog = false
                        onBack()
                    }) {
                        Text("不保存", color = c.danger, style = MaterialTheme.typography.labelLarge)
                    }
                    TextButton(onClick = { showExitDialog = false }) {
                        Text("取消", color = c.labelSecondary, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        )
    }
}

/** 简易 Markdown 工具栏 */
@Composable
private fun MarkdownToolbar(
    onHeading: () -> Unit,
    onBold: () -> Unit,
    onList: () -> Unit,
    onQuote: () -> Unit,
    onCode: () -> Unit
) {
    val c = MoyunTheme.colors
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ToolButton(Icons.Rounded.Title, "标题", onHeading)
        ToolButton(Icons.Rounded.FormatBold, "加粗", onBold)
        ToolButton(Icons.Rounded.FormatListBulleted, "列表", onList)
        ToolButton(Icons.Rounded.FormatQuote, "引用", onQuote)
        ToolButton(Icons.Rounded.Code, "代码", onCode)
        Spacer(Modifier.width(4.dp))
        Text(
            "Markdown",
            style = MaterialTheme.typography.labelSmall,
            color = c.labelTertiary,
            modifier = Modifier.weight(1f),
            maxLines = 1
        )
    }
}

@Composable
private fun ToolButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit
) {
    val c = MoyunTheme.colors
    Box(
        Modifier
            .size(34.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(c.container8)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = label, tint = c.labelSecondary, modifier = Modifier.size(18.dp))
    }
}
