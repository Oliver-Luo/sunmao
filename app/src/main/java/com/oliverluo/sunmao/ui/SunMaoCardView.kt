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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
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
import com.oliverluo.sunmao.scene.CardSlotUiState
import com.oliverluo.sunmao.scene.PrintedReceiptUiState
import com.oliverluo.sunmao.scene.WallPosterUiState
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.platform.LengthUnit
import com.pico.spatial.ui.platform.LocalPhysicalLengthConverter
import kotlin.math.abs

/**
 * Dark smoked obsidian glass card UI with crisp spatial typography hierarchy:
 * - GlassPanelFrame(cornerRadius = 28.dp, scrimAlpha = 0.58f) over AttachmentPanelStyle(Material.Regular)
 * - Typography: card title 18sp (92% white), body rows >= 14sp, hero KPI 44sp, secondary 60% white
 * - Thermal paper receipt sheet (#F7F4EC / #1E232B monospace) on Receipt Source & Sum Sink tail
 * - Filter card shows filtered-out rows at 30% alpha with strikethrough alongside bright kept rows
 * - Hero Poster Sink features museum cream mat & editorial placard ("翡翠万花 · 01")
 * - Stale/disconnected downstream dims to 0.35f alpha with monochrome desaturation
 */
@Composable
fun SunMaoCardView(
    state: CardSlotUiState?,
    onDragStart: () -> Unit,
    onDragMeters: (dx: Float, dy: Float) -> Unit,
    onDragEnd: () -> Unit,
    onCycleParam: () -> Unit,
) {
    if (state == null) return

    val density = LocalDensity.current
    val converter = LocalPhysicalLengthConverter.current
    val contentAlpha = if (state.isStale) 0.35f else 1f

    PicoTheme {
        GlassPanelFrame(
            cornerRadius = 28.dp,
            scrimAlpha = 0.58f,
            highlightAccent = if (state.isStale) SpatialGlassPalette.CrimsonAlert else null,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(contentAlpha)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                // Top grab bar (>= 6x3cm hit area across full card width)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(42.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.White.copy(alpha = 0.08f))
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
                        .padding(horizontal = 12.dp)
                        .semantics { contentDescription = "拖动卡片 ${state.title}" },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .width(4.dp)
                                .height(18.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(
                                    if (state.isStale) {
                                        SpatialGlassPalette.CrimsonAlert
                                    } else {
                                        Color.White.copy(alpha = 0.52f)
                                    }
                                ),
                        )
                        Text(
                            text = state.title,
                            style = PicoTheme.typography.titleMedium.copy(
                                fontSize = 18.sp,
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
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(SpatialGlassPalette.CrimsonAlert.copy(alpha = 0.28f))
                                    .padding(horizontal = 8.dp, vertical = 3.dp),
                            ) {
                                Text(
                                    text = "已断开",
                                    style = PicoTheme.typography.labelSmall.copy(fontSize = 12.sp),
                                    color = SpatialGlassPalette.CrimsonAlert,
                                )
                            }
                        }
                        if (state.isFolded) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color.White.copy(alpha = 0.16f))
                                    .padding(horizontal = 8.dp, vertical = 3.dp),
                            ) {
                                Text(
                                    text = "折${state.foldedMemberCount}",
                                    style = PicoTheme.typography.labelSmall.copy(fontSize = 12.sp),
                                    color = SpatialGlassPalette.TextPrimary,
                                )
                            }
                        }
                        if (state.paramLabel != null) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color.White.copy(alpha = 0.14f))
                                    .clickable { onCycleParam() }
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                                    .semantics { contentDescription = "调节 ${state.title}" },
                            ) {
                                Text(
                                    text = state.paramLabel,
                                    style = PicoTheme.typography.labelSmall.copy(fontSize = 13.sp),
                                    color = SpatialGlassPalette.TextPrimary,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Primary Visual Area
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    when (val out = state.output) {
                        is DataValue.Table -> {
                            when {
                                state.definitionId == CardCatalog.SRC_RECEIPT ->
                                    ThermalReceiptSourceVisual(table = out)
                                state.definitionId == CardCatalog.XF_FILTER_GT50 ->
                                    FilterTransformTableVisual(table = out)
                                state.definitionId == CardCatalog.SINK_BAR_CHART ->
                                    MiniBarChartVisual(table = out, isStale = state.isStale)
                                else -> CompactTableVisual(table = out)
                            }
                        }
                        is DataValue.NumberVal -> KpiNumberVisual(
                            number = out,
                            showReceiptTail = state.definitionId == CardCatalog.XF_SUM && out.unit == "¥",
                        )
                        is DataValue.TextVal -> TextSummaryVisual(textVal = out)
                        is DataValue.VisualVal -> {
                            if (state.isHeroPoster) {
                                MuseumPosterSinkVisual(visual = out, isStale = state.isStale)
                            } else {
                                GenerativeFilterVisual(visual = out, isStale = state.isStale)
                            }
                        }
                        DataValue.Stale -> EmptyOrStaleVisual(label = "上游已断开", isStale = true)
                        DataValue.Empty -> EmptyOrStaleVisual(label = "拖入主链咬合", isStale = false)
                    }
                }
            }
        }
    }
}

