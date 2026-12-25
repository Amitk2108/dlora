package com.amitdevstudio.dlora.web

import androidx.compose.runtime.mutableIntStateOf
import android.app.Activity
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebView
import androidx.webkit.JavaScriptReplyProxy
import android.widget.Toast
import com.amitdevstudio.dlora.DloraApp
import com.amitdevstudio.dlora.R
import com.amitdevstudio.dlora.browser.BlobSaver
import com.amitdevstudio.dlora.browser.Media
import com.amitdevstudio.dlora.browser.Sniffer
import com.amitdevstudio.dlora.util.PlayRules
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors

/** The tab in front: Lightning keeps only the current tab's WebView on screen. */
fun Activity.currentWebView(): WebView? = findShownWebView(window.decorView)

private fun findShownWebView(v: View): WebView? {
    if (v is WebView) return v.takeIf { it.isShown }
    if (v is ViewGroup) for (i in 0 until v.childCount) findShownWebView(v.getChildAt(i))?.let { return it }
    return null
}

/** What a download of [link] from this tab needs: the browser identity, the site's cookies and the page as referer. */
fun WebView.headersFor(link: String): Map<String, String> = buildMap {
    put("User-Agent", settings.userAgentString)
    CookieManager.getInstance().getCookie(link)?.let { put("Cookie", it) }
    url?.takeIf { it.startsWith("http") }?.let { put("Referer", it) }
}

/**
 * Logins typed into the browser's HTTP sign-in dialog, by host, for this run of the app only (kept in memory, never
 * saved): the add screen fills its login fields with them, so a download from a password-protected site works too.
 */
object HttpLogins {
    private val byHost = java.util.concurrent.ConcurrentHashMap<String, Pair<String, String>>()

    fun remember(host: String, user: String, password: String) {
        if (user.isNotBlank()) byHost[host.lowercase()] = user to password
    }

    fun forUrl(url: String): Pair<String, String>? = android.net.Uri.parse(url).host?.lowercase()?.let { byHost[it] }
}

/** The headers a download or the player should send for [this]: its own request's referer and user agent when known. */
fun Media.headers(web: WebView?): Map<String, String> {
    val h = web?.headersFor(url).orEmpty().toMutableMap()
    userAgent?.takeIf { it.isNotBlank() }?.let { h["User-Agent"] = it }
    when {
        referer == null -> {}
        referer.isEmpty() -> h.remove("Referer")
        else -> h["Referer"] = referer
    }
    return h
}

/** Videos and audio the pages played, by page address (from the page script and from the requests a page made). */
object FoundMedia {
    private val byPage = LinkedHashMap<String, CopyOnWriteArrayList<Media>>()
    private val drm = LinkedHashSet<String>()
    private val main = Handler(Looper.getMainLooper())

    /** Goes up whenever the lists change, so the toolbar badge and open panels refresh. */
    val version = mutableIntStateOf(0)
    private fun changed() = main.post { version.intValue++ }

    @Synchronized fun add(media: Media) {
        if (PlayRules.refuses(media.url, media.pageUrl)) return
        val list = byPage.getOrPut(media.pageUrl) { CopyOnWriteArrayList() }
        Sniffer.merge(list, media)?.let { next -> list.clear(); list.addAll(next); changed() }
        // Keep the last 40 pages only.
        while (byPage.size > 40) byPage.remove(byPage.keys.first())
    }

    /** The page plays DRM-protected video: what it shows can't be saved, and the list says so. */
    @Synchronized fun markDrm(page: String) {
        if (drm.add(page)) changed()
        while (drm.size > 40) drm.remove(drm.first())
    }

    @Synchronized fun isDrm(page: String?): Boolean = page != null && page in drm

    @Synchronized fun forPage(page: String?): List<Media> = page?.let { byPage[it]?.toList() }.orEmpty()

    @Synchronized fun remove(media: Media) {
        byPage[media.pageUrl]?.removeAll { it.url == media.url }
        changed()
    }
}

/** One address a page loaded, for "Page resources"; [type] is media, page, image, script, style, font, data or other. */
data class PageResource(val url: String, val type: String) {
    val name get() = com.amitdevstudio.dlora.engine.FileNames.fromUrl(url) ?: url.substringAfter("://").substringBefore('/')
}

/** Every address each recent page loaded (filled from the browser's request hook, any thread). */
object PageResources {
    private val byPage = LinkedHashMap<String, LinkedHashMap<String, PageResource>>()

    @Synchronized fun add(page: String, url: String, type: String) {
        val list = byPage.getOrPut(page) { LinkedHashMap() }
        if (list.size < 1000) list.putIfAbsent(url, PageResource(url, type))
        // Keep the last 20 pages only.
        while (byPage.size > 20) byPage.remove(byPage.keys.first())
    }

