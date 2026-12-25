package com.amitdevstudio.dlora.web

import acr.browser.lightning.HostMenuItem
import acr.browser.lightning.LightningHost
import acr.browser.lightning.download.PendingDownload
import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.widget.Toast
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.ChromeReaderMode
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddToHomeScreen
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Cookie
import androidx.compose.material.icons.filled.DataObject
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FilterNone
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Javascript
import androidx.compose.material.icons.filled.Link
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
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.VisibilityOff
import com.amitdevstudio.dlora.DloraApp
import com.amitdevstudio.dlora.MainActivity
import com.amitdevstudio.dlora.R
import com.amitdevstudio.dlora.browser.Media
import com.amitdevstudio.dlora.browser.PageTools
import com.amitdevstudio.dlora.browser.Sniffer
import com.amitdevstudio.dlora.capture.CaptureActivity
import com.amitdevstudio.dlora.data.Settings.K
import com.amitdevstudio.dlora.data.db.Status
import com.amitdevstudio.dlora.engine.FileNames
import com.amitdevstudio.dlora.player.PlayerActivity
import com.amitdevstudio.dlora.util.Files
import com.amitdevstudio.dlora.util.Format
import com.amitdevstudio.dlora.util.PlayRules
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import java.util.WeakHashMap

/**
 * Dlora's side of the browser: downloads go to Dlora's add screen, Dlora's ad blocking and media capture run on every
 * page, and the browser menu lists Dlora's actions.
 */
class DloraBrowserHost(private val app: DloraApp) : LightningHost {
    private val bridges = WeakHashMap<WebView, PageBridge>()
    private val s get() = app.settings

    override val blocksAds get() = true

    // The Play version never keeps YouTube playing in the background (YouTube's terms; Play rejects apps that do).
    override fun playsInBackground(url: String) = s.backgroundPlay && !PlayRules.refuses(url)

    /** Each WebView's own JavaScript and image settings, from before a site's choice changed them. */
    private val defaults = WeakHashMap<WebView, Pair<Boolean, Boolean>>()
    private val reloaded = WeakHashMap<WebView, String>()

    override val toolbarButton: @androidx.compose.runtime.Composable (String, Int) -> Unit = { page, progress -> PageDownloadsButton(page, progress) }

    override fun intercept(request: WebResourceRequest, pageUrl: String?): WebResourceResponse? {
        val url = request.url.toString()
        app.blocker.intercept(url, pageUrl, request.requestHeaders["Accept"], request.isForMainFrame)?.let { return it }
        // "Page resources": every address the page loads.
        if (pageUrl != null) PageResources.add(pageUrl, url, Sniffer.resourceType(url, request.requestHeaders["Accept"], request.isForMainFrame))
        // Media the page asks for (video files, stream playlists) join the "videos found" list.
        if (pageUrl != null && s.captureMedia && !request.isForMainFrame) {
            Sniffer.classify(url, request.requestHeaders["Accept"])?.let {
                // The request's own referer (an iframe player sends its page, hosts that check it refuse the tab's), or
                // none when it sent none.
                val h = request.requestHeaders
                val referer = h["Referer"] ?: h["referer"] ?: ""
                FoundMedia.add(Media(url, it, pageUrl, null, referer = referer, userAgent = h["User-Agent"] ?: h["user-agent"]))
            }
        }
        return null
    }

    override fun onHttpAuth(host: String, user: String, password: String) = HttpLogins.remember(host, user, password)

