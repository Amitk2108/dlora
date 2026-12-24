package com.amitdevstudio.dlora.browser

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.VpnService
import android.os.ParcelFileDescriptor
import android.util.Log
import com.amitdevstudio.dlora.R
import com.amitdevstudio.dlora.app
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.util.concurrent.Executors
import kotlin.concurrent.thread

/**
 * Opt-in ad blocking for every app, without sending traffic anywhere: a local VPN that carries only DNS lookups.
 * Names on the block lists get "no such domain"; every other lookup goes to the phone's own DNS servers.
 * Nothing but DNS passes through it, and Dlora itself is left out. (Not in the Google Play build.)
 */
class AdBlockVpn : VpnService() {
    @Volatile private var tun: ParcelFileDescriptor? = null
    @Volatile private var running = false
    private val pool = Executors.newFixedThreadPool(8)

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stop()
            return START_NOT_STICKY
        }
        if (running) return START_STICKY
        val fd = runCatching {
            Builder().setSession(getString(R.string.adblock_vpn_name))
                .addAddress(OWN_ADDRESS, 32)
                .addDnsServer(DNS_ADDRESS)
                .addRoute(DNS_ADDRESS, 32)
                .addDisallowedApplication(packageName)
                .setBlocking(true)
                .establish()
        }.onFailure { Log.w("Dlora", "vpn", it) }.getOrNull() ?: return START_NOT_STICKY.also { stopSelf() }
        tun = fd
        running = true
        thread(name = "dlora-dns", isDaemon = true) { loop(fd) }
        return START_STICKY
    }

    private fun loop(fd: ParcelFileDescriptor) {
        val input = FileInputStream(fd.fileDescriptor)
        val output = FileOutputStream(fd.fileDescriptor)
        val buf = ByteArray(32767)
        while (running) {
            val n = runCatching { input.read(buf) }.getOrDefault(-1)
            if (n < 0) break
            if (n == 0) continue
            val packet = buf.copyOf(n)
            pool.execute { runCatching { answer(packet)?.let { synchronized(output) { output.write(it) } } } }
        }
    }

    /** The reply packet for one DNS query, or null if it is not one. */
    private fun answer(packet: ByteArray): ByteArray? {
        val q = Dns.query(packet) ?: return null
        val reply = if (q.name != null && app.blocker.blocks(q.name)) Dns.notFound(q.payload) else forward(q.payload) ?: return null
        return Dns.reply(packet, reply)
    }

    private fun forward(payload: ByteArray): ByteArray? {
        for (server in upstream()) {
            val r = runCatching {
                DatagramSocket().use { s ->
                    protect(s)
                    s.soTimeout = 4000
                    s.send(DatagramPacket(payload, payload.size, server, 53))
                    val buf = ByteArray(4096)
                    val p = DatagramPacket(buf, buf.size)
                    s.receive(p)
                    buf.copyOf(p.length)
                }
            }.getOrNull()
            if (r != null) return r
        }
        return null
    }

    /** DNS servers of the real network underneath (not this VPN), with public ones as a last resort. */
    private fun upstream(): List<InetAddress> {
        val cm = getSystemService(ConnectivityManager::class.java)
        @Suppress("DEPRECATION")
        val own = cm.allNetworks.filter { n ->
            cm.getNetworkCapabilities(n)?.let { it.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) && !it.hasTransport(NetworkCapabilities.TRANSPORT_VPN) } == true
        }.flatMap { cm.getLinkProperties(it)?.dnsServers.orEmpty() }.filter { it is Inet4Address }
        return own + FALLBACK
    }

    private fun stop() {
        running = false
        runCatching { tun?.close() }
        tun = null
        pool.shutdownNow()
        stopSelf()
    }

    override fun onRevoke() = stop()

    override fun onDestroy() {
        running = false
        runCatching { tun?.close() }
        pool.shutdownNow()
        super.onDestroy()
    }

    companion object {
        private const val OWN_ADDRESS = "10.111.222.2"
        private const val DNS_ADDRESS = "10.111.222.1"
        private const val ACTION_STOP = "stop"
        private val FALLBACK = listOf(InetAddress.getByName("1.1.1.1"), InetAddress.getByName("9.9.9.9"))

        fun start(context: Context) = context.startService(Intent(context, AdBlockVpn::class.java))
        fun stop(context: Context) = context.startService(Intent(context, AdBlockVpn::class.java).setAction(ACTION_STOP))
    }
}

