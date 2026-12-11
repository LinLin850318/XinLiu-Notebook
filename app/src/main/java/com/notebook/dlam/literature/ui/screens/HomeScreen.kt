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
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.notebook.dlam.literature.data.db.ReadHistoryEntity
import com.notebook.dlam.literature.data.db.FavoriteEntity
import com.notebook.dlam.literature.data.db.toPaper
import com.notebook.dlam.literature.data.model.Paper
import com.notebook.dlam.literature.ui.components.AppTabs
import com.notebook.dlam.literature.util.Constants
import com.moyun.ui.component.AuroraCard
import com.moyun.ui.component.EmptyState
import com.moyun.ui.component.MoyunBadge
import com.moyun.ui.component.MoyunCard
import com.moyun.ui.component.MoyunListItem
import com.moyun.ui.component.SectionHeader
import com.moyun.ui.component.StatTile
import com.moyun.ui.scaffold.MoyunScaffold
import com.moyun.ui.theme.MoyunTheme

/** 首页 */
@Composable
fun HomeScreen(
    favorites: List<FavoriteEntity>,
    readHistory: List<ReadHistoryEntity>,
    onTabSelected: (Int) -> Unit,
    onSearchKeyword: (String) -> Unit,
    onOpenDetail: (Paper) -> Unit,
    onOpenLogs: () -> Unit,
    onOpenAbout: () -> Unit
) {
    val c = MoyunTheme.colors
    MoyunScaffold(
        title = "墨韵文库",
        subtitle = "MoYun Literature · 学术文献检索",
        tabs = AppTabs.items,
        selectedTab = 0,
        onTabSelected = onTabSelected,
        topBarActions = {
            Box(
                Modifier
                    .size(34.dp)
                    .background(c.container8, RoundedCornerShape(999.dp))
                    .clickable(onClick = onOpenAbout),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Info, contentDescription = "关于", tint = c.labelSecondary, modifier = Modifier.size(18.dp))
            }
        }
    ) { padding ->
        LazyColumn(
            Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                AuroraCard(
                    title = "墨韵文库 3.2",
                    subtitle = "聚合 12 个学术检索源：Crossref / OpenAlex / arXiv / PubMed / Semantic Scholar / DOAJ / bioRxiv / Europe PMC / DataCite / HAL / PLOS / CORE"
                ) {
                    Spacer(Modifier.height(14.dp))
                    Row(
                        Modifier
                            .background(
                                androidx.compose.ui.graphics.Color.White.copy(alpha = 0.20f),
                                RoundedCornerShape(999.dp)
                            )
                            .clickable { onTabSelected(1) }
                            .padding(horizontal = 16.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Rounded.Search,
                            contentDescription = null,
                            tint = androidx.compose.ui.graphics.Color.White,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "开始检索文献",
                            style = MaterialTheme.typography.labelLarge,
                            color = androidx.compose.ui.graphics.Color.White
                        )
                    }
                }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatTile(
                        label = "收藏",
                        value = favorites.size.toString(),
                        unit = "篇",
                        icon = Icons.Rounded.Bookmark,
                        modifier = Modifier.weight(1f)
                    )
                    StatTile(
                        label = "阅读",
                        value = readHistory.size.toString(),
                        unit = "次",
                        icon = Icons.Rounded.History,
                        modifier = Modifier.weight(1f)
                    )
                    StatTile(
                        label = "数据源",
                        value = "12",
                        unit = "个",
                        icon = Icons.Rounded.AutoStories,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            item {
                SectionHeader(
                    title = "热门关键词",
                    subtitle = "点击直接检索",
                    trailing = {
                        Icon(
                            Icons.Rounded.TrendingUp,
                            contentDescription = null,
                            tint = c.labelTertiary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                )
            }

            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(Constants.HOT_KEYWORDS) { keyword ->
                        Box(
                            Modifier
                                .background(c.card, RoundedCornerShape(999.dp))
                                .clickable { onSearchKeyword(keyword) }
                                .padding(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            Text(
                                keyword,
                                style = MaterialTheme.typography.labelLarge,
                                color = c.labelPrimary,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            item {
                SectionHeader(title = "最近收藏", subtitle = "最新 4 篇")
            }

            if (favorites.isEmpty()) {
                item {
                    EmptyState(
                        title = "还没有收藏文献",
                        subtitle = "检索后点击卡片右上角书签即可收藏",
                        icon = Icons.Rounded.Bookmark
                    )
                }
            } else {
                items(favorites.take(4)) { favorite ->
                    MoyunCard(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { onOpenDetail(favorite.toPaper()) },
                        contentPadding = PaddingValues(13.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            MoyunBadge("收藏", color = c.accent)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                favorite.journal,
                                style = MaterialTheme.typography.labelMedium,
                                color = c.labelTertiary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                favorite.year,
                                style = MaterialTheme.typography.labelMedium,
                                color = c.labelTertiary
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            favorite.title,
                            style = MaterialTheme.typography.titleSmall,
                            color = c.labelPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            item {
                SectionHeader(title = "工具")
            }

            item {
                MoyunCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)) {
                    MoyunListItem(
                        title = "关于墨韵文库",
                        subtitle = "版本说明 / 墨云生态 / 数据来源 / 日志与反馈",
                        icon = Icons.Rounded.Info,
                        onClick = onOpenAbout
                    )
                }
            }

            item { Spacer(Modifier.height(12.dp)) }
        }
    }
}
