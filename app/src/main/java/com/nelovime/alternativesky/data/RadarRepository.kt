package com.nelovime.alternativesky.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Point
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.GZIPInputStream
import kotlin.math.*

object RadarRepository {

    private const val API_STATE_URL = "https://radar-map.ru/api/state"

    @Volatile
    private var cachedBaseRegionsJson: String? = null

    @Volatile
    private var cachedRegionsList: List<String>? = null

    data class FetchOutcome(
        val snapshot: RadarStateSnapshot,
        val networkStatus: NetworkStatusInfo
    )

    suspend fun fetchStateWithWhitelistCheck(
        context: Context,
        settings: SkySettings,
        forceProbe: Boolean = false,
        isBackground: Boolean = false
    ): FetchOutcome = withContext(Dispatchers.IO) {
        val store = SettingsStore.get(context)
        val primaryLive = fetchRawAndParse(settings, API_STATE_URL).getOrNull()
        val mirrorUrl = sanitizeMirrorUrl(settings.customMirrorUrl)
        val livePair: Pair<String, RadarStateSnapshot>?
        val usedMirror: Boolean

        if (primaryLive != null) {
            livePair = primaryLive
            usedMirror = false
        } else if (mirrorUrl != null) {
            livePair = fetchRawAndParse(settings, mirrorUrl).getOrNull()
            usedMirror = livePair != null
        } else {
            livePair = null
            usedMirror = false
        }

        if (livePair != null) {
            val (rawBody, snap) = livePair
            store.saveCachedApiJson(rawBody, snap.fetchedAtMillis)
            store.saveWidgetSummaryFromSnapshot(snap, settings)
            val net = WhitelistDetector.probeNetwork(
                radarApiReachable = true,
                settings = settings,
                forceProbe = forceProbe,
                isBackground = isBackground
            ).copy(usingBackupMirror = usedMirror)
            return@withContext FetchOutcome(snap, net)
        }

        val net = WhitelistDetector.probeNetwork(
            radarApiReachable = false,
            settings = settings,
            forceProbe = !isBackground,
            isBackground = isBackground
        )
        val cached = store.loadCachedApiJson()
        val fallbackSnap = if (cached != null) {
            runCatching {
                parseApiState(JSONObject(cached.first), settings).copy(fetchedAtMillis = cached.second)
            }.getOrDefault(RadarStateSnapshot())
        } else {
            RadarStateSnapshot()
        }

        val finalNet = net.copy(
            usingCachedData = cached != null,
            cachedAtMillis = cached?.second ?: 0L
        )
        FetchOutcome(fallbackSnap, finalNet)
    }

    suspend fun fetchState(settings: SkySettings): Result<RadarStateSnapshot> = withContext(Dispatchers.IO) {
        fetchRawAndParse(settings, API_STATE_URL).map { it.second }
    }

    private fun sanitizeMirrorUrl(raw: String): String? {
        val trimmed = raw.trim()
        return if (trimmed.startsWith("https://", ignoreCase = true) && trimmed.length > 12) {
            trimmed
        } else {
            null
        }
    }

    private fun fetchRawAndParse(
        settings: SkySettings,
        endpointUrl: String
    ): Result<Pair<String, RadarStateSnapshot>> = runCatching {
        val conn = (URL(endpointUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8_000
            readTimeout = 10_000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Accept-Encoding", "gzip")
            setRequestProperty("User-Agent", "alternative.sky/1.0 (Android)")
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                error("Сервер вернул код $code")
            }
            val rawStream = if ("gzip".equals(conn.contentEncoding, ignoreCase = true)) {
                GZIPInputStream(conn.inputStream)
            } else {
                conn.inputStream
            }
            val body = rawStream.bufferedReader(Charsets.UTF_8).use(BufferedReader::readText)
            if (body.isBlank()) error("Пустой ответ от сервера")
            body to parseApiState(JSONObject(body), settings)
        } finally {
            conn.disconnect()
        }
    }

    private fun parseApiState(root: JSONObject, settings: SkySettings): RadarStateSnapshot {
        val sources = buildList {
            val arr = root.optJSONArray("sources") ?: JSONArray()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id").trim()
                val label = obj.optString("label").trim()
                if (id.isNotEmpty()) add(SourceInfo(id, label.ifEmpty { id }))
            }
        }

        // Choose either combined state (__all__) or selected source slice
        val selectedSource = settings.selectedSourceFilter
        val sourceRoot: JSONObject = if (selectedSource != "__all__") {
            root.optJSONObject("states")?.optJSONObject(selectedSource) ?: root
        } else {
            root
        }

        // 1. Districts grouped by region
        val districtsByRegion = mutableMapOf<String, MutableList<DistrictInfo>>()
        val districtsObj = sourceRoot.optJSONObject("districts") ?: root.optJSONObject("districts") ?: JSONObject()
        districtsObj.keys().forEach { gid ->
            val d = districtsObj.optJSONObject(gid) ?: return@forEach
            val region = GeoCatalog.normalizeRegionName(d.optString("region_ru"))
            val name = d.optString("name_ru").trim()
            if (region.isEmpty() || name.isEmpty()) return@forEach
            val level = resolveAlertLevel(d)
            if (level == AlertLevel.CALM) return@forEach
            districtsByRegion.getOrPut(region) { mutableListOf() }.add(
                DistrictInfo(
                    gid = gid,
                    name = name,
                    region = region,
                    level = level,
                    sourceText = d.optString("source_text").trim(),
                    lastEventTs = d.optLong("last_event_ts", 0L)
                )
            )
        }

