package com.nelovime.alternativesky.ui.components

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Newspaper
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import com.nelovime.alternativesky.R
import com.nelovime.alternativesky.data.AlertLevel
import com.nelovime.alternativesky.ui.theme.LocalGlassOpacity
import com.nelovime.alternativesky.ui.theme.LocalLiquidGlassEnabled
import com.nelovime.alternativesky.ui.theme.LocalNeonAccentsEnabled
import com.nelovime.alternativesky.ui.theme.LocalNewYearMode
import com.nelovime.alternativesky.ui.theme.LocalSkyBackdrop
import com.nelovime.alternativesky.ui.theme.LocalSkyPalette
import com.nelovime.alternativesky.ui.theme.MeloyaviSansFont
import com.nelovime.alternativesky.ui.theme.SkyPalette
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

fun SkyPalette.colorForLevel(level: AlertLevel): Color = when (level) {
    AlertLevel.CALM -> statusCalm
    AlertLevel.ALL_CLEAR -> statusAllClear
    AlertLevel.AIRPORT_CARPET -> statusAirport
    AlertLevel.ATTENTION -> statusAttention
    AlertLevel.UAV_DANGER -> statusUav
    AlertLevel.CRITICAL -> statusCritical
}

/**
 * Smooth top/bottom fade mask so scrollable cards inside glass sheets fade organically
 * instead of clipping text sharply at the container edge.
 */
fun Modifier.verticalFadeEdge(
    topFadeFraction: Float = 0.04f,
    bottomFadeFraction: Float = 0.14f
): Modifier = this
    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
    .drawWithContent {
        drawContent()
        drawRect(
            brush = Brush.verticalGradient(
                0f to Color.Transparent,
                topFadeFraction to Color.Black,
                (1f - bottomFadeFraction) to Color.Black,
                1f to Color.Transparent
            ),
            blendMode = BlendMode.DstIn
        )
    }

@Composable
fun Modifier.bounceClick(
    enabled: Boolean = true,
    scaleDown: Float = 0.96f,
    onClick: () -> Unit
): Modifier {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) scaleDown else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "bounceScale"
    )
    return this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clickable(
            enabled = enabled,
            interactionSource = interactionSource,
            indication = null,
            onClick = onClick
        )
}

@Composable
fun VioletAmbientBackground(modifier: Modifier = Modifier) {
    val palette = LocalSkyPalette.current
    // Static cached radial glow layers prevent 120Hz layerBackdrop invalidation and GPU blur storms.
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(palette.canvas)
            .drawWithCache {
                val w = size.width
                val h = size.height
                val r1 = maxOf(w, h) * 0.72f
                val r2 = maxOf(w, h) * 0.78f
                val r3 = maxOf(w, h) * 0.56f
                val brush1 = Brush.radialGradient(
                    colors = listOf(
                        palette.accentStrong.copy(alpha = if (palette.isDark) 0.28f else 0.17f),
                        Color.Transparent
                    ),
                    center = androidx.compose.ui.geometry.Offset(w * 0.24f, h * 0.18f),
                    radius = r1
                )
                val brush2 = Brush.radialGradient(
                    colors = listOf(
                        palette.accent.copy(alpha = if (palette.isDark) 0.20f else 0.13f),
                        Color.Transparent
                    ),
                    center = androidx.compose.ui.geometry.Offset(w * 0.80f, h * 0.62f),
                    radius = r2
                )
                val brush3 = Brush.radialGradient(
                    colors = listOf(
                        palette.glassHighlight.copy(alpha = if (palette.isDark) 0.10f else 0.14f),
                        Color.Transparent
                    ),
                    center = androidx.compose.ui.geometry.Offset(w * 0.52f, h * 0.92f),
                    radius = r3
                )
                onDrawBehind {
                    drawRect(brush = brush1)
                    drawRect(brush = brush2)
                    drawRect(brush = brush3)
                }
            }
    )
}

