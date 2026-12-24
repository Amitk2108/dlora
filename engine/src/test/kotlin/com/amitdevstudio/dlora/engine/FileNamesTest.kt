package com.amitdevstudio.dlora.engine

import org.junit.Assert.assertEquals
import org.junit.Test

class FileNamesTest {
    @Test fun dispositionVariants() {
        assertEquals("a b.pdf", FileNames.fromContentDisposition("attachment; filename=\"a b.pdf\""))
        assertEquals("x.zip", FileNames.fromContentDisposition("inline; filename=x.zip"))
        assertEquals("€ rates.pdf", FileNames.fromContentDisposition("attachment; filename*=UTF-8''%E2%82%AC%20rates.pdf"))
        assertEquals(null, FileNames.fromContentDisposition("attachment"))
    }

    @Test fun urlAndMime() {
        assertEquals("song name.mp3", FileNames.detect("https://x.org/a/song%20name.mp3?token=1", null, null))
        assertEquals("watch.mp4", FileNames.detect("https://x.org/watch", null, "video/mp4; codecs=avc1"))
        assertEquals("download", FileNames.detect("https://x.org/", null, null))
    }

    /**
     * Servers send most files as "application/octet-stream". The real ending must stay: Android's URLUtil.guessFileName
     * turned "Archive.zip" into "Archive.bin" for these (owner's bug report, 12 Dec), and is no longer used.
     */
    @Test fun genericTypeKeepsTheRealEnding() {
        val generic = "application/octet-stream"
        assertEquals("Archive.zip", FileNames.detect("https://cdn.example.com/files/Archive.zip", null, generic))
        assertEquals("Game Setup.exe", FileNames.detect("https://host/get.php?id=7", "attachment; filename=\"Game Setup.exe\"", generic))
        assertEquals("backup 2026.7z", FileNames.detect("https://host/dl", "attachment; filename=\"fallback.7z\"; filename*=UTF-8''backup%202026.7z", generic))
        assertEquals("disk.img", FileNames.detect("https://host/disk.img?sig=abc", "attachment", generic))
        // No name anywhere: no made-up ".bin" either.
        assertEquals("dl", FileNames.detect("https://host/dl", null, generic))
        // A server script in the address is not the file's type.
        assertEquals("download.zip", FileNames.detect("https://host/download.php?id=5", null, "application/zip"))
        assertEquals("download", FileNames.detect("https://host/download.php?id=5", null, generic))
        assertEquals("Movie.mkv", FileNames.detect("https://host/get.aspx?f=1", "attachment; filename=\"Movie.mkv\"", generic))
    }

    @Test fun everyTypeTheSystemKnows() {
        FileNames.systemExtension = { if (it == "application/x-iso9660-image") "iso" else if (it == "application/octet-stream") "bin" else null }
        try {
            assertEquals("disc.iso", FileNames.detect("https://host/disc", null, "application/x-iso9660-image"))
            // Even when the phone's list says "bin" for the generic type.
            assertEquals("disc", FileNames.detect("https://host/disc", null, "application/octet-stream"))
        } finally {
            FileNames.systemExtension = { null }
        }
    }

    @Test fun typeFromFirstBytes() {
        fun head(vararg parts: Any): ByteArray {
            val out = java.io.ByteArrayOutputStream()
            parts.forEach { p -> when (p) { is String -> out.write(p.toByteArray(Charsets.ISO_8859_1)); is Int -> out.write(p); is ByteArray -> out.write(p) } }
            return out.toByteArray().copyOf(600)
        }
        val zipHeader = byteArrayOf(0x50, 0x4B, 0x03, 0x04) + ByteArray(26)
        assertEquals("zip", FileNames.extensionFromBytes(head(zipHeader, "docs/readme.txt")))
        assertEquals("apk", FileNames.extensionFromBytes(head(zipHeader, "AndroidManifest.xml")))
        assertEquals("epub", FileNames.extensionFromBytes(head(zipHeader, "mimetypeapplication/epub+zip")))
        assertEquals("rar", FileNames.extensionFromBytes(head("Rar!", 0x1A, 0x07, 0x01, 0x00)))
        assertEquals("7z", FileNames.extensionFromBytes(head(byteArrayOf(0x37, 0x7A, 0xBC.toByte(), 0xAF.toByte(), 0x27, 0x1C))))
        assertEquals("pdf", FileNames.extensionFromBytes(head("%PDF-1.7")))
        assertEquals("mp4", FileNames.extensionFromBytes(head(0, 0, 0, 0x20, "ftypisom")))
        assertEquals("mkv", FileNames.extensionFromBytes(head(byteArrayOf(0x1A, 0x45, 0xDF.toByte(), 0xA3.toByte()), "matroska")))
        assertEquals("exe", FileNames.extensionFromBytes(head("MZ", 0x90, 0)))
        assertEquals(null, FileNames.extensionFromBytes(head("just some text")))
        assertEquals(null, FileNames.extensionFromBytes(ByteArray(2)))
    }

    @Test fun sanitizeKeepsExtension() {
        assertEquals("a_b_c.txt", FileNames.sanitize("a/b:c.txt"))
        val long = FileNames.sanitize("x".repeat(300) + ".mkv")
        assertEquals(true, long.endsWith(".mkv") && long.toByteArray().size <= 200)
    }

    @Test fun piecesRoundTrip() {
        val s = "0:100:50,100:200:0"
        assertEquals(s, encodePieces(decodePieces(s)))
    }

    @Test fun encodedSlashInLinkKeepsOnlyTheFileName() {
        // archive.org links put a folder inside one path segment as %2F.
        assertEquals("big_buck_bunny_720p.mp4", FileNames.fromUrl("https://archive.org/download/BBB/Content%2Fbig_buck_bunny_720p.mp4"))
        assertEquals("a b.zip", FileNames.fromUrl("https://x.org/dir%5Ca%20b.zip?x=1"))
    }
}
