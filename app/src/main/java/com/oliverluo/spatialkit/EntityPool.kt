package com.oliverluo.spatialkit

import com.pico.spatial.core.ecs.Entity

/**
 * Bounded pre-allocated 3D Entity pool (guards against PERF-K051 entity leaks in 30-min soak tests).
 */
class EntityPool(
    val name: String,
    val capacity: Int,
    parent: Entity,
    factory: (index: Int) -> Entity,
) {
    private val items: Array<Entity> = Array(capacity) { idx ->
        factory(idx).apply {
            enabled = false
            parent.addChild(this)
        }
    }
    private val inUse = BooleanArray(capacity)
    var activeCount: Int = 0
        private set
    var peakWatermark: Int = 0
        private set

    fun acquire(): Entity? {
        for (i in 0 until capacity) {
            if (!inUse[i]) {
                inUse[i] = true
                activeCount++
                if (activeCount > peakWatermark) peakWatermark = activeCount
                val entity = items[i]
                entity.enabled = true
                return entity
            }
        }
        return null
    }

    fun release(entity: Entity) {
        for (i in 0 until capacity) {
            if (items[i] === entity && inUse[i]) {
                inUse[i] = false
                activeCount--
                entity.enabled = false
                return
            }
        }
    }

    fun releaseAll() {
        for (i in 0 until capacity) {
            if (inUse[i]) {
                inUse[i] = false
                items[i].enabled = false
            }
        }
        activeCount = 0
    }

    fun forEachActive(block: (index: Int, entity: Entity) -> Unit) {
        for (i in 0 until capacity) {
            if (inUse[i]) block(i, items[i])
        }
    }

    fun get(index: Int): Entity = items[index]

    fun destroyAll() {
        for (i in 0 until capacity) {
            inUse[i] = false
            items[i].destroy(true)
        }
        activeCount = 0
    }
}
