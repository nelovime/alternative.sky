package com.nelovime.alternativesky

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.nelovime.alternativesky.data.*
import com.nelovime.alternativesky.notifications.AlertStateTracker
import com.nelovime.alternativesky.notifications.BackgroundMonitor
import com.nelovime.alternativesky.notifications.NotificationHelper
import com.nelovime.alternativesky.ui.components.SkyBottomNavBar
import com.nelovime.alternativesky.ui.components.SkyGlassCard
import com.nelovime.alternativesky.ui.components.SkyTab
import com.nelovime.alternativesky.ui.components.SnowfallOverlay
import com.nelovime.alternativesky.ui.components.VioletAmbientBackground
import com.nelovime.alternativesky.ui.screens.*
import com.nelovime.alternativesky.ui.theme.AlternativeSkyTheme
import com.nelovime.alternativesky.ui.theme.LocalSkyBackdrop
import com.nelovime.alternativesky.ui.theme.LocalSkyPalette
import com.nelovime.alternativesky.widget.SkyWidgetProvider
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val deepLinkRegionState = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Lock phones strictly to portrait so pocket/tilt accidents never happen;
        // allow tablets (smallestScreenWidthDp >= 600) to rotate smoothly with two-pane adaptive layout.
        val isTabletDevice = resources.configuration.smallestScreenWidthDp >= 600
        requestedOrientation = if (isTabletDevice) {
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        } else {
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }

        handleDeepLink(intent)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        setContent {
            AlternativeSkyRoot(
                deepLinkRegion = deepLinkRegionState.value,
                onDeepLinkConsumed = { deepLinkRegionState.value = null }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleDeepLink(intent)
    }

    private fun handleDeepLink(intent: Intent?) {
        val region = intent?.getStringExtra(NotificationHelper.EXTRA_REGION_NAME)?.takeIf { it.isNotBlank() }
        if (region != null) {
            deepLinkRegionState.value = region
        }
    }
}

