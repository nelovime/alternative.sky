package com.nelovime.alternativesky.ui.screens

import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nelovime.alternativesky.data.*
import com.nelovime.alternativesky.notifications.NotificationHelper
import com.nelovime.alternativesky.notifications.SoundManager
import com.nelovime.alternativesky.ui.components.BrandWordmark
import com.nelovime.alternativesky.ui.components.MeloyaviStudioSignature
import com.nelovime.alternativesky.ui.components.SkyGlassCard
import com.nelovime.alternativesky.ui.components.bounceClick
import com.nelovime.alternativesky.ui.theme.LocalSkyPalette
import com.nelovime.alternativesky.ui.theme.MeloyaviSansFont
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsTabScreen(
    settings: SkySettings,
    isCheckingUpdate: Boolean,
    updateStatusNote: String?,
    onCheckForUpdate: () -> Unit,
    onUpdateSettings: ((SkySettings) -> SkySettings) -> Unit,
    onDetectGpsCity: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val palette = LocalSkyPalette.current
    var soundTestExpanded by remember { mutableStateOf(false) }
    var citySearch by remember { mutableStateOf("") }
    val appVersion = remember(context) { AppUpdater.currentVersionName(context) }

    val filteredCities = remember(citySearch) {
        val q = citySearch.trim().lowercase()
        GeoCatalog.cities.filter {
            q.isEmpty() || it.name.lowercase().contains(q) || it.region.lowercase().contains(q)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentAlignment = Alignment.TopCenter
    ) {
                LazyColumn(
                    modifier = Modifier
                        .widthIn(max = 880.dp)
                        .fillMaxSize()
                        .padding(horizontal = 16.dp),
                    contentPadding = PaddingValues(top = 12.dp, bottom = 126.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Настройки",
                    color = palette.textPrimary,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Material You, жидкое стекло, 3D-карта, звук и фон",
                    color = palette.textSecondary,
                    fontSize = 12.sp
                )
            }
        }

        // 1. Material You & 3D Map Visuals
        item {
            SectionTitle("Внешний вид, Material You и 3D")
            Spacer(Modifier.height(6.dp))
            SkyGlassCard(modifier = Modifier.fillMaxWidth(), refract = false) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SettingToggleRow(
                        title = "Тёмная фиолетовая тема",
                        subtitle = "Выключите для светлой сиреневой палитры",
                        checked = settings.darkTheme,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(darkTheme = v) } }
                    )

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        SettingToggleRow(
                            title = "Цвета системы (Material You)",
                            subtitle = "Гармонизирует акценты кнопок и стекла с обоями устройства",
                            checked = settings.useDynamicColors,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(useDynamicColors = v) } }
                        )
                    }

                    SettingToggleRow(
                        title = "Жидкое стекло (линза)",
                        subtitle = "Прозрачное преломление и блик поверх карты и контента",
                        checked = settings.liquidGlassEnabled,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(liquidGlassEnabled = v) } }
                    )

                    SettingToggleRow(
                        title = "Новогоднее оформление",
                        subtitle = "Лёгкий снегопад, тонкий иней на стекле и снежинка у логотипа",
                        checked = settings.newYearModeEnabled,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(newYearModeEnabled = v) } }
                    )

                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Плотность стекла", color = palette.textPrimary, fontSize = 13.sp)
                            Text(
                                text = "${(settings.glassOpacity * 100).roundToInt()}%",
                                color = palette.accent,
                                fontFamily = MeloyaviSansFont,
                                fontSize = 13.sp
                            )
                        }
                        Slider(
                            value = settings.glassOpacity,
                            onValueChange = { v -> onUpdateSettings { it.copy(glassOpacity = v) } },
                            valueRange = 0.20f..0.90f,
                            colors = SliderDefaults.colors(
                                thumbColor = palette.accent,
                                activeTrackColor = palette.accentStrong
                            )
                        )
                    }

                    SettingToggleRow(
                        title = "3D-перспектива карты",
                        subtitle = "Наклон камеры и объёмные 3D-здания в городах",
                        checked = settings.map3dEnabled,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(map3dEnabled = v) } }
                    )
                    SettingToggleRow(
                        title = "Рельеф местности (DEM)",
                        subtitle = "Теневой рельеф гор, возвышенностей и долин",
                        checked = settings.showTerrainRelief,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(showTerrainRelief = v) } }
                    )
                    SettingToggleRow(
                        title = "Круги радиусов на карте",
                        subtitle = "Контуры ближней и дальней зоны",
                        checked = settings.showSafetyCircles,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(showSafetyCircles = v) } }
                    )
                    SettingToggleRow(
                        title = "Дороги, реки и города",
                        subtitle = "Векторная география поверх фиолетовой подложки",
                        checked = settings.showStreetOverlay,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(showStreetOverlay = v) } }
                    )
                    SettingToggleRow(
                        title = "Названия городов на карте",
                        subtitle = "Всегда показывать крупные города поверх 3D-карты",
                        checked = settings.showCityLabels,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(showCityLabels = v) } }
                    )
                    SettingToggleRow(
                        title = "Аэропорты (план «Ковёр»)",
                        subtitle = "Значки аэропортов и статус ограничений",
                        checked = settings.showAirportsOnMap,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(showAirportsOnMap = v) } }
                    )
                    SettingToggleRow(
                        title = "Маршруты и движущиеся БПЛА",
                        subtitle = "Анимация направления движения на карте",
                        checked = settings.showDirectionsOnMap,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(showDirectionsOnMap = v) } }
                    )
                    SettingToggleRow(
                        title = "Оценка вероятности",
                        subtitle = "Показывать расчётный прогноз в сводке и карточках",
                        checked = settings.showForecastInsight,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(showForecastInsight = v) } }
                    )
                    SettingToggleRow(
                        title = "Подробный режим (без сглаживания)",
                        subtitle = "Исходные формулировки, сверка ВРВ/ЛПР/Локатор и метки FPV/МВШ/ПВО",
                        checked = settings.showRawDetails,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(showRawDetails = v) } }
                    )
                    SettingToggleRow(
                        title = "Росавиация и СМИ в сводке",
                        subtitle = "Подтягивать @favt_info, ТАСС, РИА, Интерфакс и Лента.ру (только при открытии)",
                        checked = settings.showExternalSources,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(showExternalSources = v) } }
                    )
                }
            }
        }

        // 2. Sound & Tactility (Material 3 Expressive Segmented Button Row)
        item {
            SectionTitle("Звук и тактильность")
            Spacer(Modifier.height(6.dp))
            SkyGlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .animateContentSize(spring(dampingRatio = Spring.DampingRatioMediumBouncy)),
                refract = false
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        SoundProfile.entries.forEachIndexed { index, profile ->
                            SegmentedButton(
                                selected = settings.soundProfile == profile,
                                onClick = { onUpdateSettings { it.copy(soundProfile = profile) } },
                                shape = SegmentedButtonDefaults.itemShape(index, SoundProfile.entries.size),
                                colors = SegmentedButtonDefaults.colors(
                                    activeContainerColor = palette.accent.copy(alpha = 0.25f),
                                    activeContentColor = palette.textPrimary,
                                    inactiveContainerColor = palette.canvasSecondary.copy(alpha = 0.45f),
                                    inactiveContentColor = palette.textSecondary,
                                    activeBorderColor = palette.accent,
                                    inactiveBorderColor = palette.glassBorder.copy(alpha = 0.2f)
                                )
                            ) {
                                Text(profile.title, fontSize = 12.sp, maxLines = 1)
                            }
                        }
                    }

                    Text(
                        text = settings.soundProfile.subtitle,
                        color = palette.textSecondary,
                        fontSize = 12.sp
                    )

                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Громкость предпрослушивания", color = palette.textPrimary, fontSize = 13.sp)
                            Text(
                                text = "${(settings.soundVolume * 100).roundToInt()}%",
                                color = palette.accent,
                                fontFamily = MeloyaviSansFont,
                                fontSize = 13.sp
                            )
                        }
                        Slider(
                            value = settings.soundVolume,
                            onValueChange = { v -> onUpdateSettings { it.copy(soundVolume = v) } },
                            colors = SliderDefaults.colors(
                                thumbColor = palette.accent,
                                activeTrackColor = palette.accentStrong
                            )
                        )
                        Text(
                            text = "Влияет на прослушивание и приветствие; громкость push-уведомлений регулируется в настройках Android.",
                            color = palette.textMuted,
                            fontSize = 11.sp
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(palette.canvasSecondary.copy(alpha = 0.52f))
                            .bounceClick {
                                NotificationHelper.openChannelSettings(context, settings, AppSound.UAV)
                            }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.Tune, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
                            Text(
                                text = "Системные настройки канала уведомлений",
                                color = palette.textPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = null,
                            tint = palette.textMuted,
                            modifier = Modifier.size(16.dp)
                        )
                    }

                    SettingToggleRow(
                        title = "Вибрация при уведомлении",
                        subtitle = "Тактильный отклик вместе со звуком",
                        checked = settings.vibrationEnabled,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(vibrationEnabled = v) } }
                    )

                    SettingToggleRow(
                        title = "Звук при запуске",
                        subtitle = "Короткий приветственный сигнал на стартовом экране",
                        checked = settings.welcomeSoundEnabled,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(welcomeSoundEnabled = v) } }
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(palette.accent.copy(alpha = 0.14f))
                            .bounceClick { soundTestExpanded = !soundTestExpanded }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.Headphones, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
                            Text(
                                text = "Прослушать сигналы",
                                color = palette.accent,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        Icon(
                            imageVector = if (soundTestExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            tint = palette.accent
                        )
                    }

                    AnimatedVisibility(visible = soundTestExpanded) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            AppSound.entries.forEach { sound ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(palette.canvasSecondary.copy(alpha = 0.5f))
                                        .bounceClick {
                                            SoundManager.playPreview(
                                                context,
                                                sound,
                                                settings.soundProfile,
                                                settings.soundVolume
                                            )
                                        }
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(sound.title, color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                        Text(sound.description, color = palette.textMuted, fontSize = 11.sp)
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(CircleShape)
                                            .background(palette.accent.copy(alpha = 0.2f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            Icons.Rounded.PlayArrow,
                                            contentDescription = "Воспроизвести",
                                            tint = palette.accent,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. Quiet Hours
        item {
            SectionTitle("Тихие часы (ночной режим)")
            Spacer(Modifier.height(6.dp))
            SkyGlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .animateContentSize(),
                refract = false
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SettingToggleRow(
                        title = "Включить тихие часы",
                        subtitle = "Ночью отключаем обычные звуки и не будим",
                        checked = settings.quietHoursEnabled,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(quietHoursEnabled = v) } }
                    )

                    if (settings.quietHoursEnabled) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            HourStepperTile(
                                label = "Начало",
                                hour = settings.quietStartHour,
                                onMinus = {
                                    onUpdateSettings { it.copy(quietStartHour = (it.quietStartHour + 23) % 24) }
                                },
                                onPlus = {
                                    onUpdateSettings { it.copy(quietStartHour = (it.quietStartHour + 1) % 24) }
                                },
                                modifier = Modifier.weight(1f)
                            )
                            HourStepperTile(
                                label = "Конец",
                                hour = settings.quietEndHour,
                                onMinus = {
                                    onUpdateSettings { it.copy(quietEndHour = (it.quietEndHour + 23) % 24) }
                                },
                                onPlus = {
                                    onUpdateSettings { it.copy(quietEndHour = (it.quietEndHour + 1) % 24) }
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }

                        SettingToggleRow(
                            title = "Пропускать критические ночью",
                            subtitle = "Ближняя зона (< ${settings.closeRadiusKm} км) придёт в шторку без звука",
                            checked = settings.quietAllowCritical,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(quietAllowCritical = v) } }
                        )
                    }
                }
            }
        }

        // 4. Safety Radii & Background Polling
        item {
            SectionTitle("Радиусы и фоновый опрос")
            Spacer(Modifier.height(6.dp))
            SkyGlassCard(modifier = Modifier.fillMaxWidth(), refract = false) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Ближняя зона", color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            Text(
                                text = "${settings.closeRadiusKm} км",
                                color = palette.accent,
                                fontFamily = MeloyaviSansFont,
                                fontSize = 14.sp
                            )
                        }
                        Slider(
                            value = settings.closeRadiusKm.toFloat(),
                            onValueChange = { v ->
                                val rounded = ((v / 10f).roundToInt() * 10).coerceIn(50, 300)
                                onUpdateSettings { it.copy(closeRadiusKm = rounded) }
                            },
                            valueRange = 50f..300f,
                            colors = SliderDefaults.colors(
                                thumbColor = palette.accent,
                                activeTrackColor = palette.accentStrong
                            )
                        )
                    }

                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Дальний радиус и фильтр", color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            Text(
                                text = "${settings.farRadiusKm} км",
                                color = palette.accent,
                                fontFamily = MeloyaviSansFont,
                                fontSize = 14.sp
                            )
                        }
                        Slider(
                            value = settings.farRadiusKm.toFloat(),
                            onValueChange = { v ->
                                val rounded = ((v / 50f).roundToInt() * 50).coerceIn(300, 1500)
                                onUpdateSettings { it.copy(farRadiusKm = rounded) }
                            },
                            valueRange = 300f..1500f,
                            colors = SliderDefaults.colors(
                                thumbColor = palette.accent,
                                activeTrackColor = palette.accentStrong
                            )
                        )
                    }

                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        PollingMode.entries.forEachIndexed { index, mode ->
                            SegmentedButton(
                                selected = settings.pollingMode == mode,
                                onClick = { onUpdateSettings { it.copy(pollingMode = mode) } },
                                shape = SegmentedButtonDefaults.itemShape(index, PollingMode.entries.size),
                                colors = SegmentedButtonDefaults.colors(
                                    activeContainerColor = palette.accent.copy(alpha = 0.25f),
                                    activeContentColor = palette.textPrimary,
                                    inactiveContainerColor = palette.canvasSecondary.copy(alpha = 0.45f),
                                    inactiveContentColor = palette.textSecondary,
                                    activeBorderColor = palette.accent,
                                    inactiveBorderColor = palette.glassBorder.copy(alpha = 0.2f)
                                )
                            ) {
                                Text(
                                    text = when (mode) {
                                        PollingMode.ADAPTIVE -> "Умный"
                                        PollingMode.BALANCED -> "15 мин"
                                        PollingMode.ECO -> "Эко"
                                    },
                                    fontSize = 12.sp,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    Text(
                        text = "${settings.pollingMode.title}: ${settings.pollingMode.subtitle}",
                        color = palette.textSecondary,
                        fontSize = 12.sp
                    )
                }
            }
        }

        // 4b. Whitelist Mode Settings (работа без VPN)
        item {
            SectionTitle("Режим «Белые списки» (без VPN)")
            Spacer(Modifier.height(6.dp))
            SkyGlassCard(modifier = Modifier.fillMaxWidth(), refract = false) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Приложение работает без VPN. Если мобильный интернет ограничен до российских сервисов, карта автоматически убирает зарубежные тайлы и переходит на доступные данные и кэш.",
                        color = palette.textSecondary,
                        fontSize = 12.sp,
                        lineHeight = 17.sp
                    )
                    SettingToggleRow(
                        title = "Автоопределение белых списков",
                        subtitle = "Автоматически переключаться при недоступности внешних сайтов",
                        checked = settings.autoWhitelistMode,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(autoWhitelistMode = v) } }
                    )
                    SettingToggleRow(
                        title = "Уведомлять о подозрении на белые списки",
                        subtitle = "Разовое предупреждение при ограничении сети",
                        checked = settings.notifyWhitelistMode,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(notifyWhitelistMode = v) } }
                    )
                    SettingToggleRow(
                        title = "Принудительный режим «Белые списки»",
                        subtitle = "Всегда использовать российскую подложку карты",
                        checked = settings.forceWhitelistMode,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(forceWhitelistMode = v) } }
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Резервное HTTPS-зеркало (необязательно)",
                            color = palette.textPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                        OutlinedTextField(
                            value = settings.customMirrorUrl,
                            onValueChange = { url -> onUpdateSettings { it.copy(customMirrorUrl = url.trim()) } },
                            placeholder = {
                                Text("https://.../api/state", color = palette.textMuted, fontSize = 12.sp)
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = palette.accent,
                                unfocusedBorderColor = palette.glassBorder.copy(alpha = 0.22f),
                                focusedContainerColor = palette.canvasSecondary.copy(alpha = 0.45f),
                                unfocusedContainerColor = palette.canvasSecondary.copy(alpha = 0.35f),
                                focusedTextColor = palette.textPrimary,
                                unfocusedTextColor = palette.textPrimary
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            text = "Если основной сервер недоступен, приложение автоматически обратится к этому зеркалу (в формате JSON radar-map.ru/api/state — например, зеркало в РФ-облаке или ретранслятор бота).",
                            color = palette.textMuted,
                            fontSize = 11.sp,
                            lineHeight = 15.sp
                        )
                    }
                }
            }
        }

        // 5. Base City Picker
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SectionTitle("Базовый город: ${settings.homeCityName}")
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.accent.copy(alpha = 0.16f))
                            .bounceClick(onClick = onDetectGpsCity)
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Rounded.MyLocation, contentDescription = null, tint = palette.accent, modifier = Modifier.size(14.dp))
                            Text("По GPS", color = palette.accent, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }

                OutlinedTextField(
                    value = citySearch,
                    onValueChange = { citySearch = it },
                    placeholder = {
                        Text("Найти город...", color = palette.textMuted, fontSize = 13.sp)
                    },
                    leadingIcon = {
                        Icon(Icons.Rounded.LocationCity, contentDescription = null, tint = palette.textMuted)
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
            }
        }

        items(filteredCities, key = { "${it.name}_${it.region}" }) { city ->
            val selected = city.name == settings.homeCityName
            SkyGlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .animateItem(),
                shape = RoundedCornerShape(16.dp),
                refract = false,
                borderColor = if (selected) palette.accent else null,
                onClick = {
                    onUpdateSettings {
                        it.copy(
                            homeCityName = city.name,
                            homeLat = city.lat,
                            homeLon = city.lon,
                            watchedRegions = it.watchedRegions + city.region
                        )
                    }
                }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = city.name,
                            color = if (selected) palette.accent else palette.textPrimary,
                            fontSize = 15.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                        )
                        Text(
                            text = city.region,
                            color = palette.textMuted,
                            fontSize = 11.sp
                        )
                    }
                    if (selected) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Rounded.Check, contentDescription = null, tint = palette.accent, modifier = Modifier.size(16.dp))
                            Text(
                                text = "Активный",
                                color = palette.accent,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }

        // 6. Updates via GitHub Releases
        item {
            SectionTitle("Обновления и версия")
            Spacer(Modifier.height(6.dp))
            SkyGlassCard(modifier = Modifier.fillMaxWidth(), refract = false) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Версия v$appVersion",
                                color = palette.textPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Автопроверка релизов на GitHub (${AppUpdater.GITHUB_OWNER}/${AppUpdater.GITHUB_REPO})",
                                color = palette.textSecondary,
                                fontSize = 12.sp
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(palette.accent.copy(alpha = 0.20f))
                                .bounceClick(enabled = !isCheckingUpdate, onClick = onCheckForUpdate)
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = if (isCheckingUpdate) "Проверяем..." else "Проверить",
                                color = palette.accent,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    if (!updateStatusNote.isNullOrBlank()) {
                        Text(
                            text = updateStatusNote,
                            color = palette.accent,
                            fontSize = 12.sp
                        )
                    }
                }
            }
        }

        // 7. Studio Footer Lockup
        item {
            SkyGlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                shape = RoundedCornerShape(20.dp),
                refract = false
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 18.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BrandWordmark(fontSize = 17.sp)
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 14.dp)
                            .width(1.dp)
                            .height(20.dp)
                            .background(palette.glassBorder.copy(alpha = 0.25f))
                    )
                    MeloyaviStudioSignature(
                        logoHeight = 11.dp,
                        tintColor = if (palette.isDark) Color.White else palette.textPrimary
                    )
                }
            }
        }
                }
            }
}

