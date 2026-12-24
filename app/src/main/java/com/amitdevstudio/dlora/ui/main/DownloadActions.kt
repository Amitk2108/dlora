package com.amitdevstudio.dlora.ui.main

import androidx.compose.material.icons.filled.ViewList
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Subtitles
import com.amitdevstudio.dlora.ui.rememberHaptics
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Merge
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.amitdevstudio.dlora.R
import com.amitdevstudio.dlora.app
import com.amitdevstudio.dlora.web.WebActivity
import com.amitdevstudio.dlora.data.db.Download
import com.amitdevstudio.dlora.data.db.Kind
import com.amitdevstudio.dlora.data.db.Status
import com.amitdevstudio.dlora.engine.Checksums
import com.amitdevstudio.dlora.engine.FileNames
import com.amitdevstudio.dlora.player.PlayerActivity
import com.amitdevstudio.dlora.stream.StreamChoice
import com.amitdevstudio.dlora.stream.hexKey
import com.amitdevstudio.dlora.util.Category
import com.amitdevstudio.dlora.util.Files
import com.amitdevstudio.dlora.util.Format
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Hook for other features to add actions (torrent details, open referer page in the browser...). */
var extraDownloadActions: (Download, () -> Unit) -> List<Pair<Int, () -> Unit>> = { _, _ -> emptyList() }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun DownloadActions(d: Download, onDismiss: () -> Unit, onDelete: () -> Unit, onDetails: () -> Unit = {}) {
    val context = LocalContext.current
    val m = context.app.downloads
    var properties by remember { mutableStateOf(false) }
    var refresh by remember { mutableStateOf(false) }
    var keyDialog by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    var merging by remember { mutableStateOf(false) }
    var readding by remember { mutableStateOf(false) }
    var qr by remember { mutableStateOf(false) }
    var subtitles by remember { mutableStateOf(false) }
    var queuePick by remember { mutableStateOf(false) }
    val feel = rememberHaptics()
    val scope = rememberCoroutineScope()
    val moveTo = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree()) { uri ->
        val path = uri?.let { com.amitdevstudio.dlora.ui.settings.treeToPath(it) } ?: return@rememberLauncherForActivityResult
        scope.launch {
            val ok = m.moveTo(d.id, path)
            Files.toast(context, if (ok) R.string.moved else R.string.move_failed)
            onDismiss()
        }
    }
    val file = File(d.dir, d.fileName)

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.navigationBarsPadding().verticalScroll(rememberScrollState())) {
            val cat = Category.of(d.fileName, d.mime)
            Row(Modifier.padding(horizontal = 24.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(52.dp).clip(MaterialShapes.Cookie9Sided.toShape()).background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) { Icon(cat.icon(), null, tint = MaterialTheme.colorScheme.onPrimaryContainer) }
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text(d.title(), style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text("${Format.size(d.received)} / ${Format.size(d.total)}", style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            fun act(block: () -> Unit) = { feel.confirm(); block(); onDismiss() }
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                when (d.status) {
                    Status.DONE -> {
                        Tile(Icons.AutoMirrored.Filled.OpenInNew, R.string.open, act { Files.open(context, file, d.mime) })
                        Tile(Icons.Default.Share, R.string.share, act { Files.share(context, listOf(file)) })
                    }
                    Status.RUNNING, Status.QUEUED -> Tile(Icons.Default.Pause, R.string.pause, act { m.pause(listOf(d.id)) })
                    else -> Tile(Icons.Default.PlayArrow, if (d.status == Status.FAILED) R.string.retry else R.string.resume, act { m.resume(listOf(d.id)) })
                }
                Tile(Icons.Default.ContentCopy, R.string.copy_link, act { Files.copy(context, d.url) })
                Tile(Icons.Default.Delete, R.string.delete, onDelete)
            }
            // The facts shown when you tap a download.
            InfoLines(d)
            Spacer(Modifier.height(4.dp))
            Section(R.string.sec_file)
            Action(if (d.kind == Kind.TORRENT) com.amitdevstudio.dlora.ui.DloraIcons.Magnet else Icons.Default.Insights,
                if (d.kind == Kind.TORRENT) R.string.torrent_details else R.string.download_details, act(onDetails))
            // Unfinished files play only as far as their start is downloaded (the first part fills from the beginning).
            if ((cat == Category.VIDEO || cat == Category.AUDIO) && (d.status == Status.DONE || (d.kind == Kind.HTTP && d.received > 0))) {
                val done = d.status == Status.DONE
                Action(Icons.Default.PlayCircle, if (done) R.string.play else R.string.play_while_downloading, act {
                    PlayerActivity.play(context, Uri.fromFile(if (done) file else File(d.dir, d.fileName + FileNames.PART)))
                })
            }
            if (d.kind != Kind.TORRENT) Action(Icons.Default.FolderOpen, R.string.open_folder, act { if (!Files.openFolder(context, file.parentFile ?: file)) Files.toast(context, R.string.no_app_to_open) })
            if (d.status == Status.DONE) {
                Action(Icons.Default.Edit, R.string.rename) { renaming = true }
                Action(Icons.AutoMirrored.Filled.DriveFileMove, R.string.move_to_folder) { moveTo.launch(null) }
                if (d.kind != Kind.TORRENT && cat == Category.VIDEO) Action(Icons.Default.Merge, R.string.merge_audio) { merging = true }
                if (cat == Category.VIDEO && file.isFile) Action(Icons.Default.Subtitles, R.string.find_subtitles) { subtitles = true }
            }
            Section(R.string.sec_download)
            if (d.status == Status.QUEUED || d.status == Status.WAITING || d.status == Status.PAUSED) {
                Action(Icons.Default.Bolt, R.string.force_start, act { m.forceStart(d.id) })
            }
            if (d.status != Status.DONE && d.kind == Kind.HTTP) {
                Action(Icons.Default.Tune, R.string.edit_download) { editing = true }
                Action(Icons.Default.Refresh, R.string.refresh_link) { refresh = true }
                d.referer?.let { page -> Action(Icons.Default.Public, R.string.refresh_in_browser, act { WebActivity.open(context, page, refreshId = d.id) }) }
            }
            if (d.status != Status.DONE && d.kind == Kind.HLS) Action(Icons.Default.Key, R.string.decryption_key) { keyDialog = true }
            extraDownloadActions(d, onDismiss).forEach { (label, run) -> Action(Icons.Default.Link, label, act(run)) }
            if (d.status != Status.DONE) {
                Action(Icons.Default.Schedule, if (d.scheduled) R.string.unschedule else R.string.schedule, act {
                    m.update(d.copy(scheduled = !d.scheduled, status = if (d.status == Status.RUNNING) d.status else Status.WAITING))
                    m.schedule()
                })
            }
            Action(Icons.Default.RestartAlt, R.string.redownload, act { m.restart(listOf(d.id)) })
            if (d.kind == Kind.HTTP) Action(Icons.Default.Tune, R.string.redownload_options) { readding = true }
            Section(R.string.sec_link)
            Action(Icons.Default.ContentCopy, R.string.copy_name_link, act { Files.copy(context, d.title() + "\n" + d.url) })
            Action(Icons.Default.Share, R.string.share_link, act { Files.shareText(context, d.url) })
            if (!d.url.startsWith("content:") && !d.url.startsWith("file:")) Action(Icons.Default.QrCode2, R.string.show_qr) { qr = true }
            Section(R.string.sec_order)
            Action(Icons.Default.ArrowUpward, R.string.move_up, act { m.move(d.id, up = true) })
            Action(Icons.Default.ArrowDownward, R.string.move_down, act { m.move(d.id, up = false) })
            if (d.status != com.amitdevstudio.dlora.data.db.Status.DONE && m.queues.all().isNotEmpty()) Action(Icons.Default.ViewList, R.string.move_to_queue) { queuePick = true }
            Action(Icons.Default.Info, R.string.properties) { properties = true }
            Spacer(Modifier.height(12.dp))
        }
    }
    if (properties) PropertiesDialog(d) { properties = false }
    // "Redownload with additional options": the add screen again, filled in with this download's link and settings.
    if (readding) com.amitdevstudio.dlora.ui.add.AddDownloadDialog(
        com.amitdevstudio.dlora.ui.add.AddRequest(d.url, fileName = d.fileName, referer = d.referer,
            headers = d.headers.lines().mapNotNull { l -> l.indexOf(':').takeIf { it > 0 }?.let { l.substring(0, it).trim() to l.substring(it + 1).trim() } }.toMap()),
        onDismiss = { readding = false; onDismiss() },
    ) { readding = false; onDismiss() }
    if (merging) MergeAudioDialog(d, onDismiss = { merging = false; onDismiss() })
    if (qr) com.amitdevstudio.dlora.ui.QrDialog(d.url) { qr = false; onDismiss() }
    if (subtitles) com.amitdevstudio.dlora.player.SubtitleSheet(file) { subtitles = false; onDismiss() }
    if (queuePick) MoveToQueueDialog(d.queue, onDismiss = { queuePick = false; onDismiss() }) { q -> m.setQueue(listOf(d.id), q); queuePick = false; onDismiss() }
    if (renaming) RenameDialog(d.fileName, onDismiss = { renaming = false }) { name ->
        scope.launch {
            if (!m.rename(d.id, name)) Files.toast(context, R.string.rename_failed)
            renaming = false
            onDismiss()
        }
    }
    if (editing) EditDialog(d, onDismiss = { editing = false }) { changed ->
        m.edit(changed)
        editing = false
        onDismiss()
    }
    if (keyDialog) KeyDialog(StreamChoice.decode(d.extra).key.orEmpty(), onDismiss = { keyDialog = false }) { key ->
        m.update(d.copy(extra = StreamChoice.decode(d.extra).copy(key = key.ifBlank { null }).encode(), error = null))
        if (d.status == Status.FAILED) m.resume(listOf(d.id))
        keyDialog = false
        onDismiss()
    }
    if (refresh) RefreshLinkDialog(d, onDismiss = { refresh = false }) { url ->
        refresh = false
        scope.launch {
            val problem = m.refreshLink(d.id, url).await()
            android.widget.Toast.makeText(context, problem ?: context.getString(R.string.link_refreshed), android.widget.Toast.LENGTH_LONG).show()
            onDismiss()
        }
    }
}

