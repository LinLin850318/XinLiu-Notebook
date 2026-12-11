package com.notebook.dlam.scan

import android.graphics.Bitmap
import androidx.camera.core.ImageProxy
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * 一帧画面中文档边界的检测结果，坐标均为相对画面的归一化值（0..1）。
 *
 * coverage 为边界矩形占画面的比例，brightness 为纸张区域平均亮度（0..1），
 * edgeDensity 为画面中出现明显边缘的格子占比，solidity 为前景连通区域占边界矩形的比例。
 */
data class PageDetection(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val coverage: Float,
    val brightness: Float,
    val edgeDensity: Float,
    val solidity: Float,
    val valid: Boolean,
    val source: Source,
    /** 文档四边形四角（TL,TR,BR,BL 的 x,y 归一化坐标，共 8 个数）；整幅画面/边缘兜底时为 null。 */
    val quad: FloatArray? = null
) {
    /** 检测依据：纸张亮区、边缘分布或整幅画面 */
    enum class Source { PAPER, EDGE, FRAME }

    val width: Float get() = (right - left).coerceAtLeast(0f)
    val height: Float get() = (bottom - top).coerceAtLeast(0f)

    /** 与另一检测结果的重合度，用于判断画面是否保持稳定。 */
    fun iou(other: PageDetection?): Float {
        if (other == null) return 0f
        val l = max(left, other.left)
        val t = max(top, other.top)
        val r = min(right, other.right)
        val b = min(bottom, other.bottom)
        val iw = (r - l).coerceAtLeast(0f)
        val ih = (b - t).coerceAtLeast(0f)
        val inter = iw * ih
        val union = width * height + other.width * other.height - inter
        return if (union <= 1e-6f) 0f else inter / union
    }
}

/**
 * 轻量文档边界检测：不依赖第三方视觉库，直接在亮度网格上做统计。
 *
 * 思路：
 * 1. 把取景画面降采样成不超过 112 格的长边亮度网格（约 1 万格，开销很小）；
 * 2. 用 Otsu 阈值分离纸张亮区，取最大连通域并计算外接矩形；
 * 3. 统计画面梯度，得到边缘密度；亮区不可靠时用行/列梯度能量分布估算边界；
 * 4. 综合覆盖率、实心度、亮度、边缘密度和长宽比给出是否可作为一页文档。
 *
 * 该算法不做透视矫正，只求在常见桌面/手持取景下稳定地找出纸张外接矩形。
 */
object DocumentDetector {

    private const val GRID_LIMIT = 112

    /** 边界矩形至少占画面的比例，低于该值认为纸张太远。 */
    const val MIN_COVERAGE = 0.22f

    private const val MAX_COVERAGE = 1.0f
    private const val MIN_SOLIDITY = 0.45f
    private const val MIN_BRIGHTNESS = 0.30f
    private const val MIN_EDGE_DENSITY = 0.010f
    private const val MIN_ASPECT = 0.30f
    private const val MAX_ASPECT = 3.2f

    /** 梯度阈值（0..255）：低于该值视为平坦背景。 */
    private const val EDGE_STEP = 18

    private class Grid(val width: Int, val height: Int, val gray: IntArray)

    private class Box(
        val minX: Int,
        val maxX: Int,
        val minY: Int,
        val maxY: Int,
        val area: Int,
        val brightSum: Long,
        val borderSides: Int
    )

    /** 从 CameraX 的 ImageAnalysis 帧中取 Y 通道做检测。 */
    fun detect(image: ImageProxy): PageDetection? = runCatching {
        val plane = image.planes.firstOrNull() ?: return@runCatching null
        val width = image.width
        val height = image.height
        if (width <= 0 || height <= 0) return@runCatching null
        val rowStride = plane.rowStride
        val pixelStride = plane.pixelStride
        if (rowStride <= 0 || pixelStride <= 0) return@runCatching null
        val buffer = plane.buffer
        val limit = buffer.limit()

        val step = max(1, max(width, height) / GRID_LIMIT)
        val gridWidth = max(2, width / step)
        val gridHeight = max(2, height / step)
        val gray = IntArray(gridWidth * gridHeight)
        for (y in 0 until gridHeight) {
            val rowStart = y * step * rowStride
            for (x in 0 until gridWidth) {
                val index = rowStart + x * step * pixelStride
                gray[y * gridWidth + x] = if (index in 0 until limit) buffer.get(index).toInt() and 0xFF else 0
            }
        }
        analyze(Grid(gridWidth, gridHeight, gray))
    }.getOrNull()

