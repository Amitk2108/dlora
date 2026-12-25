package com.amitdevstudio.dlora

import com.amitdevstudio.dlora.browser.Blocker
import com.amitdevstudio.dlora.browser.Media
import com.amitdevstudio.dlora.browser.Sniffer
import com.amitdevstudio.dlora.ui.add.expandWildcard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LogicTest {
    @Test fun wildcardDigits() {
        assertEquals(listOf("f008.jpg", "f009.jpg", "f010.jpg"), expandWildcard("f*.jpg", "8", "10", pad = false, digits = 3))
        assertEquals(listOf("a.txt", "b.txt", "c.txt"), expandWildcard("*.txt", "a", "c", pad = true))
    }

    @Test fun wildcard() {
        assertEquals(listOf("a/08.jpg", "a/09.jpg", "a/10.jpg"), expandWildcard("a/*.jpg", "8", "10", pad = true))
        assertEquals(listOf("p8", "p9", "p10"), expandWildcard("p*", "8", "10", pad = false))
        assertEquals(listOf("xa", "xb", "xc"), expandWildcard("x*", "a", "c", pad = false))
        assertEquals(emptyList<String>(), expandWildcard("x*", "9", "1", pad = false))
    }

    @Test fun sniffer() {
        assertEquals(Media.Kind.STREAM, Sniffer.classify("https://cdn.x/v/master.m3u8?t=1"))
        assertEquals(Media.Kind.VIDEO, Sniffer.classify("https://x/clip.mp4"))
        assertNull(Sniffer.classify("https://x/seg-12.ts"))
        assertNull(Sniffer.classify("https://x/page.html"))
        assertEquals(Media.Kind.AUDIO, Sniffer.classify("https://x/a", accept = "audio/*"))
    }

    @Test fun blockListParsing() {
        val set = Blocker.parse(listOf("0.0.0.0 ads.example.com", "127.0.0.1 localhost", "||tracker.net^", "||cdn.net^\$third-party", "##.banner", "@@||ok.com^"))
        // "||cdn.net^$third-party" is third-party only: the browser's engine handles it, so it isn't a whole-domain block.
        assertEquals(setOf("ads.example.com", "tracker.net"), set)
    }
}

class UserScriptTest {
    private val code = """
        // ==UserScript==
        // @name        Test
        // @namespace   x
        // @match       https://*.example.com/watch/*
        // @include     /^https://other\.org/.*$/
        // @exclude     https://www.example.com/watch/skip*
        // @run-at      document-start
        // ==/UserScript==
        console.log(1);
    """.trimIndent()

    @org.junit.Test fun parseAndMatch() {
        val s = com.amitdevstudio.dlora.browser.UserScript.parse(code, null)
        org.junit.Assert.assertEquals("document-start", s.runAt)
        org.junit.Assert.assertTrue(s.appliesTo("https://www.example.com/watch/1"))
        org.junit.Assert.assertTrue(s.appliesTo("https://example.com/watch/1"))
        org.junit.Assert.assertTrue(s.appliesTo("https://other.org/a"))
        org.junit.Assert.assertFalse(s.appliesTo("https://www.example.com/watch/skip1"))
        org.junit.Assert.assertFalse(s.appliesTo("https://evil.com/watch/1"))
    }
}

class UnzipTest {
    @get:org.junit.Rule val tmp = org.junit.rules.TemporaryFolder()

    private fun zip(entries: Map<String, String>): java.io.File {
        val f = tmp.newFile("a.zip")
        java.util.zip.ZipOutputStream(f.outputStream()).use { z ->
            entries.forEach { (n, c) -> z.putNextEntry(java.util.zip.ZipEntry(n)); z.write(c.toByteArray()); z.closeEntry() }
        }
        return f
    }

    @org.junit.Test fun extractsIntoOwnFolder() {
        val out = com.amitdevstudio.dlora.download.AfterDownload.unzip(zip(mapOf("x/y.txt" to "hi")))
        org.junit.Assert.assertEquals("hi", java.io.File(out, "x/y.txt").readText())
        org.junit.Assert.assertEquals("a", out.name)
    }

    @org.junit.Test(expected = java.io.IOException::class) fun refusesPathEscape() {
        com.amitdevstudio.dlora.download.AfterDownload.unzip(zip(mapOf("../evil.txt" to "x")))
    }
}

class UpdatesTest {
    @org.junit.Test fun versionOrder() {
        org.junit.Assert.assertTrue(com.amitdevstudio.dlora.util.Updates.newer("0.10.0", "0.9.9"))
        org.junit.Assert.assertTrue(com.amitdevstudio.dlora.util.Updates.newer("1.0", "0.99.1"))
        org.junit.Assert.assertFalse(com.amitdevstudio.dlora.util.Updates.newer("0.1.0", "0.1.0"))
        org.junit.Assert.assertFalse(com.amitdevstudio.dlora.util.Updates.newer("0.1.0", "0.1.1"))
    }
}

