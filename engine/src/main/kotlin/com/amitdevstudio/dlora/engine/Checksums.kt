package com.amitdevstudio.dlora.engine

import java.io.File
import java.security.MessageDigest

object Checksums {
    val algorithms = listOf("MD5", "SHA-1", "SHA-256", "SHA-512")

    fun hex(file: File, algorithm: String): String {
        val md = MessageDigest.getInstance(algorithm)
        file.inputStream().use { input ->
            val buf = ByteArray(256 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    fun matches(file: File, checksum: Checksum) = hex(file, checksum.algorithm).equals(checksum.hex.trim(), ignoreCase = true)
}
