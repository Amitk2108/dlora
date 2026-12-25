package com.amitdevstudio.dlora.browser

import android.content.Context
import android.webkit.WebResourceResponse
import com.amitdevstudio.dlora.data.Settings
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayInputStream
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

/**
 * Blocks requests to ad and tracker domains in the built-in browser and the system-wide blocker. It reads hosts files
 * and the domain rules (`||example.com^`) of AdBlock-style lists; the browser also gets their address and path rules and
 * exceptions ([NetworkFilters]). Page elements are hidden with the lists' `##selector` rules (plus the ones the user
 * picked with "Hide an element"). Lists live in app storage; the ad-block screen picks which.
 * A million domains take about 8 MB: each is kept as a 64-bit fingerprint in one sorted array.
 */
class Blocker(private val context: Context, private val settings: Settings, private val client: () -> OkHttpClient) {
    @Volatile private var domains: DomainSet = DomainSet.EMPTY
    @Volatile private var neverBlock: Set<String> = emptySet()
    /** Domains the lists block only for some request kinds: whole for the system-wide blocker ([typedDomainOf]). */
    @Volatile private var typedDomains: DomainSet = DomainSet.EMPTY
    /** The lists' address and path rules and their exceptions ([NetworkFilters]); null until the lists are read. */
    @Volatile private var network: NetworkFilters? = null
    @Volatile private var loaded = false
    /** Held while the lists are read: never the blocker itself, so pages checking requests never wait for it. */
    private val loadLock = Any()
    val blocked = AtomicInteger()
    private val dir = File(context.filesDir, "blocklists").apply { mkdirs() }
    private val meta = context.getSharedPreferences("blocklists", Context.MODE_PRIVATE)
    /** Generic hiding rules by the class (".x") or id ("#x") they need, so a page gets only the ones it can use. */
    @Volatile private var genericKeyed: Map<String, List<String>> = emptyMap()
    @Volatile private var genericOther: List<String> = emptyList()
    @Volatile private var siteHide: Map<String, List<String>> = emptyMap()
    private val pickedFile = File(context.filesDir, "hidden-elements.txt")

    /**
     * CSS hiding ad boxes on [host]: list rules when blocking is on, the user's picked elements always. [keys] are the
     * classes (".x") and ids ("#x") the page has ([PageTools.PAGE_KEYS]); generic rules needing others are left out.
     */
    fun css(host: String, keys: Collection<String> = emptyList()): String? {
        val rules = ArrayList<String>()
        val hiding = if (settings.adblock && !isAllowed(host)) { ensureLoaded(); network?.hiding(host) ?: NetworkFilters.HIDE_ALL }
            else NetworkFilters.HIDE_NONE
        if (hiding != NetworkFilters.HIDE_NONE) {
            // "$generichide" in the lists: this site breaks with the rules for every site, so only its own.
            if (hiding == NetworkFilters.HIDE_ALL) {
                rules += genericOther
                keys.forEach { k -> genericKeyed[k]?.let(rules::addAll) }
            }
            var h = host
            while (true) {
                siteHide[h]?.let(rules::addAll)
                val dot = h.indexOf('.')
                if (dot < 0) break
                h = h.substring(dot + 1)
            }
        }
        rules += picked().filter { (site, _) -> host == site || host.endsWith(".$site") }.map { it.second }
        // One rule per selector: a selector this browser does not understand then only drops itself.
        return rules.takeIf { it.isNotEmpty() }?.joinToString("\n") { "$it{display:none!important}" }
    }

