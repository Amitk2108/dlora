package com.amitdevstudio.dlora

import com.amitdevstudio.dlora.util.NameTemplate
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar

class NameTemplateTest {
    private val day = Calendar.getInstance().apply { set(2026, 11, 5, 9, 7, 3) }.time

    @Test fun words() {
        assertEquals("video.mp4", NameTemplate.apply("", "video.mp4", "https://x.com/a"))
        assertEquals("example.com_video_2026-12-05.mp4", NameTemplate.apply("{site}_{name}_{date}", "video.mp4", "https://www.example.com:8080/v", now = day))
        assertEquals("video-09-07-03.mp4", NameTemplate.apply("{name}-{time}.{ext}", "video.mp4", null, now = day))
        assertEquals("My page.mp4", NameTemplate.apply("{title}", "video.mp4", "https://a.b/", "My page"))
        assertEquals("video.mp4", NameTemplate.apply("{title}", "video.mp4", "https://a.b/", null))
        assertEquals("archive", NameTemplate.apply("{name}", "archive", "https://a.b/"))
    }
}
