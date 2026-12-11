package com.notebook.dlam.literature.data.model

/**
 * 统一的文献列表项，用于 UI 层展示（兼容旧数据层的 LiteratureItem 口径）。
 */
data class LiteratureItem(
    val doi: String,
    val title: String,
    val authors: List<String>,
    val journal: String,
    val year: String,
    val abstract: String,
    val citedByCount: Int,
    val referenceCount: Int,
    val volume: String,
    val issue: String,
    val page: String,
    val isOa: Boolean,
    val fullTextUrl: String?,
    val publisherUrl: String
) {
    /** 作者展示字符串：前 3 位 + et al. */
    fun authorsDisplay(): String {
        if (authors.isEmpty()) return ""
        return if (authors.size <= 3) {
            authors.joinToString(", ")
        } else {
            authors.take(3).joinToString(", ") + " et al."
        }
    }
}
