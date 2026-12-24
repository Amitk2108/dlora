package com.amitdevstudio.dlora.torrent

import android.content.Context
import com.amitdevstudio.dlora.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import org.w3c.dom.Element
import java.io.IOException
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.xml.parsers.DocumentBuilderFactory

/** One torrent found by a search. [link] is a magnet or a .torrent address. [seeders] is null when the source does not say. */
data class TorrentHit(
    val title: String,
    val link: String,
    val size: Long?,
    val seeders: Int?,
    val peers: Int?,
    val source: String,
    val date: Long?,
    /** Internet Archive: how many times the item was downloaded (it has no seeder count; the archive seeds itself). */
    val downloads: Long? = null,
    /** The torrent's info-hash in upper-case hex, when known: the same torrent from two sources has the same one. */
    val hash: String? = null,
)

/**
 * A search source the user added: a Torznab address (what Jackett and Prowlarr give for each indexer, and what
 * torrent apps and media servers use), with its API key.
 */
data class TorznabSource(val id: String = UUID.randomUUID().toString(), val name: String, val url: String, val apiKey: String = "")

/** What one source answered: its hits, or why it failed. */
data class SourceResult(val source: String, val hits: List<TorrentHit>, val error: String? = null)

/**
 * Torrent search. Built in: the Internet Archive (free films, books, music and software; every item has a torrent).
 * The GitHub version also searches Torznab sources the user adds. The Play version has only the Internet Archive:
 * Dlora names no torrent site and offers no place to plug one in there (Google Play's policy on unauthorized content).
 */
class TorrentSearch(context: Context) {
    private val prefs = context.getSharedPreferences("torrent_search", Context.MODE_PRIVATE)

    var archiveOn: Boolean
        get() = prefs.getBoolean("archive", true)
        set(v) = prefs.edit().putBoolean("archive", v).apply()

    fun sources(): List<TorznabSource> = if (!CUSTOM_SOURCES) emptyList() else runCatching {
        val a = JSONArray(prefs.getString("sources", "[]"))
        List(a.length()) { i ->
            a.getJSONObject(i).let { TorznabSource(it.getString("id"), it.getString("name"), it.getString("url"), it.optString("key")) }
        }
    }.getOrDefault(emptyList())

    @Synchronized fun put(s: TorznabSource) = save(sources().filter { it.id != s.id } + s)

    @Synchronized fun remove(id: String) = save(sources().filter { it.id != id })

    private fun save(list: List<TorznabSource>) = prefs.edit().putString("sources", JSONArray(list.map {
        JSONObject().put("id", it.id).put("name", it.name).put("url", it.url).put("key", it.apiKey)
    }).toString()).apply()

    /** Asks every switched-on source at once; a slow or broken one does not hold up the others. */
    suspend fun search(client: OkHttpClient, query: String): List<SourceResult> = coroutineScope {
        val quick = client.newBuilder().callTimeout(20, TimeUnit.SECONDS).build()
        val jobs = buildList {
            if (archiveOn) add(async { ask(ARCHIVE) { TorrentSearchParser.archive(get(quick, archiveUrl(query))) } })
            sources().forEach { s -> add(async { ask(s.name) { TorrentSearchParser.torznab(get(quick, torznabUrl(s, query)), s.name) } }) }
        }
        jobs.awaitAll()
    }

    private suspend fun ask(name: String, block: () -> List<TorrentHit>): SourceResult = withContext(Dispatchers.IO) {
        runCatching { SourceResult(name, block()) }.getOrElse { SourceResult(name, emptyList(), it.message ?: it.javaClass.simpleName) }
    }

    private fun get(client: OkHttpClient, url: String): String =
        client.newCall(Request.Builder().url(url).build()).execute().use { r ->
            if (!r.isSuccessful) throw IOException("HTTP ${r.code}")
            r.body.string()
        }

