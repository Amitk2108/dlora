package com.amitdevstudio.dlora.download

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.amitdevstudio.dlora.R
import com.amitdevstudio.dlora.app

/** Quick Settings tile: shows how many downloads run; a tap pauses them all, or starts paused ones. */
class DloraTile : TileService() {
    override fun onStartListening() = refresh()

    override fun onClick() {
        val m = app.downloads
        if (m.activeCount() > 0) m.pauseAll() else m.startAll()
        qsTile?.let { it.state = if (m.activeCount() > 0) Tile.STATE_INACTIVE else Tile.STATE_ACTIVE; it.updateTile() }
    }

    private fun refresh() {
        val tile = qsTile ?: return
        val n = app.downloads.activeCount()
        tile.state = if (n > 0) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = getString(R.string.app_name)
        if (android.os.Build.VERSION.SDK_INT >= 29) tile.subtitle = if (n > 0) resources.getQuantityString(R.plurals.downloading_n, n, n) else getString(R.string.tile_idle)
        tile.updateTile()
    }
}
