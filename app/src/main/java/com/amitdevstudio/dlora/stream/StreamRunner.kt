package com.amitdevstudio.dlora.stream

import android.content.Context
import android.media.MediaScannerConnection
import com.amitdevstudio.dlora.data.Settings
import com.amitdevstudio.dlora.data.db.Download
import com.amitdevstudio.dlora.data.db.Kind
import com.amitdevstudio.dlora.data.db.parseHeaders
import com.amitdevstudio.dlora.download.DownloadManager
import com.amitdevstudio.dlora.engine.DownloadError
import com.amitdevstudio.dlora.engine.FileNames
import com.amitdevstudio.dlora.engine.Outcome
import com.amitdevstudio.dlora.engine.stream.DashParser
import com.amitdevstudio.dlora.engine.stream.HlsParser
import com.amitdevstudio.dlora.engine.stream.LiveRecorder
import com.amitdevstudio.dlora.engine.stream.StreamDownload
import com.amitdevstudio.dlora.engine.stream.Track
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

/** What the user picked for a stream; stored in [Download.extra] as "key=value" lines. */
data class StreamChoice(
    val video: String? = null,
    val audio: String? = null,
    val subtitles: String? = null,
    val fromSec: Double? = null,
    val toSec: Double? = null,
    /** AES-128 key typed by the user (32 hex digits), when the playlist's key link no longer works. */
    val key: String? = null,
) {
    fun encode() = listOfNotNull(
        video?.let { "video=$it" }, audio?.let { "audio=$it" }, subtitles?.let { "subs=$it" },
        fromSec?.let { "from=$it" }, toSec?.let { "to=$it" }, key?.let { "key=$it" },
    ).joinToString("\n")

    companion object {
        fun decode(s: String?): StreamChoice {
            val m = s.orEmpty().lines().mapNotNull { l -> l.indexOf('=').takeIf { it > 0 }?.let { l.substring(0, it) to l.substring(it + 1) } }.toMap()
            return StreamChoice(m["video"], m["audio"], m["subs"], m["from"]?.toDoubleOrNull(), m["to"]?.toDoubleOrNull(), m["key"])
        }
    }
}

/**
 * Runs HLS and DASH downloads for the queue: fetches the playlist, downloads the chosen tracks segment by segment,
 * then joins them into one MP4 (or keeps the original container when Media3 cannot remux it).
 */
class StreamRunner(private val context: Context, private val manager: DownloadManager, private val settings: Settings) : DownloadManager.Runner {
    /** How to stop each running download: pause a normal one, end (and keep) a live recording. */
    private val running = ConcurrentHashMap<Long, () -> Unit>()

    override fun stop(id: Long) {
        running[id]?.invoke()
    }

    override suspend fun run(d: Download, reporter: DownloadManager.Reporter): Outcome {
        val headers = parseHeaders(d.headers)
        val client = manager.httpClient()
        val choice = StreamChoice.decode(d.extra)
        val tracks = try {
            buildTracks(d, choice, headers)
        } catch (e: IOException) {
            return Outcome.Failed(DownloadError.Network(e.message ?: "cannot read the playlist"))
        } catch (e: Exception) {
            return Outcome.Failed(DownloadError.Network("cannot read the playlist: ${e.message}"))
        }
        if (tracks.isEmpty() || tracks.all { it.segments.isEmpty() }) return Outcome.Failed(DownloadError.Network("the playlist has no segments"))
        if (tracks.first().live && d.kind == Kind.DASH) return Outcome.Failed(DownloadError.Network("live DASH streams are not supported yet"))

        val dir = File(d.dir).apply { mkdirs() }
        val base = d.fileName.ifBlank { "video.mp4" }.substringBeforeLast('.')
        // Many small segment files are much faster on phone storage than on an SD card.
        val work = if (settings.streamInternal) File(context.filesDir, "streams/${d.id}") else File(dir, ".$base.dlora")
        val key = choice.key?.let(::hexKey)
        val result = try {
            if (tracks.first().live) {
                // Live: record until the user stops it (Pause), the stream ends, or the chosen length is reached.
                val recorder = LiveRecorder(client, tracks, work, headers, choice.toSec, settings.retryLimit, manager.limiter, { bytes, _, speed ->
                    reporter.progress(bytes, null, speed, tracks.size)
                }, key)
                running[d.id] = recorder::stop
                recorder.run()
            } else {
                val engine = StreamDownload(client, tracks, work, headers, settings.streamParallel, settings.retryLimit,
                    settings.retryDelaySec * 1000L, manager.limiter, { done, total, bytes, speed ->
                        val estimate = if (done > 0) bytes * total / done else null
                        reporter.progress(bytes, estimate, speed, minOf(settings.streamParallel, total - done))
                    }, key)
                running[d.id] = engine::pause
                engine.run()
            }
        } finally {
            running.remove(d.id)
        }
        return when (result) {
            is StreamDownload.Result.Paused -> Outcome.Paused
            is StreamDownload.Result.Failed -> Outcome.Failed(result.error)
            is StreamDownload.Result.Finished -> finish(result.files, tracks, dir, base, work).also {
                if (it is Outcome.Finished) MediaScannerConnection.scanFile(context, arrayOf(it.file.path), null, null)
            }
        }
    }

