package com.amitdevstudio.dlora.util

import android.content.Context
import android.os.Build
import com.amitdevstudio.dlora.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

/** Looks for a newer release on GitHub (direct-download builds only; Play and F-Droid update themselves). */
object Updates {
    private const val LATEST = "https://api.github.com/repos/Amitk2108/dlora/releases/latest"
    private const val DAY = 24 * 3600 * 1000L

    data class Update(val version: String, val apkUrl: String, val fileName: String)

    suspend fun check(context: Context, client: OkHttpClient, force: Boolean = false): Update? = withContext(Dispatchers.IO) {
        if (!BuildConfig.SELF_UPDATE) return@withContext null
        val prefs = context.getSharedPreferences("state", Context.MODE_PRIVATE)
        if (!force && System.currentTimeMillis() - prefs.getLong("update_checked", 0) < DAY) return@withContext null
        prefs.edit().putLong("update_checked", System.currentTimeMillis()).apply()
        runCatching {
            client.newCall(Request.Builder().url(LATEST).header("Accept", "application/vnd.github+json").build()).execute().use { r ->
                if (!r.isSuccessful) return@use null
                val json = JSONObject(r.body.string())
                val version = json.getString("tag_name").removePrefix("v")
                if (!newer(version, BuildConfig.VERSION_NAME)) return@use null
                val assets = json.getJSONArray("assets")
                val names = (0 until assets.length()).map { assets.getJSONObject(it) }.filter { it.getString("name").endsWith(".apk") }
                val abi = Build.SUPPORTED_ABIS.firstOrNull().orEmpty()
                val pick = names.firstOrNull { it.getString("name").contains(abi) } ?: names.firstOrNull { it.getString("name").contains("universal") }
                    ?: return@use null
                Update(version, pick.getString("browser_download_url"), pick.getString("name"))
            }
        }.getOrNull()
    }

    /** "0.10.1" > "0.9.3": compares number by number. */
    fun newer(candidate: String, current: String): Boolean {
        val a = candidate.split('.', '-').map { it.toIntOrNull() ?: 0 }
        val b = current.split('.', '-').map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }
}
