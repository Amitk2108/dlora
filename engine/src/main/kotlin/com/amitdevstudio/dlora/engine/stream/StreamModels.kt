package com.amitdevstudio.dlora.engine.stream

/** One file piece of a stream: a URL, optionally only [length] bytes from [offset] (HLS byte ranges, DASH mediaRange). */
data class Segment(
    val url: String,
    val duration: Double = 0.0,
    val offset: Long? = null,
    val length: Long? = null,
    val key: Key? = null,
    /** Media sequence number: the IV when an AES-128 key gives none. */
    val sequence: Long = 0,
)

/** AES-128 key of HLS. [iv] is 16 bytes or null (then the segment sequence number is used). */
data class Key(val method: String, val url: String?, val iv: ByteArray?) {
    val supported get() = method.equals("NONE", true) || method.equals("AES-128", true)
    override fun equals(other: Any?) = other is Key && method == other.method && url == other.url && iv.contentEquals(other.iv)
    override fun hashCode() = 31 * method.hashCode() + (url?.hashCode() ?: 0)
}

/** Everything needed to download one track (video, audio or subtitles) into one file. */
data class Track(
    val kind: String,
    val init: Segment? = null,
    val segments: List<Segment>,
    /** "ts", "mp4" (fMP4/CMAF), "aac", "vtt"... the joined file's extension. */
    val container: String,
    val live: Boolean = false,
    /** HLS: the media playlist this came from, re-read while recording a live stream. */
    val playlist: String? = null,
) {
    val duration get() = segments.sumOf { it.duration }

    /** Keeps only the segments between [fromSec] and [toSec] (partial download of a long video). */
    fun cut(fromSec: Double?, toSec: Double?): Track {
        if (fromSec == null && toSec == null) return this
        var t = 0.0
        val kept = segments.filter { s ->
            val start = t
            t += s.duration
            (fromSec == null || t > fromSec) && (toSec == null || start < toSec)
        }
        return copy(segments = kept)
    }

    companion object {
        const val VIDEO = "video"
        const val AUDIO = "audio"
        const val SUBTITLES = "subtitles"
    }
}

/** A quality the user can pick: in HLS a variant stream, in DASH a representation. */
data class Variant(
    val url: String,
    val bandwidth: Long,
    val width: Int? = null,
    val height: Int? = null,
    val codecs: String? = null,
    val audioGroup: String? = null,
    val subtitleGroup: String? = null,
    /** DASH only: the representation id, to pick it again from the manifest. */
    val id: String? = null,
    val kind: String = Track.VIDEO,
    val language: String? = null,
    val name: String? = null,
) {
    val label: String
        get() = buildString {
            if (height != null) append("${height}p") else if (name != null) append(name) else append(kind)
            if (bandwidth > 0) append(" · ${bandwidth / 1000} kbps")
            language?.let { append(" · $it") }
        }

    /** Rough file size for a stream of [seconds]. */
    fun estimatedBytes(seconds: Double) = if (bandwidth > 0) (bandwidth / 8.0 * seconds).toLong() else null
}

/** Alternative audio or subtitle renditions of an HLS master playlist. */
data class Rendition(val type: String, val groupId: String, val name: String, val language: String?, val url: String?, val isDefault: Boolean)
