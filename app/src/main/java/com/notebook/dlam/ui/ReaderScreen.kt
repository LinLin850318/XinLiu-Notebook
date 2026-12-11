package com.notebook.dlam.ui

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FormatSize
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.moyun.ui.component.EmptyState
import com.moyun.ui.component.MoyunCard
import com.moyun.ui.core.MoyunFormat
import com.moyun.ui.scaffold.MoyunScaffold
import com.moyun.ui.theme.MoyunTheme
import com.notebook.dlam.data.Document
import com.notebook.dlam.data.Store
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.Locale

/**
 * 阅读页：txt / md 文本渲染（可调字号行距，可进入编辑），pdf 用系统 PdfRenderer 逐页渲染，
 * 扫描生成的 PNG / JPG 直接按图片显示。
 */
@Composable
fun ReaderScreen(doc: Document, onBack: () -> Unit, onEdit: () -> Unit = {}) {
    val c = MoyunTheme.colors
    var fontSize by remember(doc.id) { mutableFloatStateOf(17f) }
    var lineSpacing by remember(doc.id) { mutableFloatStateOf(1.7f) }
    var showStyle by remember(doc.id) { mutableStateOf(false) }

    androidx.compose.runtime.LaunchedEffect(doc.id) { Store.markDocumentOpened(doc.id) }

    MoyunScaffold(
        title = doc.baseName,
        subtitle = "${doc.ext.uppercase()} · ${MoyunFormat.bytes(doc.size)}",
        onBack = onBack,
        topBarActions = {
            if (doc.isEditable) {
                IconButton(onClick = onEdit) {
                    Icon(
                        Icons.Rounded.Edit,
                        contentDescription = "编辑文档",
                        tint = c.accent
                    )
                }
            }
            if (!doc.isPdf && !doc.isImage) {
                IconButton(onClick = { showStyle = !showStyle }) {
                    Icon(
                        Icons.Rounded.FormatSize,
                        contentDescription = "字号与行距",
                        tint = if (showStyle) c.accent else c.labelSecondary
                    )
                }
            }
        }
    ) { padding ->
        when {
            doc.isPdf -> PdfReader(doc = doc, padding = padding)
            doc.isImage -> ImageReader(doc = doc, padding = padding)
            else -> TextReader(
                doc = doc,
                padding = padding,
                fontSize = fontSize,
                lineSpacing = lineSpacing,
                showStyle = showStyle,
                onFontSize = { fontSize = it },
                onLineSpacing = { lineSpacing = it }
            )
        }
    }
}

/** 扫描图片文档：按宽度铺满显示，可滚动。 */
@Composable
private fun ImageReader(doc: Document, padding: PaddingValues) {
    val c = MoyunTheme.colors
    val bitmap by produceState<Bitmap?>(initialValue = null, doc.id) {
        val bytes = Store.readBytes(doc)
        value = if (bytes == null) null else withContext(Dispatchers.IO) {
            runCatching {
                android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            }.getOrNull()
        }
    }

    val image = bitmap
    if (image == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = c.accent, strokeWidth = 2.dp, modifier = Modifier.size(28.dp))
        }
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 12.dp,
            end = 12.dp,
            top = padding.calculateTopPadding() + 8.dp,
            bottom = padding.calculateBottomPadding() + 16.dp
        )
    ) {
        item(key = "image") {
            Image(
                bitmap = image.asImageBitmap(),
                contentDescription = doc.name,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp)),
                contentScale = ContentScale.FillWidth
            )
        }
    }
}

@Composable
private fun TextReader(
    doc: Document,
    padding: PaddingValues,
    fontSize: Float,
    lineSpacing: Float,
    showStyle: Boolean,
    onFontSize: (Float) -> Unit,
    onLineSpacing: (Float) -> Unit
) {
    val c = MoyunTheme.colors
    val text by produceState<String?>(initialValue = null, doc.id) {
        value = Store.readTextFile(doc)
    }
    val content = text

    if (content == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = c.accent, strokeWidth = 2.dp, modifier = Modifier.size(28.dp))
        }
        return
    }

    val blocks = remember(content, doc.isMarkdown) {
        if (doc.isMarkdown) parseMarkdown(content) else parsePlainText(content)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 20.dp,
            end = 20.dp,
            top = padding.calculateTopPadding() + 8.dp,
            bottom = padding.calculateBottomPadding() + 24.dp
        )
    ) {
        if (showStyle) {
            item(key = "style-panel") {
                FontPanel(
                    fontSize = fontSize,
                    onFontSize = onFontSize,
                    lineSpacing = lineSpacing,
                    onLineSpacing = onLineSpacing
                )
                Spacer(Modifier.height(8.dp))
            }
        }
        if (blocks.isEmpty()) {
            item(key = "empty") {
                EmptyState(title = "文档没有可显示的文本", subtitle = "文件可能为空，或是二进制内容")
            }
        } else {
            itemsIndexed(blocks) { _, block ->
                MdBlockView(block = block, fontSize = fontSize, lineSpacing = lineSpacing)
            }
        }
    }
}

