package com.oliverluo.sunmao.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oliverluo.spatialkit.GlassPanelFrame
import com.oliverluo.spatialkit.SpatialGlassPalette
import com.oliverluo.sunmao.graph.CardCatalog
import com.oliverluo.sunmao.graph.DataValue
import com.oliverluo.sunmao.graph.EditableTableRow
import com.oliverluo.sunmao.graph.PortType
import com.oliverluo.sunmao.scene.CardSlotUiState
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.platform.LengthUnit
import com.pico.spatial.ui.platform.LocalPhysicalLengthConverter
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

private val CarvedWalnutFrameBrush = Brush.linearGradient(
    colors = listOf(
        Color(0xFFE9BA6E), // brushed brass-amber top-left gleam
        Color(0xFFA46A34), // hand-rubbed oiled walnut
        Color(0xFF4D2B16), // deep aged walnut shadow
        Color(0xFFD59B50), // lower-right burnished brass glint
        Color(0xFF6B3E20), // warm rosewood return
    ),
)
private val MiterJoineryGold = Color(0xFFE3AC58)
private val HeaderWalnutBrassBrush = Brush.horizontalGradient(
    colors = listOf(
        Color(0xFF4B301E).copy(alpha = 0.86f),
        Color(0xFF362216).copy(alpha = 0.84f),
        Color(0xFF281911).copy(alpha = 0.88f),
    ),
)
private val CardRowLacquerBg = Color(0xFF2B211C).copy(alpha = 0.82f)
private val CardRowLacquerBorder = Color(0xFFD99E4E).copy(alpha = 0.20f)

private fun resolveCardSemanticAccent(state: CardSlotUiState): Color {
    val group = CardCatalog.byId(state.definitionId)?.primaryTenonGroup
        ?: state.outputType
        ?: state.inputPorts.firstOrNull()
        ?: PortType.NUMBER
    return when (group) {
        PortType.TABLE -> SpatialGlassPalette.GoldTenon
        PortType.IMAGE -> SpatialGlassPalette.PurpleGlow
        PortType.NUMBER -> SpatialGlassPalette.BlueGlow
    }
}

/**
 * Tactile warm charcoal-walnut lacquer spatial card UI with brushed-brass header bar,
 * semantic category trim, procedural drafting dot-grid & wood-lacquer micro-grain,
 * and stepped mortise-tenon (榫卯) geometric corner joinery accents.
 */