    companion object {
        const val ARCHIVE = "Internet Archive"

        /** Adding your own sources: the GitHub version only. */
        val CUSTOM_SOURCES = !BuildConfig.PLAY

        fun archiveUrl(query: String): String {
            // Titles only (whole-text matches bury the film under popular items that mention it); lending-only
            // items have no torrent, so they are left out. The archive's own best-match order is kept.
            val q = "title:($query) AND mediatype:(movies OR audio OR texts OR software OR image OR data) AND -access-restricted-item:true"
            return "https://archive.org/advancedsearch.php?q=" + enc(q) +
                listOf("identifier", "title", "item_size", "downloads", "publicdate").joinToString("") { "&fl[]=$it" } +
                "&rows=60&output=json"
        }

        /**
         * The address to search a Torznab source: its feed address plus `api?t=search`. Jackett gives ".../torznab/",
         * Prowlarr ".../1/"; an address already ending in "/api", or already holding the key, is kept as it is.
         */
        fun torznabUrl(s: TorznabSource, query: String): String {
            val base = s.url.trim().substringBefore('?').trimEnd('/')
            val url = (if (base.endsWith("/api")) base else "$base/api").toHttpUrlOrNull()?.newBuilder()
                ?: throw IOException("Not a web address")
            s.url.toHttpUrlOrNull()?.let { given -> given.queryParameterNames.forEach { n -> url.setQueryParameter(n, given.queryParameter(n)) } }
            url.setQueryParameter("t", "search").setQueryParameter("q", query)
            if (s.apiKey.isNotBlank()) url.setQueryParameter("apikey", s.apiKey.trim())
            return url.build().toString()
        }

        private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

        /**
         * The same torrent found by several sources shows once: the copy with the most seeders, naming every source.
         * Order is kept (first appearance).
         */
        fun merge(hits: List<TorrentHit>): List<TorrentHit> {
            val byKey = LinkedHashMap<String, TorrentHit>()
            for (h in hits) {
                val key = h.hash ?: h.link
                val old = byKey[key]
                byKey[key] = if (old == null) h else {
                    val best = if ((h.seeders ?: -1) > (old.seeders ?: -1)) h else old
                    best.copy(source = (old.source.split(", ") + h.source).distinct().joinToString(", "))
                }
            }
            return byKey.values.toList()
        }

        /** A magnet link's info-hash as upper-case hex (magnets carry it as 40 hex or 32 base32 characters). */
        fun infoHash(magnet: String?): String? {
            if (magnet == null || !magnet.startsWith("magnet:", true)) return null
            val v = Regex("(?i)xt=urn:btih:([a-z0-9]+)").find(magnet)?.groupValues?.get(1) ?: return null
            return when (v.length) {
                40 -> v.uppercase().takeIf { s -> s.all { it in "0123456789ABCDEF" } }
                32 -> base32ToHex(v.uppercase())
                else -> null
            }
        }

        private fun base32ToHex(s: String): String? {
            val alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"
            var bits = 0L; var count = 0
            val out = StringBuilder()
            for (c in s) {
                val v = alphabet.indexOf(c).takeIf { it >= 0 } ?: return null
                bits = (bits shl 5) or v.toLong(); count += 5
                while (count >= 4) { count -= 4; out.append("0123456789ABCDEF"[((bits shr count) and 15).toInt()]) }
            }
            return out.toString().takeIf { it.length == 40 }
        }
    }
}

/** Reads the sources' answers (pure functions, unit-tested). */
object TorrentSearchParser {
    /** The Internet Archive's advanced-search JSON; each item's torrent is "<id>_archive.torrent". */
    fun archive(json: String): List<TorrentHit> {
        val docs = JSONObject(json).getJSONObject("response").getJSONArray("docs")
        return List(docs.length()) { docs.getJSONObject(it) }.mapNotNull { d ->
            val id = d.optString("identifier").takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val title = d.opt("title").let { t -> if (t is JSONArray) t.optString(0) else t?.toString() }?.takeIf { it.isNotBlank() } ?: id
            TorrentHit(
                title = title,
                link = "https://archive.org/download/$id/${id}_archive.torrent",
                size = d.optLong("item_size", -1).takeIf { it > 0 },
                seeders = null, peers = null,
                source = TorrentSearch.ARCHIVE,
                date = d.optString("publicdate").takeIf { it.length >= 10 }?.let { iso(it) },
                downloads = d.optLong("downloads", -1).takeIf { it >= 0 },
            )
        }
    }

    /** A Torznab RSS answer. A magnet beats the .torrent address; an `<error>` answer becomes the source's error. */
    fun torznab(xml: String, source: String): List<TorrentHit> {
        val doc = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = false }.newDocumentBuilder()
            .parse(xml.byteInputStream())
        val root = doc.documentElement
        if (root.tagName == "error") throw IOException(root.getAttribute("description").ifBlank { "error ${root.getAttribute("code")}" })
        val items = root.getElementsByTagName("item")
        return (0 until items.length).mapNotNull { i ->
            val item = items.item(i) as Element
            val attrs = buildMap {
                val list = item.getElementsByTagName("torznab:attr")
                for (j in 0 until list.length) (list.item(j) as Element).let { put(it.getAttribute("name"), it.getAttribute("value")) }
            }
            val enclosure = (item.getElementsByTagName("enclosure").item(0) as? Element)?.getAttribute("url")
            val link = item.text("link")
            val torrent = attrs["magneturl"]?.takeIf { it.startsWith("magnet:") }
                ?: link?.takeIf { it.startsWith("magnet:") }
                ?: enclosure?.takeIf { it.isNotBlank() }
                ?: link?.takeIf { it.startsWith("http") }
                ?: return@mapNotNull null
            TorrentHit(
                title = item.text("title") ?: return@mapNotNull null,
                link = torrent,
                size = (item.text("size") ?: attrs["size"])?.toLongOrNull(),
                seeders = attrs["seeders"]?.toIntOrNull(),
                peers = attrs["peers"]?.toIntOrNull(),
                source = source,
                date = item.text("pubDate")?.let { rfc(it) },
                hash = attrs["infohash"]?.uppercase()?.takeIf { it.length == 40 } ?: TorrentSearch.infoHash(torrent),
            )
        }
    }

    private fun Element.text(tag: String): String? = (getElementsByTagName(tag).item(0) as? Element)?.textContent?.trim()?.takeIf { it.isNotEmpty() }

    private fun iso(s: String) = runCatching { SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(s.take(10))?.time }.getOrNull()

    private fun rfc(s: String) = runCatching { SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss Z", Locale.US).parse(s)?.time }.getOrNull()
}
