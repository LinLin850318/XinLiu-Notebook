package com.notebook.dlam.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.moyun.ui.core.log.MoyunLog
import com.notebook.dlam.literature.data.db.LiteratureStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

/** 本地文档（导入到应用私有目录的 txt / md / pdf） */
data class Document(
    val id: String,
    val name: String,
    val ext: String,
    val size: Long,
    val importedAt: Long,
    val lastOpenedAt: Long
) {
    val isPdf: Boolean get() = ext == "pdf"
    val isMarkdown: Boolean get() = ext == "md" || ext == "markdown"
    /** 扫描生成的图片页（PNG / JPG） */
    val isImage: Boolean get() = ext == "png" || ext == "jpg" || ext == "jpeg"
    /** txt / md 可编辑；pdf 与图片只读 */
    val isEditable: Boolean get() = !isPdf && !isImage
    val baseName: String get() = name.substringBeforeLast('.', name)
}

/** Markdown 风格纯文本笔记 */
data class Note(
    val id: String,
    val content: String,
    val updatedAt: Long,
    val pinned: Boolean
) {
    val title: String
        get() = content.lineSequence()
            .firstOrNull { it.isNotBlank() }
            ?.trim()
            ?.trimStart('#')
            ?.trim()
            ?.ifBlank { "无标题笔记" }
            ?: "无标题笔记"

    val charCount: Int get() = content.count { !it.isWhitespace() }

    val preview: String
        get() = content.replace('\n', ' ').replace(Regex("\\s+"), " ").trim().take(90)
}

/** 待办事项 */
data class Todo(
    val id: String,
    val text: String,
    val done: Boolean,
    /** 0 低 / 1 中 / 2 高 */
    val priority: Int,
    val createdAt: Long,
    /** 截止日（epoch day），0 表示未设置 */
    val dueDay: Long
)

/** 专注记录 */
data class FocusSession(
    val id: String,
    val startedAt: Long,
    val minutes: Int
)

/**
 * 心流手记本地数据仓库。
 *
 * 存储策略：应用私有目录 `filesDir/xinliu/` 下的 JSON 索引 + 原始文件。
 * 不依赖 Room / KSP，避免插件版本与 Kotlin 版本耦合，同时保证可整体迁移与备份。
 */
object Store {

    const val TAG = "Store"

    private val SUPPORTED_EXTS = setOf("txt", "md", "markdown", "pdf", "png", "jpg", "jpeg")

    private lateinit var root: File

    /** 文献库数据层：与文档/笔记/待办共用同一个初始化入口，不再由独立 Application 拉起。 */
    lateinit var library: LiteratureStore
        private set

    private val _documents = MutableStateFlow<List<Document>>(emptyList())
    private val _notes = MutableStateFlow<List<Note>>(emptyList())
    private val _todos = MutableStateFlow<List<Todo>>(emptyList())
    private val _focus = MutableStateFlow<List<FocusSession>>(emptyList())

    val documents: StateFlow<List<Document>> = _documents
    val notes: StateFlow<List<Note>> = _notes
    val todos: StateFlow<List<Todo>> = _todos
    val focusSessions: StateFlow<List<FocusSession>> = _focus

    var storageRoot: String = ""
        private set

    val documentsDir: File get() = File(root, "documents")

    fun init(context: Context) {
        root = File(context.filesDir, "xinliu")
        documentsDir.mkdirs()
        library = LiteratureStore.getInstance(context)
        storageRoot = root.absolutePath

        _documents.value = runCatching { readDocuments() }
            .onFailure { MoyunLog.e(TAG, "读取文档索引失败", it) }
            .getOrDefault(emptyList())
        _notes.value = runCatching { readNotes() }
            .onFailure { MoyunLog.e(TAG, "读取笔记索引失败", it) }
            .getOrDefault(emptyList())
        _todos.value = runCatching { readTodos() }
            .onFailure { MoyunLog.e(TAG, "读取待办索引失败", it) }
            .getOrDefault(emptyList())
        _focus.value = runCatching { readFocus() }
            .onFailure { MoyunLog.e(TAG, "读取专注记录失败", it) }
            .getOrDefault(emptyList())

        MoyunLog.i(
            TAG,
            "数据目录就绪：$storageRoot（文档 ${_documents.value.size} / 笔记 ${_notes.value.size} / 待办 ${_todos.value.size}）"
        )
    }

    // ================================================================ 文档

    fun document(id: String): Document? = _documents.value.firstOrNull { it.id == id }

