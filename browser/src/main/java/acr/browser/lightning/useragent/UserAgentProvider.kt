package acr.browser.lightning.useragent

import acr.browser.lightning.preference.UserPreferencesDataStore
import android.app.Application
import android.webkit.WebSettings
import javax.inject.Inject

/**
 * Provides the chosen user-agent if different from the default.
 */
class DefaultUserAgentProvider @Inject constructor(
    private val userPreferencesDataStore: UserPreferencesDataStore,
    private val application: Application,
) : UserAgentProvider {
    override suspend fun getUserAgent(): String =
        when (userPreferencesDataStore.userAgentChoice.get()) {
            UserAgentChoice.DEFAULT, UserAgentChoice.MOBILE -> UserAgents.mobile(WebSettings.getDefaultUserAgent(application))
            UserAgentChoice.DESKTOP -> UserAgents.desktop(WebSettings.getDefaultUserAgent(application))
            UserAgentChoice.CUSTOM -> userPreferencesDataStore.userAgentString.get()
                .takeIf(String::isNotEmpty).orEmpty()
        }
}

/**
 * Dlora: the browser presents itself as the Chrome version the phone's WebView really is. The WebView's own string
 * says "; wv" (Google then refuses sign-in, some sites serve reduced pages), and Lightning's fixed strings were
 * Chrome 76 from 2019 (modern sites call that outdated).
 */
object UserAgents {
    private val chromeVersion = Regex("""Chrome/([\d.]+)""")

    /** The phone's WebView string without the WebView marks: what Chrome on this phone would send. */
    fun mobile(webViewDefault: String): String =
        webViewDefault.replace("; wv)", ")").replace(Regex(""" Version/[\d.]+"""), "")

    /** A desktop Chrome of the same version, for "desktop site". */
    fun desktop(webViewDefault: String): String {
        val version = chromeVersion.find(webViewDefault)?.groupValues?.get(1) ?: "136.0.0.0"
        return "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/$version Safari/537.36"
    }
}

/**
 * Provides the preference backed user-agent.
 */
interface UserAgentProvider {

    /**
     * Get the current user-agent string.
     */
    suspend fun getUserAgent(): String
}