    /** 对静态图片做同样的检测（用于拍照后的精细裁剪）。 */
    fun detect(bitmap: Bitmap): PageDetection? = runCatching {
        if (bitmap.width <= 0 || bitmap.height <= 0) return@runCatching null
        val scale = max(bitmap.width, bitmap.height).toFloat() / GRID_LIMIT
        val gridWidth = max(2, (bitmap.width / scale).toInt())
        val gridHeight = max(2, (bitmap.height / scale).toInt())
        val scaled = Bitmap.createScaledBitmap(bitmap, gridWidth, gridHeight, true)
        val pixels = IntArray(gridWidth * gridHeight)
        scaled.getPixels(pixels, 0, gridWidth, 0, 0, gridWidth, gridHeight)
        if (scaled !== bitmap) scaled.recycle()
        val gray = IntArray(pixels.size)
        for (i in pixels.indices) {
            val p = pixels[i]
            val r = (p shr 16) and 0xFF
            val g = (p shr 8) and 0xFF
            val b = p and 0xFF
            gray[i] = (r * 299 + g * 587 + b * 114) / 1000
        }
        analyze(Grid(gridWidth, gridHeight, gray))
    }.getOrNull()

    // ---------------------------------------------------------------------
    // 网格分析
    // ---------------------------------------------------------------------

    private fun analyze(grid: Grid): PageDetection? {
        val w = grid.width
        val h = grid.height
        val gray = grid.gray
        if (gray.size < 16) return null

        val histogram = IntArray(256)
        var sum = 0L
        for (v in gray) {
            histogram[v]++
            sum += v
        }
        val meanLuma = sum.toFloat() / gray.size
        val threshold = otsu(histogram, gray.size)
        val mask = BooleanArray(gray.size) { gray[it] > threshold }
        val edgeDensity = edgeDensity(gray, w, h)

        val paper = largestComponent(mask, gray, w, h)
        var paperDetection: PageDetection? = null
        if (paper != null) {
            val touches = paper.borderSides
            val coverage = boxCoverage(paper, w, h)
            val frameLike = coverage >= 0.94f && touches >= 3
            if (frameLike) {
                // 文档已经铺满画面：直接按整幅画面裁切，避免只框到中间的文字块
                if (edgeDensity >= MIN_EDGE_DENSITY) {
                    val full = Box(0, w - 1, 0, h - 1, gray.size, sum, 4)
                    val fullDetection = buildDetection(full, w, h, PageDetection.Source.FRAME, edgeDensity)
                    if (fullDetection.valid) return fullDetection
                }
            } else {
                paperDetection = buildDetection(
                    paper, w, h, PageDetection.Source.PAPER, edgeDensity,
                    quad = estimateQuad(mask, paper, w, h)
                )
                if (paperDetection.valid) return paperDetection
            }
        }

        val edgeBox = edgeBox(gray, w, h)
        val edgeDetection = edgeBox?.let {
            buildDetection(it, w, h, PageDetection.Source.EDGE, edgeDensity)
        }
        if (edgeDetection != null && edgeDetection.valid) return edgeDetection

        // 兜底：整幅画面即纸张，仅在画面本身有足够纹理时成立
        if (gray.isNotEmpty() && edgeDensity >= MIN_EDGE_DENSITY) {
            val full = Box(0, w - 1, 0, h - 1, gray.size, sum, 4)
            val fullDetection = buildDetection(full, w, h, PageDetection.Source.FRAME, edgeDensity)
            if (fullDetection.valid) return fullDetection
        }

        if (paperDetection != null && paperDetection.coverage >= MIN_COVERAGE) return paperDetection
        return edgeDetection ?: paperDetection
    }