    override fun onWebViewCreated(webView: WebView, incognito: Boolean) {
        // Through a proxy (Tor, I2P, HTTP or SOCKS), WebRTC would still reach out directly and give away the real
        // address (Lightning issue #285): pages get no WebRTC then.
        if (com.amitdevstudio.dlora.download.NetConfig.proxy(s) != null &&
            androidx.webkit.WebViewFeature.isFeatureSupported(androidx.webkit.WebViewFeature.DOCUMENT_START_SCRIPT)) {
            androidx.webkit.WebViewCompat.addDocumentStartJavaScript(webView, NO_WEBRTC, setOf("*"))
        }
        // Incognito runs in its own process, where Dlora's download list is not open.
        if (incognito) {
            // "Protect incognito tabs": no screenshots and no preview in recent apps.
            if (s.incognitoSecure) (webView.context as? Activity)?.window?.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
            return
        }
        val bridge = PageBridge(webView, app)
        bridges[webView] = bridge
        // Pages reach Dlora by message only (Play does not allow a JavaScript interface on web pages); each message
        // says whether it came from the page itself. Frames inside it may only report media they play.
        if (androidx.webkit.WebViewFeature.isFeatureSupported(androidx.webkit.WebViewFeature.WEB_MESSAGE_LISTENER)) {
            androidx.webkit.WebViewCompat.addWebMessageListener(webView, "DloraBridge", setOf("*")) { _, message, _, isMainFrame, reply ->
                message.data?.let { bridge.onMessage(it, reply, isMainFrame) }
            }
            // The media finder in every frame from the start (most players are an iframe from another site); where
            // WebView can't, it runs in the main page once loaded (onPageFinished).
            if (androidx.webkit.WebViewFeature.isFeatureSupported(androidx.webkit.WebViewFeature.DOCUMENT_START_SCRIPT)) {
                androidx.webkit.WebViewCompat.addDocumentStartJavaScript(webView, Sniffer.SCRIPT, setOf("*"))
            }
        }
    }

    /**
     * Dark pages: in a dark browser theme WebView darkens pages itself (and sites use their own dark look); in a light
     * theme that does nothing, so the colours are inverted with CSS instead. Returns true when WebView does it.
     */
    private fun darkPages(view: WebView): Boolean {
        val supported = androidx.webkit.WebViewFeature.isFeatureSupported(androidx.webkit.WebViewFeature.ALGORITHMIC_DARKENING)
        val darkTheme = android.os.Build.VERSION.SDK_INT >= 29 && android.util.TypedValue().let {
            view.context.theme.resolveAttribute(android.R.attr.isLightTheme, it, true) && it.data == 0
        }
        val byWebView = s.browserDark && supported && darkTheme
        if (supported) androidx.webkit.WebSettingsCompat.setAlgorithmicDarkeningAllowed(view.settings, byWebView)
        return byWebView
    }

    override fun onPageStarted(view: WebView, url: String) {
        bridges[view]?.page = url
        darkPages(view)
        if (siteChoices(view, url)) return
        // Background play: the page is told it is always visible, so players do not pause when the screen goes off.
        if (s.backgroundPlay && url.startsWith("http") && !PlayRules.refuses(url)) view.evaluateJavascript(ALWAYS_VISIBLE, null)
        app.userScripts.forPage(url) { it == "document-start" }.forEach { view.evaluateJavascript(it.wrapped(), null) }
    }

    /**
     * This site's own JavaScript and image choices (Site settings), or the WebView's usual ones on other sites.
     * JavaScript only changes for the next load, so the page is loaded again once; returns true then.
     */
    private fun siteChoices(view: WebView, url: String): Boolean {
        if (!url.startsWith("http")) return false
        val site = app.siteSettings.of(url)
        val (js, images) = defaults[view] ?: (view.settings.javaScriptEnabled to view.settings.loadsImagesAutomatically)
        if (site.js != null || site.images != null) defaults.getOrPut(view) { js to images }
        val wantJs = site.js ?: js
        val wantImages = site.images ?: images
        view.settings.loadsImagesAutomatically = wantImages
        view.settings.blockNetworkImage = !wantImages
        if (view.settings.javaScriptEnabled == wantJs) return false
        view.settings.javaScriptEnabled = wantJs
        // Only once per address: should the setting not hold, the page loads as it is rather than over and over.
        if (reloaded[view] == url) { reloaded.remove(view); return false }
        reloaded[view] = url
        view.stopLoading()
        view.post { view.loadUrl(url) }
        return true
    }

