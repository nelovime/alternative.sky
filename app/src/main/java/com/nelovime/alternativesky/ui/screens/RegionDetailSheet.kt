package com.nelovime.alternativesky.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nelovime.alternativesky.data.*
import com.nelovime.alternativesky.ui.components.SkyGlassCard
import com.nelovime.alternativesky.ui.components.StatusPill
import com.nelovime.alternativesky.ui.components.bounceClick
import com.nelovime.alternativesky.ui.components.colorForLevel
import com.nelovime.alternativesky.ui.components.verticalFadeEdge
import com.nelovime.alternativesky.ui.theme.LocalIsTablet
import com.nelovime.alternativesky.ui.theme.LocalSkyPalette
import com.nelovime.alternativesky.ui.theme.MeloyaviSansFont
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/**
 * In-hierarchy Liquid Glass region detail drawer.
 * Avoids separate DialogWrapper windows over TextureView so opening a region never crashes
 * and allows real-time optical glass refraction over the 3D map and tabs.
 */
@Composable
fun RegionDetailSheetOverlay(
    regionName: String?,
    snapshot: RadarStateSnapshot,
    settings: SkySettings,
    externalIntel: ExternalIntelSnapshot = ExternalIntelSnapshot(),
    onToggleWatchRegion: (String) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val visible = regionName != null
    var lastRegion by remember { mutableStateOf(regionName.orEmpty()) }
    if (regionName != null) {
        lastRegion = regionName
    }

    val isTablet = LocalIsTablet.current

    if (visible) {
        BackHandler(onBack = onDismiss)
    }

    Box(modifier = modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(tween(220)),
            exit = fadeOut(tween(180))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.42f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss
                    )
            )
        }

        val enterAnim = if (isTablet) {
            slideInHorizontally(
                animationSpec = spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow),
                initialOffsetX = { it }
            ) + fadeIn(tween(220))
        } else {
            slideInVertically(
                animationSpec = spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow),
                initialOffsetY = { it }
            ) + fadeIn(tween(220))
        }

        val exitAnim = if (isTablet) {
            slideOutHorizontally(tween(200), targetOffsetX = { it }) + fadeOut(tween(160))
        } else {
            slideOutVertically(tween(200), targetOffsetY = { it }) + fadeOut(tween(160))
        }

        AnimatedVisibility(
            visible = visible,
            enter = enterAnim,
            exit = exitAnim,
            modifier = Modifier.align(if (isTablet) Alignment.CenterEnd else Alignment.BottomCenter)
        ) {
            if (lastRegion.isNotEmpty()) {
                RegionDetailContentCard(
                    regionName = lastRegion,
                    snapshot = snapshot,
                    settings = settings,
                    externalIntel = externalIntel,
                    isTablet = isTablet,
                    onToggleWatchRegion = onToggleWatchRegion,
                    onDismiss = onDismiss
                )
            }
        }
    }
}

