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
    /** Asks for the first byte only: enough to learn the name, size, type and whether ranges work. */
    suspend fun run(client: OkHttpClient, url: String, headers: Map<String, String> = emptyMap()): Result<ProbeResult> =
        withContext(Dispatchers.IO) {
            try {
                val b = Request.Builder().url(url).header("Range", "bytes=0-0")
                headers.forEach { (k, v) -> b.header(k, v) }
                client.newCall(b.build()).execute().use { r ->
                    if (r.code != 200 && r.code != 206) return@withContext Result.failure(IOException(HttpDownload.classify(r.code).message))
                    val mime = r.header("Content-Type")
                    val size = if (r.code == 206) HttpDownload.parseContentRangeTotal(r.header("Content-Range"))
                    else r.body.contentLength().takeIf { it >= 0 }
                    val finalUrl = r.request.url.toString()
                    Result.success(
                        ProbeResult(
                            fileName = FileNames.detect(finalUrl, r.header("Content-Disposition"), mime),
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
}
