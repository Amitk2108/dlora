package com.amitdevstudio.dlora.download

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.amitdevstudio.dlora.app
import com.amitdevstudio.dlora.data.db.Status
import com.amitdevstudio.dlora.util.Diagnostics
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Keeps the process alive while anything downloads, holds wake and Wi-Fi locks, and refreshes the notifications
 * once a second (Android drops faster updates). It stops itself when the queue is idle.
 */
class DownloadService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var wake: PowerManager.WakeLock? = null
    private var wifi: WifiManager.WifiLock? = null
    private var shown = emptySet<Long>()
    private val bubble by lazy { Bubble(this) }

    private var tick = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val manager = app.downloads
        goForeground()
        KillWatch.rememberBoot(this)
        Diagnostics.log(this, "service started")
        if (app.settings.wakeLock) wake = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "dlora:downloads").apply {
            setReferenceCounted(false)
            acquire(6 * 60 * 60 * 1000L)
        }
        @Suppress("DEPRECATION")
        if (app.settings.wifiLock) wifi = applicationContext.getSystemService(WifiManager::class.java)
            .createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "dlora:downloads").apply {
                setReferenceCounted(false)
                acquire()
            }
        scope.launch {
            while (true) {
                val all = manager.downloads.first()
                val list = all.filter { it.status == Status.RUNNING }
                val live = manager.live.value
                if (list.isEmpty() && manager.activeCount() == 0) {
                    Diagnostics.log(this@DownloadService, "queue idle, service stopping")
                    DownloadsWidget.refresh(this@DownloadService, emptyList(), emptyMap())
                    // "Close Dlora when all downloads finish": its screens go away too.
                    if (app.settings.exitWhenDone) getSystemService(android.app.ActivityManager::class.java).appTasks.forEach { runCatching { it.finishAndRemoveTask() } }
                    stopSelf()
                    break
                }
                val nm = getSystemService(android.app.NotificationManager::class.java)
                nm.notify(Notifications.SUMMARY_ID, Notifications.summary(this@DownloadService, list, live, all))
                list.forEach { Notifications.progress(this@DownloadService, it, live[it.id]) }
                if (tick++ % 2 == 0) DownloadsWidget.refresh(this@DownloadService, list, live)
                val now = list.map { it.id }.toSet()
                (shown - now).forEach { Notifications.cancel(this@DownloadService, it) }
                shown = now
                if (app.settings.bubble && list.isNotEmpty() && !com.amitdevstudio.dlora.ui.lock.AppLock.visible) {
                    val pct = Notifications.overallPercent(list).takeIf { list.all { it.total != null } }
                    val speed = com.amitdevstudio.dlora.util.Format.speed(list.sumOf { live[it.id]?.speed ?: 0 })
                    bubble.update(pct, getString(com.amitdevstudio.dlora.R.string.bubble_description, pct ?: 0, speed), speed.takeIf { app.settings.bubbleSpeed })
                } else bubble.hide()
                delay(1000)
            }
        }
    }

    /** Every startForegroundService call must be answered with startForeground, so both entry points do it. */
    private fun goForeground() {
        val n = Notifications.summary(this, emptyList(), emptyMap())
        val type = when {
            com.amitdevstudio.dlora.BuildConfig.PLAY && Build.VERSION.SDK_INT >= 29 -> ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            Build.VERSION.SDK_INT >= 34 -> ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            else -> 0
        }
        ServiceCompat.startForeground(this, Notifications.SUMMARY_ID, n, type)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        goForeground()
        return START_NOT_STICKY
    }

    /**
     * Android 15+ gives "data sync" services about 6 hours a day (Play build). When that runs out, downloads pause
     * cleanly and a notification says so; opening Dlora lets them continue.
     */
    override fun onTimeout(startId: Int, fgsType: Int) {
        app.downloads.pauseAll()
        Notifications.message(this, getString(com.amitdevstudio.dlora.R.string.fgs_limit_title), getString(com.amitdevstudio.dlora.R.string.fgs_limit_text))
        stopSelf()
    }

    override fun onDestroy() {
        shown.forEach { Notifications.cancel(this, it) }
        scope.cancel()
        bubble.hide()
        runCatching { wake?.release() }
        runCatching { wifi?.release() }
        super.onDestroy()
    }

    companion object {
        /** Starts the service when downloads run; it stops on its own once they end. */
        fun sync(context: Context, running: Boolean) {
            if (!running) return
            try {
                ContextCompat.startForegroundService(context, Intent(context, DownloadService::class.java))
            } catch (e: Exception) {
                // Android 12+ refuses to start it from the background; the next app start or alarm picks the queue up.
                Log.w("Dlora", "cannot start download service now", e)
            }
        }
    }
}
