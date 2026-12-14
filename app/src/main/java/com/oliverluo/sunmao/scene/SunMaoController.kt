package com.oliverluo.sunmao.scene

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import com.oliverluo.spatialkit.BoardSpec
import com.oliverluo.spatialkit.PanelPose2D
import com.oliverluo.spatialkit.PanelRect
import com.oliverluo.spatialkit.PanelRig
import com.oliverluo.spatialkit.SpatialProbe
import com.oliverluo.spatialkit.SpatialTickHub
import com.oliverluo.sunmao.audio.SunMaoAudio
import com.oliverluo.sunmao.graph.ApprenticeBlueprint
import com.oliverluo.sunmao.graph.ApprenticeBlueprints
import com.oliverluo.sunmao.graph.CardCatalog
import com.oliverluo.sunmao.graph.CardDefinition
import com.oliverluo.sunmao.graph.ConnectionResult
import com.oliverluo.sunmao.graph.DataValue
import com.oliverluo.sunmao.graph.DataflowGraph
import com.oliverluo.sunmao.graph.EditableTableRow
import com.oliverluo.sunmao.graph.ExportResult
import com.oliverluo.sunmao.graph.GhostTargetSpec
import com.oliverluo.sunmao.graph.LuBanCyclePhase
import com.oliverluo.sunmao.graph.LuBanCycleSchedule
import com.oliverluo.sunmao.graph.PersistedWorkbenchState
import com.oliverluo.sunmao.graph.PortType
import com.oliverluo.sunmao.graph.SavedCardPose
import com.oliverluo.sunmao.graph.SavedCompoundCardSpec
import com.oliverluo.sunmao.graph.SavedWidgetPose
import com.oliverluo.sunmao.graph.SunMaoExporter
import com.oliverluo.sunmao.graph.SunMaoStateCodec
import com.oliverluo.sunmao.platform.LaunchCommand
import com.oliverluo.sunmao.platform.LaunchCommandBus
import com.oliverluo.sunmao.platform.SpatialApplication
import com.oliverluo.sunmao.platform.SunMaoStateStore
import com.pico.spatial.core.container.SpatialViewContent
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Vector3
import java.io.File
import kotlin.math.abs

data class CardSlotUiState(
    val slotIndex: Int,
    val instanceId: String,
    val definitionId: String,
    val title: String,
    val inputPorts: List<PortType>,
    val inputPortLabels: List<String>,
    val outputType: PortType?,
    val paramLabel: String?,
    val paramValue: Double,
    val secondaryParam: Double,
    val editableRows: List<EditableTableRow>,
    val clockSeconds: Double,
    val output: DataValue,
    val isStale: Boolean,
    val isRepelled: Boolean,
    val isCompound: Boolean = false,
    val revision: Long,
    val causalPulseToken: Long = 0L,
    val causalPulseDelayMs: Int = 0,
    val lastEditedRowIndex: Int = -1,
)

data class GhostBlueprintUiState(
    val visible: Boolean = false,
    val targetDefId: String = "",
    val targetTitle: String = "",
    val tenonType: PortType = PortType.NUMBER,
    val hintZh: String = "",
    val blueprintIndex: Int = 1,
)

data class ToolChestDrawerUiState(
    val visible: Boolean = false,
    val unlockedCardIds: Set<String> = ApprenticeBlueprints.starterUnlockedCardIds,
    val unlockAllMode: Boolean = false,
    val activeBlueprintIndex: Int = 1,
    val completedBlueprints: Set<Int> = emptySet(),
    val savedCompoundCards: List<SavedCompoundCardSpec> = emptyList(),
)

data class PlinthNameplateUiState(
    val visible: Boolean = false,
    val title: String = "八卡运转中",
    val subtitle: String = "实时驱动壁画",
    val isActiveRunning: Boolean = true,
    val pulseOn: Boolean = true,
)

data class WallPosterWidgetUiState(
    val visible: Boolean = false,
    val image: DataValue.ImageVal? = null,
    val title: String = "翡翠万花 · 01",
    val subtitle: String = "SUNMAO · 实时联动",
    val drivenByLuBanLock: Boolean = false,
)

data class DeskGaugeWidgetUiState(
    val visible: Boolean = false,
    val value: Double = 0.0,
    val unit: String = "",
    val label: String = "数值表盘",
    val minHint: Double = 0.0,
    val maxHint: Double = 100.0,
)

data class ReceiptWidgetUiState(
    val visible: Boolean = false,
    val headline: String = "实付 ¥0",
    val items: List<Pair<String, String>> = emptyList(),
    val droppedCount: Int = 0,
)

data class WoodChimeWidgetUiState(
    val visible: Boolean = false,
    val noteName: String = "C5",
    val freqHz: Double = 523.0,
    val activeBarIndex: Int = 0,
    val pulseCounter: Long = 0L,
)

data class DockUiState(
    val activeBlueprintIndex: Int = 1,
    val activeBlueprintTitle: String = "三卡精简首屏",
    val completedCount: Int = 0,
    val drawerOpen: Boolean = false,
    val unlockAllMode: Boolean = false,
    val isEightCardDagActive: Boolean = false,
    val isLuBanCollapsed: Boolean = false,
    val isLuBanCycleRunning: Boolean = false,
    val activeCardCount: Int = 0,
    val activeEdgeCount: Int = 0,
    val statusZh: String = "三卡榫卯已接通 · 轻点卡面换纹样，或点「折叠鲁班锁」收榫",
    val evalMs: Double = 0.0,
)

/**
 * Central spatial workbench controller for P4 SunMao v2.0.
 * Coordinates the pure-Kotlin Typed DAG, 18-card library, 12 Apprentice Blueprints,
 * Tool-Chest Drawer, 4 lasting Room Widgets, palm-sized 3D Lu Ban Lock collapse,
 * marimba acoustic engine, and atomic JSON state persistence.
 */
class SunMaoController {
    val board = BoardSpec(
        centerY = 1.50f,
        baseZ = -1.20f,
        layerSpacing = 0.04f,
        grabLiftZ = 0.02f,
        gridStep = 0.04f,
        halfWidth = 0.96f,
        minY = -0.34f,
        maxY = 0.48f,
        maxLayer = 2,
    )

    val graph = DataflowGraph()
    val audio = SunMaoAudio()
    val scene3d = SunMao3DScene(board)

    private val stateStore = SunMaoStateStore(
        directory = if (SpatialApplication.hasContext()) SpatialApplication.appContext.filesDir else null,
    )

    // Fine-grained per-slot Compose states (zero per-frame recomposition storms)
    val slotStates: Array<MutableState<CardSlotUiState?>> =
        Array(MAX_CARD_SLOTS) { mutableStateOf(null) }
    val dockState: MutableState<DockUiState> = mutableStateOf(DockUiState())
    val drawerState: MutableState<ToolChestDrawerUiState> = mutableStateOf(ToolChestDrawerUiState())
    val ghostState: MutableState<GhostBlueprintUiState> = mutableStateOf(GhostBlueprintUiState())
    val wallPosterState: MutableState<WallPosterWidgetUiState> = mutableStateOf(WallPosterWidgetUiState())
    val deskGaugeState: MutableState<DeskGaugeWidgetUiState> = mutableStateOf(DeskGaugeWidgetUiState())
    val receiptWidgetState: MutableState<ReceiptWidgetUiState> = mutableStateOf(ReceiptWidgetUiState())
    val woodChimeState: MutableState<WoodChimeWidgetUiState> = mutableStateOf(WoodChimeWidgetUiState())
    val plinthNameplateState: MutableState<PlinthNameplateUiState> = mutableStateOf(PlinthNameplateUiState())

    private var rootEntity: Entity? = null
    private var viewContent: SpatialViewContent? = null
    private val slotEntities = ArrayList<Entity>(MAX_CARD_SLOTS)
    private var drawerEntity: Entity? = null
    private var ghostEntity: Entity? = null
    private var wallPosterEntity: Entity? = null
    private var deskGaugeEntity: Entity? = null
    private var receiptWidgetEntity: Entity? = null
    private var woodChimeEntity: Entity? = null
    private var plinthNameplateEntity: Entity? = null

    private val slotToCardId = arrayOfNulls<String>(MAX_CARD_SLOTS)
    private val cardIdToSlot = LinkedHashMap<String, Int>()
    private val savedCardPoses = HashMap<String, PanelPose2D>()

    // Per-slot visual override & causal wave arrays (zero allocations per frame)
    private val currentScale = FloatArray(MAX_CARD_SLOTS) { 1f }
    private val currentExtraZ = FloatArray(MAX_CARD_SLOTS) { 0f }
    private val currentExtraY = FloatArray(MAX_CARD_SLOTS) { 0f }
    private val hiddenSlotMask = BooleanArray(MAX_CARD_SLOTS)
    private val slotFoldLocalT = FloatArray(MAX_CARD_SLOTS)
    private val slotHasWorldOverride = BooleanArray(MAX_CARD_SLOTS)
    private val slotWorldX = FloatArray(MAX_CARD_SLOTS)
    private val slotWorldY = FloatArray(MAX_CARD_SLOTS)
    private val slotWorldZ = FloatArray(MAX_CARD_SLOTS)
    private val slotCausalToken = LongArray(MAX_CARD_SLOTS)
    private val slotCausalDelayMs = IntArray(MAX_CARD_SLOTS)
    private val slotEditedRowIdx = IntArray(MAX_CARD_SLOTS) { -1 }
    private var causalWaveSeq: Long = 0L

    // Default non-overlapping Room Widget poses (verified clear of all cards & dock across eye heights 1.45–1.70m)
    private val widgetPoses = LinkedHashMap<String, SavedWidgetPose>(DEFAULT_WIDGET_POSES)

    // Apprentice Blueprint, Tool-Chest progression & 1-level reusable Lu Ban compound blocks
    private var activeBlueprintIndex: Int = 1
    private val completedBlueprints = LinkedHashSet<Int>()
    private val unlockedCardIds = LinkedHashSet<String>(ApprenticeBlueprints.starterUnlockedCardIds)
    private val savedCompoundCards = ArrayList<SavedCompoundCardSpec>()
    private var compoundCounter: Int = 0
    private var unlockAllMode: Boolean = false
    private var drawerOpen: Boolean = false
    private var freeWorkbenchMode: Boolean = false
    private var activeTemplateId: String? = null
    private var pomodoroCompletionChimed: Boolean = false

    // Lu Ban Lock smooth knock-by-knock animation & carved walnut plinth state
    private var luBanFoldProgress: Float = 0f
    private var luBanFoldTarget: Float = 0f
    private var luBanMemberIds: List<String> = emptyList()
    private var luBanKnocksPlayed: Int = 0
    private var luBanShelfWorldPos: Vector3 = Vector3(LUBAN_PLINTH_WORLD_X, LUBAN_HERO_WORLD_Y, LUBAN_PLINTH_WORLD_Z)

    // Continuous <=20s luban_cycle showcase loop state (zero per-frame allocations)
    private var luBanCycleActive: Boolean = false
    private var luBanCycleElapsedSec: Float = 0f
    private var lastLuBanCyclePhase: LuBanCyclePhase? = null
    private var nameplatePulseToggle: Boolean = true

    // Live clock/timer tick accumulator (runs at 2Hz for organic marimba + live wall poster)
    private var liveTickAccum: Float = 0f
    private var chimePulseCounter: Long = 0L
    private var lastChimeValue: Double = Double.NaN
    private var lastChimeNoteIndex: Int = -1
    private var lastMovedSlotId: String? = null
    private var isInternalPoseUpdate: Boolean = false
    private var revisionCounter: Long = 0L
    private val repelledSlots = HashMap<Int, Float>()

    val rig: PanelRig = PanelRig(
        board = board,
        enableGridSnap = true,
        enableMagneticEdgeSnap = true,
        enableAutoLayer = true,
        onPoseCommitted = { handle ->
            if (!isInternalPoseUpdate) {
                lastMovedSlotId = handle.id
                reconcileSpatialConnections(movedSlotId = handle.id)
                persistWorkbenchState()
            }
        },
        onAdjacencyEvents = { events ->
            if (!isInternalPoseUpdate && events.isNotEmpty()) {
                reconcileSpatialConnections(movedSlotId = lastMovedSlotId)
            }
        },
    )

