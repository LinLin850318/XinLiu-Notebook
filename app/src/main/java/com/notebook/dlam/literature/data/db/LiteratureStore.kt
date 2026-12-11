package com.notebook.dlam.literature.data.db

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.notebook.dlam.literature.data.model.Paper
import com.notebook.dlam.literature.util.doiLink
import com.notebook.dlam.literature.util.favoriteKey
import com.notebook.dlam.literature.util.localKeyToDoi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import java.io.File

/**
 * 本地数据仓库（收藏 / 搜索历史 / 阅读历史）。
 *
 * 3.0 重写说明：原实现使用 Room + KSP。重写时改为手写 [SQLiteOpenHelper]，
 * 表结构与 Room 版保持一致（`moyun.db` / `favorites` / `search_history`），
 * 因此覆盖安装不会丢失既有收藏与搜索历史；新增 `read_history` 表。
 *
 * 对外暴露 [StateFlow]，UI 直接 collectAsState 即可获得响应式列表。
 */
class LiteratureStore private constructor(context: Context) :
    SQLiteOpenHelper(context.applicationContext, DB_NAME, null, DB_VERSION) {

    init {
        // 深度合并：文献库不再使用独立数据库文件，首次启动把旧 moyun.db 原地继承到 xinliu.db
        runCatching { migrateLegacyDatabase(context.applicationContext) }
    }

    private val _favorites = MutableStateFlow<List<FavoriteEntity>>(emptyList())
    val favorites: StateFlow<List<FavoriteEntity>> = _favorites

    private val _searchHistory = MutableStateFlow<List<SearchHistoryEntity>>(emptyList())
    val searchHistory: StateFlow<List<SearchHistoryEntity>> = _searchHistory

    private val _readHistory = MutableStateFlow<List<ReadHistoryEntity>>(emptyList())
    val readHistory: StateFlow<List<ReadHistoryEntity>> = _readHistory

    private val _quoteFavorites = MutableStateFlow<List<String>>(emptyList())
    val quoteFavorites: StateFlow<List<String>> = _quoteFavorites

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS favorites (
                doi TEXT NOT NULL PRIMARY KEY,
                title TEXT NOT NULL,
                authors TEXT NOT NULL,
                journal TEXT NOT NULL,
                year TEXT NOT NULL,
                abstract TEXT NOT NULL,
                isOa INTEGER NOT NULL,
                fullTextUrl TEXT,
                publisherUrl TEXT NOT NULL,
                citedByCount INTEGER NOT NULL,
                referenceCount INTEGER NOT NULL,
                volume TEXT NOT NULL,
                issue TEXT NOT NULL,
                page TEXT NOT NULL,
                collectedAt INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS search_history (
                keyword TEXT NOT NULL PRIMARY KEY,
                searchedAt INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS read_history (
                doi TEXT NOT NULL PRIMARY KEY,
                title TEXT NOT NULL,
                authors TEXT NOT NULL,
                journal TEXT NOT NULL,
                year TEXT NOT NULL,
                readAt INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS quote_favorites (
                id TEXT NOT NULL PRIMARY KEY,
                addedAt INTEGER NOT NULL
            )
            """.trimIndent()
        )
    }

    // ---------- 金句收藏（v3 新增，只存 id，正文仍在 assets） ----------
    fun isQuoteFavorite(id: String): Boolean = _quoteFavorites.value.contains(id)

    suspend fun toggleQuoteFavorite(id: String) = withContext(Dispatchers.IO) {
        writableDatabase.execSQL(
            "INSERT OR REPLACE INTO quote_favorites(id, addedAt) VALUES (?, ?)",
            arrayOf<Any>(id, System.currentTimeMillis())
        )
        refreshQuoteFavorites()
    }

    suspend fun removeQuoteFavorite(id: String) = withContext(Dispatchers.IO) {
        writableDatabase.delete("quote_favorites", "id = ?", arrayOf(id))
        refreshQuoteFavorites()
    }

    private fun refreshQuoteFavorites() {
        val list = ArrayList<String>()
        readableDatabase.rawQuery("SELECT id FROM quote_favorites ORDER BY addedAt DESC", null).use { c ->
            while (c.moveToNext()) list += c.getString(0)
        }
        _quoteFavorites.value = list
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 3) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS quote_favorites (
                    id TEXT NOT NULL PRIMARY KEY,
                    addedAt INTEGER NOT NULL
                )
                """.trimIndent()
            )
        }
        if (oldVersion < 2) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS read_history (
                    doi TEXT NOT NULL PRIMARY KEY,
                    title TEXT NOT NULL,
                    authors TEXT NOT NULL,
                    journal TEXT NOT NULL,
                    year TEXT NOT NULL,
                    readAt INTEGER NOT NULL
                )
                """.trimIndent()
            )
        }
    }

    override fun onDowngrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = onCreate(db)

    // ------------------------------------------------------------ 刷新

    suspend fun refresh() = withContext(Dispatchers.IO) {
        _favorites.value = readFavorites()
        _searchHistory.value = readSearchHistory()
        _readHistory.value = readReadHistory()
        refreshQuoteFavorites()
    }

    private fun readFavorites(): List<FavoriteEntity> {
        val list = mutableListOf<FavoriteEntity>()
        readableDatabase.query(
            "favorites", null, null, null, null, null, "collectedAt DESC"
        ).use { c ->
            while (c.moveToNext()) {
                list.add(
                    FavoriteEntity(
                        doi = c.getString(c.getColumnIndexOrThrow("doi")),
                        title = c.getString(c.getColumnIndexOrThrow("title")),
                        authors = c.getString(c.getColumnIndexOrThrow("authors")),
                        journal = c.getString(c.getColumnIndexOrThrow("journal")),
                        year = c.getString(c.getColumnIndexOrThrow("year")),
                        abstract = c.getString(c.getColumnIndexOrThrow("abstract")),
                        isOa = c.getInt(c.getColumnIndexOrThrow("isOa")) != 0,
                        fullTextUrl = c.getString(c.getColumnIndexOrThrow("fullTextUrl")),
                        publisherUrl = c.getString(c.getColumnIndexOrThrow("publisherUrl")),
                        citedByCount = c.getInt(c.getColumnIndexOrThrow("citedByCount")),
                        referenceCount = c.getInt(c.getColumnIndexOrThrow("referenceCount")),
                        volume = c.getString(c.getColumnIndexOrThrow("volume")),
                        issue = c.getString(c.getColumnIndexOrThrow("issue")),
                        page = c.getString(c.getColumnIndexOrThrow("page")),
                        collectedAt = c.getLong(c.getColumnIndexOrThrow("collectedAt"))
                    )
                )
            }
        }
        return list
    }

    private fun readSearchHistory(): List<SearchHistoryEntity> {
        val list = mutableListOf<SearchHistoryEntity>()
        readableDatabase.query(
            "search_history", null, null, null, null, null, "searchedAt DESC"
        ).use { c ->
            while (c.moveToNext()) {
                list.add(
                    SearchHistoryEntity(
                        keyword = c.getString(c.getColumnIndexOrThrow("keyword")),
                        searchedAt = c.getLong(c.getColumnIndexOrThrow("searchedAt"))
                    )
                )
            }
        }
        return list
    }

    private fun readReadHistory(): List<ReadHistoryEntity> {
        val list = mutableListOf<ReadHistoryEntity>()
        readableDatabase.query(
            "read_history", null, null, null, null, null, "readAt DESC"
        ).use { c ->
            while (c.moveToNext()) {
                list.add(
                    ReadHistoryEntity(
                        doi = c.getString(c.getColumnIndexOrThrow("doi")),
                        title = c.getString(c.getColumnIndexOrThrow("title")),
                        authors = c.getString(c.getColumnIndexOrThrow("authors")),
                        journal = c.getString(c.getColumnIndexOrThrow("journal")),
                        year = c.getString(c.getColumnIndexOrThrow("year")),
                        readAt = c.getLong(c.getColumnIndexOrThrow("readAt"))
                    )
                )
            }
        }
        return list
    }

    // ------------------------------------------------------------ 收藏

    suspend fun addFavorite(paper: Paper) = withContext(Dispatchers.IO) {
        val entity = paper.toFavoriteEntity()
        writableDatabase.insertWithOnConflict(
            "favorites", null, entity.toValues(), SQLiteDatabase.CONFLICT_REPLACE
        )
        if (paper.doi.isNotBlank()) {
            // 同一 DOI 只保留最新一条，刷新内存态
        }
        _favorites.value = readFavorites()
    }

    suspend fun removeFavorite(doi: String) = withContext(Dispatchers.IO) {
        writableDatabase.delete("favorites", "doi = ?", arrayOf(doi))
        _favorites.value = readFavorites()
    }

    suspend fun clearFavorites() = withContext(Dispatchers.IO) {
        writableDatabase.delete("favorites", null, null)
        _favorites.value = emptyList()
    }

    /** 同步判断（详情页首帧使用）：主键存在即已收藏 */
    fun isFavorite(doi: String): Boolean {
        if (doi.isBlank()) return false
        readableDatabase.query(
            "favorites", arrayOf("doi"), "doi = ?", arrayOf(doi), null, null, null
        ).use { return it.moveToFirst() }
    }

    fun findFavorite(doi: String): FavoriteEntity? =
        _favorites.value.firstOrNull { it.doi == doi }

    // ------------------------------------------------------------ 搜索历史

    suspend fun addSearchKeyword(keyword: String) = withContext(Dispatchers.IO) {
        val key = keyword.trim()
        if (key.isBlank()) return@withContext
        writableDatabase.insertWithOnConflict(
            "search_history",
            null,
            ContentValues().apply {
                put("keyword", key)
                put("searchedAt", System.currentTimeMillis())
            },
            SQLiteDatabase.CONFLICT_REPLACE
        )
        // 最多保留 50 条
        writableDatabase.execSQL(
            "DELETE FROM search_history WHERE keyword NOT IN " +
                "(SELECT keyword FROM search_history ORDER BY searchedAt DESC LIMIT 50)"
        )
        _searchHistory.value = readSearchHistory()
    }

    suspend fun removeSearchKeyword(keyword: String) = withContext(Dispatchers.IO) {
        writableDatabase.delete("search_history", "keyword = ?", arrayOf(keyword))
        _searchHistory.value = readSearchHistory()
    }

    suspend fun clearSearchHistory() = withContext(Dispatchers.IO) {
        writableDatabase.delete("search_history", null, null)
        _searchHistory.value = emptyList()
    }

    // ------------------------------------------------------------ 阅读历史

    suspend fun addReadHistory(paper: Paper) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        writableDatabase.insertWithOnConflict(
            "read_history",
            null,
            ContentValues().apply {
                put("doi", paper.favoriteKey())
                put("title", paper.title)
                put("authors", paper.authors.joinToString(", "))
                put("journal", paper.journal)
                put("year", paper.year)
                put("readAt", now)
            },
            SQLiteDatabase.CONFLICT_REPLACE
        )
        writableDatabase.execSQL(
            "DELETE FROM read_history WHERE doi NOT IN " +
                "(SELECT doi FROM read_history ORDER BY readAt DESC LIMIT 60)"
        )
        _readHistory.value = readReadHistory()
    }

    suspend fun clearReadHistory() = withContext(Dispatchers.IO) {
        writableDatabase.delete("read_history", null, null)
        _readHistory.value = emptyList()
    }

    fun readPaperByDoi(doi: String): Paper? {
        val entity = _readHistory.value.firstOrNull { it.doi == doi } ?: return null
        val realDoi = localKeyToDoi(entity.doi)
        return Paper(
            doi = realDoi,
            title = entity.title,
            authors = entity.authors.split(",").map { it.trim() }.filter { it.isNotEmpty() },
            journal = entity.journal,
            year = entity.year,
            abstract = "",
            citationCount = 0,
            referenceCount = 0,
            source = com.notebook.dlam.literature.data.model.PaperSource.CROSSREF,
            fullTextUrl = doiLink(realDoi).takeIf { realDoi.isNotBlank() },
            pdfUrl = null,
            isOa = false
        )
    }

    private fun FavoriteEntity.toValues(): ContentValues = ContentValues().apply {
        put("doi", doi)
        put("title", title)
        put("authors", authors)
        put("journal", journal)
        put("year", year)
        put("abstract", abstract)
        put("isOa", if (isOa) 1 else 0)
        put("fullTextUrl", fullTextUrl)
        put("publisherUrl", publisherUrl)
        put("citedByCount", citedByCount)
        put("referenceCount", referenceCount)
        put("volume", volume)
        put("issue", issue)
        put("page", page)
        put("collectedAt", collectedAt)
    }

    companion object {
        private const val DB_NAME = "xinliu.db"
        private const val LEGACY_DB_NAME = "moyun.db"
        private const val DB_VERSION = 3

        /** 覆盖安装时继承旧文献库收藏/历史，避免深度合并后数据丢失。 */
        private fun migrateLegacyDatabase(context: Context) {
            val current = context.getDatabasePath(DB_NAME)
            val legacy = context.getDatabasePath(LEGACY_DB_NAME)
            if (current.exists() || !legacy.exists()) return
            current.parentFile?.mkdirs()
            legacy.copyTo(current, overwrite = true)
            listOf("-wal", "-shm", "-journal").forEach { suffix ->
                val legacySide = File(legacy.path + suffix)
                if (legacySide.exists()) legacySide.copyTo(File(current.path + suffix), overwrite = true)
            }
        }

        @Volatile
        private var INSTANCE: LiteratureStore? = null

        fun getInstance(context: Context): LiteratureStore =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: LiteratureStore(context).also { INSTANCE = it }
            }
    }
}
