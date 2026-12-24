package com.amitdevstudio.dlora.browser

import android.content.Context
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException

/** One installed userscript (Greasemonkey/Tampermonkey style metadata). */
data class UserScript(
    val id: String,
    val name: String,
    val version: String,
    val description: String,
    val matches: List<String>,
    val includes: List<String>,
    val excludes: List<String>,
    val runAt: String,
    val code: String,
    val source: String?,
) {
    fun appliesTo(url: String): Boolean {
        if (excludes.any { glob(it, url) }) return false
        if (matches.isEmpty() && includes.isEmpty()) return false
        return matches.any { matchPattern(it, url) } || includes.any { glob(it, url) }
    }

    /** The script wrapped with a small GM_ API: values in localStorage under the script's own prefix. */
    fun wrapped(): String {
        val key = "dlora_us_${id}_"
        return """
(function () {
  var GM_info = { script: { name: ${js(name)}, version: ${js(version)} }, scriptHandler: 'Dlora' };
  function GM_addStyle(css) { var s = document.createElement('style'); s.textContent = css; (document.head || document.documentElement).appendChild(s); return s; }
  function GM_getValue(k, d) { var v = localStorage.getItem('$key' + k); return v === null ? d : JSON.parse(v); }
  function GM_setValue(k, v) { localStorage.setItem('$key' + k, JSON.stringify(v)); }
  function GM_deleteValue(k) { localStorage.removeItem('$key' + k); }
  function GM_listValues() { var out = []; for (var i = 0; i < localStorage.length; i++) { var k = localStorage.key(i); if (k.indexOf('$key') === 0) out.push(k.substring(${key.length})); } return out; }
  function GM_openInTab(u) { window.open(u, '_blank'); }
  function GM_setClipboard(t) { try { navigator.clipboard.writeText(t); } catch (e) {} }
  var GM = { info: GM_info, addStyle: GM_addStyle, getValue: async function (k, d) { return GM_getValue(k, d); }, setValue: async function (k, v) { GM_setValue(k, v); },
             deleteValue: async function (k) { GM_deleteValue(k); }, listValues: async function () { return GM_listValues(); }, openInTab: GM_openInTab, setClipboard: GM_setClipboard };
  var unsafeWindow = window;
  try {
$code
  } catch (e) { console.error('[Dlora userscript ' + GM_info.script.name + ']', e); }
})();"""
    }

    companion object {
        private fun js(s: String) = "'" + s.replace("\\", "\\\\").replace("'", "\\'").replace("\n", " ") + "'"

        fun parse(code: String, source: String?): UserScript {
            val block = code.substringAfter("==UserScript==", "").substringBefore("==/UserScript==", "")
            if (block.isBlank()) throw IOException("Not a userscript (no ==UserScript== block)")
            val meta = Regex("""//\s*@([\w:-]+)\s+(.*)""").findAll(block).map { it.groupValues[1] to it.groupValues[2].trim() }.toList()
            fun all(k: String) = meta.filter { it.first == k }.map { it.second }
            fun one(k: String) = all(k).firstOrNull().orEmpty()
            val name = one("name").ifBlank { "Userscript" }
            val namespace = one("namespace")
            return UserScript(
                id = Integer.toHexString((namespace + "/" + name).hashCode()),
                name = name, version = one("version"), description = one("description"),
                matches = all("match"), includes = all("include"), excludes = all("exclude"),
                runAt = one("run-at").ifBlank { "document-end" }, code = code, source = source,
            )
        }

        /** Chrome-style match pattern: scheme://host/path with * wildcards ("*.example.com" covers subdomains). */
        fun matchPattern(pattern: String, url: String): Boolean {
            if (pattern == "<all_urls>") return url.startsWith("http")
            val m = Regex("""^(\*|https?|file|ftp)://([^/]*)(/.*)?$""").find(pattern) ?: return false
            val (scheme, host, path) = m.destructured
            val u = Regex("""^(https?|file|ftp)://([^/:]*)(?::\d+)?(/[^#]*)?""").find(url) ?: return false
            val (us, uh, up) = u.destructured
            if (scheme != "*" && scheme != us) return false
            if (scheme == "*" && us != "http" && us != "https") return false
            val hostOk = host == "*" || host == uh || (host.startsWith("*.") && (uh == host.substring(2) || uh.endsWith(host.substring(1))))
            return hostOk && glob(path.ifBlank { "/*" }, up.ifBlank { "/" })
        }

        /** @include style: * matches anything; /regex/ is a regular expression. */
        fun glob(pattern: String, text: String): Boolean {
            if (pattern.length > 2 && pattern.startsWith("/") && pattern.endsWith("/")) {
                return runCatching { Regex(pattern.substring(1, pattern.length - 1)).containsMatchIn(text) }.getOrDefault(false)
            }
            val regex = pattern.split('*').joinToString(".*") { Regex.escape(it) }
            return Regex("^$regex$").matches(text)
        }
    }
}

/** Installed scripts live as .user.js files in app storage; disabled ones are remembered by id. */
class UserScriptStore(context: Context) {
    private val dir = File(context.filesDir, "userscripts").apply { mkdirs() }
    private val prefs = context.getSharedPreferences("userscripts", Context.MODE_PRIVATE)
    @Volatile private var cache: List<UserScript>? = null

    fun all(): List<UserScript> = cache ?: dir.listFiles { f -> f.name.endsWith(".user.js") }.orEmpty()
        .mapNotNull { f -> runCatching { UserScript.parse(f.readText(), prefs.getString("src_" + f.name, null)) }.getOrNull() }
        .sortedBy { it.name.lowercase() }.also { cache = it }

    fun enabled(id: String) = !prefs.getBoolean("off_$id", false)
    fun setEnabled(id: String, on: Boolean) = prefs.edit().putBoolean("off_$id", !on).apply()

    fun forPage(url: String, runAt: (String) -> Boolean) = all().filter { enabled(it.id) && runAt(it.runAt) && it.appliesTo(url) }

    fun install(code: String, source: String?): UserScript {
        val s = UserScript.parse(code, source)
        val name = "${s.id}.user.js"
        File(dir, name).writeText(code)
        source?.let { prefs.edit().putString("src_$name", it).apply() }
        cache = null
        return s
    }

    fun installFrom(client: OkHttpClient, url: String): UserScript {
        val code = client.newCall(Request.Builder().url(url).build()).execute().use { r ->
            if (!r.isSuccessful) throw IOException("HTTP ${r.code}")
            r.body.string()
        }
        return install(code, url)
    }

    fun remove(id: String) {
        File(dir, "$id.user.js").delete()
        cache = null
    }
}