        // 2. City markers
        val citiesArr = sourceRoot.optJSONArray("cities") ?: root.optJSONArray("cities") ?: JSONArray()
        val citiesList = buildList {
            for (i in 0 until citiesArr.length()) {
                val c = citiesArr.optJSONObject(i) ?: continue
                val name = c.optString("name").trim()
                val lat = c.optDouble("lat", Double.NaN)
                val lon = c.optDouble("lon", Double.NaN)
                if (name.isEmpty() || lat.isNaN() || lon.isNaN()) continue
                val level = resolveAlertLevel(c)
                if (level == AlertLevel.CALM) continue
                val region = GeoCatalog.normalizeRegionName(c.optString("region"))
                val dist = GeoCatalog.haversineKm(settings.homeLat, settings.homeLon, lat, lon)
                val bearing = GeoCatalog.bearingCardinal(settings.homeLat, settings.homeLon, lat, lon)
                val eta = GeoCatalog.estimateFlightMinutes(dist, level)
                val hasRocket = c.optBoolean("rocket") || c.optBoolean("rocket_level") ||
                    c.optBoolean("pvo") || "ракет" in c.optString("source_text").lowercase()
                add(
                    CityMarker(
                        key = c.optString("key", name),
                        name = name,
                        region = region,
                        lat = lat,
                        lon = lon,
                        level = level,
                        hasRocket = hasRocket,
                        lastEventTs = c.optLong("last_event_ts", 0L),
                        sourceText = c.optString("source_text").trim(),
                        distanceKm = dist,
                        bearing = bearing,
                        etaMinutes = eta,
                        typeTags = extractTypeTags(c)
                    )
                )
            }
        }.sortedBy { it.distanceKm }

        val citiesByRegion = citiesList.groupBy { it.region }

        // 3. Airports (План «Ковёр») — parse before regions so closed airports enrich their region
        val airportsArr = root.optJSONArray("airport_markers") ?: JSONArray()
        val airports = buildList {
            for (i in 0 until airportsArr.length()) {
                val a = airportsArr.optJSONObject(i) ?: continue
                val lat = a.optDouble("lat", Double.NaN)
                val lon = a.optDouble("lon", Double.NaN)
                if (lat.isNaN() || lon.isNaN()) continue
                val dist = GeoCatalog.haversineKm(settings.homeLat, settings.homeLon, lat, lon)
                val bearing = GeoCatalog.bearingCardinal(settings.homeLat, settings.homeLon, lat, lon)
                val city = a.optString("city").trim()
                val name = a.optString("name").trim()
                val region = resolveAirportRegion(
                    rawRegion = a.optString("region"),
                    city = city,
                    name = name,
                    lat = lat,
                    lon = lon
                )
                add(
                    AirportStatus(
                        key = a.optString("key"),
                        name = name,
                        city = city,
                        lat = lat,
                        lon = lon,
                        closed = a.optBoolean("closed", false),
                        lastEventTs = a.optLong("last_event_ts", 0L),
                        sourceText = a.optString("source_text").trim(),
                        distanceKm = dist,
                        bearing = bearing,
                        region = region
                    )
                )
            }
        }.sortedBy { it.distanceKm }

        val closedAirportsByRegion = airports
            .filter { it.closed && it.region.isNotEmpty() }
            .groupBy { it.region }

        // 3b. Cross-check each individual monitoring network inside root.states (ВРВ, ЛПР, Локатор России)
        val sourceLabelsById = sources.associate { it.id to it.label }
        val sourceReportsByRegion = mutableMapOf<String, MutableList<SourceReport>>()
        val statesObj = root.optJSONObject("states")
        if (statesObj != null) {
            statesObj.keys().forEach { srcId ->
                if (srcId == "__all__") return@forEach
                val srcState = statesObj.optJSONObject(srcId) ?: return@forEach
                val srcRegs = srcState.optJSONObject("regions") ?: return@forEach
                val srcLabel = sourceLabelsById[srcId] ?: srcId
                srcRegs.keys().forEach { rawName ->
                    val rObj = srcRegs.optJSONObject(rawName) ?: return@forEach
                    val normName = GeoCatalog.normalizeRegionName(rawName)
                    val srcLevel = resolveAlertLevel(rObj)
                    val srcText = rObj.optString("source_text").trim()
                    val srcCarpet = rObj.optBoolean("aviation")
                    if (srcLevel != AlertLevel.CALM || srcText.isNotEmpty() || srcCarpet) {
                        sourceReportsByRegion.getOrPut(normName) { mutableListOf() }.add(
                            SourceReport(
                                sourceId = srcId,
                                label = srcLabel,
                                level = srcLevel,
                                hasCarpet = srcCarpet,
                                sourceText = srcText,
                                typeTags = extractTypeTags(rObj)
                            )
                        )
                    }
                }
            }
        }

