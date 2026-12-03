package com.oliverluo.sunmao.graph

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.round
import kotlin.math.sin
import kotlin.math.sqrt

object CardCatalog {
    // ---- Sources (4) ----
    const val SRC_DIAL = "src_dial"
    const val SRC_CLOCK = "src_clock"
    const val SRC_TIMER = "src_timer"
    const val SRC_TABLE = "src_table"

    // ---- Transforms (10) ----
    const val XF_FILTER = "xf_filter"
    const val XF_SORT = "xf_sort"
    const val XF_SUM = "xf_sum"
    const val XF_SCALE = "xf_scale"
    const val XF_FX = "xf_fx"
    const val XF_COMPARE = "xf_compare"
    const val XF_JOIN = "xf_join"
    const val XF_NOISE = "xf_noise"
    const val XF_KALEIDO = "xf_kaleido"
    const val XF_BLEND = "xf_blend"

    // ---- Sinks (4) ----
    const val SINK_POSTER = "sink_poster"
    const val SINK_GAUGE = "sink_gauge"
    const val SINK_RECEIPT = "sink_receipt"
    const val SINK_CHIME = "sink_chime"

    private const val CANVAS_SIZE = 64
    private const val PIXEL_COUNT = CANVAS_SIZE * CANVAS_SIZE
    private const val TRIG_SIZE = 1024
    private const val TRIG_MASK = TRIG_SIZE - 1

    // C-major pentatonic scale from C4 to A5 (10 notes)
    private val pentatonicNotes: List<Pair<String, Double>> = listOf(
        "C4" to 261.63,
        "D4" to 293.66,
        "E4" to 329.63,
        "G4" to 392.00,
        "A4" to 440.00,
        "C5" to 523.25,
        "D5" to 587.33,
        "E5" to 659.25,
        "G5" to 783.99,
        "A5" to 880.00,
    )

    private val tablePresets: List<List<EditableTableRow>> = listOf(
        // 0: 今日小票 (sum = 481, >50 = 4 rows, sum = 443)
        listOf(
            EditableTableRow("手冲咖啡", "餐饮", 38.0),
            EditableTableRow("牛肉面", "餐饮", 58.0),
            EditableTableRow("有机草莓", "生鲜", 72.0),
            EditableTableRow("蓝牙耳机", "数码", 249.0),
            EditableTableRow("抹茶蛋糕", "甜品", 64.0),
        ),
        // 1: 旅行预算 (sum = 1008)
        listOf(
            EditableTableRow("机票", "交通", 420.0),
            EditableTableRow("酒店", "住宿", 360.0),
            EditableTableRow("新干线", "交通", 115.0),
            EditableTableRow("拉面", "餐饮", 68.0),
            EditableTableRow("门票", "游览", 45.0),
        ),
        // 2: 木工耗材 (sum = 410)
        listOf(
            EditableTableRow("花梨木", "木材", 180.0),
            EditableTableRow("雪松方", "木材", 95.0),
            EditableTableRow("蜂蜡油", "涂装", 42.0),
            EditableTableRow("铜榫钉", "五金", 65.0),
            EditableTableRow("砂纸组", "工具", 28.0),
        ),
    )

    fun defaultEditableRowsForPreset(presetIndex: Int): List<EditableTableRow> {
        val idx = presetIndex.coerceIn(0, tablePresets.lastIndex)
        return tablePresets[idx].toList()
    }

    // ---- Precomputed LUTs for sub-0.1ms 64x64 procedural synthesis & filters ----

    private val sinLut: IntArray = IntArray(TRIG_SIZE) { i ->
        round(sin(i * 2.0 * PI / TRIG_SIZE) * 256.0).toInt()
    }

    private val cosLut: IntArray = IntArray(TRIG_SIZE) { i ->
        round(cos(i * 2.0 * PI / TRIG_SIZE) * 256.0).toInt()
    }

    private val sqrtLut: IntArray = IntArray(8193) { i ->
        round(sqrt(i.toDouble()) * 8.0).toInt()
    }

    private val radialDistLut: IntArray = IntArray(PIXEL_COUNT)
    private val radialAngleLut: IntArray = IntArray(PIXEL_COUNT)

    // Neutral indigo-silver-pearl ramp for noise output
    private val noiseRampLut: IntArray = IntArray(256) { i ->
        val t = i / 255.0
        val smoothT = t * t * (3.0 - 2.0 * t) * 0.35 + t * 0.65
        val r = (18.0 + smoothT * 218.0).toInt().coerceIn(0, 255)
        val g = (24.0 + smoothT * 218.0).toInt().coerceIn(0, 255)
        val b = (44.0 + smoothT * 206.0 + sin(smoothT * PI) * 18.0).toInt().coerceIn(0, 255)
        packArgb(r, g, b)
    }

    // Warm woodgrain ramp for tree-ring noise style
    private val ringRampLut: IntArray = IntArray(256) { i ->
        val t = i / 255.0
        val r = (36.0 + t * 202.0).toInt().coerceIn(0, 255)
        val g = (28.0 + t * 176.0).toInt().coerceIn(0, 255)
        val b = (42.0 + t * 154.0 + sin(t * PI) * 24.0).toInt().coerceIn(0, 255)
        packArgb(r, g, b)
    }

    private data class KaleidoPreset(
        val label: String,
        val paletteName: String,
        val folds: Int,
        val stops: IntArray,
    )

    private val kaleidoPresets: List<KaleidoPreset> = listOf(
        KaleidoPreset(
            label = "翡翠8瓣",
            paletteName = "翡翠",
            folds = 8,
            stops = intArrayOf(0x06262C, 0x0F766E, 0x34D399, 0xA7F3D0, 0xFEF3C7),
        ),
        KaleidoPreset(
            label = "暮霞6瓣",
            paletteName = "暮霞",
            folds = 6,
            stops = intArrayOf(0x1E1B4B, 0x9D174D, 0xF97316, 0xFBBF24, 0xFEF9C3),
        ),
        KaleidoPreset(
            label = "青墨8瓣",
            paletteName = "青墨",
            folds = 8,
            stops = intArrayOf(0x0B1528, 0x1E3A5F, 0x38BDF8, 0xBAE6FD, 0xF8FAFC),
        ),
        KaleidoPreset(
            label = "紫微4瓣",
            paletteName = "紫微",
            folds = 4,
            stops = intArrayOf(0x1E103A, 0x6D28D9, 0xC084FC, 0xF472B6, 0xFDF2F8),
        ),
    )

