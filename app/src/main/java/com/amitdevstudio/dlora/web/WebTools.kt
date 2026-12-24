package com.amitdevstudio.dlora.web

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.OfflinePin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.amitdevstudio.dlora.R
import com.amitdevstudio.dlora.app
import com.amitdevstudio.dlora.browser.PageTools
import com.amitdevstudio.dlora.browser.Site
import com.amitdevstudio.dlora.browser.SiteSettings
import com.amitdevstudio.dlora.capture.CaptureActivity
import com.amitdevstudio.dlora.data.db.Status
import com.amitdevstudio.dlora.util.Files
import kotlinx.coroutines.launch

private val RESOURCE_TYPES = listOf(
    "media" to R.string.res_media, "page" to R.string.res_page, "image" to R.string.res_image, "script" to R.string.res_script,
    "style" to R.string.res_style, "font" to R.string.res_font, "data" to R.string.res_data, "other" to R.string.res_other,
)

/** Everything the page loaded, by type: download, copy or open each. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ResourcesSheet(a: WebActivity, onDismiss: () -> Unit) {
    val web = remember { a.currentWebView() }
    val page = remember { web?.url.orEmpty() }
    val all = remember { PageResources.forPage(page) }
    var type by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    var picked by remember { mutableStateOf<PageResource?>(null) }
    val shown = all.filter { (type == null || it.type == type) && (query.isBlank() || it.url.contains(query, ignoreCase = true)) }
    fun download(r: PageResource) {
        onDismiss()
        a.startActivity(CaptureActivity.fromBrowser(a, r.url, null, web?.headersFor(r.url).orEmpty(), page, web?.title))
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.padding(horizontal = 16.dp).navigationBarsPadding()) {
            Text(stringResource(R.string.page_resources), style = MaterialTheme.typography.titleLarge)
            Text(stringResource(R.string.resources_count, shown.size), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedTextField(query, { query = it }, singleLine = true, leadingIcon = { Icon(Icons.Default.Search, null) },
                placeholder = { Text(stringResource(R.string.search)) }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(type == null, { type = null }, { Text(stringResource(R.string.filter_all) + " ${all.size}") })
                RESOURCE_TYPES.forEach { (key, label) ->
                    val n = all.count { it.type == key }
                    if (n > 0) FilterChip(type == key, { type = if (type == key) null else key }, { Text(stringResource(label) + " $n") })
                }
            }
            if (all.isEmpty()) Text(stringResource(R.string.no_resources_yet), color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 24.dp))
            LazyColumn(Modifier.weight(1f, fill = false)) {
                items(shown, key = { it.url }) { r ->
                    Row(Modifier.fillMaxWidth().clickable { picked = r }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(RESOURCE_TYPES.firstOrNull { it.first == r.type }?.second ?: R.string.res_other), style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(MaterialTheme.colorScheme.tertiaryContainer).padding(horizontal = 6.dp, vertical = 2.dp))
                        Spacer(Modifier.size(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(r.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(r.url, style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace), maxLines = 2,
                                overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = { download(r) }) { Icon(Icons.Default.Download, stringResource(R.string.download)) }
                    }
                    HorizontalDivider()
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
    picked?.let { r ->
        AlertDialog(
            onDismissRequest = { picked = null },
            title = { Text(r.name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
            text = { Text(r.url, style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)) },
            confirmButton = { TextButton(onClick = { picked = null; download(r) }) { Text(stringResource(R.string.download)) } },
            dismissButton = {
                Row {
                    TextButton(onClick = { picked = null; Files.copy(a, r.url) }) { Text(stringResource(R.string.copy_link)) }
                    TextButton(onClick = { picked = null; onDismiss(); WebActivity.open(a, r.url) }) { Text(stringResource(R.string.open_in_new_tab)) }
                }
            },
        )
    }
}

/** Which kinds of browsing data to wipe. */
@Composable
fun ClearDataDialog(a: WebActivity, onDismiss: () -> Unit) {
    var history by remember { mutableStateOf(true) }
    var cookies by remember { mutableStateOf(false) }
    var cache by remember { mutableStateOf(true) }
    var storage by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    @Composable
    fun Choice(@StringRes label: Int, on: Boolean, set: (Boolean) -> Unit) =
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { set(!on) }, verticalAlignment = Alignment.CenterVertically) {
            Checkbox(on, set)
            Text(stringResource(label))
        }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.clear_browsing_data)) },
        text = {
            Column {
                Choice(R.string.clear_history, history) { history = it }
                Choice(R.string.clear_cookies, cookies) { cookies = it }
                Choice(R.string.clear_cache, cache) { cache = it }
                Choice(R.string.clear_storage, storage) { storage = it }
            }
        },
        confirmButton = {
            TextButton(enabled = history || cookies || cache || storage, onClick = {
                onDismiss()
                scope.launch {
                    a.clearBrowsingData(history, cookies, cache, storage)
                    Files.toast(a, R.string.data_cleared)
                }
            }) { Text(stringResource(R.string.clear)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** This site's own JavaScript and images, its ads, and wiping what it stored. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SiteSheet(a: WebActivity, onDismiss: () -> Unit) {
    val web = remember { a.currentWebView() }
    val url = remember { web?.url.orEmpty() }
    val host = SiteSettings.hostOf(url) ?: return onDismiss()
    val app = a.app
    val store = app.siteSettings
    var site by remember { mutableStateOf(store.sites[host] ?: Site()) }
    var ads by remember { mutableStateOf(!app.blocker.isAllowed(host)) }
    fun save(new: Site) {
        site = new
        store.set(host, new)
        web?.reload()
    }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(horizontal = 20.dp).navigationBarsPadding().padding(bottom = 16.dp)) {
            Text(stringResource(R.string.site_settings), style = MaterialTheme.typography.titleLarge)
            Text(host, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            TriChoice(R.string.javascript, site.js) { save(site.copy(js = it)) }
            TriChoice(R.string.show_images, site.images) { save(site.copy(images = it)) }
            Row(Modifier.fillMaxWidth().padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.popups_always_here), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                Switch(site.popups == true, { save(site.copy(popups = it.takeIf { on -> on })) })
            }
            if (app.settings.adblock) Row(Modifier.fillMaxWidth().padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.block_ads_here), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                Switch(ads, { on ->
                    ads = on
                    val list = app.settings.adblockAllow.toMutableSet()
                    if (on) list.removeAll { host == it || host.endsWith(".$it") } else list += host
                    app.settings.setAdblockAllow(list)
                    web?.reload()
                })
            }
            Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = {
                    clearSite(url)
                    Files.toast(a, R.string.data_cleared)
                    web?.reload()
                }) { Text(stringResource(R.string.site_clear_data)) }
                TextButton(onClick = { save(Site()) }, enabled = site != Site()) { Text(stringResource(R.string.site_reset)) }
            }
        }
    }
}

