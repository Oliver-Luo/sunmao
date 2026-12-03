package com.oliverluo.sunmao.graph

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.round
import kotlin.math.sin
import kotlin.math.sqrt

data class RecipeCardPlacement(
    val instanceId: String,
    val definitionId: String,
    val boardX: Float,
    val boardY: Float,
    val initialParam: Double? = null,
    val isTray: Boolean = false,
)

data class RecipePreset(
    val id: String,
    val nameZh: String,
    val shortLabel: String,
    val cards: List<RecipeCardPlacement>,
    val initialEdges: List<Pair<String, String>>,
    val defaultFoldChain: List<String>,
    val defaultFoldName: String,
    val demoDetachCardId: String,
    val demoRepelCardId: String,
    val demoRepelTargetId: String,
)

object CardCatalog {
    // Source card IDs
    const val SRC_RECEIPT = "src_receipt"
    const val SRC_ITINERARY = "src_itinerary"
    const val SRC_NOISE = "src_noise"
    const val SRC_NUMBER = "src_number"

    // Transform card IDs
    const val XF_FILTER_GT50 = "xf_filter_gt50"
    const val XF_GROUP_CAT = "xf_group_cat"
    const val XF_SORT = "xf_sort"
    const val XF_SUM = "xf_sum"
    const val XF_FX_RATE = "xf_fx_rate"
    const val XF_DISCOUNT = "xf_discount"
    const val XF_TEXT_SUMMARY = "xf_text_summary"
    const val XF_KALEIDOSCOPE = "xf_kaleidoscope"
    const val XF_PALETTE = "xf_palette"
    const val XF_RIPPLE = "xf_ripple"

    // Sink card IDs
    const val SINK_BAR_CHART = "sink_bar_chart"
    const val SINK_BUDGET_TABLE = "sink_budget_table"
    const val SINK_KPI = "sink_kpi"
    const val SINK_POSTER = "sink_poster"
    const val SINK_NOTE = "sink_note"

    // Recipe preset IDs
    const val RECIPE_RECEIPT = "recipe_receipt"
    const val RECIPE_BUDGET = "recipe_budget"
    const val RECIPE_POSTER = "recipe_poster"

    private const val CANVAS_SIZE = 64

    private val receiptPresets: List<List<Triple<String, String, String>>> = listOf(
        // 0: 今日小票 (sum=493, >50 sum=443)
        listOf(
            Triple("手冲咖啡", "餐饮", "38"),
            Triple("牛肉面", "餐饮", "58"),
            Triple("有机草莓", "生鲜", "72"),
            Triple("蓝牙耳机", "数码", "249"),
            Triple("矿泉水", "饮品", "12"),
            Triple("抹茶蛋糕", "甜品", "64"),
        ),
        // 1: 聚餐小票 (sum=588, >50 sum=510)
        listOf(
            Triple("炭烤和牛", "餐饮", "198"),
            Triple("冰鲜刺身", "生鲜", "168"),
            Triple("梅子气泡", "饮品", "42"),
            Triple("日式拉面", "餐饮", "56"),
            Triple("焦糖布丁", "甜品", "36"),
            Triple("清酒一壶", "饮品", "88"),
        ),
        // 2: 超市小票 (sum=480, >50 sum=428)
        listOf(
            Triple("鲜牛奶", "生鲜", "28"),
            Triple("进口车厘子", "生鲜", "128"),
            Triple("无线鼠标", "数码", "159"),
            Triple("全麦吐司", "餐饮", "24"),
            Triple("洗衣凝珠", "日用", "65"),
            Triple("黑巧礼盒", "甜品", "76"),
        ),
    )

    private val itineraryPresets: List<List<Triple<String, String, String>>> = listOf(
        // 0: 京都3日 (sum=1100 USD, *7.2 = 7920 CNY)
        listOf(
            Triple("机票", "交通", "420"),
            Triple("酒店", "住宿", "360"),
            Triple("新干线", "交通", "115"),
            Triple("拉面餐饮", "餐饮", "68"),
            Triple("门票", "游览", "45"),
            Triple("伴手礼", "购物", "92"),
        ),
        // 1: 东京5日 (sum=1600 USD, *7.2 = 11520 CNY)
        listOf(
            Triple("往返机票", "交通", "520"),
            Triple("银座酒店", "住宿", "640"),
            Triple("地铁周游", "交通", "55"),
            Triple("寿司怀石", "餐饮", "165"),
            Triple("美术馆票", "游览", "40"),
            Triple("秋叶原", "购物", "180"),
        ),
        // 2: 大阪4日 (sum=1120 USD, *7.2 = 8064 CNY)
        listOf(
            Triple("机票", "交通", "380"),
            Triple("难波民宿", "住宿", "340"),
            Triple("关西铁路", "交通", "75"),
            Triple("道顿堀", "餐饮", "110"),
            Triple("环球影城", "游览", "95"),
            Triple("药妆手信", "购物", "120"),
        ),
    )

