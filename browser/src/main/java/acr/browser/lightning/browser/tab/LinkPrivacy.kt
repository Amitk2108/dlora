package acr.browser.lightning.browser.tab

import java.util.concurrent.ConcurrentHashMap

/**
 * Dlora: two things done to an address before a page opens. Tracking tags (utm_source, fbclid and the like) come off,
 * and an http:// address is tried as https:// first, falling back when the site has no working https.
 */
object LinkPrivacy {
    private val tags = setOf(
        "fbclid", "gclid", "gclsrc", "dclid", "gbraid", "wbraid", "msclkid", "yclid", "twclid", "ttclid", "li_fat_id",
        "igshid", "igsh", "mc_cid", "mc_eid", "_hsenc", "_hsmi", "__hssc", "__hstc", "__hsfp", "hsctatracking",
        "mkt_tok", "oly_anon_id", "oly_enc_id", "vero_id", "vero_conv", "wickedid", "rb_clickid", "s_cid", "_openstat",
    )
    private val tagPrefixes = listOf("utm_", "pk_", "mtm_", "hsa_")

    /** Sites whose https:// failed in this run of the app: they are not tried again. */
    private val noHttps = ConcurrentHashMap.newKeySet<String>()

    private fun isTag(key: String) = key.lowercase().let { k -> k in tags || tagPrefixes.any { k.startsWith(it) } }

    /** [url] without tracking tags; anything else in it stays exactly as it was. */
    fun clean(url: String): String {
        if (!url.startsWith("http://", true) && !url.startsWith("https://", true)) return url
        val q = url.indexOf('?').takeIf { it >= 0 } ?: return url
        val end = url.indexOf('#', q).takeIf { it >= 0 } ?: url.length
        val parts = url.substring(q + 1, end).split('&')
        val kept = parts.filter { it.isNotEmpty() && !isTag(it.substringBefore('=')) }
        if (kept.size == parts.count { it.isNotEmpty() }) return url
        return url.substring(0, q) + (if (kept.isEmpty()) "" else "?" + kept.joinToString("&")) + url.substring(end)
    }

    /** The https:// form of [url] when it is worth a try, or null (not http://, a home-network address, a port of its own, or failed before). */
    fun httpsFirst(url: String): String? {
        if (!url.startsWith("http://", true)) return null
        val authority = url.substring(7).substringBefore('/').substringBefore('?').substringBefore('#').substringAfterLast('@')
        if (authority.startsWith('[') || authority.contains(':')) return null
        val host = authority.lowercase().trimEnd('.')
        if (host.isEmpty() || host in noHttps || isLocal(host)) return null
        return "https://" + url.substring(7)
    }

    /**
     * Dlora: the Referer a browser sends when the page at [from] opens [to], by the default policy
     * (strict-origin-when-cross-origin): the full address (no fragment) within the same origin, only the origin for
     * another site, and nothing from https to http or from a page that is not on the web. Dlora reloads links to drop
     * tracking tags and send its privacy headers; WebView's loadUrl sends no Referer, so it is added here, and file
     * hosts that check it keep working.
     */
    fun referer(from: String?, to: String): String? {
        val f = from?.let { runCatching { java.net.URI(it) }.getOrNull() } ?: return null
        val t = runCatching { java.net.URI(to) }.getOrNull() ?: return null
        val fromScheme = f.scheme?.lowercase()
        val toScheme = t.scheme?.lowercase()
        if (fromScheme != "http" && fromScheme != "https") return null
        val host = f.host ?: return null
        if (fromScheme == "https" && toScheme != "https") return null
        val sameOrigin = fromScheme == toScheme && host.equals(t.host, ignoreCase = true) && port(f) == port(t)
        return if (sameOrigin) from.substringBefore('#') else "$fromScheme://${f.rawAuthority.substringAfterLast('@')}/"
    }

    private fun port(u: java.net.URI) = if (u.port != -1) u.port else if (u.scheme.equals("https", true)) 443 else 80

    /** [headers] plus the Referer for opening [to] from [from], when one would be sent. */
    fun withReferer(headers: Map<String, String>, from: String?, to: String): Map<String, String> =
        referer(from, to)?.let { headers + ("Referer" to it) } ?: headers

    /** The https:// try for [url] failed: this site loads over http:// from now on. */
    fun httpsFailed(url: String) {
        url.substringAfter("://").substringBefore('/').substringBefore('?').substringBefore('#').substringAfterLast('@')
            .substringBefore(':').lowercase().trimEnd('.').takeIf { it.isNotEmpty() }?.let { noHttps += it }
    }

    /** Routers, printers and other things at home rarely have https. */
    private fun isLocal(host: String) = '.' !in host || host.all { it.isDigit() || it == '.' } ||
        listOf(".local", ".lan", ".home", ".internal", ".home.arpa", ".localhost", ".test").any { host.endsWith(it) }
}
