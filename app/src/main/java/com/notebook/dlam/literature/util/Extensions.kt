package com.notebook.dlam.literature.util

/** 收藏 / 历史本地主键前缀：无 DOI 的文献（arXiv 预印本等）用标题+年份做稳定 key */
const val LOCAL_KEY_PREFIX = "moyun:"

/**
 * 本地存储主键：优先 DOI；无 DOI 时退化到 [Paper.dedupKey] 并加前缀，
 * 避免多篇无 DOI 文献共用空串主键而互相覆盖。
 */
fun com.notebook.dlam.literature.data.model.Paper.favoriteKey(): String =
    doi.ifBlank { LOCAL_KEY_PREFIX + dedupKey() }

/** 从本地主键还原可展示的 DOI（无 DOI 文献返回空串） */
fun localKeyToDoi(key: String): String =
    if (key.startsWith(LOCAL_KEY_PREFIX)) "" else key

/** 摘要清洗：去除 JATS / HTML 标签，压缩多余空白 */
fun String?.cleanAbstract(): String {
    if (this.isNullOrBlank()) return ""
    return this
        .replace(Regex("(?i)</jats:p>"), "\n")
        .replace(Regex("(?i)<jats:[^>]+>"), "")
        .replace(Regex("(?i)</?jats:[^>]*>"), "")
        .replace(Regex("(?i)<[^>]{0,40}>"), " ")
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace(Regex("[ \\t]+"), " ")
        .replace(Regex(" *\\n *"), "\n")
        .trim()
}

/** DOI 格式校验：10.XXXX/... */
private val DOI_REGEX = Regex("^10\\.\\d{4,9}/\\S+$")

fun String?.isValidDoi(): Boolean {
    if (this.isNullOrBlank()) return false
    return DOI_REGEX.matches(trim())
}

/** 从 URL 中猜测 DOI */
fun String?.doiFromUrl(): String {
    if (this.isNullOrBlank()) return ""
    val trimmed = trim()
    val idx = trimmed.indexOf("10.")
    return if (idx >= 0) trimmed.substring(idx).substringBefore("?") else ""
}

/** 统一生成可点击原文地址 */
fun doiLink(doi: String): String = if (doi.isBlank()) "" else Constants.DOI_BASE_URL + doi.trim()

/** 引用文本（GB/T 7714 风格简化） */
fun citationText(
    authors: List<String>,
    title: String,
    journal: String,
    year: String,
    doi: String
): String {
    val authorPart = when {
        authors.isEmpty() -> "佚名"
        authors.size <= 3 -> authors.joinToString(", ")
        else -> authors.take(3).joinToString(", ") + ", 等"
    }
    val tail = buildString {
        if (journal.isNotBlank()) append(" $journal")
        if (year.isNotBlank()) append(", $year")
        if (doi.isNotBlank()) append(". DOI: $doi")
        else append('.')
    }
    return "$authorPart. $title.$tail"
}
