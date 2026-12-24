package com.amitdevstudio.dlora.stream

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.amitdevstudio.dlora.R
import com.amitdevstudio.dlora.app
import com.amitdevstudio.dlora.data.db.Kind
import com.amitdevstudio.dlora.engine.stream.DashParser
import com.amitdevstudio.dlora.engine.stream.HlsParser
import com.amitdevstudio.dlora.engine.stream.StreamDownload
import com.amitdevstudio.dlora.engine.stream.Track
import com.amitdevstudio.dlora.engine.stream.Variant
import com.amitdevstudio.dlora.util.Format
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class Loaded(val videos: List<Variant>, val audios: List<Pair<String, String>>, val subtitles: List<Pair<String, String>>, val seconds: Double, val live: Boolean = false)

/** Quality, audio, subtitles and an optional time range for an HLS or DASH link. Reports the choice through [onChange]. */
@Composable
fun StreamOptions(url: String, kind: String, headers: Map<String, String>, onChange: (StreamChoice) -> Unit) {
    val context = LocalContext.current
    var loaded by remember(url) { mutableStateOf<Loaded?>(null) }
    var error by remember(url) { mutableStateOf<String?>(null) }
    var video by remember(url) { mutableStateOf<String?>(null) }
    var audio by remember(url) { mutableStateOf<String?>(null) }
    var subs by remember(url) { mutableStateOf<String?>(null) }
    var from by remember(url) { mutableStateOf("") }
    var to by remember(url) { mutableStateOf("") }

    fun publish() = onChange(StreamChoice(video, audio, subs, parseTime(from), parseTime(to)))

    LaunchedEffect(url) {
        runCatching { withContext(Dispatchers.IO) { load(context.app.downloads.httpClient(), url, kind, headers) } }
            .onSuccess {
                loaded = it
                video = it.videos.firstOrNull()?.let { v -> if (kind == Kind.DASH) v.id else v.url }
                audio = it.audios.firstOrNull()?.first
                publish()
            }
            .onFailure { error = it.message }
    }

    Column(Modifier.fillMaxWidth()) {
        Spacer(Modifier.height(8.dp))
        Text(stringResource(R.string.stream_detected), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
        val l = loaded
        when {
            error != null -> Text(error!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            l == null -> Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.reading_playlist), style = MaterialTheme.typography.bodySmall)
            }
            else -> {
                if (l.live) Text(stringResource(R.string.live_stream_note), style = MaterialTheme.typography.bodySmall)
                else if (l.seconds > 0) Text(stringResource(R.string.stream_length, Format.duration(l.seconds.toLong())), style = MaterialTheme.typography.bodySmall)
                if (l.videos.isNotEmpty()) {
                    Text(stringResource(R.string.quality), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp))
                    l.videos.forEach { v ->
                        val key = if (kind == Kind.DASH) v.id else v.url
                        val size = v.estimatedBytes(l.seconds)?.takeIf { !l.live }?.let { " · ~${Format.size(it)}" } ?: ""
                        Choice(v.label + size, video == key) { video = key; publish() }
                    }
                }
                if (l.audios.size > 1) {
                    Text(stringResource(R.string.audio_track), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp))
                    l.audios.forEach { (key, label) -> Choice(label, audio == key) { audio = key; publish() } }
                }
                l.subtitles.forEach { (key, label) ->
                    Row(Modifier.fillMaxWidth().selectable(subs == key) { subs = if (subs == key) null else key; publish() }, verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(subs == key, onCheckedChange = null)
                        Text(stringResource(R.string.subtitles_n, label))
                    }
                }
                if (l.live) {
                    OutlinedTextField(to, { to = it; publish() }, label = { Text(stringResource(R.string.record_for)) },
                        placeholder = { Text(stringResource(R.string.until_stopped)) }, supportingText = { Text(stringResource(R.string.record_for_help)) },
                        singleLine = true, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
                } else {
                Text(stringResource(R.string.part_of_video), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp))
                Row {
                    OutlinedTextField(from, { from = it; publish() }, label = { Text(stringResource(R.string.from_time)) }, placeholder = { Text("0:00") },
                        singleLine = true, modifier = Modifier.weight(1f))
                    Spacer(Modifier.width(8.dp))
                    OutlinedTextField(to, { to = it; publish() }, label = { Text(stringResource(R.string.to_time)) }, placeholder = { Text(stringResource(R.string.end)) },
                        singleLine = true, modifier = Modifier.weight(1f))
                }
                }
            }
        }
    }
}

@Composable
private fun Choice(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().selectable(selected, onClick = onClick).padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        RadioButton(selected, onClick = null)
        Spacer(Modifier.width(8.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium)
    }
}

/** "1:02:03", "12:30" or "95" seconds. */
fun parseTime(s: String): Double? {
    if (s.isBlank()) return null
    return s.trim().split(':').map { it.toDoubleOrNull() ?: return null }.fold(0.0) { acc, v -> acc * 60 + v }
}

private fun load(client: okhttp3.OkHttpClient, url: String, kind: String, headers: Map<String, String>): Loaded {
    val (text, finalUrl) = StreamDownload.text(client, url, headers)
    if (kind == Kind.DASH) {
        val m = DashParser.parse(text, finalUrl)
        return Loaded(
            videos = m.variants.filter { it.kind == Track.VIDEO },
            audios = m.variants.filter { it.kind == Track.AUDIO }.map { it.id!! to it.label },
            subtitles = m.variants.filter { it.kind == Track.SUBTITLES }.map { it.id!! to (it.language ?: it.name ?: it.id!!) },
            seconds = m.duration,
            live = m.live,
        )
    }
    if (!HlsParser.isMaster(text)) {
        val t = HlsParser.parseMedia(text, finalUrl)
        return Loaded(emptyList(), emptyList(), emptyList(), t.duration, t.live)
    }
    val master = HlsParser.parseMaster(text, finalUrl)
    // The length comes from one media playlist; every quality has the same length.
    val first = master.variants.firstOrNull()?.let { v ->
        runCatching { HlsParser.parseMedia(StreamDownload.text(client, v.url, headers).first, v.url) }.getOrNull()
    }
    return Loaded(
        live = first?.live == true,
        videos = master.variants,
        audios = master.renditions.filter { it.type == "AUDIO" && it.url != null }.map { it.url!! to listOfNotNull(it.name, it.language).distinct().joinToString(" · ") },
        subtitles = master.renditions.filter { it.type == "SUBTITLES" && it.url != null }.map { it.url!! to (it.name.ifBlank { it.language ?: "?" }) },
        seconds = first?.duration ?: 0.0,
    )
}
