package com.nelovime.alternativesky.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.io.File

class SettingsStore private constructor(context: Context) {

    private val appContext: Context = context.applicationContext
    private val prefs: SharedPreferences =
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val apiCacheFile: File = File(appContext.cacheDir, CACHE_FILE_NAME)

    private val _settings = MutableStateFlow(loadSettings())
    val settings: StateFlow<SkySettings> = _settings.asStateFlow()

    fun current(): SkySettings = _settings.value

    fun update(transform: (SkySettings) -> SkySettings) {
        val updated = transform(_settings.value)
        saveSettings(updated)
        _settings.value = updated
    }

    private fun loadSettings(): SkySettings {
        val default = SkySettings()
        val watched = prefs.getStringSet(KEY_WATCHED_REGIONS, null)?.toSet() ?: default.watchedRegions
        return SkySettings(
            homeCityName = prefs.getString(KEY_HOME_CITY, default.homeCityName) ?: default.homeCityName,
            homeLat = prefs.getFloat(KEY_HOME_LAT, default.homeLat.toFloat()).toDouble(),
            homeLon = prefs.getFloat(KEY_HOME_LON, default.homeLon.toFloat()).toDouble(),
            watchedRegions = watched,
            notifyDroneDanger = prefs.getBoolean(KEY_NOTIFY_UAV, default.notifyDroneDanger),
            notifyAttention = prefs.getBoolean(KEY_NOTIFY_ATTENTION, default.notifyAttention),
            notifyCritical = prefs.getBoolean(KEY_NOTIFY_CRITICAL, default.notifyCritical),
            notifyCloseProximity = prefs.getBoolean(KEY_NOTIFY_CLOSE, default.notifyCloseProximity),
            notifyAirports = prefs.getBoolean(KEY_NOTIFY_AIRPORTS, default.notifyAirports),
            notifyAllClear = prefs.getBoolean(KEY_NOTIFY_ALL_CLEAR, default.notifyAllClear),
            notifyWhitelistMode = prefs.getBoolean(KEY_NOTIFY_WHITELIST, default.notifyWhitelistMode),
            autoWhitelistMode = prefs.getBoolean(KEY_AUTO_WHITELIST, default.autoWhitelistMode),
            forceWhitelistMode = prefs.getBoolean(KEY_FORCE_WHITELIST, default.forceWhitelistMode),
            customMirrorUrl = prefs.getString(KEY_CUSTOM_MIRROR_URL, default.customMirrorUrl).orEmpty().trim(),
            closeRadiusKm = prefs.getInt(KEY_CLOSE_RADIUS, default.closeRadiusKm).coerceIn(50, 300),
            farRadiusKm = prefs.getInt(KEY_FAR_RADIUS, default.farRadiusKm).coerceIn(300, 1500),
            soundProfile = SoundProfile.fromId(prefs.getString(KEY_SOUND_PROFILE, default.soundProfile.id)),
            soundVolume = prefs.getFloat(KEY_SOUND_VOLUME, default.soundVolume).coerceIn(0f, 1f),
            vibrationEnabled = prefs.getBoolean(KEY_VIBRATION, default.vibrationEnabled),
            welcomeSoundEnabled = prefs.getBoolean(KEY_WELCOME_SOUND, default.welcomeSoundEnabled),
            quietHoursEnabled = prefs.getBoolean(KEY_QUIET_ENABLED, default.quietHoursEnabled),
            quietStartHour = prefs.getInt(KEY_QUIET_START, default.quietStartHour).coerceIn(0, 23),
            quietEndHour = prefs.getInt(KEY_QUIET_END, default.quietEndHour).coerceIn(0, 23),
            quietAllowCritical = prefs.getBoolean(KEY_QUIET_CRITICAL, default.quietAllowCritical),
            pollingMode = PollingMode.fromId(prefs.getString(KEY_POLLING_MODE, default.pollingMode.id)),
            darkTheme = prefs.getBoolean(KEY_DARK_THEME, default.darkTheme),
            useDynamicColors = prefs.getBoolean(KEY_DYNAMIC_COLORS, default.useDynamicColors),
            liquidGlassEnabled = prefs.getBoolean(KEY_LIQUID_GLASS, default.liquidGlassEnabled),
            neonAccentsEnabled = prefs.getBoolean(KEY_NEON_ACCENTS, default.neonAccentsEnabled),
            glassOpacity = prefs.getFloat(KEY_GLASS_OPACITY, default.glassOpacity).coerceIn(0.20f, 0.90f),
            map3dEnabled = prefs.getBoolean(KEY_MAP_3D, default.map3dEnabled),
            showTerrainRelief = prefs.getBoolean(KEY_TERRAIN_RELIEF, default.showTerrainRelief),
            showSafetyCircles = prefs.getBoolean(KEY_SHOW_CIRCLES, default.showSafetyCircles),
            showStreetOverlay = prefs.getBoolean(KEY_SHOW_STREETS, default.showStreetOverlay),
            showCityLabels = prefs.getBoolean(KEY_SHOW_CITY_LABELS, default.showCityLabels),
            showAirportsOnMap = prefs.getBoolean(KEY_SHOW_AIRPORTS, default.showAirportsOnMap),
            showDirectionsOnMap = prefs.getBoolean(KEY_SHOW_DIRECTIONS, default.showDirectionsOnMap),
            showForecastInsight = prefs.getBoolean(KEY_SHOW_FORECAST, default.showForecastInsight),
            showRawDetails = prefs.getBoolean(KEY_SHOW_RAW_DETAILS, default.showRawDetails),
            showExternalSources = prefs.getBoolean(KEY_SHOW_EXTERNAL_SOURCES, default.showExternalSources),
            selectedSourceFilter = prefs.getString(KEY_SOURCE_FILTER, default.selectedSourceFilter) ?: default.selectedSourceFilter,
            newYearModeEnabled = if (prefs.contains(KEY_NEW_YEAR_MODE)) {
                prefs.getBoolean(KEY_NEW_YEAR_MODE, default.newYearModeEnabled)
            } else {
                isNewYearSeasonNow()
            },
            onboardingCompleted = prefs.getBoolean(KEY_ONBOARDING_DONE, default.onboardingCompleted)
        )
    }