@Composable
fun SunMaoCardView(
    state: CardSlotUiState?,
    onDragStart: () -> Unit,
    onDragMeters: (dx: Float, dy: Float) -> Unit,
    onDragEnd: () -> Unit,
    onCycleParam: () -> Unit,
    onAdjustDial: (Double) -> Unit,
    onToggleTimer: () -> Unit,
    onResetTimer: () -> Unit,
    onAdjustTableRow: (rowIndex: Int, delta: Double) -> Unit,
) {
    if (state == null) return

    val density = LocalDensity.current
    val converter = LocalPhysicalLengthConverter.current
    val contentAlpha = if (state.isStale) 0.42f else 1f
    val semanticAccent = if (state.isStale) SpatialGlassPalette.CrimsonAlert else resolveCardSemanticAccent(state)

    PicoTheme {
        GlassPanelFrame(
            cornerRadius = 24.dp,
            scrimAlpha = 0.94f,
            highlightAccent = if (state.isStale) SpatialGlassPalette.CrimsonAlert else null,
            modifier = Modifier.drawWithContent {
                val cr = CornerRadius(24.dp.toPx(), 24.dp.toPx())

                // 1. Subtle oiled-walnut lacquer micro-grain sheen & fine Dieter Rams drafting dot-grid
                drawRoundRect(
                    brush = Brush.linearGradient(
                        colorStops = arrayOf(
                            0.00f to Color(0xFFD99E4E).copy(alpha = 0.085f),
                            0.24f to Color(0xFFB3763B).copy(alpha = 0.025f),
                            0.55f to Color.Transparent,
                            0.85f to semanticAccent.copy(alpha = 0.045f),
                            1.00f to Color.Black.copy(alpha = 0.24f),
                        ),
                        start = Offset.Zero,
                        end = Offset(size.width, size.height),
                    ),
                    cornerRadius = cr,
                )
                // Ultra-light horizontal lacquer wood-grain hairlines
                val grainStepY = 14.dp.toPx()
                var gy = 18.dp.toPx()
                var gIdx = 0
                while (gy < size.height - 14.dp.toPx()) {
                    val alpha = if (gIdx % 2 == 0) 0.028f else 0.016f
                    drawLine(
                        color = Color(0xFFE7BA7B).copy(alpha = alpha),
                        start = Offset(12.dp.toPx(), gy),
                        end = Offset(size.width - 12.dp.toPx(), gy),
                        strokeWidth = 1.dp.toPx(),
                    )
                    gy += grainStepY
                    gIdx++
                }
                // Fine architectural drafting dot-matrix inside main card work field (below header)
                val dotSpacing = 18.dp.toPx()
                val dotRadius = 0.9.dp.toPx()
                val dotColor = Color(0xFFF0DEC2).copy(alpha = if (state.isStale) 0.03f else 0.072f)
                val dotStartX = 24.dp.toPx()
                val dotEndX = size.width - 24.dp.toPx()
                val dotStartY = 72.dp.toPx()
                val dotEndY = size.height - 20.dp.toPx()
                var dy = dotStartY
                while (dy <= dotEndY) {
                    var dx = dotStartX
                    while (dx <= dotEndX) {
                        drawCircle(color = dotColor, radius = dotRadius, center = Offset(dx, dy))
                        dx += dotSpacing
                    }
                    dy += dotSpacing
                }

                // 2. Render Compose card content cleanly above the textured lacquer base
                drawContent()

                // 3. Double-bevel oiled-walnut & brushed-brass outer frame + stepped mortise-tenon corners
                val outerShadowW = 1.4.dp.toPx()
                drawRoundRect(
                    color = Color(0xFF070504).copy(alpha = 0.72f),
                    topLeft = Offset(outerShadowW * 0.5f, outerShadowW * 0.5f),
                    size = Size(size.width - outerShadowW, size.height - outerShadowW),
                    cornerRadius = cr,
                    style = Stroke(width = outerShadowW),
                )
                val frameW = 3.2.dp.toPx()
                val frameOff = frameW * 0.5f + 0.4.dp.toPx()
                drawRoundRect(
                    brush = CarvedWalnutFrameBrush,
                    topLeft = Offset(frameOff, frameOff),
                    size = Size(size.width - frameOff * 2f, size.height - frameOff * 2f),
                    cornerRadius = CornerRadius(23.dp.toPx(), 23.dp.toPx()),
                    style = Stroke(width = frameW),
                )
                // Crisp inner top bevel highlight catching warm gallery light
                val bevelInset = frameW + 2.dp.toPx()
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFFFFE5B8).copy(alpha = if (state.isStale) 0.14f else 0.34f),
                            Color(0xFF8C562E).copy(alpha = if (state.isStale) 0.12f else 0.30f),
                            Color.Black.copy(alpha = 0.40f),
                        )
                    ),
                    topLeft = Offset(bevelInset, bevelInset),
                    size = Size(size.width - bevelInset * 2f, size.height - bevelInset * 2f),
                    cornerRadius = CornerRadius(19.dp.toPx(), 19.dp.toPx()),
                    style = Stroke(width = 1.1.dp.toPx()),
                )

                // Stepped mortise-tenon geometric corner notches & brass tenon-key pins
                val inset = 7.5.dp.toPx()
                val arm = 18.dp.toPx()
                val notchStep = 5.dp.toPx()
                val strokeW = 2.2.dp.toPx()
                val cornerAlpha = if (state.isStale) 0.30f else 0.90f
                val miterColor = MiterJoineryGold.copy(alpha = cornerAlpha)
                val pinSize = 3.2.dp.toPx()

                val l = inset + 2f
                val t = inset + 2f
                val r = size.width - inset - 2f
                val b = size.height - inset - 2f

                // Top-left mortise-tenon notch
                drawLine(miterColor, Offset(l, t + arm), Offset(l, t), strokeW, StrokeCap.Round)
                drawLine(miterColor, Offset(l, t), Offset(l + arm, t), strokeW, StrokeCap.Round)
                drawLine(semanticAccent.copy(alpha = cornerAlpha * 0.72f), Offset(l + notchStep, t + notchStep), Offset(l + notchStep + 7.dp.toPx(), t + notchStep), 1.2.dp.toPx(), StrokeCap.Round)
                drawRect(color = miterColor, topLeft = Offset(l - 1f, t - 1f), size = Size(pinSize, pinSize))

                // Top-right mortise-tenon notch
                drawLine(miterColor, Offset(r - arm, t), Offset(r, t), strokeW, StrokeCap.Round)
                drawLine(miterColor, Offset(r, t), Offset(r, t + arm), strokeW, StrokeCap.Round)
                drawLine(semanticAccent.copy(alpha = cornerAlpha * 0.72f), Offset(r - notchStep - 7.dp.toPx(), t + notchStep), Offset(r - notchStep, t + notchStep), 1.2.dp.toPx(), StrokeCap.Round)
                drawRect(color = miterColor, topLeft = Offset(r - pinSize + 1f, t - 1f), size = Size(pinSize, pinSize))

                // Bottom-left mortise-tenon notch
                drawLine(miterColor, Offset(l, b - arm), Offset(l, b), strokeW, StrokeCap.Round)
                drawLine(miterColor, Offset(l, b), Offset(l + arm, b), strokeW, StrokeCap.Round)
                drawRect(color = miterColor, topLeft = Offset(l - 1f, b - pinSize + 1f), size = Size(pinSize, pinSize))

                // Bottom-right mortise-tenon notch
                drawLine(miterColor, Offset(r - arm, b), Offset(r, b), strokeW, StrokeCap.Round)
                drawLine(miterColor, Offset(r, b), Offset(r, b - arm), strokeW, StrokeCap.Round)
                drawRect(color = miterColor, topLeft = Offset(r - pinSize + 1f, b - pinSize + 1f), size = Size(pinSize, pinSize))
            },
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(contentAlpha)
                    .padding(start = 16.dp, end = 20.dp, top = 10.dp, bottom = 10.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                // Top grab bar (48dp height for ergonomic gaze-pinch drag) with brushed-brass & walnut header + semantic accent strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(HeaderWalnutBrassBrush)
                        .drawWithContent {
                            drawContent()
                            // Subtle brushed-brass top highlight & semantic category bottom accent trim
                            drawLine(
                                color = Color(0xFFFFE5B8).copy(alpha = 0.28f),
                                start = Offset(10.dp.toPx(), 1.dp.toPx()),
                                end = Offset(size.width - 10.dp.toPx(), 1.dp.toPx()),
                                strokeWidth = 1.dp.toPx(),
                            )
                            drawLine(
                                brush = Brush.horizontalGradient(
                                    colorStops = arrayOf(
                                        0.00f to semanticAccent.copy(alpha = 0.92f),
                                        0.38f to semanticAccent.copy(alpha = 0.56f),
                                        1.00f to MiterJoineryGold.copy(alpha = 0.24f),
                                    )
                                ),
                                start = Offset(4.dp.toPx(), size.height - 1.4.dp.toPx()),
                                end = Offset(size.width - 4.dp.toPx(), size.height - 1.4.dp.toPx()),
                                strokeWidth = 2.2.dp.toPx(),
                                cap = StrokeCap.Round,
                            )
                        }
                        .border(
                            width = 1.dp,
                            color = MiterJoineryGold.copy(alpha = 0.42f),
                            shape = RoundedCornerShape(12.dp),
                        )
                        .pointerInput(state.slotIndex, state.instanceId) {
                            detectDragGestures(
                                onDragStart = { onDragStart() },
                                onDragEnd = { onDragEnd() },
                                onDragCancel = { onDragEnd() },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    val dxM = with(density) {
                                        converter.dpToLength(dragAmount.x.toDp(), LengthUnit.Meters)
                                    }
                                    val dyM = with(density) {
                                        -converter.dpToLength(dragAmount.y.toDp(), LengthUnit.Meters)
                                    }
                                    onDragMeters(dxM, dyM)
                                },
                            )
                        }
                        .padding(start = 12.dp, end = 4.dp)
                        .semantics { contentDescription = "拖动卡片 ${state.title}" },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        modifier = Modifier.weight(1f, fill = false),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .width(4.5.dp)
                                .height(22.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(semanticAccent),
                        )
                        Text(
                            text = state.title,
                            style = PicoTheme.typography.titleMedium.copy(
                                fontSize = 22.sp,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = SpatialGlassPalette.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (state.isStale) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(SpatialGlassPalette.CrimsonAlert.copy(alpha = 0.32f))
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                            ) {
                                Text(
                                    text = "待连接",
                                    style = PicoTheme.typography.labelMedium.copy(
                                        fontSize = 17.sp,
                                        fontWeight = FontWeight.Medium,
                                    ),
                                    color = Color.White,
                                    maxLines = 1,
                                )
                            }
                        } else if (state.isCompound) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MiterJoineryGold.copy(alpha = 0.28f))
                                    .border(1.dp, MiterJoineryGold.copy(alpha = 0.80f), RoundedCornerShape(10.dp))
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                            ) {
                                Text(
                                    text = "鲁班块",
                                    style = PicoTheme.typography.labelMedium.copy(
                                        fontSize = 17.sp,
                                        fontWeight = FontWeight.Medium,
                                    ),
                                    color = Color(0xFFFFE5A3),
                                    maxLines = 1,
                                )
                            }
                        } else if (state.paramLabel != null && state.definitionId != CardCatalog.SRC_DIAL) {
                            Box(
                                modifier = Modifier
                                    .heightIn(min = 44.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(0xFF1A120D).copy(alpha = 0.66f))
                                    .border(1.dp, MiterJoineryGold.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                                    .clickable { onCycleParam() }
                                    .padding(horizontal = 14.dp, vertical = 8.dp)
                                    .semantics { contentDescription = "调节 ${state.title}" },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = state.paramLabel,
                                    style = PicoTheme.typography.labelMedium.copy(
                                        fontSize = 17.sp,
                                        fontWeight = FontWeight.Medium,
                                    ),
                                    color = Color(0xFFFFF4DC),
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                // Main Content Area (with optional left A/B labels for 2-input DAG merge cards)
                Row(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (state.inputPortLabels.size == 2) {
                        Column(
                            modifier = Modifier.padding(end = 8.dp),
                            verticalArrangement = Arrangement.SpaceAround,
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            PortSlotTag(state.inputPortLabels[0])
                            Spacer(modifier = Modifier.height(28.dp))
                            PortSlotTag(state.inputPortLabels[1])
                        }
                    }

                    Box(
                        modifier = Modifier.weight(1f).fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        when (state.definitionId) {
                            CardCatalog.SRC_DIAL -> HandDialSourceVisual(
                                value = state.paramValue,
                                onAdjust = onAdjustDial,
                            )
                            CardCatalog.SRC_CLOCK -> LiveClockSourceVisual(
                                output = state.output as? DataValue.NumberVal,
                                clockSeconds = state.clockSeconds,
                            )
                            CardCatalog.SRC_TIMER -> PomodoroTimerSourceVisual(
                                output = state.output as? DataValue.NumberVal,
                                isRunning = state.secondaryParam >= 0.5,
                                onToggle = onToggleTimer,
                                onReset = onResetTimer,
                            )
                            CardCatalog.SRC_TABLE -> EditableTableSourceVisual(
                                rows = state.editableRows,
                                fallbackTable = state.output as? DataValue.Table,
                                onAdjustRow = onAdjustTableRow,
                            )
                            else -> GenericOutputVisual(
                                definitionId = state.definitionId,
                                output = state.output,
                                isStale = state.isStale,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PortSlotTag(label: String) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Color.White.copy(alpha = 0.16f))
            .padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        Text(
            text = label,
            style = PicoTheme.typography.labelMedium.copy(fontSize = 17.sp, fontWeight = FontWeight.Medium),
            color = Color.White,
        )
    }
}

/** 1. Hand-Turned Dial Source: twistable visual knob + crisp -5/+5 live controls. */
@Composable
private fun HandDialSourceVisual(
    value: Double,
    onAdjust: (Double) -> Unit,
) {
    val norm = (value / 100.0).toFloat().coerceIn(0f, 1f)
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.SpaceBetween,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(148.dp)
                .pointerInput(Unit) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        if (abs(dragAmount.x) > 4f) {
                            onAdjust(if (dragAmount.x > 0f) 5.0 else -5.0)
                        }
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxSize().padding(6.dp)) {
                val stroke = 11f
                val arcSize = Size(size.width - stroke, size.height - stroke)
                val topLeft = Offset(stroke * 0.5f, stroke * 0.5f)
                drawArc(
                    color = Color.White.copy(alpha = 0.16f),
                    startAngle = 135f,
                    sweepAngle = 270f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round),
                )
                drawArc(
                    color = SpatialGlassPalette.BlueGlow,
                    startAngle = 135f,
                    sweepAngle = 270f * norm,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round),
                )
                val angleRad = (135.0 + 270.0 * norm) * PI / 180.0
                val r = size.minDimension * 0.36f
                val c = Offset(size.width * 0.5f, size.height * 0.5f)
                val tip = Offset(
                    c.x + (cos(angleRad) * r).toFloat(),
                    c.y + (sin(angleRad) * r).toFloat(),
                )
                drawCircle(color = SpatialGlassPalette.BlueGlow, radius = 8f, center = tip)
            }
            Text(
                text = value.toInt().toString(),
                style = PicoTheme.typography.headlineLarge.copy(
                    fontSize = 42.sp,
                    fontWeight = FontWeight.Bold,
                ),
                color = SpatialGlassPalette.TextPrimary,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
        ) {
            SmallStepPill(label = "−5", desc = "旋钮减5") { onAdjust(-5.0) }
            SmallStepPill(label = "+5", desc = "旋钮加5") { onAdjust(5.0) }
        }
    }
}

