package com.oliverluo.sunmao.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oliverluo.spatialkit.GlassPanelFrame
import com.oliverluo.spatialkit.SpatialGlassPalette
import com.oliverluo.sunmao.graph.ApprenticeBlueprints
import com.oliverluo.sunmao.scene.DockUiState
import com.pico.spatial.ui.design.Button
import com.pico.spatial.ui.design.ButtonDefaults
import com.pico.spatial.ui.design.ChipsDefaults
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.design.ToggleableChip

private val DockWoodRim = Brush.horizontalGradient(
    colors = listOf(
        Color(0xFF7B4A27),
        Color(0xFFE9BA6E),
        Color(0xFFC88E4B),
        Color(0xFFE9BA6E),
        Color(0xFF7B4A27),
    ),
)

/**
 * Ergonomic spatial console bar (1.24x physical scale, ButtonDefaults.Regular 48dp / 48dp chips,
 * 18sp high-contrast typography -> >=2.25 deg pinch targets & >=0.85 deg text,
 * oiled charcoal-walnut lacquer body with brushed-brass double-bevel inlay rim).
 */
@Composable
fun SunMaoDockView(
    state: DockUiState,
    onToggleDrawer: () -> Unit,
    onTogglePreset: () -> Unit,
    onNextBlueprint: () -> Unit,
    onToggleLuBanLock: () -> Unit,
    onSaveCompoundBlock: () -> Unit,
    onToggleLuBanCycle: () -> Unit,
    onToggleUnlockAll: () -> Unit,
    onExportWorkshop: () -> Unit,
    onReset: () -> Unit,
) {
    PicoTheme {
        GlassPanelFrame(
            cornerRadius = 22.dp,
            scrimAlpha = 0.94f,
            highlightAccent = null,
            modifier = Modifier.drawWithContent {
                drawContent()
                val cr = CornerRadius(22.dp.toPx(), 22.dp.toPx())
                // Outer dark grounding hairline
                drawRoundRect(
                    color = Color(0xFF070504).copy(alpha = 0.72f),
                    topLeft = Offset(0.7.dp.toPx(), 0.7.dp.toPx()),
                    size = Size(size.width - 1.4.dp.toPx(), size.height - 1.4.dp.toPx()),
                    cornerRadius = cr,
                    style = Stroke(width = 1.4.dp.toPx()),
                )
                // Brushed-brass & walnut outer rim
                val rimW = 2.2.dp.toPx()
                val rimOff = rimW * 0.5f + 0.4.dp.toPx()
                drawRoundRect(
                    brush = DockWoodRim,
                    topLeft = Offset(rimOff, rimOff),
                    size = Size(size.width - rimOff * 2f, size.height - rimOff * 2f),
                    cornerRadius = CornerRadius(21.dp.toPx(), 21.dp.toPx()),
                    style = Stroke(width = rimW),
                )
                // Crisp inner top brass specular catch
                val inset = 4.dp.toPx()
                drawLine(
                    brush = Brush.horizontalGradient(
                        colorStops = arrayOf(
                            0.00f to Color.Transparent,
                            0.18f to Color(0xFFFFE7BE).copy(alpha = 0.36f),
                            0.50f to SpatialGlassPalette.BrushedBrassLight.copy(alpha = 0.46f),
                            0.82f to Color(0xFFFFE7BE).copy(alpha = 0.36f),
                            1.00f to Color.Transparent,
                        )
                    ),
                    start = Offset(24.dp.toPx(), inset),
                    end = Offset(size.width - 24.dp.toPx(), inset),
                    strokeWidth = 1.1.dp.toPx(),
                    cap = StrokeCap.Round,
                )
                // Subtle left & right brass dowel registration pins
                val pinR = 2.4.dp.toPx()
                val pinY = size.height * 0.5f
                drawCircle(color = SpatialGlassPalette.BrushedBrassLight.copy(alpha = 0.80f), radius = pinR, center = Offset(9.dp.toPx(), pinY))
                drawCircle(color = SpatialGlassPalette.BrushedBrassLight.copy(alpha = 0.80f), radius = pinR, center = Offset(size.width - 9.dp.toPx(), pinY))
            },
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 7.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val toggleColors = ChipsDefaults.toggleableChipColors(
                    contentColor = SpatialGlassPalette.TextPrimary,
                    backgroundColor = Color(0xFF3A2D25).copy(alpha = 0.85f),
                    activeContentColor = Color(0xFF1A120C),
                    activeBackgroundColor = Color(0xFFF6E7C8),
                )
                // Restrained bronze-walnut active state for "全解锁" so the Ghost Blueprint remains Fig 6's focal point
                val unlockAllChipColors = ChipsDefaults.toggleableChipColors(
                    contentColor = SpatialGlassPalette.TextPrimary,
                    backgroundColor = Color(0xFF3A2D25).copy(alpha = 0.85f),
                    activeContentColor = Color(0xFFFFE4A8),
                    activeBackgroundColor = Color(0xFF563E26).copy(alpha = 0.92f),
                )
                val dockButtonColors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF352820).copy(alpha = 0.90f),
                    contentColor = SpatialGlassPalette.TextPrimary,
                )
                val dockButtonPadding = PaddingValues(horizontal = 11.dp, vertical = 6.dp)
                val dockChipSize = ChipsDefaults.chipSize(48.dp)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ToggleableChip(
                        label = {
                            Text(
                                text = "工具箱",
                                style = PicoTheme.typography.labelLarge.copy(
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                maxLines = 1,
                            )
                        },
                        isToggleOn = state.drawerOpen,
                        onClick = onToggleDrawer,
                        chipSize = dockChipSize,
                        colors = toggleColors,
                        modifier = Modifier
                            .height(48.dp)
                            .semantics { contentDescription = "工具箱" },
                    )

                    val presetLabel = if (state.isEightCardDagActive) "三卡首屏" else "八卡DAG"
                    Button(
                        onClick = onTogglePreset,
                        size = ButtonDefaults.Regular,
                        colors = dockButtonColors,
                        contentPadding = dockButtonPadding,
                        modifier = Modifier
                            .height(48.dp)
                            .border(
                                width = 1.dp,
                                color = if (state.isEightCardDagActive) {
                                    SpatialGlassPalette.BlueGlow.copy(alpha = 0.58f)
                                } else {
                                    SpatialGlassPalette.PurpleGlow.copy(alpha = 0.58f)
                                },
                                shape = RoundedCornerShape(999.dp),
                            )
                            .semantics { contentDescription = presetLabel },
                    ) {
                        Text(
                            text = presetLabel,
                            style = PicoTheme.typography.labelLarge.copy(
                                fontSize = 18.sp,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            maxLines = 1,
                        )
                    }

                    val lockLabel = if (state.isLuBanCollapsed) "拆开鲁班锁" else "折叠鲁班锁"
                    Button(
                        onClick = onToggleLuBanLock,
                        size = ButtonDefaults.Regular,
                        colors = dockButtonColors,
                        contentPadding = dockButtonPadding,
                        modifier = Modifier
                            .height(48.dp)
                            .border(1.dp, SpatialGlassPalette.GoldTenon.copy(alpha = 0.62f), RoundedCornerShape(999.dp))
                            .semantics { contentDescription = lockLabel },
                    ) {
                        Text(
                            text = lockLabel,
                            style = PicoTheme.typography.labelLarge.copy(
                                fontSize = 18.sp,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            maxLines = 1,
                        )
                    }

                    Button(
                        onClick = onNextBlueprint,
                        size = ButtonDefaults.Regular,
                        colors = dockButtonColors,
                        contentPadding = dockButtonPadding,
                        modifier = Modifier
                            .height(48.dp)
                            .border(1.dp, SpatialGlassPalette.BrushedBrassMain.copy(alpha = 0.36f), RoundedCornerShape(999.dp))
                            .semantics { contentDescription = "学徒图谱" },
                    ) {
                        Text(
                            text = "图谱 ${state.activeBlueprintIndex}/${ApprenticeBlueprints.blueprints.size}",
                            style = PicoTheme.typography.labelLarge.copy(
                                fontSize = 18.sp,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            maxLines = 1,
                        )
                    }

                    if (state.isLuBanCollapsed) {
                        Button(
                            onClick = onSaveCompoundBlock,
                            size = ButtonDefaults.Regular,
                            colors = dockButtonColors,
                            contentPadding = dockButtonPadding,
                            modifier = Modifier
                                .height(48.dp)
                                .border(1.dp, SpatialGlassPalette.GoldTenon.copy(alpha = 0.65f), RoundedCornerShape(999.dp))
                                .semantics { contentDescription = "存为鲁班块" },
                        ) {
                            Text(
                                text = "存为鲁班块",
                                style = PicoTheme.typography.labelLarge.copy(
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                maxLines = 1,
                            )
                        }
                    } else {
                        ToggleableChip(
                            label = {
                                Text(
                                    text = if (state.isLuBanCycleRunning) "停循环" else "循环演示",
                                    style = PicoTheme.typography.labelLarge.copy(
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                    maxLines = 1,
                                )
                            },
                            isToggleOn = state.isLuBanCycleRunning,
                            onClick = onToggleLuBanCycle,
                            chipSize = dockChipSize,
                            colors = toggleColors,
                            modifier = Modifier
                                .height(48.dp)
                                .semantics { contentDescription = "鲁班循环演示" },
                        )
                    }

                    ToggleableChip(
                        label = {
                            Text(
                                text = "全解锁",
                                style = PicoTheme.typography.labelLarge.copy(
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                maxLines = 1,
                            )
                        },
                        isToggleOn = state.unlockAllMode,
                        onClick = onToggleUnlockAll,
                        chipSize = dockChipSize,
                        colors = unlockAllChipColors,
                        modifier = Modifier
                            .height(48.dp)
                            .border(
                                width = 1.dp,
                                color = if (state.unlockAllMode) {
                                    SpatialGlassPalette.BrushedBrassMain.copy(alpha = 0.68f)
                                } else {
                                    Color.Transparent
                                },
                                shape = RoundedCornerShape(999.dp),
                            )
                            .semantics { contentDescription = "全解锁" },
                    )

                    Button(
                        onClick = onExportWorkshop,
                        size = ButtonDefaults.Regular,
                        colors = dockButtonColors,
                        contentPadding = dockButtonPadding,
                        modifier = Modifier
                            .height(48.dp)
                            .border(1.dp, SpatialGlassPalette.BrushedBrassMain.copy(alpha = 0.36f), RoundedCornerShape(999.dp))
                            .semantics { contentDescription = "导出成果" },
                    ) {
                        Text(
                            text = "导出",
                            style = PicoTheme.typography.labelLarge.copy(
                                fontSize = 18.sp,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            maxLines = 1,
                        )
                    }

                    Button(
                        onClick = onReset,
                        size = ButtonDefaults.Regular,
                        colors = dockButtonColors,
                        contentPadding = dockButtonPadding,
                        modifier = Modifier
                            .height(48.dp)
                            .border(1.dp, SpatialGlassPalette.BrushedBrassMain.copy(alpha = 0.36f), RoundedCornerShape(999.dp))
                            .semantics { contentDescription = "重置" },
                    ) {
                        Text(
                            text = "重置",
                            style = PicoTheme.typography.labelLarge.copy(
                                fontSize = 18.sp,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            maxLines = 1,
                        )
                    }
                }

                Text(
                    text = state.statusZh,
                    style = PicoTheme.typography.bodyMedium.copy(
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                    color = SpatialGlassPalette.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
