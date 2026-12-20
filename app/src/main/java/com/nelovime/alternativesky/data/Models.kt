package com.nelovime.alternativesky.data

enum class AlertLevel(val severity: Int, val calmLabel: String, val calmHeadline: String) {
    CALM(0, "Угроз нет", "Небо чистое"),
    ALL_CLEAR(1, "Отбой", "Ограничения сняты"),
    AIRPORT_CARPET(2, "План «Ковёр»", "Ограничения в аэропорту"),
    ATTENTION(3, "Внимание", "Повышенное внимание"),
    UAV_DANGER(4, "Опасность БПЛА", "Зафиксирована активность БПЛА"),
    CRITICAL(5, "Критично", "Ракетная / воздушная тревога");

    val isThreat: Boolean
        get() = severity >= ATTENTION.severity
}

enum class NetworkMode {
    ONLINE,
    WHITELIST_SUSPECTED,
    OFFLINE
}

data class NetworkStatusInfo(
    val mode: NetworkMode = NetworkMode.ONLINE,
    val radarApiReachable: Boolean = true,
    val foreignTilesReachable: Boolean = true,
    val whitelistReachable: Boolean = true,
    val ruTilesReachable: Boolean = true,
    val usingBackupMirror: Boolean = false,
    val usingCachedData: Boolean = false,
    val cachedAtMillis: Long = 0L,
    val message: String = ""
)

enum class SoundProfile(val id: String, val title: String, val subtitle: String) {
    CALM("calm", "Мягкий", "Бархатные мягкие ноты, комфортно для ушей"),
    SYSTEM("system", "Системный", "Стандартный звук уведомлений устройства"),
    TACTICAL("tactical", "Чёткий", "Чистые радарные сигналы без резкости");

    companion object {
        fun fromId(id: String?): SoundProfile = entries.firstOrNull { it.id == id } ?: CALM
    }
}

enum class PollingMode(val id: String, val title: String, val subtitle: String, val intervalMinutes: Long) {
    ADAPTIVE("adaptive", "Умный (5–15 мин)", "15 мин в покое; 5–8 мин при угрозе рядом или в отслеживаемых", 15L),
    BALANCED("balanced", "Обычный (15 мин)", "Щадящая проверка без лишних пробуждений", 15L),
    ECO("eco", "Экономный (30 мин)", "Минимальный расход батареи", 30L);

    companion object {
        fun fromId(id: String?): PollingMode = entries.firstOrNull { it.id == id } ?: ADAPTIVE
    }
}

enum class AppSound(val key: String, val title: String, val description: String) {
    WELCOME("welcome", "Приветствие", "Короткий сигнал при запуске"),
    ATTENTION("attention", "Режим внимания", "Предварительное предупреждение"),
    UAV("uav", "Обстановка БПЛА", "Появление БПЛА в зоне"),
    CLOSE("close", "Ближняя зона", "Активность рядом с вашим городом"),
    ALL_CLEAR("all_clear", "Отбой", "Снятие ограничений"),
    AIRPORT("airport", "План «Ковёр»", "Ограничения в аэропорту"),
    OFFLINE("offline", "Связь / Белые списки", "Сбой сети или переход на белые списки")
}

data class GeoCity(
    val name: String,
    val region: String,
    val lat: Double,
    val lon: Double
)

data class DistrictInfo(
    val gid: String,
    val name: String,
    val region: String,
    val level: AlertLevel,
    val sourceText: String,
    val lastEventTs: Long
)

data class SourceReport(
    val sourceId: String,
    val label: String,
    val level: AlertLevel,
    val hasCarpet: Boolean,
    val sourceText: String,
    val typeTags: List<String> = emptyList()
)

