package com.oliverluo.sunmao.ui

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
    onLoadEightCardDag: () -> Unit,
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
            scrimAlpha = 0.95f,
            highlightAccent = SpatialGlassPalette.BrushedBrassMain,
        ) {
            Column(
                modifier = Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 14.dp),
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
                            fontSize = 21.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = SpatialGlassPalette.TextPrimary,
                        maxLines = 1,
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        DrawerActionPill(
                            label = "三卡首屏",
                            desc = "加载三卡精简首屏",
                            accent = SpatialGlassPalette.BlueGlow,
                            onClick = { onLoadTemplate(ApprenticeBlueprints.TEMPLATE_LEAN_SHOWCASE_ID) },
                        )
                        DrawerActionPill(
                            label = "八卡DAG",
                            desc = "加载八卡实时DAG",
                            accent = SpatialGlassPalette.PurpleGlow,
                            onClick = onLoadEightCardDag,
                        )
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
                            accent = SpatialGlassPalette.BrushedBrassLight,
                            onClick = onLaunchLuBanCycle,
                        )
                        Box(
                            modifier = Modifier
                                .heightIn(min = 46.dp)
                                .widthIn(min = 68.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color.White.copy(alpha = 0.16f))
                                .clickable { onClose() }
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                                .semantics { contentDescription = "关闭工具箱" },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "收起",
                                style = PicoTheme.typography.labelLarge.copy(
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                color = Color.White,
                                maxLines = 1,
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // 3-Column Tenon-Sorted Card Chest (Square Gold / Diamond Amethyst / Round Cyan)
                Row(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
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
                        modifier = Modifier.weight(1.30f),
                    )
                }

                // Concise I/O contract guide in footer strip (utilizes bottom breathing space for immediate clarity)
                val activeBp = ApprenticeBlueprints.byIndex(state.activeBlueprintIndex)
                val targetCard = CardCatalog.byId(activeBp.taughtCardId)
                val guideText = if (targetCard != null) {
                    "轻点卡片自动入座 · 当前图谱推荐：${targetCard.title}　${formatCardIoSignature(targetCard)}"
                } else {
                    "轻点卡片自动入座 · 例如 求和　表格 → 数值"
                }
                Spacer(modifier = Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF1F1713).copy(alpha = 0.85f))
                        .border(1.dp, SpatialGlassPalette.BrushedBrassMain.copy(alpha = 0.30f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                ) {
                    Text(
                        text = guideText,
                        style = PicoTheme.typography.labelLarge.copy(
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                        color = Color(0xFFF3E2C3),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                // Saved 1-Level Reusable Lu Ban Compound Blocks Shelf
                if (state.savedCompoundCards.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "已存鲁班块:",
                            style = PicoTheme.typography.labelLarge.copy(
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Medium,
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
                                    .heightIn(min = 44.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(accent.copy(alpha = 0.24f))
                                    .border(1.2.dp, accent, RoundedCornerShape(12.dp))
                                    .clickable { onSpawnCompoundCard(spec.id) }
                                    .padding(horizontal = 14.dp, vertical = 8.dp)
                                    .semantics { contentDescription = "取出鲁班块 ${spec.title}" },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "${spec.title} [${spec.portSignatureZh()}]",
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

                Spacer(modifier = Modifier.height(10.dp))

                // Progressive Apprentice Blueprints Selector Strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "学徒图谱:",
                        style = PicoTheme.typography.labelLarge.copy(
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                        color = SpatialGlassPalette.TextSecondary,
                    )
                    for (bp in ApprenticeBlueprints.blueprints) {
                        val isActive = bp.index == state.activeBlueprintIndex
                        val isDone = bp.index in state.completedBlueprints
                        val bg = when {
                            isActive -> Color.White.copy(alpha = 0.94f)
                            isDone -> SpatialGlassPalette.GoldTenon.copy(alpha = 0.26f)
                            else -> Color.White.copy(alpha = 0.14f)
                        }
                        val fg = if (isActive) SpatialGlassPalette.ObsidianTint else Color.White
                        Box(
                            modifier = Modifier
                                .heightIn(min = 44.dp)
                                .widthIn(min = 52.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(bg)
                                .clickable { onSelectBlueprint(bp.index) }
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                                .semantics { contentDescription = "图谱${bp.index}" },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = if (isDone) "✓${bp.index}" else "${bp.index}",
                                style = PicoTheme.typography.labelMedium.copy(
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                color = fg,
                                maxLines = 1,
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
            .heightIn(min = 46.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(accent.copy(alpha = 0.26f))
            .border(1.2.dp, accent, RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .semantics { contentDescription = desc },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = PicoTheme.typography.labelLarge.copy(
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
            ),
            color = Color.White,
            maxLines = 1,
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
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF231B16).copy(alpha = 0.78f))
            .border(1.dp, accent.copy(alpha = 0.44f), RoundedCornerShape(16.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = title,
            style = PicoTheme.typography.titleSmall.copy(fontSize = 18.sp, fontWeight = FontWeight.Bold),
            color = accent,
            maxLines = 1,
        )
        for (card in cards) {
            val unlocked = state.unlockAllMode || card.id in state.unlockedCardIds
            val dualHint = if (card.isTwoInput) " · 双入" else ""
            val rowIoHint = formatCompactIoHint(card)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 46.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        if (unlocked) Color(0xFF332720).copy(alpha = 0.88f)
                        else Color(0xFF1A1411).copy(alpha = 0.56f)
                    )
                    .border(
                        width = 0.8.dp,
                        color = if (unlocked) accent.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.08f),
                        shape = RoundedCornerShape(10.dp),
                    )
                    .clickable(enabled = unlocked) { onSpawnCard(card.id) }
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .semantics { contentDescription = "取出卡片 ${card.title}" },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                ) {
                    TenonShapeGlyph(
                        type = card.primaryTenonGroup,
                        color = if (unlocked) accent else accent.copy(alpha = 0.36f),
                    )
                    Text(
                        text = "${card.title}$dualHint",
                        style = PicoTheme.typography.bodyMedium.copy(
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                        color = if (unlocked) Color.White else Color.White.copy(alpha = 0.44f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                if (!unlocked) {
                    Text(
                        text = "锁",
                        style = PicoTheme.typography.labelMedium.copy(
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                        color = Color.White.copy(alpha = 0.50f),
                    )
                } else {
                    Text(
                        text = rowIoHint,
                        style = PicoTheme.typography.labelSmall.copy(
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                        color = SpatialGlassPalette.TextSecondary,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun TenonShapeGlyph(type: PortType, color: Color) {
    Canvas(modifier = Modifier.size(16.dp)) {
        val c = Offset(size.width * 0.5f, size.height * 0.5f)
        val r = size.minDimension * 0.38f
        val stroke = Stroke(width = 2.dp.toPx())
        when (type) {
            PortType.TABLE -> {
                drawRoundRect(
                    color = color.copy(alpha = 0.24f),
                    topLeft = Offset(c.x - r, c.y - r),
                    size = Size(r * 2f, r * 2f),
                    cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx()),
                )
                drawRoundRect(
                    color = color,
                    topLeft = Offset(c.x - r, c.y - r),
                    size = Size(r * 2f, r * 2f),
                    cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx()),
                    style = stroke,
                )
            }
            PortType.IMAGE -> rotate(degrees = 45f, pivot = c) {
                val dr = r * 0.88f
                drawRoundRect(
                    color = color.copy(alpha = 0.24f),
                    topLeft = Offset(c.x - dr, c.y - dr),
                    size = Size(dr * 2f, dr * 2f),
                    cornerRadius = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx()),
                )
                drawRoundRect(
                    color = color,
                    topLeft = Offset(c.x - dr, c.y - dr),
                    size = Size(dr * 2f, dr * 2f),
                    cornerRadius = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx()),
                    style = stroke,
                )
            }
            PortType.NUMBER -> {
                drawCircle(color = color.copy(alpha = 0.24f), radius = r, center = c)
                drawCircle(color = color, radius = r, center = c, style = stroke)
            }
        }
    }
}

private fun formatCardIoSignature(card: CardDefinition): String {
    val inStr = if (card.inputPorts.isEmpty()) "数据源" else card.inputPorts.joinToString("+") { it.labelZh }
    val outStr = card.outputType?.labelZh ?: "空间输出"
    return "$inStr → $outStr"
}

private fun formatCompactIoHint(card: CardDefinition): String {
    val inStr = when {
        card.inputPorts.isEmpty() -> "源"
        card.inputPorts.size == 2 -> "双${card.inputPorts[0].labelZh.take(1)}"
        else -> card.inputPorts[0].labelZh.take(1)
    }
    val outStr = card.outputType?.labelZh?.take(1) ?: "显"
    return "$inStr→$outStr"
}