    /** Hides ad boxes and picked elements in [view]'s page on [host], with the rules for the classes and ids it has. */
    fun hide(view: android.webkit.WebView, host: String, tries: Int = 30) {
        // The lists are still being read (just after the app starts): try again each second while this page stays.
        if (settings.adblock && !ready && tries > 0) {
            ensureLoaded()
            val page = view.url
            view.postDelayed({ if (view.url == page) hide(view, host, tries - 1) }, 1000)
            return
        }
        // Only list rules need the page's classes; with blocking off here, picked elements alone.
        if (!settings.adblock || isAllowed(host)) {
            css(host)?.let { view.evaluateJavascript(PageTools.styleScript(it), null) }
            return
        }
        view.evaluateJavascript(PageTools.PAGE_KEYS) { json ->
            val keys = runCatching { org.json.JSONArray(json) }.getOrNull()?.let { a -> List(a.length(), a::optString) }.orEmpty()
            css(host, keys)?.let { view.evaluateJavascript(PageTools.styleScript(it), null) }
        }
    }

    /** "site##selector" lines the user made with the element picker. */
    fun picked(): List<Pair<String, String>> = pickedFile.takeIf { it.exists() }?.readLines()
        ?.mapNotNull { l -> l.indexOf("##").takeIf { it > 0 }?.let { l.substring(0, it) to l.substring(it + 2) } }.orEmpty()

    @Synchronized
    fun addPicked(site: String, selector: String) = pickedFile.appendText("$site##$selector\n")

    @Synchronized
    fun removePicked(rule: Pair<String, String>) = pickedFile.writeText(picked().filter { it != rule }.joinToString("") { "${it.first}##${it.second}\n" })

    fun intercept(url: String, pageUrl: String?, accept: String? = null, mainFrame: Boolean = false): WebResourceResponse? {
        if (!settings.adblock) return null
        ensureLoaded()
        val host = url.toHttpUrlOrNull()?.host ?: return null
        val page = pageUrl?.toHttpUrlOrNull()?.host
        if (page != null && isAllowed(page)) return null
        val domainHit = host != page && matches(host)
        // The lists' path rules and exceptions; while they are still being read, the domain list alone.
        val block = network?.blocks(url, pageUrl, NetworkFilters.typesOf(url, accept, mainFrame), domainHit) ?: domainHit
        if (!block) return null
        blocked.incrementAndGet()
        return emptyFor(url)
    }

    /**
     * A harmless stand-in of the kind the page asked for, so a blocked ad leaves no broken-image box and a blocked
     * script fails quietly instead of with a type error.
     */
    private fun emptyFor(url: String): WebResourceResponse {
        val ext = url.substringBefore('?').substringBefore('#').substringAfterLast('/').substringAfterLast('.', "").lowercase()
        return when (ext) {
            "gif", "png", "jpg", "jpeg", "webp", "svg", "ico", "avif", "bmp" -> WebResourceResponse("image/gif", null, ByteArrayInputStream(PIXEL))
            "js", "mjs" -> WebResourceResponse("application/javascript", "utf-8", ByteArrayInputStream(ByteArray(0)))
            "css" -> WebResourceResponse("text/css", "utf-8", ByteArrayInputStream(ByteArray(0)))
            else -> WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
        }
    }

    /** For the system-wide blocker: is this looked-up name an ad or tracker domain (and not allowed)? */
    fun blocks(host: String): Boolean {
        ensureLoaded()
        return matches(host, typed = true) && !isAllowed(host)
    }

    fun isAllowed(host: String) = settings.adblockAllow.any { host == it || host.endsWith(".$it") }

    /** [host] or one of its parent domains is listed, and none is on the never-block list. */
    fun matches(host: String, typed: Boolean = false): Boolean {
        var h = host.lowercase()
        var hit = false
        while (true) {
            if (h in neverBlock) return false
            if (!hit && (h in BUILT_IN || h in domains || (typed && h in typedDomains))) hit = true
            val dot = h.indexOf('.')
            if (dot < 0 || h.indexOf('.', dot + 1) < 0) return hit
            h = h.substring(dot + 1)
        }
    }

    /**
     * Starts reading the saved lists on a background thread and returns at once: pages never wait for them (they
     * use the built-in list until the full lists are in). Lists more than three days old are fetched again.
     */
    fun ensureLoaded() {
        synchronized(this) {
            if (loaded) return
            loaded = true
        }
        Thread {
            synchronized(loadLock) { load() }
            ready = true
            refreshIfStale(inBackground = false)
        }.apply { isDaemon = true; name = "dlora-blocklists" }.start()
    }