    private val kaleidoSrcIdx4 = IntArray(PIXEL_COUNT)
    private val kaleidoSrcIdx6 = IntArray(PIXEL_COUNT)
    private val kaleidoSrcIdx8 = IntArray(PIXEL_COUNT)
    private val kaleidoShimmer4 = IntArray(PIXEL_COUNT)
    private val kaleidoShimmer6 = IntArray(PIXEL_COUNT)
    private val kaleidoShimmer8 = IntArray(PIXEL_COUNT)
    private val kaleidoPaletteLuts: Array<IntArray>

    init {
        val cx = (CANVAS_SIZE - 1) * 0.5
        val cy = (CANVAS_SIZE - 1) * 0.5
        for (y in 0 until CANVAS_SIZE) {
            val dy = y - cy
            val rowOff = y * CANVAS_SIZE
            for (x in 0 until CANVAS_SIZE) {
                val dx = x - cx
                radialDistLut[rowOff + x] = round(hypot(dx, dy) * 8.0).toInt()
                var ang = atan2(dy, dx)
                if (ang < 0.0) ang += 2.0 * PI
                radialAngleLut[rowOff + x] = round(ang / (2.0 * PI) * TRIG_SIZE).toInt() and TRIG_MASK
            }
        }
        buildKaleidoLut(4, kaleidoSrcIdx4, kaleidoShimmer4)
        buildKaleidoLut(6, kaleidoSrcIdx6, kaleidoShimmer6)
        buildKaleidoLut(8, kaleidoSrcIdx8, kaleidoShimmer8)
        kaleidoPaletteLuts = Array(kaleidoPresets.size) { idx ->
            buildPaletteLut(kaleidoPresets[idx].stops)
        }
    }

    // ---- All 18 Card Definitions (4 Sources + 10 Transforms + 4 Sinks) ----