/** Removes one site's cookies and stored data (local storage, databases, cache storage). */
private fun clearSite(url: String) {
    val uri = android.net.Uri.parse(url)
    val origin = "${uri.scheme}://${uri.host}" + if (uri.port > 0) ":${uri.port}" else ""
    android.webkit.WebStorage.getInstance().deleteOrigin(origin)
    val cookies = android.webkit.CookieManager.getInstance()
    // A cookie is removed by setting it again, expired, on the same site.
    cookies.getCookie(url)?.split(';')?.map { it.substringBefore('=').trim() }?.filter { it.isNotEmpty() }?.forEach { name ->
        val host = uri.host.orEmpty()
        listOf(host, ".$host", ".${host.split('.').takeLast(2).joinToString(".")}").distinct().forEach { domain ->
            cookies.setCookie(url, "$name=; Expires=Thu, 01 Jan 1970 00:00:00 GMT; Domain=$domain; Path=/")
        }
        cookies.setCookie(url, "$name=; Expires=Thu, 01 Jan 1970 00:00:00 GMT; Path=/")
    }
    cookies.flush()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TriChoice(@StringRes title: Int, value: Boolean?, onChange: (Boolean?) -> Unit) {
    Text(stringResource(title), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 16.dp, bottom = 6.dp))
    val options = listOf(null to R.string.site_default, true to R.string.site_on, false to R.string.site_off)
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        options.forEachIndexed { i, (v, label) ->
            SegmentedButton(selected = value == v, onClick = { onChange(v) }, shape = SegmentedButtonDefaults.itemShape(i, options.size)) { Text(stringResource(label)) }
        }
    }
}

