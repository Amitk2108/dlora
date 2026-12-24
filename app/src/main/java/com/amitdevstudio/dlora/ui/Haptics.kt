package com.amitdevstudio.dlora.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.amitdevstudio.dlora.app

/**
 * One feel per kind of touch, using Android's own haptic patterns (so a phone with a good motor plays crisp ticks,
 * not one long buzz): click to open, tick for steps and tabs, on/off for switches, confirm when something is done,
 * reject when something is refused, a heavier thud for long-press. Follows the "Touch vibration" setting and the
 * phone's own touch-feedback setting.
 */
class Haptics(private val feedback: HapticFeedback, private val enabled: Boolean) {
    private fun play(type: HapticFeedbackType) {
        if (enabled) feedback.performHapticFeedback(type)
    }

    /** Opening a menu, a sheet, a row. */
    fun click() = play(HapticFeedbackType.ContextClick)

    /** A small step: +/- buttons, slider positions. */
    fun tick() = play(HapticFeedbackType.SegmentFrequentTick)

    /** Switching tabs, picking one option of several. */
    fun segment() = play(HapticFeedbackType.SegmentTick)

    fun toggle(on: Boolean) = play(if (on) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)

    /** Something happened: download added, started, finished, saved, deleted. */
    fun confirm() = play(HapticFeedbackType.Confirm)

    /** Something was refused: a blocked pop-up, nothing to add. */
    fun reject() = play(HapticFeedbackType.Reject)

    fun longPress() = play(HapticFeedbackType.LongPress)
}

@Composable
fun rememberHaptics(): Haptics {
    val context = LocalContext.current
    val feedback = LocalHapticFeedback.current
    val settings = context.app.settings
    val version by settings.changes.collectAsStateWithLifecycle()
    val enabled = remember(version) { settings.haptics }
    return remember(feedback, enabled) { Haptics(feedback, enabled) }
}
