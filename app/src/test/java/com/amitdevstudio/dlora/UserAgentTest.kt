package com.amitdevstudio.dlora

import acr.browser.lightning.useragent.UserAgents
import org.junit.Assert.assertEquals
import org.junit.Test

class UserAgentTest {
    private val webView = "Mozilla/5.0 (Linux; Android 15; CPH2487 Build/AP3A.240617.008; wv) AppleWebKit/537.36 " +
        "(KHTML, like Gecko) Version/4.0 Chrome/143.0.7499.34 Mobile Safari/537.36"

    @Test fun chromeLike() {
        assertEquals("Mozilla/5.0 (Linux; Android 15; CPH2487 Build/AP3A.240617.008) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/143.0.7499.34 Mobile Safari/537.36", UserAgents.mobile(webView))
        assertEquals("Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/143.0.7499.34 Safari/537.36",
            UserAgents.desktop(webView))
        // An unusual string keeps working.
        assertEquals("custom", UserAgents.mobile("custom"))
    }
}