    private val paletteDefs: List<Pair<String, IntArray>> = listOf(
        "玉石" to intArrayOf(0x0A2E36, 0x147D73, 0x34D399, 0xA7F3D0, 0xFEF3C7),
        "落日" to intArrayOf(0x1E1B4B, 0x9D174D, 0xF97316, 0xFBBF24, 0xFEF9C3),
        "青墨" to intArrayOf(0x0F172A, 0x1E3A5F, 0x38BDF8, 0xBAE6FD, 0xF8FAFC),
        "暮紫" to intArrayOf(0x1E103A, 0x6D28D9, 0xC084FC, 0xF472B6, 0xFDF2F8),
    )

    val allDefinitions: List<CardDefinition> = listOf(
        // ---- SOURCES (4) ----
        CardDefinition(
            id = SRC_RECEIPT,
            title = "小票明细",
            role = CardRole.SOURCE,
            inputType = null,
            outputType = PortType.TABLE,
            defaultParam = CardParam(
                key = "batch",
                labelZh = "小票",
                value = 0.0,
                min = 0.0,
                max = 2.0,
                step = 1.0,
                optionLabels = listOf("今日小票", "聚餐小票", "超市小票"),
            ),
            evaluator = { _, param ->
                val idx = round(param).toInt().coerceIn(0, receiptPresets.lastIndex)
                val rows = receiptPresets[idx].map { (item, cat, amt) ->
                    mapOf("项目" to item, "分类" to cat, "金额" to amt)
                }
                DataValue.Table(
                    columns = listOf("项目", "分类", "金额"),
                    rows = rows,
                    labelColumn = "项目",
                    valueColumn = "金额",
                )
            },
        ),
        CardDefinition(
            id = SRC_ITINERARY,
            title = "行程单",
            role = CardRole.SOURCE,
            inputType = null,
            outputType = PortType.TABLE,
            defaultParam = CardParam(
                key = "trip",
                labelZh = "行程",
                value = 0.0,
                min = 0.0,
                max = 2.0,
                step = 1.0,
                optionLabels = listOf("京都3日", "东京5日", "大阪4日"),
            ),
            evaluator = { _, param ->
                val idx = round(param).toInt().coerceIn(0, itineraryPresets.lastIndex)
                val rows = itineraryPresets[idx].map { (item, cat, amt) ->
                    mapOf("项目" to item, "分类" to cat, "金额($)" to amt)
                }
                DataValue.Table(
                    columns = listOf("项目", "分类", "金额($)"),
                    rows = rows,
                    labelColumn = "项目",
                    valueColumn = "金额($)",
                )
            },
        ),
        CardDefinition(
            id = SRC_NOISE,
            title = "噪点画布",
            role = CardRole.SOURCE,
            inputType = null,
            outputType = PortType.VISUAL,
            defaultParam = CardParam(
                key = "seed",
                labelZh = "种子",
                value = 1.0,
                min = 1.0,
                max = 6.0,
                step = 1.0,
            ),
            evaluator = { _, param ->
                val seed = round(param).toInt().coerceIn(1, 6)
                generateNoiseCanvas(CANVAS_SIZE, CANVAS_SIZE, seed)
            },
        ),
        CardDefinition(
            id = SRC_NUMBER,
            title = "数值源",
            role = CardRole.SOURCE,
            inputType = null,
            outputType = PortType.NUMBER,
            defaultParam = CardParam(
                key = "value",
                labelZh = "数值",
                value = 100.0,
                min = 50.0,
                max = 500.0,
                step = 50.0,
            ),
            evaluator = { _, param ->
                DataValue.NumberVal(value = round2(param), unit = "¥", label = "数值")
            },
        ),

        // ---- TRANSFORMS (10) ----
        CardDefinition(
            id = XF_FILTER_GT50,
            title = "筛选>50",
            role = CardRole.TRANSFORM,
            inputType = PortType.TABLE,
            outputType = PortType.TABLE,
            defaultParam = CardParam(
                key = "threshold",
                labelZh = "阈值",
                value = 50.0,
                min = 0.0,
                max = 200.0,
                step = 25.0,
            ),
            evaluator = { input, param ->
                val table = input as? DataValue.Table ?: return@CardDefinition DataValue.Stale
                val valCol = resolveValueColumn(table)
                val (kept, dropped) = table.rows.partition { row ->
                    parseNumeric(row[valCol]) > param
                }
                table.copy(rows = kept, filteredOutRows = dropped)
            },
        ),
        CardDefinition(
            id = XF_GROUP_CAT,
            title = "按类分组",
            role = CardRole.TRANSFORM,
            inputType = PortType.TABLE,
            outputType = PortType.TABLE,
            defaultParam = null,
            evaluator = { input, _ ->
                val table = input as? DataValue.Table ?: return@CardDefinition DataValue.Stale
                val catCol = when {
                    "分类" in table.columns -> "分类"
                    table.labelColumn.isNotBlank() -> table.labelColumn
                    else -> table.columns.firstOrNull().orEmpty()
                }
                val valCol = resolveValueColumn(table)
                val outValCol = if (isUsdTable(table)) valCol else "金额"
                val totals = LinkedHashMap<String, Double>()
                for (row in table.rows) {
                    val key = row[catCol].orEmpty().ifBlank { "其他" }
                    totals[key] = (totals[key] ?: 0.0) + parseNumeric(row[valCol])
                }
                val sortedRows = totals.entries
                    .sortedByDescending { it.value }
                    .map { (cat, sum) ->
                        mapOf("分类" to cat, outValCol to formatCompactNumber(sum))
                    }
                DataValue.Table(
                    columns = listOf("分类", outValCol),
                    rows = sortedRows,
                    labelColumn = "分类",
                    valueColumn = outValCol,
                )
            },
        ),
        CardDefinition(
            id = XF_SORT,
            title = "排序",
            role = CardRole.TRANSFORM,
            inputType = PortType.TABLE,
            outputType = PortType.TABLE,
            defaultParam = CardParam(
                key = "order",
                labelZh = "顺序",
                value = 0.0,
                min = 0.0,
                max = 1.0,
                step = 1.0,
                optionLabels = listOf("降序", "升序"),
            ),
            evaluator = { input, param ->
                val table = input as? DataValue.Table ?: return@CardDefinition DataValue.Stale
                val valCol = resolveValueColumn(table)
                val ascending = round(param).toInt() == 1
                val sorted = if (ascending) {
                    table.rows.sortedBy { parseNumeric(it[valCol]) }
                } else {
                    table.rows.sortedByDescending { parseNumeric(it[valCol]) }
                }
                table.copy(rows = sorted)
            },
        ),
        CardDefinition(
            id = XF_SUM,
            title = "聚合求和",
            role = CardRole.TRANSFORM,
            inputType = PortType.TABLE,
            outputType = PortType.NUMBER,
            defaultParam = null,
            evaluator = { input, _ ->
                val table = input as? DataValue.Table ?: return@CardDefinition DataValue.Stale
                val valCol = resolveValueColumn(table)
                var sum = 0.0
                for (row in table.rows) {
                    sum += parseNumeric(row[valCol])
                }
                val unit = if (isUsdTable(table)) "$" else "¥"
                DataValue.NumberVal(
                    value = round2(sum),
                    unit = unit,
                    label = "合计",
                    itemCount = table.rows.size,
                )
            },
        ),
        CardDefinition(
            id = XF_FX_RATE,
            title = "汇率×7.2",
            role = CardRole.TRANSFORM,
            inputType = PortType.NUMBER,
            outputType = PortType.NUMBER,
            defaultParam = CardParam(
                key = "rate",
                labelZh = "汇率",
                value = 7.2,
                min = 6.0,
                max = 8.4,
                step = 0.6,
            ),
            evaluator = { input, param ->
                val num = input as? DataValue.NumberVal ?: return@CardDefinition DataValue.Stale
                DataValue.NumberVal(
                    value = round2(num.value * param),
                    unit = "¥",
                    label = "折合",
                )
            },
        ),
        CardDefinition(
            id = XF_DISCOUNT,
            title = "折扣×0.8",
            role = CardRole.TRANSFORM,
            inputType = PortType.NUMBER,
            outputType = PortType.NUMBER,
            defaultParam = CardParam(
                key = "factor",
                labelZh = "折扣",
                value = 0.8,
                min = 0.5,
                max = 0.9,
                step = 0.1,
            ),
            evaluator = { input, param ->
                val num = input as? DataValue.NumberVal ?: return@CardDefinition DataValue.Stale
                DataValue.NumberVal(
                    value = round2(num.value * param),
                    unit = num.unit,
                    label = "折后",
                )
            },
        ),
        CardDefinition(
            id = XF_TEXT_SUMMARY,
            title = "文字摘要",
            role = CardRole.TRANSFORM,
            inputType = PortType.TABLE,
            outputType = PortType.TEXT,
            defaultParam = null,
            evaluator = { input, _ ->
                val table = input as? DataValue.Table ?: return@CardDefinition DataValue.Stale
                val labelCol = table.labelColumn.ifBlank { table.columns.firstOrNull().orEmpty() }
                val valCol = resolveValueColumn(table)
                val unit = if (isUsdTable(table)) "$" else "¥"
                if (table.rows.isEmpty()) {
                    DataValue.TextVal(text = "共0笔 · 合计${unit}0", headline = "暂无记录")
                } else {
                    var sum = 0.0
                    var topRow = table.rows.first()
                    var topVal = Double.NEGATIVE_INFINITY
                    for (row in table.rows) {
                        val v = parseNumeric(row[valCol])
                        sum += v
                        if (v > topVal) {
                            topVal = v
                            topRow = row
                        }
                    }
                    val topLabel = topRow[labelCol].orEmpty().ifBlank { "最高项" }
                    val headline = "$topLabel $unit${formatCompactNumber(topVal)}"
                    val text = "共${table.rows.size}笔 · 合计$unit${formatCompactNumber(sum)}"
                    DataValue.TextVal(text = text, headline = headline)
                }
            },
        ),
        CardDefinition(
            id = XF_KALEIDOSCOPE,
            title = "万花筒",
            role = CardRole.TRANSFORM,
            inputType = PortType.VISUAL,
            outputType = PortType.VISUAL,
            defaultParam = CardParam(
                key = "folds",
                labelZh = "瓣数",
                value = 2.0,
                min = 0.0,
                max = 2.0,
                step = 1.0,
                optionLabels = listOf("4瓣", "6瓣", "8瓣"),
            ),
            evaluator = { input, param ->
                val vis = input as? DataValue.VisualVal ?: return@CardDefinition DataValue.Stale
                val idx = round(param).toInt().coerceIn(0, 2)
                val folds = when (idx) {
                    0 -> 4
                    1 -> 6
                    else -> 8
                }
                applyKaleidoscope(vis, folds)
            },
        ),
        CardDefinition(
            id = XF_PALETTE,
            title = "色谱着色",
            role = CardRole.TRANSFORM,
            inputType = PortType.VISUAL,
            outputType = PortType.VISUAL,
            defaultParam = CardParam(
                key = "palette",
                labelZh = "色谱",
                value = 0.0,
                min = 0.0,
                max = 3.0,
                step = 1.0,
                optionLabels = listOf("玉石", "落日", "青墨", "暮紫"),
            ),
            evaluator = { input, param ->
                val vis = input as? DataValue.VisualVal ?: return@CardDefinition DataValue.Stale
                val idx = round(param).toInt().coerceIn(0, paletteDefs.lastIndex)
                applyPalette(vis, paletteDefs[idx].first, paletteDefs[idx].second)
            },
        ),
        CardDefinition(
            id = XF_RIPPLE,
            title = "波纹扭曲",
            role = CardRole.TRANSFORM,
            inputType = PortType.VISUAL,
            outputType = PortType.VISUAL,
            defaultParam = CardParam(
                key = "intensity",
                labelZh = "强度",
                value = 3.0,
                min = 1.0,
                max = 5.0,
                step = 1.0,
            ),
            evaluator = { input, param ->
                val vis = input as? DataValue.VisualVal ?: return@CardDefinition DataValue.Stale
                applyRippleWarp(vis, param.coerceIn(1.0, 5.0))
            },
        ),

        // ---- SINKS (5) ----
        CardDefinition(
            id = SINK_BAR_CHART,
            title = "柱状图",
            role = CardRole.SINK,
            inputType = PortType.TABLE,
            outputType = null,
            defaultParam = null,
            evaluator = { input, _ ->
                input as? DataValue.Table ?: DataValue.Stale
            },
        ),
        CardDefinition(
            id = SINK_BUDGET_TABLE,
            title = "预算表",
            role = CardRole.SINK,
            inputType = PortType.TABLE,
            outputType = null,
            defaultParam = null,
            evaluator = { input, _ ->
                input as? DataValue.Table ?: DataValue.Stale
            },
        ),
        CardDefinition(
            id = SINK_KPI,
            title = "数字大屏",
            role = CardRole.SINK,
            inputType = PortType.NUMBER,
            outputType = null,
            defaultParam = null,
            evaluator = { input, _ ->
                input as? DataValue.NumberVal ?: DataValue.Stale
            },
        ),
        CardDefinition(
            id = SINK_POSTER,
            title = "海报框",
            role = CardRole.SINK,
            inputType = PortType.VISUAL,
            outputType = null,
            defaultParam = null,
            evaluator = { input, _ ->
                input as? DataValue.VisualVal ?: DataValue.Stale
            },
        ),
        CardDefinition(
            id = SINK_NOTE,
            title = "摘要卡",
            role = CardRole.SINK,
            inputType = PortType.TEXT,
            outputType = null,
            defaultParam = null,
            evaluator = { input, _ ->
                input as? DataValue.TextVal ?: DataValue.Stale
            },
        ),
    )

