package com.amitdevstudio.dlora.download

import com.amitdevstudio.dlora.data.Settings
import okhttp3.Credentials
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.dnsoverhttps.DnsOverHttps
import java.net.InetSocketAddress
import java.net.Proxy

/** Proxy and DNS-over-HTTPS for every download connection, from the settings. */
object NetConfig {
    /** Known DNS-over-HTTPS resolvers; any other https:// value is used as a custom resolver address. */
    val DOH_PROVIDERS = linkedMapOf(
        "" to "System DNS",
        "https://cloudflare-dns.com/dns-query" to "Cloudflare",
        "https://dns.google/dns-query" to "Google",
        "https://dns.quad9.net/dns-query" to "Quad9",
        "https://dns.adguard-dns.com/dns-query" to "AdGuard (blocks ads)",
        "https://dns.mullvad.net/dns-query" to "Mullvad",
    )

    fun configure(b: OkHttpClient.Builder, s: Settings) {
        proxy(s)?.let { p ->
            b.proxy(p)
            if (s.proxyUser.isNotBlank() && p.type() == Proxy.Type.HTTP) {
                b.proxyAuthenticator { _, response ->
                    response.request.newBuilder().header("Proxy-Authorization", Credentials.basic(s.proxyUser, s.proxyPass)).build()
                }
            }
            if (p.type() == Proxy.Type.SOCKS && s.proxyUser.isNotBlank()) {
                java.net.Authenticator.setDefault(object : java.net.Authenticator() {
                    override fun getPasswordAuthentication() = java.net.PasswordAuthentication(s.proxyUser, s.proxyPass.toCharArray())
                })
            }
        }
        // A proxy resolves names itself; DoH only applies to direct connections.
        if (s.doh.startsWith("https://") && proxy(s) == null) {
            val bootstrap = OkHttpClient()
            runCatching { b.dns(DnsOverHttps.Builder().client(bootstrap).url(s.doh.toHttpUrl()).build()) }
        }
    }

    /** Tor through Orbot (SOCKS on 9050) and I2P (HTTP on 4444) on this phone, or the user's own proxy. */
    fun proxy(s: Settings): Proxy? = when (s.proxyType) {
        "tor" -> Proxy(Proxy.Type.SOCKS, InetSocketAddress.createUnresolved("127.0.0.1", 9050))
        "i2p" -> Proxy(Proxy.Type.HTTP, InetSocketAddress.createUnresolved("127.0.0.1", 4444))
        "none" -> null
        else -> if (s.proxyHost.isBlank()) null
        else Proxy(if (s.proxyType == "socks") Proxy.Type.SOCKS else Proxy.Type.HTTP, InetSocketAddress.createUnresolved(s.proxyHost, s.proxyPort))
    }
}