data class RegionAlert(
    val regionName: String,
    val level: AlertLevel,
    val hasBpla: Boolean,
    val hasRocket: Boolean,
    val hasPvo: Boolean,
    val hasAttention: Boolean,
    val hasAviation: Boolean = false,
    val lastEventTs: Long,
    val sourceText: String,
    val calmSummary: String,
    val distanceKm: Int,
    val bearing: String,
    val etaMinutes: Int?,
    val districts: List<DistrictInfo> = emptyList(),
    val cityMarkers: List<CityMarker> = emptyList(),
    val closedAirports: List<AirportStatus> = emptyList(),
    val typeTags: List<String> = emptyList(),
    val sourceReports: List<SourceReport> = emptyList()
) {
    val hasCarpet: Boolean
        get() = hasAviation || closedAirports.isNotEmpty() || level == AlertLevel.AIRPORT_CARPET

    fun combinedStatusLabel(): String = when (level) {
        AlertLevel.CRITICAL -> when {
            hasBpla && hasCarpet -> "Критично · БПЛА и Ковёр"
            hasCarpet -> "Критично и Ковёр"
            hasBpla -> "Критично · БПЛА"
            else -> level.calmLabel
        }
        AlertLevel.UAV_DANGER -> if (hasCarpet) "Опасность БПЛА и Ковёр" else level.calmLabel
        AlertLevel.ATTENTION -> if (hasCarpet) "Внимание и Ковёр" else level.calmLabel
        AlertLevel.AIRPORT_CARPET -> AlertLevel.AIRPORT_CARPET.calmLabel
        AlertLevel.ALL_CLEAR -> if (hasCarpet) "Отбой · Ковёр действует" else level.calmLabel
        AlertLevel.CALM -> if (hasCarpet) AlertLevel.AIRPORT_CARPET.calmLabel else level.calmLabel
    }
}

data class CityMarker(
    val key: String,
    val name: String,
    val region: String,
    val lat: Double,
    val lon: Double,
    val level: AlertLevel,
    val hasRocket: Boolean,
    val lastEventTs: Long,
    val sourceText: String,
    val distanceKm: Int,
    val bearing: String,
    val etaMinutes: Int?,
    val typeTags: List<String> = emptyList()
)

data class AirportStatus(
    val key: String,
    val name: String,
    val city: String,
    val lat: Double,
    val lon: Double,
    val closed: Boolean,
    val lastEventTs: Long,
    val sourceText: String,
    val distanceKm: Int,
    val bearing: String,
    val region: String = ""
)

data class FlightDirection(
    val fromName: String,
    val fromLat: Double,
    val fromLon: Double,
    val toName: String,
    val toLat: Double? = null,
    val toLon: Double? = null,
    val text: String,
    val ts: Long,
    val isRocket: Boolean = false
)

data class FeedEvent(
    val id: String,
    val text: String,
    val calmSummary: String,
    val timeLabel: String,
    val ts: Long,
    val sourceId: String,
    val sourceLabel: String,
    val regionName: String?,
    val distanceKm: Int?,
    val bearing: String?,
    val etaMinutes: Int?,
    val level: AlertLevel,
    val isAirport: Boolean = false,
    val hasBpla: Boolean = false,
    val channel: String = ""
) {
    fun combinedLabel(): String = when (level) {
        AlertLevel.CRITICAL -> when {
            hasBpla && isAirport -> "Критично · БПЛА и Ковёр"
            isAirport -> "Критично и Ковёр"
            hasBpla -> "Критично · БПЛА"
            else -> level.calmLabel
        }
        AlertLevel.UAV_DANGER -> if (isAirport) "Опасность БПЛА и Ковёр" else level.calmLabel
        AlertLevel.ATTENTION -> if (isAirport) "Внимание и Ковёр" else level.calmLabel
        AlertLevel.ALL_CLEAR -> if (isAirport) "Отбой · Ковёр действует" else level.calmLabel
        else -> level.calmLabel
    }
}

data class ForecastItem(
    val name: String,
    val region: String,
    val lat: Double,
    val lon: Double,
    val probability: Double,
    val distanceKm: Int
)

