package com.notebook.dlam.literature.live

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.notebook.dlam.MainActivity
import com.notebook.dlam.XinLiuApp
import com.moyun.ui.core.log.MoyunLog
import com.spark.noticeflow.sdk.IslandSdk
import com.spark.noticeflow.sdk.SdkConstants
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * 文献检索/阅读状态的实况通知上报 + 本地常驻通知兜底（宿主统一单进程）。
 *
 * 接入方式遵循 noticeflow-spark `docs/SDK_GUIDE.md`：
 * - 通过极简门面 [IslandSdk] 上报「文献检索中 / 阅读中」；
 * - 宿主（实况通知 App：`com.spark.noticeflow`）未安装、未授权、总开关关闭或协议不匹配时
 *   **静默降级**：不抛异常、不影响业务，改用本应用内的常驻通知兜底（低优先级、不可清除），
 *   用户仍能在通知栏看到当前状态；
 * - 状态为进程内单例，切换 Tab/页面不会重复建会话。
 */
object LiveStatus {

    private const val TAG = "LiveStatus"
    private const val SESSION_ID = "literature:status"
    private const val CHANNEL_ID = "moyun_literature_live"
    private const val NOTIFICATION_ID = 0x4D59

    private enum class Mode { IDLE, SEARCHING, READING }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var mode = Mode.IDLE

    @Volatile
    private var hostAvailable: Boolean? = null

    private val context: Context get() = XinLiuApp.instance.applicationContext

    /** 应用启动时初始化：建本地兜底通知通道并尝试绑定宿主。 */
    fun init() {
        runCatching { ensureChannel() }
        scope.launch { runCatching { bindHost() } }
    }

    /** 正在检索文献 */
    fun searching(query: String) {
        mode = Mode.SEARCHING
        publish(
            title = "文献检索中",
            text = query.ifBlank { "正在并行检索多个学术数据源" },
            capsule = "检索"
        )
    }

    /** 检索完成（仅当仍处于检索态时更新，避免覆盖阅读状态） */
    fun searchDone(count: Int) {
        if (mode != Mode.SEARCHING) return
        publish(
            title = "检索完成",
            text = "共获得 $count 条去重结果",
            capsule = "完成"
        )
    }

    /** 正在阅读文献 */
    fun reading(title: String) {
        mode = Mode.READING
        publish(
            title = "阅读中",
            text = title.ifBlank { "墨韵文库阅读器" },
            capsule = "阅读"
        )
    }

    /** 回到空闲：撤岛并取消本地兜底通知 */
    fun idle() {
        mode = Mode.IDLE
        scope.launch {
            runCatching {
                val sdk = IslandSdk.with(context)
                sdk.hide()
            }.onFailure { MoyunLog.w(TAG, "撤岛失败（已忽略）：${it.message}") }
            cancelLocalNotification()
        }
    }

    // ------------------------------------------------------------ 内部实现

    private suspend fun bindHost() {
        val sdk = IslandSdk.with(context)
        val bound = runCatching { sdk.bind() }.getOrDefault(false)
        hostAvailable = bound
        MoyunLog.i(TAG, "实况通知宿主绑定：$bound")
    }

    private fun publish(title: String, text: String, capsule: String) {
        scope.launch {
            val ok = runCatching {
                // 首次失败（宿主缺失 / 未授权）后不再反复重试，直接走本地兜底，避免每次检索卡顿
                if (hostAvailable == false) return@runCatching false
                val sdk = IslandSdk.with(context)
                val result = sdk.show(
                    title = title,
                    text = text,
                    capsule = capsule,
                    timeoutSec = 0,
                    onClickActivity = MainActivity::class.java
                )
                if (result.code != SdkConstants.CODE_OK) {
                    MoyunLog.w(TAG, "上岛被拒绝 code=${result.code} ${result.message}")
                    hostAvailable = false
                    false
                } else {
                    hostAvailable = true
                    MoyunLog.i(TAG, "上岛成功：$title / $text")
                    true
                }
            }.getOrElse {
                // 宿主缺失、Binder 异常、协议不匹配等一律静默降级
                hostAvailable = false
                MoyunLog.w(TAG, "实况通知不可用，降级本地通知：${it.message}")
                false
            }
            if (!ok) showLocalNotification(title, text)
        }
    }

    // -------- 本地常驻通知兜底 --------

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "文献阅读状态",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "未安装实况通知宿主时，用常驻通知展示文献检索/阅读状态"
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    private fun showLocalNotification(title: String, text: String) {
        // 通知权限缺失（Android 13+ 用户拒绝）时静默失败，不打断业务
        runCatching {
            ensureChannel()
            val pending = PendingIntent.getActivity(
                context,
                0,
                Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_menu_search)
                .setContentTitle("心流手记 · 文献$title")
                .setContentText(text)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setSilent(true)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setContentIntent(pending)
                .build()
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            manager.notify(NOTIFICATION_ID, notification)
            MoyunLog.i(TAG, "本地兜底通知已展示：$title")
        }.onFailure { MoyunLog.w(TAG, "本地通知失败（已忽略）：${it.message}") }
    }

    private fun cancelLocalNotification() {
        runCatching {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            manager.cancel(NOTIFICATION_ID)
        }
    }
}
