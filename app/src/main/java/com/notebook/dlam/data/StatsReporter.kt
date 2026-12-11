package com.notebook.dlam.data

import android.content.Context
import android.os.Build
import android.provider.Settings
import com.moyun.ui.core.log.MoyunLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

/**
 * 墨云统一统计上报（与实况通知 NoticeFlow 共用同一统计服务器）。
 * 与墨云工具箱一致：静默上报、失败不影响主流程、3 秒防抖、设备标识 ANDROID_ID。
 */
object StatsReporter {
    /** 总开关：暂时关闭实况通知统计上报，改为 true 即可恢复。 */
    private const val NOTICE_FLOW_STATS_ENABLED = false

    private const val URL_STATS = "https://skcts.top/noticeflow-api/v1/stats/noticeflow"
    private const val PREFS = "moyun_stats"
    private const val KEY_DEVICE_ID = "device_id"
    private const val KEY_LAST = "last_report_at"
    private const val DEBOUNCE_MS = 3_000L

    @Volatile private var reporting = false

    fun reportIfNeeded(context: Context, versionName: String, edition: String) {
        if (!NOTICE_FLOW_STATS_ENABLED) return
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        if (now - prefs.getLong(KEY_LAST, 0L) < DEBOUNCE_MS || reporting) return
        reporting = true
        prefs.edit().putLong(KEY_LAST, now).apply()
        val deviceId = prefs.getString(KEY_DEVICE_ID, null) ?: run {
            val androidId = runCatching {
                Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
            }.getOrNull()
            val id = androidId?.takeIf { it.isNotBlank() && it != "9774d56d682e549c" }
                ?: java.util.UUID.randomUUID().toString()
            prefs.edit().putString(KEY_DEVICE_ID, id).apply()
            id
        }
        CoroutineScope(Dispatchers.IO).launch {
            runCatching { post(context, deviceId, versionName, edition) }
                .onSuccess { if (it) MoyunLog.d("Stats", "统计上报成功") }
            reporting = false
        }
    }

    private fun post(context: Context, deviceId: String, versionName: String, edition: String): Boolean {
        val conn = (URL(URL_STATS).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 8_000
            readTimeout = 8_000
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("User-Agent", "MoyunApp/$versionName")
            doOutput = true
        }
        val brand = Build.BRAND?.takeIf { it.isNotBlank() } ?: Build.MANUFACTURER.orEmpty()
        val body = JSONObject().apply {
            put("device_id", deviceId)
            put("phone", brand)
            put("brand", brand)
            put("model", Build.MODEL.orEmpty())
            put("android_version", Build.VERSION.RELEASE.orEmpty().ifBlank { "API${Build.VERSION.SDK_INT}" })
            put("ver", "${versionName}_$edition")
            put("edition", edition)
            put("app", context.packageName)
        }
        OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(body.toString()) }
        if (conn.responseCode !in 200..299) return false
        val text = conn.inputStream.bufferedReader().use { it.readText() }
        return JSONObject(text).optBoolean("ok", false)
    }
}