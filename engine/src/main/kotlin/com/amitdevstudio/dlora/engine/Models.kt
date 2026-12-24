package com.amitdevstudio.dlora.engine

import java.io.File

/** What to download and how. [headers] carries Cookie, Referer, User-Agent and any custom header. */
data class DownloadSpec(
    val url: String,
    val dir: File,
    val fileName: String? = null,
    val headers: Map<String, String> = emptyMap(),
    val maxParts: Int = 8,
    val checksum: Checksum? = null,
    /** Failures in a row without any new byte before the download gives up; 0 means never. */
    val retryLimit: Int = 10,
    val retryDelayMs: Long = 1_000,
    /** Bytes per second for this download alone; 0 means no limit. */
    val speedLimit: Long = 0,
    /** Picks the folder once the name and type are known (per-category folders); null keeps [dir]. */
    val dirFor: ((name: String, mime: String?) -> File)? = null,
    /** Keep retrying even errors that normally stop a download (refused, not found...); storage errors still stop. */
    val alwaysRetry: Boolean = false,
    /** Reserves the full size on disk before downloading ("create empty file"); null skips it. */
    val preallocate: ((file: File, size: Long) -> Unit)? = null,
)

data class Checksum(val algorithm: String, val hex: String)

/** One byte range of the file: [start, end) with [received] bytes of it on disk. */
class Piece(val start: Long, var end: Long, var received: Long = 0) {
    val position get() = start + received
    val remaining get() = end - position
    val done get() = position >= end
}

/** Everything needed to carry on after a pause, a crash or a reboot. Credentials are never stored here. */
data class SavedState(
    val finalUrl: String,
    val fileName: String,
    val total: Long?,
    val resumable: Boolean,
    val pieces: String,
    val validator: String?,
    val mime: String?,
) {
    val received: Long get() = decodePieces(pieces).sumOf { it.received }
}

data class FileInfo(val dir: File, val fileName: String, val total: Long?, val resumable: Boolean, val mime: String?, val finalUrl: String)

sealed interface Outcome {
    data class Finished(val file: File) : Outcome
    data object Paused : Outcome
    data class Failed(val error: DownloadError) : Outcome
}

sealed class DownloadError(val message: String) {
    /** The server refuses the link now (401/403/404/410): it needs a fresh address. */
    class LinkExpired(val code: Int) : DownloadError("Link expired or refused (HTTP $code)")
    class Http(val code: Int) : DownloadError("Server error (HTTP $code)")
    class Network(detail: String) : DownloadError("Network error: $detail")
    class Disk(detail: String) : DownloadError("Storage error: $detail")
    data object NoSpace : DownloadError("Not enough free space")
    data object ChecksumMismatch : DownloadError("Checksum does not match")
    data object NotAFile : DownloadError("The server sent a web page instead of a file")
}

interface DownloadListener {
    fun onInfo(info: FileInfo) {}
    fun onProgress(received: Long, total: Long?, bytesPerSecond: Long, connections: Int) {}
    /** Called after the data on disk was flushed: [state] never claims bytes that are not on disk. */
    fun onCheckpoint(state: SavedState) {}
}

internal fun encodePieces(pieces: Collection<Piece>) =
    pieces.sortedBy { it.start }.joinToString(",") { "${it.start}:${it.end}:${it.received}" }

fun decodePieces(s: String): List<Piece> =
    if (s.isBlank()) emptyList()
    else s.split(',').map { p -> p.split(':').let { Piece(it[0].toLong(), it[1].toLong(), it[2].toLong()) } }