    val allDefinitions: List<CardDefinition> = listOf(
        // 1. SRC_DIAL
        CardDefinition(
            id = SRC_DIAL,
            title = "旋钮",
            role = CardRole.SOURCE,
            inputPorts = emptyList(),
            outputType = PortType.NUMBER,
            defaultParam = CardParam(
                key = "value",
                labelZh = "数值",
                value = 45.0,
                min = 0.0,
                max = 100.0,
                step = 5.0,
            ),
            primaryTenonGroup = PortType.NUMBER,
            evaluator = { _, state ->
                DataValue.NumberVal(
                    value = round2(state.paramValue),
                    unit = "",
                    label = "旋钮",
                    minHint = 0.0,
                    maxHint = 100.0,
                )
            },
        ),
        // 2. SRC_CLOCK
        CardDefinition(
            id = SRC_CLOCK,
            title = "时钟",
            role = CardRole.SOURCE,
            inputPorts = emptyList(),
            outputType = PortType.NUMBER,
            defaultParam = CardParam(
                key = "unit",
                labelZh = "单位",
                value = 0.0,
                min = 0.0,
                max = 2.0,
                step = 1.0,
                optionLabels = listOf("秒", "分", "时"),
            ),
            primaryTenonGroup = PortType.NUMBER,
            evaluator = { _, state ->
                val secs = state.clockSeconds.coerceAtLeast(0.0)
                when (round(state.paramValue).toInt().coerceIn(0, 2)) {
                    0 -> DataValue.NumberVal(
                        value = round2(secs % 60.0),
                        unit = "s",
                        label = "秒",
                        minHint = 0.0,
                        maxHint = 60.0,
                    )
                    1 -> DataValue.NumberVal(
                        value = round2((secs / 60.0) % 60.0),
                        unit = "m",
                        label = "分",
                        minHint = 0.0,
                        maxHint = 60.0,
                    )
                    else -> DataValue.NumberVal(
                        value = round2((secs / 3600.0) % 24.0),
                        unit = "h",
                        label = "时",
                        minHint = 0.0,
                        maxHint = 24.0,
                    )
                }
            },
        ),
        // 3. SRC_TIMER
        CardDefinition(
            id = SRC_TIMER,
            title = "番茄钟",
            role = CardRole.SOURCE,
            inputPorts = emptyList(),
            outputType = PortType.NUMBER,
            defaultParam = CardParam(
                key = "duration",
                labelZh = "时长",
                value = 60.0,
                min = 30.0,
                max = 1500.0,
                step = 30.0,
            ),
            primaryTenonGroup = PortType.NUMBER,
            evaluator = { _, state ->
                val duration = state.paramValue.coerceAtLeast(1.0)
                val remaining = round2((duration - state.clockSeconds).coerceAtLeast(0.0))
                DataValue.NumberVal(
                    value = remaining,
                    unit = "s",
                    label = "剩余",
                    minHint = 0.0,
                    maxHint = duration,
                )
            },
        ),
        // 4. SRC_TABLE
        CardDefinition(
            id = SRC_TABLE,
            title = "记账表",
            role = CardRole.SOURCE,
            inputPorts = emptyList(),
            outputType = PortType.TABLE,
            defaultParam = CardParam(
                key = "preset",
                labelZh = "账本",
                value = 0.0,
                min = 0.0,
                max = 2.0,
                step = 1.0,
                optionLabels = listOf("今日小票", "旅行预算", "木工耗材"),
            ),
            primaryTenonGroup = PortType.TABLE,
            evaluator = { _, state ->
                val sourceRows = if (state.editableRows.isNotEmpty()) {
                    state.editableRows
                } else {
                    defaultEditableRowsForPreset(round(state.paramValue).toInt())
                }
                val rows = sourceRows.map { row ->
                    mapOf(
                        "项目" to row.item,
                        "分类" to row.category,
                        "金额" to formatCompactNumber(row.amount),
                    )
                }
                DataValue.Table(
                    columns = listOf("项目", "分类", "金额"),
                    rows = rows,
                    labelColumn = "项目",
                    valueColumn = "金额",
                )
            },
        ),

        // 5. XF_FILTER
        CardDefinition(
            id = XF_FILTER,
            title = "筛选",
            role = CardRole.TRANSFORM,
            inputPorts = listOf(PortType.TABLE),
            outputType = PortType.TABLE,
            defaultParam = CardParam(
                key = "threshold",
                labelZh = "阈值",
                value = 50.0,
                min = 0.0,
                max = 200.0,
                step = 25.0,
            ),
            primaryTenonGroup = PortType.TABLE,
            evaluator = { inputs, state ->
                val table = inputs.firstOrNull() as? DataValue.Table ?: return@CardDefinition DataValue.Stale
                val valCol = resolveValueColumn(table)
                val (kept, dropped) = table.rows.partition { row ->
                    parseNumeric(row[valCol]) > state.paramValue
                }
                table.copy(rows = kept, filteredOutRows = dropped)
            },
        ),
        // 6. XF_SORT
        CardDefinition(
            id = XF_SORT,
            title = "排序",
            role = CardRole.TRANSFORM,
            inputPorts = listOf(PortType.TABLE),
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
            primaryTenonGroup = PortType.TABLE,
            evaluator = { inputs, state ->
                val table = inputs.firstOrNull() as? DataValue.Table ?: return@CardDefinition DataValue.Stale
                val valCol = resolveValueColumn(table)
                val ascending = round(state.paramValue).toInt() == 1
                val sorted = if (ascending) {
                    table.rows.sortedBy { parseNumeric(it[valCol]) }
                } else {
                    table.rows.sortedByDescending { parseNumeric(it[valCol]) }
                }
                table.copy(rows = sorted)
            },
        ),
        // 7. XF_SUM
        CardDefinition(
            id = XF_SUM,
            title = "求和",
            role = CardRole.TRANSFORM,
            inputPorts = listOf(PortType.TABLE),
            outputType = PortType.NUMBER,
            defaultParam = null,
            primaryTenonGroup = PortType.NUMBER,
            evaluator = { inputs, _ ->
                val table = inputs.firstOrNull() as? DataValue.Table ?: return@CardDefinition DataValue.Stale
                val valCol = resolveValueColumn(table)
                var sum = 0.0
                for (row in table.rows) {
                    sum += parseNumeric(row[valCol])
                }
                val rounded = round2(sum)
                DataValue.NumberVal(
                    value = rounded,
                    unit = "¥",
                    label = "合计",
                    itemCount = table.rows.size,
                    minHint = 0.0,
                    maxHint = maxOf(500.0, abs(rounded)),
                )
            },
        ),
        // 8. XF_SCALE
        CardDefinition(
            id = XF_SCALE,
            title = "倍率",
            role = CardRole.TRANSFORM,
            inputPorts = listOf(PortType.NUMBER),
            outputType = PortType.NUMBER,
            defaultParam = CardParam(
                key = "factor",
                labelZh = "倍率",
                value = 2.0,
                min = 0.5,
                max = 5.0,
                step = 0.5,
            ),
            primaryTenonGroup = PortType.NUMBER,
            evaluator = { inputs, state ->
                val num = inputs.firstOrNull() as? DataValue.NumberVal ?: return@CardDefinition DataValue.Stale
                val scaled = round2(num.value * state.paramValue)
                DataValue.NumberVal(
                    value = scaled,
                    unit = num.unit,
                    label = "倍率",
                    itemCount = num.itemCount,
                    minHint = round2(num.minHint * state.paramValue),
                    maxHint = maxOf(100.0, round2(abs(num.maxHint * state.paramValue))),
                )
            },
        ),
        // 9. XF_FX
        CardDefinition(
            id = XF_FX,
            title = "汇率",
            role = CardRole.TRANSFORM,
            inputPorts = listOf(PortType.NUMBER),
            outputType = PortType.NUMBER,
            defaultParam = CardParam(
                key = "currency",
                labelZh = "币种",
                value = 0.0,
                min = 0.0,
                max = 2.0,
                step = 1.0,
                optionLabels = listOf("美元×7.2", "日元×0.05", "欧元×7.8"),
            ),
            primaryTenonGroup = PortType.NUMBER,
            evaluator = { inputs, state ->
                val num = inputs.firstOrNull() as? DataValue.NumberVal ?: return@CardDefinition DataValue.Stale
                val rate = when (round(state.paramValue).toInt().coerceIn(0, 2)) {
                    0 -> 7.2
                    1 -> 0.05
                    else -> 7.8
                }
                val converted = round2(num.value * rate)
                DataValue.NumberVal(
                    value = converted,
                    unit = "¥",
                    label = "折合",
                    itemCount = num.itemCount,
                    minHint = 0.0,
                    maxHint = maxOf(100.0, round2(abs(num.maxHint * rate))),
                )
            },
        ),
        // 10. XF_COMPARE (2-input NUMBER merge)
        CardDefinition(
            id = XF_COMPARE,
            title = "比大小",
            role = CardRole.TRANSFORM,
            inputPorts = listOf(PortType.NUMBER, PortType.NUMBER),
            outputType = PortType.NUMBER,
            inputPortLabels = listOf("A", "B"),
            defaultParam = CardParam(
                key = "mode",
                labelZh = "方式",
                value = 0.0,
                min = 0.0,
                max = 2.0,
                step = 1.0,
                optionLabels = listOf("差值", "取大", "占比%"),
            ),
            primaryTenonGroup = PortType.NUMBER,
            evaluator = { inputs, state ->
                val in0 = inputs.getOrNull(0) ?: DataValue.Empty
                val in1 = inputs.getOrNull(1) ?: DataValue.Empty
                if (in0 is DataValue.Stale || in1 is DataValue.Stale) {
                    return@CardDefinition DataValue.Stale
                }
                val a = in0 as? DataValue.NumberVal
                val b = in1 as? DataValue.NumberVal
                if (a != null && b == null && in1 is DataValue.Empty) {
                    return@CardDefinition a.copy(label = "待接B")
                }
                if (b != null && a == null && in0 is DataValue.Empty) {
                    return@CardDefinition b.copy(label = "待接A")
                }
                if (a == null || b == null) {
                    return@CardDefinition DataValue.Stale
                }
                when (round(state.paramValue).toInt().coerceIn(0, 2)) {
                    0 -> {
                        val diff = round2(a.value - b.value)
                        val bound = maxOf(100.0, abs(a.maxHint), abs(b.maxHint), abs(diff))
                        DataValue.NumberVal(
                            value = diff,
                            unit = a.unit.ifEmpty { b.unit },
                            label = "差值",
                            minHint = -bound,
                            maxHint = bound,
                        )
                    }
                    1 -> {
                        val maxV = round2(maxOf(a.value, b.value))
                        DataValue.NumberVal(
                            value = maxV,
                            unit = if (a.value >= b.value) a.unit else b.unit,
                            label = "取大",
                            minHint = minOf(a.minHint, b.minHint),
                            maxHint = maxOf(a.maxHint, b.maxHint, abs(maxV)),
                        )
                    }
                    else -> {
                        val pct = if (abs(b.value) > 1e-9) round2((a.value / b.value) * 100.0) else 0.0
                        DataValue.NumberVal(
                            value = pct,
                            unit = "%",
                            label = "占比",
                            minHint = 0.0,
                            maxHint = maxOf(100.0, abs(pct)),
                        )
                    }
                }
            },
        ),
        // 11. XF_JOIN (2-input TABLE merge)
        CardDefinition(
            id = XF_JOIN,
            title = "并表",
            role = CardRole.TRANSFORM,
            inputPorts = listOf(PortType.TABLE, PortType.TABLE),
            outputType = PortType.TABLE,
            inputPortLabels = listOf("主表", "附表"),
            defaultParam = CardParam(
                key = "mode",
                labelZh = "模式",
                value = 0.0,
                min = 0.0,
                max = 1.0,
                step = 1.0,
                optionLabels = listOf("拼接", "按类合并"),
            ),
            primaryTenonGroup = PortType.TABLE,
            evaluator = { inputs, state ->
                val in0 = inputs.getOrNull(0) ?: DataValue.Empty
                val in1 = inputs.getOrNull(1) ?: DataValue.Empty
                if (in0 is DataValue.Stale || in1 is DataValue.Stale) {
                    return@CardDefinition DataValue.Stale
                }
                val t0 = in0 as? DataValue.Table
                val t1 = in1 as? DataValue.Table
                if (t0 != null && t1 == null && in1 is DataValue.Empty) {
                    return@CardDefinition t0
                }
                if (t1 != null && t0 == null && in0 is DataValue.Empty) {
                    return@CardDefinition t1
                }
                if (t0 == null || t1 == null) {
                    return@CardDefinition DataValue.Stale
                }
                val mode = round(state.paramValue).toInt().coerceIn(0, 1)
                if (mode == 0) {
                    val cols = LinkedHashSet<String>()
                    cols.addAll(t0.columns)
                    cols.addAll(t1.columns)
                    DataValue.Table(
                        columns = cols.toList(),
                        rows = t0.rows + t1.rows,
                        labelColumn = t0.labelColumn.ifBlank { t1.labelColumn },
                        valueColumn = resolveValueColumn(t0).ifBlank { resolveValueColumn(t1) },
                    )
                } else {
                    val totals = LinkedHashMap<String, Double>()
                    val valCol0 = resolveValueColumn(t0)
                    val catCol0 = resolveCategoryColumn(t0)
                    for (row in t0.rows) {
                        val key = row[catCol0].orEmpty().ifBlank { "其他" }
                        totals[key] = (totals[key] ?: 0.0) + parseNumeric(row[valCol0])
                    }
                    val valCol1 = resolveValueColumn(t1)
                    val catCol1 = resolveCategoryColumn(t1)
                    for (row in t1.rows) {
                        val key = row[catCol1].orEmpty().ifBlank { "其他" }
                        totals[key] = (totals[key] ?: 0.0) + parseNumeric(row[valCol1])
                    }
                    val mergedRows = totals.entries
                        .sortedByDescending { it.value }
                        .map { (cat, sum) ->
                            mapOf("分类" to cat, "金额" to formatCompactNumber(sum))
                        }
                    DataValue.Table(
                        columns = listOf("分类", "金额"),
                        rows = mergedRows,
                        labelColumn = "分类",
                        valueColumn = "金额",
                    )
                }
            },
        ),
        // 12. XF_NOISE (NUMBER -> IMAGE, fast 64x64 procedural synthesis)
        CardDefinition(
            id = XF_NOISE,
            title = "噪点图",
            role = CardRole.TRANSFORM,
            inputPorts = listOf(PortType.NUMBER),
            outputType = PortType.IMAGE,
            defaultParam = CardParam(
                key = "style",
                labelZh = "纹理",
                value = 0.0,
                min = 0.0,
                max = 2.0,
                step = 1.0,
                optionLabels = listOf("云纹", "细胞", "年轮"),
            ),
            primaryTenonGroup = PortType.IMAGE,
            evaluator = { inputs, state ->
                val num = inputs.firstOrNull() as? DataValue.NumberVal ?: return@CardDefinition DataValue.Stale
                val style = round(state.paramValue).toInt().coerceIn(0, 2)
                generateFastNoise64(num.value, style)
            },
        ),
        // 13. XF_KALEIDO (IMAGE -> IMAGE, precomputed polar mirror LUT + palette LUT)
        CardDefinition(
            id = XF_KALEIDO,
            title = "万花筒",
            role = CardRole.TRANSFORM,
            inputPorts = listOf(PortType.IMAGE),
            outputType = PortType.IMAGE,
            defaultParam = CardParam(
                key = "preset",
                labelZh = "棱镜",
                value = 0.0,
                min = 0.0,
                max = 3.0,
                step = 1.0,
                optionLabels = listOf("翡翠8瓣", "暮霞6瓣", "青墨8瓣", "紫微4瓣"),
            ),
            primaryTenonGroup = PortType.IMAGE,
            evaluator = { inputs, state ->
                val img = inputs.firstOrNull() as? DataValue.ImageVal ?: return@CardDefinition DataValue.Stale
                val presetIdx = round(state.paramValue).toInt().coerceIn(0, kaleidoPresets.lastIndex)
                applyFastKaleido(img, presetIdx)
            },
        ),
        // 14. XF_BLEND (2-input IMAGE merge)
        CardDefinition(
            id = XF_BLEND,
            title = "叠图",
            role = CardRole.TRANSFORM,
            inputPorts = listOf(PortType.IMAGE, PortType.IMAGE),
            outputType = PortType.IMAGE,
            inputPortLabels = listOf("底图", "叠图"),
            defaultParam = CardParam(
                key = "mode",
                labelZh = "混合",
                value = 0.0,
                min = 0.0,
                max = 2.0,
                step = 1.0,
                optionLabels = listOf("滤色", "柔光", "波纹"),
            ),
            primaryTenonGroup = PortType.IMAGE,
            evaluator = { inputs, state ->
                val in0 = inputs.getOrNull(0) ?: DataValue.Empty
                val in1 = inputs.getOrNull(1) ?: DataValue.Empty
                if (in0 is DataValue.Stale || in1 is DataValue.Stale) {
                    return@CardDefinition DataValue.Stale
                }
                val base = in0 as? DataValue.ImageVal
                val over = in1 as? DataValue.ImageVal
                if (base != null && over == null && in1 is DataValue.Empty) {
                    return@CardDefinition base.copy(blendMode = "待接叠图")
                }
                if (over != null && base == null && in0 is DataValue.Empty) {
                    return@CardDefinition over.copy(blendMode = "待接底图")
                }
                if (base == null || over == null) {
                    return@CardDefinition DataValue.Stale
                }
                val mode = round(state.paramValue).toInt().coerceIn(0, 2)
                applyFastBlend(base, over, mode)
            },
        ),

        // 15. SINK_POSTER
        CardDefinition(
            id = SINK_POSTER,
            title = "壁画",
            role = CardRole.SINK,
            inputPorts = listOf(PortType.IMAGE),
            outputType = null,
            defaultParam = null,
            primaryTenonGroup = PortType.IMAGE,
            evaluator = { inputs, _ ->
                inputs.firstOrNull() as? DataValue.ImageVal ?: DataValue.Stale
            },
        ),
        // 16. SINK_GAUGE
        CardDefinition(
            id = SINK_GAUGE,
            title = "表盘",
            role = CardRole.SINK,
            inputPorts = listOf(PortType.NUMBER),
            outputType = null,
            defaultParam = null,
            primaryTenonGroup = PortType.NUMBER,
            evaluator = { inputs, _ ->
                inputs.firstOrNull() as? DataValue.NumberVal ?: DataValue.Stale
            },
        ),
        // 17. SINK_RECEIPT
        CardDefinition(
            id = SINK_RECEIPT,
            title = "小票机",
            role = CardRole.SINK,
            inputPorts = listOf(PortType.TABLE),
            outputType = null,
            defaultParam = null,
            primaryTenonGroup = PortType.TABLE,
            evaluator = { inputs, _ ->
                inputs.firstOrNull() as? DataValue.Table ?: DataValue.Stale
            },
        ),
        // 18. SINK_CHIME
        CardDefinition(
            id = SINK_CHIME,
            title = "木琴",
            role = CardRole.SINK,
            inputPorts = listOf(PortType.NUMBER),
            outputType = null,
            defaultParam = null,
            primaryTenonGroup = PortType.NUMBER,
            evaluator = { inputs, _ ->
                val num = inputs.firstOrNull() as? DataValue.NumberVal ?: return@CardDefinition DataValue.Stale
                val span = num.maxHint - num.minHint
                val noteIdx = if (span > 1e-6 && num.value >= num.minHint && num.value <= num.maxHint) {
                    round(((num.value - num.minHint) / span) * pentatonicNotes.lastIndex)
                        .toInt()
                        .coerceIn(0, pentatonicNotes.lastIndex)
                } else {
                    abs(round(num.value).toInt()) % pentatonicNotes.size
                }
                val (noteName, freqHz) = pentatonicNotes[noteIdx]
                DataValue.NumberVal(
                    value = round2(num.value),
                    unit = noteName,
                    label = "${freqHz.toInt()}Hz",
                    itemCount = noteIdx,
                    minHint = num.minHint,
                    maxHint = num.maxHint,
                )
            },
        ),
    )

