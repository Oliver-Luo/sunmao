package com.oliverluo.sunmao.graph

data class BlueprintCardSpec(
    val instanceId: String,
    val definitionId: String,
    val boardX: Float,
    val boardY: Float,
    val initialParam: Double? = null,
    val secondaryParam: Double = 0.0,
)

data class BlueprintEdgeSpec(
    val fromId: String,
    val toId: String,
    val toInputSlot: Int = 0,
)

data class GhostTargetSpec(
    val instanceId: String,
    val definitionId: String,
    val boardX: Float,
    val boardY: Float,
    val requiredEdges: List<BlueprintEdgeSpec>,
)

data class ApprenticeBlueprint(
    val index: Int,
    val id: String,
    val titleZh: String,
    val hintZh: String,
    val taughtCardId: String,
    val starterCards: List<BlueprintCardSpec>,
    val starterEdges: List<BlueprintEdgeSpec>,
    val ghost: GhostTargetSpec,
)

/**
 * Ready-to-run practical living-room template activated in <= 2 pinches (< 5 seconds).
 */
data class LivingRoomTemplate(
    val id: String,
    val titleZh: String,
    val subtitleZh: String,
    val cards: List<BlueprintCardSpec>,
    val edges: List<BlueprintEdgeSpec>,
)

object ApprenticeBlueprints {
    val starterUnlockedCardIds: Set<String> = setOf(
        CardCatalog.SRC_DIAL,
        CardCatalog.SINK_GAUGE,
        CardCatalog.SRC_CLOCK,
        CardCatalog.SRC_TABLE,
        CardCatalog.SRC_TIMER,
        CardCatalog.XF_KALEIDO,
        CardCatalog.SINK_POSTER,
    )

    val luBanRoadshowCards: List<BlueprintCardSpec> = listOf(
        BlueprintCardSpec("lb_clock", CardCatalog.SRC_CLOCK, -0.56f, 0.16f, initialParam = 0.0),
        BlueprintCardSpec("lb_noise_a", CardCatalog.XF_NOISE, -0.20f, 0.16f, initialParam = 0.0),
        BlueprintCardSpec("lb_kal_a", CardCatalog.XF_KALEIDO, 0.16f, 0.16f, initialParam = 0.0),
        BlueprintCardSpec("lb_dial", CardCatalog.SRC_DIAL, -0.56f, -0.14f, initialParam = 60.0),
        BlueprintCardSpec("lb_scale", CardCatalog.XF_SCALE, -0.20f, -0.14f, initialParam = 1.5),
        BlueprintCardSpec("lb_noise_b", CardCatalog.XF_NOISE, 0.16f, -0.14f, initialParam = 2.0),
        BlueprintCardSpec("lb_blend", CardCatalog.XF_BLEND, 0.52f, 0.01f, initialParam = 0.0),
        BlueprintCardSpec("lb_chime", CardCatalog.SINK_CHIME, -0.20f, 0.44f),
        BlueprintCardSpec("lb_poster", CardCatalog.SINK_POSTER, 0.84f, 0.04f),
    )

    val luBanRoadshowEdges: List<BlueprintEdgeSpec> = listOf(
        BlueprintEdgeSpec("lb_clock", "lb_noise_a", 0),
        BlueprintEdgeSpec("lb_noise_a", "lb_kal_a", 0),
        BlueprintEdgeSpec("lb_clock", "lb_chime", 0),
        BlueprintEdgeSpec("lb_dial", "lb_scale", 0),
        BlueprintEdgeSpec("lb_scale", "lb_noise_b", 0),
        BlueprintEdgeSpec("lb_kal_a", "lb_blend", 0),
        BlueprintEdgeSpec("lb_noise_b", "lb_blend", 1),
        BlueprintEdgeSpec("lb_blend", "lb_poster", 0),
    )

    const val TEMPLATE_LEAN_SHOWCASE_ID: String = "template_lean_showcase"
    const val TEMPLATE_BUDGET_ID: String = "template_budget"
    const val TEMPLATE_POMODORO_ID: String = "template_pomodoro"

