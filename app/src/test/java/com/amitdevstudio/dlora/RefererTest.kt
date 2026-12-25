package com.amitdevstudio.dlora

import acr.browser.lightning.browser.tab.LinkPrivacy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RefererTest {
    @Test fun sameOriginSendsTheFullPage() {
        assertEquals("https://files.example/list?page=2", LinkPrivacy.referer("https://files.example/list?page=2#top", "https://files.example/get/1.zip"))
        assertEquals("http://127.0.0.1:8799/p/downloads", LinkPrivacy.referer("http://127.0.0.1:8799/p/downloads", "http://127.0.0.1:8799/dl/referer"))
    }

    @Test fun otherSitesGetOnlyTheOrigin() {
        assertEquals("https://blog.example/", LinkPrivacy.referer("https://blog.example/post/42", "https://cdn.example/file.zip"))
        assertEquals("http://127.0.0.1:8799/", LinkPrivacy.referer("http://127.0.0.1:8799/p/a", "http://127.0.0.1:9000/x"))
        assertEquals("https://site.example/", LinkPrivacy.referer("https://user:pw@site.example/a", "https://other.example/"))
    }

    @Test fun noneFromHttpsToHttpOrFromNonWebPages() {
        assertNull(LinkPrivacy.referer("https://secure.example/a", "http://plain.example/b"))
        assertNull(LinkPrivacy.referer("file:///data/user/0/app/homepage.html", "https://site.example/"))
        assertNull(LinkPrivacy.referer(null, "https://site.example/"))
        assertNull(LinkPrivacy.referer("about:blank", "https://site.example/"))
    }

    @Test fun headersKeepTheirOwnEntries() {
        val h = LinkPrivacy.withReferer(mapOf("Sec-GPC" to "1"), "https://a.example/x", "https://a.example/y")
        assertEquals(mapOf("Sec-GPC" to "1", "Referer" to "https://a.example/x"), h)
        assertEquals(mapOf("Sec-GPC" to "1"), LinkPrivacy.withReferer(mapOf("Sec-GPC" to "1"), null, "https://a.example/y"))
    }
}
