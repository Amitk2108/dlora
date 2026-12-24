package com.amitdevstudio.dlora.ui.settings

import androidx.compose.material.icons.filled.ViewList
import androidx.compose.material.icons.filled.CurrencyRupee
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.RssFeed
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Balance
import androidx.compose.material.icons.filled.SdStorage
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.Download
import android.annotation.SuppressLint
import android.app.TimePickerDialog
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.PowerManager
import android.provider.DocumentsContract
import android.provider.Settings as AndroidSettings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.AppShortcut
import androidx.compose.material.icons.filled.AutoDelete
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.BatteryAlert
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.BatterySaver
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.BubbleChart
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.CallSplit
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ClearAll
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ColorLens
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Cookie
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DataUsage
import androidx.compose.material.icons.filled.NetworkCell
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.FilterNone
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.FormatSize
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.HideSource
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Lan
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.MergeType
import androidx.compose.material.icons.filled.Message
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Numbers
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Password
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.PlaylistRemove
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.SdCard
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Summarize
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Troubleshoot
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Update
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.filled.ViewStream
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material.icons.filled.VpnLock
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WrapText
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.amitdevstudio.dlora.BuildConfig
import com.amitdevstudio.dlora.R
import com.amitdevstudio.dlora.app
import com.amitdevstudio.dlora.browser.AdBlockVpn
import com.amitdevstudio.dlora.data.Settings.K
import com.amitdevstudio.dlora.download.Scheduler
import com.amitdevstudio.dlora.download.Sounds
import com.amitdevstudio.dlora.util.Files
import com.amitdevstudio.dlora.util.Format
import com.amitdevstudio.dlora.util.Lang
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Hook for later features to add their own settings sections (torrents, browser, ad blocker...). */
var extraSettings: List<@Composable () -> Unit> = emptyList()

