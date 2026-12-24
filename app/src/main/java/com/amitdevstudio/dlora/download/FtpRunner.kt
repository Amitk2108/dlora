package com.amitdevstudio.dlora.download

import android.util.Base64
import com.amitdevstudio.dlora.data.db.Download
import com.amitdevstudio.dlora.data.db.parseHeaders
import com.amitdevstudio.dlora.engine.DownloadError
import com.amitdevstudio.dlora.engine.FileNames
import com.amitdevstudio.dlora.engine.Outcome
import org.apache.commons.net.ftp.FTP
import org.apache.commons.net.ftp.FTPClient
import org.apache.commons.net.ftp.FTPReply
import org.apache.commons.net.ftp.FTPSClient
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.URI
import java.net.URLDecoder
import java.util.concurrent.ConcurrentHashMap

/** ftp:// and ftps:// links: one connection, resumed with REST after a pause or a dropped connection. */
class FtpRunner : DownloadManager.Runner {
    private val stops = ConcurrentHashMap<Long, Boolean>()

    override fun stop(id: Long) {
        stops[id] = true
    }

    override suspend fun run(d: Download, reporter: DownloadManager.Reporter): Outcome {
        stops.remove(d.id)
        // The add screen's user name and password arrive as a Basic "Authorization" header.
        val basic = parseHeaders(d.headers)["Authorization"]?.takeIf { it.startsWith("Basic ", true) }
            ?.let { runCatching { String(Base64.decode(it.substring(6).trim(), Base64.DEFAULT)) }.getOrNull() }
        val login = Ftp.login(d.url, basic?.substringBefore(':'), basic?.substringAfter(':', ""))
        val dir = File(d.dir).apply { mkdirs() }
        var name = d.fileName.ifBlank { Ftp.nameOf(d.url) }
        // A new download never writes into someone else's file of the same name.
        if (d.received == 0L && File(dir, name).exists()) name = FileNames.unique(dir, name)
        if (name != d.fileName) reporter.update { it.copy(fileName = name) }
        val out = File(dir, name)
        return try {
            val done = Ftp.fetch(login, out, isStopped = { stops[d.id] == true }) { received, total, speed ->
                reporter.progress(received, total, speed, 1)
            }
            if (done) Outcome.Finished(out) else Outcome.Paused
        } catch (e: IOException) {
            Outcome.Failed(DownloadError.Network(e.message ?: e.javaClass.simpleName))
        }
    }
}

/** The FTP parts that need no Android, so they can be checked on the computer. */
object Ftp {
    data class Login(val secure: Boolean, val host: String, val port: Int, val path: String, val user: String, val password: String)

    /** Host, path and login from the link; [user] and [password] given separately win. */
    fun login(url: String, user: String? = null, password: String? = null): Login {
        val u = URI(url.trim())
        val secure = u.scheme.equals("ftps", true)
        var name = "anonymous"
        var pass = "anonymous@"
        u.rawUserInfo?.let { info ->
            name = URLDecoder.decode(info.substringBefore(':'), "UTF-8")
            pass = if (':' in info) URLDecoder.decode(info.substringAfter(':'), "UTF-8") else ""
        }
        if (!user.isNullOrBlank()) { name = user; pass = password.orEmpty() }
        val path = URLDecoder.decode(u.rawPath.orEmpty().replace("+", "%2B"), "UTF-8").ifBlank { "/" }
        return Login(secure, u.host ?: throw IOException("No server in the link"), if (u.port > 0) u.port else if (secure) 990 else 21, path, name, pass)
    }

    fun nameOf(url: String): String =
        FileNames.sanitize(URLDecoder.decode(URI(url.trim()).rawPath.orEmpty().replace("+", "%2B").substringAfterLast('/'), "UTF-8").ifBlank { "download" })

    /**
     * Downloads [login]'s file into [out], carrying on from the bytes already there. Returns false when
     * [isStopped] asked it to stop (paused), true when the whole file is in.
     */
    fun fetch(login: Login, out: File, isStopped: () -> Boolean, onProgress: (Long, Long?, Long) -> Unit): Boolean {
        // ftps:// on port 990 is TLS from the start; on another port (usually 21) it switches to TLS after connecting.
        val c = if (login.secure) FTPSClient(login.port == 990) else FTPClient()
        c.connectTimeout = 20_000
        c.setDefaultTimeout(30_000)
        c.controlEncoding = "UTF-8"
        try {
            c.connect(login.host, login.port)
            if (!FTPReply.isPositiveCompletion(c.replyCode)) throw IOException("Server refused the connection (${c.replyCode})")
            if (!c.login(login.user, login.password)) throw IOException("Wrong user name or password")
            if (c is FTPSClient) { c.execPBSZ(0); c.execPROT("P") }
            c.enterLocalPassiveMode()
            c.setFileType(FTP.BINARY_FILE_TYPE)
            c.soTimeout = 30_000
            val total = runCatching { c.getSize(login.path)?.trim()?.toLongOrNull() }.getOrNull()
                ?: runCatching { c.mlistFile(login.path)?.size?.takeIf { it >= 0 } }.getOrNull()
            var have = if (out.exists()) out.length() else 0L
            if (total != null && have > total) { out.delete(); have = 0 }
            if (total != null && have == total) return true
            c.restartOffset = have
            val input = c.retrieveFileStream(login.path) ?: throw IOException("Server would not send the file (${c.replyString?.trim()})")
            var stopped = false
            FileOutputStream(out, have > 0).use { file ->
                input.use { inp ->
                    val buf = ByteArray(64 * 1024)
                    var lastAt = System.currentTimeMillis()
                    var lastBytes = have
                    while (true) {
                        if (isStopped()) { stopped = true; break }
                        val n = inp.read(buf)
                        if (n < 0) break
                        file.write(buf, 0, n)
                        have += n
                        val now = System.currentTimeMillis()
                        if (now - lastAt >= 500) {
                            onProgress(have, total, (have - lastBytes) * 1000 / (now - lastAt))
                            lastAt = now; lastBytes = have
                        }
                    }
                }
            }
            if (stopped) { runCatching { c.abort() }; return false }
            if (!c.completePendingCommand()) throw IOException("Transfer did not finish (${c.replyString?.trim()})")
            if (total != null && have < total) throw IOException("Connection closed early")
            onProgress(have, total ?: have, 0)
            return true
        } finally {
            runCatching { if (c.isConnected) { c.logout(); c.disconnect() } }
        }
    }
}
