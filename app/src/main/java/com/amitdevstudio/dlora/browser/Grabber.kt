package com.amitdevstudio.dlora.browser

import com.amitdevstudio.dlora.util.Category
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray

/** A file link found on a page. */
data class Found(val url: String, val text: String, val category: Category)

/**
 * Collects downloadable links from a page and, when asked, from the pages it links to on the same site
 * (up to [maxPages] pages). Web pages themselves are followed, not listed.
 */
object Grabber {
    private val hrefs = Regex("""(?i)(?:href|src)\s*=\s*["']([^"'#>\s]+)""")
    private val pageExt = setOf("", "html", "htm", "php", "asp", "aspx", "jsp", "cgi")

    /** [skipImages]: leave out the page's own pictures (`<img>`), keeping pictures it links to as downloads. */
    fun parseScriptResult(json: String, pageUrl: String, skipImages: Boolean = false): List<Pair<String, String>> {
        // evaluateJavascript returns the JSON string itself JSON-encoded.
        val raw = runCatching { org.json.JSONTokener(json).nextValue() as? String }.getOrNull() ?: return emptyList()
        val arr = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val row = arr.optJSONArray(i) ?: return@mapNotNull null
            if (skipImages && row.optString(0) == "image") return@mapNotNull null
            resolve(pageUrl, row.optString(1))?.let { it to row.optString(2) }
        }
    }

    fun isPage(url: String) = url.substringBefore('#').substringBefore('?').substringAfterLast('/').substringAfterLast('.', "").lowercase() in pageExt

    /** Breadth-first walk of same-host pages up to [depth] levels below the start page. */
    fun crawl(
        client: OkHttpClient,
        start: List<Pair<String, String>>,
        startUrl: String,
        depth: Int,
        headers: Map<String, String>,
        maxPages: Int = 40,
        cancelled: () -> Boolean,
    ): List<Found> {
        val host = startUrl.toHttpUrlOrNull()?.host
        val files = LinkedHashMap<String, Found>()
        val seen = HashSet<String>().apply { add(startUrl) }
        var level = start
        var pages = 0
        for (d in 0 until depth.coerceAtLeast(1)) {
            val next = ArrayList<Pair<String, String>>()
            for ((url, text) in level) {
                if (cancelled()) return files.values.toList()
                if (isPage(url)) {
                    if (d + 1 < depth && url.toHttpUrlOrNull()?.host == host && seen.add(url)) next += url to text
                } else if (url.startsWith("http")) {
                    files.getOrPut(url) { Found(url, text.ifBlank { com.amitdevstudio.dlora.engine.FileNames.fromUrl(url).orEmpty() }, Category.of(url.substringBefore('?'))) }
                }
            }
            if (next.isEmpty()) break
            level = next.take((maxPages - pages).coerceAtLeast(0)).flatMap { (page, _) ->
                pages++
                fetchLinks(client, page, headers)
            }
        }
        return files.values.toList()
    }

    private fun fetchLinks(client: OkHttpClient, page: String, headers: Map<String, String>): List<Pair<String, String>> = runCatching {
        val b = Request.Builder().url(page)
        headers.forEach { (k, v) -> b.header(k, v) }
        client.newCall(b.build()).execute().use { r ->
            if (!r.isSuccessful || r.body.contentType()?.subtype?.contains("html") != true) return emptyList()
            hrefs.findAll(r.body.string().take(2_000_000)).mapNotNull { m -> resolve(page, m.groupValues[1])?.let { it to "" } }.toList()
        }
    }.getOrDefault(emptyList())

    private fun resolve(base: String, ref: String): String? =
        if (ref.startsWith("javascript:", true) || ref.startsWith("mailto:", true)) null
        else base.toHttpUrlOrNull()?.resolve(ref)?.toString()
}
