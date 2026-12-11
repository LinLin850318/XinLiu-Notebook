package com.notebook.dlam.literature.data.source

import com.notebook.dlam.literature.data.model.Paper
import com.notebook.dlam.literature.util.NetworkResult

/**
 * 统一搜索源接口，每个数据源实现一个
 */
interface SearchSource {

    /** 此源对应的枚举 */
    val source: com.notebook.dlam.literature.data.model.PaperSource

    /** 当前是否可用（例如 CORE 未配置 API Key 时为 false，但仍保留接口） */
    val available: Boolean get() = true

    /** 不可用原因（可用时不返回） */
    val unavailableReason: String? get() = null

    /**
     * 搜索文献
     * @param query 关键词
     * @param page 页码（从1开始）
     * @param pageSize 每页数量
     * @return 网络结果，成功时为文献列表
     */
    suspend fun search(
        query: String,
        page: Int = 1,
        pageSize: Int = 10
    ): NetworkResult<List<Paper>>
}
