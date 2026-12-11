package com.notebook.dlam.literature.data.db

/** 搜索历史实体，以关键词为主键（与历史 Room 表结构一致） */
data class SearchHistoryEntity(
    val keyword: String,
    val searchedAt: Long
)

/** 阅读历史：记录打开过详情 / 阅读器的文献 */
data class ReadHistoryEntity(
    val doi: String,
    val title: String,
    val authors: String,
    val journal: String,
    val year: String,
    val readAt: Long
)
