package com.notebook.dlam.literature.data.repository

import com.notebook.dlam.literature.data.model.NewsItem
import java.util.Locale

/**
 * 新闻条目身份归并。
 *
 * 抽成独立的纯函数（而不是留在 [NewsRepository] 的 private 方法）有两个原因：
 * 1. 可在 JVM 单测里直接验证——新闻页那次闪退正是因为这段逻辑**没有任何测试**；
 * 2. 强制「去重键」与「UI key」共用同一个函数，杜绝两处规则再次漂移。
 *
 * @see com.notebook.dlam.literature.data.repository.NewsDedupeTest 崩溃回归用例
 */
object NewsDedupe {

    /**
     * 按 [NewsItem.identityKey] 归并，保留每个身份首次出现的那条（即首个抓到的源）。
     *
     * 输出顺序与输入一致，供上层按时间排序前保持稳定。
     */
    fun dedupe(items: List<NewsItem>): List<NewsItem> {
        if (items.isEmpty()) return emptyList()
        val seen = HashSet<String>(items.size)
        val out = ArrayList<NewsItem>(items.size)
        for (item in items) {
            if (seen.add(item.identityKey())) out += item
        }
        return out
    }

    /**
     * 把 URL 规约成可比较的身份：scheme/大小写无关、去尾斜杠、丢掉跟踪参数。
     *
     * 实测必要性：中新网同一篇稿子在「要闻」「即时」两个频道里 URL 相同，
     * 而有的源会在同一链接上追加 `?utm_source=rss` 之类的参数——
     * 不归一化就会显示成两条重复卡片，更会让 LazyColumn 的 key 冲突而闪退。
     */
    fun normalizeLink(link: String): String {
        val s = link.trim()
        if (s.isEmpty()) return ""
        val withoutQuery = s.substringBefore('#').substringBefore('?')
        val noScheme = withoutQuery.substringAfter("://", withoutQuery)
        val trimmed = noScheme.removeSuffix("/").lowercase(Locale.ROOT)
        return trimmed.ifEmpty { s.trim().lowercase(Locale.ROOT) }
    }
}