    private suspend fun finish(files: List<File>, tracks: List<Track>, dir: File, base: String, work: File): Outcome {
        val video = files[0]
        val audio = tracks.indexOfFirst { it.kind == Track.AUDIO }.takeIf { it > 0 }?.let { files[it] }
        val subs = tracks.indexOfFirst { it.kind == Track.SUBTITLES }.takeIf { it >= 0 }?.let { files[it] }
        val wantMp4 = audio != null || (settings.convertTs && tracks[0].container == "ts")
        var result: File
        if (wantMp4) {
            val out = File(dir, FileNames.unique(dir, "$base.mp4"))
            val error = Muxer.toMp4(context, video, audio, out)
            if (error == null) result = out else {
                // Media3 could not remux (unusual codec): keep the joined files as they are.
                result = File(dir, FileNames.unique(dir, "$base.${tracks[0].container}"))
                video.renameTo(result)
                audio?.renameTo(File(dir, FileNames.unique(dir, "$base.audio.${tracks.first { it.kind == Track.AUDIO }.container}")))
            }
        } else {
            result = File(dir, FileNames.unique(dir, "$base.${tracks[0].container}"))
            if (!video.renameTo(result)) return Outcome.Failed(DownloadError.Disk("cannot move the video"))
        }
        subs?.renameTo(File(dir, FileNames.unique(dir, "$base.vtt")))
        work.deleteRecursively()
        return Outcome.Finished(result)
    }

    private fun buildTracks(d: Download, c: StreamChoice, headers: Map<String, String>): List<Track> {
        val client = manager.httpClient()
        val (text, url) = StreamDownload.text(client, d.url, headers)
        val tracks = mutableListOf<Track>()
        if (d.kind == Kind.DASH) {
            val manifest = DashParser.parse(text, url)
            val videoId = c.video ?: manifest.variants.firstOrNull { it.kind == Track.VIDEO }?.id
            val audioId = c.audio ?: manifest.variants.firstOrNull { it.kind == Track.AUDIO }?.id
            videoId?.let { tracks += DashParser.track(text, url, it).cut(c.fromSec, c.toSec) }
            audioId?.let { tracks += DashParser.track(text, url, it).cut(c.fromSec, c.toSec) }
            if (tracks.isEmpty()) error("no video or audio in the manifest")
            c.subtitles?.let { id -> runCatching { DashParser.track(text, url, id) }.getOrNull()?.takeIf { it.container == "vtt" }?.let { tracks += it } }
            return tracks
        }
        // HLS: a master playlist lists qualities; a media playlist is the stream itself.
        val mediaUrl: String
        var audioUrl: String? = c.audio
        var subsUrl: String? = c.subtitles
        if (HlsParser.isMaster(text)) {
            val master = HlsParser.parseMaster(text, url)
            val variant = master.variants.firstOrNull { it.url == c.video } ?: master.variants.first()
            mediaUrl = variant.url
            if (audioUrl == null) audioUrl = master.renditions.filter { it.type == "AUDIO" && it.groupId == variant.audioGroup && it.url != null }
                .let { list -> list.firstOrNull { it.isDefault } ?: list.firstOrNull() }?.url
            if (subsUrl == null && settings.subtitles) subsUrl = master.renditions.firstOrNull { it.type == "SUBTITLES" && it.groupId == variant.subtitleGroup && it.isDefault }?.url
            tracks += HlsParser.parseMedia(StreamDownload.text(client, mediaUrl, headers).first, mediaUrl)
        } else {
            tracks += HlsParser.parseMedia(text, url)
        }
        audioUrl?.let { tracks += HlsParser.parseMedia(StreamDownload.text(client, it, headers).first, it, Track.AUDIO) }
        subsUrl?.let { u -> runCatching { tracks += HlsParser.parseMedia(StreamDownload.text(client, u, headers).first, u, Track.SUBTITLES) } }
        // A live stream's time range is its recording length (see run), not a cut of the current window.
        return if (tracks.first().live) tracks else tracks.map { it.cut(c.fromSec, c.toSec) }
    }

    companion object {
        fun isStream(url: String, mime: String?): String? {
            val path = url.substringBefore('?').lowercase()
            val m = mime?.lowercase().orEmpty()
            return when {
                // HLS playlists may also end in .m3u (RFC 8216).
                path.endsWith(".m3u8") || path.endsWith(".m3u") || m.contains("mpegurl") -> Kind.HLS
                path.endsWith(".mpd") || m.contains("dash+xml") -> Kind.DASH
                else -> null
            }
        }
    }
}

private val genericNames = setOf("index", "master", "playlist", "manifest", "main", "video", "stream", "chunklist", "prog_index")

/** A file name for a stream: the link's own name unless it is a generic playlist name, always ending in .mp4. */
fun streamFileName(url: String, given: String?): String {
    val base = given?.substringBeforeLast('.')?.takeIf { it.isNotBlank() }
        ?: FileNames.fromUrl(url)?.substringBeforeLast('.')?.takeIf { it.lowercase() !in genericNames && it.isNotBlank() }
        ?: "video-" + java.text.SimpleDateFormat("yyyyMMdd-HHmmss", java.util.Locale.US).format(java.util.Date())
    return FileNames.sanitize("$base.mp4")
}

/** "0x00ff…" or "00ff…" (32 hex digits) to the 16 key bytes; null if it is not a valid AES-128 key. */
fun hexKey(text: String): ByteArray? {
    val hex = text.trim().removePrefix("0x").removePrefix("0X")
    if (hex.length != 32 || hex.any { it.digitToIntOrNull(16) == null }) return null
    return ByteArray(16) { hex.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
}
