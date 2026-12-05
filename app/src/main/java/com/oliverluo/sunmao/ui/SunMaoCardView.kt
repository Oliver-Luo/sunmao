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
        Color(0xFFC88E4B), // warm burnished amber-walnut highlight
        Color(0xFF7B4A27), // rich rosewood walnut
        Color(0xFF4C2B17), // deep aged walnut shadow
        Color(0xFFB57B3C), // subtle lower brass-wood glint
    ),
)
private val MiterJoineryGold = Color(0xFFD99E4E)

/**
 * Smoked-obsidian spatial card UI with walnut-and-brass mitered joinery frame &
 * corner mortise accents (68% obsidian scrim, all text >= 14sp, >= 4.5:1 contrast).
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
    val contentAlpha = if (state.isStale) 0.38f else 1f

    PicoTheme {
        GlassPanelFrame(
            cornerRadius = 24.dp,
            scrimAlpha = 0.68f,
            highlightAccent = if (state.isStale) SpatialGlassPalette.CrimsonAlert else null,
            modifier = Modifier.drawWithContent {
                drawContent()
                val cr = CornerRadius(24.dp.toPx(), 24.dp.toPx())
                val frameW = 3.dp.toPx()
                // Warm walnut-and-brass mitered outer wood frame rendered cleanly above glass rim
                drawRoundRect(
                    brush = CarvedWalnutFrameBrush,
                    topLeft = Offset(frameW * 0.5f, frameW * 0.5f),
                    size = Size(size.width - frameW, size.height - frameW),
                    cornerRadius = cr,
                    style = Stroke(width = frameW),
                )
                // Inset walnut rail & 4 crisp mitered L-shaped corner joinery accents
                val inset = 7.dp.toPx()
                val arm = 18.dp.toPx()
                val strokeW = 2.2.dp.toPx()
                val cornerAlpha = if (state.isStale) 0.28f else 0.84f
                val miterColor = MiterJoineryGold.copy(alpha = cornerAlpha)
                val innerRailColor = Color(0xFF8C562E).copy(alpha = if (state.isStale) 0.18f else 0.48f)

                drawRoundRect(
                    color = innerRailColor,
                    topLeft = Offset(inset, inset),
                    size = Size(size.width - inset * 2f, size.height - inset * 2f),
                    cornerRadius = CornerRadius(17.dp.toPx(), 17.dp.toPx()),
                    style = Stroke(width = 1.dp.toPx()),
                )

                val l = inset + 2f
                val t = inset + 2f
                val r = size.width - inset - 2f
                val b = size.height - inset - 2f

                // Top-left mitered wood joint
                drawLine(miterColor, Offset(l, t + arm), Offset(l, t), strokeW, StrokeCap.Round)
                drawLine(miterColor, Offset(l, t), Offset(l + arm, t), strokeW, StrokeCap.Round)
                // Top-right mitered wood joint
                drawLine(miterColor, Offset(r - arm, t), Offset(r, t), strokeW, StrokeCap.Round)
                drawLine(miterColor, Offset(r, t), Offset(r, t + arm), strokeW, StrokeCap.Round)
                // Bottom-left mitered wood joint
                drawLine(miterColor, Offset(l, b - arm), Offset(l, b), strokeW, StrokeCap.Round)
                drawLine(miterColor, Offset(l, b), Offset(l + arm, b), strokeW, StrokeCap.Round)
                // Bottom-right mitered wood joint
                drawLine(miterColor, Offset(r - arm, b), Offset(r, b), strokeW, StrokeCap.Round)
                drawLine(miterColor, Offset(r, b), Offset(r, b - arm), strokeW, StrokeCap.Round)
            },
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(contentAlpha)
                    .padding(start = 16.dp, end = 20.dp, top = 10.dp, bottom = 10.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                // Top grab bar (48dp height for ergonomic gaze-pinch drag) with warm walnut-and-brass header tint
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF5A371E).copy(alpha = 0.42f))
                        .border(
                            width = 1.dp,
                            color = MiterJoineryGold.copy(alpha = 0.34f),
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
                                .width(4.dp)
                                .height(22.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(
                                    if (state.isStale) SpatialGlassPalette.CrimsonAlert
                                    else Color.White.copy(alpha = 0.58f)
                                ),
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
                                    .background(Color.White.copy(alpha = 0.18f))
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
                                    color = Color.White,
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
            .background(SpatialGlassPalette.ThermalPaper)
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
                .background(SpatialGlassPalette.ThermalInk.copy(alpha = 0.14f))
                .border(1.dp, SpatialGlassPalette.ThermalInk.copy(alpha = 0.24f), RoundedCornerShape(8.dp)),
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
                        .background(Color.White.copy(alpha = 0.10f))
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
                        .background(Color.White.copy(alpha = 0.10f))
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
