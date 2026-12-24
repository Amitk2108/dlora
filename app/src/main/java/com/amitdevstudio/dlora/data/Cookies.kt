package com.amitdevstudio.dlora.data

import android.webkit.CookieManager

/** Imports a Netscape cookies.txt (as exported by browser add-ons) into the shared cookie store used by downloads and the browser. */
object Cookies {
    fun importNetscape(text: String): Int {
        val cm = CookieManager.getInstance()
        var n = 0
        text.lineSequence().forEach { raw ->
            val line = raw.removePrefix("#HttpOnly_")
            if (line.isBlank() || line.startsWith("#")) return@forEach
            val f = line.split('\t')
            if (f.size < 7) return@forEach
            val domain = f[0].trimStart('.')
            val secure = f[3].equals("TRUE", true)
            val expires = f[4].toLongOrNull() ?: 0
            val cookie = buildString {
                append(f[5]).append('=').append(f[6]).append("; Domain=").append(f[0]).append("; Path=").append(f[2])
                if (expires > 0) append("; Max-Age=").append((expires - System.currentTimeMillis() / 1000).coerceAtLeast(0))
                if (secure) append("; Secure")
            }
            cm.setCookie((if (secure) "https://" else "http://") + domain + f[2], cookie)
            n++
        }
        cm.flush()
        return n
    }
}