@SuppressLint("BatteryLife")
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val s = context.app.settings
    val version by s.changes.collectAsStateWithLifecycle()
    val str = { id: Int -> context.getString(id) }
    val scope = rememberCoroutineScope()
    var licences by remember { mutableStateOf(false) }
    val backup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            val r = runCatching { com.amitdevstudio.dlora.data.Backup.export(context, uri) }
            Toast.makeText(context, if (r.isSuccess) context.getString(R.string.backup_saved) else r.exceptionOrNull()?.message, Toast.LENGTH_LONG).show()
        }
    }
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            val r = runCatching { com.amitdevstudio.dlora.data.Backup.import(context, uri) }
            Toast.makeText(context, r.fold({ context.getString(R.string.backup_restored, it) }, { it.message }), Toast.LENGTH_LONG).show()
        }
    }
    val importCookies = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        val text = runCatching { context.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() } }.getOrNull().orEmpty()
        val n = com.amitdevstudio.dlora.data.Cookies.importNetscape(text)
        Toast.makeText(context, context.getString(R.string.cookies_imported, n), Toast.LENGTH_SHORT).show()
    }
    val importLinks = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        val text = runCatching { context.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() } }.getOrNull().orEmpty()
        context.startActivity(Intent(context, com.amitdevstudio.dlora.MainActivity::class.java).setAction(com.amitdevstudio.dlora.MainActivity.ACTION_ADD)
            .putExtra(Intent.EXTRA_TEXT, text).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        val path = uri?.let(::treeToPath) ?: return@rememberLauncherForActivityResult
        val dir = File(path)
        if (dir.canWrite() || dir.mkdirs()) s.set(K.FOLDER, path)
        else if (!BuildConfig.PLAY && Build.VERSION.SDK_INT >= 30 && !Environment.isExternalStorageManager()) {
            s.set(K.FOLDER, path)
            context.startActivity(Intent(AndroidSettings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:${context.packageName}")))
        } else Files.toast(context, R.string.folder_not_writable)
    }

    val vpnConsent = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == android.app.Activity.RESULT_OK) AdBlockVpn.start(context) else s.set(K.ADBLOCK_VPN, false)
    }
    var soundEvent by remember { mutableStateOf<String?>(null) }
    val pickSound = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val event = soundEvent ?: return@rememberLauncherForActivityResult
        if (r.resultCode == android.app.Activity.RESULT_OK) {
            @Suppress("DEPRECATION")
            val uri = r.data?.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            s.set(K.SOUND_PREFIX + event, uri?.toString() ?: "")
        }
    }
    fun soundName(event: String) = s.sound(event).takeIf { it.isNotBlank() }
        ?.let { runCatching { RingtoneManager.getRingtone(context, Uri.parse(it))?.getTitle(context) }.getOrNull() } ?: str(R.string.none)

    val pickMoveFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        uri?.let(::treeToPath)?.let { s.set(K.MOVE_DONE_TO, it) }
    }

    fun pickTime(key: String, current: Int) {
        val now = if (current >= 0) current else 120
        TimePickerDialog(context, { _, h, m -> s.set(key, h * 60 + m); Scheduler.arm(context); context.app.downloads.schedule() },
            now / 60, now % 60, true).show()
    }

    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    var query by rememberSaveable { mutableStateOf("") }
    var searching by rememberSaveable { mutableStateOf(false) }
    /** The section opened from the settings home (its title); null shows the home. */
    var section by rememberSaveable { mutableStateOf<String?>(null) }
    androidx.activity.compose.BackHandler(enabled = section != null && !searching) { section = null }
    val searchFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    LaunchedEffect(searching) { if (searching) searchFocus.requestFocus() }
    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        topBar = {
            LargeFlexibleTopAppBar(
                title = {
                    if (searching) androidx.compose.material3.OutlinedTextField(query, { query = it }, singleLine = true,
                        placeholder = { Text(stringResource(R.string.search_settings)) },
                        modifier = Modifier.fillMaxWidth().padding(end = 8.dp).focusRequester(searchFocus))
                    else Text(section ?: stringResource(R.string.settings))
                },
                navigationIcon = { IconButton(onClick = { if (section != null) section = null else onBack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
                actions = {
                    IconButton(onClick = { searching = !searching; if (!searching) query = "" }) {
                        Icon(if (searching) Icons.Default.Close else Icons.Default.Search, stringResource(R.string.search_settings))
                    }
                },
                scrollBehavior = scroll,
            )
        },
    ) { pad ->
        key(version) {
            if (query.isBlank() && section == null) SettingsHome(Modifier.padding(pad)) { section = it }
            else CompositionLocalProvider(LocalSettingsQuery provides query, LocalSettingsSection provides section) {
            Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 24.dp)) {
                Group(str(R.string.s_downloads)) {
                    if (com.amitdevstudio.dlora.util.StorageAccess.needed()) {
                        var allowed by remember { mutableStateOf(com.amitdevstudio.dlora.util.StorageAccess.granted()) }
                        androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
                            allowed = com.amitdevstudio.dlora.util.StorageAccess.granted()
                            onPauseOrDispose { }
                        }
                        ClickItem(str(R.string.s_storage_access), str(if (allowed) R.string.s_storage_allowed else R.string.s_storage_limited), Icons.Default.SdStorage) {
                            com.amitdevstudio.dlora.util.StorageAccess.open(context)
                        }
                    }
                    SliderItem(str(R.string.s_simultaneous), s.maxConcurrent, 1..30, icon = Icons.Default.Layers) { s.set(K.MAX_CONCURRENT, it) }
                    SliderItem(str(R.string.s_parts), s.parts, 1..32, icon = Icons.Default.CallSplit) { s.set(K.PARTS, it) }
                    ClickItem(str(R.string.s_folder), s.folder, Icons.Default.Folder) { pickFolder.launch(null) }
                    SwitchItem(str(R.string.s_category_folders), str(R.string.s_category_folders_sum), s.categoryFolders, Icons.Default.Category) { s.set(K.CATEGORY_FOLDERS, it) }
                    SwitchItem(str(R.string.s_hide_media), str(R.string.s_hide_media_sum), s.hideMedia, Icons.Default.VisibilityOff) {
                        s.set(K.HIDE_MEDIA, it)
                        context.app.downloads.applyHideMedia()
                    }
                    TextItem(str(R.string.s_name_template), s.nameTemplate, hint = "{site}_{name}_{date}",
                        icon = Icons.Default.DriveFileRenameOutline, empty = str(R.string.s_name_template_off)) { s.set(K.NAME_TEMPLATE, it.trim()) }
                    SwitchItem(str(R.string.s_auto_start), null, s.autoStart, Icons.Default.PlayCircle) { s.set(K.AUTO_START, it) }
                    SwitchItem(str(R.string.s_skip_duplicates), null, s.skipDuplicates, Icons.Default.FilterNone) { s.set(K.SKIP_DUPLICATES, it) }
                    SwitchItem(str(R.string.s_auto_refresh), str(R.string.s_auto_refresh_sum), s.autoRefreshLinks, Icons.Default.Autorenew) { s.set(K.AUTO_REFRESH_LINKS, it) }
                    SwitchItem(str(R.string.s_unzip), str(R.string.s_unzip_sum), s.unzip, Icons.Default.FolderZip) { s.set(K.UNZIP, it) }
                    SwitchItem(str(R.string.s_preallocate), str(R.string.s_preallocate_sum), s.preallocate, Icons.Default.SdCard) { s.set(K.PREALLOCATE, it) }
                }
                Group(str(R.string.s_automation)) {
                    ChoiceItem(str(R.string.s_rss_interval), listOf(15 to "15 min", 30 to "30 min", 60 to "1 h", 180 to "3 h", 360 to "6 h", 1440 to "24 h"),
                        s.rssMinutes, Icons.Default.RssFeed) { s.set(K.RSS_MINUTES, it) }
                    ClickItem(str(R.string.s_move_done), s.moveDoneTo.ifBlank { str(R.string.off) }, Icons.AutoMirrored.Filled.DriveFileMove) { pickMoveFolder.launch(null) }
                    if (s.moveDoneTo.isNotBlank()) ClickItem(str(R.string.s_move_done_off), null, Icons.Default.Close) { s.set(K.MOVE_DONE_TO, "") }
                    SwitchItem(str(R.string.s_remove_done), str(R.string.s_remove_done_sum), s.removeDone, Icons.Default.PlaylistRemove) { s.set(K.REMOVE_DONE, it) }
                    SwitchItem(str(R.string.s_exit_done), null, s.exitWhenDone, Icons.AutoMirrored.Filled.ExitToApp) { s.set(K.EXIT_WHEN_DONE, it) }
                }
                Group(str(R.string.s_network)) {
                    SwitchItem(str(R.string.s_wifi_only), str(R.string.s_wifi_only_sum), s.wifiOnly, Icons.Default.Wifi) { s.set(K.WIFI_ONLY, it) }
                    SwitchItem(str(R.string.s_charging_only), null, s.chargingOnly, Icons.Default.BatteryChargingFull) { s.set(K.CHARGING_ONLY, it) }
                    SliderItem(str(R.string.s_per_site), s.perSiteConcurrent, 0..10, icon = Icons.Default.Language,
                        label = { if (it == 0) str(R.string.no_limit) else it.toString() }) { s.set(K.PER_SITE, it) }
                    val caps = listOf(0, 250, 500, 1024, 2048, 5120, 10240, 20480).map { mb -> mb to if (mb == 0) str(R.string.no_limit) else Format.size(mb * 1024L * 1024L) }
                    ChoiceItem(str(R.string.s_daily_cap) + " · " + context.getString(R.string.used_today, Format.size(context.app.downloads.usage.today())), caps, s.dailyCapMb, Icons.Default.DataUsage) {
                        s.set(K.DAILY_CAP, it)
                    }
                    SwitchItem(str(R.string.s_boost), str(R.string.s_boost_sum), s.boost, Icons.Default.NetworkCell) { s.set(K.BOOST, it) }
                    if (s.boost) {
                        val boostCaps = listOf(50, 250, 500, 1024, 2048, 5120, 0).map { mb -> mb to if (mb == 0) str(R.string.no_limit) else Format.size(mb * 1024L * 1024L) }
                        ChoiceItem(str(R.string.s_boost_cap) + " · " + context.getString(R.string.used_today, Format.size(context.app.downloads.boost.usage.today())),
                            boostCaps, s.boostCapMb, Icons.Default.DataUsage) { s.set(K.BOOST_CAP, it) }
                        SwitchItem(str(R.string.s_boost_charging), null, s.boostChargingOnly, Icons.Default.BatteryChargingFull) { s.set(K.BOOST_CHARGING, it) }
                    }
                    SwitchItem(str(R.string.s_vpn_only), str(R.string.s_vpn_only_sum), s.vpnOnly, Icons.Default.VpnLock) { s.set(K.VPN_ONLY, it) }
                    val limits = listOf(0L, 128L, 256L, 512L, 1024L, 2048L, 5120L, 10240L).map { kb ->
                        kb * 1024 to if (kb == 0L) str(R.string.no_limit) else Format.speed(kb * 1024)
                    }
                    ChoiceItem(str(R.string.s_speed_limit), limits, s.speedLimit, Icons.Default.Speed) { s.set(K.SPEED_LIMIT, it) }
                    SliderItem(str(R.string.s_retry), s.retryLimit, 0..50, icon = Icons.Default.Replay, label = { if (it == 0) str(R.string.unlimited) else it.toString() }) { s.set(K.RETRY_LIMIT, it) }
                    SliderItem(str(R.string.s_retry_delay), s.retryDelaySec, 1..60, icon = Icons.Default.HourglassTop, label = { "${it}s" }) { s.set(K.RETRY_DELAY, it) }
                    SwitchItem(str(R.string.s_always_retry), str(R.string.s_always_retry_sum), s.alwaysRetry, Icons.Default.Autorenew) { s.set(K.ALWAYS_RETRY, it) }
                    SliderItem(str(R.string.s_timeout), s.timeoutSec, 5..120, icon = Icons.Default.Timer, label = { "${it}s" }) { s.set(K.TIMEOUT, it) }
                    ChoiceItem(
                        str(R.string.s_user_agent),
                        listOf("" to str(R.string.ua_default), DESKTOP_UA to str(R.string.ua_desktop), "Dlora/${BuildConfig.VERSION_NAME}" to "Dlora"),
                        s.userAgent, Icons.Default.Badge,
                    ) { s.set(K.USER_AGENT, it) }
                }
                Group(str(R.string.s_streams)) {
                    SwitchItem(str(R.string.s_convert_ts), str(R.string.s_convert_ts_sum), s.convertTs, Icons.Default.Movie) { s.set(K.CONVERT_TS, it) }
                    SwitchItem(str(R.string.s_subtitles), null, s.subtitles, Icons.Default.Subtitles) { s.set(K.SUBTITLES, it) }
                    SliderItem(str(R.string.s_stream_parallel), s.streamParallel, 1..16, icon = Icons.Default.ViewStream) { s.set(K.STREAM_PARALLEL, it) }
                    SwitchItem(str(R.string.s_stream_internal), str(R.string.s_stream_internal_sum), s.streamInternal, Icons.Default.PhoneAndroid) { s.set(K.STREAM_INTERNAL, it) }
                }
                Group(str(R.string.s_torrents)) {
                    SwitchItem(str(R.string.s_dht), null, s.torrentDht, Icons.Default.Hub) { s.set(K.TORRENT_DHT, it) }
                    SwitchItem(str(R.string.s_lsd), null, s.torrentLsd, Icons.Default.Lan) { s.set(K.TORRENT_LSD, it) }
                    SwitchItem(str(R.string.s_seed), str(R.string.s_seed_sum), s.torrentSeed, Icons.Default.Upload) { s.set(K.TORRENT_SEED, it) }
                    if (s.torrentSeed) {
                        ChoiceItem(str(R.string.s_seed_ratio), listOf(0 to str(R.string.no_limit), 50 to "0.5", 100 to "1.0", 150 to "1.5", 200 to "2.0", 300 to "3.0", 500 to "5.0"),
                            s.torrentSeedRatio, Icons.Default.Balance) { s.set(K.TORRENT_SEED_RATIO, it) }
                        ChoiceItem(str(R.string.s_seed_time), listOf(0 to str(R.string.no_limit), 30 to "30 min", 60 to "1 h", 180 to "3 h", 720 to "12 h", 1440 to "24 h", 10080 to "7 d"),
                            s.torrentSeedMinutes, Icons.Default.Timer) { s.set(K.TORRENT_SEED_MINUTES, it) }
                    }
                    ChoiceItem(str(R.string.s_encryption), listOf("enabled" to str(R.string.enc_prefer), "forced" to str(R.string.enc_force), "disabled" to str(R.string.enc_off)),
                        s.torrentEncryption, Icons.Default.Lock) { s.set(K.TORRENT_ENCRYPTION, it) }
                    SwitchItem(str(R.string.s_anonymous), str(R.string.s_anonymous_sum), s.torrentAnonymous, Icons.Default.VisibilityOff) { s.set(K.TORRENT_ANONYMOUS, it) }
                    TextItem(str(R.string.s_ip_filter), s.torrentIpFilter, hint = "https://…/blocklist.p2p", icon = Icons.Default.Block) {
                        s.set(K.TORRENT_IP_FILTER, it.trim())
                        scope.launch {
                            val n = withContext(Dispatchers.IO) { context.app.torrents.applyIpFilter(fetch = true) }
                            Toast.makeText(context, context.getString(R.string.ip_filter_loaded, n), Toast.LENGTH_SHORT).show()
                        }
                    }
                    val pickWatch = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
                        uri ?: return@rememberLauncherForActivityResult
                        runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
                        s.set(K.TORRENT_WATCH, uri.toString())
                    }
                    ClickItem(str(R.string.s_watch_folder), if (s.torrentWatch.isBlank()) str(R.string.s_watch_folder_off)
                        else Uri.parse(s.torrentWatch).lastPathSegment?.substringAfter(':').orEmpty().ifBlank { str(R.string.s_watch_folder_on) }, Icons.Default.FolderOpen) {
                        if (s.torrentWatch.isBlank()) pickWatch.launch(null) else s.set(K.TORRENT_WATCH, "")
                    }
                    SwitchItem(str(R.string.s_public_trackers), str(R.string.s_public_trackers_sum), s.torrentPublicTrackers, Icons.Default.Campaign) {
                        s.set(K.TORRENT_PUBLIC_TRACKERS, it)
                    }
                    val ups = listOf(0L, 32L, 64L, 128L, 256L, 512L, 1024L).map { kb -> kb to if (kb == 0L) str(R.string.no_limit) else Format.speed(kb * 1024) }
                    ChoiceItem(str(R.string.s_upload_limit), ups, s.torrentUploadLimit, Icons.Default.Speed) { s.set(K.TORRENT_UPLOAD, it) }
                    SwitchItem(str(R.string.s_pex), str(R.string.s_pex_sum), s.torrentPex, Icons.Default.Share) { s.set(K.TORRENT_PEX, it) }
                    SwitchItem(str(R.string.s_all_trackers), str(R.string.s_all_trackers_sum), s.torrentAllTrackers, Icons.Default.Campaign) { s.set(K.TORRENT_ALL_TRACKERS, it) }
                    TextItem(str(R.string.s_tracker_url), s.torrentTrackerUrl, hint = "https://…/trackers.txt", icon = Icons.Default.Link) {
                        if (it.isBlank() || it.startsWith("http")) s.set(K.TORRENT_TRACKER_URL, it.trim())
                    }
                    SwitchItem(str(R.string.s_merge_trackers), str(R.string.s_merge_trackers_sum), s.torrentMerge, Icons.Default.MergeType) { s.set(K.TORRENT_MERGE, it) }
                    TextItem(str(R.string.s_torrent_port), if (s.torrentPort == 0) "" else s.torrentPort.toString(), hint = str(R.string.random_port),
                        icon = Icons.Default.Numbers) { v -> s.set(K.TORRENT_PORT, v.toIntOrNull()?.takeIf { it in 1024..65535 } ?: 0) }
                    SwitchItem(str(R.string.s_validate_https), str(R.string.s_validate_https_sum), s.torrentValidateHttps, Icons.Default.VerifiedUser) { s.set(K.TORRENT_VALIDATE_HTTPS, it) }
                    TextItem(str(R.string.s_client_name), s.torrentClientName, hint = "Dlora", icon = Icons.Default.Badge) { s.set(K.TORRENT_CLIENT_NAME, it.trim()) }
                    SwitchItem(str(R.string.s_torrents_off), null, s.torrentsOff, Icons.Default.Block) { s.set(K.TORRENTS_OFF, it) }
                    if (LocalSettingsQuery.current.isBlank()) Text(str(R.string.s_torrent_restart_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                }
                Group(str(R.string.s_browser)) {
                    ClickItem(str(R.string.s_browser_settings), str(R.string.s_browser_settings_sum), Icons.Default.Tune) {
                        context.startActivity(android.content.Intent(context, acr.browser.lightning.settings.activity.SettingsActivity::class.java))
                    }
                    SwitchItem(str(R.string.capture_media), str(R.string.s_capture_media_sum), s.captureMedia, Icons.Default.Movie) { s.set(K.CAPTURE_MEDIA, it) }
                    SwitchItem(str(R.string.s_incognito_secure), str(R.string.s_incognito_secure_sum), s.incognitoSecure, Icons.Default.VisibilityOff) {
                        s.set(K.INCOGNITO_SECURE, it)
                    }
                    var hidden by remember { mutableStateOf(false) }
                    ClickItem(str(R.string.s_hidden_elements), context.app.blocker.picked().size.toString(), Icons.Default.HideSource) { hidden = true }
                    if (hidden) HiddenElementsDialog { hidden = false }
                    SwitchItem(str(R.string.s_adblock), str(R.string.s_adblock_sum), s.adblock, Icons.Default.Shield) { s.set(K.ADBLOCK, it) }
                    ClickItem(str(R.string.adblock_manage), str(R.string.adblock_manage_sum), Icons.Default.FilterList) {
                        com.amitdevstudio.dlora.MainActivity.openRoute(context, "adblock")
                    }
                    var updating by remember { mutableStateOf(false) }
                    ClickItem(str(R.string.s_adblock_update), if (updating) str(R.string.working) else null, Icons.Default.Update) {
                        updating = true
                        scope.launch {
                            val n = withContext(Dispatchers.IO) { context.app.blocker.update() }
                            updating = false
                            Toast.makeText(context, context.getString(R.string.s_adblock_updated, n), Toast.LENGTH_SHORT).show()
                        }
                    }
                    if (!BuildConfig.PLAY) SwitchItem(str(R.string.s_adblock_vpn), str(R.string.s_adblock_vpn_sum), s.adblockVpn, Icons.Default.Security) { on ->
                        s.set(K.ADBLOCK_VPN, on)
                        if (!on) AdBlockVpn.stop(context)
                        else android.net.VpnService.prepare(context)?.let { vpnConsent.launch(it) } ?: AdBlockVpn.start(context)
                    }
                    if (s.adblockAllow.isNotEmpty()) ClickItem(str(R.string.s_adblock_allowed), s.adblockAllow.sorted().joinToString(", "), Icons.Default.DoneAll) {
                        s.setAdblockAllow(emptySet())
                    }
                }
                Group(str(R.string.s_privacy)) {
                    SwitchItem(str(R.string.s_app_lock), str(R.string.s_app_lock_sum), s.appLock, Icons.Default.Fingerprint) { on ->
                        if (on && !com.amitdevstudio.dlora.ui.lock.AppLock.available(context)) Files.toast(context, R.string.app_lock_needs_screen_lock)
                        else s.set(K.APP_LOCK, on)
                    }
                    val dohOptions = com.amitdevstudio.dlora.download.NetConfig.DOH_PROVIDERS.entries.map { it.key to it.value }
                    ChoiceItem(str(R.string.s_doh), dohOptions + listOfNotNull(s.doh.takeIf { it.isNotBlank() && it !in com.amitdevstudio.dlora.download.NetConfig.DOH_PROVIDERS }?.let { it to it }),
                        s.doh, Icons.Default.Dns) { s.set(K.DOH, it) }
                    TextItem(str(R.string.s_doh_custom), s.doh.takeIf { it !in com.amitdevstudio.dlora.download.NetConfig.DOH_PROVIDERS }.orEmpty(),
                        hint = "https://…/dns-query", icon = Icons.Default.Link) { if (it.isBlank() || it.startsWith("https://")) s.set(K.DOH, it) }
                    ChoiceItem(str(R.string.s_proxy), listOf("none" to str(R.string.none), "http" to "HTTP / HTTPS", "socks" to "SOCKS4 / SOCKS5",
                        "tor" to str(R.string.proxy_tor), "i2p" to str(R.string.proxy_i2p)), s.proxyType, Icons.Default.VpnKey) {
                        s.set(K.PROXY_TYPE, it)
                    }
                    if (s.proxyType == "http" || s.proxyType == "socks") {
                        TextItem(str(R.string.s_proxy_host), s.proxyHost, hint = "127.0.0.1", icon = Icons.Default.Router) { s.set(K.PROXY_HOST, it) }
                        TextItem(str(R.string.s_proxy_port), s.proxyPort.toString(), icon = Icons.Default.Numbers) { v -> v.toIntOrNull()?.let { s.set(K.PROXY_PORT, it) } }
                        TextItem(str(R.string.s_proxy_user), s.proxyUser, icon = Icons.Default.Person) { s.set(K.PROXY_USER, it) }
                        TextItem(str(R.string.s_proxy_pass), if (s.proxyPass.isBlank()) "" else "••••••", icon = Icons.Default.Password) { s.set(K.PROXY_PASS, it) }
                    }
                }
                Group(str(R.string.s_capture)) {
                    SwitchItem(str(R.string.s_clipboard), str(R.string.s_clipboard_sum), s.watchClipboard, Icons.Default.ContentPaste) { s.set(K.CLIPBOARD, it) }
                    SwitchItem(str(R.string.s_skip_editor), str(R.string.s_skip_editor_sum), s.skipEditor, Icons.Default.Bolt) { s.set(K.SKIP_EDITOR, it) }
                    ChoiceItem(str(R.string.s_share_action), listOf("ask" to str(R.string.share_ask), "download" to str(R.string.share_download), "now" to str(R.string.share_now),
                        "browser" to str(R.string.share_browser)), s.shareAction, Icons.Default.Share) { s.set(K.SHARE_ACTION, it) }
                    SwitchItem(str(R.string.s_clip_files_only), str(R.string.s_clip_files_only_sum), s.clipFilesOnly, Icons.Default.InsertDriveFile) { s.set(K.CLIP_FILES_ONLY, it) }
                    TextItem(str(R.string.s_clip_exclude), s.clipExclude.joinToString(", "), hint = "html, php", icon = Icons.Default.Block) { s.set(K.CLIP_EXCLUDE, it) }
                    SwitchItem(str(R.string.s_auto_open_pages), str(R.string.s_auto_open_pages_sum), s.autoOpenPages, Icons.Default.Public) { s.set(K.AUTO_OPEN_PAGES, it) }
                    ComponentSwitch(str(R.string.s_handle_downloads), str(R.string.s_handle_downloads_sum), ".capture.DownloadLinks", Icons.Default.Link)
                    ComponentSwitch(str(R.string.s_handle_web), str(R.string.s_handle_web_sum), ".browser.WebLinks", Icons.Default.Language)
                    ComponentSwitch(str(R.string.s_browser_icon), str(R.string.s_browser_icon_sum), ".browser.BrowserLauncher", Icons.Default.Public)
                }
                Group(str(R.string.s_scheduler)) {
                    var queuesOpen by remember { mutableStateOf(false) }
                    ClickItem(str(R.string.queues), str(R.string.queues_sum), Icons.Default.ViewList) { queuesOpen = true }
                    if (queuesOpen) com.amitdevstudio.dlora.ui.main.QueuesDialog { queuesOpen = false }
                    ClickItem(str(R.string.s_schedule_start), minutes(s.scheduleStart, str(R.string.off)), Icons.Default.Schedule) { pickTime(K.SCHEDULE_START, s.scheduleStart) }
                    ClickItem(str(R.string.s_schedule_stop), minutes(s.scheduleStop, str(R.string.off)), Icons.Default.StopCircle) { pickTime(K.SCHEDULE_STOP, s.scheduleStop) }
                    SwitchItem(str(R.string.s_schedule_new), str(R.string.s_schedule_new_sum), s.scheduleNew, Icons.Default.EventAvailable) { s.set(K.SCHEDULE_NEW, it) }
                    if (s.scheduleStart >= 0) ClickItem(str(R.string.s_schedule_off), null, Icons.Default.EventBusy) {
                        s.set(K.SCHEDULE_START, -1); s.set(K.SCHEDULE_STOP, -1); Scheduler.arm(context); context.app.downloads.schedule()
                    }
                }
                Group(str(R.string.s_power)) {
                    SliderItem(str(R.string.s_battery), s.batteryStop, 0..80, icon = Icons.Default.BatteryAlert, label = { if (it == 0) str(R.string.off) else "$it%" }) { s.set(K.BATTERY_STOP, it) }
                    SwitchItem(str(R.string.s_wake_lock), str(R.string.s_wake_lock_sum), s.wakeLock, Icons.Default.Bedtime) { s.set(K.WAKE_LOCK, it) }
                    SwitchItem(str(R.string.s_wifi_lock), str(R.string.s_wifi_lock_sum), s.wifiLock, Icons.Default.Wifi) { s.set(K.WIFI_LOCK, it) }
                    SwitchItem(str(R.string.s_keep_screen_on), null, s.keepScreenOn, Icons.Default.LightMode) { s.set(K.KEEP_SCREEN_ON, it) }
                    val pm = context.getSystemService(PowerManager::class.java)
                    val ignoring = pm.isIgnoringBatteryOptimizations(context.packageName)
                    ClickItem(str(R.string.s_battery_opt), str(if (ignoring) R.string.s_battery_opt_on else R.string.s_battery_opt_off), Icons.Default.BatterySaver) {
                        if (!ignoring) context.startActivity(
                            // The Play build may not ask directly; it opens the system list instead.
                            if (BuildConfig.PLAY) Intent(AndroidSettings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                            else Intent(AndroidSettings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${context.packageName}")),
                        )
                    }
                    if (Build.VERSION.SDK_INT >= 31 && !BuildConfig.PLAY) {
                        ClickItem(str(R.string.s_exact_alarms), str(R.string.s_exact_alarms_sum), Icons.Default.Alarm) {
                            context.startActivity(Intent(AndroidSettings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}")))
                        }
                    }
                }
                Group(str(R.string.s_notifications)) {
                    SwitchItem(str(R.string.s_notify_progress), null, s.notifyProgress, Icons.Default.Notifications) { s.set(K.NOTIFY_PROGRESS, it) }
                    SwitchItem(str(R.string.s_notify_done), null, s.notifyDone, Icons.Default.NotificationsActive) { s.set(K.NOTIFY_DONE, it) }
                    SwitchItem(str(R.string.s_toast_done), null, s.toastDone, Icons.Default.Message) { s.set(K.TOAST_DONE, it) }
                    SwitchItem(str(R.string.s_toast_error), null, s.toastError, Icons.Default.ErrorOutline) { s.set(K.TOAST_ERROR, it) }
                    SwitchItem(str(R.string.s_summary_detailed), str(R.string.s_summary_detailed_sum), s.summaryDetailed, Icons.Default.Summarize) { s.set(K.SUMMARY_DETAILED, it) }
                    SwitchItem(str(R.string.s_notify_private), null, s.notifyPrivate, Icons.Default.VisibilityOff) { s.set(K.NOTIFY_PRIVATE, it) }
                    SwitchItem(str(R.string.s_clear_done), null, s.clearDone, Icons.Default.ClearAll) { s.set(K.CLEAR_DONE, it) }
                    listOf(Sounds.START to R.string.s_sound_start, Sounds.ERROR to R.string.s_sound_error, Sounds.DONE to R.string.s_sound_done,
                        Sounds.ALL_DONE to R.string.s_sound_all_done).forEach { (event, label) ->
                        ClickItem(str(label), soundName(event), Icons.Default.MusicNote) {
                            soundEvent = event
                            pickSound.launch(Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
                                .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_NOTIFICATION)
                                .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, true)
                                .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                                .putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, s.sound(event).takeIf { it.isNotBlank() }?.let(Uri::parse)))
                        }
                    }
                    SwitchItem(str(R.string.s_vibrate), str(R.string.s_vibrate_sum), s.vibrate, Icons.Default.Vibration) { s.set(K.VIBRATE, it) }
                    SwitchItem(str(R.string.s_bubble), str(R.string.s_bubble_sum), s.bubble && AndroidSettings.canDrawOverlays(context), Icons.Default.BubbleChart) { on ->
                        s.set(K.BUBBLE, on)
                        if (on && !AndroidSettings.canDrawOverlays(context)) {
                            context.startActivity(Intent(AndroidSettings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}")))
                        }
                    }
                    if (s.bubble) SwitchItem(str(R.string.s_bubble_speed), null, s.bubbleSpeed, Icons.Default.Speed) { s.set(K.BUBBLE_SPEED, it) }
                }
                Group(str(R.string.s_look)) {
                    SwitchItem(str(R.string.s_haptics), str(R.string.s_haptics_sum), s.haptics, Icons.Default.Vibration) { s.set(K.HAPTICS, it) }
                    ChoiceItem(
                        str(R.string.s_theme),
                        listOf("system" to str(R.string.theme_system), "light" to str(R.string.theme_light), "dark" to str(R.string.theme_dark), "black" to str(R.string.theme_black)),
                        s.theme, Icons.Default.Palette,
                    ) { s.set(K.THEME, it) }
                    if (Build.VERSION.SDK_INT >= 31) SwitchItem(str(R.string.s_dynamic_color), null, s.dynamicColor, Icons.Default.ColorLens) { s.set(K.DYNAMIC_COLOR, it) }
                    AppIconPicker()
                    val activity = androidx.activity.compose.LocalActivity.current
                    ChoiceItem(str(R.string.s_language), listOf("" to str(R.string.language_system)) + Lang.tags.map { it to Lang.name(it) },
                        Lang.current(context).let { cur -> Lang.tags.firstOrNull { cur.equals(it, true) || cur.startsWith("$it-", true) } ?: cur }, Icons.Default.Translate) { tag ->
                        activity?.let { Lang.set(it, tag) }
                    }
                    SwitchItem(str(R.string.s_bits), str(R.string.s_bits_sum), s.bitsPerSecond, Icons.Default.Speed) { s.set(K.BITS, it) }
                    SwitchItem(str(R.string.s_full_names), null, s.fullNames, Icons.Default.WrapText) { s.set(K.FULL_NAMES, it) }
                    SliderItem(str(R.string.s_remove_after), s.removeFinishedDays, 0..90, icon = Icons.Default.AutoDelete,
                        label = { if (it == 0) str(R.string.never) else str(R.string.n_days).format(it) }) { s.set(K.REMOVE_FINISHED_DAYS, it) }
                }

                Group(str(R.string.s_remote)) {
                    SwitchItem(str(R.string.s_remote_on), str(R.string.s_remote_sum), s.remote, Icons.Default.Computer) { on ->
                        if (on && s.remotePin.isBlank()) s.set(K.REMOTE_PIN, (100000..999999).random().toString())
                        s.set(K.REMOTE, on)
                    }
                    if (s.remote) {
                        val link = "http://${com.amitdevstudio.dlora.download.RemoteServer.localAddress() ?: "phone-ip"}:${s.remotePort}/?pin=${s.remotePin}"
                        ClickItem(str(R.string.s_remote_link), link, Icons.Default.Link) { com.amitdevstudio.dlora.util.Files.copy(context, link) }
                        ClickItem(str(R.string.s_remote_new_pin), null, Icons.Default.Password) { s.set(K.REMOTE_PIN, (100000..999999).random().toString()) }
                    }
                }
                Group(str(R.string.s_data)) {
                    ClickItem(str(R.string.s_backup), str(R.string.s_backup_sum), Icons.Default.Backup) { backup.launch("dlora-backup.json") }
                    ClickItem(str(R.string.s_restore), null, Icons.Default.Restore) { restore.launch(arrayOf("application/json", "text/*", "*/*")) }
                    ClickItem(str(R.string.s_import_links), str(R.string.s_import_links_sum), Icons.Default.FileOpen) { importLinks.launch(arrayOf("text/*")) }
                    ClickItem(str(R.string.s_export_links), null, Icons.Default.Share) {
                        scope.launch {
                            val text = context.app.db.downloads().all().joinToString("\n") { it.url }
                            if (text.isNotBlank()) com.amitdevstudio.dlora.util.Files.shareText(context, text)
                        }
                    }
                    ClickItem(str(R.string.s_import_cookies), str(R.string.s_import_cookies_sum), Icons.Default.Cookie) { importCookies.launch(arrayOf("text/*", "*/*")) }
                    TextItem(str(R.string.s_site_parts), s.siteParts.entries.joinToString("\n") { "${it.key}=${it.value}" }, hint = "example.com=2",
                        icon = Icons.Default.Tune) { s.set(K.SITE_PARTS, it) }
                }

                extraSettings.forEach { it() }

                Group(str(R.string.s_diagnostics)) {
                    SwitchItem(str(R.string.s_diagnostics_on), str(R.string.s_diagnostics_sum), s.diagnostics, Icons.Default.Troubleshoot) { s.set(K.DIAGNOSTICS, it) }
                    ClickItem(str(R.string.s_diagnostics_share), null, Icons.Default.Share) {
                        val text = com.amitdevstudio.dlora.util.Diagnostics.text(context)
                        if (text.isBlank()) Files.toast(context, R.string.s_diagnostics_empty) else Files.shareText(context, text)
                    }
                    ClickItem(str(R.string.s_diagnostics_clear), null, Icons.Default.DeleteSweep) { com.amitdevstudio.dlora.util.Diagnostics.clear(context) }
                }
                Group(str(R.string.s_about)) {
                    ClickItem(str(R.string.app_name) + " " + BuildConfig.VERSION_NAME, str(R.string.about_text), Icons.Default.Info) {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(WEBSITE_URL)))
                    }
                    ClickItem(str(R.string.licences), str(R.string.licences_sum), Icons.Default.Gavel) { licences = true }
                    ClickItem(str(R.string.s_source_code), str(R.string.s_source_code_sum), Icons.Default.Code) {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(SOURCE_URL)))
                    }
                    // Donations only outside Google Play (Play's payment rules), as in Tiviate.
                    if (!BuildConfig.PLAY) {
                        fun open(uri: String) = runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(uri))) }
                            .onFailure { Files.toast(context, R.string.no_app_to_open) }
                        ClickItem(str(R.string.s_donate_paypal), DONATE_URL.removePrefix("https://"), Icons.Default.Favorite) { open(DONATE_URL) }
                        ClickItem(str(R.string.s_pay_upi), "UPI: $UPI_ID", Icons.Default.CurrencyRupee) { open(UPI_URI) }
                    }
                    if (BuildConfig.SELF_UPDATE) SwitchItem(str(R.string.s_check_updates), str(R.string.s_check_updates_sum), s.checkUpdates, Icons.Default.SystemUpdate) {
                        s.set(K.CHECK_UPDATES, it)
                    }
                    ClickItem(str(R.string.s_privacy_policy), str(R.string.s_privacy_policy_sum), Icons.Default.PrivacyTip) {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(WEBSITE_URL + "privacy.html")))
                    }
                    ClickItem(str(R.string.s_report_problem), str(R.string.s_report_problem_sum), Icons.Default.BugReport) {
                        emailDeveloper(context)
                    }
                }
                if (licences) LicencesDialog { licences = false }
            }
        }
        }
    }
}

