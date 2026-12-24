package com.amitdevstudio.dlora

import acr.browser.lightning.browser.tab.LinkPrivacy
import com.amitdevstudio.dlora.download.StatDay
import com.amitdevstudio.dlora.player.SubtitleFinder
import com.amitdevstudio.dlora.player.cleanName
import com.amitdevstudio.dlora.torrent.TorrentHit
import com.amitdevstudio.dlora.torrent.TorrentSearch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Browser link clean-up, torrent search merging, stats storage and the subtitle finder (9 Dec features). */
class NewFeaturesTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun trackingTagsComeOff() {
        assertEquals("https://example.com/a?id=5#top", LinkPrivacy.clean("https://example.com/a?utm_source=x&id=5&fbclid=abc#top"))
        assertEquals("https://example.com/a", LinkPrivacy.clean("https://example.com/a?UTM_Medium=mail&gclid=1"))
        assertEquals("https://example.com/a?q=utm_source", LinkPrivacy.clean("https://example.com/a?q=utm_source"))
        // Untouched: nothing to remove, not a web address.
        assertEquals("https://example.com/a?b=1&&c=2", LinkPrivacy.clean("https://example.com/a?b=1&&c=2"))
        assertEquals("magnet:?xt=urn:btih:x&utm_source=y", LinkPrivacy.clean("magnet:?xt=urn:btih:x&utm_source=y"))
    }

    @Test fun httpsFirst() {
        assertEquals("https://example.com/page?x=1", LinkPrivacy.httpsFirst("http://example.com/page?x=1"))
        assertNull(LinkPrivacy.httpsFirst("https://example.com/"))
        // Home network, a port of its own, plain names: left alone.
        listOf("http://192.168.1.1/", "http://router/", "http://printer.local/", "http://example.com:8080/", "http://[::1]/")
            .forEach { assertNull(it, LinkPrivacy.httpsFirst(it)) }
        LinkPrivacy.httpsFailed("https://no-https.example.org/x")
        assertNull(LinkPrivacy.httpsFirst("http://no-https.example.org/y"))
    }

    @Test fun magnetHashes() {
        val hex = "46116E3C460B1E57D942B044D7BBF60E70321B36"
        assertEquals(hex, TorrentSearch.infoHash("magnet:?xt=urn:btih:${hex.lowercase()}&dn=x"))
        assertEquals(hex, TorrentSearch.infoHash("magnet:?dn=x&xt=urn:btih:IYIW4PCGBMPFPWKCWBCNPO7WBZYDEGZW"))
        assertNull(TorrentSearch.infoHash("https://example.com/a.torrent"))
        assertNull(TorrentSearch.infoHash("magnet:?xt=urn:btih:tooshort"))
    }

    @Test fun duplicatesMerge() {
        fun hit(link: String, source: String, seeders: Int?, hash: String? = null) = TorrentHit("t", link, 10, seeders, null, source, null, hash = hash)
        val merged = TorrentSearch.merge(listOf(
            hit("magnet:a", "One", 5, "AA"), hit("https://b/x.torrent", "Two", 9, "AA"), hit("magnet:c", "One", 1, "CC"), hit("https://archive/x", "Archive", null),
        ))
        assertEquals(3, merged.size)
        assertEquals("https://b/x.torrent", merged[0].link)
        assertEquals("One, Two", merged[0].source)
        assertEquals("magnet:c", merged[1].link)
    }

    @Test fun statDaysRoundTrip() {
        val d = StatDay(total = 5_000, mobile = 1_000, files = 3, uploaded = 7, types = mapOf("VIDEO" to 4_000L, "TORRENT" to 1_000L))
        assertEquals(d, StatDay.decode(d.encode()))
        assertEquals(StatDay(10_000, 2_000, 6, 14, mapOf("VIDEO" to 8_000L, "TORRENT" to 2_000L)), d + d)
        assertNull(StatDay.decode("not json"))
    }

    @Test fun subtitleFingerprint() {
        val f = tmp.newFile("video.mkv").apply { writeBytes(ByteArray(200_000) { i -> ((i * 31 + 7) and 0xFF).toByte() }) }
        assertEquals("5f9fe02060a3cd40", SubtitleFinder.hash(f))
        assertNull(SubtitleFinder.hash(tmp.newFile("small.mkv").apply { writeBytes(ByteArray(1000)) }))
    }

    @Test fun subtitleAnswer() {
        val json = """{"data":[
            {"attributes":{"language":"en","release":"Film.2019.WEB","download_count":12,"moviehash_match":false,"files":[{"file_id":11,"file_name":"a.srt"}],"feature_details":{"movie_name":"Film"}}},
            {"attributes":{"language":"hi","release":"","download_count":3,"moviehash_match":true,"files":[{"file_id":22,"file_name":"b.srt"}]}},
            {"attributes":{"language":"en","files":[]}}]}"""
        val hits = SubtitleFinder.parse(json)
        assertEquals(listOf(22L, 11L), hits.map { it.fileId })
        assertEquals("b.srt", hits[0].release)
        assertEquals("Film", hits[1].title)
    }

    /**
     * A string the app defines only once (English) is overridden, on phones in that language, by a library that
     * translates the same name: Turkish testers saw "Lightning" as the app's title. None may slip through in the 13
     * languages Dlora ships.
     */
    @Test fun browserLibraryNeverRenamesAppStrings() {
        val res = java.io.File("../browser/src/main/res").takeIf { it.isDirectory } ?: java.io.File("browser/src/main/res")
        val appValues = java.io.File(res, "../../../../app/src/main/res/values").canonicalFile
        fun names(f: java.io.File) = Regex("<(?:string|plurals)\\s+name=\"([^\"]+)\"").findAll(f.readText()).map { it.groupValues[1] }.toSet()
        val appDefault = appValues.listFiles { f -> f.extension == "xml" }!!.flatMap { names(it) }.toSet()
        val shipped = listOf("ar", "de", "es", "fr", "hi", "in", "ja", "pt-rBR", "ru", "tr", "vi", "zh-rCN")
        for (lang in shipped) {
            val lib = java.io.File(res, "values-$lang/strings.xml").takeIf { it.exists() } ?: continue
            val app = java.io.File(appValues.parentFile, "values-$lang").listFiles { f -> f.extension == "xml" }.orEmpty().flatMap { names(it) }.toSet()
            val leaks = (names(lib) intersect appDefault) - app
            assertEquals("browser values-$lang overrides app strings", emptySet<String>(), leaks)
        }
    }

    @Test fun videoNames() {
        assertEquals("The Film 2019", cleanName("The.Film.2019.1080p.WEB-DL.x264"))
        assertEquals("holiday video", cleanName("holiday_video"))
    }
}
