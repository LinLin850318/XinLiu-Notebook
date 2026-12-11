package com.notebook.dlam.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.moyun.ui.core.log.MoyunLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 番茄钟状态机（全局单例，切 Tab / 进出页面不丢计时）。
 *
 * 计时用 Compose 快照状态 + 应用级协程驱动，不申请通知权限、不起前台服务，
 * 进程存活期间准确；进程被杀后本轮不续（下次进入自动回到待开始状态）。
 */
object FocusController {

    private const val TAG = "Focus"
    const val BREAK_MINUTES = 5
    const val TICK_MILLIS = 200L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var ticker: Job? = null

    /** 可选专注时长（分钟） */
    val presets: List<Int> = listOf(15, 25, 45)

    var workMinutes by mutableStateOf(25)
        private set

    var isBreak by mutableStateOf(false)
        private set

    var remainingMillis by mutableStateOf((25 * 60 * 1000).toLong())
        private set

    var running by mutableStateOf(false)
        private set

    /** 本轮结束时置 true，由界面消费后关闭提示 */
    var finished by mutableStateOf(false)
        private set

    /** 最近完成的一轮专注分钟数，用于完成提示 */
    var lastCompletedMinutes by mutableStateOf(0)
        private set

    /** 刚结束的那轮是否为休息，用于区分完成提示文案 */
    var lastCompletedWasBreak by mutableStateOf(false)
        private set

    val totalMillis: Long
        get() = (if (isBreak) BREAK_MINUTES else workMinutes) * 60_000L

    val progress: Float
        get() {
            val total = totalMillis
            if (total <= 0L) return 0f
            return ((total - remainingMillis).toFloat() / total).coerceIn(0f, 1f)
        }

    fun selectWorkMinutes(minutes: Int) {
        if (running || isBreak) return
        workMinutes = minutes
        remainingMillis = minutes * 60_000L
        MoyunLog.i(TAG, "选择专注时长：$minutes 分钟")
    }

    fun toggle() {
        if (running) pause() else start()
    }

    fun start() {
        if (running) return
        if (remainingMillis <= 0L) remainingMillis = totalMillis
        running = true
        startTicker()
        publishLive()
        MoyunLog.i(TAG, "计时开始：${if (isBreak) "休息" else "专注"}，剩余 $remainingMillis ms")
    }

    fun pause() {
        if (!running) return
        running = false
        ticker?.cancel()
        ticker = null
        publishLive()
        MoyunLog.i(TAG, "计时暂停，剩余 $remainingMillis ms")
    }

    fun reset() {
        ticker?.cancel()
        ticker = null
        running = false
        isBreak = false
        finished = false
        remainingMillis = workMinutes * 60_000L
        LiveIsland.focusEnd()
        LocalNotify.cancel(appContext())
        MoyunLog.i(TAG, "计时重置：$workMinutes 分钟")
    }

    fun startBreak() {
        isBreak = true
        finished = false
        remainingMillis = BREAK_MINUTES * 60_000L
        running = false
        start()
    }

    fun skipBreak() {
        ticker?.cancel()
        ticker = null
        running = false
        isBreak = false
        finished = false
        remainingMillis = workMinutes * 60_000L
        LiveIsland.focusEnd()
        LocalNotify.cancel(appContext())
    }

    fun consumeFinished() {
        finished = false
    }

    private fun startTicker() {
        ticker?.cancel()
        var tick = 0
        ticker = scope.launch {
            while (running && remainingMillis > 0L) {
                delay(TICK_MILLIS)
                if (!running) break
                remainingMillis = (remainingMillis - TICK_MILLIS).coerceAtLeast(0L)
                // 每 5 秒刷新一次实况通知 / 本地通知，避免触发宿主限流
                if (++tick % 25 == 0) publishLive()
            }
            if (remainingMillis <= 0L && running) complete()
        }
    }

    private fun complete() {
        running = false
        ticker = null
        lastCompletedWasBreak = isBreak
        val finishedBreak = isBreak
        if (finishedBreak) {
            isBreak = false
            remainingMillis = workMinutes * 60_000L
            finished = true
            MoyunLog.i(TAG, "休息结束")
        } else {
            Store.addFocusSession(workMinutes)
            lastCompletedMinutes = workMinutes
            remainingMillis = workMinutes * 60_000L
            finished = true
            MoyunLog.i(TAG, "专注完成：$workMinutes 分钟")
        }
        // 本轮结束：撤岛并撤销常驻通知（完成提示由界面弹窗承担）
        LiveIsland.focusEnd()
        LocalNotify.cancel(appContext())
    }

    // ------------------------------------------------------------ 状态上报

    private fun appContext(): android.content.Context? =
        runCatching { com.notebook.dlam.XinLiuApp.instance }.getOrNull()

    /** 把当前计时状态同步到实况通知（岛上）与本地常驻通知（兜底）。 */
    private fun publishLive() {
        val minutes = if (isBreak) BREAK_MINUTES else workMinutes
        val remainingSec = remainingMillis / 1000L
        val ctx = appContext() ?: return
        LocalNotify.focus(ctx, minutes, remainingSec, running, isBreak)
        if (running) {
            LiveIsland.focusRunning(minutes, remainingSec, isBreak)
        } else {
            LiveIsland.focusPaused(minutes, remainingSec, isBreak)
        }
    }
}
