package com.amitdevstudio.dlora

import android.Manifest
import android.content.ClipboardManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.amitdevstudio.dlora.data.Settings
import com.amitdevstudio.dlora.torrent.TorrentDetailsScreen
import com.amitdevstudio.dlora.ui.add.AddDownloadDialog
import com.amitdevstudio.dlora.ui.add.AddRequest
import com.amitdevstudio.dlora.ui.details.DownloadDetailsScreen
import com.amitdevstudio.dlora.ui.lock.LockGate
import com.amitdevstudio.dlora.ui.main.MainScreen
import com.amitdevstudio.dlora.ui.main.MenuEntry
import com.amitdevstudio.dlora.ui.settings.SettingsScreen
import com.amitdevstudio.dlora.ui.theme.DloraTheme
import com.amitdevstudio.dlora.ui.welcome.WelcomeScreen
import com.amitdevstudio.dlora.util.Files
import kotlinx.coroutines.launch

/** Screens opened from the main menu by later features: route name to content. */
object Screens {
    val extra = linkedMapOf<String, @androidx.compose.runtime.Composable (back: () -> Unit) -> Unit>()
    val menu = mutableListOf<Pair<Int, String>>()
}

class MainActivity : ComponentActivity() {
    private var route by mutableStateOf("main")
    private var addRequest by mutableStateOf<AddRequest?>(null)
    /** Which main-menu dialog is open: storage, leftovers or help. */
    private var menuDialog by mutableStateOf<String?>(null)
    private val snackbar = SnackbarHostState()
    private var clipboardOffer by mutableStateOf<String?>(null)
    /** A link on the clipboard right now (read while focused); enables the paste shortcut. */
    private var clipLink by mutableStateOf<String?>(null)
    private var update by mutableStateOf<com.amitdevstudio.dlora.util.Updates.Update?>(null)

