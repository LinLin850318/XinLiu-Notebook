package com.notebook.dlam.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.delay
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.moyun.ui.core.MoyunPrefs
import com.moyun.ui.scaffold.CapsuleTab
import com.moyun.ui.theme.MoyunTheme
import com.notebook.dlam.BuildConfig
import com.notebook.dlam.data.Document
import com.notebook.dlam.data.Store
import com.notebook.dlam.literature.ui.LiteratureRoot
import com.notebook.dlam.literature.util.AppLanguage
import com.notebook.dlam.literature.util.LanguageStore

/** 应用内页面栈条目 */
sealed interface Screen {
    data object Tabs : Screen
    data class Reader(val docId: String) : Screen
    data class Editor(val noteId: String) : Screen
    data object Logs : Screen
    data object About : Screen
    data object Storage : Screen
    data class DocEditor(val docId: String) : Screen
    data object Scan : Screen
    data object Journal : Screen
    data object Literature : Screen
}

/** 5 个主 Tab（顺序即胶囊底栏顺序） */
val MainTabs: List<CapsuleTab> = listOf(
    CapsuleTab("文档", Icons.Rounded.Description),
    CapsuleTab("笔记", Icons.Rounded.Edit),
    CapsuleTab("待办", Icons.Rounded.CheckCircle),
    CapsuleTab("专注", Icons.Rounded.Timer),
    CapsuleTab("我的", Icons.Rounded.Person)
)

/**
 * 心流手记根界面：明暗主题 + 页面栈。
 *
 * 只有 5 个 Tab 与 3 个二级页面，采用轻量栈式导航，避免额外依赖。
 */
@Composable
fun XinLiuRoot() {
    val context = LocalContext.current
    val prefs = remember { MoyunPrefs(context.applicationContext, "xinliu_settings") }
    var darkMode by remember { mutableStateOf(prefs.darkMode) }
    val dark = when (darkMode) {
        1 -> false
        2 -> true
        else -> isSystemInDarkTheme()
    }
    val applyDarkMode: (Int) -> Unit = { mode -> darkMode = mode; prefs.darkMode = mode }
    val languageStore = remember { LanguageStore(context.applicationContext, "xinliu_settings") }
    var libraryLang by remember { mutableStateOf(languageStore.language) }
    val applyLibraryLang: (AppLanguage) -> Unit = { lang ->
        libraryLang = lang
        languageStore.language = lang
    }

    MoyunTheme(darkTheme = dark) {
        SystemBarsEffect(dark)

        // 启动即检查更新：发现新版本直接弹出更新对话框，不再需要用户进「关于」页手动点
        val launchScope = rememberCoroutineScope()
        val launchUpdater = remember {
            SelfUpdater(SELF_UPDATE_APP_KEY, BuildConfig.VERSION_CODE, BuildConfig.VERSION_NAME)
        }
        LaunchedEffect(Unit) {
            delay(1200)
            launchUpdater.check(launchScope)
        }
        val launchRelease = launchUpdater.release
        if (launchRelease != null && launchRelease.versionCode > BuildConfig.VERSION_CODE) {
            SelfUpdateDialog(updater = launchUpdater, onDismiss = { launchUpdater.dismiss() })
        }

        var stack by remember { mutableStateOf<List<Screen>>(listOf(Screen.Tabs)) }
        val push: (Screen) -> Unit = { screen -> stack = stack + screen }
        val pop: () -> Unit = { if (stack.size > 1) stack = stack.dropLast(1) }

        BackHandler(enabled = stack.size > 1) { pop() }

        when (val screen = stack.last()) {
            is Screen.Tabs -> TabsHost(
                darkMode = darkMode,
                onDarkModeChange = applyDarkMode,
                onOpenDoc = { doc -> push(Screen.Reader(doc.id)) },
                onOpenNote = { noteId -> push(Screen.Editor(noteId)) },
                onOpenLogs = { push(Screen.Logs) },
                onOpenAbout = { push(Screen.About) },
                onOpenStorage = { push(Screen.Storage) },
                onOpenScan = { push(Screen.Scan) },
                onOpenJournal = { push(Screen.Journal) },
                onOpenLiterature = { push(Screen.Literature) },
                libraryLang = libraryLang,
                onLibraryLangChange = applyLibraryLang
            )

            is Screen.Reader -> {
                val doc: Document? = Store.document(screen.docId)
                if (doc == null) {
                    LaunchedEffect(screen.docId) { pop() }
                } else {
                    ReaderScreen(
                        doc = doc,
                        onBack = pop,
                        onEdit = { push(Screen.DocEditor(doc.id)) }
                    )
                }
            }

            is Screen.DocEditor -> {
                val doc: Document? = Store.document(screen.docId)
                if (doc == null || !doc.isEditable) {
                    LaunchedEffect(screen.docId) { pop() }
                } else {
                    DocEditorScreen(doc = doc, onBack = pop)
                }
            }

            is Screen.Journal -> JournalScreen(onBack = pop)

            is Screen.Literature -> LiteratureRoot(
                lang = libraryLang,
                onBack = pop,
                onOpenLogs = { push(Screen.Logs) },
                onOpenAbout = { push(Screen.About) }
            )

            is Screen.Scan -> ScanScreen(
                onBack = pop,
                onSaved = { doc -> stack = stack.dropLast(1) + Screen.Reader(doc.id) }
            )

            is Screen.Editor -> {
                val note = Store.note(screen.noteId)
                if (note == null) {
                    LaunchedEffect(screen.noteId) { pop() }
                } else {
                    NoteEditorScreen(noteId = screen.noteId, onBack = pop)
                }
            }

            is Screen.Logs -> LogScreen(onBack = pop)
            is Screen.About -> AboutScreen(onBack = pop, onOpenLogs = { push(Screen.Logs) })
            is Screen.Storage -> StorageScreen(onBack = pop)
        }
    }
}

@Composable
private fun TabsHost(
    darkMode: Int,
    onDarkModeChange: (Int) -> Unit,
    onOpenDoc: (Document) -> Unit,
    onOpenNote: (String) -> Unit,
    onOpenLogs: () -> Unit,
    onOpenAbout: () -> Unit,
    onOpenStorage: () -> Unit,
    onOpenScan: () -> Unit,
    onOpenJournal: () -> Unit,
    onOpenLiterature: () -> Unit,
    libraryLang: AppLanguage,
    onLibraryLangChange: (AppLanguage) -> Unit
) {
    var tab by remember { mutableIntStateOf(0) }
    val onTabSelected: (Int) -> Unit = { tab = it }

    when (tab) {
        0 -> DocumentsScreen(tab, onTabSelected, onOpenDoc, onOpenScan)
        1 -> NotesScreen(tab, onTabSelected, onOpenNote)
        2 -> TodosScreen(tab, onTabSelected)
        3 -> FocusScreen(tab, onTabSelected)
        else -> ProfileScreen(
            selectedTab = tab,
            onTabSelected = onTabSelected,
            darkMode = darkMode,
            onDarkModeChange = onDarkModeChange,
            onOpenLogs = onOpenLogs,
            onOpenAbout = onOpenAbout,
            onOpenStorage = onOpenStorage,
            onOpenJournal = onOpenJournal,
            onOpenLiterature = onOpenLiterature,
            libraryLang = libraryLang,
            onLibraryLangChange = onLibraryLangChange
        )
    }
}
