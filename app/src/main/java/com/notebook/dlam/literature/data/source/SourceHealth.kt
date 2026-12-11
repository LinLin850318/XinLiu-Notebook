package com.notebook.dlam.literature.data.source

import com.notebook.dlam.literature.data.model.PaperSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 数据源健康状态注册表（进程内单例，StateFlow 驱动 UI）。
 *
 * 每次并行检索后由 [com.notebook.dlam.literature.data.repository.PaperRepository] 写入结果：
 * 成功条数、耗时、失败原因；「我的」页据此展示各源可用状态，「检索」页据此展示
 * 单源降级提示。状态仅反映**最近一次真实请求**，不做伪探测。
 */
object SourceHealth {

    enum class State {
        /** 尚未请求过 */
        UNKNOWN,

        /** 正在请求 */
        PROBING,

        /** 请求成功且有结果 */
        OK,

        /** 请求成功但无结果 */
        EMPTY,

        /** 请求失败 / 超时（该源已降级，其它源不受影响） */
        FAILED,

        /** 未启用（如 CORE 未配置 API Key） */
        DISABLED
    }

    data class Status(
        val source: PaperSource,
        val state: State = State.UNKNOWN,
        val count: Int = 0,
        val message: String? = null,
        val checkedAt: Long = 0L,
        val elapsedMs: Long = 0L
    ) {
        /** 是否可用：OK/EMPTY 都算「可用」，FAILED/DISABLED/UNKNOWN 不算 */
        val available: Boolean get() = state == State.OK || state == State.EMPTY
    }

    private val _statuses = MutableStateFlow<Map<PaperSource, Status>>(emptyMap())

    /** key = 数据源，value = 最近一次真实请求状态 */
    val statuses: StateFlow<Map<PaperSource, Status>> = _statuses.asStateFlow()

    fun statusOf(source: PaperSource): Status =
        _statuses.value[source] ?: Status(source = source)

    fun markProbing(source: PaperSource) {
        update(Status(source = source, state = State.PROBING, checkedAt = System.currentTimeMillis()))
    }

    fun markResult(source: PaperSource, count: Int, elapsedMs: Long) {
        update(
            Status(
                source = source,
                state = if (count > 0) State.OK else State.EMPTY,
                count = count,
                message = if (count > 0) null else "检索成功但无结果",
                checkedAt = System.currentTimeMillis(),
                elapsedMs = elapsedMs
            )
        )
    }

    fun markError(source: PaperSource, message: String, elapsedMs: Long) {
        update(
            Status(
                source = source,
                state = State.FAILED,
                message = message,
                checkedAt = System.currentTimeMillis(),
                elapsedMs = elapsedMs
            )
        )
    }

    fun markDisabled(source: PaperSource, reason: String?) {
        update(Status(source = source, state = State.DISABLED, message = reason, checkedAt = System.currentTimeMillis()))
    }

    fun reset() {
        _statuses.value = emptyMap()
    }

    /** 已确认可用的源数量（OK + EMPTY） */
    fun availableCount(): Int = _statuses.value.values.count { it.available }

    private fun update(status: Status) {
        _statuses.value = _statuses.value + (status.source to status)
    }
}
