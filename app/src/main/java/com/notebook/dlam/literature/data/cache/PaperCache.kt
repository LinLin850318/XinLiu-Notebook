package com.notebook.dlam.literature.data.cache

import com.notebook.dlam.literature.data.model.LiteratureItem
import com.notebook.dlam.literature.data.model.Paper
import com.notebook.dlam.literature.data.model.PaperSource

/**
 * 页面间传递文献数据的内存缓存。
 * 不使用 SavedStateHandle（要求 Parcelable），改用进程内单例 Map。
 * 导航前 put，详情页 get，使用后可 remove。
 */
object PaperCache {
    private val cache = mutableMapOf<String, Paper>()

    fun put(paper: Paper) {
        if (paper.doi.isNotBlank()) cache[paper.doi] = paper
    }

    fun putLiteratureItem(item: LiteratureItem) {
        val paper = Paper(
            doi = item.doi,
            title = item.title,
            authors = item.authors,
            journal = item.journal,
            year = item.year,
            abstract = item.abstract,
            citationCount = item.citedByCount,
            referenceCount = item.referenceCount,
            source = PaperSource.CROSSREF,
            fullTextUrl = item.fullTextUrl,
            pdfUrl = null,
            isOa = item.isOa
        )
        put(paper)
    }

    fun get(doi: String): Paper? = cache[doi]

    fun remove(doi: String) { cache.remove(doi) }

    fun clear() { cache.clear() }
}
