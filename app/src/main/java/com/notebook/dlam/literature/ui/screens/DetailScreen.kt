package com.notebook.dlam.literature.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.notebook.dlam.literature.data.model.Paper
import com.notebook.dlam.literature.data.repository.PdfDownloader
import com.notebook.dlam.literature.ui.components.PaperCard
import com.notebook.dlam.literature.ui.components.copyText
import com.notebook.dlam.literature.ui.components.openUrl
import com.notebook.dlam.literature.ui.components.tint
import com.notebook.dlam.literature.ui.components.toast
import com.notebook.dlam.literature.util.NetworkResult
import com.notebook.dlam.literature.util.citationText
import com.notebook.dlam.literature.util.doiLink
import com.moyun.ui.component.MoyunBadge
import com.moyun.ui.component.MoyunCard
import com.moyun.ui.component.MoyunDivider
import com.moyun.ui.component.MoyunPillButton
import com.moyun.ui.component.MoyunValueRow
import com.moyun.ui.component.SectionHeader
import com.moyun.ui.scaffold.MoyunScaffold
import com.moyun.ui.theme.MoyunTheme
import kotlinx.coroutines.launch
import java.io.File

/** 文献详情页：摘要、作者、期刊、DOI、收藏、下载 PDF、原文链接、引用复制 */
@Composable
fun DetailScreen(
    paper: Paper,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    onBack: () -> Unit,
    onRead: (String) -> Unit
) {
    val c = MoyunTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val pdfUrl = remember(paper) {
        paper.pdfUrl ?: paper.fullTextUrl?.takeIf { it.endsWith(".pdf", ignoreCase = true) }
    }
    var downloading by remember { mutableStateOf(false) }
    var progress by remember { mutableIntStateOf(0) }
    var localFile by remember(paper) {
        mutableStateOf(pdfUrl?.let { PdfDownloader.findDownloaded(context, it) })
    }

    fun startDownload(thenRead: Boolean) {
        val url = pdfUrl
        if (url == null) {
            context.toast("该文献没有可直接下载的 PDF 链接，可尝试「原文」")
            return
        }
        if (downloading) return
        scope.launch {
            downloading = true
            progress = 0
            when (val result = PdfDownloader.download(context, url) { value ->
                progress = if (value < 0) 0 else value
            }) {
                is NetworkResult.Success -> {
                    localFile = result.data
                    context.toast("PDF 已下载（${result.data.length() / 1024} KB）")
                    if (thenRead) onRead(result.data.path)
                }

                is NetworkResult.Error -> context.toast(result.message)
            }
            downloading = false
        }
    }

    MoyunScaffold(
        title = "文献详情",
        subtitle = paper.source.displayName,
        onBack = onBack,
        topBarActions = {
            TextButton(onClick = onToggleFavorite) {
                Icon(
                    if (isFavorite) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                    contentDescription = if (isFavorite) "取消收藏" else "收藏",
                    tint = if (isFavorite) c.accent else c.labelSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
        ) {
            Spacer(Modifier.height(6.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                MoyunBadge(paper.source.displayName, color = paper.source.tint())
                if (paper.isOa) MoyunBadge("开放获取", color = c.success)
                paper.alternativeSources.forEach { source ->
                    MoyunBadge(source.displayName, color = source.tint())
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                paper.title,
                style = MaterialTheme.typography.headlineSmall,
                color = c.labelPrimary
            )
            Spacer(Modifier.height(8.dp))
            Text(
                paper.authors.joinToString(", ").ifBlank { "未知作者" },
                style = MaterialTheme.typography.bodyMedium,
                color = c.labelSecondary
            )
            Spacer(Modifier.height(6.dp))
            Text(
                buildString {
                    if (paper.journal.isNotBlank()) append(paper.journal)
                    if (paper.year.isNotBlank()) append(" · ").append(paper.year)
                    if (paper.category.isNotBlank()) append(" · ").append(paper.category)
                },
                style = MaterialTheme.typography.labelMedium,
                color = c.labelTertiary
            )

            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (localFile != null) {
                    MoyunPillButton(
                        text = "阅读 PDF",
                        icon = Icons.Rounded.AutoStories,
                        onClick = { localFile?.let { onRead(it.path) } }
                    )
                } else {
                    MoyunPillButton(
                        text = if (downloading) "下载中 $progress%" else "下载 PDF",
                        icon = Icons.Rounded.Download,
                        onClick = { startDownload(false) }
                    )
                }
                MoyunPillButton(
                    text = "原文",
                    icon = Icons.Rounded.OpenInNew,
                    filled = false,
                    onClick = {
                        val url = paper.fullTextUrl
                            ?: paper.pdfUrl
                            ?: doiLink(paper.doi)
                        context.openUrl(url)
                    }
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MoyunPillButton(
                    text = "复制引用",
                    icon = Icons.Rounded.ContentCopy,
                    filled = false,
                    onClick = {
                        context.copyText(
                            "citation",
                            citationText(paper.authors, paper.title, paper.journal, paper.year, paper.doi)
                        )
                    }
                )
                if (localFile == null && pdfUrl != null) {
                    MoyunPillButton(
                        text = "下载并阅读",
                        filled = false,
                        onClick = { startDownload(true) }
                    )
                }
            }

            if (downloading) {
                Spacer(Modifier.height(10.dp))
                LinearProgressIndicator(
                    progress = { progress / 100f },
                    modifier = Modifier.fillMaxWidth(),
                    color = c.accent,
                    trackColor = c.container8
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "正在下载 PDF 到本地（应用私有目录）…",
                    style = MaterialTheme.typography.labelSmall,
                    color = c.labelSecondary
                )
            }

            itemDivider()

            SectionHeader(title = "摘要")
            if (paper.abstract.isBlank()) {
                Text(
                    "该来源未提供摘要，可点击「原文」查看出版方页面。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.labelTertiary,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            } else {
                Text(
                    paper.abstract,
                    style = MaterialTheme.typography.bodyLarge,
                    color = c.labelPrimary,
                    modifier = Modifier.padding(vertical = 6.dp)
                )
            }

            itemDivider()

            SectionHeader(title = "元数据")
            MoyunCard(
                Modifier.fillMaxWidth(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp, vertical = 8.dp)
            ) {
                MoyunValueRow("期刊", paper.journal.ifBlank { "--" })
                MoyunDivider()
                MoyunValueRow("年份", paper.year.ifBlank { "--" })
                MoyunDivider()
                MoyunValueRow("被引", paper.citationCount.toString())
                MoyunDivider()
                MoyunValueRow("参考文献", paper.referenceCount.toString())
                MoyunDivider()
                MoyunValueRow("DOI", paper.doi.ifBlank { "--" })
                if (paper.doi.isNotBlank()) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp),
                        horizontalArrangement = Arrangement.End
                    ) {
                        Text(
                            "复制 DOI",
                            style = MaterialTheme.typography.labelLarge,
                            color = c.accent,
                            modifier = Modifier
                                .clickable { context.copyText("DOI", paper.doi) }
                                .padding(6.dp)
                        )
                    }
                }
            }

            itemDivider()

            SectionHeader(title = "该文献")
            PaperCard(
                paper = paper,
                onClick = { },
                isFavorite = isFavorite,
                onFavoriteToggle = onToggleFavorite
            )

            Spacer(Modifier.height(24.dp))
            Text(
                "数据来源：${paper.source.displayName} · 墨韵文库仅聚合公开学术元数据",
                style = MaterialTheme.typography.labelSmall,
                color = c.labelTertiary,
                modifier = Modifier.padding(bottom = 24.dp)
            )
        }
    }
}

@Composable
private fun itemDivider() {
    Spacer(Modifier.height(10.dp))
    androidx.compose.material3.HorizontalDivider(color = MoyunTheme.colors.divider)
}
