package com.oliverluo.sunmao.platform

import android.content.Intent
import com.oliverluo.sunmao.graph.ApprenticeBlueprints

/**
 * Captures ADB / launcher intent extras cleanly across Activity create and new-intent
 * delivery so roadshow demos, specific blueprints, and QA flags work deterministically.
 *
 * Supported ADB extras:
 *   --es roadshow lean              Launch directly into the lean 3-card live joinery default showcase
 *   --es roadshow lean_folded       Launch the 3-card lean showcase and immediately fold into the 6-bar Lu Ban Lock
 *   --es roadshow luban             Launch directly into the 8-card Lu Ban Lock live DAG showcase
 *   --es roadshow luban_folded      Launch and immediately fold the 8-card DAG onto the walnut plinth
 *   --es roadshow luban_cycle       Launch the continuous <=20s hero loop (8 cards -> lock -> beam -> unfold)
 *   --es roadshow template_budget   Launch the 1-tap Budget Station living-room template
 *   --es roadshow template_pomodoro Launch the 1-tap Pomodoro Ambience living-room template
 *   --es blueprint 1..N             Open a specific Apprentice Blueprint (also accepts --ei blueprint)
 *   --ez unlock_all true            Unlock all cards in the Tool-Chest Drawer
 *   --ez clear_save true            Wipe persisted workbench state before launch (defaults to 3-card lean showcase)
 *   --es demo drawer|repel|fold|unfold|save_compound|cycle|pulse  Deterministic showcase trigger on startup
 *   --es sunmao_cmd export          Export current workshop as Markdown + JSON into app exports/
 */
data class LaunchCommand(
    val roadshow: String? = null,
    val blueprintIndex: Int? = null,
    val unlockAll: Boolean = false,
    val clearSave: Boolean = false,
    val demo: String? = null,
    val sunmaoCmd: String? = null,
    val hideHud: Boolean = false,
    val sequence: Long = 0L,
)

object LaunchCommandBus {
    @Volatile
    var hideHudFlag: Boolean = false
        private set

    @Volatile
    private var pendingCommand: LaunchCommand? = null

    @Volatile
    private var listener: ((LaunchCommand) -> Unit)? = null

    private var seq: Long = 0L

    fun onIntent(intent: Intent?) {
        if (intent == null) return
        val roadshow = intent.getStringExtra("roadshow")?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
        val bpRange = 1..ApprenticeBlueprints.blueprints.size
        val bpInt = intent.getIntExtra("blueprint", -1).takeIf { it in bpRange }
        val bpStr = intent.getStringExtra("blueprint")?.trim()?.toIntOrNull()?.takeIf { it in bpRange }
        val blueprint = bpInt ?: bpStr
        val unlockAll = intent.getBooleanExtra("unlock_all", false)
        val clearSave = intent.getBooleanExtra("clear_save", false)
        val demo = intent.getStringExtra("demo")?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
        val sunmaoCmd = intent.getStringExtra("sunmao_cmd")?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
        val hideHud = intent.getBooleanExtra("hide_hud", false)
        hideHudFlag = hideHud

        if (roadshow == null && blueprint == null && !unlockAll && !clearSave && demo == null && sunmaoCmd == null && !hideHud) {
            return
        }
        val cmd = LaunchCommand(
            roadshow = roadshow,
            blueprintIndex = blueprint,
            unlockAll = unlockAll,
            clearSave = clearSave,
            demo = demo,
            sunmaoCmd = sunmaoCmd,
            hideHud = hideHud,
            sequence = ++seq,
        )
        pendingCommand = cmd
        listener?.invoke(cmd)
    }

    fun registerAndConsume(callback: (LaunchCommand) -> Unit) {
        listener = callback
        val pending = pendingCommand
        if (pending != null) {
            pendingCommand = null
            callback(pending)
        }
    }

    fun unregister() {
        listener = null
    }
}
