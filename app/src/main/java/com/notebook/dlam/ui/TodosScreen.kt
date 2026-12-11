package com.notebook.dlam.ui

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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.moyun.ui.component.EmptyState
import com.moyun.ui.component.MoyunBadge
import com.moyun.ui.component.MoyunCard
import com.moyun.ui.component.SectionHeader
import com.moyun.ui.scaffold.MoyunScaffold
import com.moyun.ui.theme.MoyunTheme
import com.notebook.dlam.data.Store
import com.notebook.dlam.data.Todo
import java.time.LocalDate

private enum class TodoFilter(val label: String) { ALL("全部"), TODAY("今日"), OPEN("未完成") }

/**
 * 待办 Tab：增删改 + 完成勾选 + 优先级 + 今日视图。
 */
@Composable
fun TodosScreen(selectedTab: Int, onTabSelected: (Int) -> Unit) {
    val todos by Store.todos.collectAsState()
    val c = MoyunTheme.colors
    val today = LocalDate.now().toEpochDay()

    var filter by remember { mutableStateOf(TodoFilter.TODAY) }
    var input by remember { mutableStateOf("") }
    var priority by remember { mutableIntStateOf(1) }
    var deleteTarget by remember { mutableStateOf<Todo?>(null) }

    val visible = remember(todos, filter, today) {
        val base = when (filter) {
            TodoFilter.ALL -> todos
            TodoFilter.TODAY -> todos.filter { it.dueDay == today || (it.dueDay == 0L && !it.done) }
            TodoFilter.OPEN -> todos.filterNot { it.done }
        }
        base.sortedWith(
            compareBy<Todo> { it.done }
                .thenByDescending { it.priority }
                .thenBy { it.createdAt }
        )
    }
    val doneCount = todos.count { it.done }
    val todayCount = todos.count { it.dueDay == today }
    val todayDone = todos.count { it.dueDay == today && it.done }

    fun addTodo() {
        val text = input.trim()
        if (text.isEmpty()) return
        Store.addTodo(text = text, priority = priority, dueDay = today)
        input = ""
    }

    MoyunScaffold(
        title = "待办",
        subtitle = "今日 $todayDone/$todayCount · 已完成 $doneCount/${todos.size}",
        tabs = MainTabs,
        selectedTab = selectedTab,
        onTabSelected = onTabSelected
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(
                    start = 16.dp,
                    end = 16.dp,
                    top = padding.calculateTopPadding() + 4.dp,
                    bottom = padding.calculateBottomPadding()
                )
                .imePadding()
        ) {
            MoyunCard(contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = it },
                        modifier = Modifier.weight(1f),
                        placeholder = {
                            Text(
                                "添加待办，回车或点 + 保存",
                                style = MaterialTheme.typography.bodyMedium,
                                color = c.labelTertiary
                            )
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    IconButton(onClick = { addTodo() }) {
                        Icon(Icons.Rounded.Add, contentDescription = "添加待办", tint = c.accent)
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("优先级", style = MaterialTheme.typography.labelMedium, color = c.labelSecondary)
                    Spacer(Modifier.width(8.dp))
                    listOf(0, 1, 2).forEach { p ->
                        PillChip(
                            text = priorityLabel(p),
                            selected = priority == p,
                            onClick = { priority = p },
                            tint = priorityColor(p)
                        )
                        Spacer(Modifier.width(6.dp))
                    }
                    Spacer(Modifier.weight(1f))
                    Text("截止：今天", style = MaterialTheme.typography.labelSmall, color = c.labelTertiary)
                }
            }

            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TodoFilter.entries.forEach { f ->
                    PillChip(text = f.label, selected = filter == f, onClick = { filter = f })
                }
            }
            Spacer(Modifier.height(4.dp))

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(top = 4.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (visible.isEmpty()) {
                    item(key = "empty") {
                        EmptyState(
                            title = when (filter) {
                                TodoFilter.TODAY -> "今天还没有待办"
                                TodoFilter.OPEN -> "全部完成，休息一下"
                                TodoFilter.ALL -> "还没有待办"
                            },
                            subtitle = "在上方输入框添加一条",
                            icon = Icons.Rounded.CheckCircle
                        )
                    }
                } else {
                    item(key = "header") { SectionHeader(filter.label + " · " + visible.size + " 项") }
                    items(visible, key = { it.id }) { todo ->
                        TodoRow(
                            todo = todo,
                            onToggle = { Store.toggleTodo(todo.id) },
                            onPriority = { newPriority ->
                                Store.updateTodo(todo.copy(priority = newPriority))
                            },
                            onMoveToday = {
                                Store.updateTodo(todo.copy(dueDay = LocalDate.now().toEpochDay()))
                            },
                            onDelete = { deleteTarget = todo }
                        )
                    }
                }
            }
        }
    }

    deleteTarget?.let { todo ->
        ConfirmDialog(
            title = "删除待办",
            message = "确定删除「${todo.text}」？",
            confirmText = "删除",
            danger = true,
            onConfirm = {
                Store.deleteTodo(todo.id)
                deleteTarget = null
            },
            onDismiss = { deleteTarget = null }
        )
    }
}

@Composable
private fun TodoRow(
    todo: Todo,
    onToggle: () -> Unit,
    onPriority: (Int) -> Unit,
    onMoveToday: () -> Unit,
    onDelete: () -> Unit
) {
    val c = MoyunTheme.colors
    var menu by remember { mutableStateOf(false) }
    val priorityTint = priorityColor(todo.priority)

    MoyunCard(
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onToggle, modifier = Modifier.size(36.dp)) {
                Icon(
                    imageVector = if (todo.done) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                    contentDescription = if (todo.done) "标记未完成" else "标记完成",
                    tint = if (todo.done) c.success else c.labelTertiary,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(Modifier.width(6.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    todo.text,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (todo.done) c.labelTertiary else c.labelPrimary,
                    textDecoration = if (todo.done) TextDecoration.LineThrough else null,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(3.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MoyunBadge(text = "${priorityLabel(todo.priority)}优先级", color = priorityTint)
                    if (todo.dueDay > 0L) {
                        Spacer(Modifier.width(6.dp))
                        MoyunBadge(
                            text = dayLabel(todo.dueDay),
                            color = if (todo.dueDay < LocalDate.now().toEpochDay() && !todo.done) c.danger else c.info
                        )
                    }
                }
            }
            Box {
                IconButton(onClick = { menu = true }) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = "更多操作", tint = c.labelSecondary)
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    listOf(2, 1, 0).forEach { p ->
                        DropdownMenuItem(
                            text = { Text("优先级：${priorityLabel(p)}") },
                            leadingIcon = {
                                Box(
                                    Modifier
                                        .size(10.dp)
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(priorityColor(p))
                                )
                            },
                            onClick = { menu = false; onPriority(p) }
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("移到今天") },
                        onClick = {
                            menu = false
                            onMoveToday()
                        }
                    )
                    HorizontalDivider(color = c.divider)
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
