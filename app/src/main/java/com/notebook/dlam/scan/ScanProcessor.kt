package com.notebook.dlam.scan

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.pdf.PdfDocument
import android.media.ExifInterface
import com.moyun.ui.core.log.MoyunLog
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.max
import kotlin.math.min

/**
 * 文档扫描图像处理（无第三方依赖，纯 android.graphics）。
 *
 * 流程：解码 → 边界裁切 → 黑白二值化或彩色增强 → PNG；多页可合成 A4 PDF。
 * 透视校正仍为简化实现：以检测到的纸张外接矩形为裁剪范围，不做四点拉直。
 */
object ScanProcessor {

    private const val TAG = "Scan"

    /** 处理后的图像最长边上限，避免大图 OOM。 */
    private const val MAX_DIMENSION = 2000

    /** 取景框内缩比例（每侧 6%），手动模式沿用原有裁切方式。 */
    private const val CROP_INSET = 0.06f

    /** 自动裁剪时在检测边界外留的余量，避免裁掉纸张边缘。 */
    private const val BOUNDS_MARGIN = 0.01f

    private const val THUMBNAIL_DIMENSION = 280

    private const val A4_WIDTH = 595
    private const val A4_HEIGHT = 842
    private const val PDF_MARGIN = 24

    /** 一次拍摄处理后的结果：PNG 字节、缩略图、实际采用的检测边界。 */
    data class ScanOutput(
        val png: ByteArray,
        val thumbnail: Bitmap,
        val bounds: PageDetection?
    )

    /** 解码并做尺寸归一化（最长边不超过 MAX_DIMENSION）。 */
    fun decode(file: File): Bitmap? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null