/** 2. Live Clock Source: real ticking seconds/minutes/hours driving ambient DAGs. */
@Composable
private fun LiveClockSourceVisual(
    output: DataValue.NumberVal?,
    clockSeconds: Double,
) {
    val totalSec = clockSeconds.toInt().coerceAtLeast(0)
    val hh = (totalSec / 3600) % 24
    val mm = (totalSec / 60) % 60
    val ss = totalSec % 60
    val valText = output?.let { "${formatCleanNumber(it.value)}${it.unit}" } ?: "${ss}s"

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = valText,
            style = PicoTheme.typography.displaySmall.copy(
                fontSize = 46.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
            ),
            color = SpatialGlassPalette.BlueGlow,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "%02d:%02d:%02d · 运行中".format(hh, mm, ss),
            style = PicoTheme.typography.bodyMedium.copy(
                fontSize = 18.sp,
                fontWeight = FontWeight.Medium,
                fontFamily = FontFamily.Monospace,
            ),
            color = SpatialGlassPalette.TextPrimary,
        )
    }
}

/** 3. Pomodoro Timer Source: live countdown with inline Start/Pause & Reset buttons. */
@Composable
private fun PomodoroTimerSourceVisual(
    output: DataValue.NumberVal?,
    isRunning: Boolean,
    onToggle: () -> Unit,
    onReset: () -> Unit,
) {
    val rem = (output?.value ?: 60.0).toInt().coerceAtLeast(0)
    val mm = rem / 60
    val ss = rem % 60

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.SpaceBetween,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "%02d:%02d".format(mm, ss),
            style = PicoTheme.typography.displaySmall.copy(
                fontSize = 48.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
            ),
            color = if (isRunning) SpatialGlassPalette.GoldTenon else SpatialGlassPalette.TextPrimary,
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SmallStepPill(
                label = if (isRunning) "暂停" else "开始",
                desc = if (isRunning) "暂停番茄钟" else "开始番茄钟",
                onClick = onToggle,
            )
            SmallStepPill(label = "重置", desc = "重置番茄钟", onClick = onReset)
        }
    }
}

