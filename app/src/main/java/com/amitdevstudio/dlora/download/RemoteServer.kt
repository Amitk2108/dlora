package com.amitdevstudio.dlora.download

import android.util.Log
import com.amitdevstudio.dlora.data.db.Status
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import kotlin.concurrent.thread

/**
 * Opt-in remote control for the home network: a small web page to add links and pause or resume downloads from
 * a computer. It needs the PIN shown in Settings, answers only devices on private (local) addresses, and cannot
 * read or send any file.
 */
class RemoteServer(private val manager: DownloadManager, private val pin: String, val port: Int) {
    @Volatile private var socket: ServerSocket? = null

    fun start() {
        if (socket != null) return
        val s = ServerSocket(port)
        socket = s
        thread(name = "dlora-remote", isDaemon = true) {
            while (!s.isClosed) {
                val client = runCatching { s.accept() }.getOrNull() ?: break
                thread(isDaemon = true) { runCatching { client.use { handle(it) } }.onFailure { Log.w("Dlora", "remote", it) } }
            }
        }
    }

    fun stop() {
        runCatching { socket?.close() }
        socket = null
    }

    private fun handle(c: Socket) {
        c.soTimeout = 10_000
        if (!isLocal(c.inetAddress)) return respond(c, 403, "text/plain", "Only devices on your own network can use this.")
        val reader = BufferedReader(InputStreamReader(c.getInputStream()))
        val requestLine = reader.readLine() ?: return
        val (method, target) = requestLine.split(' ').let { (it.getOrNull(0) ?: "") to (it.getOrNull(1) ?: "/") }
        var length = 0
        while (true) {
            val h = reader.readLine() ?: break
            if (h.isEmpty()) break
            if (h.startsWith("Content-Length:", true)) length = h.substringAfter(':').trim().toIntOrNull()?.coerceAtMost(200_000) ?: 0
        }
        val body = if (length > 0) CharArray(length).also { var r = 0; while (r < length) { val n = reader.read(it, r, length - r); if (n < 0) break; r += n } }.concatToString() else ""
        val path = target.substringBefore('?')
        val params = parse(target.substringAfter('?', "")) + parse(body)
        if (params["pin"] != pin) return respond(c, 401, "text/html", page("<p>Open the link shown in Dlora's settings (it includes the PIN).</p>"))
        when {
            method == "POST" && path == "/add" -> {
                val links = com.amitdevstudio.dlora.util.Files.links(params["links"].orEmpty())
                runBlocking { links.forEach { manager.add(NewDownload(it)) } }
                redirect(c)
            }
            method == "POST" && path == "/pause" -> { params["id"]?.toLongOrNull()?.let { manager.pause(listOf(it)) }; redirect(c) }
            method == "POST" && path == "/resume" -> { params["id"]?.toLongOrNull()?.let { manager.resume(listOf(it)) }; redirect(c) }
            else -> respond(c, 200, "text/html", page(list()))
        }
    }

    private fun list(): String {
        val rows = runBlocking { manager.downloads.first() }.take(200).joinToString("") { d ->
            val pct = d.progress?.let { "${(it * 100).toInt()}%" } ?: ""
            val state = when (d.status) { Status.RUNNING -> "downloading"; Status.DONE -> "done"; Status.FAILED -> "failed"; Status.PAUSED -> "paused"; else -> "waiting" }
            val action = when (d.status) {
                Status.RUNNING, Status.QUEUED, Status.WAITING -> form("/pause", d.id, "Pause")
                Status.PAUSED, Status.FAILED -> form("/resume", d.id, "Resume")
                else -> ""
            }
            "<tr><td>${esc(d.fileName.ifBlank { d.url })}</td><td>$state $pct</td><td>$action</td></tr>"
        }
        return """<form method="post" action="/add?pin=$pin"><textarea name="links" rows="3" placeholder="Paste links, one or more"></textarea>
<button>Download on phone</button></form><table>$rows</table>"""
    }

    private fun form(action: String, id: Long, label: String) =
        """<form method="post" action="$action?pin=$pin"><input type="hidden" name="id" value="$id"><button>$label</button></form>"""

    private fun page(content: String) = """<!doctype html><html><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>Dlora</title><meta http-equiv="refresh" content="5"><style>
body{font-family:system-ui,sans-serif;max-width:900px;margin:24px auto;padding:0 16px;color:#13191b;background:#f5fafc}
h1{font-weight:500}textarea{width:100%;font:inherit;padding:10px;border-radius:12px;border:1px solid #9aa}
button{font:inherit;padding:8px 16px;border-radius:20px;border:0;background:#00687a;color:#fff;margin:6px 0}
table{width:100%;border-collapse:collapse;margin-top:16px}td{padding:8px;border-bottom:1px solid #dde}form{display:inline}
</style></head><body><h1>Dlora</h1>$content</body></html>"""

    private fun redirect(c: Socket) {
        c.getOutputStream().write("HTTP/1.1 303 See Other\r\nLocation: /?pin=$pin\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
    }

    private fun respond(c: Socket, code: Int, type: String, text: String) {
        val bytes = text.toByteArray()
        c.getOutputStream().write("HTTP/1.1 $code OK\r\nContent-Type: $type; charset=utf-8\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n".toByteArray() + bytes)
    }

    private fun parse(q: String): Map<String, String> = q.split('&').filter { '=' in it }.associate {
        URLDecoder.decode(it.substringBefore('='), "UTF-8") to URLDecoder.decode(it.substringAfter('='), "UTF-8")
    }

    private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

    companion object {
        fun isLocal(a: InetAddress) = a.isSiteLocalAddress || a.isLoopbackAddress || a.isLinkLocalAddress

        /** The phone's address on the local network, for the link shown in Settings. */
        fun localAddress(): String? = runCatching {
            NetworkInterface.getNetworkInterfaces().toList().flatMap { it.inetAddresses.toList() }
                .firstOrNull { it is Inet4Address && it.isSiteLocalAddress }?.hostAddress
        }.getOrNull()
    }
}
