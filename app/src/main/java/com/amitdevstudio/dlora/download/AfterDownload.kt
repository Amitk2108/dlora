package com.amitdevstudio.dlora.download

import android.content.Context
import android.os.Build
import android.provider.Settings as AndroidSettings
import com.amitdevstudio.dlora.data.Settings
import java.io.File
import java.io.IOException
import java.util.zip.ZipInputStream

/** Optional steps after a file finishes. */
object AfterDownload {
    private val archives = listOf(".zip", ".7z", ".tar", ".tar.gz", ".tgz", ".tar.xz", ".txz", ".tar.bz2", ".tbz2")

    fun isArchive(f: File) = archives.any { f.name.lowercase().endsWith(it) }

    /** Unpacks any supported archive next to it, into a folder named after it. */
    fun extract(f: File): File {
        val n = f.name.lowercase()
        return when {
            n.endsWith(".zip") -> unzip(f)
            n.endsWith(".7z") -> into(f) { root -> sevenZip(f, root) }
            else -> into(f) { root ->
                val raw = f.inputStream().buffered()
                val stream = when {
                    n.endsWith(".gz") || n.endsWith(".tgz") -> org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream(raw)
                    n.endsWith(".xz") || n.endsWith(".txz") -> org.tukaani.xz.XZInputStream(raw)
                    n.endsWith(".bz2") || n.endsWith(".tbz2") -> org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream(raw)
                    else -> raw
                }
                org.apache.commons.compress.archivers.tar.TarArchiveInputStream(stream).use { tar ->
                    while (true) {
                        val e = tar.nextEntry ?: break
                        val out = safe(root, e.name)
                        if (e.isDirectory) out.mkdirs() else if (e.isFile) {
                            out.parentFile?.mkdirs()
                            out.outputStream().use { tar.copyTo(it) }
                        }
                    }
                }
            }
        }
    }

    private fun sevenZip(f: File, root: File) {
        org.apache.commons.compress.archivers.sevenz.SevenZFile.builder().setFile(f).get().use { z ->
            while (true) {
                val e = z.nextEntry ?: break
                val out = safe(root, e.name)
                if (e.isDirectory) out.mkdirs() else {
                    out.parentFile?.mkdirs()
                    out.outputStream().use { o ->
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            val r = z.read(buf)
                            if (r < 0) break
                            o.write(buf, 0, r)
                        }
                    }
                }
            }
        }
    }

    private fun into(archive: File, block: (File) -> Unit): File {
        val base = archive.name.replace(Regex("""(?i)(\.tar)?\.(zip|7z|tar|gz|tgz|xz|txz|bz2|tbz2)$"""), "")
        var dir = File(archive.parentFile, base)
        var i = 1
        while (dir.exists()) dir = File(archive.parentFile, "$base (${i++})")
        dir.mkdirs()
        try {
            block(dir)
        } catch (e: Exception) {
            dir.deleteRecursively()
            throw e
        }
        return dir
    }

    /** An archive entry may not climb out of the target folder ("zip slip"). */
    private fun safe(root: File, name: String): File {
        val out = File(root, name)
        if (!out.canonicalPath.startsWith(root.canonicalPath + File.separator)) throw IOException("unsafe path in archive: $name")
        return out
    }

    /** Extracts a ZIP next to it, into a folder named after the archive; refuses entries that escape that folder. */
    fun unzip(zip: File): File {
        val target = File(zip.parentFile, zip.nameWithoutExtension).let { base ->
            var dir = base
            var i = 1
            while (dir.exists()) dir = File(base.path + " (${i++})")
            dir
        }
        val root = target.canonicalPath + File.separator
        ZipInputStream(zip.inputStream().buffered()).use { z ->
            while (true) {
                val e = z.nextEntry ?: break
                val out = File(target, e.name)
                if (!out.canonicalPath.startsWith(root)) throw IOException("unsafe path in zip: ${e.name}")
                if (e.isDirectory) out.mkdirs() else {
                    out.parentFile?.mkdirs()
                    out.outputStream().use { z.copyTo(it) }
                }
            }
        }
        return target
    }
}

/**
 * Notices when Android killed Dlora in the middle of downloading (not a reboot), so the main screen can show
 * a one-time card with the phone maker's steps. Nothing is shown on first run.
 */
object KillWatch {
    /** Every start: a new install time means Dlora was updated, so an alarm raised by that restart is cleared. */
    fun onStart(context: Context, settings: Settings) {
        val prefs = context.getSharedPreferences("state", Context.MODE_PRIVATE)
        val installed = installTime(context)
        if (prefs.getLong("installed_at", -1L) != installed) {
            settings.set(Settings.K.KILL_DETECTED, false)
            prefs.edit().putLong("installed_at", installed).apply()
        }
    }

    fun onStartWithRunning(context: Context, settings: Settings) {
        val prefs = context.getSharedPreferences("state", Context.MODE_PRIVATE)
        val boot = bootCount(context)
        val lastBoot = prefs.getInt("boot_count", -1)
        val installed = installTime(context)
        val lastInstalled = prefs.getLong("installed_at", -1L)
        prefs.edit().putInt("boot_count", boot).putLong("installed_at", installed).apply()
        // Updating Dlora also ends the process: that is not the phone killing it (and clears an alarm an update raised).
        if (installed != lastInstalled) {
            settings.set(Settings.K.KILL_DETECTED, false)
            return
        }
        // Same boot and downloads were still marked running: the process was killed, not restarted by a reboot.
        if (lastBoot == boot && !settings.killHelpDismissed) settings.set(Settings.K.KILL_DETECTED, true)
    }

    fun rememberBoot(context: Context) {
        context.getSharedPreferences("state", Context.MODE_PRIVATE).edit().putInt("boot_count", bootCount(context))
            .putLong("installed_at", installTime(context)).apply()
    }

    private fun installTime(context: Context) =
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime }.getOrDefault(0L)

    private fun bootCount(context: Context) =
        if (Build.VERSION.SDK_INT >= 24) AndroidSettings.Global.getInt(context.contentResolver, AndroidSettings.Global.BOOT_COUNT, 0) else 0

    /** dontkillmyapp.com has a page per maker with the exact steps. */
    fun helpUrl() = "https://dontkillmyapp.com/" + Build.MANUFACTURER.lowercase().replace(" ", "-")
}
