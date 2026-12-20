package com.nelovime.alternativesky.ui.screens

import android.graphics.Color as AndroidColor
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.nelovime.alternativesky.data.*
import com.nelovime.alternativesky.ui.components.*
import com.nelovime.alternativesky.ui.theme.LocalIsTablet
import com.nelovime.alternativesky.ui.theme.LocalSkyBackdrop
import com.nelovime.alternativesky.ui.theme.LocalSkyPalette
import com.nelovime.alternativesky.ui.theme.MeloyaviSansFont
import kotlinx.coroutines.delay
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.*
import org.maplibre.android.style.sources.*

private const val SRC_DEM = "alt_sky_dem_src"
private const val SRC_OFM = "alt_sky_ofm_src"
private const val SRC_RU_RASTER = "alt_sky_ru_raster_src"
private const val SRC_REGIONS = "alt_sky_regions_src"
private const val SRC_CITY_CATALOG = "alt_sky_city_catalog_src"
private const val SRC_CIRCLES = "alt_sky_circles_src"
private const val SRC_DIRECTIONS = "alt_sky_directions_src"
private const val SRC_CITIES = "alt_sky_cities_src"
private const val SRC_AIRPORTS = "alt_sky_airports_src"
private const val SRC_MOVING_DRONES = "alt_sky_moving_drones_src"

private const val LYR_WATER = "alt_sky_ofm_water"
private const val LYR_ROADS = "alt_sky_ofm_roads"
private const val LYR_RU_RASTER = "alt_sky_ru_raster"
private const val LYR_HILLSHADE = "alt_sky_terrain_hillshade"
private const val LYR_REGIONS_FILL = "alt_sky_regions_fill"
private const val LYR_REGIONS_GLOW = "alt_sky_regions_glow"
private const val LYR_REGIONS_LINE = "alt_sky_regions_line"
private const val LYR_3D_BUILDINGS = "alt_sky_3d_buildings"
private const val LYR_CIRCLE_FAR = "alt_sky_circle_far"
private const val LYR_CIRCLE_CLOSE = "alt_sky_circle_close"
private const val LYR_DIRECTIONS = "alt_sky_directions_line"
private const val LYR_CITY_CATALOG = "alt_sky_city_catalog_symbol"
private const val LYR_CITIES = "alt_sky_cities_symbol"
private const val LYR_CITIES_BADGES = "alt_sky_cities_badges_symbol"
private const val LYR_AIRPORTS = "alt_sky_airports_symbol"
private const val LYR_AIRPORTS_CLOSED = "alt_sky_airports_closed_symbol"
private const val LYR_AIRPORTS_CLOSED_BADGES = "alt_sky_airports_closed_badges"
private const val LYR_HOME = "alt_sky_home_symbol"
private const val LYR_MOVING_DRONES = "alt_sky_moving_drones_symbol"
private const val MAP_3D_PITCH = 46.0
private const val MAP_3D_BEARING = -10.0

