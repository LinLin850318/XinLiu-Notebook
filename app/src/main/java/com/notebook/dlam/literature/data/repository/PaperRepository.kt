package com.notebook.dlam.literature.data.repository

import com.notebook.dlam.literature.data.model.Paper
import com.notebook.dlam.literature.data.model.PaperSource
import com.notebook.dlam.literature.data.source.ArxivSource
import com.notebook.dlam.literature.data.source.BiorxivSource
import com.notebook.dlam.literature.data.source.CoreSource
import com.notebook.dlam.literature.data.source.CrossrefSource
import com.notebook.dlam.literature.data.source.DataCiteSource
import com.notebook.dlam.literature.data.source.DoajSource
import com.notebook.dlam.literature.data.source.EuropePmcSource
import com.notebook.dlam.literature.data.source.HalSource
import com.notebook.dlam.literature.data.source.OpenAlexSource
import com.notebook.dlam.literature.data.source.PlosSource
import com.notebook.dlam.literature.data.source.PubMedSource
import com.notebook.dlam.literature.data.source.SearchSource
import com.notebook.dlam.literature.data.source.SemanticScholarSource
import com.notebook.dlam.literature.data.source.SourceHealth
import com.notebook.dlam.literature.util.NetworkResult
import com.notebook.dlam.literature.util.rxSingleIo
import io.reactivex.rxjava3.core.Single
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull

/**
 * 统一文献仓库：多源并行查询 + DOI/标题去重合并 + 单源健康状态回写。
 *
 * 数据源（v3.2.0，共 12 个）：
 * Crossref / OpenAlex / arXiv / PubMed / Semantic Scholar / DOAJ / bioRxiv
 * + Europe PMC / DataCite / HAL / PLOS / CORE。
 *
 * 隔离策略：
 * - 每个源独立协程 + 独立超时（[SOURCE_TIMEOUT_MS]），单源超时/失败只降级该源；
 * - CORE 未配置 Key 时不发起请求（保留接口），直接标记 DISABLED；
 * - 每次请求结果写入 [SourceHealth]，供检索页提示与「我的」页状态展示。
 */
class PaperRepository {

    /** 检索分类 -> 数据源集合 */
    enum class Category(val label: String, val sources: Set<PaperSource>) {
        ALL(
            "综合",
            setOf(
                PaperSource.CROSSREF,
                PaperSource.OPENALEX,
                PaperSource.SEMANTIC_SCHOLAR,
                PaperSource.EUROPE_PMC,
                PaperSource.DATACITE,
                PaperSource.HAL,
                PaperSource.PLOS,
                PaperSource.CORE
            )
        ),
        OA(
            "开放获取",
            setOf(
                PaperSource.DOAJ,
                PaperSource.CROSSREF,
                PaperSource.PLOS,
                PaperSource.HAL,
                PaperSource.EUROPE_PMC,
                PaperSource.CORE
            )
        ),
        PHYSICS_CS(
            "物理/CS/数学",
            setOf(
                PaperSource.ARXIV,
                PaperSource.CROSSREF,
                PaperSource.DATACITE,
                PaperSource.HAL
            )
        ),
        BIOMEDICAL(
            "生物医学",
            setOf(
                PaperSource.PUBMED,
                PaperSource.BIORXIV,
                PaperSource.EUROPE_PMC,
                PaperSource.PLOS,
                PaperSource.CROSSREF
            )
        );

        companion object {
            fun fromLabel(label: String): Category = entries.find { it.label == label } ?: ALL
        }
    }

    /**
     * 并行查询多个数据源并去重。
     *
     * @param enabledSources 手动勾选的数据源；null = 使用分类默认集合
     * @return 去重后的文献列表（首个来源作为主来源，其余并入 alternativeSources）
     */
    /** 文献检索响应式入口（RxJava3，IO 执行 / 主线程回调）。 */
    fun searchRx(
        query: String,
        category: Category = Category.ALL,
        page: Int = 1,
        pageSize: Int = 10,
        enabledSources: Set<PaperSource>? = null
    ): Single<NetworkResult<List<Paper>>> =
        rxSingleIo { search(query, category, page, pageSize, enabledSources) }