    private val refreshing = java.util.concurrent.atomic.AtomicBoolean(false)

    /**
     * Keeps the lists fresh with no screen to visit (the browser calls this whenever it opens): a missing list is
     * fetched at once, lists older than three days only on Wi-Fi or another unmetered network, since they are big.
     */
    fun refreshIfStale(inBackground: Boolean = true) {
        if (!settings.adblock || !refreshing.compareAndSet(false, true)) return
        val work = Runnable {
            try {
                val files = settings.adblockLists.map(::fileOf)
                val missing = files.any { !it.exists() }
                val stale = files.any { it.exists() && System.currentTimeMillis() - it.lastModified() > STALE }
                val unmetered = runCatching {
                    !context.getSystemService(android.net.ConnectivityManager::class.java).isActiveNetworkMetered
                }.getOrDefault(false)
                if (missing || (stale && unmetered)) update()
            } finally {
                refreshing.set(false)
            }
        }
        if (inBackground) Thread(work).apply { isDaemon = true; name = "dlora-blocklists-refresh" }.start() else work.run()
    }

    /** True once the saved lists have been read (until then pages use the built-in list). */
    @Volatile var ready = false
        private set

    /** Blocked sites in the loaded lists (and your own filters). */
    val ruleCount: Int get() { ensureLoaded(); return domains.size + BUILT_IN.size }

    /** One block list as the ad-block screen shows it; [source] is null for a list the user added. */
    data class ListInfo(val url: String, val source: FilterSource?, val on: Boolean, val rules: Int, val bytes: Long, val updated: Long?)

    /** Every offered and added list with its numbers from the last download (no file reading: fast on any thread). */
    fun lists(): List<ListInfo> {
        val enabled = settings.adblockLists.toSet()
        val custom = settings.adblockCustomLists
        return (FilterSources.ALL.map { it.url to it } + custom.filter { FilterSources.byUrl(it) == null }.map { it to null }).map { (url, source) ->
            val m = meta.getString(url, null)?.split('|')
            ListInfo(url, source, url in enabled, m?.getOrNull(0)?.toIntOrNull() ?: 0, m?.getOrNull(1)?.toLongOrNull() ?: 0,
                m?.getOrNull(2)?.toLongOrNull()?.takeIf { fileOf(url).exists() })
        }
    }

    fun setListOn(url: String, on: Boolean) {
        settings.setAdblockLists(if (on) settings.adblockLists + url else settings.adblockLists - url)
    }

    /** A list from the user: kept (on) until they remove it. */
    fun addList(url: String) {
        settings.setAdblockCustomLists(settings.adblockCustomLists + url)
        setListOn(url, true)
    }

    fun removeList(url: String) {
        settings.setAdblockCustomLists(settings.adblockCustomLists - url)
        setListOn(url, false)
        fileOf(url).delete()
        meta.edit().remove(url).apply()
    }

    /** Your own rules: "example.com", "||ads.example.com^", "@@||site.com^" never blocks it, "site.com##.banner" hides. */
    fun customRules(): String = File(dir, CUSTOM).takeIf { it.exists() }?.readText().orEmpty()

    fun setCustomRules(text: String) {
        File(dir, CUSTOM).writeText(text.trim() + "\n")
        synchronized(loadLock) { load() }
    }

    /** Back to the lists a new install starts with; your own filters and added lists are removed. */
    fun reset() {
        dir.listFiles().orEmpty().forEach { it.delete() }
        meta.edit().clear().apply()
        settings.setAdblockCustomLists(emptyList())
        settings.setAdblockLists(FilterSources.defaults())
        synchronized(this) { loaded = false }
    }

