package com.amitdevstudio.dlora.ui.main

import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.FolderOpen
import com.amitdevstudio.dlora.ui.rememberHaptics
import androidx.compose.material.icons.filled.BatteryAlert
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddLink
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.amitdevstudio.dlora.R
import com.amitdevstudio.dlora.app
import com.amitdevstudio.dlora.web.WebActivity
import com.amitdevstudio.dlora.data.db.Download
import com.amitdevstudio.dlora.data.db.Kind
import com.amitdevstudio.dlora.data.db.Status
import com.amitdevstudio.dlora.ui.details.Sparkline
import com.amitdevstudio.dlora.util.Category
import com.amitdevstudio.dlora.util.Files
import com.amitdevstudio.dlora.util.Format
import java.io.File
import kotlinx.coroutines.delay

/** A newer Dlora is on GitHub: one tap downloads it with Dlora itself. */
@Composable
fun UpdateBanner(version: String, onDownload: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(top = 8.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.primaryContainer).padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(R.string.update_available, version), style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.weight(1f))
        Button(onClick = onDownload) { Text(stringResource(R.string.download)) }
    }
}

/**
 * A slim card shown after Android stopped Dlora mid-download. When background use is already allowed it only offers
 * the phone maker's extra steps (the system has nothing more to ask), and it re-checks on return from Settings.
 */
@Composable
internal fun KillCard() {
    val context = LocalContext.current
    val s = context.app.settings
    var visible by remember { mutableStateOf(true) }
    if (!visible) return
    val power = context.getSystemService(android.os.PowerManager::class.java)
    var allowed by remember { mutableStateOf(power.isIgnoringBatteryOptimizations(context.packageName)) }
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
        allowed = power.isIgnoringBatteryOptimizations(context.packageName)
        onPauseOrDispose { }
    }
    fun dismiss() {
        s.set(com.amitdevstudio.dlora.data.Settings.K.KILL_HELP_DISMISSED, true)
        s.set(com.amitdevstudio.dlora.data.Settings.K.KILL_DETECTED, false)
        visible = false
    }
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.padding(horizontal = 12.dp, vertical = 6.dp).fillMaxWidth().clip(androidx.compose.foundation.shape.RoundedCornerShape(20.dp))
            .background(colors.tertiaryContainer).padding(start = 14.dp, top = 12.dp, bottom = 10.dp, end = 2.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(Modifier.size(36.dp).clip(androidx.compose.foundation.shape.CircleShape).background(colors.tertiary.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
            Icon(Icons.Default.BatteryAlert, null, Modifier.size(20.dp), tint = colors.tertiary)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.kill_title), style = MaterialTheme.typography.titleSmall, color = colors.onTertiaryContainer)
            Text(
                if (allowed) stringResource(R.string.kill_body_allowed, android.os.Build.MANUFACTURER.replaceFirstChar { it.uppercase() })
                else stringResource(R.string.kill_body_short),
                style = MaterialTheme.typography.bodySmall, color = colors.onTertiaryContainer.copy(alpha = 0.85f), modifier = Modifier.padding(top = 2.dp),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                if (!allowed) androidx.compose.material3.FilledTonalButton(
                    onClick = {
                        runCatching {
                            context.startActivity(
                                if (com.amitdevstudio.dlora.BuildConfig.PLAY) android.content.Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                                else android.content.Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, android.net.Uri.parse("package:${context.packageName}")),
                            )
                        }
                    },
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                ) { Text(stringResource(R.string.kill_allow)) }
                OutlinedButton(
                    onClick = { context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(com.amitdevstudio.dlora.download.KillWatch.helpUrl()))) },
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                ) { Text(stringResource(R.string.kill_steps_for, android.os.Build.MANUFACTURER.replaceFirstChar { it.uppercase() })) }
            }
        }
        IconButton(onClick = { dismiss() }) { Icon(Icons.Default.Close, stringResource(R.string.dismiss), tint = colors.onTertiaryContainer) }
    }
}

