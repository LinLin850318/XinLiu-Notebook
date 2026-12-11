package com.notebook.dlam.literature.data.source

import android.content.Context
import com.notebook.dlam.literature.data.model.GoldenQuote
import com.notebook.dlam.literature.data.remote.Http
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File

/**
 * 金句在线源。
 *
 * ## 为什么需要它
 *
 * 内置 `assets/quotes.json` 是静态的，装机后不会变。而「人民日报金句」本质是持续更新的
 * 语料集合，写死在 APK 里等于让内容随版本冻结。这里改为：
 *
 * 1. 仓库内 `MoYun-UpdateService/data/quotes.json` 作为**唯一在线源**，由检索汇编持续追加；
 * 2. APP 启动/进入金句页时拉取，与内置语料**按文本归一化去重合并**；
 * 3. 拉取失败 → 用上次成功缓存的副本；再失败 → 用内置语料。三级降级，任何一级都不空屏。
 *
 * ## 为什么不直接抓人民网页面
 *
 * 实测 `paper.people.com.cn` 直接 HTTP 请求返回的是跳转壳（263 字节），
 * RSS 又停在 2025-06-05，端上实时抓取拿不到正文。与其在手机上做脆弱的 HTML 抓取，
 * 不如把抓取放在维护侧（可人工核对日期与版次），端上只消费结构化 JSON —— 这样
 * **每条金句都能保证带日期与版面**，而不是解析出一堆无出处的文本。
 *
 * ## 数据契约
 *
 * ```json
 * { "count": 50, "quotes": [ { "id","text","date","edition","article","author","topic","sourceUrl" } ] }
 * ```
 * `date` 与 `edition` 是**必填**：缺少任一的条目在解析时丢弃，与内置语料同一标准。
 */
object QuoteRemote {

    /** Gitee API（返回 base64 content，公开仓库无需令牌，稳定性好于 raw）。 */
    private const val API_URL =
        "https://gitee.com/api/v5/repos/Xie-2010/MoYun-UpdateService/contents/data/quotes.json"

    /** 兜底：raw 直链（个别网络下 API 被限流时可用）。 */
    private const val RAW_URL =
        "https://gitee.com/Xie-2010/MoYun-UpdateService/raw/master/data/quotes.json"

    private const val CACHE_FILE = "quotes_online.json"

    /** 一次在线同步的结果，供 UI 如实展示来源。 */
    data class SyncResult(
        val quotes: List<GoldenQuote>,
        val from: Source,
        val error: String? = null,
    ) {
        enum class Source { NETWORK, CACHE, NONE }
    }

    /**
     * 拉取在线语料；失败时依次回退缓存与空列表（调用方再回退内置 assets）。
     *
     * 不抛异常：金句是增值栏目，网络问题不该连带整页失败。
     */
    suspend fun sync(context: Context): SyncResult {
        val cache = File(context.filesDir, CACHE_FILE)

        // 1) 网络
        runCatching {
            val quotes = fetchRemote()
            if (quotes.isNotEmpty()) {
                withContext(Dispatchers.IO) { runCatching { cache.writeText(QuoteFeed.encodeForCache(quotes)) } }
                return SyncResult(quotes, SyncResult.Source.NETWORK)
            }
        }.onFailure { lastError = it.message?.take(80) }

        // 2) 上次成功的缓存
        val cached = withContext(Dispatchers.IO) {
            runCatching { cache.takeIf { it.isFile }?.readText() }.getOrNull()
        }?.let { runCatching { QuoteFeed.parseQuotesJson(it) }.getOrNull() }.orEmpty()
        if (cached.isNotEmpty()) {
            return SyncResult(cached, SyncResult.Source.CACHE, lastError)
        }

        // 3) 交给调用方回退内置 assets
        return SyncResult(emptyList(), SyncResult.Source.NONE, lastError)
    }

    @Volatile
    private var lastError: String? = null

    private suspend fun fetchRemote(): List<GoldenQuote> {
        // API 优先
        runCatching {
            val body = Http.getText(API_URL)
            val obj = JSONObject(body)
            val b64 = obj.optString("content", "")
            if (b64.isNotBlank()) {
                val json = String(android.util.Base64.decode(b64, android.util.Base64.DEFAULT), Charsets.UTF_8)
                return QuoteFeed.parseQuotesJson(json)
            }
        }
        // raw 兜底
        val raw = Http.getText(RAW_URL)
        return QuoteFeed.parseQuotesJson(raw)
    }
}