        // 4. Regions (combine bpla/rocket/attention + closed airport «Ковёр»)
        val regionsMap = mutableMapOf<String, RegionAlert>()
        val regionsObj = sourceRoot.optJSONObject("regions") ?: root.optJSONObject("regions") ?: JSONObject()
        regionsObj.keys().forEach { rawName ->
            val rObj = regionsObj.optJSONObject(rawName) ?: return@forEach
            val region = GeoCatalog.normalizeRegionName(rawName)
            val closedInRegion = closedAirportsByRegion[region].orEmpty()
            val hasAviation = rObj.optBoolean("aviation") || closedInRegion.isNotEmpty()
            var level = resolveAlertLevel(rObj)
            if (level == AlertLevel.CALM && closedInRegion.isNotEmpty()) {
                level = AlertLevel.AIRPORT_CARPET
            }
            val regionCities = citiesByRegion[region].orEmpty()
            val regionDistricts = districtsByRegion[region].orEmpty()

            val nearestCity = regionCities.minByOrNull { it.distanceKm }
            val centroid = GeoCatalog.regionCentroids[region]
            val dist = nearestCity?.distanceKm ?: centroid?.let {
                GeoCatalog.haversineKm(settings.homeLat, settings.homeLon, it.first, it.second)
            } ?: closedInRegion.firstOrNull()?.distanceKm ?: 0
            val bearing = nearestCity?.bearing ?: centroid?.let {
                GeoCatalog.bearingCardinal(settings.homeLat, settings.homeLon, it.first, it.second)
            } ?: closedInRegion.firstOrNull()?.bearing ?: "—"
            val eta = GeoCatalog.estimateFlightMinutes(dist, level)
            val sourceText = rObj.optString("source_text").trim()
            val tags = extractTypeTags(rObj, extraCarpet = hasAviation)

            regionsMap[region] = RegionAlert(
                regionName = region,
                level = level,
                hasBpla = rObj.optBoolean("bpla") || rObj.optBoolean("bplaFill") ||
                    rObj.optBoolean("uab") || rObj.optBoolean("uabFill"),
                hasRocket = rObj.optBoolean("rocket") || rObj.optBoolean("rocket_level") || rObj.optBoolean("rocketOnRegion"),
                hasPvo = rObj.optBoolean("pvo") || rObj.optBoolean("explosionOnRegion"),
                hasAttention = rObj.optBoolean("attention"),
                hasAviation = hasAviation,
                lastEventTs = rObj.optLong("last_event_ts", 0L),
                sourceText = sourceText,
                calmSummary = buildCalmSummary(
                    level = level,
                    rawText = sourceText,
                    place = region,
                    hasCarpet = hasAviation,
                    closedAirports = closedInRegion.map { it.name }
                ),
                distanceKm = dist,
                bearing = bearing,
                etaMinutes = eta,
                districts = regionDistricts,
                cityMarkers = regionCities,
                closedAirports = closedInRegion,
                typeTags = tags,
                sourceReports = sourceReportsByRegion[region].orEmpty()
            )
        }

        // Also promote any region that has active cities/districts/closed airports even if absent from regionsObj
        (citiesByRegion.keys + closedAirportsByRegion.keys).forEach { region ->
            if (region.isNotEmpty() && !regionsMap.containsKey(region)) {
                val markers = citiesByRegion[region].orEmpty()
                val closedInRegion = closedAirportsByRegion[region].orEmpty()
                val top = markers.maxByOrNull { it.level.severity }
                val level = top?.level ?: if (closedInRegion.isNotEmpty()) AlertLevel.AIRPORT_CARPET else AlertLevel.CALM
                val nearestDist = markers.minByOrNull { it.distanceKm }?.distanceKm
                    ?: closedInRegion.minByOrNull { it.distanceKm }?.distanceKm ?: 0
                val nearestBearing = markers.minByOrNull { it.distanceKm }?.bearing
                    ?: closedInRegion.minByOrNull { it.distanceKm }?.bearing ?: "—"
                val eta = GeoCatalog.estimateFlightMinutes(nearestDist, level)
                val txt = top?.sourceText ?: closedInRegion.firstOrNull()?.sourceText.orEmpty()
                val ts = top?.lastEventTs ?: closedInRegion.firstOrNull()?.lastEventTs ?: 0L
                val hasAviation = closedInRegion.isNotEmpty() || top?.level == AlertLevel.AIRPORT_CARPET

                regionsMap[region] = RegionAlert(
                    regionName = region,
                    level = level,
                    hasBpla = level == AlertLevel.UAV_DANGER,
                    hasRocket = level == AlertLevel.CRITICAL,
                    hasPvo = false,
                    hasAttention = level == AlertLevel.ATTENTION,
                    hasAviation = hasAviation,
                    lastEventTs = ts,
                    sourceText = txt,
                    calmSummary = buildCalmSummary(
                        level = level,
                        rawText = txt,
                        place = region,
                        hasCarpet = hasAviation,
                        closedAirports = closedInRegion.map { it.name }
                    ),
                    distanceKm = nearestDist,
                    bearing = nearestBearing,
                    etaMinutes = eta,
                    districts = districtsByRegion[region].orEmpty(),
                    cityMarkers = markers,
                    closedAirports = closedInRegion
                )
            }
        }