/**
 * Warm cream thermal paper sheet (#F7F4EC) with monospace dark ink (#1E232B) showing all receipt items
 * and exact mathematical total (¥493) cleanly readable at >= 14sp.
 */
@Composable
private fun ThermalReceiptSourceVisual(table: DataValue.Table) {
    val labelCol = table.labelColumn.ifEmpty { table.columns.firstOrNull().orEmpty() }
    val valueCol = table.valueColumn.ifEmpty { table.columns.lastOrNull().orEmpty() }
    val rawSum = table.rows.sumOf { it[valueCol]?.toDoubleOrNull() ?: 0.0 }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(14.dp))
            .background(SpatialGlassPalette.ThermalPaper)
            .padding(start = 14.dp, end = 30.dp, top = 10.dp, bottom = 10.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            for (row in table.rows.take(6)) {
                val itemName = row[labelCol].orEmpty()
                val itemVal = row[valueCol].orEmpty()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = itemName,
                        style = PicoTheme.typography.bodyMedium.copy(
                            fontSize = 14.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Medium,
                        ),
                        color = SpatialGlassPalette.ThermalInk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "¥$itemVal",
                        style = PicoTheme.typography.bodyMedium.copy(
                            fontSize = 14.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = SpatialGlassPalette.ThermalInk,
                    )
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
            Spacer(modifier = Modifier.height(5.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "共 ${table.rows.size} 项原单",
                    style = PicoTheme.typography.labelSmall.copy(
                        fontSize = 13.sp,
                        fontFamily = FontFamily.Monospace,
                    ),
                    color = SpatialGlassPalette.ThermalInk.copy(alpha = 0.72f),
                )
                Text(
                    text = "合计 ¥${formatCleanNumber(rawSum)}",
                    style = PicoTheme.typography.titleSmall.copy(
                        fontSize = 16.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = SpatialGlassPalette.ThermalInk,
                )
            }
        }
    }
}

/**
 * Filter card visual storytelling:
 * Kept rows shine brightly at 92% white (>= 14sp), while filtered-out rows remain visible
 * at 30% alpha with TextDecoration.LineThrough so judges read the transformation immediately.
 */
@Composable
private fun FilterTransformTableVisual(table: DataValue.Table) {
    val labelCol = table.labelColumn.ifEmpty { table.columns.firstOrNull().orEmpty() }
    val valueCol = table.valueColumn.ifEmpty { table.columns.lastOrNull().orEmpty() }
    val keptSum = table.rows.sumOf { it[valueCol]?.toDoubleOrNull() ?: 0.0 }
    val unit = if (valueCol.contains("$") || valueCol.contains("美元")) "$" else "¥"

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            // Kept rows at 92% white, >= 14sp (extra right breathing room away from 3D tenon)
            for (row in table.rows.take(4)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.White.copy(alpha = 0.09f))
                        .padding(start = 10.dp, end = 18.dp, top = 4.dp, bottom = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(SpatialGlassPalette.GoldTenon),
                        )
                        Text(
                            text = row[labelCol].orEmpty(),
                            style = PicoTheme.typography.bodyMedium.copy(
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                            ),
                            color = SpatialGlassPalette.TextPrimary,
                            maxLines = 1,
                        )
                    }
                    Text(
                        text = "$unit${row[valueCol].orEmpty()}",
                        style = PicoTheme.typography.bodyMedium.copy(
                            fontSize = 14.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = SpatialGlassPalette.TextPrimary,
                    )
                }
            }

            // Filtered-out rows at 30% alpha + strikethrough!
            for (row in table.filteredOutRows.take(2)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 10.dp, end = 18.dp, top = 2.dp, bottom = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = row[labelCol].orEmpty(),
                        style = PicoTheme.typography.bodyMedium.copy(
                            fontSize = 14.sp,
                            textDecoration = TextDecoration.LineThrough,
                        ),
                        color = Color.White.copy(alpha = 0.30f),
                        maxLines = 1,
                    )
                    Text(
                        text = "$unit${row[valueCol].orEmpty()}",
                        style = PicoTheme.typography.bodyMedium.copy(
                            fontSize = 14.sp,
                            fontFamily = FontFamily.Monospace,
                            textDecoration = TextDecoration.LineThrough,
                        ),
                        color = Color.White.copy(alpha = 0.30f),
                    )
                }
            }
        }

        // Crisp summary footer
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 18.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "留 ${table.rows.size} · 筛除 ${table.filteredOutRows.size}",
                style = PicoTheme.typography.labelSmall.copy(fontSize = 13.sp),
                color = SpatialGlassPalette.TextSecondary,
            )
            Text(
                text = "$unit${formatCleanNumber(keptSum)}",
                style = PicoTheme.typography.titleSmall.copy(
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                ),
                color = SpatialGlassPalette.GoldTenon,
            )
        }
    }
}