@Composable
private fun SectionTitle(text: String) {
    val palette = LocalSkyPalette.current
    Text(
        text = text,
        color = palette.textSecondary,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold
    )
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val palette = LocalSkyPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(title, color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = palette.textSecondary, fontSize = 12.sp)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            thumbContent = {
                Icon(
                    imageVector = if (checked) Icons.Rounded.Check else Icons.Rounded.Close,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp)
                )
            },
            colors = SwitchDefaults.colors(
                checkedThumbColor = palette.accentStrong,
                checkedTrackColor = palette.accent.copy(alpha = 0.35f),
                checkedIconColor = Color.White,
                uncheckedThumbColor = palette.textSecondary,
                uncheckedTrackColor = palette.canvasSecondary,
                uncheckedIconColor = palette.canvas
            )
        )
    }
}

@Composable
private fun HourStepperTile(
    label: String,
    hour: Int,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalSkyPalette.current
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(palette.canvasSecondary.copy(alpha = 0.55f))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            Text(label, color = palette.textMuted, fontSize = 11.sp)
            Text(
                text = String.format("%02d:00", hour),
                color = palette.textPrimary,
                fontFamily = MeloyaviSansFont,
                fontSize = 16.sp
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(palette.accent.copy(alpha = 0.16f))
                    .bounceClick(onClick = onMinus),
                contentAlignment = Alignment.Center
            ) {
                Text("-", color = palette.accent, fontWeight = FontWeight.Bold)
            }
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(palette.accent.copy(alpha = 0.16f))
                    .bounceClick(onClick = onPlus),
                contentAlignment = Alignment.Center
            ) {
                Text("+", color = palette.accent, fontWeight = FontWeight.Bold)
            }
        }
    }
}