    /**
     * Downloads the lists that are switched on: every one when [force], otherwise only those missing or more than a day
     * old. Lists switched off are deleted. Returns how many sites are blocked afterwards.
     */
    fun update(force: Boolean = false): Int {
        val enabled = settings.adblockLists
        for (url in enabled) {
            val file = fileOf(url)
            if (!force && file.exists() && System.currentTimeMillis() - file.lastModified() < DAY) continue
            runCatching {
                client().newCall(Request.Builder().url(url).build()).execute().use { r ->
                    if (!r.isSuccessful) return@use
                    val tmp = File(dir, file.name + ".part")
                    r.body.byteStream().use { input -> tmp.outputStream().use { input.copyTo(it) } }
                    // An empty answer keeps the list we had.
                    if (tmp.length() == 0L) { tmp.delete(); return@use }
                    file.delete()
                    tmp.renameTo(file)
                    var rules = 0
                    file.useLines { lines -> lines.forEach { if (isRule(it)) rules++ } }
                    meta.edit().putString(url, "$rules|${file.length()}|${System.currentTimeMillis()}").apply()
                }
            }
        }
        val keep = enabled.map { fileOf(it).name }.toSet() + CUSTOM
        dir.listFiles().orEmpty().filter { it.name !in keep && !it.name.endsWith(".part") }.forEach { it.delete() }
        synchronized(loadLock) { load() }
        return domains.size + BUILT_IN.size
    }

    private fun fileOf(url: String) = File(dir, "src-" + java.lang.Long.toHexString(DomainSet.hash(url)) + ".txt")

    private fun load() {
        val set = DomainSet.Builder()
        val never = HashSet<String>()
        val generic = ArrayList<String>()
        val site = HashMap<String, MutableList<String>>()
        val net = NetworkFilters.Builder()
        val typed = DomainSet.Builder(1 shl 12)
        val files = settings.adblockLists.map(::fileOf) + File(dir, CUSTOM)
        for (f in files) {
            if (!f.exists()) continue
            val own = f.name == CUSTOM
            runCatching {
                f.useLines { lines ->
                    for (raw in lines) {
                        val line = raw.trim()
                        if (own) exception(line)?.let { never += it }
                        domainOf(line, plainAllowed = own)?.let { set.add(it); continue }
                        typedDomainOf(line)?.let(typed::add)
                        if ("#" in line) cosmeticLine(line, generic, site)
                        net.add(line)
                    }
                }
            }
        }
        domains = set.build()
        neverBlock = never
        network = net.build()
        typedDomains = typed.build()
        val keyed = HashMap<String, MutableList<String>>()
        val other = ArrayList<String>()
        for (sel in generic.distinct()) {
            val key = keyOf(sel)
            if (key != null) keyed.getOrPut(key) { ArrayList(1) } += sel
            // shortcut: rules needing no class or id (about 1,300 in the default lists) are capped at MAX_GENERIC, since every page gets them.
            else if (other.size < MAX_GENERIC) other += sel
        }
        genericKeyed = keyed
        genericOther = other
        siteHide = site
    }

    /** 64-bit fingerprints of domains in one sorted array: 8 bytes each, looked up by binary search. */
    class DomainSet private constructor(private val hashes: LongArray) {
        val size get() = hashes.size
        operator fun contains(host: String) = hashes.binarySearch(hash(host)) >= 0
        fun containsHash(h: Long) = hashes.binarySearch(h) >= 0

        class Builder(capacity: Int = 1 shl 16) {
            private var items = LongArray(capacity)
            private var n = 0
            private var dropped: HashSet<Long>? = null
            fun add(domain: String) {
                if (n == items.size) items = items.copyOf(n * 2)
                items[n++] = hash(domain)
            }
            /** Leaves [domain] out of the set, even when added before or after. */
            fun remove(domain: String) { (dropped ?: HashSet<Long>().also { dropped = it }) += hash(domain) }
            fun build(): DomainSet {
                val a = items.copyOf(n)
                a.sort()
                val drop = dropped
                var w = 0
                for (i in a.indices) if ((w == 0 || a[i] != a[w - 1]) && (drop == null || a[i] !in drop)) a[w++] = a[i]
                return DomainSet(a.copyOf(w))
            }
        }

