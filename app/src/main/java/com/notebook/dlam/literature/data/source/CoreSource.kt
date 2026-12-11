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
 * CORE 数据源（开放获取聚合，REST；官方要求免费 API Key）
 *
 * 文档：https://core.ac.uk/services/api
 * 说明：本项目不内置 Key。未配置 [Constants.CORE_API_KEY] 时该源**保留接口但返回空**，
 * 不发起请求、不占用超时预算，也不会影响其它源；配置 Key 后自动启用。
 */
class CoreSource : SearchSource {

    override val source = PaperSource.CORE

    /** 无 Key 时禁用（UI 上标注「需 API Key」） */
    override val available: Boolean get() = Constants.CORE_API_KEY.isNotBlank()

    override val unavailableReason: String?
        get() = if (available) null else "需 API Key（接口已保留）"

    override suspend fun search(
        query: String,
        page: Int,
        pageSize: Int
    ): NetworkResult<List<Paper>> {
        if (!available) return NetworkResult.Success(emptyList())
        return runCatching {
            val keyword = query.trim()
            val offset = ((page - 1).coerceAtLeast(0)) * pageSize
            val url = Constants.CORE_BASE_URL +
                "?q=" + URLEncoder.encode(keyword, "UTF-8") +
                "&limit=$pageSize&offset=$offset"
            val body = Http.getText(
                url,
                mapOf("Authorization" to "Bearer ${Constants.CORE_API_KEY}")
            )
            val root = JSONObject(body)
            val items = root.arrayOrEmpty("results")
            buildList {
                for (i in 0 until items.length()) {
                    val item = items.objAt(i) ?: continue
                    add(item.toPaper())
                }
            }
        }.fold(
            onSuccess = { NetworkResult.Success(it) },
            onFailure = { NetworkResult.Error("CORE: ${it.message ?: "请求失败"}") }
        )
    }

    private fun JSONObject.toPaper(): Paper {
        val doi = str("doi")
        val authors = buildList {
            val list = arrayOrEmpty("authors")
            for (i in 0 until list.length()) {
                val name = list.objAt(i)?.str("name").orEmpty().trim()
                if (name.isNotBlank()) add(name)
            }
        }
        val downloadUrl = str("downloadUrl")
        val fullText = str("fullTextIdentifier")
        return Paper(
            doi = doi,
            title = str("title").cleanAbstract().ifBlank { "无标题" },
            authors = authors,
            journal = "CORE",
            year = str("year published").ifBlank { str("yearPublished") },
            abstract = str("abstract").cleanAbstract(),
            citationCount = 0,
            referenceCount = 0,
            source = PaperSource.CORE,
            fullTextUrl = fullText.takeIf { it.isNotBlank() }
                ?: downloadUrl.takeIf { it.isNotBlank() }
                ?: doi.takeIf { it.isNotBlank() }?.let { Constants.DOI_BASE_URL + it },
            pdfUrl = downloadUrl.takeIf { it.isNotBlank() },
            isOa = true
        )
    }
}
