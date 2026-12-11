package com.notebook.dlam.share

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.content.res.AssetFileDescriptor
import com.notebook.dlam.BuildConfig
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * AppShare / 外部应用读取入口。
 *
 * 已安装 APK 的 assets 不能被别的应用直接打开，因此把 app_info.json、
 * changelog.json 与描述/更新日志通过只读 ContentProvider 暴露出去。
 *
 * 读取方式：
 *   content://com.notebook.dlam.appshare/app_info.json
 *   content://com.notebook.dlam.appshare/changelog.json
 *   content://com.notebook.dlam.appshare/changelog.txt
 *   contentResolver.call(uri, "info", null, null)
 * 或直接 query 任一 URI，返回 package/name/description/summary/changelog 等列。
 */
class AppShareProvider : ContentProvider() {

    override fun onCreate(): Boolean = true

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?
    ): Cursor {
        val info = readInfo()
        val changelog = info.optJSONArray("changelog")?.joinStrings() ?: ""
        val columns = projection?.toList() ?: listOf(
            "_id", "package", "name", "shortDescription", "description",
            "summary", "changelog", "changelog_json", "versionName",
            "versionCode", "updated", "json"
        )
        val cursor = MatrixCursor(columns.toTypedArray())
        cursor.addRow(columns.map { col ->
            when (col) {
                "_id" -> 1
                "package" -> info.optString("package", context?.packageName.orEmpty())
                "name" -> info.optString("name_zh", info.optString("name"))
                "versionName" -> BuildConfig.VERSION_NAME
                "versionCode" -> BuildConfig.VERSION_CODE
                "shortDescription" -> info.optString("shortDescription", info.optString("summary", ""))
                "description" -> info.optString("fullDescription", info.optString("description", ""))
                "summary" -> info.optString("summary", info.optString("shortDescription", ""))
                "changelog" -> changelog
                "changelog_json" -> readAsset("changelog.json")
                "updated" -> info.optString("updated", "")
                "json" -> readAsset("app_info.json")
                else -> ""
            }
        })
        return cursor
    }

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle {
        val info = readInfo()
        return Bundle().apply {
            putString("package", info.optString("package", context?.packageName.orEmpty()))
            putString("name", info.optString("name_zh", info.optString("name")))
            putString("versionName", BuildConfig.VERSION_NAME)
            putInt("versionCode", BuildConfig.VERSION_CODE)
            putString("shortDescription", info.optString("shortDescription", info.optString("summary", "")))
            putString("description", info.optString("fullDescription", info.optString("description", "")))
            putString("summary", info.optString("summary", info.optString("shortDescription", "")))
            putString("changelog", info.optJSONArray("changelog")?.joinStrings() ?: "")
            putString("json", readAsset("app_info.json"))
        }
    }

    override fun getType(uri: Uri): String =
        when (uri.lastPathSegment?.substringAfterLast('.')) {
            "txt" -> "text/plain"
            else -> "application/json"
        }

    override fun openAssetFile(uri: Uri, mode: String): AssetFileDescriptor? {
        val name = safeAssetName(uri.lastPathSegment ?: "app_info.json")
        val context = context ?: return null
        val cache = File(context.cacheDir, "appshare").apply { mkdirs() }
        val target = File(cache, name)
        context.assets.open(name).use { input ->
            target.outputStream().use { output -> input.copyTo(output) }
        }
        val pfd = ParcelFileDescriptor.open(target, ParcelFileDescriptor.MODE_READ_ONLY)
        return AssetFileDescriptor(pfd, 0, target.length())
    }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor? =
        openAssetFile(uri, mode)?.parcelFileDescriptor

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0

    private fun readInfo(): JSONObject = runCatching {
        JSONObject(readAsset("app_info.json"))
    }.getOrElse { JSONObject() }

    private fun readAsset(name: String): String = runCatching {
        context?.assets?.open(name)?.bufferedReader()?.use { it.readText() }.orEmpty()
    }.getOrDefault("")

    private fun safeAssetName(name: String): String {
        val allowed = setOf(
            "app_info.json", "AppShareInfo.json", "appshare.json", "moyun_app.json",
            "app_info.properties", "app_info.txt", "description.txt",
            "changelog.json", "changelog.txt", "store_metadata.json"
        )
        return name.takeIf { it in allowed } ?: "app_info.json"
    }

    private fun JSONArray.joinStrings(): String = (0 until length())
        .map { optString(it) }
        .filter { it.isNotBlank() }
        .joinToString("\n")
}
