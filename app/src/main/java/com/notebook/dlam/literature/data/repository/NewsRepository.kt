package com.notebook.dlam.literature.data.repository

import com.notebook.dlam.literature.data.model.NewsItem
import com.notebook.dlam.literature.data.remote.Http
import com.notebook.dlam.literature.data.remote.RssXml
import com.notebook.dlam.literature.data.source.NewsFeeds
import com.notebook.dlam.literature.util.NetworkResult
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull

/**
 * 新闻仓库：多源并行拉取、去重、按时间排序。
 *
 * 编排方式对齐 [PaperRepository]——同样是 `coroutineScope + async + withTimeoutOrNull`，
 * 单源慢或失败只影响它自己。实测有源首字节达 6 秒、也有源直接 403，
 * 串行拉取会让首屏等到用户放弃。
 *
 * 与学术链路的差别在于**失败必须显式回报**：新闻是时效性内容，
 * 把「三个源没返回」渲染成「今天就没有新闻」是欺骗用户。
 */
class NewsRepository {

    /** 一次拉取的结果。 */
    data class Result(
        val items: List<NewsItem>,
        val succeeded: List<String>,
        val failed: List<Pair<String, String>>,
    ) {
        val isEmpty: Boolean get() = items.isEmpty()
    }

    /**
     * 拉取一批源。
     *
     * @param feeds 目标源，默认全部；只要实时内容时传 [NewsFeeds.LIVE]
     * @param perFeed 每源最多保留条数，避免列表被单一源刷屏
     */
    suspend fun fetch(
        feeds: List<NewsFeeds.Feed> = NewsFeeds.ALL,
        perFeed: Int = 40,
    ): Result = coroutineScope {
        val jobs = feeds.map { feed -> async { loadFeed(feed, perFeed) } }
        val ok = ArrayList<String>()
        val bad = ArrayList<Pair<String, String>>()
        val all = ArrayList<NewsItem>()
        val outcomes = jobs.map { it.await() }
        outcomes.forEachIndexed { index, outcome ->
            when (outcome) {
                is Outcome.Ok -> {
                    ok += outcome.name
                    all += outcome.items
                }
                is Outcome.Bad -> bad += feeds[index].name to outcome.reason
            }
        }
        // 归并交给 NewsDedupe：其身份键与 UI key 同源，渲染不会因重复 key 崩溃
        Result(NewsDedupe.dedupe(all).sortedWith(byNewestFirst()), ok, bad)
    }

    private sealed interface Outcome {
        data class Ok(val name: String, val items: List<NewsItem>) : Outcome
        data class Bad(val name: String, val reason: String) : Outcome
    }

    private suspend fun loadFeed(feed: NewsFeeds.Feed, perFeed: Int): Outcome =
        try {
            val outcome = withTimeoutOrNull(NewsFeeds.TIMEOUT_MS) {
                val xml = Http.getText(
                    feed.url,
                    // 少数站点对无 Accept 的裸请求返回 HTML，显式声明要的格式
                    mapOf("Accept" to "application/rss+xml, application/atom+xml, application/xml, text/xml")
                )
                RssXml.parse(xml, feed.meta())
            } ?: return Outcome.Bad(feed.name, "超时（>${NewsFeeds.TIMEOUT_MS / 1000}s）")

            if (outcome.isEmpty()) {
                // 空列表既可能是「返回了 HTML 假订阅源」也可能是「真的没条目」，都记为失败以便排查
                Outcome.Bad(feed.name, "无条目（可能已停更或返回非 XML）")
            } else {
                Outcome.Ok(feed.name, outcome.take(perFeed))
            }
        } catch (e: Exception) {
            Outcome.Bad(feed.name, e.message?.take(80) ?: e.javaClass.simpleName)
        }

    /** 同源同链接去重；跨源同题不合并——不同媒体对同一事件是两篇独立内容。 */
    private fun dedupe(items: List<NewsItem>): List<NewsItem> {
        val seen = HashSet<String>(items.size)
        val out = ArrayList<NewsItem>(items.size)
        for (item in items) {
            if (seen.add(item.identityKey())) out += item
        }
        return out
    }

    /**
     * 新的在前；没有可解析时间的条目排在最后但**保留**，
     * 因为部分源（人民网）日期格式非标准，丢弃内容比排序不完美更糟。
     */
    private fun byNewestFirst(): Comparator<NewsItem> =
        compareByDescending<NewsItem> { it.publishedAt > 0L }.thenByDescending { it.publishedAt }

    companion object {
        /** 结果缓存时长。新闻刷新频繁，缓存 90 秒只用于抑制页面来回切换时的重复请求。 */
        const val CACHE_TTL_MS = 90_000L
    }

    /** 便于上层直接给出 NetworkResult 语义。 */
    suspend fun fetchAsResult(feeds: List<NewsFeeds.Feed> = NewsFeeds.ALL): NetworkResult<Result> {
        val r = fetch(feeds)
        return if (r.isEmpty && r.failed.isNotEmpty()) {
            NetworkResult.Error(r.failed.first().second)
        } else {
            NetworkResult.Success(r)
        }
    }
}
