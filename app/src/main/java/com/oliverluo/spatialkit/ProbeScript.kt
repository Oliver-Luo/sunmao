package com.oliverluo.spatialkit

/**
 * Deterministic input actions that can be driven identically by human gestures,
 * pico-cli semantic accessibility actions, and scripted soak-test / solution replay.
 */
sealed interface ProbeAction {
    data class MoveTo(val panelId: String, val x: Float, val y: Float) : ProbeAction
    data class MoveBy(val panelId: String, val dx: Float, val dy: Float) : ProbeAction
    data class RotateTo(val panelId: String, val rollDeg: Float) : ProbeAction
    data class RotateBy(val panelId: String, val deltaDeg: Float) : ProbeAction
    data class Release(val panelId: String) : ProbeAction
    data class Custom(val name: String, val payload: String = "") : ProbeAction
}

class ProbeScriptRunner(private val actions: List<Pair<Float, ProbeAction>>) {
    private var cursor = 0
    private var elapsed = 0f

    val isFinished: Boolean get() = cursor >= actions.size

    fun reset() {
        cursor = 0
        elapsed = 0f
    }

    fun advance(dt: Float, executor: (ProbeAction) -> Unit) {
        elapsed += dt
        while (cursor < actions.size && elapsed >= actions[cursor].first) {
            executor(actions[cursor].second)
            cursor++
        }
    }
}
