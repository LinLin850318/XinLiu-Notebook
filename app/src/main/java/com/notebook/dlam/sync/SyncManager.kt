package com.notebook.dlam.sync

import android.content.Context
import com.notebook.dlam.data.JournalStore
import com.notebook.dlam.data.Store
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 手记云同步：把本机的手记 / 待办 / 专注记录导出为一份加密快照，
 * 上传到用户自己的蓝奏云 `MoYun-Apps` 目录；换设备时下载并合并。
 *
 * 设计取舍：
 *  - 只同步结构化记录，不同步文档二进制（体积大且蓝奏云单文件限制多）；
 *  - 合并以 id/时间去重，不覆盖本机较新的记录；
 *  - 口令只用于派生密钥，不上传、不落盘。
 */
object SyncManager {

    private const val FILE_PREFIX = "moyun_xinliu_"

    data class Result(val ok: Boolean, val message: String, val merged: Int = 0)

    fun exportSnapshot(context: Context): ByteArray {
        val journal = JSONArray()
        JournalStore.all(context).forEach { e ->
            journal.put(JSONObject().apply {
                put("id", e.id)
                put("ts", e.createdAt)
                put("kind", e.kind)
                put("title", e.title)
                put("content", e.content)
                put("minutes", e.minutes)
            })
        }
        val todos = JSONArray()
        Store.todos.value.forEach { t ->
            todos.put(JSONObject().apply {
                put("id", t.id)
                put("text", t.text)
                put("done", t.done)
                put("priority", t.priority)
                put("dueDay", t.dueDay)
            })
        }
        val focus = JSONArray()
        Store.focusSessions.value.forEach { s ->
            focus.put(JSONObject().apply {
                put("id", s.id)
                put("startedAt", s.startedAt)
                put("minutes", s.minutes)
            })
        }
        val root = JSONObject().apply {
            put("schema", 1)
            put("app", "xinliu")
            put("exportedAt", System.currentTimeMillis())
            put("journal", journal)
            put("todos", todos)
            put("focus", focus)
        }
        return root.toString().toByteArray(Charsets.UTF_8)
    }

    fun upload(context: Context, user: String, password: String, passphrase: String): Result {
        val client = LanzouClient(user, password)
        client.login().exceptionOrNull()?.let { return Result(false, "蓝奏云登录失败：${it.message}") }
        val plain = exportSnapshot(context)
        val encrypted = SyncCrypto.encrypt(plain, passphrase)
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val name = "$FILE_PREFIX$stamp.enc"
        val up = client.upload(name, encrypted)
        up.exceptionOrNull()?.let { return Result(false, "上传失败：${it.message}") }
        return Result(true, "已上传到蓝奏云 MoYun-Apps/$name（${encrypted.size / 1024} KB）")
    }

    fun downloadAndMerge(
        context: Context,
        user: String,
        password: String,
        passphrase: String
    ): Result {
        val client = LanzouClient(user, password)
        client.login().exceptionOrNull()?.let { return Result(false, "蓝奏云登录失败：${it.message}") }
        val files = client.list().getOrElse { return Result(false, "读取目录失败：${it.message}") }
        val target = files.filter { it.name.startsWith(FILE_PREFIX) }
            .maxByOrNull { it.name }
            ?: return Result(false, "云端没有可用的同步文件（MoYun-Apps 目录）")
        val payload = client.download(target.id).getOrElse {
            return Result(false, "下载失败：${it.message}")
        }
        val plain = SyncCrypto.decrypt(payload, passphrase)
            ?: return Result(false, "解密失败：口令不一致或文件损坏")
        val root = runCatching { JSONObject(String(plain, Charsets.UTF_8)) }.getOrNull()
            ?: return Result(false, "同步文件格式不正确")

        var merged = 0
        val existingJournal = JournalStore.all(context).map { it.id }.toSet()
        val journal = root.optJSONArray("journal") ?: JSONArray()
        for (i in 0 until journal.length()) {
            val o = journal.optJSONObject(i) ?: continue
            val id = o.optString("id")
            if (id in existingJournal) continue
            JournalStore.add(
                context,
                o.optString("kind", "工作"),
                o.optString("title"),
                o.optString("content"),
                o.optInt("minutes")
            )
            merged++
        }

        val existingTodo = Store.todos.value.map { it.text to it.dueDay }.toSet()
        val todos = root.optJSONArray("todos") ?: JSONArray()
        for (i in 0 until todos.length()) {
            val o = todos.optJSONObject(i) ?: continue
            val text = o.optString("text")
            val due = o.optLong("dueDay")
            if (text.isBlank() || (text to due) in existingTodo) continue
            Store.addTodo(text, o.optInt("priority"), due)
            merged++
        }

        val focusCount = Store.focusSessions.value.size
        val focus = root.optJSONArray("focus") ?: JSONArray()
        for (i in focusCount until focus.length()) {
            val o = focus.optJSONObject(i) ?: continue
            Store.addFocusSession(o.optInt("minutes"))
            merged++
        }

        return Result(true, "已合并 $merged 条记录（来源：${target.name}）", merged)
    }
}
