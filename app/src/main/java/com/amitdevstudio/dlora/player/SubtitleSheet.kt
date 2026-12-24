package com.amitdevstudio.dlora.player

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.amitdevstudio.dlora.BuildConfig
import com.amitdevstudio.dlora.R
import com.amitdevstudio.dlora.app
import com.amitdevstudio.dlora.data.Settings.K
import com.amitdevstudio.dlora.util.Files
import com.amitdevstudio.dlora.util.Format
import com.amitdevstudio.dlora.web.WebActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** "Find subtitles" for [video]: set up the OpenSubtitles key once, then search by fingerprint and name, tap to save. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubtitleSheet(video: File, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val app = context.app
    val s = app.settings
    val scope = rememberCoroutineScope()
    var key by remember { mutableStateOf(s.openSubtitlesKey) }
    var editingKey by remember { mutableStateOf(key.isBlank()) }
    var query by remember { mutableStateOf(cleanName(video.nameWithoutExtension)) }
    var languages by remember { mutableStateOf(s.subtitleLanguages) }
    var results by remember { mutableStateOf<List<SubtitleHit>?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    fun finder() = SubtitleFinder(app.downloads.httpClient(), key.trim(), "Dlora v${BuildConfig.VERSION_NAME}")

    fun search() {
        busy = true; error = null
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { finder().search(video, query, languages) } }
                .onSuccess { results = it }.onFailure { error = it.message ?: it.javaClass.simpleName }
            busy = false
        }
    }

    LaunchedEffect(Unit) { if (!editingKey) search() }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(horizontal = 20.dp).navigationBarsPadding().padding(bottom = 16.dp)) {
            Text(stringResource(R.string.find_subtitles), style = MaterialTheme.typography.titleLarge)
            Text(video.name, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
                overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.padding(top = 8.dp))
            if (editingKey) {
                Text(stringResource(R.string.subs_key_help), style = MaterialTheme.typography.bodyMedium)
                TextButton(onClick = { WebActivity.open(context, "https://www.opensubtitles.com/consumers") }) { Text(stringResource(R.string.subs_get_key)) }
                OutlinedTextField(key, { key = it }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.subs_key)) })
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.End) {
                    FilledTonalButton(enabled = key.isNotBlank(), onClick = {
                        s.set(K.OPENSUBTITLES_KEY, key.trim())
                        editingKey = false
                        search()
                    }) { Text(stringResource(R.string.save)) }
                }
                return@Column
            }
            OutlinedTextField(query, { query = it }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                leadingIcon = { Icon(Icons.Default.Search, null) },
                trailingIcon = { if (busy) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp) },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { search() }))
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(languages, { languages = it }, singleLine = true, modifier = Modifier.weight(1f).padding(top = 8.dp),
                    label = { Text(stringResource(R.string.subs_languages)) },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = {
                        s.set(K.SUBTITLE_LANGS, languages.trim()); search()
                    }))
                TextButton(onClick = { editingKey = true }) { Text(stringResource(R.string.subs_key)) }
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp)) }
            val list = results
            if (list != null && list.isEmpty() && !busy) Text(stringResource(R.string.subs_none), color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 16.dp))
            LazyColumn(Modifier.heightIn(max = 420.dp).padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items(list.orEmpty(), key = { it.fileId }) { h ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(enabled = !busy) {
                        busy = true; error = null
                        scope.launch {
                            runCatching { withContext(Dispatchers.IO) { finder().save(h, video) } }
                                .onSuccess {
                                    android.widget.Toast.makeText(context, context.getString(R.string.saved_file, it.name), android.widget.Toast.LENGTH_SHORT).show()
                                    onDismiss()
                                }
                                .onFailure { error = it.message ?: it.javaClass.simpleName }
                            busy = false
                        }
                    }.padding(horizontal = 8.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(h.release.ifBlank { h.title }, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(listOf(h.language.uppercase(), stringResource(R.string.ts_downloads, Format.count(h.downloads.toLong()))).joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (h.exact) {
                            Spacer(Modifier.width(8.dp))
                            Icon(Icons.Default.Verified, stringResource(R.string.subs_exact), tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
            Text(stringResource(R.string.subs_privacy), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp))
        }
    }
}

/** "The.Film.2019.1080p.WEB" → "The Film 2019": dots and underscores to spaces, quality tags dropped. */
internal fun cleanName(name: String): String {
    val words = name.replace('.', ' ').replace('_', ' ').split(' ').filter { it.isNotBlank() }
    val stop = words.indexOfFirst { w -> w.lowercase().let { it.matches(Regex("\\d{3,4}p")) || it in setOf("web", "webrip", "web-dl", "bluray", "brrip", "hdrip", "dvdrip", "x264", "x265", "hevc", "hdtv") } }
    return (if (stop > 0) words.take(stop) else words).joinToString(" ")
}
