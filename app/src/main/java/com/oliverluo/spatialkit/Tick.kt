package com.oliverluo.spatialkit

import com.pico.spatial.core.ecs.SceneUpdateContext
import com.pico.spatial.core.ecs.System

/**
 * Single ECS System per Spatial app: fixed-timestep accumulator (120Hz physics parity)
 * plus per-frame render/spring callback and frame-time telemetry.
 */
object SpatialTickHub {
    const val FIXED_DT: Float = 1f / 120f
    private const val MAX_SUBSTEPS = 4

    private val fixedListeners = mutableListOf<(Float) -> Unit>()
    private val frameListeners = mutableListOf<(Float) -> Unit>()

    private var accumulator = 0f
    var totalFrames: Long = 0L; private set
    var uptimeSec: Float = 0f; private set
    var avgFrameMs: Float = 0f; private set
    var maxFrameMs: Float = 0f; private set

    fun addFixedListener(listener: (Float) -> Unit) {
        if (listener !in fixedListeners) fixedListeners.add(listener)
    }

    fun removeFixedListener(listener: (Float) -> Unit) {
        fixedListeners.remove(listener)
    }

    fun addFrameListener(listener: (Float) -> Unit) {
        if (listener !in frameListeners) frameListeners.add(listener)
    }

    fun removeFrameListener(listener: (Float) -> Unit) {
        frameListeners.remove(listener)
    }

    fun clear() {
        fixedListeners.clear()
        frameListeners.clear()
        accumulator = 0f
        totalFrames = 0L
        uptimeSec = 0f
        avgFrameMs = 0f
        maxFrameMs = 0f
    }

    internal fun onSystemTick(rawDt: Float) {
        val dt = rawDt.coerceIn(0f, 0.05f)
        val dtMs = dt * 1000f
        totalFrames++
        uptimeSec += dt
        avgFrameMs = if (totalFrames == 1L) dtMs else avgFrameMs * 0.95f + dtMs * 0.05f
        if (dtMs > maxFrameMs) maxFrameMs = dtMs

        accumulator += dt
        var steps = 0
        while (accumulator >= FIXED_DT && steps < MAX_SUBSTEPS) {
            for (i in fixedListeners.indices) fixedListeners[i](FIXED_DT)
            accumulator -= FIXED_DT
            steps++
        }
        if (steps == MAX_SUBSTEPS) accumulator = 0f

        for (i in frameListeners.indices) frameListeners[i](dt)
    }
}

class SpatialTickSystem : System() {
    override fun update(context: SceneUpdateContext) {
        SpatialTickHub.onSystemTick(context.deltaTime)
        super.update(context)
    }
}
