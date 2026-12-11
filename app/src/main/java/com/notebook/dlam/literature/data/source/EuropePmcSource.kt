package com.notebook.dlam.literature.data.source

import com.notebook.dlam.literature.data.model.Paper
import com.notebook.dlam.literature.data.model.PaperSource
import com.notebook.dlam.literature.data.remote.Http
import com.notebook.dlam.literature.util.Constants
import com.notebook.dlam.literature.util.NetworkResult
import com.notebook.dlam.literature.util.arrayOrEmpty
import com.notebook.dlam.literature.util.cleanAbstract
import com.notebook.dlam.literature.util.objAt
import com.notebook.dlam.literature.util.objOrNull
import com.notebook.dlam.literature.util.str
import org.json.JSONObject
import java.net.URLEncoder

/**
 * Europe PMC 数据源（REST，免费、免 Key）
 *
 * 文档：https://europepmc.org/RestfulWebService
 * 覆盖生命科学 / 医学 / 预印本，接口返回 JSON，元数据比 PubMed E-utilities 更完整。
 * 实测：`/search?query=...&format=json&resultType=core` 返回 200。
 */
class EuropePmcSource : SearchSource {

    override val source = PaperSource.EUROPE_PMC

    override suspend fun search(
        query: String,
        page: Int,
        pageSize: Int
    ): NetworkResult<List<Paper>> = runCatching {
        val keyword = query.trim()
        val url = Constants.EUROPE_PMC_BASE_URL +
            "?query=" + URLEncoder.encode(keyword, "UTF-8") +
            "&format=json&resultType=core&pageSize=$pageSize" +
            "&page=" + page.coerceAtLeast(1)
        val root = JSONObject(Http.getText(url))
        val items = root.objOrNull("resultList")?.arrayOrEmpty("result")
            ?: return@runCatching emptyList()
        buildList {
            for (i in 0 until items.length()) {
                val item = items.objAt(i) ?: continue
                add(item.toPaper())
            }
        }
    }.fold(
        onSuccess = { NetworkResult.Success(it) },
        onFailure = { NetworkResult.Error("Europe PMC: ${it.message ?: "请求失败"}") }
    )

    private fun JSONObject.toPaper(): Paper {
        val authors = buildList {
            val list = objOrNull("authorList")?.arrayOrEmpty("author")
            if (list != null) {
                for (i in 0 until list.length()) {
                    val name = list.objAt(i)?.str("fullName").orEmpty().trim()
                    if (name.isNotBlank()) add(name)
                }
            }
            if (isEmpty()) {
                str("authorString").split(",")
                    .map { it.trim() }
                    .filter { it.isNotBlank() }
                    .forEach { add(it) }
            }
        }

        val journalInfo = objOrNull("journalInfo")
        val journal = journalInfo?.objOrNull("journal")
        val journalTitle = journal?.str("title").orEmpty()
            .ifBlank { journal?.str("medlineAbbreviation").orEmpty() }
            .ifBlank { str("journalTitle") }
            .ifBlank { "未知期刊" }

        val oa = str("isOpenAccess").equals("Y", ignoreCase = true)

        // 全文 / PDF：优先取开放获取链接，其次 PMC 页面
        var fullText: String? = null
        var pdfUrl: String? = null
        val urls = objOrNull("fullTextUrlList")?.arrayOrEmpty("fullTextUrl")
        if (urls != null) {
            for (i in 0 until urls.length()) {
                val entry = urls.objAt(i) ?: continue
                val url = entry.str("url").takeIf { it.isNotBlank() } ?: continue
                val style = entry.str("documentStyle")
                val openAccess = entry.str("availabilityCode").equals("OA", true) ||
                    entry.str("availability").contains("open", true)
                if (!openAccess) continue
                when {
                    style.equals("pdf", true) -> if (pdfUrl == null) pdfUrl = url
                    style.equals("html", true) && fullText == null -> fullText = url
                }
            }
        }
        val pmcid = str("pmcid")
        val doi = str("doi")
        if (fullText == null && pmcid.isNotBlank()) {
            fullText = "https://www.ncbi.nlm.nih.gov/pmc/articles/$pmcid/"
        }
        if (fullText == null && oa && str("doi").isNotBlank()) fullText = Constants.DOI_BASE_URL + str("doi")
        if (pdfUrl == null && str("hasPDF").equals("Y", true) && pmcid.isNotBlank()) {
            pdfUrl = "https://www.ncbi.nlm.nih.gov/pmc/articles/$pmcid/pdf/"
        }

        return Paper(
            doi = doi,
            title = str("title").ifBlank { "无标题" },
            authors = authors,
            journal = journalTitle,
            year = str("pubYear"),
            abstract = str("abstractText").cleanAbstract(),
            citationCount = optInt("citedByCount", 0),
            referenceCount = 0,
            source = PaperSource.EUROPE_PMC,
            fullTextUrl = fullText,
            pdfUrl = pdfUrl,
            isOa = oa,
            category = ""
        )
    }
}