    private val frameListener: (Float) -> Unit = { dt ->
        rig.stepSprings(dt)
        stepLuBanCycle(dt)
        stepLuBanLockAnimation(dt)
        stepLiveClockAndTimers(dt)

        val wallPose = widgetPoses[WIDGET_POSTER]
        val wallPos = if (wallPose != null && wallPose.visible) {
            Vector3(wallPose.x, wallPose.y, wallPose.z)
        } else {
            null
        }
        val lockVisible = luBanFoldProgress > 0.02f
        val showPlinth = lockVisible || luBanCycleActive || graph.luBanLock?.isCollapsed == true
        scene3d.tick(
            dt = dt,
            edges = graph.edges,
            cardIdToSlot = cardIdToSlot,
            hiddenSlotMask = hiddenSlotMask,
            slotScales = currentScale,
            slotExtraZ = currentExtraZ,
            slotExtraY = currentExtraY,
            slotFoldLocalT = slotFoldLocalT,
            slotHasWorldOverride = slotHasWorldOverride,
            slotWorldX = slotWorldX,
            slotWorldY = slotWorldY,
            slotWorldZ = slotWorldZ,
            rig = rig,
            luBanVisible = lockVisible,
            plinthVisible = showPlinth,
            luBanFoldProgress = luBanFoldProgress,
            luBanWorldPos = luBanShelfWorldPos,
            wallPosterWorldPos = wallPos,
        )

        if (repelledSlots.isNotEmpty()) {
            val expired = mutableListOf<Int>()
            val iter = repelledSlots.entries.iterator()
            while (iter.hasNext()) {
                val entry = iter.next()
                val next = entry.value - dt
                if (next <= 0f) {
                    expired.add(entry.key)
                    iter.remove()
                } else {
                    entry.setValue(next)
                }
            }
            for (slotIdx in expired) {
                refreshSlotUi(slotIdx)
            }
        }
    }

    fun attachScene(
        root: Entity,
        content: SpatialViewContent,
        panels: List<Entity>,
        drawer: Entity?,
        ghost: Entity?,
        wallPoster: Entity?,
        deskGauge: Entity?,
        receiptWidget: Entity?,
        woodChime: Entity?,
        plinthNameplate: Entity? = null,
    ) {
        rootEntity = root
        viewContent = content
        drawerEntity = drawer
        ghostEntity = ghost
        wallPosterEntity = wallPoster
        deskGaugeEntity = deskGauge
        receiptWidgetEntity = receiptWidget
        woodChimeEntity = woodChime
        plinthNameplateEntity = plinthNameplate

        slotEntities.clear()
        slotEntities.addAll(panels.take(MAX_CARD_SLOTS))
        for (entity in slotEntities) entity.enabled = false

        drawerEntity?.enabled = false
        ghostEntity?.enabled = false
        wallPosterEntity?.enabled = false
        deskGaugeEntity?.enabled = false
        receiptWidgetEntity?.enabled = false
        woodChimeEntity?.enabled = false
        plinthNameplateEntity?.enabled = false

        scene3d.attachToScene(root, slotEntities)
        audio.warmup()
        SpatialTickHub.addFrameListener(frameListener)

        var handledLaunchCmd = false
        LaunchCommandBus.registerAndConsume { cmd ->
            handledLaunchCmd = true
            applyLaunchCommand(cmd)
        }

        if (!handledLaunchCmd) {
            val restored = stateStore.load()
            if (restored != null && restored.nodes.isNotEmpty()) {
                restorePersistedWorkbench(restored)
            } else {
                loadLeanShowcase(autoFold = false)
            }
        }
    }

    fun detachScene() {
        LaunchCommandBus.unregister()
        persistWorkbenchState()
        SpatialTickHub.removeFrameListener(frameListener)
        rig.clear()
        scene3d.dispose()
        audio.release()
        rootEntity = null
        viewContent = null
        slotEntities.clear()
    }

    private fun applyLaunchCommand(cmd: LaunchCommand) {
        if (cmd.clearSave) {
            stateStore.clear()
            completedBlueprints.clear()
            savedCompoundCards.clear()
            compoundCounter = 0
            unlockedCardIds.clear()
            unlockedCardIds.addAll(ApprenticeBlueprints.starterUnlockedCardIds)
            unlockAllMode = false
        }
        if (cmd.unlockAll) {
            unlockAllMode = true
            unlockedCardIds.addAll(CardCatalog.allDefinitions.map { it.id })
        }
        val hasSceneNavigation = cmd.roadshow != null || cmd.blueprintIndex != null || cmd.clearSave
        if (hasSceneNavigation || graph.nodes.isEmpty()) {
            when {
                cmd.roadshow == "lean" || cmd.roadshow == ApprenticeBlueprints.TEMPLATE_LEAN_SHOWCASE_ID ->
                    loadLeanShowcase(autoFold = false)
                cmd.roadshow == "lean_folded" ->
                    loadLeanShowcase(autoFold = true)
                cmd.roadshow == "luban" -> loadLuBanRoadshow(autoFold = false)
                cmd.roadshow == "luban_folded" -> loadLuBanRoadshow(autoFold = true)
                cmd.roadshow == "luban_cycle" -> startLuBanCycle()
                cmd.roadshow == ApprenticeBlueprints.TEMPLATE_BUDGET_ID ->
                    loadLivingRoomTemplate(ApprenticeBlueprints.TEMPLATE_BUDGET_ID)
                cmd.roadshow == ApprenticeBlueprints.TEMPLATE_POMODORO_ID ->
                    loadLivingRoomTemplate(ApprenticeBlueprints.TEMPLATE_POMODORO_ID)
                cmd.blueprintIndex != null -> loadBlueprint(cmd.blueprintIndex, persist = true)
                else -> {
                    val restored = if (!cmd.clearSave) stateStore.load() else null
                    if (restored != null && restored.nodes.isNotEmpty()) {
                        restorePersistedWorkbench(restored)
                    } else {
                        loadLeanShowcase(autoFold = false)
                    }
                }
            }
        } else if (cmd.unlockAll) {
            refreshDockAndDrawerUi()
        }
        when (cmd.demo) {
            "drawer" -> setDrawerOpen(true)
            "fold" -> if (luBanFoldTarget < 0.5f) toggleLuBanLock()
            "unfold" -> if (luBanFoldTarget >= 0.5f) toggleLuBanLock()
            "repel" -> triggerRepulsionDemo()
            "save_compound" -> {
                if (luBanFoldTarget < 0.5f) toggleLuBanLock()
                saveCurrentLuBanAsCompoundBlock()
            }
            "cycle" -> startLuBanCycle()
            "pulse" -> triggerCausalPulseDemo()
        }
        when (cmd.sunmaoCmd) {
            "export" -> exportWorkshop()
        }
    }

    private fun restorePersistedWorkbench(state: PersistedWorkbenchState) {
        stopLuBanCycle(silent = true)
        activeTemplateId = null
        activeBlueprintIndex = state.activeBlueprintIndex.coerceIn(1, ApprenticeBlueprints.blueprints.size)
        completedBlueprints.clear()
        completedBlueprints.addAll(state.completedBlueprints)
        unlockedCardIds.clear()
        unlockedCardIds.addAll(ApprenticeBlueprints.starterUnlockedCardIds)
        unlockedCardIds.addAll(state.unlockedCardIds)
        savedCompoundCards.clear()
        savedCompoundCards.addAll(state.savedCompoundCards)
        compoundCounter = savedCompoundCards.size
        unlockAllMode = state.unlockAllMode

        for ((id, pose) in state.widgetPoses) {
            if (widgetPoses.containsKey(id)) {
                widgetPoses[id] = pose
            }
        }

        clearSlotMappings()
        savedCardPoses.clear()
        SunMaoStateCodec.restoreIntoGraph(state, graph)
        activeTemplateId = SunMaoExporter.resolveActiveTemplateId(graph, explicitTemplateId = null)
        freeWorkbenchMode = activeTemplateId != null ||
            (graph.nodes.containsKey("lb_clock") && graph.nodes.containsKey("lb_blend"))
        for ((id, savedPose) in state.cardPoses) {
            savedCardPoses[id] = PanelPose2D(savedPose.x, savedPose.y, savedPose.layer, savedPose.rollDeg)
        }

        isInternalPoseUpdate = true
        try {
            for (node in graph.nodes.values) {
                if (isWallWidgetOnlyNode(node.definition.id)) continue
                val slotIdx = allocateSlot(node.instanceId) ?: break
                hiddenSlotMask[slotIdx] = false
                currentScale[slotIdx] = 1f
                currentExtraZ[slotIdx] = 0f
                currentExtraY[slotIdx] = 0f
            }
            rebuildRigRegistrations()

            val lock = graph.luBanLock
            if (lock != null && lock.isCollapsed) {
                luBanMemberIds = lock.memberNodeIds
                luBanShelfWorldPos = Vector3(LUBAN_PLINTH_WORLD_X, LUBAN_HERO_WORLD_Y, LUBAN_PLINTH_WORLD_Z)
                luBanFoldProgress = 1f
                luBanFoldTarget = 1f
                luBanKnocksPlayed = luBanMemberIds.size
                applyLuBanFoldVisuals(1f)
            } else {
                luBanMemberIds = emptyList()
                luBanFoldProgress = 0f
                luBanFoldTarget = 0f
                luBanKnocksPlayed = 0
            }

            val evalMs = graph.evaluateIncremental()
            val hash = SunMaoStateCodec.computeFullStateHash(state, graph)
            refreshAllUi(statusZh = "已恢复上次工坊布局 (${formatMs(evalMs)})")
            SpatialProbe.emit(
                app = "sunmao",
                event = "STATE_RESTORED",
                fields = mapOf(
                    "nodes" to graph.nodes.size,
                    "edges" to graph.edges.size,
                    "compoundBlocks" to savedCompoundCards.size,
                    "blueprint" to activeBlueprintIndex,
                    "hash" to hash.take(16),
                ),
            )
        } finally {
            isInternalPoseUpdate = false
        }
    }

    /** Loads one of the progressive Apprentice Blueprints with its semi-transparent ghost outline. */
    fun loadBlueprint(index: Int, persist: Boolean = true) {
        stopLuBanCycle(silent = true)
        activeTemplateId = null
        val bp = ApprenticeBlueprints.byIndex(index)
        activeBlueprintIndex = bp.index
        freeWorkbenchMode = false
        resetLuBanVisualsImmediate()
        clearSlotMappings()
        savedCardPoses.clear()
        repelledSlots.clear()
        setDrawerOpen(false)

        graph.clear()

        isInternalPoseUpdate = true
        try {
            for (spec in bp.starterCards) {
                val def = CardCatalog.byId(spec.definitionId) ?: continue
                val node = graph.addCard(
                    definition = def,
                    instanceId = spec.instanceId,
                    initialParam = spec.initialParam,
                    secondaryParam = spec.secondaryParam,
                )
                savedCardPoses[node.instanceId] = PanelPose2D(spec.boardX, spec.boardY, 0, 0f)
                if (!isWallWidgetOnlyNode(def.id)) {
                    val slotIdx = allocateSlot(node.instanceId) ?: break
                    hiddenSlotMask[slotIdx] = false
                    currentScale[slotIdx] = 1f
                }
            }
            rebuildRigRegistrations()
            for (edge in bp.starterEdges) {
                graph.connect(edge.fromId, edge.toId, edge.toInputSlot)
            }
            val evalMs = graph.evaluateIncremental()

            updateGhostOutlineEntity(bp, completed = false)
            refreshAllUi(statusZh = "${bp.titleZh} · ${bp.hintZh}")
            audio.playMortiseSnap(CardCatalog.byId(bp.taughtCardId)?.primaryTenonGroup ?: PortType.NUMBER)

            SpatialProbe.emit(
                app = "sunmao",
                event = "BLUEPRINT_LOADED",
                fields = mapOf(
                    "index" to bp.index,
                    "id" to bp.id,
                    "taughtCard" to bp.taughtCardId,
                    "evalMs" to round2(evalMs),
                ),
            )
            if (persist) persistWorkbenchState()
        } finally {
            isInternalPoseUpdate = false
        }
    }

