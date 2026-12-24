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

    /** The https:// try for [url] failed: this site loads over http:// from now on. */
    fun httpsFailed(url: String) {
        url.substringAfter("://").substringBefore('/').substringBefore('?').substringBefore('#').substringAfterLast('@')
            .substringBefore(':').lowercase().trimEnd('.').takeIf { it.isNotEmpty() }?.let { noHttps += it }
    }

    /** Routers, printers and other things at home rarely have https. */
    private fun isLocal(host: String) = '.' !in host || host.all { it.isDigit() || it == '.' } ||
        listOf(".local", ".lan", ".home", ".internal", ".home.arpa", ".localhost", ".test").any { host.endsWith(it) }
}
