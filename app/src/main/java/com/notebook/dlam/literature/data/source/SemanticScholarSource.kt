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
 * Semantic Scholar 数据源：匿名访问易 429，这里做指数退避重试（1s / 2s / 4s）。
 */
class SemanticScholarSource : SearchSource {

    override val source = PaperSource.SEMANTIC_SCHOLAR

    override suspend fun search(
        query: String,
        page: Int,
        pageSize: Int
    ): NetworkResult<List<Paper>> {
        val fields = "title,year,abstract,externalIds,citationCount,authors.name"
        val url = Constants.SEMANTIC_SCHOLAR_BASE_URL +
            "?query=" + URLEncoder.encode(query, "UTF-8") +
            "&limit=$pageSize&fields=$fields"
        var delayMs = 1000L
        repeat(3) {
            val result = runCatching {
                val body = Http.getText(url)
                val data = JSONObject(body).arrayOrEmpty("data")
                buildList {
                    for (i in 0 until data.length()) {
                        val p = data.objAt(i) ?: continue
                        add(
                            Paper(
                                doi = p.objOrNull("externalIds")?.str("DOI").orEmpty(),
                                title = p.strOrNull("title") ?: "无标题",
                                authors = buildList {
                                    val authors = p.arrayOrEmpty("authors")
                                    for (j in 0 until authors.length()) {
                                        val name = authors.objAt(j)?.str("name").orEmpty()
                                        if (name.isNotBlank()) add(name)
                                    }
                                },
                                journal = "Semantic Scholar",
                                year = p.optInt("year", 0).takeIf { it > 0 }?.toString() ?: "",
                                abstract = p.strOrNull("abstract") ?: "",
                                citationCount = p.optInt("citationCount", 0),
                                referenceCount = 0,
                                source = PaperSource.SEMANTIC_SCHOLAR,
                                fullTextUrl = null,
                                pdfUrl = null,
                                isOa = false
                            )
                        )
                    }
                }
            }
            result.getOrNull()?.let { return NetworkResult.Success(it) }
            val message = result.exceptionOrNull()?.message ?: ""
            if (message.contains("429")) {
                kotlinx.coroutines.delay(delayMs)
                delayMs *= 2
            } else {
                return NetworkResult.Error("Semantic Scholar: ${message.ifBlank { "请求失败" }}")
            }
        }
        return NetworkResult.Error("Semantic Scholar 暂时不可用（429 限流）")
    }
}