@Composable
private fun RegionDetailContentCard(
    regionName: String,
    snapshot: RadarStateSnapshot,
    settings: SkySettings,
    externalIntel: ExternalIntelSnapshot,
    isTablet: Boolean,
    onToggleWatchRegion: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalSkyPalette.current
    val context = LocalContext.current
    val alert = snapshot.regions[regionName]
    val level = alert?.level ?: AlertLevel.CALM
    val isWatched = regionName in settings.watchedRegions

    val centroid = GeoCatalog.regionCentroids[regionName]
    val distKm = alert?.distanceKm?.takeIf { it > 0 }
        ?: centroid?.let { GeoCatalog.haversineKm(settings.homeLat, settings.homeLon, it.first, it.second) }
        ?: 0
    val bearing = alert?.bearing?.takeIf { it != "—" }
        ?: centroid?.let { GeoCatalog.bearingCardinal(settings.homeLat, settings.homeLon, it.first, it.second) }
        ?: "—"
    val etaMinutes = alert?.etaMinutes ?: GeoCatalog.estimateFlightMinutes(distKm, level)

    val districts = alert?.districts.orEmpty().ifEmpty { snapshot.districtsByRegion[regionName].orEmpty() }
    val cityMarkers = alert?.cityMarkers.orEmpty().ifEmpty { snapshot.cities.filter { it.region == regionName } }
    val closedAirports = alert?.closedAirports.orEmpty()
        .ifEmpty { snapshot.airports.filter { it.closed && it.region == regionName } }
    val hasCarpet = alert?.hasCarpet == true || closedAirports.isNotEmpty()
    val statusLabel = alert?.combinedStatusLabel()
        ?: if (hasCarpet && level.isThreat) "${level.calmLabel} и Ковёр" else level.calmLabel

    val regionStem = regionName.lowercase()
        .replace(" область", "")
        .replace(" край", "")
        .replace("республика ", "")
    val allRelatedEvents = remember(snapshot.feedEvents, regionName) {
        snapshot.feedEvents.filter {
            it.regionName == regionName || (regionStem.length >= 4 && regionStem in it.text.lowercase())
        }
    }
    var showAllEvents by remember(regionName) { mutableStateOf(false) }
    val relatedEvents = if (showAllEvents) allRelatedEvents.take(40) else allRelatedEvents.take(12)

    val relatedExternal = remember(externalIntel.items, regionName, closedAirports) {
        if (!settings.showExternalSources) return@remember emptyList()
        val airportNames = closedAirports.map { it.name.lowercase() }.filter { it.length >= 4 }
        externalIntel.items.filter { item ->
            item.regionName == regionName ||
                (regionStem.length >= 4 && (regionStem in item.title.lowercase() || regionStem in item.summary.lowercase())) ||
                airportNames.any { it in item.summary.lowercase() }
        }.take(6)
    }
    val relatedDirections = snapshot.directions.filter {
        regionName.lowercase() in it.toName.lowercase() || regionName.lowercase() in it.text.lowercase()
    }
    val regionForecast = snapshot.forecasts
        .filter { it.region == regionName }
        .maxByOrNull { it.probability }

    val cardShape = if (isTablet) {
        RoundedCornerShape(28.dp)
    } else {
        RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp, bottomStart = 24.dp, bottomEnd = 24.dp)
    }

    val cardMod = if (isTablet) {
        Modifier
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(end = 16.dp, top = 12.dp, bottom = 12.dp)
            .widthIn(max = 440.dp)
            .fillMaxWidth()
            .fillMaxHeight(0.92f)
    } else {
        Modifier
            .fillMaxWidth()
            .fillMaxHeight(0.84f)
            .padding(horizontal = 8.dp)
            .navigationBarsPadding()
            .padding(bottom = 8.dp)
    }

    var dragAccumulated by remember { mutableFloatStateOf(0f) }

    SkyGlassCard(
        modifier = cardMod
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            ),
        shape = cardShape,
        alphaBoost = 0.16f,
        blurBoostDp = 5.0f,
        frostEdge = true,
        borderColor = if (level.isThreat || hasCarpet) palette.colorForLevel(level).copy(alpha = 0.48f) else null
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Drag handle + close button header
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerInput(Unit) {
                        detectVerticalDragGestures(
                            onDragEnd = { dragAccumulated = 0f },
                            onVerticalDrag = { _, dragAmount ->
                                dragAccumulated += dragAmount
                                if (dragAccumulated > 90f) {
                                    dragAccumulated = 0f
                                    onDismiss()
                                }
                            }
                        )
                    }
                    .padding(horizontal = 20.dp, vertical = 12.dp)
            ) {
                if (!isTablet) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .width(42.dp)
                            .height(4.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(palette.glassBorder.copy(alpha = 0.45f))
                    )
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(palette.glassSurfaceStrong.copy(alpha = 0.65f))
                        .bounceClick(onClick = onDismiss),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Закрыть",
                        tint = palette.textSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalFadeEdge(topFadeFraction = 0.02f, bottomFadeFraction = 0.08f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 26.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Title + Combined Status + Watch toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = regionName,
                            color = palette.textPrimary,
                            fontSize = 21.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        StatusPill(level = level, customLabel = statusLabel)
                    }

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                if (isWatched) palette.accent.copy(alpha = 0.22f)
                                else palette.glassSurfaceStrong.copy(alpha = 0.72f)
                            )
                            .border(
                                1.dp,
                                if (isWatched) palette.accent else palette.glassBorder.copy(alpha = 0.25f),
                                RoundedCornerShape(14.dp)
                            )
                            .bounceClick { onToggleWatchRegion(regionName) }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = if (isWatched) Icons.Rounded.NotificationsActive else Icons.Rounded.NotificationsNone,
                                contentDescription = null,
                                tint = if (isWatched) palette.accent else palette.textSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (isWatched) "Отслеживается" else "Отслеживать",
                                color = if (isWatched) palette.accent else palette.textPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }

                // Summary card (combines danger & carpet seamlessly)
                SkyGlassCard(modifier = Modifier.fillMaxWidth(), refract = false) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = alert?.calmSummary ?: RadarRepository.buildCalmSummary(
                                level = level,
                                rawText = "",
                                place = regionName,
                                hasCarpet = hasCarpet,
                                closedAirports = closedAirports.map { it.name }
                            ),
                            color = palette.textPrimary,
                            fontSize = 14.sp,
                            lineHeight = 20.sp
                        )
                        if (alert != null && alert.lastEventTs > 0) {
                            Text(
                                text = "Обновлено по региону: ${formatTimestamp(alert.lastEventTs)}",
                                color = palette.textMuted,
                                fontSize = 11.sp
                            )
                        }
                    }
                }

                // 3 Metric tiles
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MetricTile(
                        label = "От ${settings.homeCityName}",
                        value = if (distKm > 0) "$distKm км" else "—",
                        modifier = Modifier.weight(1f)
                    )
                    MetricTile(
                        label = "Направление",
                        value = bearing,
                        modifier = Modifier.weight(1f)
                    )
                    MetricTile(
                        label = "Подлёт (~)",
                        value = GeoCatalog.formatEta(etaMinutes),
                        modifier = Modifier.weight(1f)
                    )
                }

                // Cross-source confirmation (ВРВ / ЛПР / Локатор России) + raw tags/source_text
                if (alert != null && (snapshot.sources.isNotEmpty() || alert.typeTags.isNotEmpty() || (settings.showRawDetails && alert.sourceText.isNotBlank()))) {
                    val reports = alert.sourceReports
                    val allSources = snapshot.sources
                    if (allSources.isNotEmpty() && (level.isThreat || hasCarpet || reports.isNotEmpty())) {
                        val confirmedCount = reports.size
                        SkyGlassCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp), refract = false) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Сверка источников: $confirmedCount из ${allSources.size}",
                                    color = palette.textPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                ChipWrapRow(horizontalSpacing = 6.dp, verticalSpacing = 6.dp) {
                                    allSources.forEach { src ->
                                        val rep = reports.firstOrNull { it.sourceId == src.id }
                                        val chipColor = if (rep != null) palette.colorForLevel(rep.level) else palette.textMuted
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(chipColor.copy(alpha = if (rep != null) 0.18f else 0.10f))
                                                .border(1.dp, chipColor.copy(alpha = 0.38f), RoundedCornerShape(10.dp))
                                                .padding(horizontal = 9.dp, vertical = 4.dp)
                                        ) {
                                            Text(
                                                text = if (rep != null) "${src.label}: ${rep.level.calmLabel}" else "${src.label}: тихо",
                                                color = if (rep != null) palette.textPrimary else palette.textMuted,
                                                fontSize = 11.sp
                                            )
                                        }
                                    }
                                }
                                if (settings.showRawDetails) {
                                    reports.filter { it.sourceText.isNotBlank() }.forEach { rep ->
                                        Text(
                                            text = "${rep.label}: ${rep.sourceText}",
                                            color = palette.textSecondary,
                                            fontSize = 11.sp,
                                            lineHeight = 16.sp
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (alert.typeTags.isNotEmpty()) {
                        ChipWrapRow(horizontalSpacing = 6.dp, verticalSpacing = 6.dp) {
                            alert.typeTags.forEach { tag ->
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(palette.accent.copy(alpha = 0.15f))
                                        .border(1.dp, palette.accent.copy(alpha = 0.35f), RoundedCornerShape(999.dp))
                                        .padding(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = tag,
                                        color = palette.textPrimary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }
                    }

                    if (settings.showRawDetails && alert.sourceText.isNotBlank()) {
                        SkyGlassCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), refract = false) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "Исходная запись мониторинга",
                                    color = palette.accent,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = alert.sourceText,
                                    color = palette.textPrimary,
                                    fontSize = 12.sp,
                                    lineHeight = 17.sp
                                )
                            }
                        }
                    }
                }

                // Closed Airports in this region (План «Ковёр»)
                if (closedAirports.isNotEmpty()) {
                    SectionHeader("План «Ковёр» в аэропортах (${closedAirports.size})")
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        closedAirports.forEach { airport ->
                            SkyGlassCard(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp),
                                refract = false,
                                borderColor = palette.statusAirport.copy(alpha = 0.45f)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.FlightTakeoff,
                                            contentDescription = null,
                                            tint = palette.statusAirport,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Column {
                                            Text(
                                                text = airport.name,
                                                color = palette.textPrimary,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Text(
                                                text = if (settings.showRawDetails && airport.sourceText.isNotBlank()) {
                                                    airport.sourceText
                                                } else {
                                                    "Временные ограничения на приём и выпуск рейсов"
                                                },
                                                color = palette.textSecondary,
                                                fontSize = 11.sp,
                                                lineHeight = 15.sp
                                            )
                                        }
                                    }
                                    Text(
                                        text = "${airport.distanceKm} км",
                                        color = palette.accent,
                                        fontFamily = MeloyaviSansFont,
                                        fontSize = 12.sp
                                    )
                                }
                            }
                        }
                    }
                }

                // Forecast insight (safe NaN guard)
                if (settings.showForecastInsight && regionForecast != null && regionForecast.probability.isFinite()) {
                    val pct = (regionForecast.probability.coerceIn(0.0, 1.0) * 100).roundToInt()
                    SkyGlassCard(modifier = Modifier.fillMaxWidth(), refract = false) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Оценка вероятности активности",
                                    color = palette.textPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = "Ближайший узел расчёта: ${regionForecast.name}",
                                    color = palette.textSecondary,
                                    fontSize = 12.sp
                                )
                            }
                            Text(
                                text = "$pct%",
                                color = palette.accent,
                                fontFamily = MeloyaviSansFont,
                                fontSize = 22.sp
                            )
                        }
                    }
                }

                // Affected districts
                if (districts.isNotEmpty()) {
                    SectionHeader("Затронутые районы (${districts.size})")
                    ChipWrapRow(
                        horizontalSpacing = 8.dp,
                        verticalSpacing = 8.dp
                    ) {
                        districts.take(60).forEach { d ->
                            val c = palette.colorForLevel(d.level)
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(c.copy(alpha = 0.16f))
                                    .border(1.dp, c.copy(alpha = 0.38f), RoundedCornerShape(12.dp))
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = d.name,
                                    color = palette.textPrimary,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                }

                // Active cities in region
                if (cityMarkers.isNotEmpty()) {
                    SectionHeader("Города и точки фиксации (${cityMarkers.size})")
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        cityMarkers.take(20).forEach { city ->
                            SkyGlassCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), refract = false) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = city.name + if (city.typeTags.isNotEmpty()) " · ${city.typeTags.joinToString("/")}" else "",
                                                color = palette.textPrimary,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Medium
                                            )
                                            Text(
                                                text = "${city.distanceKm} км (${city.bearing}) · ${city.level.calmLabel}",
                                                color = palette.textSecondary,
                                                fontSize = 12.sp
                                            )
                                        }
                                        if (city.etaMinutes != null) {
                                            Text(
                                                text = GeoCatalog.formatEta(city.etaMinutes),
                                                color = palette.accent,
                                                fontFamily = MeloyaviSansFont,
                                                fontSize = 13.sp
                                            )
                                        }
                                    }
                                    if (settings.showRawDetails && city.sourceText.isNotBlank()) {
                                        Text(
                                            text = city.sourceText,
                                            color = palette.textMuted,
                                            fontSize = 11.sp,
                                            lineHeight = 15.sp
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Flight directions
                if (relatedDirections.isNotEmpty()) {
                    SectionHeader("Направления движения")
                    relatedDirections.forEach { df ->
                        SkyGlassCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), refract = false) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.NearMe,
                                    contentDescription = null,
                                    tint = palette.accent,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = df.text.ifEmpty { "${df.fromName} → ${df.toName}" },
                                    color = palette.textPrimary,
                                    fontSize = 13.sp
                                )
                            }
                        }
                    }
                }

                // Calm action reminder
                SkyGlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    refract = false,
                    borderColor = palette.accent.copy(alpha = 0.28f)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ShieldMoon,
                                contentDescription = null,
                                tint = palette.accent,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Рекомендации",
                                color = palette.textPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Text(
                            text = calmAdviceFor(level, hasCarpet),
                            color = palette.textSecondary,
                            fontSize = 12.sp,
                            lineHeight = 18.sp
                        )
                    }
                }

                // External confirmation (Росавиация @favt_info & Russian news RSS)
                if (relatedExternal.isNotEmpty()) {
                    SectionHeader("Росавиация и СМИ по региону (${relatedExternal.size})")
                    relatedExternal.forEach { item ->
                        SkyGlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            refract = false,
                            onClick = {
                                if (item.url.startsWith("https://")) {
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(item.url)))
                                    }
                                }
                            }
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = item.source.label,
                                        color = if (item.source == ExternalSourceKind.ROSAVIATSIA) palette.statusAirport else palette.accent,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        if (item.publishedAtMillis > 0L) {
                                            Text(
                                                text = formatTimestamp(item.publishedAtMillis),
                                                color = palette.textMuted,
                                                fontSize = 11.sp
                                            )
                                        }
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                            contentDescription = "Открыть источник",
                                            tint = palette.textMuted,
                                            modifier = Modifier.size(13.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = item.title,
                                    color = palette.textPrimary,
                                    fontSize = 12.sp,
                                    lineHeight = 17.sp
                                )
                            }
                        }
                    }
                }

                // Recent chronology
                if (relatedEvents.isNotEmpty()) {
                    SectionHeader("Хронология сообщений (${allRelatedEvents.size})")
                    relatedEvents.forEach { ev ->
                        var expandedEv by remember(ev.id) { mutableStateOf(false) }
                        SkyGlassCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .animateContentSize(),
                            shape = RoundedCornerShape(16.dp),
                            refract = false,
                            onClick = { expandedEv = !expandedEv }
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    val srcLine = buildString {
                                        append(ev.sourceLabel)
                                        if (ev.channel.isNotBlank() && !ev.channel.equals(ev.sourceId, ignoreCase = true)) {
                                            append(" · @${ev.channel}")
                                        }
                                    }
                                    Text(
                                        text = srcLine,
                                        color = palette.accent,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = ev.timeLabel.ifEmpty { formatTimestamp(ev.ts) },
                                        color = palette.textMuted,
                                        fontSize = 11.sp
                                    )
                                }
                                Text(
                                    text = ev.text,
                                    color = palette.textPrimary,
                                    fontSize = 12.sp,
                                    lineHeight = 17.sp,
                                    maxLines = if (expandedEv) 30 else 6
                                )
                            }
                        }
                    }
                    if (!showAllEvents && allRelatedEvents.size > relatedEvents.size) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(palette.accent.copy(alpha = 0.14f))
                                .clickable { showAllEvents = true }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Показать ещё (${allRelatedEvents.size - relatedEvents.size})",
                                color = palette.accent,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    val palette = LocalSkyPalette.current
    SkyGlassCard(modifier = modifier, shape = RoundedCornerShape(16.dp), refract = false) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = label,
                color = palette.textMuted,
                fontSize = 11.sp,
                maxLines = 1
            )
            Text(
                text = value,
                color = palette.textPrimary,
                fontFamily = MeloyaviSansFont,
                fontSize = 16.sp
            )
        }
    }
}

