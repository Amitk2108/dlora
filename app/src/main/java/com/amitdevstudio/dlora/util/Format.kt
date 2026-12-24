package com.amitdevstudio.dlora.util

import android.text.TextUtils
import android.view.View
import java.text.DateFormat
import java.util.Date
import java.util.Locale

object Format {
    fun size(bytes: Long?): String = isolate(rawSize(bytes))

    private fun rawSize(bytes: Long?): String {
        if (bytes == null || bytes < 0) return "?"
        if (bytes < 1024) return "$bytes B"
        val units = arrayOf("KB", "MB", "GB", "TB")
        var v = bytes / 1024.0
        var i = 0
        while (v >= 1024 && i < units.lastIndex) {
            v /= 1024
            i++
        }
        return String.format(Locale.getDefault(), if (v >= 100) "%.0f %s" else "%.1f %s", v, units[i])
    }

    /** Set from Settings: show speeds in bits per second (Mbit/s), as internet plans are sold. */
    @Volatile var bits = false

    fun speed(bytesPerSecond: Long) = isolate(if (bits) rawBits(bytesPerSecond * 8) else rawSize(bytesPerSecond) + "/s")

    private fun rawBits(bitsPerSecond: Long): String {
        if (bitsPerSecond < 1000) return "$bitsPerSecond bit/s"
        val units = arrayOf("kbit/s", "Mbit/s", "Gbit/s")
        var v = bitsPerSecond / 1000.0
        var i = 0
        while (v >= 1000 && i < units.lastIndex) { v /= 1000; i++ }
        return String.format(Locale.getDefault(), if (v >= 100) "%.0f %s" else "%.1f %s", v, units[i])
    }

    fun duration(seconds: Long): String = isolate(rawDuration(seconds))

    private fun rawDuration(seconds: Long): String {
        if (seconds < 0) return "--"
        val h = seconds / 3600
        val m = seconds % 3600 / 60
        val s = seconds % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
    }

    fun eta(received: Long, total: Long?, speed: Long): String =
        if (total == null || speed <= 0) "--" else duration((total - received) / speed)

    fun date(millis: Long): String = isolate(DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(millis)))

    /**
     * In right-to-left languages (Arabic) a value like "1.2 MB" or a date would be reordered by the text around it;
     * Unicode first-strong isolates keep each value in one piece. Left-to-right languages get the text unchanged.
     */
    private fun isolate(s: String) =
        if (TextUtils.getLayoutDirectionFromLocale(Locale.getDefault()) == View.LAYOUT_DIRECTION_RTL) "\u2068${s}\u2069" else s

    /** 12345 as "12,345" in the phone's own number style. */
    fun count(n: Long): String = java.text.NumberFormat.getIntegerInstance().format(n)
}
