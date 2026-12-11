package com.notebook.dlam.literature.ui.screens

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
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.notebook.dlam.literature.data.db.ReadHistoryEntity
import com.notebook.dlam.literature.data.db.SearchHistoryEntity
import com.notebook.dlam.literature.ui.components.AppTabs
import com.notebook.dlam.literature.ui.components.formatDate
import com.moyun.ui.component.EmptyState
import com.moyun.ui.component.MoyunCard
import com.moyun.ui.component.MoyunDivider
import com.moyun.ui.component.MoyunListItem
import com.moyun.ui.component.SectionHeader
import com.moyun.ui.scaffold.MoyunScaffold
import com.moyun.ui.theme.MoyunTheme

/** 历史页：搜索历史 + 阅读历史 */
@Composable
fun HistoryScreen(
    searchHistory: List<SearchHistoryEntity>,
    readHistory: List<ReadHistoryEntity>,
    onTabSelected: (Int) -> Unit,
    onKeywordClick: (String) -> Unit,
    onOpenRead: (String) -> Unit,
    onRemoveKeyword: (String) -> Unit,
    onClearSearch: () -> Unit,
    onClearRead: () -> Unit
) {
    val c = MoyunTheme.colors
    MoyunScaffold(
        title = "历史",
        subtitle = "搜索 ${searchHistory.size} 条 · 阅读 ${readHistory.size} 条",
        tabs = AppTabs.items,
        selectedTab = 3,
        onTabSelected = onTabSelected
    ) { padding ->
        LazyColumn(
            Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                SectionHeader(
                    title = "搜索历史",
                    subtitle = "最多保留 50 条",
                    trailing = {
                        if (searchHistory.isNotEmpty()) {
                            TextButton(onClick = onClearSearch) {
                                Text("清空", style = MaterialTheme.typography.labelMedium, color = c.danger)
                            }
                        }
                    }
                )
            }

            if (searchHistory.isEmpty()) {
                item {
                    EmptyState(
                        title = "暂无搜索历史",
                        subtitle = "检索过的关键词会自动记录",
                        icon = Icons.Rounded.Search
                    )
                }
            } else {
                item {
                    Column(Modifier.fillMaxWidth()) {
                        searchHistory.chunked(3).forEach { rowItems ->
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 3.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                rowItems.forEach { entity ->
                                    Row(
                                        Modifier
                                            .background(c.card, RoundedCornerShape(999.dp))
                                            .clickable { onKeywordClick(entity.keyword) }
                                            .padding(start = 13.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            entity.keyword,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = c.labelPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(Modifier.width(2.dp))
                                        Box(
                                            Modifier
                                                .size(18.dp)
                                                .clickable { onRemoveKeyword(entity.keyword) },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                Icons.Rounded.Close,
                                                contentDescription = "删除",
                                                tint = c.labelTertiary,
                                                modifier = Modifier.size(13.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                SectionHeader(
                    title = "阅读历史",
                    subtitle = "打开过详情的文献",
                    trailing = {
                        if (readHistory.isNotEmpty()) {
                            TextButton(onClick = onClearRead) {
                                Text("清空", style = MaterialTheme.typography.labelMedium, color = c.danger)
                            }
                        }
                    }
                )
            }

            if (readHistory.isEmpty()) {
                item {
                    EmptyState(
                        title = "还没有阅读记录",
                        subtitle = "从搜索结果进入详情页后自动记录",
                        icon = Icons.Rounded.History
                    )
                }
            } else {
                item {
                    MoyunCard(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        readHistory.forEachIndexed { index, entity ->
                            MoyunListItem(
                                title = entity.title,
                                subtitle = "${entity.journal.ifBlank { "未知来源" }} · ${formatDate(entity.readAt)}",
                                icon = Icons.Rounded.History,
                                onClick = { onOpenRead(entity.doi) }
                            )
                            if (index != readHistory.lastIndex) MoyunDivider(indent = 52)
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(12.dp)) }
        }
    }
}