/** 4. 5-Row Editable Table Source: warm cream thermal paper with ergonomic 48dp -/+ touch targets! */
@Composable
private fun EditableTableSourceVisual(
    rows: List<EditableTableRow>,
    fallbackTable: DataValue.Table?,
    onAdjustRow: (Int, Double) -> Unit,
) {
    val activeRows = if (rows.isNotEmpty()) {
        rows
    } else {
        fallbackTable?.rows?.map { r ->
            EditableTableRow(
                item = r["项目"].orEmpty(),
                category = r["分类"].orEmpty(),
                amount = r["金额"]?.toDoubleOrNull() ?: 0.0,
            )
        }.orEmpty()
    }
    val total = activeRows.sumOf { it.amount }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(14.dp))
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        SpatialGlassPalette.ThermalPaperTop,
                        SpatialGlassPalette.ThermalPaperMid,
                        SpatialGlassPalette.ThermalPaperBottom,
                    )
                )
            )
            .border(1.dp, Color(0xFFB59F82).copy(alpha = 0.55f), RoundedCornerShape(14.dp))
            .padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 4.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(0.dp),
        ) {
            activeRows.take(5).forEachIndexed { idx, row ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = row.item,
                        style = PicoTheme.typography.bodyMedium.copy(
                            fontSize = 17.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Medium,
                        ),
                        color = SpatialGlassPalette.ThermalInk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        PaperEditChip(text = "−", desc = "减少${row.item}") { onAdjustRow(idx, -10.0) }
                        Text(
                            text = "¥${row.amount.toInt()}",
                            style = PicoTheme.typography.bodyMedium.copy(
                                fontSize = 17.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = SpatialGlassPalette.ThermalInk,
                            maxLines = 1,
                        )
                        PaperEditChip(text = "+", desc = "增加${row.item}") { onAdjustRow(idx, 10.0) }
                    }
                }
            }
        }

        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(SpatialGlassPalette.ThermalInk.copy(alpha = 0.24f)),
            )
            Spacer(modifier = Modifier.height(3.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "可编辑 ${activeRows.size} 行",
                    style = PicoTheme.typography.labelMedium.copy(
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Medium,
                        fontFamily = FontFamily.Monospace,
                    ),
                    color = SpatialGlassPalette.ThermalInk.copy(alpha = 0.78f),
                    maxLines = 1,
                )
                Text(
                    text = "合计 ¥${formatCleanNumber(total)}",
                    style = PicoTheme.typography.titleSmall.copy(
                        fontSize = 18.sp,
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

@Composable
private fun PaperEditChip(text: String, desc: String, onClick: () -> Unit) {
    // 48x48dp touch target wrapping a 44x44dp visual chip so 5 rows fit cleanly with zero dead gap
    Box(
        modifier = Modifier
            .size(48.dp)
            .clickable { onClick() }
            .padding(2.dp)
            .semantics { contentDescription = desc },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xFFE3D8C5))
                .border(1.dp, Color(0xFF9E8A70).copy(alpha = 0.55f), RoundedCornerShape(8.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = text,
                style = PicoTheme.typography.titleMedium.copy(fontSize = 20.sp, fontWeight = FontWeight.Bold),
                color = SpatialGlassPalette.ThermalInk,
            )
        }
    }
}

@Composable
private fun SmallStepPill(label: String, desc: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .defaultMinSize(minWidth = 88.dp, minHeight = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color.White.copy(alpha = 0.20f))
            .border(1.dp, Color.White.copy(alpha = 0.26f), RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .padding(horizontal = 18.dp, vertical = 10.dp)
            .semantics { contentDescription = desc },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = PicoTheme.typography.labelLarge.copy(fontSize = 18.sp, fontWeight = FontWeight.SemiBold),
            color = Color.White,
            maxLines = 1,
        )
    }
}

