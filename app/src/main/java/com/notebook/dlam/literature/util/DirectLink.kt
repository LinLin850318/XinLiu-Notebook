package com.notebook.dlam.literature.util

import com.notebook.dlam.literature.data.remote.Http
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URL
import java.util.concurrent.TimeUnit

/**
 * 更新包直链解析：跟随 3xx 跳转拿到最终 CDN 地址（不跳浏览器、不交给系统下载器）。
 *
 * Gitee Releases 的 `releases/download/...` 链接会 302 到附件对象地址；
 * 这里用「Range: bytes=0-0 + 不自动跟随跳转」的 GET 探测，只读响应头，不消费安装包流量。
 */
object DirectLink {

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
            .build()
    }

    private const val MAX_REDIRECTS = 8

    /** 返回最终可下载地址；解析失败时回退原始地址（下载链路本身也支持跳转）。 */
    fun resolve(url: String): String {
        if (url.isBlank()) return url
        return runCatching {
            var current = url
            var redirects = 0
            while (redirects < MAX_REDIRECTS) {
                val request = Request.Builder()
                    .url(current)
                    .header("User-Agent", Http.USER_AGENT)
                    .header("Range", "bytes=0-0")
                    .get()
                    .build()
                var next: String? = null
                client.newCall(request).execute().use { response ->
                    if (response.code in 300..399) {
                        val location = response.header("Location")
                        if (!location.isNullOrBlank()) {
                            next = if (location.startsWith("http", ignoreCase = true)) {
                                location
                            } else {
                                URL(URL(current), location).toString()
                            }
                        }
                    }
                }
                val redirectTo = next ?: return current
                current = redirectTo
                redirects++
            }
            current
        }.getOrDefault(url)
    }
}
