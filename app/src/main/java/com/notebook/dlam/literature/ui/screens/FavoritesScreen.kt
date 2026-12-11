package com.notebook.dlam.literature.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.notebook.dlam.literature.data.db.FavoriteEntity
import com.notebook.dlam.literature.data.db.toPaper
import com.notebook.dlam.literature.data.model.Paper
import com.notebook.dlam.literature.ui.components.AppTabs
import com.notebook.dlam.literature.ui.components.PaperCard
import com.moyun.ui.component.EmptyState
import com.moyun.ui.scaffold.MoyunScaffold
import com.moyun.ui.theme.MoyunTheme

/** 收藏页 */
@Composable
fun FavoritesScreen(
    favorites: List<FavoriteEntity>,
    onTabSelected: (Int) -> Unit,
    onOpenDetail: (Paper) -> Unit,
    onRemove: (String) -> Unit,
    onClear: () -> Unit
) {
    val c = MoyunTheme.colors
    MoyunScaffold(
        title = "收藏",
        subtitle = "共 ${favorites.size} 篇文献",
        tabs = AppTabs.items,
        selectedTab = 3,
        onTabSelected = onTabSelected
    ) { padding ->
        LazyColumn(
            Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (favorites.isEmpty()) {
                item {
                    EmptyState(
                        title = "收藏夹是空的",
                        subtitle = "在搜索结果或详情页点击书签即可收藏",
                        icon = Icons.Rounded.Bookmark
                    )
                }
            } else {
                item {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        androidx.compose.material3.TextButton(onClick = onClear) {
                            Text(
                                "清空全部收藏",
                                style = MaterialTheme.typography.labelMedium,
                                color = c.danger
                            )
                        }
                    }
                }
                items(favorites, key = { it.doi }) { favorite ->
                    val paper = favorite.toPaper()
                    PaperCard(
                        paper = paper,
                        onClick = { onOpenDetail(paper) },
                        isFavorite = true,
                        onFavoriteToggle = { onRemove(favorite.doi) }
                    )
                }
            }
            item { Spacer(Modifier.height(12.dp)) }
        }
    }
}
