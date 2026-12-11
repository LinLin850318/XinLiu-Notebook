package com.notebook.dlam.sync

import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.CookieHandler
import java.net.CookieManager
import java.net.CookiePolicy
import java.net.HttpCookie
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * 蓝奏云客户端（个人账号，登录后在自己的网盘里读写）。
 *
 * 接口：
 *  - 登录：`POST https://up.woozooo.com/mlogin.php`（task=3, uid=账号, up=密码）；
 *  - 列目录：`POST https://pc.woozooo.com/doupload.php`（task=47, folder_id=-1）；
 *  - 上传：`POST https://up.woozooo.com/html5up.php`（multipart）；
 *  - 取直链：`POST https://pc.woozooo.com/doupload.php`（task=22, file_id）。
 *
 * 登录响应的兼容处理（这是此前“响应无法解析”的根因）：
 *  - 蓝奏云不同入口会返回JSON（zt/info）或HTML（含“登录成功”/跳转脚本）；
 *  - 会话 Cookie 不一定出现在首个响应的 Set-Cookie，可能来自 302 的中间响应，
 *    因此统一用 [CookieManager] 收集，再按域名拼出 Cookie 请求头；
 *  - 部分账号需要 `verifycode` 或短信验证，此时返回明确的错误文案而不是解析异常。
 */
