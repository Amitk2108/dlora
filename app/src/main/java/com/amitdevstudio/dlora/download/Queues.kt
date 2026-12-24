package com.amitdevstudio.dlora.download

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * An extra download queue: its own number of downloads at once and, optionally, hours when it may run
 * ([start]/[stop] in minutes of the day; -1 = any time). Queue 0 is the main queue, which follows the settings.
 */
data class Queue(val id: Int, val name: String, val max: Int = 2, val start: Int = -1, val stop: Int = -1) {
    fun openAt(minuteOfDay: Int) = Window.open(start, stop, minuteOfDay)
}

object Window {
    /** Whether [now] falls in the window from [start] to [stop] (minutes of the day; a window may pass midnight). */
    fun open(start: Int, stop: Int, now: Int): Boolean {
        if (start < 0) return true
        if (stop < 0) return now >= start
        return if (start <= stop) now in start until stop else now >= start || now < stop
    }
}

class Queues(context: Context) {
    private val prefs = context.getSharedPreferences("queues", Context.MODE_PRIVATE)
    @Volatile private var cache: List<Queue>? = null

    fun all(): List<Queue> = cache ?: runCatching {
        val a = JSONArray(prefs.getString("list", "[]"))
        (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            Queue(o.getInt("id"), o.getString("name"), o.optInt("max", 2), o.optInt("start", -1), o.optInt("stop", -1))
        }
    }.getOrDefault(emptyList()).also { cache = it }

    fun get(id: Int): Queue? = if (id == 0) null else all().firstOrNull { it.id == id }

    @Synchronized fun put(q: Queue): Queue {
        val saved = if (q.id == 0) q.copy(id = (all().maxOfOrNull { it.id } ?: 0) + 1) else q
        save(all().filter { it.id != saved.id } + saved)
        return saved
    }

    @Synchronized fun remove(id: Int) = save(all().filter { it.id != id })

    private fun save(list: List<Queue>) {
        val sorted = list.sortedBy { it.id }
        prefs.edit().putString("list", JSONArray(sorted.map {
            JSONObject().put("id", it.id).put("name", it.name).put("max", it.max).put("start", it.start).put("stop", it.stop)
        }).toString()).apply()
        cache = sorted
    }
}