private fun minutes(m: Int, off: String) = if (m < 0) off else "%02d:%02d".format(m / 60, m % 60)

/** Turns a folder picked in the system picker into a file path ("primary:Download/x" → /storage/emulated/0/Download/x). */
/** The launcher icon colour: one activity-alias per colour, exactly one enabled. */
@Composable
private fun AppIconPicker() {
    val context = LocalContext.current
    if (filteredOut(stringResource(R.string.s_app_icon), stringResource(R.string.s_app_icon_sum))) return
    val pm = context.packageManager
    val icons = listOf(
        ".Launcher" to (Color(0xFF03617A) to R.string.icon_teal),
        ".LauncherMidnight" to (Color(0xFF101B22) to R.string.icon_midnight),
        ".LauncherSunset" to (Color(0xFFC2410C) to R.string.icon_sunset),
        ".LauncherForest" to (Color(0xFF1E6B45) to R.string.icon_forest),
        ".LauncherBerry" to (Color(0xFF8E2B6B) to R.string.icon_berry),
    )
    fun component(alias: String) = ComponentName(context.packageName, context.packageName + alias)
    fun isOn(alias: String) = when (pm.getComponentEnabledSetting(component(alias))) {
        PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
        PackageManager.COMPONENT_ENABLED_STATE_DISABLED -> false
        else -> alias == ".Launcher" // the manifest default
    }
    var current by remember { mutableStateOf(icons.firstOrNull { isOn(it.first) }?.first ?: ".Launcher") }
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
      Leading(Icons.Default.AppShortcut)
      Column(Modifier.weight(1f)) {
        Text(stringResource(R.string.s_app_icon), style = MaterialTheme.typography.bodyLarge)
        Text(stringResource(R.string.s_app_icon_sum), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            icons.forEach { (alias, look) ->
                val (color, name) = look
                val label = stringResource(name)
                Box(
                    Modifier.size(44.dp).clip(CircleShape)
                        .border(if (alias == current) 3.dp else 0.dp, MaterialTheme.colorScheme.primary, CircleShape)
                        .padding(if (alias == current) 5.dp else 0.dp).clip(CircleShape).background(color)
                        .selectable(selected = alias == current, role = Role.RadioButton) {
                            if (alias == current) return@selectable
                            // Enable the new one first, so the launcher never has zero entries.
                            pm.setComponentEnabledSetting(component(alias), PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
                            icons.filter { it.first != alias }.forEach {
                                pm.setComponentEnabledSetting(component(it.first), PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
                            }
                            current = alias
                            Files.toast(context, R.string.icon_changed)
                        }
                        .semantics { contentDescription = label },
                    contentAlignment = Alignment.Center,
                ) {
                    if (alias == current) Icon(Icons.Default.Check, null, tint = Color.White, modifier = Modifier.size(20.dp))
                }
            }
        }
      }
    }
}

/** The elements the user hid with the picker, per site; each can be shown again. */
@Composable
private fun HiddenElementsDialog(onDismiss: () -> Unit) {
    val blocker = LocalContext.current.app.blocker
    var rules by remember { mutableStateOf(blocker.picked()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.s_hidden_elements)) },
        text = {
            if (rules.isEmpty()) Text(stringResource(R.string.no_hidden_elements))
            else LazyColumn(Modifier.heightIn(max = 420.dp)) {
                items(rules) { r ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(r.first, style = MaterialTheme.typography.bodyMedium)
                            Text(r.second, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                        }
                        IconButton(onClick = { blocker.removePicked(r); rules = blocker.picked() }) { Icon(Icons.Default.Delete, stringResource(R.string.delete)) }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) } },
    )
}