    fun fileOf(doc: Document): File = File(documentsDir, "${doc.id}.${doc.ext}")

    suspend fun importUris(context: Context, uris: List<Uri>): Int = withContext(Dispatchers.IO) {
        var imported = 0
        uris.forEach { uri ->
            val displayName = queryDisplayName(context, uri)
            if (displayName.isNullOrBlank()) {
                MoyunLog.w(TAG, "跳过无法识别的文件：$uri")
                return@forEach
            }
            val ext = displayName.substringAfterLast('.', "").lowercase()
            if (ext !in SUPPORTED_EXTS) {
                MoyunLog.w(TAG, "暂不支持的文件类型：$displayName")
                return@forEach
            }
            val id = UUID.randomUUID().toString()
            val target = File(documentsDir, "$id.$ext")
            runCatching {
                val input = context.contentResolver.openInputStream(uri)
                    ?: throw IllegalStateException("无法打开 $displayName")
                input.use { source -> target.outputStream().use { out -> source.copyTo(out) } }
                if (target.length() == 0L) throw IllegalStateException("文件为空")
            }.onSuccess {
                val doc = Document(
                    id = id,
                    name = displayName,
                    ext = ext,
                    size = target.length(),
                    importedAt = System.currentTimeMillis(),
                    lastOpenedAt = 0L
                )
                _documents.value = _documents.value + doc
                imported++
                MoyunLog.i(TAG, "导入文档 $displayName（${doc.size} B）")
            }.onFailure {
                target.delete()
                MoyunLog.e(TAG, "导入失败：$displayName", it)
            }
        }
        if (imported > 0) persistDocuments()
        imported
    }

    fun renameDocument(id: String, newBaseName: String) {
        val base = newBaseName.trim().removeSuffix(".").ifBlank { return }
        _documents.value = _documents.value.map { doc ->
            if (doc.id == id) doc.copy(name = "$base.${doc.ext}") else doc
        }
        persistDocuments()
        MoyunLog.i(TAG, "重命名文档 $id -> $base")
    }

    fun markDocumentOpened(id: String) {
        val now = System.currentTimeMillis()
        var found = false
        _documents.value = _documents.value.map { doc ->
            if (doc.id == id) {
                found = true
                doc.copy(lastOpenedAt = now)
            } else doc
        }
        if (found) persistDocuments()
    }

    fun deleteDocument(id: String) {
        val doc = document(id) ?: return
        fileOf(doc).delete()
        _documents.value = _documents.value.filterNot { it.id == id }
        persistDocuments()
        MoyunLog.i(TAG, "删除文档 ${doc.name}")
    }

    suspend fun readTextFile(doc: Document): String = withContext(Dispatchers.IO) {
        runCatching { fileOf(doc).readText(Charsets.UTF_8) }.getOrElse {
            MoyunLog.e(TAG, "读取文档失败 ${doc.name}", it)
            ""
        }
    }

    /**
     * 保存编辑后的 txt / md 文档内容（原地覆盖私有目录文件并刷新索引大小）。
     * @return 是否写入成功
     */
    suspend fun saveDocumentText(id: String, text: String): Boolean = withContext(Dispatchers.IO) {
        saveDocumentTextNow(id, text)
    }

    /**
     * 同步保存（供编辑器 onDispose 兜底调用）：文本文件通常只有几十 KB，主线程写入可接受。
     * @return 是否写入成功
     */
    fun saveDocumentTextNow(id: String, text: String): Boolean {
        val doc = document(id) ?: return false
        if (!doc.isEditable) return false
        return runCatching {
            val file = fileOf(doc)
            file.writeText(text, Charsets.UTF_8)
            _documents.value = _documents.value.map {
                if (it.id == id) it.copy(size = file.length()) else it
            }
            persistDocuments()
            MoyunLog.i(TAG, "保存文档 ${doc.name}（${file.length()} B）")
            true
        }.onFailure { MoyunLog.e(TAG, "保存文档失败 ${doc.name}", it) }.getOrDefault(false)
    }