data class SourceInfo(
    val id: String,
    val label: String
)

data class RadarStateSnapshot(
    val hasLoadedOnce: Boolean = false,
    val fetchedAtMillis: Long = System.currentTimeMillis(),
    val stateRev: Long = 0L,
    val pollIntervalSec: Int = 35,
    val serviceMessage: String = "",
    val regions: Map<String, RegionAlert> = emptyMap(),
    val cities: List<CityMarker> = emptyList(),
    val districtsByRegion: Map<String, List<DistrictInfo>> = emptyMap(),
    val airports: List<AirportStatus> = emptyList(),
    val directions: List<FlightDirection> = emptyList(),
    val feedEvents: List<FeedEvent> = emptyList(),
    val forecasts: List<ForecastItem> = emptyList(),
    val sources: List<SourceInfo> = emptyList(),
    val activeThreatRegionsCount: Int = 0,
    val activeCityMarkersCount: Int = 0,
    val closedAirportsCount: Int = 0,
    val feedFailover: Boolean = false,
    val feedType: String = "",
    val bridgeAlertText: String? = null,
    val seaMarkersCount: Int = 0,
    val routeMarkersCount: Int = 0
)

data class SkySettings(
    val homeCityName: String = "Пермь",
    val homeLat: Double = 58.0105,
    val homeLon: Double = 56.2502,
    val watchedRegions: Set<String> = setOf(
        "Пермский край",
        "Удмуртия",
        "Татарстан",
        "Башкортостан"
    ),
    val notifyDroneDanger: Boolean = true,
    val notifyAttention: Boolean = true,
    val notifyCritical: Boolean = true,
    val notifyCloseProximity: Boolean = true,
    val notifyAirports: Boolean = true,
    val notifyAllClear: Boolean = true,
    val notifyWhitelistMode: Boolean = true,
    val autoWhitelistMode: Boolean = true,
    val forceWhitelistMode: Boolean = false,
    val customMirrorUrl: String = "",
    val closeRadiusKm: Int = 150,
    val farRadiusKm: Int = 850,
    val soundProfile: SoundProfile = SoundProfile.CALM,
    val soundVolume: Float = 0.78f,
    val vibrationEnabled: Boolean = true,
    val welcomeSoundEnabled: Boolean = true,
    val quietHoursEnabled: Boolean = false,
    val quietStartHour: Int = 23,
    val quietEndHour: Int = 7,
    val quietAllowCritical: Boolean = true,
    val pollingMode: PollingMode = PollingMode.ADAPTIVE,
    val darkTheme: Boolean = true,
    val useDynamicColors: Boolean = false,
    val liquidGlassEnabled: Boolean = true,
    val neonAccentsEnabled: Boolean = false,
    val glassOpacity: Float = 0.50f,
    val map3dEnabled: Boolean = true,
    val showTerrainRelief: Boolean = true,
    val showSafetyCircles: Boolean = true,
    val showStreetOverlay: Boolean = true,
    val showCityLabels: Boolean = true,
    val showAirportsOnMap: Boolean = true,
    val showDirectionsOnMap: Boolean = true,
    val showForecastInsight: Boolean = true,
    val showRawDetails: Boolean = true,
    val showExternalSources: Boolean = true,
    val selectedSourceFilter: String = "__all__",
    val newYearModeEnabled: Boolean = isNewYearSeasonNow(),
    val onboardingCompleted: Boolean = false
)

fun isNewYearSeasonNow(cal: java.util.Calendar = java.util.Calendar.getInstance()): Boolean {
    val month = cal.get(java.util.Calendar.MONTH) // 0 = Jan, 11 = Dec
    val day = cal.get(java.util.Calendar.DAY_OF_MONTH)
    return (month == java.util.Calendar.DECEMBER && day >= 15) ||
        (month == java.util.Calendar.JANUARY && day <= 14)
}