@Composable
private fun RowScope.Tile(icon: ImageVector, label: Int, onClick: () -> Unit) {
    Column(
        Modifier.weight(1f).clip(MaterialTheme.shapes.large).background(MaterialTheme.colorScheme.secondaryContainer)
            .clickable(onClick = onClick).padding(vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
        Spacer(Modifier.height(6.dp))
        Text(stringResource(label), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSecondaryContainer, maxLines = 1)
    }
}

@Composable
private fun Action(icon: ImageVector, label: Int, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 24.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(20.dp))
        Text(stringResource(label), style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun RenameDialog(current: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var name by remember { mutableStateOf(current) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.rename)) },
        text = { OutlinedTextField(name, { name = it }, singleLine = true, label = { Text(stringResource(R.string.file_name)) }) },
        confirmButton = { TextButton(enabled = name.isNotBlank() && name != current, onClick = { onSave(name.trim()) }) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun EditDialog(d: Download, onDismiss: () -> Unit, onSave: (Download) -> Unit) {
    val headers = remember { com.amitdevstudio.dlora.data.db.parseHeaders(d.headers) }
    var parts by remember { mutableStateOf(if (d.maxParts > 0) d.maxParts else 8) }
    var speed by remember { mutableStateOf(if (d.speedLimit > 0) (d.speedLimit / 1024).toString() else "") }
    var referer by remember { mutableStateOf(headers["Referer"] ?: d.referer.orEmpty()) }
    var cookie by remember { mutableStateOf(headers["Cookie"].orEmpty()) }
    var ua by remember { mutableStateOf(headers["User-Agent"].orEmpty()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.edit_download)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.parts_n, parts))
                androidx.compose.material3.Slider(value = parts.toFloat(), onValueChange = { parts = Math.round(it) }, valueRange = 1f..32f)
                OutlinedTextField(speed, { speed = it.filter(Char::isDigit) }, singleLine = true, label = { Text(stringResource(R.string.speed_limit_kb)) })
                OutlinedTextField(referer, { referer = it }, singleLine = true, label = { Text(stringResource(R.string.referer)) })
                OutlinedTextField(cookie, { cookie = it }, maxLines = 3, label = { Text(stringResource(R.string.cookie)) })
                OutlinedTextField(ua, { ua = it }, singleLine = true, label = { Text(stringResource(R.string.user_agent)) })
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val h = headers.toMutableMap().apply {
                    fun put2(k: String, v: String) { if (v.isBlank()) remove(k) else put(k, v.trim()) }
                    put2("Referer", referer); put2("Cookie", cookie); put2("User-Agent", ua)
                }
                onSave(d.copy(maxParts = parts, speedLimit = (speed.toLongOrNull() ?: 0) * 1024, headers = com.amitdevstudio.dlora.data.db.formatHeaders(h),
                    referer = referer.ifBlank { null }))
            }) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
