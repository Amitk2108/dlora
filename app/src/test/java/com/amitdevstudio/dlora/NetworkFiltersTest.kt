package com.amitdevstudio.dlora

import com.amitdevstudio.dlora.browser.NetworkFilters
import com.amitdevstudio.dlora.browser.NetworkFilters.Companion.IMAGE
import com.amitdevstudio.dlora.browser.NetworkFilters.Companion.SCRIPT
import com.amitdevstudio.dlora.browser.NetworkFilters.Companion.XHR
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NetworkFiltersTest {
    private fun filters(vararg lines: String) = NetworkFilters.Builder().apply { lines.forEach(::add) }.build()
    private fun NetworkFilters.blocks(url: String, page: String = "https://news.com/", types: Int = SCRIPT, domainHit: Boolean = false) =
        blocks(url, page, types, domainHit)

    @Test fun pathAndAnchors() {
        val f = filters("||site.com/ads/*", "/banner.js", "|https://start.net/x", "end.gif|", "||ads.example.com^")
        assertTrue(f.blocks("https://site.com/ads/x.js"))
        assertTrue(f.blocks("https://www.site.com/ads/"))
        assertFalse(f.blocks("https://site.com/news"))
        assertFalse(f.blocks("https://notsite.com/ads/x.js"))
        assertTrue(f.blocks("https://cdn.any.org/img/banner.js?v=2"))
        assertTrue(f.blocks("https://start.net/x1"))
        assertFalse(f.blocks("https://other.net/?u=https://start.net/x"))
        assertTrue(f.blocks("https://a.org/end.gif", types = IMAGE))
        assertFalse(f.blocks("https://a.org/end.gif?x", types = IMAGE))
        assertTrue(f.blocks("https://ads.example.com/x"))
        assertTrue(f.blocks("https://ads.example.com:8443/x"))
        assertTrue(f.blocks("https://ads.example.com"))
        assertFalse(f.blocks("https://ads.example.com.evil.net/x"))
    }

    @Test fun wildcardsAndCase() {
        val f = filters("/ad*/track^", "||cdn.io/AdBox.js\$match-case")
        assertTrue(f.blocks("https://x.com/adserver/v2/track?id=1"))
        assertFalse(f.blocks("https://x.com/adserver/v2/tracker"))
        assertTrue(f.blocks("https://cdn.io/AdBox.js"))
        assertFalse(f.blocks("https://cdn.io/adbox.js"))
    }

    @Test fun partyTypesAndSites() {
        val f = filters("||cdn.example.com/t.js\$third-party", "/ads.js\$script", "||px.net^\$image,domain=news.com|~sport.news.com",
            "||track.org^\$~image")
        assertTrue(f.blocks("https://cdn.example.com/t.js", "https://news.com/"))
        assertFalse(f.blocks("https://cdn.example.com/t.js", "https://www.example.com/"))
        assertTrue(f.blocks("https://a.com/ads.js"))
        assertFalse(f.blocks("https://a.com/ads.js", types = IMAGE))
        assertTrue(f.blocks("https://px.net/1.gif", "https://www.news.com/a", IMAGE))
        assertFalse(f.blocks("https://px.net/1.gif", "https://sport.news.com/", IMAGE))
        assertFalse(f.blocks("https://px.net/1.gif", "https://other.com/", IMAGE))
        assertFalse(f.blocks("https://px.net/1.js", "https://news.com/", SCRIPT))
        assertTrue(f.blocks("https://track.org/c", types = XHR))
        assertFalse(f.blocks("https://track.org/c.gif", types = IMAGE))
    }

    @Test fun exceptionsImportantAndBadfilter() {
        val f = filters("@@||ads.net/needed.js", "||ads.net/x.js\$important", "@@||ads.net/x.js", "||y.com/ad.js", "||y.com/ad.js\$badfilter")
        // A host the domain list blocks still loads what the lists' exceptions allow.
        assertFalse(f.blocks("https://ads.net/needed.js", domainHit = true))
        assertTrue(f.blocks("https://ads.net/other.js", domainHit = true))
        assertTrue(f.blocks("https://ads.net/x.js"))
        assertFalse(f.blocks("https://y.com/ad.js"))
    }

    @Test fun wholePageExceptionsAndHiding() {
        val f = filters("/banner.js", "@@||goodsite.com^\$document", "@@||shop.com^\$generichide", "@@||clean.org^\$elemhide")
        assertFalse(f.blocks("https://x.com/banner.js", "https://goodsite.com/page"))
        assertTrue(f.blocks("https://x.com/banner.js", "https://shop.com/"))
        assertEquals(NetworkFilters.HIDE_SITE_ONLY, f.hiding("www.shop.com"))
        assertEquals(NetworkFilters.HIDE_NONE, f.hiding("clean.org"))
        assertEquals(NetworkFilters.HIDE_NONE, f.hiding("goodsite.com"))
        assertEquals(NetworkFilters.HIDE_ALL, f.hiding("news.com"))
    }

    @Test fun siteOnlyRulesWithoutAWord() {
        val f = filters("*\$script,third-party,domain=bad.com")
        assertTrue(f.blocks("https://any.cdn.net/lib.js", "https://www.bad.com/"))
        assertFalse(f.blocks("https://any.cdn.net/lib.js", "https://good.com/"))
        assertFalse(f.blocks("https://bad.com/own.js", "https://bad.com/"))
    }

    @Test fun skipsWhatItCannotDo() {
        val f = filters("/ads[0-9]+/", "||x.com^\$removeparam=utm", "||x.com^\$csp=script-src 'none'", "example.com##.ad",
            "*\$script", "! comment", "[Adblock Plus 2.0]", "0.0.0.0 ads.com", "site.com#@#.ad", "x.com#\$#abort-on-property-read a",
            "||popup.com^\$popup", "||e.com^\$domain=shop.*")
        assertEquals(0, f.size)
    }

    @Test fun requestKinds() {
        assertEquals(IMAGE, NetworkFilters.typesOf("https://a.com/x", "image/avif,image/webp,*/*", false))
        assertEquals(NetworkFilters.STYLESHEET, NetworkFilters.typesOf("https://a.com/x", "text/css,*/*;q=0.1", false))
        assertEquals(NetworkFilters.SUBDOCUMENT, NetworkFilters.typesOf("https://a.com/frame", "text/html,application/xhtml+xml", false))
        assertEquals(SCRIPT, NetworkFilters.typesOf("https://a.com/app.js?v=1", "*/*", false))
        assertEquals(NetworkFilters.DOCUMENT, NetworkFilters.typesOf("https://a.com/", "text/html", true))
        assertTrue(NetworkFilters.typesOf("https://a.com/gtag/js?id=1", "*/*", false) and SCRIPT != 0)
        assertTrue(NetworkFilters.typesOf("https://a.com/gtag/js?id=1", "*/*", false) and IMAGE == 0)
    }
}