    fun nextBlueprint() {
        val next = if (activeBlueprintIndex >= ApprenticeBlueprints.blueprints.size) 1 else activeBlueprintIndex + 1
        loadBlueprint(next, persist = true)
    }

    /**
     * Completes the active Apprentice Blueprint by spawning & snapping the exact ghost card
     * cleanly into the ghost outline (triggered by tapping the Ghost Outline or QA action).
     */
    fun seatGhostBlueprintCard() {
        val bp = ApprenticeBlueprints.byIndex(activeBlueprintIndex)
        val ghost = bp.ghost
        val def = CardCatalog.byId(ghost.definitionId) ?: return
        if (graph.nodes.containsKey(ghost.instanceId)) {
            // Already spawned — ensure required edges are snapped
            for (req in ghost.requiredEdges) {
                graph.connect(req.fromId, req.toId, req.toInputSlot)
            }
            val evalMs = graph.evaluateIncremental()
            checkAndCelebrateBlueprintCompletion(evalMs)
            refreshAllUi()
            persistWorkbenchState()
            return
        }

        snapshotCurrentRigPoses()
        val node = graph.addCard(def, instanceId = ghost.instanceId)
        savedCardPoses[node.instanceId] = PanelPose2D(ghost.boardX, ghost.boardY, 0, 0f)
        if (!isWallWidgetOnlyNode(def.id)) {
            val slotIdx = allocateSlot(node.instanceId)
            if (slotIdx != null) {
                hiddenSlotMask[slotIdx] = false
                currentScale[slotIdx] = 1f
            }
        }

        isInternalPoseUpdate = true
        try {
            rebuildRigRegistrations()
            for (req in ghost.requiredEdges) {
                graph.connect(req.fromId, req.toId, req.toInputSlot)
            }
            val evalMs = graph.evaluateIncremental()
            dispatchCausalWave(graph.lastEvaluatedNodeIds)
            cardIdToSlot[node.instanceId]?.let { s ->
                rig.get(SunMao3DScene.slotId(s))?.kickRecoil(1f, 0f, meters = 0.004f)
            }
            val sparkWorld = board.boardToWorld(ghost.boardX - CARD_WIDTH_M * 0.5f, ghost.boardY, layer = 0, extraZ = 0.015f)
            scene3d.triggerSnapSparkBurst(Vector3(sparkWorld.x, sparkWorld.y, sparkWorld.z), def.primaryTenonGroup)
            audio.playMortiseSnap(def.primaryTenonGroup)
            checkAndCelebrateBlueprintCompletion(evalMs)
            refreshAllUi()
            persistWorkbenchState()
        } finally {
            isInternalPoseUpdate = false
        }
    }

    /**
     * Default lean first-screen live joinery showcase:
     * 3 crisp walnut+brass cards in a centered row (Clock -> Noise -> Kaleidoscope) with
     * unmistakable 3D mortise-and-tenon joinery (Cyan Round + Amethyst Diamond) and live causal
     * beads flowing into the floating Wall Poster — ready for one-tap Lu Ban Lock folding!
     */
    fun loadLeanShowcase(autoFold: Boolean = false) {
        stopLuBanCycle(silent = true)
        activeTemplateId = ApprenticeBlueprints.TEMPLATE_LEAN_SHOWCASE_ID
        freeWorkbenchMode = true
        unlockAllMode = true
        unlockedCardIds.addAll(CardCatalog.allDefinitions.map { it.id })
        resetLuBanVisualsImmediate()
        clearSlotMappings()
        savedCardPoses.clear()
        repelledSlots.clear()
        setDrawerOpen(false)
        ghostEntity?.enabled = false
        ghostState.value = GhostBlueprintUiState(visible = false)

        graph.clear()

        isInternalPoseUpdate = true
        try {
            for (spec in ApprenticeBlueprints.leanShowcaseCards) {
                val def = CardCatalog.byId(spec.definitionId) ?: continue
                val node = graph.addCard(
                    definition = def,
                    instanceId = spec.instanceId,
                    initialParam = spec.initialParam,
                    secondaryParam = spec.secondaryParam,
                )
                savedCardPoses[node.instanceId] = PanelPose2D(spec.boardX, spec.boardY, 0, 0f)
                if (!isWallWidgetOnlyNode(def.id)) {
                    val slotIdx = allocateSlot(node.instanceId) ?: break
                    hiddenSlotMask[slotIdx] = false
                    currentScale[slotIdx] = 1f
                }
            }
            rebuildRigRegistrations()
            for (edge in ApprenticeBlueprints.leanShowcaseEdges) {
                graph.connect(edge.fromId, edge.toId, edge.toInputSlot)
            }
            val evalMs = graph.evaluateIncremental()
            dispatchCausalWave(graph.lastEvaluatedNodeIds)
            refreshAllUi(statusZh = "三卡榫卯已接通 · 轻点卡面换纹样，或点「折叠鲁班锁」收榫 (${formatMs(evalMs)})")
            audio.playMortiseSnap(PortType.IMAGE)

            SpatialProbe.emit(
                app = "sunmao",
                event = "LEAN_SHOWCASE_LOADED",
                fields = mapOf(
                    "cards" to graph.nodes.size,
                    "visibleBoardCards" to cardIdToSlot.size,
                    "edges" to graph.edges.size,
                    "autoFold" to autoFold,
                    "evalMs" to round2(evalMs),
                ),
            )
            persistWorkbenchState()
        } finally {
            isInternalPoseUpdate = false
        }

        if (autoFold) {
            toggleLuBanLock()
        }
    }

    /** Immediate one-tap Dock switcher between the lean 3-card default showcase and the full 8-card live DAG. */
    fun toggleLeanOrEightCardPreset() {
        if (freeWorkbenchMode && activeTemplateId == null) {
            loadLeanShowcase(autoFold = false)
        } else {
            loadLuBanRoadshow(autoFold = false)
        }
    }

    /** Deterministic probe trigger firing a fresh causal wave pulse across the active graph. */
    fun triggerCausalPulseDemo() {
        val evalMs = graph.evaluateIncremental(null)
        dispatchCausalWave(graph.lastEvaluatedNodeIds)
        refreshAffectedUi(graph.lastEvaluatedNodeIds, statusZh = "因果数据光波已触发 (${formatMs(evalMs)})")
        SpatialProbe.emit(
            app = "sunmao",
            event = "CAUSAL_PULSE_TRIGGERED",
            fields = mapOf(
                "nodes" to graph.lastEvaluatedNodeIds.size,
                "edges" to graph.edges.size,
                "evalMs" to round2(evalMs),
            ),
        )
    }

    /**
     * Loads the rehearsed Signature Moment: an 8-card live branching + merging DAG
     * (Clock + Dial -> dual Noise -> Kaleidoscope -> 2-in Image Blend + Wood Chime)
     * feeding a lasting Wall Poster widget offset cleanly on the living-room wall.
     */
    fun loadLuBanRoadshow(autoFold: Boolean = false, keepCycleActive: Boolean = false) {
        if (!keepCycleActive) stopLuBanCycle(silent = true)
        activeTemplateId = null
        freeWorkbenchMode = true
        unlockAllMode = true
        unlockedCardIds.addAll(CardCatalog.allDefinitions.map { it.id })
        resetLuBanVisualsImmediate()
        clearSlotMappings()
        savedCardPoses.clear()
        repelledSlots.clear()
        setDrawerOpen(false)
        ghostEntity?.enabled = false
        ghostState.value = GhostBlueprintUiState(visible = false)

        graph.clear()

        isInternalPoseUpdate = true
        try {
            for (spec in ApprenticeBlueprints.luBanRoadshowCards) {
                val def = CardCatalog.byId(spec.definitionId) ?: continue
                val node = graph.addCard(
                    definition = def,
                    instanceId = spec.instanceId,
                    initialParam = spec.initialParam,
                    secondaryParam = spec.secondaryParam,
                )
                savedCardPoses[node.instanceId] = PanelPose2D(spec.boardX, spec.boardY, 0, 0f)
                if (!isWallWidgetOnlyNode(def.id)) {
                    val slotIdx = allocateSlot(node.instanceId) ?: break
                    hiddenSlotMask[slotIdx] = false
                    currentScale[slotIdx] = 1f
                }
            }
            rebuildRigRegistrations()
            for (edge in ApprenticeBlueprints.luBanRoadshowEdges) {
                graph.connect(edge.fromId, edge.toId, edge.toInputSlot)
            }
            val evalMs = graph.evaluateIncremental()
            dispatchCausalWave(graph.lastEvaluatedNodeIds)
            refreshAllUi(statusZh = "八卡实时有向无环图已就绪 · 轻点「折叠鲁班锁」收榫 (${formatMs(evalMs)})")
            audio.playMortiseSnap(PortType.IMAGE)

            SpatialProbe.emit(
                app = "sunmao",
                event = "ROADSHOW_LUBAN_LOADED",
                fields = mapOf(
                    "cards" to graph.nodes.size,
                    "edges" to graph.edges.size,
                    "autoFold" to autoFold,
                    "evalMs" to round2(evalMs),
                ),
            )
            persistWorkbenchState()
        } finally {
            isInternalPoseUpdate = false
        }

        if (autoFold) {
            toggleLuBanLock()
        }
    }

    /**
     * Loads one of the 2 practical 1-tap living-room templates in <= 2 pinches (< 5s):
     * - template_budget: Budget Station (Editable 5-row table -> Filter/Sum -> Gauge + Receipt + Chime)
     * - template_pomodoro: Pomodoro Ambience (Pomodoro + Clock -> Mood-shifting Wall Poster + Chime)
     */
    fun loadLivingRoomTemplate(templateId: String) {
        if (templateId == ApprenticeBlueprints.TEMPLATE_LEAN_SHOWCASE_ID) {
            loadLeanShowcase(autoFold = false)
            return
        }
        val template = ApprenticeBlueprints.templateById(templateId) ?: return
        stopLuBanCycle(silent = true)
        activeTemplateId = template.id
        pomodoroCompletionChimed = false
        freeWorkbenchMode = true
        unlockAllMode = true
        unlockedCardIds.addAll(CardCatalog.allDefinitions.map { it.id })
        resetLuBanVisualsImmediate()
        clearSlotMappings()
        savedCardPoses.clear()
        repelledSlots.clear()
        setDrawerOpen(false)
        ghostEntity?.enabled = false
        ghostState.value = GhostBlueprintUiState(visible = false)

        graph.clear()

        isInternalPoseUpdate = true
        try {
            for (spec in template.cards) {
                val def = CardCatalog.byId(spec.definitionId) ?: continue
                val node = graph.addCard(
                    definition = def,
                    instanceId = spec.instanceId,
                    initialParam = spec.initialParam,
                    secondaryParam = spec.secondaryParam,
                )
                savedCardPoses[node.instanceId] = PanelPose2D(spec.boardX, spec.boardY, 0, 0f)
                if (!isWallWidgetOnlyNode(def.id)) {
                    val slotIdx = allocateSlot(node.instanceId) ?: break
                    hiddenSlotMask[slotIdx] = false
                    currentScale[slotIdx] = 1f
                }
            }
            rebuildRigRegistrations()
            for (edge in template.edges) {
                graph.connect(edge.fromId, edge.toId, edge.toInputSlot)
            }
            val evalMs = graph.evaluateIncremental()
            dispatchCausalWave(graph.lastEvaluatedNodeIds)
            val sparkWorld = board.boardToWorld(0f, 0.12f, layer = 0, extraZ = 0.02f)
            scene3d.triggerSnapSparkBurst(Vector3(sparkWorld.x, sparkWorld.y, sparkWorld.z), PortType.TABLE)
            audio.playBlueprintUnlocked()
            refreshAllUi(statusZh = "${template.titleZh}已就绪 · ${template.subtitleZh} (${formatMs(evalMs)})")

            SpatialProbe.emit(
                app = "sunmao",
                event = "TEMPLATE_LOADED",
                fields = mapOf(
                    "templateId" to template.id,
                    "cards" to graph.nodes.size,
                    "edges" to graph.edges.size,
                    "evalMs" to round2(evalMs),
                ),
            )
            persistWorkbenchState()
        } finally {
            isInternalPoseUpdate = false
        }
    }

