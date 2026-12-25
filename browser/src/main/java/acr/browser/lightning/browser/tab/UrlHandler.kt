package acr.browser.lightning.browser.tab

import acr.browser.lightning.BuildConfig
import acr.browser.lightning.Lightning
import acr.browser.lightning.R
import acr.browser.lightning.concurrency.AppCoroutineScope
import acr.browser.lightning.database.Bookmark
import acr.browser.lightning.database.bookmark.BookmarkRepository
import acr.browser.lightning.constant.FILE
import acr.browser.lightning.di.IncognitoMode
import acr.browser.lightning.extensions.snackbar
import acr.browser.lightning.log.Logger
import acr.browser.lightning.utils.IntentUtils
import acr.browser.lightning.utils.isSpecialUrl
import acr.browser.lightning.utils.isStartPageUrl
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.MailTo
import android.net.Uri
import android.webkit.MimeTypeMap
import android.webkit.URLUtil
import android.webkit.WebView
import androidx.core.content.FileProvider
import java.io.File
import java.net.URISyntaxException
import javax.inject.Inject
import kotlinx.coroutines.launch

/**
 * Handle URLs loaded by the [WebView] and determine if they should be loaded by the browser or
 * another app.
 */
class UrlHandler @Inject constructor(
    private val activity: Activity,
    private val logger: Logger,
    private val intentUtils: IntentUtils,
    @IncognitoMode private val incognitoMode: Boolean,
    private val bookmarkRepository: BookmarkRepository,
    private val appCoroutineScope: AppCoroutineScope,
) {

    /**
     * Return true if the [url] should be loaded by another app or in another way, false if the
     * browser can let the [view] continue loading as it wants.
     */
    fun shouldOverrideLoading(
        openAvailableAppsEnabled: Boolean,
        view: WebView,
        url: String,
        headers: Map<String, String>,
        userAction: Boolean = true,
    ): Boolean {
        if (url.startsWith(START_ACTION) || url.startsWith(START_SHORTCUT)) {
            // A start-page button must never take the browser down.
            runCatching { startPageLink(view.url, url) }.onFailure { logger.log(TAG, "start page link failed: $it") }
            return true
        }
        // Dlora: mailto:, tel:, sms:, geo:, intent: and other app links always go to their app when tapped (they did
        // nothing with "open in apps" off); a page sending one by itself, with no tap, stays blocked.
        if (!isWebLink(url)) {
            if (userAction) openInApp(view, url)
            return true
        }
        if (!openAvailableAppsEnabled || incognitoMode) {
            // If we are in incognito, immediately load, we don't want the url to leave the app
            return continueLoadingUrl(view, url, headers)
        }
        if (URLUtil.isAboutUrl(url)) {
            // If this is an about page, immediately load, we don't need to leave the app
            return continueLoadingUrl(view, url, headers)
        }

        return if (isMailOrIntent(url, view) || intentUtils.startActivityForUrl(view, url)) {
            // If it was a mailto: link, or an intent, or could be launched elsewhere, do that
            true
        } else {
            // If none of the special conditions was met, continue with loading the url
            continueLoadingUrl(view, url, headers)
        }
    }

    /**
     * Dlora: a button on the start page. Only the start page this app wrote (in its private files) may use these
     * links; any other page asking is ignored.
     */
    private fun startPageLink(page: String?, link: String) {
        val path = page?.takeIf { it.isStartPageUrl() }?.let { Uri.parse(it).path } ?: return
        if (!File(path).canonicalPath.startsWith(activity.filesDir.canonicalPath + File.separator)) return
        if (link.startsWith(START_ACTION)) {
            Lightning.host?.onStartPageAction(activity, link.removePrefix(START_ACTION).substringBefore('?'))
            return
        }
        // "dlora-shortcut:add?..." is not a hierarchical URI, so Uri cannot read its query; read it on a stand-in.
        val uri = Uri.parse("q://q?" + link.substringAfter('?', ""))
        val target = runCatching { uri.getQueryParameter("url") }.getOrNull()?.takeIf { URLUtil.isNetworkUrl(it) } ?: return
        when (link.removePrefix(START_SHORTCUT).substringBefore('?')) {
            "add" -> appCoroutineScope.launch {
                val title = uri.getQueryParameter("title").orEmpty().ifBlank { target }
                // After the last shortcut, where the page showed it.
                val last = bookmarkRepository.getBookmarksFromFolderSorted(null).filterIsInstance<Bookmark.Entry>().maxOfOrNull { it.position }
                bookmarkRepository.addBookmarkIfNotExists(Bookmark.Entry(target, title, (last ?: -1) + 1, Bookmark.Folder.Root))
            }
            "remove" -> appCoroutineScope.launch {
                bookmarkRepository.findBookmarkForUrl(target)?.let { bookmarkRepository.deleteBookmark(it) }
            }
        }
    }

    private fun continueLoadingUrl(
        webView: WebView,
        url: String,
        headers: Map<String, String>
    ): Boolean {
        if (!URLUtil.isNetworkUrl(url)
            && !URLUtil.isFileUrl(url)
            && !URLUtil.isAboutUrl(url)
            && !URLUtil.isDataUrl(url)
            && !URLUtil.isJavaScriptUrl(url)
        ) {
            return true
        }
        return when {
            headers.isEmpty() -> false
            else -> {
                // Dlora: with the Referer the page would have sent (loadUrl sends none).
                webView.loadUrl(url, LinkPrivacy.withReferer(headers, webView.url, url))
                true
            }
        }
    }

    private fun isWebLink(url: String) = URLUtil.isNetworkUrl(url) || URLUtil.isFileUrl(url) || URLUtil.isAboutUrl(url) ||
        URLUtil.isDataUrl(url) || URLUtil.isJavaScriptUrl(url) || url.startsWith("blob:") || url.isSpecialUrl()

    /** An app link: mail, intent:// (or its browser_fallback_url when no app has it), or any app that takes the scheme. */
    private fun openInApp(view: WebView, url: String): Boolean {
        if (isMailOrIntent(url, view)) return true
        val intent = runCatching { Intent.parseUri(url, Intent.URI_INTENT_SCHEME) }.getOrNull() ?: return false
        intent.addCategory(Intent.CATEGORY_BROWSABLE)
        intent.component = null
        intent.selector = null
        return try { activity.startActivity(intent); true } catch (_: ActivityNotFoundException) { false }
    }

    private fun isMailOrIntent(url: String, view: WebView): Boolean {
        if (url.startsWith("mailto:")) {
            val mailTo = MailTo.parse(url)
            val i = newEmailIntent(mailTo.to, mailTo.subject, mailTo.body, mailTo.cc)
            // Dlora: no mail app must not take the browser down, and the page stays as it was (it reloaded).
            try { activity.startActivity(i) } catch (_: ActivityNotFoundException) { logger.log(TAG, "No mail app") }
            return true
        } else if (url.startsWith("intent://")) {
            val intent = try {
                Intent.parseUri(url, Intent.URI_INTENT_SCHEME)
            } catch (ignored: URISyntaxException) {
                null
            }

            if (intent != null) {
                intent.addCategory(Intent.CATEGORY_BROWSABLE)
                intent.component = null
                intent.selector = null
                try {
                    activity.startActivity(intent)
                } catch (e: ActivityNotFoundException) {
                    // Dlora: the page's own web address for when the app isn't installed ("Open in app" buttons).
                    intent.getStringExtra("browser_fallback_url")?.takeIf { URLUtil.isNetworkUrl(it) }?.let(view::loadUrl)
                        ?: logger.log(TAG, "ActivityNotFoundException")
                }

                return true
            }
        } else if (URLUtil.isFileUrl(url) && !url.isSpecialUrl()) {
            val file = File(url.replace(FILE, ""))

            if (file.exists()) {
                val newMimeType = MimeTypeMap.getSingleton()
                    .getMimeTypeFromExtension(guessFileExtension(file.toString()))

                val intent = Intent(Intent.ACTION_VIEW)
                intent.flags = Intent.FLAG_GRANT_READ_URI_PERMISSION
                val contentUri = FileProvider.getUriForFile(
                    activity,
                    activity.packageName + ".files", // Dlora: the host app's file provider
                    file
                )
                intent.setDataAndType(contentUri, newMimeType)

                try {
                    activity.startActivity(intent)
                } catch (e: Exception) {
                    logger.log(TAG, "Cannot open downloaded file: $url")
                }

            } else {
                activity.snackbar(R.string.message_open_download_fail)
            }
            return true
        }
        return false
    }

    /**
     * Creates a new intent that can launch the email app with a subject, address, body, and cc. It
     * is used to handle mail:to links.
     *
     * @param address The address to send the email to.
     * @param subject The subject of the email.
     * @param body The body of the email.
     * @param cc Extra addresses to CC.
     * @return A valid intent.
     */
    fun newEmailIntent(
        address: String?,
        subject: String?,
        body: String?,
        cc: String?
    ): Intent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:")).apply {
        // Dlora: SENDTO with mailto: offers only mail apps (SEND with a type showed every sharing app).
        putExtra(Intent.EXTRA_EMAIL, arrayOf(address))
        putExtra(Intent.EXTRA_TEXT, body)
        putExtra(Intent.EXTRA_SUBJECT, subject)
        cc?.let { putExtra(Intent.EXTRA_CC, arrayOf(it)) }
    }

    fun guessFileExtension(filename: String): String? {
        val lastIndex = filename.lastIndexOf('.') + 1
        if (lastIndex > 0 && filename.length > lastIndex) {
            return filename.substring(lastIndex)
        }
        return null
    }

    companion object {
        private const val TAG = "UrlHandler"
        private const val START_ACTION = "dlora-action:"
        private const val START_SHORTCUT = "dlora-shortcut:"
    }
}
