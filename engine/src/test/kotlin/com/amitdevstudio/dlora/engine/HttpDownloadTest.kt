package com.amitdevstudio.dlora.engine

import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.random.Random

class HttpDownloadTest {
    @get:Rule val tmp = TemporaryFolder()

    private val data = Random(7).nextBytes(3 * 1024 * 1024 + 123)
    private val server = MockWebServer()
    private val client = OkHttpClient.Builder().readTimeout(5, TimeUnit.SECONDS).build()

    private var ranges = true
    private var throttle = false
    private var throttleBytes = 64L * 1024
    private var failFirst = 0
    private var disposition: String? = null
    private val requests = AtomicInteger()
    private val rangedRequests = AtomicInteger()

    @Before fun setUp() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                if (requests.incrementAndGet() <= failFirst) return MockResponse().setResponseCode(503)
                val range = request.getHeader("Range")
                val r = MockResponse().addHeader("Content-Type", "application/octet-stream")
                disposition?.let { r.addHeader("Content-Disposition", it) }
                val m = range?.let { Regex("""bytes=(\d+)-(\d*)""").find(it) }
                if (!ranges || m == null) {
                    r.setResponseCode(200).setBody(Buffer().write(data))
                } else {
                    rangedRequests.incrementAndGet()
                    val start = m.groupValues[1].toInt()
                    val end = m.groupValues[2].toIntOrNull()?.coerceAtMost(data.size - 1) ?: (data.size - 1)
                    r.setResponseCode(206).addHeader("Accept-Ranges", "bytes")
                        .addHeader("Content-Range", "bytes $start-$end/${data.size}")
                        .setBody(Buffer().write(data, start, end - start + 1))
                }
                if (throttle) r.throttleBody(throttleBytes, 20, TimeUnit.MILLISECONDS)
                return r
            }
        }
        server.start()
    }

    @After fun tearDown() = server.shutdown()

    private fun spec(parts: Int = 8) = DownloadSpec(server.url("/files/video.bin").toString(), tmp.root, maxParts = parts, retryDelayMs = 50)

    private fun run(d: HttpDownload) = runBlocking { d.run() }

    @Test fun downloadsWithManyConnections() {
        throttle = true
        var maxConnections = 0
        val d = HttpDownload(client, spec(), listener = object : DownloadListener {
            override fun onProgress(received: Long, total: Long?, bytesPerSecond: Long, connections: Int) {
                maxConnections = maxOf(maxConnections, connections)
            }
        })
        val out = run(d) as Outcome.Finished
        assertArrayEquals(data, out.file.readBytes())
        assertEquals("video.bin", out.file.name)
        assertTrue("split into several connections, saw $maxConnections", maxConnections > 1)
        assertTrue(!File(tmp.root, "video.bin.part").exists())
    }

    @Test fun boostSharesThePartsAndFinishes() {
        throttle = true
        val viaBoost = AtomicInteger()
        val boost = client.newBuilder().addInterceptor { viaBoost.incrementAndGet(); it.proceed(it.request()) }.build()
        val out = run(HttpDownload(client, spec(), extraClient = { boost })) as Outcome.Finished
        assertArrayEquals(data, out.file.readBytes())
        assertTrue("some parts went over the second network", viaBoost.get() > 0)
    }

    @Test fun brokenBoostNetworkNeverFailsTheDownload() {
        throttle = true
        val tries = AtomicInteger()
        val broken = client.newBuilder().addInterceptor { tries.incrementAndGet(); throw java.io.IOException("no mobile data") }.build()
        val out = run(HttpDownload(client, spec(), extraClient = { broken })) as Outcome.Finished
        assertArrayEquals(data, out.file.readBytes())
        // Parts started together may each try once; after the first failure no new part uses it.
        assertTrue("the boost stops after failing, tried ${tries.get()} times", tries.get() in 1..4)
    }

    @Test fun serverWithoutRangesUsesOneStream() {
        ranges = false
        val out = run(HttpDownload(client, spec())) as Outcome.Finished
        assertArrayEquals(data, out.file.readBytes())
        assertEquals(1, requests.get())
    }

    @Test fun pauseThenResumeFromSavedState() = runBlocking {
        throttle = true
        throttleBytes = 4L * 1024
        val listener = object : DownloadListener {
            override fun onCheckpoint(state: SavedState) { stateHolder = state }
        }
        val first = HttpDownload(client, spec(4), listener = listener)
        val job = async(kotlinx.coroutines.Dispatchers.IO) { first.run() }
        delay(700)
        first.pause()
        assertEquals(Outcome.Paused, job.await())
        val state = stateHolder
        assertTrue("some bytes saved", state!!.received in 1 until data.size)
        val second = HttpDownload(client, spec(4), saved = state)
        val out = second.run() as Outcome.Finished
        assertArrayEquals(data, out.file.readBytes())
    }

    private var stateHolder: SavedState? = null

    @Test fun retriesAfterServerErrors() {
        failFirst = 3
        val out = run(HttpDownload(client, spec(2))) as Outcome.Finished
        assertArrayEquals(data, out.file.readBytes())
    }

    @Test fun takesNameFromContentDisposition() {
        disposition = "attachment; filename=\"plain.bin\"; filename*=UTF-8''r%C3%A9sum%C3%A9.bin"
        val out = run(HttpDownload(client, spec())) as Outcome.Finished
        assertEquals("résumé.bin", out.file.name)
    }

    @Test fun checksumMismatchFails() {
        val out = run(HttpDownload(client, spec().copy(checksum = Checksum("SHA-256", "00"))))
        assertTrue(out is Outcome.Failed && out.error == DownloadError.ChecksumMismatch)
    }

    @Test fun checksumMatchPasses() {
        val sha = java.security.MessageDigest.getInstance("SHA-256").digest(data).joinToString("") { "%02x".format(it) }
        assertTrue(run(HttpDownload(client, spec().copy(checksum = Checksum("SHA-256", sha.uppercase())))) is Outcome.Finished)
    }

    @Test fun expiredLinkStopsAtOnce() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest) = MockResponse().setResponseCode(403)
        }
        val out = run(HttpDownload(client, spec()))
        assertTrue(out is Outcome.Failed && (out.error as DownloadError.LinkExpired).code == 403)
    }

    @Test fun respectsServerConnectionLimit() {
        throttle = true
        throttleBytes = 32L * 1024
        val refused = AtomicInteger()
        val accepted = AtomicInteger()
        val normal = server.dispatcher
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val start = request.getHeader("Range")?.let { Regex("""bytes=(\d+)-""").find(it)?.groupValues?.get(1)?.toLong() } ?: 0L
                // Byte 0 and one more connection are allowed; every further connection is refused like a busy server.
                if (start > 0 && accepted.incrementAndGet() > 1) {
                    refused.incrementAndGet()
                    return MockResponse().setResponseCode(429)
                }
                return normal.dispatch(request)
            }
        }
        val out = run(HttpDownload(client, spec(8))) as Outcome.Finished
        assertArrayEquals(data, out.file.readBytes())
        assertTrue("stopped asking after the refusals, got ${refused.get()}", refused.get() < 15)
    }

    @Test fun existingFileGetsANumberedName() {
        File(tmp.root, "video.bin").writeText("old")
        val out = run(HttpDownload(client, spec())) as Outcome.Finished
        assertEquals("video (1).bin", out.file.name)
    }
    @Test fun stalledConnectionDoesNotHoldTheDownload() {
        val stalled = AtomicInteger()
        val normal = server.dispatcher
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val r = normal.dispatch(request)
                val start = request.getHeader("Range")?.let { Regex("""bytes=(\d+)-""").find(it)?.groupValues?.get(1)?.toLong() } ?: 0L
                // The first part after byte 0 sends 16 KB and then hangs for a minute.
                if (start > 0 && stalled.incrementAndGet() == 1) r.throttleBody(16L * 1024, 60, TimeUnit.SECONDS)
                return r
            }
        }
        val patient = OkHttpClient.Builder().readTimeout(60, TimeUnit.SECONDS).build()
        val began = System.currentTimeMillis()
        val out = run(HttpDownload(patient, spec(4))) as Outcome.Finished
        assertArrayEquals(data, out.file.readBytes())
        assertTrue("took ${System.currentTimeMillis() - began} ms", System.currentTimeMillis() - began < 20_000)
    }

    @Test fun webPageUnderAFileNameFails() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest) =
                MockResponse().addHeader("Content-Type", "text/html; charset=utf-8").setBody("<html><body>Please log in</body></html>")
        }
        val out = run(HttpDownload(client, spec().copy(fileName = "video.bin")))
        assertEquals(Outcome.Failed(DownloadError.NotAFile), out)
        assertTrue(HttpDownload.mayBeHtml("page.html") && HttpDownload.mayBeHtml("page") && !HttpDownload.mayBeHtml("setup.zip"))
    }
}