/** The little bit of IPv4, UDP and DNS needed to read a query and send an answer back. */
object Dns {
    class Query(val name: String?, val payload: ByteArray)

    /** A DNS query inside an IPv4/UDP packet to port 53, or null. */
    fun query(p: ByteArray): Query? {
        if (p.size < 28 || (p[0].toInt() shr 4) != 4 || p[9].toInt() != 17) return null
        val ihl = (p[0].toInt() and 0x0f) * 4
        if (p.size < ihl + 8 + 12 || u16(p, ihl + 2) != 53) return null
        val payload = p.copyOfRange(ihl + 8, p.size)
        return Query(name(payload), payload)
    }

    /** The first question's name, like "ads.example.com". */
    fun name(dns: ByteArray): String? {
        if (dns.size < 13 || u16(dns, 4) < 1) return null
        val sb = StringBuilder()
        var i = 12
        while (i < dns.size) {
            val len = dns[i].toInt() and 0xff
            if (len == 0) return sb.toString().lowercase()
            if (len and 0xc0 != 0 || i + 1 + len > dns.size) return null
            if (sb.isNotEmpty()) sb.append('.')
            sb.append(String(dns, i + 1, len, Charsets.US_ASCII))
            i += 1 + len
        }
        return null
    }

    /** The query turned into a "no such domain" answer. */
    fun notFound(query: ByteArray): ByteArray = query.copyOf().also {
        it[2] = (0x80 or (query[2].toInt() and 0x01)).toByte() // response; keep "recursion desired"
        it[3] = 0x83.toByte() // recursion available, NXDOMAIN
        for (k in 6..11) it[k] = 0 // no answer, authority or additional records (query had none)
    }

    /** [dns] wrapped in IPv4/UDP, addressed back to whoever sent [request]. */
    fun reply(request: ByteArray, dns: ByteArray): ByteArray {
        val ihl = (request[0].toInt() and 0x0f) * 4
        val total = 20 + 8 + dns.size
        val out = ByteArray(total)
        out[0] = 0x45
        put16(out, 2, total)
        out[6] = 0x40 // don't fragment
        out[8] = 64 // TTL
        out[9] = 17 // UDP
        System.arraycopy(request, 16, out, 12, 4) // from: the address that was asked
        System.arraycopy(request, 12, out, 16, 4) // to: the app that asked
        put16(out, 10, checksum(out, 0, 20))
        put16(out, 20, u16(request, ihl + 2)) // from port 53
        put16(out, 22, u16(request, ihl)) // to the asking port
        put16(out, 24, 8 + dns.size) // UDP checksum stays 0: optional over IPv4
        System.arraycopy(dns, 0, out, 28, dns.size)
        return out
    }

    private fun checksum(b: ByteArray, from: Int, len: Int): Int {
        var sum = 0
        for (i in from until from + len step 2) sum += u16(b, i)
        while (sum shr 16 != 0) sum = (sum and 0xffff) + (sum shr 16)
        return sum.inv() and 0xffff
    }

    private fun u16(b: ByteArray, i: Int) = ((b[i].toInt() and 0xff) shl 8) or (b[i + 1].toInt() and 0xff)

    private fun put16(b: ByteArray, i: Int, v: Int) {
        b[i] = (v shr 8).toByte()
        b[i + 1] = v.toByte()
    }
}
