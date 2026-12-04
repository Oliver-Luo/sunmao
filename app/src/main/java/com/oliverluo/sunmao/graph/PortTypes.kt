package com.oliverluo.sunmao.graph

import kotlin.math.abs
import kotlin.math.round

enum class PortType(
    val labelZh: String,
    val shapeZh: String,
    val colorHex: Long,
    val r: Float,
    val g: Float,
    val b: Float,
) {
    TABLE("表格", "方榫", 0xFFFFC53DL, 1.000f, 0.773f, 0.239f),
    IMAGE("图像", "菱榫", 0xFFA070FFL, 0.627f, 0.439f, 1.000f),
    NUMBER("数值", "圆榫", 0xFF38BDF8L, 0.220f, 0.741f, 0.973f);

    fun isCompatibleWith(targetInput: PortType?): Boolean =
        targetInput != null && this == targetInput
}

enum class CardRole {
    SOURCE,
    TRANSFORM,
    SINK,
}

data class EditableTableRow(
    val item: String,
    val category: String,
    val amount: Double,
)

data class CardLiveState(
    val paramValue: Double,
    val secondaryParam: Double = 0.0,
    val editableRows: List<EditableTableRow> = emptyList(),
    val clockSeconds: Double = 0.0,
)

sealed class DataValue {
    data class Table(
        val columns: List<String>,
        val rows: List<Map<String, String>>,
        val labelColumn: String = "",
        val valueColumn: String = "",
        val filteredOutRows: List<Map<String, String>> = emptyList(),
    ) : DataValue()

    data class NumberVal(
        val value: Double,
        val unit: String = "",
        val label: String = "",
        val itemCount: Int = 0,
        val minHint: Double = 0.0,
        val maxHint: Double = 100.0,
    ) : DataValue()

    data class ImageVal(
        val width: Int,
        val height: Int,
        val pixels: IntArray,
        val paletteName: String = "",
        val symmetryFolds: Int = 1,
        val blendMode: String = "",
    ) : DataValue() {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is ImageVal) return false
            return width == other.width &&
                height == other.height &&
                pixels.contentEquals(other.pixels) &&
                paletteName == other.paletteName &&
                symmetryFolds == other.symmetryFolds &&
                blendMode == other.blendMode
        }

        override fun hashCode(): Int {
            var result = width
            result = 31 * result + height
            result = 31 * result + pixels.contentHashCode()
            result = 31 * result + paletteName.hashCode()
            result = 31 * result + symmetryFolds
            result = 31 * result + blendMode.hashCode()
            return result
        }
    }

    data object Empty : DataValue()

    data object Stale : DataValue()
}

data class CardParam(
    val key: String,
    val labelZh: String,
    val value: Double,
    val min: Double,
    val max: Double,
    val step: Double,
    val optionLabels: List<String> = emptyList(),
) {
    fun formatDisplay(currentValue: Double): String {
        if (optionLabels.isNotEmpty()) {
            val idx = round(currentValue).toInt().coerceIn(0, optionLabels.lastIndex)
            return optionLabels[idx]
        }
        val rounded = round(currentValue)
        return if (step >= 1.0 && abs(currentValue - rounded) < 1e-6) {
            rounded.toInt().toString()
        } else {
            val scaled = round(currentValue * 10.0).toLong()
            val sign = if (scaled < 0L) "-" else ""
            val absScaled = abs(scaled)
            "$sign${absScaled / 10L}.${absScaled % 10L}"
        }
    }

    fun nextCycledValue(currentValue: Double): Double {
        if (step <= 0.0) return currentValue.coerceIn(min, max)
        val next = currentValue + step
        if (next > max + 1e-6) return min
        val stepsFromMin = round((next - min) / step)
        val snapped = min + stepsFromMin * step
        val cleaned = round(snapped * 1_000_000.0) / 1_000_000.0
        return cleaned.coerceIn(min, max)
    }
}

