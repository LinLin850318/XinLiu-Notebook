package com.notebook.dlam.literature.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.notebook.dlam.literature.data.model.NewsItem
import com.notebook.dlam.literature.data.repository.NewsRepository
import com.notebook.dlam.literature.data.source.NewsFeeds
import com.notebook.dlam.literature.util.AppLanguage
import com.notebook.dlam.literature.util.ScriptConverter
import com.notebook.dlam.literature.util.UiText
import com.moyun.ui.component.MoyunBadge
import com.moyun.ui.scaffold.CapsuleTab
import com.moyun.ui.scaffold.MoyunScaffold
import com.moyun.ui.theme.MoyunTheme

/**
 * 新闻页。
 *
 * 只展示订阅源自带的标题与摘要，点击跳源站——**不抓正文**，这是版权边界。
 * 停更源（人民网）会在条目上如实标注，不伪装成实时新闻。
 */
@Composable
fun NewsScreen(
    tabs: List<CapsuleTab>,
    selectedTab: Int,
    lang: AppLanguage,
    onTabSelected: (Int) -> Unit,
    repository: NewsRepository = remember { NewsRepository() },
) {
    val c = MoyunTheme.colors
    val context = LocalContext.current
    var items by remember { mutableStateOf<List<NewsItem>>(emptyList()) }
    var failed by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var succeeded by remember { mutableStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    var topic by remember { mutableStateOf("全部") }
    var tick by remember { mutableStateOf(0) }

    LaunchedEffect(tick) {
        loading = true
        val r = repository.fetch()
        items = r.items
        failed = r.failed
        succeeded = r.succeeded.size
        loading = false
    }

    val shown = if (topic == "全部") items else items.filter { it.topic == topic }

    MoyunScaffold(
        title = UiText.of(lang, UiText.K_NEWS_TITLE),
        subtitle = UiText.of(lang, UiText.K_NEWS_SUB),
        tabs = tabs,
        selectedTab = selectedTab,
        onTabSelected = onTabSelected,
        topBarActions = {
            Box(
                Modifier.size(34.dp)
                    .background(c.container8, RoundedCornerShape(999.dp))
                    .clickable { tick++ },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = UiText.of(lang, UiText.K_REFRESH), tint = c.labelSecondary, modifier = Modifier.size(18.dp))
            }
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(newsTopicsOf(items)) { name ->
                    val on = name == topic
                    Box(
                        Modifier.clickable { topic = name }
                            .background(if (on) c.accent else c.container8, RoundedCornerShape(999.dp))
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Text(name, style = MaterialTheme.typography.labelMedium, color = if (on) c.onAccent else c.labelSecondary)
                    }
                }
            }

            if (failed.isNotEmpty()) {
                Text(
                    text = "已聚合 $succeeded 个源；${failed.size} 个源${UiText.of(lang, UiText.K_FAILED_PREFIX)}：" +
                        failed.joinToString("、") { it.first },
                    style = MaterialTheme.typography.labelSmall,
                    color = c.warning,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
                )
            }

            when {
                loading && items.isEmpty() -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(UiText.of(lang, UiText.K_LOADING), style = MaterialTheme.typography.bodySmall, color = c.labelTertiary)
                    }
                }
                shown.isEmpty() -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(UiText.of(lang, UiText.K_EMPTY_NEWS), style = MaterialTheme.typography.titleMedium, color = c.labelSecondary)
                            Spacer(Modifier.height(6.dp))
                            Text(UiText.of(lang, UiText.K_EMPTY_HINT), style = MaterialTheme.typography.bodySmall, color = c.labelTertiary)
                        }
                    }
                }
                else -> LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(shown, key = { it.identityKey() }) { item ->
                        NewsCard(item = item, lang = lang, onOpen = {
                            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(item.link))) }
                        })
                    }
                }
            }
        }
    }
}

@Composable
private fun NewsCard(item: NewsItem, lang: AppLanguage, onOpen: () -> Unit) {
    val c = MoyunTheme.colors
    Column(
        Modifier.fillMaxWidth()
            .background(c.card, RoundedCornerShape(14.dp))
            .clickable(onClick = onOpen)
            .padding(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MoyunBadge(text = item.feedName, color = c.accent)
            Spacer(Modifier.width(6.dp))
            if (item.stale) {
                MoyunBadge(text = UiText.of(lang, UiText.K_STALE_WARN), color = c.warning)
                Spacer(Modifier.width(6.dp))
            }
            if (item.publishedLabel.isNotBlank()) {
                Text(item.publishedLabel, style = MaterialTheme.typography.labelSmall, color = c.labelTertiary, maxLines = 1)
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = applyScript(item.title, lang),
            style = MaterialTheme.typography.titleSmall,
            color = c.labelPrimary,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis
        )
        if (item.summary.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = applyScript(item.summary, lang),
                style = MaterialTheme.typography.bodySmall,
                color = c.labelSecondary,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.height(8.dp))
        Text("▸ " + UiText.of(lang, UiText.K_OPEN_SOURCE), style = MaterialTheme.typography.labelSmall, color = c.accent)
    }
}

/** 简繁转换在渲染层做；外语暂不译新闻（版权边界：不做外文新闻译文库）。 */
private fun applyScript(text: String, lang: AppLanguage): String = when (lang) {
    AppLanguage.TRADITIONAL -> ScriptConverter.toTraditional(text)
    AppLanguage.ENGLISH, AppLanguage.FRENCH -> text
    AppLanguage.SIMPLIFIED -> text
}

/** 只列出真的有内容的主题，避免出现空 chip。 */
private fun newsTopicsOf(items: List<NewsItem>): List<String> {
    val present = items.map { it.topic }.toSet()
    return NewsFeeds.TOPICS.filter { it == "全部" || it in present }
}
