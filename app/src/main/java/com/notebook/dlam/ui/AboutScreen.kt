package com.notebook.dlam.ui

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Article
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.moyun.ui.component.MoyunBadge
import com.moyun.ui.component.MoyunCard
import com.moyun.ui.component.MoyunDivider
import com.moyun.ui.component.MoyunListItem
import com.moyun.ui.component.MoyunValueRow
import com.moyun.ui.component.SectionHeader
import com.moyun.ui.core.MoyunFormat
import com.moyun.ui.core.MoyunUpdate
import com.moyun.ui.scaffold.MoyunScaffold
import com.moyun.ui.theme.MoyunTheme
import com.notebook.dlam.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 「关于」页（本轮重做）：
 * - 本应用信息（版本 / 构建 / 包名 / 签名 / 技术栈）
 * - 「墨云生态」其它 App 卡片：安装状态 + 当前版本 + 云端最新版本 + 更新日志 + 内置下载安装
 * - 应用日志改为关于页内二级入口（原「我的」列表入口移除）
 * - 问题反馈改为打开墨云 QQ 群；无「开源仓库」入口
 * - 检查更新：应用内直链解析 + 内置下载 + 拉起系统安装器，不跳浏览器
 */
@Composable
fun AboutScreen(onBack: () -> Unit, onOpenLogs: () -> Unit) {
    val c = MoyunTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val updater = remember {
        SelfUpdater(SELF_UPDATE_APP_KEY, BuildConfig.VERSION_CODE, BuildConfig.VERSION_NAME)
    }
    var detailApp by remember { mutableStateOf<EcoApp?>(null) }

    val openUrl: (String) -> Unit = { url ->
        runCatching {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }.onFailure {
            Toast.makeText(context, "无法打开链接，请确认已安装 QQ", Toast.LENGTH_SHORT).show()
        }
    }

    val updateSubtitle = when {
        updater.checking -> "正在检查更新…"
        updater.hasUpdate -> "发现新版本 ${updater.release?.versionName}，点此查看"
        updater.upToDate -> "已是最新版本 v${BuildConfig.VERSION_NAME}"
        updater.error != null -> "检查失败：${updater.error}"
        else -> "当前版本 v${BuildConfig.VERSION_NAME}（${BuildConfig.VERSION_CODE}）"
    }

    MoyunScaffold(title = "关于", subtitle = "心流手记 · 墨云生态", onBack = onBack) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = padding.calculateTopPadding() + 8.dp,
                bottom = padding.calculateBottomPadding() + 16.dp
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // ---------------- 本应用 ----------------
            item(key = "app") {
                MoyunCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AppGlyph(text = "心", color = c.accent, size = 56)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                "心流手记",
                                style = MaterialTheme.typography.headlineSmall,
                                color = c.labelPrimary
                            )
                            Text(
                                "v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                                style = MaterialTheme.typography.bodySmall,
                                color = c.labelSecondary
                            )
                            Text(
                                BuildConfig.APPLICATION_ID,
                                style = MaterialTheme.typography.labelSmall,
                                color = c.labelTertiary
                            )
                        }
                        MoyunBadge("MOYUN 签名", color = c.success)
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MoyunBadge("Android ${android.os.Build.VERSION.RELEASE}")
                        MoyunBadge("V1+V2+V3")
                        MoyunBadge("本地优先")
                    }
                }
            }

            item(key = "version") {
                MoyunCard {
                    Text("版本信息", style = MaterialTheme.typography.titleSmall, color = c.labelPrimary)
                    Spacer(Modifier.height(6.dp))
                    MoyunValueRow("版本名称", BuildConfig.VERSION_NAME)
                    MoyunValueRow("版本号", "${BuildConfig.VERSION_CODE}")
                    MoyunValueRow("构建时间", BuildConfig.BUILD_TIME)
                    MoyunValueRow("更新通道", SELF_UPDATE_APP_KEY)
                    MoyunValueRow("开发者", "墨云团队 DLAM")
                }
            }

            item(key = "tech") {
                MoyunCard {
                    Text("技术信息", style = MaterialTheme.typography.titleSmall, color = c.labelPrimary)
                    Spacer(Modifier.height(6.dp))
                    MoyunValueRow("UI 框架", "Jetpack Compose + Material 3")
                    MoyunValueRow("设计系统", "墨云 ColorOS 液态玻璃（com.moyun.ui）")
                    MoyunValueRow("存储方式", "应用私有目录 JSON + 原始文件")
                    MoyunValueRow("文档扫描", "CameraX + Otsu 二值化 + PdfDocument")
                    MoyunValueRow("OCR", "ML Kit 中文文字识别（bundled）")
                    MoyunValueRow("实况通知", "NoticeFlow IslandSDK（未安装则本地通知兜底）")
                    MoyunValueRow("代码签名", "V1 + V2 + V3（墨云正式证书）")
                }
            }

            // ---------------- 墨云生态 ----------------
            item(key = "eco-header") {
                SectionHeader("墨云生态", subtitle = "点击查看安装状态、云端版本与更新日志")
            }
            items(ECOSYSTEM, key = { it.key }) { app ->
                EcoAppCard(app = app, onClick = { detailApp = app })
            }

            // ---------------- 关于与支持 ----------------
            item(key = "support-header") { SectionHeader("关于与支持") }
            item(key = "support") {
                MoyunCard(contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)) {
                    MoyunListItem(
                        title = "应用日志",
                        subtitle = "查看本应用运行 / 崩溃日志（二级页面）",
                        icon = Icons.Rounded.Article,
                        onClick = onOpenLogs
                    )
                    MoyunDivider(indent = 52)
                    MoyunListItem(
                        title = "问题反馈",
                        subtitle = "加入墨云 QQ 交流群（点击直接打开）",
                        icon = Icons.Rounded.VerifiedUser,
                        onClick = { openUrl(MOYUN_QQ_GROUP_URL) }
                    )
                    MoyunDivider(indent = 52)
                    MoyunListItem(
                        title = "检查更新",
                        subtitle = updateSubtitle,
                        icon = Icons.Rounded.SystemUpdate,
                        onClick = { updater.check(scope) }
                    )
                    MoyunDivider(indent = 52)
                    MoyunListItem(
                        title = "更新渠道",
                        subtitle = "应用内直链下载并调用系统安装器，不跳转浏览器",
                        icon = Icons.Rounded.Info
                    )
                }
            }

            item(key = "privacy") {
                MoyunCard {
                    Text("隐私说明", style = MaterialTheme.typography.titleSmall, color = c.labelPrimary)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "本应用不收集、不上传任何个人数据。文档、笔记、待办与专注记录全部保存在本机应用私有目录；" +
                            "仅在你主动点击「检查更新」或查看生态版本时访问墨云更新服务，用于获取版本信息与安装包。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.labelSecondary
                    )
                }
            }

            item(key = "footer") {
                Text(
                    "感谢使用心流手记 ❤ · 墨云团队 DLAM",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.labelTertiary,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            }
        }
    }

    if (updater.hasUpdate) {
        SelfUpdateDialog(updater = updater, onDismiss = { updater.dismiss() })
    }

    detailApp?.let { app ->
        EcoAppDialog(app = app, onDismiss = { detailApp = null })
    }
}

