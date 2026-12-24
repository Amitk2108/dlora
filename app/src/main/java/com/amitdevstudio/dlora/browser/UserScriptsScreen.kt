package com.amitdevstudio.dlora.browser

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.amitdevstudio.dlora.R
import com.amitdevstudio.dlora.app
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun UserScriptsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val store = context.app.userScripts
    val scope = rememberCoroutineScope()
    var version by remember { mutableIntStateOf(0) }
    var link by remember { mutableStateOf("") }
    val scripts = remember(version) { store.all() }
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text(stringResource(R.string.userscripts)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
                scrollBehavior = scroll,
            )
        },
    ) { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxSize(), contentPadding = PaddingValues(16.dp)) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(link, { link = it }, label = { Text(stringResource(R.string.userscript_link)) }, singleLine = true, modifier = Modifier.weight(1f))
                    Spacer(Modifier.width(8.dp))
                    Button(enabled = link.startsWith("http"), onClick = {
                        scope.launch {
                            val r = withContext(Dispatchers.IO) { runCatching { store.installFrom(context.app.downloads.httpClient(), link.trim()) } }
                            Toast.makeText(context, r.fold({ context.getString(R.string.userscript_installed, it.name) }, { it.message ?: "error" }), Toast.LENGTH_LONG).show()
                            link = ""
                            version++
                        }
                    }) { Text(stringResource(R.string.install)) }
                }
                Spacer(Modifier.height(16.dp))
                if (scripts.isEmpty()) Text(stringResource(R.string.userscripts_empty), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            items(scripts, key = { it.id }) { s ->
                var on by remember(s.id, version) { mutableStateOf(store.enabled(s.id)) }
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(20.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerLow).padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(s.name + if (s.version.isNotBlank()) "  ${s.version}" else "", style = MaterialTheme.typography.titleMedium)
                        if (s.description.isNotBlank()) Text(s.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text((s.matches + s.includes).take(3).joinToString("  "), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                    }
                    Switch(on, onCheckedChange = { on = it; store.setEnabled(s.id, it) })
                    IconButton(onClick = { store.remove(s.id); version++ }) { Icon(Icons.Default.Delete, stringResource(R.string.delete)) }
                }
            }
        }
    }
}
