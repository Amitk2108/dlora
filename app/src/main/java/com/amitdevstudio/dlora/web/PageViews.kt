package com.amitdevstudio.dlora.web

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stream
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.amitdevstudio.dlora.R
import com.amitdevstudio.dlora.browser.Media
import com.amitdevstudio.dlora.util.Files

// Reader mode, page source and media icons (moved here from the first, home-made browser).

/** Takes the article (or main content) text of a page for reader mode. */
internal const val READER_SCRIPT = """
(function () {
  var root = document.querySelector('article') || document.querySelector('main') || document.querySelector('[role=main]') || document.body;
  var parts = [];
  root.querySelectorAll('h1, h2, h3, p, li, blockquote, pre').forEach(function (e) {
    var t = (e.innerText || '').trim();
    if (t.length > 1) parts.push((/^H/.test(e.tagName) ? '# ' : '') + t);
  });
  return JSON.stringify({ title: document.title, text: parts.join('\n\n') });
})()"""

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ReaderSheet(title: String, text: String, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        LazyColumn(Modifier.padding(horizontal = 24.dp).navigationBarsPadding()) {
            item { Text(title, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(bottom = 16.dp)) }
            items(text.split("\n\n")) { para ->
                if (para.startsWith("# ")) Text(para.removePrefix("# "), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(vertical = 8.dp))
                else Text(para, style = MaterialTheme.typography.bodyLarge.copy(lineHeight = MaterialTheme.typography.bodyLarge.lineHeight * 1.2f),
                    modifier = Modifier.padding(bottom = 12.dp))
            }
        }
    }
}

/** The page's HTML, to read, copy or share. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SourceSheet(url: String, html: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.padding(horizontal = 16.dp).navigationBarsPadding()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.page_source), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                IconButton(onClick = { Files.copy(context, html) }) { Icon(Icons.Default.ContentCopy, stringResource(R.string.copy)) }
                IconButton(onClick = { Files.shareText(context, html) }) { Icon(Icons.Default.Share, stringResource(R.string.share)) }
            }
            Text(url, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            var find by remember { mutableStateOf("") }
            OutlinedTextField(find, { find = it }, singleLine = true, leadingIcon = { Icon(Icons.Default.Search, null) },
                placeholder = { Text(stringResource(R.string.find_in_source)) }, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp))
            // With a search, only the matching lines, numbered, so they can be found in the full source.
            val shown = if (find.isBlank()) html.take(200_000) else html.lines().withIndex().filter { it.value.contains(find, ignoreCase = true) }
                .take(2000).joinToString(System.lineSeparator()) { "${it.index + 1}: ${it.value.trim()}" }
            if (find.isNotBlank()) Text(stringResource(R.string.source_matches, shown.lines().count { it.isNotBlank() }), style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary)
            // shortcut: shows the first 200 000 characters; very large pages are better shared to an editor.
            androidx.compose.foundation.text.selection.SelectionContainer {
                Text(shown, style = MaterialTheme.typography.bodySmall.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace),
                    modifier = Modifier.fillMaxWidth().height(520.dp).verticalScroll(rememberScrollState()).horizontalScroll(rememberScrollState()))
            }
        }
    }
}

internal fun Media.Kind.icon(): ImageVector = when (this) {
    Media.Kind.VIDEO -> Icons.Default.Movie
    Media.Kind.AUDIO -> Icons.Default.MusicNote
    Media.Kind.STREAM -> Icons.Default.Stream
}