    override fun onPageFinished(view: WebView, url: String) {
        // Hidden ad boxes and picked elements, and the dark colours when "Dark pages" is on.
        if (s.browserDark && url.startsWith("http") && !darkPages(view)) view.evaluateJavascript(PageTools.styleScript(PageTools.DARK_CSS, "__dlora_dark"), null)
        Uri.parse(url).host?.let { host ->
            app.blocker.hide(view, host)
            // Ads often arrive after the page: look once more at the classes it has by then.
            view.postDelayed({ if (view.url == url) app.blocker.hide(view, host) }, 3000)
        }
        if (s.captureMedia && view in bridges) view.evaluateJavascript(Sniffer.SCRIPT, null)
        app.userScripts.forPage(url) { it != "document-start" }.forEach { view.evaluateJavascript(it.wrapped(), null) }
    }

    override fun download(activity: Activity, download: PendingDownload, incognito: Boolean): Boolean {
        val url = download.url
        // Dlora's own naming, as for every other download. Android's URLUtil.guessFileName swaps a real ending for the
        // type's when they differ: servers send most files as application/octet-stream, so "x.zip" became "x.bin".
        val madeByPage = url.startsWith("blob:") || url.startsWith("data:")
        val name = FileNames.detect(if (madeByPage) "" else url, download.contentDisposition, download.mimeType)
        // blob: and data: files exist only inside the page: the page hands them over in pieces.
        if (url.startsWith("blob:") || url.startsWith("data:")) {
            val web = activity.currentWebView() ?: return false
            val bridge = bridges[web] ?: return false
            web.evaluateJavascript(bridge.blobs.script(url, name, download.mimeType), null)
            return true
        }
        if (!url.startsWith("http", ignoreCase = true) && !url.startsWith("ftp", ignoreCase = true)) return false
        val page = download.pageUrl?.takeIf { it.startsWith("http", ignoreCase = true) }
        if (PlayRules.refuses(url, page)) {
            Toast.makeText(activity, R.string.youtube_not_allowed, Toast.LENGTH_LONG).show()
            return true
        }
        val headers = buildMap {
            // The tab's own when the browser gave none (long-press "Download"): sites tie their cookies to it.
            (download.userAgent ?: activity.currentWebView()?.settings?.userAgentString)?.let { put("User-Agent", it) }
            android.webkit.CookieManager.getInstance().getCookie(url)?.let { put("Cookie", it) }
            page?.let { put("Referer", it) }
        }
        (activity as? WebActivity)?.refreshFor?.let { id ->
            activity.refresh(id, url, headers)
            return true
        }
        fun open(fileName: String, chosen: Boolean = false) =
            activity.startActivity(CaptureActivity.fromBrowser(activity, url, fileName, headers, page, download.pageTitle, chosen))
        // The page script notes the link's own download="name" when it is clicked (WebView does not pass it on), and
        // the form a file came from: a form's answer (POST) can't be asked for again with GET, so the page sends the
        // same form again and hands the file over, as with blob: files.
        val web = activity.currentWebView()
        val bridge = web?.let { bridges[it] }
        if (web != null && bridge != null) {
            val u = org.json.JSONObject.quote(url)
            web.evaluateJavascript("(function(){var f=(window.__dloraForms||{})[$u];" +
                "return JSON.stringify({n:(window.__dloraNames||{})[$u]||'',f:!!(f&&Date.now()-f.t<120000)})})()") { result ->
                val o = runCatching { org.json.JSONObject(org.json.JSONArray("[$result]").getString(0)) }.getOrNull()
                val chosen = o?.optString("n")?.trim()?.takeIf { it.isNotEmpty() && FileNames.fromContentDisposition(download.contentDisposition) == null }
                when {
                    o?.optBoolean("f") == true -> web.evaluateJavascript(bridge.blobs.script(url, chosen ?: name, download.mimeType), null)
                    chosen != null -> open(FileNames.sanitize(chosen), chosen = true)
                    else -> open(name)
                }
            }
            return true
        }
        open(name)
        return true
    }

