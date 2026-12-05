package com.oliverluo.sunmao.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oliverluo.spatialkit.GlassPanelFrame
import com.oliverluo.spatialkit.SpatialGlassPalette
import com.oliverluo.sunmao.graph.ApprenticeBlueprints
import com.oliverluo.sunmao.graph.CardCatalog
import com.oliverluo.sunmao.graph.CardDefinition
import com.oliverluo.sunmao.graph.PortType
import com.oliverluo.sunmao.scene.ToolChestDrawerUiState
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text

/**
 * Organized Tool-Chest Drawer sorted cleanly by the 3 sculpted tenon shapes:
 * Square Gold (Table), Amethyst Diamond (Image), and Cyan Round (Number),
 * plus 1-tap living-room templates, saved 1-level reusable Lu Ban blocks, and the Apprentice Blueprints.
 */
@Composable
fun ToolChestDrawerView(
    state: ToolChestDrawerUiState,
    onSpawnCard: (String) -> Unit,
    onSpawnCompoundCard: (String) -> Unit,
    onSelectBlueprint: (Int) -> Unit,
    onLoadTemplate: (String) -> Unit,
    onLaunchLuBanCycle: () -> Unit,
    onClose: () -> Unit,
) {
    if (!state.visible) return

    val unlockedCount = if (state.unlockAllMode) {
        CardCatalog.allDefinitions.size
    } else {
        state.unlockedCardIds.size.coerceAtMost(CardCatalog.allDefinitions.size)
    }

    PicoTheme {
        GlassPanelFrame(
            cornerRadius = 26.dp,
            scrimAlpha = 0.74f,
            highlightAccent = null,
        ) {
            Column(
                modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                // Header row with 1-tap Living-Room Templates (<= 2 pinches from launch!)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "木工工具箱 · $unlockedCount / ${CardCatalog.allDefinitions.size} 卡",
                        style = PicoTheme.typography.titleMedium.copy(
                            fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = SpatialGlassPalette.TextPrimary,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        DrawerActionPill(
                            label = "个人预算仪",
                            desc = "加载个人预算仪",
                            accent = SpatialGlassPalette.GoldTenon,
                            onClick = { onLoadTemplate(ApprenticeBlueprints.TEMPLATE_BUDGET_ID) },
                        )
                        DrawerActionPill(
                            label = "番茄专注台",
                            desc = "加载番茄专注氛围台",
                            accent = Color(0xFF34D399),
                            onClick = { onLoadTemplate(ApprenticeBlueprints.TEMPLATE_POMODORO_ID) },
                        )
                        DrawerActionPill(
                            label = "鲁班循环",
                            desc = "启动八卡鲁班循环",
                            accent = SpatialGlassPalette.PurpleGlow,
                            onClick = onLaunchLuBanCycle,
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color.White.copy(alpha = 0.14f))
                                .clickable { onClose() }
                                .padding(horizontal = 11.dp, vertical = 5.dp)
                                .semantics { contentDescription = "关闭工具箱" },
                        ) {
                            Text(
                                text = "收起",
                                style = PicoTheme.typography.labelLarge.copy(fontSize = 14.sp),
                                color = Color.White,
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(7.dp))

                // 3-Column Tenon-Sorted Card Chest (Square Gold / Diamond Amethyst / Round Cyan)
                Row(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    TenonDrawerColumn(
                        title = "■ 方榫 · 表格",
                        accent = SpatialGlassPalette.GoldTenon,
                        cards = CardCatalog.byTenonGroup(PortType.TABLE),
                        state = state,
                        onSpawnCard = onSpawnCard,
                        modifier = Modifier.weight(1f),
                    )
                    TenonDrawerColumn(
                        title = "◆ 菱榫 · 图像",
                        accent = SpatialGlassPalette.PurpleGlow,
                        cards = CardCatalog.byTenonGroup(PortType.IMAGE),
                        state = state,
                        onSpawnCard = onSpawnCard,
                        modifier = Modifier.weight(1f),
                    )
                    TenonDrawerColumn(
                        title = "● 圆榫 · 数值",
                        accent = SpatialGlassPalette.BlueGlow,
                        cards = CardCatalog.byTenonGroup(PortType.NUMBER),
                        state = state,
                        onSpawnCard = onSpawnCard,
                        modifier = Modifier.weight(1.35f),
                    )
                }

                // Saved 1-Level Reusable Lu Ban Compound Blocks Shelf
                if (state.savedCompoundCards.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "已存鲁班块:",
                            style = PicoTheme.typography.labelLarge.copy(
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = SpatialGlassPalette.GoldTenon,
                        )
                        for (spec in state.savedCompoundCards) {
                            val accent = when (spec.primaryTenonGroup) {
                                PortType.TABLE -> SpatialGlassPalette.GoldTenon
                                PortType.IMAGE -> SpatialGlassPalette.PurpleGlow
                                PortType.NUMBER -> SpatialGlassPalette.BlueGlow
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(accent.copy(alpha = 0.22f))
                                    .border(1.2.dp, accent, RoundedCornerShape(10.dp))
                                    .clickable { onSpawnCompoundCard(spec.id) }
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                                    .semantics { contentDescription = "取出鲁班块 ${spec.title}" },
                            ) {
                                Text(
                                    text = "${spec.title} [${spec.portSignatureZh()}]",
                                    style = PicoTheme.typography.labelMedium.copy(
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                    color = Color.White,
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                // Progressive Apprentice Blueprints Selector Strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "学徒图谱:",
                        style = PicoTheme.typography.labelLarge.copy(fontSize = 14.sp),
                        color = SpatialGlassPalette.TextSecondary,
                    )
                    for (bp in ApprenticeBlueprints.blueprints) {
                        val isActive = bp.index == state.activeBlueprintIndex
                        val isDone = bp.index in state.completedBlueprints
                        val bg = when {
                            isActive -> Color.White.copy(alpha = 0.92f)
                            isDone -> SpatialGlassPalette.GoldTenon.copy(alpha = 0.24f)
                            else -> Color.White.copy(alpha = 0.12f)
                        }
                        val fg = if (isActive) SpatialGlassPalette.ObsidianTint else Color.White
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(bg)
                                .clickable { onSelectBlueprint(bp.index) }
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                                .semantics { contentDescription = "图谱${bp.index}" },
                        ) {
                            Text(
                                text = if (isDone) "✓${bp.index}" else "${bp.index}",
                                style = PicoTheme.typography.labelMedium.copy(
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                color = fg,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DrawerActionPill(
    label: String,
    desc: String,
    accent: Color,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(accent.copy(alpha = 0.24f))
            .border(1.dp, accent, RoundedCornerShape(10.dp))
            .clickable { onClick() }
            .padding(horizontal = 11.dp, vertical = 5.dp)
            .semantics { contentDescription = desc },
    ) {
        Text(
            text = label,
            style = PicoTheme.typography.labelLarge.copy(
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
            ),
            color = Color.White,
        )
    }
}

@Composable
private fun TenonDrawerColumn(
    title: String,
    accent: Color,
    cards: List<CardDefinition>,
    state: ToolChestDrawerUiState,
    onSpawnCard: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Color.White.copy(alpha = 0.06f))
            .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = title,
            style = PicoTheme.typography.titleSmall.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold),
            color = accent,
        )
        for (card in cards) {
            val unlocked = state.unlockAllMode || card.id in state.unlockedCardIds
            val dualHint = if (card.isTwoInput) " · 双入" else ""
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(
                        if (unlocked) Color.White.copy(alpha = 0.12f)
                        else Color.White.copy(alpha = 0.04f)
                    )
                    .clickable(enabled = unlocked) { onSpawnCard(card.id) }
                    .padding(horizontal = 10.dp, vertical = 4.dp)
                    .semantics { contentDescription = "取出卡片 ${card.title}" },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "${card.title}$dualHint",
                    style = PicoTheme.typography.bodyMedium.copy(
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                    color = if (unlocked) Color.White else Color.White.copy(alpha = 0.42f),
                )
                if (!unlocked) {
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "锁",
                        style = PicoTheme.typography.labelMedium.copy(fontSize = 14.sp),
                        color = Color.White.copy(alpha = 0.48f),
                    )
                }
            }
        }
    }
}
