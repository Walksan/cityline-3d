package com.cityline.game.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import com.cityline.game.model.HoverCraftModel
import com.cityline.game.model.PowerUpType
import com.cityline.game.puzzle.TransitSymbol

@Composable
fun CoinIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val r = minOf(size.width, size.height) * 0.46f
        val c = Offset(size.width * 0.5f, size.height * 0.5f)
        drawCircle(color = Color(0xFFD98A00), radius = r, center = c)
        drawCircle(color = Color(0xFFFFD43B), radius = r * 0.80f, center = c)
        drawRoundRect(
            color = Color(0xFFFFF3B0),
            topLeft = Offset(c.x - r * 0.16f, c.y - r * 0.42f),
            size = Size(r * 0.32f, r * 0.84f),
            cornerRadius = CornerRadius(r * 0.16f, r * 0.16f)
        )
    }
}

@Composable
fun PowerUpBadgeIcon(
    type: PowerUpType,
    modifier: Modifier = Modifier
) {
    val bg = when (type) {
        PowerUpType.MAGNET -> Color(0xFFE63946)
        PowerUpType.SPRING_BOOTS -> Color(0xFF1F9D8B)
        PowerUpType.SCORE_2X -> Color(0xFF2B6CB0)
        PowerUpType.SHIELD -> Color(0xFF0096C7)
        PowerUpType.TURBO -> Color(0xFFF48C06)
        PowerUpType.FUEL_CELL -> Color(0xFF16A34A)
    }
    Canvas(modifier = modifier) {
        val cx = size.width * 0.5f
        val cy = size.height * 0.5f
        val r = minOf(size.width, size.height) * 0.46f
        drawCircle(color = bg, radius = r, center = Offset(cx, cy))
        val stroke = Stroke(width = r * 0.22f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val fg = Color.White

        when (type) {
            PowerUpType.MAGNET -> {
                val mr = r * 0.46f
                drawArc(
                    color = fg,
                    startAngle = 180f,
                    sweepAngle = 180f,
                    useCenter = false,
                    topLeft = Offset(cx - mr, cy - mr * 0.9f),
                    size = Size(mr * 2f, mr * 1.8f),
                    style = stroke
                )
                drawLine(fg, Offset(cx - mr, cy), Offset(cx - mr, cy + mr * 0.85f), r * 0.22f, StrokeCap.Round)
                drawLine(fg, Offset(cx + mr, cy), Offset(cx + mr, cy + mr * 0.85f), r * 0.22f, StrokeCap.Round)
            }
            PowerUpType.SPRING_BOOTS -> {
                val p = Path().apply {
                    moveTo(cx, cy - r * 0.52f)
                    lineTo(cx + r * 0.46f, cy + r * 0.14f)
                    lineTo(cx + r * 0.16f, cy + r * 0.14f)
                    lineTo(cx + r * 0.16f, cy + r * 0.52f)
                    lineTo(cx - r * 0.16f, cy + r * 0.52f)
                    lineTo(cx - r * 0.16f, cy + r * 0.14f)
                    lineTo(cx - r * 0.46f, cy + r * 0.14f)
                    close()
                }
                drawPath(p, color = fg)
            }
            PowerUpType.SCORE_2X -> {
                val p = Path().apply {
                    moveTo(cx, cy - r * 0.56f)
                    lineTo(cx + r * 0.22f, cy - r * 0.20f)
                    lineTo(cx + r * 0.56f, cy)
                    lineTo(cx + r * 0.22f, cy + r * 0.20f)
                    lineTo(cx, cy + r * 0.56f)
                    lineTo(cx - r * 0.22f, cy + r * 0.20f)
                    lineTo(cx - r * 0.56f, cy)
                    lineTo(cx - r * 0.22f, cy - r * 0.20f)
                    close()
                }
                drawPath(p, color = fg)
            }
            PowerUpType.SHIELD -> {
                val p = Path().apply {
                    moveTo(cx, cy - r * 0.56f)
                    lineTo(cx + r * 0.46f, cy - r * 0.30f)
                    lineTo(cx + r * 0.38f, cy + r * 0.22f)
                    lineTo(cx, cy + r * 0.56f)
                    lineTo(cx - r * 0.38f, cy + r * 0.22f)
                    lineTo(cx - r * 0.46f, cy - r * 0.30f)
                    close()
                }
                drawPath(p, color = fg, style = stroke)
            }
            PowerUpType.TURBO -> {
                val p = Path().apply {
                    moveTo(cx + r * 0.12f, cy - r * 0.56f)
                    lineTo(cx - r * 0.36f, cy + r * 0.06f)
                    lineTo(cx + r * 0.04f, cy + r * 0.06f)
                    lineTo(cx - r * 0.12f, cy + r * 0.56f)
                    lineTo(cx + r * 0.36f, cy - r * 0.06f)
                    lineTo(cx - r * 0.04f, cy - r * 0.06f)
                    close()
                }
                drawPath(p, color = fg)
            }
            PowerUpType.FUEL_CELL -> {
                // Fuel canister droplet glyph
                val p = Path().apply {
                    moveTo(cx, cy - r * 0.56f)
                    lineTo(cx + r * 0.38f, cy + r * 0.12f)
                    lineTo(cx + r * 0.26f, cy + r * 0.48f)
                    lineTo(cx - r * 0.26f, cy + r * 0.48f)
                    lineTo(cx - r * 0.38f, cy + r * 0.12f)
                    close()
                }
                drawPath(p, color = fg)
            }
        }
    }
}

@Composable
fun TransitSymbolIcon(
    symbol: TransitSymbol,
    color: Color,
    modifier: Modifier = Modifier,
    strokeWidthPx: Float = 5.2f
) {
    Canvas(modifier = modifier) {
        val cx = size.width * 0.5f
        val cy = size.height * 0.5f
        val r = minOf(size.width, size.height) * 0.42f
        val stroke = Stroke(width = strokeWidthPx, cap = StrokeCap.Round, join = StrokeJoin.Round)

        when (symbol) {
            TransitSymbol.METRO -> {
                drawCircle(color, r * 0.68f, Offset(cx, cy), style = stroke)
                drawLine(color, Offset(cx - r * 0.98f, cy), Offset(cx + r * 0.98f, cy), strokeWidthPx, StrokeCap.Round)
            }
            TransitSymbol.BRIDGE -> {
                val w = r * 0.78f
                val h = r * 0.62f
                drawLine(color, Offset(cx - w * 0.55f, cy - h), Offset(cx - w * 0.55f, cy + h), strokeWidthPx, StrokeCap.Round)
                drawLine(color, Offset(cx + w * 0.55f, cy - h), Offset(cx + w * 0.55f, cy + h), strokeWidthPx, StrokeCap.Round)
                drawLine(color, Offset(cx - w, cy + h * 0.55f), Offset(cx + w, cy + h * 0.55f), strokeWidthPx, StrokeCap.Round)
                val p = Path().apply {
                    moveTo(cx - w * 0.55f, cy - h * 0.7f)
                    quadraticTo(cx, cy + h * 0.45f, cx + w * 0.55f, cy - h * 0.7f)
                }
                drawPath(p, color = color, style = stroke)
            }
            TransitSymbol.DEPARTURE -> {
                val p = Path().apply {
                    moveTo(cx, cy - r * 0.85f)
                    lineTo(cx + r * 0.72f, cy + r * 0.68f)
                    lineTo(cx, cy + r * 0.25f)
                    lineTo(cx - r * 0.72f, cy + r * 0.68f)
                    close()
                }
                drawPath(p, color = color)
            }
            TransitSymbol.EXPRESS -> {
                for (off in floatArrayOf(-r * 0.34f, r * 0.34f)) {
                    val p = Path().apply {
                        moveTo(cx - r * 0.65f, cy + off + r * 0.26f)
                        lineTo(cx, cy + off - r * 0.34f)
                        lineTo(cx + r * 0.65f, cy + off + r * 0.26f)
                    }
                    drawPath(p, color = color, style = stroke)
                }
            }
            TransitSymbol.INTERCHANGE -> {
                val p = Path().apply {
                    moveTo(cx, cy - r * 0.85f)
                    lineTo(cx + r * 0.85f, cy)
                    lineTo(cx, cy + r * 0.85f)
                    lineTo(cx - r * 0.85f, cy)
                    close()
                }
                drawPath(p, color = color, style = stroke)
                drawCircle(color, r * 0.26f, Offset(cx, cy))
            }
            TransitSymbol.TERMINAL -> {
                val s = r * 0.68f
                drawRect(color, Offset(cx - s, cy - s), Size(s * 2f, s * 2f), style = stroke)
                drawLine(color, Offset(cx - s, cy), Offset(cx + s, cy), strokeWidthPx)
                drawLine(color, Offset(cx, cy - s), Offset(cx, cy + s), strokeWidthPx)
            }
        }
    }
}

@Composable
fun RouteSwitchDialIcon(
    rotationStep: Int,
    aligned: Boolean,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val cx = size.width * 0.5f
        val cy = size.height * 0.5f
        val r = minOf(size.width, size.height) * 0.42f
        val activeCol = if (aligned) Color(0xFF1F9D68) else Color(0xFF1D2C3F)

        val apex = Path().apply {
            moveTo(cx, cy - r * 1.15f)
            lineTo(cx + r * 0.18f, cy - r * 0.88f)
            lineTo(cx - r * 0.18f, cy - r * 0.88f)
            close()
        }
        drawPath(apex, color = Color(0xFFE6513B))

        drawCircle(color = activeCol.copy(alpha = if (aligned) 0.18f else 0.08f), radius = r * 0.84f, center = Offset(cx, cy))
        drawCircle(color = activeCol, radius = r * 0.84f, center = Offset(cx, cy), style = Stroke(width = 4.5f))

        rotate(degrees = rotationStep * 90f, pivot = Offset(cx, cy)) {
            drawLine(activeCol, Offset(cx, cy + r * 0.44f), Offset(cx, cy - r * 0.54f), 7f, StrokeCap.Round)
            val head = Path().apply {
                moveTo(cx, cy - r * 0.72f)
                lineTo(cx + r * 0.28f, cy - r * 0.26f)
                lineTo(cx - r * 0.28f, cy - r * 0.26f)
                close()
            }
            drawPath(head, color = activeCol)
        }
    }
}

