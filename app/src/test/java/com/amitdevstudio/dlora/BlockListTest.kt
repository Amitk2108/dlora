package com.amitdevstudio.dlora

import com.amitdevstudio.dlora.browser.Blocker
import com.amitdevstudio.dlora.browser.FilterSources
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class BlockListTest {
    @Test fun wholeDomainRulesOnly() {
        assertEquals("ads.example.com", Blocker.domainOf("0.0.0.0\tads.example.com # comment"))
        assertEquals("ads.example.com", Blocker.domainOf("127.0.0.1  ads.example.com"))
        assertNull(Blocker.domainOf("0.0.0.0 localhost"))
        assertEquals("tracker.net", Blocker.domainOf("||tracker.net^"))
        assertEquals("pop.net", Blocker.domainOf("||pop.net^\$important"))
        // Only for some request kinds: the browser's engine obeys the options, the system-wide blocker blocks it whole.
        assertNull(Blocker.domainOf("||cdn.net^\$third-party,script"))
        assertEquals("cdn.net", Blocker.typedDomainOf("||cdn.net^\$third-party,script"))
        // A pop-up rule is about pop-ups, never the site itself (it blanked canyoublockit.com).
        assertNull(Blocker.domainOf("||canyoublockit.com^\$popup,third-party"))
        assertNull(Blocker.typedDomainOf("||canyoublockit.com^\$popup,third-party"))
        assertNull(Blocker.typedDomainOf("||x.com^\$domain=a.com"))
        assertEquals("pop.net", Blocker.domainOf("||pop.net^|"))
        // Limited to some pages, a path, first-party only, or an exception: not a whole-domain block.
        assertNull(Blocker.domainOf("||ads.net^\$domain=news.com"))
        assertNull(Blocker.domainOf("||site.com/ads/*"))
        assertNull(Blocker.domainOf("||x.com^\$~third-party"))
        assertNull(Blocker.domainOf("@@||ok.com^"))
        assertNull(Blocker.domainOf("##.banner"))
        // Bare names only count in the user's own filters.
        assertNull(Blocker.domainOf("ads.example.org"))
        assertEquals("ads.example.org", Blocker.domainOf("ads.example.org", plainAllowed = true))
        assertEquals("ok.com", Blocker.exception("@@||ok.com^"))
        assertTrue(Blocker.isRule("||a.com^"))
        assertFalse(Blocker.isRule("! Title: EasyList"))
        assertFalse(Blocker.isRule("[Adblock Plus 2.0]"))
        assertTrue(Blocker.isRule("##.ad"))
    }

    @Test fun fingerprints() {
        val b = Blocker.DomainSet.Builder()
        (1..200_000).forEach { b.add("host$it.example.com") }
        b.add("host5.example.com")
        val set = b.build()
        assertEquals(200_000, set.size)
        assertTrue("host123456.example.com" in set)
        assertFalse("other.example.com" in set)
    }

    @Test fun regionalDefaults() {
        val india = FilterSources.defaults(Locale.forLanguageTag("en-IN"))
        val indonesia = FilterSources.defaults(Locale.forLanguageTag("in-ID"))
        val usa = FilterSources.defaults(Locale.US)
        val indian = FilterSources.ALL.first { it.name.startsWith("Fanboy's Indian") }.url
        val indo = FilterSources.ALL.first { it.name.startsWith("ABPindo") }.url
        assertTrue(indian in india && indo !in india)
        assertTrue(indo in indonesia && indian !in indonesia)
        assertTrue(indian !in usa && indo !in usa)
        assertTrue(FilterSources.ALL.first { it.name == "EasyList" }.url in usa)
    }
}
