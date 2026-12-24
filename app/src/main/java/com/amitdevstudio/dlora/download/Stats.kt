package com.amitdevstudio.dlora.download

import android.content.Context
import org.json.JSONObject

/** One day of downloading: bytes in all, bytes over mobile data, bytes per file type, files finished, torrent upload. */
data class StatDay(
    val total: Long = 0,
    val mobile: Long = 0,
    val files: Int = 0,
    val uploaded: Long = 0,
    /** Bytes per [com.amitdevstudio.dlora.util.Category] name. */
    val types: Map<String, Long> = emptyMap(),
) {
    operator fun plus(o: StatDay) = StatDay(total + o.total, mobile + o.mobile, files + o.files, uploaded + o.uploaded,
        (types.keys + o.types.keys).associateWith { (types[it] ?: 0) + (o.types[it] ?: 0) })

    fun encode(): String = JSONObject().put("t", total).put("m", mobile).put("f", files).put("u", uploaded)
        .put("c", JSONObject(types)).toString()

    companion object {
        fun decode(s: String?): StatDay? = runCatching {
            val o = JSONObject(s ?: return null)
            val c = o.optJSONObject("c")
            StatDay(o.optLong("t"), o.optLong("m"), o.optInt("f"), o.optLong("u"),
                c?.keys()?.asSequence()?.associateWith { c.optLong(it) }.orEmpty())
        }.getOrNull()
    }
}

/**
 * What Dlora downloaded, day by day (the Stats screen). Kept on the phone only, for [KEEP_DAYS] days; nothing is sent
 * anywhere. Written every few megabytes, not on every progress tick.
 */
class Stats(context: Context) {
    private val prefs = context.getSharedPreferences("stats", Context.MODE_PRIVATE)
    private var day = ""
    private var today = StatDay()
    private var unsaved = 0L

    /** [n] bytes of a [type] file came in; [mobile] when the phone's own connection was mobile data. */
    @Synchronized fun add(n: Long, type: String, mobile: Boolean) {
        roll()
        today = today.copy(total = today.total + n, mobile = today.mobile + if (mobile) n else 0,
            types = today.types + (type to (today.types[type] ?: 0) + n))
        unsaved += n
        if (unsaved > SAVE_EVERY) save()
    }

    /** Boost's bytes over mobile data (already counted in the total, as if over Wi-Fi). */
    @Synchronized fun mobile(n: Long) {
        roll()
        today = today.copy(mobile = today.mobile + n)
    }

    @Synchronized fun uploaded(n: Long) {
        if (n <= 0) return
        roll()
        today = today.copy(uploaded = today.uploaded + n)
    }

    @Synchronized fun fileDone() {
        roll()
        today = today.copy(files = today.files + 1)
        save()
    }

    /** Every kept day, oldest first ("yyyy-MM-dd" to its numbers), today included. */
    @Synchronized fun days(): List<Pair<String, StatDay>> {
        roll()
        save()
        return prefs.all.mapNotNull { (k, v) -> StatDay.decode(v as? String)?.let { k to it } }.sortedBy { it.first }
    }

    @Synchronized fun clear() {
        prefs.edit().clear().apply()
        today = StatDay()
        unsaved = 0
    }

    private fun roll() {
        val now = stamp(System.currentTimeMillis())
        if (now == day) return
        if (day.isNotEmpty()) save()
        day = now
        today = StatDay.decode(prefs.getString(now, null)) ?: StatDay()
        // Old days go.
        val oldest = stamp(System.currentTimeMillis() - KEEP_DAYS * 86_400_000L)
        prefs.all.keys.filter { it < oldest }.takeIf { it.isNotEmpty() }?.let { old -> prefs.edit().apply { old.forEach(::remove) }.apply() }
    }

    private fun save() {
        unsaved = 0
        if (day.isNotEmpty()) prefs.edit().putString(day, today.encode()).apply()
    }

    companion object {
        const val KEEP_DAYS = 120
        private const val SAVE_EVERY = 4L shl 20

        // java.time needs Android 8; Dlora runs on 7.
        fun stamp(millis: Long): String = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date(millis))
    }
}
