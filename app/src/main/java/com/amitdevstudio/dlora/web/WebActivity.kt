package com.amitdevstudio.dlora.web

import acr.browser.lightning.IncognitoBrowserActivity
import android.app.PictureInPictureParams
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.util.Rational
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.lifecycleScope
import com.amitdevstudio.dlora.R
import com.amitdevstudio.dlora.app
import com.amitdevstudio.dlora.ui.theme.DloraTheme
import com.amitdevstudio.dlora.util.Lang
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import kotlinx.coroutines.launch

/** The panels Dlora shows over the browser. */
sealed interface WebSheet {
    data object Menu : WebSheet
    data object PageDownloads : WebSheet
    data object Media : WebSheet
    data object Grabber : WebSheet
    data class Source(val url: String, val html: String) : WebSheet
    data class Reader(val title: String, val text: String) : WebSheet
    data class Qr(val url: String) : WebSheet
    data object Resources : WebSheet
    data object Site : WebSheet
    data object SavedPages : WebSheet
    data object ClearData : WebSheet
}

/**
 * Dlora's web browser: Lightning's browser screen, plus Dlora's ways in (links, the launcher icon, "refresh link") and
 * the panels of Dlora's menu actions. Incognito tabs use Lightning's [IncognitoBrowserActivity], in its own process.
 */
class WebActivity : acr.browser.lightning.browser.BrowserActivity() {
    /** Set when the browser was opened to find a fresh link for this expired download. */
    var refreshFor: Long? = null
        private set

    /** The Dlora panel on top of the page, or null. */
    var sheet by mutableStateOf<WebSheet?>(null)

    private var tts: TextToSpeech? = null

    /** True while "Hide an element" waits for taps on the page; [picked] is the outlined element (selector, label). */
    var picking by mutableStateOf(false)
        private set
    var picked by mutableStateOf<Pair<String, String>?>(null)
        private set

    fun startPicking() {
        val web = currentWebView() ?: return
        picked = null
        picking = true
        web.evaluateJavascript(com.amitdevstudio.dlora.browser.PageTools.PICKER, null)
    }

    /** From the page (through the bridge): what the finger is on now. */
    fun onPicked(selector: String, description: String) {
        if (picking) picked = selector to description
    }

    /** Ends the picker; with [hide], the outlined element stays hidden on this site from now on. */
    fun stopPicking(hide: Boolean) {
        val web = currentWebView()
        web?.evaluateJavascript(com.amitdevstudio.dlora.browser.PageTools.PICK_STOP, null)
        val sel = picked?.first
        val host = web?.url?.let { Uri.parse(it).host }
        if (hide && sel != null && host != null) {
            app.blocker.addPicked(host.removePrefix("www."), sel)
            app.blocker.css(host)?.let { web.evaluateJavascript(com.amitdevstudio.dlora.browser.PageTools.styleScript(it), null) }
        }
        picking = false
        picked = null
    }

    /** A window a page tried to open without a tap: its site, and how to open it after all ("Pop-up blocked" bar). */
    class BlockedPopup(val host: String, val open: () -> Unit)

    var blockedPopup by mutableStateOf<BlockedPopup?>(null)

    fun blockPopup(page: String, open: () -> Unit) {
        blockedPopup = BlockedPopup(com.amitdevstudio.dlora.browser.SiteSettings.hostOf(page) ?: page, open)
    }

    /** The bar's buttons: open it now, and with [always], open this site's pop-ups from now on. */
    fun allowPopup(always: Boolean) {
        val p = blockedPopup ?: return
        blockedPopup = null
        if (always) app.siteSettings.set(p.host, app.siteSettings.of("https://${p.host}/").copy(popups = true))
        p.open()
    }

    private val scanner = registerForActivityResult(ScanContract()) { r ->
        r.contents?.takeIf { it.isNotBlank() }?.let { open(this, it.trim()) }
    }