@Composable
fun MapTabScreen(
    snapshot: RadarStateSnapshot,
    settings: SkySettings,
    networkStatus: NetworkStatusInfo,
    isLoading: Boolean,
    isVisible: Boolean,
    isResumed: Boolean = true,
    mapBackdrop: LayerBackdrop,
    onRefresh: () -> Unit,
    onToggle3d: (Boolean) -> Unit,
    onSelectRegion: (String) -> Unit,
    onOpenSettings: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val palette = LocalSkyPalette.current
    val isTablet = LocalIsTablet.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var mapInstance by remember { mutableStateOf<MapLibreMap?>(null) }
    var styleReady by remember { mutableStateOf(false) }
    var isMapDisposed by remember { mutableStateOf(false) }
    var panelExpanded by remember { mutableStateOf(false) }
    var showNetworkDialog by remember { mutableStateOf(false) }

    val useWhitelistTiles = networkStatus.mode == NetworkMode.WHITELIST_SUSPECTED ||
        !networkStatus.foreignTilesReachable ||
        settings.forceWhitelistMode

    val mapView = remember {
        val options = MapLibreMapOptions.createFromAttributes(context)
            .textureMode(true)
            .translucentTextureSurface(false)
            .maxPitchPreference(60.0)
            .tiltGesturesEnabled(true)
            .rotateGesturesEnabled(true)
        MapView(context, options).apply {
            onCreate(null)
        }
    }

    DisposableEffect(lifecycleOwner, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            if (isMapDisposed) return@LifecycleEventObserver
            runCatching {
                when (event) {
                    Lifecycle.Event.ON_START -> mapView.onStart()
                    Lifecycle.Event.ON_RESUME -> mapView.onResume()
                    Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                    Lifecycle.Event.ON_STOP -> mapView.onStop()
                    else -> Unit
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            isMapDisposed = true
            styleReady = false
            mapInstance = null
            lifecycleOwner.lifecycle.removeObserver(observer)
            runCatching {
                mapView.onPause()
                mapView.onStop()
                mapView.onDestroy()
            }
        }
    }

    LaunchedEffect(
        mapView,
        settings.darkTheme,
        useWhitelistTiles
    ) {
        mapView.getMapAsync { map ->
            if (isMapDisposed) return@getMapAsync
            mapInstance = map
            map.uiSettings.isLogoEnabled = false
            map.uiSettings.isAttributionEnabled = false
            map.uiSettings.isCompassEnabled = false
            map.uiSettings.isTiltGesturesEnabled = true
            map.uiSettings.isRotateGesturesEnabled = true

            if (map.cameraPosition.target == null ||
                (map.cameraPosition.target?.latitude == 0.0 && map.cameraPosition.target?.longitude == 0.0)
            ) {
                map.cameraPosition = CameraPosition.Builder()
                    .target(LatLng(settings.homeLat, settings.homeLon))
                    .zoom(5.8)
                    .tilt(if (settings.map3dEnabled) MAP_3D_PITCH else 0.0)
                    .bearing(if (settings.map3dEnabled) MAP_3D_BEARING else 0.0)
                    .build()
            }

            styleReady = false
            val styleJson = buildBasePurpleStyleJson(settings.darkTheme)
            map.setStyle(Style.Builder().fromJson(styleJson)) { style ->
                if (isMapDisposed || !style.isFullyLoaded) return@setStyle
                runCatching {
                    MapIcons.registerAll(style, context, settings.darkTheme, settings.homeCityName)
                    MapIcons.registerDynamicSprites(style, context, snapshot, settings)
                    install3dAndOverlayLayers(
                        context = context,
                        style = style,
                        snapshot = snapshot,
                        settings = settings,
                        useWhitelistTiles = useWhitelistTiles
                    )
                    styleReady = true
                }
            }

            map.addOnMapClickListener { latLng ->
                if (isMapDisposed) return@addOnMapClickListener false
                val curStyle = map.style ?: return@addOnMapClickListener false
                if (!curStyle.isFullyLoaded) return@addOnMapClickListener false
                runCatching {
                    val point = map.projection.toScreenLocation(latLng)
                    val droneOrCity = map.queryRenderedFeatures(
                        point,
                        LYR_MOVING_DRONES,
                        LYR_CITIES,
                        LYR_CITIES_BADGES,
                        LYR_AIRPORTS_CLOSED,
                        LYR_AIRPORTS_CLOSED_BADGES,
                        LYR_CITY_CATALOG
                    )
                    val hitFromIcon = droneOrCity.firstOrNull()?.getStringProperty("region")?.takeIf { it.isNotBlank() }
                    if (hitFromIcon != null) {
                        onSelectRegion(GeoCatalog.normalizeRegionName(hitFromIcon))
                        return@addOnMapClickListener true
                    }
                    val regionHits = map.queryRenderedFeatures(point, LYR_REGIONS_FILL)
                    val hitRegion = regionHits.firstOrNull()?.getStringProperty("normalized_name")
                        ?: regionHits.firstOrNull()?.getStringProperty("name_ru")
                    if (!hitRegion.isNullOrBlank()) {
                        onSelectRegion(GeoCatalog.normalizeRegionName(hitRegion))
                        return@addOnMapClickListener true
                    }
                    false
                }.getOrDefault(false)
            }
        }
    }

    LaunchedEffect(settings.map3dEnabled, mapInstance) {
        val map = mapInstance ?: return@LaunchedEffect
        if (isMapDisposed) return@LaunchedEffect
        val targetTilt = if (settings.map3dEnabled) MAP_3D_PITCH else 0.0
        val targetBearing = if (settings.map3dEnabled) MAP_3D_BEARING else 0.0
        val updated = CameraPosition.Builder(map.cameraPosition)
            .tilt(targetTilt)
            .bearing(targetBearing)
            .build()
        runCatching { map.easeCamera(CameraUpdateFactory.newCameraPosition(updated), 600) }
    }

    // Rebuild heavy region/city/airport GeoJSON ONLY when data or theme/watched regions change
    LaunchedEffect(styleReady, snapshot, settings.watchedRegions, settings.darkTheme) {
        if (isMapDisposed || !styleReady) return@LaunchedEffect
        val style = mapInstance?.style ?: return@LaunchedEffect
        if (!style.isFullyLoaded) return@LaunchedEffect
        runCatching { updateSnapshotSources(context, style, snapshot, settings) }
    }

    // Update home city & safety radius GeoJSON only when home city or radius changes
    LaunchedEffect(
        styleReady,
        settings.homeCityName,
        settings.homeLat,
        settings.homeLon,
        settings.closeRadiusKm,
        settings.farRadiusKm,
        settings.darkTheme
    ) {
        if (isMapDisposed || !styleReady) return@LaunchedEffect
        val style = mapInstance?.style ?: return@LaunchedEffect
        if (!style.isFullyLoaded) return@LaunchedEffect
        runCatching {
            MapIcons.registerAll(style, context, settings.darkTheme, settings.homeCityName)
            style.getSourceAs<GeoJsonSource>(SRC_CITY_CATALOG)?.setGeoJson(
                RadarRepository.buildCityCatalogGeoJson(settings)
            )
            style.getSourceAs<GeoJsonSource>(SRC_CIRCLES)?.setGeoJson(
                RadarRepository.buildSafetyCirclesGeoJson(settings)
            )
        }
    }

    // Instant layer visibility toggles without full style reload or flicker
    LaunchedEffect(
        styleReady,
        settings.showAirportsOnMap,
        settings.showDirectionsOnMap,
        settings.showCityLabels,
        settings.showSafetyCircles,
        settings.showStreetOverlay,
        settings.showTerrainRelief,
        settings.map3dEnabled
    ) {
        if (isMapDisposed || !styleReady) return@LaunchedEffect
        val style = mapInstance?.style ?: return@LaunchedEffect
        if (!style.isFullyLoaded) return@LaunchedEffect
        runCatching { updateLayerVisibility(style, settings) }
    }

    // Smooth ~30 FPS drone/rocket animation using MapLibre FeatureCollection (no JSON string churn)
    LaunchedEffect(styleReady, isVisible, isResumed, snapshot, settings.showDirectionsOnMap) {
        if (!styleReady || !isVisible || !isResumed || isMapDisposed) return@LaunchedEffect
        val hasMoving = snapshot.directions.isNotEmpty() ||
            snapshot.cities.any { it.level == AlertLevel.UAV_DANGER || it.level == AlertLevel.CRITICAL || it.hasRocket } ||
            snapshot.regions.values.any { it.hasRocket || it.level == AlertLevel.CRITICAL || it.level == AlertLevel.UAV_DANGER }
        if (!hasMoving) {
            runCatching {
                mapInstance?.style?.getSourceAs<GeoJsonSource>(SRC_MOVING_DRONES)?.setGeoJson(
                    org.maplibre.geojson.FeatureCollection.fromFeatures(emptyList())
                )
            }
            return@LaunchedEffect
        }
        var phase = 0f
        while (!isMapDisposed && isVisible && isResumed) {
            val style = mapInstance?.style
            if (style != null && style.isFullyLoaded) {
                runCatching {
                    style.getSourceAs<GeoJsonSource>(SRC_MOVING_DRONES)?.setGeoJson(
                        RadarRepository.buildMovingDronesFeatureCollection(snapshot, phase)
                    )
                }
            }
            phase = (phase + 0.0056f) % 1.0f
            delay(33L)
        }
    }

    val homeCityInfo = remember(settings.homeCityName) {
        GeoCatalog.cities.firstOrNull { it.name == settings.homeCityName }
    }
    val homeRegionName = homeCityInfo?.region
    val homeRegionAlert = homeRegionName?.let { snapshot.regions[it] }
    val nearestThreat = remember(snapshot) {
        snapshot.regions.values
            .filter { (it.level.isThreat || it.hasCarpet) && it.distanceKm > 0 }
            .minByOrNull { it.distanceKm }
    }
    val activeRegions = remember(snapshot) {
        snapshot.regions.values
            .filter { it.level.isThreat || it.hasCarpet }
            .sortedWith(compareByDescending<RegionAlert> { it.level.severity }.thenBy { it.distanceKm })
    }

    val refreshRot = if (isLoading) {
        val spinInf = rememberInfiniteTransition(label = "refreshSpin")
        val rot by spinInf.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing)),
            label = "spin"
        )
        rot
    } else 0f

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(palette.mapBackground)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .layerBackdrop(mapBackdrop)
        ) {
            AndroidView(
                factory = { mapView },
                modifier = Modifier.fillMaxSize()
            )
            AnimatedVisibility(
                visible = !styleReady,
                enter = fadeIn(tween(80)),
                exit = fadeOut(tween(240))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(palette.mapBackground)
                )
            }
        }

        CompositionLocalProvider(LocalSkyBackdrop provides mapBackdrop) {
            Box(modifier = Modifier.fillMaxSize()) {
                // Top floating Liquid Glass bar
                Column(
                    modifier = Modifier
                        .align(if (isTablet) Alignment.TopStart else Alignment.TopCenter)
                        .widthIn(max = if (isTablet) 460.dp else Dp.Unspecified)
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SkyGlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(24.dp),
                        alphaBoost = -0.02f,
                        blurBoostDp = 1.2f,
                        frostEdge = true
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                BrandWordmark(fontSize = 20.sp)
                                AnimatedContent(
                                    targetState = Triple(isLoading, networkStatus.mode, networkStatus.usingCachedData),
                                    transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(180)) },
                                    label = "netStatusAnim"
                                ) { (loading, mode, cached) ->
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.clickable(enabled = mode != NetworkMode.ONLINE) {
                                            showNetworkDialog = true
                                        }
                                    ) {
                                        val dotColor = when {
                                            loading -> palette.accent
                                            mode == NetworkMode.WHITELIST_SUSPECTED -> palette.neonAmber
                                            mode == NetworkMode.OFFLINE -> palette.statusCritical
                                            else -> palette.statusCalm
                                        }
                                        PulsingDot(color = dotColor, size = 7.dp)
                                        Text(
                                            text = when {
                                                loading && !snapshot.hasLoadedOnce -> "Подключение..."
                                                loading -> "Обновляем данные..."
                                                networkStatus.usingBackupMirror ->
                                                    "Зеркало · ${formatTimestamp(snapshot.fetchedAtMillis / 1000L)}"
                                                mode == NetworkMode.WHITELIST_SUSPECTED && cached ->
                                                    "Белые списки · кэш (${formatTimestamp(networkStatus.cachedAtMillis / 1000L)})"
                                                mode == NetworkMode.WHITELIST_SUSPECTED ->
                                                    if (networkStatus.ruTilesReachable) "Белые списки · карта 2GIS" else "Белые списки · офлайн-карта"
                                                mode == NetworkMode.OFFLINE && networkStatus.usingCachedData ->
                                                    "Нет сети · кэш"
                                                mode == NetworkMode.OFFLINE ->
                                                    "Нет доступа к сети"
                                                else ->
                                                    "Онлайн · ${formatTimestamp(snapshot.fetchedAtMillis / 1000L)}"
                                            },
                                            color = if (mode == NetworkMode.WHITELIST_SUSPECTED) palette.neonAmber else palette.textSecondary,
                                            fontSize = 11.sp,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (networkStatus.mode == NetworkMode.WHITELIST_SUSPECTED) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(palette.neonAmber.copy(alpha = 0.18f))
                                            .border(1.dp, palette.neonAmber.copy(alpha = 0.45f), CircleShape)
                                            .bounceClick { showNetworkDialog = true },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Security,
                                            contentDescription = "Белые списки",
                                            tint = palette.neonAmber,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }

                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(palette.accent.copy(alpha = 0.20f))
                                        .bounceClick {
                                            mapInstance?.let {
                                                flyMapTo(it, settings.homeLat, settings.homeLon, 6.8, settings)
                                            }
                                        }
                                        .padding(horizontal = 11.dp, vertical = 7.dp)
                                ) {
                                    Text(
                                        text = settings.homeCityName,
                                        color = palette.accent,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(palette.accent.copy(alpha = 0.20f))
                                        .bounceClick(onClick = onRefresh),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Refresh,
                                        contentDescription = "Обновить",
                                        tint = palette.accent,
                                        modifier = Modifier
                                            .size(18.dp)
                                            .graphicsLayer {
                                                if (isLoading) rotationZ = refreshRot
                                            }
                                    )
                                }
                            }
                        }
                    }
                }

                // Right floating Liquid Glass map controls
                AnimatedVisibility(
                    visible = !panelExpanded,
                    enter = fadeIn(tween(220)) + slideInHorizontally { it / 2 },
                    exit = fadeOut(tween(180)) + slideOutHorizontally { it / 2 },
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 14.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        MapGlassTextButton(
                            label = if (settings.map3dEnabled) "3D" else "2D",
                            active = settings.map3dEnabled
                        ) {
                            onToggle3d(!settings.map3dEnabled)
                        }
                        MapGlassButton(icon = Icons.Rounded.Add, contentDesc = "Приблизить") {
                            mapInstance?.animateCamera(CameraUpdateFactory.zoomIn())
                        }
                        MapGlassButton(icon = Icons.Rounded.Remove, contentDesc = "Отдалить") {
                            mapInstance?.animateCamera(CameraUpdateFactory.zoomOut())
                        }
                        MapGlassButton(
                            icon = Icons.Rounded.MyLocation,
                            contentDesc = "К моему городу",
                            tint = palette.accent
                        ) {
                            mapInstance?.let {
                                flyMapTo(it, settings.homeLat, settings.homeLon, 7.2, settings)
                            }
                        }
                        if (nearestThreat != null) {
                            val c = nearestThreat.cityMarkers.firstOrNull()?.let { it.lat to it.lon }
                                ?: GeoCatalog.regionCentroids[nearestThreat.regionName]
                            if (c != null) {
                                MapGlassButton(
                                    icon = Icons.Rounded.Explore,
                                    contentDesc = "Ближайшая активность",
                                    tint = palette.colorForLevel(nearestThreat.level)
                                ) {
                                    mapInstance?.let {
                                        flyMapTo(it, c.first, c.second, 5.9, settings)
                                    }
                                }
                            }
                        }
                    }
                }

                // Bottom expandable Liquid Glass status card
                SkyGlassCard(
                    modifier = Modifier
                        .align(if (isTablet) Alignment.BottomStart else Alignment.BottomCenter)
                        .widthIn(max = if (isTablet) 420.dp else Dp.Unspecified)
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 94.dp)
                        .fillMaxWidth()
                        .animateContentSize(
                            animationSpec = spring(
                                dampingRatio = 0.80f,
                                stiffness = Spring.StiffnessMediumLow
                            )
                        ),
                    shape = RoundedCornerShape(26.dp),
                    alphaBoost = -0.02f,
                    blurBoostDp = 1.2f,
                    frostEdge = true
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = snapshot.hasLoadedOnce) { panelExpanded = !panelExpanded }
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                val homeLevel = homeRegionAlert?.level ?: AlertLevel.CALM
                                val homeCarpet = homeRegionAlert?.hasCarpet == true
                                val statusTitle = when {
                                    !snapshot.hasLoadedOnce && isLoading -> "Загружаем данные неба..."
                                    !snapshot.hasLoadedOnce -> "Данные пока недоступны"
                                    homeRegionAlert != null && (homeLevel.isThreat || homeCarpet) ->
                                        "$homeRegionName · ${homeRegionAlert.combinedStatusLabel().lowercase()}"
                                    else -> "${settings.homeCityName} · угроз нет"
                                }
                                val statusSubtitle = when {
                                    !snapshot.hasLoadedOnce && isLoading ->
                                        "Получаем актуальный снимок регионов и аэропортов"
                                    !snapshot.hasLoadedOnce ->
                                        "Проверьте интернет или нажмите «Обновить»"
                                    homeRegionAlert != null && (homeLevel.isThreat || homeCarpet) ->
                                        homeRegionAlert.calmSummary
                                    nearestThreat != null ->
                                        "Ближайшая активность: ${nearestThreat.regionName} · ${nearestThreat.combinedStatusLabel().lowercase()} (${nearestThreat.distanceKm} км, ${nearestThreat.bearing})"
                                    else ->
                                        "Небо чистое · активных предупреждений в радиусе нет"
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (!snapshot.hasLoadedOnce || homeLevel.isThreat || homeCarpet) {
                                        val c = if (!snapshot.hasLoadedOnce) palette.accent else palette.colorForLevel(homeLevel)
                                        PulsingDot(color = c, size = 9.dp)
                                    } else {
                                        Box(
                                            modifier = Modifier
                                                .size(9.dp)
                                                .clip(CircleShape)
                                                .background(palette.statusCalm)
                                        )
                                    }
                                    Text(
                                        text = statusTitle,
                                        color = palette.textPrimary,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                Text(
                                    text = statusSubtitle,
                                    color = palette.textSecondary,
                                    fontSize = 12.sp,
                                    maxLines = 2
                                )
                            }

                            if (snapshot.hasLoadedOnce) {
                                val arrowRot by animateFloatAsState(
                                    targetValue = if (panelExpanded) 180f else 0f,
                                    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                                    label = "arrowRot"
                                )
                                Icon(
                                    imageVector = Icons.Rounded.KeyboardArrowUp,
                                    contentDescription = null,
                                    tint = palette.textSecondary,
                                    modifier = Modifier.graphicsLayer { rotationZ = arrowRot }
                                )
                            }
                        }

                        // Animated KPI row (shows muted dash before first real snapshot arrives)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            MiniCounterChip(
                                label = "Регионов",
                                value = if (snapshot.hasLoadedOnce) snapshot.activeThreatRegionsCount else null,
                                color = if (snapshot.activeThreatRegionsCount > 0) palette.statusAttention else palette.statusCalm,
                                modifier = Modifier.weight(1f)
                            )
                            MiniCounterChip(
                                label = "Точек",
                                value = if (snapshot.hasLoadedOnce) snapshot.activeCityMarkersCount else null,
                                color = if (snapshot.activeCityMarkersCount > 0) palette.statusUav else palette.statusCalm,
                                modifier = Modifier.weight(1f)
                            )
                            MiniCounterChip(
                                label = "Ковёр",
                                value = if (snapshot.hasLoadedOnce) snapshot.closedAirportsCount else null,
                                color = if (snapshot.closedAirportsCount > 0) palette.statusAirport else palette.statusCalm,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        AnimatedVisibility(
                            visible = panelExpanded && snapshot.hasLoadedOnce,
                            enter = expandVertically(spring(dampingRatio = 0.80f)) + fadeIn(tween(220)),
                            exit = shrinkVertically(tween(180)) + fadeOut(tween(140))
                        ) {
                            Column(
                                modifier = Modifier.padding(top = 4.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (activeRegions.isEmpty()) {
                                    Text(
                                        text = "Активных зон на карте сейчас нет. Нажмите на любой регион на карте, чтобы открыть детали.",
                                        color = palette.textMuted,
                                        fontSize = 12.sp
                                    )
                                } else {
                                    LazyColumn(
                                        modifier = Modifier
                                            .heightIn(max = if (isTablet) 280.dp else 224.dp)
                                            .verticalFadeEdge(topFadeFraction = 0.03f, bottomFadeFraction = 0.16f),
                                        contentPadding = PaddingValues(top = 2.dp, bottom = 18.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        items(activeRegions.take(18), key = { it.regionName }) { item ->
                                            val levelColor = palette.colorForLevel(item.level)
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(16.dp))
                                                    .background(palette.glassSurfaceStrong.copy(alpha = 0.65f))
                                                    .border(
                                                        1.dp,
                                                        levelColor.copy(alpha = 0.25f),
                                                        RoundedCornerShape(16.dp)
                                                    )
                                                    .bounceClick { onSelectRegion(item.regionName) }
                                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Row(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .padding(end = 8.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .width(3.dp)
                                                            .height(28.dp)
                                                            .clip(RoundedCornerShape(999.dp))
                                                            .background(levelColor)
                                                    )
                                                    Column {
                                                        Text(
                                                            text = item.regionName,
                                                            color = palette.textPrimary,
                                                            fontSize = 13.sp,
                                                            fontWeight = FontWeight.Medium
                                                        )
                                                        if (item.distanceKm > 0) {
                                                            Text(
                                                                text = "${item.distanceKm} км (${item.bearing}) · ${GeoCatalog.formatEta(item.etaMinutes)}",
                                                                color = palette.textSecondary,
                                                                fontSize = 11.sp
                                                            )
                                                        }
                                                    }
                                                }
                                                StatusPill(
                                                    level = item.level,
                                                    customLabel = item.combinedStatusLabel()
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (showNetworkDialog) {
            WhitelistWarningDialog(
                networkStatus = networkStatus,
                onRetry = {
                    showNetworkDialog = false
                    onRefresh()
                },
                onOpenSettings = {
                    showNetworkDialog = false
                    onOpenSettings()
                },
                onDismiss = { showNetworkDialog = false }
            )
        }
    }
}

@Composable
private fun WhitelistWarningDialog(
    networkStatus: NetworkStatusInfo,
    onRetry: () -> Unit,
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalSkyPalette.current
    Dialog(onDismissRequest = onDismiss) {
        SkyGlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(26.dp),
            refract = false,
            borderColor = palette.neonAmber.copy(alpha = 0.55f)
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Security,
                        contentDescription = null,
                        tint = palette.neonAmber,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = if (networkStatus.mode == NetworkMode.WHITELIST_SUSPECTED) {
                            "Подозрение на «белые списки»"
                        } else {
                            "Нет подключения к сети"
                        },
                        color = palette.textPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Text(
                    text = networkStatus.message.ifEmpty {
                        "Другие сайты сейчас недоступны — приложение переключилось на доступные данные и локальный кэш. Возможна ошибка или задержка обновления."
                    },
                    color = palette.textSecondary,
                    fontSize = 13.sp,
                    lineHeight = 19.sp
                )

                if (networkStatus.usingCachedData && networkStatus.cachedAtMillis > 0L) {
                    Text(
                        text = "Показан последний сохранённый снимок от ${formatTimestamp(networkStatus.cachedAtMillis / 1000L)}.",
                        color = palette.neonAmber,
                        fontSize = 12.sp
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    val apiState = when {
                        networkStatus.usingBackupMirror -> "Резервное зеркало (онлайн)"
                        networkStatus.radarApiReachable -> "radar-map.ru (онлайн)"
                        else -> "недоступен (локальный кэш)"
                    }
                    val tileState = when {
                        networkStatus.foreignTilesReachable -> "OpenFreeMap / DEM"
                        networkStatus.ruTilesReachable -> "российские тайлы 2GIS"
                        else -> "встроенная офлайн-карта регионов"
                    }
                    Text("• Данные: $apiState", color = palette.textSecondary, fontSize = 12.sp)
                    Text("• Подложка: $tileState", color = palette.textSecondary, fontSize = 12.sp)
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.accent.copy(alpha = 0.14f))
                        .bounceClick(onClick = onOpenSettings)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Настроить резервное зеркало",
                        color = palette.accent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.canvasSecondary,
                            contentColor = palette.textPrimary
                        )
                    ) {
                        Text("Понятно", fontSize = 13.sp)
                    }
                    Button(
                        onClick = onRetry,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.accentStrong,
                            contentColor = Color.White
                        )
                    ) {
                        Text("Проверить сеть", fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun MapGlassButton(
    icon: ImageVector,
    contentDesc: String,
    tint: Color? = null,
    onClick: () -> Unit
) {
    val palette = LocalSkyPalette.current
    SkyGlassCard(
        modifier = Modifier.size(44.dp),
        shape = RoundedCornerShape(15.dp),
        onClick = onClick
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDesc,
                tint = tint ?: palette.textPrimary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun MapGlassTextButton(
    label: String,
    active: Boolean,
    onClick: () -> Unit
) {
    val palette = LocalSkyPalette.current
    SkyGlassCard(
        modifier = Modifier.size(44.dp),
        shape = RoundedCornerShape(15.dp),
        borderColor = if (active) palette.accent.copy(alpha = 0.7f) else null,
        onClick = onClick
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                color = if (active) palette.accent else palette.textSecondary,
                fontFamily = MeloyaviSansFont,
                fontSize = 13.sp
            )
        }
    }
}

@Composable
private fun MiniCounterChip(
    label: String,
    value: Int?,
    color: Color,
    modifier: Modifier = Modifier
) {
    val palette = LocalSkyPalette.current
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(color.copy(alpha = 0.16f))
            .border(0.8.dp, color.copy(alpha = 0.30f), RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = palette.textSecondary,
            fontSize = 11.sp
        )
        if (value != null) {
            AnimatedIntCounter(
                value = value,
                color = palette.textPrimary,
                fontSize = 14.sp
            )
        } else {
            Text(
                text = "—",
                color = palette.textMuted,
                fontFamily = MeloyaviSansFont,
                fontSize = 14.sp
            )
        }
    }
}

private fun flyMapTo(
    map: MapLibreMap,
    lat: Double,
    lon: Double,
    zoom: Double,
    settings: SkySettings
) {
    runCatching {
        val target = CameraPosition.Builder()
            .target(LatLng(lat, lon))
            .zoom(zoom)
            .tilt(if (settings.map3dEnabled) MAP_3D_PITCH else 0.0)
            .bearing(if (settings.map3dEnabled) MAP_3D_BEARING else 0.0)
            .build()
        map.easeCamera(
            CameraUpdateFactory.newCameraPosition(target),
            650,
            object : MapLibreMap.CancelableCallback {
                override fun onFinish() {
                    runCatching { map.moveCamera(CameraUpdateFactory.newCameraPosition(target)) }
                }

                override fun onCancel() = Unit
            }
        )
    }
}

private fun buildBasePurpleStyleJson(darkTheme: Boolean): String {
    val bg = if (darkTheme) "#080512" else "#ECE6F7"
    return """
    {
      "version": 8,
      "name": "alternative.sky 3d neon purple",
      "sources": {},
      "layers": [
        { "id": "background", "type": "background", "paint": { "background-color": "$bg" } }
      ]
    }
    """.trimIndent()
}

private fun install3dAndOverlayLayers(
    context: android.content.Context,
    style: Style,
    snapshot: RadarStateSnapshot,
    settings: SkySettings,
    useWhitelistTiles: Boolean
) {
    // 1. Whitelist-safe Russian EPSG:3857 tile backdrop OR foreign OpenFreeMap + Terrarium DEM relief
    // Always add layers for the active tile mode so toggles switch visibility instantaneously without reloading style.
    if (useWhitelistTiles) {
        val ruTiles = TileSet(
            "2.2.0",
            "https://tile2.maps.2gis.com/tiles?x={x}&y={y}&z={z}&ts=online_hd"
        ).apply {
            minZoom = 2f
            maxZoom = 17f
        }
        style.addSource(RasterSource(SRC_RU_RASTER, ruTiles, 256))
        style.addLayer(
            RasterLayer(LYR_RU_RASTER, SRC_RU_RASTER).withProperties(
                PropertyFactory.rasterOpacity(if (settings.darkTheme) 0.28f else 0.45f),
                PropertyFactory.rasterSaturation(-0.75f),
                PropertyFactory.rasterBrightnessMax(if (settings.darkTheme) 0.38f else 1.0f),
                PropertyFactory.rasterContrast(if (settings.darkTheme) 0.25f else 0.05f),
                PropertyFactory.visibility(if (settings.showStreetOverlay) Property.VISIBLE else Property.NONE)
            )
        )
    } else {
        val demTileSet = TileSet(
            "2.2.0",
            "https://s3.amazonaws.com/elevation-tiles-prod/terrarium/{z}/{x}/{y}.png"
        ).apply {
            encoding = "terrarium"
            minZoom = 0f
            maxZoom = 15f
        }
        style.addSource(RasterDemSource(SRC_DEM, demTileSet))
        style.addLayer(
            HillshadeLayer(LYR_HILLSHADE, SRC_DEM).withProperties(
                PropertyFactory.hillshadeIlluminationDirection(315f),
                PropertyFactory.hillshadeExaggeration(0.95f),
                PropertyFactory.hillshadeShadowColor(
                    if (settings.darkTheme) "#030109" else "#8E7CC3"
                ),
                PropertyFactory.hillshadeHighlightColor(
                    if (settings.darkTheme) "#8B5CF6" else "#FFFFFF"
                ),
                PropertyFactory.hillshadeAccentColor(
                    if (settings.darkTheme) "#5B21B6" else "#B49CE6"
                ),
                PropertyFactory.visibility(if (settings.showTerrainRelief) Property.VISIBLE else Property.NONE)
            )
        )

        style.addSource(VectorSource(SRC_OFM, "https://tiles.openfreemap.org/planet"))
        style.addLayer(
            FillLayer(LYR_WATER, SRC_OFM).apply {
                sourceLayer = "water"
                withProperties(
                    PropertyFactory.fillColor(if (settings.darkTheme) "#050210" else "#D0C3EE"),
                    PropertyFactory.fillOpacity(0.85f),
                    PropertyFactory.visibility(if (settings.showStreetOverlay) Property.VISIBLE else Property.NONE)
                )
            }
        )
        style.addLayer(
            LineLayer(LYR_ROADS, SRC_OFM).apply {
                sourceLayer = "transportation"
                minZoom = 5.5f
                withProperties(
                    PropertyFactory.lineColor(if (settings.darkTheme) "#5B3FA6" else "#A995D9"),
                    PropertyFactory.lineWidth(
                        Expression.interpolate(
                            Expression.linear(),
                            Expression.zoom(),
                            Expression.stop(5.5, 0.5f),
                            Expression.stop(11, 1.5f),
                            Expression.stop(15, 2.8f)
                        )
                    ),
                    PropertyFactory.lineOpacity(0.60f),
                    PropertyFactory.visibility(if (settings.showStreetOverlay) Property.VISIBLE else Property.NONE)
                )
            }
        )
    }

    // 2. Russia 89 regions: flat fill + glowing neon borders + 3D elevated threat plateaus!
    val regionsGeo = RadarRepository.buildColoredRegionsGeoJson(
        context, snapshot, settings.watchedRegions, settings.darkTheme
    )
    style.addSource(GeoJsonSource(SRC_REGIONS, regionsGeo))
    style.addLayer(
        FillLayer(LYR_REGIONS_FILL, SRC_REGIONS).withProperties(
            PropertyFactory.fillColor(Expression.get("fill_color")),
            PropertyFactory.fillOpacity(Expression.get("fill_opacity"))
        )
    )
    style.addLayer(
        LineLayer(LYR_REGIONS_GLOW, SRC_REGIONS).withFilter(
            Expression.gt(Expression.get("alert_severity"), Expression.literal(0))
        ).withProperties(
            PropertyFactory.lineColor(Expression.get("line_color")),
            PropertyFactory.lineWidth(6.5f),
            PropertyFactory.lineBlur(4.5f),
            PropertyFactory.lineOpacity(0.45f)
        )
    )
    style.addLayer(
        LineLayer(LYR_REGIONS_LINE, SRC_REGIONS).withProperties(
            PropertyFactory.lineColor(Expression.get("line_color")),
            PropertyFactory.lineWidth(1.6f),
            PropertyFactory.lineOpacity(0.95f)
        )
    )

    // 3. 3D Extruded city buildings when using OpenFreeMap
    if (!useWhitelistTiles) {
        style.addLayer(
            FillExtrusionLayer(LYR_3D_BUILDINGS, SRC_OFM).apply {
                sourceLayer = "building"
                minZoom = 11.5f
                withProperties(
                    PropertyFactory.fillExtrusionColor(if (settings.darkTheme) "#4C1D95" else "#C2B0EA"),
                    PropertyFactory.fillExtrusionHeight(
                        Expression.coalesce(Expression.get("render_height"), Expression.literal(14f))
                    ),
                    PropertyFactory.fillExtrusionBase(
                        Expression.coalesce(Expression.get("render_min_height"), Expression.literal(0f))
                    ),
                    PropertyFactory.fillExtrusionOpacity(0.86f),
                    PropertyFactory.fillExtrusionVerticalGradient(true),
                    PropertyFactory.visibility(
                        if (settings.showStreetOverlay && settings.map3dEnabled) Property.VISIBLE else Property.NONE
                    )
                )
            }
        )
    }

    // 4. Permanent crisp Russian city names via local Canvas bitmap sprites (zero PBF font dependency!)
    style.addSource(GeoJsonSource(SRC_CITY_CATALOG, RadarRepository.buildCityCatalogGeoJson(settings)))
    style.addLayer(
        SymbolLayer(LYR_CITY_CATALOG, SRC_CITY_CATALOG).withProperties(
            PropertyFactory.iconImage(Expression.get("icon")),
            PropertyFactory.iconSize(1.0f),
            PropertyFactory.iconAnchor("left"),
            PropertyFactory.iconOffset(arrayOf(-4f, 0f)),
            PropertyFactory.symbolSortKey(Expression.get("sort_key")),
            PropertyFactory.iconAllowOverlap(false),
            PropertyFactory.iconIgnorePlacement(false),
            PropertyFactory.iconOpacity(if (settings.showCityLabels) 0.94f else 0f)
        )
    )

    // 5. Safety Circles, Flight Directions, Airports, City Markers & Animated Drones/Rockets
    style.addSource(GeoJsonSource(SRC_CIRCLES, RadarRepository.buildSafetyCirclesGeoJson(settings)))
    style.addSource(GeoJsonSource(SRC_DIRECTIONS, RadarRepository.buildDirectionsGeoJson(snapshot)))
    style.addSource(GeoJsonSource(SRC_CITIES, RadarRepository.buildCityMarkersGeoJson(snapshot)))
    style.addSource(GeoJsonSource(SRC_AIRPORTS, RadarRepository.buildAirportsGeoJson(snapshot)))
    style.addSource(GeoJsonSource(SRC_MOVING_DRONES, RadarRepository.buildMovingDronesFeatureCollection(snapshot, 0f)))

    style.addLayer(
        LineLayer(LYR_CIRCLE_FAR, SRC_CIRCLES).withFilter(
            Expression.eq(Expression.get("kind"), Expression.literal("far"))
        ).withProperties(
            PropertyFactory.lineColor(AndroidColor.parseColor("#8B5CF6")),
            PropertyFactory.lineWidth(1.2f),
            PropertyFactory.lineOpacity(0.45f),
            PropertyFactory.lineDasharray(arrayOf(4f, 4f))
        )
    )
    style.addLayer(
        LineLayer(LYR_CIRCLE_CLOSE, SRC_CIRCLES).withFilter(
            Expression.eq(Expression.get("kind"), Expression.literal("close"))
        ).withProperties(
            PropertyFactory.lineColor(AndroidColor.parseColor("#38BDF8")),
            PropertyFactory.lineWidth(1.8f),
            PropertyFactory.lineOpacity(0.75f),
            PropertyFactory.lineDasharray(arrayOf(3f, 3f))
        )
    )

    style.addLayer(
        LineLayer(LYR_DIRECTIONS, SRC_DIRECTIONS).withProperties(
            PropertyFactory.lineColor(AndroidColor.parseColor("#F0ABFC")),
            PropertyFactory.lineWidth(2.6f),
            PropertyFactory.lineOpacity(if (settings.showDirectionsOnMap) 0.85f else 0f),
            PropertyFactory.lineDasharray(arrayOf(2.5f, 2f))
        )
    )

    // Airports: non-overlapping open airports, plus always-visible closed airport icons + "✈ NAME · Ковёр" badges
    style.addLayer(
        SymbolLayer(LYR_AIRPORTS, SRC_AIRPORTS).withFilter(
            Expression.neq(Expression.get("closed"), Expression.literal(true))
        ).withProperties(
            PropertyFactory.iconImage(Expression.get("icon")),
            PropertyFactory.iconSize(0.70f),
            PropertyFactory.iconAllowOverlap(false),
            PropertyFactory.iconIgnorePlacement(false),
            PropertyFactory.iconOpacity(if (settings.showAirportsOnMap) 0.72f else 0f)
        )
    )
    style.addLayer(
        SymbolLayer(LYR_AIRPORTS_CLOSED, SRC_AIRPORTS).withFilter(
            Expression.eq(Expression.get("closed"), Expression.literal(true))
        ).withProperties(
            PropertyFactory.iconImage(Expression.get("icon")),
            PropertyFactory.iconSize(
                Expression.interpolate(
                    Expression.linear(),
                    Expression.zoom(),
                    Expression.stop(3.5, 0.72f),
                    Expression.stop(5.8, 0.96f),
                    Expression.stop(9.0, 1.10f)
                )
            ),
            PropertyFactory.iconAllowOverlap(true),
            PropertyFactory.iconIgnorePlacement(true),
            PropertyFactory.iconOpacity(if (settings.showAirportsOnMap) 1f else 0f)
        )
    )
    style.addLayer(
        SymbolLayer(LYR_AIRPORTS_CLOSED_BADGES, SRC_AIRPORTS).withFilter(
            Expression.eq(Expression.get("closed"), Expression.literal(true))
        ).withProperties(
            PropertyFactory.iconImage(Expression.get("badge_icon")),
            PropertyFactory.iconSize(
                Expression.interpolate(
                    Expression.linear(),
                    Expression.zoom(),
                    Expression.stop(3.5, 0.74f),
                    Expression.stop(5.8, 0.94f),
                    Expression.stop(9.0, 1.05f)
                )
            ),
            PropertyFactory.iconAnchor("top"),
            PropertyFactory.iconOffset(arrayOf(0f, 17f)),
            PropertyFactory.iconAllowOverlap(false),
            PropertyFactory.iconIgnorePlacement(false),
            PropertyFactory.iconOpacity(if (settings.showAirportsOnMap) 1f else 0f)
        )
    )

    // Active threat markers + neon city name tags (non-cluttering at wide zoom, full detail up close)
    style.addLayer(
        SymbolLayer(LYR_CITIES, SRC_CITIES).withProperties(
            PropertyFactory.iconImage(Expression.get("icon")),
            PropertyFactory.iconSize(
                Expression.interpolate(
                    Expression.linear(),
                    Expression.zoom(),
                    Expression.stop(3.5, 0.56f),
                    Expression.stop(5.8, 0.88f),
                    Expression.stop(9.0, 1.12f)
                )
            ),
            PropertyFactory.iconAllowOverlap(false),
            PropertyFactory.iconIgnorePlacement(false)
        )
    )
    style.addLayer(
        SymbolLayer(LYR_CITIES_BADGES, SRC_CITIES).withProperties(
            PropertyFactory.iconImage(Expression.get("badge_icon")),
            PropertyFactory.iconSize(0.88f),
            PropertyFactory.iconAnchor("top"),
            PropertyFactory.iconOffset(arrayOf(0f, 14f)),
            PropertyFactory.iconAllowOverlap(false),
            PropertyFactory.iconIgnorePlacement(false)
        )
    )

    // Home city beacon with labeled badge
    style.addLayer(
        SymbolLayer(LYR_HOME, SRC_CIRCLES).withFilter(
            Expression.eq(Expression.get("kind"), Expression.literal("home"))
        ).withProperties(
            PropertyFactory.iconImage("icon-home-labeled"),
            PropertyFactory.iconSize(1.0f),
            PropertyFactory.iconAnchor("top"),
            PropertyFactory.iconOffset(arrayOf(0f, -11f)),
            PropertyFactory.iconAllowOverlap(true),
            PropertyFactory.iconIgnorePlacement(true)
        )
    )

    // Animated flying drones & rockets on top of every terrain & border layer
    style.addLayer(
        SymbolLayer(LYR_MOVING_DRONES, SRC_MOVING_DRONES).withProperties(
            PropertyFactory.iconImage(Expression.get("icon")),
            PropertyFactory.iconRotate(Expression.get("bearing")),
            PropertyFactory.iconRotationAlignment("map"),
            PropertyFactory.iconSize(
                Expression.interpolate(
                    Expression.linear(),
                    Expression.zoom(),
                    Expression.stop(3.5, 0.62f),
                    Expression.stop(5.8, 0.94f),
                    Expression.stop(9.0, 1.16f)
                )
            ),
            PropertyFactory.iconAllowOverlap(true),
            PropertyFactory.iconIgnorePlacement(true)
        )
    )
}

private fun updateSnapshotSources(
    context: android.content.Context,
    style: Style,
    snapshot: RadarStateSnapshot,
    settings: SkySettings
) {
    MapIcons.registerDynamicSprites(style, context, snapshot, settings)
    style.getSourceAs<GeoJsonSource>(SRC_REGIONS)?.setGeoJson(
        RadarRepository.buildColoredRegionsGeoJson(
            context, snapshot, settings.watchedRegions, settings.darkTheme
        )
    )
    style.getSourceAs<GeoJsonSource>(SRC_DIRECTIONS)?.setGeoJson(
        RadarRepository.buildDirectionsGeoJson(snapshot)
    )
    style.getSourceAs<GeoJsonSource>(SRC_CITIES)?.setGeoJson(
        RadarRepository.buildCityMarkersGeoJson(snapshot)
    )
    style.getSourceAs<GeoJsonSource>(SRC_AIRPORTS)?.setGeoJson(
        RadarRepository.buildAirportsGeoJson(snapshot)
    )
}

private fun updateLayerVisibility(
    style: Style,
    settings: SkySettings
) {
    val streetsVis = if (settings.showStreetOverlay) Property.VISIBLE else Property.NONE
    val terrainVis = if (settings.showTerrainRelief) Property.VISIBLE else Property.NONE
    val buildingsVis = if (settings.showStreetOverlay && settings.map3dEnabled) Property.VISIBLE else Property.NONE
    val circlesVis = if (settings.showSafetyCircles) Property.VISIBLE else Property.NONE

    style.getLayer(LYR_RU_RASTER)?.setProperties(PropertyFactory.visibility(streetsVis))
    style.getLayer(LYR_WATER)?.setProperties(PropertyFactory.visibility(streetsVis))
    style.getLayer(LYR_ROADS)?.setProperties(PropertyFactory.visibility(streetsVis))
    style.getLayer(LYR_HILLSHADE)?.setProperties(PropertyFactory.visibility(terrainVis))
    style.getLayer(LYR_3D_BUILDINGS)?.setProperties(PropertyFactory.visibility(buildingsVis))
    style.getLayer(LYR_CIRCLE_FAR)?.setProperties(PropertyFactory.visibility(circlesVis))
    style.getLayer(LYR_CIRCLE_CLOSE)?.setProperties(PropertyFactory.visibility(circlesVis))

    style.getLayer(LYR_AIRPORTS)?.setProperties(
        PropertyFactory.iconOpacity(if (settings.showAirportsOnMap) 0.72f else 0f)
    )
    style.getLayer(LYR_AIRPORTS_CLOSED)?.setProperties(
        PropertyFactory.iconOpacity(if (settings.showAirportsOnMap) 1f else 0f)
    )
    style.getLayer(LYR_AIRPORTS_CLOSED_BADGES)?.setProperties(
        PropertyFactory.iconOpacity(if (settings.showAirportsOnMap) 1f else 0f)
    )
    style.getLayer(LYR_DIRECTIONS)?.setProperties(
        PropertyFactory.lineOpacity(if (settings.showDirectionsOnMap) 0.85f else 0f)
    )
    style.getLayer(LYR_CITY_CATALOG)?.setProperties(
        PropertyFactory.iconOpacity(if (settings.showCityLabels) 0.94f else 0f)
    )
}