    /** 新建文档（扫描生成的 PNG 页 / 合成 PDF / OCR 文本）。 */
    fun addDocument(name: String, ext: String, bytes: ByteArray): Document? {
        val safeExt = ext.lowercase().removePrefix(".")
        if (safeExt !in SUPPORTED_EXTS) {
            MoyunLog.w(TAG, "不支持新建的文档类型：$ext")
            return null
        }
        if (bytes.isEmpty()) {
            MoyunLog.w(TAG, "拒绝写入空文档：$name")
            return null
        }
        return runCatching {
            documentsDir.mkdirs()
            val id = UUID.randomUUID().toString()
            val target = File(documentsDir, "$id.$safeExt")
            target.writeBytes(bytes)
            val doc = Document(
                id = id,
                name = name,
                ext = safeExt,
                size = target.length(),
                importedAt = System.currentTimeMillis(),
                lastOpenedAt = 0L
            )
            _documents.value = _documents.value + doc
            persistDocuments()
            MoyunLog.i(TAG, "新建文档 ${doc.name}（${doc.size} B）")
            doc
        }.onFailure { MoyunLog.e(TAG, "新建文档失败：$name", it) }.getOrNull()
    }

    /** 直接读取文档原始字节（图片渲染、OCR 用）。 */
    suspend fun readBytes(doc: Document): ByteArray? = withContext(Dispatchers.IO) {
        runCatching { fileOf(doc).readBytes() }.getOrNull()
    }

    // ================================================================ 笔记

    fun note(id: String): Note? = _notes.value.firstOrNull { it.id == id }

    fun createNote(): Note {
        val note = Note(
            id = UUID.randomUUID().toString(),
            content = "",
            updatedAt = System.currentTimeMillis(),
            pinned = false
        )
        _notes.value = listOf(note) + _notes.value
        persistNotes()
        MoyunLog.i(TAG, "新建笔记 ${note.id}")
        return note
    }

    fun updateNoteContent(id: String, content: String) {
        var changed = false
        _notes.value = _notes.value.map { note ->
            if (note.id == id && note.content != content) {
                changed = true
                note.copy(content = content, updatedAt = System.currentTimeMillis())
            } else note
        }
        if (changed) persistNotes()
    }

    fun toggleNotePinned(id: String) {
        _notes.value = _notes.value.map { note ->
            if (note.id == id) note.copy(pinned = !note.pinned) else note
        }
        persistNotes()
    }

    fun deleteNote(id: String) {
        _notes.value = _notes.value.filterNot { it.id == id }
        persistNotes()
        MoyunLog.i(TAG, "删除笔记 $id")
    }

    /** 删除并返回被删笔记，供 UI 撤销。 */
    fun deleteNoteAndReturn(id: String): Note? {
        val removed = _notes.value.firstOrNull { it.id == id }
        if (removed != null) {
            _notes.value = _notes.value.filterNot { it.id == id }
            persistNotes()
            MoyunLog.i(TAG, "删除笔记 $id（可撤销）")
        }
        return removed
    }

    /** 恢复被删笔记到列表顶部。 */
    fun restoreNote(note: Note) {
        if (_notes.value.none { it.id == note.id }) {
            _notes.value = listOf(note) + _notes.value
            persistNotes()
            MoyunLog.i(TAG, "恢复笔记 ${note.id}")
        }
    }

    // ================================================================ 待办

    fun addTodo(text: String, priority: Int, dueDay: Long) {
        val content = text.trim()
        if (content.isEmpty()) return
        val todo = Todo(
            id = UUID.randomUUID().toString(),
            text = content,
            done = false,
            priority = priority.coerceIn(0, 2),
            createdAt = System.currentTimeMillis(),
            dueDay = dueDay
        )
        _todos.value = _todos.value + todo
        persistTodos()
    }

    fun toggleTodo(id: String) {
        _todos.value = _todos.value.map { todo ->
            if (todo.id == id) todo.copy(done = !todo.done) else todo
        }
        persistTodos()
    }

    fun updateTodo(todo: Todo) {
        _todos.value = _todos.value.map { if (it.id == todo.id) todo else it }
        persistTodos()
    }

    fun deleteTodo(id: String) {
        _todos.value = _todos.value.filterNot { it.id == id }
        persistTodos()
    }

    // ================================================================ 专注

    fun addFocusSession(minutes: Int) {
        if (minutes <= 0) return
        val session = FocusSession(
            id = UUID.randomUUID().toString(),
            startedAt = System.currentTimeMillis(),
            minutes = minutes
        )
        _focus.value = _focus.value + session
        persistFocus()
        MoyunLog.i(TAG, "记录专注 ${minutes} 分钟")
    }

    fun todayFocusCount(): Int = _focus.value.count { dayOf(it.startedAt) == LocalDate.now().toEpochDay() }

    fun todayFocusMinutes(): Int =
        _focus.value.filter { dayOf(it.startedAt) == LocalDate.now().toEpochDay() }.sumOf { it.minutes }

