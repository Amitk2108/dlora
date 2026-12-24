package com.amitdevstudio.dlora.ui.main

import androidx.compose.material.icons.filled.Delete
import android.os.StatFs
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.amitdevstudio.dlora.R
import com.amitdevstudio.dlora.app
import com.amitdevstudio.dlora.util.Format
import kotlinx.coroutines.launch
import java.io.File

/** Free space where downloads go, and how much Dlora's files take. */
@Composable
fun StorageInfoDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    var text by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        val folder = File(context.app.settings.folder).let { f -> generateSequence(f) { it.parentFile }.firstOrNull { it.exists() } ?: f }
        val stat = runCatching { StatFs(folder.path) }.getOrNull()
        val all = context.app.downloads.all()
        val done = all.filter { it.status == com.amitdevstudio.dlora.data.db.Status.DONE }
        text = listOfNotNull(
            stat?.let { context.getString(R.string.storage_free, Format.size(it.availableBytes), Format.size(it.totalBytes)) },
            context.getString(R.string.storage_dlora, done.size, Format.size(done.sumOf { it.total ?: it.received })),
            context.getString(R.string.storage_unfinished, all.size - done.size, Format.size(all.filter { it.status != com.amitdevstudio.dlora.data.db.Status.DONE }.sumOf { it.received })),
            context.getString(R.string.storage_folder, context.app.settings.folder),
        ).joinToString("\n\n")
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.storage_info)) },
        text = { Text(text ?: "…") },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) } },
    )
}

/** Part files no download in the list will ever finish: found, shown, then deleted on request. */
@Composable
fun LeftoversDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var found by remember { mutableStateOf<List<File>?>(null) }
    LaunchedEffect(Unit) { found = context.app.downloads.leftoverParts() }
    val list = found
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.remove_leftovers)) },
        text = {
            Text(
                when {
                    list == null -> "…"
                    list.isEmpty() -> stringResource(R.string.leftovers_none)
                    else -> stringResource(R.string.leftovers_found, list.size, Format.size(list.sumOf { it.length() }))
                },
            )
        },
        confirmButton = {
            TextButton(enabled = !list.isNullOrEmpty(), onClick = {
                scope.launch {
                    list?.forEach { it.delete() }
                    onDismiss()
                }
            }) { Text(stringResource(R.string.delete)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

private val FAQ = listOf(
    R.string.faq_q1 to R.string.faq_a1, R.string.faq_q2 to R.string.faq_a2, R.string.faq_q3 to R.string.faq_a3,
    R.string.faq_q4 to R.string.faq_a4, R.string.faq_q5 to R.string.faq_a5, R.string.faq_q6 to R.string.faq_a6,
    R.string.faq_q7 to R.string.faq_a7,
)

@Composable
fun HelpDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.help)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                FAQ.forEach { (q, a) ->
                    Text(stringResource(q), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 12.dp, bottom = 4.dp))
                    Text(stringResource(a), style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) } },
    )
}

/** Saved logins for downloads: sites with a remembered login; each can be forgotten. */
@Composable
fun SavedLoginsDialog(onDismiss: () -> Unit) {
    val logins = LocalContext.current.app.logins
    var list by remember { mutableStateOf(logins.all()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.saved_logins)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (list.isEmpty()) Text(stringResource(R.string.saved_logins_none))
                list.forEach { (host, user) ->
                    androidx.compose.foundation.layout.Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(host, style = MaterialTheme.typography.bodyLarge)
                            Text(user, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        androidx.compose.material3.IconButton(onClick = { logins.forget(host); list = logins.all() }) {
                            androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Default.Delete, stringResource(R.string.delete))
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) } },
    )
}

/** Deletes Dlora's temporary files and the browser's cached pages; says how much was freed. */
fun clearCache(context: android.content.Context): Long {
    val before = context.cacheDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    context.cacheDir.listFiles()?.forEach { it.deleteRecursively() }
    runCatching { android.webkit.WebView(context).apply { clearCache(true); destroy() } }
    return before
}
