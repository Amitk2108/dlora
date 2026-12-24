package acr.browser.lightning.browser.compose

import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Checkbox
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.platform.LocalContext
import android.app.Activity
import acr.browser.lightning.HostMenuItem
import acr.browser.lightning.Lightning
import acr.browser.lightning.BrowserUiEvent
import acr.browser.lightning.R
import acr.browser.lightning.browser.BrowserComposeState
import acr.browser.lightning.browser.BrowserPresenter
import acr.browser.lightning.browser.menu.MenuSelection
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.PopupProperties

@Composable
fun BrowserOverflowMenu(presenter: BrowserPresenter, browserViewState: BrowserComposeState) {
    Box {
        var dropDownExpanded by remember { mutableStateOf(false) }
        val context = LocalContext.current
        IconButton(onClick = {
            // Dlora: the host app's own menu sheet when it has one.
            if ((context as? Activity)?.let { Lightning.host?.onMenuButton(it) } != true) dropDownExpanded = !dropDownExpanded
        }) {
            Icon(
                painter = painterResource(R.drawable.more),
                contentDescription = "more"
            )
        }
        val hostMenu = if (dropDownExpanded) (LocalContext.current as? Activity)?.let { activity ->
            Lightning.host?.menu(activity, browserViewState.isIncognito)
        }.orEmpty() else emptyList()
        if (hostMenu.isNotEmpty()) {
            val activity = LocalContext.current as Activity
            HostMenu(hostMenu, onDismiss = { dropDownExpanded = false }) { id ->
                dropDownExpanded = false
                if (id.startsWith("lightning:")) presenter.onEvent(lightningEvent(id.removePrefix("lightning:")))
                else Lightning.host?.onMenuItem(activity, id)
            }
            return@Box
        }
        DropdownMenu(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .defaultMinSize(minWidth = 175.dp),
            shape = MaterialTheme.shapes.small,
            properties = PopupProperties(focusable = true, clippingEnabled = false),
            expanded = dropDownExpanded,
            onDismissRequest = { dropDownExpanded = false }
        ) {
            DropdownMenuItem(
                text = { DropdownText(stringResource(R.string.action_new_tab)) },
                onClick = {
                    presenter.onEvent(BrowserUiEvent.MenuClick(MenuSelection.NEW_TAB))
                    dropDownExpanded = false
                }
            )
            if (!browserViewState.isIncognito) {
                DropdownMenuItem(
                    text = { DropdownText(stringResource(R.string.action_incognito)) },
                    onClick = {
                        presenter.onEvent(BrowserUiEvent.MenuClick(MenuSelection.NEW_INCOGNITO_TAB))
                        dropDownExpanded = false
                    }
                )
            }
            if (browserViewState.enableFullMenu) {
                DropdownMenuItem(
                    text = { DropdownText(stringResource(R.string.action_share)) },
                    onClick = {
                        presenter.onEvent(BrowserUiEvent.MenuClick(MenuSelection.SHARE))
                        dropDownExpanded = false
                    }
                )
            }
            if (!browserViewState.isIncognito) {
                DropdownMenuItem(
                    text = { DropdownText(stringResource(R.string.action_history)) },
                    onClick = {
                        presenter.onEvent(BrowserUiEvent.MenuClick(MenuSelection.HISTORY))
                        dropDownExpanded = false
                    }
                )
                DropdownMenuItem(
                    text = { DropdownText(stringResource(R.string.action_downloads)) },
                    onClick = {
                        presenter.onEvent(BrowserUiEvent.MenuClick(MenuSelection.DOWNLOADS))
                        dropDownExpanded = false
                    }
                )
            }
            DropdownMenuItem(
                text = { DropdownText(stringResource(R.string.action_find)) },
                onClick = {
                    presenter.onEvent(BrowserUiEvent.MenuClick(MenuSelection.FIND))
                    dropDownExpanded = false
                }
            )
            if (browserViewState.enableFullMenu) {
                DropdownMenuItem(
                    text = { DropdownText(stringResource(R.string.action_copy)) },
                    onClick = {
                        presenter.onEvent(BrowserUiEvent.MenuClick(MenuSelection.COPY_LINK))
                        dropDownExpanded = false
                    }
                )
                if (!browserViewState.isIncognito) {
                    DropdownMenuItem(
                        text = { DropdownText(stringResource(R.string.action_add_to_homescreen)) },
                        onClick = {
                            presenter.onEvent(BrowserUiEvent.MenuClick(MenuSelection.ADD_TO_HOME))
                            dropDownExpanded = false
                        }
                    )
                }
            }
            DropdownMenuItem(
                text = { DropdownText(stringResource(R.string.action_bookmarks)) },
                onClick = {
                    presenter.onEvent(BrowserUiEvent.MenuClick(MenuSelection.BOOKMARKS))
                    dropDownExpanded = false
                }
            )
            if (browserViewState.enableFullMenu && !browserViewState.isIncognito) {
                DropdownMenuItem(
                    text = { DropdownText(stringResource(R.string.action_add_bookmark)) },
                    onClick = {
                        presenter.onEvent(BrowserUiEvent.MenuClick(MenuSelection.ADD_BOOKMARK))
                        dropDownExpanded = false
                    }
                )
            }
            if (!browserViewState.isIncognito) {
                DropdownMenuItem(
                    text = { DropdownText(stringResource(R.string.settings)) },
                    onClick = {
                        presenter.onEvent(BrowserUiEvent.MenuClick(MenuSelection.SETTINGS))
                        dropDownExpanded = false
                    }
                )
            }
        }
    }
}

