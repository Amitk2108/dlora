package com.amitdevstudio.dlora.engine

import okhttp3.Authenticator
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.Route
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

/**
 * HTTP Digest login (RFC 7616, MD5 and SHA-256, qop=auth). The user name and password come from the download's
 * Basic Authorization header, so a server that asks for Digest instead still gets the same login.
 */
object DigestAuth {
    /** [client] answering Digest challenges when [headers] carry a Basic login; otherwise [client] itself. */
    fun wrap(client: OkHttpClient, headers: Map<String, String>): OkHttpClient {
        val basic = headers.entries.firstOrNull { it.key.equals("Authorization", true) }?.value
            ?.takeIf { it.startsWith("Basic ", true) } ?: return client
        val login = runCatching { String(Base64.getDecoder().decode(basic.substring(6).trim())) }.getOrNull() ?: return client
        val user = login.substringBefore(':')
        val password = login.substringAfter(':', "")
        return client.newBuilder().authenticator(Answer(user, password)).build()
    }

    private class Answer(private val user: String, private val password: String) : Authenticator {
        override fun authenticate(route: Route?, response: Response): Request? {
            // Asked again after a Digest answer: the login is wrong, stop instead of looping.
            if (response.request.header("Authorization")?.startsWith("Digest", true) == true) return null
            val challenge = response.headers("WWW-Authenticate").firstOrNull { it.startsWith("Digest", true) } ?: return null
            val uri = response.request.url.encodedPath + (response.request.url.encodedQuery?.let { "?$it" } ?: "")
            val header = header(parse(challenge), user, password, response.request.method, uri, cnonce()) ?: return null
            return response.request.newBuilder().header("Authorization", header).build()
        }
    }

    fun parse(challenge: String): Map<String, String> =
        Regex("""(\w+)\s*=\s*(?:"([^"]*)"|([^,\s]+))""").findAll(challenge.substringAfter(' '))
            .associate { it.groupValues[1].lowercase() to it.groupValues[2].ifEmpty { it.groupValues[3] } }

    /** The Authorization header for one request, or null for an algorithm Dlora does not know. */
    fun header(c: Map<String, String>, user: String, password: String, method: String, uri: String, cnonce: String, nc: String = "00000001"): String? {
        val algorithm = c["algorithm"] ?: "MD5"
        val hash = when (algorithm.uppercase().removeSuffix("-SESS")) {
            "MD5" -> "MD5"
            "SHA-256" -> "SHA-256"
            else -> return null
        }
        fun h(s: String) = MessageDigest.getInstance(hash).digest(s.toByteArray()).joinToString("") { "%02x".format(it) }
        val realm = c["realm"].orEmpty()
        val nonce = c["nonce"].orEmpty()
        var ha1 = h("$user:$realm:$password")
        if (algorithm.endsWith("-sess", true)) ha1 = h("$ha1:$nonce:$cnonce")
        val ha2 = h("$method:$uri")
        val qop = c["qop"]?.split(',')?.map { it.trim() }?.firstOrNull { it == "auth" }
        val response = if (qop != null) h("$ha1:$nonce:$nc:$cnonce:$qop:$ha2") else h("$ha1:$nonce:$ha2")
        return buildString {
            append("Digest username=\"$user\", realm=\"$realm\", nonce=\"$nonce\", uri=\"$uri\", algorithm=$algorithm, response=\"$response\"")
            if (qop != null) append(", qop=$qop, nc=$nc, cnonce=\"$cnonce\"")
            c["opaque"]?.let { append(", opaque=\"$it\"") }
        }
    }

    private fun cnonce() = ByteArray(8).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
}
