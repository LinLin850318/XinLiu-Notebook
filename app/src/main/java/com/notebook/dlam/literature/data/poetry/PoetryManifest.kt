package com.notebook.dlam.literature.data.poetry

import android.content.Context
import com.notebook.dlam.literature.data.model.PoetryDomain
import org.json.JSONObject
import java.io.File

/**
 * 语料分片描述（来自 `assets/poetry-manifest.json`）。
 *
 * @param verified 该分片内部结构是否**经实测验证**过。
 *   false 表示体积与 URL 真实、但字段结构未抽样确认 ——
 *   UI 必须如实提示「未验证语料」，绝不能因为解析出 0 条就显示成「本集无内容」。
 */
data class PoetryShard(
    val id: String,
    val name: String,
    val url: String,
    val bytes: Long,
    val verified: Boolean,
    val collectionKey: String,
    val collectionName: String,
    val domain: PoetryDomain,
)

/** 一个集子（全唐诗 / 宋词 / 元曲 …）。 */
data class PoetryCollection(
    val key: String,
    val displayName: String,
    val domain: PoetryDomain,
    val fileCount: Int,
    val totalBytes: Long,
    val verifiedCount: Int,
    val shards: List<PoetryShard>,
) {
    /** 默认可加载分片：已验证结构的那些。未验证分片按需再拉，不默认并发下载几百个片。 */
    val verifiedShards: List<PoetryShard> get() = shards.filter { it.verified }
}

/**
 * 语料清单。
 *
 * 整库 **364 个分片 / 143.2 MB**（全唐诗一项就 316 片 128.81MB），
 * 因此不可能打包进 APK、也不可能全量下载。清单入库存的是**元数据**
 * （名字、真实体积、jsDelivr 地址、是否已验证结构），运行时按分片拉取 + 落盘缓存。
 *
 * 由 `tools/gen_poetry_manifest.py` 从 GitHub/Gitee 目录列表生成，
 * 体积数字来自 API 返回值而非估算。
 */
class PoetryManifest(val collections: List<PoetryCollection>) {

    val totalShards: Int get() = collections.sumOf { it.fileCount }
    val totalBytes: Long get() = collections.sumOf { it.totalBytes }

    fun byDomain(domain: PoetryDomain) = collections.filter { it.domain == domain }

    fun shard(id: String): PoetryShard? = collections.asSequence()
        .flatMap { it.shards.asSequence() }
        .firstOrNull { it.id == id }

    companion object {
        private const val ASSET = "poetry-manifest.json"

        @Volatile
        private var cached: PoetryManifest? = null

        fun load(context: Context): PoetryManifest {
            cached?.let { return it }
            val parsed = runCatching { parse(context.assets.open(ASSET).bufferedReader().use { it.readText() }) }
                .getOrDefault(PoetryManifest(emptyList()))
            cached = parsed
            return parsed
        }

        /** 清单里的缓存体积，供「我的」页展示与清理。 */
        fun cacheDir(context: Context): File =
            File(context.filesDir, "poetry").apply { if (!exists()) mkdirs() }

        internal fun parse(raw: String): PoetryManifest {
            val root = JSONObject(raw)
            val arr = root.optJSONArray("collections") ?: org.json.JSONArray()
            val cols = (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val domain = runCatching {
                    PoetryDomain.valueOf(o.optString("domain", "POETRY").uppercase())
                }.getOrDefault(PoetryDomain.POETRY)
                val key = o.optString("key")
                val display = o.optString("displayName").ifBlank { key }
                val shardsArr = o.optJSONArray("files") ?: org.json.JSONArray()
                val shards = (0 until shardsArr.length()).mapNotNull { j ->
                    val f = shardsArr.optJSONObject(j) ?: return@mapNotNull null
                    val name = f.optString("name")
                    if (name.isBlank()) return@mapNotNull null
                    PoetryShard(
                        id = "$key/$name",
                        name = name.removeSuffix(".json"),
                        url = f.optString("url"),
                        bytes = f.optLong("bytes"),
                        verified = f.optBoolean("verified"),
                        collectionKey = key,
                        collectionName = display,
                        domain = domain,
                    )
                }
                PoetryCollection(
                    key = key,
                    displayName = display,
                    domain = domain,
                    fileCount = shards.size,
                    totalBytes = shards.sumOf { it.bytes },
                    verifiedCount = shards.count { it.verified },
                    shards = shards,
                )
            }
            return PoetryManifest(cols.sortedBy { it.domain.name + it.key })
        }
    }
}
