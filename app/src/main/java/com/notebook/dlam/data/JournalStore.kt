package com.notebook.dlam.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID

/**
 * 手记：按「工作 / 学习 / 生活」记录每天做了什么、花了多少时间。
 *
 * 与笔记、待办、专注互补：笔记是内容，待办是计划，专注是计时；
 * 手记回答「今天实际投入在哪」，并按周汇总，供复盘使用。
 * 数据存应用私有目录，导出/同步由云同步模块统一处理。
 */
data class JournalEntry(
    val id: String,
    val createdAt: Long,
    val kind: String,
    val title: String,
    val content: String,
    val minutes: Int
)

object JournalStore {

    private const val PREFS = "moyun_journal"
    private const val KEY = "entries"

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun all(ctx: Context): List<JournalEntry> = runCatching {
        val raw = prefs(ctx).getString(KEY, "[]") ?: "[]"
        val array = JSONArray(raw)
        (0 until array.length()).mapNotNull { i ->
            val o = array.optJSONObject(i) ?: return@mapNotNull null
            JournalEntry(
                id = o.optString("id"),
                createdAt = o.optLong("ts"),
                kind = o.optString("kind", "工作"),
                title = o.optString("title"),
                content = o.optString("content"),
                minutes = o.optInt("minutes")
            )
        }.sortedByDescending { it.createdAt }
    }.getOrDefault(emptyList())

    private fun save(ctx: Context, list: List<JournalEntry>) {
        val array = JSONArray()
        list.forEach { e ->
            array.put(JSONObject().apply {
                put("id", e.id)
                put("ts", e.createdAt)
                put("kind", e.kind)
                put("title", e.title)
                put("content", e.content)
                put("minutes", e.minutes)
            })
        }
        prefs(ctx).edit().putString(KEY, array.toString()).apply()
    }

    fun add(ctx: Context, kind: String, title: String, content: String, minutes: Int): JournalEntry {
        val entry = JournalEntry(
            id = UUID.randomUUID().toString(),
            createdAt = System.currentTimeMillis(),
            kind = kind,
            title = title.trim().ifBlank { "未命名记录" },
            content = content.trim(),
            minutes = minutes.coerceIn(0, 24 * 60)
        )
        save(ctx, listOf(entry) + all(ctx))
        return entry
    }

    fun remove(ctx: Context, id: String) {
        save(ctx, all(ctx).filterNot { it.id == id })
    }

    fun entriesOn(ctx: Context, dayMillis: Long): List<JournalEntry> {
        val start = startOfDay(dayMillis)
        val end = start + 24 * 60 * 60 * 1000L
        return all(ctx).filter { it.createdAt in start until end }
    }

    /** 最近 [days] 天每天的总分钟数（按日期 yyyy-MM-dd 聚合，顺序从早到晚）。 */
    fun dailyMinutes(ctx: Context, days: Int = 7): List<Pair<String, Int>> {
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
        val entries = all(ctx)
        val today = startOfDay(System.currentTimeMillis())
        return (days - 1 downTo 0).map { offset ->
            val day = today - offset * 24L * 60 * 60 * 1000
            val key = fmt.format(Date(day))
            val minutes = entries.filter { startOfDay(it.createdAt) == day }.sumOf { it.minutes }
            key to minutes
        }
    }

    /** 按类别统计最近 [days] 天投入。 */
    fun kindMinutes(ctx: Context, days: Int = 7): Map<String, Int> {
        val since = startOfDay(System.currentTimeMillis()) - (days - 1) * 24L * 60 * 60 * 1000
        return all(ctx).filter { it.createdAt >= since }.groupingBy { it.kind }.fold(0) { acc, e -> acc + e.minutes }
    }

    fun startOfDay(millis: Long): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = millis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }
}
