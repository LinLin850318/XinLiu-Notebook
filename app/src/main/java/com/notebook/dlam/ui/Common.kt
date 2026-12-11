package com.notebook.dlam.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.moyun.ui.core.MoyunFormat
import com.moyun.ui.theme.MoyunRadius
import com.moyun.ui.theme.MoyunTheme
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Date
import java.util.Locale

// ------------------------------------------------------------------ 通用工具

fun Context.findActivity(): Activity? {
    var context: Context? = this
    while (context is ContextWrapper) {
        if (context is Activity) return context
        context = context.baseContext
    }
    return null
}

/** 让状态栏 / 导航栏图标颜色跟随界面明暗主题。 */
@Composable
fun SystemBarsEffect(dark: Boolean) {
    val view = LocalView.current
    val activity = view.context.findActivity() ?: return
    DisposableEffect(dark, view) {
        val controller = WindowCompat.getInsetsController(activity.window, view)
        controller.isAppearanceLightStatusBars = !dark
        controller.isAppearanceLightNavigationBars = !dark
        onDispose { }
    }
}

/** ColorOS 风格胶囊筛选按钮 */
@Composable
fun PillChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color? = null
) {
    val c = MoyunTheme.colors
    val accent = tint ?: c.accent
    Box(
        modifier
            .clip(RoundedCornerShape(999.dp))
            .background(if (selected) accent else c.container8)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp)
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) c.onAccent else c.labelSecondary,
            maxLines = 1
        )
    }
}

@Composable
fun SearchField(
    value: String,
    onValueChange: (String) -> Unit,
    hint: String,
    modifier: Modifier = Modifier
) {
    val c = MoyunTheme.colors
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        placeholder = { Text(hint, style = MaterialTheme.typography.bodyMedium, color = c.labelTertiary) },
        leadingIcon = {
            Icon(Icons.Rounded.Search, null, tint = c.labelTertiary, modifier = Modifier.size(20.dp))
        },
        trailingIcon = {
            if (value.isNotEmpty()) {
                IconButton(onClick = { onValueChange("") }) {
                    Icon(Icons.Rounded.Close, null, tint = c.labelTertiary, modifier = Modifier.size(18.dp))
                }
            }
        },
        singleLine = true,
        shape = RoundedCornerShape(MoyunRadius.chip),
        textStyle = MaterialTheme.typography.bodyMedium
    )
}

// ------------------------------------------------------------------ 对话框

@Composable
fun ConfirmDialog(
    title: String,
    message: String,
    confirmText: String = "确定",
    danger: Boolean = false,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val c = MoyunTheme.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surface,
        shape = RoundedCornerShape(MoyunRadius.dialog),
        title = { Text(title, style = MaterialTheme.typography.titleLarge, color = c.labelPrimary) },
        text = {
            Text(
                message,
                style = MaterialTheme.typography.bodyMedium,
                color = c.labelSecondary
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(confirmText, color = if (danger) c.danger else c.accent, style = MaterialTheme.typography.labelLarge)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消", color = c.labelSecondary, style = MaterialTheme.typography.labelLarge)
            }
        }
    )
}

@Composable
fun TextInputDialog(
    title: String,
    initial: String = "",
    hint: String = "",
    confirmText: String = "确定",
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    val c = MoyunTheme.colors
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surface,
        shape = RoundedCornerShape(MoyunRadius.dialog),
        title = { Text(title, style = MaterialTheme.typography.titleLarge, color = c.labelPrimary) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                placeholder = { Text(hint, style = MaterialTheme.typography.bodyMedium, color = c.labelTertiary) },
                singleLine = true,
                shape = RoundedCornerShape(MoyunRadius.chip),
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(text); },
                enabled = text.isNotBlank()
            ) {
                Text(confirmText, color = if (text.isNotBlank()) c.accent else c.labelTertiary)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消", color = c.labelSecondary)
            }
        }
    )
}

// ------------------------------------------------------------------ 展示辅助

fun timeLabel(millis: Long): String {
    if (millis <= 0L) return "从未打开"
    val date = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate()
    val today = LocalDate.now()
    val clock = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(millis))
    return when (date) {
        today -> "今天 $clock"
        today.minusDays(1) -> "昨天 $clock"
        else -> MoyunFormat.dateTime(millis)
    }
}

fun dayLabel(dueDay: Long): String {
    if (dueDay <= 0L) return ""
    val date = LocalDate.ofEpochDay(dueDay)
    val today = LocalDate.now()
    return when (dueDay) {
        today.toEpochDay() -> "今天"
        today.minusDays(1).toEpochDay() -> "昨天"
        today.plusDays(1).toEpochDay() -> "明天"
        else -> "${date.monthValue}月${date.dayOfMonth}日"
    }
}

fun priorityLabel(priority: Int): String = when (priority) {
    2 -> "高"
    1 -> "中"
    else -> "低"
}

@Composable
fun priorityColor(priority: Int): Color {
    val c = MoyunTheme.colors
    return when (priority) {
        2 -> c.danger
        1 -> c.warning
        else -> c.labelSecondary
    }
}

/** 单行说明文字（列表卡片内的小字） */
@Composable
fun HintText(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MoyunTheme.colors.labelTertiary,
        modifier = modifier,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis
    )
}
