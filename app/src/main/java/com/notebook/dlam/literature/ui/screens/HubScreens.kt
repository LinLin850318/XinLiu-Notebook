package com.notebook.dlam.literature.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Article
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.moyun.ui.component.AuroraCard
import com.moyun.ui.component.MoyunCard
import com.moyun.ui.scaffold.CapsuleTab
import com.moyun.ui.scaffold.MoyunScaffold
import com.moyun.ui.theme.MoyunTheme

/**
 * 「阅读」聚合入口。
 *
 * 底栏从 8 项压到 5 项后，新闻 / 金句 / 语料三个内容域不再各占一格，
 * 统一收进「阅读」：这里只做入口分发，点进去是各自完整的页面（整页入栈，
 * 底栏仍高亮「阅读」），不把三个页面塞进同一个 Scaffold 里嵌套两层顶栏。
 */
@Composable
fun ReadingHubScreen(
    tabs: List<CapsuleTab>,
    selectedTab: Int,
    onTabSelected: (Int) -> Unit,
    onOpenNews: () -> Unit,
    onOpenQuotes: () -> Unit,
    onOpenPoetry: () -> Unit,
) {
    val c = MoyunTheme.colors
    MoyunScaffold(
        title = "阅读",
        subtitle = "新闻 · 金句 · 古典语料",
        tabs = tabs,
        selectedTab = selectedTab,
        onTabSelected = onTabSelected,
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                AuroraCard(
                    title = "今日可读",
                    subtitle = "三个内容域，全部来自公开源与公有领域语料",
                ) {
                    Text(
                        "新闻只呈现订阅源自带的标题与摘要并跳转原文；金句逐条附日期版面可核验；" +
                            "古典语料按分片按需加载。",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.labelSecondary,
                    )
                }
            }
            item {
                HubEntry(
                    icon = Icons.Rounded.TrendingUp,
                    title = "新闻",
                    subtitle = "中新网 · 华尔街日报 · cnBeta · 爱范儿 · 少数派",
                    onClick = onOpenNews,
                )
            }
            item {
                HubEntry(
                    icon = Icons.Rounded.AutoStories,
                    title = "人民日报金句",
                    subtitle = "逐条附日期与版面，可回原文核验",
                    onClick = onOpenQuotes,
                )
            }
            item {
                HubEntry(
                    icon = Icons.Rounded.Article,
                    title = "古典语料",
                    subtitle = "诗词 · 散文 · 剧本",
                    onClick = onOpenPoetry,
                )
            }
        }
    }
}

/** 「书架」聚合入口：收藏与历史合并成一格。 */
@Composable
fun ShelfHubScreen(
    tabs: List<CapsuleTab>,
    selectedTab: Int,
    favoriteCount: Int,
    historyCount: Int,
    onTabSelected: (Int) -> Unit,
    onOpenFavorites: () -> Unit,
    onOpenHistory: () -> Unit,
    quoteFavoriteCount: Int = 0,
    onOpenQuoteFavorites: () -> Unit = {},
) {
    val c = MoyunTheme.colors
    MoyunScaffold(
        title = "书架",
        subtitle = "收藏 $favoriteCount 篇 · 历史 $historyCount 条",
        tabs = tabs,
        selectedTab = selectedTab,
        onTabSelected = onTabSelected,
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                HubEntry(
                    icon = Icons.Rounded.AutoStories,
                    title = "收藏",
                    subtitle = "共 $favoriteCount 篇文献",
                    onClick = onOpenFavorites,
                )
            }
            item {
                HubEntry(
                    icon = Icons.Rounded.Article,
                    title = "历史",
                    subtitle = "搜索与阅读记录，共 $historyCount 条",
                    onClick = onOpenHistory,
                )
            }
            item {
                HubEntry(
                    icon = Icons.Rounded.AutoStories,
                    title = "金句收藏",
                    subtitle = "共 $quoteFavoriteCount 条",
                    onClick = onOpenQuoteFavorites,
                )
            }
        }
    }
}

@Composable
private fun HubEntry(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    val c = MoyunTheme.colors
    MoyunCard(modifier = Modifier.fillMaxWidth(), onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = c.accent, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = c.labelPrimary)
                Spacer(Modifier.height(2.dp))
                Text(
                    subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = c.labelTertiary,
                    maxLines = 2,
                )
            }
            Icon(Icons.Rounded.KeyboardArrowRight, null, tint = c.labelTertiary, modifier = Modifier.size(20.dp))
        }
    }
}