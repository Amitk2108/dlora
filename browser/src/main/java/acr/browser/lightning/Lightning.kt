/*
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * Added for Dlora: replaces Lightning's own Application class (BrowserApp), so the browser runs inside Dlora's app.
 */
package acr.browser.lightning

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import android.webkit.WebResourceResponse
import android.webkit.WebResourceRequest
import acr.browser.lightning.concurrency.AppCoroutineScope
import acr.browser.lightning.database.bookmark.BookmarkExporter
import acr.browser.lightning.database.bookmark.BookmarkRepository
import acr.browser.lightning.device.BuildInfo
import acr.browser.lightning.device.BuildType
import acr.browser.lightning.di.AppComponent
import acr.browser.lightning.di.DaggerAppComponent
import acr.browser.lightning.migration.Cleanup
import acr.browser.lightning.download.PendingDownload
import android.app.Activity
import android.app.Application
import android.content.Context
import android.os.Build
import android.webkit.WebView
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

/**
 * Lightning's app-wide state. The host app calls [onAppCreate] first thing in its Application.onCreate; the rest
 * (the dependency graph, leftover cleanup, default bookmarks) starts the first time the browser is opened.
 */
object Lightning {
    @Volatile private var component: AppComponent? = null

    /** What the host app plugs in; set in its Application.onCreate, in every process. */
    @Volatile var host: LightningHost? = null

    /** Incognito tabs run in their own process with their own WebView data, wiped at every start. */
    fun isIncognitoProcess(context: Context): Boolean = processName() == context.packageName + ":incognito"

    // Android 7 and 8 have no Application.getProcessName(); the kernel's cmdline holds the same name.
    private fun processName(): String? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) Application.getProcessName()
        else runCatching { File("/proc/self/cmdline").readText().trim(Char(0), ' ') }.getOrNull()

    /** Must run before anything in the process touches a WebView. */
    fun onAppCreate(app: Application) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && isIncognitoProcess(app)) {
            File(app.dataDir, "app_webview_incognito").deleteRecursively()
            WebView.setDataDirectorySuffix("incognito")
        }
    }

    /** Dlora: the browser takes the host app's theme ("light", "dark", "black" or "system"); it has no theme setting of its own. */
    fun setTheme(context: Context, theme: String) {
        val wanted = when (theme) {
            "light" -> AppTheme.LIGHT
            "dark" -> AppTheme.DARK
            "black" -> AppTheme.BLACK
            else -> AppTheme.SYSTEM
        }
        val prefs = component(context).userPreferences()
        kotlinx.coroutines.runBlocking { if (prefs.useTheme.get() != wanted) prefs.useTheme.set(wanted) }
    }

    fun component(context: Context): AppComponent = component ?: synchronized(this) {
        component ?: create(context.applicationContext as Application).also { component = it }
    }

    private fun create(app: Application): AppComponent {
        val built = DaggerAppComponent.builder()
            .application(app)
            .buildInfo(BuildInfo(packageName = app.packageName, buildType = if (BuildConfig.DEBUG) BuildType.DEBUG else BuildType.RELEASE,
                versionCode = 1, isPlus = BuildConfig.FULL_VERSION))
            .incognitoMode(isIncognitoProcess(app))
            .build()
        LightningStartup().also { built.inject(it) }.run()
        return built
    }
}

/** The host app's side of the browser. */
interface LightningHost {
    /** A file the page wants to save. Return true when the host took it; false lets Lightning save it itself. */
    fun download(activity: Activity, download: PendingDownload, incognito: Boolean): Boolean = false

    /** True when the host blocks ads itself; Lightning's own hosts-file blocker then stays off. */
    val blocksAds: Boolean get() = false

    /**
     * Every request a page makes, on a background thread (do not touch the WebView here). A response replaces the
     * request (for example an empty one for an ad); null lets it load.
     */
    fun intercept(request: WebResourceRequest, pageUrl: String?): WebResourceResponse? = null

