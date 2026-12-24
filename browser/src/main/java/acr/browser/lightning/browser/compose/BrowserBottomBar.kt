package acr.browser.lightning.browser.compose

import acr.browser.lightning.R
import acr.browser.lightning.browser.BrowserComposeState
import acr.browser.lightning.browser.BrowserPresenter
import acr.browser.lightning.BrowserUiEvent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

/**
 * Dlora: the bar under the page. Home, new tab, a big search button in the middle that opens the address box,
 * bookmarks and tabs. It steps aside while the keyboard or the full-screen search is open.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BrowserBottomBar(browserViewState: BrowserComposeState, presenter: BrowserPresenter, visible: Boolean = true) {
    AnimatedVisibility(
        visible = visible && !WindowInsets.isImeVisible && !browserViewState.isSearchBarExpanded,
        enter = expandVertically(expandFrom = Alignment.Top),
        exit = shrinkVertically(shrinkTowards = Alignment.Top),
    ) {
        Surface(color = MaterialTheme.colorScheme.surface) {
            Column {
                HorizontalDivider()
                Row(
                    modifier = Modifier.fillMaxWidth().height(60.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BarButton(R.drawable.ic_action_home, R.string.lightning_bb_home) {
                        presenter.onEvent(BrowserUiEvent.HomeClick)
                    }
                    BarButton(R.drawable.ic_action_plus, R.string.action_new_tab) {
                        presenter.onEvent(BrowserUiEvent.NewTabClick)
                    }
                    Row(Modifier.weight(1.4f), horizontalArrangement = Arrangement.Center) {
                        FilledTonalButton(
                            onClick = { presenter.onEvent(BrowserUiEvent.SearchBarExpandedOrCollapsed(expanded = true)) },
                            shape = RoundedCornerShape(50),
                            modifier = Modifier.height(44.dp).width(84.dp),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_search),
                                contentDescription = stringResource(R.string.lightning_sp_search),
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                    BarButton(R.drawable.ic_bookmark, R.string.action_bookmarks) {
                        presenter.onEvent(lightningEvent("BOOKMARKS"))
                    }
                    Row(Modifier.weight(1f), horizontalArrangement = Arrangement.Center) {
                        TabCountButton(browserViewState) { presenter.onEvent(BrowserUiEvent.TabCountClick) }
                    }
                }
            }
        }
    }
}

@Composable
private fun RowScope.BarButton(icon: Int, label: Int, onClick: () -> Unit) {
    Row(Modifier.weight(1f), horizontalArrangement = Arrangement.Center) {
        IconButton(onClick = onClick) {
            Icon(painter = painterResource(icon), contentDescription = stringResource(label))
        }
    }
}