        var sample = 1
        while (bounds.outWidth / (sample * 2) >= MAX_DIMENSION && bounds.outHeight / (sample * 2) >= MAX_DIMENSION) {
            sample *= 2
        }
        val options = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = BitmapFactory.decodeFile(file.absolutePath, options) ?: return@runCatching null
        val longest = maxOf(decoded.width, decoded.height)
        val normalized = if (longest <= MAX_DIMENSION) {
            decoded
        } else {
            val scale = MAX_DIMENSION.toFloat() / longest
            val scaled = Bitmap.createScaledBitmap(
                decoded,
                (decoded.width * scale).toInt().coerceAtLeast(1),
                (decoded.height * scale).toInt().coerceAtLeast(1),
                true
            )
            if (scaled !== decoded) decoded.recycle()
            scaled
        }
        applyExifRotation(file, normalized)
    }.onFailure { MoyunLog.e(TAG, "解码照片失败", it) }.getOrNull()

    /** 按 JPEG 的 EXIF 方向把照片转正，保证自动裁切与页面预览方向一致。 */
    private fun applyExifRotation(file: File, bitmap: Bitmap): Bitmap {
        val orientation = runCatching {
            ExifInterface(file.absolutePath)
                .getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
        val degrees = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        if (degrees == 0f) return bitmap
        return runCatching {
            val matrix = Matrix().apply { postRotate(degrees) }
            val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
            if (rotated !== bitmap) bitmap.recycle()
            rotated
        }.onFailure { MoyunLog.w(TAG, "照片方向校正失败：${it.message}") }.getOrDefault(bitmap)
    }

    /** 按取景框比例裁切（手动模式与检测失败时的兜底）。 */
    fun cropToFrame(source: Bitmap): Bitmap {
        val insetX = (source.width * CROP_INSET).toInt()
        val insetY = (source.height * CROP_INSET).toInt()
        val w = (source.width - insetX * 2).coerceAtLeast(1)
        val h = (source.height - insetY * 2).coerceAtLeast(1)
        if (insetX == 0 && insetY == 0) return source
        return runCatching { Bitmap.createBitmap(source, insetX, insetY, w, h) }.getOrDefault(source)
    }

    /** 按检测到的归一化边界裁切，并留少量余量。 */
    fun cropToBounds(source: Bitmap, bounds: PageDetection, margin: Float = BOUNDS_MARGIN): Bitmap {
        val left = ((bounds.left - margin) * source.width).toInt().coerceIn(0, source.width - 1)
        val top = ((bounds.top - margin) * source.height).toInt().coerceIn(0, source.height - 1)
        val right = ((bounds.right + margin) * source.width).toInt().coerceIn(left + 1, source.width)
        val bottom = ((bounds.bottom + margin) * source.height).toInt().coerceIn(top + 1, source.height)
        val w = right - left
        val h = bottom - top
        if (w < 32 || h < 32) return cropToFrame(source)
        return runCatching { Bitmap.createBitmap(source, left, top, w, h) }.getOrDefault(source)
    }

    /** 图片增强：color=true 为保留底色的彩色增强，否则灰度 Otsu 二值化。 */
    /**
     * 按识别到的四边形做透视矫正：把不规则四边形映射成矩形输出。
     *
     * 与 cropToBounds（只取外接矩形）不同，这里用 Matrix.setPolyToPoly 做四点透视变换，
     * 拍摄角度倾斜、纸张一角翘起时也能拉正；四角缺失时退回外接矩形裁切。
     */
    fun warpQuad(source: Bitmap, quad: FloatArray?, margin: Float = 0f): Bitmap {
        if (quad == null || quad.size < 8) return cropToFrame(source)
        val w = source.width.toFloat()
        val h = source.height.toFloat()
        val src = floatArrayOf(
            quad[0] * w, quad[1] * h,
            quad[2] * w, quad[3] * h,
            quad[4] * w, quad[5] * h,
            quad[6] * w, quad[7] * h
        )
        // 目标尺寸取对边平均长度，尽量保持原始分辨率
        val topLen = hypot(src[2] - src[0], src[3] - src[1])
        val bottomLen = hypot(src[6] - src[4], src[7] - src[5])
        val leftLen = hypot(src[6] - src[0], src[7] - src[1])
        val rightLen = hypot(src[4] - src[2], src[5] - src[3])
        var outW = ((topLen + bottomLen) / 2f).toInt()
        var outH = ((leftLen + rightLen) / 2f).toInt()
        if (outW < 32 || outH < 32) return cropToFrame(source)
        val m = margin.coerceIn(0f, 0.12f)
        outW = (outW * (1f + m * 2)).toInt().coerceAtMost(source.width * 2)
        outH = (outH * (1f + m * 2)).toInt().coerceAtMost(source.height * 2)
        val dst = floatArrayOf(
            0f, 0f,
            outW.toFloat(), 0f,
            outW.toFloat(), outH.toFloat(),
            0f, outH.toFloat()
        )
        val matrix = android.graphics.Matrix()
        if (!matrix.setPolyToPoly(src, 0, dst, 0, 4)) return cropToFrame(source)
        val out = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(android.graphics.Color.WHITE)
        canvas.drawBitmap(source, matrix, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        return out
    }

    private fun hypot(dx: Float, dy: Float): Float = kotlin.math.sqrt(dx * dx + dy * dy)

    fun enhance(source: Bitmap, color: Boolean): Bitmap =
        if (color) colorEnhance(source) else binarize(source)

    /** 灰度 + Otsu 二值化，输出高对比黑白文档图。 */
    fun binarize(source: Bitmap): Bitmap {
        val w = source.width
        val h = source.height
        if (w <= 0 || h <= 0) return source
        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)

        val gray = IntArray(pixels.size)
        val histogram = IntArray(256)
        var sum = 0.0
        for (i in pixels.indices) {
            val p = pixels[i]
            val r = (p shr 16) and 0xFF
            val g = (p shr 8) and 0xFF
            val b = p and 0xFF
            val v = (r * 299 + g * 587 + b * 114) / 1000
            gray[i] = v
            histogram[v]++
            sum += v
        }

        val total = pixels.size
        var sumBackground = 0.0
        var weightBackground = 0
        var bestVariance = 0.0
        var threshold = 127
        for (t in 0..255) {
            weightBackground += histogram[t]
            if (weightBackground == 0) continue
            val weightForeground = total - weightBackground
            if (weightForeground == 0) break
            sumBackground += t.toDouble() * histogram[t]
            val meanBackground = sumBackground / weightBackground
            val meanForeground = (sum - sumBackground) / weightForeground
            val diff = meanBackground - meanForeground
            val variance = weightBackground.toDouble() * weightForeground * diff * diff
            if (variance > bestVariance) {
                bestVariance = variance
                threshold = t
            }
        }

        val white = Color.WHITE
        val black = Color.BLACK
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val outPixels = IntArray(total)
        for (i in 0 until total) {
            outPixels[i] = if (gray[i] > threshold) white else black
        }
        out.setPixels(outPixels, 0, w, 0, 0, w, h)
        return out
    }

    /**
     * 彩色增强：按 32 像素分块估计纸张底色（85 分位亮度），再把每个像素按增益拉回白色。
     * 文字与彩色笔迹的色相保持不变，背景更接近白纸，便于阅读与打印。
     */
    fun colorEnhance(source: Bitmap): Bitmap {
        val w = source.width
        val h = source.height
        if (w <= 0 || h <= 0) return source
        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)

        val block = 32
        val blocksX = (w + block - 1) / block
        val blocksY = (h + block - 1) / block
        val background = FloatArray(blocksX * blocksY)
        val histogram = IntArray(256)
        val sampleStep = max(1, block / 8)

        for (by in 0 until blocksY) {
            val yStart = by * block
            val yEnd = min(yStart + block, h)
            for (bx in 0 until blocksX) {
                val xStart = bx * block
                val xEnd = min(xStart + block, w)
                histogram.fill(0)
                var count = 0
                var y = yStart
                while (y < yEnd) {
                    var x = xStart
                    while (x < xEnd) {
                        val p = pixels[y * w + x]
                        val r = (p shr 16) and 0xFF
                        val g = (p shr 8) and 0xFF
                        val b = p and 0xFF
                        histogram[(r * 299 + g * 587 + b * 114) / 1000]++
                        count++
                        x += sampleStep
                    }
                    y += sampleStep
                }
                val target = max(1, (count * 0.85f).toInt())
                var acc = 0
                var level = 235
                for (v in 0..255) {
                    acc += histogram[v]
                    if (acc >= target) {
                        level = v
                        break
                    }
                }
                background[by * blocksX + bx] = max(level, 40).toFloat()
            }
        }

        val out = IntArray(w * h)
        for (y in 0 until h) {
            val blockY = y.toFloat() / block
            for (x in 0 until w) {
                val p = pixels[y * w + x]
                val r = (p shr 16) and 0xFF
                val g = (p shr 8) and 0xFF
                val b = p and 0xFF
                val paper = sampleBackground(background, blocksX, blocksY, x.toFloat() / block, blockY)
                val gain = (238f / paper).coerceIn(0.55f, 2.4f)
                val nr = (r * gain).toInt().coerceIn(0, 255)
                val ng = (g * gain).toInt().coerceIn(0, 255)
                val nb = (b * gain).toInt().coerceIn(0, 255)
                out[y * w + x] = (0xFF shl 24) or (nr shl 16) or (ng shl 8) or nb
            }
        }

        val result = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        result.setPixels(out, 0, w, 0, 0, w, h)
        return result
    }

    /** 分块背景的双线性插值，避免块与块之间出现明显接缝。 */
    private fun sampleBackground(map: FloatArray, blocksX: Int, blocksY: Int, x: Float, y: Float): Float {
        val gx = (x - 0.5f).coerceIn(0f, (blocksX - 1).toFloat())
        val gy = (y - 0.5f).coerceIn(0f, (blocksY - 1).toFloat())
        val x0 = gx.toInt().coerceAtMost(blocksX - 1)
        val y0 = gy.toInt().coerceAtMost(blocksY - 1)
        val x1 = min(x0 + 1, blocksX - 1)
        val y1 = min(y0 + 1, blocksY - 1)
        val tx = gx - x0
        val ty = gy - y0
        val top = map[y0 * blocksX + x0] * (1 - tx) + map[y0 * blocksX + x1] * tx
        val bottom = map[y1 * blocksX + x0] * (1 - tx) + map[y1 * blocksX + x1] * tx
        return top * (1 - ty) + bottom * ty
    }

    /** 生成缩略图（独立位图，最长边不超过 dimension）。 */
    fun thumbnail(source: Bitmap, dimension: Int = THUMBNAIL_DIMENSION): Bitmap {
        val longest = max(source.width, source.height)
        val scale = if (longest > dimension) dimension.toFloat() / longest else 1f
        val tw = (source.width * scale).toInt().coerceAtLeast(1)
        val th = (source.height * scale).toInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(source, tw, th, true)
        val result = scaled.copy(Bitmap.Config.RGB_565, false)
        if (scaled !== source) scaled.recycle()
        if (result != null) return result
        return source.copy(Bitmap.Config.ARGB_8888, false) ?: source
    }

    fun toPng(bitmap: Bitmap): ByteArray? = runCatching {
        ByteArrayOutputStream().use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            out.toByteArray()
        }
    }.onFailure { MoyunLog.e(TAG, "PNG 编码失败", it) }.getOrNull()

    /**
     * 拍摄文件 → 检测/裁切 → 增强 → PNG + 缩略图。
     *
     * @param autoCrop true 时优先用检测到的纸张矩形裁切；检测失败则用 [fallbackBounds]，
     *                 再失败则退回取景框裁切。false 时始终按取景框裁切（手动模式）。
     */
    fun process(
        file: File,
        color: Boolean,
        autoCrop: Boolean,
        fallbackBounds: PageDetection? = null
    ): ScanOutput? {
        val decoded = decode(file) ?: return null
        var cropped: Bitmap? = null
        var enhanced: Bitmap? = null
        try {
            val detected = if (autoCrop) DocumentDetector.detect(decoded) else null
            val bounds = when {
                detected != null && detected.valid -> detected
                // 实时帧坐标与转正后的照片可能相差 90°，仅在整幅画面结论下复用实时结果
                autoCrop -> fallbackBounds?.takeIf {
                    it.valid && it.source == PageDetection.Source.FRAME
                }
                else -> null
            }
            cropped = when {
                bounds?.quad != null -> warpQuad(decoded, bounds.quad)
                bounds != null -> cropToBounds(decoded, bounds)
                else -> cropToFrame(decoded)
            }
            val cropSource = bounds?.source?.name ?: "FRAME_FIXED"
            val coverageText = String.format(java.util.Locale.US, "%.2f", bounds?.coverage ?: 0f)
            MoyunLog.i(TAG, "扫描裁切：$cropSource，页面占比 $coverageText")
            enhanced = enhance(cropped, color)
            val png = toPng(enhanced) ?: return null
            val thumb = thumbnail(enhanced)
            return ScanOutput(png, thumb, bounds)
        } catch (t: Throwable) {
            MoyunLog.e(TAG, "扫描图像处理失败", t)
            return null
        } finally {
            if (enhanced != null && enhanced !== cropped) enhanced.recycle()
            if (cropped != null && cropped !== decoded) cropped.recycle()
            decoded.recycle()
        }
    }

    /** 多页合成 A4 PDF。 */
    fun buildPdf(pages: List<Bitmap>): ByteArray? {
        if (pages.isEmpty()) return null
        return runCatching {
            val document = PdfDocument()
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            pages.forEachIndexed { index, bitmap ->
                val pageInfo = PdfDocument.PageInfo.Builder(A4_WIDTH, A4_HEIGHT, index + 1).create()
                val page = document.startPage(pageInfo)
                drawPage(page.canvas, bitmap, paint)
                document.finishPage(page)
            }
            writeDocument(document)
        }.onFailure { MoyunLog.e(TAG, "合成 PDF 失败", it) }.getOrNull()
    }

    /** 从 PNG 字节逐页合成 PDF，处理时只保留单页位图，降低多页扫描的内存峰值。 */
    fun buildPdfFromPng(pngPages: List<ByteArray>): ByteArray? {
        if (pngPages.isEmpty()) return null
        return runCatching {
            val document = PdfDocument()
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            pngPages.forEachIndexed { index, png ->
                val bitmap = BitmapFactory.decodeByteArray(png, 0, png.size) ?: return@forEachIndexed
                try {
                    val pageInfo = PdfDocument.PageInfo.Builder(A4_WIDTH, A4_HEIGHT, index + 1).create()
                    val page = document.startPage(pageInfo)
                    drawPage(page.canvas, bitmap, paint)
                    document.finishPage(page)
                } finally {
                    bitmap.recycle()
                }
            }
            writeDocument(document)
        }.onFailure { MoyunLog.e(TAG, "合成 PDF 失败", it) }.getOrNull()
    }

    private fun drawPage(canvas: Canvas, bitmap: Bitmap, paint: Paint) {
        canvas.drawColor(Color.WHITE)
        val availableWidth = A4_WIDTH - PDF_MARGIN * 2
        val availableHeight = A4_HEIGHT - PDF_MARGIN * 2
        val scale = minOf(
            availableWidth.toFloat() / bitmap.width,
            availableHeight.toFloat() / bitmap.height
        )
        val drawWidth = (bitmap.width * scale).toInt().coerceAtLeast(1)
        val drawHeight = (bitmap.height * scale).toInt().coerceAtLeast(1)
        val left = (A4_WIDTH - drawWidth) / 2
        val top = (A4_HEIGHT - drawHeight) / 2
        canvas.drawBitmap(
            bitmap,
            Rect(0, 0, bitmap.width, bitmap.height),
            Rect(left, top, left + drawWidth, top + drawHeight),
            paint
        )
    }

    private fun writeDocument(document: PdfDocument): ByteArray {
        try {
            return ByteArrayOutputStream().use { out ->
                document.writeTo(out)
                out.toByteArray()
            }
        } finally {
            document.close()
        }
    }
}
