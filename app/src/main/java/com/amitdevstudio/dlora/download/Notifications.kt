package com.amitdevstudio.dlora.download

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.amitdevstudio.dlora.MainActivity
import com.amitdevstudio.dlora.R
import com.amitdevstudio.dlora.app
import com.amitdevstudio.dlora.data.db.Download
import com.amitdevstudio.dlora.data.db.Status
import com.amitdevstudio.dlora.util.Files
import com.amitdevstudio.dlora.util.Format
import java.io.File

object Notifications {
    const val CH_PROGRESS = "progress"
    const val CH_DONE = "done"
    const val SUMMARY_ID = 1
    private const val GROUP = "downloads"

    fun createChannels(context: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH_PROGRESS, context.getString(R.string.ch_progress), NotificationManager.IMPORTANCE_LOW))
        nm.createNotificationChannel(NotificationChannel(CH_DONE, context.getString(R.string.ch_done), NotificationManager.IMPORTANCE_DEFAULT))
    }

    private fun canPost(context: Context) = Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun openApp(context: Context) = PendingIntent.getActivity(context, 0,
        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE)

    fun action(context: Context, action: String, id: Long = -1): PendingIntent = PendingIntent.getBroadcast(
        context, (action.hashCode() * 31 + id).toInt(),
        Intent(context, ActionReceiver::class.java).setAction(action).putExtra(ActionReceiver.EXTRA_ID, id),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** Lock-screen visibility: hidden entirely when the user asked for privacy. */
    private fun visibility(context: Context) =
        if (context.app.settings.notifyPrivate) NotificationCompat.VISIBILITY_SECRET else NotificationCompat.VISIBILITY_PUBLIC

    /**
     * The foreground notification: totals for everything running, with Pause all. In detailed mode it also counts
     * the whole list (downloading, waiting, finished, paused, failed).
     */
    fun summary(context: Context, running: List<Download>, live: Map<Long, Live>, all: List<Download> = emptyList()) = NotificationCompat.Builder(context, CH_PROGRESS)
        .setSmallIcon(R.drawable.ic_stat_dlora)
        .setContentTitle(context.resources.getQuantityString(R.plurals.downloading_n, running.size, running.size))
        .setContentText(running.sumOf { live[it.id]?.speed ?: 0 }.let(Format::speed).let { speed ->
            if (!context.app.settings.summaryDetailed || all.isEmpty()) speed
            else context.getString(R.string.summary_detailed, speed, all.count { it.status == Status.QUEUED || it.status == Status.WAITING },
                all.count { it.status == Status.DONE }, all.count { it.status == Status.PAUSED }, all.count { it.status == Status.FAILED })
        })
        .setVisibility(visibility(context))
        .setProgress(100, overallPercent(running), running.any { it.total == null })
        .setSubText(if (running.isNotEmpty() && running.all { it.total != null }) "${overallPercent(running)}%" else null)
        .setStyle(running.takeIf { it.size > 1 }?.let { list ->
            NotificationCompat.InboxStyle().also { inbox ->
                list.take(6).forEach { d ->
                    val pct = d.progress?.let { "${(it * 100).toInt()}%" } ?: Format.size(d.received)
                    inbox.addLine("$pct  ·  ${d.fileName.ifBlank { d.url.substringAfter("://").substringBefore('/') }}")
                }
                if (list.size > 6) inbox.setSummaryText(context.getString(R.string.n_more, list.size - 6))
            }
        })
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .setGroup(GROUP)
        .setGroupSummary(true)
        .setContentIntent(openApp(context))
        .addAction(0, context.getString(R.string.pause_all), action(context, ActionReceiver.PAUSE_ALL))
        .build()

    fun overallPercent(list: List<Download>): Int {
        val total = list.sumOf { it.total ?: 0 }
        return if (total <= 0) 0 else (list.sumOf { it.received } * 100 / total).toInt()
    }

    fun progress(context: Context, d: Download, live: Live?) {
        if (!canPost(context) || !context.app.settings.notifyProgress) return
        val speed = live?.speed ?: 0
        val pct = d.progress?.let { (it * 100).toInt() } ?: 0
        val eta = Format.eta(d.received, d.total, speed)
        val rate = when {
            speed <= 0 -> null
            d.total == null -> Format.speed(speed)
            else -> context.getString(R.string.n_speed, Format.speed(speed), eta)
        }
        val checking = if (d.kind == com.amitdevstudio.dlora.data.db.Kind.TORRENT) context.app.torrents.checking(d) else null
        val short = rate ?: checking?.let { context.getString(R.string.torrent_checking, (it * 100).toInt()) } ?: context.getString(R.string.n_connecting)
        // Pulled open: every number, the site and where the file goes.
        val details = buildList {
            add(context.getString(R.string.n_progress, Format.size(d.received), Format.size(d.total)))
            rate?.let(::add)
            live?.connections?.takeIf { it > 0 }?.let { add(context.resources.getQuantityString(R.plurals.n_connections, it, it)) }
            d.url.substringAfter("://", "").substringBefore('/').takeIf { it.isNotBlank() && d.url.startsWith("http") }?.let { add(context.getString(R.string.n_from, it)) }
            add(context.getString(R.string.n_to, java.io.File(d.dir).name))
        }.joinToString("\n")
        val n = NotificationCompat.Builder(context, CH_PROGRESS)
            .setSmallIcon(R.drawable.ic_stat_dlora)
            .setContentTitle(d.fileName.ifBlank { d.url })
            .setContentText(short)
            .setSubText(if (d.total != null) "$pct%" else Format.size(d.received))
            .setStyle(NotificationCompat.BigTextStyle().bigText(details).setBigContentTitle(d.fileName.ifBlank { d.url }))
            .setProgress(100, pct, d.total == null)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setVisibility(visibility(context))
            .setGroup(GROUP)
            .setContentIntent(openApp(context))
            .addAction(0, context.getString(R.string.pause), action(context, ActionReceiver.PAUSE, d.id))
            .addAction(0, context.getString(R.string.cancel), action(context, ActionReceiver.CANCEL, d.id))
            .build()
        NotificationManagerCompat.from(context).notify(id(d.id), n)
    }

    fun cancel(context: Context, downloadId: Long) = NotificationManagerCompat.from(context).cancel(id(downloadId))

    fun cancelResult(context: Context, downloadId: Long) = NotificationManagerCompat.from(context).cancel(resultId(downloadId))

    /** A plain one-off message that opens Dlora when tapped. */
    fun message(context: Context, title: String, text: String) {
        if (!canPost(context)) return
        val open = PendingIntent.getActivity(context, 7, android.content.Intent(context, com.amitdevstudio.dlora.MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(context, CH_DONE)
            .setSmallIcon(R.drawable.ic_stat_dlora)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .setContentIntent(open)
            .build()
        NotificationManagerCompat.from(context).notify(7, n)
    }

    fun done(context: Context, d: Download) {
        cancel(context, d.id)
        if (!canPost(context) || !context.app.settings.notifyDone) return
        val file = File(d.dir, d.fileName)
        val open = PendingIntent.getActivity(context, id(d.id), Files.openIntent(context, file, d.mime), PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(context, CH_DONE)
            .setSmallIcon(R.drawable.ic_stat_dlora)
            .setContentTitle(context.getString(R.string.download_complete))
            .setContentText(d.fileName)
            .setAutoCancel(true)
            .setVisibility(visibility(context))
            .apply { if (context.app.settings.clearDone) setTimeoutAfter(6_000) }
            .setContentIntent(open)
            .build()
        NotificationManagerCompat.from(context).notify(resultId(d.id), n)
    }

    fun failed(context: Context, d: Download, message: String) {
        cancel(context, d.id)
        if (!canPost(context)) return
        val n = NotificationCompat.Builder(context, CH_DONE)
            .setSmallIcon(android.R.drawable.stat_notify_error)
            .setContentTitle(context.getString(R.string.download_failed))
            .setContentText("${d.fileName.ifBlank { d.url }}: $message")
            .setAutoCancel(true)
            .setVisibility(visibility(context))
            .setContentIntent(openApp(context))
            .addAction(0, context.getString(R.string.retry), action(context, ActionReceiver.RESUME, d.id))
            .build()
        NotificationManagerCompat.from(context).notify(resultId(d.id), n)
    }

    private fun id(downloadId: Long) = (1000 + downloadId).toInt()

    /** Finished/failed use their own IDs: the service clears progress IDs as downloads leave the running list. */
    private fun resultId(downloadId: Long) = (500_000 + downloadId).toInt()
}
