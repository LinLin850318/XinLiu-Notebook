package com.notebook.dlam.literature.data.poetry

import com.notebook.dlam.literature.data.model.Poem
import com.notebook.dlam.literature.data.model.PoetryDomain
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest

/**
 * chinese-poetry 语料解析器。
 *
 * 各语料文件结构不统一，最深可到四层（如声律启蒙、唐诗三百首、古文觀止），
 * 因此采用递归下钻：任何带字符串正文的节点视为叶子作品，其余节点视为分节，
 * 标题与作者等字段就近继承。
 */
object PoetryParser {

    private val BODY_KEYS = listOf("paragraphs", "content", "para")
    private val TITLE_KEYS = listOf("title", "rhythmic", "chapter", "type")
    private val EXTRA_KEYS = listOf(
        "rhythmic", "chapter", "section", "subchapter", "type",
        "source", "tags", "comment", "abstract", "id"
    )
    private const val MAX_DEPTH = 10
    private const val FALLBACK_TITLE_MAX = 24

    fun parse(json: String, collection: String, domain: PoetryDomain, shardId: String): List<Poem> {
        val text = json.trim()
        require(text.isNotEmpty()) { "语料内容为空" }
        val root: Any = if (text.startsWith("[")) JSONArray(text) else JSONObject(text)
        val out = ArrayList<Poem>()
        walk(root, "", "", "", emptyMap(), domain, collection, shardId, out, 0)
        return out
    }

    private fun walk(
        node: Any?,
        path: String,
        author: String,
        abstract: String,
        inherited: Map<String, String>,
        domain: PoetryDomain,
        collection: String,
        shardId: String,
        out: MutableList<Poem>,
        depth: Int
    ) {
        if (depth > MAX_DEPTH) return

        when (node) {
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    walk(node.opt(i), path, author, abstract, inherited, domain, collection, shardId, out, depth + 1)
                }
            }

            is JSONObject -> {
                val lines = bodyLines(node)
                if (lines.isNotEmpty()) {
                    toPoem(node, lines, path, author, abstract, inherited, domain, collection, shardId)?.let { out += it }
                    return
                }

                val nextPath = str(node, *TITLE_KEYS.toTypedArray()) ?: path
                val nextAuthor = str(node, "author") ?: author
                val nextAbstract = str(node, "abstract") ?: abstract
                val extra = LinkedHashMap(inherited)
                for (key in EXTRA_KEYS) {
                    str(node, key)?.let { extra.putIfAbsent(key, it) }
                }

                val keys = node.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    if (key in BODY_KEYS || key in EXTRA_KEYS || key == "author" || key == "title") continue
                    val child = node.opt(key)
                    if (child is JSONArray || child is JSONObject) {
                        walk(child, nextPath, nextAuthor, nextAbstract, extra, domain, collection, shardId, out, depth + 1)
                    }
                }
            }
        }
    }

    /** 提取正文字段：支持字符串数组与单个字符串两种形态。 */
    private fun bodyLines(node: JSONObject): List<String> {
        for (key in BODY_KEYS) {
            when (val value = node.opt(key)) {
                is JSONArray -> {
                    val lines = (0 until value.length()).mapNotNull { i ->
                        value.opt(i)?.toString()?.trim()?.takeIf { it.isNotEmpty() }
                    }
                    if (lines.isNotEmpty()) return lines
                }

                is String -> {
                    val lines = value.split('\n').map { it.trim() }.filter { it.isNotEmpty() }
                    if (lines.isNotEmpty()) return lines
                }
            }
        }
        return emptyList()
    }

    private fun toPoem(
        node: JSONObject,
        lines: List<String>,
        path: String,
        author: String,
        abstract: String,
        inherited: Map<String, String>,
        domain: PoetryDomain,
        collection: String,
        shardId: String
    ): Poem? {
        val title = str(node, *TITLE_KEYS.toTypedArray())
            ?: path.takeIf { it.isNotBlank() }
            ?: fallbackTitle(lines.first())
        val poemAuthor = str(node, "author") ?: author
        val extra = LinkedHashMap(inherited)
        for (key in EXTRA_KEYS) {
            str(node, key)?.let { extra.putIfAbsent(key, it) }
        }
        val excerpt = abstract.ifBlank { lines.first().take(60) }
        val id = str(node, "id") ?: stableId(collection, title, poemAuthor, lines.firstOrNull())

        if (title.isBlank() && lines.isEmpty()) return null

        return Poem(
            id = id,
            title = title.ifBlank { fallbackTitle(lines.first()) },
            author = poemAuthor,
            lines = lines,
            domain = domain,
            collection = collection,
            excerpt = excerpt,
            extra = extra,
            shardId = shardId
        )
    }

    private fun str(node: JSONObject, vararg keys: String): String? {
        for (key in keys) {
            val value = node.optString(key, "").trim()
            if (value.isNotEmpty()) return value
        }
        return null
    }

    private fun fallbackTitle(firstLine: String): String {
        val s = firstLine.substringBefore('。').substringBefore('！').substringBefore('？')
        val c = s.ifBlank { firstLine }
        return if (c.length > FALLBACK_TITLE_MAX) c.take(FALLBACK_TITLE_MAX - 1) + "…" else c
    }

    private fun stableId(vararg parts: String?): String {
        val raw = parts.joinToString("|") { it.orEmpty() }
        val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
        return digest.take(12).joinToString("") { "%02x".format(it) }
    }
}
