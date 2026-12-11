package com.notebook.dlam.literature.data.source

import com.notebook.dlam.literature.data.remote.RssXml

/**
 * 新闻订阅源目录。
 *
 * ## 每一条都经过实测（2026-11-01），不收录没验证过的源
 *
 * 用户点名的源里，可用的其实很少。实测结论：
 *
 * | 源 | 实测结果 | 处置 |
 * |---|---|---|
 * | 中新网（4 频道） | 200 XML，pubDate `Sun, 1 Nov 2026 14:38` | **收录**，当日更新 |
 * | 华尔街日报 | 200 XML，pubDate `Sun, 01 Nov 2026 02:00` | **收录**，唯一可用的国际源 |
 * | cnBeta | 200 XML，150 条 | **收录** |
 * | 爱范儿 | 200 XML | **收录** |
 * | 少数派 | 200 Atom | **收录** |
 * | 人民网（7 频道） | 200 XML，但 pubDate 停在 `2025-06-05` | 收录并标 `stale`，UI 如实提示 |
 * | 新华社 | 200 但只有 1 条且无 pubDate（空壳） | **不收录** |
 * | 路透社 | 连接失败（000） | **不收录** |
 * | 美联社 | 403 | **不收录** |
 * | Google News 聚合（site:reuters.com / site:apnews.com） | 均不可达 | **不收录** |
 * | 卫报 / 纽约时报 | 不可达 | **不收录** |
 * | 解放日报 / 羊城晚报 / 大象新闻 / 澎湃 / 光明网 | 404 或返回 HTML 页面 | **不收录** |
 * | 36氪 | 200 但 0 条 | **不收录** |
 *
 * 也就是说：**“接入路透社、美联社”在当前网络条件下做不到**——不是没找，是官方 RSS 不可达、
 * Google News 中转也被拦。把死源写进目录，用户看到的就是一片永远转圈的空列表，
 * 比不放更糟。
 *
 * 版权边界：全部源都只取订阅源自带的标题与摘要，**不抓源站正文**。
 */
object NewsFeeds {

    /** 单源拉取超时。实测有源首字节可达 6 秒，给到 15 秒留余量。 */
    const val TIMEOUT_MS = 15_000L

    val ALL: List<Feed> = listOf(
        Feed("chinanews-china", "中新网·要闻", "https://www.chinanews.com/rss/china.xml", "国内"),
        Feed("chinanews-world", "中新网·国际", "https://www.chinanews.com/rss/world.xml", "国际"),
        Feed("chinanews-scroll", "中新网·即时", "https://www.chinanews.com/rss/scroll-news.xml", "即时"),
        Feed("chinanews-finance", "中新网·财经", "https://www.chinanews.com/rss/finance.xml", "财经"),
        Feed("wsj-world", "华尔街日报·国际", "https://feeds.content.dowjones.io/public/rss/RSSWorldNews", "国际"),
        Feed("wsj-top", "华尔街日报·头条", "https://feeds.a.dj.com/rss/RSSWorldNews.xml", "国际"),
        Feed("cnbeta", "cnBeta", "https://rss.cnbeta.com.tw/", "科技"),
        Feed("ifanr", "爱范儿", "https://www.ifanr.com/feed", "科技"),
        Feed("sspai", "少数派", "https://sspai.com/feed", "数字生活"),
        // —— 2026-11-22 复测新增（pubDate 均为当日，见提交说明）——
        Feed("chinanews-culture", "中新网·文化", "https://www.chinanews.com/rss/culture.xml", "文化"),
        Feed("chinanews-sports", "中新网·体育", "https://www.chinanews.com/rss/sports.xml", "体育"),
        Feed("chinanews-edu", "中新网·教育", "https://www.chinanews.com/rss/edu.xml", "教育"),
        Feed("tmtpost", "钛媒体", "https://www.tmtpost.com/rss.xml", "科技"),
        Feed("infoq", "InfoQ 中文", "https://www.infoq.cn/feed", "技术"),
        Feed("wsj-markets", "华尔街日报·市场", "https://feeds.content.dowjones.io/public/rss/RSSMarketsMain", "财经"),
        Feed("wsj-tech", "华尔街日报·科技", "https://feeds.content.dowjones.io/public/rss/RSSWSJD", "科技"),
        // 人民网内容有价值（时政/国际/财经分类覆盖），但 feed 已停更，必须带 stale 标记
        Feed("people-politics", "人民网·时政", "http://www.people.com.cn/rss/politics.xml", "时政", stale = true),
        Feed("people-world", "人民网·国际", "http://www.people.com.cn/rss/world.xml", "国际", stale = true),
        Feed("people-finance", "人民网·财经", "http://www.people.com.cn/rss/finance.xml", "财经", stale = true),
        Feed("people-society", "人民网·社会", "http://www.people.com.cn/rss/society.xml", "社会", stale = true),
        Feed("people-opinion", "人民网·观点", "http://www.people.com.cn/rss/opinion.xml", "评论", stale = true),
    )

    /** 只取仍在更新的源，用于首屏「实时新闻」，避免停更内容混进来失去时效意义。 */
    val LIVE: List<Feed> = ALL.filter { !it.stale }

    fun byKey(key: String): Feed? = ALL.firstOrNull { it.key == key }

    /** 分组用的主题顺序，UI 的频道 chip 按这个排。 */
    val TOPICS: List<String> = listOf(
        "全部", "国内", "国际", "即时", "财经", "科技", "技术", "文化", "体育", "教育", "数字生活", "时政", "社会", "评论"
    )

    data class Feed(
        val key: String,
        val name: String,
        val url: String,
        val topic: String,
        val stale: Boolean = false,
    ) {
        fun meta(): RssXml.FeedMeta = RssXml.FeedMeta(key = key, name = name, topic = topic, stale = stale)
    }
}
