package com.amitdevstudio.dlora.browser

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.util.concurrent.ConcurrentHashMap

/**
 * The AdBlock rules a list of whole domains can't hold: addresses and paths (`||site.com/ads/`, `/banner.js`), rules
 * for some request types or sites only (`$script,third-party,domain=news.com`), the lists' own exceptions (`@@…`,
 * which keep sites working, and `$document` / `$generichide` ones for whole pages), `$important` and `$badfilter`.
 *
 * Like the engines in uBlock Origin and Brave (ideas only, Dlora's own code), every rule is filed under one word of its
 * address that each matching address must contain, so a request is only compared with the few rules filed under the
 * words of its own address. Rules with no such word but only for some sites are filed under those sites.
 * Not supported, so skipped: regular-expression rules, scriptlets and rules that change requests (`$removeparam`,
 * `$csp`, `$header`…); a skipped rule never blocks anything.
 */
class NetworkFilters private constructor(
    private val block: Index,
    private val important: Index,
    private val allow: Index,
    private val pageAllow: Index,
    private val hideAllow: Index,
    private val hosts: List<HostGroup>,
) {
    /** Rules in use. */
    val size get() = block.count + important.count + allow.count + pageAllow.count + hideAllow.count + hosts.sumOf { it.size }

    @Volatile private var lastPage: Pair<String, Boolean>? = null


    /**
     * True when the request should be blocked. [domainHit]: the whole-domain list blocks its host; the lists'
     * exceptions still let it through, unless the blocking rule is `$important`.
     */
    fun blocks(url: String, pageUrl: String?, types: Int, domainHit: Boolean): Boolean {
        if (pageUrl != null && pageAllowed(pageUrl)) return false
        val r = Req(url, pageUrl, types)
        if (important.first(r) != null || hosts.any { it.important && it.matches(r) }) return true
        if (!domainHit && block.first(r) == null && hosts.none { !it.important && it.matches(r) }) return false
        return allow.first(r) == null
    }

    /** A `@@…$document` exception covers the whole page: nothing on it is blocked or hidden. */
    fun pageAllowed(pageUrl: String): Boolean {
        lastPage?.let { (page, allowed) -> if (page == pageUrl) return allowed }
        val allowed = pageAllow.first(Req(pageUrl, pageUrl, DOCUMENT)) != null
        lastPage = pageUrl to allowed
        return allowed
    }

    /** What the lists allow hiding on [host]: [HIDE_ALL], [HIDE_SITE_ONLY] (`$generichide`) or [HIDE_NONE] (`$elemhide`, `$document`). */
    fun hiding(host: String): Int {
        val page = "https://$host/"
        if (pageAllowed(page)) return HIDE_NONE
        val r = Req(page, page, DOCUMENT)
        var result = HIDE_ALL
        hideAllow.each(r) { f ->
            if (!f.matches(r, checkType = false)) return@each false
            if (f.flags and ELEMHIDE != 0) { result = HIDE_NONE; return@each true }
            result = HIDE_SITE_ONLY
            false
        }
        return result
    }

    /** One request, read once: its address in lower case, host, the page's host, whether they are different sites, the words. */
    internal class Req(val url: String, pageUrl: String?, val types: Int) {
        val lower: String = url.lowercase()
        val hostStart: Int
        val hostEnd: Int
        val pageHost: String?
        val thirdParty: Boolean
        val tokens: Collection<String>
        /** Fingerprints of the host and each domain above it (a.b.example.com, b.example.com, example.com, com). */
        val hostHashes: LongArray by lazy {
            val out = ArrayList<Long>(4)
            var i = hostStart
            while (i < hostEnd) {
                out += Blocker.DomainSet.hash(lower.substring(i, hostEnd))
                val dot = lower.indexOf('.', i)
                if (dot < 0 || dot >= hostEnd) break
                i = dot + 1
            }
            out.toLongArray()
        }

        init {
            val scheme = lower.indexOf("://")
            hostStart = if (scheme < 0) 0 else scheme + 3
            var end = hostStart
            while (end < lower.length && lower[end] != '/' && lower[end] != '?' && lower[end] != '#' && lower[end] != ':') end++
            hostEnd = end
            pageHost = pageUrl?.let(::hostOf)
            thirdParty = pageHost == null || site(lower.substring(hostStart, hostEnd)) != site(pageHost)
            tokens = tokensOf(lower)
        }
    }

    private class Filter(
        @JvmField val pattern: String,
        @JvmField val flags: Int,
        @JvmField val types: Int,
        @JvmField val include: Array<String>?,
        @JvmField val exclude: Array<String>?,
    ) {
        fun same(o: Filter) = pattern == o.pattern && flags == o.flags && types == o.types &&
            include.contentEquals(o.include) && exclude.contentEquals(o.exclude)

        fun matches(r: Req, checkType: Boolean = true): Boolean {
            if (checkType && if (types == 0) r.types and REQUESTS == 0 else types and r.types == 0) return false
            if (flags and THIRD != 0 && !r.thirdParty) return false
            if (flags and FIRST != 0 && r.thirdParty) return false
            if (include != null && (r.pageHost == null || include.none { under(r.pageHost, it) })) return false
            if (exclude != null && r.pageHost != null && exclude.any { under(r.pageHost, it) }) return false
            return urlMatches(if (flags and MATCH_CASE != 0) r.url else r.lower, r.hostStart, r.hostEnd)
        }

        private fun urlMatches(url: String, hostStart: Int, hostEnd: Int): Boolean {
            if (pattern.isEmpty()) return true
            if (flags and HOST_ANCHOR != 0) {
                for (p in hostStart until hostEnd) if ((p == hostStart || url[p - 1] == '.') && here(url, p, 0)) return true
                return false
            }
            if (flags and START_ANCHOR != 0) return here(url, 0, 0)
            // Candidates: where the pattern's leading literal text appears.
            var lit = 0
            while (lit < pattern.length && pattern[lit] != '*' && pattern[lit] != '^') lit++
            if (lit == 0) return (0..url.length).any { here(url, it, 0) }
            val head = pattern.substring(0, lit)
            var at = url.indexOf(head)
            while (at >= 0) {
                if (here(url, at, 0)) return true
                at = url.indexOf(head, at + 1)
            }
            return false
        }

        /** The pattern from [pi] matches the address from [ui]: `*` is anything, `^` a separator or the end. */
        private fun here(url: String, ui: Int, pi: Int): Boolean {
            var u = ui
            var p = pi
            while (p < pattern.length) {
                when (val c = pattern[p]) {
                    '*' -> {
                        var next = p + 1
                        while (next < pattern.length && pattern[next] == '*') next++
                        if (next == pattern.length) return true
                        for (k in u..url.length) if (here(url, k, next)) return true
                        return false
                    }
                    '^' -> {
                        if (u < url.length) {
                            if (!separator(url[u])) return false
                            u++
                        }
                        p++
                    }
                    else -> {
                        if (u >= url.length || url[u] != c) return false
                        u++
                        p++
                    }
                }
            }
            return flags and END_ANCHOR == 0 || u == url.length
        }
    }

    /**
     * Rules that are a host name with only a type or party (`email.tracker.com$image`, `||ads.net^$third-party`): the
     * tracking lists hold hundreds of thousands, so they are kept like the domain list, 8 bytes each, grouped by option.
     */
    private class HostGroup(val types: Int, val flags: Int, val important: Boolean) {
        private var builder: Blocker.DomainSet.Builder? = Blocker.DomainSet.Builder(256)
        private var set: Blocker.DomainSet? = null
        var size = 0
            private set

        fun add(host: String) { builder!!.add(host); size++ }
        fun remove(host: String) { builder!!.remove(host); size-- }
        fun finish() { set = builder!!.build(); builder = null }

        fun matches(r: Req): Boolean {
            if (if (types == 0) r.types and REQUESTS == 0 else types and r.types == 0) return false
            if (flags and THIRD != 0 && !r.thirdParty) return false
            if (flags and FIRST != 0 && r.thirdParty) return false
            val s = set ?: return false
            return r.hostHashes.any(s::containsHash)
        }
    }

    private class Index {
        val byToken = HashMap<String, ArrayList<Filter>>()
        val bySite = HashMap<String, ArrayList<Filter>>()
        val rest = ArrayList<Filter>()
        var count = 0

        private fun lists(f: Filter, token: String?, create: Boolean): List<ArrayList<Filter>> = when {
            token != null -> listOfNotNull(if (create) byToken.getOrPut(token) { ArrayList(2) } else byToken[token])
            f.include != null -> f.include.mapNotNull { if (create) bySite.getOrPut(it) { ArrayList(2) } else bySite[it] }
            else -> listOf(rest)
        }

        /** Files [f]; the same rule from another list is kept once. */
        fun add(f: Filter, token: String?) {
            val lists = lists(f, token, create = true)
            if (lists[0].any { it.same(f) }) return
            lists.forEach { it += f }
            count++
        }

        /** Takes out the rule a `$badfilter` line names. */
        fun remove(f: Filter, token: String?) {
            var found = false
            lists(f, token, create = false).forEach { l -> if (l.removeAll { it.same(f) }) found = true }
            if (found) count--
        }

        fun trim() {
            byToken.values.forEach { it.trimToSize() }
            bySite.values.forEach { it.trimToSize() }
            rest.trimToSize()
        }

        fun first(r: Req): Filter? {
            var hit: Filter? = null
            each(r) { if (it.matches(r)) { hit = it; true } else false }
            return hit
        }

        /** Every rule that may apply to [r], until [visit] returns true. */
        inline fun each(r: Req, visit: (Filter) -> Boolean) {
            for (t in r.tokens) byToken[t]?.forEach { if (visit(it)) return }
            var h = r.pageHost
            while (h != null) {
                bySite[h]?.forEach { if (visit(it)) return }
                val dot = h.indexOf('.')
                h = if (dot < 0) null else h.substring(dot + 1)
            }
            rest.forEach { if (visit(it)) return }
        }
    }

    /**
     * Files rules as the lists are read (holding the lists' lines would take tens of megabytes); `$badfilter` lines
     * take out the rule they name once every list is in.
     */
    class Builder {
        private val block = Index()
        private val important = Index()
        private val allow = Index()
        private val pageAllow = Index()
        private val hideAllow = Index()
        private val hosts = HashMap<Triple<Int, Int, Boolean>, HostGroup>()
        private val bad = ArrayList<String>()
        /** One copy of each site name, shared by every rule naming it. */
        private val names = HashMap<String, String>()

        /** A list line that isn't a whole-domain rule or a hiding rule. */
        fun add(raw: String) {
            val line = raw.trim()
            if (!candidate(line)) return
            val b = badTarget(line)
            if (b != null) bad += b else file(line, remove = false)
        }

        private fun file(line: String, remove: Boolean) {
            val p = parse(line, names) ?: return
            val f = p.filter
            fun Index.put() = if (remove) remove(f, p.token) else add(f, p.token)
            val host = if (p.exception) null else hostOnly(f)
            when {
                host != null -> hosts.getOrPut(Triple(f.types, f.flags and (FIRST or THIRD), p.important)) {
                    HostGroup(f.types, f.flags and (FIRST or THIRD), p.important)
                }.let { if (remove) it.remove(host) else it.add(host) }
                !p.exception -> (if (p.important) important else block).put()
                else -> {
                    if (f.flags and (ELEMHIDE or GENERICHIDE) != 0) hideAllow.put()
                    if (p.document) pageAllow.put()
                    if (p.requests) allow.put()
                }
            }
        }

        fun build(): NetworkFilters {
            bad.forEach { file(it, remove = true) }
            listOf(block, important, allow, pageAllow, hideAllow).forEach(Index::trim)
            hosts.values.forEach(HostGroup::finish)
            return NetworkFilters(block, important, allow, pageAllow, hideAllow, hosts.values.toList())
        }
    }

    private class Parsed(
        val filter: Filter, val token: String?, val exception: Boolean, val important: Boolean,
        val document: Boolean, val requests: Boolean,
    )

    companion object {
        const val SCRIPT = 1
        const val IMAGE = 2
        const val STYLESHEET = 4
        const val OBJECT = 8
        const val XHR = 16
        const val SUBDOCUMENT = 32
        const val PING = 64
        const val MEDIA = 128
        const val FONT = 256
        const val WEBSOCKET = 512
        const val OTHER = 1024
        const val DOCUMENT = 2048
        const val POPUP = 4096
        /** Every kind of request a page makes (not the page itself, not pop-ups). */
        const val REQUESTS = 2047

        const val HIDE_ALL = 0
        const val HIDE_SITE_ONLY = 1
        const val HIDE_NONE = 2

        private const val HOST_ANCHOR = 1
        private const val START_ANCHOR = 2
        private const val END_ANCHOR = 4
        private const val MATCH_CASE = 8
        private const val FIRST = 16
        private const val THIRD = 32
        private const val GENERICHIDE = 64
        private const val ELEMHIDE = 128

        private val TYPES = mapOf(
            "script" to SCRIPT, "image" to IMAGE, "stylesheet" to STYLESHEET, "css" to STYLESHEET, "object" to OBJECT,
            "object-subrequest" to OBJECT, "xmlhttprequest" to XHR, "xhr" to XHR, "subdocument" to SUBDOCUMENT,
            "frame" to SUBDOCUMENT, "ping" to PING, "beacon" to PING, "media" to MEDIA, "font" to FONT,
            "websocket" to WEBSOCKET, "other" to OTHER, "document" to DOCUMENT, "doc" to DOCUMENT, "popup" to POPUP,
            "all" to (REQUESTS or DOCUMENT or POPUP),
        )
        /** Options that only say how a block is answered (it still blocks). */
        private val BLOCKS_ANYWAY = setOf("empty", "mp4")

        /**
         * A blocked request answered with a stand-in (`$redirect=noopjs`): Dlora's own stand-ins are empty files and a
         * blank image, so only rules asking for an empty one are used. Rules wanting a working copy of a script that
         * pages call (Google's video-ad or analytics code) are skipped: blocking without it would break video players.
         */
        private fun emptyStandIn(value: String): Boolean {
            val r = value.lowercase().removePrefix("abp-resource:").substringBefore(':')
            return r.startsWith("noop") || r == "empty" || r.startsWith("blank-") || IMAGE_STAND_IN.matches(r)
        }
        private val IMAGE_STAND_IN = Regex("\\d+x\\d+(-transparent)?\\.(gif|png)")
        /** Words in nearly every address: a rule filed under one would be compared with nearly every request. */
        private val COMMON = setOf("http", "https", "www", "com", "net", "org", "js", "html", "php", "img", "images", "icon", "news", "static", "cdn")

        private fun separator(c: Char) = !(c.isLetterOrDigit() || c == '_' || c == '-' || c == '.' || c == '%')
        private fun word(c: Char) = c in 'a'..'z' || c in '0'..'9' || c == '%'

        /** [host] is [domain] or below it. */
        internal fun under(host: String, domain: String) =
            host.endsWith(domain) && (host.length == domain.length || host[host.length - domain.length - 1] == '.')

        internal fun hostOf(url: String): String? {
            val l = url.lowercase()
            val s = l.indexOf("://").takeIf { it >= 0 }?.plus(3) ?: return null
            var e = s
            while (e < l.length && l[e] != '/' && l[e] != '?' && l[e] != '#' && l[e] != ':') e++
            return l.substring(s, e).substringAfterLast('@').takeIf { it.isNotEmpty() }
        }

        private val sites = ConcurrentHashMap<String, String>()
        @Volatile private var suffixList = true

        /** The site a host belongs to (news.example.co.uk → example.co.uk), so "third-party" means another site. */
        internal fun site(host: String): String {
            sites[host]?.let { return it }
            val s = (if (suffixList) runCatching { "https://$host/".toHttpUrlOrNull()?.topPrivateDomain() }
                .onFailure { suffixList = false }.getOrNull() else null) ?: roughSite(host)
            if (sites.size > 4000) sites.clear()
            sites[host] = s
            return s
        }

        /**
         * Without the public suffix list (OkHttp reads it from the app's assets): the last two labels, or three under a
         * short second level of a country ending (example.co.uk). shortcut: misses rare endings like github.io.
         */
        internal fun roughSite(host: String): String {
            if (host.all { it.isDigit() || it == '.' } || ':' in host) return host
            val labels = host.split('.')
            if (labels.size <= 2) return host
            val n = if (labels.last().length == 2 && labels[labels.size - 2].length <= 3) 3 else 2
            return labels.takeLast(n).joinToString(".")
        }

        internal fun tokensOf(lower: String): Collection<String> {
            val out = LinkedHashSet<String>()
            var i = 0
            while (i < lower.length) {
                if (!word(lower[i])) { i++; continue }
                val s = i
                while (i < lower.length && word(lower[i])) i++
                if (i - s >= 2) out += lower.substring(s, i)
            }
            return out
        }

        /** Not a comment, hosts line, hiding rule or HTML/script rule. */
        private fun candidate(l: String): Boolean {
            if (l.isEmpty() || l[0] == '!' || l[0] == '[' || l[0] == '#' || l.startsWith("0.0.0.0") || l.startsWith("127.0.0.1")) return false
            if (' ' in l || '\t' in l || "\$\$" in l || "\$@\$" in l) return false
            val hash = l.indexOf('#')
            if (hash >= 0 && hash + 1 < l.length && l[hash + 1] in "#@?$%") return false
            return true
        }

        /** For a `$badfilter` line, the rule it takes out (the same line without the option). */
        private fun badTarget(line: String): String? {
            val d = line.lastIndexOf('$')
            if (d < 0 || !line.substring(d + 1).split(',').any { it.equals("badfilter", true) }) return null
            val opts = line.substring(d + 1).split(',').filterNot { it.equals("badfilter", true) }
            return if (opts.isEmpty()) line.substring(0, d) else line.substring(0, d + 1) + opts.joinToString(",")
        }

        private fun parse(raw: String, names: HashMap<String, String>): Parsed? {
            var line = raw
            val exception = line.startsWith("@@")
            if (exception) line = line.substring(2)
            // shortcut: regular-expression rules are skipped (a few hundred in the default lists); add a regex matcher if lists come to rely on them.
            if (line.startsWith("/") && line.length > 2 && (line.endsWith("/") || "/\$" in line)) return null
            var opts = ""
            val d = line.lastIndexOf('$')
            if (d >= 0) {
                opts = line.substring(d + 1)
                line = line.substring(0, d)
            }
            var flags = 0
            var pos = 0
            var neg = 0
            var important = false
            var include: MutableList<String>? = null
            var exclude: MutableList<String>? = null
            if (opts.isNotEmpty()) for (o in opts.split(',')) {
                val not = o.startsWith('~')
                val name = o.removePrefix("~").substringBefore('=').lowercase()
                when (name) {
                    "third-party", "3p" -> flags = flags or if (not) FIRST else THIRD
                    "first-party", "1p" -> flags = flags or if (not) THIRD else FIRST
                    "domain", "from" -> for (e in o.substringAfter('=', "").split('|')) {
                        val dom = e.removePrefix("~").lowercase().let { names.getOrPut(it) { it } }
                        // "example.*" and regex domains: skipped, since a rule that lost its sites would block everywhere.
                        if (dom.isEmpty() || '*' in dom || '/' in dom) return null
                        if (e.startsWith('~')) (exclude ?: ArrayList<String>().also { exclude = it }) += dom
                        else (include ?: ArrayList<String>().also { include = it }) += dom
                    }
                    "important" -> important = true
                    "match-case" -> flags = flags or MATCH_CASE
                    "elemhide", "ehide" -> flags = flags or ELEMHIDE
                    "generichide", "ghide" -> flags = flags or GENERICHIDE
                    "redirect", "rewrite" -> if (!emptyStandIn(o.substringAfter('=', ""))) return null
                    in BLOCKS_ANYWAY -> {}
                    in TYPES -> if (not) neg = neg or TYPES.getValue(name) else pos = pos or TYPES.getValue(name)
                    else -> return null
                }
            }
            if (flags and (ELEMHIDE or GENERICHIDE) != 0 && !exception) return null
            val types = when {
                pos != 0 && neg != 0 -> pos and neg.inv()
                pos != 0 -> pos
                neg != 0 -> (REQUESTS or DOCUMENT) and neg.inv()
                else -> 0
            }
            // "@@||site^$generichide" only changes hiding; "$document" must be asked for by name to cover a whole page.
            val hideOnly = flags and (ELEMHIDE or GENERICHIDE) != 0 && pos == 0 && neg == 0
            val document = exception && pos and DOCUMENT != 0 && neg and DOCUMENT == 0
            val requests = !hideOnly && (types == 0 || types and REQUESTS != 0)
            // A block rule only for pages or pop-ups: Dlora never blocks the page itself.
            if (!exception && !requests) return null
            if (flags and (ELEMHIDE or GENERICHIDE) == 0 && !document && !requests) return null

            if (line.startsWith("||")) { flags = flags or HOST_ANCHOR; line = line.substring(2) }
            else if (line.startsWith("|")) { flags = flags or START_ANCHOR; line = line.substring(1) }
            if (line.endsWith("|")) { flags = flags or END_ANCHOR; line = line.dropLast(1) }
            while (line.startsWith("*")) { line = line.substring(1); flags = flags and (HOST_ANCHOR or START_ANCHOR).inv() }
            while (line.endsWith("*")) { line = line.dropLast(1); flags = flags and END_ANCHOR.inv() }
            // A rule matching every address must at least be limited to some sites.
            if (line.isEmpty() && include == null) return null
            if (flags and MATCH_CASE == 0) line = line.lowercase()
            val pattern = line
            val f = Filter(pattern, flags, if (types == 0) 0 else types and (REQUESTS or DOCUMENT),
                include?.toTypedArray(), exclude?.toTypedArray())
            return Parsed(f, tokenFor(pattern.lowercase(), flags), exception, important, document, requests)
        }

        private val HOST_NAME = Regex("[a-z0-9-]+(\\.[a-z0-9-]+)+")

        /** The host a rule names and nothing else (`||ads.net^`, `.tracker.com^`, `email.tracker.com`), or null. */
        private fun hostOnly(f: Filter): String? {
            if (f.include != null || f.exclude != null || f.flags and (MATCH_CASE or START_ANCHOR or END_ANCHOR) != 0) return null
            var p = f.pattern.removeSuffix("^")
            if (f.flags and HOST_ANCHOR == 0) p = p.removePrefix(".")
            return p.takeIf { HOST_NAME.matches(it) }
        }

        /** The word every matching address must contain whole, the longest one that isn't [COMMON]; null if none. */
        private fun tokenFor(p: String, flags: Int): String? {
            var best: String? = null
            var i = 0
            while (i < p.length) {
                if (!word(p[i])) { i++; continue }
                val s = i
                while (i < p.length && word(p[i])) i++
                val startOk = if (s == 0) flags and (HOST_ANCHOR or START_ANCHOR) != 0 else p[s - 1] != '*'
                val endOk = if (i == p.length) flags and END_ANCHOR != 0 else p[i] != '*'
                if (!startOk || !endOk || i - s < 2) continue
                val t = p.substring(s, i)
                val b = best
                if (b == null || (b in COMMON && t !in COMMON) || ((b in COMMON) == (t in COMMON) && t.length > b.length)) best = t
            }
            return best
        }

        /** What kinds of request this may be: WebView doesn't say, so it is read from the Accept header and the ending. */
        fun typesOf(url: String, accept: String?, mainFrame: Boolean): Int {
            if (mainFrame) return DOCUMENT
            val a = accept.orEmpty().lowercase()
            when {
                a.startsWith("text/css") -> return STYLESHEET
                a.startsWith("image/") -> return IMAGE
                a.startsWith("text/html") -> return SUBDOCUMENT
            }
            val path = url.substringBefore('?').substringBefore('#')
            return when (path.substringAfterLast('/').substringAfterLast('.', "").lowercase()) {
                "js", "mjs" -> SCRIPT
                "css" -> STYLESHEET
                "png", "jpg", "jpeg", "gif", "webp", "svg", "ico", "avif", "bmp" -> IMAGE
                "woff", "woff2", "ttf", "otf", "eot" -> FONT
                "mp4", "webm", "m3u8", "mpd", "ts", "m4s", "mp3", "aac", "ogg", "wav", "m4a" -> MEDIA
                "html", "htm" -> SUBDOCUMENT or XHR
                // Scripts, fetches, beacons, fonts and players all send Accept: */*.
                else -> SCRIPT or XHR or PING or MEDIA or FONT or OBJECT or OTHER or WEBSOCKET
            }
        }
    }
}