/** Switches one of Dlora's link handlers (an activity-alias) on or off in Android's "open with" lists. */
@Composable
private fun ComponentSwitch(title: String, summary: String, component: String, icon: ImageVector) {
    val context = LocalContext.current
    val pm = context.packageManager
    val name = ComponentName(context.packageName, context.packageName + component)
    var on by remember { mutableStateOf(pm.getComponentEnabledSetting(name) != PackageManager.COMPONENT_ENABLED_STATE_DISABLED) }
    SwitchItem(title, summary, on, icon) { v ->
        pm.setComponentEnabledSetting(name, if (v) PackageManager.COMPONENT_ENABLED_STATE_DEFAULT else PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
            PackageManager.DONT_KILL_APP)
        on = v
    }
}

fun treeToPath(uri: Uri): String? {
    val id = runCatching { DocumentsContract.getTreeDocumentId(uri) }.getOrNull() ?: return null
    val volume = id.substringBefore(':')
    val rel = id.substringAfter(':', "")
    val root = if (volume.equals("primary", true)) Environment.getExternalStorageDirectory().path else "/storage/$volume"
    return if (rel.isEmpty()) root else "$root/$rel"
}

const val DESKTOP_UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Safari/537.36"
const val SOURCE_URL = "https://github.com/Amitk2108/dlora"
const val DONATE_URL = "https://paypal.me/amitoo7"
const val UPI_ID = "amitk2108@ptyes"
/** A UPI payment link any UPI app opens: the amount is the payer's to choose. */
const val UPI_URI = "upi://pay?pa=$UPI_ID&pn=Amit%20Kumar&cu=INR"

