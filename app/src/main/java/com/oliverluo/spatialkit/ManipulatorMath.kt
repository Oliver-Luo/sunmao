package com.oliverluo.spatialkit

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.roundToInt

/**
 * Pure manipulation math shared between live spatial input and semantic automation:
 * deadzone filtering, 5cm grid snap, 15-degree/cardinal roll snap, automatic overlap layering,
 * edge-to-edge magnetic snap (P4), and critically damped spring pose + recoil integration.
 */
object ManipulatorMath {

    fun applyDeadzone(dx: Float, dy: Float, deadzoneMeters: Float = 0.005f): Vec2 {
        val dist = kotlin.math.sqrt(dx * dx + dy * dy)
        if (dist <= deadzoneMeters) return Vec2.ZERO
        val scale = (dist - deadzoneMeters) / dist
        return Vec2(dx * scale, dy * scale)
    }

    fun snapToGrid(value: Float, step: Float = 0.05f): Float {
        if (step <= 0f) return value
        return (value / step).roundToInt() * step
    }

    fun snapRollDeg(
        deg: Float,
        stepDeg: Float = 15f,
        cardinalLockDeg: Float = 6f,
    ): Float {
        val norm = normalizeAngleDeg(deg)
        val cardinals = floatArrayOf(0f, 90f, -90f, 180f, -180f)
        for (c in cardinals) {
            if (abs(shortestAngleDeltaDeg(norm, c)) <= cardinalLockDeg) {
                return if (c == -180f) 180f else c
            }
        }
        return normalizeAngleDeg((norm / stepDeg).roundToInt() * stepDeg)
    }

    /**
     * Extracts roll angle in degrees around Z axis from a quaternion (x, y, z, w).
     */
    fun quatToRollDeg(qx: Float, qy: Float, qz: Float, qw: Float): Float {
        val sinyCosp = 2f * (qw * qz + qx * qy)
        val cosyCosp = 1f - 2f * (qy * qy + qz * qz)
        return normalizeAngleDeg(Math.toDegrees(atan2(sinyCosp.toDouble(), cosyCosp.toDouble())).toFloat())
    }

    /**
     * Auto-lifts the dragged panel above any overlapped panels; returns to layer 0 when unobstructed.
     */
    fun resolveAutoLayer(
        moving: PanelRect,
        others: List<PanelRect>,
        board: BoardSpec = BoardSpec(),
    ): Int {
        val tracker = AdjacencyTracker(board)
        var maxOverlappedLayer = -1
        for (other in others) {
            if (other.id == moving.id) continue
            if (tracker.aabbOverlapArea(moving, other) > 0.0004f) {
                if (other.pose.layer > maxOverlappedLayer) {
                    maxOverlappedLayer = other.pose.layer
                }
            }
        }
        return if (maxOverlappedLayer >= 0) {
            (maxOverlappedLayer + 1).coerceAtMost(board.maxLayer)
        } else {
            0
        }
    }

    /**
     * Computes a zero-gap magnetic snap target pose when [moving] is near an edge of any panel in [others].
     * Primarily used by P4 SunMao for mortise-and-tenon card snapping.
     */
    fun computeMagneticSnapPose(
        moving: PanelRect,
        others: List<PanelRect>,
        board: BoardSpec = BoardSpec(),
        gapThreshold: Float = 0.03f,
        angleThresholdDeg: Float = 10f,
    ): Pair<PanelPose2D, EdgeContact>? {
        val tracker = AdjacencyTracker(
            board = board,
            snapGapThreshold = gapThreshold,
            snapAngleThresholdDeg = angleThresholdDeg,
        )
        var best: Pair<PanelPose2D, EdgeContact>? = null
        var bestScore = Float.MAX_VALUE

        for (other in others) {
            if (other.id == moving.id) continue
            val contact = tracker.bestEdgeContact(other, moving) ?: continue
            if (contact.gapMeters > gapThreshold || contact.angleDiffDeg > angleThresholdDeg) continue
            val snappedPose = when (contact.fromEdge) {
                PanelEdge.RIGHT -> PanelPose2D(
                    x = other.pose.x + (other.width + moving.width) * 0.5f,
                    y = other.pose.y,
                    layer = other.pose.layer,
                    rollDeg = other.pose.rollDeg,
                )
                PanelEdge.LEFT -> PanelPose2D(
                    x = other.pose.x - (other.width + moving.width) * 0.5f,
                    y = other.pose.y,
                    layer = other.pose.layer,
                    rollDeg = other.pose.rollDeg,
                )
                PanelEdge.TOP -> PanelPose2D(
                    x = other.pose.x,
                    y = other.pose.y + (other.height + moving.height) * 0.5f,
                    layer = other.pose.layer,
                    rollDeg = other.pose.rollDeg,
                )
                PanelEdge.BOTTOM -> PanelPose2D(
                    x = other.pose.x,
                    y = other.pose.y - (other.height + moving.height) * 0.5f,
                    layer = other.pose.layer,
                    rollDeg = other.pose.rollDeg,
                )
            }
            val score = contact.gapMeters + contact.lateralOffsetMeters * 0.5f
            if (score < bestScore) {
                bestScore = score
                best = board.clampPose(snappedPose) to contact
            }
        }
        return best
    }
}

