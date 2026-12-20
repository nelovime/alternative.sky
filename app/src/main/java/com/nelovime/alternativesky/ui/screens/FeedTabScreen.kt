package com.nelovime.alternativesky.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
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
    EXTERNAL("Росавиация и СМИ"),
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
    externalIntel: ExternalIntelSnapshot = ExternalIntelSnapshot(),
    onChangeSourceFilter: (String) -> Unit,
    onSelectRegion: (String) -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalSkyPalette.current
    val isTablet = LocalIsTablet.current
    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf(FeedFilter.ALL) }
    var showSourcesPanel by remember { mutableStateOf(false) }

    val filteredEvents = remember(snapshot.feedEvents, searchQuery, selectedFilter, settings) {
        if (selectedFilter == FeedFilter.EXTERNAL) return@remember emptyList()
        val q = searchQuery.trim().lowercase()
        snapshot.feedEvents.filter { ev ->
            val matchesQuery = q.isEmpty() ||
                ev.text.lowercase().contains(q) ||
                ev.channel.lowercase().contains(q) ||
                (ev.regionName?.lowercase()?.contains(q) == true)

            val matchesFilter = when (selectedFilter) {
                FeedFilter.ALL -> true
                FeedFilter.EXTERNAL -> false
                FeedFilter.WITHIN_RADIUS -> ev.distanceKm != null && ev.distanceKm <= settings.farRadiusKm
                FeedFilter.UAV -> ev.hasBpla || ev.level == AlertLevel.UAV_DANGER || ev.level == AlertLevel.ATTENTION
                FeedFilter.CRITICAL -> ev.level == AlertLevel.CRITICAL
                FeedFilter.AIRPORTS -> ev.isAirport || ev.level == AlertLevel.AIRPORT_CARPET
                FeedFilter.WATCHED -> ev.regionName != null && ev.regionName in settings.watchedRegions
            }
            matchesQuery && matchesFilter
        }
    }

    val filteredExternal = remember(externalIntel.items, searchQuery, selectedFilter, settings) {
        if (!settings.showExternalSources) return@remember emptyList()
        val q = searchQuery.trim().lowercase()
        externalIntel.items.filter { item ->
            val matchesQuery = q.isEmpty() ||
                item.title.lowercase().contains(q) ||
                item.summary.lowercase().contains(q) ||
                item.source.label.lowercase().contains(q) ||
                (item.regionName?.lowercase()?.contains(q) == true)
            val matchesFilter = when (selectedFilter) {
                FeedFilter.EXTERNAL -> true
                FeedFilter.ALL -> false
                FeedFilter.AIRPORTS -> item.isAirport
                FeedFilter.WATCHED -> item.regionName != null && item.regionName in settings.watchedRegions
                FeedFilter.UAV, FeedFilter.CRITICAL -> item.isThreat
                FeedFilter.WITHIN_RADIUS -> item.regionName != null && item.regionName in settings.watchedRegions
            }
            matchesQuery && matchesFilter
        }
    }

    val showInlineExternalPreview = selectedFilter == FeedFilter.ALL &&
        settings.showExternalSources &&
        externalIntel.items.isNotEmpty() &&
        searchQuery.isBlank()

    val openUrl: (String) -> Unit = { url ->
        if (url.startsWith("https://")) {
            runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            }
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

        Spacer(modifier = Modifier.height(10.dp))

        // Service / bridge / failover status strip + expandable sources health
        val hasOperationalMeta = snapshot.serviceMessage.isNotBlank() ||
            snapshot.feedFailover ||
            !snapshot.bridgeAlertText.isNullOrBlank() ||
            snapshot.seaMarkersCount > 0 ||
            settings.showExternalSources
        if (hasOperationalMeta) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (snapshot.serviceMessage.isNotBlank() || snapshot.feedFailover || !snapshot.bridgeAlertText.isNullOrBlank()) {
                    SkyGlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        refract = false,
                        borderColor = palette.statusAttention.copy(alpha = 0.42f)
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            if (snapshot.feedFailover) {
                                Text(
                                    text = "Резервный канал данных радара активен${snapshot.feedType.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()}",
                                    color = palette.statusAttention,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            if (!snapshot.bridgeAlertText.isNullOrBlank()) {
                                Text(
                                    text = "Крымский мост: ${snapshot.bridgeAlertText}",
                                    color = palette.textPrimary,
                                    fontSize = 12.sp
                                )
                            }
                            if (snapshot.serviceMessage.isNotBlank()) {
                                Text(
                                    text = snapshot.serviceMessage,
                                    color = palette.textSecondary,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }
                }

                if (settings.showExternalSources) {
                    val okCount = externalIntel.sourceStatus.count { it.value }
                    val totalKnown = externalIntel.sourceStatus.size.ifZero { ExternalSourceKind.entries.size }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.glassSurface.copy(alpha = 0.42f))
                            .clickable { showSourcesPanel = !showSourcesPanel }
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val statusLabel = when {
                            externalIntel.isLoading -> "Обновляем Росавиацию и СМИ..."
                            externalIntel.sourceStatus.isNotEmpty() ->
                                "Внешние источники: $okCount из $totalKnown на связи · материалов: ${externalIntel.items.size}"
                            else -> "Внешние источники: ожидание загрузки"
                        }
                        Text(
                            text = statusLabel,
                            color = palette.textSecondary,
                            fontSize = 11.sp
                        )
                        Icon(
                            imageVector = if (showSourcesPanel) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            tint = palette.textMuted,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    AnimatedVisibility(visible = showSourcesPanel) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            snapshot.sources.forEach { s ->
                                SourceHealthChip(label = s.label, ok = true)
                            }
                            ExternalSourceKind.entries.forEach { ext ->
                                val ok = externalIntel.sourceStatus[ext]
                                SourceHealthChip(label = ext.label, ok = ok)
                            }
                            if (snapshot.seaMarkersCount > 0) {
                                SourceHealthChip(label = "Морские метки: ${snapshot.seaMarkersCount}", ok = true)
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
        }

                    LazyVerticalGrid(
                        columns = GridCells.Fixed(if (isTablet) 2 else 1),
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 126.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (selectedFilter == FeedFilter.EXTERNAL) {
                            if (filteredExternal.isEmpty()) {
                                item(span = { GridItemSpan(maxLineSpan) }) {
                                    ExternalEmptyCard(
                                        enabled = settings.showExternalSources,
                                        isLoading = externalIntel.isLoading
                                    )
                                }
                            } else {
                                items(filteredExternal, key = { it.id }) { item ->
                                    ExternalNewsCard(
                                        item = item,
                                        onOpenUrl = { openUrl(item.url) },
                                        onSelectRegion = item.regionName?.let { r -> { onSelectRegion(r) } }
                                    )
                                }
                            }
                        } else if (filteredEvents.isEmpty() && filteredExternal.isEmpty()) {
                            item(span = { GridItemSpan(maxLineSpan) }) {
                                CalmEmptyFeedState(
                                    snapshot = snapshot,
                                    settings = settings,
                                    onSelectRegion = onSelectRegion
                                )
                            }
                        } else {
                            if (showInlineExternalPreview) {
                                item(span = { GridItemSpan(maxLineSpan) }) {
                                    ExternalInlineBanner(
                                        items = externalIntel.items.take(3),
                                        onOpenUrl = openUrl,
                                        onShowAll = { selectedFilter = FeedFilter.EXTERNAL }
                                    )
                                }
                            } else if (filteredExternal.isNotEmpty()) {
                                items(filteredExternal.take(8), key = { it.id }) { item ->
                                    ExternalNewsCard(
                                        item = item,
                                        onOpenUrl = { openUrl(item.url) },
                                        onSelectRegion = item.regionName?.let { r -> { onSelectRegion(r) } }
                                    )
                                }
                            }
                            items(filteredEvents, key = { it.id }) { event ->
                                FeedEventCard(
                                    event = event,
                                    showRawFirst = settings.showRawDetails,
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

private inline fun Int.ifZero(fallback: () -> Int): Int = if (this == 0) fallback() else this

@Composable
private fun SourceHealthChip(label: String, ok: Boolean?) {
    val palette = LocalSkyPalette.current
    val dotColor = when (ok) {
        true -> palette.statusAllClear
        false -> palette.statusAttention
        null -> palette.textMuted
    }
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(palette.glassSurface.copy(alpha = 0.50f))
            .border(1.dp, dotColor.copy(alpha = 0.35f), RoundedCornerShape(999.dp))
            .padding(horizontal = 9.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
        Text(
            text = if (ok == false) "$label (нет доступа)" else label,
            color = palette.textSecondary,
            fontSize = 10.sp
        )
    }
}

@Composable
private fun ExternalInlineBanner(
    items: List<ExternalNewsItem>,
    onOpenUrl: (String) -> Unit,
    onShowAll: () -> Unit
) {
    val palette = LocalSkyPalette.current
    SkyGlassCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), refract = false) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Росавиация и СМИ (последние)",
                    color = palette.textPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Все →",
                    color = palette.accent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.clickable(onClick = onShowAll)
                )
            }
            items.forEach { item ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.canvasSecondary.copy(alpha = 0.42f))
                        .clickable { onOpenUrl(item.url) }
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "${item.source.label}${item.publishedAtMillis.takeIf { it > 0 }?.let { " · ${formatTimestamp(it)}" }.orEmpty()}",
                            color = palette.accent,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = item.title,
                            color = palette.textPrimary,
                            fontSize = 12.sp,
                            maxLines = 2
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = null,
                        tint = palette.textMuted,
                        modifier = Modifier
                            .padding(start = 8.dp)
                            .size(14.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ExternalEmptyCard(enabled: Boolean, isLoading: Boolean) {
    val palette = LocalSkyPalette.current
    SkyGlassCard(modifier = Modifier.fillMaxWidth(), refract = false) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = when {
                    !enabled -> "Внешние источники выключены"
                    isLoading -> "Загружаем @favt_info и RSS..."
                    else -> "Подходящих сообщений пока нет"
                },
                color = palette.textPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = if (!enabled) {
                    "Включите «Росавиация и СМИ в сводке» в разделе Настройки."
                } else {
                    "При ограничении сети или без VPN часть источников (например, Telegram @favt_info) может быть недоступна."
                },
                color = palette.textSecondary,
                fontSize = 12.sp,
                lineHeight = 18.sp
            )
        }
    }
}

@Composable
private fun ExternalNewsCard(
    item: ExternalNewsItem,
    onOpenUrl: () -> Unit,
    onSelectRegion: (() -> Unit)?
) {
    val palette = LocalSkyPalette.current
    var expanded by remember(item.id) { mutableStateOf(false) }
    SkyGlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(),
        shape = RoundedCornerShape(20.dp),
        refract = false,
        borderColor = if (item.source == ExternalSourceKind.ROSAVIATSIA) {
            palette.statusAirport.copy(alpha = 0.42f)
        } else if (item.isThreat) {
            palette.statusAttention.copy(alpha = 0.34f)
        } else null,
        onClick = { expanded = !expanded }
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(
                            if (item.source == ExternalSourceKind.ROSAVIATSIA) palette.statusAirport.copy(alpha = 0.18f)
                            else palette.accent.copy(alpha = 0.16f)
                        )
                        .padding(horizontal = 9.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = item.source.label,
                        color = if (item.source == ExternalSourceKind.ROSAVIATSIA) palette.statusAirport else palette.accent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                if (item.publishedAtMillis > 0L) {
                    Text(
                        text = formatTimestamp(item.publishedAtMillis),
                        color = palette.textMuted,
                        fontSize = 11.sp
                    )
                }
            }

            Text(
                text = item.title,
                color = palette.textPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                lineHeight = 19.sp
            )

            if (item.summary.isNotBlank() && item.summary != item.title) {
                Text(
                    text = item.summary,
                    color = palette.textSecondary,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    maxLines = if (expanded) 18 else 3
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (item.regionName != null && onSelectRegion != null) {
                    Text(
                        text = item.regionName,
                        color = palette.accent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.clickable(onClick = onSelectRegion)
                    )
                } else {
                    Spacer(Modifier.width(1.dp))
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.accent.copy(alpha = 0.14f))
                        .clickable(onClick = onOpenUrl)
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = "Открыть оригинал",
                        color = palette.accent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = null,
                        tint = palette.accent,
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun FeedEventCard(
    event: FeedEvent,
    showRawFirst: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val palette = LocalSkyPalette.current
    var expanded by remember(event.id) { mutableStateOf(false) }
    SkyGlassCard(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(),
        shape = RoundedCornerShape(22.dp),
        refract = false,
        onClick = { expanded = !expanded }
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
                    val srcText = buildString {
                        if (event.sourceLabel.isNotBlank()) append(event.sourceLabel)
                        if (event.channel.isNotBlank() && !event.channel.equals(event.sourceId, ignoreCase = true)) {
                            if (isNotEmpty()) append(" · ")
                            append("@${event.channel}")
                        }
                    }
                    if (srcText.isNotBlank()) {
                        Text(
                            text = srcText,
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

            if (showRawFirst) {
                Text(
                    text = event.text,
                    color = palette.textPrimary,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    maxLines = if (expanded) 30 else 5
                )
            } else {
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
                    maxLines = if (expanded) 30 else 4
                )
            }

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
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.clickable(enabled = event.regionName != null, onClick = onClick)
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = if (expanded) "Свернуть" else "Полностью",
                            color = palette.textMuted,
                            fontSize = 10.sp
                        )
                        if (event.regionName != null) {
                            Icon(
                                imageVector = Icons.Rounded.ChevronRight,
                                contentDescription = "Открыть регион",
                                tint = palette.textMuted,
                                modifier = Modifier
                                    .size(18.dp)
                                    .clickable(onClick = onClick)
                            )
                        }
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