@Composable
private fun GenericOutputVisual(
    definitionId: String,
    output: DataValue,
    isStale: Boolean,
) {
    when (output) {
        is DataValue.Table -> {
            if (definitionId == CardCatalog.XF_FILTER || output.filteredOutRows.isNotEmpty()) {
                FilterTableVisual(table = output)
            } else {
                CompactTableVisual(table = output)
            }
        }
        is DataValue.NumberVal -> NumberReadoutVisual(
            number = output,
            isChimeNote = definitionId == CardCatalog.SINK_CHIME,
        )
        is DataValue.ImageVal -> ImagePreviewVisual(image = output, isStale = isStale)
        DataValue.Stale -> StatusPlaceholderVisual(label = "上游已断开", isStale = true)
        DataValue.Empty -> StatusPlaceholderVisual(label = "靠边咬合连接", isStale = false)
    }
}

@Composable
private fun FilterTableVisual(table: DataValue.Table) {
    val lCol = table.labelColumn.ifBlank { table.columns.firstOrNull().orEmpty() }
    val vCol = table.valueColumn.ifBlank { table.columns.lastOrNull().orEmpty() }
    val keptSum = table.rows.sumOf { it[vCol]?.toDoubleOrNull() ?: 0.0 }

    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            for (row in table.rows.take(4)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(CardRowLacquerBg)
                        .border(0.8.dp, CardRowLacquerBorder, RoundedCornerShape(8.dp))
                        .padding(horizontal = 12.dp, vertical = 5.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(SpatialGlassPalette.GoldTenon))
                        Text(
                            text = row[lCol].orEmpty(),
                            style = PicoTheme.typography.bodyMedium.copy(
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Medium,
                            ),
                            color = SpatialGlassPalette.TextPrimary,
                            maxLines = 1,
                        )
                    }
                    Text(
                        text = "¥${row[vCol].orEmpty()}",
                        style = PicoTheme.typography.bodyMedium.copy(
                            fontSize = 17.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = SpatialGlassPalette.TextPrimary,
                    )
                }
            }
            for (row in table.filteredOutRows.take(2)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = row[lCol].orEmpty(),
                        style = PicoTheme.typography.bodyMedium.copy(
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Medium,
                            textDecoration = TextDecoration.LineThrough,
                        ),
                        color = Color.White.copy(alpha = 0.42f),
                        maxLines = 1,
                    )
                    Text(
                        text = "¥${row[vCol].orEmpty()}",
                        style = PicoTheme.typography.bodyMedium.copy(
                            fontSize = 17.sp,
                            fontFamily = FontFamily.Monospace,
                            textDecoration = TextDecoration.LineThrough,
                        ),
                        color = Color.White.copy(alpha = 0.42f),
                    )
                }
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                text = "留 ${table.rows.size} · 筛 ${table.filteredOutRows.size}",
                style = PicoTheme.typography.labelMedium.copy(
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Medium,
                ),
                color = SpatialGlassPalette.TextSecondary,
            )
            Text(
                text = "¥${formatCleanNumber(keptSum)}",
                style = PicoTheme.typography.titleSmall.copy(fontSize = 18.sp, fontWeight = FontWeight.Bold),
                color = SpatialGlassPalette.GoldTenon,
            )
        }
    }
}

