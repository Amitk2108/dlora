package com.amitdevstudio.dlora.download

import android.content.Context
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import com.amitdevstudio.dlora.app

/** Optional sound and vibration when a download starts, fails or finishes, and when the whole queue is done. */
object Sounds {
    const val START = "start"
    const val ERROR = "error"
    const val DONE = "done"
    const val ALL_DONE = "all_done"
    val events = listOf(START, ERROR, DONE, ALL_DONE)

    fun play(context: Context, event: String) {
        val s = context.app.settings
        s.sound(event).takeIf { it.isNotBlank() }?.let { uri ->
            runCatching { RingtoneManager.getRingtone(context, Uri.parse(uri))?.play() }
        }
        if (s.vibrate) vibrate(context, event)
    }

    private fun vibrate(context: Context, event: String) {
        val v = context.getSystemService(Vibrator::class.java) ?: return
        // A different feel per event: short tick to start, two pulses when done, long buzz on errors.
        val pattern = when (event) {
            START -> longArrayOf(0, 30)
            DONE -> longArrayOf(0, 60, 80, 60)
            ALL_DONE -> longArrayOf(0, 80, 80, 80, 80, 160)
            else -> longArrayOf(0, 400)
        }
        runCatching {
            if (Build.VERSION.SDK_INT >= 26) v.vibrate(VibrationEffect.createWaveform(pattern, -1))
            else @Suppress("DEPRECATION") v.vibrate(pattern, -1)
        }
    }
}
