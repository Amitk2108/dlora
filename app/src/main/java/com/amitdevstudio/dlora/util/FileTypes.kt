package com.amitdevstudio.dlora.util

import androidx.annotation.StringRes
import com.amitdevstudio.dlora.R

/** File categories used for filters, icons and the optional per-category folders. */
enum class Category(@StringRes val label: Int, val folder: String, val extensions: Set<String>) {
    VIDEO(R.string.cat_video, "Video", setOf("mp4", "mkv", "webm", "avi", "mov", "flv", "wmv", "m4v", "3gp", "ts", "mpg", "mpeg", "m3u8", "mpd")),
    AUDIO(R.string.cat_audio, "Music", setOf("mp3", "m4a", "aac", "ogg", "opus", "flac", "wav", "wma", "amr", "mka")),
    IMAGE(R.string.cat_image, "Images", setOf("jpg", "jpeg", "png", "gif", "webp", "bmp", "svg", "heic", "avif", "tif", "tiff")),
    DOCUMENT(R.string.cat_document, "Documents", setOf("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "odt", "ods", "odp", "txt", "rtf", "csv", "epub", "mobi", "azw3", "djvu", "md", "json", "xml", "html", "htm")),
    ARCHIVE(R.string.cat_archive, "Compressed", setOf("zip", "rar", "7z", "tar", "gz", "tgz", "bz2", "xz", "zst", "iso", "img", "dmg")),
    APP(R.string.cat_app, "Programs", setOf("apk", "apks", "xapk", "apkm", "aab", "exe", "msi", "deb", "rpm", "appimage", "obb")),
    TORRENT(R.string.cat_torrent, "Torrents", setOf("torrent")),
    OTHER(R.string.cat_other, "Other", emptySet());

    companion object {
        fun of(fileName: String, mime: String? = null): Category {
            val ext = fileName.substringAfterLast('.', "").lowercase()
            entries.firstOrNull { ext in it.extensions }?.let { return it }
            return when {
                mime == null -> OTHER
                mime.startsWith("video/") -> VIDEO
                mime.startsWith("audio/") -> AUDIO
                mime.startsWith("image/") -> IMAGE
                mime.startsWith("text/") || mime == "application/pdf" -> DOCUMENT
                else -> OTHER
            }
        }
    }
}