/** 生态卡片：渐变图标 + 名称 + 简介 + 安装状态 */
@Composable
private fun EcoAppCard(app: EcoApp, onClick: () -> Unit) {
    val c = MoyunTheme.colors
    val context = LocalContext.current
    val installedVersion = remember(app.packageName) { installedVersionOf(context, app.packageName) }

    MoyunCard(onClick = onClick, contentPadding = PaddingValues(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AppGlyph(text = app.glyph, color = app.color, size = 46)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(app.name, style = MaterialTheme.typography.titleMedium, color = c.labelPrimary)
                Text(app.desc, style = MaterialTheme.typography.bodySmall, color = c.labelSecondary)
                Spacer(Modifier.height(3.dp))
                Text(
                    if (installedVersion != null) "已安装 v$installedVersion" else "未安装",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (installedVersion != null) c.success else c.labelTertiary
                )
            }
            Icon(app.icon, contentDescription = null, tint = app.color, modifier = Modifier.size(22.dp))
        }
    }
}

/** 生态应用详情弹窗：安装状态 / 当前版本 / 云端最新版本 / 更新日志 / 内置下载安装 */
@Composable
private fun EcoAppDialog(app: EcoApp, onDismiss: () -> Unit) {
    val c = MoyunTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val installedVersion = remember(app.packageName) { installedVersionOf(context, app.packageName) }
    var loading by remember { mutableStateOf(true) }
    var latest by remember { mutableStateOf<MoyunUpdate.Release?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var downloading by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(0f) }
    var status by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(app.key) {
        loading = true
        MoyunUpdate.fetchLatest(app.key)
            .onSuccess {
                latest = it
                error = null
            }
            .onFailure { error = it.message ?: "无法获取云端版本" }
        loading = false
    }

    AlertDialog(
        onDismissRequest = { if (!downloading) onDismiss() },
        containerColor = c.surface,
        shape = RoundedCornerShape(24.dp),
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppGlyph(text = app.glyph, color = app.color, size = 36)
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(app.name, style = MaterialTheme.typography.titleLarge, color = c.labelPrimary)
                    Text(
                        "包名 ${app.packageName}",
                        style = MaterialTheme.typography.labelSmall,
                        color = c.labelTertiary
                    )
                }
            }
        },
        text = {
            Column {
                if (loading) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = c.accent
                        )
                        Spacer(Modifier.width(10.dp))
                        Text("正在获取云端版本…", style = MaterialTheme.typography.bodySmall, color = c.labelSecondary)
                    }
                } else {
                    InfoRow("安装状态", if (installedVersion != null) "已安装" else "未安装")
                    InfoRow("当前安装版本", installedVersion?.let { "v$it" } ?: "—")
                    InfoRow(
                        "云端最新版本",
                        latest?.let { "v${it.versionName} (${it.versionCode})" } ?: "未知"
                    )
                    latest?.let { release ->
                        if (release.size > 0) InfoRow("安装包大小", MoyunFormat.bytes(release.size))
                        InfoRow("更新来源", release.source.ifBlank { "墨云更新服务" })
                    }
                    error?.let {
                        Spacer(Modifier.height(6.dp))
                        Text(it, style = MaterialTheme.typography.bodySmall, color = c.danger)
                    }
                    Spacer(Modifier.height(10.dp))
                    Text("更新日志", style = MaterialTheme.typography.labelLarge, color = c.labelSecondary)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        latest?.notes?.ifBlank { "暂无更新说明" } ?: "暂无更新说明",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.labelPrimary,
                        maxLines = 8,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (downloading) {
                    Spacer(Modifier.height(10.dp))
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth(),
                        color = c.accent,
                        trackColor = c.container8
                    )
                }
                status?.let {
                    Spacer(Modifier.height(6.dp))
                    Text(it, style = MaterialTheme.typography.labelSmall, color = c.labelSecondary)
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = latest != null && !downloading,
                onClick = {
                    val release = latest ?: return@TextButton
                    downloading = true
                    status = "正在解析下载直链…"
                    progress = 0f
                    scope.launch {
                        val direct = withContext(Dispatchers.IO) {
                            runCatching { MoyunUpdate.resolveDirectUrl(release.url) }.getOrDefault(release.url)
                        }
                        status = "正在下载安装包…"
                        MoyunUpdate.download(context, release.copy(url = direct)) { read, total ->
                            progress = if (total > 0) (read.toFloat() / total).coerceIn(0f, 1f) else 0f
                        }.onSuccess { file ->
                            downloading = false
                            progress = 1f
                            status = "已下载 ${MoyunFormat.bytes(file.length())}，正在拉起安装器"
                            MoyunUpdate.install(context, file)
                            Toast.makeText(context, "已下载完成，请按系统提示安装", Toast.LENGTH_SHORT).show()
                        }.onFailure {
                            downloading = false
                            status = "下载失败：${it.message}"
                        }
                    }
                }
            ) {
                Text(
                    when {
                        downloading -> "下载中…"
                        latest == null -> "暂不可下载"
                        installedVersion == null -> "下载 / 安装"
                        else -> "下载 / 更新"
                    },
                    color = if (latest != null) c.accent else c.labelTertiary
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !downloading) {
                Text("关闭", color = c.labelSecondary)
            }
        }
    )
}

@Composable
private fun InfoRow(label: String, value: String) {
    val c = MoyunTheme.colors
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = c.labelSecondary)
        Text(value, style = MaterialTheme.typography.bodySmall, color = c.labelPrimary)
    }
}

@Composable
private fun AppGlyph(text: String, color: Color, size: Int) {
    Box(
        Modifier
            .size(size.dp)
            .clip(RoundedCornerShape((size * 0.3f).dp))
            .background(Brush.linearGradient(listOf(color, color.copy(alpha = 0.65f)))),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text,
            style = MaterialTheme.typography.titleLarge,
            color = Color.White
        )
    }
}

private fun installedVersionOf(context: android.content.Context, pkg: String): String? = runCatching {
    @Suppress("DEPRECATION")
    context.packageManager.getPackageInfo(pkg, 0)?.versionName
}.getOrNull()