    private val definitionMap: Map<String, CardDefinition> = allDefinitions.associateBy { it.id }

    fun byId(id: String): CardDefinition? = definitionMap[id]

    val recipes: List<RecipePreset> = listOf(
        // Default launch recipe: launch directly into Poster Studio
        RecipePreset(
            id = RECIPE_POSTER,
            nameZh = "配方三·空间海报工坊",
            shortLabel = "配方3·海报",
            cards = listOf(
                RecipeCardPlacement("r3_noise", SRC_NOISE, -0.56f, 0.08f),
                RecipeCardPlacement("r3_kal", XF_KALEIDOSCOPE, -0.22f, 0.08f),
                RecipeCardPlacement("r3_pal", XF_PALETTE, 0.12f, 0.08f),
                // Hero Poster Sink is 1.35x wider (0.459m), so center = 0.12 + 0.17 + 0.2295 = +0.52f
                RecipeCardPlacement("r3_post", SINK_POSTER, 0.52f, 0.08f),
                // Lower angled spare tool tray (70% scale, worldY = 1.32m -> boardY = -0.18f, pitch = -25°)
                RecipeCardPlacement("r3_rip", XF_RIPPLE, -0.18f, -0.18f, isTray = true),
                RecipeCardPlacement("r3_num", SRC_NUMBER, 0.18f, -0.18f, isTray = true),
            ),
            initialEdges = listOf(
                "r3_noise" to "r3_kal",
                "r3_kal" to "r3_pal",
                "r3_pal" to "r3_post",
            ),
            defaultFoldChain = listOf("r3_kal", "r3_pal"),
            defaultFoldName = "玉石滤镜",
            demoDetachCardId = "r3_kal",
            demoRepelCardId = "r3_num",
            demoRepelTargetId = "r3_rip",
        ),
        RecipePreset(
            id = RECIPE_RECEIPT,
            nameZh = "配方一·小票秒出图",
            shortLabel = "配方1·小票",
            cards = listOf(
                RecipeCardPlacement("r1_src", SRC_RECEIPT, -0.34f, 0.08f),
                RecipeCardPlacement("r1_flt", XF_FILTER_GT50, 0.00f, 0.08f),
                RecipeCardPlacement("r1_sum", XF_SUM, 0.34f, 0.08f),
                // Lower angled spare tool tray kept left-of-center so x=+0.34 is completely clear for printed receipt!
                RecipeCardPlacement("r1_bar", SINK_BAR_CHART, -0.28f, -0.18f, isTray = true),
                RecipeCardPlacement("r1_vis", XF_KALEIDOSCOPE, 0.02f, -0.18f, isTray = true),
            ),
            initialEdges = listOf("r1_src" to "r1_flt", "r1_flt" to "r1_sum"),
            defaultFoldChain = listOf("r1_flt", "r1_sum"),
            defaultFoldName = "大额求和",
            demoDetachCardId = "r1_flt",
            demoRepelCardId = "r1_vis",
            demoRepelTargetId = "r1_sum",
        ),
        RecipePreset(
            id = RECIPE_BUDGET,
            nameZh = "配方二·行程算预算",
            shortLabel = "配方2·预算",
            cards = listOf(
                RecipeCardPlacement("r2_src", SRC_ITINERARY, -0.68f, 0.08f),
                RecipeCardPlacement("r2_grp", XF_GROUP_CAT, -0.34f, 0.08f),
                RecipeCardPlacement("r2_sum", XF_SUM, 0.00f, 0.08f),
                RecipeCardPlacement("r2_fx", XF_FX_RATE, 0.34f, 0.08f),
                RecipeCardPlacement("r2_kpi", SINK_KPI, 0.68f, 0.08f),
            ),
            initialEdges = listOf(
                "r2_src" to "r2_grp",
                "r2_grp" to "r2_sum",
                "r2_sum" to "r2_fx",
                "r2_fx" to "r2_kpi",
            ),
            defaultFoldChain = listOf("r2_grp", "r2_sum", "r2_fx"),
            defaultFoldName = "总预算器",
            demoDetachCardId = "r2_sum",
            demoRepelCardId = "r2_fx",
            demoRepelTargetId = "r2_grp",
        ),
    )