/** Dlora's public page and the developer's public contact (the code repository is private for now). */
const val WEBSITE_URL = "https://amitk2108.github.io/dlora/"
const val CONTACT_EMAIL = "amitcoder98@gmail.com"

/** "Report a problem": an email to the developer, with the version and phone filled in. */
fun emailDeveloper(context: android.content.Context) {
    val mail = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:")).putExtra(Intent.EXTRA_EMAIL, arrayOf(CONTACT_EMAIL))
        .putExtra(Intent.EXTRA_SUBJECT, "Dlora ${BuildConfig.VERSION_NAME}: ")
        .putExtra(Intent.EXTRA_TEXT, "\n\n— ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}, Android ${android.os.Build.VERSION.RELEASE}")
    runCatching { context.startActivity(mail) }.onFailure { com.amitdevstudio.dlora.util.Files.toast(context, R.string.no_app_to_open) }
}

/** Third-party software in Dlora and the lists it can download. */
@Composable
private fun LicencesDialog(onDismiss: () -> Unit) {
    val rows = listOf(
        "AndroidX: Compose, Material 3, Room, Lifecycle, Activity, Core, WebKit" to "Apache License 2.0",
        "AndroidX Media3 (Transformer, ExoPlayer)" to "Apache License 2.0",
        "OkHttp, Okio" to "Apache License 2.0",
        "Kotlin, kotlinx.coroutines" to "Apache License 2.0",
        "libtorrent4j" to "MIT License",
        "libtorrent (Arvid Norberg)" to "BSD 3-Clause License",
        "Material Symbols" to "Apache License 2.0",
        "StevenBlack hosts (downloaded on demand)" to "MIT License",
        "EasyList (downloaded on demand)" to "GPL-3.0 / CC BY-SA 3.0",
    )
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.licences)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.licence_dlora), style = androidx.compose.material3.MaterialTheme.typography.bodyMedium)
                rows.forEach { (name, licence) ->
                    Text(name, style = androidx.compose.material3.MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 12.dp))
                    Text(licence, style = androidx.compose.material3.MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = { androidx.compose.material3.TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) } },
    )
}

