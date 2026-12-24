package com.amitdevstudio.dlora.util

import com.amitdevstudio.dlora.engine.FileNames
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * File-name templates from the settings, e.g. "{site}_{name}_{date}". The extension is always kept, so
 * "{name}" and "{ext}" never need to be written as "{name}.{ext}" (writing it is fine too).
 * Words: {name} {ext} {site} {title} {date} {time}.
 */
object NameTemplate {
    val WORDS = listOf("{name}", "{ext}", "{site}", "{title}", "{date}", "{time}")

    fun apply(template: String, fileName: String, url: String?, pageTitle: String? = null, now: Date = Date()): String {
        if (template.isBlank() || fileName.isBlank()) return fileName
        val dot = fileName.lastIndexOf('.').takeIf { it > 0 && fileName.length - it <= 6 }
        val base = dot?.let { fileName.substring(0, it) } ?: fileName
        val ext = dot?.let { fileName.substring(it + 1) }.orEmpty()
        val site = url?.substringAfter("://", "")?.substringBefore('/')?.substringBefore(':')?.removePrefix("www.").orEmpty()
        var out = template
            .replace("{name}", base)
            .replace("{site}", site)
            .replace("{title}", pageTitle?.trim()?.take(80).orEmpty().ifBlank { base })
            .replace("{date}", SimpleDateFormat("yyyy-MM-dd", Locale.US).format(now))
            .replace("{time}", SimpleDateFormat("HH-mm-ss", Locale.US).format(now))
        val wroteExt = out.contains("{ext}")
        out = out.replace("{ext}", ext).trim(' ', '_', '-', '.')
        if (out.isBlank()) return fileName
        if (!wroteExt && ext.isNotEmpty()) out += ".$ext"
        return FileNames.sanitize(out)
    }
}