@Composable
private fun CompactTableVisual(table: DataValue.Table) {
    val lCol = table.labelColumn.ifBlank { table.columns.firstOrNull().orEmpty() }
    val vCol = table.valueColumn.ifBlank { table.columns.lastOrNull().orEmpty() }
    val sum = table.rows.sumOf { it[vCol]?.toDoubleOrNull() ?: 0.0 }

    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            for (row in table.rows.take(4)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(CardRowLacquerBg)
                        .border(0.8.dp, CardRowLacquerBorder, RoundedCornerShape(8.dp))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = row[lCol].orEmpty(),
                        style = PicoTheme.typography.bodyMedium.copy(
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                        color = SpatialGlassPalette.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "¥${row[vCol].orEmpty()}",
                        style = PicoTheme.typography.bodyMedium.copy(
                            fontSize = 17.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = SpatialGlassPalette.TextPrimary,
                    )
                }
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                text = "共 ${table.rows.size} 条",
                style = PicoTheme.typography.labelMedium.copy(
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Medium,
                ),
                color = SpatialGlassPalette.TextSecondary,
            )
            Text(
                text = "¥${formatCleanNumber(sum)}",
                style = PicoTheme.typography.titleSmall.copy(fontSize = 18.sp, fontWeight = FontWeight.Bold),
                color = SpatialGlassPalette.TextPrimary,
            )
        }
    }
}

