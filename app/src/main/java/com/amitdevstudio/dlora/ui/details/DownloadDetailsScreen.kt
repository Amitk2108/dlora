package com.amitdevstudio.dlora.ui.details

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.amitdevstudio.dlora.R
import com.amitdevstudio.dlora.app
import com.amitdevstudio.dlora.data.db.Download
import com.amitdevstudio.dlora.data.db.Status
import com.amitdevstudio.dlora.engine.Piece
import com.amitdevstudio.dlora.engine.decodePieces
import com.amitdevstudio.dlora.ui.main.title
import com.amitdevstudio.dlora.util.Files
import com.amitdevstudio.dlora.util.Format
import kotlinx.coroutines.delay
import java.io.File

/**
 * Everything about one download: a live speed graph, the parts map (each connection's byte range filling in, like
 * IDM's), the list of parts, and the file's details.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun DownloadDetailsScreen(id: Long, onBack: () -> Unit) {
    val context = LocalContext.current
    val manager = context.app.downloads
    val download by manager.observe(id).collectAsStateWithLifecycle(null)
    val live by manager.live.collectAsStateWithLifecycle()
    // The last 90 seconds of speed, sampled once a second while this screen is open.
    val samples = remember { mutableStateListOf<Long>() }
    LaunchedEffect(id) {
        while (true) {
            samples.add(manager.live.value[id]?.speed ?: 0)
            if (samples.size > 90) samples.removeAt(0)
            delay(1000)
        }
    }
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text(download?.title().orEmpty(), maxLines = 2, overflow = TextOverflow.Ellipsis) },
                subtitle = { Text(stringResource(R.string.download_details)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
                scrollBehavior = scroll,
            )
        },
    ) { pad ->
        val d = download ?: return@Scaffold
        val speed = live[id]?.speed ?: 0
        val pieces = remember(d.pieces) { runCatching { decodePieces(d.pieces) }.getOrDefault(emptyList()) }
        LazyColumn(Modifier.padding(pad).fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { Hero(d, speed, live[id]?.connections ?: 0) }
            // The graph only means something while the download moves (or moved while this screen was open).
            if (d.status == Status.RUNNING || samples.any { it > 0 }) item {
                Card {
                    Title(stringResource(R.string.speed))
                    SpeedChart(samples, Modifier.fillMaxWidth().height(150.dp))
                    Spacer(Modifier.height(8.dp))
                    val peak = samples.maxOrNull() ?: 0
                    val avg = samples.filter { it > 0 }.takeIf { it.isNotEmpty() }?.average()?.toLong() ?: 0
                    Text(stringResource(R.string.speed_now_peak_avg, Format.speed(speed), Format.speed(peak), Format.speed(avg)),
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (pieces.isNotEmpty() && (d.total ?: 0) > 0) {
                item {
                    Card {
                        Title(pluralCount(R.string.parts_map, pieces.size))
                        PartsMap(pieces, d.total!!, Modifier.fillMaxWidth().height(34.dp))
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Dot(MaterialTheme.colorScheme.primary); Text(" " + stringResource(R.string.downloaded) + "   ", style = MaterialTheme.typography.labelMedium)
                            Dot(MaterialTheme.colorScheme.tertiary); Text(" " + stringResource(R.string.sec_downloading) + "   ", style = MaterialTheme.typography.labelMedium)
                            Dot(MaterialTheme.colorScheme.surfaceContainerHighest); Text(" " + stringResource(R.string.remaining), style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
                itemsIndexed(pieces.sortedBy { it.start }.take(64)) { i, p -> PartRow(i + 1, p) }
            }
            item {
                Card {
                    Title(stringResource(R.string.file_info))
                    Info(stringResource(R.string.link), d.finalUrl ?: d.url)
                    Info(stringResource(R.string.folder), d.dir)
                    d.mime?.let { Info(stringResource(R.string.file_type), it) }
                    Info(stringResource(R.string.can_resume), stringResource(if (d.resumable || d.status == Status.DONE) R.string.yes else R.string.no))
                    Info(stringResource(R.string.added_on), Format.date(d.createdAt))
                    d.finishedAt?.let { Info(stringResource(R.string.finished_on), Format.date(it)) }
                    d.checksum?.let { Info(stringResource(R.string.checksum), it) }
                    d.error?.let { Info(stringResource(R.string.last_error), it) }
                }
            }
        }
    }
}

@Composable
private fun pluralCount(res: Int, n: Int) = stringResource(res, n)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Hero(d: Download, speed: Long, connections: Int) {
    val context = LocalContext.current
    val manager = context.app.downloads
    Card {
        val p = d.progress
        Text(p?.let { "${(it * 100).toInt()}%" } ?: Format.size(d.received), style = MaterialTheme.typography.displayMedium, fontWeight = FontWeight.SemiBold)
        Text("${Format.size(d.received)} / ${Format.size(d.total)}", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(12.dp))
        if (d.status == Status.RUNNING) LinearWavyProgressIndicator(progress = { p ?: 0f }, modifier = Modifier.fillMaxWidth())
        else LinearProgressIndicator(progress = { p ?: 0f }, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(12.dp))
        if (d.status == Status.RUNNING) Text(
            stringResource(R.string.speed_eta_connections, Format.speed(speed), Format.eta(d.received, d.total, speed), connections),
            style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            when (d.status) {
                Status.DONE -> {
                    FilledTonalButton(onClick = { Files.open(context, File(d.dir, d.fileName), d.mime) }) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, null); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.open))
                    }
                    FilledTonalButton(onClick = { Files.share(context, listOf(File(d.dir, d.fileName))) }) {
                        Icon(Icons.Default.Share, null); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.share))
                    }
                }
                Status.RUNNING, Status.QUEUED -> FilledTonalButton(onClick = { manager.pause(listOf(d.id)) }) {
                    Icon(Icons.Default.Pause, null); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.pause))
                }
                else -> FilledTonalButton(onClick = { manager.resume(listOf(d.id)) }) {
                    Icon(Icons.Default.PlayArrow, null); Spacer(Modifier.width(8.dp)); Text(stringResource(if (d.status == Status.FAILED) R.string.retry else R.string.resume))
                }
            }
        }
    }
}

/** A streaming area chart of the speed: the newest second on the right, scaled to the fastest second shown. */
@Composable
fun SpeedChart(samples: List<Long>, modifier: Modifier) {
    val line = MaterialTheme.colorScheme.primary
    val grid = MaterialTheme.colorScheme.outlineVariant
    val now = samples.lastOrNull() ?: 0
    val label = stringResource(R.string.speed_chart_description, Format.speed(now), Format.speed(samples.maxOrNull() ?: 0))
    Canvas(modifier.semantics { contentDescription = label }) {
        for (i in 1..3) {
            val y = size.height * i / 4
            drawLine(grid, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
        }
        if (samples.size < 2) return@Canvas
        val max = (samples.max() * 1.15f).coerceAtLeast(1f)
        val step = size.width / (90 - 1)
        val x0 = size.width - step * (samples.size - 1)
        val path = Path()
        samples.forEachIndexed { i, v ->
            val x = x0 + i * step
            val y = size.height - v / max * size.height
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        val area = Path().apply {
            addPath(path)
            lineTo(size.width, size.height)
            lineTo(x0, size.height)
            close()
        }
        drawPath(area, Brush.verticalGradient(listOf(line.copy(alpha = 0.35f), line.copy(alpha = 0.02f))))
        drawPath(path, line, style = Stroke(width = 2.5.dp.toPx()))
        val lastY = size.height - samples.last() / max * size.height
        drawCircle(line, radius = 4.dp.toPx(), center = Offset(size.width, lastY))
    }
}

/** The whole file as one bar: each part's downloaded stretch filled in, part boundaries as thin gaps. */
@Composable
private fun PartsMap(pieces: List<Piece>, total: Long, modifier: Modifier) {
    val done = MaterialTheme.colorScheme.primary
    val active = MaterialTheme.colorScheme.tertiary
    val rest = MaterialTheme.colorScheme.surfaceContainerHighest
    val gap = MaterialTheme.colorScheme.surfaceContainerLow
    Canvas(modifier.clip(RoundedCornerShape(10.dp))) {
        drawRect(rest)
        val w = size.width
        pieces.forEach { p ->
            val start = p.start.toFloat() / total * w
            val filled = minOf(p.end, p.start + p.received).toFloat() / total * w
            drawRect(if (p.done) done else active, topLeft = Offset(start, 0f), size = Size((filled - start).coerceAtLeast(0f), size.height))
            if (p.start > 0) drawRect(gap, topLeft = Offset(start - 1f, 0f), size = Size(2f, size.height))
        }
    }
}

@Composable
private fun PartRow(n: Int, p: Piece) {
    val pct = if (p.end > p.start) (p.received.toFloat() / (p.end - p.start)).coerceIn(0f, 1f) else 1f
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(30.dp).clip(CircleShape).background(if (p.done) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.tertiaryContainer),
            contentAlignment = Alignment.Center) {
            Text("$n", style = MaterialTheme.typography.labelMedium)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("${Format.size(p.start)} – ${Format.size(p.end)}", style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(4.dp))
            LinearProgressIndicator(progress = { pct }, modifier = Modifier.fillMaxWidth().height(6.dp), drawStopIndicator = {})
        }
        Spacer(Modifier.width(12.dp))
        Text("${(pct * 100).toInt()}%", style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun Card(content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(MaterialTheme.colorScheme.surfaceContainerLow).padding(20.dp)) { content() }
}

@Composable
private fun Title(text: String) {
    Text(text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
    Spacer(Modifier.height(12.dp))
}

@Composable
private fun Dot(color: androidx.compose.ui.graphics.Color) = Box(Modifier.size(10.dp).clip(CircleShape).background(color))

@Composable
private fun Info(label: String, value: String) {
    Column(Modifier.padding(vertical = 6.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}

/** A small live speed line for the main screen's header (no grid, no labels). */
@Composable
fun Sparkline(samples: List<Long>, modifier: Modifier) {
    val line = MaterialTheme.colorScheme.primary
    Canvas(modifier) {
        if (samples.size < 2) return@Canvas
        val max = (samples.max() * 1.1f).coerceAtLeast(1f)
        val step = size.width / (samples.size - 1)
        val path = Path()
        samples.forEachIndexed { i, v ->
            val y = size.height - v / max * size.height
            if (i == 0) path.moveTo(0f, y) else path.lineTo(i * step, y)
        }
        drawPath(path, line, style = Stroke(width = 2.dp.toPx()))
    }
}

