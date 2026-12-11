package com.notebook.dlam.literature.data.source

import com.notebook.dlam.literature.data.model.Paper
import com.notebook.dlam.literature.data.model.PaperSource
import com.notebook.dlam.literature.util.NetworkResult

/**
 * bioRxiv 数据源。
 *
 * bioRxiv 官方检索接口（details/biorxiv）按日期区间返回，不做关键词检索；
 * 这里保持原实现的语义：详情能力预留，检索阶段返回空列表由合并层跳过。
 */
class BiorxivSource : SearchSource {

    override val source = PaperSource.BIORXIV

    override suspend fun search(
        query: String,
        page: Int,
        pageSize: Int
    ): NetworkResult<List<Paper>> = NetworkResult.Success(emptyList())
}
