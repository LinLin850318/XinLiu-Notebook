package com.notebook.dlam.literature.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.moyun.ui.theme.MoyunRadius
import com.moyun.ui.theme.MoyunTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 轻量 Toast */
fun Context.toast(message: String) {
    Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
}

/** 复制文本到剪贴板 */
fun Context.copyText(label: String, text: String) {
    val manager = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    manager.setPrimaryClip(ClipData.newPlainText(label, text))
    toast("已复制到剪贴板")
}

/** 浏览器打开链接 */
fun Context.openUrl(url: String) {
    if (url.isBlank()) {
        toast("链接为空")
        return
    }
    runCatching {
        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }.onFailure { toast("无法打开链接：${it.message}") }
}

/** 时间戳格式化 */
fun formatDate(millis: Long): String =
    if (millis <= 0) "--"
    else SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(millis))

/**
 * 墨韵风格搜索框：BasicTextField + 液态亚克力底面，避免依赖 Material3 TextField 版本差异。
 */
@Composable
fun MoyunSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "搜索标题、作者、DOI、关键词",
    onSearch: () -> Unit = {}
) {
    val c = MoyunTheme.colors
    val shape = RoundedCornerShape(MoyunRadius.pill)
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 46.dp)
            .background(c.container8, shape)
            .border(1.dp, c.divider, shape)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            Icons.Rounded.Search,
            contentDescription = "搜索",
            tint = c.labelSecondary,
            modifier = Modifier.width(20.dp)
        )
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) {
                Text(
                    placeholder,
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.labelTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = c.labelPrimary),
                cursorBrush = SolidColor(c.accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSearch() }),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

/** 横向滚动的分类胶囊行 */
@Composable
fun CategoryPills(
    labels: List<String>,
    selected: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val c = MoyunTheme.colors
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(labels) { label ->
            val active = label == selected
            Box(
                Modifier
                    .background(
                        if (active) c.accent else c.container8,
                        RoundedCornerShape(MoyunRadius.pill)
                    )
                    .clickable { if (!active) onSelect(label) }
                    .padding(horizontal = 14.dp, vertical = 7.dp)
            ) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (active) c.onAccent else c.labelSecondary,
                    maxLines = 1
                )
            }
        }
    }
}

/** 带标题的设置分组卡片 */
@Composable
fun SettingSection(
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Column(modifier.fillMaxWidth()) {
        Text(
            title,
            style = MaterialTheme.typography.labelLarge,
            color = MoyunTheme.colors.labelSecondary,
            modifier = Modifier.padding(start = 6.dp, top = 18.dp, bottom = 8.dp)
        )
        content()
    }
}

/** 三态外观选择行（跟随系统 / 浅色 / 深色） */
@Composable
fun ThemeModeRow(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    icon: @Composable () -> Unit
) {
    val c = MoyunTheme.colors
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        icon()
        Spacer(Modifier.width(12.dp))
        Text(
            title,
            style = MaterialTheme.typography.bodyLarge,
            color = c.labelPrimary,
            modifier = Modifier.weight(1f)
        )
        if (selected) {
            Box(
                Modifier
                    .width(14.dp)
                    .height(14.dp)
                    .background(c.accent, RoundedCornerShape(999.dp))
            )
        }
    }
}
