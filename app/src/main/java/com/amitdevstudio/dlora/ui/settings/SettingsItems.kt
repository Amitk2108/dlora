package com.amitdevstudio.dlora.ui.settings

import com.amitdevstudio.dlora.ui.rememberHaptics
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.amitdevstudio.dlora.R

/** A titled group of settings in one rounded container (items separated by thin gaps). */
@Composable
fun Group(title: String, content: @Composable ColumnScope.() -> Unit) {
    val section = LocalSettingsSection.current
    if (section != null && section != title && LocalSettingsQuery.current.isBlank()) return
    val query = LocalSettingsQuery.current
    if (query.isNotBlank()) {
        // Searching: one flat list of the matching items; a group whose name matches shows all of them.
        val all = title.contains(query.trim(), ignoreCase = true)
        CompositionLocalProvider(LocalSettingsQuery provides if (all) "" else query) { Column(Modifier.padding(horizontal = 16.dp), content = content) }
        return
    }
    Text(
        title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 28.dp, end = 28.dp, top = 24.dp, bottom = 8.dp),
    )
    Column(
        Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow),
        content = content,
    )
}

@Composable
internal fun Leading(icon: ImageVector?) {
    if (icon == null) return
    Box(Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer), contentAlignment = Alignment.Center) {
        Icon(icon, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer)
    }
    Spacer(Modifier.width(16.dp))
}

@Composable
fun ClickItem(title: String, summary: String? = null, icon: ImageVector? = null, onClick: () -> Unit) {
    if (filteredOut(title, summary)) return
    val haptics = rememberHaptics()
    Row(Modifier.fillMaxWidth().clickable { haptics.click(); onClick() }.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Leading(icon)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            summary?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}

@Composable
fun SwitchItem(title: String, summary: String? = null, checked: Boolean, icon: ImageVector? = null, onChange: (Boolean) -> Unit) {
    if (filteredOut(title, summary)) return
    val haptics = rememberHaptics()
    Row(
        // One toggle for the whole row, so screen readers announce a single switch.
        Modifier.fillMaxWidth().toggleable(checked, role = Role.Switch, onValueChange = { haptics.toggle(it); onChange(it) }).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Leading(icon)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            summary?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked, onCheckedChange = null)
    }
}

/** A slider that saves when the finger lifts, so the engine is not reconfigured on every step. */
@Composable
fun SliderItem(title: String, value: Int, range: IntRange, icon: ImageVector? = null, label: (Int) -> String = { it.toString() }, onChange: (Int) -> Unit) {
    if (filteredOut(title, null)) return
    var v by remember(value) { mutableFloatStateOf(value.toFloat()) }
    val haptics = rememberHaptics()
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Leading(icon)
        Column(Modifier.weight(1f)) {
            Row {
                Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                Text(label(Math.round(v)), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            }
            Slider(
                // A tick each time the value moves to the next whole step, like a dial.
                value = v, onValueChange = { if (Math.round(it) != Math.round(v)) haptics.tick(); v = it },
                onValueChangeFinished = { haptics.confirm(); onChange(Math.round(v)) },
                valueRange = range.first.toFloat()..range.last.toFloat(), steps = if (range.last - range.first <= 10) range.last - range.first - 1 else 0,
            )
        }
    }
}

@Composable
fun <T> ChoiceItem(title: String, options: List<Pair<T, String>>, selected: T, icon: ImageVector? = null, onSelect: (T) -> Unit) {
    if (filteredOut(title, options.firstOrNull { it.first == selected }?.second)) return
    var open by remember { mutableStateOf(false) }
    val haptics = rememberHaptics()
    ClickItem(title, options.firstOrNull { it.first == selected }?.second ?: selected.toString(), icon) { open = true }
    if (open) AlertDialog(
        onDismissRequest = { open = false },
        icon = icon?.let { { Icon(it, null) } },
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                options.forEach { (value, label) ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).selectable(value == selected) { haptics.segment(); onSelect(value); open = false }
                            .padding(vertical = 12.dp, horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(value == selected, onClick = null)
                        Spacer(Modifier.width(12.dp))
                        Text(label, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { open = false }) { Text(stringResource(R.string.close)) } },
    )
}

@Composable
fun TextItem(title: String, value: String, hint: String? = null, icon: ImageVector? = null, empty: String? = null, onSave: (String) -> Unit) {
    if (filteredOut(title, value.ifBlank { empty.orEmpty() })) return
    var open by remember { mutableStateOf(false) }
    var text by remember(value) { mutableStateOf(value) }
    // [empty] is what the row says while nothing is set; the edit box itself starts blank.
    ClickItem(title, value.ifBlank { empty ?: hint ?: stringResource(R.string.default_value) }, icon) { open = true }
    if (open) AlertDialog(
        onDismissRequest = { open = false },
        title = { Text(title) },
        text = { OutlinedTextField(text, { text = it }, singleLine = false, maxLines = 4, placeholder = { hint?.let { Text(it) } }) },
        confirmButton = { TextButton(onClick = { onSave(text.trim()); open = false }) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onClick = { open = false }) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
fun GroupSpacer() = Spacer(Modifier.height(8.dp))

/** What the settings search box holds; blank shows everything. */
val LocalSettingsQuery = compositionLocalOf { "" }

/** The one settings section on screen (its title), or null for all of them. */
val LocalSettingsSection = compositionLocalOf<String?> { null }

@Composable
internal fun filteredOut(title: String, summary: String?): Boolean {
    val q = LocalSettingsQuery.current.trim()
    return q.isNotEmpty() && !title.contains(q, ignoreCase = true) && summary?.contains(q, ignoreCase = true) != true
}