    private fun saveSettings(s: SkySettings) {
        prefs.edit()
            .putString(KEY_HOME_CITY, s.homeCityName)
            .putFloat(KEY_HOME_LAT, s.homeLat.toFloat())
            .putFloat(KEY_HOME_LON, s.homeLon.toFloat())
            .putStringSet(KEY_WATCHED_REGIONS, s.watchedRegions)
            .putBoolean(KEY_NOTIFY_UAV, s.notifyDroneDanger)
            .putBoolean(KEY_NOTIFY_ATTENTION, s.notifyAttention)
            .putBoolean(KEY_NOTIFY_CRITICAL, s.notifyCritical)
            .putBoolean(KEY_NOTIFY_CLOSE, s.notifyCloseProximity)
            .putBoolean(KEY_NOTIFY_AIRPORTS, s.notifyAirports)
            .putBoolean(KEY_NOTIFY_ALL_CLEAR, s.notifyAllClear)
            .putBoolean(KEY_NOTIFY_WHITELIST, s.notifyWhitelistMode)
            .putBoolean(KEY_AUTO_WHITELIST, s.autoWhitelistMode)
            .putBoolean(KEY_FORCE_WHITELIST, s.forceWhitelistMode)
            .putString(KEY_CUSTOM_MIRROR_URL, s.customMirrorUrl.trim())
            .putInt(KEY_CLOSE_RADIUS, s.closeRadiusKm)
            .putInt(KEY_FAR_RADIUS, s.farRadiusKm)
            .putString(KEY_SOUND_PROFILE, s.soundProfile.id)
            .putFloat(KEY_SOUND_VOLUME, s.soundVolume)
            .putBoolean(KEY_VIBRATION, s.vibrationEnabled)
            .putBoolean(KEY_WELCOME_SOUND, s.welcomeSoundEnabled)
            .putBoolean(KEY_QUIET_ENABLED, s.quietHoursEnabled)
            .putInt(KEY_QUIET_START, s.quietStartHour)
            .putInt(KEY_QUIET_END, s.quietEndHour)
            .putBoolean(KEY_QUIET_CRITICAL, s.quietAllowCritical)
            .putString(KEY_POLLING_MODE, s.pollingMode.id)
            .putBoolean(KEY_DARK_THEME, s.darkTheme)
            .putBoolean(KEY_DYNAMIC_COLORS, s.useDynamicColors)
            .putBoolean(KEY_LIQUID_GLASS, s.liquidGlassEnabled)
            .putBoolean(KEY_NEON_ACCENTS, s.neonAccentsEnabled)
            .putFloat(KEY_GLASS_OPACITY, s.glassOpacity)
            .putBoolean(KEY_MAP_3D, s.map3dEnabled)
            .putBoolean(KEY_TERRAIN_RELIEF, s.showTerrainRelief)
            .putBoolean(KEY_SHOW_CIRCLES, s.showSafetyCircles)
            .putBoolean(KEY_SHOW_STREETS, s.showStreetOverlay)
            .putBoolean(KEY_SHOW_CITY_LABELS, s.showCityLabels)
            .putBoolean(KEY_SHOW_AIRPORTS, s.showAirportsOnMap)
            .putBoolean(KEY_SHOW_DIRECTIONS, s.showDirectionsOnMap)
            .putBoolean(KEY_SHOW_FORECAST, s.showForecastInsight)
            .putBoolean(KEY_SHOW_RAW_DETAILS, s.showRawDetails)
            .putBoolean(KEY_SHOW_EXTERNAL_SOURCES, s.showExternalSources)
            .putString(KEY_SOURCE_FILTER, s.selectedSourceFilter)
            .putBoolean(KEY_NEW_YEAR_MODE, s.newYearModeEnabled)
            .putBoolean(KEY_ONBOARDING_DONE, s.onboardingCompleted)
            .apply()
    }

