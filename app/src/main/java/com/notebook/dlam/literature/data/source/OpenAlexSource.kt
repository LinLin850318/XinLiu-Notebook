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
 * OpenAlex 数据源：/works?search=...
 *
 * 摘要为倒排索引（word -> 位置列表），需还原为自然语序。
 */
class OpenAlexSource : SearchSource {

    override val source = PaperSource.OPENALEX

    override suspend fun search(
        query: String,
        page: Int,
        pageSize: Int
    ): NetworkResult<List<Paper>> = runCatching {
        val url = Constants.OPENALEX_BASE_URL + "works" +
            "?search=" + URLEncoder.encode(query, "UTF-8") +
            "&per-page=$pageSize&page=${page.coerceAtLeast(1)}" +
            "&mailto=moyun@example.com"
        val body = Http.getText(url)
        val results = JSONObject(body).arrayOrEmpty("results")
        buildList {
            for (i in 0 until results.length()) {
                val w = results.objAt(i) ?: continue
                add(w.toPaper())
            }
        }
    }.fold(
        onSuccess = { NetworkResult.Success(it) },
        onFailure = { NetworkResult.Error("OpenAlex: ${it.message ?: "请求失败"}") }
    )

    private fun JSONObject.toPaper(): Paper {
        val abstract = objOrNull("abstract_inverted_index")?.let { restoreAbstract(it) } ?: ""
        val oa = objOrNull("open_access")
        val location = objOrNull("primary_location")
        val sourceNode = location?.objOrNull("source")
        val authors = buildList {
            val nodes = arrayOrEmpty("authorships")
            for (i in 0 until nodes.length()) {
                val name = nodes.objAt(i)?.objOrNull("author")?.str("display_name").orEmpty()
                if (name.isNotBlank()) add(name)
            }
        }
        return Paper(
            doi = str("doi").removePrefix("https://doi.org/"),
            title = strOrNull("title") ?: strOrNull("display_name") ?: "无标题",
            authors = authors,
            journal = sourceNode?.strOrNull("display_name") ?: "OpenAlex",
            year = optInt("publication_year", 0).takeIf { it > 0 }?.toString() ?: "",
            abstract = abstract,
            citationCount = optInt("cited_by_count", 0),
            referenceCount = 0,
            source = PaperSource.OPENALEX,
            fullTextUrl = location?.strOrNull("landing_page_url"),
            pdfUrl = location?.strOrNull("pdf_url") ?: oa?.strOrNull("oa_url"),
            isOa = oa?.optBoolean("is_oa", false) ?: false
        )
    }

    /** 倒排索引还原：position -> word */
    private fun restoreAbstract(index: JSONObject): String {
        val slots = sortedMapOf<Int, String>()
        val keys = index.keys()
        while (keys.hasNext()) {
            val word = keys.next()
            val positions = index.optJSONArray(word) ?: continue
            for (i in 0 until positions.length()) {
                slots[positions.optInt(i, -1)] = word
            }
        }
        return slots.values.joinToString(" ")
    }
}
