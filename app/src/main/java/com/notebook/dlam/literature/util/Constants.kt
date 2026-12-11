package com.notebook.dlam.literature.util

/**
 * 全局常量
 */
object Constants {
    const val CROSSREF_BASE_URL = "https://api.crossref.org/"
    const val OPENALEX_BASE_URL = "https://api.openalex.org/"
    const val ARXIV_BASE_URL = "https://export.arxiv.org/api/query"
    const val DOAJ_BASE_URL = "https://doaj.org/api/search/articles/"
    const val PUBMED_BASE_URL = "https://eutils.ncbi.nlm.nih.gov/entrez/eutils"
    const val SEMANTIC_SCHOLAR_BASE_URL = "https://api.semanticscholar.org/graph/v1/paper/search"
    const val BIORXIV_BASE_URL = "https://api.biorxiv.org/details/biorxiv/"

    // ---- v3.2.0 新增数据源（全部免 Key，CORE 需 Key 才启用） ----
    const val EUROPE_PMC_BASE_URL =
        "https://www.ebi.ac.uk/europepmc/webservices/rest/search"
    const val DATACITE_BASE_URL = "https://api.datacite.org/dois"
    const val HAL_BASE_URL = "https://api.archives-ouvertes.fr/search/"
    const val PLOS_BASE_URL = "https://api.plos.org/search"
    const val CORE_BASE_URL = "https://api.core.ac.uk/v3/search/works"

    /** CORE 官方需要 API Key（免费申请）；留空时该源保留接口但返回空，不拖垮其它源。 */
    const val CORE_API_KEY = ""

    const val DOI_BASE_URL = "https://doi.org/"

    /** 分页大小 */
    const val PAGE_SIZE = 10

    /** 热门搜索关键词 */
    val HOT_KEYWORDS = listOf(
        "machine learning",
        "deep learning",
        "COVID-19",
        "climate change",
        "CRISPR",
        "quantum computing",
        "neural network",
        "RNA",
        "graphene",
        "renewable energy"
    )

    /** 常用检索分类 */
    val CATEGORY_LABELS = listOf("综合", "开放获取", "物理/CS/数学", "生物医学")
}
