package com.amitdevstudio.dlora.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** Icons Material does not have. */
object DloraIcons {
    /** A horseshoe magnet (the sign people know for torrents and magnet links): two pole tips over a U. */
    val Magnet: ImageVector by lazy {
        ImageVector.Builder(name = "Magnet", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
            .addPath(addPathNodes("M4,3h5v3.5h-5z M15,3h5v3.5h-5z"), fill = SolidColor(Color.Black))
            .addPath(addPathNodes("M4,8h5v5a3,3 0 0,0 6,0v-5h5v5a8,8 0 0,1 -16,0z"), fill = SolidColor(Color.Black))
            .build()
    }
}