    val leanShowcaseCards: List<BlueprintCardSpec> = listOf(
        BlueprintCardSpec("ls_clock", CardCatalog.SRC_CLOCK, -0.36f, 0.04f, initialParam = 0.0),
        BlueprintCardSpec("ls_noise", CardCatalog.XF_NOISE, 0.00f, 0.04f, initialParam = 0.0),
        BlueprintCardSpec("ls_kaleido", CardCatalog.XF_KALEIDO, 0.36f, 0.04f, initialParam = 0.0),
        BlueprintCardSpec("ls_poster", CardCatalog.SINK_POSTER, 0.84f, 0.04f),
    )

    val leanShowcaseEdges: List<BlueprintEdgeSpec> = listOf(
        BlueprintEdgeSpec("ls_clock", "ls_noise", 0),
        BlueprintEdgeSpec("ls_noise", "ls_kaleido", 0),
        BlueprintEdgeSpec("ls_kaleido", "ls_poster", 0),
    )

    val livingRoomTemplates: List<LivingRoomTemplate> = listOf(
        // 0. 三卡榫卯精简首屏 (Lean Default Showcase): Clock -> Noise -> Kaleidoscope -> Live Wall Poster
        LivingRoomTemplate(
            id = TEMPLATE_LEAN_SHOWCASE_ID,
            titleZh = "三卡精简首屏",
            subtitleZh = "时钟圆榫 → 噪点图菱榫 → 万花筒 → 实时空间壁画",
            cards = leanShowcaseCards,
            edges = leanShowcaseEdges,
        ),
        // 1. 个人预算仪 (Budget Station): Editable 5-Row Expense Table -> Filter / Sum -> Desk Gauge + Thermal Receipt + Chime
        LivingRoomTemplate(
            id = TEMPLATE_BUDGET_ID,
            titleZh = "个人预算仪",
            subtitleZh = "可编辑记账表 → 筛选/求和 → 表盘 · 小票机 · 木琴预警",
            cards = listOf(
                BlueprintCardSpec("bt_table", CardCatalog.SRC_TABLE, -0.56f, 0.14f, initialParam = 0.0),
                BlueprintCardSpec("bt_filter", CardCatalog.XF_FILTER, -0.20f, 0.14f, initialParam = 50.0),
                BlueprintCardSpec("bt_sum", CardCatalog.XF_SUM, 0.16f, 0.14f),
                BlueprintCardSpec("bt_gauge", CardCatalog.SINK_GAUGE, 0.52f, 0.20f),
                BlueprintCardSpec("bt_receipt", CardCatalog.SINK_RECEIPT, 0.16f, -0.15f),
                BlueprintCardSpec("bt_chime", CardCatalog.SINK_CHIME, 0.52f, -0.10f),
            ),
            edges = listOf(
                BlueprintEdgeSpec("bt_table", "bt_filter", 0),
                BlueprintEdgeSpec("bt_filter", "bt_sum", 0),
                BlueprintEdgeSpec("bt_filter", "bt_receipt", 0),
                BlueprintEdgeSpec("bt_sum", "bt_gauge", 0),
                BlueprintEdgeSpec("bt_sum", "bt_chime", 0),
            ),
        ),
        // 2. 番茄专注氛围台 (Pomodoro Ambience): Pomodoro Timer + Clock -> Mood-Shifting Wall Poster + Wood Chime
        LivingRoomTemplate(
            id = TEMPLATE_POMODORO_ID,
            titleZh = "番茄专注氛围台",
            subtitleZh = "番茄钟 + 时钟 → 随专注进度流转的翡翠壁画 + 完工木琴",
            cards = listOf(
                BlueprintCardSpec("pm_timer", CardCatalog.SRC_TIMER, -0.56f, 0.16f, initialParam = 300.0, secondaryParam = 1.0),
                BlueprintCardSpec("pm_clock", CardCatalog.SRC_CLOCK, -0.56f, -0.14f, initialParam = 0.0),
                BlueprintCardSpec("pm_noise_a", CardCatalog.XF_NOISE, -0.20f, 0.16f, initialParam = 0.0),
                BlueprintCardSpec("pm_kal", CardCatalog.XF_KALEIDO, 0.16f, 0.16f, initialParam = 0.0),
                BlueprintCardSpec("pm_noise_b", CardCatalog.XF_NOISE, -0.20f, -0.14f, initialParam = 2.0),
                BlueprintCardSpec("pm_blend", CardCatalog.XF_BLEND, 0.52f, 0.01f, initialParam = 0.0),
                BlueprintCardSpec("pm_chime", CardCatalog.SINK_CHIME, -0.20f, 0.44f),
                BlueprintCardSpec("pm_poster", CardCatalog.SINK_POSTER, 0.84f, 0.04f),
            ),
            edges = listOf(
                BlueprintEdgeSpec("pm_timer", "pm_noise_a", 0),
                BlueprintEdgeSpec("pm_noise_a", "pm_kal", 0),
                BlueprintEdgeSpec("pm_timer", "pm_chime", 0),
                BlueprintEdgeSpec("pm_clock", "pm_noise_b", 0),
                BlueprintEdgeSpec("pm_kal", "pm_blend", 0),
                BlueprintEdgeSpec("pm_noise_b", "pm_blend", 1),
                BlueprintEdgeSpec("pm_blend", "pm_poster", 0),
            ),
        ),
    )

