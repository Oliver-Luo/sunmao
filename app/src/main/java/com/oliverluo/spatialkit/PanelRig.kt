package com.oliverluo.spatialkit

import androidx.compose.ui.unit.dp
import com.pico.spatial.core.container.SpatialViewContent
import com.pico.spatial.core.ecs.AccessibilityComponent
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.ui.foundation.content.AttachmentPanelStyle
import com.pico.spatial.ui.foundation.content.setAccessibilityActions
import com.pico.spatial.ui.platform.Material
import com.pico.spatial.ui.platform.MaterialHighlight
import kotlin.math.abs

/**
 * Manages a registered set of floating frosted-glass AttachmentPanels on a vertical BoardSpec plane,
 * routing human gestures, wrist roll, and pico-cli semantic accessibility actions through one path.
 */
class PanelRig(
    val board: BoardSpec = BoardSpec(),
    val enableGridSnap: Boolean = true,
    val enableMagneticEdgeSnap: Boolean = false,
    val enableAutoLayer: Boolean = true,
    val onPoseCommitted: ((PanelHandle) -> Unit)? = null,
    val onAdjacencyEvents: ((List<AdjacencyEvent>) -> Unit)? = null,
) {
    companion object {
        /**
         * Uses Material.None so each workbench panel renders its own rich charcoal-walnut lacquer
         * or tactile cotton-paper silhouette directly without an opaque milky gray system backdrop.
         */
        fun defaultGlassStyle(cornerRadiusDp: Int = 24) = AttachmentPanelStyle(
            backgroundMaterial = Material.None,
            cornerRadius = cornerRadiusDp.dp,
            highlight = MaterialHighlight.Automatic,
        )
    }

    class PanelHandle(
        val id: String,
        val entity: Entity,
        val width: Float,
        val height: Float,
        val movable: Boolean,
        val rotatable: Boolean,
        initialPose: PanelPose2D,
    ) {
        val spring = SpringPoseState(initialPose)
        var isGrabbed: Boolean = false
            internal set

        val targetPose: PanelPose2D get() = spring.target
        val currentPose: PanelPose2D
            get() = PanelPose2D(
                x = spring.currentX,
                y = spring.currentY,
                layer = spring.target.layer,
                rollDeg = spring.currentRollDeg,
            )

        fun toRect(useTarget: Boolean = true): PanelRect =
            PanelRect(id, if (useTarget) targetPose else currentPose, width, height)

        fun kickRecoil(dirX: Float, dirY: Float, meters: Float = 0.003f) {
            spring.kickRecoil(dirX, dirY, meters)
        }
    }

    private val panels = LinkedHashMap<String, PanelHandle>()
    private val adjacency = AdjacencyTracker(board)
    private var lastSynced = HashMap<String, Vec3>()

    fun allPanels(): List<PanelHandle> = panels.values.toList()
    fun get(id: String): PanelHandle? = panels[id]

    fun clear() {
        panels.clear()
        lastSynced.clear()
    }

    fun register(
        id: String,
        entity: Entity,
        width: Float,
        height: Float,
        initialPose: PanelPose2D,
        rootParent: Entity,
        content: SpatialViewContent,
        semanticId: String,
        label: String,
        movable: Boolean = true,
        rotatable: Boolean = true,
    ): PanelHandle {
        val clamped = board.clampPose(initialPose)
        val handle = PanelHandle(id, entity, width, height, movable, rotatable, clamped)
        panels[id] = handle

        entity.setName("Panel_$id")
        entity.components.set(AccessibilityComponent(label, formatPoseValue(clamped)))
        rootParent.addChild(entity)
        writeEntityTransform(handle, force = true)

        if (movable || rotatable) {
            content.setAccessibilityActions(entity, semanticId = semanticId) {
                if (movable) {
                    move { newWorldPos ->
                        val boardPt = board.worldToBoard2D(newWorldPos.x, newWorldPos.y)
                        setTargetPosition(id, boardPt.x, boardPt.y, snapNow = true)
                    }
                }
                if (rotatable) {
                    rotate { quat ->
                        val roll = ManipulatorMath.quatToRollDeg(quat.x, quat.y, quat.z, quat.w)
                        setTargetRoll(id, roll, snapNow = true)
                    }
                }
            }
        }
        return handle
    }

    fun beginGrab(id: String) {
        val h = panels[id] ?: return
        if (!h.movable && !h.rotatable) return
        h.isGrabbed = true
        h.spring.targetExtraZ = board.grabLiftZ
    }

    fun dragByMeters(id: String, dx: Float, dy: Float, wristRollDeltaDeg: Float = 0f) {
        val h = panels[id] ?: return
        if (!h.movable) return
        val filtered = ManipulatorMath.applyDeadzone(dx, dy, deadzoneMeters = 0.002f)
        val nextX = h.spring.target.x + filtered.x
        val nextY = h.spring.target.y + filtered.y
        val nextRoll = if (h.rotatable && abs(wristRollDeltaDeg) > 0.25f) {
            normalizeAngleDeg(h.spring.target.rollDeg + wristRollDeltaDeg)
        } else {
            h.spring.target.rollDeg
        }
        updateTargetPose(h, h.spring.target.copy(x = nextX, y = nextY, rollDeg = nextRoll), snapNow = false)
    }

    fun rotateByDeg(id: String, deltaDeg: Float, snapNow: Boolean = false) {
        val h = panels[id] ?: return
        if (!h.rotatable) return
        setTargetRoll(id, h.spring.target.rollDeg + deltaDeg, snapNow = snapNow)
    }

    fun setTargetPosition(id: String, x: Float, y: Float, snapNow: Boolean = true) {
        val h = panels[id] ?: return
        if (!h.movable) return
        updateTargetPose(h, h.spring.target.copy(x = x, y = y), snapNow = snapNow)
    }

    fun setTargetRoll(id: String, rollDeg: Float, snapNow: Boolean = true) {
        val h = panels[id] ?: return
        if (!h.rotatable) return
        val finalRoll = if (snapNow) ManipulatorMath.snapRollDeg(rollDeg) else normalizeAngleDeg(rollDeg)
        updateTargetPose(h, h.spring.target.copy(rollDeg = finalRoll), snapNow = snapNow)
    }

    fun setTargetPoseImmediate(id: String, pose: PanelPose2D) {
        val h = panels[id] ?: return
        val clamped = board.clampPose(pose)
        h.spring.snapImmediate(clamped, extraZ = 0f)
        h.isGrabbed = false
        writeEntityTransform(h, force = true)
        evaluateAdjacency()
    }

    fun endGrab(id: String) {
        val h = panels[id] ?: return
        h.isGrabbed = false
        h.spring.targetExtraZ = 0f
        updateTargetPose(h, h.spring.target, snapNow = true)
    }

    fun executeAction(action: ProbeAction) {
        when (action) {
            is ProbeAction.MoveTo -> setTargetPosition(action.panelId, action.x, action.y, snapNow = true)
            is ProbeAction.MoveBy -> {
                val cur = panels[action.panelId]?.targetPose ?: return
                setTargetPosition(action.panelId, cur.x + action.dx, cur.y + action.dy, snapNow = true)
            }
            is ProbeAction.RotateTo -> setTargetRoll(action.panelId, action.rollDeg, snapNow = true)
            is ProbeAction.RotateBy -> rotateByDeg(action.panelId, action.deltaDeg, snapNow = true)
            is ProbeAction.Release -> endGrab(action.panelId)
            is ProbeAction.Custom -> Unit
        }
    }

    fun stepSprings(dt: Float) {
        for (h in panels.values) {
            val changed = h.spring.step(dt)
            if (changed) {
                writeEntityTransform(h, force = false)
            }
        }
    }

    private fun updateTargetPose(h: PanelHandle, rawPose: PanelPose2D, snapNow: Boolean) {
        var pose = board.clampPose(rawPose)
        val others = panels.values.filter { it.id != h.id }.map { it.toRect(useTarget = true) }

        if (snapNow) {
            if (enableMagneticEdgeSnap) {
                val mag = ManipulatorMath.computeMagneticSnapPose(
                    PanelRect(h.id, pose, h.width, h.height),
                    others,
                    board,
                )
                if (mag != null) {
                    pose = mag.first
                } else if (enableGridSnap) {
                    pose = pose.copy(
                        x = ManipulatorMath.snapToGrid(pose.x, board.gridStep),
                        y = ManipulatorMath.snapToGrid(pose.y, board.gridStep),
                    )
                }
            } else if (enableGridSnap) {
                pose = pose.copy(
                    x = ManipulatorMath.snapToGrid(pose.x, board.gridStep),
                    y = ManipulatorMath.snapToGrid(pose.y, board.gridStep),
                )
            }
            if (h.rotatable) {
                pose = pose.copy(rollDeg = ManipulatorMath.snapRollDeg(pose.rollDeg))
            }
        }

        if (enableAutoLayer) {
            val autoLayer = ManipulatorMath.resolveAutoLayer(
                PanelRect(h.id, pose, h.width, h.height),
                others,
                board,
            )
            pose = pose.copy(layer = autoLayer)
        }

        h.spring.target = board.clampPose(pose)
        h.entity.components.get<AccessibilityComponent>()?.value = formatPoseValue(h.spring.target)
        if (snapNow) {
            onPoseCommitted?.invoke(h)
            evaluateAdjacency()
        }
    }

    private fun evaluateAdjacency() {
        val cb = onAdjacencyEvents ?: return
        val events = adjacency.evaluate(panels.values.map { it.toRect(useTarget = true) })
        if (events.isNotEmpty()) cb(events)
    }

    private fun writeEntityTransform(h: PanelHandle, force: Boolean) {
        val world = board.boardToWorld(
            x = h.spring.currentX + h.spring.recoilX,
            y = h.spring.currentY + h.spring.recoilY,
            layer = h.spring.target.layer,
            grabLift = false,
            extraZ = h.spring.currentZ,
        )
        val prev = lastSynced[h.id]
        if (!force && prev != null &&
            abs(prev.x - world.x) < 1e-4f &&
            abs(prev.y - world.y) < 1e-4f &&
            abs(prev.z - world.z) < 1e-4f
        ) {
            // Still update roll if rotating
            h.entity.components.get<TransformComponent>()?.eulerAngles =
                EulerAngles(0f, 0f, h.spring.currentRollDeg)
            return
        }
        lastSynced[h.id] = world
        h.entity.components.get<TransformComponent>()?.apply {
            position = Vector3(world.x, world.y, world.z)
            eulerAngles = EulerAngles(0f, 0f, h.spring.currentRollDeg)
        }
    }

    private fun formatPoseValue(p: PanelPose2D): String =
        "x=%.2f y=%.2f L%d roll=%.0f".format(p.x, p.y, p.layer, p.rollDeg)
}