@Composable
private fun AlternativeSkyRoot(
    deepLinkRegion: String?,
    onDeepLinkConsumed: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val config = LocalConfiguration.current
    val isTablet = config.screenWidthDp >= 720 || config.smallestScreenWidthDp >= 600
    val store = remember { SettingsStore.get(context) }
    val settings by store.settings.collectAsState()
    val scope = rememberCoroutineScope()

    var showSplash by remember { mutableStateOf(true) }
    var selectedTab by remember { mutableStateOf(SkyTab.MAP) }
    var snapshot by remember { mutableStateOf(RadarStateSnapshot()) }
    var networkStatus by remember { mutableStateOf(NetworkStatusInfo()) }
    var externalIntel by remember { mutableStateOf(ExternalIntelRepository.loadCached(context)) }
    var isLoading by remember { mutableStateOf(true) }
    var selectedRegionForSheet by remember { mutableStateOf<String?>(null) }
    var isResumed by remember { mutableStateOf(true) }

    var availableRelease by remember { mutableStateOf<ReleaseInfo?>(null) }
    var isCheckingUpdate by remember { mutableStateOf(false) }
    var updateStatusNote by remember { mutableStateOf<String?>(null) }
    var downloadProgress by remember { mutableStateOf<Float?>(null) }

    var hasNotifPerm by remember { mutableStateOf(NotificationHelper.hasNotificationPermission(context)) }
    var isBatteryUnrestricted by remember { mutableStateOf(checkBatteryUnrestricted(context)) }

    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPerm = granted || NotificationHelper.hasNotificationPermission(context)
    }

    val locationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { perms ->
        val granted = perms.values.any { it }
        if (granted) {
            detectNearestCityFromGps(context) { city ->
                if (city != null) {
                    store.update {
                        it.copy(
                            homeCityName = city.name,
                            homeLat = city.lat,
                            homeLon = city.lon,
                            watchedRegions = it.watchedRegions + city.region
                        )
                    }
                    SkyWidgetProvider.updateAll(context)
                    Toast.makeText(context, "Город обновлён: ${city.name}", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, "Не удалось получить координаты GPS", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    // Consume deep-link region from notification taps (cold or warm launch)
    LaunchedEffect(deepLinkRegion) {
        if (!deepLinkRegion.isNullOrBlank()) {
            selectedTab = SkyTab.MAP
            selectedRegionForSheet = deepLinkRegion
            onDeepLinkConsumed()
        }
    }

    // Refresh permission/battery state, pause drone animations in background, and auto-resume pending APK install
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    isResumed = true
                    hasNotifPerm = NotificationHelper.hasNotificationPermission(context)
                    isBatteryUnrestricted = checkBatteryUnrestricted(context)
                    AppUpdater.resumePendingInstallIfAllowed(context)
                }
                Lifecycle.Event.ON_PAUSE -> {
                    isResumed = false
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val refreshNow: () -> Unit = remember(store) {
        {
            scope.launch {
                isLoading = true
                val curSettings = store.current()
                val outcome = RadarRepository.fetchStateWithWhitelistCheck(
                    context = context,
                    settings = curSettings,
                    forceProbe = true
                )
                snapshot = outcome.snapshot
                networkStatus = outcome.networkStatus
                if (outcome.networkStatus.mode == NetworkMode.WHITELIST_SUSPECTED) {
                    AlertStateTracker.maybeNotifyWhitelistMode(context, store, curSettings, outcome.networkStatus)
                }
                if (outcome.networkStatus.radarApiReachable) {
                    AlertStateTracker.processSnapshot(context, store, curSettings, outcome.snapshot)
                }
                SkyWidgetProvider.updateAll(context)
                BackgroundMonitor.scheduleAdaptiveAlarm(context, curSettings, outcome.snapshot)
                isLoading = false
                if (curSettings.showExternalSources) {
                    externalIntel = externalIntel.copy(isLoading = true)
                    externalIntel = ExternalIntelRepository.fetchAll(context, force = true)
                }
            }
        }
    }

    val checkUpdates: (Boolean) -> Unit = remember {
        { manual ->
            scope.launch {
                isCheckingUpdate = true
                if (manual) updateStatusNote = null
                when (val res = AppUpdater.checkForUpdate(context)) {
                    is UpdateCheckResult.UpdateAvailable -> {
                        availableRelease = res.release
                        updateStatusNote = "Доступна новая версия v${res.release.versionName}"
                    }
                    is UpdateCheckResult.UpToDate -> {
                        if (manual) updateStatusNote = "Установлена актуальная версия v${res.currentVersion}"
                    }
                    is UpdateCheckResult.NoReleasesYet -> {
                        if (manual) updateStatusNote = "На GitHub пока нет опубликованных релизов"
                    }
                    is UpdateCheckResult.Error -> {
                        if (manual) updateStatusNote = "Ошибка проверки: ${res.message}"
                    }
                }
                isCheckingUpdate = false
            }
        }
    }

    // Silent update check once after startup
    LaunchedEffect(Unit) {
        delay(2200)
        checkUpdates(false)
    }

    // Foreground polling loop pauses cleanly whenever the Activity moves to background
    LaunchedEffect(
        lifecycleOwner,
        settings.homeCityName,
        settings.selectedSourceFilter,
        settings.pollingMode,
        settings.autoWhitelistMode,
        settings.forceWhitelistMode
    ) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                isLoading = true
                val curSettings = store.current()
                val outcome = RadarRepository.fetchStateWithWhitelistCheck(context, curSettings)
                snapshot = outcome.snapshot
                networkStatus = outcome.networkStatus
                if (outcome.networkStatus.mode == NetworkMode.WHITELIST_SUSPECTED) {
                    AlertStateTracker.maybeNotifyWhitelistMode(context, store, curSettings, outcome.networkStatus)
                }
                if (outcome.networkStatus.radarApiReachable) {
                    AlertStateTracker.processSnapshot(context, store, curSettings, outcome.snapshot)
                }
                SkyWidgetProvider.updateAll(context)
                BackgroundMonitor.scheduleAdaptiveAlarm(context, curSettings, outcome.snapshot)
                isLoading = false
                val waitSec = maxOf(25, snapshot.pollIntervalSec)
                delay(waitSec * 1000L)
            }
        }
    }

    // Foreground-only external intel (Rosaviatsiya @favt_info + RSS), 10 min cache — never runs in BackgroundMonitor
    LaunchedEffect(lifecycleOwner, settings.showExternalSources) {
        if (!settings.showExternalSources) return@LaunchedEffect
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                externalIntel = externalIntel.copy(isLoading = true)
                externalIntel = ExternalIntelRepository.fetchAll(context, force = false)
                delay(10 * 60_000L)
            }
        }
    }

    val requestNotifications: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            }
            runCatching { context.startActivity(intent) }
        }
    }

    val requestBattery: () -> Unit = {
        val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.parse("package:${context.packageName}")
        }
        runCatching { context.startActivity(intent) }
    }

    val detectGpsCity: () -> Unit = {
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (fine || coarse) {
            Toast.makeText(context, "Определяем ближайший город...", Toast.LENGTH_SHORT).show()
            detectNearestCityFromGps(context) { city ->
                if (city != null) {
                    store.update {
                        it.copy(
                            homeCityName = city.name,
                            homeLat = city.lat,
                            homeLon = city.lon,
                            watchedRegions = it.watchedRegions + city.region
                        )
                    }
                    SkyWidgetProvider.updateAll(context)
                    Toast.makeText(context, "Город обновлён: ${city.name}", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, "GPS пока не определил позицию", Toast.LENGTH_SHORT).show()
                }
            }
        } else {
            locationLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                    Manifest.permission.ACCESS_FINE_LOCATION
                )
            )
        }
    }

    AlternativeSkyTheme(
        darkTheme = settings.darkTheme,
        useDynamicColors = settings.useDynamicColors,
        liquidGlassEnabled = settings.liquidGlassEnabled,
        neonAccentsEnabled = settings.neonAccentsEnabled,
        glassOpacity = settings.glassOpacity,
        isTablet = isTablet,
        newYearMode = settings.newYearModeEnabled
    ) {
        // Separate dedicated backdrops so layerBackdrop NEVER wraps a drawBackdrop node
        val mapBackdrop = rememberLayerBackdrop()
        val nonMapBackdrop = rememberLayerBackdrop()
        val activeBackdrop = if (selectedTab == SkyTab.MAP) mapBackdrop else nonMapBackdrop

        val mapAlpha by animateFloatAsState(
            targetValue = if (selectedTab == SkyTab.MAP) 1f else 0f,
            animationSpec = tween(260),
            label = "mapAlpha"
        )

        Box(modifier = Modifier.fillMaxSize()) {
                // Keep MapTabScreen persistently alive to prevent GL TextureView destroy/recreate crashes
                MapTabScreen(
                    snapshot = snapshot,
                    settings = settings,
                    networkStatus = networkStatus,
                    isLoading = isLoading,
                    isVisible = selectedTab == SkyTab.MAP,
                    isResumed = isResumed,
                    mapBackdrop = mapBackdrop,
                    onRefresh = refreshNow,
                    onToggle3d = { enabled ->
                        store.update { it.copy(map3dEnabled = enabled) }
                    },
                    onSelectRegion = { selectedRegionForSheet = it },
                    onOpenSettings = { selectedTab = SkyTab.SETTINGS },
                    modifier = Modifier
                        .fillMaxSize()
                        .zIndex(if (selectedTab == SkyTab.MAP) 1f else 0f)
                        .graphicsLayer { alpha = mapAlpha }
                )

                // Capture real scrolling tab content + ambient aura into nonMapBackdrop so SkyBottomNavBar
                // & RegionDetailSheetOverlay optically refract actual cards/text/switches on every tab!
                // Inner tab cards receive LocalSkyBackdrop = null so there is ZERO recursion and silky 120 FPS scroll.
                if (selectedTab != SkyTab.MAP) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .zIndex(2f)
                            .layerBackdrop(nonMapBackdrop)
                    ) {
                        VioletAmbientBackground(modifier = Modifier.fillMaxSize())
                        CompositionLocalProvider(LocalSkyBackdrop provides null) {
                            AnimatedContent(
                                targetState = selectedTab,
                                transitionSpec = {
                                    (fadeIn(tween(180)) + scaleIn(initialScale = 0.99f, animationSpec = tween(180)))
                                        .togetherWith(fadeOut(tween(140)))
                                },
                                label = "nonMapTabAnim"
                            ) { tab ->
                                when (tab) {
                                    SkyTab.FEED -> FeedTabScreen(
                                        snapshot = snapshot,
                                        settings = settings,
                                        externalIntel = externalIntel,
                                        onChangeSourceFilter = { src ->
                                            store.update { it.copy(selectedSourceFilter = src) }
                                        },
                                        onSelectRegion = { selectedRegionForSheet = it },
                                        onRefresh = refreshNow
                                    )
                                    SkyTab.ALERTS -> AlertsTabScreen(
                                        snapshot = snapshot,
                                        settings = settings,
                                        hasNotificationPermission = hasNotifPerm,
                                        isBatteryUnrestricted = isBatteryUnrestricted,
                                        onRequestNotificationPermission = requestNotifications,
                                        onRequestBatteryOptimization = requestBattery,
                                        onUpdateSettings = { transform ->
                                            val prev = store.current()
                                            store.update(transform)
                                            val updated = store.current()
                                            if (updated.soundProfile != prev.soundProfile || updated.vibrationEnabled != prev.vibrationEnabled) {
                                                NotificationHelper.ensureChannels(context, updated)
                                            }
                                            if (updated.homeCityName != prev.homeCityName || updated.newYearModeEnabled != prev.newYearModeEnabled) {
                                                store.saveWidgetSummaryFromSnapshot(snapshot, updated)
                                                SkyWidgetProvider.updateAll(context)
                                            }
                                            if (updated.pollingMode != prev.pollingMode) {
                                                BackgroundMonitor.ensureScheduled(context)
                                                BackgroundMonitor.scheduleAdaptiveAlarm(context, updated, snapshot)
                                            }
                                        },
                                        onOpenSettingsTab = { selectedTab = SkyTab.SETTINGS }
                                    )
                                    SkyTab.SETTINGS -> SettingsTabScreen(
                                        settings = settings,
                                        isCheckingUpdate = isCheckingUpdate,
                                        updateStatusNote = updateStatusNote,
                                        onCheckForUpdate = { checkUpdates(true) },
                                        onUpdateSettings = { transform ->
                                            val prev = store.current()
                                            store.update(transform)
                                            val updated = store.current()
                                            if (updated.soundProfile != prev.soundProfile || updated.vibrationEnabled != prev.vibrationEnabled) {
                                                NotificationHelper.ensureChannels(context, updated)
                                            }
                                            if (updated.homeCityName != prev.homeCityName || updated.newYearModeEnabled != prev.newYearModeEnabled) {
                                                store.saveWidgetSummaryFromSnapshot(snapshot, updated)
                                                SkyWidgetProvider.updateAll(context)
                                            }
                                            if (updated.pollingMode != prev.pollingMode) {
                                                BackgroundMonitor.ensureScheduled(context)
                                                BackgroundMonitor.scheduleAdaptiveAlarm(context, updated, snapshot)
                                            }
                                        },
                                        onDetectGpsCity = detectGpsCity
                                    )
                                    SkyTab.MAP -> Unit
                                }
                            }
                        }
                    }
                }

                // Gentle New Year snowfall overlay (non-interactive, paused in background)
                if (settings.newYearModeEnabled && isResumed && !showSplash) {
                    SnowfallOverlay(
                        modifier = Modifier
                            .fillMaxSize()
                            .zIndex(2.5f)
                    )
                }

                // Bottom navigation capsule & in-hierarchy region detail glass drawer share activeBackdrop safely
                CompositionLocalProvider(LocalSkyBackdrop provides activeBackdrop) {
                    SkyBottomNavBar(
                        selectedTab = selectedTab,
                        onSelect = { selectedTab = it },
                        activeAlertsBadge = snapshot.activeThreatRegionsCount,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .zIndex(3f)
                            .navigationBarsPadding()
                    )

                    RegionDetailSheetOverlay(
                        regionName = selectedRegionForSheet,
                        snapshot = snapshot,
                        settings = settings,
                        externalIntel = externalIntel,
                        onToggleWatchRegion = { r ->
                            store.update { s ->
                                val next = if (r in s.watchedRegions) s.watchedRegions - r else s.watchedRegions + r
                                s.copy(watchedRegions = next)
                            }
                        },
                        onDismiss = { selectedRegionForSheet = null },
                        modifier = Modifier.zIndex(4f)
                    )
                }

                if (!showSplash && !settings.onboardingCompleted) {
                    OnboardingDialog(
                        settings = settings,
                        hasNotificationPermission = hasNotifPerm,
                        isBatteryUnrestricted = isBatteryUnrestricted,
                        onRequestNotifications = requestNotifications,
                        onRequestBattery = requestBattery,
                        onDetectGpsCity = detectGpsCity,
                        onComplete = {
                            store.update { it.copy(onboardingCompleted = true) }
                            BackgroundMonitor.ensureScheduled(context)
                        }
                    )
                }

                if (!showSplash) {
                    availableRelease?.let { release ->
                        UpdateAvailableDialog(
                            release = release,
                            downloadProgress = downloadProgress,
                            onDownloadAndInstall = {
                                if (downloadProgress != null) return@UpdateAvailableDialog
                                if (release.apkDownloadUrl.isEmpty() && release.htmlUrl.isNotEmpty()) {
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(release.htmlUrl)))
                                    }
                                    return@UpdateAvailableDialog
                                }
                                scope.launch {
                                    downloadProgress = 0.02f
                                    val res = AppUpdater.downloadAndInstall(context, release) { p ->
                                        downloadProgress = p
                                    }
                                    downloadProgress = null
                                    res.onFailure { err ->
                                        Toast.makeText(
                                            context,
                                            err.localizedMessage ?: "Не удалось скачать обновление",
                                            Toast.LENGTH_LONG
                                        ).show()
                                    }
                                }
                            },
                            onDismiss = {
                                if (downloadProgress == null) availableRelease = null
                            }
                        )
                    }
                }

                AnimatedVisibility(
                    visible = showSplash,
                    exit = fadeOut(tween(420)),
                    modifier = Modifier.zIndex(10f)
                ) {
                    AnimatedSplashScreen(
                        welcomeSoundEnabled = settings.welcomeSoundEnabled,
                        soundVolume = settings.soundVolume,
                        onFinished = {
                            showSplash = false
                            hasNotifPerm = NotificationHelper.hasNotificationPermission(context)
                            isBatteryUnrestricted = checkBatteryUnrestricted(context)
                        }
                    )
                }
            }
        }
    }

