package com.amitdevstudio.dlora.rss

import android.text.format.DateUtils
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RssFeed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.amitdevstudio.dlora.R
import com.amitdevstudio.dlora.app
import com.amitdevstudio.dlora.ui.rememberHaptics
import com.amitdevstudio.dlora.util.Format
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** RSS feeds: add, edit and check feeds; download single items, or let matching new items start by themselves. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun RssScreen(onBack: () -> Unit, onAdd: (String) -> Unit) {
    val context = LocalContext.current
    val app = context.app
    val store = app.rss
    val scope = rememberCoroutineScope()
    val feel = rememberHaptics()
    var version by remember { mutableIntStateOf(0) }
    val feeds = remember(version) { store.all() }
    var editing by remember { mutableStateOf<Feed?>(null) }
    var open by remember { mutableStateOf<String?>(null) }
    var checking by remember { mutableStateOf(false) }
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    fun checkAll() = scope.launch {
        checking = true
        withContext(Dispatchers.IO) { store.all().forEach { store.check(app.downloads.httpClient(), it, app.downloads) } }
        checking = false
        version++
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text(stringResource(R.string.rss_feeds)) },
                subtitle = { Text(stringResource(R.string.rss_sub)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
                actions = {
                    if (checking) CircularProgressIndicator(Modifier.padding(12.dp).size(24.dp), strokeWidth = 2.dp)
                    else if (feeds.isNotEmpty()) IconButton(onClick = { feel.click(); checkAll() }) { Icon(Icons.Default.Refresh, stringResource(R.string.rss_check_now)) }
                },
                scrollBehavior = scroll,
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(onClick = { feel.click(); editing = Feed(url = "") }, icon = { Icon(Icons.Default.Add, null) },
                text = { Text(stringResource(R.string.rss_add)) })
        },
    ) { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxSize(), contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 96.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (feeds.isEmpty()) item {
                Column(Modifier.fillMaxWidth().padding(top = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(72.dp).clip(RoundedCornerShape(24.dp)).background(Color(0xFFF97316).copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.RssFeed, null, tint = Color(0xFFF97316), modifier = Modifier.size(36.dp))
                    }
                    Spacer(Modifier.height(16.dp))
                    Text(stringResource(R.string.rss_empty), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            items(feeds, key = { it.id }) { f ->
                FeedCard(f, expanded = open == f.id, onToggle = { feel.click(); open = if (open == f.id) null else f.id },
                    onEdit = { editing = f }, onDelete = { feel.reject(); store.remove(f.id); version++ }, onAdd = onAdd)
            }
        }
    }

    editing?.let { f ->
        FeedDialog(f, onDismiss = { editing = null }) { saved ->
            val first = saved.url != f.url
            store.put(if (first) saved.copy(lastCheck = 0, error = null) else saved)
            editing = null
            version++
            feel.confirm()
            // A new feed is read once right away, so what is already in it is not downloaded later.
            if (first) checkAll()
        }
    }
}

@Composable
private fun FeedCard(f: Feed, expanded: Boolean, onToggle: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit, onAdd: (String) -> Unit) {
    val context = LocalContext.current
    val app = context.app
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(MaterialTheme.colorScheme.surfaceContainerLow)) {
        Row(Modifier.fillMaxWidth().clickable(onClick = onToggle).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(Color(0xFFF97316).copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                Icon(if (f.error != null) Icons.Default.ErrorOutline else Icons.Default.RssFeed, null,
                    tint = if (f.error != null) MaterialTheme.colorScheme.error else Color(0xFFF97316))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(f.name.ifBlank { f.url.substringAfter("://").substringBefore('/') }, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(f.error ?: if (f.lastCheck > 0) stringResource(R.string.rss_checked, DateUtils.getRelativeTimeSpanString(f.lastCheck).toString())
                    else stringResource(R.string.rss_not_checked),
                    style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    color = if (f.error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                if (f.auto || f.include.isNotBlank()) Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 4.dp)) {
                    if (f.auto) AssistChip(onClick = onEdit, label = { Text(stringResource(R.string.rss_auto_on)) }, leadingIcon = { Icon(Icons.Default.Autorenew, null, Modifier.size(16.dp)) })
                    if (f.include.isNotBlank()) AssistChip(onClick = onEdit, label = { Text(f.include, maxLines = 1, overflow = TextOverflow.Ellipsis) })
                }
            }
            IconButton(onClick = onEdit) { Icon(Icons.Default.Edit, stringResource(R.string.edit)) }
            IconButton(onClick = onDelete) { Icon(Icons.Default.Delete, stringResource(R.string.delete)) }
        }
        AnimatedVisibility(expanded) {
            var items by remember(f.id) { mutableStateOf<List<FeedItem>?>(null) }
            var error by remember(f.id) { mutableStateOf<String?>(null) }
            LaunchedEffect(f.id) {
                withContext(Dispatchers.IO) { runCatching { app.rss.fetch(app.downloads.httpClient(), f) } }
                    .onSuccess { items = it }.onFailure { error = it.message ?: it.javaClass.simpleName }
            }
            Column(Modifier.padding(start = 14.dp, end = 6.dp, bottom = 10.dp)) {
                when {
                    error != null -> Text(error!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    items == null -> CircularProgressIndicator(Modifier.padding(8.dp).size(24.dp), strokeWidth = 2.dp)
                    items!!.isEmpty() -> Text(stringResource(R.string.rss_no_items), style = MaterialTheme.typography.bodySmall)
                    else -> items!!.take(60).forEach { item ->
                        val match = RssParser.matches(item.title, f.include, f.exclude)
                        Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(item.title, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis,
                                    color = if (match) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline)
                                val meta = listOfNotNull(item.size?.let { Format.size(it) },
                                    item.date.takeIf { it > 0 }?.let { DateUtils.getRelativeTimeSpanString(it).toString() }).joinToString(" · ")
                                if (meta.isNotEmpty()) Text(meta, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = { onAdd(item.link) }) { Icon(Icons.Default.Download, stringResource(R.string.download), tint = MaterialTheme.colorScheme.primary) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FeedDialog(f: Feed, onDismiss: () -> Unit, onSave: (Feed) -> Unit) {
    var url by remember { mutableStateOf(f.url) }
    var name by remember { mutableStateOf(f.name) }
    var include by remember { mutableStateOf(f.include) }
    var exclude by remember { mutableStateOf(f.exclude) }
    var auto by remember { mutableStateOf(f.auto) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (f.url.isBlank()) R.string.rss_add else R.string.rss_edit)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(url, { url = it.trim() }, label = { Text(stringResource(R.string.rss_link)) }, placeholder = { Text("https://…/rss") }, singleLine = true)
                OutlinedTextField(name, { name = it }, label = { Text(stringResource(R.string.rss_name)) }, singleLine = true)
                OutlinedTextField(include, { include = it }, label = { Text(stringResource(R.string.rss_include)) },
                    supportingText = { Text(stringResource(R.string.rss_include_hint)) }, singleLine = true)
                OutlinedTextField(exclude, { exclude = it }, label = { Text(stringResource(R.string.rss_exclude)) }, placeholder = { Text("cam, 720p") }, singleLine = true)
                Row(Modifier.fillMaxWidth().clickable { auto = !auto }, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.rss_auto))
                        Text(stringResource(R.string.rss_auto_sum), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(auto, { auto = it })
                }
            }
        },
        confirmButton = {
            TextButton(enabled = url.startsWith("http", true), onClick = {
                onSave(f.copy(url = url, name = name.trim(), include = include.trim(), exclude = exclude.trim(), auto = auto))
            }) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
