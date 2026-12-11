package com.notebook.dlam.literature.util

import org.json.JSONArray
import org.json.JSONObject

/**
 * JSON 解析小工具：只做空值兜底，避免各数据源重复写 try/catch。
 */

fun JSONObject.str(key: String): String = optString(key, "")

fun JSONObject.strOrNull(key: String): String? =
    optString(key, "").takeIf { it.isNotBlank() }

fun JSONObject.intOrZero(key: String): Int = optInt(key, 0)

fun JSONObject.objOrNull(key: String): JSONObject? = optJSONObject(key)

fun JSONObject.arrayOrEmpty(key: String): JSONArray = optJSONArray(key) ?: JSONArray()

fun JSONArray.objAt(index: Int): JSONObject? =
    if (index < 0 || index >= length()) null else optJSONObject(index)

fun JSONArray.strAt(index: Int): String? =
    if (index < 0 || index >= length()) null else optString(index, "").takeIf { it.isNotBlank() }

/** 取数组里第一个非空字符串（Crossref 的 title / container-title 都是数组） */
fun JSONArray.firstNonBlank(): String? {
    for (i in 0 until length()) {
        val value = optString(i, "").trim()
        if (value.isNotEmpty()) return value
    }
    return null
}