    /** A tab's WebView was made: the place to add the host's JavaScript bridge. */
    fun onWebViewCreated(webView: WebView, incognito: Boolean) {}

    /** A page started loading (scripts that must run before the page's own). */
    fun onPageStarted(view: WebView, url: String) {}

    /** A page finished loading: the place for element hiding and page scripts. */
    fun onPageFinished(view: WebView, url: String) {}

    /**
     * The whole browser menu, top to bottom (asked each time it opens); empty keeps Lightning's own menu.
     * Ids starting with "lightning:" run Lightning's actions: a MenuSelection name, or BACK_ARROW, FORWARD_ARROW,
     * RELOAD, STAR, DESKTOP, TABS, HOME.
     */
    fun menu(activity: Activity, incognito: Boolean): List<HostMenuItem> = emptyList()

    /** One of the host's own menu ids was tapped. */
    fun onMenuItem(activity: Activity, id: String) {}

    /** The menu button was tapped: return true when the host shows its own menu instead of Lightning's. */
    fun onMenuButton(activity: Activity): Boolean = false

    /**
     * A button the host shows next to the address bar (Dlora: everything downloadable on the page). It is called
     * again whenever the page address or its loading progress changes.
     */
    val toolbarButton: (@Composable (page: String, progress: Int) -> Unit)? get() = null

    /**
     * Extra cards for the start page, as a JSON object (or null): "downloads" {activeTitle, summary, active[], finished[]
     * of {name, meta, pct?}} and "blocking" {on, title, summary}. Called off the main thread each time the page is built.
     */
    fun startPageInfo(incognito: Boolean): String? = null

    /** True when the page in front ([url]) should keep playing while the browser is in the background. */
    fun playsInBackground(url: String): Boolean = false

    /**
     * A page tried to open a window without a tap. Return true when the host shows its own "Pop-up blocked" bar, where
     * [open] opens the window after all; false drops it.
     */
    fun onPopupBlocked(activity: Activity, page: String, open: () -> Unit): Boolean = false

    /** The user signed in to [host] in the browser's HTTP sign-in dialog; downloads from that host can use it. */
    fun onHttpAuth(host: String, user: String, password: String) {}

    /** True when [page]'s site may always open windows by itself (the user chose so in the bar). */
    fun popupsAllowed(page: String): Boolean = false

    /** A start-page button ("paste", "downloads", "scan", "private", "adblock") was tapped. */
    fun onStartPageAction(activity: Activity, action: String) {}
}

/** One browser-menu entry from the host app. */
class HostMenuItem(
    val id: String,
    val label: String,
    val icon: ImageVector? = null,
    /** null: a plain item; true/false: a switch, shown with a check box. */
    val checked: Boolean? = null,
    /** Shown as an icon in the row of buttons above the list (like back, forward, reload). */
    val topRow: Boolean = false,
)

/** What BrowserApp.onCreate used to do once the graph exists. */
class LightningStartup {
    @Inject internal lateinit var bookmarkModel: BookmarkRepository
    @Inject internal lateinit var cleanup: Cleanup
    @Inject internal lateinit var appCoroutineScope: AppCoroutineScope
    @Inject internal lateinit var bookmarkExporter: BookmarkExporter

    fun run() {
        appCoroutineScope.launch { cleanup.cleanup() }
        appCoroutineScope.launch {
            if (bookmarkModel.count() == 0L) bookmarkModel.addBookmarkList(bookmarkExporter.importBookmarksFromAssets())
            // Dlora: drop the two sample bookmarks of Lightning's author that older Dlora test builds imported.
            listOf("https://github.com/anthonycr/Lightning-Browser/releases", "https://twitter.com/RestainoAnthony").forEach { url ->
                bookmarkModel.findBookmarkForUrl(url)?.let { bookmarkModel.deleteBookmark(it) }
            }
        }
    }
}