    // ---- The menu. Ids starting with "lightning:" are Lightning's own actions.

    override fun menu(activity: Activity, incognito: Boolean): List<HostMenuItem> {
        val web = activity.currentWebView()
        val url = web?.url.orEmpty()
        val page = url.startsWith("http")
        val host = Uri.parse(url).host.orEmpty()
        fun item(id: String, label: Int, icon: androidx.compose.ui.graphics.vector.ImageVector, checked: Boolean? = null) =
            HostMenuItem(id, activity.getString(label), icon, checked)
        fun top(id: String, label: Int, icon: androidx.compose.ui.graphics.vector.ImageVector) = HostMenuItem(id, activity.getString(label), icon, topRow = true)
        val full = activity is WebActivity
        val found = FoundMedia.forPage(url).size
        return buildList {
            add(top("lightning:BACK_ARROW", R.string.back, Icons.AutoMirrored.Filled.ArrowBack))
            add(top("lightning:FORWARD_ARROW", R.string.forward, Icons.AutoMirrored.Filled.ArrowForward))
            if (page) add(top("lightning:STAR", R.string.add_bookmark, Icons.Default.Star))
            add(top("lightning:RELOAD", R.string.reload, Icons.Default.Refresh))
            add(top("lightning:TABS", R.string.browser_tabs, Icons.Default.Tab))
            add(item("lightning:NEW_TAB", R.string.new_tab, Icons.Default.Add))
            if (!incognito) add(item("lightning:NEW_INCOGNITO_TAB", R.string.new_incognito_tab, Icons.Default.VisibilityOff))
            add(item("dlora", R.string.return_to_dlora, Icons.Default.Download))
            add(item("exit", R.string.exit_browser, Icons.Default.PowerSettingsNew))
            if (full) {
                add(item("adblock", R.string.block_ads, Icons.Default.Shield, s.adblock))
                if (page && s.adblock) add(item("site_ads", R.string.block_ads_here, Icons.Default.Public, !app.blocker.isAllowed(host)))
                add(item("capture", R.string.capture_media, Icons.Default.VideoLibrary, s.captureMedia))
                if (s.captureMedia && page) add(HostMenuItem("media", activity.getString(R.string.media_found) + if (found > 0) "  ($found)" else "", Icons.Default.OndemandVideo))
            }
            if (page) {
                add(item("translate", R.string.translate_page, Icons.Default.Translate))
                add(item("open_app", R.string.open_in_app, Icons.AutoMirrored.Filled.OpenInNew))
            }
            if (full) {
                add(item("scan_qr", R.string.scan_qr, Icons.Default.QrCodeScanner))
                add(item("cookies", R.string.import_cookies, Icons.Default.Cookie))
            }
            if (page) add(item("clone", R.string.clone_tab, Icons.Default.FilterNone))
            if (full && page) add(item("grabber", R.string.grab_links, Icons.Default.TravelExplore))
            if (!incognito) add(item("lightning:HISTORY", R.string.history, Icons.Default.History))
            add(item("clipboard", R.string.open_clipboard_links, Icons.Default.ContentPaste))
            if (page) {
                add(item("fullscreen", R.string.force_fullscreen, Icons.Default.Fullscreen))
                if (full) add(item("pip", R.string.picture_in_picture, Icons.Default.PictureInPicture))
                if (full) add(item("source", R.string.page_source, Icons.Default.DataObject))
                add(item("source_with", R.string.page_source_with, Icons.Default.Code))
                add(item("print", R.string.print_pdf, Icons.Default.Print))
                if (full) add(item("save", R.string.save_offline, Icons.Default.OfflinePin))
            }
            add(item("lightning:FIND", R.string.find_in_page, Icons.Default.Search))
            if (page) {
                add(item("lightning:COPY_LINK", R.string.copy_link, Icons.Default.ContentCopy))
                if (!incognito) add(item("lightning:ADD_TO_HOME", R.string.add_to_home, Icons.Default.AddToHomeScreen))
            }
            add(item("lightning:BOOKMARKS", R.string.bookmarks, Icons.Default.Bookmarks))
            if (page) {
                add(item("lightning:SHARE", R.string.share_link, Icons.Default.Share))
                add(item("other_browser", R.string.link_choice_other, Icons.Default.Public))
            }
            add(item("lightning:DESKTOP", R.string.desktop_site, Icons.Default.DesktopWindows, web?.settings?.userAgentString?.contains("Mobile") == false))
            add(item("javascript", R.string.javascript, Icons.Default.Javascript, web?.settings?.javaScriptEnabled ?: true))
            if (page && !incognito) add(item("lightning:ADD_BOOKMARK", R.string.add_bookmark, Icons.Default.BookmarkAdd))
            if (page) {
                if (full) add(item("reader", R.string.reader_mode, Icons.AutoMirrored.Filled.ChromeReaderMode))
                if (full) add(item("read_aloud", R.string.read_aloud, Icons.Default.RecordVoiceOver))
                if (full) add(item("qr", R.string.qr_code, Icons.Default.QrCode2))
            }
            if (!incognito) {
                add(item("adblock_manage", R.string.adblock_manage, Icons.Default.Tune))
                add(item("userscripts", R.string.userscripts, Icons.Default.Code))
                add(item("lightning:SETTINGS", R.string.settings, Icons.Default.Settings))
            }
        }
    }