    // Persistent tracker state for background + foreground diffing without duplicates
    fun hasInitializedTracker(): Boolean = prefs.getBoolean(KEY_TRACKER_INIT, false)

    fun loadTrackedRegionLevels(): Map<String, Int> {
        val raw = prefs.getString(KEY_TRACKED_REGIONS_JSON, null) ?: return emptyMap()
        return try {
            val obj = JSONObject(raw)
            buildMap {
                obj.keys().forEach { key -> put(key, obj.optInt(key, 0)) }
            }
        } catch (_: Exception) {
            emptyMap()
        }
    }

    fun loadTrackedCloseRegions(): Set<String> =
        prefs.getStringSet(KEY_TRACKED_CLOSE_REGIONS, emptySet()) ?: emptySet()

    fun loadTrackedClosedAirports(): Set<String> =
        prefs.getStringSet(KEY_TRACKED_CLOSED_AIRPORTS, emptySet()) ?: emptySet()

    fun loadTrackedCarpetRegions(): Set<String> =
        prefs.getStringSet(KEY_TRACKED_CARPET_REGIONS, emptySet()) ?: emptySet()

    fun saveTrackerSnapshot(
        regionLevels: Map<String, Int>,
        closeRegions: Set<String>,
        closedAirports: Set<String>,
        carpetRegions: Set<String> = emptySet()
    ) {
        val obj = JSONObject()
        regionLevels.forEach { (k, v) -> obj.put(k, v) }
        prefs.edit()
            .putBoolean(KEY_TRACKER_INIT, true)
            .putString(KEY_TRACKED_REGIONS_JSON, obj.toString())
            .putStringSet(KEY_TRACKED_CLOSE_REGIONS, closeRegions)
            .putStringSet(KEY_TRACKED_CLOSED_AIRPORTS, closedAirports)
            .putStringSet(KEY_TRACKED_CARPET_REGIONS, carpetRegions)
            .apply()
    }

    fun getLastPollStatusOfflineNotified(): Boolean =
        prefs.getBoolean(KEY_OFFLINE_NOTIFIED, false)

    fun setLastPollStatusOfflineNotified(notified: Boolean) {
        prefs.edit().putBoolean(KEY_OFFLINE_NOTIFIED, notified).apply()
    }

    fun getLastWhitelistNotifiedAt(): Long = prefs.getLong(KEY_WHITELIST_NOTIFIED_AT, 0L)

    fun setLastWhitelistNotifiedAt(ts: Long) {
        prefs.edit().putLong(KEY_WHITELIST_NOTIFIED_AT, ts).apply()
    }

