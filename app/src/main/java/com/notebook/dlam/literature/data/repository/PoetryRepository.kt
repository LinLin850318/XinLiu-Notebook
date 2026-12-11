package com.notebook.dlam.literature.data.repository

import android.content.Context
import com.notebook.dlam.literature.data.model.Poem
import com.notebook.dlam.literature.data.model.ShardOutcome
import com.notebook.dlam.literature.data.poetry.PoetryManifest
import com.notebook.dlam.literature.data.poetry.PoetryShard
import com.notebook.dlam.literature.data.poetry.PoetryParser
import com.notebook.dlam.literature.data.remote.Http
import com.notebook.dlam.literature.util.NetworkResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File

/**
 * 古典语料仓库：按分片拉取 + 磁盘缓存 + 解析。
 *
 * ## 架构取舍
 *
 * 整库 143.2MB / 364 分片，既不能打进 APK，也不能全量下载。所以：
 * 1. 清单（元数据）入库，随 APK 发布；
 * 2. 分片**按需下载**，落到应用私有目录 `filesDir/poetry`；
 * 3. 解析结果放进程内 LRU，来回翻集子不重复解析（元曲 4.19MB 解析一次要几百毫秒）；
 * 4. 多分片并行拉取，单片超时/失败只影响它自己，并把原因回报给 UI ——
 *    静默返回空列表会被读成「这个集子没有内容」。
 *
 * 分发一律走 jsDelivr CDN，不用 raw.githubusercontent.com：
 * 实测后者从境内访问会**截断大文件**（4.19MB 的元曲只收到 1.1MB 残片，JSON 直接解析失败）。
 *
 * ## 关于全量性
 *
 * `unverified` 分片（清单里 verified=false）结构未抽样验证，默认**不批量加载**，
 * 只在用户主动展开该集子时按需拉取；解析出 0 条时 UI 提示「未验证语料」而不是「无内容」。
 */
class PoetryRepository(context: Context) {

    private val appContext = context.applicationContext
    private val cacheRoot = PoetryManifest.cacheDir(appContext)
    private val memory = object : LinkedHashMap<String, List<Poem>>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<Poem>>?): Boolean = size > MEM_MAX
    }

    val manifest: PoetryManifest get() = PoetryManifest.load(appContext)

    /** 已缓存到磁盘的分片数与占用，供「我的」页展示。 */
    fun cacheStat(): Pair<Int, Long> {
        val files = runCatching { cacheRoot.listFiles()?.toList() }.getOrNull().orEmpty()
        return files.size to files.sumOf { it.length() }
    }

    fun clearCache(): Int {
        val files = cacheRoot.listFiles() ?: return 0
        var n = 0
        files.forEach { if (it.delete()) n++ }
        synchronized(memory) { memory.clear() }
        return n
    }

    /** 加载集子默认可用的（已验证结构）分片。 */
    suspend fun loadCollection(collectionKey: String, limit: Int = DEFAULT_SHARDS): NetworkResult<List<Poem>> {
        val col = manifest.collections.firstOrNull { it.key == collectionKey }
            ?: return NetworkResult.Error("未知语料集：$collectionKey")
        val outcomes = loadShards(col.verifiedShards.take(limit))
        val poems = outcomes.filter { !it.failed }.flatMap { it.poems }
        val failed = outcomes.filter { it.failed }
        return when {
            poems.isNotEmpty() -> NetworkResult.Success(poems.shardDeduped())
            failed.isNotEmpty() -> NetworkResult.Error(failed.first().error ?: "语料加载失败")
            else -> NetworkResult.Success(emptyList())
        }
    }

    /** 加载任意一组分片，并行 + 超时隔离。UI 也可直接调用它做「加载更多分片」。 */
    suspend fun loadShards(shards: List<PoetryShard>): List<ShardOutcome> = coroutineScope {
        shards.map { shard ->
            async {
                loadOne(
                    shardId = shard.id,
                    url = shard.url,
                    shardName = shard.name,
                    collection = shard.collectionName,
                    domain = shard.domain,
                )
            }
        }.map { it.await() }
    }

    private suspend fun loadOne(
        shardId: String,
        url: String,
        shardName: String,
        collection: String,
        domain: com.notebook.dlam.literature.data.model.PoetryDomain,
    ): ShardOutcome {
        val label = collection.ifBlank { shardName }
        if (url.isBlank()) return ShardOutcome(shardId, label, emptyList(), "清单缺少下载地址")
        synchronized(memory) { memory[shardId] }?.let {
            return ShardOutcome(shardId, label, it)
        }
        val outcome = withTimeoutOrNull(TIMEOUT_MS) {
            runCatching { fetchAndParse(shardId, url, label, domain) }
                .getOrElse { e -> ShardOutcome(shardId, label, emptyList(), shorten(e)) }
        } ?: ShardOutcome(shardId, label, emptyList(), "超时（>${TIMEOUT_MS / 1000}s）")
        if (!outcome.failed) synchronized(memory) { memory[shardId] = outcome.poems }
        return outcome
    }

    private suspend fun fetchAndParse(
        shardId: String,
        url: String,
        collection: String,
        domain: com.notebook.dlam.literature.data.model.PoetryDomain,
    ): ShardOutcome {
        val disk = fileFor(shardId)
        val raw = if (disk.isFile && disk.length() > MIN_VALID_BYTES) {
            withContext(Dispatchers.IO) { runCatching { disk.readText(Charsets.UTF_8) }.getOrNull() }
        } else null

        val text = raw ?: run {
            val downloaded = try {
                Http.getText(url)
            } catch (e: Exception) {
                return ShardOutcome(shardId, collection, emptyList(), shorten(e))
            }
            // 先落盘再解析：解析失败时不至于反复重下几 MB
            withContext(Dispatchers.IO) { runCatching { disk.parentFile?.mkdirs(); disk.writeText(downloaded) } }
            downloaded
        }

        val poems = try {
            PoetryParser.parse(text, collection, domain, shardId)
        } catch (e: Exception) {
            // 截断/非 JSON 必须报出来：吞掉它会被误判为「语料本身是空的」
            return ShardOutcome(shardId, collection, emptyList(), shorten(e))
        }
        return ShardOutcome(shardId, collection, poems)
    }

    private fun fileFor(shardId: String): File =
        File(cacheRoot, shardId.hashCode().toUInt().toString(16) + ".json")

    private fun shorten(e: Throwable): String =
        (e.message ?: e.javaClass.simpleName).take(90)

    private fun List<Poem>.shardDeduped(): List<Poem> {
        val seen = HashSet<String>(size)
        val out = ArrayList<Poem>(size)
        for (p in this) if (seen.add(p.key())) out += p
        return out
    }

    companion object {
        /** 语料分片可能达 4.19MB，超时给到 45 秒（与 Http 读超时一致量级）。 */
        const val TIMEOUT_MS = 45_000L

        /** 单集默认可加载分片数，避免一次并发拉几十片。 */
        const val DEFAULT_SHARDS = 4

        /** 小于此字节数的缓存文件视为截断，重新下载。 */
        const val MIN_VALID_BYTES = 32L

        private const val MEM_MAX = 12
    }
}