    /**
     * Starts the continuous <= 20s (15.0s) hero loop:
     * 8 live cards pulsing (4s) -> knock-by-knock collapse onto walnut plinth (2.2s)
     * -> arched energy stream pulsing into live Wall Poster (6s)
     * -> wood-knock burst unfold back into 8 running cards (2.2s) -> repeat smoothly.
     */
    fun startLuBanCycle() {
        loadLuBanRoadshow(autoFold = false, keepCycleActive = true)
        luBanCycleActive = true
        luBanCycleElapsedSec = 0f
        lastLuBanCyclePhase = LuBanCyclePhase.RUNNING_CARDS
        refreshAllUi(statusZh = "鲁班循环演示已启动 · 15秒完整收榫与展卡循环")
        SpatialProbe.emit(
            app = "sunmao",
            event = "LUBAN_CYCLE_STARTED",
            fields = mapOf("durationSec" to LuBanCycleSchedule.TOTAL_DURATION_SEC),
        )
    }

    fun stopLuBanCycle(silent: Boolean = false) {
        if (!luBanCycleActive) return
        luBanCycleActive = false
        lastLuBanCyclePhase = null
        if (!silent) {
            refreshAllUi(statusZh = "已停止鲁班循环演示")
        }
    }

    fun toggleLuBanCycle() {
        if (luBanCycleActive) stopLuBanCycle() else startLuBanCycle()
    }

    /**
     * Saves the currently collapsed Lu Ban Lock to the Tool-Chest Drawer as a single 1-level
     * reusable typed compound card (strictly no nesting), surviving atomic JSON restart!
     */
    fun saveCurrentLuBanAsCompoundBlock(): Boolean {
        val lock = graph.luBanLock
        if (lock == null || !lock.isCollapsed) {
            audio.playRepulsionThud()
            refreshDockAndDrawerUi(statusOverride = "请先将卡片折叠为鲁班锁后再保存为鲁班块")
            return false
        }
        val nextId = "compound_${++compoundCounter}"
        val labelBase = if (activeTemplateId == ApprenticeBlueprints.TEMPLATE_BUDGET_ID) {
            "预算鲁班块"
        } else if (activeTemplateId == ApprenticeBlueprints.TEMPLATE_POMODORO_ID) {
            "番茄鲁班块"
        } else {
            "鲁班块·${lock.memberNodeIds.size}卡"
        }
        val spec = graph.extractCompoundCardSpec(
            compoundId = nextId,
            titleOverride = labelBase,
        )
        if (spec == null) {
            audio.playRepulsionThud()
            refreshDockAndDrawerUi(statusOverride = "鲁班块仅支持单层原子卡组合，禁止嵌套")
            return false
        }
        savedCompoundCards.add(spec)
        if (savedCompoundCards.size > 8) {
            savedCompoundCards.removeAt(0)
        }
        scene3d.triggerSnapSparkBurst(luBanShelfWorldPos, spec.primaryTenonGroup)
        audio.playBlueprintUnlocked()
        refreshAllUi(statusZh = "已存为「${spec.title}」(${spec.portSignatureZh()}) · 已收入工具箱")
        SpatialProbe.emit(
            app = "sunmao",
            event = "COMPOUND_BLOCK_SAVED",
            fields = mapOf(
                "id" to spec.id,
                "title" to spec.title,
                "inputs" to spec.inputPorts.joinToString(",") { it.name },
                "output" to (spec.outputType?.name ?: "NONE"),
                "internalNodes" to spec.internalNodes.size,
            ),
        )
        persistWorkbenchState()
        return true
    }

    /** Spawns a saved 1-level reusable Lu Ban compound block from the Tool-Chest Drawer onto the workbench. */
    fun spawnCompoundCardFromDrawer(compoundId: String) {
        val spec = savedCompoundCards.firstOrNull { it.id == compoundId } ?: return
        val def = DataflowGraph.buildCompoundCardDefinition(spec) ?: return
        stopLuBanCycle(silent = true)

        val slotIdx = firstFreeSlot()
        if (slotIdx == null) {
            audio.playRepulsionThud()
            refreshDockAndDrawerUi(statusOverride = "工坊已达 $MAX_CARD_SLOTS 卡上限 · 可先重置后再取出鲁班块")
            return
        }

        snapshotCurrentRigPoses()
        val node = graph.addCard(def)
        bindSlot(slotIdx, node.instanceId)
        hiddenSlotMask[slotIdx] = false
        currentScale[slotIdx] = 1f

        val col = slotIdx % 4
        val row = slotIdx / 4
        val spawnX = (-0.54f + col * 0.36f).coerceIn(-0.76f, 0.76f)
        val spawnY = (0.20f - row * 0.29f).coerceIn(-0.24f, 0.32f)
        savedCardPoses[node.instanceId] = PanelPose2D(spawnX, spawnY, 0, 0f)

        isInternalPoseUpdate = true
        try {
            rebuildRigRegistrations()
            graph.evaluateIncremental()
            rig.get(SunMao3DScene.slotId(slotIdx))?.kickRecoil(0f, 1f, meters = 0.004f)
            val sparkWorld = board.boardToWorld(spawnX, spawnY, layer = 0, extraZ = 0.02f)
            scene3d.triggerSnapSparkBurst(Vector3(sparkWorld.x, sparkWorld.y, sparkWorld.z), def.primaryTenonGroup)
            audio.playMortiseSnap(def.primaryTenonGroup)
            setDrawerOpen(false)
            refreshAllUi(statusZh = "已取出「${spec.title}」(${spec.portSignatureZh()}) · 异形榫自动弹开")
            persistWorkbenchState()
        } finally {
            isInternalPoseUpdate = false
        }
    }

    /**
     * Signature Moment: Collapses the running DAG knock-by-knock into the 2.6x 3D
     * interlocking Lu Ban Lock seated on the carved walnut plinth while the Wall Poster
     * keeps updating live, OR explodes the Lu Ban Lock back into mid-air cards!
     */
    fun toggleLuBanLock(fromCycle: Boolean = false) {
        if (!fromCycle) stopLuBanCycle(silent = true)
        if (luBanFoldTarget > 0.5f || graph.luBanLock?.isCollapsed == true) {
            val restoredIds = graph.expandLuBanLock()
            luBanFoldTarget = 0f
            luBanKnocksPlayed = 0
            for (cid in restoredIds) {
                val s = cardIdToSlot[cid] ?: continue
                hiddenSlotMask[s] = false
                slotEntities.getOrNull(s)?.enabled = true
            }
            scene3d.triggerSnapSparkBurst(luBanShelfWorldPos, PortType.TABLE)
            audio.playLuBanKnock(0, unfolding = true)
            refreshAllUi(statusZh = "鲁班锁已拆开 · ${restoredIds.size} 张卡片在空中恢复运转")
            SpatialProbe.emit(
                app = "sunmao",
                event = "LUBAN_EXPANDED",
                fields = mapOf(
                    "restoredCount" to restoredIds.size,
                    "edges" to graph.edges.size,
                ),
            )
            if (!fromCycle) persistWorkbenchState()
            return
        }

        // If workbench has fewer than 2 atomic foldable cards, seamlessly load the 8-card Lu Ban DAG first!
        var candidates = graph.findLuBanCandidateNodes()
        if (candidates.size < 2) {
            loadLuBanRoadshow(autoFold = false, keepCycleActive = fromCycle)
            candidates = graph.findLuBanCandidateNodes()
        }
        if (candidates.size < 2) return

        snapshotCurrentRigPoses()
        val lockName = when (candidates.size) {
            3 -> "三卡鲁班锁"
            8 -> "八卡鲁班锁"
            else -> "${candidates.size}卡鲁班锁"
        }
        val ok = graph.collapseToLuBanLock(
            memberNodeIds = candidates,
            name = lockName,
            shelfX = LUBAN_PLINTH_WORLD_X,
            shelfY = LUBAN_HERO_WORLD_Y - board.centerY,
        )
        if (!ok) {
            audio.playRepulsionThud()
            refreshDockAndDrawerUi(statusOverride = "复合鲁班块不可再次嵌套折叠")
            return
        }

        luBanMemberIds = candidates
        luBanShelfWorldPos = Vector3(LUBAN_PLINTH_WORLD_X, LUBAN_HERO_WORLD_Y, LUBAN_PLINTH_WORLD_Z)
        luBanFoldTarget = 1f
        luBanKnocksPlayed = 0
        setDrawerOpen(false)
        ghostEntity?.enabled = false
        ghostState.value = GhostBlueprintUiState(visible = false)

        audio.playLuBanKnock(0, unfolding = false)
        refreshAllUi(statusZh = "鲁班锁折叠 ${candidates.size} 卡入榫 · 可点「存为鲁班块」收入工具箱")
        SpatialProbe.emit(
            app = "sunmao",
            event = "LUBAN_COLLAPSED",
            fields = mapOf(
                "foldedCount" to candidates.size,
                "wallPosterLive" to (widgetPoses[WIDGET_POSTER]?.visible == true),
            ),
        )
        if (!fromCycle) persistWorkbenchState()
    }

    fun toggleToolChestDrawer() {
        setDrawerOpen(!drawerOpen)
    }

    fun setDrawerOpen(open: Boolean) {
        drawerOpen = open
        drawerEntity?.enabled = open
        refreshDockAndDrawerUi()
    }

    fun toggleUnlockAllMode() {
        unlockAllMode = !unlockAllMode
        if (unlockAllMode) {
            unlockedCardIds.addAll(CardCatalog.allDefinitions.map { it.id })
            audio.playBlueprintUnlocked()
        }
        refreshDockAndDrawerUi(
            statusOverride = if (unlockAllMode) "自由工坊已解锁全部 ${CardCatalog.allDefinitions.size} 张榫卯卡片" else "已切回学徒渐进解锁模式",
        )
        persistWorkbenchState()
    }

    fun spawnFromDrawer(definitionId: String) {
        val def = CardCatalog.byId(definitionId) ?: return
        if (!unlockAllMode && definitionId !in unlockedCardIds) {
            audio.playRepulsionThud()
            refreshDockAndDrawerUi(statusOverride = "完成对应学徒图谱即可解锁「${def.title}」")
            return
        }

        // If user spawns the exact card requested by current blueprint ghost, seat it right into the ghost!
        val bp = ApprenticeBlueprints.byIndex(activeBlueprintIndex)
        if (!freeWorkbenchMode && ghostState.value.visible && bp.ghost.definitionId == definitionId) {
            setDrawerOpen(false)
            seatGhostBlueprintCard()
            return
        }

        if (isWallWidgetOnlyNode(def.id)) {
            val node = graph.addCard(def)
            // Connect automatically to first compatible image output if open
            val imgSrc = graph.nodes.values.lastOrNull { it.definition.outputType == PortType.IMAGE }
            if (imgSrc != null) graph.connect(imgSrc.instanceId, node.instanceId, 0)
            graph.evaluateIncremental()
            setDrawerOpen(false)
            refreshAllUi(statusZh = "已点亮墙面组件「${def.title}」")
            audio.playMortiseSnap(def.primaryTenonGroup)
            persistWorkbenchState()
            return
        }

        val slotIdx = firstFreeSlot()
        if (slotIdx == null) {
            audio.playRepulsionThud()
            refreshDockAndDrawerUi(statusOverride = "工坊已达 $MAX_CARD_SLOTS 卡上限 · 可先折入鲁班锁或重置")
            return
        }

        snapshotCurrentRigPoses()
        val node = graph.addCard(def)
        bindSlot(slotIdx, node.instanceId)
        hiddenSlotMask[slotIdx] = false
        currentScale[slotIdx] = 1f

        val col = slotIdx % 4
        val row = slotIdx / 4
        val spawnX = (-0.54f + col * 0.36f).coerceIn(-0.76f, 0.76f)
        val spawnY = (0.20f - row * 0.29f).coerceIn(-0.24f, 0.32f)
        savedCardPoses[node.instanceId] = PanelPose2D(spawnX, spawnY, 0, 0f)

        isInternalPoseUpdate = true
        try {
            rebuildRigRegistrations()
            graph.evaluateIncremental()
            rig.get(SunMao3DScene.slotId(slotIdx))?.kickRecoil(0f, 1f, meters = 0.004f)
            audio.playMortiseSnap(def.primaryTenonGroup)
            setDrawerOpen(false)
            refreshAllUi(statusZh = "已取出「${def.title}」(${def.primaryTenonGroup.shapeZh}) · 靠边即咬合")
            persistWorkbenchState()
        } finally {
            isInternalPoseUpdate = false
        }
    }

