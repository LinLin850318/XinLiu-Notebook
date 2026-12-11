package com.notebook.dlam.literature.data.source

import android.content.Context
import com.notebook.dlam.literature.data.model.GoldenQuote
import com.notebook.dlam.literature.util.arrayOrEmpty
import com.notebook.dlam.literature.util.objAt
import com.notebook.dlam.literature.util.str
import org.json.JSONObject
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicReference

/**
 * 金句语料读取与合并。
 *
 * 三级来源，逐级降级，任何一级出问题都不会空白：
 * 1. 在线源（[QuoteRemote]，`MoYun-UpdateService/data/quotes.json`，可随维护侧持续增补）
 * 2. 上次成功同步的本地缓存
 * 3. 内置 `assets/quotes.json`（保底，装机即可用）
 *
 * 收录标准对所有来源一致：**必须同时有日期与版面号**。没有版次的条目直接丢弃——
 * 检索到的一份官方考证明确指出，网传“人民日报金句”存在大量伪造与移花接木，
 * 判定标准是「无法在官方渠道按日期版次找到原文的，均视为伪造」。
 * 宁可少收，也不把无出处的句子混进来。
 */
object QuoteFeed {

    private const val ASSET = "quotes.json"

    @Volatile
    private var bundled: List<GoldenQuote>? = null

    private val merged = AtomicReference<List<GoldenQuote>>(emptyList())

    /** 内置语料（同步，装机即可用）。 */
    fun load(context: Context): List<GoldenQuote> {
        bundled?.let { return it }
        val list = runCatching {
            val raw = context.assets.open(ASSET).bufferedReader().use { it.readText() }
            parseQuotesJson(raw)
        }.getOrDefault(emptyList())
        bundled = list
        merged.set(list)
        return list
    }

    /** 当前生效的合并结果（UI 首帧可直接用，避免闪空）。 */
    fun current(): List<GoldenQuote> = merged.get()

    /**
     * 与在线源合并。
     *
     * @return 合并后的完整列表（按文本归一化去重，内置条目优先保留以维持既有 id/收藏关系）
     */
    suspend fun loadMerged(context: Context): QuoteRemote.SyncResult {
        val base = load(context)
        val sync = QuoteRemote.sync(context)
        if (sync.quotes.isEmpty()) {
            merged.set(base)
            return sync.copy(quotes = base)
        }
        val out = merge(base, sync.quotes)
        merged.set(out)
        return sync.copy(quotes = out)
    }

    /** 内置优先：已有条目保留原 id，在线新增条目追加。 */
    internal fun merge(base: List<GoldenQuote>, incoming: List<GoldenQuote>): List<GoldenQuote> {
        val seen = HashSet<String>(base.size + incoming.size)
        val out = ArrayList<GoldenQuote>(base.size + incoming.size)
        for (q in base) if (seen.add(normalize(q.text))) out += q
        for (q in incoming) if (seen.add(normalize(q.text))) out += q
        return out
    }

    /** 当日一句：按日期取模，同一天所有设备看到同一句。 */
    fun ofDay(all: List<GoldenQuote>, epochDay: Long): GoldenQuote? {
        if (all.isEmpty()) return null
        val idx = (((epochDay % all.size) + all.size) % all.size).toInt()
        return all[idx]
    }

    fun topics(all: List<GoldenQuote>): List<String> =
        all.map { it.topic }.filter { it.isNotBlank() }.distinct().sorted()

    // ---------------------------------------------------------------- 解析

    /** 解析 `{quotes:[...]}`；缺少日期或版面的条目丢弃。 */
    fun parseQuotesJson(raw: String): List<GoldenQuote> {
        val text = raw.trim()
        if (text.isEmpty()) return emptyList()
        val root = runCatching { JSONObject(text) }.getOrNull() ?: return emptyList()
        val arr = root.arrayOrEmpty("quotes")
        return (0 until arr.length()).mapNotNull { i -> arr.objAt(i)?.let(::toQuote) }
    }

    private fun toQuote(o: JSONObject): GoldenQuote? {
        val text = o.str("text").trim()
        val date = o.str("date").trim()
        val edition = o.str("edition").trim()
        // 收录硬标准：日期 + 版面缺一不可
        if (text.isEmpty() || date.isEmpty() || edition.isEmpty()) return null
        val id = o.str("id").trim().ifEmpty { "q-" + shortHash(text) }
        return GoldenQuote(
            id = id,
            text = text,
            date = date,
            edition = edition,
            article = o.str("article").trim(),
            author = o.str("author").trim(),
            topic = o.str("topic").trim().ifEmpty { "综合" },
            verifyUrl = o.str("sourceUrl").trim(),
        )
    }

    /** 缓存写盘用：与在线源同一契约，便于下次启动直接复用。 */
    internal fun encodeForCache(list: List<GoldenQuote>): String {
        val sb = StringBuilder(list.size * 220)
        sb.append("{\"count\":").append(list.size).append(",\"quotes\":[")
        list.forEachIndexed { i, q ->
            if (i > 0) sb.append(',')
            sb.append('{')
            sb.append("\"id\":\"").append(esc(q.id)).append("\",")
            sb.append("\"text\":\"").append(esc(q.text)).append("\",")
            sb.append("\"date\":\"").append(esc(q.date)).append("\",")
            sb.append("\"edition\":\"").append(esc(q.edition)).append("\",")
            sb.append("\"article\":\"").append(esc(q.article)).append("\",")
            sb.append("\"author\":\"").append(esc(q.author)).append("\",")
            sb.append("\"topic\":\"").append(esc(q.topic)).append("\",")
            sb.append("\"sourceUrl\":\"").append(esc(q.verifyUrl)).append("\"")
            sb.append('}')
        }
        sb.append("]}")
        return sb.toString()
    }

    private fun esc(s: String): String = s
        .replace("\\", "\\\\").replace("\"", "\\\"")
        .replace("\n", "\\n").replace("\r", "\\r")

    /** 去重键：去掉空白与中英标点，避免「同一句、排版不同」被当成两条。 */
    private fun normalize(text: String): String =
        text.replace(Regex("[\\s，。、；：“”‘’\"'（）()【】\\[\\]——…·,.!?！？]"), "")

    private fun shortHash(text: String): String =
        MessageDigest.getInstance("SHA-256").digest(text.toByteArray())
            .take(6).joinToString("") { "%02x".format(it) }
}