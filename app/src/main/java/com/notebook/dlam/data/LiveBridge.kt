package com.notebook.dlam.data

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.moyun.ui.core.log.MoyunLog
import com.notebook.dlam.MainActivity
import com.notebook.dlam.R
import com.spark.noticeflow.sdk.NoticeFlowClient
import com.spark.noticeflow.sdk.SdkPostRequest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import android.os.Handler
import android.os.Looper

/**
 * 实况通知（NoticeFlow / 超级岛）上岛桥接。
 *
 * - 依赖宿主 App「实况通知」(com.spark.noticeflow) 已安装，并在宿主「IslandSDK 接入」中放行本包名；
 * - 宿主未安装 / 未授权 / 总开关关闭时静默降级（只写日志，不崩溃、不阻塞业务）；
 * - 上报两类会话：笔记编辑（note edit）、专注计时（focus）。
 *
 * 另外提供 [LocalNotify] 本地常驻通知兜底：即使没有宿主，计时与编辑状态也能在通知栏看到。
 */
object LiveIsland {

    private const val TAG = "LiveIsland"
    private const val SESSION_NOTE = "xinliu-note-edit"
    private const val SESSION_FOCUS = "xinliu-focus"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val active = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    @Volatile
    private var appContext: Context? = null

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    /** 供本地通知兜底复用应用上下文。 */
    internal fun currentContext(): Context? = appContext

    // ------------------------------------------------------------ 对外入口

    /** 笔记 / 文档编辑状态上报。 */
    fun noteEditing(title: String, chars: Int) {
        push(
            sessionId = SESSION_NOTE,
            title = "笔记编辑中",
            text = "${title.take(24).ifBlank { "无标题笔记" }} · $chars 字",
            capsule = "编辑中",
            timeoutSec = 0
        )
    }

    /** 结束编辑，撤岛。 */
    fun noteEditingEnd() {
        dismiss(SESSION_NOTE)
        active.remove(SESSION_NOTE)
    }

    /** 专注计时开始 / 继续。 */
    fun focusRunning(totalMinutes: Int, remainingSec: Long, isBreak: Boolean) {
        val phase = if (isBreak) "休息" else "专注"
        val elapsed = (totalMinutes * 60L - remainingSec).coerceAtLeast(0L)
        val progress = if (totalMinutes > 0) {
            (elapsed * 100 / (totalMinutes * 60L)).toInt().coerceIn(0, 100)
        } else 0
        push(
            sessionId = SESSION_FOCUS,
            title = "心流手记 · ${phase}中",
            text = "剩余 ${formatClock(remainingSec)}",
            capsule = phase,
            progress = progress,
            progressMax = 100,
            timeoutSec = 0
        )
    }

    /** 专注暂停。 */
    fun focusPaused(totalMinutes: Int, remainingSec: Long, isBreak: Boolean) {
        val phase = if (isBreak) "休息" else "专注"
        val elapsed = (totalMinutes * 60L - remainingSec).coerceAtLeast(0L)
        val progress = if (totalMinutes > 0) {
            (elapsed * 100 / (totalMinutes * 60L)).toInt().coerceIn(0, 100)
        } else 0
        push(
            sessionId = SESSION_FOCUS,
            title = "心流手记 · ${phase}已暂停",
            text = "剩余 ${formatClock(remainingSec)}",
            capsule = "已暂停",
            progress = progress,
            progressMax = 100,
            timeoutSec = 0
        )
    }

    /** 专注结束 / 重置，撤岛。 */
    fun focusEnd() {
        dismiss(SESSION_FOCUS)
        active.remove(SESSION_FOCUS)
    }

    // ------------------------------------------------------------ 内部实现

