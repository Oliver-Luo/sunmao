package com.oliverluo.sunmao.scene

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
import com.oliverluo.sunmao.graph.GhostTargetSpec
import com.oliverluo.sunmao.graph.PortType
import com.oliverluo.sunmao.graph.SavedCardPose
import com.oliverluo.sunmao.graph.SavedWidgetPose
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
    val revision: Long,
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
    val activeBarIndex: Int = 5,
    val pulseCounter: Long = 0L,
)

data class DockUiState(
    val activeBlueprintIndex: Int = 1,
    val activeBlueprintTitle: String = "图谱01 · 旋钮定表",
    val completedCount: Int = 0,
    val drawerOpen: Boolean = false,
    val unlockAllMode: Boolean = false,
    val isLuBanCollapsed: Boolean = false,
    val activeCardCount: Int = 0,
    val activeEdgeCount: Int = 0,
    val statusZh: String = "拖动或轻点幽灵框完成首张图谱",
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

    private var rootEntity: Entity? = null
    private var viewContent: SpatialViewContent? = null
    private val slotEntities = ArrayList<Entity>(MAX_CARD_SLOTS)
    private var drawerEntity: Entity? = null
    private var ghostEntity: Entity? = null
    private var wallPosterEntity: Entity? = null
    private var deskGaugeEntity: Entity? = null
    private var receiptWidgetEntity: Entity? = null
    private var woodChimeEntity: Entity? = null

    private val slotToCardId = arrayOfNulls<String>(MAX_CARD_SLOTS)
    private val cardIdToSlot = LinkedHashMap<String, Int>()
    private val savedCardPoses = HashMap<String, PanelPose2D>()

    // Per-slot visual override arrays (zero allocations per frame)
    private val currentScale = FloatArray(MAX_CARD_SLOTS) { 1f }
    private val currentExtraZ = FloatArray(MAX_CARD_SLOTS) { 0f }
    private val currentExtraY = FloatArray(MAX_CARD_SLOTS) { 0f }
    private val hiddenSlotMask = BooleanArray(MAX_CARD_SLOTS)

    // Default non-overlapping Room Widget poses (offset clearly away from workbench chain!)
    private val widgetPoses = linkedMapOf(
        WIDGET_POSTER to SavedWidgetPose(WIDGET_POSTER, x = 0.68f, y = 1.84f, z = -1.46f, pitchDeg = 0f, scale = 1.32f, visible = false),
        WIDGET_GAUGE to SavedWidgetPose(WIDGET_GAUGE, x = -0.60f, y = 1.24f, z = -1.00f, pitchDeg = -18f, scale = 1.0f, visible = false),
        WIDGET_RECEIPT to SavedWidgetPose(WIDGET_RECEIPT, x = 0.60f, y = 1.26f, z = -1.02f, pitchDeg = -12f, scale = 1.0f, visible = false),
        WIDGET_CHIME to SavedWidgetPose(WIDGET_CHIME, x = -0.78f, y = 1.96f, z = -1.42f, pitchDeg = 0f, scale = 1.0f, visible = false),
    )

    // Apprentice Blueprint & Tool-Chest progression
    private var activeBlueprintIndex: Int = 1
    private val completedBlueprints = LinkedHashSet<Int>()
    private val unlockedCardIds = LinkedHashSet<String>(ApprenticeBlueprints.starterUnlockedCardIds)
    private var unlockAllMode: Boolean = false
    private var drawerOpen: Boolean = false
    private var freeWorkbenchMode: Boolean = false

    // Lu Ban Lock smooth knock-by-knock animation state (seated center-left on shelf at y=1.38m, z=-1.30m)
    private var luBanFoldProgress: Float = 0f
    private var luBanFoldTarget: Float = 0f
    private var luBanMemberIds: List<String> = emptyList()
    private var luBanKnocksPlayed: Int = 0
    private var luBanShelfWorldPos: Vector3 = Vector3(-0.34f, 1.38f, -1.30f)

    // Live clock/timer tick accumulator (runs at 2Hz for organic marimba + live wall poster)
    private var liveTickAccum: Float = 0f
    private var chimePulseCounter: Long = 0L
    private var lastChimeValue: Double = Double.NaN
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
        stepLuBanLockAnimation(dt)
        stepLiveClockAndTimers(dt)

        val wallPose = widgetPoses[WIDGET_POSTER]
        val wallPos = if (wallPose != null && wallPose.visible) {
            Vector3(wallPose.x, wallPose.y, wallPose.z)
        } else {
            null
        }
        scene3d.tick(
            dt = dt,
            edges = graph.edges,
            cardIdToSlot = cardIdToSlot,
            hiddenSlotMask = hiddenSlotMask,
            slotScales = currentScale,
            slotExtraZ = currentExtraZ,
            slotExtraY = currentExtraY,
            rig = rig,
            luBanVisible = luBanFoldProgress > 0.02f,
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
    ) {
        rootEntity = root
        viewContent = content
        drawerEntity = drawer
        ghostEntity = ghost
        wallPosterEntity = wallPoster
        deskGaugeEntity = deskGauge
        receiptWidgetEntity = receiptWidget
        woodChimeEntity = woodChime

        slotEntities.clear()
        slotEntities.addAll(panels.take(MAX_CARD_SLOTS))
        for (entity in slotEntities) entity.enabled = false

        drawerEntity?.enabled = false
        ghostEntity?.enabled = false
        wallPosterEntity?.enabled = false
        deskGaugeEntity?.enabled = false
        receiptWidgetEntity?.enabled = false
        woodChimeEntity?.enabled = false

        scene3d.attachToScene(root, slotEntities)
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
                loadBlueprint(1, persist = true)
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
            unlockedCardIds.clear()
            unlockedCardIds.addAll(ApprenticeBlueprints.starterUnlockedCardIds)
            unlockAllMode = false
        }
        if (cmd.unlockAll) {
            unlockAllMode = true
            unlockedCardIds.addAll(CardCatalog.allDefinitions.map { it.id })
        }
        when {
            cmd.roadshow == "luban" -> loadLuBanRoadshow(autoFold = false)
            cmd.roadshow == "luban_folded" -> loadLuBanRoadshow(autoFold = true)
            cmd.blueprintIndex != null -> loadBlueprint(cmd.blueprintIndex, persist = true)
            else -> {
                val restored = if (!cmd.clearSave) stateStore.load() else null
                if (restored != null && restored.nodes.isNotEmpty()) {
                    restorePersistedWorkbench(restored)
                } else {
                    loadBlueprint(1, persist = true)
                }
            }
        }
        when (cmd.demo) {
            "drawer" -> setDrawerOpen(true)
            "fold" -> if (luBanFoldTarget < 0.5f) toggleLuBanLock()
            "unfold" -> if (luBanFoldTarget >= 0.5f) toggleLuBanLock()
            "repel" -> triggerRepulsionDemo()
        }
    }

    private fun restorePersistedWorkbench(state: com.oliverluo.sunmao.graph.PersistedWorkbenchState) {
        activeBlueprintIndex = state.activeBlueprintIndex.coerceIn(1, 12)
        completedBlueprints.clear()
        completedBlueprints.addAll(state.completedBlueprints)
        unlockedCardIds.clear()
        unlockedCardIds.addAll(ApprenticeBlueprints.starterUnlockedCardIds)
        unlockedCardIds.addAll(state.unlockedCardIds)
        unlockAllMode = state.unlockAllMode

        for ((id, pose) in state.widgetPoses) {
            if (widgetPoses.containsKey(id)) {
                widgetPoses[id] = pose
            }
        }

        clearSlotMappings()
        savedCardPoses.clear()
        SunMaoStateCodec.restoreIntoGraph(state, graph)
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
                luBanShelfWorldPos = Vector3(lock.shelfX, board.centerY + lock.shelfY, -1.30f)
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
                    "blueprint" to activeBlueprintIndex,
                    "hash" to hash.take(16),
                ),
            )
        } finally {
            isInternalPoseUpdate = false
        }
    }

    /** Loads one of the 12 progressive Apprentice Blueprints with its semi-transparent ghost outline. */
    fun loadBlueprint(index: Int, persist: Boolean = true) {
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
        val next = if (activeBlueprintIndex >= 12) 1 else activeBlueprintIndex + 1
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
            cardIdToSlot[node.instanceId]?.let { s ->
                rig.get(SunMao3DScene.slotId(s))?.kickRecoil(1f, 0f, meters = 0.004f)
            }
            audio.playMortiseSnap(def.primaryTenonGroup)
            checkAndCelebrateBlueprintCompletion(evalMs)
            refreshAllUi()
            persistWorkbenchState()
        } finally {
            isInternalPoseUpdate = false
        }
    }

    /**
     * Loads the rehearsed 90s Signature Moment: an 8-card live branching + merging DAG
     * (Clock + Dial -> dual Noise -> Kaleidoscope -> 2-in Image Blend + Wood Chime)
     * feeding a lasting Wall Poster widget offset cleanly on the bedroom wall.
     */
    fun loadLuBanRoadshow(autoFold: Boolean = false) {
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
            refreshAllUi(statusZh = "八卡实时有向无环图已就绪 · 轻点「鲁班锁」折叠 (${formatMs(evalMs)})")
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
     * Signature Moment: Collapses the running 8-card DAG knock-by-knock into a palm-sized 3D
     * interlocking Lu Ban Lock block on the shelf while the Wall Poster keeps updating live,
     * OR explodes the Lu Ban Lock back into the live running 8-card DAG in mid-air!
     */
    fun toggleLuBanLock() {
        if (luBanFoldTarget > 0.5f || graph.luBanLock?.isCollapsed == true) {
            val restoredIds = graph.expandLuBanLock()
            luBanFoldTarget = 0f
            luBanKnocksPlayed = 0
            for (cid in restoredIds) {
                val s = cardIdToSlot[cid] ?: continue
                hiddenSlotMask[s] = false
                slotEntities.getOrNull(s)?.enabled = true
            }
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
            persistWorkbenchState()
            return
        }

        // If workbench has fewer than 3 foldable cards, seamlessly load the 8-card Lu Ban DAG first!
        var candidates = graph.findLuBanCandidateNodes()
        if (candidates.size < 3) {
            loadLuBanRoadshow(autoFold = false)
            candidates = graph.findLuBanCandidateNodes()
        }
        if (candidates.size < 2) return

        snapshotCurrentRigPoses()
        val ok = graph.collapseToLuBanLock(
            memberNodeIds = candidates,
            name = "八卡鲁班锁",
            shelfX = -0.34f,
            shelfY = -0.12f,
        )
        if (!ok) return

        luBanMemberIds = candidates
        luBanShelfWorldPos = Vector3(-0.34f, board.centerY - 0.12f, -1.30f)
        luBanFoldTarget = 1f
        luBanKnocksPlayed = 0
        setDrawerOpen(false)
        ghostEntity?.enabled = false
        ghostState.value = GhostBlueprintUiState(visible = false)

        audio.playLuBanKnock(0, unfolding = false)
        refreshAllUi(statusZh = "鲁班锁折叠 ${candidates.size} 卡入榫 · 墙面壁画仍持续实时更新")
        SpatialProbe.emit(
            app = "sunmao",
            event = "LUBAN_COLLAPSED",
            fields = mapOf(
                "foldedCount" to candidates.size,
                "wallPosterLive" to (widgetPoses[WIDGET_POSTER]?.visible == true),
            ),
        )
        persistWorkbenchState()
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
            statusOverride = if (unlockAllMode) "自由工坊已解锁全部 18 张榫卯卡片" else "已切回学徒渐进解锁模式",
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
            refreshDockAndDrawerUi(statusOverride = "工坊已达 12 卡上限 · 可先折入鲁班锁或重置")
            return
        }

        snapshotCurrentRigPoses()
        val node = graph.addCard(def)
        bindSlot(slotIdx, node.instanceId)
        hiddenSlotMask[slotIdx] = false
        currentScale[slotIdx] = 1f

        val col = slotIdx % 4
        val row = slotIdx / 4
        val spawnX = (-0.48f + col * 0.32f).coerceIn(-0.72f, 0.72f)
        val spawnY = (0.16f - row * 0.28f).coerceIn(-0.24f, 0.28f)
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
        if (freeWorkbenchMode) {
            loadLuBanRoadshow(autoFold = false)
        } else {
            loadBlueprint(activeBlueprintIndex, persist = true)
        }
    }

    // ---- Live Source Interactions ----

    fun adjustDial(slotIndex: Int, delta: Double) {
        val cid = slotToCardId.getOrNull(slotIndex) ?: return
        val node = graph.nodes[cid] ?: return
        val next = (node.paramValue + delta).coerceIn(0.0, 100.0)
        val evalMs = graph.setParam(cid, next)
        rig.get(SunMao3DScene.slotId(slotIndex))?.kickRecoil(0f, 1f, meters = 0.002f)
        audio.playMarimbaPulse(next.toInt() / 5, PortType.NUMBER)
        refreshAllUi(statusZh = "${node.definition.title} → ${next.toInt()} (${formatMs(evalMs)})")
        persistWorkbenchState()
    }

    fun toggleTimerRunning(slotIndex: Int) {
        val cid = slotToCardId.getOrNull(slotIndex) ?: return
        val node = graph.nodes[cid] ?: return
        val nextRunning = if (node.secondaryParam >= 0.5) 0.0 else 1.0
        graph.setSecondaryParam(cid, nextRunning)
        audio.playMortiseSnap(PortType.NUMBER)
        refreshAllUi(statusZh = if (nextRunning >= 0.5) "番茄钟已开始倒计时" else "番茄钟已暂停")
        persistWorkbenchState()
    }

    fun resetTimer(slotIndex: Int) {
        val cid = slotToCardId.getOrNull(slotIndex) ?: return
        val node = graph.nodes[cid] ?: return
        node.clockSeconds = 0.0
        graph.setSecondaryParam(cid, 1.0)
        audio.playDetachTick()
        refreshAllUi(statusZh = "番茄钟已重置")
        persistWorkbenchState()
    }

    fun adjustTableRow(slotIndex: Int, rowIndex: Int, delta: Double) {
        val cid = slotToCardId.getOrNull(slotIndex) ?: return
        val evalMs = graph.updateTableRowAmount(cid, rowIndex, delta)
        rig.get(SunMao3DScene.slotId(slotIndex))?.kickRecoil(0f, 1f, meters = 0.002f)
        audio.playMarimbaPulse(rowIndex, PortType.TABLE)
        refreshAllUi(statusZh = "已修改记账表第 ${rowIndex + 1} 行 (${formatMs(evalMs)})")
        persistWorkbenchState()
    }

    fun cycleCardParam(slotIndex: Int) {
        val cid = slotToCardId.getOrNull(slotIndex) ?: return
        val node = graph.nodes[cid] ?: return
        val evalMs = graph.cycleParam(cid)
        val display = node.definition.defaultParam?.formatDisplay(node.paramValue) ?: ""
        rig.get(SunMao3DScene.slotId(slotIndex))?.kickRecoil(0f, 1f, meters = 0.002f)
        audio.playMortiseSnap(node.definition.primaryTenonGroup)
        refreshAllUi(statusZh = "${node.definition.title} → $display (${formatMs(evalMs)})")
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

    private fun stepLiveClockAndTimers(dt: Float) {
        liveTickAccum += dt
        if (liveTickAccum < 0.50f) return
        val stepSec = liveTickAccum.toDouble()
        liveTickAccum = 0f

        val pulsed = graph.advanceLiveTime(stepSec)
        if (pulsed.isEmpty()) return

        scene3d.pulseLuBanHeart()

        // Organic marimba tick cascading through evaluated cards
        val leadNode = graph.nodes[pulsed.last()]
        if (leadNode != null) {
            audio.playMarimbaPulse(pulsed.size, leadNode.definition.primaryTenonGroup)
        }

        // Refresh only pulsed slots + lasting room widgets (Wall Poster updates live even when folded!)
        for (cid in pulsed) {
            cardIdToSlot[cid]?.let { slotIdx ->
                if (!hiddenSlotMask[slotIdx]) refreshSlotUi(slotIdx)
            }
        }
        refreshRoomWidgets()
    }

    private fun stepLuBanLockAnimation(dt: Float) {
        val diff = luBanFoldTarget - luBanFoldProgress
        if (abs(diff) < 1e-4f) {
            if (luBanFoldTarget >= 0.99f && luBanFoldProgress != 1f) {
                luBanFoldProgress = 1f
                applyLuBanFoldVisuals(1f)
            } else if (luBanFoldTarget <= 0.01f && luBanFoldProgress != 0f) {
                luBanFoldProgress = 0f
                applyLuBanFoldVisuals(0f)
            }
            return
        }
        // Knock-by-knock cadence over ~1.1s for 8 cards
        val speed = if (diff > 0f) 0.95f else 1.35f
        luBanFoldProgress = (luBanFoldProgress + (if (diff > 0f) speed else -speed) * dt).coerceIn(0f, 1f)

        val total = luBanMemberIds.size.coerceAtLeast(1)
        val stepReached = (luBanFoldProgress * total).toInt().coerceIn(0, total)
        if (diff > 0f && stepReached > luBanKnocksPlayed) {
            luBanKnocksPlayed = stepReached
            audio.playLuBanKnock(stepReached, unfolding = false)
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

            if (localT >= 0.98f) {
                hiddenSlotMask[slotIdx] = true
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
        }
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

    private fun refreshAllUi(statusZh: String? = null) {
        revisionCounter++
        for (i in 0 until MAX_CARD_SLOTS) refreshSlotUi(i)
        refreshRoomWidgets()
        refreshDockAndDrawerUi(statusOverride = statusZh)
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
            revision = revisionCounter,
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

        // 4. Wood Chime Room Widget (upper-left acoustic marimba bar)
        val chimeNode = graph.nodes.values.lastOrNull { it.definition.id == CardCatalog.SINK_CHIME }
        val chimeNum = chimeNode?.let { graph.outputOf(it.instanceId) as? DataValue.NumberVal }
        applyWidgetTransform(WIDGET_CHIME, woodChimeEntity, visible = chimeNum != null)
        if (chimeNum != null) {
            if (chimeNum.value != lastChimeValue) {
                lastChimeValue = chimeNum.value
                chimePulseCounter++
                audio.playWoodChimeSink(chimeNum.value)
            }
            val barIdx = kotlin.math.abs(chimeNum.value.toInt()).mod(5)
            val freq = chimeNum.label.removeSuffix("Hz").toDoubleOrNull() ?: 523.0
            woodChimeState.value = WoodChimeWidgetUiState(
                visible = true,
                noteName = chimeNum.unit.ifBlank { "C5" },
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
        dockState.value = DockUiState(
            activeBlueprintIndex = activeBlueprintIndex,
            activeBlueprintTitle = if (freeWorkbenchMode) "自由工坊 · 八卡鲁班" else bp.titleZh,
            completedCount = completedBlueprints.size,
            drawerOpen = drawerOpen,
            unlockAllMode = unlockAllMode,
            isLuBanCollapsed = luBanFoldTarget > 0.5f || graph.luBanLock?.isCollapsed == true,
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
        )
    }

    private fun persistWorkbenchState() {
        snapshotCurrentRigPoses()
        val poseMap = savedCardPoses.mapValues { (_, p) -> SavedCardPose(p.x, p.y, p.layer, p.rollDeg) }
        val state = SunMaoStateCodec.captureFromGraph(
            graph = graph,
            cardPoses = poseMap,
            widgetPoses = widgetPoses.toMap(),
            activeBlueprintIndex = activeBlueprintIndex,
            completedBlueprints = completedBlueprints.toSet(),
            unlockedCardIds = unlockedCardIds.toSet(),
            unlockAllMode = unlockAllMode,
        )
        stateStore.save(state)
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
        for (i in 0 until MAX_CARD_SLOTS) slotToCardId[i] = null
        cardIdToSlot.clear()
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
    }
}
