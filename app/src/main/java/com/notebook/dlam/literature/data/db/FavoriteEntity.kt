package com.notebook.dlam.literature.data.db

import com.notebook.dlam.literature.data.model.Paper
import com.notebook.dlam.literature.data.model.PaperSource
import com.notebook.dlam.literature.util.doiLink
import com.notebook.dlam.literature.util.favoriteKey
import com.notebook.dlam.literature.util.localKeyToDoi

/**
 * 收藏文献实体，以 DOI 为主键。
 *
 * 字段与历史上 Room 版 `favorites` 表完全一致，保证 3.0 覆盖安装后旧收藏可继续读取。
 * 无 DOI 的文献（arXiv 预印本等）主键使用 `moyun:标题|年份`，见 [favoriteKey]。
 */
data class FavoriteEntity(
    val doi: String,
    val title: String,
    val authors: String,        // 逗号分隔的作者列表
    val journal: String,
    val year: String,
    val abstract: String,
    val isOa: Boolean,
    val fullTextUrl: String?,
    val publisherUrl: String,
    val citedByCount: Int,
    val referenceCount: Int,
    val volume: String,
    val issue: String,
    val page: String,
    val collectedAt: Long
)

fun Paper.toFavoriteEntity(collectedAt: Long = System.currentTimeMillis()): FavoriteEntity =
    FavoriteEntity(
        doi = favoriteKey(),
        title = title,
        authors = authors.joinToString(", "),
        journal = journal,
        year = year,
        abstract = abstract,
        isOa = isOa,
        fullTextUrl = fullTextUrl,
        publisherUrl = doiLink(doi),
        citedByCount = citationCount,
        referenceCount = referenceCount,
        volume = "",
        issue = "",
        page = "",
        collectedAt = collectedAt
    )

fun FavoriteEntity.toPaper(): Paper = Paper(
    doi = localKeyToDoi(doi),
    title = title,
    authors = authors.split(",").map { it.trim() }.filter { it.isNotEmpty() },
    journal = journal,
    year = year,
    abstract = abstract,
    citationCount = citedByCount,
    referenceCount = referenceCount,
    source = PaperSource.CROSSREF,
    fullTextUrl = fullTextUrl,
    pdfUrl = null,
    isOa = isOa
)
