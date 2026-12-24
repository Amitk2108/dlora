package com.amitdevstudio.dlora.engine.stream

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** Reads HLS (.m3u8) playlists: master playlists list qualities, media playlists list segments. */
object HlsParser {
    data class Master(val variants: List<Variant>, val renditions: List<Rendition>)

    fun isMaster(text: String) = text.contains("#EXT-X-STREAM-INF")

    fun parseMaster(text: String, baseUrl: String): Master {
        val variants = mutableListOf<Variant>()
        val renditions = mutableListOf<Rendition>()
        val lines = text.lines().map { it.trim() }
        var i = 0
        while (i < lines.size) {
            val line = lines[i]
            when {
                line.startsWith("#EXT-X-STREAM-INF:") -> {
                    val a = attributes(line.substringAfter(':'))
                    val uri = lines.drop(i + 1).firstOrNull { it.isNotEmpty() && !it.startsWith("#") }
                    if (uri != null) {
                        val res = a["RESOLUTION"]?.split('x')
                        variants += Variant(
                            url = resolve(baseUrl, uri),
                            bandwidth = (a["AVERAGE-BANDWIDTH"] ?: a["BANDWIDTH"])?.toLongOrNull() ?: 0,
                            width = res?.getOrNull(0)?.toIntOrNull(),
                            height = res?.getOrNull(1)?.toIntOrNull(),
                            codecs = a["CODECS"],
                            audioGroup = a["AUDIO"],
                            subtitleGroup = a["SUBTITLES"],
                        )
                    }
                }
                line.startsWith("#EXT-X-MEDIA:") -> {
                    val a = attributes(line.substringAfter(':'))
                    renditions += Rendition(
                        type = a["TYPE"] ?: "",
                        groupId = a["GROUP-ID"] ?: "",
                        name = a["NAME"] ?: a["LANGUAGE"] ?: "",
                        language = a["LANGUAGE"],
                        url = a["URI"]?.let { resolve(baseUrl, it) },
                        isDefault = a["DEFAULT"].equals("YES", true),
                    )
                }
            }
            i++
        }
        return Master(variants.sortedByDescending { it.bandwidth }, renditions)
    }

    /** Segments of a media playlist, with keys, byte ranges and the init section (fMP4) resolved. */
    fun parseMedia(text: String, baseUrl: String, kind: String = Track.VIDEO): Track {
        var sequence = 0L
        var duration = 0.0
        var key: Key? = null
        var init: Segment? = null
        var range: Pair<Long, Long?>? = null
        var nextOffset = 0L
        var lastUrl: String? = null
        var ended = false
        val segments = mutableListOf<Segment>()
        for (raw in text.lines()) {
            val line = raw.trim()
            when {
                line.startsWith("#EXT-X-MEDIA-SEQUENCE:") -> sequence = line.substringAfter(':').trim().toLongOrNull() ?: 0
                line.startsWith("#EXTINF:") -> duration = line.substringAfter(':').substringBefore(',').trim().toDoubleOrNull() ?: 0.0
                line.startsWith("#EXT-X-KEY:") -> {
                    val a = attributes(line.substringAfter(':'))
                    val method = a["METHOD"] ?: "NONE"
                    key = if (method.equals("NONE", true)) null
                    else Key(method, a["URI"]?.let { resolve(baseUrl, it) }, a["IV"]?.let(::hexToBytes))
                }
                line.startsWith("#EXT-X-MAP:") -> {
                    val a = attributes(line.substringAfter(':'))
                    val br = a["BYTERANGE"]?.let(::byteRange)
                    init = Segment(resolve(baseUrl, a["URI"] ?: ""), offset = br?.second ?: br?.let { 0L }, length = br?.first)
                }
                line.startsWith("#EXT-X-BYTERANGE:") -> {
                    val (len, off) = byteRange(line.substringAfter(':'))
                    range = len to off
                }
                line.startsWith("#EXT-X-ENDLIST") -> ended = true
                line.isNotEmpty() && !line.startsWith("#") -> {
                    val url = resolve(baseUrl, line)
                    val r = range
                    val seg = if (r != null) {
                        // A byte range without an offset continues right after the previous one of the same file.
                        val off = r.second ?: if (url == lastUrl) nextOffset else 0L
                        nextOffset = off + r.first
                        Segment(url, duration, off, r.first, key, sequence)
                    } else Segment(url, duration, null, null, key, sequence)
                    lastUrl = url
                    segments += seg
                    sequence++
                    duration = 0.0
                    range = null
                }
            }
        }
        val container = when {
            kind == Track.SUBTITLES -> "vtt"
            init != null || segments.firstOrNull()?.url?.substringBefore('?')?.let { it.endsWith(".m4s") || it.endsWith(".mp4") } == true -> "mp4"
            segments.firstOrNull()?.url?.substringBefore('?')?.endsWith(".aac") == true -> "aac"
            else -> "ts"
        }
        return Track(kind, init, segments, container, live = !ended, playlist = baseUrl)
    }

    /** Parses `KEY=value,KEY="quoted, value"` attribute lists. */
    fun attributes(s: String): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        Regex("""([A-Z0-9-]+)=("[^"]*"|[^,]*)""").findAll(s).forEach { m ->
            out[m.groupValues[1]] = m.groupValues[2].trim('"')
        }
        return out
    }

    private fun byteRange(s: String): Pair<Long, Long?> {
        val parts = s.trim().split('@')
        return parts[0].toLong() to parts.getOrNull(1)?.toLongOrNull()
    }

    private fun hexToBytes(s: String): ByteArray {
        val hex = s.removePrefix("0x").removePrefix("0X").padStart(32, '0')
        return ByteArray(16) { hex.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
    }

    fun resolve(base: String, ref: String): String =
        base.toHttpUrlOrNull()?.resolve(ref)?.toString() ?: ref
}
