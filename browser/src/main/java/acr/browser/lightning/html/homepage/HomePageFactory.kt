package acr.browser.lightning.html.homepage

import acr.browser.lightning.Lightning
import acr.browser.lightning.R
import acr.browser.lightning.compose.toRgbHexString
import acr.browser.lightning.concurrency.CoroutineDispatchers
import acr.browser.lightning.constant.FILE
import acr.browser.lightning.database.Bookmark
import acr.browser.lightning.database.bookmark.BookmarkRepository
import acr.browser.lightning.database.history.HistoryRepository
import acr.browser.lightning.di.GeneratedHtmlDir
import acr.browser.lightning.di.IncognitoMode
import acr.browser.lightning.html.HtmlPageFactory
import acr.browser.lightning.search.SearchEngineProvider
import acr.browser.lightning.theme.ThemeProvider
import acr.browser.lightning.utils.ThreadSafeFileProvider
import android.app.Application
import android.text.TextUtils
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import javax.inject.Inject

/**
 * Dlora's start page: search, shortcuts (the bookmarks in the top folder), what Dlora is downloading, ad blocking and
 * the sites visited last. The page itself is [HomePageReader]'s template; this fills in its {{...}} values.
 */
class HomePageFactory @Inject constructor(
    private val application: Application,
    private val searchEngineProvider: SearchEngineProvider,
    private val homePageReader: HomePageReader,
    private val themeProvider: ThemeProvider,
    private val bookmarkRepository: BookmarkRepository,
    private val historyRepository: HistoryRepository,
    @IncognitoMode private val incognitoMode: Boolean,
    private val coroutineDispatchers: CoroutineDispatchers,
    @GeneratedHtmlDir private val generatedHtmlDir: ThreadSafeFileProvider,
) : HtmlPageFactory {

    override suspend fun buildPage(): String = withContext(coroutineDispatchers.io) {
        val c = themeProvider.colorScheme()
        val shortcuts = bookmarkRepository.getBookmarksFromFolderSorted(null)
            .filterIsInstance<Bookmark.Entry>()
            .take(MAX_SHORTCUTS)
        // A private tab does not show where the user has been.
        val recent = if (incognitoMode) emptyList() else historyRepository.lastHundredVisitedHistoryEntries()
            .filter { it.url.startsWith("http") }
            .distinctBy { it.url }
            .take(MAX_RECENT)

        val values = mapOf(
            "TITLE" to TextUtils.htmlEncode(application.getString(R.string.lightning_sp_title)),
            "BG" to c.surface.hex(),
            "SURFACE" to c.surfaceContainer.hex(),
            "SURFACE_HIGH" to c.surfaceContainerHighest.hex(),
            "ON_SURFACE" to c.onSurface.hex(),
            "MUTED" to c.onSurfaceVariant.hex(),
            "PRIMARY" to c.primary.hex(),
            "ON_PRIMARY" to c.onPrimary.hex(),
            "PRIMARY_CONTAINER" to c.primaryContainer.hex(),
            "ON_PRIMARY_CONTAINER" to c.onPrimaryContainer.hex(),
            "SEARCH" to script(JSONObject.quote(searchEngineProvider.provideSearchEngine().queryUrl)),
            "SHORTCUTS" to script(JSONArray(shortcuts.map { JSONObject().put("title", it.title).put("url", it.url) }).toString()),
            "RECENT" to script(JSONArray(recent.map { JSONObject().put("title", it.title).put("url", it.url) }).toString()),
            "INFO" to script(runCatching { Lightning.host?.startPageInfo(incognitoMode) }.getOrNull() ?: "null"),
            "TEXTS" to script(texts().toString()),
        )
        // Android's regex engine needs the closing braces escaped too.
        val content = Regex("\\{\\{([A-Z_]+)\\}\\}").replace(homePageReader.provideHtml()) { m ->
            values[m.groupValues[1]] ?: m.value
        }
        val page = File(generatedHtmlDir.file(), FILENAME)
        page.writeText(content)
        "$FILE$page"
    }

    private fun texts() = JSONObject().apply {
        listOf(
            "search" to R.string.lightning_sp_search,
            "morning" to R.string.lightning_sp_morning,
            "afternoon" to R.string.lightning_sp_afternoon,
            "evening" to R.string.lightning_sp_evening,
            "paste" to R.string.lightning_sp_paste,
            "downloads" to R.string.action_downloads,
            "scan" to R.string.lightning_sp_scan,
            "private" to R.string.lightning_sp_private,
            "shortcuts" to R.string.lightning_sp_shortcuts,
            "add" to R.string.lightning_sp_add,
            "edit" to R.string.action_edit,
            "done" to R.string.lightning_sp_done,
            "remove" to R.string.lightning_sp_remove,
            "name" to R.string.lightning_sp_name,
            "address" to R.string.lightning_sp_address,
            "cancel" to R.string.action_cancel,
            "save" to R.string.lightning_sp_save,
            "recentDownloads" to R.string.lightning_sp_recent_downloads,
            "recent" to R.string.lightning_sp_recent,
        ).forEach { (key, id) -> put(key, application.getString(id)) }
    }

    private fun androidx.compose.ui.graphics.Color.hex() = "#" + toRgbHexString()

    /** JSON goes inside a script tag, where "</" would end the script early. */
    private fun script(json: String) = json.replace("</", "<\\/")

    companion object {
        const val FILENAME = "homepage.html"

        /** Four rows of four with the "Add" tile. */
        private const val MAX_SHORTCUTS = 15
        private const val MAX_RECENT = 5
    }
}
