package com.amitdevstudio.dlora.download

import android.content.Context

/** Counts bytes downloaded per calendar day (for the daily data cap; [name] "boost_usage" for Boost's mobile data). */
class Usage(context: Context, name: String = "usage") {
    private val prefs = context.getSharedPreferences(name, Context.MODE_PRIVATE)
    @Volatile private var day = prefs.getString("day", "") ?: ""
    @Volatile private var bytes = prefs.getLong("bytes", 0)
    private var unsaved = 0L

    @Synchronized
    fun add(n: Long) {
        rollOver()
        bytes += n
        unsaved += n
        if (unsaved > 4 * 1024 * 1024) save()
    }

    fun today(): Long {
        rollOver()
        return bytes
    }

    fun underCap(capMb: Int) = capMb <= 0 || today() < capMb * 1024L * 1024L

    @Synchronized
    private fun rollOver() {
        // java.time needs Android 8; Dlora runs on 7.
        val now = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        if (now != day) {
            day = now
            bytes = 0
            save()
        }
    }

    @Synchronized
    private fun save() {
        unsaved = 0
        prefs.edit().putString("day", day).putLong("bytes", bytes).apply()
    }
}
