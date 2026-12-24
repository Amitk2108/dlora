package com.amitdevstudio.dlora.engine.stream

import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.util.concurrent.atomic.AtomicInteger

class LiveRecorderTest {
    @get:Rule val tmp = TemporaryFolder()

    /** A live playlist that grows by one segment per refresh and ends after segment 7. */
    @Test fun recordsNewSegmentsUntilTheStreamEnds() = runBlocking {
        val refreshes = AtomicInteger(0)
        val server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path!!
                if (path.startsWith("/seg")) return MockResponse().setBody(path.removePrefix("/seg").removeSuffix(".ts") + ";")
                val last = (4 + refreshes.getAndIncrement()).coerceAtMost(7)
                val first = maxOf(0, last - 4)
                val body = buildString {
                    append("#EXTM3U\n#EXT-X-TARGETDURATION:1\n#EXT-X-MEDIA-SEQUENCE:$first\n")
                    for (i in first..last) append("#EXTINF:0.5,\nseg$i.ts\n")
                    if (last == 7) append("#EXT-X-ENDLIST\n")
                }
                return MockResponse().setBody(body)
            }
        }
        server.start()
        val client = OkHttpClient()
        val url = server.url("/live.m3u8").toString()
        val track = HlsParser.parseMedia(StreamDownload.text(client, url).first, url)
        val result = LiveRecorder(client, listOf(track), tmp.newFolder()).run()
        server.shutdown()
        result as StreamDownload.Result.Finished
        // The first window is 0..4; recording starts 3 segments back from its end, then follows the stream to 7.
        assertEquals("2;3;4;5;6;7;", result.files.single().readText())
    }

    @Test fun stopsAfterTheChosenLength() = runBlocking {
        val server = MockWebServer()
        val n = AtomicInteger(0)
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path!!
                if (path.startsWith("/seg")) return MockResponse().setBody("x")
                val last = 10 + n.getAndIncrement()
                return MockResponse().setBody("#EXTM3U\n#EXT-X-MEDIA-SEQUENCE:${last - 2}\n" +
                    (last - 2..last).joinToString("") { "#EXTINF:1.0,\nseg$it.ts\n" })
            }
        }
        server.start()
        val client = OkHttpClient()
        val url = server.url("/live.m3u8").toString()
        val track = HlsParser.parseMedia(StreamDownload.text(client, url).first, url)
        val result = LiveRecorder(client, listOf(track), tmp.newFolder(), maxSeconds = 5.0).run()
        server.shutdown()
        assertEquals(5L, (result as StreamDownload.Result.Finished).files.single().length())
    }
}
