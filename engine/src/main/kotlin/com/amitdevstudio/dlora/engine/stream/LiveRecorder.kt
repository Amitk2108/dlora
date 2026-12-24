package com.amitdevstudio.dlora.engine.stream

import com.amitdevstudio.dlora.engine.DownloadError
import com.amitdevstudio.dlora.engine.SpeedLimiter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.concurrent.thread

/**
 * Records live HLS tracks: re-reads each media playlist as it grows and appends every new segment to the track's
 * file. It stops when asked ([stop] keeps what was recorded), when the stream ends, or after [maxSeconds].
 * Results come in the order of [tracks], like [StreamDownload].
 */
class LiveRecorder(
    private val client: OkHttpClient,
    private val tracks: List<Track>,
    private val workDir: File,
    private val headers: Map<String, String> = emptyMap(),
    private val maxSeconds: Double? = null,
    private val retryLimit: Int = 10,
    limiter: SpeedLimiter? = null,
    private val onProgress: (bytes: Long, seconds: Double, bytesPerSecond: Long) -> Unit = { _, _, _ -> },
    keyOverride: ByteArray? = null,
) {
    private val fetcher = StreamDownload(client, emptyList(), workDir, headers, limiter = limiter, keyOverride = keyOverride)
    private val stop = AtomicBoolean(false)
    private val bytes = AtomicLong()
    @Volatile private var seconds = 0.0
    @Volatile private var failure: DownloadError? = null

    fun stop() {
        stop.set(true)
        fetcher.pause()
    }

    suspend fun run(): StreamDownload.Result = withContext(Dispatchers.IO) {
        tracks.flatMap { t -> t.segments.mapNotNull { it.key } }.firstOrNull { !it.supported }?.let { key ->
            return@withContext StreamDownload.Result.Failed(DownloadError.Disk("Protected with ${key.method} (DRM), which Dlora cannot save"))
        }
        workDir.mkdirs()
        val files = tracks.mapIndexed { i, t -> File(workDir, "track$i.${t.container}") }
        bytes.set(files.sumOf { it.length() })
        val threads = tracks.indices.map { i ->
            thread(isDaemon = true, name = "dlora-live-$i") {
                runCatching { record(i, files[i]) }.onFailure { if (failure == null) failure = DownloadError.Disk(it.message ?: "recording failed") }
                stop.set(true) // one track ending ends the recording, so video and audio stay the same length
            }
        }
        try {
            var last = bytes.get()
            var speed = 0L
            while (threads.any { it.isAlive }) {
                delay(1000)
                val b = bytes.get()
                speed = (b - last + speed) / 2
                last = b
                onProgress(b, seconds, speed)
            }
        } catch (e: CancellationException) {
            stop()
            throw e
        }
        if (files[0].length() == 0L) StreamDownload.Result.Failed(failure ?: DownloadError.Network("nothing was recorded"))
        else StreamDownload.Result.Finished(files)
    }

    private fun record(index: Int, out: File) {
        var track = tracks[index]
        val url = track.playlist ?: throw IOException("no playlist to follow")
        val seen = HashSet<String>()
        // Start where players start, a few segments back from the live edge.
        track.segments.dropLast(LIVE_EDGE).forEach { seen += key(it) }
        var refreshErrors = 0
        FileOutputStream(out, true).use { o ->
            // A recording that was interrupted (app killed) continues in the same file; its init segment is already there.
            // shortcut: an init segment that changes mid-stream (new EXT-X-MAP) is not written again; rare for live sources.
            if (out.length() == 0L) track.init?.let { o.write(fetcher.bytes(it)) }
            while (!stop.get()) {
                for (s in track.segments) {
                    if (stop.get()) break
                    if (!seen.add(key(s))) continue
                    // A segment that keeps failing is skipped: a short gap is better than losing the recording.
                    val data = (1..3).firstNotNullOfOrNull { runCatching { fetcher.bytes(s) }.getOrNull() } ?: continue
                    if (track.container == "mp4") Mp4Boxes.copyWithout(data, o, StreamDownload.SEGMENT_ONLY_BOXES) else o.write(data)
                    bytes.addAndGet(data.size.toLong())
                    if (index == 0) {
                        seconds += s.duration
                        if (maxSeconds != null && seconds >= maxSeconds) stop.set(true)
                    }
                }
                if (!track.live) break
                // New segments appear about once per segment length; ask again after half of it.
                val wait = ((track.segments.lastOrNull()?.duration ?: 4.0) * 500).toLong().coerceIn(500, 5_000)
                val end = System.currentTimeMillis() + wait
                while (!stop.get() && System.currentTimeMillis() < end) Thread.sleep(50)
                if (stop.get()) break
                track = try {
                    HlsParser.parseMedia(StreamDownload.text(client, url, headers).first, url, track.kind).also { refreshErrors = 0 }
                } catch (e: IOException) {
                    if (++refreshErrors > retryLimit.coerceAtLeast(3)) throw e
                    track.copy(segments = emptyList())
                }
            }
        }
    }

    private fun key(s: Segment) = "${s.url}@${s.offset}"

    companion object {
        const val LIVE_EDGE = 3
    }
}
