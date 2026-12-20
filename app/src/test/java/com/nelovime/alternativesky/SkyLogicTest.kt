package com.nelovime.alternativesky

import com.nelovime.alternativesky.data.AlertLevel
import com.nelovime.alternativesky.data.AppUpdater
import com.nelovime.alternativesky.data.ExternalIntelRepository
import com.nelovime.alternativesky.data.ExternalSourceKind
import com.nelovime.alternativesky.data.FeedEvent
import com.nelovime.alternativesky.data.GeoCatalog
import com.nelovime.alternativesky.data.NetworkMode
import com.nelovime.alternativesky.data.PollingMode
import com.nelovime.alternativesky.data.RadarStateSnapshot
import com.nelovime.alternativesky.data.RegionAlert
import com.nelovime.alternativesky.data.SkySettings
import com.nelovime.alternativesky.data.WhitelistDetector
import com.nelovime.alternativesky.notifications.BackgroundMonitor
import com.nelovime.alternativesky.notifications.NotificationHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class SkyLogicTest {

    @Test
    fun `haversine distance between Perm and Moscow is realistic`() {
        val perm = GeoCatalog.cities.first { it.name == "Пермь" }
        val moscow = GeoCatalog.cities.first { it.name == "Москва" }
        val dist = GeoCatalog.haversineKm(perm.lat, perm.lon, moscow.lat, moscow.lon)
        assertTrue("Expected ~1150 km, got $dist", dist in 1100..1220)
    }

    @Test
    fun `normalizeRegionName maps aliases consistently`() {
        assertEquals("Татарстан", GeoCatalog.normalizeRegionName("Республика Татарстан"))
        assertEquals("Удмуртия", GeoCatalog.normalizeRegionName("Удмуртская Республика"))
        assertEquals("Москва", GeoCatalog.normalizeRegionName("г. Москва"))
    }

    @Test
    fun `quiet hours handles overnight span properly`() {
        val settings = SkySettings(quietHoursEnabled = true, quietStartHour = 23, quietEndHour = 7)
        val night = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, 2) }
        val late = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, 23) }
        val day = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, 14) }

        assertTrue(NotificationHelper.isInsideQuietHours(settings, night))
        assertTrue(NotificationHelper.isInsideQuietHours(settings, late))
        assertFalse(NotificationHelper.isInsideQuietHours(settings, day))
    }

    @Test
    fun `eta calculation scales with alert severity`() {
        val uavEta = GeoCatalog.estimateFlightMinutes(350, AlertLevel.UAV_DANGER)
        val critEta = GeoCatalog.estimateFlightMinutes(350, AlertLevel.CRITICAL)
        assertTrue(uavEta != null && critEta != null && uavEta > critEta)
    }

    @Test
    fun `bearing degrees and cardinal direction match geography`() {
        val moscow = GeoCatalog.cities.first { it.name == "Москва" }
        val spb = GeoCatalog.cities.first { it.name == "Санкт-Петербург" }
        val kazan = GeoCatalog.cities.first { it.name == "Казань" }
        val degToSpb = GeoCatalog.bearingDegrees(moscow.lat, moscow.lon, spb.lat, spb.lon)
        assertTrue("Expected NW (~315 deg), got $degToSpb", degToSpb in 295.0..340.0)
        assertEquals("СЗ", GeoCatalog.bearingCardinal(moscow.lat, moscow.lon, spb.lat, spb.lon))
        assertEquals("В", GeoCatalog.bearingCardinal(moscow.lat, moscow.lon, kazan.lat, kazan.lon))
    }

    @Test
    fun `whitelist classifier detects throttled whitelist state accurately`() {
        val autoSettings = SkySettings(autoWhitelistMode = true, forceWhitelistMode = false)

        val online = WhitelistDetector.classify(
            radarApiReachable = true,
            foreignOk = true,
            whitelistOk = true,
            settings = autoSettings
        )
        assertEquals(NetworkMode.ONLINE, online.mode)

        val whitelistOnlyRuTiles = WhitelistDetector.classify(
            radarApiReachable = true,
            foreignOk = false,
            whitelistOk = true,
            settings = autoSettings
        )
        assertEquals(NetworkMode.WHITELIST_SUSPECTED, whitelistOnlyRuTiles.mode)
        assertTrue(whitelistOnlyRuTiles.radarApiReachable)
        assertFalse(whitelistOnlyRuTiles.foreignTilesReachable)

        val whitelistStrictFallback = WhitelistDetector.classify(
            radarApiReachable = false,
            foreignOk = false,
            whitelistOk = true,
            settings = autoSettings
        )
        assertEquals(NetworkMode.WHITELIST_SUSPECTED, whitelistStrictFallback.mode)
        assertFalse(whitelistStrictFallback.radarApiReachable)

        val forced = WhitelistDetector.classify(
            radarApiReachable = true,
            foreignOk = true,
            whitelistOk = true,
            settings = SkySettings(forceWhitelistMode = true)
        )
        assertEquals(NetworkMode.WHITELIST_SUSPECTED, forced.mode)
        assertFalse(forced.foreignTilesReachable)

        val fullOffline = WhitelistDetector.classify(
            radarApiReachable = false,
            foreignOk = false,
            whitelistOk = false,
            settings = autoSettings
        )
        assertEquals(NetworkMode.OFFLINE, fullOffline.mode)
    }

    @Test
    fun `combined region status displays both danger and carpet together`() {
        val uavCarpet = RegionAlert(
            regionName = "Саратовская область",
            level = AlertLevel.UAV_DANGER,
            hasBpla = true,
            hasRocket = false,
            hasPvo = false,
            hasAttention = false,
            hasAviation = true,
            lastEventTs = 0L,
            sourceText = "",
            calmSummary = "",
            distanceKm = 700,
            bearing = "ЮЗ",
            etaMinutes = 240
        )
        assertEquals("Опасность БПЛА и Ковёр", uavCarpet.combinedStatusLabel())

        val critBplaCarpet = uavCarpet.copy(level = AlertLevel.CRITICAL, hasRocket = true)
        assertEquals("Критично · БПЛА и Ковёр", critBplaCarpet.combinedStatusLabel())

        val feedMixed = FeedEvent(
            id = "1",
            text = "Опасность БПЛА, аэропорт Ковёр",
            calmSummary = "",
            timeLabel = "",
            ts = 0L,
            sourceId = "s",
            sourceLabel = "s",
            regionName = "Саратовская область",
            distanceKm = 700,
            bearing = "ЮЗ",
            etaMinutes = 240,
            level = AlertLevel.UAV_DANGER,
            isAirport = true,
            hasBpla = true
        )
        assertEquals("Опасность БПЛА и Ковёр", feedMixed.combinedLabel())
    }

    @Test
    fun `app updater semver comparison handles prefixes and multi-digit patches`() {
        assertTrue(AppUpdater.isNewerVersion("v1.0.1", "1.0.0"))
        assertTrue(AppUpdater.isNewerVersion("v1.10.0", "1.2.9"))
        assertTrue(AppUpdater.isNewerVersion("2.0", "1.9.9"))
        assertFalse(AppUpdater.isNewerVersion("v1.0.0", "1.0.0"))
        assertFalse(AppUpdater.isNewerVersion("0.9.9", "1.0.0"))
    }

    @Test
    fun `adaptive alarm only wakes aggressively for close or watched danger`() {
        val baseSettings = SkySettings(
            pollingMode = PollingMode.ADAPTIVE,
            watchedRegions = setOf("Пермский край"),
            closeRadiusKm = 150,
            farRadiusKm = 850,
            quietAllowCritical = true
        )
        val farThreat = RegionAlert(
            regionName = "Ростовская область",
            level = AlertLevel.UAV_DANGER,
            hasBpla = true,
            hasRocket = false,
            hasPvo = false,
            hasAttention = false,
            lastEventTs = 0L,
            sourceText = "",
            calmSummary = "",
            distanceKm = 700,
            bearing = "ЮЗ",
            etaMinutes = 200
        )
        // Far threat (even within 850 km) must NOT wake CPU/radio via AlarmManager
        assertNull(
            BackgroundMonitor.computeAdaptiveAlarmDelayMinutes(
                baseSettings,
                RadarStateSnapshot(regions = mapOf(farThreat.regionName to farThreat)),
                isQuietHoursNow = false
            )
        )
        // Watched UAV threat wakes every 8 min outside quiet hours, quiet during night
        val watchedUav = farThreat.copy(regionName = "Пермский край", distanceKm = 20)
        assertEquals(
            8L,
            BackgroundMonitor.computeAdaptiveAlarmDelayMinutes(
                baseSettings,
                RadarStateSnapshot(regions = mapOf(watchedUav.regionName to watchedUav)),
                isQuietHoursNow = false
            )
        )
        assertNull(
            BackgroundMonitor.computeAdaptiveAlarmDelayMinutes(
                baseSettings,
                RadarStateSnapshot(regions = mapOf(watchedUav.regionName to watchedUav)),
                isQuietHoursNow = true
            )
        )
        // Close CRITICAL wakes every 5 min even at night if quietAllowCritical = true
        val closeCrit = farThreat.copy(regionName = "Свердловская область", level = AlertLevel.CRITICAL, distanceKm = 120)
        assertEquals(
            5L,
            BackgroundMonitor.computeAdaptiveAlarmDelayMinutes(
                baseSettings,
                RadarStateSnapshot(regions = mapOf(closeCrit.regionName to closeCrit)),
                isQuietHoursNow = true
            )
        )
        // BALANCED / ECO rely purely on WorkManager (null alarm delay)
        assertNull(
            BackgroundMonitor.computeAdaptiveAlarmDelayMinutes(
                baseSettings.copy(pollingMode = PollingMode.BALANCED),
                RadarStateSnapshot(regions = mapOf(closeCrit.regionName to closeCrit)),
                isQuietHoursNow = false
            )
        )
        assertNull(
            BackgroundMonitor.computeAdaptiveAlarmDelayMinutes(
                baseSettings.copy(pollingMode = PollingMode.ECO),
                RadarStateSnapshot(regions = mapOf(closeCrit.regionName to closeCrit)),
                isQuietHoursNow = false
            )
        )
    }

    @Test
    fun `telegram parser extracts official Rosaviatsiya airport notice`() {
        val sampleHtml = """
            <div data-post="favt_info/5521">
              <div class="tgme_widget_message_text">Аэропорт <b>УХТА</b><br/>СНЯТЫ ограничения на прием и выпуск воздушных судов. Говорит Росавиация | MAX</div>
              <time datetime="2026-12-20T10:44:10+00:00"></time>
            </div>
        """.trimIndent()
        val parsed = ExternalIntelRepository.parseTelegramChannelHtml(ExternalSourceKind.ROSAVIATSIA, sampleHtml)
        assertEquals(1, parsed.size)
        val item = parsed.first()
        assertEquals("https://t.me/favt_info/5521", item.url)
        assertTrue(item.isAirport)
        assertTrue(item.title.contains("УХТА"))
        assertTrue(item.publishedAtMillis > 0L)
        assertFalse(item.summary.contains("Говорит Росавиация"))
    }
}