/** Dlora: the host app's button beside the address bar, if it has one. */
@Composable
fun HostToolbarButton(browserViewState: BrowserComposeState) {
    Lightning.host?.toolbarButton?.invoke(browserViewState.displayUrl, browserViewState.progress)
}

/** Dlora: the host app's full menu: a row of icons, then every action with its icon and check box. */
@Composable
private fun HostMenu(items: List<HostMenuItem>, onDismiss: () -> Unit, onClick: (String) -> Unit) {
    DropdownMenu(
        modifier = Modifier.widthIn(min = 260.dp),
        shape = MaterialTheme.shapes.medium,
        // Kept inside the screen (it scrolls), so the top row never hides under the status bar.
        properties = PopupProperties(focusable = true),
        expanded = true,
        onDismissRequest = onDismiss,
    ) {
        val row = items.filter { it.topRow }
        if (row.isNotEmpty()) Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            row.forEach { item ->
                IconButton(onClick = { onClick(item.id) }) {
                    item.icon?.let { Icon(it, item.label, tint = if (item.checked == true) MaterialTheme.colorScheme.primary else LocalContentColor.current) }
                }
            }
        }
        items.filterNot { it.topRow }.forEach { item ->
            DropdownMenuItem(
                text = { DropdownText(item.label) },
                leadingIcon = item.icon?.let { { Icon(it, null) } },
                trailingIcon = item.checked?.let { on -> { Checkbox(checked = on, onCheckedChange = { onClick(item.id) }) } },
                onClick = { onClick(item.id) },
            )
        }
    }
}

internal fun lightningEvent(name: String): BrowserUiEvent = when (name) {
    "BACK_ARROW" -> BrowserUiEvent.BackClick
    "FORWARD_ARROW" -> BrowserUiEvent.ForwardClick
    "RELOAD" -> BrowserUiEvent.RefreshOrStopClick
    "STAR" -> BrowserUiEvent.StarClick
    "DESKTOP" -> BrowserUiEvent.ToggleDesktopAgentClick
    "TABS" -> BrowserUiEvent.TabCountClick
    "HOME" -> BrowserUiEvent.HomeClick
    else -> BrowserUiEvent.MenuClick(MenuSelection.valueOf(name))
}

@Composable
private fun DropdownText(text: String) = Text(
    text = text,
    style = MaterialTheme.typography.bodyMedium
)
