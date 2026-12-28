package com.joyal.swyplauncher.service

import android.content.Intent
import android.service.quicksettings.TileService
import androidx.core.content.edit
import com.joyal.swyplauncher.data.source.SettingsStore
import com.joyal.swyplauncher.ui.AssistActivity

class SwypLauncherTileService : TileService() {

    override fun onTileAdded() {
        super.onTileAdded()
        setAdded(true)
    }

    // Only a tile that is in the panel listens. Android may have restored it there by itself.
    override fun onStartListening() {
        super.onStartListening()
        if (!SettingsStore.open(this).getBoolean(SettingsStore.KEY_TILE_ADDED, false)) setAdded(true)
    }

    override fun onTileRemoved() {
        super.onTileRemoved()
        setAdded(false)
    }

    private fun setAdded(isAdded: Boolean) =
        SettingsStore.open(this).edit { putBoolean(SettingsStore.KEY_TILE_ADDED, isAdded) }

    override fun onClick() {
        super.onClick()
        val intent = Intent(this, AssistActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        startActivityAndCollapse(
            android.app.PendingIntent.getActivity(
                this,
                0,
                intent,
                android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE
            )
        )
    }
}