    suspend fun search(
        query: String,
        category: Category = Category.ALL,
        page: Int = 1,
        pageSize: Int = 10,
        enabledSources: Set<PaperSource>? = null
    ): NetworkResult<List<Paper>> = coroutineScope {
        if (query.isBlank()) {
            return@coroutineScope NetworkResult.Success(emptyList())
        }
        val sources = buildSources(category)
            .filter { enabledSources == null || it.source in enabledSources }
        if (sources.isEmpty()) {
            return@coroutineScope NetworkResult.Error("未选择任何数据源")
        }

        val results = sources.map { source ->
            async<NetworkResult<List<Paper>>> {
                if (!source.available) {
                    SourceHealth.markDisabled(source.source, source.unavailableReason)
                    return@async NetworkResult.Success(emptyList())
                }
                SourceHealth.markProbing(source.source)
                val started = System.currentTimeMillis()
                val outcome: NetworkResult<List<Paper>> = withTimeoutOrNull(SOURCE_TIMEOUT_MS) {
                    source.search(query, page, pageSize)
                } ?: NetworkResult.Error("${source.source.displayName}: 请求超时（${SOURCE_TIMEOUT_MS / 1000}s）")
                val elapsed = System.currentTimeMillis() - started
                when (outcome) {
                    is NetworkResult.Success ->
                        SourceHealth.markResult(source.source, outcome.data.size, elapsed)

                    is NetworkResult.Error ->
                        SourceHealth.markError(source.source, outcome.message, elapsed)
                }
                outcome
            }
        }.map { it.await() }

        val all = mutableListOf<Paper>()
        val errors = mutableListOf<String>()
        results.forEach { result ->
            when (result) {
                is NetworkResult.Success -> all.addAll(result.data)
                is NetworkResult.Error -> errors.add(result.message)
            }
        }
        val deduped = dedupPapers(all)
        when {
            deduped.isNotEmpty() -> NetworkResult.Success(deduped)
            errors.isNotEmpty() -> NetworkResult.Error(errors.first())
            else -> NetworkResult.Success(emptyList())
        }
    }

    /**
     * 逐源探测可用性：对每个源发一条最小请求（`pageSize=1`），写入 [SourceHealth]。
     * 返回最新状态快照，供「我的」页「检测全部数据源」按钮使用。
     */
    suspend fun probeAll(): Map<PaperSource, SourceHealth.Status> = coroutineScope {
        val sources = allSources()
        sources.map { source ->
            async {
                if (!source.available) {
                    SourceHealth.markDisabled(source.source, source.unavailableReason)
                    return@async
                }
                SourceHealth.markProbing(source.source)
                val started = System.currentTimeMillis()
                val outcome = withTimeoutOrNull(PROBE_TIMEOUT_MS) {
                    source.search(PROBE_KEYWORD, 1, 1)
                } ?: NetworkResult.Error("探测超时（${PROBE_TIMEOUT_MS / 1000}s）")
                val elapsed = System.currentTimeMillis() - started
                when (outcome) {
                    is NetworkResult.Success ->
                        SourceHealth.markResult(source.source, outcome.data.size, elapsed)

                    is NetworkResult.Error ->
                        SourceHealth.markError(source.source, outcome.message, elapsed)
                }
            }
        }.forEach { it.await() }
        SourceHealth.statuses.value
    }

    /** 去重：保留首个来源，其余记入 alternativeSources */
    private fun dedupPapers(papers: List<Paper>): List<Paper> {
        val seen = LinkedHashMap<String, Paper>()
        for (paper in papers) {
            val key = paper.dedupKey()
            val existing = seen[key]
            if (existing == null) {
                seen[key] = paper
            } else {
                val alternatives = (existing.alternativeSources + paper.source).distinct()
                seen[key] = existing.copy(alternativeSources = alternatives)
            }
        }
        return seen.values.toList()
    }

    private fun buildSources(category: Category): List<SearchSource> =
        category.sources.sortedBy { it.ordinal }.mapNotNull { newSource(it) }

    /** 全部数据源实例（用于逐源探测与状态展示） */
    fun allSources(): List<SearchSource> =
        PaperSource.entries.sortedBy { it.ordinal }.mapNotNull { newSource(it) }

    private fun newSource(source: PaperSource): SearchSource? = when (source) {
        PaperSource.CROSSREF -> CrossrefSource()
        PaperSource.OPENALEX -> OpenAlexSource()
        PaperSource.ARXIV -> ArxivSource()
        PaperSource.DOAJ -> DoajSource()
        PaperSource.SEMANTIC_SCHOLAR -> SemanticScholarSource()
        PaperSource.PUBMED -> PubMedSource()
        PaperSource.BIORXIV -> BiorxivSource()
        PaperSource.EUROPE_PMC -> EuropePmcSource()
        PaperSource.DATACITE -> DataCiteSource()
        PaperSource.HAL -> HalSource()
        PaperSource.PLOS -> PlosSource()
        PaperSource.CORE -> CoreSource()
    }

    companion object {
        /** 单源检索超时：任一源慢/限流都不会拖垮整页检索 */
        const val SOURCE_TIMEOUT_MS = 15_000L

        /** 逐源探测超时（更短，避免状态检测页等待过久） */
        const val PROBE_TIMEOUT_MS = 10_000L

        const val PROBE_KEYWORD = "machine learning"

        /** 仓库无状态，可直接复用单例 */
        val instance: PaperRepository by lazy { PaperRepository() }
    }
}