@Composable
fun SkyGlassCard(
    modifier: Modifier = Modifier,
    shape: CornerBasedShape = RoundedCornerShape(24.dp),
    alphaBoost: Float = 0f,
    blurBoostDp: Float = 0f,
    borderColor: Color? = null,
    refract: Boolean = true,
    frostEdge: Boolean = false,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val palette = LocalSkyPalette.current
    val backdrop = LocalSkyBackdrop.current
    val liquidEnabled = LocalLiquidGlassEnabled.current
    val newYearMode = LocalNewYearMode.current
    val density = LocalDensity.current

    val baseAlpha = (LocalGlassOpacity.current + alphaBoost).coerceIn(0.20f, 0.90f)
    val t = ((baseAlpha - 0.20f) / 0.70f).coerceIn(0f, 1f)
    // Apple Liquid Glass recipe: crystal-clear low tint + gentle blur so refracted map/content stays sharp
    val surfaceTint = if (backdrop != null && liquidEnabled) {
        if (palette.isDark) {
            palette.glassSurface.copy(alpha = (0.08f + t * 0.16f).coerceIn(0.08f, 0.25f))
        } else {
            Color.White.copy(alpha = (0.14f + t * 0.24f).coerceIn(0.14f, 0.38f))
        }
    } else {
        if (palette.isDark) {
            palette.glassSurface.copy(alpha = (0.50f + t * 0.30f).coerceIn(0.50f, 0.80f))
        } else {
            palette.glassSurface.copy(alpha = (0.64f + t * 0.22f).coerceIn(0.64f, 0.86f))
        }
    }

    val specularTop = palette.glassHighlight.copy(alpha = if (palette.isDark) 0.22f else 0.65f)
    val rimEdgeColor = borderColor ?: palette.glassBorder
    val borderBrush = if (newYearMode && frostEdge) {
        Brush.linearGradient(
            colors = listOf(
                Color(0xFFF4F8FF).copy(alpha = if (palette.isDark) 0.72f else 0.95f),
                Color(0xFFD8E7FF).copy(alpha = if (palette.isDark) 0.42f else 0.65f),
                rimEdgeColor.copy(alpha = if (borderColor != null) 0.55f else 0.18f),
                Color(0xFFE9E2FF).copy(alpha = if (palette.isDark) 0.30f else 0.48f)
            )
        )
    } else {
        Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = if (palette.isDark) 0.52f else 0.88f),
                rimEdgeColor.copy(alpha = if (borderColor != null) 0.58f else 0.14f),
                palette.glassHighlight.copy(alpha = if (palette.isDark) 0.22f else 0.46f)
            )
        )
    }

    val clickMod = if (onClick != null) {
        modifier.bounceClick(onClick = onClick)
    } else {
        modifier
    }

    val drawFrostOverlay: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit = {
        if (newYearMode && frostEdge) {
            val frostH = size.height.coerceAtMost(22f)
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFFF2F7FF).copy(alpha = if (palette.isDark) 0.24f else 0.50f),
                        Color(0xFFCFE0FF).copy(alpha = if (palette.isDark) 0.08f else 0.18f),
                        Color.Transparent
                    ),
                    startY = 0f,
                    endY = frostH * 1.6f
                )
            )
        }
    }

    val glassMod = if (backdrop != null && liquidEnabled) {
        // Gentle blur (1.6–4.6 dp + optional boost) preserves optical clarity while keeping text legible
        val blurPx = with(density) { (1.6f + t * 3.0f + blurBoostDp).coerceAtLeast(1.2f).dp.toPx() }
        val refHeightPx = with(density) { 16.dp.toPx() }
        val refAmountPx = with(density) { 28.dp.toPx() }
        val borderWidth = if (newYearMode && frostEdge) 1.dp else 0.75.dp
        clickMod
            .drawBackdrop(
                backdrop = backdrop,
                shape = { shape },
                effects = {
                    vibrancy()
                    if (blurPx > 0.5f) blur(radius = blurPx)
                    if (refract) {
                        lens(
                            refractionHeight = refHeightPx,
                            refractionAmount = refAmountPx,
                            depthEffect = true,
                            chromaticAberration = true
                        )
                    }
                },
                highlight = {
                    Highlight.Default.copy(
                        width = 1.dp,
                        blurRadius = 0.6.dp,
                        alpha = if (palette.isDark) 0.78f else 0.92f
                    )
                },
                shadow = {
                    Shadow.Default.copy(
                        radius = 18.dp,
                        alpha = if (palette.isDark) 0.34f else 0.16f
                    )
                },
                innerShadow = {
                    InnerShadow.Default.copy(
                        radius = 8.dp,
                        alpha = if (palette.isDark) 0.28f else 0.14f
                    )
                },
                onDrawSurface = {
                    drawRect(surfaceTint)
                    // Subtle glossy curved upper reflection + diagonal specular glint
                    drawRect(
                        Brush.verticalGradient(
                            colors = listOf(
                                specularTop.copy(alpha = if (palette.isDark) 0.14f else 0.34f),
                                Color.Transparent
                            ),
                            startY = 0f,
                            endY = size.height * 0.45f
                        )
                    )
                    drawFrostOverlay()
                }
            )
            .border(width = borderWidth, brush = borderBrush, shape = shape)
    } else {
        val borderWidth = if (newYearMode && frostEdge) 1.dp else 0.8.dp
        clickMod
            .clip(shape)
            .background(surfaceTint)
            .drawWithContent {
                drawContent()
                drawFrostOverlay()
            }
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        specularTop.copy(alpha = if (palette.isDark) 0.10f else 0.32f),
                        Color.Transparent
                    )
                )
            )
            .border(width = borderWidth, brush = borderBrush, shape = shape)
    }

    Box(modifier = glassMod) {
        Column(content = content)
    }
}

