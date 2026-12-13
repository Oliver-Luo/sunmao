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

    // C-major pentatonic scale from C4 to A5 (10 notes) — single source of truth for display, bars, & audio
    internal val pentatonicNotes: List<Pair<String, Double>> = listOf(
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

    internal val woodChimeBarLabels: List<String> = listOf("C", "D", "E", "G", "A")

    fun resolveChimeNoteIndex(chimeOutput: DataValue.NumberVal): Int =
        chimeOutput.itemCount.coerceIn(0, pentatonicNotes.lastIndex)

    fun resolveChimeBarIndex(noteIndex: Int): Int =
        noteIndex.coerceIn(0, pentatonicNotes.lastIndex) % woodChimeBarLabels.size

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
            EditableTableRow("老杉方", "木材", 95.0),
            EditableTableRow("蜂蜡油", "涂装", 42.0),
            EditableTableRow("黄铜包角", "铜饰", 65.0),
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

    // Exact 0..256 C1-smoothstep interpolation LUTs for seamless bilinear marble / flowing-sand fBm
    private val smoothstep16: IntArray = IntArray(16) { i ->
        val t = (i + 0.5) / 16.0
        round((t * t * (3.0 - 2.0 * t)) * 256.0).toInt().coerceIn(0, 256)
    }
    private val smoothstep8: IntArray = IntArray(8) { i ->
        val t = (i + 0.5) / 8.0
        round((t * t * (3.0 - 2.0 * t)) * 256.0).toInt().coerceIn(0, 256)
    }

    // Layered organic jade / slate / warm-gold marble ramp for flowing cloud-vein noise
    private val noiseRampLut: IntArray = buildPaletteLut(
        intArrayOf(0x0B1E24, 0x165359, 0x358B7E, 0xC89B54, 0xF5E7C6),
    )

    // Translucent deep-teal / opal / bronze-gold ramp for organic agate ripple noise
    private val agateRampLut: IntArray = buildPaletteLut(
        intArrayOf(0x0E1628, 0x1D4A61, 0x4CA3A8, 0xD49E57, 0xF7EBD3),
    )

    // Warm aged walnut / rosewood / carved amber-gold ramp for concentric grain noise (staggered dark valleys for clean Screen blend)
    private val ringRampLut: IntArray = buildPaletteLut(
        intArrayOf(0x110906, 0x3B1F11, 0x7A4724, 0xC28A42, 0xEED3A0),
    )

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
            stops = intArrayOf(0x03171C, 0x0A5A54, 0x1EBA8A, 0x80EBC2, 0xFDE7A6),
        ),
        KaleidoPreset(
            label = "暮霞6瓣",
            paletteName = "暮霞",
            folds = 6,
            stops = intArrayOf(0x130D30, 0x8B1447, 0xEA580C, 0xFBBF24, 0xFEF3C7),
        ),
        KaleidoPreset(
            label = "青墨8瓣",
            paletteName = "青墨",
            folds = 8,
            stops = intArrayOf(0x060E1E, 0x15325A, 0x269CE8, 0x9ADBF9, 0xF1F8FF),
        ),
        KaleidoPreset(
            label = "紫微4瓣",
            paletteName = "紫微",
            folds = 4,
            stops = intArrayOf(0x130829, 0x5B21B6, 0xA855F7, 0xF472B6, 0xFDF2F8),
        ),
    )

    private val kaleidoSrcIdx4 = IntArray(PIXEL_COUNT)
    private val kaleidoSrcIdx6 = IntArray(PIXEL_COUNT)
    private val kaleidoSrcIdx8 = IntArray(PIXEL_COUNT)
    private val kaleidoShimmer4 = IntArray(PIXEL_COUNT)
    private val kaleidoShimmer6 = IntArray(PIXEL_COUNT)
    private val kaleidoShimmer8 = IntArray(PIXEL_COUNT)
    private val kaleidoGoldRing4 = IntArray(PIXEL_COUNT)
    private val kaleidoGoldRing6 = IntArray(PIXEL_COUNT)
    private val kaleidoGoldRing8 = IntArray(PIXEL_COUNT)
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
        buildKaleidoLut(4, kaleidoSrcIdx4, kaleidoShimmer4, kaleidoGoldRing4)
        buildKaleidoLut(6, kaleidoSrcIdx6, kaleidoShimmer6, kaleidoGoldRing6)
        buildKaleidoLut(8, kaleidoSrcIdx8, kaleidoShimmer8, kaleidoGoldRing8)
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
                // 云纹: Silky domain-warped organic jade-slate-gold marble & flowing sand fBm (0 mosaic seams)
                val macro = IntArray(25) // 5x5 lattice over 16px macro cells
                val medium = IntArray(81) // 9x9 lattice over 8px detail cells
                val ox = (phase ushr 4) and 255
                val oy = ((phase * 3) ushr 5) and 255
                val seedM = (seedInt ushr 5) + 19
                val seedD = (seedInt ushr 4) + 67
                for (gy in 0 until 5) {
                    val row = gy * 5
                    for (gx in 0 until 5) {
                        macro[row + gx] = hashInt(gx + ox, gy + oy, seedM)
                    }
                }
                for (gy in 0 until 9) {
                    val row = gy * 9
                    for (gx in 0 until 9) {
                        medium[row + gx] = hashInt(gx + ox * 2, gy + oy * 2, seedD)
                    }
                }

                val pA = (phase * 7) and TRIG_MASK
                val pB = (phase * 11) and TRIG_MASK
                val pC = (phase * 5) and TRIG_MASK
                for (y in 0 until CANVAS_SIZE) {
                    val rowOff = y * CANVAS_SIZE
                    val my = y ushr 4
                    val msy = smoothstep16[y and 15]
                    val mRow0 = my * 5
                    val mRow1 = mRow0 + 5

                    val dy = y ushr 3
                    val dsy = smoothstep8[y and 7]
                    val dRow0 = dy * 9
                    val dRow1 = dRow0 + 9

                    val swirlY1 = sinLut[(y * 11 + pA) and TRIG_MASK]
                    val swirlY2 = cosLut[(y * 19 - pB) and TRIG_MASK]

                    for (x in 0 until CANVAS_SIZE) {
                        val mx = x ushr 4
                        val msx = smoothstep16[x and 15]
                        val a00 = macro[mRow0 + mx]
                        val a10 = macro[mRow0 + mx + 1]
                        val a01 = macro[mRow1 + mx]
                        val a11 = macro[mRow1 + mx + 1]
                        val ax0 = a00 + (((a10 - a00) * msx) shr 8)
                        val ax1 = a01 + (((a11 - a01) * msx) shr 8)
                        val vMacro = ax0 + (((ax1 - ax0) * msy) shr 8)

                        val dx = x ushr 3
                        val dsx = smoothstep8[x and 7]
                        val b00 = medium[dRow0 + dx]
                        val b10 = medium[dRow0 + dx + 1]
                        val b01 = medium[dRow1 + dx]
                        val b11 = medium[dRow1 + dx + 1]
                        val bx0 = b00 + (((b10 - b00) * dsx) shr 8)
                        val bx1 = b01 + (((b11 - b01) * dsx) shr 8)
                        val vDetail = bx0 + (((bx1 - bx0) * dsy) shr 8)

                        val fbm = (vMacro * 164 + vDetail * 92) shr 8 // smooth 0..255
                        // Double domain-warped flowing marble / sand silk currents
                        val warp1 = (swirlY1 + cosLut[(x * 13 + pB + (fbm shl 1)) and TRIG_MASK]) shr 1
                        val veinArg = (x * 11 + y * 8 + warp1 + (fbm * 3) + pC) and TRIG_MASK
                        val veinWave = (sinLut[veinArg] + 256) ushr 1 // 0..256
                        val goldFilamentArg = (x * 17 - y * 13 + swirlY2 + (vMacro shl 2) + pA) and TRIG_MASK
                        val filament = (cosLut[goldFilamentArg] + 256) ushr 2 // 0..128
                        // Sculpted marble strata: smooth jade valleys + shimmering golden sand ridges
                        val ridge = 255 - abs(veinWave - 128) * 2
                        val lum = ((fbm * 112 + ridge * 108 + filament * 56) shr 8).coerceIn(0, 255)
                        pixels[rowOff + x] = noiseRampLut[lum]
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
                // 细胞: Smooth organic agate / translucent opal ripples using orbiting Voronoi harmonic interference
                val ptCount = 10
                val px = IntArray(ptCount)
                val py = IntArray(ptCount)
                for (k in 0 until ptCount) {
                    val baseAngle = (k * 103 + phase * (2 + (k and 3))) and TRIG_MASK
                    val bx = ((k % 4) * 16 + 10)
                    val by = ((k / 4) * 20 + 11)
                    px[k] = (bx + ((cosLut[baseAngle] * 8) shr 8)).coerceIn(3, 60)
                    py[k] = (by + ((sinLut[(baseAngle * 2 + k * 71) and TRIG_MASK] * 8) shr 8)).coerceIn(3, 60)
                }
                val pWave = (phase * 9) and TRIG_MASK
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
                        val s1 = sqrtLut[d1] // 8x smooth distance
                        val s2 = sqrtLut[d2]
                        val cellBody = (255 - (s1 * 200 shr 8)).coerceIn(0, 255)
                        val softMembrane = ((s2 - s1) * 3).coerceIn(0, 255)
                        val silkRipple = (sinLut[(s1 * 6 + pWave) and TRIG_MASK] + 256) ushr 3 // 0..64
                        val lum = ((cellBody * 116 + softMembrane * 104) shr 8) + silkRipple - 12
                        pixels[rowOff + x] = agateRampLut[lum.coerceIn(0, 255)]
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
                // 年轮: Silky carved walnut & flowing-sand concentric contours driven by radial LUTs
                val pA = (phase * 9) and TRIG_MASK
                val pB = (phase * 5) and TRIG_MASK
                for (i in 0 until PIXEL_COUNT) {
                    val r8 = radialDistLut[i]
                    val ang = radialAngleLut[i]
                    val wobble = (sinLut[(ang * 3 + pA) and TRIG_MASK] * 3 +
                        cosLut[(ang * 5 - pB) and TRIG_MASK] * 2) shr 4
                    val ringArg = (r8 * 4 + wobble + pA) and TRIG_MASK
                    val ring = (sinLut[ringArg] + 256) ushr 1 // 0..256
                    val harmonic = (cosLut[(r8 * 9 + ang * 2 + pB) and TRIG_MASK] + 256) ushr 2 // 0..128
                    val sheen = (sinLut[(ang * 2 - pB) and TRIG_MASK] + 256) ushr 4 // 0..32
                    val lum = ((ring * 176 + harmonic * 72) shr 8) + sheen - 12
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
            val goldLut: IntArray
            when (preset.folds) {
                4 -> {
                    idxLut = kaleidoSrcIdx4
                    shimLut = kaleidoShimmer4
                    goldLut = kaleidoGoldRing4
                }
                6 -> {
                    idxLut = kaleidoSrcIdx6
                    shimLut = kaleidoShimmer6
                    goldLut = kaleidoGoldRing6
                }
                else -> {
                    idxLut = kaleidoSrcIdx8
                    shimLut = kaleidoShimmer8
                    goldLut = kaleidoGoldRing8
                }
            }
            val out = IntArray(PIXEL_COUNT)
            for (i in 0 until PIXEL_COUNT) {
                val px = srcPixels[idxLut[i]]
                val r = (px ushr 16) and 0xFF
                val g = (px ushr 8) and 0xFF
                val b = px and 0xFF
                val rawLum = (r * 77 + g * 150 + b * 29) ushr 8
                // Stretch mid-tone contrast so dark jade shadows & luminous jewel petal spines pop vividly
                val stretched = ((((rawLum - 96) * 384) shr 8) + 124).coerceIn(0, 255)
                val shaded = ((stretched * shimLut[i]) ushr 8).coerceIn(0, 255)
                var argb = palLut[shaded]
                val goldW = goldLut[i]
                if (goldW > 0) {
                    val pr = (argb ushr 16) and 0xFF
                    val pg = (argb ushr 8) and 0xFF
                    val pb = argb and 0xFF
                    val invW = 256 - goldW
                    val gr = (pr * invW + 245 * goldW) ushr 8
                    val gg = (pg * invW + 206 * goldW) ushr 8
                    val gb = (pb * invW + 116 * goldW) ushr 8
                    argb = packArgb(gr, gg, gb)
                }
                out[i] = argb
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
                // Contrast-preserving Screen blend: damp overlay highlights slightly so kaleido petal borders stay crisp
                for (i in 0 until count) {
                    val ca = pA[i]
                    val cb = if (sameSize) pB[i] else pB[i % pB.size.coerceAtLeast(1)]
                    val ra = (ca ushr 16) and 0xFF
                    val ga = (ca ushr 8) and 0xFF
                    val ba = ca and 0xFF
                    val rb = (((cb ushr 16) and 0xFF) * 176) ushr 8
                    val gb = (((cb ushr 8) and 0xFF) * 176) ushr 8
                    val bb = ((cb and 0xFF) * 176) ushr 8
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

    private fun buildKaleidoLut(
        folds: Int,
        outIdx: IntArray,
        outShimmer: IntArray,
        outGoldRing: IntArray,
    ) {
        val cx = (CANVAS_SIZE - 1) * 0.5
        val cy = (CANVAS_SIZE - 1) * 0.5
        val invHalf = 2.0 / CANVAS_SIZE.toDouble()
        val foldsD = folds.toDouble()
        val maxCoord = (CANVAS_SIZE - 1).toDouble()
        val halfSector = PI / foldsD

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
                        val halfS = PI / 6.0
                        val theta = atan2(ay, ax)
                        val local = theta % sector
                        foldedAngle = if (local > halfS) sector - local else local
                    }
                }

                val sectorFrac = (foldedAngle / halfSector).coerceIn(0.0, 1.0)
                val modR = r * (0.80 + 0.14 * sin(r * 6.283185307 + foldedAngle * foldsD))
                val sampleAngle = foldedAngle * (foldsD * 0.28)
                val u = mirrorWrap01(0.5 + 0.46 * modR * cos(sampleAngle))
                val v = mirrorWrap01(0.5 + 0.46 * modR * sin(sampleAngle))
                val sx = round(u * maxCoord).toInt().coerceIn(0, CANVAS_SIZE - 1)
                val sy = round(v * maxCoord).toInt().coerceIn(0, CANVAS_SIZE - 1)
                outIdx[rowOff + x] = sy * CANVAS_SIZE + sx

                // High-contrast sculpted petal border & internal filigree shading (zero runtime trig)
                val petalWave = 0.5 + 0.5 * cos(sectorFrac * PI) // 1.0 at petal spine, 0.0 at seam
                val seamDist = (1.0 - sectorFrac) * r.coerceAtLeast(0.18) // physical width of seam in radial space
                val seamShade = when {
                    r < 0.09 -> 1.18 // luminous center jewel
                    seamDist < 0.055 -> 0.42 + (seamDist / 0.055) * 0.50 // crisp dark cloisonne petal groove
                    else -> 1.0
                }
                // Secondary scalloped petal-tip contour around r ≈ 0.52 + 0.16 * petalWave
                val petalContour = abs(r - (0.52 + 0.16 * petalWave))
                val tipGroove = if (petalContour < 0.048) {
                    0.50 + (petalContour / 0.048) * 0.50
                } else {
                    1.0
                }
                val outerVignette = if (r > 0.90) (1.0 - ((r - 0.90) / 0.42)).coerceIn(0.45, 1.0) else 1.0
                val baseShimmer = 0.92 + 0.36 * petalWave + 0.08 * cos(r * PI * 3.0)
                val combined = baseShimmer * seamShade * tipGroove * outerVignette
                outShimmer[rowOff + x] = round(combined * 256.0).toInt().coerceIn(82, 340)

                // Subtle dual brushed-gold filigree rings at r ≈ 0.35 and r ≈ 0.70
                val dRingInner = abs(r - 0.35)
                val dRingOuter = abs(r - 0.70)
                val innerW = if (dRingInner < 0.042) (1.0 - dRingInner / 0.042) else 0.0
                val outerW = if (dRingOuter < 0.045) (1.0 - dRingOuter / 0.045) else 0.0
                val goldFactor = maxOf(innerW * innerW * 0.52, outerW * outerW * 0.46) * (0.72 + 0.28 * petalWave)
                outGoldRing[rowOff + x] = round(goldFactor * 256.0).toInt().coerceIn(0, 148)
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
