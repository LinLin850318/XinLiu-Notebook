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
 * HAL 数据源（法国开放学术档案馆，REST，免费、免 Key）
 *
 * 文档：https://api.archives-ouvertes.fr/docs
 * 实测：`/search/?q=...&fl=...&rows=n&wt=json` 返回 200，含开放获取 PDF 直链。
 */
class HalSource : SearchSource {

    override val source = PaperSource.HAL

    override suspend fun search(
        query: String,
        page: Int,
        pageSize: Int
    ): NetworkResult<List<Paper>> = runCatching {
        val keyword = query.trim()
        val start = ((page - 1).coerceAtLeast(0)) * pageSize
        val fields = "title_s,doiId_s,authFullName_s,journalTitle_s,producedDateY_i," +
            "abstract_s,uri_s,fileMain_s,openAccess_bool,citationRef_s"
        val url = Constants.HAL_BASE_URL +
            "?q=" + URLEncoder.encode(keyword, "UTF-8") +
            "&fl=$fields&rows=$pageSize&start=$start&wt=json"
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
        onFailure = { NetworkResult.Error("HAL: ${it.message ?: "请求失败"}") }
    )

    private fun JSONObject.toPaper(): Paper {
        fun first(key: String): String =
            arrayOrEmpty(key).optString(0, "").trim()

        val authors = buildList {
            val list = arrayOrEmpty("authFullName_s")
            for (i in 0 until list.length()) {
                val name = list.optString(i, "").trim()
                if (name.isNotBlank()) add(name)
            }
        }

        val doi = str("doiId_s")
        val uri = str("uri_s")
        val file = str("fileMain_s")
        return Paper(
            doi = doi,
            title = first("title_s").ifBlank { "无标题" },
            authors = authors,
            journal = str("journalTitle_s").ifBlank { "HAL" },
            year = optInt("producedDateY_i", 0).takeIf { it > 0 }?.toString() ?: "",
            abstract = str("abstract_s").ifBlank { first("abstract_s") }.cleanAbstract(),
            citationCount = 0,
            referenceCount = 0,
            source = PaperSource.HAL,
            fullTextUrl = uri.takeIf { it.isNotBlank() }
                ?: doi.takeIf { it.isNotBlank() }?.let { Constants.DOI_BASE_URL + it },
            pdfUrl = file.takeIf { it.isNotBlank() },
            isOa = optBoolean("openAccess_bool", false) || file.isNotBlank()
        )
    }
}
