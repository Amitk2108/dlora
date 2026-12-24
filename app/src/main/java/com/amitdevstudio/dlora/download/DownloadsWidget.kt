package com.amitdevstudio.dlora.download

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import com.amitdevstudio.dlora.MainActivity
import com.amitdevstudio.dlora.R
import com.amitdevstudio.dlora.app
import com.amitdevstudio.dlora.data.db.Download
import com.amitdevstudio.dlora.util.Format

/**
 * Home-screen widget: the first three running downloads with their progress, plus "add a link" and
 * "pause all / start all" buttons. The download service refreshes it while downloads run.
 */
class DownloadsWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        refresh(context, emptyList(), emptyMap())
    }

    companion object {
        private val rows = listOf(
            arrayOf(R.id.widget_row1, R.id.widget_name1, R.id.widget_pct1, R.id.widget_bar1),
            arrayOf(R.id.widget_row2, R.id.widget_name2, R.id.widget_pct2, R.id.widget_bar2),
            arrayOf(R.id.widget_row3, R.id.widget_name3, R.id.widget_pct3, R.id.widget_bar3),
        )

        fun refresh(context: Context, running: List<Download>, live: Map<Long, Live>) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            val ids = manager.getAppWidgetIds(ComponentName(context, DownloadsWidget::class.java))
            if (ids.isEmpty()) return
            val busy = running.isNotEmpty() || context.app.downloads.activeCount() > 0
            val v = RemoteViews(context.packageName, R.layout.widget_downloads)

            v.setTextViewText(R.id.widget_status, when {
                running.isNotEmpty() -> context.getString(R.string.widget_status,
                    context.resources.getQuantityString(R.plurals.downloading_n, running.size, running.size),
                    Format.speed(running.sumOf { live[it.id]?.speed ?: 0 }))
                else -> context.getString(R.string.tile_idle)
            })
            v.setViewVisibility(R.id.widget_empty, if (running.isEmpty()) View.VISIBLE else View.GONE)
            rows.forEachIndexed { i, (row, name, pct, bar) ->
                val d = running.getOrNull(i)
                v.setViewVisibility(row, if (d == null) View.GONE else View.VISIBLE)
                if (d == null) return@forEachIndexed
                val total = d.total?.takeIf { it > 0 }
                v.setTextViewText(name, d.fileName.ifBlank { d.url.substringAfter("://").substringBefore('/') })
                v.setTextViewText(pct, if (total != null) "${d.received * 100 / total}%" else Format.size(d.received))
                v.setProgressBar(bar, 1000, if (total != null) (d.received * 1000 / total).toInt() else 0, total == null)
            }

            v.setImageViewResource(R.id.widget_toggle, if (busy) R.drawable.ic_widget_pause else R.drawable.ic_widget_play)
            v.setContentDescription(R.id.widget_toggle, context.getString(if (busy) R.string.pause_all else R.string.start_all))
            v.setOnClickPendingIntent(R.id.widget_toggle, Notifications.action(context, if (busy) ActionReceiver.PAUSE_ALL else ActionReceiver.START_ALL))
            v.setOnClickPendingIntent(R.id.widget_add, PendingIntent.getActivity(context, 41,
                Intent(context, MainActivity::class.java).setAction(MainActivity.ACTION_ADD).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            v.setOnClickPendingIntent(R.id.widget_root, PendingIntent.getActivity(context, 42,
                Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE))
            manager.updateAppWidget(ids, v)
        }
    }
}
