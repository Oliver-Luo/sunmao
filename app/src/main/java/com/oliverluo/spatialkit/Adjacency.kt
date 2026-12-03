package com.oliverluo.spatialkit

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

enum class PanelEdge { LEFT, RIGHT, TOP, BOTTOM }

data class EdgeContact(
    val fromId: String,
    val fromEdge: PanelEdge,
    val toId: String,
    val toEdge: PanelEdge,
    val gapMeters: Float,
    val lateralOffsetMeters: Float,
    val angleDiffDeg: Float,
)

data class OverlapPair(
    val frontId: String,
    val backId: String,
    val overlapArea: Float,
)

sealed interface AdjacencyEvent {
    data class Near(val contact: EdgeContact) : AdjacencyEvent
    data class Snap(val contact: EdgeContact) : AdjacencyEvent
    data class Detach(val fromId: String, val toId: String) : AdjacencyEvent
    data class Overlap(val pair: OverlapPair) : AdjacencyEvent
}

/**
 * Evaluates edge-to-edge proximity, magnetic snap eligibility, and 2D projection overlap
 * among panels on the play plane.
 */
class AdjacencyTracker(
    private val board: BoardSpec = BoardSpec(),
    val nearGapThreshold: Float = 0.08f,
    val snapGapThreshold: Float = 0.03f,
    val snapAngleThresholdDeg: Float = 10f,
    val maxLateralRatio: Float = 0.35f,
) {
    private val activeSnaps = mutableSetOf<Pair<String, String>>()

    fun evaluate(panels: List<PanelRect>): List<AdjacencyEvent> {
        val events = mutableListOf<AdjacencyEvent>()
        val currentSnaps = mutableSetOf<Pair<String, String>>()

        for (i in panels.indices) {
            for (j in i + 1 until panels.size) {
                val a = panels[i]
                val b = panels[j]
                val key = orderedKey(a.id, b.id)

                val overlapArea = aabbOverlapArea(a, b)
                if (overlapArea > 0.0004f) {
                    val (front, back) = if (a.pose.layer >= b.pose.layer) a to b else b to a
                    events.add(AdjacencyEvent.Overlap(OverlapPair(front.id, back.id, overlapArea)))
                }

                val contact = bestEdgeContact(a, b) ?: continue
                if (contact.gapMeters <= snapGapThreshold && contact.angleDiffDeg <= snapAngleThresholdDeg) {
                    currentSnaps.add(key)
                    events.add(AdjacencyEvent.Snap(contact))
                } else if (contact.gapMeters <= nearGapThreshold && contact.angleDiffDeg <= snapAngleThresholdDeg * 2f) {
                    events.add(AdjacencyEvent.Near(contact))
                }
            }
        }

        for (prev in activeSnaps) {
            if (prev !in currentSnaps) {
                events.add(AdjacencyEvent.Detach(prev.first, prev.second))
            }
        }
        activeSnaps.clear()
        activeSnaps.addAll(currentSnaps)
        return events
    }

    fun bestEdgeContact(a: PanelRect, b: PanelRect): EdgeContact? {
        val angleDiff = abs(shortestAngleDeltaDeg(a.pose.rollDeg, b.pose.rollDeg))
        // Evaluate horizontal (A.RIGHT <-> B.LEFT and A.LEFT <-> B.RIGHT) and vertical pairs
        val candidates = listOf(
            measureOppositeEdges(a, PanelEdge.RIGHT, b, PanelEdge.LEFT, angleDiff),
            measureOppositeEdges(a, PanelEdge.LEFT, b, PanelEdge.RIGHT, angleDiff),
            measureOppositeEdges(a, PanelEdge.TOP, b, PanelEdge.BOTTOM, angleDiff),
            measureOppositeEdges(a, PanelEdge.BOTTOM, b, PanelEdge.TOP, angleDiff),
        )
        return candidates
            .filter { it.lateralOffsetMeters <= min(a.height, b.height) * maxLateralRatio + 0.04f }
            .minByOrNull { abs(it.gapMeters) + it.lateralOffsetMeters * 0.5f }
    }

    private fun measureOppositeEdges(
        a: PanelRect,
        edgeA: PanelEdge,
        b: PanelRect,
        edgeB: PanelEdge,
        angleDiff: Float,
    ): EdgeContact {
        val midA = edgeMidpoint(a, edgeA)
        val midB = edgeMidpoint(b, edgeB)
        val dx = midB.x - midA.x
        val dy = midB.y - midA.y
        return when (edgeA) {
            PanelEdge.RIGHT -> EdgeContact(a.id, edgeA, b.id, edgeB, abs(dx), abs(dy), angleDiff)
            PanelEdge.LEFT -> EdgeContact(a.id, edgeA, b.id, edgeB, abs(dx), abs(dy), angleDiff)
            PanelEdge.TOP -> EdgeContact(a.id, edgeA, b.id, edgeB, abs(dy), abs(dx), angleDiff)
            PanelEdge.BOTTOM -> EdgeContact(a.id, edgeA, b.id, edgeB, abs(dy), abs(dx), angleDiff)
        }
    }

    fun edgeMidpoint(rect: PanelRect, edge: PanelEdge): Vec2 = when (edge) {
        PanelEdge.LEFT -> board.panelLocalToBoard(rect.pose, -rect.width * 0.5f, 0f)
        PanelEdge.RIGHT -> board.panelLocalToBoard(rect.pose, rect.width * 0.5f, 0f)
        PanelEdge.TOP -> board.panelLocalToBoard(rect.pose, 0f, rect.height * 0.5f)
        PanelEdge.BOTTOM -> board.panelLocalToBoard(rect.pose, 0f, -rect.height * 0.5f)
    }

    fun aabbOverlapArea(a: PanelRect, b: PanelRect): Float {
        val ca = board.panelCorners(a)
        val cb = board.panelCorners(b)
        val aMinX = ca.minOf { it.x }; val aMaxX = ca.maxOf { it.x }
        val aMinY = ca.minOf { it.y }; val aMaxY = ca.maxOf { it.y }
        val bMinX = cb.minOf { it.x }; val bMaxX = cb.maxOf { it.x }
        val bMinY = cb.minOf { it.y }; val bMaxY = cb.maxOf { it.y }
        val ox = max(0f, min(aMaxX, bMaxX) - max(aMinX, bMinX))
        val oy = max(0f, min(aMaxY, bMaxY) - max(aMinY, bMinY))
        return ox * oy
    }

    private fun orderedKey(a: String, b: String): Pair<String, String> =
        if (a <= b) a to b else b to a
}
