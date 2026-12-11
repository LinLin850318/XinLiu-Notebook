package com.notebook.dlam.literature.ui.screens

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.notebook.dlam.literature.data.repository.PdfDownloader
import com.notebook.dlam.literature.live.LiveStatus
import com.notebook.dlam.literature.ui.components.toast
import com.moyun.ui.component.EmptyState
import com.moyun.ui.scaffold.MoyunScaffold
import com.moyun.ui.theme.MoyunTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/**
 * 阅读页：系统 [PdfRenderer] 逐页渲染 + 双指缩放。
 *
 * 渲染失败的 PDF（加密 / 非标准）给出「系统打开」兜底，保证一定能看到内容。
 */
@Composable
fun ReaderScreen(
    title: String,
    filePath: String,
    onBack: () -> Unit
) {
    val c = MoyunTheme.colors
    val context = LocalContext.current
    val file = remember(filePath) { File(filePath) }
    var renderer by remember { mutableStateOf<PdfRenderer?>(null) }
    var pageCount by remember { mutableIntStateOf(0) }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }
    val mutex = remember { Mutex() }

    val density = LocalDensity.current
    val configuration = LocalConfiguration.current
    val widthPx = with(density) {
        (configuration.screenWidthDp.dp - 20.dp).toPx().toInt().coerceAtLeast(320)
    }

    DisposableEffect(filePath) {
        // 实况通知：进入阅读页上报「阅读中」，离开撤岛/取消本地兜底通知
        LiveStatus.reading(title)
        onDispose {
            renderer?.let { runCatching { it.close() } }
            renderer = null
            LiveStatus.idle()
        }
    }

    LaunchedEffect(filePath) {
        loading = true
        val opened = withContext(Dispatchers.IO) {
            runCatching {
                val descriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
                val pdf = PdfRenderer(descriptor)
                pdf to pdf.pageCount
            }
        }
        opened.onSuccess { (pdf, count) ->
            renderer = pdf
            pageCount = count
            error = null
        }.onFailure {
            error = it.message ?: "PDF 渲染器初始化失败"
        }
        loading = false
    }

    MoyunScaffold(
        title = title,
        subtitle = if (pageCount > 0) "PDF · 共 $pageCount 页 · 双指缩放" else "PDF 阅读",
        onBack = onBack,
        topBarActions = {
            TextButton(
                onClick = {
                    PdfDownloader.openWithSystem(context, file).onFailure {
                        context.toast("无法用系统应用打开：${it.message}")
                    }
                }
            ) {
                Icon(
                    Icons.Rounded.OpenInNew,
                    contentDescription = null,
                    tint = c.accent,
                    modifier = Modifier.size(17.dp)
                )
                Spacer(Modifier.size(4.dp))
                Text("系统打开", style = MaterialTheme.typography.labelLarge, color = c.accent)
            }
        }
    ) { padding ->
        when {
            loading -> {
                Box(
                    Modifier
                        .fillMaxSize()
                        .padding(padding),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = c.accent, modifier = Modifier.size(30.dp))
                        Spacer(Modifier.height(10.dp))
                        Text("正在解析 PDF…", style = MaterialTheme.typography.bodySmall, color = c.labelSecondary)
                    }
                }
            }

            renderer == null || pageCount == 0 -> {
                Box(
                    Modifier
                        .fillMaxSize()
                        .padding(padding),
                    contentAlignment = Alignment.Center
                ) {
                    EmptyState(
                        title = "无法内置渲染该 PDF",
                        subtitle = error ?: "文件可能已损坏或加密",
                        icon = Icons.Rounded.Description
                    )
                }
            }

            else -> {
                val pdf = renderer ?: return@MoyunScaffold
                LazyColumn(
                    Modifier
                        .fillMaxSize()
                        .padding(padding),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items((0 until pageCount).toList(), key = { it }) { index ->
                        PdfPage(
                            renderer = pdf,
                            index = index,
                            widthPx = widthPx,
                            mutex = mutex
                        )
                    }
                    item { Spacer(Modifier.height(16.dp)) }
                }
            }
        }
    }
}

/** 单页渲染 + 缩放；每页独立缩放态，避免整本联动。 */
@Composable
private fun PdfPage(
    renderer: PdfRenderer,
    index: Int,
    widthPx: Int,
    mutex: Mutex
) {
    val c = MoyunTheme.colors
    val bitmap by produceState<Bitmap?>(null, renderer, index, widthPx) {
        value = withContext(Dispatchers.IO) {
            mutex.withLock {
                runCatching {
                    renderer.openPage(index).use { page ->
                        val scale = widthPx.toFloat() / page.width.toFloat()
                        val height = (page.height * scale).toInt().coerceAtLeast(1)
                        val bmp = Bitmap.createBitmap(widthPx, height, Bitmap.Config.ARGB_8888)
                        bmp.eraseColor(AndroidColor.WHITE)
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        bmp
                    }
                }.getOrNull()
            }
        }
    }

    var zoom by remember(index) { mutableFloatStateOf(1f) }
    var offset by remember(index) { mutableStateOf(Offset.Zero) }
    val transformState = rememberTransformableState { zoomChange, panChange, _ ->
        zoom = (zoom * zoomChange).coerceIn(1f, 5f)
        offset = if (zoom <= 1f) Offset.Zero else offset + panChange
    }

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    scaleX = zoom
                    scaleY = zoom
                    translationX = offset.x
                    translationY = offset.y
                },
            contentAlignment = Alignment.Center
        ) {
            val image = bitmap
            if (image == null) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(360.dp)
                        .background(c.card, RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = c.accent, modifier = Modifier.size(24.dp))
                }
            } else {
                Image(
                    bitmap = image.asImageBitmap(),
                    contentDescription = "第 ${index + 1} 页",
                    contentScale = ContentScale.FillWidth,
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformable(transformState)
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            "第 ${index + 1} / ${renderer.pageCount} 页" + if (zoom > 1f) " · ${"%.1f".format(zoom)}x" else "",
            style = MaterialTheme.typography.labelSmall,
            color = c.labelTertiary
        )
    }
}
