package com.amitdevstudio.dlora.engine.stream

import com.amitdevstudio.dlora.engine.DownloadError
import com.amitdevstudio.dlora.engine.HttpDownload
import com.amitdevstudio.dlora.engine.SpeedLimiter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Downloads the segments of one or more tracks in parallel, one file per segment, so a resume simply skips the
 * segments already on disk. AES-128 segments are decrypted as they arrive. When all are there, each track is
 * joined into one file ([Result.files], in the order of the tracks given).
 */
class StreamDownload(
    private val client: OkHttpClient,
    private val tracks: List<Track>,
    private val workDir: File,
    private val headers: Map<String, String> = emptyMap(),
    private val parallel: Int = 6,
    private val retryLimit: Int = 10,
    private val retryDelayMs: Long = 1_000,
    private val limiter: SpeedLimiter? = null,
    private val onProgress: (done: Int, total: Int, bytes: Long, bytesPerSecond: Long) -> Unit = { _, _, _, _ -> },
    /** A 16-byte AES key typed by the user, used instead of the playlist's key link (for links that stopped working). */
    private val keyOverride: ByteArray? = null,
) {
    sealed interface Result {
        data class Finished(val files: List<File>) : Result
        data object Paused : Result
        data class Failed(val error: DownloadError) : Result
    }

    private class Job(val track: Int, val index: Int, val segment: Segment) {
        fun file(dir: File) = File(dir, "t$track/${if (index < 0) "init" else index.toString().padStart(6, '0')}.seg")
    }

    private val stop = AtomicBoolean(false)
    private val calls = ConcurrentHashMap.newKeySet<Call>()
    private val keys = ConcurrentHashMap<String, ByteArray>()
    @Volatile private var failure: DownloadError? = null

    fun pause() {
        stop.set(true)
        calls.forEach { it.cancel() }
    }

    suspend fun run(): Result = withContext(Dispatchers.IO) {
        tracks.flatMap { t -> t.segments.mapNotNull { it.key } }.firstOrNull { !it.supported }?.let { key ->
            return@withContext Result.Failed(DownloadError.Disk("Protected with ${key.method} (DRM), which Dlora cannot save"))
        }
        val jobs = tracks.flatMapIndexed { ti, t ->
            listOfNotNull(t.init?.let { Job(ti, -1, it) }) + t.segments.mapIndexed { i, s -> Job(ti, i, s) }
        }
        val todo = ConcurrentLinkedQueue(jobs.filter { !it.file(workDir).exists() })
        val done = AtomicInteger(jobs.size - todo.size)
        val bytes = AtomicLong(jobs.filter { it.file(workDir).exists() }.sumOf { it.file(workDir).length() })
        val threads = (1..parallel.coerceIn(1, 16)).map {
            Thread {
                while (!stop.get() && failure == null) {
                    val job = todo.poll() ?: break
                    val n = fetchWithRetries(job) ?: break
                    bytes.addAndGet(n)
                    done.incrementAndGet()
                }
            }.apply { isDaemon = true; start() }
        }
        try {
            var last = System.currentTimeMillis()
            var lastBytes = bytes.get()
            var speed = 0L
            while (threads.any { it.isAlive }) {
                delay(250)
                val now = System.currentTimeMillis()
                if (now - last >= 1000) {
                    val b = bytes.get()
                    speed = ((b - lastBytes) * 1000 / (now - last) + speed) / 2
                    lastBytes = b
                    last = now
                    onProgress(done.get(), jobs.size, b, speed)
                }
            }
        } catch (e: CancellationException) {
            pause()
            throw e
        }
        failure?.let { return@withContext Result.Failed(it) }
        if (stop.get() || done.get() < jobs.size) return@withContext Result.Paused
        onProgress(jobs.size, jobs.size, bytes.get(), 0)
        try {
            Result.Finished(tracks.indices.map { join(it, jobs.filter { j -> j.track == it }) })
        } catch (e: IOException) {
            Result.Failed(DownloadError.Disk(e.message ?: "join failed"))
        }
    }

    /** Returns the bytes written, or null when the download must stop (paused or failed for good). */
    private fun fetchWithRetries(job: Job): Long? {
        var attempt = 0
        while (!stop.get()) {
            try {
                return fetch(job)
            } catch (e: IOException) {
                if (stop.get()) return null
                val err = (e as? HttpFailure)?.error ?: DownloadError.Network(e.message ?: e.javaClass.simpleName)
                attempt++
                if (HttpDownload.isFatal(err) || (retryLimit > 0 && attempt > retryLimit)) {
                    failure = err
                    return null
                }
                val wait = (retryDelayMs shl (attempt - 1).coerceAtMost(5)).coerceAtMost(30_000)
                val end = System.currentTimeMillis() + wait
                while (!stop.get() && System.currentTimeMillis() < end) Thread.sleep(50)
            }
        }
        return null
    }

    private fun fetch(job: Job): Long {
        val plain = bytes(job.segment)
        val out = job.file(workDir)
        out.parentFile?.mkdirs()
        val tmp = File(out.path + ".tmp")
        try {
            tmp.outputStream().use { it.write(plain); it.fd.sync() }
            if (!tmp.renameTo(out)) throw IOException("cannot save segment")
        } catch (e: IOException) {
            throw HttpFailure(DownloadError.Disk(e.message ?: "write failed"))
        }
        return plain.size.toLong()
    }

    /** One segment's content, decrypted when it uses AES-128. */
    internal fun bytes(s: Segment): ByteArray {
        val data = get(s.url, s.offset, s.length)
        return s.key?.takeIf { it.method.equals("AES-128", true) }?.let { decrypt(data, it, s.sequence) } ?: data
    }

    private fun get(url: String, offset: Long?, length: Long?): ByteArray {
        val b = Request.Builder().url(url)
        headers.forEach { (k, v) -> b.header(k, v) }
        if (offset != null || length != null) {
            val from = offset ?: 0
            b.header("Range", if (length != null) "bytes=$from-${from + length - 1}" else "bytes=$from-")
        }
        val call = client.newCall(b.build())
        calls += call
        try {
            call.execute().use { r ->
                if (!r.isSuccessful) throw HttpFailure(HttpDownload.classify(r.code))
                val input = r.body.byteStream()
                val out = java.io.ByteArrayOutputStream(r.body.contentLength().takeIf { it in 1..64_000_000 }?.toInt() ?: 256 * 1024)
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    limiter?.acquire(n)
                    out.write(buf, 0, n)
                }
                return out.toByteArray()
            }
        } finally {
            calls -= call
        }
    }

    private fun decrypt(data: ByteArray, key: Key, sequence: Long): ByteArray {
        val url = key.url ?: throw HttpFailure(DownloadError.Disk("encryption key missing"))
        val k = keyOverride ?: keys.getOrPut(url) { get(url, null, null) }
        if (k.size != 16) throw HttpFailure(DownloadError.Disk("bad encryption key"))
        val iv = key.iv ?: ByteBuffer.allocate(16).putLong(8, sequence).array()
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(k, "AES"), IvParameterSpec(iv))
        return try {
            cipher.doFinal(data)
        } catch (e: Exception) {
            throw IOException("decryption failed", e)
        }
    }

    /** Concatenates init + segments of one track (TS and fMP4 both join by simple concatenation). */
    private fun join(track: Int, jobs: List<Job>): File {
        val t = tracks[track]
        val out = File(workDir, "track$track.${t.container}")
        out.outputStream().buffered(1 shl 20).use { o ->
            jobs.sortedBy { it.index }.forEachIndexed { i, j ->
                val f = j.file(workDir)
                when {
                    // Each WebVTT segment repeats the header; keep only the cues.
                    t.container == "vtt" && i > 0 -> o.write(f.readText().substringAfter("\n\n", "").toByteArray())
                    // Per-segment index boxes make players think the file ends after the first segment.
                    t.container == "mp4" && j.index >= 0 -> Mp4Boxes.copyWithout(f, o, SEGMENT_ONLY_BOXES)
                    else -> f.inputStream().use { it.copyTo(o) }
                }
            }
        }
        return out
    }

    private class HttpFailure(val error: DownloadError) : IOException(error.message)

    companion object {
        internal val SEGMENT_ONLY_BOXES = setOf("sidx", "styp", "ssix", "prft")

        /** Fetches a playlist or manifest as text. */
        fun text(client: OkHttpClient, url: String, headers: Map<String, String> = emptyMap()): Pair<String, String> {
            val b = Request.Builder().url(url)
            headers.forEach { (k, v) -> b.header(k, v) }
            client.newCall(b.build()).execute().use { r ->
                if (!r.isSuccessful) throw IOException(HttpDownload.classify(r.code).message)
                return r.body.string() to r.request.url.toString()
            }
        }
    }
}