    private fun buildDetection(
        box: Box,
        w: Int,
        h: Int,
        source: PageDetection.Source,
        edgeDensity: Float,
        quad: FloatArray? = null
    ): PageDetection {
        val boxWidth = (box.maxX - box.minX + 1).coerceAtLeast(1)
        val boxHeight = (box.maxY - box.minY + 1).coerceAtLeast(1)
        val coverage = boxWidth.toFloat() * boxHeight / (w.toFloat() * h)
        val solidity = if (source == PageDetection.Source.PAPER && box.area > 0) {
            box.area.toFloat() / (boxWidth * boxHeight)
        } else {
            1f
        }
        val brightness = if (box.area > 0) {
            box.brightSum.toFloat() / box.area / 255f
        } else {
            0f
        }
        val aspect = boxWidth.toFloat() / boxHeight
        val valid = coverage in MIN_COVERAGE..MAX_COVERAGE &&
            solidity >= MIN_SOLIDITY &&
            brightness >= MIN_BRIGHTNESS &&
            edgeDensity >= MIN_EDGE_DENSITY &&
            aspect in MIN_ASPECT..MAX_ASPECT
        return PageDetection(
            left = box.minX.toFloat() / w,
            top = box.minY.toFloat() / h,
            right = (box.maxX + 1).toFloat() / w,
            bottom = (box.maxY + 1).toFloat() / h,
            coverage = coverage,
            brightness = brightness,
            edgeDensity = edgeDensity,
            solidity = solidity,
            valid = valid,
            source = source,
            quad = quad
        )
    }

    /**
     * 从亮区掩码估计文档四角：取连通域内 x+y / x-y 的极值点作为四个角，
     * 再按 TL→TR→BR→BL 顺时针排序。用于拍照后的透视矫正。
     */
    private fun estimateQuad(mask: BooleanArray, box: Box, w: Int, h: Int): FloatArray? {
        var tlX = 0; var tlY = 0; var tlScore = Float.MAX_VALUE
        var trX = 0; var trY = 0; var trScore = -Float.MAX_VALUE
        var brX = 0; var brY = 0; var brScore = -Float.MAX_VALUE
        var blX = 0; var blY = 0; var blScore = Float.MAX_VALUE
        var count = 0
        for (y in box.minY..box.maxY) {
            for (x in box.minX..box.maxX) {
                if (!mask[y * w + x]) continue
                count++
                val sum = (x + y).toFloat()
                val diff = (x - y).toFloat()
                if (sum < tlScore) { tlScore = sum; tlX = x; tlY = y }
                if (sum > brScore) { brScore = sum; brX = x; brY = y }
                if (diff > trScore) { trScore = diff; trX = x; trY = y }
                if (diff < blScore) { blScore = diff; blX = x; blY = y }
            }
        }
        if (count < 24) return null
        val wf = w.toFloat()
        val hf = h.toFloat()
        val quad = floatArrayOf(
            tlX / wf, tlY / hf,
            trX / wf, trY / hf,
            brX / wf, brY / hf,
            blX / wf, blY / hf
        )
        // 退化检查：任一边过短则放弃透视矫正
        val minSide = min(
            min(dist(quad, 0, 1), dist(quad, 1, 2)),
            min(dist(quad, 2, 3), dist(quad, 3, 0))
        )
        return if (minSide < 0.08f) null else quad
    }

    private fun dist(q: FloatArray, a: Int, b: Int): Float {
        val dx = q[a * 2] - q[b * 2]
        val dy = q[a * 2 + 1] - q[b * 2 + 1]
        return kotlin.math.sqrt(dx * dx + dy * dy)
    }

    private fun boxCoverage(box: Box, w: Int, h: Int): Float {
        val boxWidth = (box.maxX - box.minX + 1).coerceAtLeast(1)
        val boxHeight = (box.maxY - box.minY + 1).coerceAtLeast(1)
        return boxWidth.toFloat() * boxHeight / (w.toFloat() * h)
    }

