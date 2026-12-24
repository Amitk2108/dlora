package acr.browser.lightning.browser

import acr.browser.lightning.BrowserUiEvent
import acr.browser.lightning.IncognitoBrowserActivity
import acr.browser.lightning.ThemableActivity
import acr.browser.lightning.browser.keys.KeyEventAdapter
import acr.browser.lightning.browser.search.IntentExtractor
import acr.browser.lightning.browser.tab.TabPager
import acr.browser.lightning.browser.ui.TabConfiguration
import acr.browser.lightning.compose.BrowserTheme
import acr.browser.lightning.di.injector
import acr.browser.lightning.search.SuggestionsModel
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.ActivityInfo
import android.os.Bundle
import android.view.KeyEvent
import android.widget.FrameLayout
import androidx.activity.addCallback
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Named

/**
 * The base browser activity that governs the browsing experience for both default and incognito
 * browsers.
 */
abstract class BrowserActivity : ThemableActivity(), BrowserContract.View {

    @Suppress("ConvertLambdaToReference")
    private val launcher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { presenter.onEvent(BrowserUiEvent.FileChooserResult(it)) }

    @Inject
    internal lateinit var keyEventAdapter: KeyEventAdapter

    @Inject
    internal lateinit var presenter: BrowserPresenter

    @Inject
    internal lateinit var tabPager: TabPager

    @Inject
    internal lateinit var webUtils: acr.browser.lightning.utils.WebUtils

    @Inject
    internal lateinit var exitCleanup: acr.browser.lightning.browser.cleanup.ExitCleanup

    @Inject
    internal lateinit var appCoroutineScope: acr.browser.lightning.concurrency.AppCoroutineScope

    @Inject
    internal lateinit var bookmarkRepository: acr.browser.lightning.database.bookmark.BookmarkRepository

    @Inject
    internal lateinit var intentExtractor: IntentExtractor

    @Named("tab")
    @Inject
    internal lateinit var tabConfigurationProvider: StateFlow<@JvmSuppressWildcards TabConfiguration?>

    @Inject
    internal lateinit var suggestionsModel: SuggestionsModel

    override fun onCreate(savedInstanceState: Bundle?) {

        val browserFrame = FrameLayout(this)
        val customFrame = FrameLayout(this)
        injector.browserComponentBuilder()
            .activity(this)
            .incognitoMode(this is IncognitoBrowserActivity)
            .browserFrame(browserFrame)
            .customFrame(customFrame)
            .initialIntent(intent.takeIf { savedInstanceState == null })
            .build()
            .inject(this)

        super.onCreate(savedInstanceState)

        setContent {
            val currentState = presenter.state.collectAsMutableState(
                produceState = { BrowserComposeState(it) },
                updateFrom = { updateFrom(it) }
            )

            BrowserTheme(appThemeStateFlow) {
                BrowserScreen(
                    tabConfigurationProvider,
                    useBlackStatusBarStateFlow,
                    currentState,
                    presenter,
                    browserFrame,
                    customFrame,
                    suggestionsModel
                )
                if (currentState.showCustomView) {
                    requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_USER_LANDSCAPE
                    setFullscreen(enabled = true, immersive = true)
                } else {
                    requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                    setFullscreen(enabled = false, immersive = false)
                }
            }
        }

        presenter.onViewAttached(this)

        tabPager.longPressListener = { id, longPress ->
            presenter.onEvent(BrowserUiEvent.PageLongPress(id, longPress))
        }

        onBackPressedDispatcher.addCallback {
            presenter.onEvent(BrowserUiEvent.NavigateBack)
        }
    }

    @SuppressLint("StateFlowValueCalledInComposition")
    @Composable
    fun <T, R> StateFlow<T>.collectAsMutableState(
        produceState: (T) -> R,
        updateFrom: R.(T) -> Unit
    ): R {
        val state = remember { produceState(value) }
        LaunchedEffect(null) {
            collectLatest {
                state.updateFrom(it)
            }
        }
        return state
    }

    override fun onNewIntent(intent: Intent) {
        intentExtractor.extractUrlFromIntent(intent)?.let {
            presenter.onEvent(BrowserUiEvent.NewAction(it))
        }
        super.onNewIntent(intent)
    }

    override fun onDestroy() {
        super.onDestroy()
        presenter.onViewDetached()
    }

    override fun onResume() {
        super.onResume()
        preferFastestRefreshRate()
        presenter.onViewShown()
    }

