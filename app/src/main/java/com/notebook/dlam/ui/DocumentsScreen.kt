package com.notebook.dlam.ui

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PictureAsPdf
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.moyun.ui.component.EmptyState
import com.moyun.ui.component.MoyunCard
import com.moyun.ui.component.SectionHeader
import com.moyun.ui.core.MoyunFormat
import com.moyun.ui.scaffold.MoyunScaffold
import com.moyun.ui.theme.MoyunTheme
import com.notebook.dlam.data.Document
import com.notebook.dlam.data.Store
import kotlinx.coroutines.launch

/**
 * 文档 Tab：本地文档库（导入 / 扫描 / 搜索 / 最近打开 / 重命名 / 删除）。
 */
@Composable
fun DocumentsScreen(
    selectedTab: Int,
    onTabSelected: (Int) -> Unit,
    onOpenDoc: (Document) -> Unit,
    onOpenScan: () -> Unit = {}
) {
    val docs by Store.documents.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val c = MoyunTheme.colors

    var query by remember { mutableStateOf("") }
    var importing by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<Document?>(null) }
    var deleteTarget by remember { mutableStateOf<Document?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNullOrEmpty()) return@rememberLauncherForActivityResult
        importing = true
        scope.launch {
            val count = Store.importUris(context, uris)
            importing = false
            val message = if (count > 0) "已导入 $count 个文档" else "未导入：仅支持 txt / md / pdf / 图片"
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }

    val filtered = remember(docs, query) {
        val base = if (query.isBlank()) docs
        else docs.filter { it.name.contains(query.trim(), ignoreCase = true) }
        base.sortedByDescending { it.importedAt }
    }
    val recent = remember(docs) {
        docs.filter { it.lastOpenedAt > 0L }.sortedByDescending { it.lastOpenedAt }.take(3)
    }

    MoyunScaffold(
        title = "文档",
        subtitle = if (importing) "正在导入…" else "${docs.size} 个文档 · 本地存储",
        tabs = MainTabs,
        selectedTab = selectedTab,
        onTabSelected = onTabSelected,
        topBarActions = {
            IconButton(onClick = onOpenScan) {
                Icon(Icons.Rounded.DocumentScanner, contentDescription = "扫描文档", tint = c.accent)
            }
            IconButton(
                onClick = { picker.launch(arrayOf("*/*")) }
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "导入文档", tint = c.accent)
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
            item(key = "search") {
                SearchField(value = query, onValueChange = { query = it }, hint = "搜索文档名称")
            }

            if (recent.isNotEmpty() && query.isBlank()) {
                item(key = "recent-header") { SectionHeader("最近打开") }
                items(recent, key = { "recent-${it.id}" }) { doc ->
                    DocumentRow(
                        doc = doc,
                        onOpen = { onOpenDoc(doc) },
                        onRename = { renameTarget = doc },
                        onDelete = { deleteTarget = doc }
                    )
                }
            }

            item(key = "all-header") {
                SectionHeader(if (query.isBlank()) "全部文档" else "搜索结果 ${filtered.size}")
            }

            if (filtered.isEmpty()) {
                item(key = "empty") {
                    EmptyState(
                        title = if (query.isBlank()) "还没有文档" else "没有匹配的文档",
                        subtitle = if (query.isBlank()) "点击右上角 + 导入 txt / md / pdf" else "换个关键词试试",
                        icon = Icons.Rounded.Description
                    )
                }
            } else {
                items(filtered, key = { it.id }) { doc ->
                    DocumentRow(
                        doc = doc,
                        onOpen = { onOpenDoc(doc) },
                        onRename = { renameTarget = doc },
                        onDelete = { deleteTarget = doc }
                    )
                }
            }
        }
    }

    renameTarget?.let { doc ->
        TextInputDialog(
            title = "重命名文档",
            initial = doc.baseName,
            hint = "文档名称",
            onDismiss = { renameTarget = null },
            onConfirm = { name ->
                Store.renameDocument(doc.id, name)
                renameTarget = null
            }
        )
    }

    deleteTarget?.let { doc ->
        ConfirmDialog(
            title = "删除文档",
            message = "确定删除《${doc.name}》？文件会从本地存储移除，操作不可恢复。",
            confirmText = "删除",
            danger = true,
            onConfirm = {
                Store.deleteDocument(doc.id)
                deleteTarget = null
            },
            onDismiss = { deleteTarget = null }
        )
    }
}

@Composable
private fun DocumentRow(
    doc: Document,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit
) {
    val c = MoyunTheme.colors
    var menu by remember { mutableStateOf(false) }

    MoyunCard(
        onClick = onOpen,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(c.accent.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (doc.isPdf) Icons.Rounded.PictureAsPdf else Icons.Rounded.Description,
                    contentDescription = null,
                    tint = c.accent,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    doc.name,
                    style = MaterialTheme.typography.bodyLarge,
                    color = c.labelPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    "${doc.ext.uppercase()} · ${MoyunFormat.bytes(doc.size)} · ${timeLabel(doc.lastOpenedAt)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.labelSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Box {
                IconButton(onClick = { menu = true }) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = "更多操作", tint = c.labelSecondary)
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(
                        text = { Text("重命名") },
                        leadingIcon = { Icon(Icons.Rounded.Edit, null) },
                        onClick = { menu = false; onRename() }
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
