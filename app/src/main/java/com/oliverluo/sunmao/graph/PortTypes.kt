package com.oliverluo.sunmao.graph

import kotlin.math.abs
import kotlin.math.round

enum class PortType(
    val labelZh: String,
    val colorHex: Long,
    val r: Float,
    val g: Float,
    val b: Float,
) {
    TABLE("表格", 0xFFFFC53DL, 1.000f, 0.773f, 0.239f),
    NUMBER("数值", 0xFF38BDF8L, 0.220f, 0.741f, 0.973f),
    TEXT("文本", 0xFF10B981L, 0.063f, 0.725f, 0.506f),
    VISUAL("视觉", 0xFFA070FFL, 0.627f, 0.439f, 1.000f),
    ANY("通用", 0xFFE2E8F0L, 0.886f, 0.910f, 0.941f);

    fun isCompatibleWith(targetInput: PortType?): Boolean {
        if (targetInput == null) return false
        return this == targetInput || targetInput == ANY || this == ANY
    }
}

enum class CardRole {
    SOURCE,
    TRANSFORM,
    SINK,
    FOLDED,
}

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
    ) : DataValue()

    data class TextVal(
        val text: String,
        val headline: String = "",
    ) : DataValue()

    data class VisualVal(
        val width: Int,
        val height: Int,
        val pixels: IntArray,
        val paletteName: String = "",
        val symmetryFolds: Int = 1,
    ) : DataValue() {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is VisualVal) return false
            return width == other.width &&
                height == other.height &&
                pixels.contentEquals(other.pixels) &&
                paletteName == other.paletteName &&
                symmetryFolds == other.symmetryFolds
        }

        override fun hashCode(): Int {
            var result = width
            result = 31 * result + height
            result = 31 * result + pixels.contentHashCode()
            result = 31 * result + paletteName.hashCode()
            result = 31 * result + symmetryFolds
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
    val inputType: PortType?,
    val outputType: PortType?,
    val defaultParam: CardParam? = null,
    val evaluator: (input: DataValue, paramValue: Double) -> DataValue,
)

data class GraphEdge(
    val fromId: String,
    val toId: String,
    val portType: PortType,
)

data class CardNodeSnapshot(
    val instanceId: String,
    val definition: CardDefinition,
    val paramValue: Double,
)

data class FoldedCardSpec(
    val foldedId: String,
    val name: String,
    val internalNodes: List<CardNodeSnapshot>,
    val internalEdges: List<GraphEdge>,
    val entryNodeId: String,
    val exitNodeId: String,
)

data class CardNode(
    val instanceId: String,
    val definition: CardDefinition,
    var paramValue: Double,
    val foldedSpec: FoldedCardSpec? = null,
) {
    val isFolded: Boolean get() = foldedSpec != null
}
