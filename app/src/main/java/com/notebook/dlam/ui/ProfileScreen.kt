package com.notebook.dlam.ui

import android.content.Intent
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.mutableStateOf
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Update
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.moyun.ui.component.AuroraCard
import com.moyun.ui.component.MoyunCard
import com.moyun.ui.component.MoyunDivider
import com.moyun.ui.component.MoyunListItem
import com.moyun.ui.component.MoyunValueRow
import com.moyun.ui.component.SectionHeader
import com.moyun.ui.core.MoyunFormat
import com.moyun.ui.core.log.MoyunLog
import com.moyun.ui.scaffold.MoyunScaffold
import com.moyun.ui.theme.MoyunTheme
import com.notebook.dlam.BuildConfig
import com.notebook.dlam.data.Store
import com.notebook.dlam.literature.util.AppLanguage

/**
 * 我的 Tab：外观 / 数据存储 / 检查更新 / 关于。
 * 「日志」入口已迁移到「关于」页二级入口。
 */
@Composable
fun ProfileScreen(
    selectedTab: Int,
    onTabSelected: (Int) -> Unit,
    darkMode: Int,
    onDarkModeChange: (Int) -> Unit,
    onOpenLogs: () -> Unit,
    onOpenAbout: () -> Unit,
    onOpenStorage: () -> Unit,
    onOpenJournal: () -> Unit = {},
    onOpenLiterature: () -> Unit = {},
    libraryLang: AppLanguage = AppLanguage.SIMPLIFIED,
    onLibraryLangChange: (AppLanguage) -> Unit = {}
) {
    val c = MoyunTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val documents by Store.documents.collectAsState()
    val notes by Store.notes.collectAsState()
    val todos by Store.todos.collectAsState()
    val sessions by Store.focusSessions.collectAsState()
    var showCloudSync by remember { mutableStateOf(false) }
    val updater = remember {
        SelfUpdater(
            appKey = SELF_UPDATE_APP_KEY,
            currentVersionCode = BuildConfig.VERSION_CODE,
            currentVersionName = BuildConfig.VERSION_NAME
        )
    }

    val updateStatus = when {
        updater.checking -> "正在检查更新…"
        updater.hasUpdate -> "发现新版本 ${updater.release?.versionName}，点此查看"
        updater.upToDate -> "已是最新版本 v${BuildConfig.VERSION_NAME}"
        updater.error != null -> "检查失败：${updater.error}"
        else -> "当前版本 v${BuildConfig.VERSION_NAME}（${BuildConfig.VERSION_CODE}）"
    }

    val storageUsed = remember { Store.storageUsedBytes() }

    MoyunScaffold(
        title = "我的",
        subtitle = "心流手记 · 本地优先",
        tabs = MainTabs,
        selectedTab = selectedTab,
        onTabSelected = onTabSelected
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = padding.calculateTopPadding() + 4.dp,
                bottom = padding.calculateBottomPadding() + 8.dp
            ),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            item(key = "hero") {
                AuroraCard(
                    title = "心流手记",
                    subtitle = "v${BuildConfig.VERSION_NAME} · 文档 / 笔记 / 待办 / 专注，全部留在本机"
                ) {
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                        HeroMetric(label = "文档", value = "${documents.size}")
                        HeroMetric(label = "笔记", value = "${notes.size}")
                        HeroMetric(label = "待办", value = "${todos.count { !it.done }}")
                        HeroMetric(
                            label = "今日专注",
                            value = "${
                                sessions.count {
                                    Store.dayOf(it.startedAt) == java.time.LocalDate.now().toEpochDay()
                                }
                            } 次"
                        )
                    }
                }
            }

            item(key = "appearance-header") { SectionHeader("外观") }
            item(key = "appearance") {
                MoyunCard(contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)) {
                    AppearanceRow("跟随系统", 0, darkMode, onDarkModeChange)
                    MoyunDivider(indent = 12)
                    AppearanceRow("浅色", 1, darkMode, onDarkModeChange)
                    MoyunDivider(indent = 12)
                    AppearanceRow("深色", 2, darkMode, onDarkModeChange)
                }
            }

            item(key = "sync-header") { SectionHeader("同步") }
            item(key = "sync") {
                MoyunCard(contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)) {
                    MoyunListItem(
                        title = "云同步 · 蓝奏云",
                        subtitle = "加密快照存到你的蓝奏云 MoYun-Apps 目录",
                        icon = Icons.Rounded.Cloud,
                        onClick = { showCloudSync = true }
                    )
                }
            }

            item(key = "journal-header") { SectionHeader("手记") }
            item(key = "journal") {
                MoyunCard(contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)) {
                    MoyunListItem(
                        title = "手记 · 工作/学习",
                        subtitle = "记录每天投入，按周复盘",
                        icon = Icons.Rounded.Edit,
                        onClick = onOpenJournal
                    )
                }
            }

            item(key = "reading-header") { SectionHeader("阅读") }
            item(key = "reading") {
                MoyunCard(contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)) {
                    MoyunListItem(
                        title = "墨韵文库",
                        subtitle = "文献检索、阅读与书架（已并入本应用）",
                        icon = Icons.Rounded.MenuBook,
                        onClick = onOpenLiterature,
                    )
                    MoyunDivider()
                    MoyunListItem(
                        title = "文献库语言",
                        subtitle = "当前 ${libraryLang.label} · 点击切换（与宿主同一设置）",
                        icon = Icons.Rounded.Translate,
                        onClick = {
                            val next = AppLanguage.entries[
                                (AppLanguage.entries.indexOf(libraryLang) + 1) % AppLanguage.entries.size
                            ]
                            onLibraryLangChange(next)
                        },
                    )
                }
            }

            item(key = "data-header") { SectionHeader("数据") }
            item(key = "data") {
                MoyunCard(contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)) {
                    MoyunListItem(
                        title = "数据存储位置",
                        subtitle = Store.storageRoot,
                        icon = Icons.Rounded.Storage,
                        onClick = onOpenStorage
                    )
                    MoyunDivider(indent = 52)
                    MoyunListItem(
                        title = "已用空间",
                        subtitle = MoyunFormat.bytes(storageUsed),
                        icon = Icons.Rounded.Folder,
                        onClick = onOpenStorage
                    )
                }
            }

            item(key = "update-header") { SectionHeader("更新") }
            item(key = "update") {
                MoyunCard(contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)) {
                    MoyunListItem(
                        title = "检查更新",
                        subtitle = updateStatus,
                        icon = Icons.Rounded.Update,
                        onClick = { updater.check(scope) },
                        trailing = {
                            if (updater.checking) {
                                Text(
                                    "…",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = c.labelSecondary
                                )
                            } else {
                                Icon(
                                    Icons.Rounded.Update,
                                    contentDescription = null,
                                    tint = c.labelTertiary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    )
                }
            }

            item(key = "other-header") { SectionHeader("其他") }
            item(key = "other") {
                MoyunCard(contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)) {
                    MoyunListItem(
                        title = "关于",
                        subtitle = "版本、构建信息、墨云生态与问题反馈",
                        icon = Icons.Rounded.Info,
                        onClick = onOpenAbout
                    )
                }
            }

            item(key = "footer") {
                Spacer(Modifier.height(20.dp))
                Text(
                    "墨云团队 · DLAM",
                    style = MaterialTheme.typography.labelSmall,
                    color = c.labelTertiary,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }

    if (updater.hasUpdate) {
        SelfUpdateDialog(updater = updater, onDismiss = { updater.dismiss() })
    }

    if (showCloudSync) {
        CloudSyncDialog(onDismiss = { showCloudSync = false })
    }
}

@Composable
private fun HeroMetric(label: String, value: String) {
    Column {
        Text(
            value,
            style = MaterialTheme.typography.titleLarge,
            color = androidx.compose.ui.graphics.Color.White
        )
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.75f)
        )
    }
}

