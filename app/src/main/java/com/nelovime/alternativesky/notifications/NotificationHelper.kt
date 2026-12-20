package com.nelovime.alternativesky.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.nelovime.alternativesky.MainActivity
import com.nelovime.alternativesky.R
import com.nelovime.alternativesky.data.AppSound
import com.nelovime.alternativesky.data.SettingsStore
import com.nelovime.alternativesky.data.SkySettings
import com.nelovime.alternativesky.data.SoundProfile
import java.util.Calendar

object NotificationHelper {

    const val EXTRA_REGION_NAME = "extra_region_name"
    private const val GROUP_ALERTS = "alternative_sky_alerts"

    fun ensureChannels(
        context: Context,
        settings: SkySettings = SettingsStore.get(context).current()
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val audioAttrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        // Remove legacy _v1/_v2 channels so Android refreshes cached quieter audio URIs
        SoundProfile.entries.forEach { profile ->
            AppSound.entries.filter { it != AppSound.WELCOME }.forEach { sound ->
                nm.deleteNotificationChannel("alt_sky_${profile.id}_${sound.key}_v1")
                nm.deleteNotificationChannel("alt_sky_${profile.id}_${sound.key}_v2")
            }
        }
        nm.deleteNotificationChannel("alt_sky_quiet_v1")
        nm.deleteNotificationChannel("alt_sky_quiet_v2")

        // Create clean active channels for current (profile, vibration) so vibration toggle works on Android 8+
        val profile = settings.soundProfile
        val vibEnabled = settings.vibrationEnabled
        val vibSuffix = if (vibEnabled) " · вибрация" else " · без вибрации"
        val kinds = listOf(
            Triple(AppSound.ATTENTION, "Внимание (${profile.title}$vibSuffix)", NotificationManager.IMPORTANCE_DEFAULT),
            Triple(AppSound.UAV, "Обстановка БПЛА (${profile.title}$vibSuffix)", NotificationManager.IMPORTANCE_DEFAULT),
            Triple(AppSound.CLOSE, "Ближняя зона и важное (${profile.title}$vibSuffix)", NotificationManager.IMPORTANCE_HIGH),
            Triple(AppSound.AIRPORT, "Аэропорты (${profile.title}$vibSuffix)", NotificationManager.IMPORTANCE_DEFAULT),
            Triple(AppSound.ALL_CLEAR, "Отбой опасности (${profile.title}$vibSuffix)", NotificationManager.IMPORTANCE_DEFAULT),
            Triple(AppSound.OFFLINE, "Статус связи (${profile.title}$vibSuffix)", NotificationManager.IMPORTANCE_LOW)
        )
        kinds.forEach { (sound, name, importance) ->
            val id = channelId(profile, sound, vibEnabled)
            if (nm.getNotificationChannel(id) == null) {
                val ch = NotificationChannel(id, name, importance).apply {
                    description = sound.description
                    setSound(SoundManager.soundUriFor(context, sound, profile), audioAttrs)
                    enableVibration(vibEnabled && (sound == AppSound.CLOSE || sound == AppSound.UAV || sound == AppSound.ATTENTION || sound == AppSound.AIRPORT))
                }
                nm.createNotificationChannel(ch)
            }
        }

        // Silent channel for night quiet hours
        val silentId = silentChannelId()
        if (nm.getNotificationChannel(silentId) == null) {
            nm.createNotificationChannel(
                NotificationChannel(silentId, "Тихие часы", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "Беззвучные уведомления в ночное время"
                    setSound(null, null)
                    enableVibration(false)
                }
            )
        }
    }

    fun openChannelSettings(
        context: Context,
        settings: SkySettings,
        sound: AppSound = AppSound.UAV
    ) {
        ensureChannels(context, settings)
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                putExtra(Settings.EXTRA_CHANNEL_ID, channelId(settings.soundProfile, sound, settings.vibrationEnabled))
            }
        } else {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            }
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        }
    }

    fun isInsideQuietHours(settings: SkySettings, nowCal: Calendar = Calendar.getInstance()): Boolean {
        if (!settings.quietHoursEnabled) return false
        val hour = nowCal.get(Calendar.HOUR_OF_DAY)
        val start = settings.quietStartHour
        val end = settings.quietEndHour
        return if (start == end) {
            false
        } else if (start < end) {
            hour in start until end
        } else {
            hour >= start || hour < end
        }
    }

    fun showCalmNotification(
        context: Context,
        settings: SkySettings,
        sound: AppSound,
        title: String,
        body: String,
        notificationId: Int,
        isCriticalOrClose: Boolean = false,
        regionName: String? = null
    ) {
        if (!hasNotificationPermission(context)) return
        ensureChannels(context, settings)

        val quiet = isInsideQuietHours(settings)
        if (quiet && !isCriticalOrClose) {
            return
        }
        if (quiet && isCriticalOrClose && !settings.quietAllowCritical) {
            return
        }

        val chId = if (quiet) silentChannelId() else channelId(settings.soundProfile, sound, settings.vibrationEnabled)

        val tapIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            if (!regionName.isNullOrBlank()) {
                putExtra(EXTRA_REGION_NAME, regionName)
            }
        }
        val pi = PendingIntent.getActivity(
            context,
            notificationId,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, chId)
            .setSmallIcon(R.drawable.ic_notif_sky)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setColor(0xFF8B5CF6.toInt())
            .setGroup(GROUP_ALERTS)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .setPriority(
                if (isCriticalOrClose && !quiet) NotificationCompat.PRIORITY_HIGH
                else NotificationCompat.PRIORITY_DEFAULT
            )

        if (quiet || !settings.vibrationEnabled) {
            builder.setVibrate(longArrayOf(0L))
        }

        runCatching {
            NotificationManagerCompat.from(context).notify(notificationId, builder.build())
        }
    }

    private fun channelId(profile: SoundProfile, sound: AppSound, vibrationEnabled: Boolean): String =
        "alt_sky_${profile.id}_${sound.key}_${if (vibrationEnabled) "vib" else "novib"}_v3"

    private fun silentChannelId(): String = "alt_sky_quiet_v3"
}
