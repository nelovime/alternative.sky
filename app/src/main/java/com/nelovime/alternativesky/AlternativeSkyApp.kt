package com.nelovime.alternativesky

import android.app.Application
import com.nelovime.alternativesky.notifications.BackgroundMonitor
import com.nelovime.alternativesky.notifications.NotificationHelper
import org.maplibre.android.MapLibre

class AlternativeSkyApp : Application() {
    override fun onCreate() {
        super.onCreate()
        MapLibre.getInstance(this)
        NotificationHelper.ensureChannels(this)
        BackgroundMonitor.ensureScheduled(this)
    }
}
