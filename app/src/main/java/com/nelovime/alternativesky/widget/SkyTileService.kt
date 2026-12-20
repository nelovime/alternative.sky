package com.nelovime.alternativesky.widget

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.nelovime.alternativesky.MainActivity
import com.nelovime.alternativesky.R
import com.nelovime.alternativesky.data.AlertLevel
import com.nelovime.alternativesky.data.SettingsStore
import com.nelovime.alternativesky.notifications.BackgroundMonitor

class SkyTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        renderTile()
    }

    override fun onClick() {
        super.onClick()
        BackgroundMonitor.enqueueImmediateCheck(this)
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pi = PendingIntent.getActivity(
                this,
                7701,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            startActivityAndCollapse(pi)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(openIntent)
        }
    }

    private fun renderTile() {
        val tile = qsTile ?: return
        val summary = SettingsStore.get(this).loadWidgetSummary()
        tile.label = summary.statusLabel
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = "${summary.cityName} · рег: ${summary.activeRegionsCount}"
        }
        tile.icon = Icon.createWithResource(this, R.drawable.ic_notif_sky)
        tile.state = if (summary.severity >= AlertLevel.ATTENTION.severity) {
            Tile.STATE_ACTIVE
        } else {
            Tile.STATE_INACTIVE
        }
        tile.updateTile()
    }

    companion object {
        fun requestUpdate(context: Context) {
            runCatching {
                requestListeningState(
                    context.applicationContext,
                    ComponentName(context.applicationContext, SkyTileService::class.java)
                )
            }
        }
    }
}
