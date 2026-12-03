package com.oliverluo.sunmao.platform

import com.oliverluo.sunmao.graph.PersistedWorkbenchState
import com.oliverluo.sunmao.graph.SunMaoStateCodec
import java.io.File

/**
 * Atomic on-device JSON persistence for DAG topology, editable source values,
 * room widget poses, Lu Ban Lock state, and unlocked Apprentice Blueprints.
 */
class SunMaoStateStore(
    private val directory: File?,
) {
    private val stateFile: File? get() = directory?.let { File(it, "sunmao_workbench_v2.json") }
    private val tempFile: File? get() = directory?.let { File(it, "sunmao_workbench_v2.json.tmp") }

    fun load(): PersistedWorkbenchState? {
        val file = stateFile ?: return null
        if (!file.exists()) return null
        return runCatching {
            SunMaoStateCodec.decode(file.readText(Charsets.UTF_8))
        }.getOrNull()
    }

    fun save(state: PersistedWorkbenchState): Boolean {
        val target = stateFile ?: return false
        val tmp = tempFile ?: return false
        return runCatching {
            target.parentFile?.mkdirs()
            val encoded = SunMaoStateCodec.encode(state)
            tmp.writeText(encoded, Charsets.UTF_8)
            if (!tmp.renameTo(target)) {
                target.writeText(encoded, Charsets.UTF_8)
                tmp.delete()
            }
            true
        }.getOrDefault(false)
    }

    fun clear() {
        runCatching { stateFile?.delete() }
        runCatching { tempFile?.delete() }
    }
}