@Composable
private fun AppearanceRow(
    label: String,
    mode: Int,
    current: Int,
    onChange: (Int) -> Unit
) {
    val c = MoyunTheme.colors
    val selected = current == mode
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onChange(mode) }
            .padding(horizontal = 12.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodyLarge,
            color = c.labelPrimary,
            modifier = Modifier.weight(1f)
        )
        if (selected) {
            Icon(Icons.Rounded.Check, contentDescription = "已选择", tint = c.accent)
        }
    }
}

/** 数据存储位置与说明 */
@Composable
fun StorageScreen(onBack: () -> Unit) {
    val c = MoyunTheme.colors
    val docs = Store.documents.collectAsState().value
    val notes = Store.notes.collectAsState().value
    val todos = Store.todos.collectAsState().value
    val sessions = Store.focusSessions.collectAsState().value

    MoyunScaffold(title = "数据存储", subtitle = "全部保存在本机", onBack = onBack) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = padding.calculateTopPadding() + 8.dp,
                bottom = padding.calculateBottomPadding() + 8.dp
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item(key = "path") {
                MoyunCard {
                    Text("存储根目录", style = MaterialTheme.typography.titleSmall, color = c.labelPrimary)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        Store.storageRoot,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = c.labelSecondary
                    )
                    Spacer(Modifier.height(10.dp))
                    MoyunDivider()
                    Spacer(Modifier.height(8.dp))
                    MoyunValueRow("文档", "${docs.size} 个 · ${MoyunFormat.bytes(docs.sumOf { it.size })}")
                    MoyunValueRow("笔记", "${notes.size} 条")
                    MoyunValueRow("待办", "${todos.size} 项")
                    MoyunValueRow("专注记录", "${sessions.size} 条")
                    MoyunValueRow("总占用", MoyunFormat.bytes(Store.storageUsedBytes()))
                }
            }
            item(key = "explain") {
                MoyunCard {
                    Text("存储说明", style = MaterialTheme.typography.titleSmall, color = c.labelPrimary)
                    Spacer(Modifier.height(8.dp))
                    val lines = listOf(
                        "1. 所有数据都保存在应用私有目录（filesDir/xinliu），不申请任何存储权限。",
                        "2. 导入的 txt / md / pdf / 图片会复制一份到 documents 子目录，原文件不会被修改。",
                        "3. 扫描生成的 PNG 单页、多页合成 PDF 与 OCR 文本同样保存在 documents 子目录。",
                        "4. 文档索引、笔记、待办、专注记录分别保存为 documents.json / notes.json / todos.json / focus.json。",
                        "5. 卸载应用会连同数据一起删除，升级安装（覆盖安装）不会丢失。",
                        "6. 除「检查更新 / 墨云生态版本查询」外全程离线，不上传任何内容。"
                    )
                    lines.forEach { line ->
                        Text(
                            line,
                            style = MaterialTheme.typography.bodyMedium,
                            color = c.labelSecondary,
                            modifier = Modifier.padding(vertical = 3.dp)
                        )
                    }
                }
            }
            item(key = "logs") {
                MoyunCard {
                    Text("日志目录", style = MaterialTheme.typography.titleSmall, color = c.labelPrimary)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "${Store.storageRoot.substringBeforeLast('/')}/logs",
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = c.labelSecondary
                    )
                }
            }
        }
    }
}