data class CardDefinition(
    val id: String,
    val title: String,
    val role: CardRole,
    val inputPorts: List<PortType>,
    val outputType: PortType?,
    val inputPortLabels: List<String> = emptyList(),
    val defaultParam: CardParam? = null,
    val primaryTenonGroup: PortType,
    val isCompound: Boolean = false,
    val hasLiveClockOrTimer: Boolean = false,
    val evaluator: (inputs: List<DataValue>, state: CardLiveState) -> DataValue,
) {
    val primaryInputType: PortType?
        get() = inputPorts.firstOrNull()

    val isTwoInput: Boolean
        get() = inputPorts.size == 2
}

data class GraphEdge(
    val fromId: String,
    val toId: String,
    val toInputSlot: Int = 0,
    val portType: PortType,
)

data class CardNode(
    val instanceId: String,
    val definition: CardDefinition,
    var paramValue: Double,
    var secondaryParam: Double = 0.0,
    val editableRows: MutableList<EditableTableRow> = mutableListOf(),
    var clockSeconds: Double = 0.0,
) {
    fun toLiveState(): CardLiveState = CardLiveState(
        paramValue = paramValue,
        secondaryParam = secondaryParam,
        editableRows = editableRows.toList(),
        clockSeconds = clockSeconds,
    )
}

data class LuBanLockState(
    val lockId: String,
    val name: String,
    val memberNodeIds: List<String>,
    val isCollapsed: Boolean,
    val shelfX: Float = -0.66f,
    val shelfY: Float = -0.235f,
)

/**
 * Binds one external input slot on a 1-level reusable Lu Ban compound card
 * to an internal atomic node's input slot.
 */
data class CompoundInputBinding(
    val targetNodeId: String,
    val targetSlot: Int,
    val portType: PortType,
)

/**
 * Persisted specification of a 1-level reusable Lu Ban Lock sub-graph block.
 * Strictly 1-level: every internal node must be an atomic card from CardCatalog (no nesting).
 */
data class SavedCompoundCardSpec(
    val id: String,
    val title: String,
    val inputPorts: List<PortType>,
    val inputBindings: List<CompoundInputBinding>,
    val outputType: PortType?,
    val outputNodeId: String?,
    val primaryTenonGroup: PortType,
    val internalNodes: List<PersistedNode>,
    val internalEdges: List<GraphEdge>,
) {
    fun portSignatureZh(): String {
        val inSig = if (inputPorts.isEmpty()) "自驱" else inputPorts.joinToString("+") { it.shapeZh }
        val outSig = outputType?.shapeZh ?: "终端"
        return "$inSig→$outSig"
    }
}

/**
 * Deterministic timing phases for the <= 20s luban_cycle showcase loop (total = 15.0s).
 */
enum class LuBanCyclePhase {
    RUNNING_CARDS,
    COLLAPSING,
    LOCK_BEAMING,
    UNFOLDING,
    SETTLE,
}

object LuBanCycleSchedule {
    const val RUNNING_END_SEC: Float = 4.0f
    const val COLLAPSE_END_SEC: Float = 6.2f
    const val BEAMING_END_SEC: Float = 12.2f
    const val UNFOLD_END_SEC: Float = 14.4f
    const val TOTAL_DURATION_SEC: Float = 15.0f

    fun phaseAt(elapsedSec: Float): LuBanCyclePhase {
        val t = ((elapsedSec % TOTAL_DURATION_SEC) + TOTAL_DURATION_SEC) % TOTAL_DURATION_SEC
        return when {
            t < RUNNING_END_SEC -> LuBanCyclePhase.RUNNING_CARDS
            t < COLLAPSE_END_SEC -> LuBanCyclePhase.COLLAPSING
            t < BEAMING_END_SEC -> LuBanCyclePhase.LOCK_BEAMING
            t < UNFOLD_END_SEC -> LuBanCyclePhase.UNFOLDING
            else -> LuBanCyclePhase.SETTLE
        }
    }
}
