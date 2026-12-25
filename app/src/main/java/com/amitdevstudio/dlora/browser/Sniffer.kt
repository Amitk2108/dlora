package com.amitdevstudio.dlora.browser

/**
 * Something playable a page loaded or contains. [referer] and [userAgent] are what the request that loaded it carried
 * (a player inside an iframe sends its own page as referer, and hosts that check it refuse anything else); an empty
 * [referer] means that request sent none. Null means not known: the tab's page is used then. [mime] is the type the
 * server answered with, when known (playlists behind addresses without an extension).
 */
data class Media(
    val url: String,
    val kind: Kind,
    val pageUrl: String,
    val title: String?,
    val referer: String? = null,
    val userAgent: String? = null,
    val mime: String? = null,
) {
    enum class Kind { VIDEO, AUDIO, STREAM }

    val name: String get() = com.amitdevstudio.dlora.engine.FileNames.fromUrl(url) ?: url
}

/** Decides which requests are media worth offering, and finds <video>/<audio> sources inside pages. */
object Sniffer {
    private val video = setOf("mp4", "webm", "mkv", "mov", "m4v", "flv", "3gp", "avi", "wmv", "ts")
    private val audio = setOf("mp3", "m4a", "aac", "ogg", "opus", "flac", "wav", "weba")
    private val streams = setOf("m3u8", "m3u", "mpd")
    /** Pieces of a stream (segments, init parts): the playlist is what users want, not each piece. */
    private val pieces = Regex("""(?i)(\.m4s|\.m4f|\.cmfv|\.cmfa)$|/(seg|segment|chunk|frag|fragment)[-_]?\d+|[-_/](seg|segment|chunk|frag)\d*[-_]\d+\.ts$""")
    /** Query parameters that only pick a byte range of the same file: one entry per file, not one per range. */
    private val rangeParams = setOf("range", "bytes", "rn", "rbuf")
    /** A page that loads more than this many .ts files is playing a stream in pieces. */
    const val MAX_SINGLE_TS = 2

    fun classify(url: String, accept: String? = null, mime: String? = null): Media.Kind? {
        if (!url.startsWith("http")) return null
        val path = url.substringBefore('?').substringBefore('#').lowercase()
        if (pieces.containsMatchIn(path)) return null
        val ext = path.substringAfterLast('/').substringAfterLast('.', "")
        val type = mime?.substringBefore(';')?.trim()?.lowercase()
        return when {
            ext in streams || type?.contains("mpegurl") == true || type?.contains("dash+xml") == true -> Media.Kind.STREAM
            // Stream pieces by their type, whatever the address says.
            type == "video/mp2t" || type?.contains("iso.segment") == true -> if (ext == "ts") Media.Kind.VIDEO else null
            ext in video || type?.startsWith("video/") == true -> Media.Kind.VIDEO
            ext in audio || type?.startsWith("audio/") == true -> Media.Kind.AUDIO
            accept?.startsWith("video/") == true -> Media.Kind.VIDEO
            accept?.startsWith("audio/") == true -> Media.Kind.AUDIO
            else -> null
        }
    }

    /**
     * The same file under one key: lowercase scheme and host, no fragment, and no byte-range query parameters (players
     * ask for a file in many ranges). Other parameters stay, in order: they can be the file's identity or its token.
     */
    fun key(url: String): String {
        val noFragment = url.substringBefore('#')
        val scheme = noFragment.substringBefore("://", "").lowercase()
        val rest = noFragment.substringAfter("://")
        val host = rest.substringBefore('/').substringBefore('?').lowercase()
        val path = rest.drop(host.length).substringBefore('?')
        val query = noFragment.substringAfter('?', "").split('&')
            .filter { it.isNotEmpty() && it.substringBefore('=').lowercase() !in rangeParams }
            .joinToString("&")
        return "$scheme://$host$path" + if (query.isEmpty()) "" else "?$query"
    }

    private fun isTs(m: Media) = m.url.substringBefore('?').substringBefore('#').endsWith(".ts", ignoreCase = true)

