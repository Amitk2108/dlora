package com.amitdevstudio.dlora.torrent

import android.text.format.DateUtils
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.amitdevstudio.dlora.R
import com.amitdevstudio.dlora.app
import com.amitdevstudio.dlora.ui.DloraIcons
import com.amitdevstudio.dlora.ui.rememberHaptics
import com.amitdevstudio.dlora.util.Format
import kotlinx.coroutines.launch

private enum class HitSort(val label: Int) { BEST(R.string.ts_sort_best), POPULAR(R.string.ts_sort_popular), SIZE(R.string.ts_sort_size), NEWEST(R.string.ts_sort_new) }

/** Size ranges to narrow the results to; a result of unknown size shows only under "Any size". */
private enum class HitSize(val label: Int, val range: LongRange?) {
    ANY(R.string.ts_size_any, null),
    SMALL(R.string.ts_size_small, 0 until GB),
    MEDIUM(R.string.ts_size_medium, GB until 4 * GB),
    LARGE(R.string.ts_size_large, 4 * GB..Long.MAX_VALUE),
}
private const val GB = 1L shl 30

/** Torrent search: type, search every source at once, tap a result to download it with Dlora's add screen. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun TorrentSearchScreen(onBack: () -> Unit, onAdd: (String) -> Unit) {
    val context = LocalContext.current
    val app = context.app
    val search = remember { TorrentSearch(context) }
    val scope = rememberCoroutineScope()
    val feel = rememberHaptics()
    val focus = LocalFocusManager.current
    var query by rememberSaveable { mutableStateOf("") }
    var results by remember { mutableStateOf<List<SourceResult>?>(null) }
    var busy by remember { mutableStateOf(false) }
    var sort by remember { mutableStateOf(HitSort.BEST) }
    var size by remember { mutableStateOf(HitSize.ANY) }
    var sources by remember { mutableStateOf(false) }
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    fun run() {
        val q = query.trim().takeIf { it.isNotEmpty() } ?: return
        focus.clearFocus()
        feel.click()
        scope.launch {
            busy = true
            results = search.search(app.downloads.httpClient(), q)
            busy = false
        }
    }

    val hits = TorrentSearch.merge(results.orEmpty().flatMap { it.hits })
        .filter { h -> size.range?.let { r -> h.size != null && h.size in r } ?: true }
        .let { all ->
        when (sort) {
            HitSort.BEST -> all
            HitSort.POPULAR -> all.sortedWith(compareByDescending<TorrentHit> { it.seeders ?: -1 }.thenByDescending { it.downloads ?: -1 })
            HitSort.SIZE -> all.sortedByDescending { it.size ?: -1 }
            HitSort.NEWEST -> all.sortedByDescending { it.date ?: -1 }
        }
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text(stringResource(R.string.ts_title)) },
                subtitle = { Text(stringResource(R.string.ts_rights)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
                actions = { IconButton(onClick = { sources = true }) { Icon(Icons.Default.Tune, stringResource(R.string.ts_sources)) } },
                scrollBehavior = scroll,
            )
        },
    ) { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxSize(), contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 32.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                OutlinedTextField(
                    query, { query = it }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text(stringResource(R.string.ts_hint)) },
                    leadingIcon = { Icon(Icons.Default.Search, null) },
                    trailingIcon = { if (busy) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp) },
                    shape = RoundedCornerShape(28.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { run() }),
                )
            }
            if (results.orEmpty().any { it.hits.isNotEmpty() }) item {
                Column {
                    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        HitSort.entries.forEach { s -> FilterChip(sort == s, { feel.segment(); sort = s }, { Text(stringResource(s.label)) }) }
                    }
                    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        HitSize.entries.forEach { s -> FilterChip(size == s, { feel.segment(); size = s }, { Text(stringResource(s.label)) }) }
                    }
                }
            }
            results.orEmpty().filter { it.error != null }.forEach { r ->
                item(key = "error-" + r.source) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.ErrorOutline, null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.ts_failed, r.source, r.error.orEmpty()), style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error)
                    }
                }
            }
            when {
                results == null -> item { Intro() }
                hits.isEmpty() && !busy -> item {
                    Text(stringResource(R.string.ts_none), color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth().padding(top = 32.dp))
                }
            }
            items(hits, key = { it.hash ?: it.link }) { h -> HitCard(h) { feel.confirm(); onAdd(h.link) } }
        }
    }

    if (sources) SourcesSheet(search) { sources = false }
}

@Composable
private fun Intro() {
    Column(Modifier.fillMaxWidth().padding(top = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(72.dp).clip(RoundedCornerShape(24.dp)).background(MaterialTheme.colorScheme.secondaryContainer), contentAlignment = Alignment.Center) {
            Icon(DloraIcons.Magnet, null, tint = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.size(36.dp))
        }
        Spacer(Modifier.height(16.dp))
        Text(stringResource(if (TorrentSearch.CUSTOM_SOURCES) R.string.ts_intro_custom else R.string.ts_intro), style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp))
    }
}

@Composable
private fun HitCard(h: TorrentHit, onDownload: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(MaterialTheme.colorScheme.surfaceContainerLow)
            .clickable(onClick = onDownload).padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(h.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val meta = listOfNotNull(
                h.size?.let { Format.size(it) },
                h.seeders?.let { s -> stringResource(R.string.ts_seeders, s, h.peers ?: 0) },
                h.downloads?.let { stringResource(R.string.ts_downloads, Format.count(it)) },
                h.date?.let { DateUtils.getRelativeTimeSpanString(it).toString() },
                h.source,
            ).joinToString(" · ")
            Text(meta, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
        }
        IconButton(onClick = onDownload) { Icon(Icons.Default.Download, stringResource(R.string.download), tint = MaterialTheme.colorScheme.primary) }
    }
}

/** Where to search: the Internet Archive on or off and, in the GitHub version, the user's own Torznab sources. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SourcesSheet(search: TorrentSearch, onDismiss: () -> Unit) {
    var version by remember { mutableIntStateOf(0) }
    val list = remember(version) { search.sources() }
    var archive by remember { mutableStateOf(search.archiveOn) }
    var adding by remember { mutableStateOf<TorznabSource?>(null) }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(horizontal = 20.dp).navigationBarsPadding().padding(bottom = 16.dp)) {
            Text(stringResource(R.string.ts_sources), style = MaterialTheme.typography.titleLarge)
            Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(TorrentSearch.ARCHIVE, style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.ts_archive_sum), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(archive, { archive = it; search.archiveOn = it })
            }
            if (TorrentSearch.CUSTOM_SOURCES) {
                list.forEach { s ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f).clickable { adding = s }) {
                            Text(s.name, style = MaterialTheme.typography.titleMedium)
                            Text(s.url, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
                                overflow = TextOverflow.Ellipsis)
                        }
                        IconButton(onClick = { search.remove(s.id); version++ }) { Icon(Icons.Default.Delete, stringResource(R.string.delete)) }
                    }
                }
                Text(stringResource(R.string.ts_source_help), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp))
                OutlinedButton(onClick = { adding = TorznabSource(name = "", url = "") }, modifier = Modifier.padding(top = 12.dp)) {
                    Icon(Icons.Default.Add, null); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.ts_add_source))
                }
            }
        }
    }
    adding?.let { s ->
        var name by remember(s.id) { mutableStateOf(s.name) }
        var url by remember(s.id) { mutableStateOf(s.url) }
        var key by remember(s.id) { mutableStateOf(s.apiKey) }
        val ok = url.trim().startsWith("http://") || url.trim().startsWith("https://")
        AlertDialog(
            onDismissRequest = { adding = null },
            title = { Text(stringResource(R.string.ts_add_source)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(name, { name = it }, singleLine = true, label = { Text(stringResource(R.string.ts_source_name)) })
                    OutlinedTextField(url, { url = it }, singleLine = true, label = { Text(stringResource(R.string.ts_source_url)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
                    OutlinedTextField(key, { key = it }, singleLine = true, label = { Text(stringResource(R.string.ts_source_key)) })
                }
            },
            confirmButton = {
                TextButton(enabled = ok, onClick = {
                    search.put(s.copy(name = name.trim().ifBlank { url.substringAfter("://").substringBefore('/') }, url = url.trim(), apiKey = key.trim()))
                    adding = null
                    version++
                }) { Text(stringResource(R.string.save)) }
            },
            dismissButton = { TextButton(onClick = { adding = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}
