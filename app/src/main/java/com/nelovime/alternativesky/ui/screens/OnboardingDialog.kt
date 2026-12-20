package com.nelovime.alternativesky.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.nelovime.alternativesky.data.SkySettings
import com.nelovime.alternativesky.ui.components.BrandWordmark
import com.nelovime.alternativesky.ui.components.SkyGlassCard
import com.nelovime.alternativesky.ui.theme.LocalSkyPalette

@Composable
fun OnboardingDialog(
    settings: SkySettings,
    hasNotificationPermission: Boolean,
    isBatteryUnrestricted: Boolean,
    onRequestNotifications: () -> Unit,
    onRequestBattery: () -> Unit,
    onDetectGpsCity: () -> Unit,
    onComplete: () -> Unit
) {
    val palette = LocalSkyPalette.current

    Dialog(
        onDismissRequest = onComplete,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        SkyGlassCard(
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            shape = RoundedCornerShape(28.dp),
            refract = false,
            alphaBoost = 0.14f
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                BrandWordmark(fontSize = 24.sp)
                Text(
                    text = "Быстрая настройка мониторинга. Уведомления приходят по важным изменениям, без постоянного значка в шторке.",
                    color = palette.textSecondary,
                    fontSize = 13.sp,
                    lineHeight = 19.sp
                )

                SetupStepCard(
                    icon = Icons.Rounded.NotificationsActive,
                    title = "1. Разрешить уведомления",
                    description = "Чтобы вовремя присылать оповещения по выбранным регионам.",
                    done = hasNotificationPermission,
                    actionLabel = if (hasNotificationPermission) "Разрешено" else "Разрешить",
                    onAction = onRequestNotifications
                )

                SetupStepCard(
                    icon = Icons.Rounded.BatteryChargingFull,
                    title = "2. Фоновая работа",
                    description = "Адаптивная проверка в фоне без постоянного значка в шторке.",
                    done = isBatteryUnrestricted,
                    actionLabel = if (isBatteryUnrestricted) "Настроено" else "Настроить",
                    onAction = onRequestBattery
                )

                SetupStepCard(
                    icon = Icons.Rounded.LocationOn,
                    title = "3. Ваш город: ${settings.homeCityName}",
                    description = "От него считаются расстояния, круги безопасности и подлётное время. Можно выбрать сейчас по GPS или позже в настройках.",
                    done = settings.homeCityName != "Пермь",
                    actionLabel = "Определить по GPS",
                    onAction = onDetectGpsCity
                )

                Button(
                    onClick = onComplete,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.accentStrong,
                        contentColor = Color.White
                    )
                ) {
                    Text(
                        text = "Перейти к карте",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun SetupStepCard(
    icon: ImageVector,
    title: String,
    description: String,
    done: Boolean,
    actionLabel: String,
    onAction: () -> Unit
) {
    val palette = LocalSkyPalette.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(palette.canvasSecondary.copy(alpha = 0.65f))
            .border(
                1.dp,
                palette.glassBorder.copy(alpha = if (done) 0.35f else 0.16f),
                RoundedCornerShape(18.dp)
            )
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = if (done) Icons.Rounded.CheckCircle else icon,
                contentDescription = null,
                tint = if (done) palette.accent else palette.textSecondary,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = title,
                color = palette.textPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
        Text(
            text = description,
            color = palette.textSecondary,
            fontSize = 12.sp,
            lineHeight = 17.sp
        )
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .background(palette.accent.copy(alpha = 0.18f))
                .clickable(onClick = onAction)
                .padding(horizontal = 12.dp, vertical = 7.dp)
        ) {
            Text(
                text = actionLabel,
                color = palette.accent,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}
