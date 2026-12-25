package com.amitdevstudio.dlora.ui.add

import androidx.compose.material.icons.filled.ViewList
import androidx.compose.material.icons.filled.PlayArrow
import com.amitdevstudio.dlora.ui.rememberHaptics
import com.amitdevstudio.dlora.ui.main.icon
import com.amitdevstudio.dlora.ui.theme.tint
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.SdStorage
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.DataUsage
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Close
import android.util.Base64
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.amitdevstudio.dlora.R
import com.amitdevstudio.dlora.app
import com.amitdevstudio.dlora.web.WebActivity
import com.amitdevstudio.dlora.data.db.Download
import com.amitdevstudio.dlora.data.db.Kind
import com.amitdevstudio.dlora.download.NewDownload
import com.amitdevstudio.dlora.engine.Checksums
import com.amitdevstudio.dlora.engine.FileNames
import com.amitdevstudio.dlora.engine.Probe
import com.amitdevstudio.dlora.engine.ProbeResult
import com.amitdevstudio.dlora.stream.StreamChoice
import com.amitdevstudio.dlora.stream.StreamOptions
import com.amitdevstudio.dlora.stream.StreamRunner
import com.amitdevstudio.dlora.stream.streamFileName
import com.amitdevstudio.dlora.torrent.TorrentOptions
import com.amitdevstudio.dlora.torrent.TorrentPick
import com.amitdevstudio.dlora.torrent.isTorrentLink
import com.amitdevstudio.dlora.util.Category
import com.amitdevstudio.dlora.util.Files
import com.amitdevstudio.dlora.util.Format
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Expands the single * in [pattern] over a number range (1..20, padded to the same width) or a letter range (a..z). */
fun expandWildcard(pattern: String, from: String, to: String, pad: Boolean, digits: Int = 0): List<String> {
    val a = from.trim()
    val b = to.trim()
    val nums = a.toIntOrNull()?.let { x -> b.toIntOrNull()?.let { y -> x to y } }
    val values: List<String> = when {
        nums != null && nums.second - nums.first in 0..9999 -> (nums.first..nums.second).map { n ->
            when {
                digits > 0 -> n.toString().padStart(digits, '0')
                pad -> n.toString().padStart(maxOf(a.length, b.length), '0')
                else -> n.toString()
            }
        }
        a.length == 1 && b.length == 1 && a[0].isLetter() && b[0].isLetter() && b[0] >= a[0] -> (a[0]..b[0]).map { it.toString() }
        else -> return emptyList()
    }
    return values.map { pattern.replaceFirst("*", it) }
}

/** What opened the add screen: typed by the user, shared by another app, or caught by the browser. */
data class AddRequest(
    val text: String = "",
    val fileName: String? = null,
    val headers: Map<String, String> = emptyMap(),
    val referer: String? = null,
    /** Title of the page the link came from, offered as the file name. */
    val pageTitle: String? = null,
    /** [fileName] is only what the browser made of the link: the server's own name (from the check) may replace it. */
    val nameIsGuess: Boolean = false,
    /** A login the user already typed in the browser for this host (fills the login fields; not remembered unless asked). */
    val login: Pair<String, String>? = null,
)

/**
 * Extra handling for special links (streams, torrents). Returns true when it took the link over:
 * e.g. the HLS feature shows its quality picker instead of this screen.
 */
