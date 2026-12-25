package com.amitdevstudio.dlora.browser

import android.content.Context
import android.util.Base64
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Saves files a page builds itself (blob: and data: links), which no server can send again: a script in the page
 * reads the file and passes it to Dlora in base64 pieces, written to a temporary file in the app's cache.
 * Only transfers started by [script] are accepted, and each one is capped by [maxBytes] and the free space.
 */
class BlobSaver(context: Context, private val onSaved: (file: File, name: String, mime: String?) -> Unit, private val onFailed: (String) -> Unit) {
    private val dir = File(context.cacheDir, "blobs").apply { mkdirs() }
    private class Transfer(val file: File, val out: FileOutputStream, val name: String, val mime: String?) {
        var written = 0L
    }
    private val issued = ConcurrentHashMap.newKeySet<String>()
    private val transfers = ConcurrentHashMap<String, Transfer>()

    /**
     * Page script that reads [link] and hands it over; [name] is used when the page gave no download name. A link
     * that is a form's answer (the page script kept the form) is asked for again with the same form.
     */
    fun script(link: String, name: String, mime: String?): String {
        val id = UUID.randomUUID().toString().also { issued += it }
        return """
(async function () {
  var link = ${JSONObject.quote(link)}, id = ${JSONObject.quote(id)};
  if (!window.DloraBridge) return;
  var waits = window.__dloraWaits = window.__dloraWaits || {};
  if (!window.__dloraReplies) {
    window.__dloraReplies = true;
    DloraBridge.addEventListener('message', function (e) {
      try { var r = JSON.parse(e.data), w = waits[r.id]; if (w) { delete waits[r.id]; w(r.ok); } } catch (x) {}
    });
  }
  // Each step waits for Dlora's answer, so a big file never piles up in memory.
  function send(step, extra) {
    return new Promise(function (done) {
      waits[id] = done;
      var m = { t: 'blob', step: step, id: id };
      for (var k in extra) m[k] = extra[k];
      DloraBridge.postMessage(JSON.stringify(m));
    });
  }
  try {
    var name = (window.__dloraNames || {})[link] || ${JSONObject.quote(name)};
    var f = (window.__dloraForms || {})[link], init = {};
    if (f) { delete window.__dloraForms[link]; init = { method: 'POST', body: f.m ? f.d : new URLSearchParams(f.d), credentials: 'include' }; }
    var r = await fetch(link, init);
    if (!r.ok) throw new Error('HTTP ' + r.status);
    var b = await r.blob();
    if (!await send('start', { name: name, type: b.type || ${JSONObject.quote(mime.orEmpty())}, size: b.size })) return;
    for (var o = 0; o < b.size; o += 393216) {
      var u = new Uint8Array(await b.slice(o, o + 393216).arrayBuffer()), s = '';
      for (var i = 0; i < u.length; i += 32768) s += String.fromCharCode.apply(null, u.subarray(i, i + 32768));
      if (!await send('chunk', { data: btoa(s) })) return;
    }
    await send('end', {});
  } catch (e) { DloraBridge.postMessage(JSON.stringify({ t: 'blob', step: 'fail', id: id, message: String(e) })); }
})();"""
    }

    fun start(id: String, name: String, mime: String, size: Long): Boolean {
        if (!issued.remove(id)) return false
        if (size > maxBytes || size > dir.usableSpace - RESERVE) return fail(id, "too big to save ($size bytes)")
        val file = File(dir, id)
        transfers[id] = Transfer(file, FileOutputStream(file), name, mime.ifBlank { null })
        return true
    }

    fun chunk(id: String, base64: String): Boolean {
        val t = transfers[id] ?: return false
        return try {
            val bytes = Base64.decode(base64, Base64.DEFAULT)
            t.written += bytes.size
            if (t.written > maxBytes) return fail(id, "too big to save")
            t.out.write(bytes)
            true
        } catch (e: Exception) {
            fail(id, e.message ?: "write failed")
        }
    }

    fun end(id: String) {
        val t = transfers.remove(id) ?: return
        t.out.close()
        onSaved(t.file, t.name, t.mime)
    }

    fun fail(id: String, message: String): Boolean {
        issued.remove(id)
        transfers.remove(id)?.let { runCatching { it.out.close() }; it.file.delete() }
        onFailed(message)
        return false
    }

    companion object {
        var maxBytes = 2L shl 30
        private const val RESERVE = 50L shl 20
    }
}