    private fun push(
        sessionId: String,
        title: String,
        text: String,
        capsule: String? = null,
        progress: Int? = null,
        progressMax: Int? = null,
        timeoutSec: Int = 0
    ) {
        val app = appContext ?: return
        scope.launch {
            runCatching {
                val client = NoticeFlowClient.get(app)
                val request = SdkPostRequest(
                    sessionId = sessionId,
                    title = title,
                    text = text,
                    capsule = capsule,
                    progress = progress,
                    progressMax = progressMax,
                    timeoutSec = timeoutSec
                )
                if (active.add(sessionId)) {
                    client.postCustom(request)
                } else {
                    val result = client.update(request)
                    // 会话已被撤下（用户关闭 / 超时）时重新上岛
                    if (result.code != 0) {
                        active.remove(sessionId)
                        if (active.add(sessionId)) client.postCustom(request)
                    }
                }
            }.onFailure {
                active.remove(sessionId)
                MoyunLog.w(TAG, "上岛失败（宿主未安装或未授权，已静默降级）：${it.message}")
            }
        }
    }

    private fun dismiss(sessionId: String) {
        val app = appContext ?: return
        scope.launch {
            runCatching { NoticeFlowClient.get(app).dismiss(sessionId) }
                .onFailure { MoyunLog.w(TAG, "撤岛失败（忽略）：${it.message}") }
        }
    }

    fun formatClock(remainingSec: Long): String {
        val total = remainingSec.coerceAtLeast(0L)
        return "%02d:%02d".format(total / 60, total % 60)
    }
}

/**
 * 本地通知兜底（NotificationCompat 常驻通知）。
 *
 * 没有实况通知宿主时，专注计时 / 笔记编辑状态仍可在通知栏看到。
 * Android 13+ 需要 POST_NOTIFICATIONS 权限；未授权时静默跳过。
 */
object LocalNotify {

    private const val TAG = "LocalNotify"
    private const val CHANNEL_ID = "xinliu_ongoing"
    private const val NOTIFY_ID_FOCUS = 0x584C01

    private fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "心流手记 · 进行中",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "专注计时与笔记编辑状态的常驻通知"
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    private fun builder(context: Context, title: String, text: String, ongoing: Boolean): NotificationCompat.Builder {
        ensureChannel(context)
        val contentIntent = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notify)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(contentIntent)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setOngoing(ongoing)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
    }

    /** 专注计时常驻通知（运行 / 暂停 / 结束）。 */
    fun focus(context: Context?, minutes: Int, remainingSec: Long, running: Boolean, isBreak: Boolean) {
        val ctx = context ?: return
        if (minutes <= 0) return
        runCatching {
            val phase = if (isBreak) "休息" else "专注"
            val title = if (running) "心流手记 · ${phase}中" else "心流手记 · ${phase}已暂停"
            val elapsed = (minutes * 60L - remainingSec).coerceIn(0L, minutes * 60L)
            val progress = (elapsed * 100 / (minutes * 60L)).toInt().coerceIn(0, 100)
            val notification = builder(ctx, title, "剩余 ${LiveIsland.formatClock(remainingSec)}", ongoing = true)
                .setProgress(100, progress, false)
                .build()
            notify(ctx, notification)
        }.onFailure { MoyunLog.w(TAG, "本地通知发送失败：${it.message}") }
    }

    /** 编辑状态常驻通知（进入编辑页 / 离开编辑页）。 */
    fun editing(context: Context?, title: String, chars: Int, active: Boolean) {
        val ctx = context ?: return
        runCatching {
            if (!active) {
                cancel(ctx)
                return@runCatching
            }
            val notification = builder(
                ctx,
                "心流手记 · 编辑中",
                "${title.take(24).ifBlank { "无标题" }} · $chars 字",
                ongoing = true
            ).build()
            notify(ctx, notification)
        }.onFailure { MoyunLog.w(TAG, "本地通知发送失败：${it.message}") }
    }

    fun cancel(context: Context?) {
        val ctx = context ?: return
        runCatching {
            val manager = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            manager?.cancel(NOTIFY_ID_FOCUS)
        }
    }

    private fun notify(context: Context, notification: android.app.Notification) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        manager.notify(NOTIFY_ID_FOCUS, notification)
    }
}

/** 轻微节流：避免每次按键都刷通知。 */
internal object NotifyThrottle {
    private const val INTERVAL_MS = 1200L
    private var last = 0L
    private val handler = Handler(Looper.getMainLooper())

    fun run(block: () -> Unit) {
        val now = System.currentTimeMillis()
        if (now - last < INTERVAL_MS) return
        last = now
        handler.post(block)
    }
}
