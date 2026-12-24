package com.amitdevstudio.dlora.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.amitdevstudio.dlora.util.Category

/** True on dark backgrounds (dark or black theme), whatever the system setting. */
@Composable
fun isDarkScheme() = MaterialTheme.colorScheme.surface.luminance() < 0.5f

/**
 * One bright colour per file type, so a list of downloads reads at a glance: video red, music purple, images green,
 * documents blue, archives amber, apps green, torrents cyan. Lighter shades on dark backgrounds keep the contrast.
 */
@Composable
fun Category.tint(): Color {
    val dark = isDarkScheme()
    return when (this) {
        Category.VIDEO -> if (dark) Color(0xFFF87171) else Color(0xFFDC2626)
        Category.AUDIO -> if (dark) Color(0xFFC084FC) else Color(0xFF9333EA)
        Category.IMAGE -> if (dark) Color(0xFF34D399) else Color(0xFF059669)
        Category.DOCUMENT -> if (dark) Color(0xFF60A5FA) else Color(0xFF2563EB)
        Category.ARCHIVE -> if (dark) Color(0xFFFBBF24) else Color(0xFFD97706)
        Category.APP -> if (dark) Color(0xFF4ADE80) else Color(0xFF16A34A)
        Category.TORRENT -> if (dark) Color(0xFF22D3EE) else Color(0xFF0891B2)
        Category.OTHER -> if (dark) Color(0xFF94A3B8) else Color(0xFF64748B)
    }
}

/** Status colours used next to the file colours: finished, failed, paused. */
object StatusColors {
    @Composable fun done() = if (isDarkScheme()) Color(0xFF4ADE80) else Color(0xFF15803D)
    @Composable fun failed() = MaterialTheme.colorScheme.error
    @Composable fun waiting() = if (isDarkScheme()) Color(0xFFFBBF24) else Color(0xFFB45309)
}
