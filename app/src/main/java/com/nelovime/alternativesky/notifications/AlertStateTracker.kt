package com.nelovime.alternativesky.notifications

import android.content.Context
import com.nelovime.alternativesky.data.AlertLevel
import com.nelovime.alternativesky.data.AppSound
import com.nelovime.alternativesky.data.NetworkMode
import com.nelovime.alternativesky.data.NetworkStatusInfo
import com.nelovime.alternativesky.data.RadarStateSnapshot
import com.nelovime.alternativesky.data.SettingsStore
import com.nelovime.alternativesky.data.SkySettings

object AlertStateTracker {

    fun maybeNotifyWhitelistMode(
        context: Context,
        store: SettingsStore,
        settings: SkySettings,
        net: NetworkStatusInfo
    ) {
        if (!settings.notifyWhitelistMode) return
        if (net.mode != NetworkMode.WHITELIST_SUSPECTED) return
        val now = System.currentTimeMillis()
        val last = store.getLastWhitelistNotifiedAt()
        if (now - last < 30 * 60_000L) return

        store.setLastWhitelistNotifiedAt(now)
        NotificationHelper.showCalmNotification(
            context = context,
            settings = settings,
            sound = AppSound.OFFLINE,
            title = "Подозрение на «белые списки»",
            body = "Другие сайты недоступны. Переключено на локальные данные и доступный кэш — возможна ошибка или задержка.",
            notificationId = 9002,
            isCriticalOrClose = false
        )
    }

