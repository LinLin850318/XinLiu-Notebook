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
 * PLOS 数据源（Public Library of Science 官方检索 API，免费、免 Key）
 *
 * 文档：https://api.plos.org/solr/search
 * 实测：`/search?q=...&rows=n&fl=...` 返回 200，全部为开放获取期刊论文。
 */
class PlosSource : SearchSource {

    override val source = PaperSource.PLOS

    override suspend fun search(
        query: String,
        page: Int,
        pageSize: Int
    ): NetworkResult<List<Paper>> = runCatching {
        val keyword = query.trim()
        val start = ((page - 1).coerceAtLeast(0)) * pageSize
        val fields = "id,title,author_display,journal,publication_date,abstract,doi,counter_total_all"
        val url = Constants.PLOS_BASE_URL +
            "?q=" + URLEncoder.encode(keyword, "UTF-8") +
            "&rows=$pageSize&start=$start&fl=$fields&wt=json"
        val root = JSONObject(Http.getText(url))
        val docs = root.objOrNull("response")?.arrayOrEmpty("docs")
            ?: return@runCatching emptyList()
        buildList {
            for (i in 0 until docs.length()) {
                val doc = docs.objAt(i) ?: continue
                add(doc.toPaper())
            }
        }
    }.fold(
        onSuccess = { NetworkResult.Success(it) },
        onFailure = { NetworkResult.Error("PLOS: ${it.message ?: "请求失败"}") }
    )

    private fun JSONObject.toPaper(): Paper {
        val doi = when {
            arrayOrEmpty("doi").length() > 0 -> arrayOrEmpty("doi").optString(0, "")
            else -> str("id")
        }
        val authors = buildList {
            val list = arrayOrEmpty("author_display")
            for (i in 0 until list.length()) {
                val name = list.optString(i, "").trim()
                if (name.isNotBlank()) add(name)
            }
        }
        val date = str("publication_date")
        val year = date.take(4).takeIf { it.length == 4 } ?: ""
        return Paper(
            doi = doi,
            title = str("title").cleanAbstract().ifBlank { "无标题" },
            authors = authors,
            journal = str("journal").ifBlank { "PLOS" },
            year = year,
            abstract = arrayOrEmpty("abstract").optString(0, "").cleanAbstract(),
            citationCount = 0,
            referenceCount = 0,
            source = PaperSource.PLOS,
            fullTextUrl = doi.takeIf { it.isNotBlank() }?.let { Constants.DOI_BASE_URL + it },
            pdfUrl = null,
            isOa = true
        )
    }
}