@Composable
private fun UpdateAvailableDialog(
    release: ReleaseInfo,
    downloadProgress: Float?,
    onDownloadAndInstall: () -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalSkyPalette.current
    val sizeMb = if (release.sizeBytes > 0L) {
        String.format(" · %.1f МБ", release.sizeBytes / (1024f * 1024f))
    } else ""

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        SkyGlassCard(
            modifier = Modifier
                .widthIn(max = 460.dp)
                .fillMaxWidth()
                .padding(horizontal = 22.dp),
            shape = RoundedCornerShape(28.dp),
            refract = false,
            alphaBoost = 0.16f
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SystemUpdate,
                        contentDescription = null,
                        tint = palette.accent,
                        modifier = Modifier.size(24.dp)
                    )
                    Column {
                        Text(
                            text = "Доступно обновление v${release.versionName}",
                            color = palette.textPrimary,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "GitHub Releases$sizeMb",
                            color = palette.textMuted,
                            fontSize = 12.sp
                        )
                    }
                }

                if (release.changelog.isNotBlank()) {
                    Text(
                        text = release.changelog,
                        color = palette.textSecondary,
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                        modifier = Modifier
                            .heightIn(max = 180.dp)
                            .verticalScroll(rememberScrollState())
                    )
                } else {
                    Text(
                        text = "Вышла новая версия alternative.sky с улучшениями стабильности и интерфейса.",
                        color = palette.textSecondary,
                        fontSize = 13.sp,
                        lineHeight = 19.sp
                    )
                }

                if (downloadProgress != null) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        LinearProgressIndicator(
                            progress = { downloadProgress.coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(999.dp)),
                            color = palette.accentStrong,
                            trackColor = palette.canvasSecondary
                        )
                        Text(
                            text = "Загрузка APK: ${(downloadProgress * 100).toInt()}%",
                            color = palette.accent,
                            fontSize = 12.sp
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onDismiss,
                        enabled = downloadProgress == null,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.canvasSecondary,
                            contentColor = palette.textPrimary
                        )
                    ) {
                        Text("Позже", fontSize = 13.sp)
                    }
                    Button(
                        onClick = onDownloadAndInstall,
                        enabled = downloadProgress == null,
                        modifier = Modifier.weight(1.4f),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.accentStrong,
                            contentColor = Color.White
                        )
                    ) {
                        Text(
                            text = if (downloadProgress != null) "Скачиваем..." else "Обновить",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

private fun checkBatteryUnrestricted(context: Context): Boolean {
    return runCatching {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return true
        pm.isIgnoringBatteryOptimizations(context.packageName)
    }.getOrDefault(true)
}

@SuppressLint("MissingPermission")
private fun detectNearestCityFromGps(
    context: Context,
    onResult: (GeoCity?) -> Unit
) {
    runCatching {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        if (lm == null) {
            onResult(null)
            return
        }
        val providers = lm.getProviders(true)
        val bestLast = providers
            .mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }
            .maxByOrNull { it.time }

        // If we have a recent fix (< 10 minutes), use it immediately
        val tenMinAgo = System.currentTimeMillis() - 10 * 60_000L
        if (bestLast != null && bestLast.time >= tenMinAgo) {
            onResult(GeoCatalog.findNearestCity(bestLast.latitude, bestLast.longitude))
            return
        }

        // Otherwise request a fresh one-shot location fix
        val chosenProvider = when {
            LocationManager.GPS_PROVIDER in providers -> LocationManager.GPS_PROVIDER
            LocationManager.NETWORK_PROVIDER in providers -> LocationManager.NETWORK_PROVIDER
            providers.isNotEmpty() -> providers.first()
            else -> null
        }
        if (chosenProvider != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val cancelSignal = android.os.CancellationSignal()
            lm.getCurrentLocation(
                chosenProvider,
                cancelSignal,
                ContextCompat.getMainExecutor(context)
            ) { loc ->
                val target = loc ?: bestLast
                onResult(target?.let { GeoCatalog.findNearestCity(it.latitude, it.longitude) })
            }
            return
        }
        if (chosenProvider != null) {
            @Suppress("DEPRECATION")
            lm.requestSingleUpdate(
                chosenProvider,
                object : android.location.LocationListener {
                    override fun onLocationChanged(location: android.location.Location) {
                        onResult(GeoCatalog.findNearestCity(location.latitude, location.longitude))
                    }
                    @Deprecated("Deprecated in Java")
                    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
                    override fun onProviderEnabled(provider: String) = Unit
                    override fun onProviderDisabled(provider: String) {
                        onResult(bestLast?.let { GeoCatalog.findNearestCity(it.latitude, it.longitude) })
                    }
                },
                android.os.Looper.getMainLooper()
            )
            return
        }
        onResult(bestLast?.let { GeoCatalog.findNearestCity(it.latitude, it.longitude) })
    }.onFailure {
        onResult(null)
    }
}