    /** 最近 [days] 天的专注分钟数，按时间从旧到新。 */
    fun recentFocusMinutes(days: Int): List<Pair<LocalDate, Int>> {
        val today = LocalDate.now()
        val grouped = _focus.value.groupBy { dayOf(it.startedAt) }
        return (days - 1 downTo 0).map { offset ->
            val date = today.minusDays(offset.toLong())
            date to (grouped[date.toEpochDay()]?.sumOf { it.minutes } ?: 0)
        }
    }

    fun storageUsedBytes(): Long = runCatching {
        root.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }.getOrDefault(0L)

    // ================================================================ 持久化

    private fun persistDocuments() = writeJson("documents.json") {
        JSONArray().apply {
            _documents.value.forEach { doc ->
                put(
                    JSONObject().apply {
                        put("id", doc.id)
                        put("name", doc.name)
                        put("ext", doc.ext)
                        put("size", doc.size)
                        put("importedAt", doc.importedAt)
                        put("lastOpenedAt", doc.lastOpenedAt)
                    }
                )
            }
        }
    }

    private fun persistNotes() = writeJson("notes.json") {
        JSONArray().apply {
            _notes.value.forEach { note ->
                put(
                    JSONObject().apply {
                        put("id", note.id)
                        put("content", note.content)
                        put("updatedAt", note.updatedAt)
                        put("pinned", note.pinned)
                    }
                )
            }
        }
    }

    private fun persistTodos() = writeJson("todos.json") {
        JSONArray().apply {
            _todos.value.forEach { todo ->
                put(
                    JSONObject().apply {
                        put("id", todo.id)
                        put("text", todo.text)
                        put("done", todo.done)
                        put("priority", todo.priority)
                        put("createdAt", todo.createdAt)
                        put("dueDay", todo.dueDay)
                    }
                )
            }
        }
    }

    private fun persistFocus() = writeJson("focus.json") {
        JSONArray().apply {
            _focus.value.forEach { session ->
                put(
                    JSONObject().apply {
                        put("id", session.id)
                        put("startedAt", session.startedAt)
                        put("minutes", session.minutes)
                    }
                )
            }
        }
    }

    private fun readDocuments(): List<Document> = readArray("documents.json").mapNotNull { o ->
        val id = o.optString("id")
        if (id.isBlank()) return@mapNotNull null
        Document(
            id = id,
            name = o.optString("name", "未命名"),
            ext = o.optString("ext", "txt"),
            size = o.optLong("size", 0L),
            importedAt = o.optLong("importedAt", 0L),
            lastOpenedAt = o.optLong("lastOpenedAt", 0L)
        )
    }

    private fun readNotes(): List<Note> = readArray("notes.json").mapNotNull { o ->
        val id = o.optString("id")
        if (id.isBlank()) return@mapNotNull null
        Note(
            id = id,
            content = o.optString("content", ""),
            updatedAt = o.optLong("updatedAt", 0L),
            pinned = o.optBoolean("pinned", false)
        )
    }

    private fun readTodos(): List<Todo> = readArray("todos.json").mapNotNull { o ->
        val id = o.optString("id")
        if (id.isBlank()) return@mapNotNull null
        Todo(
            id = id,
            text = o.optString("text", ""),
            done = o.optBoolean("done", false),
            priority = o.optInt("priority", 1),
            createdAt = o.optLong("createdAt", 0L),
            dueDay = o.optLong("dueDay", 0L)
        )
    }

    private fun readFocus(): List<FocusSession> = readArray("focus.json").mapNotNull { o ->
        val id = o.optString("id")
        if (id.isBlank()) return@mapNotNull null
        FocusSession(
            id = id,
            startedAt = o.optLong("startedAt", 0L),
            minutes = o.optInt("minutes", 0)
        )
    }

    private fun readArray(name: String): List<JSONObject> {
        val file = File(root, name)
        if (!file.exists()) return emptyList()
        val array = JSONArray(file.readText(Charsets.UTF_8))
        return (0 until array.length()).mapNotNull { array.optJSONObject(it) }
    }

    private fun writeJson(name: String, build: () -> JSONArray) {
        runCatching {
            root.mkdirs()
            File(root, name).writeText(build().toString(), Charsets.UTF_8)
        }.onFailure { MoyunLog.e(TAG, "写入 $name 失败", it) }
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (index >= 0) cursor.getString(index) else null
                } else null
            }
    }.getOrNull()

    fun dayOf(millis: Long): Long =
        Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay()
}