/** 运行日志 */
@Composable
fun LogScreen(onBack: () -> Unit) {
    val c = MoyunTheme.colors
    val context = LocalContext.current
    val entriesFlow = MoyunLog.entries.collectAsState()
    val entries = entriesFlow.value
    val reversed = remember(entries) { entries.asReversed() }

    MoyunScaffold(
        title = "日志",
        subtitle = "${entries.size} 条 · 保留 7 天",
        onBack = onBack,
        topBarActions = {
            IconButton(
                onClick = {
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, MoyunLog.export())
                    }
                    context.startActivity(Intent.createChooser(intent, "分享日志"))
                }
            ) {
                Icon(Icons.Rounded.Share, contentDescription = "分享日志", tint = c.labelSecondary)
            }
            IconButton(
                onClick = { MoyunLog.clear() }
            ) {
                Icon(Icons.Rounded.Delete, contentDescription = "清空日志", tint = c.labelSecondary)
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 12.dp,
                end = 12.dp,
                top = padding.calculateTopPadding() + 6.dp,
                bottom = padding.calculateBottomPadding() + 8.dp
            ),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            if (reversed.isEmpty()) {
                item(key = "empty") {
                    Text(
                        "暂无日志",
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.labelTertiary,
                        modifier = Modifier.padding(24.dp)
                    )
                }
            } else {
                items(reversed, key = { "${it.time}-${it.hashCode()}" }) { entry ->
                    val levelColor = when (entry.level) {
                        MoyunLog.Level.DEBUG -> c.labelTertiary
                        MoyunLog.Level.INFO -> c.info
                        MoyunLog.Level.WARN -> c.warning
                        MoyunLog.Level.ERROR, MoyunLog.Level.CRASH -> c.danger
                    }
                    Column(Modifier.padding(vertical = 3.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                entry.level.name.take(1),
                                style = MaterialTheme.typography.labelSmall,
                                color = levelColor
                            )
                            Spacer(Modifier.size(6.dp))
                            Text(
                                timeLabel(entry.time),
                                style = MaterialTheme.typography.labelSmall,
                                color = c.labelTertiary
                            )
                            Spacer(Modifier.size(6.dp))
                            Text(
                                entry.tag,
                                style = MaterialTheme.typography.labelSmall,
                                color = c.labelSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            entry.message,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp
                            ),
                            color = c.labelSecondary
                        )
                    }
                }
            }
        }
    }
}