    @Synchronized fun forPage(page: String?): List<PageResource> = page?.let { byPage[it]?.values?.toList() }.orEmpty()
}

/**
 * The JavaScript side's way into Dlora for one tab: media the page plays, and files only the page holds (blob:).
 * Pages send JSON messages ({"t": kind, ...}) through a web message listener; no Java object is exposed to pages.
 */
class PageBridge(private val webView: WebView, private val app: DloraApp) {
    private val main = Handler(Looper.getMainLooper())
    val blobs = BlobSaver(webView.context, { file, name, mime ->
        // Runs on the bridge's worker thread, where WebView may not be asked anything: the address kept at page start.
        val page = this.page
        app.downloads.scope.launch {
            val saved = runCatching { app.downloads.addFinished(file, name, mime, page?.takeIf { it.startsWith("http") }) }
            main.post {
                Toast.makeText(app, saved.fold({ app.getString(R.string.saved_file, it) }, { app.getString(R.string.save_failed, it.message) }),
                    Toast.LENGTH_SHORT).show()
            }
        }
    }, { message -> main.post { Toast.makeText(app, app.getString(R.string.save_failed, message), Toast.LENGTH_SHORT).show() } })

    /**
     * One message from the page; answers (start-page numbers, blob steps) go back through [reply]. Frames inside the
     * page (players are often an iframe from another site) may only report media and DRM; everything else must come
     * from the page itself.
     */
    fun onMessage(data: String, reply: JavaScriptReplyProxy, mainFrame: Boolean = true) {
        if (data.length > 16_000 && !mainFrame) return
        val o = runCatching { JSONObject(data) }.getOrNull() ?: return
        fun answer(text: String) = main.post { runCatching { reply.postMessage(text) } }
        val kind = o.optString("t")
        if (!mainFrame && kind != "media" && kind != "drm") return
        when (kind) {
            "media" -> media(o.optString("u"), o.optString("type"), o.optString("title"), o.opt("r") as? String, o.optString("ua"))
            "drm" -> main.post { webView.url?.let(FoundMedia::markDrm) }
            "pick" -> pickSelected(o.optString("sel"), o.optString("label"))
            "info" -> work.execute { startPageInfo()?.let(::answer) }
            "blob" -> {
                val id = o.optString("id")
                // In order and off the main thread; the page waits for each answer before the next piece.
                work.execute {
                    val ok = when (o.optString("step")) {
                        "start" -> blobs.start(id, o.optString("name"), o.optString("type"), o.optLong("size"))
                        "chunk" -> blobs.chunk(id, o.optString("data"))
                        "end" -> { blobs.end(id); true }
                        else -> blobs.fail(id, o.optString("message"))
                    }
                    answer(JSONObject().put("id", id).put("ok", ok).toString())
                }
            }
        }
    }

    private fun media(link: String, type: String, title: String, referer: String?, userAgent: String) {
        if (!app.settings.captureMedia) return
        val mime = type.takeIf { it.contains('/') }
        val kind = Sniffer.classify(link, mime = mime)
            ?: if (type.startsWith("audio")) Media.Kind.AUDIO else if (type.startsWith("video")) Media.Kind.VIDEO else return
        main.post {
            val page = webView.url ?: return@post
            FoundMedia.add(Media(link, kind, page, title.takeIf { it.isNotBlank() } ?: webView.title,
                referer = referer?.take(2000), userAgent = userAgent.takeIf { it.isNotBlank() }?.take(500), mime = mime))
        }
    }

    /** The address now loading in this tab (set when a page starts; read on the bridge's own thread). */
    @Volatile var page: String? = null

    /**
     * The start page asks for fresh download and ad-block numbers every few seconds. Only Dlora's own start page
     * (a file in the app's private storage) gets them; any website asking gets nothing.
     */
    private fun startPageInfo(): String? {
        val url = page ?: return null
        val own = "file://" + app.filesDir.path + "/"
        if (!url.startsWith(own) || !url.endsWith("/homepage.html") || url.contains("..")) return null
        return acr.browser.lightning.Lightning.host?.startPageInfo(false)
    }

    /** "Hide an element": the page reports what the finger is on. */
    private fun pickSelected(selector: String, description: String) {
        main.post {
            // The WebView may hold the activity inside a context wrapper.
            var c: android.content.Context? = webView.context
            while (c is android.content.ContextWrapper && c !is WebActivity) c = c.baseContext
            (c as? WebActivity)?.onPicked(selector, description)
        }
    }

    private companion object {
        /** Bridge work for every tab, one job at a time (database reads, writing blob pieces). */
        val work = Executors.newSingleThreadExecutor()
    }
}
