package com.amitdevstudio.dlora.web

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.amitdevstudio.dlora.R
import com.amitdevstudio.dlora.app
import com.amitdevstudio.dlora.browser.Found
import com.amitdevstudio.dlora.browser.Grabber
import com.amitdevstudio.dlora.browser.Media
import com.amitdevstudio.dlora.browser.Sniffer
import com.amitdevstudio.dlora.capture.CaptureActivity
import com.amitdevstudio.dlora.download.NewDownload
import com.amitdevstudio.dlora.ui.QrDialog
import com.amitdevstudio.dlora.util.Category
import com.amitdevstudio.dlora.util.Files
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Whichever Dlora panel the browser menu opened. */
@Composable
fun WebSheets(a: WebActivity) {
    val close = { a.sheet = null }
    when (val s = a.sheet) {
        null -> Unit
        WebSheet.Menu -> WebMenuSheet(a, close)
        WebSheet.PageDownloads -> PageDownloadsSheet(a, close)
        WebSheet.Media -> MediaSheet(a, close)
        WebSheet.Grabber -> GrabberSheet(a, close)
        is WebSheet.Source -> SourceSheet(s.url, s.html, close)
        is WebSheet.Reader -> ReaderSheet(s.title, s.text, close)
        is WebSheet.Qr -> QrDialog(s.url, close)
        WebSheet.Resources -> ResourcesSheet(a, close)
        WebSheet.Site -> SiteSheet(a, close)
        WebSheet.SavedPages -> SavedPagesSheet(a, close)
        WebSheet.ClearData -> ClearDataDialog(a, close)
    }
}

