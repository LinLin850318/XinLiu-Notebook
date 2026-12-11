package com.notebook.dlam.literature.data.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * 统一 HTTP 客户端（数据层唯一出网入口）。
 *
 * 只依赖 OkHttp，不引入 Retrofit / Moshi / 反射序列化：
 * 各检索源的响应直接在编排层用 [org.json] 解析，规避 R8 与 Kotlin 反射的兼容性问题。
 */
object Http {

    const val USER_AGENT = "MoYunLiterature/3.0 (Android; mailto:moyun@example.com)"

    val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    suspend fun getText(
        url: String,
        headers: Map<String, String> = emptyMap()
    ): String = withContext(Dispatchers.IO) {
        val builder = Request.Builder().url(url).header("User-Agent", USER_AGENT)
        headers.forEach { (k, v) -> builder.header(k, v) }
        client.newCall(builder.build()).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("HTTP ${resp.code} ${resp.message}")
            }
            resp.body?.string() ?: throw IllegalStateException("空响应")
        }
    }

    suspend fun getBytes(
        url: String,
        headers: Map<String, String> = emptyMap()
    ): ByteArray = withContext(Dispatchers.IO) {
        val builder = Request.Builder().url(url).header("User-Agent", USER_AGENT)
        headers.forEach { (k, v) -> builder.header(k, v) }
        client.newCall(builder.build()).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("HTTP ${resp.code} ${resp.message}")
            }
            resp.body?.bytes() ?: throw IllegalStateException("空响应")
        }
    }
}
