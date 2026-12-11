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
 * DataCite 数据源（REST，免费、免 Key）
 *
 * 文档：https://support.datacite.org/docs/api
 * 覆盖数据集 / 软件 / 预印本等 DOI 元数据（Zenodo、Figshare 等注册在 DataCite）。
 * 实测：`/dois?query=...&page[size]=n` 返回 200。
 */
class DataCiteSource : SearchSource {

    override val source = PaperSource.DATACITE

    override suspend fun search(
        query: String,
        page: Int,
        pageSize: Int
    ): NetworkResult<List<Paper>> = runCatching {
        val keyword = query.trim()
        val url = Constants.DATACITE_BASE_URL +
            "?query=" + URLEncoder.encode(keyword, "UTF-8") +
            "&page%5Bsize%5D=$pageSize" +
            "&page%5Bnumber%5D=" + page.coerceAtLeast(1)
        val root = JSONObject(Http.getText(url))
        val items = root.arrayOrEmpty("data")
        buildList {
            for (i in 0 until items.length()) {
                val attr = items.objAt(i)?.objOrNull("attributes") ?: continue
                add(attr.toPaper())
            }
        }
    }.fold(
        onSuccess = { NetworkResult.Success(it) },
        onFailure = { NetworkResult.Error("DataCite: ${it.message ?: "请求失败"}") }
    )

    private fun JSONObject.toPaper(): Paper {
        val titles = arrayOrEmpty("titles")
        val title = if (titles.length() > 0) {
            titles.objAt(0)?.str("title").orEmpty()
        } else ""

        val authors = buildList {
            val creators = arrayOrEmpty("creators")
            for (i in 0 until creators.length()) {
                val name = creators.objAt(i)?.str("name").orEmpty().trim()
                if (name.isNotBlank()) add(name)
            }
        }

        val descriptions = arrayOrEmpty("descriptions")
        var abstract = ""
        var fallback = ""
        for (i in 0 until descriptions.length()) {
            val d = descriptions.objAt(i) ?: continue
            val text = d.str("description").cleanAbstract()
            if (text.isBlank()) continue
            if (d.str("descriptionType").equals("Abstract", ignoreCase = true)) {
                abstract = text
                break
            }
            if (fallback.isBlank()) fallback = text
        }
        if (abstract.isBlank()) abstract = fallback

        val isOa = arrayOrEmpty("rightsList").let { rights ->
            var oa = false
            for (i in 0 until rights.length()) {
                val uri = rights.objAt(i)?.str("rightsUri").orEmpty()
                if (uri.contains("creativecommons.org", true)) {
                    oa = true
                    break
                }
            }
            oa
        }

        val publisher = str("publisher").ifBlank { "DataCite" }
        val pageUrl = str("url").takeIf { it.isNotBlank() }
        val doi = str("doi")
        return Paper(
            doi = doi,
            title = title.cleanAbstract().ifBlank { "无标题" },
            authors = authors,
            journal = publisher,
            year = optInt("publicationYear", 0).takeIf { it > 0 }?.toString() ?: "",
            abstract = abstract,
            citationCount = optInt("citationCount", 0),
            referenceCount = optInt("referenceCount", 0),
            source = PaperSource.DATACITE,
            fullTextUrl = pageUrl ?: doi.takeIf { it.isNotBlank() }?.let { Constants.DOI_BASE_URL + it },
            pdfUrl = null,
            isOa = isOa,
            category = objOrNull("types")?.str("resourceTypeGeneral").orEmpty()
        )
    }
}
