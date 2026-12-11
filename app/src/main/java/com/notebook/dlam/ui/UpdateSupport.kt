package com.notebook.dlam.ui

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.moyun.ui.core.MoyunFormat
import com.moyun.ui.core.MoyunUpdate
import com.moyun.ui.theme.MoyunTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 应用内更新状态机（本应用自更新用）。
 *
 * 关键约束：不跳浏览器。若云端给的是 Release 页面地址，先用
 * [MoyunUpdate.resolveDirectUrl] 解析出 apk 直链，再内置下载、拉起系统安装器。
 */
@Stable
class SelfUpdater(
    val appKey: String,
    val currentVersionCode: Int,
    val currentVersionName: String
) {
    var checking by mutableStateOf(false)
        private set

    var release by mutableStateOf<MoyunUpdate.Release?>(null)
        private set

    var upToDate by mutableStateOf(false)
        private set

    var error by mutableStateOf<String?>(null)
        private set

    var downloading by mutableStateOf(false)
        private set

    var progress by mutableFloatStateOf(0f)
        private set

    var status by mutableStateOf<String?>(null)
        private set

    val hasUpdate: Boolean get() = release != null

    fun check(scope: CoroutineScope) {
        if (checking) return
        checking = true
        error = null
        upToDate = false
        status = null
        scope.launch {
            when (val result = MoyunUpdate.check(appKey, currentVersionCode, currentVersionName)) {
                is MoyunUpdate.CheckResult.Available -> release = result.release
                is MoyunUpdate.CheckResult.UpToDate -> upToDate = true
                is MoyunUpdate.CheckResult.Failed -> error = result.message
            }
            checking = false
        }
    }

    fun dismiss() {
        release = null
        upToDate = false
        error = null
        status = null
        downloading = false
        progress = 0f
    }

    fun downloadAndInstall(context: Context, scope: CoroutineScope) {
        val target = release ?: return
        if (downloading) return
        downloading = true
        status = "正在解析下载直链…"
        progress = 0f
        scope.launch {
            val direct = withContext(Dispatchers.IO) {
                runCatching { MoyunUpdate.resolveDirectUrl(target.url) }.getOrDefault(target.url)
            }
            status = "正在下载安装包…"
            MoyunUpdate.download(context, target.copy(url = direct)) { read, total ->
                progress = if (total > 0) (read.toFloat() / total).coerceIn(0f, 1f) else 0f
            }.onSuccess { file ->
                downloading = false
                progress = 1f
                status = "已下载 ${MoyunFormat.bytes(file.length())}，正在拉起系统安装器"
                MoyunUpdate.install(context, file)
            }.onFailure {
                downloading = false
                status = null
                error = "下载失败：${it.message}"
            }
        }
    }
}

/** 自更新弹窗：版本说明 + 下载进度 + 安装 */
@Composable
fun SelfUpdateDialog(updater: SelfUpdater, onDismiss: () -> Unit) {
    val c = MoyunTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val target = updater.release ?: return
    AlertDialog(
        onDismissRequest = { if (!updater.downloading) onDismiss() },
        containerColor = c.surface,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(
                "发现新版本 ${target.versionName}",
                style = MaterialTheme.typography.titleLarge,
                color = c.labelPrimary
            )
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    "当前版本 ${updater.currentVersionName} (${updater.currentVersionCode})" +
                        if (target.size > 0) " · 安装包 ${MoyunFormat.bytes(target.size)}" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.labelSecondary
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    target.notes.ifBlank { "本次更新包含体验与稳定性优化。" },
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.labelPrimary
                )
                if (updater.downloading || updater.progress > 0f) {
                    Spacer(Modifier.height(12.dp))
                    LinearProgressIndicator(
                        progress = { updater.progress },
                        modifier = Modifier.fillMaxWidth(),
                        color = c.accent,
                        trackColor = c.container8
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "正在下载 ${(updater.progress * 100).toInt()}%（应用内下载，不跳转浏览器）",
                        style = MaterialTheme.typography.labelSmall,
                        color = c.labelSecondary
                    )
                }
                updater.status?.let {
                    Spacer(Modifier.height(6.dp))
                    Text(it, style = MaterialTheme.typography.labelSmall, color = c.labelSecondary)
                }
                updater.error?.let {
                    Spacer(Modifier.height(6.dp))
                    Text(it, style = MaterialTheme.typography.labelSmall, color = c.danger)
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !updater.downloading,
                onClick = { updater.downloadAndInstall(context, scope) }
            ) {
                Text(if (updater.downloading) "下载中…" else "下载并安装", color = c.accent)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !updater.downloading) {
                Text("稍后", color = c.labelSecondary)
            }
        }
    )
}