var specialLinkHandler: ((url: String, probe: ProbeResult?, request: AddRequest, close: () -> Unit) -> Boolean)? = null

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun AddDownloadDialog(request: AddRequest, onDismiss: () -> Unit, onAdded: (Int) -> Unit) {
    val context = LocalContext.current
    val app = context.app
    val settings = app.settings
    val scope = rememberCoroutineScope()

    var text by remember { mutableStateOf(request.text) }
    // content:// and file:// addresses come from "open with" for .torrent files.
    var batchFrom by remember { mutableStateOf("1") }
    var batchTo by remember { mutableStateOf("10") }
    var batchPad by remember { mutableStateOf(true) }
    var batchDigits by remember { mutableStateOf("") }
    var skipDupes by remember { mutableStateOf(settings.skipDuplicates) }
    var dropBroken by remember { mutableStateOf(false) }
    /** Links checked so far while dropping broken ones; null when not checking. */
    var checked by remember { mutableStateOf<Int?>(null) }
    val parsed = text.trim().takeIf { it.startsWith("content://") || it.startsWith("file://") }?.let { listOf(it) } ?: Files.links(text)
    // A single link with * is a pattern: img*.jpg with 1..10 becomes img1.jpg ... img10.jpg.
    val wildcard = parsed.singleOrNull()?.takeIf { it.contains('*') }
    val links = wildcard?.let { expandWildcard(it, batchFrom, batchTo, batchPad, batchDigits.toIntOrNull() ?: 0) } ?: parsed
    val single = links.singleOrNull()?.takeIf { wildcard == null }
    var name by remember { mutableStateOf(request.fileName ?: "") }
    var queue by remember { mutableIntStateOf(0) }
    var nameEdited by remember { mutableStateOf(request.fileName != null && !request.nameIsGuess) }
    var probe by remember { mutableStateOf<ProbeResult?>(null) }
    var probeError by remember { mutableStateOf<String?>(null) }
    var probing by remember { mutableStateOf(false) }
    var duplicate by remember { mutableStateOf<Download?>(null) }
    var unfinished by remember { mutableStateOf<Download?>(null) }
    var folder by remember { mutableStateOf(settings.folder) }
    var parts by remember { mutableIntStateOf(settings.parts) }
    var advanced by remember { mutableStateOf(false) }
    // The request's own Referer header first (found media keep the one their request sent), then the page.
    var referer by remember { mutableStateOf(request.headers["Referer"] ?: request.referer ?: "") }
    var cookie by remember { mutableStateOf(request.headers["Cookie"] ?: "") }
    var userAgent by remember { mutableStateOf(request.headers["User-Agent"] ?: "") }
    var extraHeaders by remember {
        mutableStateOf(request.headers.filterKeys { it !in setOf("Referer", "Cookie", "User-Agent") }.entries.joinToString("\n") { "${it.key}: ${it.value}" })
    }
    var user by remember { mutableStateOf(request.login?.first.orEmpty()) }
    var password by remember { mutableStateOf(request.login?.second.orEmpty()) }
    var checksumAlg by remember { mutableStateOf("SHA-256") }
    var checksum by remember { mutableStateOf("") }
    var speedKb by remember { mutableStateOf("") }
    var hidden by remember { mutableStateOf(false) }
    var rememberLogin by remember { mutableStateOf(false) }
    var uaMenu by remember { mutableStateOf(false) }
    var algMenu by remember { mutableStateOf(false) }
    val streamKind = single?.let { StreamRunner.isStream(it, probe?.mime) }
    var streamChoice by remember { mutableStateOf(StreamChoice()) }
    val isTorrent = single != null && isTorrentLink(single, probe?.mime) || single?.startsWith("content://") == true || single?.startsWith("file://") == true
    var torrentPick by remember { mutableStateOf<TorrentPick?>(null) }

    fun headers(): Map<String, String> = buildMap {
        if (referer.isNotBlank()) put("Referer", referer.trim())
        if (cookie.isNotBlank()) put("Cookie", cookie.trim())
        if (userAgent.isNotBlank()) put("User-Agent", userAgent.trim())
        if (user.isNotBlank()) put("Authorization", "Basic " + Base64.encodeToString("$user:$password".toByteArray(), Base64.NO_WRAP))
        extraHeaders.lines().forEach { l -> l.indexOf(':').takeIf { it > 0 }?.let { put(l.substring(0, it).trim(), l.substring(it + 1).trim()) } }
    }

    // Look the link up shortly after typing stops.
    LaunchedEffect(single) {
        probe = null
        probeError = null
        duplicate = null
        if (single == null) return@LaunchedEffect
        duplicate = app.downloads.findByUrl(single)
        loginHost(single)?.let { host -> if (user.isBlank()) app.logins.get(host)?.let { (u, p) -> user = u; password = p; rememberLogin = true } }
        if (single.startsWith("magnet:", true) || single.startsWith("content:", true) || single.startsWith("file:", true) || single.startsWith("ftp", true)) return@LaunchedEffect
        delay(500)
        probing = true
        Probe.run(app.downloads.httpClient(), single, headers())
            .onSuccess {
                probe = it
                if (it.isWebPage && app.settings.autoOpenPages) {
                    WebActivity.open(context, single)
                    onDismiss()
                    return@onSuccess
                }
                unfinished = app.downloads.findUnfinished(it.fileName, it.size)?.takeIf { u -> u.url != single }
                if (!nameEdited) name = com.amitdevstudio.dlora.util.NameTemplate.apply(app.settings.nameTemplate,
                    if (StreamRunner.isStream(single, it.mime) != null) streamFileName(single, request.fileName) else it.fileName, single, request.pageTitle)
            }
            .onFailure { probeError = it.message }
        probing = false
    }

    val feel = rememberHaptics()
    fun add(start: Boolean, scheduled: Boolean = false) {
        val list = links
        if (list.isEmpty()) { feel.reject(); return }
        if (list.any { com.amitdevstudio.dlora.util.PlayRules.refuses(it) }) {
            feel.reject()
            android.widget.Toast.makeText(context, R.string.youtube_not_allowed, android.widget.Toast.LENGTH_LONG).show()
            return
        }
        feel.confirm()
        if (folder != settings.folder) rememberFolder(context, folder)
        loginHost(list[0])?.let { host ->
            if (rememberLogin && user.isNotBlank()) app.logins.save(host, user, password) else if (!rememberLogin) app.logins.forget(host)
        }
        if (list.size == 1 && isTorrent) {
            val pick = torrentPick ?: return
            scope.launch {
                app.downloads.add(
                    NewDownload(
                        url = list[0], fileName = pick.name, total = pick.size, kind = Kind.TORRENT, extra = pick.choice.encode(),
                        dir = folder.takeIf { it != settings.folder }, queue = queue, start = start, scheduled = scheduled, headers = headers(),
                    ),
                )
                onAdded(1)
                onDismiss()
            }
            return
        }
        if (list.size == 1 && streamKind != null) {
            scope.launch {
                app.downloads.add(
                    NewDownload(
                        url = list[0], fileName = FileNames.sanitize(name.ifBlank { streamFileName(list[0], null) }),
                        dir = folder.takeIf { it != settings.folder }, queue = queue, headers = headers(), start = start, scheduled = scheduled,
                        kind = streamKind, referer = referer.ifBlank { null }, extra = streamChoice.encode(),
                        speedLimit = (speedKb.toLongOrNull() ?: 0) * 1024,
                    ),
                )
                onAdded(1)
                onDismiss()
            }
            return
        }
        val handler = specialLinkHandler
        if (list.size == 1 && handler != null && handler(list[0], probe, request.copy(headers = headers(), referer = referer.ifBlank { null }), onDismiss)) return
        scope.launch {
            var urls = list
            if (list.size > 1 && skipDupes) urls = urls.filter { app.downloads.findByUrl(it) == null }
            if (list.size > 1 && dropBroken) {
                checked = 0
                urls = urls.filter { u -> Probe.run(app.downloads.httpClient(), u, headers()).isSuccess.also { checked = (checked ?: 0) + 1 } }
                checked = null
            }
            urls.forEach { url ->
                app.downloads.add(
                    NewDownload(
                        url = url,
                        fileName = if (list.size == 1) name.takeIf { it.isNotBlank() }?.let { if (hidden && !it.startsWith(".")) ".$it" else it } else null,
                        total = if (list.size == 1) probe?.size else null,
                        mime = if (list.size == 1) probe?.mime else null,
                        dir = folder.takeIf { it != settings.folder }, queue = queue,
                        headers = headers(),
                        parts = parts,
                        checksum = checksum.takeIf { it.isNotBlank() }?.let { "$checksumAlg:${it.trim()}" },
                        speedLimit = (speedKb.toLongOrNull() ?: 0) * 1024,
                        start = start,
                        scheduled = scheduled,
                        kind = Kind.HTTP,
                        referer = referer.ifBlank { null },
                    ),
                )
            }
            onAdded(urls.size)
            onDismiss()
        }
    }

    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val clipboard = LocalClipboardManager.current
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 24.dp).imePadding()) {
            // Header: the file type's colour, the site it comes from, close.
            val headCat = if (isTorrent) Category.TORRENT else Category.of(name.ifBlank { single.orEmpty() }, probe?.mime)
            val headTint = headCat.tint()
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(headTint.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                    Icon(headCat.icon(), null, tint = headTint)
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.download_file), style = MaterialTheme.typography.titleLarge, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                    single?.let { l -> android.net.Uri.parse(l).host?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) } }
                }
                IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, stringResource(R.string.cancel)) }
            }
            Spacer(Modifier.height(14.dp))
            OutlinedTextField(
                value = text, onValueChange = { text = it }, label = { Text(stringResource(R.string.links)) },
                minLines = 1, maxLines = 6, modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large,
                leadingIcon = { Icon(Icons.Default.Link, null) },
                trailingIcon = {
                    Row {
                        if (text.isNotBlank()) {
                            IconButton(onClick = { Files.copy(context, text.trim()) }) { Icon(Icons.Default.ContentCopy, stringResource(R.string.copy_link)) }
                            IconButton(onClick = { Files.shareText(context, text.trim()) }) { Icon(Icons.Default.Share, stringResource(R.string.share_link)) }
                        } else IconButton(onClick = { clipboard.getText()?.text?.let { text = it } }) { Icon(Icons.Default.ContentPaste, stringResource(R.string.paste_link)) }
                    }
                },
                supportingText = { if (links.size > 1) Text(stringResource(R.string.n_links_found, links.size)) },
            )
            if (single != null && !isTorrent) {
                // Name and extension apart, so renaming never loses ".mp4".
                val dot = name.lastIndexOf('.').takeIf { it > 0 && name.length - it <= 6 }
                val base = dot?.let { name.substring(0, it) } ?: name
                val ext = dot?.let { name.substring(it + 1) } ?: ""
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = base, onValueChange = { name = if (ext.isEmpty()) it else "$it.$ext"; nameEdited = true }, label = { Text(stringResource(R.string.file_name)) },
                        singleLine = true, modifier = Modifier.weight(1f), shape = MaterialTheme.shapes.large,
                        leadingIcon = { Icon(Icons.AutoMirrored.Filled.InsertDriveFile, null) },
                    )
                    OutlinedTextField(
                        value = ext, onValueChange = { e -> val clean = e.filter { it.isLetterOrDigit() }.take(5); name = if (clean.isEmpty()) base else "$base.$clean"; nameEdited = true },
                        label = { Text(stringResource(R.string.extension)) }, singleLine = true, modifier = Modifier.width(96.dp), shape = MaterialTheme.shapes.large,
                    )
                }
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (probing) Info(stringResource(R.string.checking_link), loading = true)
                    probe?.takeIf { streamKind == null }?.let {
                        Info(Format.size(it.size), icon = Icons.Default.DataUsage)
                        Info(stringResource(Category.of(it.fileName, it.mime).label), icon = Category.of(it.fileName, it.mime).icon())
                        Info(stringResource(if (it.resumable) R.string.resumable else R.string.not_resumable), good = it.resumable,
                            icon = if (it.resumable) Icons.Default.Replay else Icons.Default.Block)
                    }
                    freeSpace(folder)?.let { Info(stringResource(R.string.free_space, Format.size(it)), icon = Icons.Default.SdStorage) }
                }
                // Preview: play a video or song from the link before deciding to download it.
                val playable = probe?.let { p -> Category.of(p.fileName, p.mime).let { it == Category.VIDEO || it == Category.AUDIO } } == true || streamKind != null
                if (playable) {
                    TextButton(onClick = {
                        com.amitdevstudio.dlora.player.PlayerActivity.play(context, android.net.Uri.parse(single), headers(),
                            if (streamKind == com.amitdevstudio.dlora.data.db.Kind.DASH) "application/dash+xml" else if (streamKind != null) "application/x-mpegURL" else null)
                    }) {
                        Icon(Icons.Default.PlayArrow, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.preview_play))
                    }
                }
                probeError?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
                if (probe?.isWebPage == true) {
                    Text(stringResource(R.string.looks_like_web_page), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.tertiary)
                    TextButton(onClick = { WebActivity.open(context, single); onDismiss() }) { Text(stringResource(R.string.open_in_browser)) }
                }
                duplicate?.let {
                    Text(stringResource(R.string.already_in_list, it.fileName.ifBlank { it.url }), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error)
                }
                unfinished?.let { u ->
                    Row(
                        Modifier.fillMaxWidth().padding(top = 8.dp).clip(MaterialTheme.shapes.large).background(MaterialTheme.colorScheme.primaryContainer).padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(stringResource(R.string.continue_unfinished, Format.size(u.received)), style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.weight(1f))
                        Button(onClick = {
                            app.downloads.refreshLink(u.id, single, headers())
                            onAdded(1)
                            onDismiss()
                        }) { Text(stringResource(R.string.continue_it)) }
                    }
                }
            }
            if (wildcard != null) {
                Text(stringResource(R.string.batch_title), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(batchFrom, { batchFrom = it.take(6) }, label = { Text(stringResource(R.string.from_time)) }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(batchTo, { batchTo = it.take(6) }, label = { Text(stringResource(R.string.to_time)) }, singleLine = true, modifier = Modifier.weight(1f))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.weight(1f).clickable { batchPad = !batchPad }, verticalAlignment = Alignment.CenterVertically) {
                        androidx.compose.material3.Checkbox(batchPad, onCheckedChange = { batchPad = it })
                        Text(stringResource(R.string.batch_pad))
                    }
                    OutlinedTextField(batchDigits, { batchDigits = it.filter(Char::isDigit).take(2) }, label = { Text(stringResource(R.string.batch_digits)) },
                        singleLine = true, modifier = Modifier.width(110.dp))
                }
                Text(links.take(2).joinToString("\n") + if (links.size > 2) "\n… (${links.size})" else "", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (single != null && streamKind != null) {
                StreamOptions(single, streamKind, headers()) { streamChoice = it }
            }
            if (single != null && isTorrent) {
                if (settings.torrentsOff) Text(stringResource(R.string.torrents_off), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                else TorrentOptions(single, headers()) { torrentPick = it }
            }
            Spacer(Modifier.height(8.dp))
            if (links.size > 1) {
                Row(Modifier.fillMaxWidth().clickable { skipDupes = !skipDupes }, verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.material3.Checkbox(skipDupes, { skipDupes = it })
                    Text(stringResource(R.string.s_skip_duplicates))
                }
                Row(Modifier.fillMaxWidth().clickable { dropBroken = !dropBroken }, verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.material3.Checkbox(dropBroken, { dropBroken = it })
                    Column {
                        Text(stringResource(R.string.drop_broken))
                        Text(stringResource(R.string.drop_broken_sum), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                checked?.let { n -> Info(stringResource(R.string.checking_links, n, links.size), loading = true) }
            }
            if (links.size == 1 && streamKind == null && !isTorrent) {
                request.pageTitle?.takeIf { it.isNotBlank() }?.let { title ->
                    TextButton(onClick = {
                        val ext = name.substringAfterLast('.', "")
                        name = FileNames.sanitize(title.take(120)) + if (ext.isNotEmpty() && ext.length <= 5) ".$ext" else ""
                        nameEdited = true
                    }) { Text(stringResource(R.string.use_page_title)) }
                }
                // Category: which type folder the file goes to.
                val detected = Category.of(name, probe?.mime)
                androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(bottom = 6.dp)) {
                    items(Category.entries.filter { it != Category.TORRENT }) { c ->
                        val path = java.io.File(settings.folder, c.folder).path
                        androidx.compose.material3.FilterChip(
                            selected = folder == path || (folder == settings.folder && settings.categoryFolders && c == detected),
                            onClick = { folder = path },
                            label = { Text(stringResource(c.label)) },
                        )
                    }
                }
            }
            var recentOpen by remember { mutableStateOf(false) }
            val recent = remember { recentFolders(context) }
            Box {
                OutlinedTextField(folder, { folder = it }, label = { Text(stringResource(R.string.folder)) }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, leadingIcon = { Icon(Icons.Default.Folder, null) },
                    trailingIcon = if (recent.isEmpty()) null else { { IconButton(onClick = { recentOpen = true }) { Icon(Icons.Default.History, stringResource(R.string.recent_folders)) } } })
                DropdownMenu(recentOpen, { recentOpen = false }) {
                    recent.forEach { f -> DropdownMenuItem(text = { Text(f, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) },
                        leadingIcon = { Icon(Icons.Default.Folder, null) }, onClick = { folder = f; recentOpen = false }) }
                }
            }
            // Which queue it waits in, when the user made extra queues.
            val queues = remember { app.downloads.queues.all() }
            if (queues.isNotEmpty()) androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 8.dp)) {
                items(listOf(0 to context.getString(R.string.queue_main)) + queues.map { it.id to it.name }) { (id, label) ->
                    androidx.compose.material3.FilterChip(selected = queue == id, onClick = { queue = id }, label = { Text(label) },
                        leadingIcon = { Icon(Icons.Default.ViewList, null, Modifier.size(16.dp), tint = com.amitdevstudio.dlora.ui.main.queueColor(id)) })
                }
            }
            Spacer(Modifier.height(12.dp))
            if (streamKind == null && !isTorrent) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.parts_n, parts), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.width(96.dp))
                    Slider(value = parts.toFloat(), onValueChange = { parts = Math.round(it) }, valueRange = 1f..32f, modifier = Modifier.weight(1f))
                }
            }

            Row(
                Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).clickable { advanced = !advanced }.padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Default.Tune, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(12.dp))
                Text(stringResource(R.string.advanced), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                Icon(if (advanced) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null)
            }
            AnimatedVisibility(advanced) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    OutlinedTextField(referer, { referer = it }, label = { Text(stringResource(R.string.referer)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(cookie, { cookie = it }, label = { Text(stringResource(R.string.cookie)) }, maxLines = 3, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(userAgent, { userAgent = it }, label = { Text(stringResource(R.string.user_agent)) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                        trailingIcon = {
                            Box {
                                IconButton(onClick = { uaMenu = true }) { Icon(Icons.Default.ExpandMore, stringResource(R.string.user_agent)) }
                                DropdownMenu(uaMenu, { uaMenu = false }) {
                                    USER_AGENTS.forEach { (label, ua) -> DropdownMenuItem(text = { Text(label) }, onClick = { userAgent = ua; uaMenu = false }) }
                                }
                            }
                        })
                    OutlinedTextField(extraHeaders, { extraHeaders = it }, label = { Text(stringResource(R.string.custom_headers)) },
                        placeholder = { Text("Name: value") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(user, { user = it }, label = { Text(stringResource(R.string.username)) }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(password, { password = it }, label = { Text(stringResource(R.string.password)) }, singleLine = true, modifier = Modifier.weight(1f),
                            visualTransformation = PasswordVisualTransformation())
                    }
                    if (user.isNotBlank()) Row(Modifier.fillMaxWidth().clickable { rememberLogin = !rememberLogin }, verticalAlignment = Alignment.CenterVertically) {
                        androidx.compose.material3.Checkbox(rememberLogin, { rememberLogin = it })
                        Text(stringResource(R.string.remember_login))
                    }
                    Row(Modifier.fillMaxWidth().clickable { hidden = !hidden }, verticalAlignment = Alignment.CenterVertically) {
                        androidx.compose.material3.Checkbox(hidden, { hidden = it })
                        Column {
                            Text(stringResource(R.string.hidden_file))
                            Text(stringResource(R.string.hidden_file_sum), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box {
                            TextButton(onClick = { algMenu = true }) { Text(checksumAlg) }
                            DropdownMenu(algMenu, { algMenu = false }) {
                                Checksums.algorithms.forEach { a -> DropdownMenuItem(text = { Text(a) }, onClick = { checksumAlg = a; algMenu = false }) }
                            }
                        }
                        OutlinedTextField(checksum, { checksum = it }, label = { Text(stringResource(R.string.checksum)) }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    OutlinedTextField(speedKb, { speedKb = it.filter(Char::isDigit) }, label = { Text(stringResource(R.string.speed_limit_kb)) },
                        singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            }
            Spacer(Modifier.height(20.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(enabled = links.isNotEmpty(), onClick = { add(start = false, scheduled = true) }) {
                    Icon(Icons.Default.Schedule, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.schedule))
                }
                OutlinedButton(enabled = links.isNotEmpty(), onClick = { add(start = false) }) { Text(stringResource(R.string.later)) }
                Button(enabled = links.isNotEmpty() && (!isTorrent || torrentPick != null), onClick = { add(start = true) }, modifier = Modifier.weight(1f).height(52.dp)) {
                    Icon(Icons.Default.Download, null, Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.download))
                }
            }
        }
    }
}

/** A small rounded fact about the link (size, type, resume support). */
@Composable
private fun Info(text: String, good: Boolean? = null, loading: Boolean = false, icon: androidx.compose.ui.graphics.vector.ImageVector? = null) {
    val c = MaterialTheme.colorScheme
    Row(
        Modifier.clip(MaterialTheme.shapes.small).background(if (good == false) c.errorContainer else c.secondaryContainer).padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (loading) {
            CircularProgressIndicator(Modifier.size(12.dp), strokeWidth = 2.dp)
            Spacer(Modifier.width(6.dp))
        } else icon?.let {
            Icon(it, null, Modifier.size(14.dp), tint = if (good == false) c.onErrorContainer else c.onSecondaryContainer)
            Spacer(Modifier.width(5.dp))
        }
        Text(text, style = MaterialTheme.typography.labelMedium, color = if (good == false) c.onErrorContainer else c.onSecondaryContainer)
    }
}

/** The site a remembered login belongs to. */
private fun loginHost(link: String): String? = android.net.Uri.parse(link.trim()).host?.lowercase()?.takeIf { link.trim().startsWith("http") }

/** User agents to pretend to be when a site only serves certain browsers. */
private val USER_AGENTS = listOf(
    "Android (Chrome)" to "Mozilla/5.0 (Linux; Android 15; Pixel 9) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/143.0.0.0 Mobile Safari/537.36",
    "Windows (Chrome)" to "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/143.0.0.0 Safari/537.36",
    "Windows (Firefox)" to "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:146.0) Gecko/20100101 Firefox/146.0",
    "Mac (Safari)" to "Mozilla/5.0 (Macintosh; Intel Mac OS X 15_6) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/26.1 Safari/605.1.15",
    "iPhone (Safari)" to "Mozilla/5.0 (iPhone; CPU iPhone OS 26_1 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/26.1 Mobile/15E148 Safari/604.1",
    "Wget" to "Wget/1.25.0",
)

/** Free space where [folder] is (or its nearest existing parent); null when unknown. */
private fun freeSpace(folder: String): Long? = runCatching {
    val f = generateSequence(java.io.File(folder)) { it.parentFile }.firstOrNull { it.exists() } ?: return null
    android.os.StatFs(f.path).availableBytes
}.getOrNull()

/** The last folders picked in the add screen, newest first. */
private fun recentFolders(context: android.content.Context): List<String> =
    context.getSharedPreferences("state", android.content.Context.MODE_PRIVATE).getString("recent_folders", "").orEmpty().lines().filter { it.isNotBlank() }

private fun rememberFolder(context: android.content.Context, folder: String) {
    val list = (listOf(folder.trim()) + recentFolders(context)).distinct().take(6)
    context.getSharedPreferences("state", android.content.Context.MODE_PRIVATE).edit().putString("recent_folders", list.joinToString("\n")).apply()
}
