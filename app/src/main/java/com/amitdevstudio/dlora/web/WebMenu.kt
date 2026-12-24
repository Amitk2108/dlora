package com.amitdevstudio.dlora.web

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.ChromeReaderMode
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddToHomeScreen
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.HideSource
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Password
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Cookie
import androidx.compose.material.icons.filled.DataObject
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FilterNone
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.OfflinePin
import androidx.compose.material.icons.filled.OndemandVideo
import androidx.compose.material.icons.filled.PictureInPicture
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Tab
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.TravelExplore
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.amitdevstudio.dlora.R
import com.amitdevstudio.dlora.app
import com.amitdevstudio.dlora.data.Settings.K
import com.amitdevstudio.dlora.ui.rememberHaptics

/** One tile of the menu: a Dlora action id, or "lightning:<action>" for the browser's own. */
private class Tile(val id: String, @param:StringRes val label: Int, val icon: ImageVector, val needsPage: Boolean = false, val badge: Int = 0)

/**
 * Dlora's browser menu: quick buttons, on/off chips, then the actions as tiles grouped by what they act on
 * (this page, media and files, tabs, the browser). Same abilities as other download-manager browsers, Dlora's own layout.
 */
@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun WebMenuSheet(a: WebActivity, onDismiss: () -> Unit) {
    val app = a.app
    val s = app.settings
    val feel = rememberHaptics()
    val web = remember { a.currentWebView() }
    val url = remember { web?.url.orEmpty() }
    val page = url.startsWith("http")
    val host = remember { android.net.Uri.parse(url).host.orEmpty() }
    val found = remember { FoundMedia.forPage(url).size }
    val all by app.downloads.downloads.collectAsState(emptyList())
    val running = all.count { it.isActive }
    fun run(id: String) {
        feel.click()
        onDismiss()
        if (id.startsWith("lightning:")) a.runLightningAction(id.removePrefix("lightning:"))
        else acr.browser.lightning.Lightning.host?.onMenuItem(a, id)
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 12.dp)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                IconButton(onClick = { run("lightning:BACK_ARROW") }, enabled = web?.canGoBack() == true) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) }
                IconButton(onClick = { run("lightning:FORWARD_ARROW") }, enabled = web?.canGoForward() == true) { Icon(Icons.AutoMirrored.Filled.ArrowForward, stringResource(R.string.forward)) }
                IconButton(onClick = { run("lightning:STAR") }, enabled = page) { Icon(Icons.Default.Star, stringResource(R.string.add_bookmark)) }
                IconButton(onClick = { run("lightning:RELOAD") }) { Icon(Icons.Default.Refresh, stringResource(R.string.reload)) }
                IconButton(onClick = { run("lightning:SHARE") }, enabled = page) { Icon(Icons.Default.Share, stringResource(R.string.share_link)) }
            }
            HorizontalDivider(Modifier.padding(vertical = 4.dp))
            // Most used first, least used last (owner, 14 Dec): two labelled rows of the everyday places, then the
            // switches, then each group with its own tiles in the same most-to-least order.
            Section(null, page, ::run, listOf(
                Tile("lightning:TABS", R.string.wm_sec_tabs, Icons.Default.Tab),
                Tile("lightning:NEW_TAB", R.string.wm_new_tab, Icons.Default.Add),
                Tile("lightning:HISTORY", R.string.history, Icons.Default.History),
                Tile("dlora", R.string.wm_downloads, Icons.Default.Download, badge = running),
                Tile("lightning:BOOKMARKS", R.string.bookmarks, Icons.Default.Bookmarks),
                Tile("media", R.string.wm_found_media, Icons.Default.OndemandVideo, true, badge = found),
                Tile("lightning:FIND", R.string.wm_find, Icons.Default.Search),
                Tile("lightning:NEW_INCOGNITO_TAB", R.string.wm_private_tab, Icons.Default.VisibilityOff),
            ))
            // Wrapping rows: every switch in sight, nothing to swipe sideways (a sideways swipe could flip one).
            androidx.compose.foundation.layout.FlowRow(Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip(R.string.wm_block_ads, s.adblock, Icons.Default.Shield) { s.set(K.ADBLOCK, it); web?.reload() }
                // Switches change in place; the menu stays open.
                fun act(id: String) = acr.browser.lightning.Lightning.host?.onMenuItem(a, id)
                if (page && s.adblock) Chip(R.string.wm_block_here, !app.blocker.isAllowed(host), null) { act("site_ads") }
                Chip(R.string.wm_desktop, web?.settings?.userAgentString?.contains("Mobile") == false, null) { a.runLightningAction("DESKTOP") }
                Chip(R.string.wm_detect_media, s.captureMedia, null) { s.set(K.CAPTURE_MEDIA, it) }
                Chip(R.string.wm_dark, s.browserDark, null) { s.set(K.BROWSER_DARK, it); web?.reload() }
                Chip(R.string.wm_bg_play, s.backgroundPlay, null) { s.set(K.BACKGROUND_PLAY, it) }
                Chip(R.string.javascript, web?.settings?.javaScriptEnabled ?: true, null) { act("javascript") }
            }
            Section(R.string.wm_sec_page, page, ::run, listOf(
                Tile("lightning:COPY_LINK", R.string.wm_copy, Icons.Default.ContentCopy, true),
                Tile("translate", R.string.wm_translate, Icons.Default.Translate, true),
                Tile("reader", R.string.wm_reader, Icons.AutoMirrored.Filled.ChromeReaderMode, true),
                Tile("save", R.string.wm_offline, Icons.Default.OfflinePin, true),
                Tile("print", R.string.wm_print, Icons.Default.Print, true),
                Tile("read_aloud", R.string.wm_listen, Icons.Default.RecordVoiceOver, true),
                Tile("open_app", R.string.wm_open_app, Icons.AutoMirrored.Filled.OpenInNew, true),
                Tile("other_browser", R.string.wm_other_browser, Icons.Default.Public, true),
                Tile("lightning:ADD_TO_HOME", R.string.wm_home_screen, Icons.Default.AddToHomeScreen, true),
                Tile("qr", R.string.wm_qr, Icons.Default.QrCode2, true),
                Tile("site", R.string.wm_site, Icons.Default.Lock, true),
                Tile("resources", R.string.wm_resources, Icons.Default.Inventory2, true),
                Tile("source", R.string.wm_source, Icons.Default.DataObject, true),
                Tile("source_with", R.string.wm_source_app, Icons.Default.Code, true),
                Tile("hide_element", R.string.wm_hide, Icons.Default.HideSource, true),
            ))
            Section(R.string.wm_sec_media, page, ::run, listOf(
                Tile("grabber", R.string.wm_all_files, Icons.Default.TravelExplore, true),
                Tile("fullscreen", R.string.wm_fullscreen, Icons.Default.Fullscreen, true),
                Tile("pip", R.string.wm_pip, Icons.Default.PictureInPicture, true),
            ))
            Section(R.string.wm_sec_tabs, page, ::run, listOf(
                Tile("clone", R.string.wm_duplicate, Icons.Default.FilterNone, true),
                Tile("clipboard", R.string.wm_copied_links, Icons.Default.ContentPaste),
                Tile("saved_pages", R.string.wm_saved, Icons.Default.FolderOpen),
                Tile("copy_tabs", R.string.wm_copy_tabs, Icons.Default.Link),
                Tile("bookmark_tabs", R.string.wm_bookmark_tabs, Icons.Default.BookmarkAdd),
                Tile("scan_qr", R.string.wm_scan_qr, Icons.Default.QrCodeScanner),
            ))
            Section(R.string.wm_sec_browser, page, ::run, listOf(
                Tile("lightning:SETTINGS", R.string.settings, Icons.Default.Settings),
                Tile("adblock_manage", R.string.wm_ad_blocking, Icons.Default.Tune),
                Tile("clear_data", R.string.wm_clear_data, Icons.Default.DeleteSweep),
                Tile("passwords", R.string.wm_passwords, Icons.Default.Password),
                Tile("cookies", R.string.wm_cookies, Icons.Default.Cookie),
                Tile("userscripts", R.string.wm_scripts, Icons.Default.Code),
                Tile("exit", R.string.wm_close_keep, Icons.AutoMirrored.Filled.ExitToApp),
                Tile("close_all", R.string.wm_close_all, Icons.Default.PowerSettingsNew),
            ))
        }
    }
}