    fun templateById(id: String): LivingRoomTemplate? =
        livingRoomTemplates.firstOrNull { it.id == id }

    val blueprints: List<ApprenticeBlueprint> = listOf(
        // 1. Dial -> Gauge (1-snap onboarding)
        ApprenticeBlueprint(
            index = 1,
            id = "bp_01_dial_gauge",
            titleZh = "初识圆榫·旋钮表盘",
            hintZh = "将「表盘」圆榫接在「旋钮」右侧，看指针实时转动",
            taughtCardId = CardCatalog.SINK_GAUGE,
            starterCards = listOf(
                BlueprintCardSpec("bp1_dial", CardCatalog.SRC_DIAL, -0.22f, 0.06f, initialParam = 45.0),
            ),
            starterEdges = emptyList(),
            ghost = GhostTargetSpec(
                instanceId = "bp1_gauge",
                definitionId = CardCatalog.SINK_GAUGE,
                boardX = 0.22f,
                boardY = 0.06f,
                requiredEdges = listOf(
                    BlueprintEdgeSpec("bp1_dial", "bp1_gauge", 0),
                ),
            ),
        ),
        // 2. Clock -> [Noise] -> Poster (unlocks XF_NOISE)
        ApprenticeBlueprint(
            index = 2,
            id = "bp_02_clock_noise",
            titleZh = "时间画布·时钟噪点",
            hintZh = "把「噪点图」嵌入时钟与壁画之间，让秒针驱动流动纹理",
            taughtCardId = CardCatalog.XF_NOISE,
            starterCards = listOf(
                BlueprintCardSpec("bp2_clock", CardCatalog.SRC_CLOCK, -0.38f, 0.06f, initialParam = 0.0),
                BlueprintCardSpec("bp2_poster", CardCatalog.SINK_POSTER, 0.38f, 0.06f),
            ),
            starterEdges = emptyList(),
            ghost = GhostTargetSpec(
                instanceId = "bp2_noise",
                definitionId = CardCatalog.XF_NOISE,
                boardX = 0.00f,
                boardY = 0.06f,
                requiredEdges = listOf(
                    BlueprintEdgeSpec("bp2_clock", "bp2_noise", 0),
                    BlueprintEdgeSpec("bp2_noise", "bp2_poster", 0),
                ),
            ),
        ),
        // 3. Dial -> [Scale] -> Gauge (unlocks XF_SCALE)
        ApprenticeBlueprint(
            index = 3,
            id = "bp_03_scale_boost",
            titleZh = "倍率放大·数值流转",
            hintZh = "在旋钮与表盘之间接上「倍率」，放大输出数值",
            taughtCardId = CardCatalog.XF_SCALE,
            starterCards = listOf(
                BlueprintCardSpec("bp3_dial", CardCatalog.SRC_DIAL, -0.36f, 0.06f, initialParam = 35.0),
                BlueprintCardSpec("bp3_gauge", CardCatalog.SINK_GAUGE, 0.36f, 0.06f),
            ),
            starterEdges = emptyList(),
            ghost = GhostTargetSpec(
                instanceId = "bp3_scale",
                definitionId = CardCatalog.XF_SCALE,
                boardX = 0.00f,
                boardY = 0.06f,
                requiredEdges = listOf(
                    BlueprintEdgeSpec("bp3_dial", "bp3_scale", 0),
                    BlueprintEdgeSpec("bp3_scale", "bp3_gauge", 0),
                ),
            ),
        ),
        // 4. Timer -> Scale -> [Chime] (unlocks SINK_CHIME)
        ApprenticeBlueprint(
            index = 4,
            id = "bp_04_timer_chime",
            titleZh = "番茄律动·木琴共鸣",
            hintZh = "将「木琴」接到倍率右侧，让倒计时奏出五声音阶",
            taughtCardId = CardCatalog.SINK_CHIME,
            starterCards = listOf(
                BlueprintCardSpec(
                    instanceId = "bp4_timer",
                    definitionId = CardCatalog.SRC_TIMER,
                    boardX = -0.36f,
                    boardY = 0.06f,
                    initialParam = 90.0,
                    secondaryParam = 1.0,
                ),
                BlueprintCardSpec("bp4_scale", CardCatalog.XF_SCALE, 0.00f, 0.06f, initialParam = 1.0),
            ),
            starterEdges = listOf(
                BlueprintEdgeSpec("bp4_timer", "bp4_scale", 0),
            ),
            ghost = GhostTargetSpec(
                instanceId = "bp4_chime",
                definitionId = CardCatalog.SINK_CHIME,
                boardX = 0.36f,
                boardY = 0.06f,
                requiredEdges = listOf(
                    BlueprintEdgeSpec("bp4_scale", "bp4_chime", 0),
                ),
            ),
        ),
        // 5. Table -> [Receipt] (unlocks SINK_RECEIPT)
        ApprenticeBlueprint(
            index = 5,
            id = "bp_05_table_receipt",
            titleZh = "方榫初遇·记账小票",
            hintZh = "将方榫「小票机」拼接到「记账表」右侧打印实时账单",
            taughtCardId = CardCatalog.SINK_RECEIPT,
            starterCards = listOf(
                BlueprintCardSpec("bp5_table", CardCatalog.SRC_TABLE, -0.22f, 0.06f, initialParam = 0.0),
            ),
            starterEdges = emptyList(),
            ghost = GhostTargetSpec(
                instanceId = "bp5_receipt",
                definitionId = CardCatalog.SINK_RECEIPT,
                boardX = 0.22f,
                boardY = 0.06f,
                requiredEdges = listOf(
                    BlueprintEdgeSpec("bp5_table", "bp5_receipt", 0),
                ),
            ),
        ),
        // 6. Table -> [Filter] -> Receipt (unlocks XF_FILTER)
        ApprenticeBlueprint(
            index = 6,
            id = "bp_06_filter_table",
            titleZh = "大额筛选·表格剔除",
            hintZh = "在记账表与小票机之间插入「筛选」，过滤低于阈值的条目",
            taughtCardId = CardCatalog.XF_FILTER,
            starterCards = listOf(
                BlueprintCardSpec("bp6_table", CardCatalog.SRC_TABLE, -0.36f, 0.06f, initialParam = 0.0),
                BlueprintCardSpec("bp6_receipt", CardCatalog.SINK_RECEIPT, 0.36f, 0.06f),
            ),
            starterEdges = emptyList(),
            ghost = GhostTargetSpec(
                instanceId = "bp6_filter",
                definitionId = CardCatalog.XF_FILTER,
                boardX = 0.00f,
                boardY = 0.06f,
                requiredEdges = listOf(
                    BlueprintEdgeSpec("bp6_table", "bp6_filter", 0),
                    BlueprintEdgeSpec("bp6_filter", "bp6_receipt", 0),
                ),
            ),
        ),
        // 7. Table -> Filter -> [Sort] -> Receipt (unlocks XF_SORT)
        ApprenticeBlueprint(
            index = 7,
            id = "bp_07_sort_table",
            titleZh = "金额排序·轻重分明",
            hintZh = "在筛选与小票机之间接上「排序」，按金额高低重排账目",
            taughtCardId = CardCatalog.XF_SORT,
            starterCards = listOf(
                BlueprintCardSpec("bp7_table", CardCatalog.SRC_TABLE, -0.54f, 0.06f, initialParam = 0.0),
                BlueprintCardSpec("bp7_filter", CardCatalog.XF_FILTER, -0.18f, 0.06f, initialParam = 50.0),
                BlueprintCardSpec("bp7_receipt", CardCatalog.SINK_RECEIPT, 0.54f, 0.06f),
            ),
            starterEdges = listOf(
                BlueprintEdgeSpec("bp7_table", "bp7_filter", 0),
            ),
            ghost = GhostTargetSpec(
                instanceId = "bp7_sort",
                definitionId = CardCatalog.XF_SORT,
                boardX = 0.18f,
                boardY = 0.06f,
                requiredEdges = listOf(
                    BlueprintEdgeSpec("bp7_filter", "bp7_sort", 0),
                    BlueprintEdgeSpec("bp7_sort", "bp7_receipt", 0),
                ),
            ),
        ),
        // 8. Table -> Filter -> [Sum] -> Gauge (unlocks XF_SUM)
        ApprenticeBlueprint(
            index = 8,
            id = "bp_08_sum_bridge",
            titleZh = "方圆转换·聚合求和",
            hintZh = "用「求和」把方榫表格汇总为圆榫总金额，驱动右侧表盘",
            taughtCardId = CardCatalog.XF_SUM,
            starterCards = listOf(
                BlueprintCardSpec("bp8_table", CardCatalog.SRC_TABLE, -0.54f, 0.06f, initialParam = 0.0),
                BlueprintCardSpec("bp8_filter", CardCatalog.XF_FILTER, -0.18f, 0.06f, initialParam = 50.0),
                BlueprintCardSpec("bp8_gauge", CardCatalog.SINK_GAUGE, 0.54f, 0.06f),
            ),
            starterEdges = listOf(
                BlueprintEdgeSpec("bp8_table", "bp8_filter", 0),
            ),
            ghost = GhostTargetSpec(
                instanceId = "bp8_sum",
                definitionId = CardCatalog.XF_SUM,
                boardX = 0.18f,
                boardY = 0.06f,
                requiredEdges = listOf(
                    BlueprintEdgeSpec("bp8_filter", "bp8_sum", 0),
                    BlueprintEdgeSpec("bp8_sum", "bp8_gauge", 0),
                ),
            ),
        ),
        // 9. Table(旅行预算) -> Sum -> [FX] -> Gauge (unlocks XF_FX)
        ApprenticeBlueprint(
            index = 9,
            id = "bp_09_fx_budget",
            titleZh = "旅行预算·汇率换算",
            hintZh = "将「汇率」接入求和与表盘之间，即时换算多币种预算",
            taughtCardId = CardCatalog.XF_FX,
            starterCards = listOf(
                BlueprintCardSpec("bp9_table", CardCatalog.SRC_TABLE, -0.54f, 0.06f, initialParam = 1.0),
                BlueprintCardSpec("bp9_sum", CardCatalog.XF_SUM, -0.18f, 0.06f),
                BlueprintCardSpec("bp9_gauge", CardCatalog.SINK_GAUGE, 0.54f, 0.06f),
            ),
            starterEdges = listOf(
                BlueprintEdgeSpec("bp9_table", "bp9_sum", 0),
            ),
            ghost = GhostTargetSpec(
                instanceId = "bp9_fx",
                definitionId = CardCatalog.XF_FX,
                boardX = 0.18f,
                boardY = 0.06f,
                requiredEdges = listOf(
                    BlueprintEdgeSpec("bp9_sum", "bp9_fx", 0),
                    BlueprintEdgeSpec("bp9_fx", "bp9_gauge", 0),
                ),
            ),
        ),
        // 10. Dial A + Dial B -> [Compare] -> Gauge (unlocks XF_COMPARE, 2-input Number merge)
        ApprenticeBlueprint(
            index = 10,
            id = "bp_10_compare_merge",
            titleZh = "双榫合流·数值比大小",
            hintZh = "将两路旋钮分别接入「比大小」的 A/B 槽位，输出差值到表盘",
            taughtCardId = CardCatalog.XF_COMPARE,
            starterCards = listOf(
                BlueprintCardSpec("bp10_dial_a", CardCatalog.SRC_DIAL, -0.42f, 0.20f, initialParam = 80.0),
                BlueprintCardSpec("bp10_dial_b", CardCatalog.SRC_DIAL, -0.42f, -0.10f, initialParam = 35.0),
                BlueprintCardSpec("bp10_gauge", CardCatalog.SINK_GAUGE, 0.38f, 0.05f),
            ),
            starterEdges = emptyList(),
            ghost = GhostTargetSpec(
                instanceId = "bp10_compare",
                definitionId = CardCatalog.XF_COMPARE,
                boardX = -0.02f,
                boardY = 0.05f,
                requiredEdges = listOf(
                    BlueprintEdgeSpec("bp10_dial_a", "bp10_compare", 0),
                    BlueprintEdgeSpec("bp10_dial_b", "bp10_compare", 1),
                    BlueprintEdgeSpec("bp10_compare", "bp10_gauge", 0),
                ),
            ),
        ),
        // 11. Table A + Table B -> [Join] -> Receipt (unlocks XF_JOIN, 2-input Table merge)
        ApprenticeBlueprint(
            index = 11,
            id = "bp_11_join_tables",
            titleZh = "双账合并·表格并表",
            hintZh = "把主表与附表分别接入「并表」双槽，合并明细到小票机",
            taughtCardId = CardCatalog.XF_JOIN,
            starterCards = listOf(
                BlueprintCardSpec("bp11_tbl_a", CardCatalog.SRC_TABLE, -0.44f, 0.20f, initialParam = 0.0),
                BlueprintCardSpec("bp11_tbl_b", CardCatalog.SRC_TABLE, -0.44f, -0.10f, initialParam = 2.0),
                BlueprintCardSpec("bp11_receipt", CardCatalog.SINK_RECEIPT, 0.38f, 0.05f),
            ),
            starterEdges = emptyList(),
            ghost = GhostTargetSpec(
                instanceId = "bp11_join",
                definitionId = CardCatalog.XF_JOIN,
                boardX = -0.02f,
                boardY = 0.05f,
                requiredEdges = listOf(
                    BlueprintEdgeSpec("bp11_tbl_a", "bp11_join", 0),
                    BlueprintEdgeSpec("bp11_tbl_b", "bp11_join", 1),
                    BlueprintEdgeSpec("bp11_join", "bp11_receipt", 0),
                ),
            ),
        ),
        // 12. 8-Card Branching & Merging Lu Ban Lock DAG (unlocks XF_BLEND)
        ApprenticeBlueprint(
            index = 12,
            id = "bp_12_luban_dag",
            titleZh = "八卡鲁班·双流叠图",
            hintZh = "嵌入「叠图」汇合翡翠万花筒与年轮纹理，点亮壁画并可收拢为鲁班锁",
            taughtCardId = CardCatalog.XF_BLEND,
            starterCards = listOf(
                BlueprintCardSpec("lb_clock", CardCatalog.SRC_CLOCK, -0.56f, 0.16f, initialParam = 0.0),
                BlueprintCardSpec("lb_noise_a", CardCatalog.XF_NOISE, -0.20f, 0.16f, initialParam = 0.0),
                BlueprintCardSpec("lb_kal_a", CardCatalog.XF_KALEIDO, 0.16f, 0.16f, initialParam = 0.0),
                BlueprintCardSpec("lb_dial", CardCatalog.SRC_DIAL, -0.56f, -0.14f, initialParam = 60.0),
                BlueprintCardSpec("lb_scale", CardCatalog.XF_SCALE, -0.20f, -0.14f, initialParam = 1.5),
                BlueprintCardSpec("lb_noise_b", CardCatalog.XF_NOISE, 0.16f, -0.14f, initialParam = 2.0),
                BlueprintCardSpec("lb_chime", CardCatalog.SINK_CHIME, -0.20f, 0.44f),
                BlueprintCardSpec("lb_poster", CardCatalog.SINK_POSTER, 0.84f, 0.04f),
            ),
            starterEdges = listOf(
                BlueprintEdgeSpec("lb_clock", "lb_noise_a", 0),
                BlueprintEdgeSpec("lb_noise_a", "lb_kal_a", 0),
                BlueprintEdgeSpec("lb_clock", "lb_chime", 0),
                BlueprintEdgeSpec("lb_dial", "lb_scale", 0),
                BlueprintEdgeSpec("lb_scale", "lb_noise_b", 0),
            ),
            ghost = GhostTargetSpec(
                instanceId = "lb_blend",
                definitionId = CardCatalog.XF_BLEND,
                boardX = 0.52f,
                boardY = 0.01f,
                requiredEdges = listOf(
                    BlueprintEdgeSpec("lb_kal_a", "lb_blend", 0),
                    BlueprintEdgeSpec("lb_noise_b", "lb_blend", 1),
                    BlueprintEdgeSpec("lb_blend", "lb_poster", 0),
                ),
            ),
        ),
    )

