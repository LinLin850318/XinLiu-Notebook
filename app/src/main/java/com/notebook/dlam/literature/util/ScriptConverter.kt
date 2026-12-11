package com.notebook.dlam.literature.util

import android.content.Context

/**
 * 简繁转换（离线、词典驱动）。
 *
 * 数据来自 OpenCC（Apache-2.0）的 `data/dictionary` 目录下 txt 词典，随包放在 `assets/script/`，
 * 许可证副本为 `assets/script/OPENCC-LICENSE.txt`。转换全程在本地完成，不联网、不上传文本。
 *
 * ## 词典方向是实测出来的，别按名字猜
 *
 * OpenCC 的 `ST*` 键为**简体**（用于简→繁），`TS*` 键为**繁体**（用于繁→简），
 * 与多数人直觉相反。实测证据（抽查真实行）：
 * - `STPhrases.txt`: `一丝不挂 -> 一絲不掛`
 * - `TSPhrases.txt` : `一目瞭然 -> 一目了然`
 *
 * 方向写反不会报错，只会安静地产出一堆混排字形，所以这里在加载后做一次方向自检
 * （见 [assertDirectionSane]），自检不过就禁用转换而不是将错就错。
 *
 * ## 算法
 *
 * 先对短语表做「最长匹配优先」的贪心，命不中再走单字表；值含多候选时取第一个。
 *
 * ## 精度边界（UI 必须标注「机器转换」的原因）
 *
 * - 简→繁存在一对多：`万 -> 萬/万`、`丑 -> 醜/丑`、`后 -> 後/后`、`乾 -> 乾/干/幹`。
 *   实测 `STCharacters` 有 276 处多候选、`STPhrases` 有 115 处，本实现一律取首候选；
 * - OpenCC 原生还要配合 `s2t.mp` 词频模型消歧，此处未引入该模型。
 *
 * 因此产出是**可读但不保证校勘准确**的转换结果，不可当作权威繁体版本使用。
 */
object ScriptConverter {

    private const val DIR = "script"
    private const val SEP = "\t"

    /** 短语键的最大匹配长度，限制贪心回溯范围（实测键最长十余字）。 */
    private const val MAX_PHRASE_LEN = 12

    private class Table(
        val phrase: Map<String, String>,
        val char: Map<Char, String>,
        val maxPhraseLen: Int,
    )

    @Volatile private var s2t: Table? = null
    @Volatile private var t2s: Table? = null

    /** 区分「尚未加载」与「加载失败」，避免每次转换都去读 assets。 */
    @Volatile private var attempted = false

    /**
     * 预加载词典。重复调用无副作用；失败不抛异常——转换退化为返回原文，
     * 宁可一直显示简体，也不能因为资源读取失败让 APP 崩溃。
     */
    fun preload(context: Context) {
        if (attempted) return
        synchronized(this) {
            if (attempted) return
            runCatching {
                val trad = build(context, "STPhrases.txt", "STCharacters.txt")
                val simp = build(context, "TSPhrases.txt", "TSCharacters.txt")
                // 方向自检：拿一个只可能是简体的字去试，转繁应变化、转对应不变
                if (assertDirectionSane(trad, simp)) {
                    s2t = trad
                    t2s = simp
                }
            }
            attempted = true
        }
    }

    /** 简体 → 繁体；词典不可用时原样返回。 */
    fun toTraditional(text: String): String = convert(text, s2t)

    /** 繁体 → 简体；词典不可用时原样返回。 */
    fun toSimplified(text: String): String = convert(text, t2s)

    /** 词典是否可用，UI 可据此隐藏「机器转换」标记。 */
    val available: Boolean get() = s2t != null && t2s != null

    private fun convert(text: String, table: Table?): String {
        if (text.isEmpty() || table == null) return text
        val out = StringBuilder(text.length + 16)
        var i = 0
        while (i < text.length) {
            // 必须同时拿到「替换值」和「消费长度」，否则短语命中后游标错位会重复输出
            val hit = matchPhrase(text, i, table)
            if (hit != null) {
                out.append(hit.value)
                i += hit.length
            } else {
                out.append(table.char[text[i]] ?: text[i])
                i++
            }
        }
        return out.toString()
    }

    private class Hit(val value: String, val length: Int)

    private fun matchPhrase(text: String, from: Int, table: Table): Hit? {
        val limit = minOf(table.maxPhraseLen, text.length - from)
        for (len in limit downTo 2) {
            val value = table.phrase[text.substring(from, from + len)]
            if (value != null) return Hit(value, len)
        }
        return null
    }

    /**
     * 方向自检：`東`（繁）经 t2s 应变为 `东`，经 s2t 应保持不变；
     * `东`（简）经 s2t 应变为 `東`。两条都成立才认为键侧方向没搞反。
     */
    private fun assertDirectionSane(trad: Table, simp: Table): Boolean {
        val t = trad.char['东']?.firstOrNull()
        val s = simp.char['東']?.firstOrNull()
        return t == '東' && s == '东'
    }

    private fun build(context: Context, phraseAsset: String, charAsset: String): Table {
        val phrase = HashMap<String, String>(60_000)
        var maxLen = 0
        context.assets.open("$DIR/$phraseAsset").bufferedReader().use { r ->
            r.forEachLine { line ->
                if (line.isEmpty() || line.startsWith("#")) return@forEachLine
                val parts = line.split(SEP)
                if (parts.size != 2) return@forEachLine
                val key = parts[0]
                if (key.isBlank()) return@forEachLine
                phrase[key] = firstCandidate(parts[1])
                if (key.length > maxLen) maxLen = key.length
            }
        }
        val char = HashMap<Char, String>(8_000)
        context.assets.open("$DIR/$charAsset").bufferedReader().use { r ->
            r.forEachLine { line ->
                if (line.isEmpty() || line.startsWith("#")) return@forEachLine
                val parts = line.split(SEP)
                if (parts.size != 2) return@forEachLine
                val key = parts[0]
                // 字表键必须是单字；出现多字键说明文件用错了，跳过以免污染字级映射
                if (key.length != 1) return@forEachLine
                char[key[0]] = firstCandidate(parts[1])
            }
        }
        check(phrase.isNotEmpty() && char.isNotEmpty()) { "词典解析为空：$phraseAsset / $charAsset" }
        return Table(phrase, char, minOf(maxLen, MAX_PHRASE_LEN))
    }

    /** 值可能写成「候选1 候选2」，取第一个候选。 */
    private fun firstCandidate(value: String): String {
        val sp = value.indexOf(' ')
        return if (sp < 0) value else value.substring(0, sp)
    }
}