    /**
     * 最大亮区连通域（4 邻接）。网格规模约 1 万格，使用数组队列，避免递归。
     */
    private fun largestComponent(
        mask: BooleanArray,
        gray: IntArray,
        w: Int,
        h: Int
    ): Box? {
        val total = w * h
        val visited = BooleanArray(total)
        val queue = IntArray(total)
        var best: Box? = null
        var bestArea = 0

        for (start in 0 until total) {
            if (!mask[start] || visited[start]) continue
            var head = 0
            var tail = 0
            queue[tail++] = start
            visited[start] = true
            var area = 0
            var brightSum = 0L
            var minX = w
            var maxX = -1
            var minY = h
            var maxY = -1
            var leftBorder = 0
            var rightBorder = 0
            var topBorder = 0
            var bottomBorder = 0

            while (head < tail) {
                val index = queue[head++]
                val x = index % w
                val y = index / w
                area++
                brightSum += gray[index]
                if (x < minX) minX = x
                if (x > maxX) maxX = x
                if (y < minY) minY = y
                if (y > maxY) maxY = y
                if (x == 0) leftBorder++
                if (x == w - 1) rightBorder++
                if (y == 0) topBorder++
                if (y == h - 1) bottomBorder++

                if (x > 0) {
                    val next = index - 1
                    if (mask[next] && !visited[next]) {
                        visited[next] = true
                        queue[tail++] = next
                    }
                }
                if (x < w - 1) {
                    val next = index + 1
                    if (mask[next] && !visited[next]) {
                        visited[next] = true
                        queue[tail++] = next
                    }
                }
                if (y > 0) {
                    val next = index - w
                    if (mask[next] && !visited[next]) {
                        visited[next] = true
                        queue[tail++] = next
                    }
                }
                if (y < h - 1) {
                    val next = index + w
                    if (mask[next] && !visited[next]) {
                        visited[next] = true
                        queue[tail++] = next
                    }
                }
            }

            if (area > bestArea) {
                bestArea = area
                var sides = 0
                if (leftBorder * 2 >= h) sides++
                if (rightBorder * 2 >= h) sides++
                if (topBorder * 2 >= w) sides++
                if (bottomBorder * 2 >= w) sides++
                best = Box(minX, maxX, minY, maxY, area, brightSum, sides)
            }
        }
        return best
    }

    /** 行/列梯度能量分布的外接框，作为亮区检测的补充。 */
    private fun edgeBox(gray: IntArray, w: Int, h: Int): Box? {
        if (w < 3 || h < 3) return null
        val column = FloatArray(w)
        val row = FloatArray(h)
        var total = 0f
        for (y in 1 until h - 1) {
            val rowOffset = y * w
            for (x in 1 until w - 1) {
                val index = rowOffset + x
                val gx = abs(gray[index + 1] - gray[index - 1])
                val gy = abs(gray[index + w] - gray[index - w])
                val g = (gx + gy).toFloat()
                if (g >= EDGE_STEP) {
                    column[x] += g
                    row[y] += g
                    total += g
                }
            }
        }
        if (total <= 0f) return null

        val minEnergy = total * 0.04f
        var acc = 0f
        var minX = 0
        for (x in 0 until w) {
            acc += column[x]
            if (acc >= minEnergy) {
                minX = x
                break
            }
        }
        acc = 0f
        var maxX = w - 1
        for (x in w - 1 downTo 0) {
            acc += column[x]
            if (acc >= minEnergy) {
                maxX = x
                break
            }
        }
        acc = 0f
        var minY = 0
        for (y in 0 until h) {
            acc += row[y]
            if (acc >= minEnergy) {
                minY = y
                break
            }
        }
        acc = 0f
        var maxY = h - 1
        for (y in h - 1 downTo 0) {
            acc += row[y]
            if (acc >= minEnergy) {
                maxY = y
                break
            }
        }

        // 外扩 3%，避免文字紧贴边界时裁掉笔画
        val padX = max(1, (w * 0.03f).toInt())
        val padY = max(1, (h * 0.03f).toInt())
        minX = (minX - padX).coerceIn(0, w - 1)
        maxX = (maxX + padX).coerceIn(0, w - 1)
        minY = (minY - padY).coerceIn(0, h - 1)
        maxY = (maxY + padY).coerceIn(0, h - 1)
        if (maxX - minX < 2 || maxY - minY < 2) return null

        var sum = 0L
        var count = 0
        for (y in minY..maxY) {
            for (x in minX..maxX) {
                sum += gray[y * w + x]
                count++
            }
        }
        val area = (maxX - minX + 1) * (maxY - minY + 1)
        return Box(minX, maxX, minY, maxY, area, sum, 0)
    }

    private fun edgeDensity(gray: IntArray, w: Int, h: Int): Float {
        if (w < 3 || h < 3) return 0f
        var edges = 0
        var total = 0
        for (y in 1 until h - 1) {
            val rowOffset = y * w
            for (x in 1 until w - 1) {
                val index = rowOffset + x
                val gx = abs(gray[index + 1] - gray[index - 1])
                val gy = abs(gray[index + w] - gray[index - w])
                if (gx + gy >= EDGE_STEP * 2) edges++
                total++
            }
        }
        return if (total == 0) 0f else edges.toFloat() / total
    }

    private fun otsu(histogram: IntArray, total: Int): Int {
        if (total <= 0) return 127
        var sum = 0.0
        for (i in 0..255) sum += i.toDouble() * histogram[i]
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
        return threshold
    }
}
