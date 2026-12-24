package com.amitdevstudio.dlora.util

import android.content.Context
import android.os.Build
import com.amitdevstudio.dlora.BuildConfig
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter

/** Keeps the last crash on the phone only; the user decides whether to share it. Nothing is sent anywhere. */
object CrashLog {
    fun install(context: Context) {
        val app = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { file(app).writeText(report(thread, error)) }
            previous?.uncaughtException(thread, error)
        }
    }

    fun file(context: Context) = File(context.filesDir, "last-crash.txt")

    fun pending(context: Context): String? = file(context).takeIf { it.exists() }?.readText()

    fun clear(context: Context) = file(context).delete()

    private fun report(thread: Thread, error: Throwable): String {
        val trace = StringWriter().also { error.printStackTrace(PrintWriter(it)) }.toString()
        return buildString {
            appendLine("Dlora ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) ${if (BuildConfig.PLAY) "play" else "full"}")
            appendLine("Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}), ${Build.MANUFACTURER} ${Build.MODEL}")
            appendLine("Thread: ${thread.name}")
            appendLine()
            append(trace.take(20_000))
        }
    }
}