    private val definitionMap: Map<String, CardDefinition> = allDefinitions.associateBy { it.id }

    fun byId(id: String): CardDefinition? = definitionMap[id]

    fun byTenonGroup(type: PortType): List<CardDefinition> =
        allDefinitions.filter { it.primaryTenonGroup == type }

    fun isConnectionLegal(fromDefId: String, toDefId: String, toInputSlot: Int = 0): Boolean {
        val from = definitionMap[fromDefId] ?: return false
        val to = definitionMap[toDefId] ?: return false
        val outType = from.outputType ?: return false
        if (toInputSlot < 0 || toInputSlot >= to.inputPorts.size) return false
        return outType.isCompatibleWith(to.inputPorts[toInputSlot])
    }

    // ---- Table & numeric helpers ----

    private fun resolveValueColumn(table: DataValue.Table): String =
        table.valueColumn.ifBlank { table.columns.lastOrNull().orEmpty() }

    private fun resolveCategoryColumn(table: DataValue.Table): String = when {
        "分类" in table.columns -> "分类"
        table.labelColumn.isNotBlank() -> table.labelColumn
        else -> table.columns.firstOrNull().orEmpty()
    }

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

    // ---- Ultra-fast 64x64 procedural image synthesis & transforms ----

    private fun hashInt(ix: Int, iy: Int, seed: Int): Int {
        var h = ix * 374761393 + iy * 668265263 + seed * 1442695041
        h = (h xor (h ushr 13)) * 1274126177
        h = h xor (h ushr 16)
        return h and 0xFF
    }

