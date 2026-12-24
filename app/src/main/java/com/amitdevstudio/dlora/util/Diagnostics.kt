package com.amitdevstudio.dlora.util

import android.content.Context
import com.amitdevstudio.dlora.app
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Opt-in private log of download events (start, finish, errors, service and network changes), to find out why
 * downloads stop on a given phone. It stays in app storage and leaves only when the user shares it.
 */
object Diagnostics {
    private const val MAX = 512 * 1024
    private val time = SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US)

    fun log(context: Context, message: String) {
        if (!context.app.settings.diagnostics) return
        synchronized(this) {
            runCatching {
                val f = file(context)
                if (f.length() > MAX) f.renameTo(File(f.path + ".1"))
                f.appendText("${time.format(Date())} $message\n")
            }
        }
    }

    fun text(context: Context): String = synchronized(this) {
        val f = file(context)
        listOf(File(f.path + ".1"), f).filter { it.exists() }.joinToString("") { it.readText() }
    }

    fun clear(context: Context) = synchronized(this) {
        file(context).delete()
        File(file(context).path + ".1").delete()
    }

    private fun file(context: Context) = File(context.filesDir, "diagnostics.log")
}