    fun byIndex(index: Int): ApprenticeBlueprint {
        val clamped = index.coerceIn(1, blueprints.size)
        return blueprints[clamped - 1]
    }

    fun isBlueprintCompleted(blueprint: ApprenticeBlueprint, graph: DataflowGraph): Boolean {
        val nodes = graph.nodes
        val edges = graph.edges
        val starterIds = blueprint.starterCards.map { it.instanceId }.toSet()
        val ghost = blueprint.ghost

        // Candidate ghost instances: exact instanceId first, then any newly spawned card of matching definition
        val candidates = ArrayList<String>()
        if (nodes[ghost.instanceId]?.definition?.id == ghost.definitionId) {
            candidates.add(ghost.instanceId)
        }
        for (node in nodes.values) {
            if (node.definition.id == ghost.definitionId &&
                node.instanceId != ghost.instanceId &&
                node.instanceId !in starterIds
            ) {
                candidates.add(node.instanceId)
            }
        }
        if (candidates.isEmpty()) return false

        val defBySpecId = HashMap<String, String>()
        for (sc in blueprint.starterCards) {
            defBySpecId[sc.instanceId] = sc.definitionId
        }
        defBySpecId[ghost.instanceId] = ghost.definitionId

        for (ghostInstId in candidates) {
            var allEdgesSatisfied = true
            val touchedIds = LinkedHashSet<String>()
            touchedIds.add(ghostInstId)

            for (req in ghost.requiredEdges) {
                val expectedFrom = if (req.fromId == ghost.instanceId) ghostInstId else req.fromId
                val expectedTo = if (req.toId == ghost.instanceId) ghostInstId else req.toId

                val exactMatch = edges.firstOrNull { e ->
                    e.fromId == expectedFrom &&
                        e.toId == expectedTo &&
                        e.toInputSlot == req.toInputSlot
                }
                if (exactMatch != null) {
                    touchedIds.add(exactMatch.toId)
                    continue
                }

                // Fallback: match by definition types on the same ghost instance & slot
                val reqFromDef = defBySpecId[req.fromId]
                val reqToDef = defBySpecId[req.toId]
                val defMatch = edges.firstOrNull { e ->
                    val fromMatches = if (req.fromId == ghost.instanceId) {
                        e.fromId == ghostInstId
                    } else {
                        nodes[e.fromId]?.definition?.id == reqFromDef
                    }
                    val toMatches = if (req.toId == ghost.instanceId) {
                        e.toId == ghostInstId
                    } else {
                        nodes[e.toId]?.definition?.id == reqToDef
                    }
                    fromMatches && toMatches && e.toInputSlot == req.toInputSlot
                }
                if (defMatch != null) {
                    touchedIds.add(defMatch.toId)
                } else {
                    allEdgesSatisfied = false
                    break
                }
            }

            if (!allEdgesSatisfied) continue

            val outputsValid = touchedIds.all { id ->
                val out = graph.outputOf(id)
                out !is DataValue.Empty && out !is DataValue.Stale
            }
            if (outputsValid) return true
        }
        return false
    }
}