    private val cookieFile = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@registerForActivityResult
        val text = runCatching { contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() } }.getOrNull().orEmpty()
        Toast.makeText(this, getString(R.string.cookies_imported, com.amitdevstudio.dlora.data.Cookies.importNetscape(text)), Toast.LENGTH_SHORT).show()
    }

    override fun attachBaseContext(newBase: Context) = super.attachBaseContext(Lang.wrap(newBase))

    override fun onCreate(savedInstanceState: Bundle?) {
        readRefresh(intent)
        // The block lists start loading now, so they are ready by the time pages ask.
        app.blocker.ensureLoaded()
        acr.browser.lightning.Lightning.setTheme(this, app.settings.theme)
        applyProxy(app.settings)
        super.onCreate(savedInstanceState)
        // Dlora's panels (bottom sheets and dialogs open their own windows, so this view takes no room).
        addContentView(ComposeView(this).apply {
            setContent {
                DloraTheme(app.settings.theme, app.settings.dynamicColor) {
                    WebSheets(this@WebActivity)
                    PickerBar(this@WebActivity)
                    PopupBar(this@WebActivity)
                }
            }
        }, ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }

    override fun onNewIntent(intent: Intent) {
        readRefresh(intent)
        super.onNewIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        // Ad-block lists stay fresh by themselves: checked each time the browser comes back.
        app.blocker.refreshIfStale()
    }

    override fun onDestroy() {
        tts?.shutdown()
        super.onDestroy()
    }

    private fun readRefresh(intent: Intent?) {
        refreshFor = intent?.getLongExtra(EXTRA_REFRESH, -1)?.takeIf { it >= 0 } ?: return
        Toast.makeText(this, R.string.refresh_in_browser_help, Toast.LENGTH_LONG).show()
    }

    /** The page's fresh link continues the old download when it is the same file. */
    fun refresh(id: Long, url: String, headers: Map<String, String>) = lifecycleScope.launch {
        val problem = app.downloads.refreshLink(id, url, headers).await()
        Toast.makeText(this@WebActivity, problem ?: getString(R.string.link_refreshed), Toast.LENGTH_LONG).show()
        if (problem == null) {
            refreshFor = null
            finish()
        }
    }

    fun scanQr() = scanner.launch(ScanOptions().setDesiredBarcodeFormats(ScanOptions.QR_CODE)
        .setPrompt(getString(R.string.qr_scan_prompt)).setBeepEnabled(false).setOrientationLocked(false))

    fun importCookies() = cookieFile.launch(arrayOf("text/*", "application/octet-stream"))

    fun speak(text: String) {
        tts?.let { it.speak(text.take(TextToSpeech.getMaxSpeechInputLength() - 1), TextToSpeech.QUEUE_FLUSH, null, "page"); return }
        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) tts?.speak(text.take(TextToSpeech.getMaxSpeechInputLength() - 1), TextToSpeech.QUEUE_FLUSH, null, "page")
        }
    }

    /** Shrinks the browser into a small window (a playing video keeps playing there). */
    fun enterPip(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
        runCatching { enterPictureInPictureMode(PictureInPictureParams.Builder().setAspectRatio(Rational(16, 9)).build()) }.getOrDefault(false)

    companion object {
        const val EXTRA_REFRESH = "refresh_id"

        fun open(context: Context, url: String? = null, incognito: Boolean = false, refreshId: Long? = null) {
            val target = if (incognito) IncognitoBrowserActivity::class.java else WebActivity::class.java
            context.startActivity(
                Intent(context, target).setAction(Intent.ACTION_VIEW).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    .apply { url?.let { data = Uri.parse(it) } }
                    .apply { refreshId?.let { putExtra(EXTRA_REFRESH, it) } },
            )
        }

        /** shortcut: opens the browser; Lightning's tab list is one tap away there, upgrade if a direct way is wanted. */
        fun openTabs(context: Context) = open(context)
    }
}

/** Browser traffic goes through the same proxy as downloads (Tor, I2P, HTTP or SOCKS), when this WebView supports it. */
fun android.app.Activity.applyProxy(s: com.amitdevstudio.dlora.data.Settings) {
    if (!androidx.webkit.WebViewFeature.isFeatureSupported(androidx.webkit.WebViewFeature.PROXY_OVERRIDE)) return
    val controller = androidx.webkit.ProxyController.getInstance()
    val proxy = com.amitdevstudio.dlora.download.NetConfig.proxy(s)
    if (proxy != null) {
        val a = proxy.address() as java.net.InetSocketAddress
        val rule = (if (proxy.type() == java.net.Proxy.Type.SOCKS) "socks5://" else "") + "${a.hostString}:${a.port}"
        controller.setProxyOverride(androidx.webkit.ProxyConfig.Builder().addProxyRule(rule).build(), mainExecutor) {}
    } else controller.clearProxyOverride(mainExecutor) {}
}