    fun saveCachedApiJson(rawJson: String, tsMillis: Long) {
        runCatching {
            val tmp = File(apiCacheFile.parentFile, "${CACHE_FILE_NAME}.tmp")
            tmp.writeText(rawJson, Charsets.UTF_8)
            if (apiCacheFile.exists()) apiCacheFile.delete()
            if (!tmp.renameTo(apiCacheFile)) {
                apiCacheFile.writeText(rawJson, Charsets.UTF_8)
                tmp.delete()
            }
        }
        prefs.edit()
            .remove(KEY_CACHED_API_JSON)
            .putLong(KEY_CACHED_API_TS, tsMillis)
            .apply()
    }

    fun loadCachedApiJson(): Pair<String, Long>? {
        val ts = prefs.getLong(KEY_CACHED_API_TS, 0L)
        if (apiCacheFile.exists()) {
            val text = runCatching { apiCacheFile.readText(Charsets.UTF_8) }.getOrNull()
            if (!text.isNullOrBlank()) return text to ts
        }
        // One-time migration from legacy SharedPreferences JSON entry
        val legacy = prefs.getString(KEY_CACHED_API_JSON, null) ?: return null
        saveCachedApiJson(legacy, ts)
        return legacy to ts
    }

    data class WidgetSummary(
        val cityName: String,
        val statusLabel: String,
        val detailLine: String,
        val severity: Int,
        val closedAirportsCount: Int,
        val activeRegionsCount: Int,
        val updatedAtMillis: Long
    )

    fun saveWidgetSummaryFromSnapshot(snapshot: RadarStateSnapshot, settings: SkySettings) {
        val homeRegion = GeoCatalog.cities.firstOrNull { it.name == settings.homeCityName }?.region
        val homeAlert = homeRegion?.let { snapshot.regions[it] }
        val homeSeverity = homeAlert?.level?.severity ?: AlertLevel.CALM.severity
        val homeStatus = homeAlert?.combinedStatusLabel() ?: "Небо чистое"
        val nearestThreat = snapshot.regions.values
            .filter { (it.level.isThreat || it.hasCarpet) && it.distanceKm > 0 }
            .minByOrNull { it.distanceKm }
        val detail = when {
            nearestThreat != null ->
                "Ближе всего: ${nearestThreat.regionName} (${nearestThreat.distanceKm} км)"
            snapshot.activeThreatRegionsCount == 0 ->
                "Рядом и по выбранным регионам спокойно"
            else ->
                "Активных регионов: ${snapshot.activeThreatRegionsCount}"
        }
        prefs.edit()
            .putString(KEY_WIDGET_CITY, settings.homeCityName)
            .putString(KEY_WIDGET_STATUS, homeStatus)
            .putString(KEY_WIDGET_DETAIL, detail)
            .putInt(KEY_WIDGET_SEVERITY, homeSeverity)
            .putInt(KEY_WIDGET_AIRPORTS, snapshot.closedAirportsCount)
            .putInt(KEY_WIDGET_ACTIVE_REGIONS, snapshot.activeThreatRegionsCount)
            .putLong(KEY_WIDGET_UPDATED_AT, snapshot.fetchedAtMillis)
            .apply()
    }

    fun loadWidgetSummary(): WidgetSummary {
        val def = SkySettings()
        return WidgetSummary(
            cityName = prefs.getString(KEY_WIDGET_CITY, prefs.getString(KEY_HOME_CITY, def.homeCityName))
                ?: def.homeCityName,
            statusLabel = prefs.getString(KEY_WIDGET_STATUS, "Небо чистое") ?: "Небо чистое",
            detailLine = prefs.getString(KEY_WIDGET_DETAIL, "Откройте приложение для обновления")
                ?: "Откройте приложение для обновления",
            severity = prefs.getInt(KEY_WIDGET_SEVERITY, AlertLevel.CALM.severity),
            closedAirportsCount = prefs.getInt(KEY_WIDGET_AIRPORTS, 0),
            activeRegionsCount = prefs.getInt(KEY_WIDGET_ACTIVE_REGIONS, 0),
            updatedAtMillis = prefs.getLong(KEY_WIDGET_UPDATED_AT, 0L)
        )
    }