@Composable
private fun FontPanel(
    fontSize: Float,
    onFontSize: (Float) -> Unit,
    lineSpacing: Float,
    onLineSpacing: (Float) -> Unit
) {
    val c = MoyunTheme.colors
    MoyunCard(contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("字号", style = MaterialTheme.typography.labelLarge, color = c.labelSecondary)
            Spacer(Modifier.width(10.dp))
            Slider(
                value = fontSize,
                onValueChange = onFontSize,
                valueRange = 12f..30f,
                steps = 17,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(10.dp))
            Text("${fontSize.toInt()}", style = MaterialTheme.typography.labelLarge, color = c.accent)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("行距", style = MaterialTheme.typography.labelLarge, color = c.labelSecondary)
            Spacer(Modifier.width(10.dp))
            Slider(
                value = lineSpacing,
                onValueChange = onLineSpacing,
                valueRange = 1.2f..2.6f,
                steps = 13,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(10.dp))
            Text(
                String.format(Locale.US, "%.1f", lineSpacing),
                style = MaterialTheme.typography.labelLarge,
                color = c.accent
            )
        }
    }
}

@Composable
private fun PdfReader(doc: Document, padding: PaddingValues) {
    val c = MoyunTheme.colors
    val file = remember(doc.id) { Store.fileOf(doc) }
    var renderer by remember(doc.id) { mutableStateOf<PdfRenderer?>(null) }
    var error by remember(doc.id) { mutableStateOf<String?>(null) }

    DisposableEffect(file) {
        val descriptor = runCatching {
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        }.getOrNull()
        if (descriptor == null) {
            error = "PDF 文件无法打开"
        } else {
            renderer = runCatching { PdfRenderer(descriptor) }.getOrElse {
                runCatching { descriptor.close() }
                error = "PDF 解析失败：${it.message}"
                null
            }
        }
        onDispose {
            runCatching { renderer?.close() }
            renderer = null
        }
    }

    val pdf = renderer
    when {
        error != null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            EmptyState(title = "无法显示 PDF", subtitle = error, icon = Icons.Rounded.Warning)
        }
        pdf == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = c.accent, strokeWidth = 2.dp, modifier = Modifier.size(28.dp))
        }
        else -> {
            val screenWidthDp = LocalConfiguration.current.screenWidthDp
            val widthPx = with(LocalDensity.current) { (screenWidthDp.dp - 32.dp).toPx().toInt() }
            val mutex = remember(doc.id) { Mutex() }
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = padding.calculateTopPadding() + 8.dp,
                    bottom = padding.calculateBottomPadding() + 24.dp
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item(key = "hint") {
                    Text(
                        "PDF · ${pdf.pageCount} 页（系统 PdfRenderer 逐页渲染）",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.labelTertiary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(bottom = 2.dp)
                    )
                }
                items(pdf.pageCount) { index ->
                    PdfPage(
                        renderer = pdf,
                        index = index,
                        targetWidthPx = widthPx,
                        mutex = mutex
                    )
                }
            }
        }
    }
}

@Composable
private fun PdfPage(
    renderer: PdfRenderer,
    index: Int,
    targetWidthPx: Int,
    mutex: Mutex
) {
    val c = MoyunTheme.colors
    val bitmap by produceState<Bitmap?>(initialValue = null, index, targetWidthPx) {
        value = withContext(Dispatchers.IO) {
            mutex.withLock {
                runCatching {
                    renderer.openPage(index).use { page ->
                        val safeWidth = if (targetWidthPx > 0) targetWidthPx else page.width
                        val scale = safeWidth.toFloat() / page.width
                        val height = (page.height * scale).toInt().coerceAtLeast(1)
                        val bmp = Bitmap.createBitmap(safeWidth, height, Bitmap.Config.ARGB_8888)
                        bmp.eraseColor(android.graphics.Color.WHITE)
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        bmp
                    }
                }.getOrNull()
            }
        }
    }

    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(c.container8)
    ) {
        val image = bitmap
        if (image == null) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.707f),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = c.accent, strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
            }
        } else {
            Image(
                bitmap = image.asImageBitmap(),
                contentDescription = "第 ${index + 1} 页",
                modifier = Modifier.fillMaxWidth(),
                contentScale = ContentScale.FillWidth
            )
        }
    }
}
