package com.oliverluo.sunmao.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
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
import com.oliverluo.sunmao.graph.CardCatalog
import com.oliverluo.sunmao.scene.DockUiState
import com.pico.spatial.ui.design.Button
import com.pico.spatial.ui.design.ButtonChip
import com.pico.spatial.ui.design.ButtonDefaults
import com.pico.spatial.ui.design.ChipsDefaults
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.design.ToggleableChip

/**
 * Clean consumer spatial console dock (y = 1.15m, z = -1.06m, pitch = -15°, width = 0.78m)
 * built exclusively with PicoTheme + SpatialUI over smoked obsidian glass (58%).
 * Zero debug buttons in the primary bar; QA detach/repel triggers live in Accessibility actions.
 */
@Composable
fun SunMaoDockView(
    state: DockUiState,
    onSelectRecipe: (String) -> Unit,
    onToggleFold: () -> Unit,
    onToggleHeroArtifact: () -> Unit,
    onSpawnCard: (String) -> Unit,
    onSpawnFoldedCard: (String) -> Unit,
    onReset: () -> Unit,
) {
    PicoTheme {
        GlassPanelFrame(
            cornerRadius = 26.dp,
            scrimAlpha = 0.58f,
            highlightAccent = null,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val recipeChipColors = ChipsDefaults.toggleableChipColors(
                    contentColor = Color.White.copy(alpha = 0.88f),
                    backgroundColor = Color.White.copy(alpha = 0.12f),
                    activeContentColor = SpatialGlassPalette.ObsidianTint,
                    activeBackgroundColor = Color.White.copy(alpha = 0.94f),
                )
                val paletteChipColors = ChipsDefaults.chipColors(
                    contentColor = Color.White.copy(alpha = 0.86f),
                    backgroundColor = Color.White.copy(alpha = 0.12f),
                )
                val customFoldedChipColors = ChipsDefaults.chipColors(
                    contentColor = SpatialGlassPalette.GoldTenon,
                    backgroundColor = SpatialGlassPalette.GoldTenon.copy(alpha = 0.18f),
                )

                // Row 1: Centered Consumer Controls (3 Recipes + Fold/Unfold + Hero Artifact Output + Reset)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    for (recipe in CardCatalog.recipes) {
                        val selected = state.activeRecipeId == recipe.id
                        ToggleableChip(
                            label = { Text(text = recipe.shortLabel) },
                            isToggleOn = selected,
                            onClick = { onSelectRecipe(recipe.id) },
                            chipSize = ChipsDefaults.Small,
                            colors = recipeChipColors,
                            modifier = Modifier.semantics {
                                contentDescription = recipe.shortLabel
                            },
                        )
                    }

                    val foldLabel = if (state.hasFoldedCard) "展开卡" else "折叠链"
                    Button(
                        onClick = onToggleFold,
                        size = ButtonDefaults.Small,
                        enabled = state.hasFoldedCard || state.canFold,
                        modifier = Modifier.semantics { contentDescription = foldLabel },
                    ) {
                        Text(text = foldLabel)
                    }

                    val artifactLabel = state.artifactActionLabel
                    Button(
                        onClick = onToggleHeroArtifact,
                        size = ButtonDefaults.Small,
                        modifier = Modifier.semantics { contentDescription = artifactLabel },
                    ) {
                        Text(text = artifactLabel)
                    }

                    Button(
                        onClick = onReset,
                        size = ButtonDefaults.Small,
                        modifier = Modifier.semantics { contentDescription = "重置" },
                    ) {
                        Text(text = "重置")
                    }
                }

                // Row 2: Compact Card Palette Chips + Concise Status Whisper
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = state.lastStatusZh,
                        style = PicoTheme.typography.labelMedium.copy(fontSize = 13.sp),
                        color = SpatialGlassPalette.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(0.36f),
                    )

                    Row(
                        modifier = Modifier
                            .weight(0.64f)
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        for (customTitle in state.savedFoldedTitles) {
                            ButtonChip(
                                label = { Text(text = "★$customTitle") },
                                onClick = { onSpawnFoldedCard(customTitle) },
                                chipSize = ChipsDefaults.Small,
                                colors = customFoldedChipColors,
                                modifier = Modifier.semantics {
                                    contentDescription = "添加自定义卡 $customTitle"
                                },
                            )
                        }
                        for ((defId, chipLabel) in quickSpawnPalette) {
                            ButtonChip(
                                label = { Text(text = chipLabel) },
                                onClick = { onSpawnCard(defId) },
                                chipSize = ChipsDefaults.Small,
                                colors = paletteChipColors,
                                modifier = Modifier.semantics {
                                    contentDescription = "添加卡片 $chipLabel"
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

private val quickSpawnPalette = listOf(
    CardCatalog.SRC_NOISE to "+噪点",
    CardCatalog.XF_KALEIDOSCOPE to "+万花筒",
    CardCatalog.XF_PALETTE to "+色谱",
    CardCatalog.XF_RIPPLE to "+波纹",
    CardCatalog.SINK_POSTER to "+海报",
    CardCatalog.SRC_RECEIPT to "+小票",
    CardCatalog.XF_FILTER_GT50 to "+筛选",
    CardCatalog.XF_SUM to "+求和",
    CardCatalog.SINK_BAR_CHART to "+柱图",
    CardCatalog.XF_FX_RATE to "+汇率",
)