/**
 * Top-down blueprint illustration of each distinct 3D Hover-Craft chassis for the Hangar!
 */
@Composable
fun HoverCraftPreview(
    craft: HoverCraftModel,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val cx = size.width * 0.5f
        val cy = size.height * 0.5f
        val s = minOf(size.width, size.height) * 0.44f
        val hull = Color(craft.hullColor)
        val wing = Color(craft.wingColor)
        val canopy = Color(craft.canopyColor)
        val thrust = Color(craft.thrusterColor)

        // Subtle hangar pad backdrop
        drawCircle(color = wing.copy(alpha = 0.14f), radius = s * 1.05f, center = Offset(cx, cy))

        // Rear thruster glow pips
        drawCircle(color = thrust, radius = s * 0.14f, center = Offset(cx - s * 0.18f, cy + s * 0.76f))
        drawCircle(color = thrust, radius = s * 0.14f, center = Offset(cx + s * 0.18f, cy + s * 0.76f))

        // Distinct wing geometry per chassisStyle!
        val wings = Path().apply {
            when (craft.chassisStyle) {
                0 -> { // VORTEX: Swept Aero Coupe
                    moveTo(cx - s * 0.22f, cy - s * 0.18f)
                    lineTo(cx - s * 0.88f, cy + s * 0.34f)
                    lineTo(cx - s * 0.80f, cy + s * 0.64f)
                    lineTo(cx + s * 0.80f, cy + s * 0.64f)
                    lineTo(cx + s * 0.88f, cy + s * 0.34f)
                    lineTo(cx + s * 0.22f, cy - s * 0.18f)
                    close()
                }
                1 -> { // VALKYRIE: Forward-Swept Interceptor
                    moveTo(cx - s * 0.24f, cy + s * 0.10f)
                    lineTo(cx - s * 0.92f, cy - s * 0.34f)
                    lineTo(cx - s * 0.86f, cy + s * 0.16f)
                    lineTo(cx - s * 0.24f, cy + s * 0.62f)
                    lineTo(cx + s * 0.24f, cy + s * 0.62f)
                    lineTo(cx + s * 0.86f, cy + s * 0.16f)
                    lineTo(cx + s * 0.92f, cy - s * 0.34f)
                    lineTo(cx + s * 0.24f, cy + s * 0.10f)
                    close()
                }
                2 -> { // PHANTOM: Wide Stealth Delta
                    moveTo(cx, cy - s * 0.84f)
                    lineTo(cx - s * 0.94f, cy + s * 0.64f)
                    lineTo(cx, cy + s * 0.44f)
                    lineTo(cx + s * 0.94f, cy + s * 0.64f)
                    close()
                }
                else -> { // SOLARIS: Twin-Boom Prototype
                    moveTo(cx - s * 0.82f, cy - s * 0.10f)
                    lineTo(cx - s * 0.82f, cy + s * 0.68f)
                    lineTo(cx + s * 0.82f, cy + s * 0.68f)
                    lineTo(cx + s * 0.82f, cy - s * 0.10f)
                    lineTo(cx + s * 0.25f, cy - s * 0.32f)
                    lineTo(cx - s * 0.25f, cy - s * 0.32f)
                    close()
                }
            }
        }
        drawPath(wings, color = wing)

        // Central sculpted fuselage
        val body = Path().apply {
            moveTo(cx, cy - s * 0.92f)
            lineTo(cx + s * 0.28f, cy - s * 0.14f)
            lineTo(cx + s * 0.24f, cy + s * 0.68f)
            lineTo(cx - s * 0.24f, cy + s * 0.68f)
            lineTo(cx - s * 0.28f, cy - s * 0.14f)
            close()
        }
        drawPath(body, color = hull)

        // Tinted cockpit glass canopy
        val glass = Path().apply {
            moveTo(cx, cy - s * 0.48f)
            lineTo(cx + s * 0.16f, cy + s * 0.08f)
            lineTo(cx, cy + s * 0.34f)
            lineTo(cx - s * 0.16f, cy + s * 0.08f)
            close()
        }
        drawPath(glass, color = canopy)
    }
}
