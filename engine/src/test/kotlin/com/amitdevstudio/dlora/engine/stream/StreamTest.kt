package com.amitdevstudio.dlora.engine.stream

import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okio.Buffer
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.ByteBuffer
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlin.random.Random

class StreamTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun masterPlaylist() {
        val m = HlsParser.parseMaster(
            """
            #EXTM3U
            #EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID="aud",NAME="English",LANGUAGE="en",DEFAULT=YES,URI="audio/en.m3u8"
            #EXT-X-STREAM-INF:BANDWIDTH=800000,RESOLUTION=640x360,CODECS="avc1.4d401e,mp4a.40.2",AUDIO="aud"
            low/index.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=3000000,RESOLUTION=1920x1080
            https://cdn.example/hi/index.m3u8
            """.trimIndent(), "https://example.org/v/master.m3u8",
        )
        assertEquals(2, m.variants.size)
        assertEquals(1080, m.variants[0].height)
        assertEquals("https://example.org/v/low/index.m3u8", m.variants[1].url)
        assertEquals("https://example.org/v/audio/en.m3u8", m.renditions.single().url)
        assertEquals("aud", m.variants[1].audioGroup)
    }

    @Test fun mediaPlaylistWithKeysRangesAndMap() {
        val t = HlsParser.parseMedia(
            """
            #EXTM3U
            #EXT-X-MEDIA-SEQUENCE:7
            #EXT-X-MAP:URI="init.mp4",BYTERANGE="700@0"
            #EXT-X-KEY:METHOD=AES-128,URI="k.bin",IV=0x0000000000000000000000000000000A
            #EXTINF:4.0,
            #EXT-X-BYTERANGE:1000@700
            all.m4s
            #EXTINF:4.0,
            #EXT-X-BYTERANGE:500
            all.m4s
            #EXT-X-ENDLIST
            """.trimIndent(), "https://e.org/a/b.m3u8",
        )
        assertEquals("mp4", t.container)
        assertEquals(false, t.live)
        assertEquals(700L, t.init!!.length)
        assertEquals(1700L, t.segments[1].offset)
        assertEquals(7L, t.segments[0].sequence)
        assertEquals(10, t.segments[0].key!!.iv!![15].toInt())
        assertEquals(8.0, t.duration, 0.001)
        assertEquals(1, t.cut(5.0, null).segments.size)
    }

    @Test fun dashTemplateAndTimeline() {
        val mpd = """
            <MPD xmlns="urn:mpeg:dash:schema:mpd:2011" type="static" mediaPresentationDuration="PT0M10S">
              <BaseURL>https://cdn.e/m/</BaseURL>
              <Period>
                <AdaptationSet contentType="video" mimeType="video/mp4">
                  <SegmentTemplate timescale="1000" initialization="${'$'}RepresentationID${'$'}/init.mp4" media="${'$'}RepresentationID${'$'}/${'$'}Number%03d${'$'}.m4s" startNumber="1" duration="4000"/>
                  <Representation id="v1" bandwidth="2000000" width="1280" height="720"/>
                </AdaptationSet>
                <AdaptationSet contentType="audio" mimeType="audio/mp4" lang="en">
                  <Representation id="a1" bandwidth="128000">
                    <SegmentTemplate timescale="10" initialization="a/init.mp4" media="a/${'$'}Time${'$'}.m4s">
                      <SegmentTimeline><S t="0" d="20" r="4"/></SegmentTimeline>
                    </SegmentTemplate>
                  </Representation>
                </AdaptationSet>
              </Period>
            </MPD>
        """.trimIndent()
        val m = DashParser.parse(mpd, "https://site/x.mpd")
        assertEquals(10.0, m.duration, 0.01)
        assertEquals(listOf("audio", "video"), m.variants.map { it.kind })
        val v = DashParser.track(mpd, "https://site/x.mpd", "v1")
        assertEquals(3, v.segments.size)
        assertEquals("https://cdn.e/m/v1/002.m4s", v.segments[1].url)
        assertEquals("https://cdn.e/m/v1/init.mp4", v.init!!.url)
        val a = DashParser.track(mpd, "https://site/x.mpd", "a1")
        assertEquals(5, a.segments.size)
        assertEquals("https://cdn.e/m/a/80.m4s", a.segments[4].url)
    }

    @Test fun downloadsAndDecryptsHls() = runBlocking {
        val key = Random(1).nextBytes(16)
        val plain = (0 until 5).map { Random(it + 10).nextBytes(10_000 + it) }
        val enc = plain.mapIndexed { i, p ->
            val c = Cipher.getInstance("AES/CBC/PKCS5Padding")
            c.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(ByteBuffer.allocate(16).putLong(8, i.toLong()).array()))
            c.doFinal(p)
        }
        var failOnce = true
        val server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path!!
                if (path == "/s/2.ts" && failOnce) { failOnce = false; return MockResponse().setResponseCode(500) }
                return when {
                    path == "/k.bin" -> MockResponse().setBody(Buffer().write(key))
                    path.startsWith("/s/") -> MockResponse().setBody(Buffer().write(enc[path.removePrefix("/s/").removeSuffix(".ts").toInt()]))
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }
        server.start()
        val playlist = buildString {
            append("#EXTM3U\n#EXT-X-KEY:METHOD=AES-128,URI=\"/k.bin\"\n")
            repeat(5) { append("#EXTINF:2,\n/s/$it.ts\n") }
            append("#EXT-X-ENDLIST\n")
        }
        val track = HlsParser.parseMedia(playlist, server.url("/v/index.m3u8").toString())
        val work = File(tmp.root, "work")
        val r = StreamDownload(OkHttpClient(), listOf(track), work, parallel = 3, retryDelayMs = 10).run()
        server.shutdown()
        val file = (r as StreamDownload.Result.Finished).files.single()
        assertTrue(file.name.endsWith(".ts"))
        assertArrayEquals(plain.reduce { a, b -> a + b }, file.readBytes())
    }

    @Test fun templateFill() {
        assertEquals("v/00042.m4s", DashParser.fill("v/\$Number%05d\$.m4s", "v", "1", 42, null))
        assertEquals("x\$y", DashParser.fill("x\$\$y", "v", "1", 1, null))
        assertEquals(3723.5, DashParser.parseDuration("PT1H2M3.5S"), 0.001)
    }
}

class Mp4BoxesTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun box(type: String, body: Int) = ByteBuffer.allocate(8 + body).putInt(8 + body).put(type.toByteArray()).array()

    @Test fun dropsSegmentIndexBoxes() {
        val f = File(tmp.root, "seg.m4s")
        f.writeBytes(box("styp", 4) + box("sidx", 20) + box("moof", 30) + box("mdat", 100))
        val out = java.io.ByteArrayOutputStream()
        Mp4Boxes.copyWithout(f, out, setOf("sidx", "styp"))
        assertArrayEquals(box("moof", 30) + box("mdat", 100), out.toByteArray())
    }
}