@Composable
fun AnimatedIntCounter(
    value: Int,
    color: Color,
    fontSize: TextUnit = 15.sp,
    suffix: String = ""
) {
    AnimatedContent(
        targetState = value,
        transitionSpec = {
            (slideInVertically { -it / 2 } + fadeIn(tween(220)))
                .togetherWith(slideOutVertically { it / 2 } + fadeOut(tween(180)))
        },
        label = "counterAnim"
    ) { target ->
        Text(
            text = "$target$suffix",
            color = color,
            fontFamily = MeloyaviSansFont,
            fontSize = fontSize
        )
    }
}

@Composable
fun PulsingDot(
    color: Color,
    size: Dp = 8.dp
) {
    val inf = rememberInfiniteTransition(label = "dotPulse")
    val alpha by inf.animateFloat(
        initialValue = 0.50f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1050, easing = EaseInOutSine),
            repeatMode = RepeatMode.Reverse
        ),
        label = "dotAlpha"
    )
    val scale by inf.animateFloat(
        initialValue = 0.88f,
        targetValue = 1.22f,
        animationSpec = infiniteRepeatable(
            animation = tween(1050, easing = EaseInOutSine),
            repeatMode = RepeatMode.Reverse
        ),
        label = "dotScale"
    )
    Box(
        modifier = Modifier
            .size(size)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                this.alpha = alpha
            }
            .clip(CircleShape)
            .background(color)
    )
}

