package com.oliverluo.spatialkit

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Shared warm charcoal-walnut lacquer & spatial glass palette for SunMao workbench:
 * - Rich oiled espresso-walnut lacquer gradient (#281F1A -> #1A1512 -> #110D0C) gives tactile
 *   craft depth with >10:1 WCAG AAA text contrast instead of flat uniform gray.
 * - Warm cotton ivory thermal paper tokens + brushed brass inlay accents.
 */
object SpatialGlassPalette {
    val ObsidianTint = Color(0xFF14100E)
    val WalnutLacquerTop = Color(0xFF281F1A)
    val WalnutLacquerMid = Color(0xFF1A1512)
    val WalnutLacquerBottom = Color(0xFF110D0C)
    val BrushedBrassLight = Color(0xFFF3D487)
    val BrushedBrassMain = Color(0xFFC89246)
    val BrushedBrassDark = Color(0xFF6F4821)
    val TextPrimary = Color(0xFFFAF6EE).copy(alpha = 0.96f)
    val TextSecondary = Color(0xFFE7DBC8).copy(alpha = 0.72f)
    val AmberGlow = Color(0xFFFFB020)
    val AmberCore = Color(0xFFFFE2A8)
    val AmberAura = Color(0xFFFF9A1F)
    val PurpleGlow = Color(0xFFA070FF)
    val BlueGlow = Color(0xFF38BDF8)
    val GoldTenon = Color(0xFFFFC53D)
    val CrimsonAlert = Color(0xFFFF5A4D)
    val ThermalPaper = Color(0xFFF7F3EA)
    val ThermalPaperTop = Color(0xFFF8F4EB)
    val ThermalPaperMid = Color(0xFFF2EBDE)
    val ThermalPaperBottom = Color(0xFFE9E0CF)
    val ThermalInk = Color(0xFF1B1613)
    val ThermalInkMuted = Color(0xFF5D5146)
}

@Composable
fun GlassPanelFrame(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 28.dp,
    scrimAlpha: Float = 0.92f,
    highlightAccent: Color? = null,
    drawBackground: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) {
    val shape = RoundedCornerShape(cornerRadius)
    val clamped = scrimAlpha.coerceIn(0f, 0.97f)
    val borderBrush = Brush.verticalGradient(
        colors = listOf(
            (highlightAccent ?: SpatialGlassPalette.BrushedBrassLight).copy(
                alpha = if (highlightAccent != null) 0.78f else 0.34f,
            ),
            SpatialGlassPalette.BrushedBrassMain.copy(alpha = 0.16f),
            Color.White.copy(alpha = 0.08f),
        )
    )
    Box(
        modifier = modifier
            .fillMaxSize()
            .clip(shape)
            .then(
                if (drawBackground) {
                    Modifier.background(
                        Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.00f to SpatialGlassPalette.WalnutLacquerTop.copy(alpha = (clamped - 0.02f).coerceAtLeast(0f)),
                                0.48f to SpatialGlassPalette.WalnutLacquerMid.copy(alpha = clamped),
                                1.00f to SpatialGlassPalette.WalnutLacquerBottom.copy(alpha = (clamped + 0.02f).coerceAtMost(0.98f)),
                            )
                        )
                    )
                } else {
                    Modifier
                }
            )
            .border(width = 1.dp, brush = borderBrush, shape = shape),
        content = content,
    )
}

/**
 * Draws a crisp high-contrast track segment over smoked spatial glass:
 * soft outer glow + 4.5dp 92%-white (or amber-lit) core readable in bright & dark rooms.
 */
fun DrawScope.drawReadableSpatialLine(
    start: Offset,
    end: Offset,
    coreColor: Color = Color.White.copy(alpha = 0.92f),
    coreWidthPx: Float = 9f,
    haloWidthPx: Float = 20f,
    haloColor: Color = Color.White.copy(alpha = 0.18f),
) {
    drawLine(
        color = Color.Black.copy(alpha = 0.32f),
        start = start,
        end = end,
        strokeWidth = haloWidthPx + 4f,
        cap = StrokeCap.Round,
    )
    drawLine(
        color = haloColor,
        start = start,
        end = end,
        strokeWidth = haloWidthPx,
        cap = StrokeCap.Round,
    )
    drawLine(
        color = coreColor,
        start = start,
        end = end,
        strokeWidth = coreWidthPx,
        cap = StrokeCap.Round,
    )
}
