package com.notebook.dlam.literature.data.repository

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.notebook.dlam.literature.data.remote.Http
import com.notebook.dlam.literature.util.NetworkResult
import com.moyun.ui.core.log.MoyunLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File

/**
 * PDF 下载器：把远程 PDF 落到应用私有目录 `filesDir/pdfs`，
 * 供系统 [android.graphics.pdf.PdfRenderer] 本地渲染（规避 CORS / 重定向 / 403）。
 */
object PdfDownloader {

    private const val TAG = "PdfDownloader"

    fun pdfDir(context: Context): File =
        File(context.filesDir, "pdfs").also { if (!it.exists()) it.mkdirs() }

    fun cacheFile(context: Context, url: String): File =
        File(pdfDir(context), "${url.hashCode()}.pdf")

    fun findDownloaded(context: Context, url: String): File? =
        cacheFile(context, url).takeIf { it.exists() && it.length() > 1024 }

    /**
     * 下载 PDF。
     * @param onProgress 0..100（总长度未知时回调 -1）
     */
    suspend fun download(
        context: Context,
        url: String,
        onProgress: (Int) -> Unit = {}
    ): NetworkResult<File> = withContext(Dispatchers.IO) {
        runCatching {
            MoyunLog.i(TAG, "开始下载 PDF：$url")
            findDownloaded(context, url)?.let {
                MoyunLog.i(TAG, "命中已下载缓存：${it.name} (${it.length()} B)")
                return@runCatching it
            }

            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 Chrome/124.0 Mobile Safari/537.36")
                .header("Accept", "application/pdf,*/*")
                .build()

            Http.client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IllegalStateException("HTTP ${response.code} ${response.message}")
                }
                val body = response.body ?: throw IllegalStateException("空响应")
                val contentType = response.header("Content-Type").orEmpty()
                if (contentType.contains("text/html", true)) {
                    throw IllegalStateException("该链接返回 HTML 页面，不是可直接下载的 PDF")
                }
                val dir = pdfDir(context)
                val target = File(dir, "${url.hashCode()}.pdf")
                val tmp = File(dir, "${url.hashCode()}.part")
                val total = body.contentLength()
                var downloaded = 0L
                tmp.outputStream().use { output ->
                    body.byteStream().use { input ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            if (total > 0) {
                                onProgress(((downloaded * 100) / total).toInt())
                            } else {
                                onProgress(-1)
                            }
                        }
                    }
                }
                if (tmp.length() < 1024) {
                    tmp.delete()
                    throw IllegalStateException("文件过小（${tmp.length()} B），可能不是有效 PDF")
                }
                if (target.exists()) target.delete()
                if (!tmp.renameTo(target)) {
                    tmp.copyTo(target, overwrite = true)
                    tmp.delete()
                }
                MoyunLog.i(TAG, "PDF 下载完成：${target.name} (${target.length()} B)")
                onProgress(100)
                target
            }
        }.fold(
            onSuccess = { NetworkResult.Success(it) },
            onFailure = {
                MoyunLog.e(TAG, "PDF 下载失败：$url", it)
                NetworkResult.Error("PDF 下载失败：${it.message ?: "未知错误"}")
            }
        )
    }

    /** 用系统应用打开本地 PDF（阅读器无法渲染 PDF 时的兜底） */
    fun openWithSystem(context: Context, file: File): Result<Unit> = runCatching {
        val uri: Uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.moyun.fileprovider",
            file
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/pdf")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    /** 清空 PDF 缓存 */
    fun clearCache(context: Context) {
        runCatching { pdfDir(context).deleteRecursively() }
        MoyunLog.i(TAG, "PDF 缓存已清空")
    }

    /** 缓存占用字节数 */
    fun cacheSize(context: Context): Long =
        runCatching { pdfDir(context).listFiles()?.sumOf { it.length() } ?: 0L }.getOrDefault(0L)
}