    fun resetWorkbench() {
        val tmpl = activeTemplateId
        when {
            tmpl != null -> loadLivingRoomTemplate(tmpl)
            freeWorkbenchMode -> loadLuBanRoadshow(autoFold = false)
            else -> loadBlueprint(activeBlueprintIndex, persist = true)
        }
    }

    /**
     * Exports the active workshop as a Chinese Markdown receipt/report (.md) and lossless
     * versioned JSON snapshot (.json) into app-scoped exports/ (zero runtime permissions),
     * then copies a concise plain-text receipt summary to the system clipboard (fail-open).
     */
    fun exportWorkshop(overrideDir: File? = null): ExportResult? {
        val state = captureWorkbenchState()
        stateStore.save(state)
        val resolvedTemplateId = SunMaoExporter.resolveActiveTemplateId(graph, activeTemplateId)
        val explicitTitle = activeTemplateId?.let { ApprenticeBlueprints.templateById(it)?.titleZh }
            ?: if (freeWorkbenchMode) {
                null
            } else {
                val bp = ApprenticeBlueprints.byIndex(activeBlueprintIndex)
                "图谱${bp.index} · ${bp.titleZh}"
            }
        val graphSnapshot = SunMaoExporter.captureGraphSnapshot(
            state = state,
            graph = graph,
            workspaceTitle = explicitTitle,
            activeTemplateId = resolvedTemplateId,
        )

        val exportDir = overrideDir ?: resolveExportDirectory()
        if (exportDir == null) {
            audio.playRepulsionThud()
            refreshDockAndDrawerUi(statusOverride = "导出目录暂不可用，当前工坊已本地保存")
            return null
        }

        val result = runCatching {
            SunMaoExporter.exportToDirectory(
                dir = exportDir,
                state = state,
                graphSnapshot = graphSnapshot,
            )
        }.getOrNull()

        if (result == null) {
            audio.playRepulsionThud()
            refreshDockAndDrawerUi(statusOverride = "导出写入失败，当前工坊已本地保存")
            SpatialProbe.emit(
                app = "sunmao",
                event = "WORKSHOP_EXPORT_FAILED",
                fields = mapOf("dir" to exportDir.absolutePath),
            )
            return null
        }

        val copied = copyTextToClipboardBestEffort(
            label = "榫卯工坊 · ${result.workspaceTitle}",
            text = result.clipboardSummary,
        )
        audio.playMortiseSnap(PortType.TABLE)
        val banner = if (copied) {
            "已导出账单与图谱 (.md / .json)，已复制摘要"
        } else {
            "已导出账单与图谱 (.md / .json) 至 exports/"
        }
        refreshDockAndDrawerUi(statusOverride = banner)
        SpatialProbe.emit(
            app = "sunmao",
            event = "WORKSHOP_EXPORTED",
            fields = mapOf(
                "workspaceTitle" to result.workspaceTitle,
                "reportPath" to result.reportFile.absolutePath,
                "jsonPath" to result.jsonFile.absolutePath,
                "latestReportPath" to (result.latestReportFile?.absolutePath ?: ""),
                "latestJsonPath" to (result.latestJsonFile?.absolutePath ?: ""),
                "cards" to result.cardCount,
                "rows" to result.rowCount,
                "clipboardCopied" to copied,
                "hash" to result.stateHash.take(16),
            ),
        )
        return result
    }

    // ---- Live Source Interactions ----

    fun adjustDial(slotIndex: Int, delta: Double) {
        val cid = slotToCardId.getOrNull(slotIndex) ?: return
        val node = graph.nodes[cid] ?: return
        val next = (node.paramValue + delta).coerceIn(0.0, 100.0)
        val evalMs = graph.setParam(cid, next)
        val evaluated = graph.lastEvaluatedNodeIds
        dispatchCausalWave(evaluated)
        rig.get(SunMao3DScene.slotId(slotIndex))?.kickRecoil(0f, 1f, meters = 0.002f)
        audio.playMarimbaPulse(next.toInt() / 5, PortType.NUMBER)
        refreshAffectedUi(evaluated, statusZh = "${node.definition.title} → ${next.toInt()} (${formatMs(evalMs)})")
        persistWorkbenchState()
    }

    fun toggleTimerRunning(slotIndex: Int) {
        val cid = slotToCardId.getOrNull(slotIndex) ?: return
        val node = graph.nodes[cid] ?: return
        val nextRunning = if (node.secondaryParam >= 0.5) 0.0 else 1.0
        graph.setSecondaryParam(cid, nextRunning)
        val evaluated = graph.lastEvaluatedNodeIds
        dispatchCausalWave(evaluated)
        audio.playMortiseSnap(PortType.NUMBER)
        refreshAffectedUi(evaluated, statusZh = if (nextRunning >= 0.5) "番茄钟已开始倒计时" else "番茄钟已暂停")
        persistWorkbenchState()
    }

    fun resetTimer(slotIndex: Int) {
        val cid = slotToCardId.getOrNull(slotIndex) ?: return
        val node = graph.nodes[cid] ?: return
        node.clockSeconds = 0.0
        graph.setSecondaryParam(cid, 1.0)
        val evaluated = graph.lastEvaluatedNodeIds
        dispatchCausalWave(evaluated)
        audio.playDetachTick()
        refreshAffectedUi(evaluated, statusZh = "番茄钟已重置")
        persistWorkbenchState()
    }

    fun adjustTableRow(slotIndex: Int, rowIndex: Int, delta: Double) {
        val cid = slotToCardId.getOrNull(slotIndex) ?: return
        val evalMs = graph.updateTableRowAmount(cid, rowIndex, delta)
        val evaluated = graph.lastEvaluatedNodeIds
        dispatchCausalWave(evaluated, editedSlotIndex = slotIndex, editedRowIndex = rowIndex)
        rig.get(SunMao3DScene.slotId(slotIndex))?.kickRecoil(0f, 1f, meters = 0.002f)
        audio.playMarimbaPulse(rowIndex, PortType.TABLE)
        refreshAffectedUi(evaluated, statusZh = "已修改记账表第 ${rowIndex + 1} 行 (${formatMs(evalMs)})")
        persistWorkbenchState()
    }

    fun cycleCardParam(slotIndex: Int) {
        val cid = slotToCardId.getOrNull(slotIndex) ?: return
        val node = graph.nodes[cid] ?: return
        val evalMs = graph.cycleParam(cid)
        val evaluated = graph.lastEvaluatedNodeIds
        dispatchCausalWave(evaluated)
        val display = node.definition.defaultParam?.formatDisplay(node.paramValue) ?: ""
        rig.get(SunMao3DScene.slotId(slotIndex))?.kickRecoil(0f, 1f, meters = 0.002f)
        audio.playMortiseSnap(node.definition.primaryTenonGroup)
        refreshAffectedUi(evaluated, statusZh = "${node.definition.title} → $display (${formatMs(evalMs)})")
        persistWorkbenchState()
    }

    // ---- Drag & Physical Type Repulsion ----

    fun beginDrag(slotIndex: Int) {
        val sid = SunMao3DScene.slotId(slotIndex)
        lastMovedSlotId = sid
        rig.beginGrab(sid)
    }

    fun dragCardByMeters(slotIndex: Int, dxMeters: Float, dyMeters: Float) {
        rig.dragByMeters(SunMao3DScene.slotId(slotIndex), dxMeters, dyMeters)
    }

    fun endDrag(slotIndex: Int) {
        val sid = SunMao3DScene.slotId(slotIndex)
        lastMovedSlotId = sid
        rig.endGrab(sid)
    }

    /** Deterministic QA & showcase trigger demonstrating wrong-tenon physical thud & spring-back. */
    fun triggerRepulsionDemo() {
        val nodes = graph.nodes.values.toList()
        var moverId: String? = null
        var targetId: String? = null
        for (a in nodes) {
            val aOut = a.definition.outputType ?: continue
            for (b in nodes) {
                if (a.instanceId == b.instanceId) continue
                val bIn = b.definition.primaryInputType ?: continue
                if (!aOut.isCompatibleWith(bIn) && cardIdToSlot.containsKey(a.instanceId) && cardIdToSlot.containsKey(b.instanceId)) {
                    moverId = a.instanceId
                    targetId = b.instanceId
                    break
                }
            }
            if (moverId != null) break
        }
        if (moverId == null || targetId == null) {
            // Ensure an incompatible Table card exists to collide against a Number/Image card
            val anchor = nodes.firstOrNull { it.definition.primaryInputType != null && cardIdToSlot.containsKey(it.instanceId) }
                ?: return
            val mismatchDef = if (anchor.definition.primaryInputType == PortType.TABLE) {
                CardCatalog.SRC_DIAL
            } else {
                CardCatalog.SRC_TABLE
            }
            val wasUnlock = unlockAllMode
            unlockAllMode = true
            spawnFromDrawer(mismatchDef)
            unlockAllMode = wasUnlock
            moverId = graph.nodes.keys.lastOrNull() ?: return
            targetId = anchor.instanceId
        }
        val moverSlot = cardIdToSlot[moverId] ?: return
        val targetSlot = cardIdToSlot[targetId] ?: return
        val targetPose = rig.get(SunMao3DScene.slotId(targetSlot))?.targetPose ?: return
        val sid = SunMao3DScene.slotId(moverSlot)
        lastMovedSlotId = sid
        val approachX = (targetPose.x - CARD_WIDTH_M - 0.012f).coerceIn(-board.halfWidth, board.halfWidth)
        rig.setTargetPosition(sid, approachX, targetPose.y, snapNow = true)
    }

    // ---- Internal Frame Loop & Graph Reconciliation ----

    private fun stepLuBanCycle(dt: Float) {
        if (!luBanCycleActive) return
        luBanCycleElapsedSec = (luBanCycleElapsedSec + dt) % LuBanCycleSchedule.TOTAL_DURATION_SEC
        val phase = LuBanCycleSchedule.phaseAt(luBanCycleElapsedSec)
        if (phase == lastLuBanCyclePhase) return
        lastLuBanCyclePhase = phase

        when (phase) {
            LuBanCyclePhase.RUNNING_CARDS -> {
                if (luBanFoldTarget > 0.5f || graph.luBanLock?.isCollapsed == true) {
                    toggleLuBanLock(fromCycle = true)
                }
                refreshPlinthNameplate()
                refreshDockAndDrawerUi(statusOverride = "鲁班循环 · 八卡空中脉冲运行中")
            }
            LuBanCyclePhase.COLLAPSING -> {
                if (luBanFoldTarget < 0.5f && graph.luBanLock == null) {
                    toggleLuBanLock(fromCycle = true)
                }
                refreshPlinthNameplate()
                refreshDockAndDrawerUi(statusOverride = "鲁班循环 · 逐榫收拢至胡桃木展台")
            }
            LuBanCyclePhase.LOCK_BEAMING -> {
                scene3d.triggerSnapSparkBurst(luBanShelfWorldPos, PortType.IMAGE)
                refreshPlinthNameplate()
                refreshDockAndDrawerUi(statusOverride = "鲁班循环 · 鲁班锁持续流光驱动空间壁画")
            }
            LuBanCyclePhase.UNFOLDING -> {
                if (luBanFoldTarget > 0.5f || graph.luBanLock?.isCollapsed == true) {
                    toggleLuBanLock(fromCycle = true)
                }
                refreshPlinthNameplate()
                refreshDockAndDrawerUi(statusOverride = "鲁班循环 · 拆榫展开恢复八卡工坊")
            }
            LuBanCyclePhase.SETTLE -> {
                refreshPlinthNameplate()
            }
        }
    }

