package com.oliverluo.sunmao.ui

import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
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
import com.oliverluo.sunmao.graph.CardCatalog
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

private val WidgetWalnutBrassRim = Brush.linearGradient(
    colors = listOf(
        Color(0xFFF0CB7B),
        Color(0xFFA86F38),
        Color(0xFF532F18),
        Color(0xFFD9A052),
    ),
)

private val CottonMatPaperBrush = Brush.verticalGradient(
    colors = listOf(
        SpatialGlassPalette.ThermalPaperTop,
        SpatialGlassPalette.ThermalPaperMid,
        SpatialGlassPalette.ThermalPaperBottom,
    ),
)

private fun DrawScope.drawWalnutBrassWidgetFrame(
    cornerRadiusPx: Float,
    accent: Color,
) {
    val outerShadowW = 1.4.dp.toPx()
    drawRoundRect(
        color = Color(0xFF070504).copy(alpha = 0.72f),
        topLeft = Offset(outerShadowW * 0.5f, outerShadowW * 0.5f),
        size = Size(size.width - outerShadowW, size.height - outerShadowW),
        cornerRadius = CornerRadius(cornerRadiusPx, cornerRadiusPx),
        style = Stroke(width = outerShadowW),
    )
    val frameW = 3.0.dp.toPx()
    val frameOff = frameW * 0.5f + 0.4.dp.toPx()
    drawRoundRect(
        brush = WidgetWalnutBrassRim,
        topLeft = Offset(frameOff, frameOff),
        size = Size(size.width - frameOff * 2f, size.height - frameOff * 2f),
        cornerRadius = CornerRadius((cornerRadiusPx - 1.dp.toPx()).coerceAtLeast(4f), (cornerRadiusPx - 1.dp.toPx()).coerceAtLeast(4f)),
        style = Stroke(width = frameW),
    )
    val bevelInset = frameW + 2.dp.toPx()
    drawRoundRect(
        brush = Brush.verticalGradient(
            colors = listOf(
                Color(0xFFFFE7BE).copy(alpha = 0.34f),
                accent.copy(alpha = 0.24f),
                Color.Black.copy(alpha = 0.42f),
            )
        ),
        topLeft = Offset(bevelInset, bevelInset),
        size = Size(size.width - bevelInset * 2f, size.height - bevelInset * 2f),
        cornerRadius = CornerRadius((cornerRadiusPx - bevelInset * 0.6f).coerceAtLeast(4f), (cornerRadiusPx - bevelInset * 0.6f).coerceAtLeast(4f)),
        style = Stroke(width = 1.1.dp.toPx()),
    )
    // 4 machined brushed-brass corner inlay rivets
    val rivetInset = 11.dp.toPx()
    val rivetR = 2.4.dp.toPx()
    val corners = arrayOf(
        Offset(rivetInset, rivetInset),
        Offset(size.width - rivetInset, rivetInset),
        Offset(rivetInset, size.height - rivetInset),
        Offset(size.width - rivetInset, size.height - rivetInset),
    )
    for (pt in corners) {
        drawCircle(color = Color(0xFF0A0705).copy(alpha = 0.78f), radius = rivetR + 1.dp.toPx(), center = pt)
        drawCircle(color = SpatialGlassPalette.BrushedBrassLight, radius = rivetR, center = pt)
    }
}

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
            scrimAlpha = 0.95f,
            highlightAccent = SpatialGlassPalette.PurpleGlow,
            modifier = Modifier.drawWithContent {
                drawContent()
                drawWalnutBrassWidgetFrame(24.dp.toPx(), SpatialGlassPalette.PurpleGlow)
            },
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(13.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(CottonMatPaperBrush)
                    .border(1.2.dp, Color(0xFFB5A082).copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF0A1417))
                        .border(1.5.dp, SpatialGlassPalette.ThermalInk.copy(alpha = 0.24f), RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    // Darkened ambient extension fills horizontal margins without cropping the central mandala
                    Image(
                        bitmap = bitmap,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        filterQuality = FilterQuality.High,
                        modifier = Modifier.fillMaxSize().alpha(0.36f),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0xFF061013).copy(alpha = 0.44f)),
                    )
                    // Full uncropped 1:1 symmetrical kaleidoscope centerpiece framed cleanly in fine gold
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .aspectRatio(1f)
                            .border(1.dp, SpatialGlassPalette.BrushedBrassLight.copy(alpha = 0.50f)),
                    ) {
                        Image(
                            bitmap = bitmap,
                            contentDescription = "空间壁画 ${state.title}",
                            contentScale = ContentScale.Fit,
                            filterQuality = FilterQuality.High,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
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
                        color = SpatialGlassPalette.ThermalInkMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/**
 * 2. Lasting Desk Gauge Room Widget — Dieter Rams × Chinese woodworking brushed-slate & brass
 *    inlay dial instrument with precision calibration ticks and unobstructed digital readout.
 */
@Composable
fun DeskGaugeWidgetView(state: DeskGaugeWidgetUiState) {
    val span = (state.maxHint - state.minHint).coerceAtLeast(1.0)
    val targetFrac = ((state.value - state.minHint) / span).toFloat().coerceIn(0f, 1f)
    val frac by animateFloatAsState(
        targetValue = targetFrac,
        animationSpec = tween(durationMillis = 260),
        label = "deskGaugeFrac",
    )

    PicoTheme {
        GlassPanelFrame(
            cornerRadius = 24.dp,
            scrimAlpha = 0.95f,
            highlightAccent = SpatialGlassPalette.BlueGlow,
            modifier = Modifier.drawWithContent {
                drawContent()
                drawWalnutBrassWidgetFrame(24.dp.toPx(), SpatialGlassPalette.BlueGlow)
            },
        ) {
            Column(
                modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(SpatialGlassPalette.BlueGlow),
                    )
                    Text(
                        text = state.label,
                        style = PicoTheme.typography.titleSmall.copy(
                            fontSize = 20.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.8.sp,
                        ),
                        color = SpatialGlassPalette.TextPrimary,
                        maxLines = 1,
                    )
                }

                Box(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    Canvas(modifier = Modifier.fillMaxSize().padding(6.dp)) {
                        val c = Offset(size.width * 0.5f, size.height * 0.52f)
                        val dialR = size.minDimension * 0.47f

                        // Recessed matte brushed-slate instrument dial well
                        drawCircle(
                            brush = Brush.radialGradient(
                                colorStops = arrayOf(
                                    0.00f to Color(0xFF211C19),
                                    0.68f to Color(0xFF141110),
                                    0.94f to Color(0xFF0C0A09),
                                    1.00f to Color(0xFF070606),
                                ),
                                center = c,
                                radius = dialR,
                            ),
                            radius = dialR,
                            center = c,
                        )
                        // Double brushed-brass outer bezel craft ring
                        drawCircle(
                            brush = WidgetWalnutBrassRim,
                            radius = dialR,
                            center = c,
                            style = Stroke(width = 2.6.dp.toPx()),
                        )
                        drawCircle(
                            color = SpatialGlassPalette.BrushedBrassLight.copy(alpha = 0.30f),
                            radius = dialR - 3.6.dp.toPx(),
                            center = c,
                            style = Stroke(width = 0.9.dp.toPx()),
                        )

                        // Precision Dieter Rams radial calibration ticks around the 240° sweep
                        val tickCount = 24
                        for (i in 0..tickCount) {
                            val isMajor = i % 4 == 0
                            val deg = 150.0 + (240.0 * i / tickCount.toDouble())
                            val rad = deg * PI / 180.0
                            val cosA = cos(rad).toFloat()
                            val sinA = sin(rad).toFloat()
                            val outerR = dialR - 5.5.dp.toPx()
                            val innerR = outerR - (if (isMajor) 7.5.dp.toPx() else 4.dp.toPx())
                            drawLine(
                                color = if (isMajor) {
                                    SpatialGlassPalette.BrushedBrassLight.copy(alpha = 0.78f)
                                } else {
                                    Color(0xFFF3E7D2).copy(alpha = 0.28f)
                                },
                                start = Offset(c.x + cosA * innerR, c.y + sinA * innerR),
                                end = Offset(c.x + cosA * outerR, c.y + sinA * outerR),
                                strokeWidth = if (isMajor) 1.8.dp.toPx() else 1.0.dp.toPx(),
                                cap = StrokeCap.Round,
                            )
                        }

                        // Recessed track groove & layered luminous cyan arc
                        val arcR = dialR * 0.78f
                        val arcTopLeft = Offset(c.x - arcR, c.y - arcR)
                        val arcSize = Size(arcR * 2f, arcR * 2f)
                        val trackStroke = 9.5.dp.toPx()
                        drawArc(
                            color = Color(0xFF0A0807).copy(alpha = 0.85f),
                            startAngle = 150f,
                            sweepAngle = 240f,
                            useCenter = false,
                            topLeft = arcTopLeft,
                            size = arcSize,
                            style = Stroke(width = trackStroke + 3.dp.toPx(), cap = StrokeCap.Round),
                        )
                        drawArc(
                            color = Color(0xFFEAD9BE).copy(alpha = 0.14f),
                            startAngle = 150f,
                            sweepAngle = 240f,
                            useCenter = false,
                            topLeft = arcTopLeft,
                            size = arcSize,
                            style = Stroke(width = trackStroke * 0.78f, cap = StrokeCap.Round),
                        )
                        drawArc(
                            color = SpatialGlassPalette.BlueGlow.copy(alpha = 0.28f),
                            startAngle = 150f,
                            sweepAngle = 240f * frac,
                            useCenter = false,
                            topLeft = arcTopLeft,
                            size = arcSize,
                            style = Stroke(width = trackStroke + 4.dp.toPx(), cap = StrokeCap.Round),
                        )
                        drawArc(
                            brush = Brush.sweepGradient(
                                colorStops = arrayOf(
                                    0.00f to Color(0xFF7CE2FF),
                                    0.45f to SpatialGlassPalette.BlueGlow,
                                    0.85f to Color(0xFF38BDF8),
                                    1.00f to Color(0xFF9CEBFF),
                                ),
                                center = c,
                            ),
                            startAngle = 150f,
                            sweepAngle = 240f * frac,
                            useCenter = false,
                            topLeft = arcTopLeft,
                            size = arcSize,
                            style = Stroke(width = trackStroke * 0.78f, cap = StrokeCap.Round),
                        )

                        // Delicate inner concentric brass hairline ring framing the center readout cleanly
                        drawCircle(
                            color = SpatialGlassPalette.BrushedBrassMain.copy(alpha = 0.34f),
                            radius = dialR * 0.56f,
                            center = c,
                            style = Stroke(width = 1.dp.toPx()),
                        )

                        // Sleek peripheral brushed-brass index needle riding along the outer arc
                        // so the central digital readout stays 100% unobstructed!
                        val rad = (150.0 + 240.0 * frac) * PI / 180.0
                        val cosN = cos(rad).toFloat()
                        val sinN = sin(rad).toFloat()
                        val needleInnerR = dialR * 0.62f
                        val needleOuterR = dialR * 0.94f
                        val pStart = Offset(c.x + cosN * needleInnerR, c.y + sinN * needleInnerR)
                        val pEnd = Offset(c.x + cosN * needleOuterR, c.y + sinN * needleOuterR)
                        drawLine(
                            color = Color.Black.copy(alpha = 0.65f),
                            start = Offset(pStart.x + 1.5f, pStart.y + 2f),
                            end = Offset(pEnd.x + 1.5f, pEnd.y + 2f),
                            strokeWidth = 6.dp.toPx(),
                            cap = StrokeCap.Round,
                        )
                        drawLine(
                            color = SpatialGlassPalette.GoldTenon,
                            start = pStart,
                            end = pEnd,
                            strokeWidth = 4.2.dp.toPx(),
                            cap = StrokeCap.Round,
                        )
                        drawCircle(
                            color = SpatialGlassPalette.BrushedBrassLight,
                            radius = 3.8.dp.toPx(),
                            center = Offset(c.x + cosN * arcR, c.y + sinN * arcR),
                        )
                    }
                    Text(
                        text = "${state.unit}${formatCleanNumber(state.value)}",
                        style = PicoTheme.typography.headlineLarge.copy(
                            fontSize = 39.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = SpatialGlassPalette.TextPrimary,
                    )
                }
            }
        }
    }
}

private fun buildSerratedReceiptPath(
    left: Float,
    top: Float,
    right: Float,
    bottom: Float,
    toothWidth: Float,
    toothHeight: Float,
): Path {
    val path = Path()
    val width = (right - left).coerceAtLeast(1f)
    val teeth = (width / toothWidth).toInt().coerceAtLeast(6)
    val step = width / teeth.toFloat()

    // Top serrated perforation edge (left -> right)
    path.moveTo(left, top + toothHeight)
    for (i in 0 until teeth) {
        val xMid = left + (i + 0.5f) * step
        val xEnd = left + (i + 1f) * step
        path.lineTo(xMid, top)
        path.lineTo(xEnd, top + toothHeight)
    }
    // Right paper edge
    path.lineTo(right, bottom - toothHeight)
    // Bottom serrated perforation edge (right -> left)
    for (i in teeth - 1 downTo 0) {
        val xMid = left + (i + 0.5f) * step
        val xStart = left + i * step
        path.lineTo(xMid, bottom)
        path.lineTo(xStart, bottom - toothHeight)
    }
    path.close()
    return path
}

/**
 * 3. Lasting Thermal Receipt Strip Room Widget — tactile warm ivory cotton paper (#F8F4EB -> #E9E0CF)
 *    with crisp top & bottom serrated perforation notches, soft ambient drop shadow, fine micro-rules,
 *    and deep charcoal-espresso monospace thermal ink.
 */
@Composable
fun ReceiptWidgetView(state: ReceiptWidgetUiState) {
    PicoTheme {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    val padH = 6.dp.toPx()
                    val padTop = 4.dp.toPx()
                    val padBot = 8.dp.toPx()
                    val toothW = 11.dp.toPx()
                    val toothH = 5.5.dp.toPx()
                    val left = padH
                    val right = size.width - padH
                    val top = padTop
                    val bottom = size.height - padBot

                    val paperPath = buildSerratedReceiptPath(left, top, right, bottom, toothW, toothH)

                    // Multi-layer soft ambient drop shadow so the cotton receipt physically floats in MR
                    translate(left = 3.dp.toPx(), top = 5.5.dp.toPx()) {
                        drawPath(paperPath, color = Color(0xFF0A0806).copy(alpha = 0.22f))
                    }
                    translate(left = 1.5.dp.toPx(), top = 3.dp.toPx()) {
                        drawPath(paperPath, color = Color(0xFF0A0806).copy(alpha = 0.28f))
                    }

                    // Warm ivory cotton-paper vertical fill gradient
                    drawPath(
                        path = paperPath,
                        brush = Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.00f to SpatialGlassPalette.ThermalPaperTop,
                                0.45f to SpatialGlassPalette.ThermalPaperMid,
                                1.00f to SpatialGlassPalette.ThermalPaperBottom,
                            ),
                            startY = top,
                            endY = bottom,
                        ),
                    )
                    // Subtle warm paper crease & cotton-fiber horizontal micro-rules
                    val fiberStep = 9.dp.toPx()
                    var fy = top + toothH + 10.dp.toPx()
                    var fIdx = 0
                    while (fy < bottom - toothH - 8.dp.toPx()) {
                        drawLine(
                            color = Color(0xFF8A775D).copy(alpha = if (fIdx % 2 == 0) 0.055f else 0.03f),
                            start = Offset(left + 4.dp.toPx(), fy),
                            end = Offset(right - 4.dp.toPx(), fy),
                            strokeWidth = 0.8.dp.toPx(),
                        )
                        fy += fiberStep
                        fIdx++
                    }
                    // Crisp warm edge highlight along top fold + fine contour outline
                    drawPath(
                        path = paperPath,
                        color = Color(0xFF8C7A62).copy(alpha = 0.42f),
                        style = Stroke(width = 1.1.dp.toPx()),
                    )
                }
                .padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 18.dp),
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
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
                        Text(
                            text = "NO.04",
                            style = PicoTheme.typography.labelMedium.copy(
                                fontSize = 14.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = SpatialGlassPalette.ThermalInkMuted,
                            maxLines = 1,
                        )
                    }
                    Spacer(modifier = Modifier.height(5.dp))
                    // Crisp double thermal receipt header rule
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.5.dp)
                            .background(SpatialGlassPalette.ThermalInk.copy(alpha = 0.62f)),
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(0.8.dp)
                            .background(SpatialGlassPalette.ThermalInk.copy(alpha = 0.30f)),
                    )
                    Spacer(modifier = Modifier.height(6.dp))

                    val shownItems = state.items.take(5)
                    shownItems.forEachIndexed { idx, (item, price) ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 2.5.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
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
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = SpatialGlassPalette.ThermalInk,
                                maxLines = 1,
                            )
                        }
                        if (idx < shownItems.lastIndex) {
                            Canvas(modifier = Modifier.fillMaxWidth().height(1.dp)) {
                                drawLine(
                                    color = SpatialGlassPalette.ThermalInkMuted.copy(alpha = 0.30f),
                                    start = Offset(0f, 0.5f),
                                    end = Offset(size.width, 0.5f),
                                    strokeWidth = 0.9.dp.toPx(),
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 4f)),
                                )
                            }
                        }
                    }
                }

                Column(modifier = Modifier.fillMaxWidth()) {
                    Canvas(modifier = Modifier.fillMaxWidth().height(2.dp)) {
                        drawLine(
                            color = SpatialGlassPalette.ThermalInk.copy(alpha = 0.52f),
                            start = Offset(0f, 1f),
                            end = Offset(size.width, 1f),
                            strokeWidth = 1.2.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 4f)),
                        )
                    }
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
}

