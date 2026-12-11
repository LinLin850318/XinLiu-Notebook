package com.notebook.dlam.literature.data.remote

import android.util.Xml
import com.notebook.dlam.literature.data.model.NewsItem
import org.xmlpull.v1.XmlPullParser
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * RSS 2.0 / Atom 解析器。
 *
 * 用 Android 自带的 [XmlPullParser]，不引入 XML 库、也不用正则切 XML——
 * 正则处理嵌套与 CDATA 迟早踩坑，而实测样本里 CDATA 满天飞：
 * 人民网是 `<title><![CDATA[时政频道]]></title>`，cnBeta 的 description 里整段 HTML。
 *
 * 只解析订阅源自己给出的字段（标题/链接/发布时间/摘要）。
 * **不去抓源站正文**：那是把别人的受版权保护作品复制进 APP，署名并不能解决。
 *
 * @see NewsFeeds 各源可达性的实测记录
 */
object RssXml {

    /**
     * 解析订阅源文本。
     *
     * @return 解析出的条目；根元素不是 rss/feed 时返回空列表（例如对方回了 HTML 页面）
     * @throws IllegalArgumentException xml 为空
     */
    fun parse(xml: String, feed: FeedMeta): List<NewsItem> {
        val text = xml.trim()
        require(text.isNotEmpty()) { "订阅内容为空" }
        if (!text.startsWith("<")) return emptyList()   // 返回 HTML 的假订阅源直接判定无内容

        val parser = newParser(text)

        val out = ArrayList<NewsItem>()
        var inItem = false
        var tagName = ""
        var linkHref = ""
        val cur = HashMap<String, String>()

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    tagName = parser.name ?: ""
                    // Atom 的链接在 <link href="..."/> 属性里
                    if (tagName.equals("link", true)) {
                        linkHref = parser.getAttributeValue(null, "href").orEmpty()
                    }
                    if (tagName.equals("item", true) || tagName.equals("entry", true)) {
                        cur.clear(); linkHref = ""; inItem = true
                    }
                }

                XmlPullParser.TEXT -> {
                    if (inItem && tagName.isNotEmpty()) {
                        val value = parser.text?.trim().orEmpty()
                        if (value.isNotEmpty()) {
                            // 同一标签多次出现时保留首个（避免 image/title 之类污染）
                            cur.putIfAbsent(tagName.lowercase(Locale.ROOT), value)
                        }
                        tagName = ""
                    }
                }

                XmlPullParser.END_TAG -> {
                    if (inItem && (parser.name.equals("item", true) || parser.name.equals("entry", true))) {
                        toItem(cur, linkHref, feed)?.let { out.add(it) }
                        inItem = false; cur.clear()
                    }
                }
            }
            event = parser.next()
        }
        return out
    }

    /**
     * 构造 XmlPullParser，**逐项隔离 feature 设置**。
     *
     * 曾经这里把所有 setFeature 串在同一个 apply 里，其中
     * [XmlPullParser.FEATURE_PROCESS_DOCDECL] 没有 try/catch 保护。
     * 不同平台/ROM 的 XmlPullParser 实现支持的 feature 集合并不一致，
     * 一旦某个 feature 抛 [org.xmlpull.v1.XmlPullParserException]，
     * 整个源都会解析失败 —— 表现就是“新闻页一条都取不到”，
     * 而用 curl 单独测试同一 URL 却是正常的。
     * 因此这里每个 feature 独立 runCatching，任何一个不支持都只是降级，不影响解析。
     */
    private fun newParser(text: String): XmlPullParser {
        val parser = Xml.newPullParser()
        runCatching { parser.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL, false) }
        runCatching { parser.setFeature("http://xml.org/sax/features/external-general-entities", false) }
        runCatching { parser.setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
        parser.setInput(text.reader())
        return parser
    }

    private fun toItem(map: Map<String, String>, atomHref: String, feed: FeedMeta): NewsItem? {
        val title = cleanText(map["title"]) ?: return null
        val link = map["link"]?.trim().orEmpty().ifBlank { atomHref.trim() }
        if (link.isBlank()) return null          // 没有原文链接的条目没有跳转价值，丢掉

        val rawDate = map["pubdate"] ?: map["published"] ?: map["updated"] ?: map["date"]
        val stamp = parseDate(rawDate)
        val summary = cleanText(map["description"] ?: map["summary"] ?: map["content"])

        return NewsItem(
            guid = (map["guid"] ?: map["id"])?.trim()?.ifBlank { null } ?: link,
            title = title,
            link = link,
            summary = summary.orEmpty(),
            feedName = feed.name,
            feedKey = feed.key,
            topic = feed.topic,
            publishedAt = stamp ?: 0L,
            publishedLabel = rawDate?.trim().orEmpty(),
            stale = feed.stale,
        )
    }

    /** 剥掉订阅摘要里的 HTML 标签并把常见实体还原；顺手限长，避免整篇正文塞进列表。 */
    private fun cleanText(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        var s = raw.replace(Regex("(?i)<\\s*(br|/p|/div|/li|/h[1-6])\\s*/?>\\s*"), " ")
        s = s.replace(Regex("<[^>]+>"), "")
        s = s.replace("&nbsp;", " ").replace("&amp;", "&").replace("&quot;", "\"")
            .replace("&#39;", "'").replace("&lt;", "<").replace("&gt;", ">")
            .replace(Regex("&#\\d+;"), "")
        s = s.replace(Regex("\\s+"), " ").trim()
        if (s.isEmpty()) return null
        return if (s.length > MAX_SUMMARY) s.take(MAX_SUMMARY - 1) + "…" else s
    }

    /**
     * 宽容时间解析。实测至少四种格式：
     * - `Sun, 01 Nov 2026 02:00:00 GMT`（RSS RFC-822，中新网 / WSJ / cnBeta）
     * - `2026-11-01T10:00:00Z`（Atom ISO-8601，少数派）
     * - `2025-06-05 20:50:18`（人民网自有格式，非 RFC）
     * - `2025-06-05`（只给日期）
     * 全解析失败时返回 null，由 `publishedLabel` 保留原文给用户看。
     */
    private fun parseDate(raw: String?): Long? {
        val s = raw?.trim() ?: return null
        if (s.isEmpty()) return null
        runCatching { return ZonedDateTime.parse(s, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli() }
        runCatching { return ZonedDateTime.parse(s).toInstant().toEpochMilli() }
        runCatching { return java.time.LocalDateTime.parse(s.replace(' ', 'T')).atZone(FIXED_ZONE).toInstant().toEpochMilli() }
        for (pattern in listOf("yyyy-MM-dd HH:mm:ss", "yyyy-MM-dd HH:mm", "yyyy-MM-dd", "yyyyMMddHHmmss")) {
            runCatching {
                return java.time.LocalDateTime.parse(s, DateTimeFormatter.ofPattern(pattern))
                    .atZone(FIXED_ZONE).toInstant().toEpochMilli()
            }
            runCatching {
                return java.time.LocalDate.parse(s, DateTimeFormatter.ofPattern(pattern))
                    .atStartOfDay(FIXED_ZONE).toInstant().toEpochMilli()
            }
        }
        return null
    }

    /** 无时区信息的时间按东八区解释——这些源都是中国媒体。 */
    private val FIXED_ZONE: java.time.ZoneId = java.time.ZoneId.of("Asia/Shanghai")

    private const val MAX_SUMMARY = 600

    /** 解析目标源的元信息，随条目一起落到 [NewsItem] 上供 UI 标注。 */
    data class FeedMeta(
        val key: String,
        val name: String,
        val topic: String,
        val stale: Boolean,
    )
}
