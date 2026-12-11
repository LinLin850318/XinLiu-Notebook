package com.notebook.dlam.literature.data.source

import com.notebook.dlam.literature.data.model.Paper
import com.notebook.dlam.literature.data.model.PaperSource
import com.notebook.dlam.literature.data.remote.Http
import com.notebook.dlam.literature.util.Constants
import com.notebook.dlam.literature.util.NetworkResult
import com.notebook.dlam.literature.util.arrayOrEmpty
import com.notebook.dlam.literature.util.objAt
import com.notebook.dlam.literature.util.objOrNull
import com.notebook.dlam.literature.util.str
import com.notebook.dlam.literature.util.strOrNull
import org.json.JSONObject
import java.net.URLEncoder

/**
 * DOAJ（开放获取期刊）数据源
 */
class DoajSource : SearchSource {

    override val source = PaperSource.DOAJ

    override suspend fun search(
        query: String,
        page: Int,
        pageSize: Int
    ): NetworkResult<List<Paper>> = runCatching {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val url = Constants.DOAJ_BASE_URL + encoded + "?page=${page.coerceAtLeast(1)}&pageSize=$pageSize"
        val body = Http.getText(url)
        val results = JSONObject(body).arrayOrEmpty("results")
        buildList {
            for (i in 0 until results.length()) {
                val bib = results.objAt(i)?.objOrNull("bibjson") ?: continue
                add(bib.toPaper())
            }
        }
    }.fold(
        onSuccess = { NetworkResult.Success(it) },
        onFailure = { NetworkResult.Error("DOAJ: ${it.message ?: "请求失败"}") }
    )

    private fun JSONObject.toPaper(): Paper {
        val identifiers = arrayOrEmpty("identifier")
        var doi = ""
        for (i in 0 until identifiers.length()) {
            val id = identifiers.objAt(i) ?: continue
            if (id.str("type").equals("doi", true)) {
                doi = id.str("id")
                break
            }
        }
        val authors = buildList {
            val array = arrayOrEmpty("author")
            for (i in 0 until array.length()) {
                val name = array.objAt(i)?.str("name").orEmpty()
                if (name.isNotBlank()) add(name)
            }
        }
        var fulltext: String? = null
        val links = arrayOrEmpty("link")
        for (i in 0 until links.length()) {
            val link = links.objAt(i) ?: continue
            if (link.str("type").equals("fulltext", true)) {
                fulltext = link.strOrNull("url")
                break
            }
        }
        return Paper(
            doi = doi,
            title = strOrNull("title") ?: "无标题",
            authors = authors,
            journal = objOrNull("journal")?.strOrNull("title") ?: "DOAJ Journal",
            year = str("year"),
            abstract = str("abstract").trim(),
            citationCount = 0,
            referenceCount = 0,
            source = PaperSource.DOAJ,
            fullTextUrl = fulltext,
            pdfUrl = null,
            isOa = true
        )
    }
}