/** Every site with its own browser settings; each can be reset. */
@Composable
private fun SiteSettingsDialog(onDismiss: () -> Unit) {
    val store = LocalContext.current.app.siteSettings
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.site_settings)) },
        text = {
            if (store.sites.isEmpty()) Text(stringResource(R.string.site_settings_none))
            else androidx.compose.foundation.lazy.LazyColumn {
                items(store.sites.keys.sorted()) { host ->
                    val site = store.sites[host] ?: return@items
                    val on = stringResource(R.string.site_on)
                    val off = stringResource(R.string.site_off)
                    fun label(v: Boolean?) = when (v) { true -> on; false -> off; null -> "" }
                    val parts = listOfNotNull(
                        site.js?.let { "JS " + label(it) },
                        site.images?.let { stringResource(R.string.show_images) + " " + label(it) },
                        site.desktop?.let { stringResource(R.string.desktop_site) + " " + label(it) },
                        site.apps.takeIf { it != com.amitdevstudio.dlora.browser.Site.ASK }?.let { stringResource(R.string.site_apps) + ": " + it },
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(host)
                            Text(parts.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = { store.set(host, com.amitdevstudio.dlora.browser.Site()) }) { Icon(Icons.Default.Delete, stringResource(R.string.site_reset)) }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) } },
    )
}