@Composable
private fun NumberReadoutVisual(
    number: DataValue.NumberVal,
    isChimeNote: Boolean = false,
) {
    val primaryText = if (isChimeNote && number.unit.isNotBlank()) {
        number.unit
    } else {
        "${number.unit}${formatCleanNumber(number.value)}"
    }
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = primaryText,
            style = PicoTheme.typography.displaySmall.copy(
                fontSize = 46.sp,
                fontWeight = FontWeight.Bold,
            ),
            color = if (isChimeNote) SpatialGlassPalette.GoldTenon else SpatialGlassPalette.TextPrimary,
            maxLines = 1,
        )
        if (number.label.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = number.label,
                style = PicoTheme.typography.bodyMedium.copy(
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Medium,
                ),
                color = SpatialGlassPalette.TextSecondary,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun ImagePreviewVisual(image: DataValue.ImageVal, isStale: Boolean) {
    val bitmap = remember(image) {
        Bitmap.createBitmap(image.pixels, image.width, image.height, Bitmap.Config.ARGB_8888)
            .asImageBitmap()
    }
    val filter = remember(isStale) {
        if (isStale) ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) }) else null
    }
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.SpaceBetween,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(14.dp))
                .border(1.dp, Color.White.copy(alpha = 0.24f), RoundedCornerShape(14.dp)),
        ) {
            Image(
                bitmap = bitmap,
                contentDescription = "实时生成图像",
                contentScale = ContentScale.Crop,
                filterQuality = FilterQuality.High,
                colorFilter = filter,
                modifier = Modifier.fillMaxSize(),
            )
        }
        val caption = buildString {
            if (image.paletteName.isNotEmpty()) append(image.paletteName)
            if (image.symmetryFolds > 1) {
                if (isNotEmpty()) append(" · ")
                append("${image.symmetryFolds}瓣")
            }
            if (image.blendMode.isNotEmpty()) {
                if (isNotEmpty()) append(" · ")
                append(image.blendMode)
            }
            if (isEmpty()) append("实时纹样")
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = caption,
            style = PicoTheme.typography.labelMedium.copy(
                fontSize = 17.sp,
                fontWeight = FontWeight.Medium,
            ),
            color = SpatialGlassPalette.TextPrimary,
            maxLines = 1,
        )
    }
}

@Composable
private fun StatusPlaceholderVisual(label: String, isStale: Boolean) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(14.dp))
            .background(
                if (isStale) SpatialGlassPalette.CrimsonAlert.copy(alpha = 0.16f)
                else Color.White.copy(alpha = 0.07f)
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = PicoTheme.typography.titleSmall.copy(fontSize = 18.sp, fontWeight = FontWeight.Medium),
            color = if (isStale) SpatialGlassPalette.CrimsonAlert else SpatialGlassPalette.TextPrimary,
        )
    }
}

internal fun formatCleanNumber(value: Double): String {
    val rounded = kotlin.math.round(value)
    return if (abs(value - rounded) < 0.05) {
        "%,.0f".format(rounded)
    } else {
        "%,.1f".format(value)
    }
}
