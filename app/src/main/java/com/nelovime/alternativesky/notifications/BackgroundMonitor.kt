package com.nelovime.alternativesky.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.nelovime.alternativesky.data.AlertLevel
import com.nelovime.alternativesky.data.NetworkMode
import com.nelovime.alternativesky.data.PollingMode
import com.nelovime.alternativesky.data.RadarRepository
import com.nelovime.alternativesky.data.RadarStateSnapshot
import com.nelovime.alternativesky.data.SettingsStore
import com.nelovime.alternativesky.data.SkySettings
import com.nelovime.alternativesky.widget.SkyWidgetProvider
import java.util.concurrent.TimeUnit

class AlertMonitorWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val store = SettingsStore.get(applicationContext)
        val settings = store.current()

        val outcome = RadarRepository.fetchStateWithWhitelistCheck(
            context = applicationContext,
            settings = settings,
            forceProbe = false,
            isBackground = true
        )
        if (outcome.networkStatus.mode == NetworkMode.WHITELIST_SUSPECTED) {
            AlertStateTracker.maybeNotifyWhitelistMode(applicationContext, store, settings, outcome.networkStatus)
        }
        if (outcome.networkStatus.radarApiReachable) {
            store.setLastPollStatusOfflineNotified(false)
            AlertStateTracker.processSnapshot(applicationContext, store, settings, outcome.snapshot)
            val prefs = applicationContext.getSharedPreferences(BackgroundMonitor.PREFS_NAME, Context.MODE_PRIVATE)
            val prevRev = prefs.getLong(BackgroundMonitor.KEY_LAST_WIDGET_REV, -1L)
            if (outcome.snapshot.stateRev <= 0L || outcome.snapshot.stateRev != prevRev) {
                if (outcome.snapshot.stateRev > 0L) {
                    prefs.edit().putLong(BackgroundMonitor.KEY_LAST_WIDGET_REV, outcome.snapshot.stateRev).apply()
                }
                SkyWidgetProvider.updateAll(applicationContext)
            }
            BackgroundMonitor.scheduleAdaptiveAlarm(applicationContext, settings, outcome.snapshot)
        } else {
            // Back off cleanly when offline or server unreachable instead of waking the radio every few minutes
            BackgroundMonitor.cancelAdaptiveAlarm(applicationContext)
        }
        return Result.success()
    }
}

class MonitorAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        BackgroundMonitor.enqueueImmediateCheck(context)
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        BackgroundMonitor.ensureScheduled(context)
    }
}

object BackgroundMonitor {

    internal const val PREFS_NAME = "alternative_sky_monitor"
    internal const val KEY_LAST_WIDGET_REV = "last_widget_state_rev"
    private const val KEY_SCHEDULED_INTERVAL_MIN = "scheduled_interval_min"
    private const val PERIODIC_WORK_NAME = "alternative_sky_periodic_monitor"
    private const val ONE_TIME_WORK_NAME = "alternative_sky_adaptive_check"
    private const val ALARM_REQUEST_CODE = 4091

    fun ensureScheduled(context: Context) {
        val appCtx = context.applicationContext
        val settings = SettingsStore.get(appCtx).current()
        val intervalMin = settings.pollingMode.intervalMinutes.coerceAtLeast(15L)

        val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val prevIntervalMin = prefs.getLong(KEY_SCHEDULED_INTERVAL_MIN, -1L)

        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        // OS-batched periodic work (15 min or 30 min): zero permanent notification, minimal battery use
        val periodic = PeriodicWorkRequestBuilder<AlertMonitorWorker>(intervalMin, TimeUnit.MINUTES)
            .setConstraints(constraints)
            .build()

        val policy = if (prevIntervalMin == intervalMin) {
            ExistingPeriodicWorkPolicy.KEEP
        } else {
            ExistingPeriodicWorkPolicy.UPDATE
        }
        WorkManager.getInstance(appCtx).enqueueUniquePeriodicWork(
            PERIODIC_WORK_NAME,
            policy,
            periodic
        )
        if (prevIntervalMin != intervalMin) {
            prefs.edit().putLong(KEY_SCHEDULED_INTERVAL_MIN, intervalMin).apply()
        }

        // Only use wake-up alarms when an active nearby/watched threat is present
        if (settings.pollingMode != PollingMode.ADAPTIVE) {
            cancelAdaptiveAlarm(appCtx)
        }
    }

    fun enqueueImmediateCheck(context: Context) {
        val appCtx = context.applicationContext
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val req = OneTimeWorkRequestBuilder<AlertMonitorWorker>()
            .setConstraints(constraints)
            .build()
        WorkManager.getInstance(appCtx).enqueueUniqueWork(
            ONE_TIME_WORK_NAME,
            ExistingWorkPolicy.REPLACE,
            req
        )
    }

    fun cancelAdaptiveAlarm(context: Context) {
        val appCtx = context.applicationContext
        val alarmManager = appCtx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pi = PendingIntent.getBroadcast(
            appCtx,
            ALARM_REQUEST_CODE,
            Intent(appCtx, MonitorAlarmReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        alarmManager.cancel(pi)
    }

    /**
     * Returns wake-up alarm delay in minutes for active nearby/watched danger in ADAPTIVE mode,
     * or null when OS-batched WorkManager (15–30 min) should handle polling alone to save battery.
     */
    internal fun computeAdaptiveAlarmDelayMinutes(
        settings: SkySettings,
        snapshot: RadarStateSnapshot?,
        isQuietHoursNow: Boolean
    ): Long? {
        if (settings.pollingMode != PollingMode.ADAPTIVE || snapshot == null) return null
        if (isQuietHoursNow && !settings.quietAllowCritical) return null
        val anyAlertEnabled = settings.notifyCritical ||
            settings.notifyDroneDanger ||
            settings.notifyCloseProximity ||
            settings.notifyAttention
        if (!anyAlertEnabled) return null

        var hasCloseOrWatchedCritical = false
        var hasCloseOrWatchedUav = false
        for (region in snapshot.regions.values) {
            val isRelevant = region.regionName in settings.watchedRegions ||
                region.distanceKm in 1..settings.closeRadiusKm
            if (!isRelevant) continue
            if (region.level == AlertLevel.CRITICAL) {
                hasCloseOrWatchedCritical = true
                break
            }
            if (region.level == AlertLevel.UAV_DANGER) {
                hasCloseOrWatchedUav = true
            }
        }
        return when {
            hasCloseOrWatchedCritical -> 5L
            hasCloseOrWatchedUav && !isQuietHoursNow -> 8L
            else -> null
        }
    }

    fun scheduleAdaptiveAlarm(
        context: Context,
        settings: SkySettings,
        snapshot: RadarStateSnapshot?
    ) {
        val appCtx = context.applicationContext
        val delayMinutes = computeAdaptiveAlarmDelayMinutes(
            settings = settings,
            snapshot = snapshot,
            isQuietHoursNow = NotificationHelper.isInsideQuietHours(settings)
        )
        if (delayMinutes == null) {
            cancelAdaptiveAlarm(appCtx)
            return
        }

        val alarmManager = appCtx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pi = PendingIntent.getBroadcast(
            appCtx,
            ALARM_REQUEST_CODE,
            Intent(appCtx, MonitorAlarmReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val triggerAt = System.currentTimeMillis() + TimeUnit.MINUTES.toMillis(delayMinutes)
        runCatching {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
        }
    }
}