    private fun stepLiveClockAndTimers(dt: Float) {
        liveTickAccum += dt
        if (liveTickAccum < 0.50f) return
        val stepSec = liveTickAccum.toDouble()
        liveTickAccum = 0f

        val pulsed = graph.advanceLiveTime(stepSec)
        if (pulsed.isEmpty()) return

        // Pomodoro Ambience template: shift Wall Poster mood smoothly with focus progress & chime on completion
        if (activeTemplateId == ApprenticeBlueprints.TEMPLATE_POMODORO_ID) {
            val timerNode = graph.nodes["pm_timer"]
            val kalNode = graph.nodes["pm_kal"]
            if (timerNode != null && kalNode != null) {
                val dur = timerNode.paramValue.coerceAtLeast(1.0)
                val progress = (timerNode.clockSeconds / dur).coerceIn(0.0, 1.0)
                val targetMood = when {
                    progress < 0.45 -> 0.0 // 翡翠8瓣 (Focus start)
                    progress < 0.80 -> 1.0 // 暮霞6瓣 (Deep flow)
                    else -> 2.0            // 青墨8瓣 (Cooldown / finish)
                }
                if (abs(kalNode.paramValue - targetMood) > 0.1) {
                    graph.setParam("pm_kal", targetMood)
                }
                if (progress >= 0.999 && !pomodoroCompletionChimed) {
                    pomodoroCompletionChimed = true
                    audio.playBlueprintUnlocked()
                }
            }
        }

        nameplatePulseToggle = !nameplatePulseToggle
        scene3d.pulseLuBanHeart()
        dispatchCausalWave(pulsed)

        // Organic marimba tick cascading through evaluated cards
        val leadNode = graph.nodes[pulsed.last()]
        if (leadNode != null) {
            audio.playMarimbaPulse(pulsed.size, leadNode.definition.primaryTenonGroup)
        }

        // Refresh only pulsed slots + lasting room widgets + plinth nameplate
        for (cid in pulsed) {
            cardIdToSlot[cid]?.let { slotIdx ->
                if (!hiddenSlotMask[slotIdx]) refreshSlotUi(slotIdx)
            }
        }
        refreshRoomWidgets()
        refreshPlinthNameplate()
    }

    private fun stepLuBanLockAnimation(dt: Float) {
        val diff = luBanFoldTarget - luBanFoldProgress
        if (abs(diff) < 1e-4f) {
            if (luBanFoldTarget >= 0.99f && luBanFoldProgress != 1f) {
                luBanFoldProgress = 1f
                applyLuBanFoldVisuals(1f)
                scene3d.triggerSnapSparkBurst(luBanShelfWorldPos, PortType.TABLE)
                refreshPlinthNameplate()
            } else if (luBanFoldTarget <= 0.01f && luBanFoldProgress != 0f) {
                luBanFoldProgress = 0f
                applyLuBanFoldVisuals(0f)
                refreshPlinthNameplate()
            }
            return
        }
        // Knock-by-knock cadence over ~1.8s collapse / ~1.5s unfold (synced to wood-knock samples)
        val speed = if (diff > 0f) 0.56f else 0.72f
        luBanFoldProgress = (luBanFoldProgress + (if (diff > 0f) speed else -speed) * dt).coerceIn(0f, 1f)

        val total = luBanMemberIds.size.coerceAtLeast(1)
        val stepReached = (luBanFoldProgress * total).toInt().coerceIn(0, total)
        if (diff > 0f && stepReached > luBanKnocksPlayed) {
            luBanKnocksPlayed = stepReached
            audio.playLuBanKnock(stepReached, unfolding = false)
            if (stepReached == total) {
                scene3d.triggerSnapSparkBurst(luBanShelfWorldPos, PortType.TABLE)
            }
        } else if (diff < 0f && stepReached < luBanKnocksPlayed) {
            luBanKnocksPlayed = stepReached
            audio.playLuBanKnock(stepReached, unfolding = true)
        }

        applyLuBanFoldVisuals(luBanFoldProgress)
    }

    private fun applyLuBanFoldVisuals(progress: Float) {
        val total = luBanMemberIds.size
        if (total == 0) return

        for ((idx, cid) in luBanMemberIds.withIndex()) {
            val slotIdx = cardIdToSlot[cid] ?: continue
            val entity = slotEntities.getOrNull(slotIdx) ?: continue
            val handle = rig.get(SunMao3DScene.slotId(slotIdx)) ?: continue

            // Stagger each card sequentially so it folds knock-by-knock into the palm-sized block
            val startFrac = (idx.toFloat() / total.toFloat()) * 0.65f
            val localT = ((progress - startFrac) / 0.35f).coerceIn(0f, 1f)
            slotFoldLocalT[slotIdx] = localT

            if (localT <= 0.001f) {
                hiddenSlotMask[slotIdx] = false
                slotHasWorldOverride[slotIdx] = false
                currentScale[slotIdx] = 1f
                entity.enabled = true
                val baseWorld = board.boardToWorld(handle.currentPose)
                entity.components.get<TransformComponent>()?.apply {
                    position = Vector3(baseWorld.x, baseWorld.y, baseWorld.z)
                    scaleVector = Vector3(1f, 1f, 1f)
                }
            } else if (localT >= 0.98f) {
                hiddenSlotMask[slotIdx] = true
                slotHasWorldOverride[slotIdx] = true
                slotWorldX[slotIdx] = luBanShelfWorldPos.x
                slotWorldY[slotIdx] = luBanShelfWorldPos.y
                slotWorldZ[slotIdx] = luBanShelfWorldPos.z
                entity.enabled = false
                currentScale[slotIdx] = 0.05f
            } else {
                hiddenSlotMask[slotIdx] = false
                entity.enabled = true
                val baseWorld = board.boardToWorld(handle.currentPose)
                val x = baseWorld.x + (luBanShelfWorldPos.x - baseWorld.x) * localT
                val y = baseWorld.y + (luBanShelfWorldPos.y - baseWorld.y) * localT
                val z = baseWorld.z + (luBanShelfWorldPos.z - baseWorld.z) * localT
                val s = (1f - localT * 0.85f).coerceAtLeast(0.15f)
                currentScale[slotIdx] = s
                slotHasWorldOverride[slotIdx] = true
                slotWorldX[slotIdx] = x
                slotWorldY[slotIdx] = y
                slotWorldZ[slotIdx] = z
                entity.components.get<TransformComponent>()?.apply {
                    position = Vector3(x, y, z)
                    scaleVector = Vector3(s, s, 1f)
                }
            }
        }
    }

    private fun resetLuBanVisualsImmediate() {
        luBanMemberIds = emptyList()
        luBanFoldProgress = 0f
        luBanFoldTarget = 0f
        luBanKnocksPlayed = 0
        for (i in 0 until MAX_CARD_SLOTS) {
            hiddenSlotMask[i] = false
            currentScale[i] = 1f
            currentExtraZ[i] = 0f
            currentExtraY[i] = 0f
            slotFoldLocalT[i] = 0f
            slotHasWorldOverride[i] = false
        }
        scene3d.clearCausalPulses()
    }

    private fun reconcileSpatialConnections(movedSlotId: String?) {
        if (isInternalPoseUpdate) return
        val rects = rig.allPanels().map { it.toRect(useTarget = true) }
        val rectBySlot = rects.associateBy { it.id }

        var graphChanged = false
        var lastStatus: String? = null
        var evalMs = graph.lastEvalDurationMs

        // Step 1: Disconnect separated pairs (unless part of a multi-row branched DAG like Lu Ban Lock)
        if (luBanFoldTarget < 0.5f) {
            for (edge in graph.edges.toList()) {
                val fs = cardIdToSlot[edge.fromId]?.let { SunMao3DScene.slotId(it) }
                val ts = cardIdToSlot[edge.toId]?.let { SunMao3DScene.slotId(it) }
                val rf = fs?.let { rectBySlot[it] } ?: continue
                val rt = ts?.let { rectBySlot[it] } ?: continue
                if (movedSlotId != fs && movedSlotId != ts) continue
                if (!isWithinConnectionRange(rf, rt, maxGap = 0.085f)) {
                    graph.disconnect(edge.fromId, edge.toId, edge.toInputSlot)
                    evalMs = graph.lastEvalDurationMs
                    graphChanged = true
                    audio.playDetachTick()
                    lastStatus = "已断开连接 · 下游置灰"
                    SpatialProbe.emit(
                        app = "sunmao",
                        event = "CARD_DETACHED",
                        fields = mapOf("fromId" to edge.fromId, "toId" to edge.toId, "evalMs" to round2(evalMs)),
                    )
                }
            }
        }

        // Step 2: Check all adjacent horizontal pairs for tenon seating or wrong-shape repulsion
        for (i in rects.indices) {
            for (j in i + 1 until rects.size) {
                val ra = rects[i]
                val rb = rects[j]
                val (leftRect, rightRect) = if (ra.pose.x <= rb.pose.x) ra to rb else rb to ra
                if (!isWithinConnectionRange(leftRect, rightRect, maxGap = 0.048f)) continue

                val leftSlotIdx = parseSlotIndex(leftRect.id) ?: continue
                val rightSlotIdx = parseSlotIndex(rightRect.id) ?: continue
                val leftCardId = slotToCardId[leftSlotIdx] ?: continue
                val rightCardId = slotToCardId[rightSlotIdx] ?: continue
                if (hiddenSlotMask[leftSlotIdx] || hiddenSlotMask[rightSlotIdx]) continue

                if (graph.edges.any { it.fromId == leftCardId && it.toId == rightCardId }) continue

                // For 2-input cards, pick slot 0 (upper) or slot 1 (lower) based on vertical alignment
                val rightNode = graph.nodes[rightCardId] ?: continue
                val targetSlot = if (rightNode.definition.isTwoInput) {
                    if (leftRect.pose.y >= rightRect.pose.y) 0 else 1
                } else {
                    0
                }

                when (val conn = graph.connect(leftCardId, rightCardId, targetSlot)) {
                    is ConnectionResult.Connected -> {
                        graphChanged = true
                        evalMs = conn.evalDurationMs
                        isInternalPoseUpdate = true
                        try {
                            val flushX = (leftRect.width + rightRect.width) * 0.5f
                            if (movedSlotId == leftRect.id) {
                                rig.setTargetPosition(leftRect.id, rightRect.pose.x - flushX, rightRect.pose.y, snapNow = false)
                            } else {
                                rig.setTargetPosition(rightRect.id, leftRect.pose.x + flushX, leftRect.pose.y, snapNow = false)
                            }
                            rig.get(leftRect.id)?.kickRecoil(-1f, 0f, meters = 0.003f)
                            rig.get(rightRect.id)?.kickRecoil(1f, 0f, meters = 0.003f)
                        } finally {
                            isInternalPoseUpdate = false
                        }
                        audio.playMortiseSnap(conn.edge.portType)
                        dispatchCausalWave(graph.lastEvaluatedNodeIds)
                        val seamBoardX = (leftRect.pose.x + leftRect.width * 0.5f + rightRect.pose.x - rightRect.width * 0.5f) * 0.5f
                        val seamBoardY = (leftRect.pose.y + rightRect.pose.y) * 0.5f
                        val seamWorld = board.boardToWorld(seamBoardX, seamBoardY, layer = rightRect.pose.layer, extraZ = 0.018f)
                        scene3d.triggerSnapSparkBurst(Vector3(seamWorld.x, seamWorld.y, seamWorld.z), conn.edge.portType)
                        val fromTitle = graph.nodes[leftCardId]?.definition?.title ?: leftCardId
                        val toTitle = rightNode.definition.title
                        lastStatus = "${conn.edge.portType.shapeZh}咬合：$fromTitle → $toTitle (${formatMs(evalMs)})"
                        SpatialProbe.emit(
                            app = "sunmao",
                            event = "CARD_SNAPPED",
                            fields = mapOf(
                                "fromId" to leftCardId,
                                "toId" to rightCardId,
                                "slot" to conn.edge.toInputSlot,
                                "portType" to conn.edge.portType.name,
                                "evalMs" to round2(evalMs),
                            ),
                        )
                    }

                    is ConnectionResult.TypeMismatch -> {
                        applyPhysicalRepulsion(
                            leftRect = leftRect,
                            rightRect = rightRect,
                            leftSlotIdx = leftSlotIdx,
                            rightSlotIdx = rightSlotIdx,
                            movedSlotId = movedSlotId,
                            reason = "TYPE_MISMATCH",
                            fromType = conn.fromType?.shapeZh ?: "无",
                            toType = conn.toType?.shapeZh ?: "无",
                        )
                        lastStatus = "榫形不合弹开：${conn.fromType?.shapeZh ?: "无"} ✕ ${conn.toType?.shapeZh ?: "无"}"
                    }

                    is ConnectionResult.CycleDetected -> {
                        applyPhysicalRepulsion(
                            leftRect = leftRect,
                            rightRect = rightRect,
                            leftSlotIdx = leftSlotIdx,
                            rightSlotIdx = rightSlotIdx,
                            movedSlotId = movedSlotId,
                            reason = "CYCLE_DETECTED",
                            fromType = "回环",
                            toType = "拒绝",
                        )
                        lastStatus = "禁止有向回环 · 磁力弹开"
                    }

                    is ConnectionResult.AlreadyConnected,
                    is ConnectionResult.NodeNotFound,
                    is ConnectionResult.InvalidSlot,
                    -> Unit
                }
            }
        }

        if (graphChanged) {
            checkAndCelebrateBlueprintCompletion(evalMs)
            refreshAllUi(statusZh = lastStatus)
        } else if (lastStatus != null) {
            refreshAllUi(statusZh = lastStatus)
        }
    }