        // 5. Direction flights
        val directionsArr = root.optJSONArray("direction_flights") ?: JSONArray()
        val directions = buildList {
            for (i in 0 until directionsArr.length()) {
                val df = directionsArr.optJSONObject(i) ?: continue
                val from = df.optJSONObject("from") ?: continue
                val to = df.optJSONObject("to")
                val lat = from.optDouble("lat", Double.NaN)
                val lon = from.optDouble("lon", Double.NaN)
                if (lat.isNaN() || lon.isNaN()) continue
                val tLat = to?.optDouble("lat", Double.NaN)?.takeIf { !it.isNaN() }
                val tLon = to?.optDouble("lon", Double.NaN)?.takeIf { !it.isNaN() }
                val txt = df.optString("text").trim()
                val isRocket = "ракет" in txt.lowercase() || "баллист" in txt.lowercase()
                add(
                    FlightDirection(
                        fromName = from.optString("name"),
                        fromLat = lat,
                        fromLon = lon,
                        toName = to?.optString("name").orEmpty(),
                        toLat = tLat,
                        toLon = tLon,
                        text = txt,
                        ts = df.optLong("ts", 0L),
                        isRocket = isRocket
                    )
                )
            }
        }

        // 6. Recent messages -> FeedEvents
        val messagesArr = if (selectedSource != "__all__") {
            root.optJSONObject("recent_by_source")?.optJSONArray(selectedSource)
                ?: root.optJSONArray("recent_messages")
                ?: JSONArray()
        } else {
            root.optJSONArray("recent_messages") ?: JSONArray()
        }

        val feedEvents = buildList {
            val limit = minOf(messagesArr.length(), 400)
            for (i in 0 until limit) {
                val m = messagesArr.optJSONObject(i) ?: continue
                val text = m.optString("text").trim()
                if (text.isEmpty()) continue
                val matchedRegion = findMentionedRegion(text)
                val matchedCity = findMentionedCity(text)
                val coords = matchedCity?.let { it.lat to it.lon }
                    ?: matchedRegion?.let { GeoCatalog.regionCentroids[it] }
                val dist = coords?.let { GeoCatalog.haversineKm(settings.homeLat, settings.homeLon, it.first, it.second) }
                val bearing = coords?.let { GeoCatalog.bearingCardinal(settings.homeLat, settings.homeLon, it.first, it.second) }
                val level = classifyMessageLevel(text)
                val eta = dist?.let { GeoCatalog.estimateFlightMinutes(it, level) }
                val lowText = text.lowercase()
                val isAirport = "ковёр" in lowText || "ковер" in lowText ||
                    "аэропорт" in lowText || "прием и выпуск" in lowText
                val hasBpla = "бпла" in lowText || "дрон" in lowText ||
                    "беспилот" in lowText || "пролет" in lowText || "пролёт" in lowText

                add(
                    FeedEvent(
                        id = "${m.optString("source_id")}_${m.optLong("msg_id", 0L)}_$i",
                        text = text,
                        calmSummary = buildCalmSummary(
                            level = level,
                            rawText = text,
                            place = matchedRegion ?: matchedCity?.name,
                            hasCarpet = isAirport
                        ),
                        timeLabel = m.optString("time_label").trim(),
                        ts = m.optLong("ts", 0L),
                        sourceId = m.optString("source_id").trim(),
                        sourceLabel = m.optString("source_label").trim().ifEmpty { m.optString("source_id") },
                        regionName = matchedRegion ?: matchedCity?.region,
                        distanceKm = dist,
                        bearing = bearing,
                        etaMinutes = eta,
                        level = level,
                        isAirport = isAirport,
                        hasBpla = hasBpla,
                        channel = m.optString("channel").trim()
                    )
                )
            }
        }

        // 7. Vanga forecast
        val vangaItems = root.optJSONObject("vanga")?.optJSONArray("items") ?: JSONArray()
        val forecasts = buildList {
            for (i in 0 until minOf(vangaItems.length(), 30)) {
                val item = vangaItems.optJSONObject(i) ?: continue
                val lat = item.optDouble("lat", Double.NaN)
                val lon = item.optDouble("lon", Double.NaN)
                if (lat.isNaN() || lon.isNaN()) continue
                val rawProb = item.optDouble("probability", 0.0)
                val safeProb = if (rawProb.isFinite()) rawProb.coerceIn(0.0, 1.0) else 0.0
                val dist = GeoCatalog.haversineKm(settings.homeLat, settings.homeLon, lat, lon)
                add(
                    ForecastItem(
                        name = item.optString("name"),
                        region = GeoCatalog.normalizeRegionName(item.optString("region")),
                        lat = lat,
                        lon = lon,
                        probability = safeProb,
                        distanceKm = dist
                    )
                )
            }
        }.sortedByDescending { it.probability }

        val bridgeRaw = root.opt("crimea_bridge")
        val bridgeText = when (bridgeRaw) {
            is String -> bridgeRaw.trim().takeIf { it.isNotEmpty() && it != "null" }
            is JSONObject -> bridgeRaw.optString("text")
                .ifBlank { bridgeRaw.optString("status") }
                .trim()
                .takeIf { it.isNotEmpty() }
            else -> null
        }