    private fun generateFastNoise64(seedValue: Double, style: Int): DataValue.ImageVal {
        val pixels = IntArray(PIXEL_COUNT)
        val phase = round(seedValue * 17.0).toInt()
        val seedInt = round(seedValue * 100.0).toInt()

        when (style) {
            0 -> {
                // 云纹: 2-octave precomputed integer lattice + smoothstep + trig flow warp
                val coarse = IntArray(81) // 9x9 grid covering 8 cells
                val fine = IntArray(289) // 17x17 grid covering 16 cells
                val ox = (phase ushr 3) and 255
                val oy = ((phase * 3) ushr 4) and 255
                val seedC = (seedInt ushr 4) + 17
                val seedF = (seedInt ushr 3) + 53
                for (gy in 0 until 9) {
                    val row = gy * 9
                    for (gx in 0 until 9) {
                        coarse[row + gx] = hashInt(gx + ox, gy + oy, seedC)
                    }
                }
                for (gy in 0 until 17) {
                    val row = gy * 17
                    for (gx in 0 until 17) {
                        fine[row + gx] = hashInt(gx + ox * 2, gy + oy * 2, seedF)
                    }
                }

                val pShift1 = (phase * 7) and TRIG_MASK
                val pShift2 = (phase * 13) and TRIG_MASK
                for (y in 0 until CANVAS_SIZE) {
                    val rowOff = y * CANVAS_SIZE
                    val cy = y ushr 3
                    val fy = y and 7
                    val sy = (fy * fy * (24 - 2 * fy)) ushr 7 // smoothstep in 0..8
                    val fcy = y ushr 2
                    val ffy = y and 3
                    val fsy = (ffy * ffy * (12 - 2 * ffy)) ushr 4 // smoothstep in 0..4
                    val waveY = sinLut[(y * 14 + pShift1) and TRIG_MASK]

                    val cRow0 = cy * 9
                    val cRow1 = cRow0 + 9
                    val fRow0 = fcy * 17
                    val fRow1 = fRow0 + 17

                    for (x in 0 until CANVAS_SIZE) {
                        val cx = x ushr 3
                        val fx = x and 7
                        val sx = (fx * fx * (24 - 2 * fx)) ushr 7
                        val n00 = coarse[cRow0 + cx]
                        val n10 = coarse[cRow0 + cx + 1]
                        val n01 = coarse[cRow1 + cx]
                        val n11 = coarse[cRow1 + cx + 1]
                        val nx0 = n00 + (((n10 - n00) * sx) shr 3)
                        val nx1 = n01 + (((n11 - n01) * sx) shr 3)
                        val v1 = nx0 + (((nx1 - nx0) * sy) shr 3)

                        val fcx = x ushr 2
                        val ffx = x and 3
                        val fsx = (ffx * ffx * (12 - 2 * ffx)) ushr 4
                        val m00 = fine[fRow0 + fcx]
                        val m10 = fine[fRow0 + fcx + 1]
                        val m01 = fine[fRow1 + fcx]
                        val m11 = fine[fRow1 + fcx + 1]
                        val mx0 = m00 + (((m10 - m00) * fsx) shr 2)
                        val mx1 = m01 + (((m11 - m01) * fsx) shr 2)
                        val v2 = mx0 + (((mx1 - mx0) * fsy) shr 2)

                        val flow = (waveY + cosLut[(x * 14 + pShift2 + (v1 shl 1)) and TRIG_MASK]) shr 3
                        val lum = ((v1 * 150 + v2 * 106) shr 8) + flow
                        pixels[rowOff + x] = noiseRampLut[lum.coerceIn(0, 255)]
                    }
                }
                return DataValue.ImageVal(
                    width = CANVAS_SIZE,
                    height = CANVAS_SIZE,
                    pixels = pixels,
                    paletteName = "云纹",
                    symmetryFolds = 1,
                )
            }
            1 -> {
                // 细胞: 12 smoothly orbiting Voronoi feature points using integer dist^2 + sqrtLut
                val ptCount = 12
                val px = IntArray(ptCount)
                val py = IntArray(ptCount)
                for (k in 0 until ptCount) {
                    val baseAngle = (k * 85 + phase * (2 + (k and 3))) and TRIG_MASK
                    val bx = ((k % 4) * 16 + 8)
                    val by = ((k / 4) * 21 + 10)
                    px[k] = (bx + ((cosLut[baseAngle] * 7) shr 8)).coerceIn(2, 61)
                    py[k] = (by + ((sinLut[(baseAngle * 2 + k * 61) and TRIG_MASK] * 7) shr 8)).coerceIn(2, 61)
                }
                for (y in 0 until CANVAS_SIZE) {
                    val rowOff = y * CANVAS_SIZE
                    for (x in 0 until CANVAS_SIZE) {
                        var d1 = 8192
                        var d2 = 8192
                        for (k in 0 until ptCount) {
                            val dx = x - px[k]
                            val dy = y - py[k]
                            val dSq = dx * dx + dy * dy
                            if (dSq < d1) {
                                d2 = d1
                                d1 = dSq
                            } else if (dSq < d2) {
                                d2 = dSq
                            }
                        }
                        val s1 = sqrtLut[d1] // 8x distance
                        val s2 = sqrtLut[d2]
                        val cellBody = (255 - s1).coerceIn(0, 255)
                        val ridge = ((s2 - s1) * 4).coerceIn(0, 255)
                        val lum = ((cellBody * 140 + ridge * 116) shr 8).coerceIn(0, 255)
                        pixels[rowOff + x] = noiseRampLut[lum]
                    }
                }
                return DataValue.ImageVal(
                    width = CANVAS_SIZE,
                    height = CANVAS_SIZE,
                    pixels = pixels,
                    paletteName = "细胞",
                    symmetryFolds = 1,
                )
            }
            else -> {
                // 年轮: concentric warped growth rings driven by precomputed radial LUTs
                val pA = (phase * 9) and TRIG_MASK
                val pB = (phase * 5) and TRIG_MASK
                for (i in 0 until PIXEL_COUNT) {
                    val r8 = radialDistLut[i]
                    val ang = radialAngleLut[i]
                    val wobble = (sinLut[(ang * 3 + pA) and TRIG_MASK] +
                        (cosLut[(ang * 5 - pB) and TRIG_MASK] shr 1)) shr 3
                    val ringArg = (r8 * 4 + wobble + pA) and TRIG_MASK
                    val ring = (sinLut[ringArg] + 256) ushr 1 // 0..256
                    val fineGrain = (cosLut[(r8 * 11 + ang * 2 + pB) and TRIG_MASK] + 256) ushr 3 // 0..64
                    val lum = ((ring * 204) shr 8) + fineGrain - 16
                    pixels[i] = ringRampLut[lum.coerceIn(0, 255)]
                }
                return DataValue.ImageVal(
                    width = CANVAS_SIZE,
                    height = CANVAS_SIZE,
                    pixels = pixels,
                    paletteName = "年轮",
                    symmetryFolds = 1,
                )
            }
        }
    }

