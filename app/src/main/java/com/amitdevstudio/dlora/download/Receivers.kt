package com.amitdevstudio.dlora.download

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import com.amitdevstudio.dlora.app
import java.util.Calendar

/** Notification buttons. */
class ActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val m = context.app.downloads
        val id = intent.getLongExtra(EXTRA_ID, -1)
        when (intent.action) {
            PAUSE_ALL -> m.pauseAll()
            START_ALL -> m.startAll()
            PAUSE -> m.pause(listOf(id))
            RESUME -> m.resume(listOf(id))
            CANCEL -> m.delete(listOf(id), withFiles = false)
        }
    }

    companion object {
        const val EXTRA_ID = "id"
        const val PAUSE_ALL = "com.amitdevstudio.dlora.PAUSE_ALL"
        const val START_ALL = "com.amitdevstudio.dlora.START_ALL"
        const val PAUSE = "com.amitdevstudio.dlora.PAUSE"
        const val RESUME = "com.amitdevstudio.dlora.RESUME"
        const val CANCEL = "com.amitdevstudio.dlora.CANCEL"
    }
}

/** After a reboot or an app update the queue carries on by itself. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.app
        app.downloads.schedule()
        Scheduler.arm(context)
        // The ad-blocking VPN comes back after a restart if it was on and Android still has the user's consent.
        if (!com.amitdevstudio.dlora.BuildConfig.PLAY && app.settings.adblockVpn && android.net.VpnService.prepare(context) == null) {
            com.amitdevstudio.dlora.browser.AdBlockVpn.start(context)
        }
    }
}

/** Fires at the scheduler's start and stop times. */
class ScheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val m = context.app.downloads
        val action = intent.action.orEmpty()
        when {
            action == Scheduler.STOP -> m.closeScheduleWindow()
            action.startsWith(Scheduler.STOP + ".q") -> action.substringAfterLast(".q").toIntOrNull()?.let { m.closeQueueWindow(it) }
            else -> m.schedule()
        }
        Scheduler.arm(context)
    }
}

/** Sets exact alarms for the next start and stop of the download window (falls back to inexact without permission). */
object Scheduler {
    const val START = "com.amitdevstudio.dlora.SCHEDULE_START"
    const val STOP = "com.amitdevstudio.dlora.SCHEDULE_STOP"

    fun arm(context: Context) {
        val s = context.app.settings
        set(context, START, s.scheduleStart)
        set(context, STOP, if (s.scheduleStart >= 0) s.scheduleStop else -1)
        context.app.downloads.queues.all().forEach { q ->
            set(context, "$START.q${q.id}", q.start)
            set(context, "$STOP.q${q.id}", if (q.start >= 0) q.stop else -1)
        }
    }

    fun cancelQueue(context: Context, id: Int) {
        set(context, "$START.q$id", -1)
        set(context, "$STOP.q$id", -1)
    }

    private fun set(context: Context, action: String, minuteOfDay: Int) {
        val am = context.getSystemService(AlarmManager::class.java)
        val pi = PendingIntent.getBroadcast(context, action.hashCode(), Intent(context, ScheduleReceiver::class.java).setAction(action),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        am.cancel(pi)
        if (minuteOfDay < 0) return
        val at = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, minuteOfDay / 60)
            set(Calendar.MINUTE, minuteOfDay % 60)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= System.currentTimeMillis()) add(Calendar.DAY_OF_MONTH, 1)
        }.timeInMillis
        if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }
    }
}
