package com.notebook.dlam.literature.data.source

import com.notebook.dlam.literature.data.model.Paper
import com.notebook.dlam.literature.data.model.PaperSource
import com.notebook.dlam.literature.data.remote.Http
import com.notebook.dlam.literature.util.Constants
import com.notebook.dlam.literature.util.NetworkResult
import com.notebook.dlam.literature.util.arrayOrEmpty
import com.notebook.dlam.literature.util.objOrNull
import com.notebook.dlam.literature.util.str
import org.json.JSONObject
import org.w3c.dom.Element
import java.io.ByteArrayInputStream
import java.net.URLEncoder
import javax.xml.parsers.DocumentBuilderFactory

/**
 * PubMed 数据源（两步：esearch 拿 ID，efetch 拿详情 XML）
 */
class PubMedSource : SearchSource {

    override val source = PaperSource.PUBMED

    override suspend fun search(
        query: String,
        page: Int,
        pageSize: Int
    ): NetworkResult<List<Paper>> = runCatching {
        val base = Constants.PUBMED_BASE_URL
        val searchUrl = "$base/esearch.fcgi?db=pubmed&term=" +
            URLEncoder.encode(query, "UTF-8") + "&retmax=$pageSize&retmode=json"
        val body = Http.getText(searchUrl)
        val idList = JSONObject(body)
            .objOrNull("esearchresult")
            ?.arrayOrEmpty("idlist")
            ?.let { array -> (0 until array.length()).map { array.optString(it, "") } }
            ?.filter { it.isNotBlank() }
            ?: emptyList()

        if (idList.isEmpty()) {
            emptyList()
        } else {
            val fetchUrl = "$base/efetch.fcgi?db=pubmed&id=${idList.joinToString(",")}&retmode=xml"
            parsePubmedXml(Http.getBytes(fetchUrl))
        }
    }.fold(
        onSuccess = { NetworkResult.Success(it) },
        onFailure = { NetworkResult.Error("PubMed: ${it.message ?: "请求失败"}") }
    )

    /** 解析 PubMed efetch XML */
    private fun parsePubmedXml(xml: ByteArray): List<Paper> {
        val factory = DocumentBuilderFactory.newInstance()
        // 关闭外部实体，避免 XXE
        runCatching {
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false)
        }
        val builder = factory.newDocumentBuilder()
        val doc = builder.parse(ByteArrayInputStream(xml))
        val articles = doc.getElementsByTagName("PubmedArticle")
        val result = mutableListOf<Paper>()
        for (i in 0 until articles.length) {
            val article = articles.item(i) as? Element ?: continue
            val medline = article.getElementsByTagName("MedlineCitation").item(0) as? Element ?: continue
            val art = medline.getElementsByTagName("Article").item(0) as? Element ?: continue

            val title = art.childText("ArticleTitle") ?: "无标题"
            val journal = art.childText("Title") ?: "PubMed"
            val year = art.childText("Year") ?: ""

            val authors = mutableListOf<String>()
            val authorList = art.getElementsByTagName("Author")
            for (j in 0 until authorList.length) {
                val a = authorList.item(j) as? Element ?: continue
                val lastName = a.childText("LastName") ?: ""
                val foreName = a.childText("ForeName") ?: ""
                val name = if (foreName.isNotBlank()) "$foreName $lastName" else lastName
                if (name.isNotBlank()) authors.add(name)
            }

            val abstract = art.childText("AbstractText") ?: ""

            var doi = ""
            val idNodes = article.getElementsByTagName("ArticleId")
            for (j in 0 until idNodes.length) {
                val idNode = idNodes.item(j) as? Element ?: continue
                if (idNode.getAttribute("IdType") == "doi") {
                    doi = idNode.textContent?.trim() ?: ""
                }
            }

            result.add(
                Paper(
                    doi = doi,
                    title = title,
                    authors = authors,
                    journal = journal,
                    year = year,
                    abstract = abstract,
                    citationCount = 0,
                    referenceCount = 0,
                    source = PaperSource.PUBMED,
                    fullTextUrl = if (doi.isNotBlank()) "https://doi.org/$doi" else null,
                    pdfUrl = null,
                    isOa = false
                )
            )
        }
        return result
    }

    private fun Element.childText(tag: String): String? {
        val nodes = getElementsByTagName(tag)
        return if (nodes.length > 0) nodes.item(0).textContent?.trim() else null
    }
}
