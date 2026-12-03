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
 * Shared smoked-obsidian spatial glass palette for bright and dim passthrough rooms:
 * - Dark smoked glass (#0E1116 at 48% for P1, 58% for text-dense P4) stays translucent
 *   while achieving >7:1 WCAG AA/AAA text & luminous-accent contrast in both sunlit and dark rooms.
 * - Top specular edge (22% white fading downward) + subtle 10% inner rim + 28dp corners.
 */
object SpatialGlassPalette {
    val ObsidianTint = Color(0xFF0E1116)
    val TextPrimary = Color.White.copy(alpha = 0.92f)
    val TextSecondary = Color.White.copy(alpha = 0.60f)
    val AmberGlow = Color(0xFFFFB020)
    val AmberCore = Color(0xFFFFE2A8)
    val AmberAura = Color(0xFFFF9A1F)
    val PurpleGlow = Color(0xFFA070FF)
    val BlueGlow = Color(0xFF38BDF8)
    val GoldTenon = Color(0xFFFFC53D)
    val CrimsonAlert = Color(0xFFFF5A4D)
    val ThermalPaper = Color(0xFFF7F4EC)
    val ThermalInk = Color(0xFF1E232B)
}

@Composable
fun GlassPanelFrame(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 28.dp,
    scrimAlpha: Float = 0.48f,
    highlightAccent: Color? = null,
    drawBackground: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) {
    val shape = RoundedCornerShape(cornerRadius)
    val borderBrush = Brush.verticalGradient(
        colors = listOf(
            (highlightAccent ?: Color.White).copy(alpha = if (highlightAccent != null) 0.72f else 0.24f),
            Color.White.copy(alpha = 0.10f),
            Color.White.copy(alpha = 0.06f),
        )
    )
    Box(
        modifier = modifier
            .fillMaxSize()
            .clip(shape)
            .then(
                if (drawBackground) {
                    Modifier.background(
                        SpatialGlassPalette.ObsidianTint.copy(alpha = scrimAlpha.coerceIn(0f, 0.78f))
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
