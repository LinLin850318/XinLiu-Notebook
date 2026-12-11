package com.notebook.dlam.ui

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.moyun.ui.component.MoyunCard
import com.moyun.ui.core.log.MoyunLog
import com.moyun.ui.scaffold.MoyunScaffold
import com.moyun.ui.theme.MoyunTheme
import com.notebook.dlam.data.Document
import com.notebook.dlam.data.Store
import com.notebook.dlam.scan.AutoCaptureGate
import com.notebook.dlam.scan.OcrEngine
import com.notebook.dlam.scan.PageDetection
import com.notebook.dlam.scan.ScanProcessor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume

private const val TAG = "ScanScreen"

/** 一次扫描最多保留的页数，避免长时间连续扫描耗尽内存。 */
private const val MAX_PAGES = 50

private enum class ScanMode { AUTO, MANUAL }

/** 一页扫描结果：PNG 字节用于落盘/合成，缩略图用于列表展示，text 为可选的逐页识别结果。 */
data class ScanPage(
    val png: ByteArray,
    val thumbnail: Bitmap,
    val text: String? = null
)

/**
 * 文档扫描页。
 *
 * - 自动扫描：CameraX ImageAnalysis 实时取帧，轻量边界判断（亮度/梯度/连通区域）后，
 *   文档在画面中占比足够且稳定约 0.6 秒自动拍摄，并按检测边界裁切，拍完自动继续下一页；
 * - 手动扫描：保留原有快门与系统相机兜底；
 * - 输出：黑白（灰度 Otsu 二值化）或彩色增强、多页 A4 PDF、逐页可选 OCR 与整册 txt；
 * - 相机不可用时退回系统相机；OCR 组件不可用时如实提示，扫描与 PDF 不受影响。
 */
