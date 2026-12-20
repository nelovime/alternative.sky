package com.nelovime.alternativesky.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nelovime.alternativesky.data.*
import com.nelovime.alternativesky.ui.components.SkyGlassCard
import com.nelovime.alternativesky.ui.components.StatusPill
import com.nelovime.alternativesky.ui.components.bounceClick
import com.nelovime.alternativesky.ui.theme.LocalIsTablet
import com.nelovime.alternativesky.ui.theme.LocalSkyPalette
import com.nelovime.alternativesky.ui.theme.MeloyaviSansFont
import kotlin.math.roundToInt

private enum class FeedFilter(val label: String) {
    ALL("Все"),
    WITHIN_RADIUS("Рядом"),
    UAV("БПЛА"),
    CRITICAL("Критично"),
    AIRPORTS("Ковёр"),
    WATCHED("Мои регионы")
}

@Composable
fun FeedTabScreen(
    snapshot: RadarStateSnapshot,
    settings: SkySettings,
    onChangeSourceFilter: (String) -> Unit,
    onSelectRegion: (String) -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalSkyPalette.current
    val isTablet = LocalIsTablet.current
    var searchQuery by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf(FeedFilter.ALL) }

    val filteredEvents = remember(snapshot.feedEvents, searchQuery, selectedFilter, settings) {
        val q = searchQuery.trim().lowercase()
        snapshot.feedEvents.filter { ev ->
            val matchesQuery = q.isEmpty() ||
                ev.text.lowercase().contains(q) ||
                (ev.regionName?.lowercase()?.contains(q) == true)

            val matchesFilter = when (selectedFilter) {
                FeedFilter.ALL -> true
                FeedFilter.WITHIN_RADIUS -> ev.distanceKm != null && ev.distanceKm <= settings.farRadiusKm
                FeedFilter.UAV -> ev.hasBpla || ev.level == AlertLevel.UAV_DANGER || ev.level == AlertLevel.ATTENTION
                FeedFilter.CRITICAL -> ev.level == AlertLevel.CRITICAL
                FeedFilter.AIRPORTS -> ev.isAirport || ev.level == AlertLevel.AIRPORT_CARPET
                FeedFilter.WATCHED -> ev.regionName != null && ev.regionName in settings.watchedRegions
            }
            matchesQuery && matchesFilter
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentAlignment = Alignment.TopCenter
    ) {
                Column(
                    modifier = Modifier
                        .widthIn(max = 980.dp)
                        .fillMaxSize()
                        .padding(horizontal = 16.dp)
                ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Сводка неба",
                    color = palette.textPrimary,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Сообщений в ленте: ${filteredEvents.size} из ${snapshot.feedEvents.size}",
                    color = palette.textSecondary,
                    fontSize = 12.sp
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.accent.copy(alpha = 0.16f))
                    .bounceClick(onClick = onRefresh)
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        tint = palette.accent,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Обновить",
                        color = palette.accent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }

        // Search field
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = {
                Text("Поиск по городу, региону или тексту...", color = palette.textMuted, fontSize = 13.sp)
            },
            leadingIcon = {
                Icon(Icons.Rounded.Search, contentDescription = null, tint = palette.textMuted)
            },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { searchQuery = "" }) {
                        Icon(Icons.Rounded.Close, contentDescription = null, tint = palette.textMuted)
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = palette.accent,
                unfocusedBorderColor = palette.glassBorder.copy(alpha = 0.22f),
                focusedContainerColor = palette.glassSurface.copy(alpha = 0.55f),
                unfocusedContainerColor = palette.glassSurface.copy(alpha = 0.45f),
                focusedTextColor = palette.textPrimary,
                unfocusedTextColor = palette.textPrimary
            ),
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(10.dp))

        // Filter chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FeedFilter.entries.forEach { filter ->
                val label = if (filter == FeedFilter.WITHIN_RADIUS) "≤ ${settings.farRadiusKm} км" else filter.label
                val active = selectedFilter == filter
                FilterPill(
                    label = label,
                    active = active,
                    onClick = { selectedFilter = filter }
                )
            }
        }

        // Source chips (if available from API)
        if (snapshot.sources.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterPill(
                    label = "Все источники",
                    active = settings.selectedSourceFilter == "__all__",
                    compact = true,
                    onClick = { onChangeSourceFilter("__all__") }
                )
                snapshot.sources.forEach { src ->
                    FilterPill(
                        label = src.label,
                        active = settings.selectedSourceFilter == src.id,
                        compact = true,
                        onClick = { onChangeSourceFilter(src.id) }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

                    LazyVerticalGrid(
                        columns = GridCells.Fixed(if (isTablet) 2 else 1),
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 126.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (filteredEvents.isEmpty()) {
                            item(span = { GridItemSpan(maxLineSpan) }) {
                                CalmEmptyFeedState(
                                    snapshot = snapshot,
                                    settings = settings,
                                    onSelectRegion = onSelectRegion
                                )
                            }
                        } else {
                            items(filteredEvents, key = { it.id }) { event ->
                                FeedEventCard(
                                    event = event,
                                    modifier = Modifier.animateItem(),
                                    onClick = {
                                        event.regionName?.let(onSelectRegion)
                                    }
                                )
                            }
                        }
                    }
                }
            }
}

