package com.amitdevstudio.dlora

import com.amitdevstudio.dlora.rss.RssParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RssTest {
    @Test fun rss() {
        val xml = """<?xml version="1.0"?>
            <rss version="2.0" xmlns:torrent="http://xmlns.ezrss.it/0.1/">
              <channel><title>Linux ISOs</title>
                <item><title>Debian 13 netinst</title><link>https://ex.com/page</link><guid>d13</guid>
                  <pubDate>Fri, 05 Dec 2026 09:00:00 +0000</pubDate>
                  <torrent:magnetURI><![CDATA[magnet:?xt=urn:btih:abc]]></torrent:magnetURI><torrent:contentLength>700</torrent:contentLength></item>
                <item><title>Fedora &amp; more</title><enclosure url="https://ex.com/f.torrent" length="42" type="application/x-bittorrent"/></item>
                <item><title>No link</title></item>
              </channel></rss>"""
        val (title, items) = RssParser.parse(xml)
        assertEquals("Linux ISOs", title)
        assertEquals(2, items.size)
        assertEquals("magnet:?xt=urn:btih:abc", items[0].link)
        assertEquals("d13", items[0].id)
        assertEquals(700L, items[0].size)
        assertTrue(items[0].date > 0)
        assertEquals("Fedora & more", items[1].title)
        assertEquals("https://ex.com/f.torrent", items[1].id)
        assertEquals(42L, items[1].size)
    }

    @Test fun atom() {
        val xml = """<feed xmlns="http://www.w3.org/2005/Atom"><title>Releases</title>
            <entry><title>v1.2</title><id>tag:1</id><updated>2026-12-05T09:00:00Z</updated>
              <link rel="alternate" href="https://ex.com/v1.2"/><link rel="enclosure" href="https://ex.com/app-1.2.apk"/></entry></feed>"""
        val (title, items) = RssParser.parse(xml)
        assertEquals("Releases", title)
        assertEquals("https://ex.com/app-1.2.apk", items.single().link)
        assertTrue(items.single().date > 0)
    }

    @Test fun filters() {
        assertTrue(RssParser.matches("Show S01E02 1080p WEB", "show 1080p", ""))
        assertFalse(RssParser.matches("Show S01E02 720p", "show 1080p", ""))
        assertFalse(RssParser.matches("Show S01E02 1080p CAM", "show", "cam, ts"))
        assertTrue(RssParser.matches("Show S01E02", "/s01e0[1-3]/", ""))
        assertFalse(RssParser.matches("Show S01E05", "/s01e0[1-3]/", ""))
        assertTrue(RssParser.matches("anything", "", ""))
    }
}
