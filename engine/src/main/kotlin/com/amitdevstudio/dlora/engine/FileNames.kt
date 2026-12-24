package com.amitdevstudio.dlora.engine

import java.io.File
import java.net.URLDecoder

object FileNames {
    private val extByMime = mapOf(
        "video/mp4" to "mp4", "video/webm" to "webm", "video/x-matroska" to "mkv", "video/quicktime" to "mov",
        "video/mp2t" to "ts", "video/x-msvideo" to "avi", "video/3gpp" to "3gp", "audio/mpeg" to "mp3",
        "audio/mp4" to "m4a", "audio/aac" to "aac", "audio/ogg" to "ogg", "audio/opus" to "opus", "audio/flac" to "flac",
        "audio/wav" to "wav", "image/jpeg" to "jpg", "image/png" to "png", "image/gif" to "gif", "image/webp" to "webp",
        "application/pdf" to "pdf", "application/zip" to "zip", "application/x-7z-compressed" to "7z",
        "application/vnd.rar" to "rar", "application/x-rar-compressed" to "rar", "application/gzip" to "gz",
        "application/vnd.android.package-archive" to "apk", "application/x-bittorrent" to "torrent",
        "application/epub+zip" to "epub", "text/plain" to "txt", "application/json" to "json",
        "application/x-mpegurl" to "m3u8", "application/vnd.apple.mpegurl" to "m3u8", "application/dash+xml" to "mpd",
    )

    private val scriptEndings = setOf("php", "asp", "aspx", "jsp", "jspx", "cgi", "do", "action", "ashx")

    /** Types that say nothing about the file ("some bytes"): they never give it an ending (no made-up ".bin"). */
    private val genericTypes = setOf(
        "application/octet-stream", "binary/octet-stream", "application/binary", "application/unknown", "application/download",
        "application/force-download", "application/x-download", "application/x-msdownload-unknown",
    )

    /** Every other type the phone knows (Android's own list), plugged in by the app; the engine alone knows the list above. */
    @Volatile var systemExtension: (String) -> String? = { null }

    fun extensionFor(mime: String?): String? {
        val type = mime?.substringBefore(';')?.trim()?.lowercase()?.takeIf { it.isNotEmpty() && it !in genericTypes } ?: return null
        return extByMime[type] ?: runCatching { systemExtension(type) }.getOrNull()?.takeIf { it.isNotBlank() && it != "bin" }
    }

    /**
     * The ending a file's first bytes show (its "magic number"), for a finished file that still has none: a server that
     * gave neither a name nor a useful type. Null when unknown. [head] should hold the first 512 bytes or more.
     */
    fun extensionFromBytes(head: ByteArray): String? {
        fun at(offset: Int, vararg sig: Int) = head.size >= offset + sig.size && sig.indices.all { head[offset + it].toInt() and 0xFF == sig[it] }
        fun text(offset: Int, s: String) = at(offset, *s.map { it.code }.toIntArray())
        return when {
            at(0, 0x50, 0x4B, 0x03, 0x04) -> when {
                // A zip's first entry tells what kind of zip it is.
                text(30, "mimetypeapplication/epub+zip") -> "epub"
                listOf("AndroidManifest.xml", "classes.dex", "resources.arsc").any { text(30, it) } -> "apk"
                else -> "zip"
            }
            text(0, "Rar!") -> "rar"
            at(0, 0x37, 0x7A, 0xBC, 0xAF, 0x27, 0x1C) -> "7z"
            at(0, 0x1F, 0x8B) -> "gz"
            text(0, "BZh") -> "bz2"
            at(0, 0xFD) && text(1, "7zXZ") -> "xz"
            text(257, "ustar") -> "tar"
            text(0, "%PDF") -> "pdf"
            at(0, 0x89) && text(1, "PNG") -> "png"
            at(0, 0xFF, 0xD8, 0xFF) -> "jpg"
            text(0, "GIF8") -> "gif"
            text(0, "RIFF") && text(8, "WEBP") -> "webp"
            text(0, "RIFF") && text(8, "WAVE") -> "wav"
            text(0, "RIFF") && text(8, "AVI ") -> "avi"
            text(4, "ftyp") -> if (text(8, "M4A") || text(8, "M4B")) "m4a" else if (text(8, "qt")) "mov" else if (text(8, "3gp")) "3gp" else "mp4"
            at(0, 0x1A, 0x45, 0xDF, 0xA3) -> if (head.copyOfRange(0, minOf(head.size, 64)).decodeToString().contains("webm")) "webm" else "mkv"
            text(0, "ID3") || at(0, 0xFF, 0xFB) || at(0, 0xFF, 0xF3) || at(0, 0xFF, 0xF2) -> "mp3"
            text(0, "OggS") -> "ogg"
            text(0, "fLaC") -> "flac"
            text(0, "MZ") -> "exe"
            text(0, "d8:announce") || text(0, "d4:info") -> "torrent"
            text(0, "#EXTM3U") -> "m3u8"
            text(0, "SQLite format 3") -> "db"
            else -> null
        }
    }