@Composable
fun ScanScreen(onBack: () -> Unit, onSaved: (Document) -> Unit = {}) {
    val context = LocalContext.current
    val c = MoyunTheme.colors
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current

    val cameraSupported = remember {
        context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)
    }

    val pages = remember { mutableStateListOf<ScanPage>() }
    var mode by remember { mutableStateOf(if (cameraSupported) ScanMode.AUTO else ScanMode.MANUAL) }
    var autoPaused by remember { mutableStateOf(false) }
    var colorMode by remember { mutableStateOf(false) }
    var autoOcr by remember { mutableStateOf(false) }
    var autoStatus by remember { mutableStateOf(AutoCaptureGate.Status.SEARCHING) }
    var autoProgress by remember { mutableFloatStateOf(0f) }
    var detectedCoverage by remember { mutableStateOf<Float?>(null) }
    var actionPage by remember { mutableStateOf<Int?>(null) }

    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPermission = granted
        if (!granted) Toast.makeText(context, "未授予相机权限，可改用「系统相机」", Toast.LENGTH_SHORT).show()
    }
    LaunchedEffect(Unit) {
        if (!hasPermission && cameraSupported) permissionLauncher.launch(Manifest.permission.CAMERA)
    }

    var previewView by remember { mutableStateOf<PreviewView?>(null) }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var imageAnalysis by remember { mutableStateOf<ImageAnalysis?>(null) }
    var cameraProvider by remember { mutableStateOf<ProcessCameraProvider?>(null) }
    var cameraReady by remember { mutableStateOf(false) }
    var cameraError by remember {
        mutableStateOf(if (cameraSupported) null else "本机没有可用相机，自动扫描不可用")
    }
    var autoFailure by remember { mutableStateOf<String?>(null) }
    var capturing by remember { mutableStateOf(false) }
    var processing by remember { mutableStateOf(false) }
    var processLabel by remember { mutableStateOf("") }

    var ocrText by remember { mutableStateOf<String?>(null) }
    var ocrError by remember { mutableStateOf<String?>(null) }

    var latestDetection by remember { mutableStateOf<PageDetection?>(null) }
    var detectedBounds by remember { mutableStateOf<PageDetection?>(null) }
    var frameTick by remember { mutableIntStateOf(0) }
    val gate = remember { AutoCaptureGate() }
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val autoActive = remember { AtomicBoolean(false) }
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }

    var pendingSystemFile by remember { mutableStateOf<File?>(null) }
    var pendingSystemRetake by remember { mutableStateOf<Int?>(null) }

    // ---------------- 本地工具 ----------------
    fun toast(message: String) {
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }

    fun clearPages() {
        pages.forEach { runCatching { it.thumbnail.recycle() } }
        pages.clear()
        gate.reset()
        autoProgress = 0f
    }

    fun startPageOcr(index: Int) {
        val page = pages.getOrNull(index) ?: return
        if (page.text != null) return
        scope.launch {
            val bitmap = withContext(Dispatchers.IO) { OcrEngine.decodePng(page.png) } ?: return@launch
            val result = withContext(Dispatchers.IO) { OcrEngine.recognize(bitmap) }
            bitmap.recycle()
            when (result) {
                is OcrEngine.Result.Success -> {
                    if (pages.getOrNull(index) === page) pages[index] = page.copy(text = result.text)
                }
                is OcrEngine.Result.Unavailable -> {
                    autoOcr = false
                    ocrError = "OCR 组件不可用：${result.reason}"
                }
            }
        }
    }

    suspend fun ingest(
        file: File,
        retake: Int?,
        autoCrop: Boolean,
        fallback: PageDetection?,
        prefix: String
    ) {
        val color = colorMode
        val ocrWanted = autoOcr
        val output = withContext(Dispatchers.IO) {
            runCatching { ScanProcessor.process(file, color, autoCrop, fallback) }
                .onFailure { MoyunLog.e(TAG, "处理扫描照片失败", it) }
                .getOrNull()
        }
        runCatching { file.delete() }
        processing = false
        processLabel = ""
        if (output == null) {
            toast("这张照片处理失败，请重拍")
            return
        }
        val target = retake?.takeIf { it in pages.indices }
        if (target == null && pages.size >= MAX_PAGES) {
            output.thumbnail.recycle()
            toast("一次最多保留 $MAX_PAGES 页，请先导出")
            return
        }
        val page = ScanPage(output.png, output.thumbnail)
        val index: Int
        if (target != null) {
            pages[target].thumbnail.recycle()
            pages[target] = page
            index = target
            gate.reset()
        } else {
            pages.add(page)
            index = pages.lastIndex
        }
        toast("$prefix（第 ${index + 1} 页）")
        if (ocrWanted) startPageOcr(index)
    }

    // ---------------- 系统相机兜底 ----------------
    val systemCameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { success ->
        val file = pendingSystemFile
        val retake = pendingSystemRetake
        pendingSystemFile = null
        pendingSystemRetake = null
        if (!success || file == null) {
            toast("已取消拍照")
            return@rememberLauncherForActivityResult
        }
        processing = true
        processLabel = "正在处理照片…"
        scope.launch { ingest(file, retake, autoCrop = false, fallback = null, prefix = "已拍摄") }
    }

    fun launchSystemCamera(retake: Int?) {
        runCatching {
            val dir = File(context.cacheDir, "scan").apply { mkdirs() }
            val file = File(dir, "sys_${System.currentTimeMillis()}.jpg")
            val uri: Uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.moyun.fileprovider",
                file
            )
            pendingSystemFile = file
            pendingSystemRetake = retake
            systemCameraLauncher.launch(uri)
        }.onFailure {
            MoyunLog.e(TAG, "拉起系统相机失败", it)
            toast("无法拉起系统相机：${it.message}")
        }
    }

    // ---------------- CameraX 拍照 ----------------
    fun startCapture(autoShot: Boolean, retake: Int?, fallback: PageDetection? = null) {
        val capture = imageCapture
        if (capture == null) {
            if (retake != null) {
                toast("相机不可用，改用系统相机重拍")
                launchSystemCamera(retake)
            } else {
                launchSystemCamera(null)
            }
            return
        }
        if (capturing || processing) return
        capturing = true
        autoProgress = 0f
        gate.notifyCapture(SystemClock.elapsedRealtime(), fallback ?: latestDetection)
        val autoCrop = autoShot || mode == ScanMode.AUTO
        val dir = File(context.cacheDir, "scan").apply { mkdirs() }
        val file = File(dir, "cap_${System.currentTimeMillis()}.jpg")
        val options = ImageCapture.OutputFileOptions.Builder(file).build()
        try {
            capture.takePicture(
                options,
                ContextCompat.getMainExecutor(context),
                object : ImageCapture.OnImageSavedCallback {
                    override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                        capturing = false
                        processing = true
                        processLabel = "正在裁切与增强…"
                        scope.launch {
                            ingest(
                                file = file,
                                retake = retake,
                                autoCrop = autoCrop,
                                fallback = fallback,
                                prefix = if (autoShot) "已自动拍摄" else "已拍摄"
                            )
                        }
                    }

                    override fun onError(exception: ImageCaptureException) {
                        capturing = false
                        processing = false
                        processLabel = ""
                        MoyunLog.e(TAG, "拍照失败", exception)
                        toast("拍照失败：${exception.message}")
                    }
                }
            )
        } catch (t: Throwable) {
            capturing = false
            MoyunLog.e(TAG, "发起拍照失败", t)
            toast("拍照失败：${t.message}")
        }
    }

    // ---------------- 相机初始化 ----------------
    LaunchedEffect(hasPermission, cameraSupported, lifecycleOwner) {
        if (!hasPermission || !cameraSupported) {
            imageCapture = null
            imageAnalysis = null
            cameraReady = false
            return@LaunchedEffect
        }
        val view = previewView ?: PreviewView(context).also {
            it.scaleType = PreviewView.ScaleType.FILL_CENTER
            previewView = it
        }
        val provider = runCatching { context.awaitCameraProvider() }.getOrNull()
        if (provider == null) {
            cameraError = "相机初始化失败，可使用「系统相机」逐页拍摄"
            cameraReady = false
            return@LaunchedEffect
        }
        runCatching {
            val preview = Preview.Builder().build().also { it.surfaceProvider = view.surfaceProvider }
            val capture = ImageCapture.Builder()
                .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                .build()
            val analysis = ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_YUV_420_888)
                .build()
            var lastFrameAt = 0L
            analysis.setAnalyzer(analysisExecutor) { proxy ->
                try {
                    val now = SystemClock.elapsedRealtime()
                    if (now - lastFrameAt < 110L) return@setAnalyzer
                    lastFrameAt = now
                    val detection = com.notebook.dlam.scan.DocumentDetector.detect(proxy)
                    mainHandler.post {
                        latestDetection = detection
                        frameTick += 1
                    }
                } catch (t: Throwable) {
                    MoyunLog.w(TAG, "取帧分析失败：${t.message}")
                } finally {
                    proxy.close()
                }
            }
            provider.unbindAll()
            provider.bindToLifecycle(
                lifecycleOwner,
                CameraSelector.DEFAULT_BACK_CAMERA,
                preview,
                capture,
                analysis
            )
            cameraProvider = provider
            imageCapture = capture
            imageAnalysis = analysis
            cameraError = null
            autoFailure = null
            cameraReady = true
            MoyunLog.i(TAG, "CameraX 已就绪，自动扫描取帧已启用")
        }.onFailure { bindError ->
            MoyunLog.e(TAG, "CameraX 三路绑定失败，尝试仅保留取景与拍照", bindError)
            val manualOnly = runCatching {
                val preview = Preview.Builder().build().also { it.surfaceProvider = view.surfaceProvider }
                val capture = ImageCapture.Builder()
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                    .build()
                provider.unbindAll()
                provider.bindToLifecycle(
                    lifecycleOwner,
                    CameraSelector.DEFAULT_BACK_CAMERA,
                    preview,
                    capture
                )
                capture
            }.getOrNull()
            if (manualOnly != null) {
                cameraProvider = provider
                imageCapture = manualOnly
                imageAnalysis = null
                cameraError = null
                autoFailure = "当前设备无法同时启用实时分析，文档边框识别不可用（可手动取景）"
                cameraReady = true
            } else {
                imageCapture = null
                imageAnalysis = null
                cameraReady = false
                autoFailure = null
                cameraError = "相机不可用：${bindError.message}（可改用系统相机）"
            }
        }
    }

    // 仅自动模式且未暂停时分析画面，省电也避免手动模式误触发
    LaunchedEffect(mode, autoPaused, cameraReady, cameraError, autoFailure, hasPermission) {
        autoActive.set(
            mode == ScanMode.AUTO &&
                !autoPaused &&
                cameraReady &&
                cameraError == null &&
                autoFailure == null &&
                hasPermission
        )
    }

    LaunchedEffect(mode) {
        gate.reset()
        autoProgress = 0f
        if (mode == ScanMode.MANUAL) autoPaused = false
    }

    // 每一帧检测结果到达后判断是否满足自动拍摄条件
    LaunchedEffect(frameTick) {
        if (mode != ScanMode.AUTO) return@LaunchedEffect
        if (autoPaused) {
            gate.interrupt()
            autoStatus = AutoCaptureGate.Status.SEARCHING
            autoProgress = 0f
            return@LaunchedEffect
        }
        if (!cameraReady || cameraError != null || autoFailure != null) return@LaunchedEffect
        val detection = latestDetection
        detectedCoverage = detection?.takeIf { it.valid }?.coverage
        if (processing || capturing) {
            gate.interrupt()
            autoProgress = 0f
            autoStatus = AutoCaptureGate.Status.COOL_DOWN
            return@LaunchedEffect
        }
        val decision = gate.update(detection, SystemClock.elapsedRealtime())
        autoStatus = decision.status
        autoProgress = decision.progress
        // 文档模式：只提示边框与稳定性，由用户点击扫描按钮提取
        detectedBounds = decision.bounds
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { imageAnalysis?.clearAnalyzer() }
            runCatching { cameraProvider?.unbindAll() }
            cameraProvider = null
            imageCapture = null
            imageAnalysis = null
            mainHandler.removeCallbacksAndMessages(null)
            analysisExecutor.shutdown()
            OcrEngine.close()
            pages.forEach { runCatching { it.thumbnail.recycle() } }
            pages.clear()
        }
    }

    // ---------------- 输出 ----------------
    fun savePngPages() {
        if (pages.isEmpty() || processing) return
        processing = true
        processLabel = "正在保存 PNG…"
        val snapshot = pages.toList()
        scope.launch {
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
            var saved = 0
            withContext(Dispatchers.IO) {
                snapshot.forEachIndexed { index, page ->
                    val doc = Store.addDocument("扫描_${stamp}_${index + 1}.png", "png", page.png)
                    if (doc != null) saved++
                }
            }
            processing = false
            processLabel = ""
            toast(if (saved > 0) "已保存 $saved 张 PNG 文档" else "保存失败")
        }
    }

    fun combinePdf() {
        if (pages.isEmpty() || processing) return
        processing = true
        processLabel = "正在合成 PDF…"
        val snapshot = pages.toList()
        scope.launch {
            val bytes = withContext(Dispatchers.IO) {
                ScanProcessor.buildPdfFromPng(snapshot.map { it.png })
            }
            if (bytes == null) {
                processing = false
                processLabel = ""
                toast("PDF 合成失败")
                return@launch
            }
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
            val doc = withContext(Dispatchers.IO) {
                Store.addDocument("扫描_${stamp}.pdf", "pdf", bytes)
            }
            processing = false
            processLabel = ""
            if (doc == null) {
                toast("PDF 保存失败")
            } else {
                MoyunLog.i(TAG, "多页扫描合成 PDF：${snapshot.size} 页")
                toast("已生成 PDF（${snapshot.size} 页）")
                clearPages()
                onSaved(doc)
            }
        }
    }

    fun runBookOcr() {
        if (pages.isEmpty() || processing) return
        processing = true
        processLabel = "正在识别文字…"
        ocrError = null
        val snapshot = pages.toList()
        scope.launch {
            val builder = StringBuilder()
            var failure: String? = null
            for ((index, page) in snapshot.withIndex()) {
                processLabel = "正在识别第 ${index + 1}/${snapshot.size} 页…"
                var text = page.text
                if (text == null) {
                    val bitmap = withContext(Dispatchers.IO) { OcrEngine.decodePng(page.png) }
                    if (bitmap == null) {
                        text = ""
                    } else {
                        when (val result = withContext(Dispatchers.IO) { OcrEngine.recognize(bitmap) }) {
                            is OcrEngine.Result.Success -> {
                                text = result.text
                                if (pages.getOrNull(index) === page) {
                                    pages[index] = page.copy(text = result.text)
                                }
                            }
                            is OcrEngine.Result.Unavailable -> failure = result.reason
                        }
                        bitmap.recycle()
                    }
                }
                if (failure != null) break
                builder.append("【第 ${index + 1} 页】\n")
                builder.append(text.orEmpty().ifBlank { "（未识别到文字）" })
                builder.append("\n\n")
            }
            processing = false
            processLabel = ""
            val fail = failure
            if (fail != null) {
                autoOcr = false
                ocrError = "OCR 组件不可用：$fail"
            } else {
                ocrText = builder.toString().trim()
            }
        }
    }

    fun saveOcrText(text: String) {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
        val doc = Store.addDocument("OCR_${stamp}.txt", "txt", text.toByteArray(Charsets.UTF_8))
        if (doc == null) {
            toast("保存失败")
        } else {
            toast("已保存为 ${doc.name}")
            ocrText = null
            clearPages()
            onSaved(doc)
        }
    }

    // ---------------- 界面 ----------------
    val subtitle = when {
        processing -> processLabel.ifBlank { "正在处理…" }
        mode == ScanMode.AUTO -> "文档模式 · 已扫 ${pages.size} 页"
        else -> "手动模式 · 已扫 ${pages.size} 页"
    }

    val statusText = when {
        !hasPermission && cameraSupported -> "未授予相机权限 · 可点下方「系统相机」逐页拍摄"
        cameraError != null -> cameraError.orEmpty()
        mode == ScanMode.MANUAL -> "手动模式 · 对准纸张后点击快门"
        autoFailure != null -> autoFailure.orEmpty()
        autoPaused -> "文档模式 · 已识别边框，点击扫描提取"
        autoStatus == AutoCaptureGate.Status.SEARCHING -> "文档模式 · 将纸张放入画面，自动识别边框"
        autoStatus == AutoCaptureGate.Status.ALIGNING -> "已识别文档边框 · 点击扫描提取"
        autoStatus == AutoCaptureGate.Status.HOLDING -> "已识别文档边框 · 点击扫描提取"
        autoStatus == AutoCaptureGate.Status.WAIT_NEXT -> "已提取一页 · 换页后再次点击扫描"
        autoStatus == AutoCaptureGate.Status.COOL_DOWN ->
            if (processing) processLabel.ifBlank { "正在处理…" } else "已提取 · 换页后再次点击扫描"
        else -> "正在拍摄…"
    }

    val guideColor = when {
        mode == ScanMode.MANUAL || cameraError != null -> Color.White.copy(alpha = 0.8f)
        autoStatus == AutoCaptureGate.Status.HOLDING || autoStatus == AutoCaptureGate.Status.READY -> c.accent
        autoStatus == AutoCaptureGate.Status.ALIGNING ||
            autoStatus == AutoCaptureGate.Status.WAIT_NEXT -> c.warning
        else -> Color.White.copy(alpha = 0.6f)
    }

    MoyunScaffold(
        title = "扫描文档",
        subtitle = subtitle,
        onBack = onBack
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            // ---------------- 取景区 ----------------
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(Color.Black)
            ) {
                if (hasPermission && cameraError == null && cameraSupported) {
                    val view = previewView
                    if (view != null) {
                        androidx.compose.ui.viewinterop.AndroidView(
                            factory = { view },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }

                // 取景框
                Box(
                    Modifier
                        .fillMaxSize()
                        .padding(18.dp)
                        .border(1.5.dp, guideColor, RoundedCornerShape(10.dp))
                )

                if (!hasPermission && cameraSupported) {
                    Column(
                        Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            "文档模式需要相机权限",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White
                        )
                        TextButton(onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) }) {
                            Text("授予权限", color = c.accent)
                        }
                    }
                }

                if (cameraError != null) {
                    Column(
                        Modifier
                            .align(Alignment.Center)
                            .padding(horizontal = 32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            cameraError.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            if (cameraSupported) {
                                "仍可用「系统相机」逐页拍摄，或切到手动模式"
                            } else {
                                "可从「文档」页导入本地图片继续处理，扫描流程不会崩溃"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.7f)
                        )
                    }
                }

                // 顶部：模式切换 + 状态
                Column(
                    Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color.Black.copy(alpha = 0.42f))
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        ModePill("文档", mode == ScanMode.AUTO) {
                            when {
                                !cameraSupported -> toast("本机没有可用相机，文档模式不可用")
                                autoFailure != null -> toast(autoFailure.orEmpty())
                                else -> mode = ScanMode.AUTO
                            }
                        }
                        ModePill("手动", mode == ScanMode.MANUAL) { mode = ScanMode.MANUAL }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        statusText,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.92f),
                        modifier = Modifier
                            .background(Color.Black.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
                            .padding(horizontal = 12.dp, vertical = 5.dp)
                    )
                    if (mode == ScanMode.AUTO && !autoPaused && autoProgress > 0f) {
                        Spacer(Modifier.height(8.dp))
                        LinearProgressIndicator(
                            progress = { autoProgress },
                            modifier = Modifier
                                .width(150.dp)
                                .height(3.dp)
                                .clip(RoundedCornerShape(999.dp)),
                            color = c.accent,
                            trackColor = Color.White.copy(alpha = 0.25f)
                        )
                    }
                }

                // 底部：检测信息
                val coverage = detectedCoverage
                if (mode == ScanMode.AUTO && coverage != null) {
                    Text(
                        "纸张占画面 ${(coverage * 100).toInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.85f),
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(start = 16.dp, bottom = 14.dp)
                            .background(Color.Black.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }

                if (processing || capturing) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.45f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp)
                            Spacer(Modifier.height(10.dp))
                            Text(
                                if (capturing) "正在拍照…" else processLabel.ifBlank { "正在处理…" },
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White
                            )
                        }
                    }
                }
            }

            // ---------------- 已拍页面 ----------------
            if (pages.isNotEmpty()) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 6.dp, top = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "已拍 ${pages.size} 页",
                        style = MaterialTheme.typography.labelMedium,
                        color = c.labelSecondary
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        "点缩略图可重拍或删除",
                        style = MaterialTheme.typography.labelSmall,
                        color = c.labelTertiary
                    )
                    TextButton(
                        onClick = { clearPages() },
                        enabled = !processing
                    ) {
                        Text("清空", color = c.labelSecondary, style = MaterialTheme.typography.labelMedium)
                    }
                }
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(pages) { index, page ->
                        Box {
                            Image(
                                bitmap = page.thumbnail.asImageBitmap(),
                                contentDescription = "第 ${index + 1} 页",
                                modifier = Modifier
                                    .height(76.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(c.container8)
                                    .clickable { actionPage = index },
                                contentScale = ContentScale.Fit
                            )
                            Box(
                                Modifier
                                    .align(Alignment.TopStart)
                                    .padding(3.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(Color.Black.copy(alpha = 0.55f))
                                    .padding(horizontal = 6.dp, vertical = 1.dp)
                            ) {
                                Text(
                                    "${index + 1}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White
                                )
                            }
                            if (page.text != null) {
                                Box(
                                    Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(3.dp)
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(c.accent.copy(alpha = 0.9f))
                                        .padding(horizontal = 5.dp, vertical = 1.dp)
                                ) {
                                    Text(
                                        "字",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = c.onAccent
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
            }

            // ---------------- 控制区 ----------------
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(c.surface)
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "输出",
                        style = MaterialTheme.typography.labelSmall,
                        color = c.labelSecondary
                    )
                    Spacer(Modifier.width(8.dp))
                    ToneChip("黑白", !colorMode, enabled = !processing) { colorMode = false }
                    Spacer(Modifier.width(6.dp))
                    ToneChip("彩色", colorMode, enabled = !processing) { colorMode = true }
                    Spacer(Modifier.weight(1f))
                    ToneChip("每页 OCR", autoOcr, enabled = !processing) { autoOcr = !autoOcr }
                }

                Spacer(Modifier.height(8.dp))

                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        TextButton(
                            onClick = { launchSystemCamera(null) },
                            enabled = !processing && !capturing
                        ) {
                            Icon(
                                Icons.Rounded.CameraAlt,
                                null,
                                tint = c.labelSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.size(6.dp))
                            Text(
                                "系统相机",
                                color = c.labelSecondary,
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }

                    // 快门（自动模式下作为立即拍摄）
                    Box(
                        Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.linearGradient(listOf(c.accent, c.auroraEnd.copy(alpha = 0.9f)))
                            )
                            .padding(4.dp)
                            .clip(CircleShape)
                            .background(c.surface)
                            .padding(5.dp)
                            .clip(CircleShape)
                            .background(
                                if (!processing && !capturing) c.accent else c.labelTertiary
                            )
                            .clickable(enabled = !processing && !capturing) {
                                startCapture(autoShot = mode == ScanMode.AUTO, retake = null, fallback = latestDetection)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Rounded.CameraAlt,
                            "拍照",
                            tint = Color.White,
                            modifier = Modifier.size(26.dp)
                        )
                    }

                    Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                        if (mode == ScanMode.AUTO) {
                            TextButton(
                                onClick = {
                                    gate.reset()
                                    latestDetection = null
                                    autoStatus = AutoCaptureGate.Status.SEARCHING
                                    detectedBounds = null
                                },
                                enabled = cameraReady && autoFailure == null && !processing && !capturing
                            ) {
                                Icon(
                                    Icons.Rounded.CameraAlt,
                                    null,
                                    tint = c.labelSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.size(4.dp))
                                Text(
                                    "重新识别",
                                    color = c.labelSecondary,
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(4.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ActionChip(
                        text = "存 PNG",
                        enabled = pages.isNotEmpty() && !processing,
                        modifier = Modifier.weight(1f),
                        onClick = { savePngPages() }
                    )
                    ActionChip(
                        text = "合成 PDF",
                        icon = Icons.Rounded.PictureAsPdf,
                        enabled = pages.isNotEmpty() && !processing,
                        modifier = Modifier.weight(1f),
                        onClick = { combinePdf() }
                    )
                    ActionChip(
                        text = "OCR 识别",
                        icon = Icons.Rounded.TextFields,
                        enabled = pages.isNotEmpty() && !processing,
                        modifier = Modifier.weight(1f),
                        onClick = { runBookOcr() }
                    )
                }
                if (processing) {
                    Spacer(Modifier.height(6.dp))
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                        color = c.accent,
                        trackColor = c.container8
                    )
                }
            }
        }
    }

    // ---------------- 单页操作 ----------------
    actionPage?.let { index ->
        val page = pages.getOrNull(index)
        if (page == null) {
            LaunchedEffect(index) { actionPage = null }
        } else {
            AlertDialog(
                onDismissRequest = { actionPage = null },
                containerColor = c.surface,
                shape = RoundedCornerShape(24.dp),
                title = {
                    Text(
                        "第 ${index + 1} 页",
                        style = MaterialTheme.typography.titleLarge,
                        color = c.labelPrimary
                    )
                },
                text = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Image(
                            bitmap = page.thumbnail.asImageBitmap(),
                            contentDescription = "第 ${index + 1} 页",
                            modifier = Modifier
                                .height(150.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(c.container8),
                            contentScale = ContentScale.Fit
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            "重拍会用新照片替换本页；删除只移除本页，其余页面保持不变。",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.labelSecondary
                        )
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        actionPage = null
                        startCapture(autoShot = false, retake = index)
                    }) {
                        Text("重拍", color = c.accent)
                    }
                },
                dismissButton = {
                    Row {
                        TextButton(onClick = {
                            pages.removeAt(index).thumbnail.recycle()
                            gate.reset()
                            actionPage = null
                        }) {
                            Text("删除", color = c.danger)
                        }
                        TextButton(onClick = { actionPage = null }) {
                            Text("取消", color = c.labelSecondary)
                        }
                    }
                }
            )
        }
    }

    // ---------------- OCR 结果 ----------------
    ocrText?.let { text ->
        AlertDialog(
            onDismissRequest = { ocrText = null },
            containerColor = c.surface,
            shape = RoundedCornerShape(24.dp),
            title = {
                Text(
                    "OCR 识别结果",
                    style = MaterialTheme.typography.titleLarge,
                    color = c.labelPrimary
                )
            },
            text = {
                Column(
                    Modifier
                        .height(300.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(
                        text.ifBlank { "未识别到文字" },
                        style = MaterialTheme.typography.bodySmall,
                        color = c.labelPrimary
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { saveOcrText(text) }) {
                    Text("保存为 TXT", color = c.accent)
                }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        copyToClipboard(context, text)
                        toast("已复制")
                    }) { Text("复制", color = c.labelSecondary) }
                    TextButton(onClick = { ocrText = null }) {
                        Text("关闭", color = c.labelSecondary)
                    }
                }
            }
        )
    }

    ocrError?.let { message ->
        AlertDialog(
            onDismissRequest = { ocrError = null },
            containerColor = c.surface,
            shape = RoundedCornerShape(24.dp),
            title = {
                Text(
                    "OCR 不可用",
                    style = MaterialTheme.typography.titleLarge,
                    color = c.labelPrimary
                )
            },
            text = {
                Text(
                    "$message\n\n扫描、裁切、PNG 与 PDF 输出仍然可用。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.labelSecondary
                )
            },
            confirmButton = {
                TextButton(onClick = { ocrError = null }) {
                    Text("知道了", color = c.accent)
                }
            }
        )
    }
}

