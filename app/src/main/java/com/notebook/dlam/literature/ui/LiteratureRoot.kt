package com.notebook.dlam.literature.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.moyun.ui.core.log.MoyunLog
import com.moyun.ui.scaffold.LocalTextTransform
import com.notebook.dlam.literature.data.cache.PaperCache
import com.notebook.dlam.data.Store
import com.notebook.dlam.literature.data.model.Paper
import com.notebook.dlam.literature.data.repository.NewsRepository
import com.notebook.dlam.literature.data.repository.PoetryRepository
import com.notebook.dlam.literature.ui.screens.DetailScreen
import com.notebook.dlam.literature.ui.screens.FavoritesScreen
import com.notebook.dlam.literature.ui.screens.HistoryScreen
import com.notebook.dlam.literature.ui.screens.HomeScreen
import com.notebook.dlam.literature.ui.screens.NewsScreen
import com.notebook.dlam.literature.ui.screens.PoetryScreen
import com.notebook.dlam.literature.ui.screens.QuoteFavoritesScreen
import com.notebook.dlam.literature.ui.screens.QuotesScreen
import com.notebook.dlam.literature.ui.screens.ReaderScreen
import com.notebook.dlam.literature.ui.screens.ReadingHubScreen
import com.notebook.dlam.literature.ui.screens.SearchScreen
import com.notebook.dlam.literature.ui.screens.ShelfHubScreen
import com.notebook.dlam.literature.util.AppLanguage
import com.notebook.dlam.literature.util.ScriptConverter
import com.notebook.dlam.literature.util.favoriteKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** 文献域底栏索引契约：必须与 [com.notebook.dlam.literature.ui.components.AppTabs.items] 保持一致。 */
private const val TAB_HOME = 0
private const val TAB_SEARCH = 1
private const val TAB_READ = 2
private const val TAB_SHELF = 3

/** 文献域页面栈；宿主 Activity 与主题只保留一份。 */
private sealed interface LiteratureScreen {
    data object Tabs : LiteratureScreen
    data object News : LiteratureScreen
    data object Quotes : LiteratureScreen
    data object Poetry : LiteratureScreen
    data object Favorites : LiteratureScreen
    data object History : LiteratureScreen
    data object QuoteFavorites : LiteratureScreen
    data class Detail(val paper: Paper) : LiteratureScreen
    data class Reader(val title: String, val filePath: String) : LiteratureScreen
}

/**
 * 文献域根组件：直接挂在宿主 [com.notebook.dlam.ui.XinLiuRoot] 的页面栈上。
 *
 * 主题、语言、日志、更新与返回栈都由宿主统一管理；这里只装配文献业务页面。
 */
