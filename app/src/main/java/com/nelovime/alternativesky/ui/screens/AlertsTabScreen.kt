package com.nelovime.alternativesky.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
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
import com.nelovime.alternativesky.ui.components.SkyGlassCard
import com.nelovime.alternativesky.ui.components.StatusPill
import com.nelovime.alternativesky.ui.components.bounceClick
import com.nelovime.alternativesky.ui.theme.LocalSkyPalette

@Composable
fun AlertsTabScreen(
    snapshot: RadarStateSnapshot,
    settings: SkySettings,
    hasNotificationPermission: Boolean,
    isBatteryUnrestricted: Boolean,
    onRequestNotificationPermission: () -> Unit,
    onRequestBatteryOptimization: () -> Unit,
    onUpdateSettings: ((SkySettings) -> SkySettings) -> Unit,
    onOpenSettingsTab: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val palette = LocalSkyPalette.current
    val allRegions = remember(context) { RadarRepository.getAvailableRegions(context) }
    var regionQuery by remember { mutableStateOf("") }

    val filteredRegions = remember(allRegions, regionQuery, settings.watchedRegions) {
        val q = regionQuery.trim().lowercase()
        allRegions
            .filter { q.isEmpty() || it.lowercase().contains(q) }
            .sortedWith(
                compareByDescending<String> { it in settings.watchedRegions }
                    .thenBy { GeoCatalog.popularRegions.indexOf(it).let { idx -> if (idx == -1) 999 else idx } }
                    .thenBy { it }
            )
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
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Сигналы и регионы",
                    color = palette.textPrimary,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Выбор категорий и регионов для push-уведомлений",
                    color = palette.textSecondary,
                    fontSize = 12.sp
                )
            }
        }

        if (!hasNotificationPermission || !isBatteryUnrestricted) {
            item {
                SkyGlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    refract = false,
                    borderColor = palette.accent.copy(alpha = 0.45f)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Для стабильной доставки в фоне",
                            color = palette.textPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (!hasNotificationPermission) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Разрешение на уведомления",
                                    color = palette.textSecondary,
                                    fontSize = 12.sp,
                                    modifier = Modifier.weight(1f)
                                )
                                SmallActionChip("Разрешить", onRequestNotificationPermission)
                            }
                        }
                        if (!isBatteryUnrestricted) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Питание «Без ограничений» для фоновой работы",
                                    color = palette.textSecondary,
                                    fontSize = 12.sp,
                                    modifier = Modifier.weight(1f)
                                )
                                SmallActionChip("Настроить", onRequestBatteryOptimization)
                            }
                        }
                    }
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = {
                        if (!hasNotificationPermission) {
                            onRequestNotificationPermission()
                        } else {
                            NotificationHelper.showCalmNotification(
                                context = context,
                                settings = settings,
                                sound = AppSound.ATTENTION,
                                title = "Проверка · ${settings.homeCityName}",
                                body = "Так приходит уведомление от alternative.sky — кратко, понятно и без лишнего шума.",
                                notificationId = 9901,
                                isCriticalOrClose = false
                            )
                            SoundManager.playPreview(
                                context,
                                AppSound.ATTENTION,
                                settings.soundProfile,
                                settings.soundVolume
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.accentStrong,
                        contentColor = Color.White
                    )
                ) {
                    Icon(
                        imageVector = Icons.Rounded.NotificationsActive,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Тест уведомления",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                SkyGlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    refract = false,
                    onClick = onOpenSettingsTab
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
                                text = "Звуковой профиль",
                                color = palette.textPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "${settings.soundProfile.title} · тест ${(settings.soundVolume * 100).toInt()}% (push — системная)",
                                color = palette.textSecondary,
                                fontSize = 12.sp
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Изменить",
                                color = palette.accent,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Icon(
                                imageVector = Icons.Rounded.ChevronRight,
                                contentDescription = null,
                                tint = palette.accent,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }

        item {
            Text(
                text = "Категории оповещений",
                color = palette.textSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        item {
            SkyGlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                refract = false
            ) {
                Column(modifier = Modifier.padding(vertical = 4.dp)) {
                    AlertSwitchRow(
                        title = "Опасность БПЛА",
                        subtitle = "Уведомления о дронах по выбранным регионам",
                        checked = settings.notifyDroneDanger,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(notifyDroneDanger = v) } }
                    )
                    GlassDivider()
                    AlertSwitchRow(
                        title = "Режим «Внимание»",
                        subtitle = "Предварительные предупреждения и жёлтый статус",
                        checked = settings.notifyAttention,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(notifyAttention = v) } }
                    )
                    GlassDivider()
                    AlertSwitchRow(
                        title = "Критические угрозы",
                        subtitle = "Ракетная опасность и работа ПВО",
                        checked = settings.notifyCritical,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(notifyCritical = v) } }
                    )
                    GlassDivider()
                    AlertSwitchRow(
                        title = "Ближняя зона (< ${settings.closeRadiusKm} км)",
                        subtitle = "При активности рядом с городом ${settings.homeCityName}",
                        checked = settings.notifyCloseProximity,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(notifyCloseProximity = v) } }
                    )
                    GlassDivider()
                    AlertSwitchRow(
                        title = "План «Ковёр» (аэропорты)",
                        subtitle = "Ограничения в аэропортах в радиусе ${settings.farRadiusKm} км",
                        checked = settings.notifyAirports,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(notifyAirports = v) } }
                    )
                    GlassDivider()
                    AlertSwitchRow(
                        title = "Отбой опасности",
                        subtitle = "Сообщение, когда ограничения сняты",
                        checked = settings.notifyAllClear,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(notifyAllClear = v) } }
                    )
                    GlassDivider()
                    AlertSwitchRow(
                        title = "Подозрение на «белые списки»",
                        subtitle = "Предупреждать при блокировке внешних сайтов",
                        checked = settings.notifyWhitelistMode,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(notifyWhitelistMode = v) } }
                    )
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Отслеживаемые регионы (${settings.watchedRegions.size})",
                        color = palette.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SmallActionChip("Рядом ≤ ${settings.farRadiusKm} км") {
                            val nearby = allRegions.filter { region ->
                                val c = GeoCatalog.regionCentroids[region] ?: return@filter false
                                GeoCatalog.haversineKm(settings.homeLat, settings.homeLon, c.first, c.second) <= settings.farRadiusKm
                            }.toSet()
                            onUpdateSettings { it.copy(watchedRegions = it.watchedRegions + nearby) }
                        }
                        SmallActionChip("Сбросить") {
                            onUpdateSettings { it.copy(watchedRegions = emptySet()) }
                        }
                    }
                }

                OutlinedTextField(
                    value = regionQuery,
                    onValueChange = { regionQuery = it },
                    placeholder = {
                        Text("Поиск региона...", color = palette.textMuted, fontSize = 13.sp)
                    },
                    leadingIcon = {
                        Icon(Icons.Rounded.Search, contentDescription = null, tint = palette.textMuted)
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

        items(filteredRegions, key = { it }) { region ->
            val checked = region in settings.watchedRegions
            val regionAlert = snapshot.regions[region]
            val centroid = GeoCatalog.regionCentroids[region]
            val dist = regionAlert?.distanceKm?.takeIf { it > 0 }
                ?: centroid?.let { GeoCatalog.haversineKm(settings.homeLat, settings.homeLon, it.first, it.second) }

            SkyGlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .animateItem(),
                shape = RoundedCornerShape(16.dp),
                refract = false,
                borderColor = if (checked) palette.accent.copy(alpha = 0.42f) else null,
                onClick = {
                    onUpdateSettings { s ->
                        val next = if (checked) s.watchedRegions - region else s.watchedRegions + region
                        s.copy(watchedRegions = next)
                    }
                }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = region,
                            color = palette.textPrimary,
                            fontSize = 14.sp,
                            fontWeight = if (checked) FontWeight.SemiBold else FontWeight.Normal
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (dist != null) {
                                Text(
                                    text = "$dist км от вас",
                                    color = palette.textMuted,
                                    fontSize = 11.sp
                                )
                            }
                            if (regionAlert != null && (regionAlert.level.isThreat || regionAlert.hasCarpet)) {
                                StatusPill(
                                    level = regionAlert.level,
                                    customLabel = regionAlert.combinedStatusLabel()
                                )
                            }
                        }
                    }

                    Checkbox(
                        checked = checked,
                        onCheckedChange = { isChecked ->
                            onUpdateSettings { s ->
                                val next = if (isChecked) s.watchedRegions + region else s.watchedRegions - region
                                s.copy(watchedRegions = next)
                            }
                        },
                        colors = CheckboxDefaults.colors(
                            checkedColor = palette.accentStrong,
                            uncheckedColor = palette.textMuted,
                            checkmarkColor = Color.White
                        )
                    )
                }
            }
        }
    }
    }
}

@Composable
private fun AlertSwitchRow(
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
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                color = palette.textPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = subtitle,
                color = palette.textSecondary,
                fontSize = 12.sp
            )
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
fun GlassDivider() {
    val palette = LocalSkyPalette.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .height(1.dp)
            .background(palette.glassBorder.copy(alpha = 0.12f))
    )
}

@Composable
private fun SmallActionChip(text: String, onClick: () -> Unit) {
    val palette = LocalSkyPalette.current
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(palette.accent.copy(alpha = 0.18f))
            .border(1.dp, palette.accent.copy(alpha = 0.32f), RoundedCornerShape(10.dp))
            .bounceClick(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Text(
            text = text,
            color = palette.accent,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium
        )
    }
}