    /**
     * One page's list after [media] arrives, newest first, or null when nothing changes. A .ts file is offered as a
     * whole video only while the page has no stream playlist and loads at most [MAX_SINGLE_TS] of them; past that they
     * are a stream's pieces and all go. An entry already listed without a referer takes the newcomer's.
     */
    fun merge(list: List<Media>, media: Media): List<Media>? {
        val key = key(media.url)
        val known = list.indexOfFirst { key(it.url) == key }
        if (known >= 0) {
            val old = list[known]
            // The server said it is a playlist (a <video> tag reported it first as a plain video): it is a stream.
            val becomesStream = media.kind == Media.Kind.STREAM && old.kind != Media.Kind.STREAM
            val takesReferer = old.referer == null && media.referer != null
            if (!becomesStream && !takesReferer) return null
            val merged = old.copy(
                kind = if (becomesStream) Media.Kind.STREAM else old.kind,
                mime = if (becomesStream) media.mime ?: old.mime else old.mime,
                referer = old.referer ?: media.referer,
                userAgent = if (takesReferer) media.userAgent ?: old.userAgent else old.userAgent,
            )
            return list.toMutableList().also { it[known] = merged }
        }
        val hasStream = media.kind == Media.Kind.STREAM || list.any { it.kind == Media.Kind.STREAM }
        if (isTs(media) && (hasStream || list.count(::isTs) >= MAX_SINGLE_TS)) {
            return if (list.any(::isTs)) list.filterNot(::isTs) else null
        }
        val next = listOf(media) + list
        return if (media.kind == Media.Kind.STREAM) next.filterNot(::isTs) else next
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
     * Runs at document start in every frame (players usually sit in an iframe from another site), or after load in
     * the main page where WebView cannot do that. Reports to Dlora, once each:
     * - every <video>/<audio>/<source> address and og:video / twitter:player:stream tags, now and when the page changes
     *   (pages that keep changing are looked at no more than once a second, so scrolling stays smooth), and what plays;
     * - files the server named as a stream playlist or a video/audio file in the page's own resource timing, so a
     *   playlist hidden behind an address like "/v1/abc.txt" is found; it never wraps fetch or XMLHttpRequest;
     * - that the page plays DRM-protected video (a video element got media keys), so Dlora can say why it can't be saved.
     * Each report carries the referer its request sent: the frame's address for its own site, only its origin for
     * others (what browsers send by default), and the frame's user agent. At most 200 reports per frame.
     */
    const val SCRIPT = """
(function () {
  if (window.__dloraSniff) return;
  var bridge = window.DloraBridge;
  if (!bridge) return;
  window.__dloraSniff = true;
  var seen = {}, sent = 0, top = window === window.top;
  function referer(href) {
    try { return new URL(href).origin === location.origin ? location.href.split('#')[0] : location.origin + '/'; } catch (e) { return ''; }
  }
  function send(o) { try { bridge.postMessage(JSON.stringify(o)); } catch (e) {} }
  function report(u, t) {
    try {
      if (!u || sent >= 200 || u.indexOf('blob:') === 0 || u.indexOf('data:') === 0) return;
      var href = new URL(u, location.href).href;
      // Once as a tag and once more with the server's type: a <video src="x.txt"> turns out to be a playlist later.
      var k = href + (t && t.indexOf('/') > 0 ? ' typed' : '');
      if (href.indexOf('http') !== 0 || seen[k]) return;
      seen[k] = true; sent++;
      send({ t: 'media', u: href, type: t || '', title: top ? (document.title || '') : '', r: referer(href), ua: navigator.userAgent });
    } catch (e) {}
  }
  function scan() {
    document.querySelectorAll('video, audio').forEach(function (m) {
      report(m.currentSrc || m.src, m.tagName.toLowerCase());
      m.querySelectorAll('source').forEach(function (s) { report(s.src, s.type || m.tagName.toLowerCase()); });
    });
    document.querySelectorAll('meta[property="og:video"], meta[property="og:video:url"], meta[property="og:video:secure_url"], meta[name="twitter:player:stream"]')
      .forEach(function (m) { report(m.content, 'video'); });
  }
  var queued = false;
  function later() { if (queued) return; queued = true; setTimeout(function () { queued = false; scan(); }, 1000); }
  new MutationObserver(later).observe(document, { childList: true, subtree: true, attributes: true, attributeFilter: ['src'] });
  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', scan); else scan();
  function playing(e) { var m = e.target; if (m && m.currentSrc) report(m.currentSrc, m.tagName.toLowerCase()); }
  document.addEventListener('play', playing, true);
  document.addEventListener('loadedmetadata', playing, true);
  document.addEventListener('click', function (e) {
    var a = e.target && e.target.closest && e.target.closest('a[download]');
    if (a && a.href) (window.__dloraNames = window.__dloraNames || {})[a.href] = a.getAttribute('download') || '';
  }, true);
  // A file sent in answer to a form (POST): Dlora can't ask the server again with GET, so the page keeps what it sent.
  function posted(f, by) {
    try {
      if (!f || (f.getAttribute('method') || '').toLowerCase() !== 'post') return;
      var to = new URL(f.getAttribute('action') || location.href, location.href).href.split('#')[0];
      (window.__dloraForms = window.__dloraForms || {})[to] = { d: new FormData(f, by || null), m: f.enctype === 'multipart/form-data', t: Date.now() };
    } catch (e) {}
  }
  document.addEventListener('submit', function (e) { posted(e.target, e.submitter); }, true);
  var submit = HTMLFormElement.prototype.submit;
  HTMLFormElement.prototype.submit = function () { posted(this); return submit.apply(this, arguments); };
  try {
    new PerformanceObserver(function (list) {
      list.getEntries().forEach(function (e) {
        var ct = (e.contentType || '').toLowerCase();
        if (ct.indexOf('mpegurl') >= 0 || ct.indexOf('dash+xml') >= 0) report(e.name, ct);
        else if ((ct.indexOf('video/') === 0 || ct.indexOf('audio/') === 0) && ct.indexOf('mp2t') < 0 && ct.indexOf('segment') < 0 &&
          e.initiatorType !== 'xmlhttprequest' && e.initiatorType !== 'fetch') report(e.name, ct);
      });
    }).observe({ type: 'resource', buffered: true });
  } catch (e) {}
  try {
    var setKeys = HTMLMediaElement.prototype.setMediaKeys;
    if (setKeys) HTMLMediaElement.prototype.setMediaKeys = function (k) {
      if (k && !window.__dloraDrm) { window.__dloraDrm = true; send({ t: 'drm' }); }
      return setKeys.apply(this, arguments);
    };
  } catch (e) {}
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