    /**
     * Dlora: pages scroll at the screen's top refresh rate (90, 120 Hz...). Some phones keep an app at 60 Hz unless
     * it asks; this asks for the fastest mode at the current resolution.
     */
    private fun preferFastestRefreshRate() {
        val screen = (if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) display
            else @Suppress("DEPRECATION") windowManager.defaultDisplay) ?: return
        val now = screen.mode
        val best = screen.supportedModes.filter { it.physicalWidth == now.physicalWidth && it.physicalHeight == now.physicalHeight }
            .maxByOrNull { it.refreshRate } ?: return
        if (window.attributes.preferredDisplayModeId != best.modeId) {
            window.attributes = window.attributes.also { it.preferredDisplayModeId = best.modeId }
        }
    }

    /**
     * Dlora: "clear on exit" ran only from Lightning's own close-browser choice; closing the screen any other way (the
     * menu's Close, finishing from another screen) skipped it. Now it runs whenever this screen closes for good.
     */
    override fun onStop() {
        super.onStop()
        if (isFinishing) appCoroutineScope.launch { exitCleanup.cleanUp() }
    }

    override fun onPause() {
        super.onPause()
        presenter.onViewHidden()
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        return keyEventAdapter.adaptKeyEvent(event)?.let {
            presenter.onEvent(BrowserUiEvent.KeyComboClick(it))
            true
        } ?: super.onKeyUp(keyCode, event)
    }

    /**
     * Dlora: runs one of Lightning's own actions for the host app's menu: a MenuSelection name, or BACK_ARROW,
     * FORWARD_ARROW, RELOAD, STAR, DESKTOP, TABS, HOME.
     */
    fun runLightningAction(name: String) = presenter.onEvent(acr.browser.lightning.browser.compose.lightningEvent(name))

    /** Dlora: every open tab as (address, title), in tab order. */
    fun tabLinks(): List<Pair<String, String>> = presenter.openTabs()

    /** Dlora: adds every open web page to the bookmarks; returns how many were new. */
    suspend fun bookmarkAllTabs(): Int = tabLinks().filter { it.first.startsWith("http") }.distinctBy { it.first }.count { (url, title) ->
        val last = bookmarkRepository.getBookmarksFromFolderSorted(null)
            .filterIsInstance<acr.browser.lightning.database.Bookmark.Entry>().maxOfOrNull { it.position } ?: -1
        bookmarkRepository.addBookmarkIfNotExists(
            acr.browser.lightning.database.Bookmark.Entry(url, title.ifBlank { url }, last + 1, acr.browser.lightning.database.Bookmark.Folder.Root)
        )
    }

    /** Dlora: closes every tab and the browser; the next start is a fresh start page. */
    fun closeAllTabsAndExit() = presenter.onEvent(BrowserUiEvent.CloseBrowser(0, BrowserContract.CloseTabEvent.CLOSE_ALL))

    /** Dlora: wipes what the browser keeps, each part only when asked. */
    suspend fun clearBrowsingData(history: Boolean, cookies: Boolean, cache: Boolean, siteData: Boolean) {
        if (history) webUtils.clearHistory()
        if (cookies) webUtils.clearCookies()
        if (cache) webUtils.clearCache()
        if (siteData) webUtils.clearWebStorage()
    }

    /**
     * @see BrowserContract.View.showFileChooser
     */
    override fun showFileChooser(intent: Intent) {
        launcher.launch(intent)
    }

    private fun setFullscreen(enabled: Boolean, immersive: Boolean) {
        WindowCompat.getInsetsController(window, window.decorView).apply {
            if (enabled) {
                systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                if (immersive) {
                    hide(WindowInsetsCompat.Type.systemBars())
                } else {
                    hide(WindowInsetsCompat.Type.statusBars())
                }
            } else {
                systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_DEFAULT
                show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    // TODO: Animate color change
//    private fun animateColorChange(color: Int) {
//        if (!userPreferencesDataStore.colorModeEnabled.get() || userPreferencesDataStore.useTheme.get() != AppTheme.LIGHT || isIncognito()) {
//            return
//        }
//        val adapter = tabsAdapter as? DesktopTabRecyclerViewAdapter
//        val colorAnimator = ColorAnimator(defaultColor)
//        binding.toolbar.startAnimation(
//            colorAnimator.animateTo(
//                color
//            ) { mainColor, secondaryColor ->
//                if (userPreferencesDataStore.tabConfiguration.get() != TabConfiguration.DESKTOP) {
//                    backgroundDrawable.color = mainColor
//                    window.setBackgroundDrawable(backgroundDrawable)
//                } else {
//                    adapter?.updateForegroundTabColor(mainColor)
//                }
//                binding.toolbar.setBackgroundColor(mainColor)
//                binding.searchContainer.background?.tint(secondaryColor)
//            })
//    }
}
