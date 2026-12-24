package com.amitdevstudio.dlora.util

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.core.content.FileProvider
import com.amitdevstudio.dlora.R
import java.io.File

object Files {
    fun uri(context: Context, file: File): Uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)

    fun mimeOf(file: File, fallback: String? = null): String =
        MimeTypeMap.getSingleton().getMimeTypeFromExtension(file.extension.lowercase()) ?: fallback ?: "*/*"

    fun openIntent(context: Context, file: File, mime: String? = null): Intent =
        Intent(Intent.ACTION_VIEW).setDataAndType(uri(context, file), mimeOf(file, mime))
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)

    fun open(context: Context, file: File, mime: String? = null) {
        if (!file.exists()) return toast(context, R.string.file_missing)
        try {
            context.startActivity(Intent.createChooser(openIntent(context, file, mime), file.name).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: ActivityNotFoundException) {
            toast(context, R.string.no_app_to_open)
        }
    }

    fun share(context: Context, files: List<File>) {
        val existing = files.filter { it.exists() }
        if (existing.isEmpty()) return toast(context, R.string.file_missing)
        val intent = if (existing.size == 1) {
            Intent(Intent.ACTION_SEND).setType(mimeOf(existing[0])).putExtra(Intent.EXTRA_STREAM, uri(context, existing[0]))
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).setType("*/*")
                .putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(existing.map { uri(context, it) }))
        }
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(intent, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** Shows a folder in the phone's Files app; false when no app can (folders outside shared storage). */
    fun openFolder(context: Context, dir: File): Boolean {
        val root = android.os.Environment.getExternalStorageDirectory().path
        if (!dir.path.startsWith(root)) return false
        val docId = "primary:" + dir.path.removePrefix(root).trimStart('/')
        val uri = android.provider.DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", docId)
        val intent = Intent(Intent.ACTION_VIEW).setDataAndType(uri, android.provider.DocumentsContract.Document.MIME_TYPE_DIR)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        return runCatching { context.startActivity(intent) }.isSuccess
    }

    fun shareText(context: Context, text: String) {
        val intent = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        context.startActivity(Intent.createChooser(intent, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun copy(context: Context, text: String) {
        context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Dlora", text))
        toast(context, R.string.copied)
    }

    fun toast(context: Context, res: Int) = Toast.makeText(context, res, Toast.LENGTH_SHORT).show()

    /** Every http(s), ftp or magnet link in a piece of text, in order, without repeats. */
    fun links(text: String): List<String> =
        Regex("""(?i)\b(?:https?|ftp)://[^\s<>"'`]+|magnet:\?[^\s<>"'`]+""").findAll(text)
            .map { it.value.trimEnd('.', ',', ')', ']', ';') }.distinct().toList()
}