@Composable
private fun CompactTableVisual(table: DataValue.Table) {
    val labelCol = table.labelColumn.ifEmpty { table.columns.firstOrNull().orEmpty() }
    val valueCol = table.valueColumn.ifEmpty { table.columns.lastOrNull().orEmpty() }
    val previewRows = table.rows.take(4)
    val sum = table.rows.sumOf { it[valueCol]?.toDoubleOrNull() ?: 0.0 }
    val unit = if (valueCol.contains("$") || valueCol.contains("美元")) "$" else "¥"

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            for (row in previewRows) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.White.copy(alpha = 0.08f))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = row[labelCol].orEmpty(),
                        style = PicoTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                        color = SpatialGlassPalette.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "$unit${row[valueCol].orEmpty()}",
                        style = PicoTheme.typography.bodyMedium.copy(
                            fontSize = 14.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = SpatialGlassPalette.TextPrimary,
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "共 ${table.rows.size} 项",
                style = PicoTheme.typography.labelSmall.copy(fontSize = 13.sp),
                color = SpatialGlassPalette.TextSecondary,
            )
            Text(
                text = "$unit${formatCleanNumber(sum)}",
                style = PicoTheme.typography.titleSmall.copy(
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                ),
                color = SpatialGlassPalette.TextPrimary,
            )
        }
    }
}

@Composable
private fun MiniBarChartVisual(table: DataValue.Table, isStale: Boolean) {
    val labelCol = table.labelColumn.ifEmpty { table.columns.firstOrNull().orEmpty() }
    val valueCol = table.valueColumn.ifEmpty { table.columns.lastOrNull().orEmpty() }
    val items = table.rows.take(4).map { row ->
        (row[labelCol].orEmpty().take(3)) to (row[valueCol]?.toDoubleOrNull() ?: 0.0)
    }
    val maxVal = (items.maxOfOrNull { it.second } ?: 1.0).coerceAtLeast(1.0)
    val peakItem = items.maxByOrNull { it.second }
    val unit = if (valueCol.contains("$") || valueCol.contains("美元")) "$" else "¥"

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(horizontal = 6.dp, vertical = 4.dp),
        ) {
            if (items.isEmpty()) return@Canvas
            val gap = 14f
            val barW = ((size.width - gap * (items.size + 1)) / items.size).coerceAtLeast(16f)
            val baseY = size.height - 6f
            val maxH = (size.height - 16f).coerceAtLeast(18f)

            drawLine(
                color = Color.White.copy(alpha = 0.28f),
                start = Offset(4f, baseY),
                end = Offset(size.width - 4f, baseY),
                strokeWidth = 2.5f,
            )

            items.forEachIndexed { idx, (_, value) ->
                val frac = (value / maxVal).toFloat().coerceIn(0.10f, 1f)
                val h = maxH * frac
                val x = gap + idx * (barW + gap)
                val y = baseY - h

                val barColor = if (isStale) {
                    Color.White.copy(alpha = 0.35f)
                } else {
                    SpatialGlassPalette.GoldTenon.copy(alpha = 0.65f + 0.35f * frac)
                }
                drawRoundRect(
                    color = barColor,
                    topLeft = Offset(x, y),
                    size = Size(barW, h),
                    cornerRadius = CornerRadius(9f, 9f),
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = items.joinToString(" · ") { it.first },
                style = PicoTheme.typography.labelSmall.copy(fontSize = 13.sp),
                color = SpatialGlassPalette.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (peakItem != null) {
                Text(
                    text = "峰 $unit${formatCleanNumber(peakItem.second)}",
                    style = PicoTheme.typography.titleSmall.copy(fontSize = 15.sp),
                    color = SpatialGlassPalette.TextPrimary,
                )
            }
        }
    }
}