    private val recipeMap: Map<String, RecipePreset> = recipes.associateBy { it.id }

    fun recipeById(id: String): RecipePreset = recipeMap[id] ?: recipes.first()

    // ---- Table helpers ----

    private fun resolveValueColumn(table: DataValue.Table): String =
        table.valueColumn.ifBlank { table.columns.lastOrNull().orEmpty() }

    private fun isUsdTable(table: DataValue.Table): Boolean =
        table.valueColumn.contains("$") ||
            table.valueColumn.contains("美元") ||
            table.columns.any { it.contains("$") || it.contains("美元") }

    private fun parseNumeric(raw: String?): Double {
        if (raw.isNullOrBlank()) return 0.0
        val cleaned = raw.trim().replace("¥", "").replace("$", "").replace(",", "")
        return cleaned.toDoubleOrNull() ?: 0.0
    }

    private fun round2(v: Double): Double = round(v * 100.0) / 100.0

    private fun formatCompactNumber(v: Double): String {
        val rounded = round(v)
        return if (abs(v - rounded) < 1e-6) {
            rounded.toLong().toString()
        } else {
            val scaled = round(v * 100.0).toLong()
            val sign = if (scaled < 0L) "-" else ""
            val absScaled = abs(scaled)
            val whole = absScaled / 100L
            val frac = absScaled % 100L
            if (frac % 10L == 0L) "$sign$whole.${frac / 10L}"
            else "$sign$whole.${frac.toString().padStart(2, '0')}"
        }
    }

