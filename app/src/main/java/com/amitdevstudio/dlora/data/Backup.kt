package com.amitdevstudio.dlora.data

import android.content.Context
import android.net.Uri
import com.amitdevstudio.dlora.app
import com.amitdevstudio.dlora.data.db.Bookmark
import com.amitdevstudio.dlora.data.db.Download
import com.amitdevstudio.dlora.data.db.Status
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONObject

/**
 * Saves settings, the download list and bookmarks to one JSON file the user picks, and reads it back.
 * Unfinished downloads come back paused, so nothing starts by surprise on a new phone.
 */
object Backup {
    private const val VERSION = 1

    suspend fun export(context: Context, uri: Uri) {
        val app = context.app
        val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE).all
        val json = JSONObject()
            .put("app", "Dlora").put("version", VERSION).put("createdAt", System.currentTimeMillis())
            .put("settings", JSONObject().apply {
                prefs.forEach { (k, v) ->
                    when (v) {
                        is Set<*> -> put(k, JSONArray(v.toList()))
                        else -> put(k, v)
                    }
                }
            })
            .put("downloads", JSONArray().apply {
                app.db.downloads().all().forEach { d ->
                    put(JSONObject().put("url", d.url).put("fileName", d.fileName).put("dir", d.dir).put("kind", d.kind)
                        .put("status", d.status).put("total", d.total ?: -1).put("headers", d.headers).put("referer", d.referer ?: "")
                        .put("extra", d.extra ?: "").put("checksum", d.checksum ?: "").put("createdAt", d.createdAt).put("finishedAt", d.finishedAt ?: 0))
                }
            })
            .put("bookmarks", JSONArray().apply {
                app.db.browser().bookmarks().first().forEach { put(JSONObject().put("url", it.url).put("title", it.title)) }
            })
        context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(json.toString(2).toByteArray()) }
    }

    /** Returns how many downloads were added. */
    suspend fun import(context: Context, uri: Uri): Int {
        val app = context.app
        val text = context.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() } ?: return 0
        val json = JSONObject(text)
        require(json.optString("app") == "Dlora") { "Not a Dlora backup" }
        json.optJSONObject("settings")?.let { s ->
            val edit = context.getSharedPreferences("settings", Context.MODE_PRIVATE).edit()
            s.keys().forEach { k ->
                when (val v = s.get(k)) {
                    is Boolean -> edit.putBoolean(k, v)
                    is Int -> edit.putInt(k, v)
                    is Long -> edit.putLong(k, v)
                    is String -> edit.putString(k, v)
                    is JSONArray -> edit.putStringSet(k, (0 until v.length()).map { v.getString(it) }.toSet())
                    is Double -> edit.putLong(k, v.toLong())
                }
            }
            edit.apply()
            app.settings.set("_restored", System.currentTimeMillis())
        }
        val existing = app.db.downloads().all().map { it.url }.toSet()
        val list = json.optJSONArray("downloads") ?: JSONArray()
        val rows = (0 until list.length()).map { list.getJSONObject(it) }.filter { it.getString("url") !in existing }.map { o ->
            val status = o.optInt("status")
            Download(
                url = o.getString("url"), fileName = o.optString("fileName"), dir = o.optString("dir", app.settings.folder),
                kind = o.optString("kind", "http"), status = if (status == Status.DONE) Status.DONE else Status.PAUSED,
                total = o.optLong("total", -1).takeIf { it >= 0 }, received = if (status == Status.DONE) o.optLong("total", 0) else 0,
                headers = o.optString("headers"), referer = o.optString("referer").ifBlank { null }, extra = o.optString("extra").ifBlank { null },
                checksum = o.optString("checksum").ifBlank { null }, createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                finishedAt = o.optLong("finishedAt").takeIf { it > 0 },
            )
        }
        app.db.downloads().insertAll(rows)
        json.optJSONArray("bookmarks")?.let { b ->
            (0 until b.length()).forEach { i -> b.getJSONObject(i).let { app.db.browser().addBookmark(Bookmark(url = it.getString("url"), title = it.optString("title"))) } }
        }
        return rows.size
    }
}