    companion object {
        private const val PREFS_NAME = "alternative_sky_prefs"
        private const val CACHE_FILE_NAME = "radar_state_cache.json"
        private const val KEY_HOME_CITY = "home_city"
        private const val KEY_HOME_LAT = "home_lat"
        private const val KEY_HOME_LON = "home_lon"
        private const val KEY_WATCHED_REGIONS = "watched_regions"
        private const val KEY_NOTIFY_UAV = "notify_uav"
        private const val KEY_NOTIFY_ATTENTION = "notify_attention"
        private const val KEY_NOTIFY_CRITICAL = "notify_critical"
        private const val KEY_NOTIFY_CLOSE = "notify_close"
        private const val KEY_NOTIFY_AIRPORTS = "notify_airports"
        private const val KEY_NOTIFY_ALL_CLEAR = "notify_all_clear"
        private const val KEY_NOTIFY_WHITELIST = "notify_whitelist"
        private const val KEY_AUTO_WHITELIST = "auto_whitelist"
        private const val KEY_FORCE_WHITELIST = "force_whitelist"
        private const val KEY_CUSTOM_MIRROR_URL = "custom_mirror_url"
        private const val KEY_CLOSE_RADIUS = "close_radius_km"
        private const val KEY_FAR_RADIUS = "far_radius_km"
        private const val KEY_SOUND_PROFILE = "sound_profile"
        private const val KEY_SOUND_VOLUME = "sound_volume"
        private const val KEY_VIBRATION = "vibration_enabled"
        private const val KEY_WELCOME_SOUND = "welcome_sound"
        private const val KEY_QUIET_ENABLED = "quiet_enabled"
        private const val KEY_QUIET_START = "quiet_start"
        private const val KEY_QUIET_END = "quiet_end"
        private const val KEY_QUIET_CRITICAL = "quiet_allow_critical"
        private const val KEY_POLLING_MODE = "polling_mode"
        private const val KEY_DARK_THEME = "dark_theme"
        private const val KEY_DYNAMIC_COLORS = "dynamic_colors"
        private const val KEY_LIQUID_GLASS = "liquid_glass"
        private const val KEY_NEON_ACCENTS = "neon_accents"
        private const val KEY_GLASS_OPACITY = "glass_opacity"
        private const val KEY_MAP_3D = "map_3d"
        private const val KEY_TERRAIN_RELIEF = "terrain_relief"
        private const val KEY_SHOW_CIRCLES = "show_circles"
        private const val KEY_SHOW_STREETS = "show_streets"
        private const val KEY_SHOW_CITY_LABELS = "show_city_labels"
        private const val KEY_SHOW_AIRPORTS = "show_airports"
        private const val KEY_SHOW_DIRECTIONS = "show_directions"
        private const val KEY_SHOW_FORECAST = "show_forecast"
        private const val KEY_SHOW_RAW_DETAILS = "show_raw_details"
        private const val KEY_SHOW_EXTERNAL_SOURCES = "show_external_sources"
        private const val KEY_SOURCE_FILTER = "source_filter"
        private const val KEY_NEW_YEAR_MODE = "new_year_mode"
        private const val KEY_ONBOARDING_DONE = "onboarding_done"

        private const val KEY_TRACKER_INIT = "tracker_initialized"
        private const val KEY_TRACKED_REGIONS_JSON = "tracked_regions_json"
        private const val KEY_TRACKED_CLOSE_REGIONS = "tracked_close_regions"
        private const val KEY_TRACKED_CLOSED_AIRPORTS = "tracked_closed_airports"
        private const val KEY_TRACKED_CARPET_REGIONS = "tracked_carpet_regions"
        private const val KEY_OFFLINE_NOTIFIED = "offline_notified"
        private const val KEY_WHITELIST_NOTIFIED_AT = "whitelist_notified_at"
        private const val KEY_CACHED_API_JSON = "cached_api_json"
        private const val KEY_CACHED_API_TS = "cached_api_ts"
        private const val KEY_WIDGET_CITY = "widget_city"
        private const val KEY_WIDGET_STATUS = "widget_status"
        private const val KEY_WIDGET_DETAIL = "widget_detail"
        private const val KEY_WIDGET_SEVERITY = "widget_severity"
        private const val KEY_WIDGET_AIRPORTS = "widget_airports"
        private const val KEY_WIDGET_ACTIVE_REGIONS = "widget_active_regions"
        private const val KEY_WIDGET_UPDATED_AT = "widget_updated_at"

        @Volatile
        private var instance: SettingsStore? = null

        fun get(context: Context): SettingsStore {
            return instance ?: synchronized(this) {
                instance ?: SettingsStore(context).also { instance = it }
            }
        }
    }
}
