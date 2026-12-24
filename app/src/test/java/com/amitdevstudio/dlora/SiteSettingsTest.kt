package com.amitdevstudio.dlora

import com.amitdevstudio.dlora.browser.Site
import com.amitdevstudio.dlora.browser.SiteSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SiteSettingsTest {
    @Test fun roundTrip() {
        listOf(Site(), Site(js = false), Site(images = true, desktop = false, apps = Site.ALWAYS), Site(true, true, true, Site.NEVER), Site(popups = true)).forEach {
            assertEquals(it, SiteSettings.parse(SiteSettings.encode(it)))
        }
    }

    @Test fun badValues() {
        assertNull(SiteSettings.parse(null))
        assertNull(SiteSettings.parse("true,false"))
        // Saved by older versions, before the pop-up choice.
        assertEquals(Site(js = true, apps = Site.ALWAYS), SiteSettings.parse("true,,,always"))
    }

    @Test fun youTubeHosts() {
        val yes = listOf("https://www.youtube.com/watch?v=x", "https://youtu.be/x", "https://rr3---sn-x.googlevideo.com/videoplayback?a=1", "https://m.youtube.com/")
        val no = listOf("https://example.com/youtube.com.mp4", "https://notyoutube.com/", null)
        yes.forEach { org.junit.Assert.assertTrue(it, com.amitdevstudio.dlora.util.PlayRules.isYouTube(it)) }
        no.forEach { org.junit.Assert.assertFalse("$it", com.amitdevstudio.dlora.util.PlayRules.isYouTube(it)) }
    }
}
