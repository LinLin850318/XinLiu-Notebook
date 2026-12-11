package com.notebook.dlam.literature.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Search
import com.moyun.ui.scaffold.CapsuleTab

/**
 * 四个文献域 Tab：首页 / 搜索 / 阅读 / 书架；主题、语言与更新统一由宿主「我的」承载。
 * 使用墨云统一胶囊底栏（[com.moyun.ui.scaffold.MoyunScaffold]）。
 *
 * ## 索引是跨文件契约，改动必须同步
 *
 * | 索引 | Tab | 承载内容 | selectedTab 引用点 |
 * |---|---|---|---|
 * | 0 | 首页 | 学术检索首页 | HomeScreen |
 * | 1 | 搜索 | 多源检索 | SearchScreen |
 * | 2 | 阅读 | 新闻 / 金句 / 古典语料（入口页） | NewsScreen / QuotesScreen / PoetryScreen |
 * | 3 | 书架 | 收藏 / 历史（入口页） | FavoritesScreen / HistoryScreen |
 * | 4 | 我的 | 已上交宿主 ProfileScreen，不再在文献域重复 | 无 |
 *
 * 由 8 项压到 4 项：新闻+金句+语料 合并进「阅读」，收藏+历史 合并进「书架」，
 * 各自做成入口页；点进去是整页（底栏仍高亮所属 Tab）。
 */
object AppTabs {
    val items: List<CapsuleTab> = listOf(
        CapsuleTab("首页", Icons.Rounded.Home),
        CapsuleTab("搜索", Icons.Rounded.Search),
        CapsuleTab("阅读", Icons.Rounded.AutoStories),
        CapsuleTab("书架", Icons.Rounded.BookmarkBorder, Icons.Rounded.Bookmark)
    )
}
