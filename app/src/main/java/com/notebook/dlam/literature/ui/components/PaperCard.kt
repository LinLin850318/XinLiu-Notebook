package com.notebook.dlam.literature.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.notebook.dlam.literature.data.model.Paper
import com.notebook.dlam.literature.data.model.PaperSource
import com.moyun.ui.component.MoyunBadge
import com.moyun.ui.component.MoyunCard
import com.moyun.ui.theme.MoyunTheme

/** 数据源标识色 */
fun PaperSource.tint(): Color = Color(badgeColor)

/**
 * 统一文献卡片：用于检索结果 / 收藏 / 首页最近阅读。
 */
@Composable
fun PaperCard(
    paper: Paper,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isFavorite: Boolean = false,
    onFavoriteToggle: (() -> Unit)? = null
) {
    val c = MoyunTheme.colors
    MoyunCard(
        modifier = modifier.fillMaxWidth(),
        onClick = onClick,
        contentPadding = androidx.compose.foundation.layout.PaddingValues(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MoyunBadge(paper.source.displayName, color = paper.source.tint())
            if (paper.isOa) {
                Spacer(Modifier.width(6.dp))
                MoyunBadge("OA", color = c.success)
            }
            Spacer(Modifier.weight(1f))
            if (paper.year.isNotBlank()) {
                Text(
                    paper.year,
                    style = MaterialTheme.typography.labelMedium,
                    color = c.labelTertiary
                )
            }
            if (onFavoriteToggle != null) {
                Spacer(Modifier.width(8.dp))
                Box(
                    Modifier
                        .size(30.dp)
                        .background(c.container8, RoundedCornerShape(999.dp))
                        .clickable(onClick = onFavoriteToggle),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        if (isFavorite) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                        contentDescription = if (isFavorite) "取消收藏" else "收藏",
                        tint = if (isFavorite) c.accent else c.labelSecondary,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }
        }
        Spacer(Modifier.height(9.dp))
        Text(
            paper.title,
            style = MaterialTheme.typography.titleMedium,
            color = c.labelPrimary,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(5.dp))
        Text(
            paper.authorsDisplay(),
            style = MaterialTheme.typography.bodySmall,
            color = c.labelSecondary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(3.dp))
        Text(
            paper.journal,
            style = MaterialTheme.typography.labelMedium,
            color = c.labelTertiary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (paper.abstract.isNotBlank()) {
            Spacer(Modifier.height(7.dp))
            Text(
                paper.abstract,
                style = MaterialTheme.typography.bodySmall,
                color = c.labelSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.height(9.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (paper.citationCount > 0) {
                Text(
                    "被引 ${paper.citationCount}",
                    style = MaterialTheme.typography.labelMedium,
                    color = c.labelTertiary
                )
            }
            if (paper.doi.isNotBlank()) {
                Text(
                    "DOI ${paper.doi}",
                    style = MaterialTheme.typography.labelSmall,
                    color = c.labelTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
            }
            Spacer(Modifier.weight(1f))
            Icon(
                Icons.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = c.labelTertiary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
