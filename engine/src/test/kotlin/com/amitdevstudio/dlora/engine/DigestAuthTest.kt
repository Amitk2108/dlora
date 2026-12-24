package com.amitdevstudio.dlora.engine

import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Base64

class DigestAuthTest {
    /** The worked example of RFC 2617, section 3.5. */
    @Test fun rfcExample() {
        val c = DigestAuth.parse(
            "Digest realm=\"testrealm@host.com\", qop=\"auth,auth-int\", nonce=\"dcd98b7102dd2f0e8b11d0f600bfb0c093\", " +
                "opaque=\"5ccc069c403ebaf9f0171e9517f40e41\"",
        )
        val h = DigestAuth.header(c, "Mufasa", "Circle Of Life", "GET", "/dir/index.html", "0a4f113b")!!
        assertEquals("6629fae49393a05397450978507c4ef1", Regex("response=\"([0-9a-f]+)\"").find(h)!!.groupValues[1])
    }

    @Test fun answersADigestServerWithTheBasicLogin() {
        val server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val auth = request.getHeader("Authorization").orEmpty()
                if (!auth.startsWith("Digest")) return MockResponse().setResponseCode(401)
                    .addHeader("WWW-Authenticate", "Digest realm=\"r\", qop=\"auth\", nonce=\"n1\"")
                val f = DigestAuth.parse(auth)
                val expected = DigestAuth.header(mapOf("realm" to "r", "qop" to "auth", "nonce" to "n1"), "amy", "pw", "GET", f["uri"]!!, f["cnonce"]!!)
                return if (auth == expected) MockResponse().setBody("secret") else MockResponse().setResponseCode(403)
            }
        }
        server.start()
        val basic = "Basic " + Base64.getEncoder().encodeToString("amy:pw".toByteArray())
        val client = DigestAuth.wrap(OkHttpClient(), mapOf("Authorization" to basic))
        val body = client.newCall(Request.Builder().url(server.url("/file.bin")).header("Authorization", basic).build()).execute().use { it.body.string() }
        server.shutdown()
        assertEquals("secret", body)
    }
}