    private fun checkAndCelebrateBlueprintCompletion(evalMs: Double) {
        if (freeWorkbenchMode) return
        val bp = ApprenticeBlueprints.byIndex(activeBlueprintIndex)
        if (ApprenticeBlueprints.isBlueprintCompleted(bp, graph)) {
            val newlyCompleted = completedBlueprints.add(bp.index)
            unlockedCardIds.add(bp.taughtCardId)
            updateGhostOutlineEntity(bp, completed = true)
            if (newlyCompleted) {
                audio.playBlueprintUnlocked()
                val unlockedTitle = CardCatalog.byId(bp.taughtCardId)?.title ?: bp.taughtCardId
                dockState.value = dockState.value.copy(
                    statusZh = "图谱${bp.index}通关！工具箱已解锁「$unlockedTitle」",
                )
                SpatialProbe.emit(
                    app = "sunmao",
                    event = "BLUEPRINT_COMPLETED",
                    fields = mapOf(
                        "index" to bp.index,
                        "unlockedCard" to bp.taughtCardId,
                        "completedTotal" to completedBlueprints.size,
                        "evalMs" to round2(evalMs),
                    ),
                )
            }
        }
    }

    private fun applyPhysicalRepulsion(
        leftRect: PanelRect,
        rightRect: PanelRect,
        leftSlotIdx: Int,
        rightSlotIdx: Int,
        movedSlotId: String?,
        reason: String,
        fromType: String,
        toType: String,
    ) {
        val moverIsLeft = (movedSlotId == leftRect.id)
        val moverRect = if (moverIsLeft) leftRect else rightRect
        val anchorRect = if (moverIsLeft) rightRect else leftRect
        val pushDirX = if (moverIsLeft) -1f else 1f

        val repelledX = (moverRect.pose.x + pushDirX * 0.13f).coerceIn(-board.halfWidth, board.halfWidth)
        val repelledY = if (abs(repelledX - moverRect.pose.x) < 0.06f) {
            (moverRect.pose.y - 0.18f).coerceIn(board.minY, board.maxY)
        } else {
            moverRect.pose.y
        }

        isInternalPoseUpdate = true
        try {
            rig.setTargetPosition(moverRect.id, repelledX, repelledY, snapNow = false)
            rig.get(moverRect.id)?.kickRecoil(pushDirX, -0.15f, meters = 0.022f)
            rig.get(anchorRect.id)?.kickRecoil(-pushDirX, 0f, meters = 0.005f)
        } finally {
            isInternalPoseUpdate = false
        }

        scene3d.triggerMismatchFlash(leftSlotIdx, onRightEdge = true, durationSec = 0.72f)
        scene3d.triggerMismatchFlash(rightSlotIdx, onRightEdge = false, durationSec = 0.72f)
        repelledSlots[leftSlotIdx] = 0.72f
        repelledSlots[rightSlotIdx] = 0.72f
        audio.playRepulsionThud()

        SpatialProbe.emit(
            app = "sunmao",
            event = "TYPE_REPELLED",
            fields = mapOf(
                "leftCard" to slotToCardId[leftSlotIdx],
                "rightCard" to slotToCardId[rightSlotIdx],
                "reason" to reason,
                "fromType" to fromType,
                "toType" to toType,
            ),
        )
    }

    private fun updateGhostOutlineEntity(bp: ApprenticeBlueprint, completed: Boolean) {
        val ghost: GhostTargetSpec = bp.ghost
        val def = CardCatalog.byId(ghost.definitionId)
        val show = !completed && def != null && !freeWorkbenchMode
        ghostEntity?.enabled = show
        if (show) {
            val nonNullDef = requireNotNull(def)
            val w = board.boardToWorld(ghost.boardX, ghost.boardY, layer = 0, extraZ = -0.004f)
            ghostEntity?.components?.get<TransformComponent>()?.apply {
                position = Vector3(w.x, w.y, w.z)
                eulerAngles = EulerAngles(0f, 0f, 0f)
            }
            ghostState.value = GhostBlueprintUiState(
                visible = true,
                targetDefId = nonNullDef.id,
                targetTitle = nonNullDef.title,
                tenonType = nonNullDef.primaryTenonGroup,
                hintZh = bp.hintZh,
                blueprintIndex = bp.index,
            )
        } else {
            ghostState.value = GhostBlueprintUiState(visible = false)
        }
    }

    private fun dispatchCausalWave(
        evaluatedOrder: List<String>,
        editedSlotIndex: Int = -1,
        editedRowIndex: Int = -1,
    ) {
        if (evaluatedOrder.isEmpty()) return
        val hopDepths = graph.computeHopDepths(evaluatedOrder)
        causalWaveSeq++
        for (cid in evaluatedOrder) {
            val s = cardIdToSlot[cid] ?: continue
            if (s !in 0 until MAX_CARD_SLOTS) continue
            val hop = hopDepths[cid] ?: 0
            slotCausalToken[s] = causalWaveSeq
            slotCausalDelayMs[s] = (hop * 95).coerceAtMost(420)
            slotEditedRowIdx[s] = if (s == editedSlotIndex) editedRowIndex else -1
        }
        val hasImageUpdate = evaluatedOrder.any { id ->
            val node = graph.nodes[id]
            node?.definition?.id == CardCatalog.SINK_POSTER || graph.outputOf(id) is DataValue.ImageVal
        }
        scene3d.triggerCausalEdgeWave(
            evaluatedOrder = evaluatedOrder,
            hopDepths = hopDepths,
            edges = graph.edges,
            cardIdToSlot = cardIdToSlot,
            hasImageUpdate = hasImageUpdate,
        )
    }

    private fun refreshAffectedUi(evaluatedOrder: List<String>, statusZh: String? = null) {
        revisionCounter++
        if (evaluatedOrder.isEmpty()) {
            for (i in 0 until MAX_CARD_SLOTS) refreshSlotUi(i)
        } else {
            for (cid in evaluatedOrder) {
                cardIdToSlot[cid]?.let { slotIdx ->
                    if (!hiddenSlotMask[slotIdx]) refreshSlotUi(slotIdx)
                }
            }
        }
        refreshRoomWidgets()
        refreshPlinthNameplate()
        refreshDockAndDrawerUi(statusOverride = statusZh)
    }

    private fun refreshAllUi(statusZh: String? = null) {
        revisionCounter++
        for (i in 0 until MAX_CARD_SLOTS) refreshSlotUi(i)
        refreshRoomWidgets()
        refreshPlinthNameplate()
        refreshDockAndDrawerUi(statusOverride = statusZh)
    }

    private fun refreshPlinthNameplate() {
        val lock = graph.luBanLock
        val show = luBanFoldProgress > 0.02f || luBanCycleActive || lock?.isCollapsed == true
        plinthNameplateEntity?.enabled = show
        if (show) {
            plinthNameplateEntity?.components?.get<TransformComponent>()?.apply {
                // Compact 0.26m brass gallery plaque offset left (-0.79m) to keep > +0.032 perspective clearance from Dock
                position = Vector3(PLINTH_NAMEPLATE_WORLD_X, PLINTH_NAMEPLATE_WORLD_Y, PLINTH_NAMEPLATE_WORLD_Z)
                eulerAngles = EulerAngles(PLINTH_NAMEPLATE_PITCH_DEG, 0f, 0f)
                scaleVector = Vector3(1f, 1f, 1f)
            }
            val memberCount = lock?.memberNodeIds?.size ?: luBanMemberIds.size.takeIf { it > 0 } ?: 8
            val countZh = when (memberCount) {
                3 -> "三"
                6 -> "六"
                8 -> "八"
                else -> memberCount.toString()
            }
            val (title, sub, active) = when {
                lock?.isCollapsed == true && luBanFoldProgress > 0.7f ->
                    Triple("${countZh}卡运转中", "实时驱动壁画", true)
                luBanFoldTarget > 0.5f ->
                    Triple("逐榫收拢中", "${countZh}卡归位展台", true)
                luBanCycleActive ->
                    Triple("${countZh}卡运转中", "展台循环联动", true)
                else ->
                    Triple("鲁班锁展台", "轻点收拢入榫", false)
            }
            plinthNameplateState.value = PlinthNameplateUiState(
                visible = true,
                title = title,
                subtitle = sub,
                isActiveRunning = active,
                pulseOn = nameplatePulseToggle,
            )
        } else {
            plinthNameplateState.value = plinthNameplateState.value.copy(visible = false)
        }
    }

    private fun refreshSlotUi(slotIndex: Int) {
        val cid = slotToCardId.getOrNull(slotIndex)
        val node = cid?.let { graph.nodes[it] }
        if (node == null) {
            slotStates[slotIndex].value = null
            return
        }
        val out = graph.outputOf(node.instanceId)
        val isStale = out is DataValue.Stale
        scene3d.bindSlotPorts(
            slotIdx = slotIndex,
            inputPorts = node.definition.inputPorts,
            outputType = node.definition.outputType,
            isStale = isStale,
            panelScale = currentScale[slotIndex],
        )
        val paramLabel = node.definition.defaultParam?.let { p ->
            "${p.labelZh}:${p.formatDisplay(node.paramValue)}"
        }
        slotStates[slotIndex].value = CardSlotUiState(
            slotIndex = slotIndex,
            instanceId = node.instanceId,
            definitionId = node.definition.id,
            title = node.definition.title,
            inputPorts = node.definition.inputPorts,
            inputPortLabels = node.definition.inputPortLabels,
            outputType = node.definition.outputType,
            paramLabel = paramLabel,
            paramValue = node.paramValue,
            secondaryParam = node.secondaryParam,
            editableRows = node.editableRows.toList(),
            clockSeconds = node.clockSeconds,
            output = out,
            isStale = isStale,
            isRepelled = repelledSlots.containsKey(slotIndex),
            isCompound = node.definition.isCompound,
            revision = revisionCounter,
            causalPulseToken = slotCausalToken[slotIndex],
            causalPulseDelayMs = slotCausalDelayMs[slotIndex],
            lastEditedRowIndex = slotEditedRowIdx[slotIndex],
        )
    }