        companion object {
            val EMPTY = DomainSet(LongArray(0))
            /** FNV-1a: with a million names, a wrong match has odds of about one in ten million million. */
            fun hash(s: String): Long {
                var h = -0x340d631b7bdddcdbL
                for (c in s) { h = h xor c.code.toLong(); h *= 0x100000001b3L }
                return h
            }
        }
    }

    companion object {
        /** A 1×1 transparent GIF, the stand-in for a blocked image. */
        private val PIXEL = byteArrayOf(71, 73, 70, 56, 57, 97, 1, 0, 1, 0, -128, 0, 0, 0, 0, 0, -1, -1, -1, 33, -7, 4, 1, 0, 0, 0, 0, 44, 0, 0, 0, 0, 1, 0, 1, 0, 0, 2, 1, 68, 0, 59)
        private const val MAX_GENERIC = 4000
        private const val DAY = 24 * 3600 * 1000L
        private const val STALE = 3 * DAY
        private const val CUSTOM = "my-filters.txt"

        /** A few well-known ad servers so blocking works before the first list download. */
        val BUILT_IN = setOf(
            "doubleclick.net", "googlesyndication.com", "googleadservices.com", "adservice.google.com", "pagead2.googlesyndication.com",
            "ads.yahoo.com", "adnxs.com", "taboola.com", "outbrain.com", "criteo.com", "popads.net", "propellerads.com",
            "exoclick.com", "adsterra.com", "amazon-adsystem.com", "scorecardresearch.com", "zedo.com", "mgid.com",
        )

        /** Options a whole-domain rule may carry and still mean "block this domain everywhere". */
        private val wholeOptions = setOf("all", "document", "doc", "important")
        /**
         * Request kinds and "third-party": the browser obeys them exactly ([NetworkFilters]); the system-wide blocker,
         * which only sees names, blocks such domains whole. Never `popup`: those rules are about pop-ups, not the site.
         */
        private val typedOptions = setOf("third-party", "3p", "script", "image", "subdocument", "xmlhttprequest", "stylesheet",
            "media", "font", "websocket", "other", "ping", "object", "frame") + wholeOptions

        /** A line that counts as a rule (not empty, not a comment or header). */
        fun isRule(raw: String): Boolean {
            val l = raw.trim()
            return l.isNotEmpty() && !l.startsWith('!') && !l.startsWith('[') && !(l.startsWith('#') && !l.startsWith("##"))
        }

        private fun validDomain(d: String) = d.length in 3..253 && d.contains('.') && !d.startsWith('.') && !d.endsWith('.') &&
            !d.startsWith('-') && d.all { it in 'a'..'z' || it in '0'..'9' || it == '.' || it == '-' || it == '_' }

        /**
         * The domain a line blocks everywhere, or null: hosts lines ("0.0.0.0 ads.site"), whole-domain AdBlock rules
         * ("||ads.site^", with harmless options), and in the user's own filters bare names ("ads.site"). Rules limited to
         * some pages (`domain=`), paths and exceptions are not whole-domain blocks and are left out.
         */
        fun domainOf(raw: String, plainAllowed: Boolean = false): String? {
            val line = raw.trim().lowercase()
            if (line.isEmpty() || line[0] == '!' || line[0] == '[' || line.startsWith("@@")) return null
            if (line.startsWith("0.0.0.0") || line.startsWith("127.0.0.1")) {
                val gap = line.indexOfFirst { it == ' ' || it == '\t' }.takeIf { it > 0 } ?: return null
                val rest = line.substring(gap).trim()
                val name = rest.substring(0, rest.indexOfFirst { it == ' ' || it == '\t' || it == '#' }.takeIf { it >= 0 } ?: rest.length)
                return name.takeIf { it != "localhost" && it != "0.0.0.0" && validDomain(it) }
            }
            if (line.startsWith("||")) {
                val body = line.substring(2)
                val end = body.indexOfFirst { it == '^' || it == '$' || it == '/' || it == '*' || it == '|' }
                val domain = if (end < 0) body else body.substring(0, end)
                if (!validDomain(domain)) return null
                if (end < 0) return domain
                var rest = body.substring(end)
                if (rest.startsWith('^')) rest = rest.substring(1)
                if (rest.startsWith('|')) rest = rest.substring(1)
                if (rest.isEmpty()) return domain
                if (!rest.startsWith('$')) return null
                return domain.takeIf { rest.substring(1).split(',').all { it in wholeOptions } }
            }
            if (plainAllowed && validDomain(line)) return line
            return null
        }

        /**
         * `||ads.site^$third-party,script`: a domain only for some request kinds. The browser leaves it to
         * [NetworkFilters]; the system-wide blocker blocks it whole. Null for anything else (and for pop-up rules).
         */
        fun typedDomainOf(raw: String): String? {
            val line = raw.trim().lowercase()
            if (!line.startsWith("||")) return null
            val d = line.indexOf('$').takeIf { it > 0 } ?: return null
            val domain = line.substring(2, d).removeSuffix("^").takeIf(::validDomain) ?: return null
            return domain.takeIf { line.substring(d + 1).split(',').all { it in typedOptions } }
        }

        /** "@@||site^" in the user's own filters: that site is never blocked. */
        fun exception(raw: String): String? {
            val l = raw.trim().lowercase()
            if (!l.startsWith("@@||")) return null
            return l.substring(4).substringBefore('^').substringBefore('$').takeIf(::validDomain)
        }

        /** `##selector` (all sites) and `site.com,other.org##selector`; exceptions and script rules are skipped. */
        fun cosmeticLine(raw: String, generic: MutableList<String>, site: MutableMap<String, MutableList<String>>) {
            val line = raw.trim()
            val i = line.indexOf("##")
            if (i < 0 || line.startsWith("!") || line.contains("#@#") || line.contains("#?#") || line.contains("#$#")) return
            val selector = line.substring(i + 2)
            if (selector.isEmpty() || selector.startsWith("+js") || selector.contains(":-abp-") || selector.contains(":has-text(") ||
                selector.contains(":matches-") || selector.contains(":xpath(") || selector.contains(":style(") || selector.contains('{')
            ) return
            val domains = line.substring(0, i).split(',').map { it.trim().lowercase() }.filter { it.isNotEmpty() && !it.startsWith("~") }
            if (i == 0) generic += selector else domains.forEach { site.getOrPut(it) { ArrayList() } += selector }
        }

        /**
         * The class (".x") or id ("#x") an element must have somewhere in the page for [selector] to match: its first
         * one outside brackets and :not(...). Null for lists ("a, b": any part may match), escapes and plain tags.
         */
        fun keyOf(selector: String): String? {
            if ('\\' in selector) return null
            var key: String? = null
            var depth = 0
            var quote = ' '
            var i = 0
            while (i < selector.length) {
                val c = selector[i]
                when {
                    quote != ' ' -> if (c == quote) quote = ' '
                    c == '"' || c == '\'' -> quote = c
                    c == '[' || c == '(' -> depth++
                    c == ']' || c == ')' -> depth--
                    depth > 0 -> {}
                    c == ',' -> return null
                    (c == '.' || c == '#') && key == null -> {
                        var j = i + 1
                        while (j < selector.length && (selector[j].isLetterOrDigit() || selector[j] == '-' || selector[j] == '_')) j++
                        if (j > i + 1) key = selector.substring(i, j)
                        i = j - 1
                    }
                }
                i++
            }
            return key
        }

        fun cosmetic(lines: List<String>, generic: MutableList<String>, site: MutableMap<String, MutableList<String>>) =
            lines.forEach { cosmeticLine(it, generic, site) }

        fun parse(lines: List<String>): Set<String> = lines.mapNotNull { domainOf(it) }.toSet()
    }
}
