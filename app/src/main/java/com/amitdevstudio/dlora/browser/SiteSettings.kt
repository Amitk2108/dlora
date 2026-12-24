package com.amitdevstudio.dlora.browser

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.mutableStateMapOf

/**
 * One site's own choices; null follows the browser setting. [apps]: open the site's app links (ask, always, never).
 * [popups]: true opens windows the site opens by itself, without the "Pop-up blocked" bar.
 */
data class Site(val js: Boolean? = null, val images: Boolean? = null, val desktop: Boolean? = null, val apps: String = ASK,
                val popups: Boolean? = null) {
    companion object {
        const val ASK = "ask"
        const val ALWAYS = "always"
        const val NEVER = "never"
    }
}

/** Per-site settings, keyed by host without "www."; a setting for example.com also covers m.example.com. */
class SiteSettings(context: Context) {
    private val prefs = context.getSharedPreferences("site_settings", Context.MODE_PRIVATE)

    /** Every site with its own choices, for the settings list. */
    val sites = mutableStateMapOf<String, Site>()

    init {
        prefs.all.forEach { (host, value) -> parse(value as? String)?.let { sites[host] = it } }
    }

    fun of(url: String): Site {
        val host = hostOf(url) ?: return Site()
        return sites[host] ?: sites.entries.firstOrNull { host.endsWith("." + it.key) }?.value ?: Site()
    }

    fun set(host: String, site: Site) {
        if (site == Site()) {
            sites.remove(host)
            prefs.edit().remove(host).apply()
        } else {
            sites[host] = site
            prefs.edit().putString(host, encode(site)).apply()
        }
    }

    companion object {
        fun hostOf(url: String): String? = Uri.parse(url).host?.lowercase()?.removePrefix("www.")?.takeIf { it.isNotBlank() }

        internal fun encode(s: Site) = listOf(s.js, s.images, s.desktop).joinToString(",") { it?.toString().orEmpty() } + "," + s.apps +
            "," + s.popups?.toString().orEmpty()

        internal fun parse(value: String?): Site? {
            val p = value?.split(',') ?: return null
            if (p.size < 4) return null
            // Saved before pop-ups were a choice: four parts.
            return Site(p[0].toBooleanStrictOrNull(), p[1].toBooleanStrictOrNull(), p[2].toBooleanStrictOrNull(), p[3],
                p.getOrNull(4)?.toBooleanStrictOrNull())
        }
    }
}
