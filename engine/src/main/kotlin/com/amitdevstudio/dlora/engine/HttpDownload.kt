package com.amitdevstudio.dlora.engine

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.util.concurrent.atomic.AtomicBoolean

/**
 * One HTTP(S) download split over several connections.
 *
 * The first connection asks for `bytes=0-` and keeps streaming from byte 0. While connections are free, the
 * biggest unfinished piece is cut in half and a new connection starts at the middle. A connection that reaches
 * the end of its piece takes over the next piece if nobody has received a byte of it yet, so it keeps its socket.
 * Progress is saved only after the file was flushed, so a crash never leaves the state ahead of the disk.
 */
class HttpDownload(
    private val client: OkHttpClient,
    private val spec: DownloadSpec,
    private val saved: SavedState? = null,
    private val globalLimiter: SpeedLimiter? = null,
    private val listener: DownloadListener = object : DownloadListener {},
    /**
     * Boost: a second way out (mobile data while on Wi-Fi), or null when there is none right now. Every other new
     * connection goes through it. Anything going wrong there moves the piece back to [client] and ends the boost for
     * this download, so a server that dislikes a second address never fails the download.
     */
    private val extraClient: () -> OkHttpClient? = { null },
) {
    /** Also answers HTTP Digest logins with the download's Basic credentials. */
    private val http = DigestAuth.wrap(client, spec.headers)
    @Volatile private var extraOff = false
    private var extraTurn = false
    private var extraHttp: Pair<OkHttpClient, OkHttpClient>? = null

    /** Under [lock]: the client for the next new connection (every other one goes through [extraClient] when it is there). */
    private fun nextClient(): OkHttpClient? {
        if (extraOff) return null
        val extra = extraClient() ?: return null
        extraTurn = !extraTurn
        if (!extraTurn) return null
        return extraHttp?.takeIf { it.first === extra }?.second ?: DigestAuth.wrap(extra, spec.headers).also { extraHttp = extra to it }
    }
    private val stop = AtomicBoolean(false)
    private val lock = Any()
    private val pieces = mutableListOf<Piece>()
    private val workers = HashMap<Piece, Worker>()
    /** End game: a second connection racing the tail of a piece, keyed by that piece. */
    private val racers = HashMap<Piece, Worker>()
    private var lastReconnectAt = 0L
    /** Pieces already raced once: a refused or slow racer is not tried again. */
    private val raced = HashSet<Piece>()
    private val ownLimiter = SpeedLimiter(spec.speedLimit)

    private var finalUrl = spec.url
    private var dir = spec.dir
    private var name = ""
    private var total: Long? = null
    private var resumable = false
    private var validator: String? = null
    private var mime: String? = null
    private lateinit var partFile: File
    private lateinit var channel: FileChannel

    @Volatile private var fatal: DownloadError? = null
    private var lastError: DownloadError? = null
    private var failuresInARow = 0
    private var nextStartAt = 0L
    /** Connections the server accepted when it refused more (429/503/509); honoured for a minute, then probed again. */
    private var hostCap = Int.MAX_VALUE
    private var hostCapUntil = 0L
    private var sessionBytes = 0L

    fun pause() {
        stop.set(true)
        synchronized(lock) { allWorkers() }.forEach { it.cancel() }
    }

    /** Under [lock]. */
    private fun allWorkers() = workers.values.toList() + racers.values

    fun setSpeedLimit(bytesPerSecond: Long) {
        ownLimiter.bytesPerSecond = bytesPerSecond
    }

    suspend fun run(): Outcome = withContext(Dispatchers.IO) {
        try {
            prepare()?.let { return@withContext Outcome.Failed(it) }
            if (!::channel.isInitialized) return@withContext Outcome.Paused
            loop()
        } catch (e: CancellationException) {
            pause()
            joinWorkers()
            checkpoint()
            closeChannel()
            throw e
        }
    }

    // ---- set-up ------------------------------------------------------------------------------------------------

    /** Opens the part file and either resumes [saved] or probes the server. Returns an error to stop with. */
    private fun prepare(): DownloadError? {
        val s = saved
        if (s != null && s.resumable && s.pieces.isNotBlank() && File(dir, s.fileName + FileNames.PART).exists()) {
            finalUrl = s.finalUrl
            name = s.fileName
            total = s.total
            resumable = true
            validator = s.validator
            mime = s.mime
            partFile = File(dir, name + FileNames.PART)
            pieces += decodePieces(s.pieces)
            openChannel()?.let { return it }
            listener.onInfo(FileInfo(dir, name, total, resumable, mime, finalUrl))
            return null
        }
        // Fresh start (or a link that cannot resume): ask the server from byte 0, retrying passing trouble.
        var attempt = 0
        var response: Response
        while (true) {
            if (stop.get()) return null
            var error: DownloadError
            var wait = 0L
            try {
                response = execute(newCall(spec.url, 0, ifRange = null))
                if (response.code == 200 || response.code == 206) break
                error = classify(response.code)
                wait = retryAfter(response)
                response.close()
            } catch (e: IOException) {
                error = DownloadError.Network(e.message ?: e.javaClass.simpleName)
            }
            attempt++
            if (fatal(error) || (spec.retryLimit > 0 && attempt > spec.retryLimit)) return error
            sleepUnlessStopped(maxOf(wait, (spec.retryDelayMs shl (attempt - 1).coerceAtMost(5)).coerceAtMost(30_000)))
        }
        val code = response.code
        finalUrl = response.request.url.toString()
        mime = response.header("Content-Type")
        total = if (code == 206) parseContentRangeTotal(response.header("Content-Range")) else response.body.contentLength().takeIf { it >= 0 }
        resumable = code == 206 || (response.header("Accept-Ranges").equals("bytes", true) && total != null && rangesWork())
        validator = strongValidator(response)
        // A login or error page where a file was expected (the name says .zip, .mp4...) must not be saved as that file.
        if (mime?.startsWith("text/html", true) == true && !looksLikeHtmlFile(finalUrl) && (spec.fileName == null || !mayBeHtml(spec.fileName))) {
            response.close()
            return DownloadError.NotAFile
        }
        val wanted = s?.fileName ?: spec.fileName?.let(FileNames::sanitize)
            ?: FileNames.detect(finalUrl, response.header("Content-Disposition"), mime)
        if (s == null) dir = spec.dirFor?.invoke(wanted, mime) ?: spec.dir
        if (!dir.isDirectory && !dir.mkdirs()) {
            response.close()
            return DownloadError.Disk("cannot create folder $dir")
        }
        name = if (s == null) FileNames.unique(dir, wanted) else wanted
        partFile = File(dir, name + FileNames.PART)
        partFile.delete()
        total?.let { size ->
            // shortcut: no preallocation, so FAT32/exFAT SD cards zero-fill gaps on far writes; add stepped growth if that shows up.
            if (dir.usableSpace in 0 until size + FREE_SPACE_MARGIN) {
                response.close()
                return DownloadError.NoSpace
            }
            if (size == 0L) {
                response.close()
                partFile.createNewFile()
            } else if (resumable) {
                // Best effort: a file system that cannot reserve space simply grows the file as it downloads.
                spec.preallocate?.let { runCatching { it(partFile, size) } }
            }
        }
        openChannel()?.let { response.close(); return it }
        val first = Piece(0, total ?: Long.MAX_VALUE)
        pieces += first
        listener.onInfo(FileInfo(dir, name, total, resumable, mime, finalUrl))
        if (total != 0L) startWorker(first, response)
        return null
    }

    private fun sleepUnlessStopped(ms: Long) {
        val end = System.currentTimeMillis() + ms
        while (!stop.get() && System.currentTimeMillis() < end) Thread.sleep(50)
    }

    private fun openChannel(): DownloadError? = try {
        channel = RandomAccessFile(partFile, "rw").channel
        null
    } catch (e: IOException) {
        DownloadError.Disk(e.message ?: "cannot open file")
    }

    /** A tiny ranged request: some servers send Accept-Ranges but answer every range with 200. */
    private fun rangesWork(): Boolean = try {
        val r = execute(http.newCall(request(finalUrl).header("Range", "bytes=0-0").build()))
        r.use { it.code == 206 }
    } catch (e: IOException) {
        false
    }

    // ---- main loop ---------------------------------------------------------------------------------------------

    private suspend fun loop(): Outcome {
        var lastProgress = 0L
        var lastSave = System.currentTimeMillis()
        var bytesAtLastTick = sessionBytes
        var speed = 0L
        while (true) {
            if (stop.get()) return finishPaused()
            fatal?.let { return finishFailed(it) }
            val now = System.currentTimeMillis()
            var done = false
            synchronized(lock) {
                if (pieces.all { it.done } && workers.isEmpty()) {
                    // A racer still running lost the race: it can no longer write (its piece is done).
                    racers.values.forEach { it.cancel() }
                    racers.clear()
                    done = true
                } else {
                    if (spec.retryLimit in 1..failuresInARow && workers.isEmpty()) {
                        fatal = lastError ?: DownloadError.Network("too many failures")
                    } else {
                        plan(now)
                    }
                }
            }
            if (done) return finishDone()
            if (now - lastProgress >= 1000) {
                val elapsed = (now - lastProgress).coerceAtLeast(1)
                val bytes = synchronized(lock) { sessionBytes }
                val instant = (bytes - bytesAtLastTick) * 1000 / elapsed
                speed = if (lastProgress == 0L) instant else (speed * 2 + instant) / 3
                bytesAtLastTick = bytes
                lastProgress = now
                val (received, connections) = synchronized(lock) { pieces.sumOf { it.received } to workers.size }
                listener.onProgress(received, total, speed, connections)
            }
            if (now - lastSave >= CHECKPOINT_MS) {
                checkpoint()
                lastSave = now
            }
            delay(TICK_MS)
        }
    }

    /** Under [lock]: restarts idle pieces and splits the biggest one while connections are free. */
    private fun plan(now: Long) {
        val max = if (!resumable) 1 else spec.maxParts.coerceIn(1, 32).let { if (now < hostCapUntil) minOf(it, hostCap) else it }
        racers.entries.removeIf { (target, w) -> (target.done || target !in pieces).also { if (it) w.cancel() } }
        if (resumable) reconnectStragglers(now)
        if (now >= nextStartAt) {
            for (p in pieces.sortedBy { it.start }) {
                if (workers.size + racers.size >= max) break
                if (!p.done && p !in workers) startWorker(p, null)
            }
        }
        if (!resumable || total == null || now < nextStartAt) return
        while (workers.size + racers.size < max) {
            val target = pieces.filter { !it.done && it.remaining >= MIN_SPLIT && !finishingSoon(it, now) }
                .maxByOrNull { it.remaining }
            if (target == null) {
                startRacer(now)
                break
            }
            val half = (target.remaining / 2) / 4096 * 4096
            if (half <= 0) break
            val mid = target.end - half
            val piece = Piece(mid, target.end)
            target.end = mid
            pieces += piece
            startWorker(piece, null)
        }
    }

    /** True when the piece's connection will finish within about two seconds anyway: a split would only waste a request. */
    private fun finishingSoon(p: Piece, now: Long): Boolean {
        val w = workers[p] ?: return false
        val secs = (now - w.startedAt) / 1000.0
        if (secs < 1.0 || w.bytes == 0L) return false
        return p.remaining < w.bytes / secs * 2
    }

    /**
     * Under [lock]. Reconnects one connection that went quiet (>= 2 s and 4x its longest earlier pause) or crawls
     * below a quarter of the others, while the rest still receive: a dropped line is not fixed by reconnecting all.
     */
    private fun reconnectStragglers(now: Long) {
        val list = workers.values.toList()
        list.forEach { w ->
            if (now - w.sampleAt >= 3000) {
                w.speed = (w.bytes - w.sampleBytes) * 1000 / (now - w.sampleAt)
                w.sampleAt = now
                w.sampleBytes = w.bytes
            }
        }
        if (list.size < 2 || now - lastReconnectAt < 2000) return
        if (list.none { now - it.lastReadAt < 1000 }) return
        val quiet = list.firstOrNull { it.bytes > 0 && now - it.lastReadAt >= maxOf(STALL_MS, 4 * it.longestPause) }
        val median = list.map { it.speed }.sorted()[list.size / 2]
        val slow = if (list.size >= 3 && median >= 64 * 1024) list.firstOrNull { now - it.startedAt > 6000 && it.speed < median / 4 } else null
        (quiet ?: slow)?.let {
            lastReconnectAt = now
            it.restart()
        }
    }

    /** Under [lock]. End game: nothing is worth splitting, so the slowest tail also runs on a second connection; first one wins. */
    private fun startRacer(now: Long) {
        if (total == null || now < hostCapUntil || ownLimiter.bytesPerSecond > 0 || (globalLimiter?.bytesPerSecond ?: 0) > 0) return
        val target = pieces.filter { p ->
            !p.done && p !in racers && p !in raced && p.remaining < MIN_SPLIT * 2 && !finishingSoon(p, now) &&
                workers[p]?.let { now - it.startedAt >= RACE_GRACE_MS && it.bytes > 0 } == true
        }.maxByOrNull { it.remaining } ?: return
        val w = Worker(Piece(target.position, target.end), null, raceOf = target)
        racers[target] = w
        raced += target
        w.start()
    }

    private fun startWorker(piece: Piece, response: Response?) {
        val w = Worker(piece, response, via = if (response == null) nextClient() else null)
        workers[piece] = w
        w.start()
    }

    // ---- workers -----------------------------------------------------------------------------------------------

    private inner class Worker(var piece: Piece, private var response: Response?, val raceOf: Piece? = null,
                               private val via: OkHttpClient? = null) : Thread("dlora-part") {
        @Volatile private var call: Call? = null
        val startedAt = System.currentTimeMillis()
        @Volatile var bytes = 0L
        @Volatile var lastReadAt = startedAt
        /** Longest wait between two reads so far: how bursty this connection normally is. */
        @Volatile var longestPause = 0L
        var sampleAt = startedAt
        var sampleBytes = 0L
        var speed = 0L
        /** Cancelled on purpose to reconnect: not a failure. */
        @Volatile private var restarting = false

        fun restart() {
            restarting = true
            cancel()
        }

        /** Under [lock]: may this worker still write? A racer only while its piece is unfinished. */
        private fun alive() = raceOf?.let { it in pieces && !it.done } ?: pieces.contains(piece)

        init {
            isDaemon = true
        }

        fun cancel() {
            call?.cancel()
            runCatching { response?.close() }
        }

        override fun run() {
            var error: DownloadError? = null
            var retryAfterMs = 0L
            try {
                val resp = response ?: run {
                    val c = newCall(finalUrl, synchronized(lock) { piece.position }, validator, via)
                    call = c
                    if (stop.get()) return
                    execute(c)
                }
                response = resp
                resp.use { r ->
                    val outcome = accept(r)
                    if (outcome != null) {
                        error = outcome
                        retryAfterMs = retryAfter(r)
                        return
                    }
                    stream(r)
                }
            } catch (e: DiskFailure) {
                error = e.error
                fatal = e.error
            } catch (e: IOException) {
                if (!stop.get()) error = DownloadError.Network(e.message ?: e.javaClass.simpleName)
            } finally {
                synchronized(lock) {
                    if (workers[piece] === this) workers.remove(piece)
                    raceOf?.let { if (racers[it] === this) racers.remove(it) }
                    // A boost connection's trouble is not the download's: the piece goes on over the main network.
                    if (via != null && error != null && !restarting) extraOff = true
                    val err = error.takeUnless { restarting || raceOf != null || via != null }
                    if (err != null && !stop.get() && pieces.contains(piece) && !piece.done) {
                        lastError = err
                        if (fatal(err)) {
                            fatal = err
                        } else if (err is DownloadError.Http && (err.code == 429 || err.code == 503 || err.code == 509) && workers.isNotEmpty()) {
                            // The server limits connections: keep the ones that work instead of hammering it.
                            hostCap = workers.size
                            hostCapUntil = System.currentTimeMillis() + maxOf(60_000, retryAfterMs)
                        } else {
                            failuresInARow++
                            val backoff = (spec.retryDelayMs shl (failuresInARow - 1).coerceAtMost(5)).coerceAtMost(30_000)
                            nextStartAt = System.currentTimeMillis() + maxOf(backoff, retryAfterMs)
                        }
                    }
                }
            }
        }

        /** Checks the answer to a request starting at the piece's position; returns an error, or null to stream it. */
        private fun accept(r: Response): DownloadError? {
            val pos = synchronized(lock) { piece.position }
            return when (r.code) {
                206 -> {
                    val start = r.header("Content-Range")?.let(::parseContentRangeStart)
                    if (start != pos) DownloadError.Network("server sent the wrong range") else null
                }
                200 -> if (pos == 0L) null else if (raceOf != null) DownloadError.Network("no range for the racer") else {
                    // The server no longer honours ranges (or the file changed): start over on this one stream.
                    restartFromZero(this, r)
                    null
                }
                416 -> if (raceOf == null && total != null && pos >= total!!) {
                    synchronized(lock) { piece.end = piece.position }
                    null
                } else DownloadError.Http(416)
                else -> classify(r.code)
            }
        }

        private fun stream(r: Response) {
            if (synchronized(lock) { piece.done }) return
            val input = r.body.byteStream()
            val buf = ByteArray(BUFFER)
            while (!stop.get()) {
                val n = input.read(buf)
                val readAt = System.currentTimeMillis()
                if (bytes > 0) longestPause = maxOf(longestPause, readAt - lastReadAt)
                lastReadAt = readAt
                if (n < 0) {
                    synchronized(lock) {
                        if (piece.end == Long.MAX_VALUE) {
                            // Unknown length: the end of the stream is the end of the file.
                            piece.end = piece.position
                            total = piece.position
                            return
                        }
                        if (piece.done) return
                    }
                    throw IOException("connection closed early")
                }
                ownLimiter.acquire(n)
                globalLimiter?.acquire(n)
                var off = 0
                synchronized(lock) {
                    while (off < n) {
                        if (!alive()) return
                        val room = piece.end - piece.position
                        if (room <= 0) {
                            raceOf?.let { finishRace(it); return }
                            if (!takeOver(piece)) return
                            continue
                        }
                        val len = minOf(room, (n - off).toLong()).toInt()
                        try {
                            channel.write(ByteBuffer.wrap(buf, off, len), piece.position)
                        } catch (e: IOException) {
                            val noSpace = e.message?.contains("ENOSPC") == true || e.message?.contains("No space", true) == true
                            throw DiskFailure(if (noSpace) DownloadError.NoSpace else DownloadError.Disk(e.message ?: "write failed"))
                        }
                        piece.received += len
                        off += len
                        bytes += len
                        sessionBytes += len
                        failuresInARow = 0
                    }
                }
            }
        }
    }

    /** Under [lock]: a racer wrote the rest of [target]; together with its own connection the piece is complete. */
    private fun finishRace(target: Piece) {
        val racer = racers[target] ?: return
        if (target.done || target.end != racer.piece.end) return
        target.received = target.end - target.start
        workers.remove(target)?.cancel()
    }

    /** Under [lock]: [p] reached its end; absorb the next piece if no byte of it has arrived yet. */
    private fun takeOver(p: Piece): Boolean {
        val next = pieces.firstOrNull { it.start == p.end && it.received == 0L } ?: return false
        workers.remove(next)?.cancel()
        pieces.remove(next)
        p.end = next.end
        return true
    }

    private fun restartFromZero(worker: Worker, r: Response) {
        synchronized(lock) {
            workers.values.filter { it !== worker }.forEach { it.cancel() }
            workers.clear()
            pieces.clear()
            resumable = false
            total = r.body.contentLength().takeIf { it >= 0 }
            validator = strongValidator(r)
            val fresh = Piece(0, total ?: Long.MAX_VALUE)
            pieces += fresh
            worker.piece = fresh
            workers[fresh] = worker
            try {
                channel.truncate(0)
            } catch (e: IOException) {
                throw DiskFailure(DownloadError.Disk(e.message ?: "truncate failed"))
            }
        }
    }

    // ---- endings -----------------------------------------------------------------------------------------------

    private fun joinWorkers() {
        val all = synchronized(lock) { allWorkers() }
        all.forEach { it.join(5_000) }
    }

    private fun finishPaused(): Outcome {
        pause()
        joinWorkers()
        checkpoint()
        closeChannel()
        return Outcome.Paused
    }

    private fun finishFailed(error: DownloadError): Outcome {
        stop.set(true)
        synchronized(lock) { allWorkers() }.forEach { it.cancel() }
        joinWorkers()
        checkpoint()
        closeChannel()
        return Outcome.Failed(error)
    }

    private fun finishDone(): Outcome {
        try {
            channel.force(true)
        } catch (e: IOException) {
            return Outcome.Failed(DownloadError.Disk(e.message ?: "flush failed"))
        }
        closeChannel()
        val target = File(dir, if (File(dir, name).exists()) FileNames.unique(dir, name) else name)
        if (!partFile.renameTo(target)) {
            try {
                partFile.copyTo(target, overwrite = false)
                partFile.delete()
            } catch (e: IOException) {
                return Outcome.Failed(DownloadError.Disk(e.message ?: "rename failed"))
            }
        }
        val received = target.length()
        listener.onProgress(received, received, 0, 0)
        spec.checksum?.let { if (!Checksums.matches(target, it)) return Outcome.Failed(DownloadError.ChecksumMismatch) }
        return Outcome.Finished(target)
    }

    private fun checkpoint() {
        if (!::channel.isInitialized) return
        // Counters only grow after their write returned, so everything counted here is in the page cache.
        val snapshot = synchronized(lock) { encodePieces(pieces) }
        try {
            if (channel.isOpen) channel.force(false)
        } catch (e: IOException) {
            return
        }
        listener.onCheckpoint(SavedState(finalUrl, name, total, resumable, snapshot, validator, mime))
    }

    private fun closeChannel() {
        if (::channel.isInitialized) runCatching { channel.close() }
    }

    // ---- HTTP helpers ------------------------------------------------------------------------------------------

    private fun request(url: String): Request.Builder {
        val b = Request.Builder().url(url)
        spec.headers.forEach { (k, v) -> b.header(k, v) }
        return b
    }

    private fun newCall(url: String, from: Long, ifRange: String?, via: OkHttpClient? = null): Call {
        val b = request(url).header("Range", "bytes=$from-")
        // A changed file then answers 200 instead of 206, and the download starts over instead of mixing versions.
        if (ifRange != null && from > 0) b.header("If-Range", ifRange)
        return (via ?: http).newCall(b.build())
    }

    private fun execute(call: Call): Response = call.execute()

    private fun fatal(e: DownloadError) = isFatal(e) && !(spec.alwaysRetry && (e is DownloadError.Http || e is DownloadError.LinkExpired))

    private fun retryAfter(r: Response): Long =
        r.header("Retry-After")?.trim()?.toLongOrNull()?.let { (it * 1000).coerceAtMost(300_000) } ?: 0

    private class DiskFailure(val error: DownloadError) : IOException(error.message)

    companion object {
        const val MIN_SPLIT = 512L * 1024
        const val STALL_MS = 2000L
        const val RACE_GRACE_MS = 2000L
        const val BUFFER = 64 * 1024
        const val TICK_MS = 250L
        const val CHECKPOINT_MS = 3_000L
        const val FREE_SPACE_MARGIN = 64L * 1024 * 1024

        fun classify(code: Int): DownloadError = when (code) {
            401, 403, 404, 410 -> DownloadError.LinkExpired(code)
            else -> DownloadError.Http(code)
        }

        fun isFatal(e: DownloadError) = when (e) {
            is DownloadError.Network -> false
            is DownloadError.Http -> e.code != 408 && e.code != 429 && e.code < 500
            else -> true
        }

        fun parseContentRangeStart(h: String): Long? = Regex("""bytes\s+(\d+)-""").find(h)?.groupValues?.get(1)?.toLongOrNull()

        fun parseContentRangeTotal(h: String?): Long? = h?.substringAfterLast('/')?.trim()?.toLongOrNull()

        /** A strong ETag, else Last-Modified: what If-Range may use. Weak ETags (W/) cannot be. */
        fun strongValidator(r: Response): String? =
            r.header("ETag")?.takeIf { !it.startsWith("W/") } ?: r.header("Last-Modified")

        /** A name with no extension, or a web-page one. */
        internal fun mayBeHtml(name: String): Boolean {
            val ext = name.substringAfterLast('/').substringAfterLast('.', "").lowercase()
            return ext.isEmpty() || ext in setOf("html", "htm", "xhtml", "shtml", "php", "asp", "aspx", "jsp", "mht", "mhtml")
        }

        private fun looksLikeHtmlFile(url: String) =
            url.substringBefore('?').lowercase().let { it.endsWith(".html") || it.endsWith(".htm") }
    }
}