    // ---- Pure-Kotlin procedural visual synthesis & filters (64x64 ARGB) ----

    private fun hash2(ix: Int, iy: Int, seed: Int): Double {
        var h = ix * 374761393 + iy * 668265263 + seed * 1442695041
        h = (h xor (h ushr 13)) * 1274126177
        h = h xor (h ushr 16)
        return (h and 0x7FFFFFFF).toDouble() / 2147483647.0
    }

    private fun valueNoise2D(x: Double, y: Double, seed: Int): Double {
        val ix = floor(x).toInt()
        val iy = floor(y).toInt()
        val fx = x - ix
        val fy = y - iy
        val ux = fx * fx * (3.0 - 2.0 * fx)
        val uy = fy * fy * (3.0 - 2.0 * fy)

        val n00 = hash2(ix, iy, seed)
        val n10 = hash2(ix + 1, iy, seed)
        val n01 = hash2(ix, iy + 1, seed)
        val n11 = hash2(ix + 1, iy + 1, seed)

        val nx0 = n00 + (n10 - n00) * ux
        val nx1 = n01 + (n11 - n01) * ux
        return nx0 + (nx1 - nx0) * uy
    }

    private fun generateNoiseCanvas(width: Int, height: Int, seed: Int): DataValue.VisualVal {
        val pixels = IntArray(width * height)
        val ox = seed * 3.71
        val oy = seed * 5.29
        val invW = 1.0 / width.toDouble()
        val invH = 1.0 / height.toDouble()

        for (y in 0 until height) {
            val v = (y + 0.5) * invH
            val rowOff = y * width
            for (x in 0 until width) {
                val u = (x + 0.5) * invW

                // 3-octave smooth value-noise fBm
                val n1 = valueNoise2D(u * 3.8 + ox, v * 3.8 + oy, seed * 11 + 3)
                val n2 = valueNoise2D(u * 7.6 + ox * 1.7, v * 7.6 + oy * 1.7, seed * 23 + 7)
                val n3 = valueNoise2D(u * 15.2 + ox * 2.3, v * 15.2 + oy * 2.3, seed * 37 + 13)
                val fbm = n1 * 0.56 + n2 * 0.29 + n3 * 0.15

                // Subtle Voronoi cellular ridge blend (4x4 cells)
                val vx = u * 4.2 + seed * 0.43
                val vy = v * 4.2 + seed * 0.67
                val cx = floor(vx).toInt()
                val cy = floor(vy).toInt()
                var d1 = 99.0
                var d2 = 99.0
                for (dy in -1..1) {
                    for (dx in -1..1) {
                        val nx = cx + dx
                        val ny = cy + dy
                        val px = nx + 0.14 + 0.72 * hash2(nx, ny, seed * 53 + 19)
                        val py = ny + 0.14 + 0.72 * hash2(nx, ny, seed * 71 + 29)
                        val dist = hypot(px - vx, py - vy)
                        if (dist < d1) {
                            d2 = d1
                            d1 = dist
                        } else if (dist < d2) {
                            d2 = dist
                        }
                    }
                }
                val cellBody = (1.0 - d1 * 0.92).coerceIn(0.0, 1.0)
                val cellRidge = ((d2 - d1) * 1.6).coerceIn(0.0, 1.0)
                val vor = cellBody * 0.55 + cellRidge * 0.45

                val raw = fbm * 0.66 + vor * 0.34
                val t = ((raw - 0.20) / 0.60).coerceIn(0.0, 1.0)
                val smoothT = t * t * (3.0 - 2.0 * t) * 0.35 + t * 0.65

                // Refined cool indigo-silver tones
                val r = (18.0 + smoothT * 218.0).toInt().coerceIn(0, 255)
                val g = (24.0 + smoothT * 218.0).toInt().coerceIn(0, 255)
                val b = (42.0 + smoothT * 208.0 + sin(smoothT * PI) * 18.0).toInt().coerceIn(0, 255)
                pixels[rowOff + x] = packArgb(r, g, b)
            }
        }
        return DataValue.VisualVal(
            width = width,
            height = height,
            pixels = pixels,
            paletteName = "银灰",
            symmetryFolds = 1,
        )
    }