fun DeleteDialog(count: Int, name: String? = null, onDismiss: () -> Unit, onConfirm: (withFiles: Boolean) -> Unit) {
    var withFiles by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.Delete, null) },
        title = { Text(if (count == 1 && name != null) stringResource(R.string.remove_one, name) else pluralStringResource(R.plurals.remove_n, count, count)) },
        text = {
            Row(Modifier.clip(MaterialTheme.shapes.medium).clickable { withFiles = !withFiles }.padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Checkbox(withFiles, onCheckedChange = { withFiles = it })
                Text(pluralStringResource(R.plurals.delete_files_too, count))
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(withFiles) }) { Text(stringResource(R.string.remove), color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun KeyDialog(current: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var key by remember { mutableStateOf(current) }
    val valid = key.isBlank() || hexKey(key) != null
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.decryption_key)) },
        text = {
            Column {
                Text(stringResource(R.string.decryption_key_help), style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(key, { key = it }, placeholder = { Text("0x0123456789abcdef0123456789abcdef") }, singleLine = true,
                    isError = !valid, supportingText = { if (!valid) Text(stringResource(R.string.decryption_key_invalid)) })
            }
        },
        confirmButton = { TextButton(enabled = valid, onClick = { onSave(key.trim()) }) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun RefreshLinkDialog(d: Download, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var url by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.refresh_link)) },
        text = {
            Column {
                Text(stringResource(R.string.refresh_link_help), style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(url, { url = it }, label = { Text(stringResource(R.string.new_link)) }, singleLine = true)
            }
        },
        confirmButton = { TextButton(enabled = url.startsWith("http"), onClick = { onSave(url.trim()) }) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
fun PropertiesDialog(d: Download, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var hash by remember { mutableStateOf<String?>(null) }
    val file = File(d.dir, d.fileName)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.properties)) },
        text = {
            SelectionContainer {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Prop(R.string.p_name, d.fileName)
                    Prop(R.string.p_folder, d.dir)
                    Prop(R.string.p_link, d.url)
                    if (d.finalUrl != null && d.finalUrl != d.url) Prop(R.string.p_final_link, d.finalUrl)
                    Prop(R.string.p_size, "${Format.size(d.received)} / ${Format.size(d.total)}")
                    Prop(R.string.p_type, d.mime ?: "?")
                    Prop(R.string.p_resumable, stringResource(if (d.resumable) R.string.yes else R.string.no))
                    Prop(R.string.p_added, Format.date(d.createdAt))
                    d.finishedAt?.let { Prop(R.string.p_finished, Format.date(it)) }
                    d.checksum?.let { Prop(R.string.p_checksum_expected, it) }
                    d.error?.let { Prop(R.string.p_error, it) }
                    hash?.let { Prop(R.string.p_checksum, it) }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) } },
        dismissButton = {
            if (d.status == Status.DONE && file.exists()) Row {
                listOf("MD5", "SHA-256").forEach { alg ->
                    TextButton(onClick = {
                        hash = context.getString(R.string.working)
                        scope.launch { hash = "$alg: " + withContext(Dispatchers.IO) { Checksums.hex(file, alg) } }
                    }) { Text(alg) }
                }
            }
        },
    )
}