@Composable
private fun ModePill(text: String, selected: Boolean, onClick: () -> Unit) {
    val c = MoyunTheme.colors
    Box(
        Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(if (selected) c.accent else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 5.dp)
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) c.onAccent else Color.White.copy(alpha = 0.85f)
        )
    }
}

@Composable
private fun ToneChip(
    text: String,
    selected: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val c = MoyunTheme.colors
    val color = if (!enabled) c.labelTertiary else if (selected) c.accent else c.labelSecondary
    Box(
        Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(if (selected) c.accent.copy(alpha = 0.14f) else c.container8)
            .border(
                1.dp,
                if (selected) c.accent.copy(alpha = 0.6f) else Color.Transparent,
                RoundedCornerShape(999.dp)
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(text, style = MaterialTheme.typography.labelSmall, color = color)
    }
}

@Composable
private fun ActionChip(
    text: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    onClick: () -> Unit
) {
    val c = MoyunTheme.colors
    MoyunCard(
        modifier = modifier,
        onClick = if (enabled) onClick else null,
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (icon != null) {
                Icon(
                    icon,
                    null,
                    tint = if (enabled) c.accent else c.labelTertiary,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.size(5.dp))
            }
            Text(
                text,
                style = MaterialTheme.typography.labelLarge,
                color = if (enabled) c.labelPrimary else c.labelTertiary
            )
        }
    }
}

private fun copyToClipboard(context: android.content.Context, text: String) {
    runCatching {
        val manager = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
        manager.setPrimaryClip(android.content.ClipData.newPlainText("OCR", text))
    }
}

/** ProcessCameraProvider 的挂起等待封装。 */
private suspend fun android.content.Context.awaitCameraProvider(): ProcessCameraProvider? =
    suspendCancellableCoroutine { continuation ->
        val future = ProcessCameraProvider.getInstance(this)
        future.addListener(
            {
                continuation.resume(runCatching { future.get() }.getOrNull())
            },
            ContextCompat.getMainExecutor(this)
        )
    }