    /** Picks a name: Content-Disposition first, then the URL path, then "download"; adds an extension from the MIME type. */
    fun detect(url: String, contentDisposition: String?, mime: String?): String {
        val raw = fromContentDisposition(contentDisposition) ?: fromUrl(url)?.let { fromAddress ->
            // "download.php" names the server's script, not the file it sends: the type (or the first bytes) decides.
            if (fromAddress.substringAfterLast('.', "").lowercase() in scriptEndings) fromAddress.substringBeforeLast('.') else fromAddress
        } ?: "download"
        var name = sanitize(raw)
        if (!name.contains('.')) extensionFor(mime)?.let { name = "$name.$it" }
        return name
    }

    fun fromContentDisposition(header: String?): String? {
        if (header.isNullOrBlank()) return null
        // RFC 6266: filename* (RFC 5987, with a charset) wins over filename.
        Regex("""filename\*\s*=\s*([^']*)'[^']*'([^;]+)""", RegexOption.IGNORE_CASE).find(header)?.let { m ->
            val charset = m.groupValues[1].ifBlank { "UTF-8" }
            return runCatching { URLDecoder.decode(m.groupValues[2].trim().replace("+", "%2B"), charset) }.getOrNull()
                ?.takeIf { it.isNotBlank() }
        }
        Regex("""filename\s*=\s*("([^"]*)"|[^;]+)""", RegexOption.IGNORE_CASE).find(header)?.let { m ->
            val v = (m.groups[2]?.value ?: m.groupValues[1]).trim()
            // Servers often send raw UTF-8 bytes that HTTP reads as Latin-1; undo that when it decodes cleanly.
            val fixed = runCatching {
                val bytes = v.toByteArray(Charsets.ISO_8859_1)
                String(bytes, Charsets.UTF_8).takeIf { !it.contains('�') }
            }.getOrNull() ?: v
            return fixed.takeIf { it.isNotBlank() }
        }
        return null
    }

    fun fromUrl(url: String): String? {
        val path = url.substringBefore('#').substringBefore('?').substringAfter("://").substringAfter('/', "")
        val last = path.substringAfterLast('/')
        if (last.isBlank()) return null
        val decoded = runCatching { URLDecoder.decode(last.replace("+", "%2B"), "UTF-8") }.getOrDefault(last)
        // An encoded slash (%2F, %5C) is a folder inside the segment (archive.org): keep only the file's own name.
        return decoded.substringAfterLast('/').substringAfterLast('\\').ifBlank { null }
    }

    fun sanitize(name: String): String {
        var s = name.replace(Regex("""[\\/:*?"<>|\x00-\x1f]"""), "_").trim().trim('.', ' ')
        if (s.isEmpty()) s = "download"
        // Most Android file systems cap a name at 255 bytes; keep the extension when shortening.
        while (s.toByteArray().size > 200) {
            val ext = s.substringAfterLast('.', "").takeIf { it.length in 1..8 }
            val base = if (ext != null) s.dropLast(ext.length + 1) else s
            s = base.dropLast(1) + (ext?.let { ".$it" } ?: "")
        }
        return s
    }

    /** "name.ext", or "name (1).ext", "name (2).ext"... whichever is free, also counting unfinished ".part" files. */
    fun unique(dir: File, name: String): String {
        fun taken(n: String) = File(dir, n).exists() || File(dir, "$n$PART").exists()
        if (!taken(name)) return name
        val dot = name.lastIndexOf('.').takeIf { it > 0 }
        val base = dot?.let { name.substring(0, it) } ?: name
        val ext = dot?.let { name.substring(it) } ?: ""
        var i = 1
        while (taken("$base ($i)$ext")) i++
        return "$base ($i)$ext"
    }

    const val PART = ".part"
}
