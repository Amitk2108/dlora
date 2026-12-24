package com.amitdevstudio.dlora.rss

import android.content.Context
import com.amitdevstudio.dlora.download.DownloadManager
import com.amitdevstudio.dlora.download.NewDownload
import com.amitdevstudio.dlora.data.db.Kind
import com.amitdevstudio.dlora.torrent.isTorrentLink
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import org.w3c.dom.Element
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.UUID
import javax.xml.parsers.DocumentBuilderFactory

data class Feed(
    val id: String = UUID.randomUUID().toString(),
    val url: String,
    val name: String = "",
    /** Words that must all be in the title, or "/regex/". Blank = everything. */
    val include: String = "",
    /** Any of these words in the title skips the item. */
    val exclude: String = "",
    /** New matching items start downloading by themselves. */
    val auto: Boolean = false,
    val lastCheck: Long = 0,
    val error: String? = null,
)

data class FeedItem(val id: String, val title: String, val link: String, val date: Long, val size: Long?)

/** RSS 2.0 and Atom, including the torrent fields many trackers add (magnet link, size). */
object RssParser {
    fun parse(xml: String): Pair<String?, List<FeedItem>> {
        val f = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = false
            isCoalescing = true
            isExpandEntityReferences = false
            // Feeds come from the internet: no DOCTYPE tricks (where the platform parser supports the switch).
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
        }
        val doc = f.newDocumentBuilder().parse(xml.trim().byteInputStream())
        val root = doc.documentElement
        val atom = root.tagName.equals("feed", true)
        val title = (if (atom) root.child("title") else (root.firstElement("channel") ?: root).child("title"))?.textContent?.trim()
        val nodes = root.getElementsByTagName(if (atom) "entry" else "item")
        val items = (0 until nodes.length).mapNotNull { i ->
            val e = nodes.item(i) as Element
            val name = e.child("title")?.textContent?.trim().orEmpty()
            val link = if (atom) {
                val links = e.children("link")
                (links.firstOrNull { it.getAttribute("rel") == "enclosure" } ?: links.firstOrNull())?.getAttribute("href").orEmpty()
            } else {
                e.child("torrent:magnetURI")?.textContent?.trim()?.takeIf { it.isNotEmpty() }
                    ?: e.child("enclosure")?.getAttribute("url")?.takeIf { it.isNotBlank() }
                    ?: e.child("link")?.textContent?.trim().orEmpty()
            }
            if (link.isBlank()) return@mapNotNull null
            val size = e.child("torrent:contentLength")?.textContent?.trim()?.toLongOrNull()
                ?: e.child("contentLength")?.textContent?.trim()?.toLongOrNull()
                ?: e.child("enclosure")?.getAttribute("length")?.toLongOrNull()?.takeIf { it > 0 }
            val date = date(e.child(if (atom) "updated" else "pubDate")?.textContent ?: e.child("published")?.textContent)
            val id = (e.child(if (atom) "id" else "guid")?.textContent?.trim()).takeUnless { it.isNullOrBlank() } ?: link
            FeedItem(id, name.ifBlank { link }, link.trim(), date, size)
        }
        return title to items
    }

    /** [include]: all words must appear (any case), or a /regex/. [exclude]: any word appearing skips it. */
    fun matches(title: String, include: String, exclude: String): Boolean {
        val inc = include.trim()
        val ok = when {
            inc.isEmpty() -> true
            inc.length > 2 && inc.startsWith('/') && inc.endsWith('/') ->
                runCatching { Regex(inc.substring(1, inc.length - 1), RegexOption.IGNORE_CASE).containsMatchIn(title) }.getOrDefault(false)
            else -> inc.split(Regex("\\s+")).all { title.contains(it, ignoreCase = true) }
        }
        return ok && exclude.split(Regex("[\\s,]+")).filter { it.isNotBlank() }.none { title.contains(it, ignoreCase = true) }
    }

    private fun date(s: String?): Long {
        val t = s?.trim().orEmpty()
        if (t.isEmpty()) return 0
        return listOf("EEE, dd MMM yyyy HH:mm:ss Z", "EEE, dd MMM yyyy HH:mm Z", "yyyy-MM-dd'T'HH:mm:ssXXX", "yyyy-MM-dd'T'HH:mm:ss.SSSXXX")
            .firstNotNullOfOrNull { p -> runCatching { SimpleDateFormat(p, Locale.US).parse(t)?.time }.getOrNull() } ?: 0
    }

    private fun Element.children(tag: String): List<Element> =
        (0 until childNodes.length).mapNotNull { childNodes.item(it) as? Element }.filter { it.tagName.equals(tag, true) }

    private fun Element.child(tag: String): Element? = children(tag).firstOrNull()
    private fun Element.firstElement(tag: String): Element? = getElementsByTagName(tag).item(0) as? Element
}

