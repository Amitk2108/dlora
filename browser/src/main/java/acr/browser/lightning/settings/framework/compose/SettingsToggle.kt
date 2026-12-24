package acr.browser.lightning.settings.framework.compose

import acr.browser.lightning.settings.framework.SettingsToggleState
import androidx.compose.foundation.clickable
import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier

/** Dlora: a switch row in Dlora's settings style. */
@Composable
fun SettingsToggle(
    state: SettingsToggleState,
    onToggle: (Boolean) -> Unit
) {
    var toggleState by remember { mutableStateOf(state.isChecked) }
    SettingsRow(
        enabled = state.enabled,
        title = state.title,
        summary = state.summary,
        icon = null,
        modifier = Modifier.clickable(enabled = state.enabled) {
            toggleState = !toggleState
            onToggle(toggleState)
        },
    ) {
        Switch(
            enabled = state.enabled,
            checked = toggleState,
            onCheckedChange = {
                toggleState = it
                onToggle(toggleState)
            }
        )
    }
}
