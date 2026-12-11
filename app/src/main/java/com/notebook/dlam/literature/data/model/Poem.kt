package com.notebook.dlam.literature.data.model

/**
 * 古典语料的内容域。
 *
 * 与学术侧的 [PaperSource] 完全独立：古典语料没有 DOI、没有被引数、也不走检索源
 * 健康度那一套；它是「静态分片文件 + 按需下载 + 本地缓存」的模型，
 * 混进 Paper 会让两边的字段都退化成一堆空串。
 */
enum class PoetryDomain(val label: String) {
    POETRY("诗词"),
    PROSE("散文"),
    DRAMA("剧本"),
}

/**
 * 一首诗词 / 一篇古文 / 一出杂剧。
 *
 * @param lines 正文行。chinese-poetry 各语料的字段名不统一（`paragraphs` / `content` / `para`），
 *   且 `content` 在幽梦影里是**字符串**而非数组 —— 由 [com.notebook.dlam.literature.data.poetry.PoetryParser] 统一吸收
 * @param extra 语料特有字段（词牌 rhythmic、诗经 chapter/section、元曲 dynasty、
 *   古文觀止的 volume/origin、幽梦影的 comment 批注等），不硬塞进主字段
 * @param shardId 所属分片，便于「同一首在多分片重复」时按 (shardId,id) 去重
 */
data class Poem(
    val id: String,
    val title: String,
    val author: String,
    val lines: List<String>,
    val domain: PoetryDomain,
    val collection: String,
    val excerpt: String,
    val extra: Map<String, String> = emptyMap(),
    val shardId: String = "",
) {
    /** 列表与阅读页共用；同一分片内唯一。 */
    fun key(): String = "$shardId|$id"

    fun byline(): String = listOfNotNull(author, extra["dynasty"]).filter { it.isNotBlank() }.joinToString(" · ")

    /** 词牌 / 出处 / 卷次，用于卡片副标题。 */
    fun contextLabel(): String =
        listOfNotNull(
            extra["rhythmic"]?.let { "词牌 $it" },
            extra["origin"],
            extra["volume"],
            extra["chapter"],
        ).firstOrNull().orEmpty()
}

/**
 * 语料分片的加载结果。
 *
 * 必须把失败原因带回来：整库 143MB 分片里必然有拉取失败或结构未验证的片，
 * 静默返回空列表会被用户理解成「这个集子没内容」。
 */
data class ShardOutcome(
    val shardId: String,
    val displayName: String,
    val poems: List<Poem>,
    val error: String? = null,
) {
    val failed: Boolean get() = error != null
}
