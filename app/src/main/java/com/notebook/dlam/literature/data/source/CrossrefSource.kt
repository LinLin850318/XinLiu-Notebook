package com.notebook.dlam.literature.data.source

import com.notebook.dlam.literature.data.model.Paper
import com.notebook.dlam.literature.data.model.PaperSource
import com.notebook.dlam.literature.data.remote.Http
import com.notebook.dlam.literature.util.Constants
import com.notebook.dlam.literature.util.NetworkResult
import com.notebook.dlam.literature.util.arrayOrEmpty
import com.notebook.dlam.literature.util.cleanAbstract
import com.notebook.dlam.literature.util.firstNonBlank
import com.notebook.dlam.literature.util.objAt
import com.notebook.dlam.literature.util.objOrNull
import com.notebook.dlam.literature.util.str
import org.json.JSONObject
import java.net.URLEncoder

/**
 * Crossref 数据源（api.crossref.org/works）
 *
 * 复用原检索源逻辑，仅把 Retrofit/Moshi 解析改为 org.json，规避反射序列化依赖。
 */
class CrossrefSource(
    private val oaOnly: Boolean = false
) : SearchSource {

    override val source = PaperSource.CROSSREF

    override suspend fun search(
        query: String,
        page: Int,
        pageSize: Int
    ): NetworkResult<List<Paper>> = runCatching {
        val offset = ((page - 1).coerceAtLeast(0)) * pageSize
        val filter = buildString {
            append("type:journal-article")
            if (oaOnly) append(",has-full-text:true")
        }
        val url = Constants.CROSSREF_BASE_URL + "works" +
            "?query=" + URLEncoder.encode(query, "UTF-8") +
            "&rows=$pageSize&offset=$offset&filter=$filter"
        val body = Http.getText(url)
        val root = JSONObject(body)
        val items = root.objOrNull("message")?.arrayOrEmpty("items") ?: return@runCatching emptyList()
        buildList {
            for (i in 0 until items.length()) {
                val item = items.objAt(i) ?: continue
                add(item.toPaper())
            }
        }
    }.fold(
        onSuccess = { NetworkResult.Success(it) },
        onFailure = { NetworkResult.Error("Crossref: ${it.message ?: "请求失败"}") }
    )

    private fun JSONObject.toPaper(): Paper {
        val links = arrayOrEmpty("link")
        val licenses = arrayOrEmpty("license")
        var pdfUrl: String? = null
        var fullTextUrl: String? = null
        for (i in 0 until links.length()) {
            val link = links.objAt(i) ?: continue
            val url = link.str("URL").takeIf { it.isNotBlank() } ?: continue
            val type = link.str("content-type")
            when {
                type.contains("application/pdf", true) -> if (pdfUrl == null) pdfUrl = url
                type.contains("text/html", true) -> if (fullTextUrl == null) fullTextUrl = url
                else -> if (fullTextUrl == null) fullTextUrl = url
            }
        }
        var oa = false
        for (i in 0 until licenses.length()) {
            val licenseUrl = licenses.objAt(i)?.str("URL").orEmpty()
            if (licenseUrl.contains("creativecommons.org", true)) {
                oa = true
                break
            }
        }
        if (!oa) oa = links.length() > 0

        val authors = buildList {
            val authorArray = arrayOrEmpty("author")
            for (i in 0 until authorArray.length()) {
                val a = authorArray.objAt(i) ?: continue
                val family = a.str("family")
                val given = a.str("given")
                val name = if (family.isBlank()) given else "$given $family".trim()
                if (name.isNotBlank()) add(name)
            }
        }

        val date = objOrNull("published-print")
            ?: objOrNull("published-online")
            ?: objOrNull("issued")
        val year = date?.arrayOrEmpty("date-parts")
            ?.optJSONArray(0)
            ?.optInt(0, 0)
            ?.takeIf { it > 0 }
            ?.toString() ?: ""

        return Paper(
            doi = str("DOI"),
            title = arrayOrEmpty("title").firstNonBlank() ?: "无标题",
            authors = authors,
            journal = arrayOrEmpty("container-title").firstNonBlank() ?: "未知期刊",
            year = year,
            abstract = str("abstract").cleanAbstract(),
            citationCount = optInt("is-referenced-by-count", 0),
            referenceCount = optInt("reference-count", 0),
            source = PaperSource.CROSSREF,
            fullTextUrl = fullTextUrl ?: pdfUrl,
            pdfUrl = pdfUrl,
            isOa = oa
        )
    }
}
