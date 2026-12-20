package com.nelovime.alternativesky.ui.components

import android.content.Context
import android.graphics.*
import com.nelovime.alternativesky.data.AlertLevel
import com.nelovime.alternativesky.data.GeoCatalog
import com.nelovime.alternativesky.data.RadarStateSnapshot
import com.nelovime.alternativesky.data.SkySettings
import kotlin.math.roundToInt

object MapIcons {

    fun registerAll(
        style: org.maplibre.android.maps.Style,
        context: Context,
        darkTheme: Boolean = true,
        homeCityName: String = "Пермь"
    ) {
        val d = context.resources.displayMetrics.density
        style.addImage("icon-uav", createBadgeBitmap(d, 0xFFC026D3.toInt(), 0xFFF5D0FE.toInt(), IconKind.DRONE))
        style.addImage("icon-uav-moving", createMovingDroneBitmap(d))
        style.addImage("icon-rocket", createBadgeBitmap(d, 0xFFE11D48.toInt(), 0xFFFFE4E6.toInt(), IconKind.ROCKET))
        style.addImage("icon-rocket-moving", createMovingRocketBitmap(d))
        style.addImage("icon-attention", createBadgeBitmap(d, 0xFF9333EA.toInt(), 0xFFE9D5FF.toInt(), IconKind.ATTENTION))
        style.addImage("icon-critical", createBadgeBitmap(d, 0xFFE11D48.toInt(), 0xFFFFE4E6.toInt(), IconKind.CRITICAL))
        style.addImage("icon-airport-closed", createBadgeBitmap(d, 0xFF4F46E5.toInt(), 0xFFE0E7FF.toInt(), IconKind.AIRPORT_CLOSED))
        style.addImage("icon-airport-open", createBadgeBitmap(d, 0xFF475569.toInt(), 0xFFCBD5E1.toInt(), IconKind.AIRPORT_OPEN))
        style.addImage("icon-home", createHomeBeaconBitmap(d))
        style.addImage("icon-city-dot", createCityDotBitmap(d))
        style.addImage("icon-home-labeled", createHomeLabeledBitmap(d, homeCityName, darkTheme))

        // Register all Russian catalog cities as crisp bitmap sprites (100% works offline & in whitelist mode)
        GeoCatalog.cities.forEachIndexed { idx, city ->
            style.addImage("city-cat-$idx", createCityCatalogLabelBitmap(d, city.name, darkTheme))
        }
    }

    fun registerDynamicSprites(
        style: org.maplibre.android.maps.Style,
        context: Context,
        snapshot: RadarStateSnapshot,
        settings: SkySettings
    ) {
        val d = context.resources.displayMetrics.density
        style.addImage("icon-home-labeled", createHomeLabeledBitmap(d, settings.homeCityName, settings.darkTheme))

        snapshot.airports.forEach { a ->
            val key = "airport-lbl-${a.key}"
            val text = if (a.closed) "✈ ${a.name} · Ковёр" else a.name
            style.addImage(
                key,
                createPillLabelBitmap(
                    density = d,
                    label = text,
                    accentColor = if (a.closed) 0xFF38BDF8.toInt() else 0xFF94A3B8.toInt(),
                    fillColor = if (a.closed) 0xEA171236.toInt() else 0xCC110B22.toInt(),
                    textColor = if (a.closed) 0xFFE0F2FE.toInt() else 0xFFCBD5E1.toInt(),
                    drawAlertDot = a.closed
                )
            )
        }

        snapshot.cities.forEach { c ->
            val key = "threat-lbl-${c.key}"
            val accent = when {
                c.hasRocket || c.level == AlertLevel.CRITICAL -> 0xFFFB7185.toInt()
                c.level == AlertLevel.UAV_DANGER -> 0xFFE879F9.toInt()
                c.level == AlertLevel.AIRPORT_CARPET -> 0xFF38BDF8.toInt()
                else -> 0xFFC084FC.toInt()
            }
            val prefix = when {
                c.hasRocket -> "🚀 "
                c.level == AlertLevel.CRITICAL -> "⚠ "
                c.level == AlertLevel.UAV_DANGER -> "✦ "
                else -> "• "
            }
            style.addImage(
                key,
                createPillLabelBitmap(
                    density = d,
                    label = "$prefix${c.name}",
                    accentColor = accent,
                    fillColor = if (settings.darkTheme) 0xE6140A2B.toInt() else 0xF0251447.toInt(),
                    textColor = Color.WHITE,
                    drawAlertDot = false
                )
            )
        }
    }