    private fun applyFastKaleido(src: DataValue.ImageVal, presetIdx: Int): DataValue.ImageVal {
        val preset = kaleidoPresets[presetIdx]
        val palLut = kaleidoPaletteLuts[presetIdx]
        val w = src.width
        val h = src.height
        val srcPixels = src.pixels

        if (w == CANVAS_SIZE && h == CANVAS_SIZE && srcPixels.size == PIXEL_COUNT) {
            val idxLut: IntArray
            val shimLut: IntArray
            when (preset.folds) {
                4 -> {
                    idxLut = kaleidoSrcIdx4
                    shimLut = kaleidoShimmer4
                }
                6 -> {
                    idxLut = kaleidoSrcIdx6
                    shimLut = kaleidoShimmer6
                }
                else -> {
                    idxLut = kaleidoSrcIdx8
                    shimLut = kaleidoShimmer8
                }
            }
            val out = IntArray(PIXEL_COUNT)
            for (i in 0 until PIXEL_COUNT) {
                val px = srcPixels[idxLut[i]]
                val r = (px ushr 16) and 0xFF
                val g = (px ushr 8) and 0xFF
                val b = px and 0xFF
                val lum = (r * 77 + g * 150 + b * 29) ushr 8
                val shaded = ((lum * shimLut[i]) ushr 8).coerceIn(0, 255)
                out[i] = palLut[shaded]
            }
            return DataValue.ImageVal(
                width = CANVAS_SIZE,
                height = CANVAS_SIZE,
                pixels = out,
                paletteName = preset.paletteName,
                symmetryFolds = preset.folds,
                blendMode = src.blendMode,
            )
        }

        // Safe fallback for arbitrary custom test dimensions
        val count = w * h
        val out = IntArray(count)
        for (i in 0 until count) {
            val px = if (i < srcPixels.size) srcPixels[i] else 0
            val lum = (((px ushr 16) and 0xFF) * 77 + ((px ushr 8) and 0xFF) * 150 + (px and 0xFF) * 29) ushr 8
            out[i] = palLut[lum.coerceIn(0, 255)]
        }
        return DataValue.ImageVal(
            width = w,
            height = h,
            pixels = out,
            paletteName = preset.paletteName,
            symmetryFolds = preset.folds,
            blendMode = src.blendMode,
        )
    }

