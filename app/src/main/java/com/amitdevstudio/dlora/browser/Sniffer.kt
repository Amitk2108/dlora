package com.amitdevstudio.dlora.browser

/** Something playable a page loaded or contains. */
data class Media(val url: String, val kind: Kind, val pageUrl: String, val title: String?) {
    enum class Kind { VIDEO, AUDIO, STREAM }

    val name: String get() = com.amitdevstudio.dlora.engine.FileNames.fromUrl(url) ?: url
}

/** Decides which requests are media worth offering, and finds <video>/<audio> sources inside pages. */
object Sniffer {
    private val video = setOf("mp4", "webm", "mkv", "mov", "m4v", "flv", "3gp", "avi", "wmv")
    private val audio = setOf("mp3", "m4a", "aac", "ogg", "opus", "flac", "wav", "weba")
    private val streams = setOf("m3u8", "m3u", "mpd")
    /** Pieces of a stream (segments, init parts): the playlist is what users want, not each piece. */
    private val pieces = Regex("""(?i)(\.ts|\.m4s|\.m4f|\.cmfv|\.cmfa)$|/(seg|segment|chunk|frag)[-_]?\d+""")

    fun classify(url: String, accept: String? = null, mime: String? = null): Media.Kind? {
        if (!url.startsWith("http")) return null
        val path = url.substringBefore('?').substringBefore('#').lowercase()
        if (pieces.containsMatchIn(path)) return null
        val ext = path.substringAfterLast('.', "")
        return when {
            ext in streams || mime?.contains("mpegurl", true) == true || mime?.contains("dash+xml", true) == true -> Media.Kind.STREAM
            ext in video || mime?.startsWith("video/") == true -> Media.Kind.VIDEO
            ext in audio || mime?.startsWith("audio/") == true -> Media.Kind.AUDIO
            accept?.startsWith("video/") == true -> Media.Kind.VIDEO
            accept?.startsWith("audio/") == true -> Media.Kind.AUDIO
            else -> null
        }
    }

    /** A rough kind for "View page resources": page, image, script, style, media, font, data or other. */
    fun resourceType(url: String, accept: String?, mainFrame: Boolean): String {
        if (mainFrame) return "page"
        val ext = url.substringBefore('?').substringBefore('#').substringAfterLast('/').substringAfterLast('.', "").lowercase()
        val a = accept.orEmpty()
        return when {
            classify(url, accept) != null -> "media"
            ext in setOf("png", "jpg", "jpeg", "gif", "webp", "svg", "ico", "avif", "bmp") || a.startsWith("image/") -> "image"
            ext == "js" || ext == "mjs" -> "script"
            ext == "css" || a.startsWith("text/css") -> "style"
            ext in setOf("woff", "woff2", "ttf", "otf") -> "font"
            ext in setOf("json", "xml") -> "data"
            a.startsWith("text/html") -> "page"
            else -> "other"
        }
    }

    /**
     * Reports every <video>/<audio>/<source> address to Dlora, once each, now and when the page changes. Pages that
     * keep changing (a feed while scrolling) are looked at no more than once a second, so scrolling stays smooth.
     */
    const val SCRIPT = """
(function () {
  if (window.__dloraSniff || !window.DloraBridge) return; window.__dloraSniff = true;
  var seen = {};
  function report(u, t) {
    try {
      if (!u || u.indexOf('blob:') === 0 || u.indexOf('data:') === 0) return;
      var href = new URL(u, location.href).href;
      if (seen[href]) return; seen[href] = true;
      DloraBridge.postMessage(JSON.stringify({ t: 'media', u: href, type: t || '', title: document.title || '' }));
    } catch (e) {}
  }
  function scan() {
    document.querySelectorAll('video, audio').forEach(function (m) {
      report(m.currentSrc || m.src, m.tagName.toLowerCase());
      m.querySelectorAll('source').forEach(function (s) { report(s.src, s.type || m.tagName.toLowerCase()); });
    });
  }
  var queued = false;
  function later() { if (queued) return; queued = true; setTimeout(function () { queued = false; scan(); }, 1000); }
  scan();
  new MutationObserver(later).observe(document.documentElement, { childList: true, subtree: true });
  document.addEventListener('click', function (e) {
    var a = e.target && e.target.closest && e.target.closest('a[download]');
    if (a && a.href) (window.__dloraNames = window.__dloraNames || {})[a.href] = a.getAttribute('download') || '';
  }, true);
  document.addEventListener('play', function (e) { var m = e.target; if (m && m.currentSrc) report(m.currentSrc, m.tagName.toLowerCase()); }, true);
})();"""

    /** Returns every link, image and media address on the page as JSON [[type, url, text], ...]. */
    const val LINKS = """
(function () {
  var out = [];
  document.querySelectorAll('a[href]').forEach(function (a) { out.push(['link', a.href, (a.textContent || '').trim().slice(0, 100)]); });
  document.querySelectorAll('img[src]').forEach(function (i) { out.push(['image', i.currentSrc || i.src, i.alt || '']); });
  document.querySelectorAll('video, audio, source').forEach(function (v) { if (v.src) out.push(['media', v.currentSrc || v.src, '']); });
  return JSON.stringify(out);
})()"""
}