@Composable
fun LiteratureRoot(
    lang: AppLanguage,
    onBack: () -> Unit,
    onOpenLogs: () -> Unit,
    onOpenAbout: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = remember { Store.library }

    val favorites by store.favorites.collectAsState()
    val searchHistory by store.searchHistory.collectAsState()
    val readHistory by store.readHistory.collectAsState()
    val quoteFavorites by store.quoteFavorites.collectAsState()
    val newsRepository = remember { NewsRepository() }
    val poetryRepository = remember { PoetryRepository(context) }

    LaunchedEffect(Unit) {
        store.refresh()
        launch(Dispatchers.IO) { ScriptConverter.preload(context) }
        MoyunLog.i("Literature", "文献数据就绪：收藏 ${store.favorites.value.size} 条")
    }

    var tab by remember { mutableIntStateOf(0) }
    var stack by remember { mutableStateOf<List<LiteratureScreen>>(listOf(LiteratureScreen.Tabs)) }
    var searchSeed by remember { mutableStateOf("") }
    val current = stack.last()

    BackHandler {
        if (stack.size > 1) stack = stack.dropLast(1) else onBack()
    }

    fun goTab(index: Int) {
        tab = index
        stack = listOf(LiteratureScreen.Tabs)
    }

    fun push(screen: LiteratureScreen) {
        stack = stack + screen
    }

    fun openDetail(paper: Paper) {
        PaperCache.put(paper)
        scope.launch { store.addReadHistory(paper) }
        push(LiteratureScreen.Detail(paper))
    }

    fun openSearch(keyword: String) {
        searchSeed = keyword
        goTab(TAB_SEARCH)
    }

    val textTransform: (String) -> String = when (lang) {
        AppLanguage.TRADITIONAL -> ScriptConverter::toTraditional
        else -> { s: String -> s }
    }

    CompositionLocalProvider(LocalTextTransform provides textTransform) {
        Box(Modifier.fillMaxSize()) {
            when (current) {
                LiteratureScreen.Tabs -> when (tab) {
                    TAB_HOME -> HomeScreen(
                        favorites = favorites,
                        readHistory = readHistory,
                        onTabSelected = { goTab(it) },
                        onSearchKeyword = { keyword -> openSearch(keyword) },
                        onOpenDetail = { paper -> openDetail(paper) },
                        onOpenLogs = onOpenLogs,
                        onOpenAbout = onOpenAbout
                    )

                    TAB_SEARCH -> SearchScreen(
                        seedKeyword = searchSeed,
                        onSeedConsumed = { searchSeed = "" },
                        onTabSelected = { goTab(it) },
                        favorites = favorites,
                        onOpenDetail = { paper -> openDetail(paper) },
                        onToggleFavorite = { paper ->
                            scope.launch {
                                val key = paper.favoriteKey()
                                if (store.isFavorite(key)) store.removeFavorite(key)
                                else store.addFavorite(paper)
                            }
                        }
                    )

                    TAB_READ -> ReadingHubScreen(
                        tabs = com.notebook.dlam.literature.ui.components.AppTabs.items,
                        selectedTab = TAB_READ,
                        onTabSelected = { goTab(it) },
                        onOpenNews = { push(LiteratureScreen.News) },
                        onOpenQuotes = { push(LiteratureScreen.Quotes) },
                        onOpenPoetry = { push(LiteratureScreen.Poetry) }
                    )

                    TAB_SHELF -> ShelfHubScreen(
                        tabs = com.notebook.dlam.literature.ui.components.AppTabs.items,
                        selectedTab = TAB_SHELF,
                        favoriteCount = favorites.size,
                        historyCount = searchHistory.size + readHistory.size,
                        onTabSelected = { goTab(it) },
                        onOpenFavorites = { push(LiteratureScreen.Favorites) },
                        onOpenHistory = { push(LiteratureScreen.History) },
                        quoteFavoriteCount = quoteFavorites.size,
                        onOpenQuoteFavorites = { push(LiteratureScreen.QuoteFavorites) }
                    )

                    else -> HomeScreen(
                        favorites = favorites,
                        readHistory = readHistory,
                        onTabSelected = { goTab(it) },
                        onSearchKeyword = { keyword -> openSearch(keyword) },
                        onOpenDetail = { paper -> openDetail(paper) },
                        onOpenLogs = onOpenLogs,
                        onOpenAbout = onOpenAbout
                    )
                }

                LiteratureScreen.News -> NewsScreen(
                    tabs = com.notebook.dlam.literature.ui.components.AppTabs.items,
                    selectedTab = TAB_READ,
                    lang = lang,
                    onTabSelected = { goTab(it) },
                    repository = newsRepository
                )

                LiteratureScreen.Quotes -> QuotesScreen(
                    tabs = com.notebook.dlam.literature.ui.components.AppTabs.items,
                    selectedTab = TAB_READ,
                    lang = lang,
                    onTabSelected = { goTab(it) },
                    isFavorite = { id -> quoteFavorites.contains(id) },
                    onToggleFavorite = { q ->
                        scope.launch {
                            if (store.isQuoteFavorite(q.id)) store.removeQuoteFavorite(q.id)
                            else store.toggleQuoteFavorite(q.id)
                        }
                    }
                )

                LiteratureScreen.Poetry -> PoetryScreen(
                    tabs = com.notebook.dlam.literature.ui.components.AppTabs.items,
                    selectedTab = TAB_READ,
                    lang = lang,
                    onTabSelected = { goTab(it) },
                    repository = poetryRepository
                )

                LiteratureScreen.Favorites -> FavoritesScreen(
                    favorites = favorites,
                    onTabSelected = { goTab(it) },
                    onOpenDetail = { paper -> openDetail(paper) },
                    onRemove = { doi -> scope.launch { store.removeFavorite(doi) } },
                    onClear = { scope.launch { store.clearFavorites() } }
                )

                LiteratureScreen.History -> HistoryScreen(
                    searchHistory = searchHistory,
                    readHistory = readHistory,
                    onTabSelected = { goTab(it) },
                    onKeywordClick = { keyword -> openSearch(keyword) },
                    onOpenRead = { doi -> store.readPaperByDoi(doi)?.let { openDetail(it) } },
                    onRemoveKeyword = { keyword -> scope.launch { store.removeSearchKeyword(keyword) } },
                    onClearSearch = { scope.launch { store.clearSearchHistory() } },
                    onClearRead = { scope.launch { store.clearReadHistory() } }
                )

                LiteratureScreen.QuoteFavorites -> QuoteFavoritesScreen(
                    tabs = com.notebook.dlam.literature.ui.components.AppTabs.items,
                    selectedTab = TAB_SHELF,
                    quoteIds = quoteFavorites,
                    onTabSelected = { goTab(it) }
                )

                is LiteratureScreen.Detail -> DetailScreen(
                    paper = current.paper,
                    isFavorite = favorites.any { it.doi == current.paper.favoriteKey() },
                    onToggleFavorite = {
                        scope.launch {
                            val key = current.paper.favoriteKey()
                            if (store.isFavorite(key)) store.removeFavorite(key)
                            else store.addFavorite(current.paper)
                        }
                    },
                    onBack = { stack = stack.dropLast(1) },
                    onRead = { filePath -> push(LiteratureScreen.Reader(current.paper.title, filePath)) }
                )

                is LiteratureScreen.Reader -> ReaderScreen(
                    title = current.title,
                    filePath = current.filePath,
                    onBack = { stack = stack.dropLast(1) }
                )
            }
        }
    }
}