    private fun applyFastBlend(
        base: DataValue.ImageVal,
        over: DataValue.ImageVal,
        mode: Int,
    ): DataValue.ImageVal {
        val w = base.width
        val h = base.height
        val count = w * h
        val out = IntArray(count)
        val pA = base.pixels
        val pB = over.pixels
        val sameSize = (over.width == w && over.height == h && pB.size == count)

        val modeLabel = when (mode) {
            0 -> "滤色"
            1 -> "柔光"
            else -> "波纹"
        }

        when (mode) {
            0 -> {
                // Screen blend: 255 - ((255 - a) * (255 - b) >> 8)
                for (i in 0 until count) {
                    val ca = pA[i]
                    val cb = if (sameSize) pB[i] else pB[i % pB.size.coerceAtLeast(1)]
                    val ra = (ca ushr 16) and 0xFF
                    val ga = (ca ushr 8) and 0xFF
                    val ba = ca and 0xFF
                    val rb = (cb ushr 16) and 0xFF
                    val gb = (cb ushr 8) and 0xFF
                    val bb = cb and 0xFF
                    val rr = 255 - (((255 - ra) * (255 - rb)) ushr 8)
                    val gg = 255 - (((255 - ga) * (255 - gb)) ushr 8)
                    val bbOut = 255 - (((255 - ba) * (255 - bb)) ushr 8)
                    out[i] = packArgb(rr, gg, bbOut)
                }
            }
            1 -> {
                // Soft light (Pegtop integer approximation)
                for (i in 0 until count) {
                    val ca = pA[i]
                    val cb = if (sameSize) pB[i] else pB[i % pB.size.coerceAtLeast(1)]
                    val ra = (ca ushr 16) and 0xFF
                    val ga = (ca ushr 8) and 0xFF
                    val ba = ca and 0xFF
                    val rb = (cb ushr 16) and 0xFF
                    val gb = (cb ushr 8) and 0xFF
                    val bb = cb and 0xFF
                    val rr = softLightChannel(ra, rb)
                    val gg = softLightChannel(ga, gb)
                    val bbOut = softLightChannel(ba, bb)
                    out[i] = packArgb(rr, gg, bbOut)
                }
            }
            else -> {
                // Ripple displacement blend: overlay luminance displaces base UVs + 30% tint
                val maxX = (w - 1).coerceAtLeast(0)
                val maxY = (h - 1).coerceAtLeast(0)
                for (y in 0 until h) {
                    val rowOff = y * w
                    for (x in 0 until w) {
                        val idx = rowOff + x
                        val cb = if (sameSize) pB[idx] else pB[idx % pB.size.coerceAtLeast(1)]
                        val rb = (cb ushr 16) and 0xFF
                        val gb = (cb ushr 8) and 0xFF
                        val bb = cb and 0xFF
                        val dx = (rb - 128) shr 5 // -4..+3 px displacement
                        val dy = (gb - 128) shr 5
                        val sx = (x + dx).coerceIn(0, maxX)
                        val sy = (y + dy).coerceIn(0, maxY)
                        val ca = pA[sy * w + sx]
                        val ra = (ca ushr 16) and 0xFF
                        val ga = (ca ushr 8) and 0xFF
                        val ba = ca and 0xFF
                        val rr = (ra * 180 + rb * 76) ushr 8
                        val gg = (ga * 180 + gb * 76) ushr 8
                        val bbOut = (ba * 180 + bb * 76) ushr 8
                        out[idx] = packArgb(rr, gg, bbOut)
                    }
                }
            }
        }

        return DataValue.ImageVal(
            width = w,
            height = h,
            pixels = out,
            paletteName = base.paletteName.ifEmpty { over.paletteName },
            symmetryFolds = maxOf(base.symmetryFolds, over.symmetryFolds),
            blendMode = modeLabel,
        )
    }

