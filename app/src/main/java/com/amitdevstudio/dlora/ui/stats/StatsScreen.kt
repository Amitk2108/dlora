package com.amitdevstudio.dlora.ui.stats

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.amitdevstudio.dlora.R
import com.amitdevstudio.dlora.app
import com.amitdevstudio.dlora.data.db.Kind
import com.amitdevstudio.dlora.download.StatDay
import com.amitdevstudio.dlora.download.Stats
import com.amitdevstudio.dlora.util.Category
import com.amitdevstudio.dlora.util.Format

private enum class Period(val days: Int, val label: Int) {
    TODAY(1, R.string.stats_today), WEEK(7, R.string.stats_week), MONTH(30, R.string.stats_month), ALL(Stats.KEEP_DAYS, R.string.stats_all)
}

/** What Dlora downloaded: totals for a period, the last 14 days as bars (mobile data stacked on top), and file types. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val stats = context.app.downloads.stats
    var version by remember { mutableIntStateOf(0) }
    val days = remember(version) { stats.days() }
    var period by remember { mutableStateOf(Period.WEEK) }
    var clearing by remember { mutableStateOf(false) }
    val now = System.currentTimeMillis()
    val from = Stats.stamp(now - (period.days - 1) * 86_400_000L)
    val sum = days.filter { it.first >= from }.fold(StatDay()) { a, d -> a + d.second }

    Scaffold(topBar = {
        TopAppBar(
            title = { Text(stringResource(R.string.stats_title)) },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
            actions = { IconButton(onClick = { clearing = true }) { Icon(Icons.Default.DeleteSweep, stringResource(R.string.stats_clear)) } },
        )
    }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).navigationBarsPadding()) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Period.entries.forEach { p -> FilterChip(period == p, { period = p }, { Text(stringResource(p.label)) }) }
            }
            Spacer(Modifier.height(16.dp))
            Text(Format.size(sum.total), style = MaterialTheme.typography.displaySmall)
            Text(stringResource(R.string.stats_downloaded) + " · " + pluralStringResource(R.plurals.stats_files, sum.files, sum.files),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

            Spacer(Modifier.height(20.dp))
            DailyBars(days.associate { it }, now)

            Spacer(Modifier.height(20.dp))
            val mobile = sum.mobile.coerceAtMost(sum.total)
            Figure(stringResource(R.string.stats_wifi), Format.size(sum.total - mobile))
            Figure(stringResource(R.string.stats_mobile), Format.size(mobile))
            if (sum.uploaded > 0) Figure(stringResource(R.string.stats_uploaded), Format.size(sum.uploaded))

            val types = sum.types.filterValues { it > 0 }.entries.sortedByDescending { it.value }
            if (types.isNotEmpty()) {
                Spacer(Modifier.height(20.dp))
                Text(stringResource(R.string.stats_by_type), style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                val top = types.first().value.toFloat()
                types.forEach { (type, bytes) -> TypeBar(typeLabel(type), bytes, bytes / top) }
            }
            Spacer(Modifier.height(20.dp))
            Text(stringResource(R.string.stats_private, Stats.KEEP_DAYS), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(24.dp))
        }
    }

    if (clearing) AlertDialog(
        onDismissRequest = { clearing = false },
        title = { Text(stringResource(R.string.stats_clear)) },
        text = { Text(stringResource(R.string.stats_clear_sum)) },
        confirmButton = { TextButton(onClick = { stats.clear(); version++; clearing = false }) { Text(stringResource(R.string.stats_clear)) } },
        dismissButton = { TextButton(onClick = { clearing = false }) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun typeLabel(type: String) = when (type) {
    Kind.TORRENT -> stringResource(R.string.cat_torrent)
    else -> Category.entries.firstOrNull { it.name == type }?.let { stringResource(it.label) } ?: type
}

@Composable
private fun Figure(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Text(value, style = MaterialTheme.typography.bodyLarge)
    }
}

/**
 * The last 14 days, one bar each: Wi-Fi at the bottom, mobile data stacked on top in a lighter shade with a 2dp gap
 * (told apart by lightness, not hue alone). Tap a bar for that day's numbers.
 */