@Composable
private fun Chip(@StringRes label: Int, on: Boolean, icon: ImageVector?, onChange: (Boolean) -> Unit) {
    var checked by remember { mutableStateOf(on) }
    val feel = rememberHaptics()
    FilterChip(
        selected = checked,
        onClick = { checked = !checked; feel.toggle(checked); onChange(checked) },
        label = { Text(stringResource(label)) },
        leadingIcon = if (checked) { { Icon(Icons.Default.Check, null, Modifier.size(FilterChipDefaults.IconSize)) } }
        else icon?.let { { Icon(it, null, Modifier.size(FilterChipDefaults.IconSize)) } },
    )
}

@Composable
private fun Section(@StringRes title: Int?, page: Boolean, onClick: (String) -> Unit, tiles: List<Tile>) {
    if (title != null) Text(stringResource(title), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 20.dp, top = 14.dp, bottom = 4.dp))
    tiles.chunked(4).forEach { row ->
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
            row.forEach { t ->
                val enabled = page || !t.needsPage
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).clickable(enabled = enabled) { onClick(t.id) }.padding(vertical = 8.dp, horizontal = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    val tint = if (enabled) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                    BadgedBox(badge = { if (t.badge > 0) Badge { Text("${t.badge}") } }) {
                        Box(Modifier.size(48.dp).clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = if (enabled) 1f else 0.4f)),
                            contentAlignment = Alignment.Center) { Icon(t.icon, null, tint = tint) }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(stringResource(t.label), style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center, maxLines = 2,
                        overflow = TextOverflow.Ellipsis, color = if (enabled) MaterialTheme.colorScheme.onSurface else tint)
                }
            }
            repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}
