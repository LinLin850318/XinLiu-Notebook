package com.notebook.dlam.literature.data.model

/**
 * 学术数据源枚举
 */
enum class PaperSource(
    val displayName: String,
    val badgeColor: Long
) {
    CROSSREF("Crossref", 0xFF007AFF),
    OPENALEX("OpenAlex", 0xFF6C5CE7),
    ARXIV("arXiv", 0xFFB31B1B),
    DOAJ("DOAJ", 0xFF34C759),
    SEMANTIC_SCHOLAR("Semantic Scholar", 0xFFF59E0B),
    PUBMED("PubMed", 0xFF007AFF),
    BIORXIV("bioRxiv", 0xFF8E44AD),

    // ---- v3.2.0 新增数据源（全部免 API Key，CORE 保留接口） ----
    EUROPE_PMC("Europe PMC", 0xFF0B8A8A),
    DATACITE("DataCite", 0xFF2E7D32),
    HAL("HAL", 0xFF1565C0),
    PLOS("PLOS", 0xFFD97706),
    CORE("CORE", 0xFF6D28D9);

    companion object {
        /** 根据标签文本反查，去重用 */
        fun fromName(name: String): PaperSource? =
            entries.find { it.name.equals(name, ignoreCase = true) }
    }
}

/**
 * 统一文献模型，跨所有数据源
 */
data class Paper(
    val doi: String,
    val title: String,
    val authors: List<String>,
    val journal: String,
    val year: String,
    val abstract: String,
    val citationCount: Int,
    val referenceCount: Int,
    val source: PaperSource,
    val fullTextUrl: String?,
    val pdfUrl: String?,
    val isOa: Boolean,
    /** 其他来源（去重后合并的 alternative sources） */
    val alternativeSources: List<PaperSource> = emptyList(),
    /** 分类标签（arXiv category 等） */
    val category: String = ""
) {
    /** DOI 去重 key；无 DOI 时用 title+year */
    fun dedupKey(): String {
        return if (doi.isNotBlank()) doi.lowercase()
        else "${title.lowercase()}|$year"
    }

    /** 作者展示：前3位 + et al. */
    fun authorsDisplay(): String {
        if (authors.isEmpty()) return "未知"
        return if (authors.size <= 3) authors.joinToString(", ")
        else authors.take(3).joinToString(", ") + " et al."
    }
}