/** The user's feeds, which items each has already offered, and the check that starts new matching items. */
class RssFeeds(context: Context) {
    private val prefs = context.getSharedPreferences("rss", Context.MODE_PRIVATE)

    fun all(): List<Feed> = runCatching {
        val a = JSONArray(prefs.getString("feeds", "[]"))
        (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            Feed(o.getString("id"), o.getString("url"), o.optString("name"), o.optString("include"), o.optString("exclude"),
                o.optBoolean("auto"), o.optLong("lastCheck"), o.optString("error").ifBlank { null })
        }
    }.getOrDefault(emptyList())

    private fun save(list: List<Feed>) = prefs.edit().putString("feeds", JSONArray(list.map { f ->
        JSONObject().put("id", f.id).put("url", f.url).put("name", f.name).put("include", f.include).put("exclude", f.exclude)
            .put("auto", f.auto).put("lastCheck", f.lastCheck).put("error", f.error.orEmpty())
    }).toString()).apply()

    @Synchronized fun put(feed: Feed) = save(all().filter { it.id != feed.id } + feed)
    @Synchronized fun remove(id: String) { save(all().filter { it.id != id }); prefs.edit().remove("seen_$id").apply() }

    fun fetch(client: OkHttpClient, feed: Feed): List<FeedItem> {
        val xml = client.newCall(Request.Builder().url(feed.url).header("Accept", "application/rss+xml, application/atom+xml, text/xml, */*").build())
            .execute().use { r -> if (!r.isSuccessful) throw IOException("HTTP ${r.code}"); r.body.string() }
        val (title, items) = RssParser.parse(xml)
        if (feed.name.isBlank() && !title.isNullOrBlank()) put(feed.copy(name = title))
        return items
    }

    /**
     * Checks [feed]; matching items not offered before start downloading when the feed is automatic. The first
     * check only remembers what is there already, so adding a feed does not download its whole history.
     */
    @Synchronized fun check(client: OkHttpClient, feed: Feed, manager: DownloadManager) {
        val result = runCatching { fetch(client, feed) }
        val current = all().firstOrNull { it.id == feed.id } ?: return
        result.onFailure { put(current.copy(lastCheck = System.currentTimeMillis(), error = it.message ?: it.javaClass.simpleName)) }
        val items = result.getOrNull() ?: return
        val seen = prefs.getStringSet("seen_${feed.id}", emptySet()).orEmpty()
        val fresh = items.filter { it.id !in seen }
        if (current.lastCheck > 0 && current.auto) fresh.filter { RssParser.matches(it.title, current.include, current.exclude) }.forEach { item ->
            kotlinx.coroutines.runBlocking {
                manager.add(NewDownload(url = item.link, kind = if (isTorrentLink(item.link, null)) Kind.TORRENT else Kind.HTTP, total = item.size))
            }
            android.util.Log.i("Dlora", "rss: added ${item.title}")
        }
        // Remember at most the latest 500 per feed.
        prefs.edit().putStringSet("seen_${feed.id}", (items.map { it.id } + seen).distinct().take(500).toSet()).apply()
        put(current.copy(lastCheck = System.currentTimeMillis(), error = null))
    }
}
