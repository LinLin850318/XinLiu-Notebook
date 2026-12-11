package com.notebook.dlam.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.moyun.ui.scaffold.MoyunScaffold
import com.moyun.ui.theme.MoyunTheme
import com.notebook.dlam.data.LiveIsland
import com.notebook.dlam.data.LocalNotify
import com.notebook.dlam.data.NotifyThrottle
import com.notebook.dlam.data.Store
import kotlinx.coroutines.delay

/**
 * 笔记编辑页：Markdown 风格纯文本，600ms 防抖自动保存，实时字数统计，可置顶。
 * 编辑状态会同步到实况通知（岛上）与本地通知兜底。
 */
@Composable
fun NoteEditorScreen(noteId: String, onBack: () -> Unit) {
    val notes by Store.notes.collectAsState()
    val note = notes.firstOrNull { it.id == noteId }
    val c = MoyunTheme.colors
    val context = LocalContext.current

    var text by remember(noteId) { mutableStateOf(note?.content.orEmpty()) }
    var savedAt by remember(noteId) { mutableStateOf(note?.updatedAt ?: 0L) }
    var saving by remember(noteId) { mutableStateOf(false) }

    val latestText = rememberUpdatedState(text)

    // 防抖自动保存
    LaunchedEffect(text) {
        if (text == Store.note(noteId)?.content.orEmpty()) return@LaunchedEffect
        saving = true
        delay(600)
        Store.updateNoteContent(noteId, text)
        savedAt = System.currentTimeMillis()
        saving = false
    }

    // 离开页面时兜底保存（含被系统返回键弹出）
    DisposableEffect(noteId) {
        onDispose {
            Store.updateNoteContent(noteId, latestText.value)
            LiveIsland.noteEditingEnd()
            LocalNotify.cancel(context)
        }
    }

    val flushAndBack: () -> Unit = {
        Store.updateNoteContent(noteId, text)
        onBack()
    }
    BackHandler(enabled = true) { flushAndBack() }

    val charCount = remember(text) { text.count { !it.isWhitespace() } }
    val lineCount = remember(text) { if (text.isEmpty()) 0 else text.count { it == '\n' } + 1 }
    val title = remember(text) {
        text.lineSequence()
            .firstOrNull { it.isNotBlank() }
            ?.trim()
            ?.trimStart('#')
            ?.trim()
            ?.take(24)
            ?.ifBlank { "新建笔记" }
            ?: "新建笔记"
    }

    // 进入编辑页即上报「笔记编辑」实况状态
    LaunchedEffect(noteId) {
        LiveIsland.noteEditing(title, charCount)
        NotifyThrottle.run { LocalNotify.editing(context, title, charCount, true) }
    }

    MoyunScaffold(
        title = title,
        subtitle = when {
            saving -> "编辑中… $charCount 字"
            else -> "$charCount 字 · $lineCount 行 · ${if (savedAt > 0L) "已自动保存 ${timeLabel(savedAt)}" else "未保存"}"
        },
        onBack = flushAndBack,
        topBarActions = {
            IconButton(onClick = { Store.toggleNotePinned(noteId) }) {
                Icon(
                    imageVector = if (note?.pinned == true) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                    contentDescription = if (note?.pinned == true) "取消置顶" else "置顶",
                    tint = if (note?.pinned == true) c.warning else c.labelSecondary
                )
            }
        }
    ) { padding ->
        Box(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
        ) {
            BasicTextField(
                value = text,
                onValueChange = { newText ->
                    text = newText
                    NotifyThrottle.run {
                        val count = newText.count { !it.isWhitespace() }
                        LiveIsland.noteEditing(title, count)
                        LocalNotify.editing(context, title, count, true)
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                textStyle = TextStyle(
                    color = c.labelPrimary,
                    fontSize = 16.sp,
                    lineHeight = 27.sp
                ),
                cursorBrush = SolidColor(c.accent),
                decorationBox = { innerTextField ->
                    Box {
                        if (text.isEmpty()) {
                            Text(
                                "用 Markdown 记下此刻的想法…\n\n# 标题\n- 列表\n**重点**",
                                style = MaterialTheme.typography.bodyLarge,
                                color = c.labelTertiary
                            )
                        }
                        innerTextField()
                    }
                }
            )
        }
    }
}
