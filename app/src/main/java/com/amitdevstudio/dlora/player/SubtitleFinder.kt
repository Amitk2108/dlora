package com.amitdevstudio.dlora.player

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.net.URLEncoder
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** One subtitle OpenSubtitles.com has for a video. [exact]: matched by the file's fingerprint, not only its name. */
data class SubtitleHit(val fileId: Long, val title: String, val release: String, val language: String, val downloads: Int, val exact: Boolean)

/**
 * "Find subtitles" for a downloaded video, through OpenSubtitles.com with the user's own free API key. Only when the
 * user asks: the file's name and its fingerprint (computed from its first and last 64 KB, see [hash]) go to
 * OpenSubtitles, nothing else; the subtitle is saved next to the video.
 */
class SubtitleFinder(private val client: OkHttpClient, private val apiKey: String, private val userAgent: String) {

    fun search(video: File, query: String, languages: String): List<SubtitleHit> {
        val params = buildList {
            hash(video)?.let { add("moviehash=$it") }
            if (query.isNotBlank()) add("query=" + enc(query.trim()))
            if (languages.isNotBlank()) add("languages=" + enc(languages.lowercase().split(',').map { it.trim() }.filter { it.isNotEmpty() }.sorted().joinToString(",")))
        }
        // Their API redirects (and counts twice) unless the parameters come in alphabetical order.
        val json = call(Request.Builder().url("$API/subtitles?" + params.sorted().joinToString("&")).get())
        return parse(json)
    }

    /** Downloads one subtitle next to [video] as "<video name>.<language>.<ext>"; returns the saved file. */
    fun save(hit: SubtitleHit, video: File): File {
        val body = JSONObject().put("file_id", hit.fileId).toString().toRequestBody("application/json".toMediaType())
        val answer = JSONObject(call(Request.Builder().url("$API/download").post(body)))
        val link = answer.optString("link").takeIf { it.startsWith("http") } ?: throw IOException(answer.optString("message", "no download link"))
        val ext = answer.optString("file_name").substringAfterLast('.', "srt").lowercase().takeIf { it in setOf("srt", "ass", "ssa", "vtt", "sub") } ?: "srt"
        val out = File(video.parentFile, video.nameWithoutExtension + "." + hit.language.ifBlank { "sub" } + "." + ext)
        client.newCall(Request.Builder().url(link).header("User-Agent", userAgent).build()).execute().use { r ->
            if (!r.isSuccessful) throw IOException("HTTP ${r.code}")
            out.outputStream().use { r.body.byteStream().copyTo(it) }
        }
        return out
    }

    private fun call(b: Request.Builder): String =
        client.newCall(b.header("Api-Key", apiKey).header("User-Agent", userAgent).header("Accept", "application/json").build()).execute().use { r ->
            val text = r.body.string()
            if (!r.isSuccessful) throw IOException(runCatching { JSONObject(text).optString("message") }.getOrNull()?.takeIf { it.isNotBlank() } ?: "HTTP ${r.code}")
            text
        }

    companion object {
        private const val API = "https://api.opensubtitles.com/api/v1"

        private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

        /** OpenSubtitles' answer to a search, newest-first as they send it; fingerprint matches first. */
        fun parse(json: String): List<SubtitleHit> {
            val data = JSONObject(json).optJSONArray("data") ?: return emptyList()
            return (0 until data.length()).mapNotNull { i ->
                val a = data.getJSONObject(i).optJSONObject("attributes") ?: return@mapNotNull null
                val file = a.optJSONArray("files")?.optJSONObject(0) ?: return@mapNotNull null
                val feature = a.optJSONObject("feature_details")
                SubtitleHit(
                    fileId = file.optLong("file_id").takeIf { it > 0 } ?: return@mapNotNull null,
                    title = feature?.optString("movie_name")?.takeIf { it.isNotBlank() } ?: feature?.optString("title").orEmpty(),
                    release = a.optString("release").ifBlank { file.optString("file_name") },
                    language = a.optString("language"),
                    downloads = a.optInt("download_count"),
                    exact = a.optBoolean("moviehash_match"),
                )
            }.sortedByDescending { it.exact }
        }

        /**
         * The OpenSubtitles fingerprint: the file size plus every 8-byte little-endian number in its first and last
         * 64 KB, as 16 hex digits. Null for files under 128 KB.
         */
        fun hash(file: File): String? {
            val size = file.length()
            if (size < 2 * CHUNK) return null
            var sum = size
            RandomAccessFile(file, "r").use { raf ->
                for (start in longArrayOf(0, size - CHUNK)) {
                    val buf = ByteArray(CHUNK.toInt())
                    raf.seek(start)
                    raf.readFully(buf)
                    val longs = ByteBuffer.wrap(buf).order(ByteOrder.LITTLE_ENDIAN).asLongBuffer()
                    while (longs.hasRemaining()) sum += longs.get()
                }
            }
            return "%016x".format(sum)
        }

        private const val CHUNK = 65536L
    }
}