    private fun refreshRoomWidgets() {
        // 1. Wall Poster Room Widget (NEVER behind its own cards — offset upper-right x=+0.66, y=1.84, z=-1.46)
        val posterNode = graph.nodes.values.lastOrNull { it.definition.id == CardCatalog.SINK_POSTER }
        val posterImg = posterNode?.let { graph.outputOf(it.instanceId) as? DataValue.ImageVal }
        applyWidgetTransform(WIDGET_POSTER, wallPosterEntity, visible = posterImg != null)
        if (posterImg != null) {
            val title = when (posterImg.paletteName) {
                "暮霞" -> "暮霞万花 · 02"
                "青墨" -> "青墨万花 · 03"
                "紫微" -> "紫微万花 · 04"
                else -> "翡翠万花 · 01"
            }
            val drivenByLock = (graph.luBanLock?.isCollapsed == true)
            wallPosterState.value = WallPosterWidgetUiState(
                visible = true,
                image = posterImg,
                title = title,
                subtitle = if (drivenByLock) "鲁班锁实时驱动 · ${posterImg.symmetryFolds}瓣" else "SUNMAO · ${posterImg.symmetryFolds}瓣对称",
                drivenByLuBanLock = drivenByLock,
            )
        } else {
            wallPosterState.value = wallPosterState.value.copy(visible = false)
        }

        // 2. Desk Gauge Room Widget (front-left desk plane)
        val gaugeNode = graph.nodes.values.lastOrNull { it.definition.id == CardCatalog.SINK_GAUGE }
        val gaugeNum = gaugeNode?.let { graph.outputOf(it.instanceId) as? DataValue.NumberVal }
        applyWidgetTransform(WIDGET_GAUGE, deskGaugeEntity, visible = gaugeNum != null)
        if (gaugeNum != null) {
            deskGaugeState.value = DeskGaugeWidgetUiState(
                visible = true,
                value = gaugeNum.value,
                unit = gaugeNum.unit,
                label = gaugeNum.label.ifBlank { "桌面表盘" },
                minHint = gaugeNum.minHint,
                maxHint = gaugeNum.maxHint.coerceAtLeast(gaugeNum.value.coerceAtLeast(10.0)),
            )
        } else {
            deskGaugeState.value = deskGaugeState.value.copy(visible = false)
        }

        // 3. Receipt Strip Room Widget (front-right desk edge)
        val receiptNode = graph.nodes.values.lastOrNull { it.definition.id == CardCatalog.SINK_RECEIPT }
        val receiptTable = receiptNode?.let { graph.outputOf(it.instanceId) as? DataValue.Table }
        applyWidgetTransform(WIDGET_RECEIPT, receiptWidgetEntity, visible = receiptTable != null)
        if (receiptTable != null) {
            val lCol = receiptTable.labelColumn.ifBlank { receiptTable.columns.firstOrNull().orEmpty() }
            val vCol = receiptTable.valueColumn.ifBlank { receiptTable.columns.lastOrNull().orEmpty() }
            val sum = receiptTable.rows.sumOf { it[vCol]?.replace("¥", "")?.toDoubleOrNull() ?: 0.0 }
            val rows = receiptTable.rows.take(5).map { r -> r[lCol].orEmpty() to "¥${r[vCol].orEmpty()}" }
            receiptWidgetState.value = ReceiptWidgetUiState(
                visible = true,
                headline = "共 ${receiptTable.rows.size} 项 · 实付 ¥${"%.0f".format(sum)}",
                items = rows,
                droppedCount = receiptTable.filteredOutRows.size,
            )
        } else {
            receiptWidgetState.value = receiptWidgetState.value.copy(visible = false)
        }

        // 4. Wood Chime Room Widget (upper-left acoustic marimba bar — unified display, lit bar & audio index!)
        val chimeNode = graph.nodes.values.lastOrNull { it.definition.id == CardCatalog.SINK_CHIME }
        val chimeNum = chimeNode?.let { graph.outputOf(it.instanceId) as? DataValue.NumberVal }
        applyWidgetTransform(WIDGET_CHIME, woodChimeEntity, visible = chimeNum != null)
        if (chimeNum != null) {
            val noteIndex = CardCatalog.resolveChimeNoteIndex(chimeNum)
            val barIdx = CardCatalog.resolveChimeBarIndex(noteIndex)
            if (chimeNum.value != lastChimeValue || noteIndex != lastChimeNoteIndex) {
                lastChimeValue = chimeNum.value
                lastChimeNoteIndex = noteIndex
                chimePulseCounter++
                audio.playWoodChimeNote(noteIndex)
            }
            val freq = chimeNum.label.removeSuffix("Hz").toDoubleOrNull()
                ?: CardCatalog.pentatonicNotes[noteIndex].second
            woodChimeState.value = WoodChimeWidgetUiState(
                visible = true,
                noteName = chimeNum.unit.ifBlank { CardCatalog.pentatonicNotes[noteIndex].first },
                freqHz = freq,
                activeBarIndex = barIdx,
                pulseCounter = chimePulseCounter,
            )
        } else {
            woodChimeState.value = woodChimeState.value.copy(visible = false)
        }
    }

    private fun applyWidgetTransform(id: String, entity: Entity?, visible: Boolean) {
        val prev = widgetPoses[id] ?: return
        val updated = prev.copy(visible = visible)
        widgetPoses[id] = updated
        entity?.enabled = visible
        if (visible) {
            entity?.components?.get<TransformComponent>()?.apply {
                position = Vector3(updated.x, updated.y, updated.z)
                eulerAngles = EulerAngles(updated.pitchDeg, 0f, 0f)
                scaleVector = Vector3(updated.scale, updated.scale, 1f)
            }
        }
    }

    private fun refreshDockAndDrawerUi(statusOverride: String? = null) {
        val bp = ApprenticeBlueprints.byIndex(activeBlueprintIndex)
        val templateTitle = activeTemplateId?.let { ApprenticeBlueprints.templateById(it)?.titleZh }
        dockState.value = DockUiState(
            activeBlueprintIndex = activeBlueprintIndex,
            activeBlueprintTitle = templateTitle ?: if (freeWorkbenchMode) "自由工坊 · 八卡鲁班" else bp.titleZh,
            completedCount = completedBlueprints.size,
            drawerOpen = drawerOpen,
            unlockAllMode = unlockAllMode,
            isEightCardDagActive = freeWorkbenchMode && activeTemplateId == null,
            isLuBanCollapsed = luBanFoldTarget > 0.5f || graph.luBanLock?.isCollapsed == true,
            isLuBanCycleRunning = luBanCycleActive,
            activeCardCount = graph.nodes.size,
            activeEdgeCount = graph.edges.size,
            statusZh = statusOverride ?: dockState.value.statusZh,
            evalMs = graph.lastEvalDurationMs,
        )
        drawerState.value = ToolChestDrawerUiState(
            visible = drawerOpen,
            unlockedCardIds = unlockedCardIds.toSet(),
            unlockAllMode = unlockAllMode,
            activeBlueprintIndex = activeBlueprintIndex,
            completedBlueprints = completedBlueprints.toSet(),
            savedCompoundCards = savedCompoundCards.toList(),
        )
    }

    private fun captureWorkbenchState(): PersistedWorkbenchState {
        snapshotCurrentRigPoses()
        val poseMap = savedCardPoses.mapValues { (_, p) -> SavedCardPose(p.x, p.y, p.layer, p.rollDeg) }
        return SunMaoStateCodec.captureFromGraph(
            graph = graph,
            cardPoses = poseMap,
            widgetPoses = widgetPoses.toMap(),
            activeBlueprintIndex = activeBlueprintIndex,
            completedBlueprints = completedBlueprints.toSet(),
            unlockedCardIds = unlockedCardIds.toSet(),
            unlockAllMode = unlockAllMode,
            savedCompoundCards = savedCompoundCards.toList(),
        )
    }

    private fun persistWorkbenchState() {
        stateStore.save(captureWorkbenchState())
    }

    private fun resolveExportDirectory(): File? {
        if (!SpatialApplication.hasContext()) return null
        val ctx = SpatialApplication.appContext
        val external = runCatching { ctx.getExternalFilesDir("exports") }.getOrNull()
        return external ?: File(ctx.filesDir, "exports")
    }

    private fun copyTextToClipboardBestEffort(label: String, text: String): Boolean {
        if (!SpatialApplication.hasContext()) return false
        return runCatching {
            val cm = SpatialApplication.appContext.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                ?: return@runCatching false
            cm.setPrimaryClip(ClipData.newPlainText(label, text))
            true
        }.getOrDefault(false)
    }

    private fun rebuildRigRegistrations() {
        val root = rootEntity ?: return
        val content = viewContent ?: return
        rig.clear()

        for (i in 0 until MAX_CARD_SLOTS) {
            val entity = slotEntities.getOrNull(i) ?: continue
            val cardId = slotToCardId[i]
            val node = cardId?.let { graph.nodes[it] }
            if (node == null) {
                entity.enabled = false
                entity.removeFromParent()
                slotStates[i].value = null
            } else {
                entity.enabled = !hiddenSlotMask[i]
                entity.removeFromParent()
                val pose = savedCardPoses[cardId] ?: PanelPose2D(0f, 0.08f, 0, 0f)
                rig.register(
                    id = SunMao3DScene.slotId(i),
                    entity = entity,
                    width = CARD_WIDTH_M,
                    height = CARD_HEIGHT_M,
                    initialPose = pose,
                    rootParent = root,
                    content = content,
                    semanticId = "sunmao.card_$i",
                    label = node.definition.title,
                    movable = true,
                    rotatable = false,
                )
            }
        }
    }

    private fun snapshotCurrentRigPoses() {
        for (i in 0 until MAX_CARD_SLOTS) {
            val cid = slotToCardId[i] ?: continue
            val pose = rig.get(SunMao3DScene.slotId(i))?.targetPose ?: continue
            savedCardPoses[cid] = pose
        }
    }

    private fun isWithinConnectionRange(left: PanelRect, right: PanelRect, maxGap: Float): Boolean {
        val leftRightEdge = left.pose.x + left.width * 0.5f
        val rightLeftEdge = right.pose.x - right.width * 0.5f
        val gap = abs(rightLeftEdge - leftRightEdge)
        val dy = abs(right.pose.y - left.pose.y)
        return gap <= maxGap && dy <= CARD_HEIGHT_M * 0.65f
    }

    /** Wall Poster is rendered exclusively as a clean offset Room Widget so it is never hidden behind cards. */
    private fun isWallWidgetOnlyNode(defId: String): Boolean = defId == CardCatalog.SINK_POSTER

    private fun clearSlotMappings() {
        for (i in 0 until MAX_CARD_SLOTS) {
            slotToCardId[i] = null
            slotCausalToken[i] = 0L
            slotCausalDelayMs[i] = 0
            slotEditedRowIdx[i] = -1
        }
        cardIdToSlot.clear()
        lastChimeValue = Double.NaN
        lastChimeNoteIndex = -1
    }

    private fun firstFreeSlot(): Int? = (0 until MAX_CARD_SLOTS).firstOrNull { slotToCardId[it] == null }

    private fun allocateSlot(cardId: String): Int? {
        val idx = firstFreeSlot() ?: return null
        bindSlot(idx, cardId)
        return idx
    }

    private fun bindSlot(slotIdx: Int, cardId: String) {
        slotToCardId[slotIdx] = cardId
        cardIdToSlot[cardId] = slotIdx
    }

    private fun parseSlotIndex(slotId: String): Int? =
        slotId.removePrefix("card_slot_").toIntOrNull()

    private fun formatMs(ms: Double): String = "%.2fms".format(ms)
    private fun round2(v: Double): Double = kotlin.math.round(v * 100.0) / 100.0

    companion object {
        const val WIDGET_POSTER = "widget_wall_poster"
        const val WIDGET_GAUGE = "widget_desk_gauge"
        const val WIDGET_RECEIPT = "widget_receipt_strip"
        const val WIDGET_CHIME = "widget_wood_chime"

        val DEFAULT_WIDGET_POSES: Map<String, SavedWidgetPose> = linkedMapOf(
            WIDGET_POSTER to SavedWidgetPose(WIDGET_POSTER, x = 0.84f, y = 1.98f, z = -1.46f, pitchDeg = 0f, scale = 1.28f, visible = false),
            WIDGET_GAUGE to SavedWidgetPose(WIDGET_GAUGE, x = -0.76f, y = 1.18f, z = -1.10f, pitchDeg = -18f, scale = 0.98f, visible = false),
            WIDGET_RECEIPT to SavedWidgetPose(WIDGET_RECEIPT, x = 0.84f, y = 1.17f, z = -1.14f, pitchDeg = -12f, scale = 0.96f, visible = false),
            WIDGET_CHIME to SavedWidgetPose(WIDGET_CHIME, x = -0.80f, y = 2.04f, z = -1.40f, pitchDeg = 0f, scale = 1.24f, visible = false),
        )
    }
}