    override fun attachBaseContext(newBase: android.content.Context) = super.attachBaseContext(com.amitdevstudio.dlora.util.Lang.wrap(newBase))

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // Notifications are asked on the welcome screen the first time; afterwards only storage on old phones.
        if (app.settings.onboarded) askPermissions()
        handle(intent)
        val pickTorrent = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            uri?.let { addRequest = AddRequest(it.toString()) }
        }
        // Every download link into a text file the user picks (import it later with "Import links from a file").
        val exportLinks = registerForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
            uri ?: return@registerForActivityResult
            lifecycleScope.launch {
                val links = app.downloads.all().map { it.url }.filter { it.startsWith("http") || it.startsWith("magnet:") || it.startsWith("ftp") }.distinct()
                val ok = runCatching { contentResolver.openOutputStream(uri)?.use { out -> out.write(links.joinToString(System.lineSeparator()).toByteArray()) } }.isSuccess
                android.widget.Toast.makeText(this@MainActivity, if (ok) getString(R.string.links_exported, links.size) else getString(R.string.save_failed_short),
                    android.widget.Toast.LENGTH_SHORT).show()
            }
        }
        // QR codes with a link: from the camera, or from a screenshot/photo.
        val scanQr = registerForActivityResult(com.journeyapps.barcodescanner.ScanContract()) { r ->
            r.contents?.takeIf { it.isNotBlank() }?.let { addRequest = AddRequest(it) }
        }
        val pickQr = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            uri ?: return@registerForActivityResult
            lifecycleScope.launch {
                val text = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { runCatching { com.amitdevstudio.dlora.ui.Qr.decode(this@MainActivity, uri) }.getOrNull() }
                if (text.isNullOrBlank()) android.widget.Toast.makeText(this@MainActivity, R.string.qr_none, android.widget.Toast.LENGTH_SHORT).show()
                else addRequest = AddRequest(text)
            }
        }
        // A text file of links: the add screen finds every link in it.
        val pickLinks = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            uri ?: return@registerForActivityResult
            val text = runCatching { contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() } }.getOrNull().orEmpty()
            if (com.amitdevstudio.dlora.util.Files.links(text).isEmpty()) android.widget.Toast.makeText(this, R.string.no_links_in_file, android.widget.Toast.LENGTH_SHORT).show()
            else addRequest = AddRequest(text)
        }
        setContent {
            val s = app.settings
            val version by s.changes.collectAsStateWithLifecycle()
            val scope = rememberCoroutineScope()
            DloraTheme(theme = version.let { s.theme }, dynamic = s.dynamicColor) {
                if (!version.let { s.onboarded }) {
                    WelcomeScreen { s.set(Settings.K.ONBOARDED, true) }
                    return@DloraTheme
                }
                LockGate {
                    val view = androidx.compose.ui.platform.LocalView.current
                    SideEffect { view.keepScreenOn = s.keepScreenOn }
                    BackHandler(enabled = route != "main") { route = "main" }
                    when (route) {
                        "settings" -> SettingsScreen(onBack = { route = "main" })
                        "adblock" -> com.amitdevstudio.dlora.browser.AdBlockScreen(onBack = { route = "main" })
                        "rss" -> com.amitdevstudio.dlora.rss.RssScreen(onBack = { route = "main" }, onAdd = { addRequest = AddRequest(it) })
                        "torrent_search" -> com.amitdevstudio.dlora.torrent.TorrentSearchScreen(onBack = { route = "main" }, onAdd = { addRequest = AddRequest(it) })
                        "userscripts" -> com.amitdevstudio.dlora.browser.UserScriptsScreen(onBack = { route = "main" })
                        "stats" -> com.amitdevstudio.dlora.ui.stats.StatsScreen(onBack = { route = "main" })
                        in torrentRoutes -> TorrentDetailsScreen(route.removePrefix("torrent:").toLong(), onBack = { route = "main" })
                        in detailRoutes -> DownloadDetailsScreen(route.removePrefix("details:").toLong(), onBack = { route = "main" })
                        in Screens.extra.keys -> {
                            val content = Screens.extra.getValue(route)
                            content { route = "main" }
                        }
                        else -> MainScreen(
                            snackbar = snackbar,
                            onAdd = { addRequest = AddRequest(clipboardLink().orEmpty()) },
                            onPaste = clipLink?.let { link -> { addRequest = AddRequest(link) } },
                            onSettings = { route = "settings" },
                            onImportFile = { pickLinks.launch(arrayOf("text/*")) },
                            onTorrentFile = { pickTorrent.launch(arrayOf("application/x-bittorrent", "application/octet-stream")) },
                            onTorrentSearch = { route = "torrent_search" },
                            onScanQr = {
                                scanQr.launch(com.journeyapps.barcodescanner.ScanOptions()
                                    .setDesiredBarcodeFormats(com.journeyapps.barcodescanner.ScanOptions.QR_CODE)
                                    .setPrompt(getString(R.string.qr_scan_prompt)).setBeepEnabled(false).setOrientationLocked(false))
                            },
                            onQrPicture = { pickQr.launch(androidx.activity.result.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                            extraMenu = listOf(
                                MenuEntry(R.string.open_torrent) { pickTorrent.launch(arrayOf("application/x-bittorrent", "application/octet-stream")) },
                                MenuEntry(R.string.adblock_manage) { route = "adblock" },
                                MenuEntry(R.string.rss_feeds) { route = "rss" },
                                MenuEntry(R.string.queues) { menuDialog = "queues" },
                                MenuEntry(R.string.browser_tabs) { com.amitdevstudio.dlora.web.WebActivity.openTabs(this@MainActivity) },
                                MenuEntry(R.string.export_links) { exportLinks.launch("dlora-links.txt") },
                                MenuEntry(R.string.remove_leftovers) { menuDialog = "leftovers" },
                                MenuEntry(R.string.clear_notifications) {
                                    scope.launch {
                                        app.downloads.clearInactiveNotifications()
                                        snackbar.showSnackbar(getString(R.string.notifications_cleared))
                                    }
                                },
                                MenuEntry(R.string.storage_info) { menuDialog = "storage" },
                                MenuEntry(R.string.stats_title) { route = "stats" },
                                MenuEntry(R.string.saved_logins) { menuDialog = "logins" },
                                MenuEntry(R.string.clear_cache_menu) {
                                    val freed = com.amitdevstudio.dlora.ui.main.clearCache(this@MainActivity)
                                    scope.launch { snackbar.showSnackbar(getString(R.string.cache_cleared, com.amitdevstudio.dlora.util.Format.size(freed))) }
                                },
                                MenuEntry(R.string.report_problem) { com.amitdevstudio.dlora.ui.settings.emailDeveloper(this@MainActivity) },
                                MenuEntry(R.string.help) { menuDialog = "help" },
                            ) +
                                Screens.menu.map { (label, r) -> MenuEntry(label) { route = r } },
                            onOpenTorrent = { route = "torrent:$it" },
                            onOpenDetails = { route = "details:$it" },
                            onHelp = { menuDialog = "help" },
                            banner = update?.let { u ->
                                {
                                    com.amitdevstudio.dlora.ui.main.UpdateBanner(u.version) {
                                        scope.launch {
                                            app.downloads.add(com.amitdevstudio.dlora.download.NewDownload(u.apkUrl, fileName = u.fileName))
                                            update = null
                                            snackbar.showSnackbar(getString(R.string.update_downloading))
                                        }
                                    }
                                }
                            },
                        )
                    }
                    when (menuDialog) {
                        "storage" -> com.amitdevstudio.dlora.ui.main.StorageInfoDialog { menuDialog = null }
                        "leftovers" -> com.amitdevstudio.dlora.ui.main.LeftoversDialog { menuDialog = null }
                        "help" -> com.amitdevstudio.dlora.ui.main.HelpDialog { menuDialog = null }
                        "queues" -> com.amitdevstudio.dlora.ui.main.QueuesDialog { menuDialog = null }
                        "logins" -> com.amitdevstudio.dlora.ui.main.SavedLoginsDialog { menuDialog = null }
                    }
                    addRequest?.let { req ->
                        AddDownloadDialog(req, onDismiss = { addRequest = null }) { n ->
                            scope.launch { snackbar.showSnackbar(resources.getQuantityString(R.plurals.added_n, n, n)) }
                        }
                    }
                    LaunchedEffect(Unit) {
                        com.amitdevstudio.dlora.util.CrashLog.pending(this@MainActivity)?.let { report ->
                            val r = snackbar.showSnackbar(getString(R.string.crashed_last_time), actionLabel = getString(R.string.share), withDismissAction = true)
                            if (r == SnackbarResult.ActionPerformed) Files.shareText(this@MainActivity, report)
                            com.amitdevstudio.dlora.util.CrashLog.clear(this@MainActivity)
                        }
                        if (s.checkUpdates) update = com.amitdevstudio.dlora.util.Updates.check(this@MainActivity, app.downloads.httpClient())
                    }
                    clipboardOffer?.let { link ->
                        clipboardOffer = null
                        scope.launch {
                            val r = snackbar.showSnackbar(getString(R.string.clipboard_offer), actionLabel = getString(R.string.download), withDismissAction = true)
                            if (r == SnackbarResult.ActionPerformed) addRequest = AddRequest(link)
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        // Android 10+ only lets the focused app read the clipboard. Not during the first-start pages: Android would
        // announce "Dlora pasted from your clipboard" before the user has even started.
        if (!hasFocus || !app.settings.onboarded) return
        clipLink = clipboardLink()
        if (!app.settings.watchClipboard || addRequest != null) return
        val link = clipLink?.takeIf { offerable(it) } ?: return
        val prefs = getSharedPreferences("state", MODE_PRIVATE)
        if (prefs.getString("last_clip", null) == link) return
        prefs.edit().putString("last_clip", link).apply()
        clipboardOffer = link
    }

    /** Smart download rules: skip excluded extensions, and web pages unless the user wants those too. */
    private fun offerable(link: String): Boolean {
        val s = app.settings
        val ext = link.substringBefore('?').substringBefore('#').substringAfterLast('/').substringAfterLast('.', "").lowercase()
        if (ext in s.clipExclude) return false
        if (s.clipFilesOnly && (ext.isEmpty() || ext in WEB_PAGE_EXTENSIONS) && !link.startsWith("magnet:")) return false
        return true
    }

    private fun clipboardLink(): String? = runCatching {
        val clip = getSystemService(ClipboardManager::class.java).primaryClip ?: return null
        Files.links(clip.getItemAt(0).coerceToText(this).toString()).firstOrNull()
    }.getOrNull()

    private fun handle(intent: Intent?) {
        when (intent?.action) {
            ACTION_ADD -> addRequest = AddRequest(intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty())
            ACTION_OPEN -> intent.getStringExtra(EXTRA_ROUTE)?.let { route = it }
        }
    }

    private fun askPermissions() {
        val wanted = buildList {
            if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
            if (Build.VERSION.SDK_INT <= 29) add(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }
        if (wanted.isNotEmpty()) registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {}.launch(wanted.toTypedArray())
    }

    /** Lets `when (route)` match "torrent:12" and "details:12" with `in`. */
    private fun routesStartingWith(prefix: String) = object : AbstractSet<String>() {
        override val size get() = 0
        override fun iterator() = emptyList<String>().iterator()
        override fun contains(element: String) = element.startsWith(prefix)
    }
    private val torrentRoutes = routesStartingWith("torrent:")
    private val detailRoutes = routesStartingWith("details:")

    companion object {
        fun openRoute(context: android.content.Context, route: String) = context.startActivity(
            Intent(context, MainActivity::class.java).setAction(ACTION_OPEN).putExtra(EXTRA_ROUTE, route).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )

        private val WEB_PAGE_EXTENSIONS = setOf("html", "htm", "php", "asp", "aspx", "jsp", "shtml")
        const val ACTION_ADD = "com.amitdevstudio.dlora.ADD"
        const val ACTION_OPEN = "com.amitdevstudio.dlora.OPEN"
        const val EXTRA_ROUTE = "route"
    }
}
