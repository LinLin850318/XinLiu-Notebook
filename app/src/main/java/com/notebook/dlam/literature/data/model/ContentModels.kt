package com.notebook.dlam.literature.data.model

/**
 * 新闻条目。
 *
 * 与 [Paper] 并列的独立内容模型：新闻没有 DOI、没有作者列表、没有被引数，
 * 硬塞进 `Paper` 会让学术链路的非空字段全部退化成空串，反而更脏。
 * 因此这里单独建模，只在 UI 层复用同一批卡片组件。
 *
 * @param guid 条目稳定标识；优先取 RSS 的 guid/permalink，缺失时用 link，再缺用标题+时间
 * @param summary **只保存订阅源自带的内容**，不去抓源站正文（版权边界）
 * @param stale 所属源已实测停更，UI 需要据此显示时效提示
 * @param sourceUpdatedAt 源 feed 自己的 pubDate 原文
 */
data class NewsItem(
    val guid: String,
    val title: String,
    val link: String,
    val summary: String,
    val feedName: String,
    val feedKey: String,
    val topic: String,
    val publishedAt: Long,
    val publishedLabel: String,
    val stale: Boolean = false,
) {
    /**
     * 条目身份。**去重与 LazyColumn 的 key 必须共用这一个函数**。
     *
     * 崩溃根因（v3.1.0~v3.2.1 新闻页必现闪退）：原先去重走 `"$feedKey|$link"`（同源去重），
     * 而 UI key 用不带源前缀的 `guid`。中新网「要闻」与「即时」转发同一篇稿子时 URL 相同
     * → 两条都通过去重但 guid 相同 → 同一 List 重复 key → `Key was already used` 崩溃。
     * 现统一由 NewsDedupe 归一化，两层不可能再漂移。
     */
    fun identityKey(): String =
        com.notebook.dlam.literature.data.repository.NewsDedupe.normalizeLink(link)
            .ifBlank { "$feedKey|$title" }
}

/**
 * 一条「人民日报金句」。
 *
 * ## 为什么出处是必填字段
 *
 * 检索到一条出自官方知识库的考证（2026-03-23）明确指出：网络流传的“人民日报金句”
 * 存在大量伪造、移花接木与断章取义，例如“松柏之志，经霜犹茂”实为《世说新语》的
 * “松柏之**质**，经霜弥**茂**”且原意是自谦，被篡改误引；“钱财再好，也好不过生命”等
 * 系商业公众号拼凑鸡汤并 P 上报头。考证标准是：
 * **无法在官方渠道按日期版次找到原文的，均视为伪造。**
 *
 * 所以本模型把「日期 + 版次」设为必填，`verifyUrl` 尽量提供，让读者能自己回原文核对。
 * 收录范围限定为带版次的人民日报版面引文，不收网传无出处的“金句”。
 *
 * @param edition 版面号，如 “01版”“第05版”——这是可核验性的关键字段
 * @param article 所在文章或栏目名，如 “（社论）”“《长征赋》”
 */
data class GoldenQuote(
    val id: String,
    val text: String,
    val date: String,
    val edition: String,
    val article: String,
    val author: String,
    val topic: String,
    val verifyUrl: String,
) {
    /** “《人民日报》2024年09月27日第05版” */
    fun sourceLabel(): String {
        val sb = StringBuilder("《人民日报》")
        if (date.isNotBlank()) sb.append(date)
        if (edition.isNotBlank()) {
            sb.append(if (edition.startsWith("第") || edition.startsWith("0")) edition else "第$edition")
        }
        return sb.toString()
    }

    fun byline(): String = listOf(article, author).filter { it.isNotBlank() }.joinToString(" · ")
}
