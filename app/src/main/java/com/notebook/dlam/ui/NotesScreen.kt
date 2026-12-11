package com.notebook.dlam.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.moyun.ui.component.EmptyState
import com.moyun.ui.component.MoyunCard
import com.moyun.ui.component.SectionHeader
import com.moyun.ui.scaffold.MoyunScaffold
import com.moyun.ui.theme.MoyunTheme
import com.notebook.dlam.data.Note
import com.notebook.dlam.data.Store

/**
 * 笔记 Tab：Markdown 风格纯文本笔记（置顶 / 字数 / 自动保存状态）。
 */
@Composable
fun NotesScreen(
    selectedTab: Int,
    onTabSelected: (Int) -> Unit,
    onOpenNote: (String) -> Unit
) {
    val notes by Store.notes.collectAsState()
    val c = MoyunTheme.colors
    var deleteTarget by remember { mutableStateOf<Note?>(null) }
    var lastDeleted by remember { mutableStateOf<Note?>(null) }

    val sorted = remember(notes) {
        notes.sortedWith(compareByDescending<Note> { it.pinned }.thenByDescending { it.updatedAt })
    }

    MoyunScaffold(
        title = "笔记",
        subtitle = "${notes.size} 条笔记 · 自动保存",
        tabs = MainTabs,
        selectedTab = selectedTab,
        onTabSelected = onTabSelected,
        topBarActions = {
            IconButton(onClick = { onOpenNote(Store.createNote().id) }) {
                Icon(Icons.Rounded.Add, contentDescription = "新建笔记", tint = c.accent)
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = padding.calculateTopPadding() + 4.dp,
                bottom = padding.calculateBottomPadding() + 8.dp
            ),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (sorted.isEmpty()) {
                item(key = "empty") {
                    EmptyState(
                        title = "还没有笔记",
                        subtitle = "点击右上角 +，用 Markdown 记下此刻的想法",
                        icon = Icons.Rounded.Edit
                    )
                }
            } else {
                val pinnedNotes = sorted.filter { it.pinned }
                val otherNotes = sorted.filterNot { it.pinned }
                if (pinnedNotes.isNotEmpty()) {
                    item(key = "pinned-header") { SectionHeader("置顶") }
                    items(pinnedNotes, key = { it.id }) { note ->
                        NoteRow(
                            note = note,
                            onOpen = { onOpenNote(note.id) },
                            onTogglePin = { Store.toggleNotePinned(note.id) },
                            onDelete = { deleteTarget = note }
                        )
                    }
                }
                if (otherNotes.isNotEmpty()) {
                    item(key = "others-header") { SectionHeader("全部笔记") }
                    items(otherNotes, key = { it.id }) { note ->
                        NoteRow(
                            note = note,
                            onOpen = { onOpenNote(note.id) },
                            onTogglePin = { Store.toggleNotePinned(note.id) },
                            onDelete = { deleteTarget = note }
                        )
                    }
                }
            }
        }
    }

    deleteTarget?.let { note ->
        ConfirmDialog(
            title = "删除笔记",
            message = "确定删除《${note.title}》？操作不可恢复。",
            confirmText = "删除",
            danger = true,
            onConfirm = {
                lastDeleted = Store.deleteNoteAndReturn(note.id)
                deleteTarget = null
            },
            onDismiss = { deleteTarget = null }
        )
    }

    lastDeleted?.let { note ->
        ConfirmDialog(
            title = "已删除",
            message = "《${note.title}》已删除，可撤销。",
            confirmText = "撤销",
            danger = false,
            onConfirm = {
                Store.restoreNote(note)
                lastDeleted = null
            },
            onDismiss = { lastDeleted = null }
        )
    }
}

@Composable
private fun NoteRow(
    note: Note,
    onOpen: () -> Unit,
    onTogglePin: () -> Unit,
    onDelete: () -> Unit
) {
    val c = MoyunTheme.colors
    var menu by remember { mutableStateOf(false) }

    MoyunCard(
        onClick = onOpen,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (note.pinned) {
                        Icon(
                            Icons.Rounded.Star,
                            contentDescription = "已置顶",
                            tint = c.warning,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                    }
                    Text(
                        note.title,
                        style = MaterialTheme.typography.bodyLarge,
                        color = c.labelPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }
                Spacer(Modifier.height(3.dp))
                Text(
                    note.preview.ifBlank { "（空白笔记）" },
                    style = MaterialTheme.typography.bodySmall,
                    color = c.labelSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(5.dp))
                Text(
                    "${note.charCount} 字 · ${timeLabel(note.updatedAt)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = c.labelTertiary
                )
            }
            Box {
                IconButton(onClick = { menu = true }) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = "更多操作", tint = c.labelSecondary)
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(
                        text = { Text(if (note.pinned) "取消置顶" else "置顶") },
                        leadingIcon = {
                            Icon(
                                if (note.pinned) Icons.Rounded.StarBorder else Icons.Rounded.Star,
                                null
                            )
                        },
                        onClick = { menu = false; onTogglePin() }
                    )
                    DropdownMenuItem(
                        text = { Text("删除", color = c.danger) },
                        leadingIcon = { Icon(Icons.Rounded.Delete, null, tint = c.danger) },
                        onClick = { menu = false; onDelete() }
                    )
                }
            }
        }
    }
}
