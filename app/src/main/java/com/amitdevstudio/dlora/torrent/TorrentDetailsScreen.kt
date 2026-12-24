package com.amitdevstudio.dlora.torrent

import com.amitdevstudio.dlora.ui.rememberHaptics
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddLink
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DataUsage
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.LeadingIconTab
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.amitdevstudio.dlora.R
import com.amitdevstudio.dlora.app
import com.amitdevstudio.dlora.data.db.Status
import com.amitdevstudio.dlora.ui.main.icon
import com.amitdevstudio.dlora.ui.theme.tint
import com.amitdevstudio.dlora.util.Files
import com.amitdevstudio.dlora.util.Format
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.libtorrent4j.TorrentInfo

private data class LivePeer(val ip: String, val client: String, val down: Int, val up: Int, val progress: Float)
private data class Snapshot(
    val fileProgress: LongArray?,
    val peers: List<LivePeer>,
    val trackers: List<String>,
    val down: Int,
    val up: Int,
    val magnet: String?,
    val seeds: Int = 0,
    val peerCount: Int = 0,
    /** 0..1 while the files are being checked, else null. */
    val checking: Float? = null,
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun TorrentDetailsScreen(id: Long, onBack: () -> Unit) {
    val context = LocalContext.current
    val app = context.app
    val d by app.downloads.observe(id).collectAsStateWithLifecycle(null)
    val choice = TorrentChoice.decode(d?.extra)
    var info by remember { mutableStateOf<TorrentInfo?>(null) }
    var snap by remember { mutableStateOf<Snapshot?>(null) }
    var limitsDialog by remember { mutableStateOf(false) }
    var trackersDialog by remember { mutableStateOf(false) }
    val saveTorrent = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/x-bittorrent")) { uri ->
        val hash = choice?.hash ?: return@rememberLauncherForActivityResult
        uri ?: return@rememberLauncherForActivityResult
        runCatching {
            context.contentResolver.openOutputStream(uri)?.use { it.write(app.torrents.torrentFile(hash).readBytes()) }
        }.onSuccess { Files.toast(context, R.string.saved) }.onFailure { Files.toast(context, R.string.save_failed_short) }
    }

    LaunchedEffect(choice?.hash) {
        val hash = choice?.hash ?: return@LaunchedEffect
        info = withContext(Dispatchers.IO) { app.torrents.torrentFile(hash).takeIf { it.exists() }?.let { TorrentInfo(it) } }
        while (true) {
            snap = withContext(Dispatchers.IO) {
                app.torrents.handle(hash)?.let { h ->
                    val st = h.status()
                    Snapshot(
                        fileProgress = runCatching { h.fileProgress() }.getOrNull(),
                        peers = runCatching { h.peerInfo().map { LivePeer(it.ip(), it.client(), it.downSpeed(), it.upSpeed(), it.progress()) } }.getOrDefault(emptyList()),
                        trackers = runCatching { h.trackers().map { it.url() } }.getOrDefault(emptyList()),
                        down = st.downloadPayloadRate(), up = st.uploadPayloadRate(),
                        magnet = runCatching { h.makeMagnetUri() }.getOrNull(),
                        seeds = st.numSeeds(), peerCount = st.numPeers(),
                        checking = if (isChecking(st)) st.progress() else null,
                    )
                }
            }
            delay(1000)
        }
    }

    val current = d
    val hash0 = choice?.hash
    if (limitsDialog && current != null && hash0 != null) LimitsDialog(current.speedLimit / 1024, choice.uploadLimitKb, onDismiss = { limitsDialog = false }) { downKb, upKb ->
        app.downloads.update(current.copy(speedLimit = downKb * 1024L, extra = choice.copy(uploadLimitKb = upKb.toInt()).encode()))
        app.torrents.setLimits(hash0, (downKb * 1024).toInt(), (upKb * 1024).toInt())
        limitsDialog = false
    }
    if (trackersDialog && hash0 != null) TrackersDialog(onDismiss = { trackersDialog = false }) { urls ->
        app.torrents.addTrackers(hash0, urls)
        trackersDialog = false
    }

    var tab by remember { mutableStateOf(0) }
    var menu by remember { mutableStateOf(false) }
    val feel = rememberHaptics()
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(d?.fileName ?: stringResource(R.string.torrent_details), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(stringResource(R.string.torrent_details), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
                actions = {
                    val dl = d
                    if (dl != null) {
                        val running = dl.status == Status.RUNNING || dl.status == Status.QUEUED
                        IconButton(onClick = { feel.toggle(!running); if (running) app.downloads.pause(listOf(dl.id)) else app.downloads.resume(listOf(dl.id)) }) {
                            Icon(if (running) Icons.Default.Pause else Icons.Default.PlayArrow, stringResource(if (running) R.string.pause else R.string.resume))
                        }
                    }
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, stringResource(R.string.more)) }
                        val hash = choice?.hash
                        DropdownMenu(menu, { menu = false }) {
                            DropdownMenuItem(text = { Text(stringResource(R.string.copy_magnet)) }, leadingIcon = { Icon(Icons.Default.ContentCopy, null) }, onClick = {
                                menu = false
                                Files.copy(context, snap?.magnet ?: hash?.let { "magnet:?xt=urn:btih:$it" } ?: d?.url.orEmpty())
                            })
                            if (hash != null) {
                                DropdownMenuItem(text = { Text(stringResource(R.string.copy_hash)) }, leadingIcon = { Icon(Icons.Default.Fingerprint, null) },
                                    onClick = { menu = false; Files.copy(context, hash) })
                                DropdownMenuItem(text = { Text(stringResource(R.string.speed_limits)) }, leadingIcon = { Icon(Icons.Default.Speed, null) },
                                    onClick = { menu = false; limitsDialog = true })
                                DropdownMenuItem(text = { Text(stringResource(R.string.add_trackers)) }, leadingIcon = { Icon(Icons.Default.AddLink, null) },
                                    onClick = { menu = false; trackersDialog = true })
                                if (app.torrents.torrentFile(hash).exists()) DropdownMenuItem(text = { Text(stringResource(R.string.save_torrent)) },
                                    leadingIcon = { Icon(Icons.Default.Save, null) },
                                    onClick = { menu = false; saveTorrent.launch("${d?.fileName?.ifBlank { hash } ?: hash}.torrent") })
                                if (snap != null) {
                                    DropdownMenuItem(text = { Text(stringResource(R.string.force_recheck)) }, leadingIcon = { Icon(Icons.Default.Verified, null) },
                                        onClick = { menu = false; app.torrents.handle(hash)?.forceRecheck() })
                                    DropdownMenuItem(text = { Text(stringResource(R.string.reannounce)) }, leadingIcon = { Icon(Icons.Default.Campaign, null) },
                                        onClick = { menu = false; app.torrents.handle(hash)?.forceReannounce() })
                                }
                            }
                        }
                    }
                },
            )
        },
    ) { pad ->
        val dl = d ?: return@Scaffold
        val s = snap
        val i = info
        val torrentTint = com.amitdevstudio.dlora.util.Category.TORRENT.tint()
        Column(Modifier.padding(pad).fillMaxSize()) {
            // Header: a progress ring and the numbers that matter.
            Row(
                Modifier.padding(horizontal = 12.dp, vertical = 8.dp).fillMaxWidth().clip(RoundedCornerShape(26.dp))
                    .background(Brush.linearGradient(listOf(torrentTint.copy(alpha = 0.22f), MaterialTheme.colorScheme.primaryContainer)))
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val p by animateFloatAsState(dl.progress ?: 0f, tween(600), label = "p")
                Box(Modifier.size(92.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(progress = { p }, modifier = Modifier.fillMaxSize(), color = torrentTint, strokeWidth = 8.dp,
                        trackColor = torrentTint.copy(alpha = 0.18f), gapSize = 0.dp)
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("${((dl.progress ?: 0f) * 100).toInt()}%", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        val checkingNow = snap?.checking
                        Text(if (checkingNow != null) stringResource(R.string.torrent_checking, (checkingNow * 100).toInt()) else statusText(dl.status),
                            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Stat(Icons.Default.Download, Format.speed((s?.down ?: 0).toLong()), stringResource(R.string.stat_down), torrentTint, Modifier.weight(1f))
                        Stat(Icons.Default.Upload, Format.speed((s?.up ?: 0).toLong()), stringResource(R.string.stat_up), MaterialTheme.colorScheme.tertiary, Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Stat(Icons.Default.Group, "${s?.peerCount ?: 0} · ${s?.seeds ?: 0}", stringResource(R.string.stat_peers_seeds), MaterialTheme.colorScheme.primary, Modifier.weight(1f))
                        Stat(Icons.Default.DataUsage, Format.size(dl.total), "${Format.size(dl.received)} ${stringResource(R.string.stat_done)}", MaterialTheme.colorScheme.secondary, Modifier.weight(1f))
                    }
                }
            }
            val tabs = listOf(
                Triple(R.string.info, Icons.Default.Info, null),
                Triple(R.string.files, Icons.Default.Folder, i?.numFiles()),
                Triple(R.string.peers, Icons.Default.Group, s?.peers?.size),
                Triple(R.string.trackers, Icons.Default.Campaign, s?.trackers?.size),
            )
            PrimaryScrollableTabRow(selectedTabIndex = tab, edgePadding = 8.dp) {
                tabs.forEachIndexed { index, (label, icon, n) ->
                    LeadingIconTab(selected = tab == index, onClick = { if (tab != index) feel.segment(); tab = index }, icon = { Icon(icon, null, Modifier.size(18.dp)) },
                        text = { Text(if (n != null && n > 0) "${stringResource(label)}  $n" else stringResource(label)) })
                }
            }
            AnimatedContent(targetState = tab, label = "tab", transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(120)) }) { t ->
                val statusLabel = statusText(dl.status)
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    when (t) {
                        0 -> {
                            val rows = listOfNotNull(
                                Triple(Icons.Default.Info, R.string.info_status, statusLabel),
                                Triple(Icons.Default.DataUsage, R.string.size, "${Format.size(dl.received)} / ${Format.size(dl.total)}"),
                                i?.let { Triple(Icons.Default.Folder, R.string.files, it.numFiles().toString()) },
                                Triple(Icons.Default.FolderOpen, R.string.info_folder, dl.dir),
                                choice?.hash?.let { Triple(Icons.Default.Fingerprint, R.string.info_hash, it) },
                                Triple(Icons.Default.Event, R.string.info_added, Format.date(dl.createdAt)),
                                i?.let { Triple(Icons.Default.GridView, R.string.info_pieces, "${it.numPieces()} × ${Format.size(it.pieceLength().toLong())}") },
                            )
                            items(rows) { (icon, label, value) -> InfoRow(icon, stringResource(label), value) }
                        }
                        1 -> if (i != null) {
                            val fs = i.files()
                            items((0 until fs.numFiles()).toList()) { idx ->
                                val size = fs.fileSize(idx)
                                val done = s?.fileProgress?.getOrNull(idx)
                                val wanted = choice?.files == null || idx in choice.files
                                val file = File(dl.dir, fs.filePath(idx))
                                val cat = com.amitdevstudio.dlora.util.Category.of(fs.fileName(idx), null)
                                val tint = cat.tint()
                                Row(
                                    Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(MaterialTheme.colorScheme.surfaceContainerLow)
                                        .clickable(enabled = file.exists()) { Files.open(context, file) }.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(tint.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                                        Icon(cat.icon(), null, Modifier.size(22.dp), tint = tint)
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(fs.fileName(idx), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis,
                                            color = if (wanted) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline)
                                        Spacer(Modifier.height(6.dp))
                                        val fp = if (size > 0 && done != null) done.toFloat() / size else 0f
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            LinearProgressIndicator(progress = { fp }, modifier = Modifier.weight(1f).height(5.dp).clip(RoundedCornerShape(3.dp)),
                                                color = tint, trackColor = tint.copy(alpha = 0.15f), drawStopIndicator = {})
                                            Spacer(Modifier.width(8.dp))
                                            Text(if (wanted) "${(fp * 100).toInt()}% · ${Format.size(size)}" else stringResource(R.string.skipped),
                                                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                        }
                        2 -> {
                            val peers = s?.peers.orEmpty()
                            if (peers.isEmpty()) item { Empty(stringResource(R.string.no_peers_yet)) }
                            items(peers) { p ->
                                // "tcp://1.2.3.4:6881" reads as 1.2.3.4 with the port small, like other torrent apps.
                                val address = p.ip.substringAfter("://")
                                val host = address.substringBeforeLast(':')
                                Row(
                                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceContainerLow).padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Box(Modifier.size(34.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                                        Icon(Icons.Default.Person, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(host, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(p.client.ifBlank { stringResource(R.string.unknown_client) } + " · ${(p.progress * 100).toInt()}%",
                                            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text("↓ ${Format.speed(p.down.toLong())}", style = MaterialTheme.typography.labelMedium, color = torrentTint)
                                        Text("↑ ${Format.speed(p.up.toLong())}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.tertiary)
                                    }
                                }
                            }
                        }
                        else -> {
                            val trackers = s?.trackers.orEmpty()
                            if (trackers.isEmpty()) item { Empty(stringResource(R.string.not_running)) }
                            items(trackers) { url ->
                                Row(
                                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceContainerLow).padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(Icons.Default.Campaign, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(url.substringAfter("://").substringBefore('/').substringBefore(':'), style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                                        Text(url, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun statusText(status: Int) = stringResource(when (status) {
    Status.RUNNING -> R.string.st_running
    Status.DONE -> R.string.st_done
    Status.PAUSED -> R.string.st_paused
    Status.FAILED -> R.string.st_failed
    Status.WAITING -> R.string.st_waiting
    else -> R.string.st_queued
})

@Composable
private fun Stat(icon: ImageVector, value: String, label: String, tint: Color, modifier: Modifier) {
    Row(modifier.clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surface.copy(alpha = 0.6f)).padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(18.dp), tint = tint)
        Spacer(Modifier.width(6.dp))
        Column {
            Text(value, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun InfoRow(icon: ImageVector, label: String, value: String) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceContainerLow).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(14.dp))
        Column {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.bodyMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun Empty(text: String) = Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier = Modifier.fillMaxWidth().padding(24.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)

@Composable
private fun Header(text: String) {
    Text(text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 8.dp, top = 20.dp, bottom = 6.dp))
}

/** Download and upload limits for one torrent, in KB/s (0 = no limit). */
@Composable
private fun LimitsDialog(downKb: Long, upKb: Int, onDismiss: () -> Unit, onSave: (down: Long, up: Long) -> Unit) {
    var down by remember { mutableStateOf(if (downKb > 0) downKb.toString() else "") }
    var up by remember { mutableStateOf(if (upKb > 0) upKb.toString() else "") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.speed_limits)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(down, { down = it.filter(Char::isDigit) }, label = { Text(stringResource(R.string.download_limit_kb)) },
                    placeholder = { Text(stringResource(R.string.no_limit)) }, singleLine = true)
                OutlinedTextField(up, { up = it.filter(Char::isDigit) }, label = { Text(stringResource(R.string.upload_limit_kb)) },
                    placeholder = { Text(stringResource(R.string.no_limit)) }, singleLine = true)
            }
        },
        confirmButton = { TextButton(onClick = { onSave(down.toLongOrNull() ?: 0, up.toLongOrNull() ?: 0) }) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun TrackersDialog(onDismiss: () -> Unit, onAdd: (List<String>) -> Unit) {
    var text by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.add_trackers)) },
        text = {
            OutlinedTextField(text, { text = it }, placeholder = { Text("udp://tracker.example.org:1337/announce") }, minLines = 3,
                supportingText = { Text(stringResource(R.string.one_per_line)) })
        },
        confirmButton = { TextButton(enabled = text.contains("://"), onClick = { onAdd(text.lines()) }) { Text(stringResource(R.string.add_trackers_button)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