    private fun applyKaleidoscope(src: DataValue.VisualVal, folds: Int): DataValue.VisualVal {
        val w = src.width
        val h = src.height
        val out = IntArray(w * h)
        val cx = (w - 1) * 0.5
        val cy = (h - 1) * 0.5
        val invHalf = 2.0 / minOf(w, h).toDouble()
        val foldsD = folds.toDouble()
        val maxX = (w - 1).toDouble()
        val maxY = (h - 1).toDouble()

        for (y in 0 until h) {
            val dy = (y - cy) * invHalf
            val ay = abs(dy)
            val rowOff = y * w
            for (x in 0 until w) {
                val dx = (x - cx) * invHalf
                val ax = abs(dx)

                val r: Double
                val foldedAngle: Double
                when (folds) {
                    8 -> {
                        val hi = if (ax >= ay) ax else ay
                        val lo = if (ax >= ay) ay else ax
                        r = hypot(hi, lo)
                        val theta = atan2(lo, hi) // [0, PI/4]
                        foldedAngle = if (theta > PI / 8.0) (PI / 4.0) - theta else theta
                    }
                    4 -> {
                        val hi = if (ax >= ay) ax else ay
                        val lo = if (ax >= ay) ay else ax
                        r = hypot(hi, lo)
                        foldedAngle = atan2(lo, hi) // [0, PI/4]
                    }
                    else -> {
                        // 6-fold
                        r = hypot(ax, ay)
                        val sector = PI / 3.0
                        val halfSector = PI / 6.0
                        val theta = atan2(ay, ax)
                        val local = theta % sector
                        foldedAngle = if (local > halfSector) sector - local else local
                    }
                }

                // Concentric radial modulation + mirror-wrapped UV sampling
                val modR = r * (0.80 + 0.14 * sin(r * 6.283185307 + foldedAngle * foldsD))
                val sampleAngle = foldedAngle * (foldsD * 0.28)
                val u = mirrorWrap01(0.5 + 0.46 * modR * cos(sampleAngle))
                val v = mirrorWrap01(0.5 + 0.46 * modR * sin(sampleAngle))

                val sampled = sampleBilinear(src.pixels, w, h, u * maxX, v * maxY)
                // Subtle symmetry-preserving petal shimmer
                val shimmer = 0.93 + 0.09 * cos(foldedAngle * foldsD - r * PI)
                val rr = (((sampled ushr 16) and 0xFF) * shimmer).toInt().coerceIn(0, 255)
                val gg = (((sampled ushr 8) and 0xFF) * shimmer).toInt().coerceIn(0, 255)
                val bb = ((sampled and 0xFF) * shimmer).toInt().coerceIn(0, 255)
                out[rowOff + x] = packArgb(rr, gg, bb)
            }
        }
        return DataValue.VisualVal(
            width = w,
            height = h,
            pixels = out,
            paletteName = src.paletteName,
            symmetryFolds = folds,
        )
    }