class ArchiveTest {
    @get:org.junit.Rule val tmp = org.junit.rules.TemporaryFolder()

    @org.junit.Test fun extractsTarGz() {
        val f = tmp.newFile("pack.tar.gz")
        org.apache.commons.compress.archivers.tar.TarArchiveOutputStream(
            org.apache.commons.compress.compressors.gzip.GzipCompressorOutputStream(f.outputStream()),
        ).use { t ->
            val data = "hello".toByteArray()
            t.putArchiveEntry(org.apache.commons.compress.archivers.tar.TarArchiveEntry("dir/a.txt").apply { size = data.size.toLong() })
            t.write(data); t.closeArchiveEntry()
        }
        val out = com.amitdevstudio.dlora.download.AfterDownload.extract(f)
        org.junit.Assert.assertEquals("pack", out.name)
        org.junit.Assert.assertEquals("hello", java.io.File(out, "dir/a.txt").readText())
    }
}

class DnsTest {
    /** An IPv4/UDP packet from 10.111.222.2:40000 to 10.111.222.1:53 asking for the A record of [name]. */
    private fun query(name: String): ByteArray {
        val q = java.io.ByteArrayOutputStream()
        q.write(byteArrayOf(0x12, 0x34, 0x01, 0x00, 0, 1, 0, 0, 0, 0, 0, 0))
        name.split('.').forEach { q.write(it.length); q.write(it.toByteArray()) }
        q.write(byteArrayOf(0, 0, 1, 0, 1))
        val dns = q.toByteArray()
        val p = ByteArray(28 + dns.size)
        p[0] = 0x45; p[9] = 17
        byteArrayOf(10, 111, 222.toByte(), 2).copyInto(p, 12)
        byteArrayOf(10, 111, 222.toByte(), 1).copyInto(p, 16)
        p[20] = (40000 shr 8).toByte(); p[21] = 40000.toByte(); p[23] = 53
        dns.copyInto(p, 28)
        return p
    }

    @Test fun readsTheNameAndAnswersNotFoundToTheAsker() {
        val packet = query("ads.Example.com")
        val q = com.amitdevstudio.dlora.browser.Dns.query(packet)!!
        assertEquals("ads.example.com", q.name)
        val reply = com.amitdevstudio.dlora.browser.Dns.reply(packet, com.amitdevstudio.dlora.browser.Dns.notFound(q.payload))
        assertEquals(2, reply[19].toInt()) // back to the asker, 10.111.222.2
        assertEquals(1, reply[15].toInt() and 0xff) // from the DNS address, 10.111.222.1
        assertEquals(53, ((reply[20].toInt() and 0xff) shl 8) or (reply[21].toInt() and 0xff))
        assertEquals(40000, ((reply[22].toInt() and 0xff) shl 8) or (reply[23].toInt() and 0xff))
        assertEquals(3, reply[28 + 3].toInt() and 0x0f) // NXDOMAIN
        assertEquals(0x12, reply[28].toInt()) // same query id
        // A valid IPv4 header sums to 0xffff.
        var sum = 0
        for (i in 0 until 20 step 2) sum += ((reply[i].toInt() and 0xff) shl 8) or (reply[i + 1].toInt() and 0xff)
        while (sum shr 16 != 0) sum = (sum and 0xffff) + (sum shr 16)
        assertEquals(0xffff, sum)
    }
}

class CosmeticTest {
    @Test fun readsGenericAndSiteRulesAndSkipsTheRest() {
        val generic = ArrayList<String>()
        val site = HashMap<String, MutableList<String>>()
        Blocker.cosmetic(listOf(
            "##.ad-banner", "example.com,~shop.example.com##div[id^=\"sponsor\"]", "news.org#@#.ad-banner",
            "example.com##+js(nobab)", "foo.com#?#div:has-text(Ad)", "! comment ##.x", "||ads.example^",
        ), generic, site)
        assertEquals(listOf(".ad-banner"), generic)
        assertEquals(mapOf("example.com" to listOf("div[id^=\"sponsor\"]")), site)
    }

    @Test fun keyIsAClassOrIdThePageMustHave() {
        assertEquals(".ad-banner", Blocker.keyOf(".ad-banner"))
        assertEquals(".adsbygoogle", Blocker.keyOf("ins.adsbygoogle"))
        assertEquals("#google_ads_iframe_1", Blocker.keyOf("div#google_ads_iframe_1 > iframe"))
        assertEquals(".box", Blocker.keyOf("div[class=\"a.b\"] .box:not(.keep)"))
        assertEquals(".outer", Blocker.keyOf(".outer:has(.inner)"))
        assertNull(Blocker.keyOf("div[id^=\"ad_\"]"))
        assertNull(Blocker.keyOf(".a, .b"))
        assertNull(Blocker.keyOf("#\\31 -rail"))
        assertNull(Blocker.keyOf("app-newsletter-widget"))
    }
}