/** One settings section on the home page: its colour, icon, title and what is inside. */
private class SectionCard(val title: Int, val summary: Int, val icon: ImageVector, val color: Long)

private val SECTIONS = listOf(
    SectionCard(R.string.s_downloads, R.string.sec_downloads_sum, Icons.Default.Download, 0xFF3B82F6),
    SectionCard(R.string.s_network, R.string.sec_network_sum, Icons.Default.Wifi, 0xFF06B6D4),
    SectionCard(R.string.s_streams, R.string.sec_streams_sum, Icons.Default.Movie, 0xFFEF4444),
    SectionCard(R.string.s_torrents, R.string.sec_torrents_sum, com.amitdevstudio.dlora.ui.DloraIcons.Magnet, 0xFF14B8A6),
    SectionCard(R.string.s_browser, R.string.sec_browser_sum, Icons.Default.Public, 0xFF6366F1),
    SectionCard(R.string.s_privacy, R.string.sec_privacy_sum, Icons.Default.Shield, 0xFF22C55E),
    SectionCard(R.string.s_capture, R.string.sec_capture_sum, Icons.Default.ContentPaste, 0xFFF59E0B),
    SectionCard(R.string.s_automation, R.string.sec_automation_sum, Icons.Default.Bolt, 0xFFA855F7),
    SectionCard(R.string.s_scheduler, R.string.sec_scheduler_sum, Icons.Default.Schedule, 0xFFF97316),
    SectionCard(R.string.s_power, R.string.sec_power_sum, Icons.Default.BatteryChargingFull, 0xFF84CC16),
    SectionCard(R.string.s_notifications, R.string.sec_notifications_sum, Icons.Default.Notifications, 0xFFEC4899),
    SectionCard(R.string.s_look, R.string.sec_look_sum, Icons.Default.Palette, 0xFF8B5CF6),
    SectionCard(R.string.s_remote, R.string.sec_remote_sum, Icons.Default.Computer, 0xFF64748B),
    SectionCard(R.string.s_data, R.string.sec_data_sum, Icons.Default.Backup, 0xFF0EA5E9),
    SectionCard(R.string.s_diagnostics, R.string.sec_diagnostics_sum, Icons.Default.BugReport, 0xFF94A3B8),
    SectionCard(R.string.s_about, R.string.sec_about_sum, Icons.Default.Info, 0xFF1D5FE0),
)

/** Settings home: one card per section, in two columns. */
@Composable
private fun SettingsHome(modifier: Modifier, onOpen: (String) -> Unit) {
    val context = LocalContext.current
    androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
        columns = androidx.compose.foundation.lazy.grid.GridCells.Fixed(2),
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(SECTIONS.size) { i ->
            val c = SECTIONS[i]
            val color = Color(c.color)
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .clickable { onOpen(context.getString(c.title)) }.padding(14.dp),
            ) {
                Box(Modifier.size(42.dp).clip(RoundedCornerShape(13.dp)).background(color.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
                    Icon(c.icon, null, tint = color)
                }
                Spacer(Modifier.height(10.dp))
                Text(stringResource(c.title), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(stringResource(c.summary), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2, minLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