/** Pages kept with "Save offline": view them, open the live page, share or delete. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SavedPagesSheet(a: WebActivity, onDismiss: () -> Unit) {
    val manager = a.app.downloads
    val all by manager.downloads.collectAsState(emptyList())
    val pages = all.filter { it.status == Status.DONE && it.fileName.endsWith(".mht", ignoreCase = true) }
    fun view(file: java.io.File) {
        onDismiss()
        a.currentWebView()?.loadUrl(android.net.Uri.fromFile(file).toString())
    }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(horizontal = 16.dp).navigationBarsPadding().padding(bottom = 16.dp)) {
            Text(stringResource(R.string.saved_pages), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(bottom = 8.dp))
            if (pages.isEmpty()) Text(stringResource(R.string.saved_pages_none), color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 24.dp))
            LazyColumn(Modifier.weight(1f, fill = false)) {
                items(pages, key = { it.id }) { d ->
                    val file = java.io.File(d.dir, d.fileName)
                    var more by remember { mutableStateOf(false) }
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { view(file) }.padding(start = 4.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.OfflinePin, null, tint = MaterialTheme.colorScheme.primary)
                        Column(Modifier.weight(1f).padding(start = 12.dp)) {
                            Text(d.fileName.removeSuffix(".mht"), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            d.referer?.let { Text(it, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        }
                        Box {
                            IconButton(onClick = { more = true }) { Icon(Icons.Default.MoreVert, stringResource(R.string.more)) }
                            DropdownMenu(more, { more = false }) {
                                DropdownMenuItem(text = { Text(stringResource(R.string.view_offline)) }, onClick = { more = false; view(file) })
                                d.referer?.let { live -> DropdownMenuItem(text = { Text(stringResource(R.string.view_live)) }, onClick = { more = false; onDismiss(); WebActivity.open(a, live) }) }
                                DropdownMenuItem(text = { Text(stringResource(R.string.share)) }, onClick = { more = false; Files.share(a, listOf(file)) })
                                DropdownMenuItem(text = { Text(stringResource(R.string.delete)) }, onClick = { more = false; manager.delete(listOf(d.id), withFiles = true) })
                            }
                        }
                    }
                }
            }
        }
    }
}

/** At the bottom of the window (the overlay's own view sits at the top), letting taps through to the page. */
private object AtBottom : androidx.compose.ui.window.PopupPositionProvider {
    override fun calculatePosition(anchorBounds: androidx.compose.ui.unit.IntRect, windowSize: androidx.compose.ui.unit.IntSize,
        layoutDirection: androidx.compose.ui.unit.LayoutDirection, popupContentSize: androidx.compose.ui.unit.IntSize) =
        androidx.compose.ui.unit.IntOffset(0, windowSize.height - popupContentSize.height)
}

/** "Pop-up blocked on site": open it once, always allow the site, or let it go (it also goes by itself). */
@Composable
fun PopupBar(a: WebActivity) {
    val p = a.blockedPopup ?: return
    if (a.picking) return
    androidx.compose.runtime.LaunchedEffect(p) {
        kotlinx.coroutines.delay(15_000)
        if (a.blockedPopup === p) a.blockedPopup = null
    }
    Popup(popupPositionProvider = AtBottom, properties = PopupProperties(focusable = false)) {
        // Not the tonal button's own colour, so "Open it" stands out from the bar.
        Surface(color = MaterialTheme.colorScheme.surfaceContainerHighest, shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)) {
            Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp)) {
                Text(stringResource(R.string.popup_blocked, p.host), style = MaterialTheme.typography.bodyMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                    TextButton(onClick = { a.blockedPopup = null }) { Text(stringResource(R.string.close)) }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = { a.allowPopup(always = true) }) { Text(stringResource(R.string.popup_always)) }
                    FilledTonalButton(onClick = { a.allowPopup(always = false) }) { Text(stringResource(R.string.popup_open)) }
                }
            }
        }
    }
}

/**
 * "Hide an element": taps on the page outline what is under the finger; this bar (it lets taps through to the page)
 * offers Bigger (the box around it), Hide and Cancel.
 */
@Composable
fun PickerBar(a: WebActivity) {
    if (!a.picking) return
    Popup(popupPositionProvider = AtBottom, properties = PopupProperties(focusable = false)) {
        Surface(color = MaterialTheme.colorScheme.tertiaryContainer, shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)) {
            Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp)) {
                Text(a.picked?.second ?: stringResource(R.string.pick_hint), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onTertiaryContainer)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                    TextButton(onClick = { a.stopPicking(hide = false) }) { Text(stringResource(R.string.cancel)) }
                    Spacer(Modifier.weight(1f))
                    TextButton(enabled = a.picked != null, onClick = { a.currentWebView()?.evaluateJavascript(PageTools.PICK_PARENT, null) }) {
                        Text(stringResource(R.string.pick_bigger))
                    }
                    FilledTonalButton(enabled = a.picked != null, onClick = { a.stopPicking(hide = true) }) { Text(stringResource(R.string.pick_hide)) }
                }
            }
        }
    }
}