    private fun applyPalette(
        src: DataValue.VisualVal,
        paletteName: String,
        stops: IntArray,
    ): DataValue.VisualVal {
        val count = src.pixels.size
        val lum = DoubleArray(count)
        var minLum = 1.0
        var maxLum = 0.0

        for (i in 0 until count) {
            val px = src.pixels[i]
            val r = (px ushr 16) and 0xFF
            val g = (px ushr 8) and 0xFF
            val b = px and 0xFF
            val l = (0.299 * r + 0.587 * g + 0.114 * b) / 255.0
            lum[i] = l
            if (l < minLum) minLum = l
            if (l > maxLum) maxLum = l
        }

        val span = maxLum - minLum
        val out = IntArray(count)
        val segCount = stops.size - 1

        for (i in 0 until count) {
            val rawL = lum[i]
            val normL = if (span > 0.05) ((rawL - minLum) / span).coerceIn(0.0, 1.0) else rawL
            val blended = (normL * 0.72 + rawL * 0.28).coerceIn(0.0, 1.0)
            // Gentle contrast S-curve
            val t = (blended * blended * (3.0 - 2.0 * blended) * 0.45 + blended * 0.55).coerceIn(0.0, 1.0)

            val scaled = t * segCount
            val idx0 = floor(scaled).toInt().coerceIn(0, segCount - 1)
            val idx1 = idx0 + 1
            val f = (scaled - idx0).coerceIn(0.0, 1.0)

            val c0 = stops[idx0]
            val c1 = stops[idx1]
            val r0 = (c0 ushr 16) and 0xFF
            val g0 = (c0 ushr 8) and 0xFF
            val b0 = c0 and 0xFF
            val r1 = (c1 ushr 16) and 0xFF
            val g1 = (c1 ushr 8) and 0xFF
            val b1 = c1 and 0xFF

            // Specular highlight lift on upper crest
            val spec = if (t > 0.85) {
                val u = (t - 0.85) / 0.15
                u * u * 22.0
            } else {
                0.0
            }

            val rr = (r0 + (r1 - r0) * f + spec).toInt().coerceIn(0, 255)
            val gg = (g0 + (g1 - g0) * f + spec).toInt().coerceIn(0, 255)
            val bb = (b0 + (b1 - b0) * f + spec).toInt().coerceIn(0, 255)
            out[i] = packArgb(rr, gg, bb)
        }

        return DataValue.VisualVal(
            width = src.width,
            height = src.height,
            pixels = out,
            paletteName = paletteName,
            symmetryFolds = src.symmetryFolds,
        )
    }