@Composable
private fun KpiNumberVisual(
    number: DataValue.NumberVal,
    showReceiptTail: Boolean,
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.SpaceBetween,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(modifier = Modifier.height(2.dp))
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "${number.unit}${formatCleanNumber(number.value)}",
                style = PicoTheme.typography.displaySmall.copy(
                    fontSize = 44.sp,
                    fontWeight = FontWeight.Bold,
                ),
                color = SpatialGlassPalette.TextPrimary,
                maxLines = 1,
            )
            val subtitle = when {
                number.itemCount > 0 -> "已筛选 ${number.itemCount} 项 · ${number.label}"
                number.label.isNotEmpty() -> number.label
                else -> ""
            }
            if (subtitle.isNotEmpty()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = subtitle,
                    style = PicoTheme.typography.labelMedium.copy(fontSize = 14.sp),
                    color = SpatialGlassPalette.TextSecondary,
                    maxLines = 1,
                )
            }
        }

        if (showReceiptTail) {
            // Extruded cream thermal paper stub at the bottom of the Sum card
            val countText = if (number.itemCount > 0) "已筛选 ${number.itemCount} 项 · " else ""
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(SpatialGlassPalette.ThermalPaper)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "${countText}实付 ${number.unit}${formatCleanNumber(number.value)}",
                    style = PicoTheme.typography.labelMedium.copy(
                        fontSize = 14.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = SpatialGlassPalette.ThermalInk,
                    maxLines = 1,
                )
            }
        } else {
            Spacer(modifier = Modifier.height(4.dp))
        }
    }
}

@Composable
private fun TextSummaryVisual(textVal: DataValue.TextVal) {
    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 6.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.Start,
    ) {
        if (textVal.headline.isNotEmpty()) {
            Text(
                text = textVal.headline,
                style = PicoTheme.typography.titleMedium.copy(
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = SpatialGlassPalette.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(8.dp))
        }
        Text(
            text = textVal.text,
            style = PicoTheme.typography.bodyMedium.copy(fontSize = 15.sp),
            color = SpatialGlassPalette.TextSecondary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Upstream generative visual filter card (Noise / Kaleidoscope / Palette / Ripple). */
@Composable
private fun GenerativeFilterVisual(
    visual: DataValue.VisualVal,
    isStale: Boolean,
) {
    val imageBitmap = remember(visual) {
        Bitmap.createBitmap(visual.pixels, visual.width, visual.height, Bitmap.Config.ARGB_8888)
            .asImageBitmap()
    }
    val grayscaleFilter = remember(isStale) {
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
                .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(14.dp)),
        ) {
            Image(
                bitmap = imageBitmap,
                contentDescription = "滤镜实时预览",
                contentScale = ContentScale.Crop,
                filterQuality = FilterQuality.Low,
                colorFilter = grayscaleFilter,
                modifier = Modifier.fillMaxSize(),
            )
        }

        val caption = buildString {
            if (visual.paletteName.isNotEmpty()) append(visual.paletteName)
            if (visual.symmetryFolds > 1) {
                if (isNotEmpty()) append(" · ")
                append("${visual.symmetryFolds}瓣对称")
            }
            if (isEmpty()) append("程序化噪点")
        }
        Spacer(modifier = Modifier.height(5.dp))
        Text(
            text = caption,
            style = PicoTheme.typography.labelSmall.copy(fontSize = 13.sp),
            color = SpatialGlassPalette.TextSecondary,
            maxLines = 1,
        )
    }
}

/**
 * Editorial museum-framed Hero Poster Sink (1.35x physical scale):
 * Warm cream gallery mat (#F7F4EC) + crisp artwork + editorial title placard ("翡翠万花 · 01").
 */
@Composable
private fun MuseumPosterSinkVisual(
    visual: DataValue.VisualVal,
    isStale: Boolean,
) {
    val imageBitmap = remember(visual) {
        Bitmap.createBitmap(visual.pixels, visual.width, visual.height, Bitmap.Config.ARGB_8888)
            .asImageBitmap()
    }
    val grayscaleFilter = remember(isStale) {
        if (isStale) ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) }) else null
    }
    val posterTitle = when (visual.paletteName) {
        "落日" -> "暮霞万花 · 02"
        "青墨" -> "青墨万花 · 03"
        "暮紫" -> "紫微万花 · 04"
        else -> "翡翠万花 · 01"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(16.dp))
            .background(SpatialGlassPalette.ThermalPaper)
            .padding(10.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(10.dp))
                .border(1.dp, SpatialGlassPalette.ThermalInk.copy(alpha = 0.16f), RoundedCornerShape(10.dp)),
        ) {
            Image(
                bitmap = imageBitmap,
                contentDescription = "空间海报成品",
                contentScale = ContentScale.Crop,
                filterQuality = FilterQuality.Low,
                colorFilter = grayscaleFilter,
                modifier = Modifier.fillMaxSize(),
            )
        }

        Spacer(modifier = Modifier.height(7.dp))
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = posterTitle,
                style = PicoTheme.typography.titleSmall.copy(
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                ),
                color = SpatialGlassPalette.ThermalInk,
                maxLines = 1,
            )
            Text(
                text = "SUNMAO · ${visual.symmetryFolds}瓣",
                style = PicoTheme.typography.labelSmall.copy(
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                ),
                color = SpatialGlassPalette.ThermalInk.copy(alpha = 0.65f),
                maxLines = 1,
            )
        }
    }
}

