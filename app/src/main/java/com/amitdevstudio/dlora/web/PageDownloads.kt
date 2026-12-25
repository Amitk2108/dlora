package com.amitdevstudio.dlora.web

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Checkbox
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
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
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
import com.amitdevstudio.dlora.util.Category
import kotlinx.coroutines.launch

/**
 * The download button beside the address bar: a badge counts the videos and audio found on this page, and a tap
 * opens everything downloadable on it. Not shown in incognito (another process, no download list there).
 */
@Composable
fun PageDownloadsButton(page: String, progress: Int) {
    val a = LocalContext.current as? WebActivity ?: return
    val version = FoundMedia.version.intValue
    val url = remember(page, progress, version) { a.currentWebView()?.url.orEmpty() }
    val count = remember(url, version) { FoundMedia.forPage(url).size }
    IconButton(onClick = { a.sheet = WebSheet.PageDownloads }) {
        BadgedBox(badge = {
            AnimatedVisibility(count > 0, enter = scaleIn(), exit = scaleOut()) { Badge { Text(if (count > 99) "99+" else "$count") } }
        }) {
            Icon(Icons.Default.SaveAlt, stringResource(R.string.pd_title),
                tint = if (count > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Everything downloadable on the page: the media it plays, then the files it links to, to download one or many. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PageDownloadsSheet(a: WebActivity, onDismiss: () -> Unit) {
    val app = a.app
    val scope = rememberCoroutineScope()
    val web = remember { a.currentWebView() }
    val page = remember { web?.url.orEmpty() }
    val media = remember(FoundMedia.version.intValue) { FoundMedia.forPage(page) }
    var files by remember { mutableStateOf<List<Found>?>(null) }
    var picked by remember { mutableStateOf(setOf<String>()) }
    var filter by remember { mutableStateOf<Category?>(null) }
    LaunchedEffect(page) {
        val w = web ?: return@LaunchedEffect run { files = emptyList() }
        w.evaluateJavascript(Sniffer.LINKS) { json ->
            val links = Grabber.parseScriptResult(json, page, skipImages = true)
            // Depth 1: only the links on this page, no network.
            // Known file types only here (unknown "other" links are mostly profiles and anchors); "All files" in the menu shows every link.
            files = Grabber.crawl(app.downloads.httpClient(), links, page, 1, emptyMap()) { false }
                .filter { f -> f.category != Category.OTHER && media.none { it.url == f.url } }
        }
    }
    fun download(url: String, name: String?, headers: Map<String, String> = web?.headersFor(url).orEmpty()) {
        a.startActivity(CaptureActivity.fromBrowser(a, url, name, headers, page.takeIf { it.startsWith("http") }, web?.title))
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.padding(horizontal = 20.dp).navigationBarsPadding().padding(bottom = 12.dp)) {
            Text(stringResource(R.string.pd_title), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
            Text(android.net.Uri.parse(page).host.orEmpty(), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(16.dp))
            LazyColumn(Modifier.heightIn(max = 560.dp)) {
                item { Heading(R.string.pd_media, media.size) }
                // Why a playing video may be missing or fail: the page protects it with DRM.
                if (FoundMedia.isDrm(page)) item { Empty(R.string.pd_drm) }
                if (media.isEmpty()) item { Empty(R.string.pd_media_none) }
                items(media, key = { "m" + it.url }) { m ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
                            Icon(m.kind.icon(), null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(m.title?.takeIf { it.isNotBlank() } ?: m.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
                            Text(m.name, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = { playMedia(a, web, m) }) { Icon(Icons.Default.PlayArrow, stringResource(R.string.play)) }
                        FilledTonalButton(onClick = { onDismiss(); download(m.url, m.title?.takeIf { it.isNotBlank() && m.kind == Media.Kind.STREAM }, m.headers(web)) }) {
                            Icon(Icons.Default.Download, null, Modifier.size(18.dp))
                        }
                    }
                }
                item { Spacer(Modifier.height(12.dp)); Heading(R.string.pd_files, files?.size ?: 0) }
                val list = files
                if (list == null) item { Row(Modifier.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) { LoadingIndicator(Modifier.size(32.dp)) } }
                else if (list.isEmpty()) item { Empty(R.string.pd_files_none) }
                else {
                    val cats = list.map { it.category }.distinct()
                    if (cats.size > 1) item {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(bottom = 4.dp)) {
                            items(cats) { c -> FilterChip(selected = filter == c, onClick = { filter = if (filter == c) null else c }, label = { Text(stringResource(c.label)) }) }
                        }
                    }
                    val shown = list.filter { filter == null || it.category == filter }
                    item {
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable {
                            picked = if (picked.containsAll(shown.map { it.url })) picked - shown.map { it.url }.toSet() else picked + shown.map { it.url }
                        }, verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(shown.isNotEmpty() && picked.containsAll(shown.map { it.url }), onCheckedChange = null)
                            Spacer(Modifier.width(12.dp))
                            Text(stringResource(R.string.select_all), style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                    items(shown, key = { "f" + it.url }) { f ->
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { picked = if (f.url in picked) picked - f.url else picked + f.url }
                            .padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(f.url in picked, onCheckedChange = null)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(com.amitdevstudio.dlora.engine.FileNames.fromUrl(f.url) ?: f.url, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(f.text.takeIf { it.isNotBlank() && it != f.url } ?: f.url, style = MaterialTheme.typography.bodySmall, maxLines = 1,
                                    overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = { onDismiss(); download(f.url, null) }) { Icon(Icons.Default.Download, stringResource(R.string.download)) }
                        }
                    }
                }
            }
            if (picked.isNotEmpty()) FilledTonalButton(
                onClick = {
                    val urls = picked.toList()
                    scope.launch {
                        urls.forEach { app.downloads.add(NewDownload(it, headers = web?.headersFor(it).orEmpty(), referer = page.takeIf { p -> p.startsWith("http") })) }
                        android.widget.Toast.makeText(a, a.resources.getQuantityString(R.plurals.added_n, urls.size, urls.size), android.widget.Toast.LENGTH_SHORT).show()
                        onDismiss()
                    }
                },
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp).height(52.dp),
            ) { Text(stringResource(R.string.download_selected, picked.size)) }
        }
    }
}

@Composable
private fun Heading(label: Int, count: Int) = Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
    Text(stringResource(label), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
    if (count > 0) {
        Spacer(Modifier.width(8.dp))
        Box(Modifier.clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer).padding(horizontal = 8.dp, vertical = 2.dp)) {
            Text("$count", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSecondaryContainer)
        }
    }
}

@Composable
private fun Empty(label: Int) = Text(stringResource(label), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier = Modifier.padding(vertical = 10.dp))