    private fun applyRippleWarp(src: DataValue.VisualVal, intensity: Double): DataValue.VisualVal {
        val w = src.width
        val h = src.height
        val out = IntArray(w * h)
        val cx = (w - 1) * 0.5
        val cy = (h - 1) * 0.5
        val invHalf = 2.0 / minOf(w, h).toDouble()
        val maxX = (w - 1).toDouble()
        val maxY = (h - 1).toDouble()
        val amp = 0.045 * intensity
        val swirl = 0.18 * intensity

        for (y in 0 until h) {
            val dy = (y - cy) * invHalf
            val rowOff = y * w
            for (x in 0 until w) {
                val dx = (x - cx) * invHalf
                val r = sqrt(dx * dx + dy * dy)
                val theta = atan2(dy, dx)

                val rippleR = r + amp * sin(r * 10.5 - intensity * 0.75) * exp(-r * 0.45)
                val swirlTheta = theta + swirl * exp(-r * 1.1)

                val u = mirrorWrap01(0.5 + 0.5 * rippleR * cos(swirlTheta))
                val v = mirrorWrap01(0.5 + 0.5 * rippleR * sin(swirlTheta))
                out[rowOff + x] = sampleBilinear(src.pixels, w, h, u * maxX, v * maxY)
            }
        }
        return DataValue.VisualVal(
            width = w,
            height = h,
            pixels = out,
            paletteName = src.paletteName,
            symmetryFolds = src.symmetryFolds,
        )
    }

    private fun mirrorWrap01(v: Double): Double {
        val m = abs(v) % 2.0
        return if (m > 1.0) 2.0 - m else m
    }

    private fun sampleBilinear(pixels: IntArray, w: Int, h: Int, fx: Double, fy: Double): Int {
        val cx = fx.coerceIn(0.0, (w - 1).toDouble())
        val cy = fy.coerceIn(0.0, (h - 1).toDouble())
        val x0 = floor(cx).toInt().coerceIn(0, w - 1)
        val y0 = floor(cy).toInt().coerceIn(0, h - 1)
        val x1 = (x0 + 1).coerceAtMost(w - 1)
        val y1 = (y0 + 1).coerceAtMost(h - 1)
        val tx = cx - x0
        val ty = cy - y0

        val c00 = pixels[y0 * w + x0]
        val c10 = pixels[y0 * w + x1]
        val c01 = pixels[y1 * w + x0]
        val c11 = pixels[y1 * w + x1]

        val r = bilerp((c00 ushr 16) and 0xFF, (c10 ushr 16) and 0xFF, (c01 ushr 16) and 0xFF, (c11 ushr 16) and 0xFF, tx, ty)
        val g = bilerp((c00 ushr 8) and 0xFF, (c10 ushr 8) and 0xFF, (c01 ushr 8) and 0xFF, (c11 ushr 8) and 0xFF, tx, ty)
        val b = bilerp(c00 and 0xFF, c10 and 0xFF, c01 and 0xFF, c11 and 0xFF, tx, ty)
        return packArgb(r, g, b)
    }

    private fun bilerp(c00: Int, c10: Int, c01: Int, c11: Int, tx: Double, ty: Double): Int {
        val top = c00 + (c10 - c00) * tx
        val bot = c01 + (c11 - c01) * tx
        return round(top + (bot - top) * ty).toInt().coerceIn(0, 255)
    }

    private fun packArgb(r: Int, g: Int, b: Int): Int =
        (0xFF shl 24) or ((r and 0xFF) shl 16) or ((g and 0xFF) shl 8) or (b and 0xFF)
}