/**
 * Floating 1.55x Museum Wall Poster ("贴墙展出") pinned onto the real room wall (z = -1.65m, y = 1.66m).
 */
@Composable
fun HeroWallPosterView(state: WallPosterUiState) {
    val vis = state.visual ?: return
    val imageBitmap = remember(vis) {
        Bitmap.createBitmap(vis.pixels, vis.width, vis.height, Bitmap.Config.ARGB_8888)
            .asImageBitmap()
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
                    .padding(14.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(SpatialGlassPalette.ThermalPaper)
                    .padding(14.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .border(1.5.dp, SpatialGlassPalette.ThermalInk.copy(alpha = 0.18f), RoundedCornerShape(10.dp)),
                ) {
                    Image(
                        bitmap = imageBitmap,
                        contentDescription = "贴墙展出空间海报 ${state.title}",
                        contentScale = ContentScale.Crop,
                        filterQuality = FilterQuality.Low,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = state.title,
                        style = PicoTheme.typography.titleMedium.copy(
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = SpatialGlassPalette.ThermalInk,
                    )
                    Text(
                        text = state.editionTag,
                        style = PicoTheme.typography.labelSmall.copy(
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace,
                        ),
                        color = SpatialGlassPalette.ThermalInk.copy(alpha = 0.68f),
                    )
                }
            }
        }
    }
}

/**
 * Floating extruded thermal paper receipt strip ("吐出小票") sliding out of the Sum card into 3D space.
 */
@Composable
fun PrintedThermalReceiptView(state: PrintedReceiptUiState) {
    PicoTheme {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(bottomStart = 12.dp, bottomEnd = 12.dp, topStart = 4.dp, topEnd = 4.dp))
                .background(SpatialGlassPalette.ThermalPaper)
                .border(
                    width = 1.dp,
                    color = SpatialGlassPalette.ThermalInk.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(bottomStart = 12.dp, bottomEnd = 12.dp, topStart = 4.dp, topEnd = 4.dp),
                )
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Perforated paper tear notch strip at top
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
                    drawPath(path, color = SpatialGlassPalette.ThermalInk.copy(alpha = 0.14f))
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "SUNMAO · 结账凭证",
                    style = PicoTheme.typography.labelMedium.copy(
                        fontSize = 13.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = SpatialGlassPalette.ThermalInk.copy(alpha = 0.72f),
                )
                Spacer(modifier = Modifier.height(6.dp))
                for ((name, amount) in state.items.take(4)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = name,
                            style = PicoTheme.typography.bodyMedium.copy(
                                fontSize = 14.sp,
                                fontFamily = FontFamily.Monospace,
                            ),
                            color = SpatialGlassPalette.ThermalInk,
                        )
                        Text(
                            text = amount,
                            style = PicoTheme.typography.bodyMedium.copy(
                                fontSize = 14.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = SpatialGlassPalette.ThermalInk,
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
                        fontSize = 15.sp,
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
private fun EmptyOrStaleVisual(label: String, isStale: Boolean) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(14.dp))
            .background(
                if (isStale) {
                    SpatialGlassPalette.CrimsonAlert.copy(alpha = 0.12f)
                } else {
                    Color.White.copy(alpha = 0.06f)
                }
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = PicoTheme.typography.titleSmall.copy(fontSize = 15.sp),
            color = if (isStale) SpatialGlassPalette.CrimsonAlert else SpatialGlassPalette.TextSecondary,
        )
    }
}

private fun formatCleanNumber(value: Double): String {
    val rounded = kotlin.math.round(value)
    return if (abs(value - rounded) < 0.05) {
        "%,.0f".format(rounded)
    } else {
        "%,.1f".format(value)
    }
}
