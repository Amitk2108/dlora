package com.amitdevstudio.dlora.torrent

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract

/** Blocklists in the common formats: "name:1.2.3.4-1.2.3.255" (P2P), "1.2.3.4 - 1.2.3.255 , 000 , name" (eMule .dat), "1.2.3.0/24". */
object IpFilterList {
    /** IPv4 ranges as (first, last), each "a.b.c.d" without leading zeros. Lines that do not parse are skipped. */
    fun parse(text: String): List<Pair<String, String>> = text.lineSequence().mapNotNull { raw ->
        val line = raw.trim()
        if (line.isEmpty() || line.startsWith("#") || line.startsWith("//")) return@mapNotNull null
        // eMule .dat: a level above 127 means "allowed".
        val parts = line.split(',')
        if (parts.size >= 2 && parts[1].trim().toIntOrNull()?.let { it > 127 } == true) return@mapNotNull null
        val body = parts[0].substringAfterLast(':').trim()
        when {
            '-' in body -> {
                val a = ip(body.substringBefore('-')) ?: return@mapNotNull null
                val b = ip(body.substringAfter('-')) ?: return@mapNotNull null
                a to b
            }
            '/' in body -> cidr(body)
            else -> ip(body)?.let { it to it }
        }
    }.toList()

    private fun ip(s: String): String? {
        val octets = s.trim().split('.')
        if (octets.size != 4) return null
        val n = octets.map { it.toIntOrNull()?.takeIf { v -> v in 0..255 } ?: return null }
        return n.joinToString(".")
    }

    private fun cidr(s: String): Pair<String, String>? {
        val base = ip(s.substringBefore('/')) ?: return null
        val bits = s.substringAfter('/').trim().toIntOrNull()?.takeIf { it in 0..32 } ?: return null
        val v = base.split('.').fold(0L) { acc, o -> (acc shl 8) or o.toLong() }
        val mask = if (bits == 0) 0L else (0xFFFFFFFFL shl (32 - bits)) and 0xFFFFFFFFL
        val first = v and mask
        val last = first or (mask.inv() and 0xFFFFFFFFL)
        fun str(x: Long) = listOf(24, 16, 8, 0).joinToString(".") { ((x shr it) and 0xFF).toString() }
        return str(first) to str(last)
    }
}

/**
 * A folder the user picked (Android's folder picker, so no storage permission): every new .torrent file that
 * appears there is added and started. Files already seen are remembered by their document id.
 */
object WatchFolder {
    fun newTorrents(context: Context, tree: String): List<Pair<String, Uri>> {
        val treeUri = Uri.parse(tree)
        val prefs = context.getSharedPreferences("state", Context.MODE_PRIVATE)
        val seen = prefs.getStringSet("watch_seen", emptySet()).orEmpty()
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, DocumentsContract.getTreeDocumentId(treeUri))
        val found = ArrayList<Pair<String, Uri>>()
        context.contentResolver.query(children, arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { c ->
            while (c.moveToNext()) {
                val id = c.getString(0)
                val name = c.getString(1).orEmpty()
                if (name.endsWith(".torrent", ignoreCase = true) && id !in seen) found += id to DocumentsContract.buildDocumentUriUsingTree(treeUri, id)
            }
        }
        if (found.isNotEmpty()) prefs.edit().putStringSet("watch_seen", seen + found.map { it.first }).apply()
        return found
    }
}
