package com.amitdevstudio.dlora.engine

import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProbeTest {
    private val zip = byteArrayOf(0x50, 0x4B, 0x03, 0x04) + ByteArray(600) { 1 }

    @Test fun namelessOctetStreamGetsItsTypeFromTheFirstBytes() {
        val server = MockWebServer()
        server.enqueue(MockResponse().setResponseCode(206).addHeader("Content-Type", "application/octet-stream")
            .addHeader("Content-Range", "bytes 0-511/${zip.size}").setBody(Buffer().write(zip.copyOf(512))))
        server.start()
        val r = runBlocking { Probe.run(OkHttpClient(), server.url("/dl/octet?id=42").toString()) }.getOrThrow()
        val asked = server.takeRequest().getHeader("Range")
        server.shutdown()
        assertEquals("octet.zip", r.fileName)
        assertEquals(zip.size.toLong(), r.size)
        assertTrue(r.resumable)
        assertEquals("bytes=0-511", asked)
    }

    @Test fun aNamedFileKeepsItsName() {
        val server = MockWebServer()
        server.enqueue(MockResponse().setResponseCode(200).addHeader("Content-Type", "application/octet-stream")
            .addHeader("Content-Disposition", "attachment; filename=\"report.pdf\"").setBody(Buffer().write(zip)))
        server.start()
        val r = runBlocking { Probe.run(OkHttpClient(), server.url("/x").toString()) }.getOrThrow()
        server.shutdown()
        assertEquals("report.pdf", r.fileName)
    }
}
