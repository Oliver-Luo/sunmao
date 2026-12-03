package com.oliverluo.sunmao.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oliverluo.spatialkit.GlassPanelFrame
import com.oliverluo.spatialkit.SpatialGlassPalette
import com.oliverluo.sunmao.scene.DockUiState
import com.pico.spatial.ui.design.Button
import com.pico.spatial.ui.design.ButtonDefaults
import com.pico.spatial.ui.design.ChipsDefaults
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.design.ToggleableChip

/**
 * Clean consumer spatial console bar (zero clipped "+" debug row, all text >= 14sp, >= 4.5:1 contrast).
 * Provides Tool-Chest Drawer toggle, Apprentice Blueprints progression, Lu Ban Lock fold/explode,
 * Judge Unlock-All toggle, and Reset.
 */
@Composable
fun SunMaoDockView(
    state: DockUiState,
    onToggleDrawer: () -> Unit,
    onNextBlueprint: () -> Unit,
    onToggleLuBanLock: () -> Unit,
    onToggleUnlockAll: () -> Unit,
    onReset: () -> Unit,
) {
    PicoTheme {
        GlassPanelFrame(
            cornerRadius = 26.dp,
            scrimAlpha = 0.70f,
            highlightAccent = null,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val toggleColors = ChipsDefaults.toggleableChipColors(
                    contentColor = Color.White.copy(alpha = 0.92f),
                    backgroundColor = Color.White.copy(alpha = 0.14f),
                    activeContentColor = SpatialGlassPalette.ObsidianTint,
                    activeBackgroundColor = Color.White.copy(alpha = 0.95f),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ToggleableChip(
                        label = {
                            Text(
                                text = "工具箱",
                                style = PicoTheme.typography.labelLarge.copy(fontSize = 15.sp),
                            )
                        },
                        isToggleOn = state.drawerOpen,
                        onClick = onToggleDrawer,
                        chipSize = ChipsDefaults.Small,
                        colors = toggleColors,
                        modifier = Modifier.semantics { contentDescription = "工具箱" },
                    )

                    Button(
                        onClick = onNextBlueprint,
                        size = ButtonDefaults.Small,
                        modifier = Modifier.semantics { contentDescription = "学徒图谱" },
                    ) {
                        Text(
                            text = "图谱 ${state.activeBlueprintIndex}/12",
                            style = PicoTheme.typography.labelLarge.copy(fontSize = 15.sp),
                        )
                    }

                    val lockLabel = if (state.isLuBanCollapsed) "拆开鲁班锁" else "鲁班锁"
                    Button(
                        onClick = onToggleLuBanLock,
                        size = ButtonDefaults.Small,
                        modifier = Modifier.semantics { contentDescription = lockLabel },
                    ) {
                        Text(
                            text = lockLabel,
                            style = PicoTheme.typography.labelLarge.copy(fontSize = 15.sp),
                        )
                    }

                    ToggleableChip(
                        label = {
                            Text(
                                text = "全解锁",
                                style = PicoTheme.typography.labelLarge.copy(fontSize = 15.sp),
                            )
                        },
                        isToggleOn = state.unlockAllMode,
                        onClick = onToggleUnlockAll,
                        chipSize = ChipsDefaults.Small,
                        colors = toggleColors,
                        modifier = Modifier.semantics { contentDescription = "全解锁" },
                    )

                    Button(
                        onClick = onReset,
                        size = ButtonDefaults.Small,
                        modifier = Modifier.semantics { contentDescription = "重置" },
                    ) {
                        Text(
                            text = "重置",
                            style = PicoTheme.typography.labelLarge.copy(fontSize = 15.sp),
                        )
                    }
                }

                Text(
                    text = state.statusZh,
                    style = PicoTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                    color = SpatialGlassPalette.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
