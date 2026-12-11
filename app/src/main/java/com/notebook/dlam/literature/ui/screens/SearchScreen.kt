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
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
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
import com.notebook.dlam.literature.data.db.FavoriteEntity
import com.notebook.dlam.data.Store
import com.notebook.dlam.literature.data.model.Paper
import com.notebook.dlam.literature.data.model.PaperSource
import com.notebook.dlam.literature.data.repository.PaperRepository
import com.notebook.dlam.literature.data.source.SourceHealth
import com.notebook.dlam.literature.live.LiveStatus
import com.notebook.dlam.literature.ui.components.AppTabs
import com.notebook.dlam.literature.ui.components.CategoryPills
import com.notebook.dlam.literature.ui.components.MoyunSearchField
import com.notebook.dlam.literature.ui.components.PaperCard
import com.notebook.dlam.literature.ui.components.toast
import com.notebook.dlam.literature.util.Constants
import com.notebook.dlam.literature.util.NetworkResult
import com.notebook.dlam.literature.util.favoriteKey
import com.moyun.ui.component.EmptyState
import com.moyun.ui.component.MoyunPillButton
import com.moyun.ui.scaffold.MoyunScaffold
import com.moyun.ui.theme.MoyunTheme
import kotlinx.coroutines.launch

/** 搜索页：多源并行检索 + 分类筛选 + 分页加载 */
@Composable
fun SearchScreen(
    seedKeyword: String,
    onSeedConsumed: () -> Unit,
    onTabSelected: (Int) -> Unit,
    favorites: List<FavoriteEntity>,
    onOpenDetail: (Paper) -> Unit,
    onToggleFavorite: (Paper) -> Unit
) {
    val c = MoyunTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repository = remember { PaperRepository.instance }
    val store = remember { Store.library }

    var query by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(PaperRepository.Category.ALL) }
    var results by remember { mutableStateOf<List<Paper>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var loadingMore by remember { mutableStateOf(false) }
    var page by remember { mutableIntStateOf(1) }
    var hasMore by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var searched by remember { mutableStateOf(false) }

    // 数据源筛选：默认全选；点胶囊可临时排除某个源（单源降级不影响其它源）
    val allSources = remember { PaperRepository.instance.allSources() }
    var excludedSources by remember { mutableStateOf<Set<PaperSource>>(emptySet()) }
    val enabledSources: Set<PaperSource>? = remember(excludedSources) {
        if (excludedSources.isEmpty()) null
        else allSources.map { it.source }.toSet() - excludedSources
    }
    val sourceStatuses by SourceHealth.statuses.collectAsState()

    val favoriteDois = remember(favorites) { favorites.map { it.doi }.toSet() }

    fun runSearch() {
        val keyword = query.trim()
        if (keyword.isEmpty()) {
            context.toast("请输入检索关键词")
            return
        }
        scope.launch {
            loading = true
            error = null
            searched = true
            page = 1
            store.addSearchKeyword(keyword)
            LiveStatus.searching(keyword)
            when (val result = repository.search(
                keyword,
                category,
                1,
                Constants.PAGE_SIZE,
                enabledSources
            )) {
                is NetworkResult.Success -> {
                    results = result.data
                    hasMore = result.data.size >= Constants.PAGE_SIZE
                    LiveStatus.searchDone(result.data.size)
                }

                is NetworkResult.Error -> {
                    results = emptyList()
                    hasMore = false
                    error = result.message
                }
            }
            loading = false
        }
    }

    fun loadMore() {
        if (loading || loadingMore || !hasMore) return
        val keyword = query.trim()
        if (keyword.isEmpty()) return
        scope.launch {
            loadingMore = true
            val next = page + 1
            when (val result = repository.search(
                keyword,
                category,
                next,
                Constants.PAGE_SIZE,
                enabledSources
            )) {
                is NetworkResult.Success -> {
                    val existing = results.map { it.dedupKey() }.toSet()
                    results = results + result.data.filter { it.dedupKey() !in existing }
                    page = next
                    hasMore = result.data.size >= Constants.PAGE_SIZE
                }

                is NetworkResult.Error -> {
                    hasMore = false
                    context.toast(result.message)
                }
            }
            loadingMore = false
        }
    }

    LaunchedEffect(seedKeyword) {
        if (seedKeyword.isNotBlank()) {
            query = seedKeyword
            onSeedConsumed()
            runSearch()
        }
    }

    MoyunScaffold(
        title = "搜索",
        subtitle = "多源并行检索 · ${category.label}",
        tabs = AppTabs.items,
        selectedTab = 1,
        onTabSelected = onTabSelected,
        topBarActions = {
            if (searched) {
                Text(
                    "${results.size} 条",
                    style = MaterialTheme.typography.labelMedium,
                    color = c.labelSecondary
                )
            }
        }
    ) { padding ->
        LazyColumn(
            Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                MoyunSearchField(
                    value = query,
                    onValueChange = { query = it },
                    onSearch = { runSearch() }
                )
            }

            item {
                CategoryPills(
                    labels = PaperRepository.Category.entries.map { it.label },
                    selected = category.label,
                    onSelect = { label ->
                        category = PaperRepository.Category.fromLabel(label)
                        if (searched) runSearch()
                    }
                )
            }

            item {
                SourceFilterPills(
                    sources = allSources.map { it.source },
                    excluded = excludedSources,
                    statuses = sourceStatuses,
                    onToggle = { source ->
                        excludedSources = if (source in excludedSources) {
                            excludedSources - source
                        } else {
                            excludedSources + source
                        }
                        if (searched) runSearch()
                    },
                    onReset = {
                        excludedSources = emptySet()
                        if (searched) runSearch()
                    }
                )
            }

            // 单源降级提示：任一源失败不影响其它源，这里如实展示失败源
            if (searched && !loading) {
                val failed = sourceStatuses.values.filter {
                    it.state == SourceHealth.State.FAILED ||
                        it.state == SourceHealth.State.DISABLED
                }
                if (failed.isNotEmpty()) {
                    item {
                        Text(
                            "已降级 ${failed.size} 个源：" +
                                failed.joinToString("、") {
                                    it.source.displayName +
                                        (it.message?.let { m -> "（${m.take(18)}）" } ?: "")
                                },
                            style = MaterialTheme.typography.labelSmall,
                            color = c.labelTertiary,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                    }
                }
            }

            if (!searched) {
                item {
                    Column(Modifier.fillMaxWidth()) {
                        Text(
                            "热门关键词",
                            style = MaterialTheme.typography.titleMedium,
                            color = c.labelPrimary,
                            modifier = Modifier.padding(top = 8.dp, bottom = 8.dp)
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Constants.HOT_KEYWORDS.chunked(2).forEach { rowKeywords ->
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    rowKeywords.forEach { keyword ->
                                        Box(
                                            Modifier
                                                .weight(1f)
                                                .background(c.card, RoundedCornerShape(14.dp))
                                                .clickable {
                                                    query = keyword
                                                    runSearch()
                                                }
                                                .padding(horizontal = 12.dp, vertical = 11.dp)
                                        ) {
                                            Text(
                                                keyword,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = c.labelPrimary
                                            )
                                        }
                                    }
                                    if (rowKeywords.size == 1) Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                        Spacer(Modifier.height(16.dp))
                        EmptyState(
                            title = "输入关键词开始检索",
                            subtitle = "支持标题、作者、DOI、主题词；结果按 DOI 自动去重合并",
                            icon = Icons.Rounded.Search
                        )
                    }
                }
            }

            if (loading) {
                item {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(140.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = c.accent, modifier = Modifier.size(30.dp))
                    }
                }
            }

            if (error != null && !loading) {
                item {
                    EmptyState(
                        title = "检索失败",
                        subtitle = error,
                        icon = Icons.Rounded.Search
                    )
                }
            }

            if (!loading && error == null && searched && results.isEmpty()) {
                item {
                    EmptyState(
                        title = "没有找到相关文献",
                        subtitle = "换个关键词或切换分类再试试",
                        icon = Icons.Rounded.Search
                    )
                }
            }

            items(results, key = { it.dedupKey() }) { paper ->
                PaperCard(
                    paper = paper,
                    onClick = { onOpenDetail(paper) },
                    isFavorite = paper.favoriteKey() in favoriteDois,
                    onFavoriteToggle = { onToggleFavorite(paper) }
                )
            }

            if (results.isNotEmpty()) {
                item {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.Center
                    ) {
                        if (hasMore) {
                            MoyunPillButton(
                                text = if (loadingMore) "加载中…" else "加载更多",
                                onClick = { loadMore() },
                                filled = false
                            )
                        } else {
                            Text(
                                "已经到底啦",
                                style = MaterialTheme.typography.labelMedium,
                                color = c.labelTertiary
                            )
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(12.dp)) }
        }
    }
}

/**
 * 数据源筛选胶囊行（横向滚动）。
 * - 「全部」= 清空排除集合；
 * - 点击某个源胶囊可临时停用/启用该源；
 * - 胶囊前的圆点反映该源最近一次真实请求状态（绿=有结果，灰=无结果，红=降级）。
 */
@Composable
private fun SourceFilterPills(
    sources: List<PaperSource>,
    excluded: Set<PaperSource>,
    statuses: Map<PaperSource, SourceHealth.Status>,
    onToggle: (PaperSource) -> Unit,
    onReset: () -> Unit
) {
    val c = MoyunTheme.colors
    LazyRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Text(
                "全部",
                style = MaterialTheme.typography.labelLarge,
                color = if (excluded.isEmpty()) c.onAccent else c.labelSecondary,
                modifier = Modifier
                    .background(
                        if (excluded.isEmpty()) c.accent else c.container8,
                        RoundedCornerShape(999.dp)
                    )
                    .clickable { onReset() }
                    .padding(horizontal = 14.dp, vertical = 7.dp)
            )
        }
        items(sources) { source ->
            val active = source !in excluded
            val status = statuses[source]
            val dotColor = when (status?.state) {
                SourceHealth.State.OK -> c.success
                SourceHealth.State.EMPTY -> c.labelTertiary
                SourceHealth.State.FAILED -> c.danger
                SourceHealth.State.PROBING -> c.accent
                else -> c.labelTertiary
            }
            Row(
                Modifier
                    .background(
                        if (active) c.accent else c.container8,
                        RoundedCornerShape(999.dp)
                    )
                    .clickable { onToggle(source) }
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier
                        .size(6.dp)
                        .background(dotColor, RoundedCornerShape(999.dp))
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    source.displayName,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (active) c.onAccent else c.labelSecondary,
                    maxLines = 1
                )
            }
        }
    }
}
