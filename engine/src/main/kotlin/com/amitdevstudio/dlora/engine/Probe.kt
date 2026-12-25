package com.amitdevstudio.dlora.engine

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

/** What the add screen shows before a download starts. */
data class ProbeResult(
    val fileName: String,
    val size: Long?,
    val mime: String?,
    val resumable: Boolean,
    val finalUrl: String,
    val isWebPage: Boolean,
)

object Probe {
    /**
     * Asks for the first bytes only: enough to learn the name, size, type and whether ranges work, and, when the name
     * has no ending (a link like "/download?id=42" sent as application/octet-stream), what the file is by its
     * first bytes.
     */
    suspend fun run(client: OkHttpClient, url: String, headers: Map<String, String> = emptyMap()): Result<ProbeResult> =
        withContext(Dispatchers.IO) {
            try {
                val b = Request.Builder().url(url).header("Range", "bytes=0-${HEAD_BYTES - 1}")
                headers.forEach { (k, v) -> b.header(k, v) }
                client.newCall(b.build()).execute().use { r ->
                    if (r.code != 200 && r.code != 206) return@withContext Result.failure(IOException(HttpDownload.classify(r.code).message))
                    val mime = r.header("Content-Type")
                    val size = if (r.code == 206) HttpDownload.parseContentRangeTotal(r.header("Content-Range"))
                    else r.body.contentLength().takeIf { it >= 0 }
                    val finalUrl = r.request.url.toString()
                    val detected = FileNames.detect(finalUrl, r.header("Content-Disposition"), mime)
                    val fileName = if (detected.substringAfterLast('.', "").isNotEmpty() || mime?.startsWith("text/html", true) == true) detected
                    else FileNames.extensionFromBytes(head(r.body.byteStream()))?.let { "$detected.$it" } ?: detected
                    Result.success(
                        ProbeResult(
                            fileName = fileName,
                            size = size,
                            mime = mime,
                            resumable = r.code == 206,
                            finalUrl = finalUrl,
                            isWebPage = mime?.startsWith("text/html", true) == true,
                        ),
                    )
                }
            } catch (e: IOException) {
                Result.failure(e)
            } catch (e: IllegalArgumentException) {
                Result.failure(IOException("Not a valid link"))
            }
        }

    /** Bytes read to recognise a file without an ending (tar's mark sits at byte 257). */
    private const val HEAD_BYTES = 512

    /** Up to [HEAD_BYTES] from the start of the body (a server without ranges sends the whole file: the rest is left). */
    private fun head(input: java.io.InputStream): ByteArray {
        val buf = ByteArray(HEAD_BYTES)
        var n = 0
        while (n < buf.size) {
            val r = input.read(buf, n, buf.size - n)
            if (r < 0) break
            n += r
        }
        return buf.copyOf(n)
    }
}