/**
 * Critically-damped spring state for buttery panel motion, grab-lift, and 3mm entry recoil.
 */
class SpringPoseState(
    initial: PanelPose2D,
    private val stiffness: Float = 240f,
    private val damping: Float = 28f,
) {
    var currentX: Float = initial.x; private set
    var currentY: Float = initial.y; private set
    var currentZ: Float = 0f; private set
    var currentRollDeg: Float = initial.rollDeg; private set

    private var vx = 0f
    private var vy = 0f
    private var vz = 0f
    private var vRoll = 0f

    var recoilX: Float = 0f; private set
    var recoilY: Float = 0f; private set
    private var rvx = 0f
    private var rvy = 0f

    var target: PanelPose2D = initial
    var targetExtraZ: Float = 0f

    fun snapImmediate(pose: PanelPose2D, extraZ: Float = 0f) {
        target = pose
        targetExtraZ = extraZ
        currentX = pose.x
        currentY = pose.y
        currentZ = extraZ
        currentRollDeg = pose.rollDeg
        vx = 0f; vy = 0f; vz = 0f; vRoll = 0f
        recoilX = 0f; recoilY = 0f; rvx = 0f; rvy = 0f
    }

    /** Applies a subtle physical recoil impulse (default ~3mm) when a ball enters or a card snaps. */
    fun kickRecoil(dirX: Float, dirY: Float, meters: Float = 0.003f) {
        val len = kotlin.math.sqrt(dirX * dirX + dirY * dirY).coerceAtLeast(1e-4f)
        val impulseSpeed = meters * 28f
        rvx += (dirX / len) * impulseSpeed
        rvy += (dirY / len) * impulseSpeed
    }

    fun step(dt: Float): Boolean {
        val h = dt.coerceIn(0f, 0.033f)
        if (h <= 0f) return false

        val ax = (target.x - currentX) * stiffness - vx * damping
        val ay = (target.y - currentY) * stiffness - vy * damping
        val az = (targetExtraZ - currentZ) * stiffness - vz * damping
        val dRoll = shortestAngleDeltaDeg(currentRollDeg, target.rollDeg)
        val aRoll = dRoll * stiffness - vRoll * damping

        vx += ax * h; currentX += vx * h
        vy += ay * h; currentY += vy * h
        vz += az * h; currentZ += vz * h
        vRoll += aRoll * h; currentRollDeg = normalizeAngleDeg(currentRollDeg + vRoll * h)

        val rax = -recoilX * 360f - rvx * 32f
        val ray = -recoilY * 360f - rvy * 32f
        rvx += rax * h; recoilX += rvx * h
        rvy += ray * h; recoilY += rvy * h

        val moving = abs(target.x - currentX) > 1e-4f ||
            abs(target.y - currentY) > 1e-4f ||
            abs(targetExtraZ - currentZ) > 1e-4f ||
            abs(dRoll) > 0.05f ||
            abs(recoilX) > 1e-4f ||
            abs(recoilY) > 1e-4f ||
            abs(vx) > 1e-3f || abs(vy) > 1e-3f
        return moving
    }
}
