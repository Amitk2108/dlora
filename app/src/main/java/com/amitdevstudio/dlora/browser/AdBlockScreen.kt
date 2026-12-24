package com.amitdevstudio.dlora.browser

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.HideSource
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.amitdevstudio.dlora.R
import com.amitdevstudio.dlora.app
import com.amitdevstudio.dlora.data.Settings.K
import com.amitdevstudio.dlora.ui.theme.StatusColors
import com.amitdevstudio.dlora.util.Files
import com.amitdevstudio.dlora.util.Format
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Ad-block hosts and filters, in one screen: on/off with the rule count, the filter lists (each with its
 * rules and last update, add your own or a suggested one), your own filters, allowed sites and hidden elements.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdBlockScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val app = context.app
    val s = app.settings
    val blocker = app.blocker
    val scope = rememberCoroutineScope()
    var version by remember { mutableIntStateOf(0) }
    var on by remember { mutableStateOf(s.adblock) }
    var lists by remember { mutableStateOf<List<Blocker.ListInfo>>(emptyList()) }
    var rules by remember { mutableIntStateOf(0) }
    var updating by remember { mutableStateOf(false) }
    var adding by remember { mutableStateOf(false) }
    var allowAdding by remember { mutableStateOf(false) }
    var custom by remember { mutableStateOf("") }
    var resetting by remember { mutableStateOf(false) }
    /** Lists were switched on or off since the last update. */
    var changed by remember { mutableStateOf(false) }
    val feel = com.amitdevstudio.dlora.ui.rememberHaptics()
    LaunchedEffect(version) {
        withContext(Dispatchers.IO) {
            lists = blocker.lists()
            rules = blocker.ruleCount
            if (version == 0) custom = blocker.customRules()
        }
    }
    fun update(force: Boolean = false) {
        updating = true
        changed = false
        scope.launch {
            val n = withContext(Dispatchers.IO) { runCatching { blocker.update(force) }.getOrDefault(0) }
            updating = false
            version++
            android.widget.Toast.makeText(context, context.getString(R.string.adblock_updated, n), android.widget.Toast.LENGTH_SHORT).show()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.adblock_title)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
                actions = {
                    IconButton(onClick = { update() }, enabled = !updating) { Icon(Icons.Default.Refresh, stringResource(R.string.adblock_update)) }
                },
            )
        },
    ) { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxSize(), contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                val green = StatusColors.done()
                val tint by animateColorAsState(if (on) green else MaterialTheme.colorScheme.outline, label = "shield")
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp))
                        .background(Brush.linearGradient(listOf(tint.copy(alpha = 0.22f), MaterialTheme.colorScheme.primaryContainer)))
                        .padding(18.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(56.dp).clip(CircleShape).background(tint.copy(alpha = 0.2f)), contentAlignment = Alignment.Center) {
                            Icon(if (on) Icons.Default.VerifiedUser else Icons.Default.Shield, null, Modifier.size(30.dp), tint = tint)
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(if (on) R.string.adblock_on else R.string.adblock_off), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            Text(stringResource(R.string.adblock_stats, Format.count(rules.toLong()), Format.count(blocker.blocked.get().toLong())),
                                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(on, { feel.toggle(it); on = it; s.set(K.ADBLOCK, it) })
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        FilledTonalButton(onClick = { update() }, enabled = !updating) {
                            if (updating) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp) else Icon(Icons.Default.Refresh, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.adblock_update))
                        }
                        TextButton(onClick = { update(force = true) }, enabled = !updating) { Text(stringResource(R.string.ab_update_all)) }
                    }
                }
            }
            item { SectionTitle(Icons.Default.FilterList, R.string.adblock_lists) }
            // The lists grouped by what they block; each switch turns one on or off (it downloads on the next update).
            val groups = listOf(
                FilterSource.Group.ADS to R.string.ab_group_ads, FilterSource.Group.PRIVACY to R.string.ab_group_privacy,
                FilterSource.Group.ANNOYANCES to R.string.ab_group_annoyances, FilterSource.Group.SECURITY to R.string.ab_group_security,
                FilterSource.Group.REGIONAL to R.string.ab_group_regional, null to R.string.ab_group_yours,
            )
            groups.forEach { (group, title) ->
                val rows = lists.filter { it.source?.group == group }
                if (rows.isEmpty()) return@forEach
                item(key = "g-$title") {
                    Text(stringResource(title), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 8.dp, top = 8.dp))
                }
                items(rows, key = { it.url }) { l ->
                    var checked by remember(l.url, l.on) { mutableStateOf(l.on) }
                    Card {
                        Column(Modifier.weight(1f)) {
                            Text(l.source?.name ?: l.url.substringAfter("://").substringBefore('/'), style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                if (l.updated == null) stringResource(R.string.adblock_never)
                                else stringResource(R.string.ab_list_info, Format.count(l.rules.toLong()), Format.size(l.bytes), Format.date(l.updated)),
                                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (l.source == null) Text(l.url, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        if (l.source == null) IconButton(onClick = { blocker.removeList(l.url); version++ }) { Icon(Icons.Default.Delete, stringResource(R.string.delete)) }
                        Switch(checked, { feel.toggle(it); checked = it; blocker.setListOn(l.url, it); changed = true })
                        Spacer(Modifier.width(8.dp))
                    }
                }
            }
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { adding = true }) {
                        Icon(Icons.Default.Add, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.adblock_add_list))
                    }
                    if (changed) FilledTonalButton(onClick = { update() }, enabled = !updating) { Text(stringResource(R.string.ab_apply)) }
                }
            }
            item { SectionTitle(Icons.Default.EditNote, R.string.adblock_my_filters) }
            item {
                Column {
                    OutlinedTextField(custom, { custom = it }, minLines = 3, maxLines = 8, modifier = Modifier.fillMaxWidth(),
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        placeholder = { Text("ads.example.com\n||tracker.example.net^\nexample.com##.banner") },
                        supportingText = { Text(stringResource(R.string.adblock_my_filters_help)) })
                    TextButton(onClick = {
                        scope.launch {
                            withContext(Dispatchers.IO) { blocker.setCustomRules(custom) }
                            version++
                            Files.toast(context, R.string.saved)
                        }
                    }) { Text(stringResource(R.string.save)) }
                }
            }
            item { SectionTitle(Icons.Default.Public, R.string.adblock_allowed) }
            val allowed = s.adblockAllow.sorted()
            if (allowed.isEmpty()) item { Hint(stringResource(R.string.adblock_allowed_none)) }
            items(allowed, key = { "allow-$it" }) { host ->
                Card {
                    Icon(Icons.Default.Public, null, tint = StatusColors.waiting())
                    Spacer(Modifier.width(12.dp))
                    Text(host, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    IconButton(onClick = { s.setAdblockAllow(s.adblockAllow - host); version++ }) { Icon(Icons.Default.Delete, stringResource(R.string.delete)) }
                }
            }
            item { TextButton(onClick = { allowAdding = true }) { Icon(Icons.Default.Add, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.adblock_allow_site)) } }
            item { SectionTitle(Icons.Default.HideSource, R.string.adblock_hidden) }
            val picked = blocker.picked()
            if (picked.isEmpty()) item { Hint(stringResource(R.string.adblock_hidden_none)) }
            items(picked, key = { "hide-${it.first}-${it.second}" }) { rule ->
                Card {
                    Icon(Icons.Default.HideSource, null, tint = MaterialTheme.colorScheme.tertiary)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(rule.first, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(rule.second, style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace), color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    IconButton(onClick = { blocker.removePicked(rule); version++ }) { Icon(Icons.Default.Delete, stringResource(R.string.delete)) }
                }
            }
            item {
                TextButton(onClick = { resetting = true }, modifier = Modifier.padding(top = 8.dp)) {
                    Icon(Icons.Default.RestartAlt, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.adblock_reset))
                }
            }
        }
    }

    if (adding) UrlDialog(R.string.adblock_add_list, "https://", onDismiss = { adding = false }) { url ->
        adding = false
        if (url.startsWith("http")) { blocker.addList(url.trim()); update() }
    }
    if (allowAdding) UrlDialog(R.string.adblock_allow_site, "example.com", onDismiss = { allowAdding = false }) { text ->
        allowAdding = false
        val host = text.trim().substringAfter("://").substringBefore('/').removePrefix("www.").lowercase()
        if (host.isNotBlank()) { s.setAdblockAllow(s.adblockAllow + host); version++ }
    }
    if (resetting) AlertDialog(
        onDismissRequest = { resetting = false },
        title = { Text(stringResource(R.string.adblock_reset)) },
        text = { Text(stringResource(R.string.adblock_reset_text)) },
        confirmButton = {
            TextButton(onClick = {
                resetting = false
                blocker.reset()
                custom = ""
                s.setAdblockAllow(emptySet())
                update()
            }) { Text(stringResource(R.string.adblock_reset)) }
        },
        dismissButton = { TextButton(onClick = { resetting = false }) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun SectionTitle(icon: ImageVector, label: Int) = Row(Modifier.padding(start = 6.dp, top = 14.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
    Icon(icon, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
    Spacer(Modifier.width(8.dp))
    Text(stringResource(label), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
}

@Composable
private fun Card(content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) = Row(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(MaterialTheme.colorScheme.surfaceContainerLow).padding(start = 14.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
    verticalAlignment = Alignment.CenterVertically, content = content,
)

@Composable
private fun Hint(text: String) = Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 8.dp))

@Composable
private fun UrlDialog(title: Int, hint: String, onDismiss: () -> Unit, onOk: (String) -> Unit) {
    var text by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(title)) },
        text = { OutlinedTextField(text, { text = it }, singleLine = true, placeholder = { Text(hint) }, modifier = Modifier.fillMaxWidth()) },
        confirmButton = { TextButton(onClick = { onOk(text) }, enabled = text.isNotBlank()) { Text(stringResource(R.string.add_short)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
