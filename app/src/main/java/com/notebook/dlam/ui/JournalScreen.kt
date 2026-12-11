package com.notebook.dlam.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.moyun.ui.component.MoyunCard
import com.moyun.ui.component.MoyunPillButton
import com.moyun.ui.component.SectionHeader
import com.moyun.ui.scaffold.MoyunScaffold
import com.moyun.ui.theme.MoyunTheme
import com.notebook.dlam.data.JournalEntry
import com.notebook.dlam.data.JournalStore
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val KINDS = listOf("工作", "学习", "生活")

/**
 * 手记：记录每天的工作 / 学习 / 生活投入，并按周复盘。
 *
 * 与「待办」区别：待办是计划，手记是实际发生的事与耗时；
 * 与「专注」区别：专注统计番茄钟，手记允许手动补记任何时段的投入。
 */
@Composable
fun JournalScreen(onBack: () -> Unit = {}) {
    val ctx = LocalContext.current
    val colors = MoyunTheme.colors
    var entries by remember { mutableStateOf(JournalStore.all(ctx)) }
    var showAdd by remember { mutableStateOf(false) }
    var kind by remember { mutableStateOf(KINDS.first()) }
    var title by remember { mutableStateOf("") }
    var content by remember { mutableStateOf("") }
    var minutesText by remember { mutableStateOf("30") }
    var pendingDelete by remember { mutableStateOf<JournalEntry?>(null) }

    val today = remember(entries) { JournalStore.entriesOn(ctx, System.currentTimeMillis()) }
    val week = remember(entries) { JournalStore.dailyMinutes(ctx, 7) }
    val byKind = remember(entries) { JournalStore.kindMinutes(ctx, 7) }
    val maxMinutes = (week.maxOfOrNull { it.second } ?: 0).coerceAtLeast(1)
    val fmtDay = remember { SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()) }

    MoyunScaffold(
        title = "手记",
        subtitle = "工作 / 学习 / 生活投入与周复盘",
        onBack = onBack
    ) { padding ->
    LazyColumn(contentPadding = PaddingValues(16.dp, padding.calculateTopPadding(), 16.dp, padding.calculateBottomPadding() + 24.dp)) {
        item {
            MoyunCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("今日手记", style = MaterialTheme.typography.titleMedium, color = colors.labelPrimary)
                        Text(
                            "共 ${today.size} 条 · ${today.sumOf { it.minutes }} 分钟",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.labelSecondary
                        )
                    }
                    MoyunPillButton(text = "写一条", icon = Icons.Rounded.Add, onClick = { showAdd = true })
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    KINDS.forEach { k ->
                        Column(Modifier.weight(1f)) {
                            Text(k, style = MaterialTheme.typography.labelSmall, color = colors.labelSecondary)
                            Text(
                                "${byKind[k] ?: 0} 分钟",
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.labelPrimary
                            )
                        }
                    }
                }
            }
        }

        item {
            SectionHeader("近 7 天投入")
            MoyunCard {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    week.forEach { (day, minutes) ->
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                if (minutes > 0) "$minutes" else "",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.labelSecondary
                            )
                            Spacer(Modifier.height(4.dp))
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .height((6 + (48 * minutes / maxMinutes)).dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (minutes > 0) colors.accent else colors.container8)
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                day.substring(5),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.labelTertiary
                            )
                        }
                    }
                }
            }
        }

        item {
            SectionHeader("记录", subtitle = if (entries.isEmpty()) "还没有记录" else "共 ${entries.size} 条")
        }
        items(entries, key = { it.id }) { entry ->
            MoyunCard {
                Row(verticalAlignment = Alignment.Top) {
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.container8)
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(entry.kind, style = MaterialTheme.typography.labelSmall, color = colors.labelSecondary)
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(entry.title, style = MaterialTheme.typography.titleSmall, color = colors.labelPrimary)
                        if (entry.content.isNotBlank()) {
                            Text(
                                entry.content,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.labelSecondary,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            fmtDay.format(Date(entry.createdAt)) + " · ${entry.minutes} 分钟",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.labelTertiary
                        )
                    }
                    Icon(
                        Icons.Rounded.DeleteOutline,
                        contentDescription = "删除",
                        tint = colors.labelTertiary,
                        modifier = Modifier
                            .clickable { pendingDelete = entry }
                            .padding(4.dp)
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }

    }

    if (showAdd) {
        AlertDialog(
            onDismissRequest = { showAdd = false },
            containerColor = colors.surface,
            shape = RoundedCornerShape(24.dp),
            title = { Text("写一条手记") },
            text = {
                Column {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        KINDS.forEach { k ->
                            Box(
                                Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(if (kind == k) colors.accent else colors.container8)
                                    .clickable { kind = k }
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    k,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (kind == k) colors.onAccent else colors.labelSecondary
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("标题（例如：复习高数第三章）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = content,
                        onValueChange = { content = it },
                        label = { Text("记录内容（可选）") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = minutesText,
                        onValueChange = { minutesText = it.filter(Char::isDigit).take(4) },
                        label = { Text("投入分钟数") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val minutes = minutesText.toIntOrNull() ?: 0
                    if (title.isBlank() && content.isBlank()) return@TextButton
                    JournalStore.add(ctx, kind, title, content, minutes)
                    entries = JournalStore.all(ctx)
                    title = ""
                    content = ""
                    minutesText = "30"
                    showAdd = false
                }) { Text("保存", color = colors.accent) }
            },
            dismissButton = {
                TextButton(onClick = { showAdd = false }) { Text("取消", color = colors.labelSecondary) }
            }
        )
    }

    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            containerColor = colors.surface,
            shape = RoundedCornerShape(24.dp),
            title = { Text("删除这条手记？") },
            text = { Text(target.title) },
            confirmButton = {
                TextButton(onClick = {
                    JournalStore.remove(ctx, target.id)
                    entries = JournalStore.all(ctx)
                    pendingDelete = null
                }) { Text("删除", color = colors.danger) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("取消", color = colors.labelSecondary) }
            }
        )
    }
}
