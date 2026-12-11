package com.notebook.dlam.scan

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.google.android.gms.tasks.Task
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import com.moyun.ui.core.log.MoyunLog
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.coroutines.resume

/**
 * 中文文字识别封装（ML Kit 中文识别）。
 *
 * 组件缺失、初始化失败或识别出错时统一返回 [Result.Unavailable]，由界面提示降级方案，
 * 扫描、裁切与 PDF 输出不依赖该能力。
 */
object OcrEngine {

    private const val TAG = "ScanOcr"

    private val mutex = Mutex()

    /** 识别器创建开销较大，整次扫描期间复用；离开页面时由 [close] 释放。 */
    private var recognizer: TextRecognizer? = null

    sealed interface Result {
        data class Success(val text: String) : Result
        data class Unavailable(val reason: String) : Result
    }

    suspend fun recognize(bitmap: Bitmap): Result = mutex.withLock {
        runCatching {
            val client = recognizer ?: TextRecognition
                .getClient(ChineseTextRecognizerOptions.Builder().build())
                .also { recognizer = it }
            val image = InputImage.fromBitmap(bitmap, 0)
            val result = client.process(image).awaitTask()
            Result.Success(result.text)
        }.getOrElse { error ->
            MoyunLog.e(TAG, "文字识别失败", error)
            runCatching { recognizer?.close() }
            recognizer = null
            Result.Unavailable(error.message ?: error.javaClass.simpleName)
        }
    }

    /** 释放识别器；下一次识别会重新创建。 */
    fun close() {
        runCatching { recognizer?.close() }
        recognizer = null
    }

    /** 解码一页 PNG；失败返回 null。 */
    fun decodePng(png: ByteArray): Bitmap? = runCatching {
        BitmapFactory.decodeByteArray(png, 0, png.size)
    }.getOrNull()

    private suspend fun <T> Task<T>.awaitTask(): T = suspendCancellableCoroutine { continuation ->
        addOnSuccessListener { result -> continuation.resume(result) }
        addOnFailureListener { error -> continuation.resumeWith(kotlin.Result.failure(error)) }
    }
}
