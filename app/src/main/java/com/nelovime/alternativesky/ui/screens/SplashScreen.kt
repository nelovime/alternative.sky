package com.nelovime.alternativesky.ui.screens

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nelovime.alternativesky.data.AppSound
import com.nelovime.alternativesky.data.SoundProfile
import com.nelovime.alternativesky.notifications.SoundManager
import com.nelovime.alternativesky.ui.components.BrandWordmark
import com.nelovime.alternativesky.ui.components.MeloyaviStudioSignature
import com.nelovime.alternativesky.ui.theme.LocalSkyPalette
import kotlinx.coroutines.delay

@Composable
fun AnimatedSplashScreen(
    welcomeSoundEnabled: Boolean,
    soundVolume: Float,
    onFinished: () -> Unit
) {
    val context = LocalContext.current
    val palette = LocalSkyPalette.current

    var stage by remember { mutableIntStateOf(0) }

    val wordmarkAlpha by animateFloatAsState(
        targetValue = if (stage >= 1) 1f else 0f,
        animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
        label = "wordmarkAlpha"
    )
    val wordmarkSlide by animateDpAsState(
        targetValue = if (stage >= 1) 0.dp else 8.dp,
        animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "wordmarkSlide"
    )
    val barWidth by animateDpAsState(
        targetValue = when (stage) {
            0 -> 14.dp
            1 -> 56.dp
            else -> 32.dp
        },
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "barWidth"
    )

    val inf = rememberInfiniteTransition(label = "minimalGlow")
    val glowAlpha by inf.animateFloat(
        initialValue = 0.65f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(750, easing = EaseInOutSine),
            repeatMode = RepeatMode.Reverse
        ),
        label = "glowAlpha"
    )

    LaunchedEffect(Unit) {
        if (welcomeSoundEnabled) {
            SoundManager.playPreview(context, AppSound.WELCOME, SoundProfile.CALM, soundVolume * 0.65f)
        }
        delay(40)
        stage = 1
        delay(560)
        stage = 2
        delay(450)
        onFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        Color(0xFF1A1136),
                        palette.canvas
                    )
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Minimalist sky horizon pill indicator
            Box(
                modifier = Modifier
                    .width(barWidth)
                    .height(4.dp)
                    .graphicsLayer { alpha = glowAlpha }
                    .clip(RoundedCornerShape(999.dp))
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                palette.accentStrong.copy(alpha = 0.6f),
                                palette.accent,
                                palette.glassHighlight.copy(alpha = 0.9f)
                            )
                        )
                    )
            )

            BrandWordmark(
                fontSize = 34.sp,
                showSnowflake = false,
                modifier = Modifier
                    .offset(y = wordmarkSlide)
                    .alpha(wordmarkAlpha)
            )
        }

        MeloyaviStudioSignature(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 28.dp)
                .alpha(wordmarkAlpha),
            logoHeight = 12.dp,
            tintColor = palette.textSecondary.copy(alpha = 0.72f)
        )
    }
}
