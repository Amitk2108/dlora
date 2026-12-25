package com.amitdevstudio.dlora

import com.amitdevstudio.dlora.browser.Media
import com.amitdevstudio.dlora.browser.Sniffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SnifferTest {
    private val page = "https://site.example/watch"
    private fun m(url: String, kind: Media.Kind = Media.Kind.VIDEO, referer: String? = null) = Media(url, kind, page, null, referer)

    @Test fun playlistByTypeWithoutExtension() {
        assertEquals(Media.Kind.STREAM, Sniffer.classify("https://cdn.example/v1/abc.txt", mime = "application/vnd.apple.mpegurl"))
        assertEquals(Media.Kind.STREAM, Sniffer.classify("https://cdn.example/manifest", mime = "application/dash+xml; charset=utf-8"))
        assertNull(Sniffer.classify("https://cdn.example/piece", mime = "video/mp2t"))
        assertNull(Sniffer.classify("https://cdn.example/init", mime = "video/iso.segment"))
    }

    @Test fun tsAndPieces() {
        assertEquals(Media.Kind.VIDEO, Sniffer.classify("https://cdn.example/movie.ts"))
        assertNull(Sniffer.classify("https://cdn.example/hls/seg-12.ts"))
        assertNull(Sniffer.classify("https://cdn.example/hls/segment_3.ts"))
        assertNull(Sniffer.classify("https://cdn.example/dash/chunk-0001.m4s"))
    }

    @Test fun keyDropsRangesAndFragmentOnly() {
        assertEquals(Sniffer.key("https://CDN.example/v.mp4?id=7"), Sniffer.key("https://cdn.example/v.mp4?id=7&range=0-1000#t=5"))
        assertEquals("https://cdn.example/v.mp4?id=7&sig=x", Sniffer.key("https://cdn.example/v.mp4?id=7&bytes=1-2&sig=x"))
        assert(Sniffer.key("https://cdn.example/v.mp4?id=7") != Sniffer.key("https://cdn.example/v.mp4?id=8"))
    }

    @Test fun duplicatesTakeAMissingReferer() {
        val first = Sniffer.merge(emptyList(), m("https://cdn.example/v.mp4?range=0-1"))!!
        assertNull(Sniffer.merge(first, m("https://cdn.example/v.mp4?range=2-3")))
        val withReferer = Sniffer.merge(first, m("https://cdn.example/v.mp4", referer = "https://player.example/embed/1"))!!
        assertEquals(1, withReferer.size)
        assertEquals("https://player.example/embed/1", withReferer[0].referer)
    }

    @Test fun serverTypeTurnsAVideoTagIntoAStream() {
        val asVideo = Sniffer.merge(emptyList(), m("https://site.example/api/v1/stream.txt", referer = "https://site.example/p"))!!
        val upgraded = Sniffer.merge(asVideo, Media("https://site.example/api/v1/stream.txt", Media.Kind.STREAM, page, null,
            referer = "https://site.example/p", mime = "application/vnd.apple.mpegurl"))!!
        assertEquals(Media.Kind.STREAM, upgraded.single().kind)
        assertEquals("application/vnd.apple.mpegurl", upgraded.single().mime)
    }

    @Test fun singleTsIsAVideoButPiecesGo() {
        var list = Sniffer.merge(emptyList(), m("https://cdn.example/a.ts"))!!
        assertEquals(1, list.size)
        list = Sniffer.merge(list, m("https://cdn.example/b.ts"))!!
        assertEquals(2, list.size)
        // A third .ts on the same page: they are a stream's pieces.
        list = Sniffer.merge(list, m("https://cdn.example/c.ts"))!!
        assertEquals(0, list.size)
        // A playlist removes .ts entries and keeps new ones out.
        list = Sniffer.merge(Sniffer.merge(emptyList(), m("https://cdn.example/a.ts"))!!, m("https://cdn.example/x.m3u8", Media.Kind.STREAM))!!
        assertEquals(listOf("https://cdn.example/x.m3u8"), list.map { it.url })
        assertNull(Sniffer.merge(list, m("https://cdn.example/d.ts")))
    }
}