    fun processSnapshot(
        context: Context,
        store: SettingsStore,
        settings: SkySettings,
        snapshot: RadarStateSnapshot
    ) {
        val currentLevels = snapshot.regions.mapValues { it.value.level.severity }
        val currentCloseRegions = snapshot.regions.values
            .filter { it.level.isThreat && it.distanceKm > 0 && it.distanceKm <= settings.closeRadiusKm }
            .map { it.regionName }
            .toSet()
        val currentClosedAirports = snapshot.airports
            .filter { it.closed }
            .map { it.key }
            .toSet()
        val currentCarpetRegions = snapshot.regions.values
            .filter { it.hasCarpet }
            .map { it.regionName }
            .toSet()

        if (!store.hasInitializedTracker()) {
            store.saveTrackerSnapshot(currentLevels, currentCloseRegions, currentClosedAirports, currentCarpetRegions)
            return
        }

        val prevLevels = store.loadTrackedRegionLevels()
        val prevCloseRegions = store.loadTrackedCloseRegions()
        val prevClosedAirports = store.loadTrackedClosedAirports()
        val prevCarpetRegions = store.loadTrackedCarpetRegions()
        val notifiedAirportRegions = mutableSetOf<String>()

        // 1. Check nearby closed airports (План «Ковёр») first to avoid duplicating with region-carpet alerts
        if (settings.notifyAirports) {
            val newClosed = currentClosedAirports - prevClosedAirports
            newClosed.forEach { key ->
                val airport = snapshot.airports.firstOrNull { it.key == key } ?: return@forEach
                if (airport.distanceKm <= settings.farRadiusKm) {
                    if (airport.region.isNotEmpty()) {
                        notifiedAirportRegions += airport.region
                    }
                    NotificationHelper.showCalmNotification(
                        context = context,
                        settings = settings,
                        sound = AppSound.AIRPORT,
                        title = "Аэропорт ${airport.name} · план «Ковёр»",
                        body = "Введены временные ограничения на полёты (~${airport.distanceKm} км от вас).",
                        notificationId = ("airport_$key").hashCode(),
                        isCriticalOrClose = false,
                        regionName = airport.region.takeIf { it.isNotEmpty() }
                    )
                }
            }
        }

        // 2. Check close proximity threats within user's configured closeRadiusKm
        if (settings.notifyCloseProximity) {
            val newClose = currentCloseRegions - prevCloseRegions
            newClose.forEach { regionName ->
                val info = snapshot.regions[regionName] ?: return@forEach
                NotificationHelper.showCalmNotification(
                    context = context,
                    settings = settings,
                    sound = AppSound.CLOSE,
                    title = "Рядом с городом ${settings.homeCityName}",
                    body = "Активность в радиусе ${info.distanceKm} км ($regionName, направление ${info.bearing}). На всякий случай перейдите подальше от окон.",
                    notificationId = ("close_$regionName").hashCode(),
                    isCriticalOrClose = true,
                    regionName = regionName
                )
            }
        }

        // 3. Check watched regions transitions (including plan «Ковёр» added on top of active threat)
        settings.watchedRegions.forEach { region ->
            val prevSev = prevLevels[region] ?: AlertLevel.CALM.severity
            val nowRegion = snapshot.regions[region]
            val nowLevel = nowRegion?.level ?: AlertLevel.CALM
            val nowSev = nowLevel.severity
            val alreadyNotifiedClose = settings.notifyCloseProximity && region in currentCloseRegions

            if (nowSev > prevSev) {
                val distPart = nowRegion?.takeIf { it.distanceKm > 0 }
                    ?.let { " (~${it.distanceKm} км от вас)" }
                    .orEmpty()
                val carpetSuffix = if (nowRegion?.hasCarpet == true) " + план «Ковёр»" else ""
                when (nowLevel) {
                    AlertLevel.CRITICAL -> if (settings.notifyCritical) {
                        NotificationHelper.showCalmNotification(
                            context = context,
                            settings = settings,
                            sound = AppSound.CLOSE,
                            title = "Важное предупреждение · $region",
                            body = "${nowRegion?.combinedStatusLabel() ?: "Повышенный уровень угрозы"}$distPart. Перейдите в безопасное помещение.",
                            notificationId = ("region_$region").hashCode(),
                            isCriticalOrClose = true,
                            regionName = region
                        )
                    }
                    AlertLevel.UAV_DANGER -> if (settings.notifyDroneDanger && !alreadyNotifiedClose) {
                        NotificationHelper.showCalmNotification(
                            context = context,
                            settings = settings,
                            sound = AppSound.UAV,
                            title = "${nowRegion?.combinedStatusLabel() ?: "Обстановка БПЛА"} · $region",
                            body = "Зафиксирована активность БПЛА$carpetSuffix$distPart. Держитесь подальше от окон.",
                            notificationId = ("region_$region").hashCode(),
                            isCriticalOrClose = false,
                            regionName = region
                        )
                    }
                    AlertLevel.ATTENTION -> if (settings.notifyAttention) {
                        NotificationHelper.showCalmNotification(
                            context = context,
                            settings = settings,
                            sound = AppSound.ATTENTION,
                            title = "${nowRegion?.combinedStatusLabel() ?: "Режим внимания"} · $region",
                            body = "Предварительное предупреждение$carpetSuffix$distPart. Ситуация отслеживается.",
                            notificationId = ("region_$region").hashCode(),
                            isCriticalOrClose = false,
                            regionName = region
                        )
                    }
                    else -> Unit
                }
            } else if (
                nowSev == prevSev &&
                nowSev >= AlertLevel.ATTENTION.severity &&
                region in currentCarpetRegions &&
                region !in prevCarpetRegions &&
                region !in notifiedAirportRegions
            ) {
                if (settings.notifyAirports || settings.notifyDroneDanger || settings.notifyAttention || settings.notifyCritical) {
                    val distPart = nowRegion?.takeIf { it.distanceKm > 0 }
                        ?.let { " (~${it.distanceKm} км от вас)" }
                        .orEmpty()
                    NotificationHelper.showCalmNotification(
                        context = context,
                        settings = settings,
                        sound = AppSound.AIRPORT,
                        title = "${nowRegion?.combinedStatusLabel() ?: "План «Ковёр»"} · $region",
                        body = "К текущему режиму добавлены авиационные ограничения$distPart.",
                        notificationId = ("carpet_$region").hashCode(),
                        isCriticalOrClose = false,
                        regionName = region
                    )
                }
            } else if (prevSev >= AlertLevel.ATTENTION.severity && nowSev < AlertLevel.ATTENTION.severity) {
                if (settings.notifyAllClear) {
                    NotificationHelper.showCalmNotification(
                        context = context,
                        settings = settings,
                        sound = AppSound.ALL_CLEAR,
                        title = "Отбой · $region",
                        body = "Режим ограничений снят, небо чистое.",
                        notificationId = ("clear_$region").hashCode(),
                        isCriticalOrClose = false,
                        regionName = region
                    )
                }
            }
        }

        store.saveTrackerSnapshot(currentLevels, currentCloseRegions, currentClosedAirports, currentCarpetRegions)
    }
}
