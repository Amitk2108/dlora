package com.amitdevstudio.dlora.browser

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.net.Uri
import android.print.PrintAttributes
import android.print.PrintManager
import android.webkit.WebView
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import org.json.JSONObject

/** Page tools of the browser menu: element hiding, print / PDF, save offline, page source, home-screen links, image search. */
object PageTools {
    /** Adds (or replaces) Dlora's hiding style sheet in the page. */
    /** The classes (".x") and ids ("#x") in the page, at most 4000, so the ad blocker sends only rules it can use. */
    const val PAGE_KEYS = """(function () {
  var s = {}, n = 0, a = document.querySelectorAll('[id],[class]');
  for (var i = 0; i < a.length && n < 4000; i++) {
    var e = a[i];
    if (e.id && !s['#' + e.id]) { s['#' + e.id] = 1; n++; }
    for (var j = 0; e.classList && j < e.classList.length; j++) { var k = '.' + e.classList[j]; if (!s[k]) { s[k] = 1; n++; } }
  }
  return Object.keys(s);
})()"""

    fun styleScript(css: String, id: String = "__dlora_hide") = """
(function (c) {
  var s = document.getElementById('$id');
  if (!s) { s = document.createElement('style'); s.id = '$id'; (document.head || document.documentElement).appendChild(s); }
  s.textContent = c;
})(${JSONObject.quote(css)});"""

    /**
     * "Hide an element": the next taps select what is under the finger (outlined in orange) instead of following
     * links; the browser's bar then offers Bigger (the parent), Hide and Cancel.
     */
    const val PICKER = """
(function () {
  if (window.__dloraPick) window.__dloraPick.stop();
  var box = document.createElement('div');
  box.style.cssText = 'position:fixed;z-index:2147483647;pointer-events:none;border:2px solid #e8590c;background:rgba(232,89,12,.18);border-radius:6px;display:none';
  document.documentElement.appendChild(box);
  var cur = null;
  function esc(s) { return window.CSS && CSS.escape ? CSS.escape(s) : s; }
  function stable(s) { return s && !/\d{4,}/.test(s); }
  function sel(el) {
    if (stable(el.id)) return '#' + esc(el.id);
    var parts = [];
    while (el && el.nodeType === 1 && el !== document.body && el !== document.documentElement && parts.length < 4) {
      if (stable(el.id)) { parts.unshift('#' + esc(el.id)); break; }
      var p = el.tagName.toLowerCase();
      var cls = Array.prototype.filter.call(el.classList, stable).slice(0, 2);
      if (cls.length) p += '.' + cls.map(esc).join('.');
      else if (el.parentElement) p += ':nth-child(' + (Array.prototype.indexOf.call(el.parentElement.children, el) + 1) + ')';
      parts.unshift(p);
      el = el.parentElement;
    }
    return parts.join(' > ');
  }
  function show(el) {
    cur = el;
    var r = el.getBoundingClientRect();
    box.style.display = 'block';
    box.style.left = r.left + 'px'; box.style.top = r.top + 'px'; box.style.width = r.width + 'px'; box.style.height = r.height + 'px';
    if (window.DloraBridge) DloraBridge.postMessage(JSON.stringify({ t: 'pick', sel: sel(el), label: el.tagName.toLowerCase() + ' · ' + Math.round(r.width) + ' × ' + Math.round(r.height) }));
  }
  function tap(e) {
    e.preventDefault(); e.stopPropagation();
    var el = document.elementFromPoint(e.clientX, e.clientY);
    if (el && el !== box) show(el);
  }
  document.addEventListener('click', tap, true);
  window.__dloraPick = {
    parent: function () { if (cur && cur.parentElement && cur.parentElement !== document.body && cur.parentElement !== document.documentElement) show(cur.parentElement); },
    stop: function () { document.removeEventListener('click', tap, true); box.remove(); window.__dloraPick = null; }
  };
})();"""

    /** Dark pages for sites without a dark theme: invert colours, then invert pictures and videos back. */
    const val DARK_CSS = "\nhtml{filter:invert(1) hue-rotate(180deg)!important;background:#fff}img,video,picture,canvas,iframe,svg image{filter:invert(1) hue-rotate(180deg)!important}"

    /** Asks the first video on the page to go full screen (pages may refuse without a tap) and returns its address, "" if none. */
    const val FULLSCREEN = "(function(){var v=document.querySelector('video');if(!v)return null;var f=v.requestFullscreen||v.webkitRequestFullscreen;try{var p=f&&f.call(v);if(p&&p.catch)p.catch(function(){})}catch(e){}return v.currentSrc||v.src||'';})()"

    const val PICK_PARENT = "window.__dloraPick && window.__dloraPick.parent();"
    const val PICK_STOP = "window.__dloraPick && window.__dloraPick.stop();"
    const val SOURCE = "document.documentElement.outerHTML"

    /** Android's print screen, which also offers "Save as PDF". */
    fun print(context: Context, webView: WebView, title: String) {
        val name = title.ifBlank { "Dlora page" }
        context.getSystemService(PrintManager::class.java)
            .print(name, webView.createPrintDocumentAdapter(name), PrintAttributes.Builder().build())
    }

    /** Reverse image search with the user's search engine (Google Lens unless Bing or Yandex is chosen). */
    fun imageSearchUrl(engine: String, image: String): String {
        val u = Uri.encode(image)
        return when (engine) {
            "bing" -> "https://www.bing.com/images/search?view=detailv2&iss=sbi&q=imgurl:$u"
            "yandex" -> "https://yandex.com/images/search?rpt=imageview&url=$u"
            else -> "https://lens.google.com/uploadbyurl?url=$u"
        }
    }
}