    private fun softLightChannel(a: Int, b: Int): Int {
        val mul = (a * b) ushr 8
        val scr = 255 - (((255 - a) * (255 - b)) ushr 8)
        return ((255 - a) * mul + a * scr) ushr 8
    }

    private fun buildKaleidoLut(folds: Int, outIdx: IntArray, outShimmer: IntArray) {
        val cx = (CANVAS_SIZE - 1) * 0.5
        val cy = (CANVAS_SIZE - 1) * 0.5
        val invHalf = 2.0 / CANVAS_SIZE.toDouble()
        val foldsD = folds.toDouble()
        val maxCoord = (CANVAS_SIZE - 1).toDouble()

        for (y in 0 until CANVAS_SIZE) {
            val dy = (y - cy) * invHalf
            val ay = abs(dy)
            val rowOff = y * CANVAS_SIZE
            for (x in 0 until CANVAS_SIZE) {
                val dx = (x - cx) * invHalf
                val ax = abs(dx)

                val r: Double
                val foldedAngle: Double
                when (folds) {
                    8 -> {
                        val hi = if (ax >= ay) ax else ay
                        val lo = if (ax >= ay) ay else ax
                        r = hypot(hi, lo)
                        val theta = atan2(lo, hi)
                        foldedAngle = if (theta > PI / 8.0) (PI / 4.0) - theta else theta
                    }
                    4 -> {
                        val hi = if (ax >= ay) ax else ay
                        val lo = if (ax >= ay) ay else ax
                        r = hypot(hi, lo)
                        foldedAngle = atan2(lo, hi)
                    }
                    else -> {
                        r = hypot(ax, ay)
                        val sector = PI / 3.0
                        val halfSector = PI / 6.0
                        val theta = atan2(ay, ax)
                        val local = theta % sector
                        foldedAngle = if (local > halfSector) sector - local else local
                    }
                }

                val modR = r * (0.80 + 0.14 * sin(r * 6.283185307 + foldedAngle * foldsD))
                val sampleAngle = foldedAngle * (foldsD * 0.28)
                val u = mirrorWrap01(0.5 + 0.46 * modR * cos(sampleAngle))
                val v = mirrorWrap01(0.5 + 0.46 * modR * sin(sampleAngle))
                val sx = round(u * maxCoord).toInt().coerceIn(0, CANVAS_SIZE - 1)
                val sy = round(v * maxCoord).toInt().coerceIn(0, CANVAS_SIZE - 1)
                outIdx[rowOff + x] = sy * CANVAS_SIZE + sx

                val shimmer = 0.92 + 0.10 * cos(foldedAngle * foldsD - r * PI)
                outShimmer[rowOff + x] = round(shimmer * 256.0).toInt().coerceIn(200, 290)
            }
        }
    }

    private fun buildPaletteLut(stops: IntArray): IntArray {
        val lut = IntArray(256)
        val segCount = stops.size - 1
        for (i in 0 until 256) {
            val raw = i / 255.0
            val t = (raw * raw * (3.0 - 2.0 * raw) * 0.45 + raw * 0.55).coerceIn(0.0, 1.0)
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

            val spec = if (t > 0.85) {
                val u = (t - 0.85) / 0.15
                u * u * 22.0
            } else {
                0.0
            }

            val rr = (r0 + (r1 - r0) * f + spec).toInt().coerceIn(0, 255)
            val gg = (g0 + (g1 - g0) * f + spec).toInt().coerceIn(0, 255)
            val bb = (b0 + (b1 - b0) * f + spec).toInt().coerceIn(0, 255)
            lut[i] = packArgb(rr, gg, bb)
        }
        return lut
    }

    private fun mirrorWrap01(v: Double): Double {
        val m = abs(v) % 2.0
        return if (m > 1.0) 2.0 - m else m
    }

    private fun packArgb(r: Int, g: Int, b: Int): Int =
        (0xFF shl 24) or ((r and 0xFF) shl 16) or ((g and 0xFF) shl 8) or (b and 0xFF)
}
