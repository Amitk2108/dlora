package acr.browser.lightning.settings.screens

import acr.browser.lightning.R
import acr.browser.lightning.device.BuildInfo
import acr.browser.lightning.device.BuildType
import acr.browser.lightning.resources.ResourceProvider
import acr.browser.lightning.settings.framework.ClickableOnClick
import acr.browser.lightning.settings.framework.ClickableState
import acr.browser.lightning.settings.framework.SettingsFrameworkState
import acr.browser.lightning.settings.navigation.SettingsNavigation
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.SettingsSuggest
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Tune
import javax.inject.Inject

class RootSettingsScreen @Inject constructor(
    private val resourceProvider: ResourceProvider,
    private val buildInfo: BuildInfo,
) {
    fun createSettingsFrameworkState(): SettingsFrameworkState = SettingsFrameworkState(
        title = resourceProvider.stringResource(R.string.lightning_st_title),
        content = listOf(
            // Dlora: ad blocking is set up in Dlora's own ad-block screen, not Lightning's hosts-file page.
            ClickableState(
                title = resourceProvider.stringResource(R.string.settings_general),
                summary = { resourceProvider.stringResource(R.string.lightning_st_general_sum) },
                onClick = ClickableOnClick.Navigate(SettingsNavigation.GENERAL),
                icon = androidx.compose.material.icons.Icons.Default.Tune,
            ),
            ClickableState(
                title = resourceProvider.stringResource(R.string.bookmark_settings),
                summary = { resourceProvider.stringResource(R.string.lightning_st_bookmarks_sum) },
                onClick = ClickableOnClick.Navigate(SettingsNavigation.BOOKMARK),
                icon = androidx.compose.material.icons.Icons.Default.Bookmarks,
            ),
            ClickableState(
                title = resourceProvider.stringResource(R.string.settings_display),
                summary = { resourceProvider.stringResource(R.string.lightning_st_display_sum) },
                onClick = ClickableOnClick.Navigate(SettingsNavigation.DISPLAY),
                icon = androidx.compose.material.icons.Icons.Default.TextFields,
            ),
            ClickableState(
                title = resourceProvider.stringResource(R.string.settings_privacy),
                summary = { resourceProvider.stringResource(R.string.lightning_st_privacy_sum) },
                onClick = ClickableOnClick.Navigate(SettingsNavigation.PRIVACY),
                icon = androidx.compose.material.icons.Icons.Default.Shield,
            ),
            ClickableState(
                title = resourceProvider.stringResource(R.string.settings_advanced),
                summary = { resourceProvider.stringResource(R.string.lightning_st_advanced_sum) },
                onClick = ClickableOnClick.Navigate(SettingsNavigation.ADVANCED),
                icon = androidx.compose.material.icons.Icons.Default.SettingsSuggest,
            ),
            // Dlora: no About or FAQ page here; Dlora's own settings have them.
        ) + if (buildInfo.buildType == BuildType.DEBUG) {
            listOf(
                ClickableState(
                    title = resourceProvider.stringResource(R.string.debug_title),
                    onClick = ClickableOnClick.Navigate(SettingsNavigation.DEBUG),
                )
            )
        } else {
            emptyList()
        }
    )
}
