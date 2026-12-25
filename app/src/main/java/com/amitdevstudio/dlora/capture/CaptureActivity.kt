package com.amitdevstudio.dlora.capture

import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import com.amitdevstudio.dlora.R
import com.amitdevstudio.dlora.app
import com.amitdevstudio.dlora.web.WebActivity
import com.amitdevstudio.dlora.data.Settings
import com.amitdevstudio.dlora.download.NewDownload
import com.amitdevstudio.dlora.ui.add.AddDownloadDialog
import com.amitdevstudio.dlora.ui.add.AddRequest
import com.amitdevstudio.dlora.ui.theme.DloraTheme
import com.amitdevstudio.dlora.util.Files
import kotlinx.coroutines.launch

/**
 * Catches links other apps share or open with Dlora and shows the add screen on top of them,
 * so the user stays where they were. Torrent files and magnet links go to [onSpecial] when that feature is present.
 */
class CaptureActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: android.content.Context) = super.attachBaseContext(com.amitdevstudio.dlora.util.Lang.wrap(newBase))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (intent.action == ACTION_DOWNLOAD) return automation(intent)
        val request = parse(intent)
        if (request == null) {
            Toast.makeText(this, R.string.no_link_found, Toast.LENGTH_SHORT).show()
            finish()
            return
        }
        onSpecial?.let { if (it(this, intent, request)) return }
        val settings = app.settings
        // A single shared web link may be a page rather than a file: ask whether to download it or browse it.
        val single = Files.links(request.text).singleOrNull()?.takeIf { it.startsWith("http", true) }
        val asks = intent.action == Intent.ACTION_SEND || intent.dataString?.startsWith("dlora:", true) == true
        if (single != null && asks) {
            when (settings.shareAction) {
                "browser" -> return openInBrowser(single, request)
                "now" -> return downloadNow(request)
                "download" -> Unit
                else -> {
                    setContent {
                        DloraTheme(settings.theme, settings.dynamicColor) {
                            var downloading by remember { mutableStateOf(false) }
                            if (downloading) AddDownloadDialog(request, onDismiss = { finish() }) {
                                Toast.makeText(this, R.string.download_added, Toast.LENGTH_SHORT).show()
                            } else LinkChoiceSheet(single, onDismiss = { finish() }) { choice, keep ->
                                when (choice) {
                                    LinkChoice.DOWNLOAD -> {
                                        if (keep) settings.set(Settings.K.SHARE_ACTION, "download")
                                        downloading = true
                                    }
                                    LinkChoice.BROWSER -> {
                                        if (keep) settings.set(Settings.K.SHARE_ACTION, "browser")
                                        openInBrowser(single, request)
                                    }
                                    LinkChoice.OTHER_BROWSER -> openElsewhere(single)
                                    LinkChoice.COPY -> {
                                        Files.copy(this, single)
                                        finish()
                                    }
                                }
                            }
                        }
                    }
                    return
                }
            }
        }
        // "Quick add": no add screen, the same Undo / Open bar as "Download it right away".
        if (settings.skipEditor) return downloadNow(request, start = settings.autoStart)
        setContent {
            DloraTheme(settings.theme, settings.dynamicColor) {
                AddDownloadDialog(request, onDismiss = { finish() }) {
                    Toast.makeText(this, R.string.download_added, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    /**
     * "Download right away": the download starts with the usual settings, and a small bar at the bottom offers Undo
     * and Open for a few seconds; the app underneath stays usable (taps outside the bar go to it).
     */
    private fun downloadNow(request: AddRequest, start: Boolean = true) {
        val settings = app.settings
        window.setLayout(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT)
        window.setGravity(android.view.Gravity.BOTTOM)
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL)
        window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        lifecycleScope.launch {
            val links = Files.links(request.text)
            val ids = links.map { app.downloads.add(NewDownload(it, headers = request.headers, referer = request.referer, start = start)) }
            val name = links.first().substringBefore('?').substringBefore('#').trimEnd('/').substringAfterLast('/')
                .ifBlank { Uri.parse(links.first()).host.orEmpty() }.let(Uri::decode)
            setContent {
                DloraTheme(settings.theme, settings.dynamicColor) {
                    AddedBar(if (start) R.string.share_now_added else R.string.download_added, name,
                        onUndo = { app.downloads.delete(ids, withFiles = true); finish() },
                        onOpen = {
                            startActivity(Intent(this@CaptureActivity, com.amitdevstudio.dlora.MainActivity::class.java)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))
                            finish()
                        },
                        onTimeout = { finish() })
                }
            }
        }
    }

    private fun openInBrowser(link: String, request: AddRequest) {
        WebActivity.open(this, link)
        finish()
    }

    /** Any other browser on the phone, without Dlora's own entries in the list. */
    private fun openElsewhere(link: String) {
        val view = Intent(Intent.ACTION_VIEW, Uri.parse(link))
        val ours = arrayOf(".browser.WebLinks", ".capture.DownloadLinks", ".browser.BrowserLauncher").map { ComponentName(packageName, packageName + it) }
        runCatching {
            startActivity(Intent.createChooser(view, getString(R.string.link_choice_other)).putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS, ours.toTypedArray()))
        }.onFailure { Toast.makeText(this, R.string.no_app_to_open, Toast.LENGTH_SHORT).show() }
        finish()
    }

    private fun parse(intent: Intent): AddRequest? {
        // A file the browser caught: its name, page and login headers come along.
        if (intent.action == ACTION_BROWSER) return intent.getStringExtra(EXTRA_URL)?.let { url ->
            AddRequest(url, fileName = intent.getStringExtra(EXTRA_NAME), nameIsGuess = !intent.getBooleanExtra(EXTRA_NAME_CHOSEN, false),
                referer = intent.getStringExtra(EXTRA_PAGE),
                pageTitle = intent.getStringExtra(EXTRA_TITLE),
                login = com.amitdevstudio.dlora.web.HttpLogins.forUrl(url),
                headers = com.amitdevstudio.dlora.data.db.parseHeaders(intent.getStringExtra(EXTRA_HEADERS).orEmpty()))
        }
        val text = when (intent.action) {
            Intent.ACTION_SEND -> intent.getStringExtra(Intent.EXTRA_TEXT) ?: intent.getStringExtra(Intent.EXTRA_SUBJECT)
            // dlora:https://example.com/file and dlora://https://… both carry the real link after the scheme.
            Intent.ACTION_VIEW -> intent.dataString?.let { if (it.startsWith("dlora:", true)) it.substring(6).trimStart('/').let(Uri::decode) else it }
            else -> null
        } ?: return null
        if (intent.data?.scheme == "content" || intent.data?.scheme == "file") return AddRequest(text)
        val links = Files.links(text)
        if (links.isEmpty()) return null
        val referer = intent.getStringExtra(Intent.EXTRA_REFERRER)?.takeIf { it.startsWith("http") }
            ?: (intent.getParcelableExtra<Uri>(Intent.EXTRA_REFERRER))?.toString()?.takeIf { it.startsWith("http") }
        return AddRequest(links.joinToString("\n"), referer = referer)
    }

    /**
     * Public automation API (Tasker, other apps): adds a download without showing anything.
     * Extras: url (required), name, folder, headers ("Name: value" lines), start (default true).
     */
    private fun automation(i: Intent) {
        val url = i.getStringExtra("url") ?: i.dataString
        if (url.isNullOrBlank() || Files.links(url).isEmpty() && !url.startsWith("magnet:")) {
            setResult(RESULT_CANCELED)
            finish()
            return
        }
        val headers = com.amitdevstudio.dlora.data.db.parseHeaders(i.getStringExtra("headers").orEmpty())
        lifecycleScope.launch {
            val id = app.downloads.add(
                NewDownload(url, fileName = i.getStringExtra("name"), dir = i.getStringExtra("folder"), headers = headers,
                    start = i.getBooleanExtra("start", true), kind = if (url.startsWith("magnet:")) com.amitdevstudio.dlora.data.db.Kind.TORRENT else com.amitdevstudio.dlora.data.db.Kind.HTTP),
            )
            setResult(RESULT_OK, Intent().putExtra("id", id))
            finish()
        }
    }

    companion object {
        const val ACTION_DOWNLOAD = "com.amitdevstudio.dlora.action.DOWNLOAD"
        private const val ACTION_BROWSER = "com.amitdevstudio.dlora.action.BROWSER_DOWNLOAD"
        private const val EXTRA_URL = "url"
        private const val EXTRA_NAME = "name"
        private const val EXTRA_HEADERS = "headers"
        private const val EXTRA_PAGE = "page"
        private const val EXTRA_NAME_CHOSEN = "name_chosen"
        private const val EXTRA_TITLE = "title"

        /** The add screen for a file Dlora's browser caught (also from the incognito process). */
        /** [nameChosen]: the page itself named the file (a download="name" link), so the add screen keeps it. */
        fun fromBrowser(context: android.content.Context, url: String, name: String?, headers: Map<String, String>, page: String?, title: String?,
                        nameChosen: Boolean = false): Intent =
            Intent(context, CaptureActivity::class.java).setAction(ACTION_BROWSER).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra(EXTRA_URL, url).putExtra(EXTRA_NAME, name).putExtra(EXTRA_PAGE, page).putExtra(EXTRA_TITLE, title)
                .putExtra(EXTRA_NAME_CHOSEN, nameChosen)
                .putExtra(EXTRA_HEADERS, headers.entries.joinToString("\n") { "${it.key}: ${it.value}" })

        /** Torrent/stream features claim the intent here; return true when handled (they finish the activity). */
        var onSpecial: ((CaptureActivity, Intent, AddRequest) -> Boolean)? = null
    }
}
