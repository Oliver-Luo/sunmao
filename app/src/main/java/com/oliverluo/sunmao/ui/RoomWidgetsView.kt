package com.oliverluo.sunmao.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oliverluo.spatialkit.GlassPanelFrame
import com.oliverluo.spatialkit.SpatialGlassPalette
import com.oliverluo.sunmao.graph.PortType
import com.oliverluo.sunmao.scene.DeskGaugeWidgetUiState
import com.oliverluo.sunmao.scene.GhostBlueprintUiState
import com.oliverluo.sunmao.scene.PlinthNameplateUiState
import com.oliverluo.sunmao.scene.ReceiptWidgetUiState
import com.oliverluo.sunmao.scene.WallPosterWidgetUiState
import com.oliverluo.sunmao.scene.WoodChimeWidgetUiState
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * 1. Lasting Wall Poster Room Widget — offset cleanly above/beside the chain (NEVER behind cards),
 * stays live even when its driving 8-card DAG is collapsed into the palm-sized Lu Ban Lock!
 */
@Composable
fun WallPosterWidgetView(state: WallPosterWidgetUiState) {
    val img = state.image ?: return
    val bitmap = remember(img) {
        Bitmap.createBitmap(img.pixels, img.width, img.height, Bitmap.Config.ARGB_8888).asImageBitmap()
    }
    PicoTheme {
        GlassPanelFrame(
            cornerRadius = 24.dp,
            scrimAlpha = 0.72f,
            highlightAccent = SpatialGlassPalette.PurpleGlow,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(12.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(SpatialGlassPalette.ThermalPaper)
                    .padding(12.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .border(1.5.dp, SpatialGlassPalette.ThermalInk.copy(alpha = 0.20f), RoundedCornerShape(10.dp)),
                ) {
                    Image(
                        bitmap = bitmap,
                        contentDescription = "空间壁画 ${state.title}",
                        contentScale = ContentScale.Crop,
                        filterQuality = FilterQuality.High,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = state.title,
                        style = PicoTheme.typography.titleMedium.copy(
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = SpatialGlassPalette.ThermalInk,
                        maxLines = 1,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = state.subtitle,
                        style = PicoTheme.typography.labelMedium.copy(
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Medium,
                            fontFamily = FontFamily.Monospace,
                        ),
                        color = SpatialGlassPalette.ThermalInk.copy(alpha = 0.80f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/**
 * 2. Lasting Desk Gauge Room Widget — tactile analog brass/cyan arc gauge + bold digital readout.
 */
@Composable
fun DeskGaugeWidgetView(state: DeskGaugeWidgetUiState) {
    val span = (state.maxHint - state.minHint).coerceAtLeast(1.0)
    val frac = ((state.value - state.minHint) / span).toFloat().coerceIn(0f, 1f)

    PicoTheme {
        GlassPanelFrame(
            cornerRadius = 24.dp,
            scrimAlpha = 0.72f,
            highlightAccent = SpatialGlassPalette.BlueGlow,
        ) {
            Column(
                modifier = Modifier.fillMaxSize().padding(14.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = state.label,
                    style = PicoTheme.typography.titleSmall.copy(fontSize = 20.sp, fontWeight = FontWeight.SemiBold),
                    color = SpatialGlassPalette.TextPrimary,
                    maxLines = 1,
                )

                Box(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    Canvas(modifier = Modifier.fillMaxSize().padding(8.dp)) {
                        val stroke = 12f
                        val side = size.minDimension - stroke
                        val topLeft = Offset((size.width - side) * 0.5f, (size.height - side) * 0.5f)
                        val arcSize = Size(side, side)
                        drawArc(
                            color = Color.White.copy(alpha = 0.16f),
                            startAngle = 150f,
                            sweepAngle = 240f,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = stroke, cap = StrokeCap.Round),
                        )
                        drawArc(
                            color = SpatialGlassPalette.BlueGlow,
                            startAngle = 150f,
                            sweepAngle = 240f * frac,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = stroke, cap = StrokeCap.Round),
                        )
                        val rad = (150.0 + 240.0 * frac) * PI / 180.0
                        val c = Offset(size.width * 0.5f, size.height * 0.5f)
                        val r = side * 0.38f
                        drawLine(
                            color = SpatialGlassPalette.GoldTenon,
                            start = c,
                            end = Offset(c.x + (cos(rad) * r).toFloat(), c.y + (sin(rad) * r).toFloat()),
                            strokeWidth = 6f,
                            cap = StrokeCap.Round,
                        )
                    }
                    Text(
                        text = "${state.unit}${formatCleanNumber(state.value)}",
                        style = PicoTheme.typography.headlineLarge.copy(
                            fontSize = 40.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = Color.White,
                    )
                }
            }
        }
    }
}

/**
 * 3. Lasting Thermal Receipt Strip Room Widget — serrated cream paper (#F7F4EC) with monospace ink.
 */
@Composable
fun ReceiptWidgetView(state: ReceiptWidgetUiState) {
    PicoTheme {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(bottomStart = 14.dp, bottomEnd = 14.dp, topStart = 4.dp, topEnd = 4.dp))
                .background(SpatialGlassPalette.ThermalPaper)
                .border(
                    width = 1.dp,
                    color = SpatialGlassPalette.ThermalInk.copy(alpha = 0.18f),
                    shape = RoundedCornerShape(bottomStart = 14.dp, bottomEnd = 14.dp, topStart = 4.dp, topEnd = 4.dp),
                )
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Canvas(modifier = Modifier.fillMaxWidth().height(8.dp)) {
                    val path = Path()
                    val toothW = 14f
                    var x = 0f
                    path.moveTo(0f, 0f)
                    while (x < size.width) {
                        path.lineTo(x + toothW * 0.5f, size.height)
                        path.lineTo(x + toothW, 0f)
                        x += toothW
                    }
                    drawPath(path, color = SpatialGlassPalette.ThermalInk.copy(alpha = 0.16f))
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "SUNMAO · 小票机",
                    style = PicoTheme.typography.titleSmall.copy(
                        fontSize = 18.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = SpatialGlassPalette.ThermalInk,
                    maxLines = 1,
                )
                Spacer(modifier = Modifier.height(6.dp))
                for ((item, price) in state.items.take(5)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = item,
                            style = PicoTheme.typography.bodyMedium.copy(
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Medium,
                                fontFamily = FontFamily.Monospace,
                            ),
                            color = SpatialGlassPalette.ThermalInk,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = price,
                            style = PicoTheme.typography.bodyMedium.copy(
                                fontSize = 18.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = SpatialGlassPalette.ThermalInk,
                            maxLines = 1,
                        )
                    }
                }
            }

            Column(modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(SpatialGlassPalette.ThermalInk.copy(alpha = 0.28f)),
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = state.headline,
                    style = PicoTheme.typography.titleSmall.copy(
                        fontSize = 19.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = SpatialGlassPalette.ThermalInk,
                    maxLines = 1,
                )
            }
        }
    }
}

/**
 * 4. Lasting Wood Chime Room Widget — 5 resonant pentatonic marimba bars glowing on each pulse.
 */
@Composable
fun WoodChimeWidgetView(state: WoodChimeWidgetUiState) {
    val barLabels = listOf("C", "D", "E", "G", "A")
    val barHeights = listOf(1.0f, 0.88f, 0.78f, 0.68f, 0.58f)

    PicoTheme {
        GlassPanelFrame(
            cornerRadius = 24.dp,
            scrimAlpha = 0.72f,
            highlightAccent = SpatialGlassPalette.GoldTenon,
        ) {
            Column(
                modifier = Modifier.fillMaxSize().padding(14.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "木琴共鸣",
                        style = PicoTheme.typography.titleSmall.copy(fontSize = 22.sp, fontWeight = FontWeight.Bold),
                        color = SpatialGlassPalette.TextPrimary,
                        maxLines = 1,
                    )
                    Text(
                        text = "${state.noteName} · ${state.freqHz.toInt()}Hz",
                        style = PicoTheme.typography.labelMedium.copy(
                            fontSize = 20.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = FontFamily.Monospace,
                        ),
                        color = SpatialGlassPalette.GoldTenon,
                        maxLines = 1,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth().weight(1f).padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    barLabels.forEachIndexed { idx, lbl ->
                        val active = idx == state.activeBarIndex
                        Column(
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            verticalArrangement = Arrangement.Bottom,
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .fillMaxHeight(barHeights[idx])
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(
                                        if (active) SpatialGlassPalette.GoldTenon
                                        else Color(0xFF6B4226).copy(alpha = 0.85f)
                                    )
                                    .border(
                                        width = if (active) 2.dp else 1.dp,
                                        color = if (active) Color.White else Color.White.copy(alpha = 0.20f),
                                        shape = RoundedCornerShape(8.dp),
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = lbl,
                                    style = PicoTheme.typography.titleSmall.copy(
                                        fontSize = 22.sp,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                    color = if (active) SpatialGlassPalette.ObsidianTint else Color.White,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Semi-transparent Ghost Blueprint Outline guiding newcomers to complete each Apprentice Blueprint.
 */
@Composable
fun GhostBlueprintView(
    state: GhostBlueprintUiState,
    onSeatGhost: () -> Unit,
) {
    if (!state.visible) return
    val accent = when (state.tenonType) {
        PortType.TABLE -> SpatialGlassPalette.GoldTenon
        PortType.IMAGE -> SpatialGlassPalette.PurpleGlow
        PortType.NUMBER -> SpatialGlassPalette.BlueGlow
    }

    PicoTheme {
        GlassPanelFrame(
            cornerRadius = 26.dp,
            scrimAlpha = 0.36f,
            highlightAccent = accent,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable { onSeatGhost() }
                    .padding(18.dp)
                    .semantics { contentDescription = "入榫幽灵框 ${state.targetTitle}" },
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(accent.copy(alpha = 0.24f))
                        .border(1.5.dp, accent, RoundedCornerShape(10.dp))
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                ) {
                    Text(
                        text = "图谱 ${state.blueprintIndex} · ${state.tenonType.shapeZh}",
                        style = PicoTheme.typography.labelLarge.copy(fontSize = 18.sp, fontWeight = FontWeight.SemiBold),
                        color = Color.White,
                        maxLines = 1,
                    )
                }
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = state.targetTitle,
                    style = PicoTheme.typography.headlineSmall.copy(fontSize = 28.sp, fontWeight = FontWeight.Bold),
                    color = Color.White,
                    maxLines = 1,
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "轻点此框或从工具箱拖入",
                    style = PicoTheme.typography.bodyMedium.copy(fontSize = 18.sp, fontWeight = FontWeight.Medium),
                    color = SpatialGlassPalette.TextPrimary,
                    maxLines = 1,
                )
            }
        }
    }
}

private val BrushedBrassFrameBrush = Brush.linearGradient(
    colors = listOf(
        Color(0xFFF3D58D),
        Color(0xFFC59442),
        Color(0xFF7B5620),
        Color(0xFFE7C26E),
    ),
)

private val BronzePlaqueSurfaceBrush = Brush.verticalGradient(
    colors = listOf(
        Color(0xFF1F160E),
        Color(0xFF130D08),
        Color(0xFF1B120B),
    ),
)

/**
 * 5. Brushed-Brass Gallery Nameplate mounted flush on the front face of the Carved Walnut Plinth.
 * Engineered with bold, high-contrast typography legible at 2m in 1440p stills.
 */
@Composable
fun PlinthNameplateView(state: PlinthNameplateUiState) {
    if (!state.visible) return
    val dotColor = if (state.isActiveRunning) {
        if (state.pulseOn) Color(0xFF34D399) else Color(0xFFFFC53D)
    } else {
        Color(0xFFD99E4E)
    }

    PicoTheme {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(14.dp))
                .background(BrushedBrassFrameBrush)
                .padding(4.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(10.dp))
                    .background(BronzePlaqueSurfaceBrush)
                    .border(
                        width = 1.5.dp,
                        color = Color(0xFFF3D58D).copy(alpha = 0.65f),
                        shape = RoundedCornerShape(10.dp),
                    )
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Live brushed-brass + emerald pulse indicator rivet
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(dotColor.copy(alpha = 0.28f))
                        .border(2.dp, dotColor, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(dotColor),
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = state.title,
                        style = PicoTheme.typography.headlineSmall.copy(
                            fontSize = 30.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.0.sp,
                        ),
                        color = Color(0xFFFFF2CE),
                        maxLines = 1,
                    )
                    Text(
                        text = state.subtitle,
                        style = PicoTheme.typography.titleSmall.copy(
                            fontSize = 23.sp,
                            fontWeight = FontWeight.Medium,
                            fontFamily = FontFamily.Monospace,
                        ),
                        color = Color(0xFFE5BA68),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
