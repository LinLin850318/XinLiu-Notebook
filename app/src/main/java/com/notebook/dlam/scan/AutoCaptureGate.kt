package com.notebook.dlam.scan

import kotlin.math.abs

/**
 * 自动扫描的拍照时机判断。
 *
 * 连续帧里文档边界保持足够重合、覆盖率稳定，并持续 [stableMs] 后才触发一次拍摄；
 * 拍摄后进入冷却，必须看到纸张被移开或画面明显变化才重新武装，避免同一页被反复拍摄。
 * 该类只做状态判断，不持有相机或图片，便于单独验证。
 */
class AutoCaptureGate(
    private val stableMs: Long = 600L,
    private val cooldownMs: Long = 1400L,
    private val minCoverage: Float = DocumentDetector.MIN_COVERAGE
) {

    enum class Status {
        /** 画面里没有可用的纸张 */
        SEARCHING,
        /** 已检测到纸张，正在确认稳定性 */
        ALIGNING,
        /** 正在计时，即将拍摄 */
        HOLDING,
        /** 刚拍完，等待换页 */
        WAIT_NEXT,
        /** 拍摄后的短暂冷却 */
        COOL_DOWN,
        /** 本次已触发拍摄 */
        READY
    }

    data class Decision(
        val status: Status,
        val progress: Float,
        val bounds: PageDetection?,
        val capture: Boolean
    )

    private var stableSince = 0L
    private var lastBounds: PageDetection? = null
    private var lastCaptureAt = 0L
    private var capturedBounds: PageDetection? = null
    private var armed = true

    fun reset() {
        stableSince = 0L
        lastBounds = null
        capturedBounds = null
        lastCaptureAt = 0L
        armed = true
    }

    /** 中途打断（处理图片、识别文字）后清空稳定计时，避免恢复时立即误拍。 */
    fun interrupt() {
        stableSince = 0L
        lastBounds = null
    }

    /** 手动快门或自动触发后统一登记一次拍摄，避免同一页被紧接着重复拍摄。 */
    fun notifyCapture(now: Long, bounds: PageDetection?) {
        lastCaptureAt = now
        stableSince = 0L
        lastBounds = null
        capturedBounds = bounds
        armed = false
    }

    fun update(bounds: PageDetection?, now: Long): Decision {
        if (bounds == null || !bounds.valid || bounds.coverage < minCoverage) {
            stableSince = 0L
            lastBounds = null
            // 纸张移开后立即重新武装，便于连续拍下一页
            if (!armed && lastCaptureAt > 0L && now - lastCaptureAt >= 450L) armed = true
            val status = if (lastCaptureAt > 0L && now - lastCaptureAt < cooldownMs) {
                Status.COOL_DOWN
            } else {
                Status.SEARCHING
            }
            return Decision(status, 0f, bounds, false)
        }

        val sinceCapture = now - lastCaptureAt
        if (sinceCapture < cooldownMs) {
            return Decision(Status.COOL_DOWN, 0f, bounds, false)
        }
        if (!armed) {
            // 纸张没有移动且画面没有明显变化时，一直等待，避免同一页连续重拍
            if (changedSinceCapture(bounds)) {
                armed = true
            } else {
                return Decision(Status.WAIT_NEXT, 0f, bounds, false)
            }
        }

        val previous = lastBounds
        val samePage = previous != null &&
            previous.iou(bounds) >= 0.80f &&
            abs(previous.coverage - bounds.coverage) <= 0.10f
        if (!samePage) {
            stableSince = now
            lastBounds = bounds
            return Decision(Status.ALIGNING, 0f, bounds, false)
        }

        lastBounds = bounds
        val progress = ((now - stableSince).toFloat() / stableMs).coerceIn(0f, 1f)
        if (progress >= 1f) {
            notifyCapture(now, bounds)
            return Decision(Status.READY, 1f, bounds, true)
        }
        return Decision(Status.HOLDING, progress, bounds, false)
    }

    /** 与上一次拍摄时的画面相比是否有明显变化（边界、亮度、覆盖率或纹理）。 */
    private fun changedSinceCapture(bounds: PageDetection): Boolean {
        val captured = capturedBounds ?: return true
        if (bounds.iou(captured) < 0.55f) return true
        if (abs(bounds.brightness - captured.brightness) > 0.09f) return true
        if (abs(bounds.coverage - captured.coverage) > 0.15f) return true
        if (abs(bounds.edgeDensity - captured.edgeDensity) > 0.05f) return true
        return false
    }
}