@Composable
private fun DailyBars(byDay: Map<String, StatDay>, now: Long) {
    val days = (13 downTo 0).map { back -> Stats.stamp(now - back * 86_400_000L) }
    val values = days.map { byDay[it] ?: StatDay() }
    val max = values.maxOf { it.total }.coerceAtLeast(1)
    var picked by remember { mutableIntStateOf(13) }
    val wifi = MaterialTheme.colorScheme.primary
    val mobile = MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
    val empty = MaterialTheme.colorScheme.surfaceContainerHighest
    val p = values[picked]
    val pm = p.mobile.coerceAtMost(p.total)
    Text(dayLabel(days[picked]) + " · " + Format.size(p.total) + if (pm > 0) "  (" + stringResource(R.string.stats_mobile) + " " + Format.size(pm) + ")" else "",
        style = MaterialTheme.typography.labelLarge)
    Spacer(Modifier.height(8.dp))
    val summary = days.indices.joinToString("; ") { dayLabel(days[it]) + " " + Format.size(values[it].total) }
    Canvas(
        Modifier.fillMaxWidth().height(140.dp).semantics { contentDescription = summary }
            .pointerInput(Unit) { detectTapGestures { pos -> picked = (pos.x / (size.width / 14f)).toInt().coerceIn(0, 13) } },
    ) {
        val slot = size.width / 14f
        val bar = slot * 0.62f
        val gap = 2.dp.toPx()
        val radius = 4.dp.toPx()
        values.forEachIndexed { i, d ->
            val x = i * slot + (slot - bar) / 2
            if (d.total <= 0) {
                drawRoundRect(empty, Offset(x, size.height - 3.dp.toPx()), Size(bar, 3.dp.toPx()), CornerRadius(radius))
                return@forEachIndexed
            }
            val h = size.height * d.total / max
            val m = h * d.mobile.coerceAtMost(d.total) / d.total
            val top = size.height - h
            // Rounded only at the free end; the base sits flat on the baseline.
            fun segment(color: Color, y: Float, height: Float, roundTop: Boolean) {
                if (height <= 0f) return
                val r = if (roundTop) CornerRadius(radius) else CornerRadius.Zero
                drawPath(Path().apply {
                    addRoundRect(RoundRect(x, y, x + bar, y + height, topLeftCornerRadius = r, topRightCornerRadius = r))
                }, color)
            }
            val alpha = if (i == picked) 1f else 0.85f
            segment(wifi.copy(alpha = wifi.alpha * alpha), top + m, h - m, roundTop = m <= 0f)
            if (m > 0f) segment(mobile, top, (m - gap).coerceAtLeast(1f), roundTop = true)
        }
    }
    Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
        Text(dayLabel(days.first()), Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(dayLabel(days.last()), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Legend(wifi, stringResource(R.string.stats_wifi))
        Legend(mobile, stringResource(R.string.stats_mobile))
    }
}

@Composable
private fun Legend(color: Color, label: String) {
    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(6.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun TypeBar(label: String, bytes: Long, share: Float) {
    Column(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
        Row {
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            Text(Format.size(bytes), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Box(Modifier.padding(top = 4.dp).fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
            Box(Modifier.fillMaxWidth(share.coerceIn(0.02f, 1f)).height(6.dp).clip(RoundedCornerShape(3.dp)).background(MaterialTheme.colorScheme.primary))
        }
    }
}

/** "9 Dec" in the phone's language. */
private fun dayLabel(stamp: String): String = runCatching {
    val d = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).parse(stamp)!!
    android.text.format.DateFormat.format(android.text.format.DateFormat.getBestDateTimePattern(java.util.Locale.getDefault(), "dMMM"), d).toString()
}.getOrDefault(stamp)