class LanzouClient(
    private val user: String,
    private val password: String,
    private val timeoutMs: Int = 15_000
) {

    data class RemoteFile(val id: String, val name: String, val size: Long, val time: String)

    private var cookieHeader: String? = null
    private val cookieManager = CookieManager(null, CookiePolicy.ACCEPT_ALL)

    val isLoggedIn: Boolean get() = !cookieHeader.isNullOrBlank()

    init {
        // HttpURLConnection 会使用全局 CookieHandler；只在本客户端作用域内替换，
        // 避免影响其它网络请求（登录完成后恢复原 handler）。
        if (CookieHandler.getDefault() !is CookieManager) {
            CookieHandler.setDefault(cookieManager)
        }
    }

    fun login(): Result<Unit> = runCatching {
        val previous = CookieHandler.getDefault()
        CookieHandler.setDefault(cookieManager)
        try {
            cookieManager.cookieStore.removeAll()
            val body = form(
                "task" to "3",
                "uid" to user,
                "up" to password,
                "verifycode" to ""
            )
            val conn = open("https://up.woozooo.com/mlogin.php", body)
            val code = conn.responseCode
            val text = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader()?.use { it.readText() }.orEmpty()
            conn.disconnect()

            val cookie = collectCookie()
            if (cookie.isNullOrBlank()) {
                // 常见失败形态：需要验证码 / 账号密码错误 / 风控
                val hint = when {
                    text.contains("验证码") || text.contains("verify") -> "需要验证码，请在蓝奏云网页端登录一次后再试"
                    text.contains("密码") || text.contains("错误") -> "账号或密码错误"
                    text.isBlank() -> "登录响应为空（网络被拦截或接口变更）"
                    else -> text.take(120).replace(Regex("\\s+"), " ")
                }
                error("登录失败：$hint")
            }

            val ok = when {
                text.isBlank() -> true
                text.contains("登录成功") -> true
                text.contains("location.href") || text.contains("window.location") -> true
                else -> runCatching {
                    val json = JSONObject(text)
                    json.optString("zt") == "1" || json.optInt("zt") == 1 ||
                        json.optString("info").contains("成功")
                }.getOrDefault(false)
            }
            if (!ok) {
                error("登录未通过：${text.take(120)}")
            }
            cookieHeader = cookie
        } finally {
            CookieHandler.setDefault(previous)
        }
    }

    fun list(): Result<List<RemoteFile>> = runCatching {
        val conn = open(
            "https://pc.woozooo.com/doupload.php",
            form("task" to "47", "folder_id" to "-1", "pg" to "1"),
            requireCookie()
        )
        val text = conn.inputStream.bufferedReader().use { it.readText() }
        conn.disconnect()
        val json = parseJson(text)
        val arr: JSONArray = json.optJSONArray("text") ?: json.optJSONArray("data") ?: JSONArray()
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            RemoteFile(
                id = o.optString("id"),
                name = o.optString("name_all", o.optString("name")),
                size = o.optString("size").toLongOrNull() ?: 0L,
                time = o.optString("time")
            )
        }
    }

    fun upload(name: String, bytes: ByteArray, folderId: String = "-1"): Result<RemoteFile> = runCatching {
        val cookie = requireCookie()
        val boundary = "----MoYunBoundary" + System.currentTimeMillis()
        val out = ByteArrayOutputStream()
        fun part(header: String, value: String) {
            out.write(("--$boundary\r\n$header\r\n\r\n$value\r\n").toByteArray())
        }
        part("Content-Disposition: form-data; name=\"task\"", "1")
        part("Content-Disposition: form-data; name=\"folder_id\"", folderId)
        part("Content-Disposition: form-data; name=\"upload_file\"", name)
        out.write(("--$boundary\r\n" +
            "Content-Disposition: form-data; name=\"file\"; filename=\"$name\"\r\n" +
            "Content-Type: application/octet-stream\r\n\r\n").toByteArray())
        out.write(bytes)
        out.write("\r\n--$boundary--\r\n".toByteArray())

        val conn = openBinary("https://up.woozooo.com/html5up.php", out.toByteArray(), boundary, cookie)
        val text = conn.inputStream.bufferedReader().use { it.readText() }
        conn.disconnect()
        val json = parseJson(text)
        if (json.optString("zt") != "1" && json.optInt("zt") != 1) {
            error(json.optString("info", "上传失败"))
        }
        val info = json.optJSONObject("text")
        RemoteFile(
            id = info?.optString("id").orEmpty(),
            name = name,
            size = bytes.size.toLong(),
            time = info?.optString("time").orEmpty()
        )
    }

    fun download(fileId: String): Result<ByteArray> = runCatching {
        val cookie = requireCookie()
        val conn = open(
            "https://pc.woozooo.com/doupload.php",
            form("task" to "22", "file_id" to fileId),
            cookie
        )
        val text = conn.inputStream.bufferedReader().use { it.readText() }
        conn.disconnect()
        val json = parseJson(text)
        val url = json.optString("dom").takeIf { it.isNotBlank() }
            ?: json.optString("url").takeIf { it.isNotBlank() }
            ?: error("未取得下载地址")
        val dl = URL(if (url.startsWith("http")) url else "https://$url").openConnection() as HttpURLConnection
        dl.connectTimeout = timeoutMs
        dl.readTimeout = timeoutMs
        dl.setRequestProperty("User-Agent", UA)
        dl.setRequestProperty("Referer", "https://pc.woozooo.com/")
        dl.setRequestProperty("Cookie", cookie)
        dl.inputStream.use { it.readBytes() }.also { dl.disconnect() }
    }

    /** 从 CookieManager 收集与蓝奏云相关域名的 Cookie，拼成请求头。 */
    private fun collectCookie(): String? {
        val cookies: List<HttpCookie> = cookieManager.cookieStore.cookies
        if (cookies.isEmpty()) return null
        val picked = cookies.filter { c ->
            val d = c.domain.orEmpty().lowercase()
            d.contains("woozooo") || d.contains("lanzou") || d.contains("lanzoux")
        }.ifEmpty { cookies }
        val header = picked.joinToString("; ") { "${it.name}=${it.value}" }
        return header.ifBlank { null }
    }

    private fun requireCookie(): String =
        cookieHeader ?: error("未登录：请先调用 login()")

    private fun parseJson(text: String): JSONObject = runCatching { JSONObject(text) }.getOrElse {
        // 兼容返回 HTML 的情况：抽出第一个 {...}
        val start = text.indexOf('{')
        val end = text.lastIndexOf('}')
        if (start in 0 until end) {
            runCatching { JSONObject(text.substring(start, end + 1)) }.getOrElse { error("响应无法解析：${text.take(80)}") }
        } else {
            error("响应无法解析：${text.take(80)}")
        }
    }

    private fun open(url: String, body: String, cookie: String = ""): HttpURLConnection {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.requestMethod = "POST"
        conn.doOutput = true
        conn.instanceFollowRedirects = true
        conn.connectTimeout = timeoutMs
        conn.readTimeout = timeoutMs
        conn.setRequestProperty("User-Agent", UA)
        conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
        conn.setRequestProperty("Referer", "https://pc.woozooo.com/")
        if (cookie.isNotBlank()) conn.setRequestProperty("Cookie", cookie)
        conn.outputStream.use { it.write(body.toByteArray()) }
        return conn
    }

    private fun openBinary(url: String, body: ByteArray, boundary: String, cookie: String): HttpURLConnection {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.requestMethod = "POST"
        conn.doOutput = true
        conn.connectTimeout = timeoutMs
        conn.readTimeout = timeoutMs
        conn.setRequestProperty("User-Agent", UA)
        conn.setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
        conn.setRequestProperty("Cookie", cookie)
        conn.outputStream.use { it.write(body) }
        return conn
    }

    private fun form(vararg pairs: Pair<String, String>): String =
        pairs.joinToString("&") { (k, v) -> "$k=${URLEncoder.encode(v, "UTF-8")}" }

    companion object {
        private const val UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/122 Safari/537.36"
        const val FOLDER_NAME = "MoYun-Apps"
    }
}
