package com.notebook.dlam.literature.util

import com.notebook.dlam.literature.data.remote.Http
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import java.net.URLEncoder
import java.util.Locale

/**
 * 短文本在线翻译。
 *
 * ## 范围是有意限定的
 *
 * 只做「学术摘要」与「金句」级别的短文本翻译。**不做**：
 * - 147MB 中文语料全文翻译（端侧无能力，成本也不可行）；
 * - 外文新闻正文翻译（那是对他人版权作品的再分发，翻译不改变这一性质）。
 *
 * ## 默认端点与限额
 *
 * 默认用 MyMemory：实测从本环境可通（`en|fr` 返回 200 与 `bonjour`），
 * 而 `translate.googleapis.com` 超时不通、LibreTranslate 返回 403。
 * 匿名使用有单次长度与每日配额限制，所以这里限制单次请求长度并分片，
 * 且失败一律降级为「返回原文 + 标记未翻译」，绝不因为翻译服务挂了就白屏。
 *
 * 用户可在设置里换成自建端点（占位符 `{q}` / `{source}` / `{target}`），
 * 避免依赖第三方配额。
 *
 * ## 结果必须标注
 *
 * 译文来源靠 [Translation.origin] 区分，UI 对 [Translation.Source.MACHINE] 强制显示「机器翻译」标记。
 */
object TranslateClient {

    private const val DEFAULT_ENDPOINT = "https://api.mymemory.translated.net/get?q={q}&langpair={source}|{target}"

    /** MyMemory 匿名单次建议上限，留点余量。 */
    private const val CHUNK_CHARS = 450

    /** 内存缓存条目上限，超出按插入序逐出。 */
    private const val CACHE_MAX = 500

    enum class Origin { NONE, MACHINE, CACHE, FAILED }

    data class Translation(val text: String, val origin: Origin) {
        val isMachineTranslated: Boolean get() = origin == Origin.MACHINE || origin == Origin.CACHE
        val translated: Boolean get() = origin != Origin.NONE && origin != Origin.FAILED
    }

    private val cache = LinkedHashMap<String, String>(16, 0.75f, false)
    private val mutex = Mutex()

    /** 目标语言：中文（简/繁）之外才需要翻译。 */
    fun needsTranslation(lang: AppLanguage): Boolean =
        lang == AppLanguage.ENGLISH || lang == AppLanguage.FRENCH

    private fun targetOf(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "en"
        AppLanguage.FRENCH -> "fr"
        else -> "en"
    }

    /** 中文界面文本 → 外语。 */
    suspend fun translate(text: String, lang: AppLanguage, endpoint: String = DEFAULT_ENDPOINT): Translation {
        val src = text.trim()
        if (src.isEmpty() || !needsTranslation(lang)) return Translation(text, Origin.NONE)

        val key = "${targetOf(lang)}|$src"
        mutex.withLock { cache[key] }?.let { return Translation(it, Origin.CACHE) }

        val pieces = split(src)
        val out = StringBuilder(src.length + 32)
        for (piece in pieces) {
            val done = request(piece, targetOf(lang), endpoint)
            if (done == null) {
                // 任一分片失败就整体回退原文：只翻译半截比不翻译更容易误导读者
                return Translation(src, Origin.FAILED)
            }
            if (out.isNotEmpty()) out.append(' ')
            out.append(done)
        }
        val result = out.toString()
        mutex.withLock {
            if (cache.size >= CACHE_MAX) cache.keys.take(cache.size - CACHE_MAX + 1).forEach { cache.remove(it) }
            cache[key] = result
        }
        return Translation(result, Origin.MACHINE)
    }

    private fun split(text: String): List<String> {
        if (text.length <= CHUNK_CHARS) return listOf(text)
        val out = ArrayList<String>()
        var rest = text
        while (rest.length > CHUNK_CHARS) {
            // 优先在句末断开，退而求其次在逗号断开，最后硬切
            val window = rest.substring(0, CHUNK_CHARS)
            val cut = maxOf(window.lastIndexOf('。'), maxOf(window.lastIndexOf('！'), maxOf(window.lastIndexOf('？'), window.lastIndexOf('，'))))
            val len = if (cut > CHUNK_CHARS / 3) cut + 1 else CHUNK_CHARS
            out += rest.substring(0, len)
            rest = rest.substring(len)
        }
        if (rest.isNotBlank()) out += rest
        return out
    }

    private suspend fun request(chunk: String, target: String, endpoint: String): String? = runCatching {
        val url = endpoint
            .replace("{q}", URLEncoder.encode(chunk, "UTF-8"))
            .replace("{source}", sourceLang())
            .replace("{target}", target)
        val body = Http.getText(url)
        val obj = JSONObject(body)
        obj.optJSONObject("responseData")?.optString("translatedText")?.trim()?.takeIf { it.isNotEmpty() }
    }.getOrNull()

    /** 源语言取设备语种，让英文界面下把中文摘要译回母语时也能用。 */
    private fun sourceLang(): String {
        val locale = Locale.getDefault().language
        return if (locale.equals("zh", true)) "zh-CN" else locale
    }
}
