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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
        Color(0xFF6B4226).copy(alpha = 0.72f),
        Color(0xFFC88E4B).copy(alpha = 0.80f),
        Color(0xFF6B4226).copy(alpha = 0.72f),
    ),
)

/**
 * Ergonomic spatial console bar (1.24x physical scale, ButtonDefaults.Regular 48dp / 48dp chips,
 * 18sp high-contrast typography -> >=2.25 deg pinch targets & >=0.85 deg text, warm walnut-brass trim).
 */
@Composable
fun SunMaoDockView(
    state: DockUiState,
    onToggleDrawer: () -> Unit,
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
            scrimAlpha = 0.76f,
            highlightAccent = null,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .border(
                        width = 1.8.dp,
                        brush = DockWoodRim,
                        shape = RoundedCornerShape(22.dp),
                    )
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val toggleColors = ChipsDefaults.toggleableChipColors(
                    contentColor = Color.White.copy(alpha = 0.96f),
                    backgroundColor = Color.White.copy(alpha = 0.16f),
                    activeContentColor = SpatialGlassPalette.ObsidianTint,
                    activeBackgroundColor = Color.White.copy(alpha = 0.96f),
                )
                val dockButtonPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                val dockChipSize = ChipsDefaults.chipSize(48.dp)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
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

                    Button(
                        onClick = onNextBlueprint,
                        size = ButtonDefaults.Regular,
                        contentPadding = dockButtonPadding,
                        modifier = Modifier
                            .height(48.dp)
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

                    val lockLabel = if (state.isLuBanCollapsed) "拆开鲁班锁" else "鲁班锁"
                    Button(
                        onClick = onToggleLuBanLock,
                        size = ButtonDefaults.Regular,
                        contentPadding = dockButtonPadding,
                        modifier = Modifier
                            .height(48.dp)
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

                    if (state.isLuBanCollapsed) {
                        Button(
                            onClick = onSaveCompoundBlock,
                            size = ButtonDefaults.Regular,
                            contentPadding = dockButtonPadding,
                            modifier = Modifier
                                .height(48.dp)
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
                        colors = toggleColors,
                        modifier = Modifier
                            .height(48.dp)
                            .semantics { contentDescription = "全解锁" },
                    )

                    Button(
                        onClick = onExportWorkshop,
                        size = ButtonDefaults.Regular,
                        contentPadding = dockButtonPadding,
                        modifier = Modifier
                            .height(48.dp)
                            .semantics { contentDescription = "导出成果" },
                    ) {
                        Text(
                            text = "导出成果",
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
                        contentPadding = dockButtonPadding,
                        modifier = Modifier
                            .height(48.dp)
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