@Composable
private fun SectionHeader(title: String) {
    val palette = LocalSkyPalette.current
    Text(
        text = title,
        color = palette.textSecondary,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold
    )
}

/**
 * Простая обёртка переноса чипов на стандартном [Layout], не зависящая от перегрузок FlowRow.
 */
@Composable
private fun ChipWrapRow(
    modifier: Modifier = Modifier,
    horizontalSpacing: Dp = 8.dp,
    verticalSpacing: Dp = 8.dp,
    content: @Composable () -> Unit
) {
    Layout(
        content = content,
        modifier = modifier
    ) { measurables, constraints ->
        val hGap = horizontalSpacing.roundToPx()
        val vGap = verticalSpacing.roundToPx()
        val maxWidth = constraints.maxWidth.coerceAtLeast(1)
        val itemConstraints = constraints.copy(minWidth = 0, minHeight = 0)

        val rows = mutableListOf<List<androidx.compose.ui.layout.Placeable>>()
        val rowHeights = mutableListOf<Int>()
        var currentRow = mutableListOf<androidx.compose.ui.layout.Placeable>()
        var currentWidth = 0
        var currentHeight = 0

        for (measurable in measurables) {
            val placeable = measurable.measure(itemConstraints)
            val neededWidth = if (currentRow.isEmpty()) placeable.width else currentWidth + hGap + placeable.width
            if (currentRow.isNotEmpty() && neededWidth > maxWidth) {
                rows += currentRow
                rowHeights += currentHeight
                currentRow = mutableListOf(placeable)
                currentWidth = placeable.width
                currentHeight = placeable.height
            } else {
                currentRow += placeable
                currentWidth = neededWidth
                currentHeight = maxOf(currentHeight, placeable.height)
            }
        }
        if (currentRow.isNotEmpty()) {
            rows += currentRow
            rowHeights += currentHeight
        }

        val totalHeight = if (rowHeights.isEmpty()) 0 else {
            rowHeights.sum() + vGap * (rowHeights.size - 1)
        }
        layout(
            width = constraints.maxWidth.takeIf { constraints.hasBoundedWidth } ?: (rows.maxOfOrNull { r ->
                r.sumOf { it.width } + (r.size - 1).coerceAtLeast(0) * hGap
            } ?: 0),
            height = totalHeight.coerceIn(constraints.minHeight, constraints.maxHeight)
        ) {
            var y = 0
            rows.forEachIndexed { rowIdx, row ->
                var x = 0
                for (placeable in row) {
                    placeable.placeRelative(x, y)
                    x += placeable.width + hGap
                }
                y += rowHeights[rowIdx] + vGap
            }
        }
    }
}

