package com.notebook.dlam.literature.data.source

import com.notebook.dlam.literature.data.model.Paper
import com.notebook.dlam.literature.data.model.PaperSource
import com.notebook.dlam.literature.util.NetworkResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.w3c.dom.Element
import org.w3c.dom.NodeList
import java.io.ByteArrayInputStream
import javax.xml.parsers.DocumentBuilderFactory

/**
 * arXiv 数据源（Atom XML，无需额外解析库）
 */
class ArxivSource : SearchSource {

    override val source = PaperSource.ARXIV

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, java.util.concurrent.TimeUnit.SECONDS)
        .readTimeout(30, java.util.concurrent.TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    override suspend fun search(
        query: String,
        page: Int,
        pageSize: Int
    ): NetworkResult<List<Paper>> = withContext(Dispatchers.IO) {
        try {
            val start = (page - 1) * pageSize
            val url = "https://export.arxiv.org/api/query?search_query=all:" +
                "\"${query.replace(" ", "+")}\"&start=$start&max_results=$pageSize"
            val req = Request.Builder().url(url).build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext NetworkResult.Error("arXiv: HTTP ${resp.code}")
                val body = resp.body?.bytes() ?: return@withContext NetworkResult.Error("arXiv: 空响应")
                val papers = parseAtom(body)
                NetworkResult.Success(papers)
            }
        } catch (e: Exception) {
            NetworkResult.Error("arXiv: ${e.message ?: "请求失败"}")
        }
    }

    /** 解析 Atom feed */
    private fun parseAtom(xml: ByteArray): List<Paper> {
        val factory = DocumentBuilderFactory.newInstance()
        factory.isNamespaceAware = true
        val builder = factory.newDocumentBuilder()
        val doc = builder.parse(ByteArrayInputStream(xml))
        val entries = doc.getElementsByTagName("entry")
        val papers = mutableListOf<Paper>()
        for (i in 0 until entries.length) {
            val entry = entries.item(i) as? Element ?: continue
            val id = entry.childText("id")?.trim() ?: ""
            val title = entry.childText("title")?.trim()?.replace(Regex("\\s+"), " ") ?: "无标题"
            val summary = entry.childText("summary")?.trim() ?: ""
            val published = entry.childText("published") ?: ""
            val year = if (published.length >= 4) published.substring(0, 4) else ""

            // 作者
            val authors = mutableListOf<String>()
            val authorNodes = entry.getElementsByTagName("name")
            for (j in 0 until authorNodes.length) {
                authorNodes.item(j).textContent?.trim()?.takeIf { it.isNotBlank() }?.let {
                    authors.add(it)
                }
            }

            // 链接：HTML 和 PDF
            var htmlUrl: String? = null
            var pdfUrl: String? = null
            val links = entry.getElementsByTagName("link")
            for (j in 0 until links.length) {
                val link = links.item(j) as? Element ?: continue
                val rel = link.getAttribute("rel") ?: ""
                val type = link.getAttribute("type") ?: ""
                val href = link.getAttribute("href") ?: ""
                when {
                    rel == "alternate" -> htmlUrl = href
                    type.contains("pdf", true) -> pdfUrl = href
                }
            }

            // 提取 arXiv ID 作为 DOI 占位
            val arxivId = id.substringAfterLast("/abs/").substringBefore("v")

            papers.add(
                Paper(
                    doi = "", // arXiv 通常无 Crossref DOI
                    title = title,
                    authors = authors,
                    journal = "arXiv preprint",
                    year = year,
                    abstract = summary,
                    citationCount = 0,
                    referenceCount = 0,
                    source = PaperSource.ARXIV,
                    fullTextUrl = htmlUrl,
                    pdfUrl = pdfUrl,
                    isOa = true,
                    category = arxivId
                )
            )
        }
        return papers
    }

    /** 辅助：获取子元素文本 */
    private fun Element.childText(tag: String): String? {
        val nodes = getElementsByTagName(tag)
        return if (nodes.length > 0) nodes.item(0).textContent else null
    }
}