        return RadarStateSnapshot(
            hasLoadedOnce = true,
            fetchedAtMillis = System.currentTimeMillis(),
            stateRev = root.optLong("state_rev", 0L),
            pollIntervalSec = root.optDouble("poll_interval_sec", 35.0).roundToInt(),
            serviceMessage = root.optString("service_message").trim(),
            regions = regionsMap,
            cities = citiesList,
            districtsByRegion = districtsByRegion,
            airports = airports,
            directions = directions,
            feedEvents = feedEvents,
            forecasts = forecasts,
            sources = sources,
            activeThreatRegionsCount = regionsMap.values.count { it.level.isThreat },
            activeCityMarkersCount = citiesList.count { it.level.isThreat },
            closedAirportsCount = airports.count { it.closed },
            feedFailover = root.optBoolean("feed_failover", false),
            feedType = root.optString("feed_type").trim(),
            bridgeAlertText = bridgeText,
            seaMarkersCount = root.optJSONArray("sea_markers")?.length() ?: 0,
            routeMarkersCount = root.optJSONArray("route_markers")?.length() ?: 0
        )
    }

    private fun extractTypeTags(obj: JSONObject, extraCarpet: Boolean = false): List<String> = buildList {
        if (obj.optBoolean("rocket") || obj.optBoolean("rocket_level") || obj.optBoolean("rocketOnRegion")) add("Ракета")
        if (obj.optBoolean("pvo")) add("ПВО")
        if (obj.optBoolean("explosionOnRegion")) add("Взрыв")
        if (obj.optBoolean("bpla") || obj.optBoolean("bplaFill")) add("БПЛА")
        if (obj.optBoolean("uab") || obj.optBoolean("uabFill")) add("УАБ")
        if (obj.optBoolean("mvsh") || obj.optBoolean("mvshFill")) add("МВШ")
        if (obj.optBoolean("fpv")) add("FPV")
        if (obj.optBoolean("attention")) add("Внимание")
        if (obj.optBoolean("aviation") || extraCarpet) add("Ковёр")
    }

    private fun resolveAirportRegion(
        rawRegion: String,
        city: String,
        name: String,
        lat: Double,
        lon: Double
    ): String {
        val normRaw = GeoCatalog.normalizeRegionName(rawRegion)
        if (normRaw.isNotEmpty()) return normRaw

        val cityLow = city.lowercase()
        val nameLow = name.lowercase()
        GeoCatalog.cities.firstOrNull { c ->
            val n = c.name.lowercase()
            cityLow.contains(n) || nameLow.contains(n)
        }?.let { return it.region }

        when {
            "жуковск" in nameLow || "раменск" in nameLow -> return "Московская область"
            "шереметьев" in nameLow || "домодедов" in nameLow || "внуков" in nameLow -> return "Москва"
            "пулков" in nameLow -> return "Санкт-Петербург"
            "гагарин" in nameLow -> return "Саратовская область"
            "курумоч" in nameLow -> return "Самарская область"
            "донско" in nameLow -> return "Тамбовская область"
            "храбров" in nameLow -> return "Калининградская область"
            "платов" in nameLow -> return "Ростовская область"
        }

        val nearestCentroid = GeoCatalog.regionCentroids.minByOrNull { (_, coords) ->
            GeoCatalog.haversineKm(lat, lon, coords.first, coords.second)
        }
        if (nearestCentroid != null) {
            val d = GeoCatalog.haversineKm(lat, lon, nearestCentroid.value.first, nearestCentroid.value.second)
            if (d <= 220) return nearestCentroid.key
        }
        return ""
    }

    private fun resolveAlertLevel(obj: JSONObject): AlertLevel {
        val rocket = obj.optBoolean("rocket") || obj.optBoolean("rocket_level") || obj.optBoolean("rocketOnRegion")
        val pvo = obj.optBoolean("pvo") || obj.optBoolean("explosionOnRegion")
        val danger = obj.optBoolean("danger")
        val bpla = obj.optBoolean("bpla") || obj.optBoolean("bplaFill") || obj.optBoolean("uab") || obj.optBoolean("uabFill") || obj.optBoolean("mvsh") || obj.optBoolean("mvshFill") || obj.optBoolean("fpv")
        val attention = obj.optBoolean("attention")
        val aviation = obj.optBoolean("aviation")

        return when {
            rocket || pvo || danger -> AlertLevel.CRITICAL
            bpla -> AlertLevel.UAV_DANGER
            attention -> AlertLevel.ATTENTION
            aviation -> AlertLevel.AIRPORT_CARPET
            else -> AlertLevel.CALM
        }
    }

    private fun classifyMessageLevel(text: String): AlertLevel {
        val low = text.lowercase()
        val hasThreatText = "ракетн" in low || "баллист" in low || "пво" in low ||
            "взрыв" in low || "бпла" in low || "дрон" in low || "беспилот" in low ||
            "внимани" in low || "желт" in low || "жёлт" in low
        return when {
            ("отбой" in low || "снята" in low || "чисто" in low) && !hasThreatText -> AlertLevel.ALL_CLEAR
            "ракетн" in low || "баллист" in low || "пво" in low || "взрыв" in low -> AlertLevel.CRITICAL
            "бпла" in low || "дрон" in low || "беспилот" in low || "пролет" in low || "пролёт" in low -> AlertLevel.UAV_DANGER
            "ковёр" in low || "ковер" in low || "аэропорт" in low || "прием и выпуск" in low -> AlertLevel.AIRPORT_CARPET
            "внимани" in low || "желт" in low || "жёлт" in low -> AlertLevel.ATTENTION
            else -> AlertLevel.ATTENTION
        }
    }

    fun buildCalmSummary(
        level: AlertLevel,
        rawText: String,
        place: String?,
        hasCarpet: Boolean = false,
        closedAirports: List<String> = emptyList()
    ): String {
        val prefix = place?.let { "$it: " }.orEmpty()
        val base = when (level) {
            AlertLevel.CALM -> if (hasCarpet) {
                "${prefix}Временные ограничения на приём и выпуск рейсов (план «Ковёр»)."
            } else {
                "${prefix}Угроз нет, обстановка спокойная."
            }
            AlertLevel.ALL_CLEAR -> "${prefix}Ограничения сняты, обстановка нормализовалась."
            AlertLevel.AIRPORT_CARPET -> "${prefix}Временные ограничения на приём и выпуск рейсов (план «Ковёр»)."
            AlertLevel.ATTENTION -> "${prefix}Режим повышенного внимания по небу."
            AlertLevel.UAV_DANGER -> {
                if ("курс" in rawText.lowercase() || "прол" in rawText.lowercase()) {
                    "${prefix}Отмечен пролёт БПЛА. Лучше держаться подальше от открытых окон."
                } else {
                    "${prefix}Опасность по БПЛА. Следите за обновлениями в регионе."
                }
            }
            AlertLevel.CRITICAL -> "${prefix}Воздушная тревога. Перейдите в безопасное помещение."
        }
        if (hasCarpet && level != AlertLevel.AIRPORT_CARPET && level != AlertLevel.CALM) {
            val airportNames = if (closedAirports.isNotEmpty()) {
                " (${closedAirports.joinToString(", ")})"
            } else ""
            return "$base Также действует план «Ковёр»$airportNames."
        }
        if (level == AlertLevel.AIRPORT_CARPET && closedAirports.isNotEmpty()) {
            return "$base Закрытые аэропорты: ${closedAirports.joinToString(", ")}."
        }
        return base
    }

    private fun findMentionedRegion(text: String): String? {
        val low = text.lowercase()
        GeoCatalog.regionCentroids.keys.forEach { region ->
            val stem = region.lowercase()
                .replace(" область", "")
                .replace(" край", "")
                .replace("республика ", "")
            if (stem.length >= 4 && stem in low) {
                return GeoCatalog.normalizeRegionName(region)
            }
        }
        return null
    }

    private fun findMentionedCity(text: String): GeoCity? {
        val low = text.lowercase()
        return GeoCatalog.cities.firstOrNull { it.name.lowercase() in low }
    }

    fun getAvailableRegions(context: Context): List<String> {
        cachedRegionsList?.let { return it }
        val base = loadBaseGeoJson(context)
        val names = mutableSetOf<String>()
        names.addAll(GeoCatalog.popularRegions)
        try {
            val features = JSONObject(base).optJSONArray("features") ?: JSONArray()
            for (i in 0 until features.length()) {
                val props = features.optJSONObject(i)?.optJSONObject("properties") ?: continue
                val name = props.optString("name_ru").trim()
                if (name.isNotEmpty()) names.add(GeoCatalog.normalizeRegionName(name))
            }
        } catch (_: Exception) {
        }
        return names.sorted().also { cachedRegionsList = it }
    }

    fun loadBaseGeoJson(context: Context): String {
        cachedBaseRegionsJson?.let { return it }
        return context.assets.open("russia_regions.geojson").bufferedReader().use { it.readText() }
            .also { cachedBaseRegionsJson = it }
    }

    fun buildColoredRegionsGeoJson(
        context: Context,
        snapshot: RadarStateSnapshot,
        watchedRegions: Set<String>,
        darkTheme: Boolean
    ): String {
        val base = JSONObject(loadBaseGeoJson(context))
        val features = base.optJSONArray("features") ?: return base.toString()

        val calmFill = if (darkTheme) "#140D2A" else "#DED3F5"
        val watchedFill = if (darkTheme) "#22174A" else "#CFC0F0"
        val calmLine = if (darkTheme) "#4C358A" else "#A993DB"

        for (i in 0 until features.length()) {
            val feat = features.optJSONObject(i) ?: continue
            val props = feat.optJSONObject("properties") ?: continue
            val rawName = props.optString("name_ru")
            val region = GeoCatalog.normalizeRegionName(rawName)
            val alert = snapshot.regions[region]
            val isWatched = region in watchedRegions

            val level = alert?.level ?: AlertLevel.CALM
            val (fillColor, lineColor, fillOpacity) = when (level) {
                AlertLevel.CRITICAL -> Triple("#F43F5E", "#FDA4AF", 0.50)
                AlertLevel.UAV_DANGER -> Triple("#D946EF", "#F0ABFC", 0.42)
                AlertLevel.ATTENTION -> Triple("#9333EA", "#C084FC", 0.34)
                AlertLevel.AIRPORT_CARPET -> Triple("#6366F1", "#A5B4FC", 0.30)
                AlertLevel.ALL_CLEAR -> Triple("#818CF8", "#C7D2FE", 0.22)
                AlertLevel.CALM -> Triple(
                    if (isWatched) watchedFill else calmFill,
                    if (isWatched) "#8B5CF6" else calmLine,
                    if (isWatched) 0.56 else 0.38
                )
            }
            val extrusionHeight = when (level) {
                AlertLevel.CRITICAL -> 1.0
                AlertLevel.UAV_DANGER -> 1.0
                AlertLevel.ATTENTION -> 1.0
                else -> 0.0
            }
            props.put("normalized_name", region)
            props.put("alert_severity", level.severity)
            props.put("fill_color", fillColor)
            props.put("line_color", lineColor)
            props.put("fill_opacity", fillOpacity)
            props.put("extrusion_height", extrusionHeight)
        }
        return base.toString()
    }

    fun buildCityCatalogGeoJson(settings: SkySettings): String {
        val majorCities = setOf(
            "Москва", "Санкт-Петербург", "Пермь", "Екатеринбург", "Казань",
            "Нижний Новгород", "Самара", "Воронеж", "Ростов-на-Дону", "Краснодар",
            "Волгоград", "Саратов", "Тюмень", "Челябинск", "Уфа", "Курск", "Белгород", "Крым"
        )
        val features = JSONArray()
        GeoCatalog.cities.forEachIndexed { idx, c ->
            if (c.name == settings.homeCityName) return@forEachIndexed
            val sortKey = if (c.name in majorCities) 1 else 2
            features.put(
                JSONObject().apply {
                    put("type", "Feature")
                    put("geometry", JSONObject().apply {
                        put("type", "Point")
                        put("coordinates", JSONArray().put(c.lon).put(c.lat))
                    })
                    put("properties", JSONObject().apply {
                        put("icon", "city-cat-$idx")
                        put("sort_key", sortKey)
                        put("name", c.name)
                        put("region", c.region)
                    })
                }
            )
        }
        return JSONObject().apply {
            put("type", "FeatureCollection")
            put("features", features)
        }.toString()
    }

    fun buildCityMarkersGeoJson(snapshot: RadarStateSnapshot): String {
        val features = JSONArray()
        snapshot.cities.forEach { c ->
            val iconName = when {
                c.hasRocket -> "icon-rocket"
                c.level == AlertLevel.CRITICAL -> "icon-critical"
                c.level == AlertLevel.UAV_DANGER -> "icon-uav"
                c.level == AlertLevel.ATTENTION -> "icon-attention"
                c.level == AlertLevel.AIRPORT_CARPET -> "icon-airport-closed"
                else -> "icon-attention"
            }
            features.put(
                JSONObject().apply {
                    put("type", "Feature")
                    put("geometry", JSONObject().apply {
                        put("type", "Point")
                        put("coordinates", JSONArray().put(c.lon).put(c.lat))
                    })
                    put("properties", JSONObject().apply {
                        put("key", c.key)
                        put("name", c.name)
                        put("region", c.region)
                        put("icon", iconName)
                        put("badge_icon", "threat-lbl-${c.key}")
                        put("severity", c.level.severity)
                    })
                }
            )
        }
        return JSONObject().apply {
            put("type", "FeatureCollection")
            put("features", features)
        }.toString()
    }

    private fun resolveDestination(df: FlightDirection): Pair<Double, Double>? {
        if (df.toLat != null && df.toLon != null) return df.toLat to df.toLon
        return GeoCatalog.regionCentroids[GeoCatalog.normalizeRegionName(df.toName)]
    }

    fun buildMovingDronesFeatureCollection(snapshot: RadarStateSnapshot, phase: Float): FeatureCollection {
        val features = ArrayList<Feature>(32)
        // 1. Drones & rockets gliding along active direction_flights corridors
        snapshot.directions.forEachIndexed { idx, df ->
            val dest = resolveDestination(df) ?: return@forEachIndexed
            val t = ((phase + idx * 0.27f) % 1.0f)
            val lat = df.fromLat + (dest.first - df.fromLat) * t
            val lon = df.fromLon + (dest.second - df.fromLon) * t
            val bearing = GeoCatalog.bearingDegrees(df.fromLat, df.fromLon, dest.first, dest.second)
            val feat = Feature.fromGeometry(Point.fromLngLat(lon, lat))
            feat.addStringProperty("icon", if (df.isRocket) "icon-rocket-moving" else "icon-uav-moving")
            feat.addNumberProperty("bearing", bearing)
            feat.addStringProperty("region", GeoCatalog.normalizeRegionName(df.toName))
            feat.addStringProperty("label", "${df.fromName} → ${df.toName}")
            features.add(feat)
        }
        // 2. Patrolling drones & rockets over active cities/regions
        snapshot.cities
            .filter { it.level == AlertLevel.UAV_DANGER || it.level == AlertLevel.CRITICAL || it.hasRocket }
            .take(14)
            .forEachIndexed { idx, c ->
                val speedMul = if (c.hasRocket) 1.5 else 1.0
                val angle = (phase * 2.0 * PI * speedMul + idx * 0.9)
                val radiusDeg = 0.26
                val lat = c.lat + sin(angle) * radiusDeg * 0.65
                val lon = c.lon + cos(angle) * radiusDeg
                val bearing = ((Math.toDegrees(atan2(cos(angle), -sin(angle))) + 360.0) % 360.0)
                val feat = Feature.fromGeometry(Point.fromLngLat(lon, lat))
                feat.addStringProperty("icon", if (c.hasRocket) "icon-rocket-moving" else "icon-uav-moving")
                feat.addNumberProperty("bearing", bearing)
                feat.addStringProperty("region", c.region)
                feat.addStringProperty("label", c.name)
                features.add(feat)
            }
        // 3. Also launch patrol drones & rockets over active regions that have no city marker yet
        snapshot.regions.values
            .filter {
                (it.hasRocket || it.level == AlertLevel.CRITICAL || it.level == AlertLevel.UAV_DANGER) &&
                    it.cityMarkers.none { m -> m.level == AlertLevel.UAV_DANGER || m.level == AlertLevel.CRITICAL || m.hasRocket }
            }
            .sortedByDescending { it.level.severity }
            .take(12)
            .forEachIndexed { idx, r ->
                val c = GeoCatalog.regionCentroids[r.regionName] ?: return@forEachIndexed
                val isRocket = r.hasRocket || r.level == AlertLevel.CRITICAL
                val speedMul = if (isRocket) 1.45 else 1.0
                val angle = (phase * 2.0 * PI * speedMul + idx * 1.15)
                val radiusDeg = 0.38
                val lat = c.first + sin(angle) * radiusDeg * 0.62
                val lon = c.second + cos(angle) * radiusDeg
                val bearing = ((Math.toDegrees(atan2(cos(angle), -sin(angle))) + 360.0) % 360.0)
                val feat = Feature.fromGeometry(Point.fromLngLat(lon, lat))
                feat.addStringProperty("icon", if (isRocket) "icon-rocket-moving" else "icon-uav-moving")
                feat.addNumberProperty("bearing", bearing)
                feat.addStringProperty("region", r.regionName)
                feat.addStringProperty("label", if (isRocket) "Ракетная опасность" else "БПЛА")
                features.add(feat)
            }
        return FeatureCollection.fromFeatures(features)
    }

    fun buildMovingDronesGeoJson(snapshot: RadarStateSnapshot, phase: Float): String =
        buildMovingDronesFeatureCollection(snapshot, phase).toJson()

    fun buildAirportsGeoJson(snapshot: RadarStateSnapshot): String {
        val features = JSONArray()
        snapshot.airports.forEach { a ->
            val label = if (a.closed) "✈ ${a.name} · Ковёр" else a.name
            features.put(
                JSONObject().apply {
                    put("type", "Feature")
                    put("geometry", JSONObject().apply {
                        put("type", "Point")
                        put("coordinates", JSONArray().put(a.lon).put(a.lat))
                    })
                    put("properties", JSONObject().apply {
                        put("key", a.key)
                        put("name", label)
                        put("region", a.region)
                        put("closed", a.closed)
                        put("icon", if (a.closed) "icon-airport-closed" else "icon-airport-open")
                        put("badge_icon", "airport-lbl-${a.key}")
                    })
                }
            )
        }
        return JSONObject().apply {
            put("type", "FeatureCollection")
            put("features", features)
        }.toString()
    }

    fun buildDirectionsGeoJson(snapshot: RadarStateSnapshot): String {
        val features = JSONArray()
        snapshot.directions.forEach { df ->
            val dest = resolveDestination(df) ?: return@forEach
            features.put(
                JSONObject().apply {
                    put("type", "Feature")
                    put("geometry", JSONObject().apply {
                        put("type", "LineString")
                        put("coordinates", JSONArray().apply {
                            put(JSONArray().put(df.fromLon).put(df.fromLat))
                            put(JSONArray().put(dest.second).put(dest.first))
                        })
                    })
                    put("properties", JSONObject().apply {
                        put("label", "${df.fromName} → ${df.toName}")
                    })
                }
            )
        }
        return JSONObject().apply {
            put("type", "FeatureCollection")
            put("features", features)
        }.toString()
    }

    fun buildSafetyCirclesGeoJson(settings: SkySettings): String {
        val features = JSONArray()
        if (settings.showSafetyCircles) {
            features.put(circleFeature(settings.homeLat, settings.homeLon, settings.closeRadiusKm, "close"))
            features.put(circleFeature(settings.homeLat, settings.homeLon, settings.farRadiusKm, "far"))
        }
        // Home city marker feature
        features.put(
            JSONObject().apply {
                put("type", "Feature")
                put("geometry", JSONObject().apply {
                    put("type", "Point")
                    put("coordinates", JSONArray().put(settings.homeLon).put(settings.homeLat))
                })
                put("properties", JSONObject().apply {
                    put("kind", "home")
                    put("name", settings.homeCityName)
                })
            }
        )
        return JSONObject().apply {
            put("type", "FeatureCollection")
            put("features", features)
        }.toString()
    }

    private fun circleFeature(lat: Double, lon: Double, radiusKm: Int, kind: String): JSONObject {
        val ring = JSONArray()
        val steps = 64
        val earthR = 6371.0
        val angDist = radiusKm / earthR
        val lat1 = Math.toRadians(lat)
        val lon1 = Math.toRadians(lon)
        for (i in 0..steps) {
            val brng = 2.0 * PI * i / steps
            val lat2 = asin(sin(lat1) * cos(angDist) + cos(lat1) * sin(angDist) * cos(brng))
            val lon2 = lon1 + atan2(
                sin(brng) * sin(angDist) * cos(lat1),
                cos(angDist) - sin(lat1) * sin(lat2)
            )
            ring.put(JSONArray().put(Math.toDegrees(lon2)).put(Math.toDegrees(lat2)))
        }
        return JSONObject().apply {
            put("type", "Feature")
            put("geometry", JSONObject().apply {
                put("type", "Polygon")
                put("coordinates", JSONArray().put(ring))
            })
            put("properties", JSONObject().apply {
                put("kind", kind)
                put("radius_km", radiusKm)
            })
        }
    }
}