    /** Dlora's own menu sheet on the normal browser; incognito (another process) keeps the list menu. */
    override fun onMenuButton(activity: Activity): Boolean {
        val a = activity as? WebActivity ?: return false
        a.sheet = WebSheet.Menu
        return true
    }

    override fun onMenuItem(activity: Activity, id: String) {
        val web = activity.currentWebView()
        val url = web?.url.orEmpty()
        val title = web?.title.orEmpty()
        val a = activity as? WebActivity
        when (id) {
            "dlora" -> activity.startActivity(Intent(activity, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))
            "exit" -> activity.finishAndRemoveTask()
            "adblock" -> { s.set(K.ADBLOCK, !s.adblock); web?.reload() }
            "site_ads" -> {
                val host = Uri.parse(url).host ?: return
                val list = s.adblockAllow.toMutableSet()
                if (app.blocker.isAllowed(host)) list.removeAll { host == it || host.endsWith(".$it") } else list += host
                s.setAdblockAllow(list)
                web?.reload()
            }
            "capture" -> s.set(K.CAPTURE_MEDIA, !s.captureMedia)
            "media" -> a?.sheet = WebSheet.Media
            "grabber" -> a?.sheet = WebSheet.Grabber
            "translate" -> WebActivity.open(activity, "https://translate.google.com/translate?sl=auto&tl=${java.util.Locale.getDefault().language}&u=" + Uri.encode(url))
            "open_app" -> runCatching {
                val view = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                activity.startActivity(Intent.createChooser(view, null).putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS, ours(activity, view)))
            }.onFailure { Files.toast(activity, R.string.no_app_to_open) }
            "other_browser" -> runCatching {
                val view = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                activity.startActivity(Intent.createChooser(view, activity.getString(R.string.link_choice_other))
                    .putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS, ours(activity, view)))
            }.onFailure { Files.toast(activity, R.string.no_app_to_open) }
            "scan_qr" -> a?.scanQr()
            "cookies" -> a?.importCookies()
            "clone" -> WebActivity.open(activity, url)
            "clipboard" -> {
                val text = activity.getSystemService(android.content.ClipboardManager::class.java).primaryClip
                    ?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(activity)?.toString().orEmpty()
                val links = Files.links(text)
                if (links.isEmpty()) Files.toast(activity, R.string.no_links_in_clipboard) else links.forEach { WebActivity.open(activity, it) }
            }
            "fullscreen" -> web?.evaluateJavascript(PageTools.FULLSCREEN) { json ->
                val src = runCatching { org.json.JSONArray("[$json]").optString(0) }.getOrNull().orEmpty().takeIf { it.startsWith("http") }
                val media = FoundMedia.forPage(url).firstOrNull()
                when {
                    src != null -> PlayerActivity.play(activity, Uri.parse(src), web.headersFor(src), null)
                    media != null -> playMedia(activity, web, media)
                    else -> Files.toast(activity, R.string.no_video_on_page)
                }
            }
            "pip" -> if (a?.enterPip() != true) Files.toast(activity, R.string.pip_unsupported)
            "source", "source_with" -> web?.evaluateJavascript(PageTools.SOURCE) { json ->
                val html = runCatching { org.json.JSONArray("[$json]").getString(0) }.getOrNull() ?: return@evaluateJavascript
                if (id == "source") a?.sheet = WebSheet.Source(url, html)
                else activity.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, html), null))
            }
            "print" -> web?.let { PageTools.print(activity, it, title) }
            "save" -> web?.let { w ->
                val tmp = java.io.File(activity.cacheDir, "page-${System.currentTimeMillis()}.mht")
                w.saveWebArchive(tmp.path, false) { path ->
                    if (path == null) { Files.toast(activity, R.string.save_failed_short); return@saveWebArchive }
                    app.downloads.scope.launch {
                        val saved = runCatching { app.downloads.addFinished(tmp, FileNames.sanitize(title.ifBlank { "page" }.take(80)) + ".mht", "multipart/related", url) }
                        activity.runOnUiThread {
                            Toast.makeText(activity, saved.fold({ activity.getString(R.string.saved_file, it) }, { activity.getString(R.string.save_failed, it.message) }),
                                Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
            "javascript" -> web?.let { it.settings.javaScriptEnabled = !it.settings.javaScriptEnabled; it.reload() }
            "reader", "read_aloud" -> web?.evaluateJavascript(READER_SCRIPT) { json ->
                val o = runCatching { org.json.JSONObject(org.json.JSONTokener(json).nextValue() as String) }.getOrNull() ?: return@evaluateJavascript
                if (id == "reader") a?.sheet = WebSheet.Reader(o.optString("title"), o.optString("text"))
                else a?.speak(o.optString("title") + "\n\n" + o.optString("text").replace("# ", ""))
            }
            "qr" -> a?.sheet = WebSheet.Qr(url)
            "resources" -> a?.sheet = WebSheet.Resources
            "site" -> a?.sheet = WebSheet.Site
            "saved_pages" -> a?.sheet = WebSheet.SavedPages
            "clear_data" -> a?.sheet = WebSheet.ClearData
            "hide_element" -> a?.startPicking()
            "dark_pages" -> { s.set(K.BROWSER_DARK, !s.browserDark); web?.reload() }
            "background_play" -> s.set(K.BACKGROUND_PLAY, !s.backgroundPlay)
            "copy_tabs" -> (activity as? acr.browser.lightning.browser.BrowserActivity)?.let { b ->
                val links = b.tabLinks().map { it.first }.filter { it.startsWith("http") }.distinct()
                activity.getSystemService(android.content.ClipboardManager::class.java)
                    .setPrimaryClip(android.content.ClipData.newPlainText("Dlora", links.joinToString("\n")))
                Toast.makeText(activity, activity.getString(R.string.links_copied, links.size), Toast.LENGTH_SHORT).show()
            }
            "bookmark_tabs" -> (activity as? acr.browser.lightning.browser.BrowserActivity)?.let { b ->
                b.lifecycleScope.launch {
                    val added = b.bookmarkAllTabs()
                    Toast.makeText(activity, activity.resources.getQuantityString(R.plurals.bookmarks_added, added, added), Toast.LENGTH_SHORT).show()
                }
            }
            "close_all" -> (activity as? acr.browser.lightning.browser.BrowserActivity)?.closeAllTabsAndExit()
            "passwords" -> openPasswords(activity)
            "adblock_manage" -> MainActivity.openRoute(activity, "adblock")
            "userscripts" -> MainActivity.openRoute(activity, "userscripts")
        }
    }

    // ---- Pop-ups a page opens by itself: held behind a bar (see WebActivity.blockPopup)

    override fun popupsAllowed(page: String) = page.startsWith("http") && app.siteSettings.of(page).popups == true

    override fun onPopupBlocked(activity: Activity, page: String, open: () -> Unit): Boolean {
        val a = activity as? WebActivity ?: return false
        a.blockPopup(page, open)
        return true
    }

    // ---- The start page's cards and buttons

    override fun startPageInfo(incognito: Boolean): String? {
        // Incognito runs in its own process, where the download list is not open.
        if (incognito) return null
        val res = app.resources
        val all = kotlinx.coroutines.runBlocking { app.downloads.all() }
        val live = app.downloads.live.value
        val active = all.filter { it.status == Status.RUNNING }
        val finished = all.filter { it.status == Status.DONE }.sortedByDescending { it.finishedAt ?: it.createdAt }
        fun checkingOf(d: com.amitdevstudio.dlora.data.db.Download) =
            if (d.kind == com.amitdevstudio.dlora.data.db.Kind.TORRENT) app.torrents.checking(d) else null
        fun name(d: com.amitdevstudio.dlora.data.db.Download) = d.fileName.ifBlank { d.url.substringAfter("://").substringBefore('/') }
        val downloads = org.json.JSONObject()
            .put("activeTitle", res.getQuantityString(R.plurals.sp_downloading, active.size, active.size))
            .put("summary", when {
                active.isNotEmpty() -> active.sumOf { live[it.id]?.speed ?: 0 }.let { total ->
                    when {
                        total > 0 -> app.getString(R.string.sp_total_speed, Format.speed(total))
                        active.any { checkingOf(it) != null } -> app.getString(R.string.torrent_checking, ((active.firstNotNullOf { checkingOf(it) }) * 100).toInt())
                        else -> app.getString(R.string.n_connecting)
                    }
                }
                finished.isNotEmpty() -> res.getQuantityString(R.plurals.sp_files_done, finished.size, Format.count(finished.size.toLong()))
                else -> app.getString(R.string.sp_no_downloads)
            })
            .put("active", org.json.JSONArray(active.take(3).map { d ->
                val speed = live[d.id]?.speed ?: 0
                val pct = d.progress?.let { (it * 100).toInt() }
                org.json.JSONObject().put("name", name(d)).put("pct", pct ?: org.json.JSONObject.NULL)
                    .put("meta", listOfNotNull(pct?.let { "$it%" } ?: Format.size(d.received), speed.takeIf { it > 0 }?.let { Format.speed(it) }).joinToString(" · "))
            }))
            .put("finished", org.json.JSONArray(finished.take(3).map { d ->
                val time = d.finishedAt ?: d.createdAt
                val ago = android.text.format.DateUtils.getRelativeTimeSpanString(time, System.currentTimeMillis(), android.text.format.DateUtils.MINUTE_IN_MILLIS)
                org.json.JSONObject().put("name", name(d)).put("meta", "${Format.size(d.total ?: d.received)} · $ago")
            }))
        val on = s.adblock
        val blocking = org.json.JSONObject()
            .put("on", on)
            .put("title", app.getString(if (on) R.string.sp_blocking_on else R.string.sp_blocking_off))
            .put("summary", when {
                !on -> app.getString(R.string.sp_blocking_off_summary)
                // Right after the browser opens the saved lists are still being read; their size would be wrong.
                !app.blocker.ready -> app.getString(R.string.sp_blocking_loading, Format.count(app.blocker.blocked.get().toLong()))
                else -> app.getString(R.string.sp_blocking_summary, Format.count(app.blocker.blocked.get().toLong()), Format.count(app.blocker.ruleCount.toLong()))
            })
        return org.json.JSONObject().put("downloads", downloads).put("blocking", blocking).toString()
    }

    override fun onStartPageAction(activity: Activity, action: String) {
        when (action) {
            "paste" -> {
                val text = runCatching {
                    activity.getSystemService(android.content.ClipboardManager::class.java).primaryClip
                        ?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(activity)?.toString()
                }.getOrNull().orEmpty()
                // Dlora's add screen, filled with the copied link (it explains when there is none).
                activity.startActivity(Intent(activity, MainActivity::class.java).setAction(MainActivity.ACTION_ADD)
                    .putExtra(Intent.EXTRA_TEXT, Files.links(text).firstOrNull().orEmpty()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            "downloads" -> onMenuItem(activity, "dlora")
            "scan" -> (activity as? WebActivity)?.scanQr()
            "private" -> WebActivity.open(activity, incognito = true)
            "adblock" -> onMenuItem(activity, "adblock_manage")
        }
    }

    /**
     * Saved passwords live in Android's password manager (Google, Samsung Pass, Bitwarden...), which fills them in
     * pages too: open its settings.
     */
    private fun openPasswords(activity: Activity) {
        val tries = buildList {
            if (android.os.Build.VERSION.SDK_INT >= 34) add(Intent(android.provider.Settings.ACTION_CREDENTIAL_PROVIDER))
            // Google Password Manager (Play services), on phones without the Android 14 screen.
            add(Intent("com.google.android.gms.autofill.ACTION_MANAGE_PASSWORDS"))
            add(Intent(android.provider.Settings.ACTION_SYNC_SETTINGS))
            add(Intent(android.provider.Settings.ACTION_SETTINGS))
        }
        if (tries.none { runCatching { activity.startActivity(it) }.isSuccess }) Files.toast(activity, R.string.no_app_to_open)
    }

    /** Dlora's own entries, left out of "open with" lists. */
    private fun ours(activity: Activity, view: Intent): Array<ComponentName> =
        activity.packageManager.queryIntentActivities(view, 0).filter { it.activityInfo.packageName == activity.packageName }
            .map { ComponentName(it.activityInfo.packageName, it.activityInfo.name) }.toTypedArray()
}

/** Removes WebRTC from pages (used while a proxy is on, so it cannot leak the real address). */
private const val NO_WEBRTC = "['RTCPeerConnection','webkitRTCPeerConnection','RTCDataChannel'].forEach(function (k) { try { delete window[k]; window[k] = undefined; } catch (e) {} });"

/** Background play: the page always believes it is on screen (players pause when a page is hidden). */
private const val ALWAYS_VISIBLE = """
(function () {
  if (window.__dloraVisible) return; window.__dloraVisible = true;
  try {
    Object.defineProperty(document, 'hidden', { get: function () { return false; }, configurable: true });
    Object.defineProperty(document, 'visibilityState', { get: function () { return 'visible'; }, configurable: true });
    Object.defineProperty(document, 'webkitVisibilityState', { get: function () { return 'visible'; }, configurable: true });
  } catch (e) {}
  var stop = function (e) { e.stopImmediatePropagation(); };
  document.addEventListener('visibilitychange', stop, true);
  document.addEventListener('webkitvisibilitychange', stop, true);
  window.addEventListener('pagehide', stop, true);
  window.addEventListener('blur', stop, true);
})();"""

/** Plays found media in Dlora's player, with the page's login and the right stream type. */
fun playMedia(activity: Activity, web: WebView?, m: Media) {
    val path = m.url.substringBefore('?')
    val mime = when {
        m.kind != Media.Kind.STREAM -> null
        path.endsWith(".mpd") || m.mime?.contains("dash") == true -> "application/dash+xml"
        else -> "application/x-mpegURL"
    }
    PlayerActivity.play(activity, Uri.parse(m.url), m.headers(web), mime)
}
