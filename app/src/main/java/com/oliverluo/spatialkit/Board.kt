package com.oliverluo.spatialkit

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

data class Vec2(val x: Float, val y: Float) {
    operator fun plus(other: Vec2) = Vec2(x + other.x, y + other.y)
    operator fun minus(other: Vec2) = Vec2(x - other.x, y - other.y)
    operator fun times(s: Float) = Vec2(x * s, y * s)
    fun length(): Float = kotlin.math.sqrt(x * x + y * y)
    companion object {
        val ZERO = Vec2(0f, 0f)
    }
}

data class Vec3(val x: Float, val y: Float, val z: Float)

/**
 * Whiteboard-magnet spatial panel pose:
 * panels translate and roll on a vertical play plane with 3 discrete depth layers.
 */
data class PanelPose2D(
    val x: Float,
    val y: Float,
    val layer: Int = 0,
    val rollDeg: Float = 0f,
)

data class PanelRect(
    val id: String,
    val pose: PanelPose2D,
    val width: Float,
    val height: Float,
)

/**
 * Defines the vertical play plane and conversions between 2D board coordinates
 * (meters, origin at board center) and PICO Stage world coordinates (meters, Y-up, -Z forward).
 */
data class BoardSpec(
    val centerY: Float = 1.50f,
    val baseZ: Float = -1.15f,
    val layerSpacing: Float = 0.04f,
    val grabLiftZ: Float = 0.02f,
    val ballOffsetZ: Float = 0.008f,
    val gridStep: Float = 0.05f,
    val halfWidth: Float = 0.85f,
    val minY: Float = -0.35f,
    val maxY: Float = 0.42f,
    val maxLayer: Int = 2,
) {
    fun clampPose(pose: PanelPose2D): PanelPose2D = pose.copy(
        x = pose.x.coerceIn(-halfWidth, halfWidth),
        y = pose.y.coerceIn(minY, maxY),
        layer = pose.layer.coerceIn(0, maxLayer),
        rollDeg = normalizeAngleDeg(pose.rollDeg),
    )

    fun layerZ(layer: Int, grabLift: Boolean = false): Float =
        baseZ + layer.coerceIn(0, maxLayer) * layerSpacing + (if (grabLift) grabLiftZ else 0f)

    fun boardToWorld(
        x: Float,
        y: Float,
        layer: Int = 0,
        grabLift: Boolean = false,
        extraZ: Float = 0f,
    ): Vec3 = Vec3(
        x = x,
        y = centerY + y,
        z = layerZ(layer, grabLift) + extraZ,
    )

    fun boardToWorld(pose: PanelPose2D, grabLift: Boolean = false, extraZ: Float = 0f): Vec3 =
        boardToWorld(pose.x, pose.y, pose.layer, grabLift, extraZ)

    fun worldToBoard2D(worldX: Float, worldY: Float): Vec2 = Vec2(worldX, worldY - centerY)

    fun panelLocalToBoard(pose: PanelPose2D, localX: Float, localY: Float): Vec2 {
        val rad = pose.rollDeg * (PI / 180.0)
        val c = cos(rad).toFloat()
        val s = sin(rad).toFloat()
        return Vec2(
            x = pose.x + localX * c - localY * s,
            y = pose.y + localX * s + localY * c,
        )
    }

    fun boardToPanelLocal(pose: PanelPose2D, boardX: Float, boardY: Float): Vec2 {
        val dx = boardX - pose.x
        val dy = boardY - pose.y
        val rad = -pose.rollDeg * (PI / 180.0)
        val c = cos(rad).toFloat()
        val s = sin(rad).toFloat()
        return Vec2(
            x = dx * c - dy * s,
            y = dx * s + dy * c,
        )
    }

    fun panelCorners(rect: PanelRect): Array<Vec2> {
        val hw = rect.width * 0.5f
        val hh = rect.height * 0.5f
        return arrayOf(
            panelLocalToBoard(rect.pose, -hw, hh),
            panelLocalToBoard(rect.pose, hw, hh),
            panelLocalToBoard(rect.pose, hw, -hh),
            panelLocalToBoard(rect.pose, -hw, -hh),
        )
    }
}

fun normalizeAngleDeg(deg: Float): Float {
    var a = deg % 360f
    if (a > 180f) a -= 360f
    if (a <= -180f) a += 360f
    return a
}

fun shortestAngleDeltaDeg(fromDeg: Float, toDeg: Float): Float =
    normalizeAngleDeg(toDeg - fromDeg)
