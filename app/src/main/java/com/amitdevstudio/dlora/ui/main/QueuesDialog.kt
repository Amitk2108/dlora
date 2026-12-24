package com.amitdevstudio.dlora.ui.main

import android.app.TimePickerDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.ViewList
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.amitdevstudio.dlora.R
import com.amitdevstudio.dlora.app
import com.amitdevstudio.dlora.download.Queue
import com.amitdevstudio.dlora.download.Scheduler
import com.amitdevstudio.dlora.ui.rememberHaptics

private val queueColors = listOf(0xFF3B82F6, 0xFF8B5CF6, 0xFF22C55E, 0xFFF59E0B, 0xFFEC4899, 0xFF06B6D4)
fun queueColor(id: Int) = Color(queueColors[id % queueColors.size])

private fun hhmm(m: Int) = "%02d:%02d".format(m / 60, m % 60)

@Composable
fun queueHours(q: Queue): String = when {
    q.start < 0 -> stringResource(R.string.queue_any_time)
    q.stop < 0 -> stringResource(R.string.queue_from, hhmm(q.start))
    else -> "${hhmm(q.start)} – ${hhmm(q.stop)}"
}

/** The main queue plus the user's extra queues; tap one to change it, or add another. */
@Composable
fun QueuesDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val app = context.app
    val queues = app.downloads.queues
    val feel = rememberHaptics()
    var version by remember { mutableIntStateOf(0) }
    val list = remember(version) { queues.all() }
    var editing by remember { mutableStateOf<Queue?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.ViewList, null) },
        title = { Text(stringResource(R.string.queues)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.queues_sum), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                QueueRow(0, stringResource(R.string.queue_main), stringResource(R.string.queue_main_sum, app.settings.maxConcurrent), null)
                list.forEach { q ->
                    QueueRow(q.id, q.name, stringResource(R.string.queue_at_once, q.max) + " · " + queueHours(q), onClick = { editing = q })
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) } },
        dismissButton = {
            OutlinedButton(onClick = { feel.click(); editing = Queue(0, context.getString(R.string.queue_new_name, list.size + 2)) }) {
                Icon(Icons.Default.Add, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.queue_add))
            }
        },
    )
    editing?.let { q ->
        QueueEditDialog(q, onDismiss = { editing = null }, onDelete = if (q.id == 0) null else {
            {
                queues.remove(q.id)
                app.downloads.dropQueue(q.id)
                Scheduler.cancelQueue(context, q.id)
                feel.reject(); editing = null; version++
            }
        }) { saved ->
            queues.put(saved)
            Scheduler.arm(context)
            app.downloads.schedule()
            feel.confirm(); editing = null; version++
        }
    }
}

@Composable
private fun QueueRow(id: Int, name: String, summary: String, onClick: (() -> Unit)?) {
    val c = queueColor(id)
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh)
        .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(36.dp).clip(RoundedCornerShape(12.dp)).background(c.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
            Icon(Icons.Default.ViewList, null, tint = c, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.titleSmall)
            Text(summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun QueueEditDialog(q: Queue, onDismiss: () -> Unit, onDelete: (() -> Unit)?, onSave: (Queue) -> Unit) {
    val context = LocalContext.current
    var name by remember { mutableStateOf(q.name) }
    var max by remember { mutableIntStateOf(q.max) }
    var start by remember { mutableIntStateOf(q.start) }
    var stop by remember { mutableIntStateOf(q.stop) }
    fun pick(now: Int, set: (Int) -> Unit) = TimePickerDialog(context, { _, h, m -> set(h * 60 + m) }, maxOf(now, 0) / 60, maxOf(now, 0) % 60, true).show()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (q.id == 0) R.string.queue_add else R.string.queue_edit)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text(stringResource(R.string.queue_name)) }, singleLine = true)
                Text(stringResource(R.string.queue_at_once, max), style = MaterialTheme.typography.titleSmall)
                Slider(max.toFloat(), { max = it.toInt() }, valueRange = 1f..10f, steps = 8)
                Text(stringResource(R.string.queue_hours), style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { pick(start) { start = it } }) {
                        Icon(Icons.Default.Schedule, null, Modifier.size(16.dp)); Spacer(Modifier.width(6.dp))
                        Text(if (start < 0) stringResource(R.string.queue_start) else hhmm(start))
                    }
                    OutlinedButton(enabled = start >= 0, onClick = { pick(stop) { stop = it } }) {
                        Text(if (stop < 0) stringResource(R.string.queue_stop) else hhmm(stop))
                    }
                }
                if (start >= 0) TextButton(onClick = { start = -1; stop = -1 }) { Text(stringResource(R.string.queue_any_time)) }
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = { onSave(q.copy(name = name.trim(), max = max, start = start, stop = if (start < 0) -1 else stop)) }) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = {
            Row {
                if (onDelete != null) IconButton(onClick = onDelete) { Icon(Icons.Default.Delete, stringResource(R.string.delete), tint = MaterialTheme.colorScheme.error) }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
            }
        },
    )
}

/** Puts downloads in another queue. */
@Composable
fun MoveToQueueDialog(current: Int, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    val context = LocalContext.current
    val list = remember { context.app.downloads.queues.all() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.move_to_queue)) },
        text = {
            Column {
                (listOf(0 to stringResource(R.string.queue_main)) + list.map { it.id to it.name }).forEach { (id, name) ->
                    Row(Modifier.fillMaxWidth().selectable(id == current) { onPick(id) }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(id == current, { onPick(id) })
                        Spacer(Modifier.width(8.dp))
                        Text(name)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
