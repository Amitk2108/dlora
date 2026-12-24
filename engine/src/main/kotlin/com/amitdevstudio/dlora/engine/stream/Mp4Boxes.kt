package com.amitdevstudio.dlora.engine.stream

import java.io.DataInputStream
import java.io.EOFException
import java.io.File
import java.io.InputStream
import java.io.OutputStream

/** Walks the top-level boxes of an MP4 file. */
object Mp4Boxes {
    /** Copies [file] to [out] leaving out top-level boxes whose type is in [skip]. Data after a malformed box is copied as is. */
    fun copyWithout(file: File, out: OutputStream, skip: Set<String>) = copyWithout(file.inputStream(), file.length(), out, skip)

    fun copyWithout(bytes: ByteArray, out: OutputStream, skip: Set<String>) = copyWithout(bytes.inputStream(), bytes.size.toLong(), out, skip)

    private fun copyWithout(stream: InputStream, length: Long, out: OutputStream, skip: Set<String>) {
        DataInputStream(stream.buffered(1 shl 16)).use { input ->
            var remaining = length
            val header = ByteArray(8)
            while (remaining >= 8) {
                input.readFully(header)
                var size = ((header[0].toLong() and 0xff) shl 24) or ((header[1].toLong() and 0xff) shl 16) or
                    ((header[2].toLong() and 0xff) shl 8) or (header[3].toLong() and 0xff)
                val type = String(header, 4, 4, Charsets.ISO_8859_1)
                var headerLen = 8L
                var large: ByteArray? = null
                if (size == 1L) {
                    large = ByteArray(8).also { input.readFully(it) }
                    size = large.fold(0L) { acc, b -> (acc shl 8) or (b.toLong() and 0xff) }
                    headerLen = 16
                } else if (size == 0L) size = remaining
                if (size < headerLen || size > remaining) {
                    // Not a box layout we understand: keep the rest untouched.
                    out.write(header)
                    large?.let { out.write(it) }
                    input.copyTo(out)
                    return
                }
                val body = size - headerLen
                if (type in skip) {
                    var left = body
                    while (left > 0) {
                        val n = input.skip(left)
                        if (n <= 0) throw EOFException()
                        left -= n
                    }
                } else {
                    out.write(header)
                    large?.let { out.write(it) }
                    copyExactly(input, out, body)
                }
                remaining -= size
            }
            input.copyTo(out)
        }
    }

    private fun copyExactly(input: DataInputStream, out: OutputStream, count: Long) {
        val buf = ByteArray(64 * 1024)
        var left = count
        while (left > 0) {
            val n = input.read(buf, 0, minOf(buf.size.toLong(), left).toInt())
            if (n < 0) throw EOFException()
            out.write(buf, 0, n)
            left -= n
        }
    }
}
