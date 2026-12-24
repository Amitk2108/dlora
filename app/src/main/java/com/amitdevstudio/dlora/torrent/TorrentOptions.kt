package com.amitdevstudio.dlora.torrent

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.amitdevstudio.dlora.R
import com.amitdevstudio.dlora.app
import com.amitdevstudio.dlora.util.Format
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.libtorrent4j.TorrentInfo

/** The torrent's name, chosen files and their total size, for the add screen. */
data class TorrentPick(val choice: TorrentChoice, val name: String, val size: Long)

fun isTorrentLink(url: String, mime: String?): Boolean {
    val path = url.substringBefore('?').lowercase()
    return url.startsWith("magnet:", true) || path.endsWith(".torrent") || mime?.contains("bittorrent", true) == true
}

private class FileRow(val index: Int, val path: String, val size: Long)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun TorrentOptions(source: String, headers: Map<String, String>, onChange: (TorrentPick?) -> Unit) {
    val context = LocalContext.current
    val engine = context.app.torrents
    var info by remember(source) { mutableStateOf<TorrentInfo?>(null) }
    var error by remember(source) { mutableStateOf<String?>(null) }
    var files by remember(source) { mutableStateOf(emptyList<FileRow>()) }
    var picked by remember(source) { mutableStateOf(emptySet<Int>()) }
    var sequential by remember(source) { mutableStateOf(false) }
    var filter by remember(source) { mutableStateOf("") }

    fun publish() {
        val i = info ?: return onChange(null)
        val chosen = if (picked.size == files.size) null else picked.sorted()
        onChange(TorrentPick(TorrentChoice(i.infoHash().toHex(), chosen, sequential), i.name(), files.filter { it.index in picked }.sumOf { it.size }))
    }

    LaunchedEffect(source) {
        runCatching { withContext(Dispatchers.IO) { engine.keep(engine.metadata(source, headers)) } }
            .onSuccess { i ->
                val fs = i.files()
                files = (0 until fs.numFiles()).map { FileRow(it, fs.filePath(it), fs.fileSize(it)) }
                picked = files.map { it.index }.toSet()
                info = i
                publish()
            }
            .onFailure { error = it.message ?: it.javaClass.simpleName }
    }

    Column(Modifier.fillMaxWidth()) {
        Spacer(Modifier.height(8.dp))
        Text(stringResource(R.string.torrent), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
        val i = info
        when {
            error != null -> Text(error!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            i == null -> Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 8.dp)) {
                LoadingIndicator(Modifier.size(36.dp))
                Spacer(Modifier.width(12.dp))
                Text(stringResource(if (source.startsWith("magnet:", true)) R.string.finding_peers else R.string.reading_torrent),
                    style = MaterialTheme.typography.bodyMedium)
            }
            else -> {
                Text(i.name(), style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(
                    pluralStringResource(R.plurals.torrent_summary, files.size, files.size, Format.size(files.filter { it.index in picked }.sumOf { it.size })),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (files.size > 1) {
                    // Long lists (a season, an album): type part of a name ("mkv", "S01") to see just those files;
                    // "Select all" then picks or drops only what is shown.
                    val shown = filter.trim().let { f -> if (f.isEmpty()) files else files.filter { it.path.contains(f, ignoreCase = true) } }
                    if (files.size > 5) OutlinedTextField(
                        filter, { filter = it }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                        placeholder = { Text(stringResource(R.string.filter_files)) }, leadingIcon = { Icon(Icons.Default.Search, null) },
                    )
                    val allShown = shown.isNotEmpty() && shown.all { it.index in picked }
                    Row(Modifier.fillMaxWidth().toggleable(allShown) { all ->
                        val ids = shown.map { it.index }.toSet()
                        picked = if (all) picked + ids else picked - ids; publish()
                    }, verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(allShown, onCheckedChange = null)
                        Text(stringResource(R.string.select_all), style = MaterialTheme.typography.labelLarge)
                    }
                    LazyColumn(Modifier.heightIn(max = 260.dp)) {
                        items(shown, key = { it.index }) { f ->
                            Row(Modifier.fillMaxWidth().toggleable(f.index in picked) { on ->
                                picked = if (on) picked + f.index else picked - f.index; publish()
                            }.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(f.index in picked, onCheckedChange = null)
                                Column(Modifier.weight(1f)) {
                                    Text(f.path.substringAfterLast('/'), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(Format.size(f.size), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().toggleable(sequential) { sequential = it; publish() }.padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.sequential), style = MaterialTheme.typography.bodyLarge)
                        Text(stringResource(R.string.sequential_sum), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(sequential, onCheckedChange = null)
                }
            }
        }
    }
}