private fun calmAdviceFor(level: AlertLevel, hasCarpet: Boolean): String {
    val base = when (level) {
        AlertLevel.CALM, AlertLevel.ALL_CLEAR ->
            "В регионе сейчас чисто. Обычный режим дня."
        AlertLevel.AIRPORT_CARPET ->
            "Введены временные ограничения в аэропортах. Проверьте онлайн-табло перед выездом."
        AlertLevel.ATTENTION ->
            "Предварительное предупреждение. Держите телефон заряженным и проверяйте обновления."
        AlertLevel.UAV_DANGER ->
            "Держитесь подальше от окон и не снимайте работу служб на видео, оставайтесь в помещении."
        AlertLevel.CRITICAL ->
            "Перейдите в помещение без окон (коридор или ванная) и дождитесь сообщения об отбое."
    }
    return if (hasCarpet && level != AlertLevel.AIRPORT_CARPET) {
        "$base Если планируете перелёт — уточните статус рейса на онлайн-табло."
    } else base
}

fun formatTimestamp(tsSec: Long): String {
    if (tsSec <= 0L) return "обновлено только что"
    val millis = if (tsSec < 10_000_000_000L) tsSec * 1000L else tsSec
    return SimpleDateFormat("dd.MM HH:mm", Locale.getDefault()).format(Date(millis))
}