/** The videos and audio the page played: download, play, copy or share each. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MediaSheet(a: WebActivity, onDismiss: () -> Unit) {
    val web = remember { a.currentWebView() }
    val page = remember { web?.url.orEmpty() }
    var media by remember { mutableStateOf(FoundMedia.forPage(page)) }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(horizontal = 20.dp).navigationBarsPadding()) {
            Text(stringResource(R.string.media_found), style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(8.dp))
            if (FoundMedia.isDrm(page)) Text(stringResource(R.string.pd_drm), color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 8.dp))
            if (media.isEmpty()) Text(stringResource(R.string.no_media_yet), color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 24.dp))
            LazyColumn {
                items(media, key = { it.url }) { m ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(m.kind.icon(), null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(m.title?.takeIf { it.isNotBlank() } ?: m.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(m.name, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        androidx.compose.foundation.layout.Box {
                            var more by remember { mutableStateOf(false) }
                            IconButton(onClick = { more = true }) { Icon(Icons.Default.MoreVert, stringResource(R.string.more)) }
                            DropdownMenu(more, { more = false }) {
                                DropdownMenuItem(text = { Text(stringResource(R.string.copy_link)) }, leadingIcon = { Icon(Icons.Default.ContentCopy, null) },
                                    onClick = { more = false; Files.copy(a, m.url) })
                                DropdownMenuItem(text = { Text(stringResource(R.string.share_link)) }, leadingIcon = { Icon(Icons.Default.Share, null) },
                                    onClick = { more = false; Files.shareText(a, m.url) })
                                DropdownMenuItem(text = { Text(stringResource(R.string.remove_link)) }, leadingIcon = { Icon(Icons.Default.Delete, null) },
                                    onClick = { more = false; FoundMedia.remove(m); media = FoundMedia.forPage(page) })
                            }
                        }
                        IconButton(onClick = { playMedia(a, web, m) }) { Icon(Icons.Default.PlayArrow, stringResource(R.string.play)) }
                        FilledTonalButton(onClick = {
                            onDismiss()
                            a.startActivity(CaptureActivity.fromBrowser(a, m.url, m.title?.takeIf { it.isNotBlank() && m.kind == Media.Kind.STREAM },
                                m.headers(web), page.takeIf { it.startsWith("http") }, web?.title))
                        }) { Text(stringResource(R.string.download)) }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

/** Every file the page links to (optionally a few pages deep), to download several at once. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun GrabberSheet(a: WebActivity, onDismiss: () -> Unit) {
    val app = a.app
    val scope = rememberCoroutineScope()
    val web = remember { a.currentWebView() }
    val page = remember { web?.url.orEmpty() }
    var depth by remember { mutableIntStateOf(1) }
    var running by remember { mutableStateOf(false) }
    var found by remember { mutableStateOf<List<Found>?>(null) }
    var picked by remember { mutableStateOf(setOf<String>()) }
    var filter by remember { mutableStateOf<Category?>(null) }
    var cancelled by remember { mutableStateOf(false) }

    fun run() {
        val w = web ?: return
        running = true
        cancelled = false
        w.evaluateJavascript(Sniffer.LINKS) { json ->
            val start = Grabber.parseScriptResult(json, page)
            scope.launch {
                found = withContext(Dispatchers.IO) {
                    Grabber.crawl(app.downloads.httpClient(), start, page, depth, w.headersFor(page)) { cancelled }
                }
                picked = emptySet()
                running = false
            }
        }
    }

    ModalBottomSheet(onDismissRequest = { cancelled = true; onDismiss() }) {
        Column(Modifier.padding(horizontal = 20.dp).navigationBarsPadding()) {
            Text(stringResource(R.string.grab_links), style = MaterialTheme.typography.titleLarge)
            Text(stringResource(R.string.grab_help), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 8.dp)) {
                Text(stringResource(R.string.grab_depth), modifier = Modifier.weight(1f))
                (1..3).forEach { d -> FilterChip(selected = depth == d, onClick = { depth = d }, label = { Text("$d") }, modifier = Modifier.padding(start = 6.dp)) }
            }
            if (running) Row(verticalAlignment = Alignment.CenterVertically) {
                LoadingIndicator(Modifier.size(36.dp))
                Spacer(Modifier.width(12.dp))
                Text(stringResource(R.string.grabbing))
            }
            val list = found
            if (list == null && !running) FilledTonalButton(onClick = { run() }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.grab_start)) }
            if (list != null) {
                val cats = list.map { it.category }.distinct()
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(cats) { c -> FilterChip(selected = filter == c, onClick = { filter = if (filter == c) null else c }, label = { Text(stringResource(c.label)) }) }
                }
                val shown = list.filter { filter == null || it.category == filter }
                Row(Modifier.fillMaxWidth().clickable { picked = if (picked.containsAll(shown.map { it.url })) picked - shown.map { it.url }.toSet() else picked + shown.map { it.url } },
                    verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(shown.isNotEmpty() && picked.containsAll(shown.map { it.url }), onCheckedChange = null)
                    Text(stringResource(R.string.n_files_found, shown.size))
                }
                LazyColumn(Modifier.height(320.dp)) {
                    items(shown, key = { it.url }) { f ->
                        Row(Modifier.fillMaxWidth().clickable { picked = if (f.url in picked) picked - f.url else picked + f.url }.padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(f.url in picked, onCheckedChange = null)
                            Column(Modifier.weight(1f)) {
                                Text(com.amitdevstudio.dlora.engine.FileNames.fromUrl(f.url).orEmpty(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(f.url, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
                FilledTonalButton(
                    enabled = picked.isNotEmpty(),
                    onClick = {
                        val urls = picked.toList()
                        scope.launch {
                            urls.forEach { app.downloads.add(NewDownload(it, headers = web?.headersFor(it).orEmpty(), referer = page.takeIf { p -> p.startsWith("http") })) }
                            android.widget.Toast.makeText(a, a.resources.getQuantityString(R.plurals.added_n, urls.size, urls.size), android.widget.Toast.LENGTH_SHORT).show()
                            onDismiss()
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(stringResource(R.string.download_selected, picked.size)) }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}