@Composable
private fun FeedEventCard(
    event: FeedEvent,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val palette = LocalSkyPalette.current
    SkyGlassCard(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        refract = false,
        onClick = if (event.regionName != null) onClick else null
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatusPill(level = event.level, customLabel = event.combinedLabel())
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (event.sourceLabel.isNotBlank()) {
                        Text(
                            text = event.sourceLabel,
                            color = palette.accent,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    Text(
                        text = event.timeLabel.ifEmpty { formatTimestamp(event.ts) },
                        color = palette.textMuted,
                        fontSize = 11.sp
                    )
                }
            }

            Text(
                text = event.calmSummary,
                color = palette.textPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                lineHeight = 19.sp
            )

            Text(
                text = event.text,
                color = palette.textSecondary,
                fontSize = 12.sp,
                lineHeight = 17.sp,
                maxLines = 4
            )

            if (event.distanceKm != null || event.regionName != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val locText = listOfNotNull(
                        event.regionName,
                        event.distanceKm?.let { "${it} км (${event.bearing ?: "—"})" },
                        event.etaMinutes?.let { GeoCatalog.formatEta(it) }
                    ).joinToString(" · ")
                    Text(
                        text = locText,
                        color = palette.accent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                    if (event.regionName != null) {
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = palette.textMuted,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CalmEmptyFeedState(
    snapshot: RadarStateSnapshot,
    settings: SkySettings,
    onSelectRegion: (String) -> Unit
) {
    val palette = LocalSkyPalette.current
    val closedAirports = snapshot.airports.filter { it.closed }
    val topForecasts = snapshot.forecasts.take(3)

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SkyGlassCard(modifier = Modifier.fillMaxWidth(), refract = false) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.NightsStay,
                        contentDescription = null,
                        tint = palette.accent,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = "По выбранным фильтрам событий нет",
                        color = palette.textPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Text(
                    text = "Базовый город: ${settings.homeCityName} · радиус фильтра ${settings.farRadiusKm} км. Новые сообщения появятся здесь автоматически.",
                    color = palette.textSecondary,
                    fontSize = 13.sp,
                    lineHeight = 19.sp
                )
            }
        }

        if (closedAirports.isNotEmpty()) {
            SkyGlassCard(modifier = Modifier.fillMaxWidth(), refract = false) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Аэропорты с ограничениями (${closedAirports.size})",
                        color = palette.textPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    closedAirports.take(4).forEach { a ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${a.name} (${a.city})",
                                color = palette.textSecondary,
                                fontSize = 12.sp
                            )
                            Text(
                                text = "${a.distanceKm} км",
                                color = palette.accent,
                                fontFamily = MeloyaviSansFont,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }
        }

        if (settings.showForecastInsight && topForecasts.isNotEmpty()) {
            SkyGlassCard(modifier = Modifier.fillMaxWidth(), refract = false) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Прогноз вероятности внимания",
                        color = palette.textPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    topForecasts.forEach { f ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onSelectRegion(f.region) }
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "${f.name} · ${f.region}",
                                    color = palette.textPrimary,
                                    fontSize = 12.sp
                                )
                                Text(
                                    text = "${f.distanceKm} км от вас",
                                    color = palette.textMuted,
                                    fontSize = 11.sp
                                )
                            }
                            Text(
                                text = "${(f.probability * 100).roundToInt()}%",
                                color = palette.accent,
                                fontFamily = MeloyaviSansFont,
                                fontSize = 14.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FilterPill(
    label: String,
    active: Boolean,
    compact: Boolean = false,
    onClick: () -> Unit
) {
    val palette = LocalSkyPalette.current
    val bg by animateColorAsState(
        targetValue = if (active) palette.accent.copy(alpha = 0.24f) else palette.glassSurface.copy(alpha = 0.50f),
        animationSpec = tween(200),
        label = "pillBg"
    )
    val border by animateColorAsState(
        targetValue = if (active) palette.accent else palette.glassBorder.copy(alpha = 0.20f),
        animationSpec = tween(200),
        label = "pillBorder"
    )
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(999.dp))
            .bounceClick(onClick = onClick)
            .padding(
                horizontal = if (compact) 10.dp else 14.dp,
                vertical = if (compact) 5.dp else 7.dp
            )
    ) {
        Text(
            text = label,
            color = if (active) palette.textPrimary else palette.textSecondary,
            fontSize = if (compact) 11.sp else 12.sp,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal
        )
    }
}