@Composable
fun StatusPill(
    level: AlertLevel,
    modifier: Modifier = Modifier,
    customLabel: String? = null
) {
    val palette = LocalSkyPalette.current
    val color = palette.colorForLevel(level)
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = color.copy(alpha = if (palette.isDark) 0.18f else 0.14f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.55f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (level.isThreat) {
                PulsingDot(color = color, size = 7.dp)
            } else {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(color)
                )
            }
            Text(
                text = customLabel ?: level.calmLabel,
                color = if (palette.isDark) palette.textPrimary else color,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
fun BrandWordmark(
    fontSize: TextUnit = 20.sp,
    modifier: Modifier = Modifier,
    showSnowflake: Boolean = true
) {
    val palette = LocalSkyPalette.current
    val newYear = LocalNewYearMode.current
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        if (newYear && showSnowflake) {
            Icon(
                imageVector = Icons.Rounded.AcUnit,
                contentDescription = null,
                tint = if (palette.isDark) Color(0xFFDCEBFF) else palette.accent,
                modifier = Modifier.size((fontSize.value * 0.78f).dp)
            )
        }
        Text(
            text = buildAnnotatedString {
                withStyle(SpanStyle(color = palette.textPrimary)) {
                    append("alternative")
                }
                withStyle(SpanStyle(color = palette.accent)) {
                    append(".sky")
                }
            },
            fontFamily = MeloyaviSansFont,
            fontSize = fontSize,
            letterSpacing = (-0.3).sp
        )
    }
}

/**
 * Ultra-lightweight drifting purple-silver snowfall overlay for New Year mode.
 * Pre-allocated arrays prevent GC churn; caller pauses rendering in background.
 */
@Composable
fun SnowfallOverlay(
    modifier: Modifier = Modifier,
    flakeCount: Int = 34
) {
    val palette = LocalSkyPalette.current
    val seeds = remember(flakeCount) {
        val rng = Random(202612)
        Array(flakeCount) {
            floatArrayOf(
                rng.nextFloat(),                       // baseX (0..1)
                rng.nextFloat(),                       // startY (0..1)
                0.018f + rng.nextFloat() * 0.032f,     // speed
                1.6f + rng.nextFloat() * 3.0f,         // radiusPx
                0.008f + rng.nextFloat() * 0.018f,     // swayAmp
                rng.nextFloat() * (2f * PI.toFloat()), // phase
                0.28f + rng.nextFloat() * 0.48f        // alpha
            )
        }
    }
    val inf = rememberInfiniteTransition(label = "snowfall")
    val clock by inf.animateFloat(
        initialValue = 0f,
        targetValue = 100f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 100_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "snowClock"
    )
    val baseColor = if (palette.isDark) Color(0xFFE7EEFF) else Color(0xFF9F8CE8)

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val t = clock
        for (f in seeds) {
            val yNorm = (f[1] + t * f[2]) % 1.0f
            val xNorm = (f[0] + sin(t * 0.7f + f[5]) * f[4]).let {
                if (it < 0f) it + 1f else if (it > 1f) it - 1f else it
            }
            val cx = xNorm * w
            val cy = yNorm * h
            drawCircle(
                color = baseColor.copy(alpha = f[6]),
                radius = f[3],
                center = androidx.compose.ui.geometry.Offset(cx, cy)
            )
        }
    }
}

@Composable
fun MeloyaviStudioSignature(
    modifier: Modifier = Modifier,
    logoHeight: Dp = 12.dp,
    tintColor: Color? = null
) {
    val palette = LocalSkyPalette.current
    val color = tintColor ?: palette.textSecondary.copy(alpha = 0.85f)
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = "by",
            color = color.copy(alpha = 0.72f),
            fontSize = 11.sp,
            fontWeight = FontWeight.Normal
        )
        Image(
            painter = painterResource(R.drawable.ic_meloyavistudio),
            contentDescription = "meloyavistudio",
            modifier = Modifier.height(logoHeight),
            contentScale = ContentScale.FillHeight,
            colorFilter = ColorFilter.tint(color)
        )
    }
}

enum class SkyTab(val label: String, val icon: ImageVector) {
    MAP("Карта", Icons.Rounded.Map),
    FEED("Сводка", Icons.Rounded.Newspaper),
    ALERTS("Сигналы", Icons.Rounded.NotificationsNone),
    SETTINGS("Настройки", Icons.Rounded.Tune)
}

