package com.notebook.dlam.literature.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.notebook.dlam.literature.data.model.GoldenQuote
import com.notebook.dlam.literature.data.source.QuoteFeed
import com.moyun.ui.component.MoyunBadge
import com.moyun.ui.component.MoyunCard
import com.moyun.ui.scaffold.CapsuleTab
import com.moyun.ui.scaffold.MoyunScaffold
import com.moyun.ui.theme.MoyunTheme

/**
 * 金句收藏。
 *
 * 补全「只存不显示」的功能缺口：收藏 id 一直写进 SQLite（quote_favorites），
 * 但此前没有任何页面能回看。数据源用 [QuoteFeed] 的合并结果，
 * 因此在线语料更新后，已收藏条目的正文与出处也会跟着更新；
 * 若某条在合并结果里已不存在则跳过，不显示空白占位。
 */
@Composable
fun QuoteFavoritesScreen(
    tabs: List<CapsuleTab>,
    selectedTab: Int,
    quoteIds: List<String>,
    onTabSelected: (Int) -> Unit,
) {
    val c = MoyunTheme.colors
    val context = LocalContext.current
    val all = remember(context) { QuoteFeed.current().ifEmpty { QuoteFeed.load(context) } }
    val wanted = remember(quoteIds, all) {
        val byId = all.associateBy { it.id }
        quoteIds.mapNotNull { byId[it] }
    }

    MoyunScaffold(
        title = "金句收藏",
        subtitle = "共 ${wanted.size} 条",
        tabs = tabs,
        selectedTab = selectedTab,
        onTabSelected = onTabSelected,
    ) { padding ->
        if (wanted.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("还没有收藏金句", style = MaterialTheme.typography.titleMedium, color = c.labelSecondary)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "在「阅读 → 人民日报金句」里点书签图标即可收藏",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.labelTertiary,
                    )
                }
            }
            return@MoyunScaffold
        }
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(wanted, key = { it.id }) { QuoteFavCard(it) }
        }
    }
}

@Composable
private fun QuoteFavCard(q: GoldenQuote) {
    val c = MoyunTheme.colors
    MoyunCard(Modifier.fillMaxWidth()) {
        Text(q.text, style = MaterialTheme.typography.bodyLarge, color = c.labelPrimary)
        Spacer(Modifier.height(8.dp))
        val byline = listOfNotNull(q.article.ifBlank { null }, q.author.ifBlank { null }).joinToString(" · ")
        Text(
            text = "—— ${q.sourceLabel()}" + if (byline.isNotBlank()) "  $byline" else "",
            style = MaterialTheme.typography.labelSmall,
            color = c.labelSecondary,
        )
        if (q.topic.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            MoyunBadge(text = q.topic, color = c.accent)
        }
    }
}