@Composable
private fun Prop(label: Int, value: String) {
    Column(Modifier.padding(vertical = 4.dp)) {
        Text(stringResource(label), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}

/**
 * Joins this finished video with a finished audio file (sites often serve them apart) into a new MP4, copying the
 * streams without re-encoding. The new file is added to the list; the two originals stay.
 */
@Composable
private fun MergeAudioDialog(video: Download, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val m = context.app.downloads
    val scope = rememberCoroutineScope()
    var audios by remember { mutableStateOf<List<Download>>(emptyList()) }
    var working by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        audios = m.all().filter { it.id != video.id && it.status == Status.DONE && Category.of(it.fileName, it.mime) == Category.AUDIO }
    }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = { if (!working) onDismiss() },
        title = { Text(stringResource(R.string.merge_audio)) },
        text = {
            Column {
                Text(stringResource(if (audios.isEmpty()) R.string.merge_no_audio else R.string.merge_pick_audio), style = MaterialTheme.typography.bodyMedium)
                if (working) androidx.compose.material3.LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 12.dp))
                else audios.forEach { a ->
                    Text(a.fileName, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth().clickable {
                        working = true
                        scope.launch {
                            val out = File(context.cacheDir, "merge-${System.currentTimeMillis()}.mp4")
                            val v = File(video.dir, video.fileName)
                            val audio = File(a.dir, a.fileName)
                            // Copy the audio as it is when the MP4 can hold it, otherwise convert it.
                            val error = com.amitdevstudio.dlora.stream.Muxer.toMp4(context, v, audio, out)
                                ?.let { first -> com.amitdevstudio.dlora.stream.Muxer.toMp4(context, v, audio, out, copyAudio = false)?.also { android.util.Log.w("Dlora", "merge: $first / $it") } }
                            if (error == null) {
                                val name = video.fileName.substringBeforeLast('.') + " (merged).mp4"
                                runCatching { m.addFinished(out, name, "video/mp4", video.referer) }
                                Files.toast(context, R.string.merge_done)
                            } else {
                                android.widget.Toast.makeText(context, context.getString(R.string.merge_failed, error), android.widget.Toast.LENGTH_LONG).show()
                            }
                            onDismiss()
                        }
                    }.padding(vertical = 12.dp))
                }
            }
        },
        confirmButton = { androidx.compose.material3.TextButton(enabled = !working, onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun Section(label: Int) = Text(stringResource(label), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary,
    modifier = Modifier.padding(start = 24.dp, top = 14.dp, bottom = 2.dp))

/** Status, saved-in folder, link and referer, each on one line; long-press nothing, it is for reading. */
@Composable
private fun InfoLines(d: Download) {
    val lines = listOfNotNull(
        stringResource(R.string.info_status) to when (d.status) {
            Status.DONE -> stringResource(R.string.st_done)
            Status.RUNNING -> stringResource(R.string.st_running)
            Status.PAUSED -> stringResource(R.string.st_paused)
            Status.FAILED -> d.error ?: stringResource(R.string.st_failed)
            Status.WAITING -> stringResource(if (d.scheduled) R.string.st_scheduled else R.string.st_waiting)
            else -> stringResource(R.string.st_queued)
        },
        stringResource(R.string.info_folder) to d.dir,
        stringResource(R.string.info_link) to d.url,
        d.referer?.let { stringResource(R.string.referer) to it },
    )
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 4.dp)) {
        lines.forEach { (k, v) ->
            Row(Modifier.padding(vertical = 2.dp)) {
                Text(k, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(84.dp))
                Text(v, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