@Composable
fun SkyBottomNavBar(
    selectedTab: SkyTab,
    onSelect: (SkyTab) -> Unit,
    activeAlertsBadge: Int,
    modifier: Modifier = Modifier
) {
    val palette = LocalSkyPalette.current
    val selectedIndex = SkyTab.entries.indexOf(selectedTab).coerceAtLeast(0)

    SkyGlassCard(
        modifier = modifier
            .widthIn(max = 520.dp)
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        shape = RoundedCornerShape(28.dp),
        alphaBoost = -0.04f,
        blurBoostDp = 1.4f,
        frostEdge = true
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(6.dp)
        ) {
            val density = LocalDensity.current
            val tabCount = SkyTab.entries.size
            val itemWidth = maxWidth / tabCount
            val itemWidthPx = with(density) { itemWidth.toPx() }
            val maxDragPx = itemWidthPx * (tabCount - 1)

            var isDragging by remember { mutableStateOf(false) }
            var dragOffsetPx by remember { mutableFloatStateOf(0f) }

            val targetPx = if (isDragging) {
                dragOffsetPx.coerceIn(0f, maxDragPx)
            } else {
                itemWidthPx * selectedIndex
            }
            val indicatorPx by animateFloatAsState(
                targetValue = targetPx,
                animationSpec = if (isDragging) {
                    snap()
                } else {
                    spring(
                        dampingRatio = 0.72f,
                        stiffness = Spring.StiffnessMediumLow
                    )
                },
                label = "navPillOffsetPx"
            )
            // Subtle iOS-26 liquid glass lens swell while scrubbing or gliding across tabs
            val distFromRest = kotlin.math.abs(indicatorPx - itemWidthPx * selectedIndex)
            val isMoving = isDragging || distFromRest > 4f
            val pillScaleX by animateFloatAsState(
                targetValue = if (isMoving) 1.07f else 1f,
                animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium),
                label = "navPillScaleX"
            )
            val pillScaleY by animateFloatAsState(
                targetValue = if (isMoving) 1.09f else 1f,
                animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium),
                label = "navPillScaleY"
            )

            // Sliding glossy liquid-glass capsule behind active tab (GPU translation + drag scrub)
            Box(
                modifier = Modifier
                    .graphicsLayer {
                        translationX = indicatorPx
                        scaleX = pillScaleX
                        scaleY = pillScaleY
                    }
                    .width(itemWidth)
                    .height(54.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = if (palette.isDark) 0.22f else 0.72f),
                                palette.accentStrong.copy(alpha = if (palette.isDark) 0.22f else 0.16f),
                                Color.White.copy(alpha = if (palette.isDark) 0.08f else 0.30f)
                            )
                        )
                    )
                    .border(
                        width = 0.9.dp,
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color.White.copy(alpha = if (palette.isDark) 0.58f else 0.92f),
                                palette.accent.copy(alpha = 0.26f),
                                Color.White.copy(alpha = if (palette.isDark) 0.24f else 0.50f)
                            )
                        ),
                        shape = RoundedCornerShape(22.dp)
                    )
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerInput(itemWidthPx, selectedIndex) {
                        detectHorizontalDragGestures(
                            onDragStart = {
                                isDragging = true
                                dragOffsetPx = itemWidthPx * selectedIndex
                            },
                            onHorizontalDrag = { change, dragAmount ->
                                change.consume()
                                dragOffsetPx = (dragOffsetPx + dragAmount).coerceIn(0f, maxDragPx)
                            },
                            onDragEnd = {
                                val snappedIdx = (dragOffsetPx / itemWidthPx).roundToInt().coerceIn(0, tabCount - 1)
                                isDragging = false
                                onSelect(SkyTab.entries[snappedIdx])
                            },
                            onDragCancel = {
                                isDragging = false
                            }
                        )
                    },
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SkyTab.entries.forEach { tab ->
                    val selected = tab == selectedTab
                    val itemColor by animateColorAsState(
                        targetValue = if (selected) palette.textPrimary else palette.textSecondary,
                        animationSpec = tween(220),
                        label = "tabColor"
                    )
                    val iconScale by animateFloatAsState(
                        targetValue = if (selected) 1.12f else 1f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessMedium
                        ),
                        label = "tabIconScale"
                    )

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(54.dp)
                            .clip(RoundedCornerShape(22.dp))
                            .bounceClick(scaleDown = 0.94f) { onSelect(tab) },
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Box {
                                Icon(
                                    imageVector = tab.icon,
                                    contentDescription = tab.label,
                                    tint = if (selected) palette.accent else itemColor,
                                    modifier = Modifier
                                        .size(21.dp)
                                        .graphicsLayer {
                                            scaleX = iconScale
                                            scaleY = iconScale
                                        }
                                )
                                if (tab == SkyTab.FEED && activeAlertsBadge > 0) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .offset(x = 6.dp, y = (-2).dp)
                                    ) {
                                        PulsingDot(color = palette.statusUav, size = 7.dp)
                                    }
                                }
                            }
                            Text(
                                text = tab.label,
                                color = itemColor,
                                fontSize = 11.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                            )
                        }
                    }
                }
            }
        }
    }
}
