package com.amitdevstudio.dlora

import com.amitdevstudio.dlora.torrent.TorrentSearch
import com.amitdevstudio.dlora.torrent.TorrentSearchParser
import com.amitdevstudio.dlora.torrent.TorznabSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class TorrentSearchTest {
    @Test fun archive() {
        val json = """{"response":{"numFound":3,"docs":[
            {"identifier":"night_of_the_living_dead","title":"Night of the Living Dead","item_size":1234567,"downloads":99,"publicdate":"2008-01-02T03:04:05Z"},
            {"identifier":"two_titles","title":["First title","Second"]},
            {"title":"no identifier"}]}}"""
        val hits = TorrentSearchParser.archive(json)
        assertEquals(2, hits.size)
        assertEquals("https://archive.org/download/night_of_the_living_dead/night_of_the_living_dead_archive.torrent", hits[0].link)
        assertEquals(1234567L, hits[0].size)
        assertEquals(99L, hits[0].downloads)
        assertTrue(hits[0].date!! > 0)
        assertNull(hits[0].seeders)
        assertEquals("First title", hits[1].title)
        assertNull(hits[1].size)
    }

    @Test fun torznab() {
        val xml = """<?xml version="1.0" encoding="UTF-8"?>
            <rss version="2.0" xmlns:torznab="http://torznab.com/schemas/2015/feed"><channel>
              <item><title>Ubuntu 26.04 desktop</title><link>http://jackett:9117/dl/x/?file=ubuntu</link><size>6000000000</size>
                <pubDate>Fri, 05 Dec 2026 09:00:00 +0000</pubDate>
                <enclosure url="http://jackett:9117/dl/x/?file=ubuntu" length="6000000000" type="application/x-bittorrent"/>
                <torznab:attr name="seeders" value="120"/><torznab:attr name="peers" value="140"/>
                <torznab:attr name="magneturl" value="magnet:?xt=urn:btih:abc"/></item>
              <item><title>Debian &amp; friends</title><enclosure url="https://ex.com/d.torrent" length="1" type="application/x-bittorrent"/>
                <torznab:attr name="seeders" value="3"/></item>
              <item><title>No link at all</title></item>
            </channel></rss>"""
        val hits = TorrentSearchParser.torznab(xml, "Mine")
        assertEquals(2, hits.size)
        assertEquals("magnet:?xt=urn:btih:abc", hits[0].link)
        assertEquals(120, hits[0].seeders)
        assertEquals(140, hits[0].peers)
        assertEquals(6000000000L, hits[0].size)
        assertTrue(hits[0].date!! > 0)
        assertEquals("Debian & friends", hits[1].title)
        assertEquals("https://ex.com/d.torrent", hits[1].link)
        assertEquals("Mine", hits[1].source)
    }

    @Test(expected = IOException::class) fun torznabError() {
        TorrentSearchParser.torznab("""<error code="100" description="Invalid API Key"/>""", "Mine")
    }

    @Test fun torznabAddress() {
        fun url(u: String, key: String = "") = TorrentSearch.torznabUrl(TorznabSource(name = "x", url = u, apiKey = key), "big buck")
        // Jackett's "Copy Torznab feed" address
        assertEquals("http://192.168.1.5:9117/api/v2.0/indexers/all/results/torznab/api?t=search&q=big%20buck&apikey=K",
            url("http://192.168.1.5:9117/api/v2.0/indexers/all/results/torznab/", "K"))
        // already ending in /api, with the key inside
        assertEquals("http://h:9696/1/api?apikey=K&t=search&q=big%20buck", url("http://h:9696/1/api?apikey=K"))
    }

    @Test fun archiveAddress() {
        val u = TorrentSearch.archiveUrl("night of the living dead")
        assertTrue(u, u.startsWith("https://archive.org/advancedsearch.php?q=title%3A%28night+of+the+living+dead%29+AND+mediatype"))
        assertTrue(u.contains("-access-restricted-item%3Atrue"))
        assertTrue(u.contains("&output=json"))
    }
}
