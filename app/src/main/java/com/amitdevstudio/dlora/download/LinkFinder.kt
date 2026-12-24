package com.amitdevstudio.dlora.download

import android.annotation.SuppressLint
import android.content.Context
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import com.amitdevstudio.dlora.browser.Media
import com.amitdevstudio.dlora.browser.Sniffer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONTokener
import java.net.URLDecoder
import java.util.Collections

/**
 * Finds a fresh address for an expired link: opens the page the download came from in a browser nobody sees
 * (same cookies as Dlora's browser) and keeps the file links the page loads or lists.
 */
object LinkFinder {
    private val fileExt = setOf("zip", "rar", "7z", "tar", "gz", "xz", "apk", "apks", "xapk", "exe", "msi", "dmg", "iso", "img", "bin",
        "pdf", "epub", "mobi", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "torrent")
    private const val COLLECT = "JSON.stringify(Array.from(document.querySelectorAll('a[href],video[src],audio[src],source[src]'))" +
        ".map(function(e){return e.href||e.src}).filter(Boolean).slice(0,800))"

    fun nameOf(url: String): String =
        runCatching { URLDecoder.decode(url.substringBefore('?').substringBefore('#').substringAfterLast('/'), "UTF-8") }.getOrDefault("")

    private fun looksLikeFile(url: String, wanted: String): Boolean {
        if (!url.startsWith("http")) return false
        val name = nameOf(url)
        if (wanted.isNotBlank() && name.equals(wanted, ignoreCase = true)) return true
        val kind = Sniffer.classify(url)
        return kind == Media.Kind.VIDEO || kind == Media.Kind.AUDIO || name.substringAfterLast('.', "").lowercase() in fileExt
    }

    /** Links on [page] that may be the file, those named [wanted] first. Gives up after [timeoutMs]. */
    @SuppressLint("SetJavaScriptEnabled")
    suspend fun candidates(context: Context, page: String, wanted: String, timeoutMs: Long = 25_000): List<String> = withContext(Dispatchers.Main) {
        val found: MutableSet<String> = Collections.synchronizedSet(LinkedHashSet())
        val web = WebView(context.applicationContext)
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.settings.mediaPlaybackRequiresUserGesture = false
        web.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                val u = request.url.toString()
                if (!request.isForMainFrame && looksLikeFile(u, wanted)) found += u
                return null
            }
        }
        web.setDownloadListener { url, _, _, _, _ -> if (url != null) found += url }
        fun collect() = web.evaluateJavascript(COLLECT) { result ->
            runCatching {
                val list = JSONArray(JSONTokener(result).nextValue() as String)
                (0 until list.length()).map { list.getString(it) }.filter { looksLikeFile(it, wanted) }.forEach { found += it }
            }
        }
        try {
            web.loadUrl(page)
            // Players often add their source a few seconds after the page loads, so the page is read again every 2 s.
            withTimeoutOrNull(timeoutMs) {
                while (synchronized(found) { found.none { nameOf(it).equals(wanted, true) } }) {
                    delay(2000)
                    collect()
                }
            }
            collect()
            delay(300)
        } finally {
            web.stopLoading()
            web.destroy()
        }
        synchronized(found) { found.sortedByDescending { nameOf(it).equals(wanted, true) } }
    }
}