/** Once, while "All files access" is off: why it helps (any folder, resume after reinstall), Allow or Not now. */
@Composable
internal fun StorageCard() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("state", android.content.Context.MODE_PRIVATE) }
    var allowed by remember { mutableStateOf(com.amitdevstudio.dlora.util.StorageAccess.granted()) }
    var dismissed by remember { mutableStateOf(prefs.getBoolean("storage_card_dismissed", false)) }
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
        allowed = com.amitdevstudio.dlora.util.StorageAccess.granted()
        onPauseOrDispose { }
    }
    if (allowed || dismissed) return
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.padding(horizontal = 12.dp, vertical = 6.dp).fillMaxWidth().clip(androidx.compose.foundation.shape.RoundedCornerShape(20.dp))
            .background(colors.secondaryContainer).padding(start = 14.dp, top = 12.dp, bottom = 10.dp, end = 2.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(Modifier.size(36.dp).clip(androidx.compose.foundation.shape.CircleShape).background(colors.primary.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
            Icon(Icons.Default.FolderOpen, null, Modifier.size(20.dp), tint = colors.primary)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.storage_card_title), style = MaterialTheme.typography.titleSmall, color = colors.onSecondaryContainer)
            Text(stringResource(R.string.storage_card_body), style = MaterialTheme.typography.bodySmall, color = colors.onSecondaryContainer.copy(alpha = 0.85f),
                modifier = Modifier.padding(top = 2.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                androidx.compose.material3.FilledTonalButton(onClick = { com.amitdevstudio.dlora.util.StorageAccess.open(context) },
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp, vertical = 6.dp)) { Text(stringResource(R.string.kill_allow)) }
                androidx.compose.material3.TextButton(onClick = { prefs.edit().putBoolean("storage_card_dismissed", true).apply(); dismissed = true }) {
                    Text(stringResource(R.string.not_now))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun EmptyState(isFiltered: Boolean, onAdd: () -> Unit, onPaste: (() -> Unit)?) {
    Column(Modifier.fillMaxWidth().padding(top = 56.dp, start = 24.dp, end = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(128.dp).clip(MaterialShapes.Cookie9Sided.toShape()).background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Default.Download, null, Modifier.size(56.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
        }
        Spacer(Modifier.height(24.dp))
        Text(
            stringResource(if (isFiltered) R.string.empty_filter else R.string.empty_title),
            style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center,
        )
        if (!isFiltered) {
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.empty_body), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(24.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (onPaste != null) OutlinedButton(onClick = onPaste) {
                    Icon(Icons.Default.ContentPaste, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.paste_link))
                }
                Button(onClick = onAdd) {
                    Icon(Icons.Default.Add, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.add_download))
                }
            }
        }
    }
}

/** For screens that want the download being shown. */
fun List<Download>.byId(id: Long) = firstOrNull { it.id == id }

internal fun startOfDay(): Long = java.util.Calendar.getInstance().apply {
    set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0); set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
}.timeInMillis

/** The "+" menu: every way a download can start. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AddMenuSheet(onDismiss: () -> Unit, onAdd: () -> Unit, onPaste: (() -> Unit)?, onImportFile: () -> Unit, onTorrentFile: () -> Unit, onBrowser: () -> Unit,
                          onScanQr: () -> Unit = {}, onQrPicture: () -> Unit = {}) {
    val feel = rememberHaptics()
    androidx.compose.material3.ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.navigationBarsPadding().padding(bottom = 12.dp)) {
            Text(stringResource(R.string.add_download), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(start = 24.dp, bottom = 8.dp))
            @Composable
            fun Option(icon: androidx.compose.ui.graphics.vector.ImageVector, title: Int, summary: Int, color: Long, enabled: Boolean = true, onClick: () -> Unit) =
                androidx.compose.material3.ListItem(
                    headlineContent = { Text(stringResource(title)) },
                    supportingContent = { Text(stringResource(summary)) },
                    leadingContent = {
                        val c = androidx.compose.ui.graphics.Color(color)
                        Box(Modifier.size(44.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(14.dp)).background(c.copy(alpha = 0.18f)),
                            contentAlignment = Alignment.Center) { Icon(icon, null, tint = c) }
                    },
                    colors = androidx.compose.material3.ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
                    modifier = Modifier.clickable(enabled = enabled) { feel.click(); onDismiss(); onClick() }.alpha(if (enabled) 1f else 0.5f),
                )
            Option(Icons.Default.AddLink, R.string.add_link, R.string.add_link_sum, 0xFF3B82F6, onClick = onAdd)
            Option(Icons.Default.ContentPaste, R.string.paste_link, R.string.paste_link_sum, 0xFFF59E0B, enabled = onPaste != null) { onPaste?.invoke() }
            Option(Icons.Default.Description, R.string.import_links_file, R.string.import_links_file_sum, 0xFF22C55E, onClick = onImportFile)
            Option(com.amitdevstudio.dlora.ui.DloraIcons.Magnet, R.string.open_torrent, R.string.open_torrent_sum, 0xFF06B6D4, onClick = onTorrentFile)
            Option(Icons.Default.QrCodeScanner, R.string.scan_qr, R.string.scan_qr_sum, 0xFFEC4899, onClick = onScanQr)
            Option(Icons.Default.Image, R.string.qr_picture, R.string.qr_picture_sum, 0xFF14B8A6, onClick = onQrPicture)
            Option(Icons.Default.Public, R.string.open_browser, R.string.open_browser_sum, 0xFF8B5CF6, onClick = onBrowser)
        }
    }
}
