package com.amitdevstudio.dlora.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** One row of the download list. [pieces]/[validator] hold the engine's resume state; credentials are not stored. */
@Entity(tableName = "downloads", indices = [Index("status"), Index("position")])
data class Download(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val url: String,
    val finalUrl: String? = null,
    val fileName: String = "",
    val dir: String,
    val kind: String = Kind.HTTP,
    val status: Int = Status.QUEUED,
    val total: Long? = null,
    val received: Long = 0,
    val resumable: Boolean = false,
    val pieces: String = "",
    val validator: String? = null,
    val mime: String? = null,
    val error: String? = null,
    /** Extra request headers as "Name: value" lines (Cookie, Referer, User-Agent...). */
    val headers: String = "",
    val maxParts: Int = 0,
    val speedLimit: Long = 0,
    /** "SHA-256:abcd..." to check after download, or null. */
    val checksum: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val finishedAt: Long? = null,
    val position: Long = System.currentTimeMillis(),
    /** Start only when the scheduler window opens. */
    val scheduled: Boolean = false,
    /** Kind-specific data: stream variant, torrent info hash, selected files... */
    val extra: String? = null,
    /** Page the link came from, for "refresh link". */
    val referer: String? = null,
    /** 0 = the main queue; otherwise one of the user's extra queues (see Queues). */
    @ColumnInfo(defaultValue = "0") val queue: Int = 0,
) {
    val isActive get() = status == Status.RUNNING || status == Status.QUEUED || status == Status.WAITING
    val progress get() = total?.takeIf { it > 0 }?.let { (received.toFloat() / it).coerceIn(0f, 1f) }
}

object Status {
    const val QUEUED = 0
    const val RUNNING = 1
    const val PAUSED = 2
    const val DONE = 3
    const val FAILED = 4
    /** Waiting for Wi-Fi, the scheduler window or a retry. */
    const val WAITING = 5
}

object Kind {
    const val HTTP = "http"
    const val HLS = "hls"
    const val DASH = "dash"
    const val TORRENT = "torrent"
    const val FTP = "ftp"
}

fun parseHeaders(s: String): Map<String, String> = s.lines().mapNotNull { line ->
    val i = line.indexOf(':')
    if (i <= 0) null else line.substring(0, i).trim() to line.substring(i + 1).trim()
}.toMap()

fun formatHeaders(m: Map<String, String>) = m.entries.joinToString("\n") { "${it.key}: ${it.value}" }