    private enum class IconKind { DRONE, ROCKET, ATTENTION, CRITICAL, AIRPORT_CLOSED, AIRPORT_OPEN }

    private fun createBadgeBitmap(
        density: Float,
        bgColor: Int,
        fgColor: Int,
        kind: IconKind
    ): Bitmap {
        val size = (36f * density).roundToInt().coerceAtLeast(52)
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val cx = size / 2f
        val cy = size / 2f
        val r = size * 0.39f

        // Neon halo
        val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                cx, cy, size * 0.5f,
                intArrayOf(withAlpha(bgColor, 175), Color.TRANSPARENT),
                floatArrayOf(0.42f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawCircle(cx, cy, size * 0.5f, glowPaint)

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = bgColor
            style = Paint.Style.FILL
        }
        canvas.drawCircle(cx, cy, r, fillPaint)

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(Color.WHITE, 230)
            style = Paint.Style.STROKE
            strokeWidth = 1.6f * density
        }
        canvas.drawCircle(cx, cy, r, borderPaint)

        val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = fgColor
            style = Paint.Style.STROKE
            strokeWidth = 2.0f * density
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val solidPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = fgColor
            style = Paint.Style.FILL
        }

        val u = r * 0.52f
        when (kind) {
            IconKind.DRONE -> {
                canvas.drawLine(cx - u, cy - u, cx + u, cy + u, iconPaint)
                canvas.drawLine(cx + u, cy - u, cx - u, cy + u, iconPaint)
                val rotorR = u * 0.34f
                listOf(-1 to -1, 1 to -1, -1 to 1, 1 to 1).forEach { (sx, sy) ->
                    canvas.drawCircle(cx + sx * u, cy + sy * u, rotorR, iconPaint)
                }
                canvas.drawCircle(cx, cy, u * 0.28f, solidPaint)
            }
            IconKind.ROCKET -> {
                val path = Path().apply {
                    moveTo(cx, cy - u * 1.05f)
                    lineTo(cx + u * 0.35f, cy - u * 0.25f)
                    lineTo(cx + u * 0.35f, cy + u * 0.45f)
                    lineTo(cx + u * 0.72f, cy + u * 0.85f)
                    lineTo(cx + u * 0.2f, cy + u * 0.68f)
                    lineTo(cx, cy + u * 0.95f)
                    lineTo(cx - u * 0.2f, cy + u * 0.68f)
                    lineTo(cx - u * 0.72f, cy + u * 0.85f)
                    lineTo(cx - u * 0.35f, cy + u * 0.45f)
                    lineTo(cx - u * 0.35f, cy - u * 0.25f)
                    close()
                }
                canvas.drawPath(path, solidPaint)
            }
            IconKind.ATTENTION -> {
                canvas.drawCircle(cx, cy + u * 0.1f, u * 0.24f, solidPaint)
                val arc1 = RectF(cx - u * 0.6f, cy - u * 0.5f, cx + u * 0.6f, cy + u * 0.7f)
                val arc2 = RectF(cx - u, cy - u * 0.9f, cx + u, cy + u * 1.1f)
                canvas.drawArc(arc1, 215f, 110f, false, iconPaint)
                canvas.drawArc(arc2, 215f, 110f, false, iconPaint)
            }
            IconKind.CRITICAL -> {
                val path = Path().apply {
                    moveTo(cx, cy - u)
                    lineTo(cx + u, cy)
                    lineTo(cx, cy + u)
                    lineTo(cx - u, cy)
                    close()
                }
                canvas.drawPath(path, iconPaint)
                canvas.drawLine(cx, cy - u * 0.42f, cx, cy + u * 0.15f, iconPaint)
                canvas.drawCircle(cx, cy + u * 0.46f, 1.3f * density, solidPaint)
            }
            IconKind.AIRPORT_CLOSED, IconKind.AIRPORT_OPEN -> {
                val path = Path().apply {
                    moveTo(cx, cy - u)
                    lineTo(cx + u * 0.18f, cy - u * 0.25f)
                    lineTo(cx + u * 0.92f, cy + u * 0.15f)
                    lineTo(cx + u * 0.92f, cy + u * 0.38f)
                    lineTo(cx + u * 0.18f, cy + u * 0.16f)
                    lineTo(cx + u * 0.18f, cy + u * 0.65f)
                    lineTo(cx + u * 0.44f, cy + u * 0.88f)
                    lineTo(cx, cy + u * 0.76f)
                    lineTo(cx - u * 0.44f, cy + u * 0.88f)
                    lineTo(cx - u * 0.18f, cy + u * 0.65f)
                    lineTo(cx - u * 0.18f, cy + u * 0.16f)
                    lineTo(cx - u * 0.92f, cy + u * 0.38f)
                    lineTo(cx - u * 0.92f, cy + u * 0.15f)
                    lineTo(cx - u * 0.18f, cy - u * 0.25f)
                    close()
                }
                canvas.drawPath(path, solidPaint)
                if (kind == IconKind.AIRPORT_CLOSED) {
                    val slashPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = 0xFF38BDF8.toInt()
                        style = Paint.Style.STROKE
                        strokeWidth = 2.0f * density
                        strokeCap = Paint.Cap.ROUND
                    }
                    canvas.drawCircle(cx, cy, r * 0.92f, slashPaint)
                }
            }
        }
        return bmp
    }

    private fun createMovingDroneBitmap(density: Float): Bitmap {
        val w = (36f * density).roundToInt().coerceAtLeast(52)
        val h = (48f * density).roundToInt().coerceAtLeast(68)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val cx = w / 2f
        val cy = h * 0.38f

        // Neon tail contrail below drone pointing South (behind flight)
        val trailPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                cx, cy, cx, h.toFloat(),
                intArrayOf(0xFFE879F9.toInt(), 0x88A855F7.toInt(), Color.TRANSPARENT),
                floatArrayOf(0f, 0.45f, 1f),
                Shader.TileMode.CLAMP
            )
            strokeWidth = 3.2f * density
            strokeCap = Paint.Cap.ROUND
        }
        canvas.drawLine(cx, cy + 4f * density, cx, h * 0.95f, trailPaint)

        // Outer glow
        val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                cx, cy, w * 0.48f,
                intArrayOf(0xCCF0ABFC.toInt(), Color.TRANSPARENT),
                floatArrayOf(0.25f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawCircle(cx, cy, w * 0.48f, glowPaint)

        val u = w * 0.31f
        val wingPath = Path().apply {
            moveTo(cx, cy - u * 1.1f)
            lineTo(cx + u * 0.95f, cy + u * 0.55f)
            lineTo(cx + u * 0.28f, cy + u * 0.32f)
            lineTo(cx + u * 0.22f, cy + u * 0.85f)
            lineTo(cx, cy + u * 0.62f)
            lineTo(cx - u * 0.22f, cy + u * 0.85f)
            lineTo(cx - u * 0.28f, cy + u * 0.32f)
            lineTo(cx - u * 0.95f, cy + u * 0.55f)
            close()
        }
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFAE8FF.toInt() }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFD946EF.toInt()
            style = Paint.Style.STROKE
            strokeWidth = 1.8f * density
            strokeJoin = Paint.Join.ROUND
        }
        canvas.drawPath(wingPath, fillPaint)
        canvas.drawPath(wingPath, strokePaint)
        return bmp
    }

    private fun createMovingRocketBitmap(density: Float): Bitmap {
        val w = (34f * density).roundToInt().coerceAtLeast(48)
        val h = (52f * density).roundToInt().coerceAtLeast(72)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val cx = w / 2f
        val cy = h * 0.34f

        // Crimson-amber neon flame contrail
        val flamePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                cx, cy + 4f * density, cx, h.toFloat(),
                intArrayOf(0xFFFDE047.toInt(), 0xFFFB7185.toInt(), Color.TRANSPARENT),
                floatArrayOf(0f, 0.45f, 1f),
                Shader.TileMode.CLAMP
            )
            strokeWidth = 4.2f * density
            strokeCap = Paint.Cap.ROUND
        }
        canvas.drawLine(cx, cy + 5f * density, cx, h * 0.96f, flamePaint)

        val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                cx, cy, w * 0.48f,
                intArrayOf(0xCCFB7185.toInt(), Color.TRANSPARENT),
                floatArrayOf(0.25f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawCircle(cx, cy, w * 0.48f, glowPaint)

        val u = w * 0.30f
        val rocketPath = Path().apply {
            moveTo(cx, cy - u * 1.25f)
            lineTo(cx + u * 0.34f, cy - u * 0.30f)
            lineTo(cx + u * 0.34f, cy + u * 0.45f)
            lineTo(cx + u * 0.78f, cy + u * 0.88f)
            lineTo(cx + u * 0.22f, cy + u * 0.70f)
            lineTo(cx, cy + u * 0.95f)
            lineTo(cx - u * 0.22f, cy + u * 0.70f)
            lineTo(cx - u * 0.78f, cy + u * 0.88f)
            lineTo(cx - u * 0.34f, cy + u * 0.45f)
            lineTo(cx - u * 0.34f, cy - u * 0.30f)
            close()
        }
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFE4E6.toInt() }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFF43F5E.toInt()
            style = Paint.Style.STROKE
            strokeWidth = 1.8f * density
            strokeJoin = Paint.Join.ROUND
        }
        canvas.drawPath(rocketPath, fillPaint)
        canvas.drawPath(rocketPath, strokePaint)
        return bmp
    }

    private fun createHomeBeaconBitmap(density: Float): Bitmap {
        val size = (34f * density).roundToInt().coerceAtLeast(48)
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val cx = size / 2f
        val cy = size / 2f

        val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                cx, cy, size * 0.48f,
                intArrayOf(0xBB38BDF8.toInt(), 0x668B5CF6.toInt(), Color.TRANSPARENT),
                floatArrayOf(0.25f, 0.6f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawCircle(cx, cy, size * 0.48f, haloPaint)

        val outer = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        val inner = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF38BDF8.toInt() }
        canvas.drawCircle(cx, cy, size * 0.24f, outer)
        canvas.drawCircle(cx, cy, size * 0.15f, inner)
        return bmp
    }

    private fun createCityDotBitmap(density: Float): Bitmap {
        val size = (12f * density).roundToInt().coerceAtLeast(16)
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val cx = size / 2f
        val cy = size / 2f
        val p1 = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x99C4B5FD.toInt() }
        val p2 = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFEDE9FE.toInt() }
        canvas.drawCircle(cx, cy, size * 0.38f, p1)
        canvas.drawCircle(cx, cy, size * 0.22f, p2)
        return bmp
    }

    private fun createCityCatalogLabelBitmap(density: Float, name: String, darkTheme: Boolean): Bitmap {
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (darkTheme) 0xFFEDE9FE.toInt() else 0xFF1F113D.toInt()
            textSize = 11.5f * density
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            isSubpixelText = true
        }
        val haloPaint = Paint(textPaint).apply {
            color = if (darkTheme) 0xE6080512.toInt() else 0xE6F5F0FF.toInt()
            style = Paint.Style.STROKE
            strokeWidth = 3.2f * density
            strokeJoin = Paint.Join.ROUND
        }
        val textW = textPaint.measureText(name)
        val dotR = 3.2f * density
        val pad = 4f * density
        val gap = 4.5f * density
        val w = (pad * 2 + dotR * 2 + gap + textW + 4f * density).roundToInt().coerceAtLeast(32)
        val h = (20f * density).roundToInt().coerceAtLeast(24)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val cy = h / 2f
        val dotX = pad + dotR

        val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x77A855F7.toInt()
        }
        val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (darkTheme) 0xFFC4B5FD.toInt() else 0xFF6D28D9.toInt()
        }
        canvas.drawCircle(dotX, cy, dotR * 1.65f, glow)
        canvas.drawCircle(dotX, cy, dotR * 0.85f, dot)

        val fm = textPaint.fontMetrics
        val baseline = cy - (fm.ascent + fm.descent) / 2f
        val textX = dotX + dotR + gap
        canvas.drawText(name, textX, baseline, haloPaint)
        canvas.drawText(name, textX, baseline, textPaint)
        return bmp
    }

    private fun createHomeLabeledBitmap(density: Float, cityName: String, darkTheme: Boolean): Bitmap {
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 12f * density
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            isSubpixelText = true
        }
        val label = cityName
        val tw = textPaint.measureText(label)
        val dotArea = 22f * density
        val pillH = 22f * density
        val padX = 10f * density
        val pillW = tw + padX * 2f
        val w = maxOf(pillW + 8f * density, 56f * density).roundToInt()
        val h = (dotArea + pillH + 8f * density).roundToInt()
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val cx = w / 2f
        val dotCy = 11f * density

        val halo = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                cx, dotCy, 13f * density,
                intArrayOf(0xCC38BDF8.toInt(), 0x558B5CF6.toInt(), Color.TRANSPARENT),
                floatArrayOf(0.2f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawCircle(cx, dotCy, 13f * density, halo)
        canvas.drawCircle(cx, dotCy, 6.5f * density, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
        canvas.drawCircle(cx, dotCy, 4f * density, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF38BDF8.toInt() })

        val top = dotArea + 2f * density
        val rect = RectF(cx - pillW / 2f, top, cx + pillW / 2f, top + pillH)
        val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (darkTheme) 0xEB150B2E.toInt() else 0xF2311B6B.toInt()
        }
        val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF38BDF8.toInt()
            style = Paint.Style.STROKE
            strokeWidth = 1.4f * density
        }
        canvas.drawRoundRect(rect, pillH / 2f, pillH / 2f, bg)
        canvas.drawRoundRect(rect, pillH / 2f, pillH / 2f, border)

        val fm = textPaint.fontMetrics
        val baseline = rect.centerY() - (fm.ascent + fm.descent) / 2f
        canvas.drawText(label, cx - tw / 2f, baseline, textPaint)
        return bmp
    }

    private fun createPillLabelBitmap(
        density: Float,
        label: String,
        accentColor: Int,
        fillColor: Int,
        textColor: Int,
        drawAlertDot: Boolean
    ): Bitmap {
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textColor
            textSize = 11f * density
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            isSubpixelText = true
        }
        val tw = textPaint.measureText(label)
        val padX = 9f * density
        val dotSpace = if (drawAlertDot) 9f * density else 0f
        val pillH = 22f * density
        val pillW = tw + padX * 2f + dotSpace
        val margin = 4f * density
        val w = (pillW + margin * 2f).roundToInt().coerceAtLeast(36)
        val h = (pillH + margin * 2f).roundToInt().coerceAtLeast(28)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val rect = RectF(margin, margin, margin + pillW, margin + pillH)

        val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(accentColor, 64)
        }
        canvas.drawRoundRect(
            RectF(rect.left - 2f * density, rect.top - 2f * density, rect.right + 2f * density, rect.bottom + 2f * density),
            pillH / 2f + 2f * density,
            pillH / 2f + 2f * density,
            glowPaint
        )

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = fillColor }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(accentColor, 215)
            style = Paint.Style.STROKE
            strokeWidth = 1.25f * density
        }
        canvas.drawRoundRect(rect, pillH / 2f, pillH / 2f, fillPaint)
        canvas.drawRoundRect(rect, pillH / 2f, pillH / 2f, strokePaint)

        if (drawAlertDot) {
            val dotP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accentColor }
            canvas.drawCircle(rect.left + padX + 2.5f * density, rect.centerY(), 3f * density, dotP)
        }

        val fm = textPaint.fontMetrics
        val baseline = rect.centerY() - (fm.ascent + fm.descent) / 2f
        canvas.drawText(label, rect.left + padX + dotSpace, baseline, textPaint)
        return bmp
    }

    private fun withAlpha(color: Int, alpha: Int): Int {
        return Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color))
    }
}
