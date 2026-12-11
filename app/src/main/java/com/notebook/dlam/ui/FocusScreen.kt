package com.notebook.dlam.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.moyun.ui.component.MoyunCard
import com.moyun.ui.component.MoyunPillButton
import com.moyun.ui.component.SectionHeader
import com.moyun.ui.component.StatTile
import com.moyun.ui.core.MoyunFormat
import com.moyun.ui.scaffold.MoyunScaffold
import com.moyun.ui.theme.MoyunTheme
import com.notebook.dlam.data.FocusController
import com.notebook.dlam.data.Store
import java.time.LocalDate

/**
 * 专注 Tab：番茄钟（15/25/45 分钟 + 5 分钟休息），记录今日专注次数与时长。
 */
@Composable
fun FocusScreen(selectedTab: Int, onTabSelected: (Int) -> Unit) {
    val c = MoyunTheme.colors
    val focus = FocusController
    val sessionsFlow = Store.focusSessions.collectAsState()
    val sessions = sessionsFlow.value

    var showDoneDialog by remember { mutableStateOf(false) }

    val todayCount = remember(sessions) { Store.todayFocusCount() }
    val todayMinutes = remember(sessions) { Store.todayFocusMinutes() }
    val week = remember(sessions) { Store.recentFocusMinutes(7) }
    val weekTotal = remember(week) { week.sumOf { it.second } }

    LaunchedEffect(focus.finished) {
        if (focus.finished) showDoneDialog = true
    }

    MoyunScaffold(
        title = "专注",
        subtitle = "今日 $todayCount 次 · $todayMinutes 分钟",
        tabs = MainTabs,
        selectedTab = selectedTab,
        onTabSelected = onTabSelected
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(12.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                focus.presets.forEach { minutes ->
                    PillChip(
                        text = "$minutes 分钟",
                        selected = !focus.isBreak && focus.workMinutes == minutes,
                        onClick = { focus.selectWorkMinutes(minutes) }
                    )
                }
            }

            Spacer(Modifier.height(26.dp))

            Box(Modifier.size(240.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    val strokeWidth = 14.dp.toPx()
                    drawCircle(
                        color = c.container8,
                        style = Stroke(width = strokeWidth)
                    )
                    drawArc(
                        color = if (focus.isBreak) c.success else c.accent,
                        startAngle = -90f,
                        sweepAngle = 360f * focus.progress,
                        useCenter = false,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                    )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        if (focus.isBreak) "休息中" else "专注",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (focus.isBreak) c.success else c.accent
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        MoyunFormat.duration(focus.remainingMillis),
                        style = MaterialTheme.typography.displaySmall.copy(fontSize = 44.sp),
                        color = c.labelPrimary
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        if (focus.running) "计时中…" else if (focus.remainingMillis == focus.totalMillis) "准备开始" else "已暂停",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.labelSecondary
                    )
                }
            }

            Spacer(Modifier.height(24.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                MoyunPillButton(
                    text = if (focus.running) "暂停" else "开始专注",
                    onClick = { focus.toggle() },
                    icon = if (focus.running) Icons.Rounded.Pause else Icons.Rounded.PlayArrow
                )
                MoyunPillButton(
                    text = "重置",
                    onClick = { focus.reset() },
                    filled = false
                )
            }

            Spacer(Modifier.height(26.dp))
            SectionHeader(title = "今日专注", subtitle = "完成 $todayCount 轮 · 累计 $todayMinutes 分钟")
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                StatTile(
                    label = "专注次数",
                    value = "$todayCount",
                    unit = "次",
                    icon = Icons.Rounded.CheckCircle,
                    modifier = Modifier.weight(1f)
                )
                StatTile(
                    label = "专注时长",
                    value = "$todayMinutes",
                    unit = "分钟",
                    icon = Icons.Rounded.Timer,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(Modifier.height(20.dp))
            SectionHeader(title = "最近 7 天", subtitle = "共 $weekTotal 分钟")
            MoyunCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    val maxMinutes = (week.maxOfOrNull { it.second } ?: 0).coerceAtLeast(1)
                    week.forEach { (date, minutes) ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                if (minutes > 0) "$minutes" else "·",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (minutes > 0) c.accent else c.labelTertiary,
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(4.dp))
                            Box(
                                Modifier
                                    .width(22.dp)
                                    .height((6 + 54 * minutes / maxMinutes).dp)
                                    .background(
                                        color = if (minutes > 0) c.accent.copy(alpha = 0.85f) else c.container8,
                                        shape = androidx.compose.foundation.shape.RoundedCornerShape(6.dp)
                                    )
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "${date.monthValue}/${date.dayOfMonth}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (date == LocalDate.now()) c.accent else c.labelTertiary
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(28.dp))
        }
    }

    if (showDoneDialog) {
        val wasBreak = focus.lastCompletedWasBreak
        AlertDialog(
            onDismissRequest = {
                showDoneDialog = false
                focus.consumeFinished()
            },
            containerColor = c.surface,
            shape = androidx.compose.foundation.shape.RoundedCornerShape(24.dp),
            title = {
                Text(
                    if (wasBreak) "休息结束" else "专注完成",
                    style = MaterialTheme.typography.titleLarge,
                    color = c.labelPrimary
                )
            },
            text = {
                Text(
                    if (wasBreak) {
                        "休息结束，准备好开始下一轮专注了吗？"
                    } else {
                        "已记录 ${focus.lastCompletedMinutes} 分钟专注。起来活动一下，喝口水吧。"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.labelSecondary
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDoneDialog = false
                        focus.consumeFinished()
                        if (!wasBreak) focus.startBreak()
                    }
                ) {
                    Text(if (wasBreak) "好的" else "休息 5 分钟", color = c.accent)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showDoneDialog = false
                        focus.consumeFinished()
                    }
                ) {
                    Text("稍后", color = c.labelSecondary)
                }
            }
        )
    }
}