/**
 * 4. Lasting Wood Chime Room Widget — 5 oiled rosewood/padauk pentatonic marimba tone bars
 *    mounted with dual brushed-brass resonator pins inside a walnut lacquer frame.
 */
@Composable
fun WoodChimeWidgetView(state: WoodChimeWidgetUiState) {
    val barLabels = CardCatalog.woodChimeBarLabels
    val barHeights = listOf(1.0f, 0.88f, 0.78f, 0.68f, 0.58f)
    val strikeFlash = remember { Animatable(0f) }
    LaunchedEffect(state.pulseCounter) {
        if (state.pulseCounter > 0L) {
            strikeFlash.snapTo(1f)
            strikeFlash.animateTo(0f, animationSpec = tween(durationMillis = 160))
        }
    }
    val flash = strikeFlash.value
    val activeBarBrush = Brush.verticalGradient(
        colors = listOf(
            Color(0xFFFFF4C2).copy(alpha = 0.88f + 0.12f * flash),
            SpatialGlassPalette.GoldTenon,
            Color(0xFFD99124),
        )
    )
    val idleRosewoodBrush = Brush.verticalGradient(
        colors = listOf(
            Color(0xFF7E4D2D),
            Color(0xFF5A331C),
            Color(0xFF3E2212),
        )
    )

    PicoTheme {
        GlassPanelFrame(
            cornerRadius = 24.dp,
            scrimAlpha = 0.95f,
            highlightAccent = SpatialGlassPalette.GoldTenon,
            modifier = Modifier.drawWithContent {
                drawContent()
                drawWalnutBrassWidgetFrame(24.dp.toPx(), SpatialGlassPalette.GoldTenon)
            },
        ) {
            Column(
                modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp),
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
                    modifier = Modifier.fillMaxWidth().weight(1f).padding(top = 8.dp, bottom = 4.dp),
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
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(if (active) activeBarBrush else idleRosewoodBrush)
                                    .border(
                                        width = if (active) (2.0f + 1.4f * flash).dp else 1.2.dp,
                                        color = if (active) Color(0xFFFFFBE6) else SpatialGlassPalette.BrushedBrassMain.copy(alpha = 0.42f),
                                        shape = RoundedCornerShape(9.dp),
                                    )
                                    .padding(vertical = 6.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                // Dual acoustic marimba brass mounting pins (top & bottom)
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopCenter)
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(if (active) Color(0xFF4A2C0E) else SpatialGlassPalette.BrushedBrassLight.copy(alpha = 0.85f)),
                                )
                                Text(
                                    text = lbl,
                                    style = PicoTheme.typography.titleSmall.copy(
                                        fontSize = 22.sp,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                    color = if (active) Color(0xFF1A120B) else SpatialGlassPalette.TextPrimary,
                                )
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(if (active) Color(0xFF4A2C0E) else SpatialGlassPalette.BrushedBrassLight.copy(alpha = 0.85f)),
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
            scrimAlpha = 0.70f,
            highlightAccent = accent,
            modifier = Modifier.drawWithContent {
                drawContent()
                drawRoundRect(
                    color = accent.copy(alpha = 0.94f),
                    topLeft = Offset(3.dp.toPx(), 3.dp.toPx()),
                    size = Size(size.width - 6.dp.toPx(), size.height - 6.dp.toPx()),
                    cornerRadius = CornerRadius(23.dp.toPx(), 23.dp.toPx()),
                    style = Stroke(
                        width = 2.8.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(16f, 10f)),
                    ),
                )
            },
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable { onSeatGhost() }
                    .padding(horizontal = 18.dp, vertical = 14.dp)
                    .semantics { contentDescription = "入榫幽灵框 ${state.targetTitle}" },
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(accent.copy(alpha = 0.28f))
                        .border(1.5.dp, accent, RoundedCornerShape(10.dp))
                        .padding(horizontal = 14.dp, vertical = 5.dp),
                ) {
                    Text(
                        text = "图谱 ${state.blueprintIndex} · ${state.tenonType.shapeZh}",
                        style = PicoTheme.typography.labelLarge.copy(fontSize = 18.sp, fontWeight = FontWeight.SemiBold),
                        color = Color.White,
                        maxLines = 1,
                    )
                }

                // Minimalist target silhouette (compact dial for SINK_GAUGE, geometric tenon silhouette for others)
                Canvas(modifier = Modifier.size(66.dp)) {
                    val c = Offset(size.width * 0.5f, size.height * 0.52f)
                    val r = size.minDimension * 0.42f
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(accent.copy(alpha = 0.28f), Color.Transparent),
                            center = c,
                            radius = size.minDimension * 0.52f,
                        ),
                        radius = size.minDimension * 0.52f,
                        center = c,
                    )
                    if (state.targetDefId == CardCatalog.SINK_GAUGE) {
                        drawArc(
                            color = accent.copy(alpha = 0.92f),
                            startAngle = 150f,
                            sweepAngle = 240f,
                            useCenter = false,
                            topLeft = Offset(c.x - r, c.y - r),
                            size = Size(r * 2f, r * 2f),
                            style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round),
                        )
                        val needleRad = 305.0 * PI / 180.0
                        drawLine(
                            color = SpatialGlassPalette.GoldTenon,
                            start = c,
                            end = Offset(
                                c.x + (cos(needleRad) * r * 0.85f).toFloat(),
                                c.y + (sin(needleRad) * r * 0.85f).toFloat(),
                            ),
                            strokeWidth = 3.2.dp.toPx(),
                            cap = StrokeCap.Round,
                        )
                        drawCircle(color = Color.White, radius = 3.5.dp.toPx(), center = c)
                    } else {
                        when (state.tenonType) {
                            PortType.TABLE -> drawRoundRect(
                                color = accent.copy(alpha = 0.92f),
                                topLeft = Offset(c.x - r * 0.82f, c.y - r * 0.82f),
                                size = Size(r * 1.64f, r * 1.64f),
                                cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                                style = Stroke(width = 3.5.dp.toPx()),
                            )
                            PortType.IMAGE -> rotate(degrees = 45f, pivot = c) {
                                drawRoundRect(
                                    color = accent.copy(alpha = 0.92f),
                                    topLeft = Offset(c.x - r * 0.72f, c.y - r * 0.72f),
                                    size = Size(r * 1.44f, r * 1.44f),
                                    cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
                                    style = Stroke(width = 3.5.dp.toPx()),
                                )
                            }
                            PortType.NUMBER -> drawCircle(
                                color = accent.copy(alpha = 0.92f),
                                radius = r * 0.85f,
                                center = c,
                                style = Stroke(width = 3.5.dp.toPx()),
                            )
                        }
                    }
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = state.targetTitle,
                        style = PicoTheme.typography.headlineSmall.copy(fontSize = 27.sp, fontWeight = FontWeight.Bold),
                        color = Color.White,
                        maxLines = 1,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "点一下，接通${state.targetTitle}",
                        style = PicoTheme.typography.titleSmall.copy(fontSize = 19.sp, fontWeight = FontWeight.SemiBold),
                        color = accent,
                        maxLines = 1,
                    )
                }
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
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // Live brushed-brass + emerald pulse indicator rivet
                Box(
                    modifier = Modifier
                        .size(16.dp)
                        .clip(CircleShape)
                        .background(dotColor.copy(alpha = 0.28f))
                        .border(1.8.dp, dotColor, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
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
                            fontSize = 26.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.6.sp,
                        ),
                        color = Color(0xFFFFF2CE),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = state.subtitle,
                        style = PicoTheme.typography.titleSmall.copy(
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Medium,
                            fontFamily = FontFamily.Monospace,
                        ),
                        color = Color(0xFFE5BA68),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
