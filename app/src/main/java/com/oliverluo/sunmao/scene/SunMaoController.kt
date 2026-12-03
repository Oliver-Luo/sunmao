package com.oliverluo.sunmao.scene

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import com.oliverluo.spatialkit.AdjacencyEvent
import com.oliverluo.spatialkit.BoardSpec
import com.oliverluo.spatialkit.PanelPose2D
import com.oliverluo.spatialkit.PanelRect
import com.oliverluo.spatialkit.PanelRig
import com.oliverluo.spatialkit.SpatialProbe
import com.oliverluo.spatialkit.SpatialTickHub
import com.oliverluo.sunmao.audio.SunMaoAudio
import com.oliverluo.sunmao.graph.CardCatalog
import com.oliverluo.sunmao.graph.CardDefinition
import com.oliverluo.sunmao.graph.ConnectionResult
import com.oliverluo.sunmao.graph.DataValue
import com.oliverluo.sunmao.graph.DataflowGraph
import com.oliverluo.sunmao.graph.FoldResult
import com.oliverluo.sunmao.graph.GraphEdge
import com.oliverluo.sunmao.graph.PortType
import com.oliverluo.sunmao.graph.RecipePreset
import com.oliverluo.sunmao.graph.UnfoldResult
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
    val inputType: PortType?,
    val outputType: PortType?,
    val isFolded: Boolean,
    val foldedMemberCount: Int,
    val paramLabel: String?,
    val output: DataValue,
    val isStale: Boolean,
    val isRepelled: Boolean,
    val isTray: Boolean,
    val isDetachedZ: Boolean,
    val isHeroPoster: Boolean,
    val isReceiptPrinted: Boolean,
    val revision: Long,
)

data class WallPosterUiState(
    val visible: Boolean = false,
    val visual: DataValue.VisualVal? = null,
    val title: String = "翡翠万花 · 01",
    val editionTag: String = "SUNMAO ED. · 8瓣对称",
)

data class PrintedReceiptUiState(
    val visible: Boolean = false,
    val headline: String = "已筛选 4 项 · 实付 ¥443",
    val items: List<Pair<String, String>> = emptyList(),
    val totalFormatted: String = "¥443",
    val rawTotalFormatted: String = "¥493",
)

data class DockUiState(
    val activeRecipeId: String = CardCatalog.RECIPE_POSTER,
    val activeCardCount: Int = 0,
    val activeEdgeCount: Int = 0,
    val canFold: Boolean = false,
    val hasFoldedCard: Boolean = false,
    val isMiddleDetached: Boolean = false,
    val isArtifactActive: Boolean = false,
    val artifactActionLabel: String = "贴墙展出",
    val lastStatusZh: String = "海报工坊 · 4卡咬合实时生成",
    val lastEvalMs: Double = 0.0,
    val savedFoldedTitles: List<String> = emptyList(),
)

/**
 * Central spatial state & interaction orchestrator for P4 SunMao.
 * Bridges pure-Kotlin DataflowGraph, PanelRig, sculpted 3D joinery/particles,
 * angled spare tool tray, +Z detach depth, and real-room hero artifact output.
 */
class SunMaoController {
    val board = BoardSpec(
        centerY = 1.50f,
        baseZ = -1.20f,
        layerSpacing = 0.04f,
        grabLiftZ = 0.02f,
        gridStep = 0.05f,
        halfWidth = 0.94f,
        minY = -0.34f,
        maxY = 0.40f,
        maxLayer = 2,
    )

    val graph = DataflowGraph()
    val audio = SunMaoAudio()
    val scene3d = SunMao3DScene(board)

    // Fine-grained per-slot Compose state (PERF-K012: zero per-frame Compose mutation)
    val slotStates: Array<MutableState<CardSlotUiState?>> =
        Array(MAX_CARD_SLOTS) { mutableStateOf(null) }
    val dockState: MutableState<DockUiState> = mutableStateOf(DockUiState())
    val wallPosterState: MutableState<WallPosterUiState> = mutableStateOf(WallPosterUiState())
    val receiptStripState: MutableState<PrintedReceiptUiState> = mutableStateOf(PrintedReceiptUiState())

    private var rootEntity: Entity? = null
    private var viewContent: SpatialViewContent? = null
    private val slotEntities = ArrayList<Entity>(MAX_CARD_SLOTS)
    private var wallPosterEntity: Entity? = null
    private var receiptStripEntity: Entity? = null

    // Bidirectional slot <-> graph instanceId mapping
    private val slotToCardId = arrayOfNulls<String>(MAX_CARD_SLOTS)
    private val cardIdToSlot = LinkedHashMap<String, Int>()
    private val savedCardPoses = HashMap<String, PanelPose2D>()
    private val trayCardIds = HashSet<String>()

    // Smooth per-slot visual spatial transforms (driven on SpatialTickHub, zero allocations)
    private val currentScale = FloatArray(MAX_CARD_SLOTS) { 1f }
    private val targetScale = FloatArray(MAX_CARD_SLOTS) { 1f }
    private val currentPitch = FloatArray(MAX_CARD_SLOTS) { 0f }
    private val targetPitch = FloatArray(MAX_CARD_SLOTS) { 0f }
    private val currentExtraZ = FloatArray(MAX_CARD_SLOTS) { 0f }
    private val targetExtraZ = FloatArray(MAX_CARD_SLOTS) { 0f }
    private val currentExtraY = FloatArray(MAX_CARD_SLOTS) { 0f }
    private val targetExtraY = FloatArray(MAX_CARD_SLOTS) { 0f }

    // Smooth wall poster & printed receipt animation progress (0 = hidden/retracted, 1 = deployed)
    private var wallPosterProgress: Float = 0f
    private var wallPosterTarget: Float = 0f
    private var receiptStripProgress: Float = 0f
    private var receiptStripTarget: Float = 0f

    private var activeRecipe: RecipePreset = CardCatalog.recipeById(CardCatalog.RECIPE_POSTER)
    private var detachedZCardId: String? = null
    private var detachedSavedEdges: List<GraphEdge> = emptyList()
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
                // Promote tray card to full upright pipeline card once dragged upward
                val slotIdx = parseSlotIndex(handle.id)
                val cid = slotIdx?.let { slotToCardId[it] }
                if (cid != null && cid in trayCardIds && handle.targetPose.y > -0.10f) {
                    trayCardIds.remove(cid)
                    updateSlotTransformTargets(slotIdx)
                }
                reconcileSpatialConnections(movedSlotId = handle.id)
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
        stepSlotSpatialOverrides(dt)
        stepHeroArtifacts(dt)
        scene3d.tick(
            dt = dt,
            edges = graph.edges,
            cardIdToSlot = cardIdToSlot,
            slotScales = currentScale,
            slotExtraZ = currentExtraZ,
            slotExtraY = currentExtraY,
            rig = rig,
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
        wallPoster: Entity?,
        receiptStrip: Entity?,
    ) {
        rootEntity = root
        viewContent = content
        wallPosterEntity = wallPoster
        receiptStripEntity = receiptStrip
        slotEntities.clear()
        slotEntities.addAll(panels.take(MAX_CARD_SLOTS))

        for (entity in slotEntities) {
            entity.enabled = false
        }
        wallPosterEntity?.enabled = false
        receiptStripEntity?.enabled = false

        scene3d.attachToScene(root, slotEntities)
        SpatialTickHub.addFrameListener(frameListener)
        // Default launch directly into Recipe 3 (Poster Studio)
        loadRecipe(CardCatalog.RECIPE_POSTER)
    }

    fun detachScene() {
        SpatialTickHub.removeFrameListener(frameListener)
        rig.clear()
        scene3d.dispose()
        audio.release()
        rootEntity = null
        viewContent = null
        wallPosterEntity = null
        receiptStripEntity = null
        slotEntities.clear()
    }

    fun loadRecipe(recipeId: String) {
        val recipe = CardCatalog.recipeById(recipeId)
        activeRecipe = recipe
        detachedZCardId = null
        detachedSavedEdges = emptyList()
        repelledSlots.clear()
        savedCardPoses.clear()
        trayCardIds.clear()
        retractHeroArtifactsImmediate()

        graph.clear()
        clearSlotMappings()

        isInternalPoseUpdate = true
        try {
            for (placement in recipe.cards) {
                val def = CardCatalog.byId(placement.definitionId) ?: continue
                val node = graph.addCard(def, instanceId = placement.instanceId, initialParam = placement.initialParam)
                val slotIdx = allocateSlot(node.instanceId) ?: break
                savedCardPoses[node.instanceId] = PanelPose2D(placement.boardX, placement.boardY, 0, 0f)
                if (placement.isTray) {
                    trayCardIds.add(node.instanceId)
                }
                val initScale = computeDesiredScale(node.instanceId)
                currentScale[slotIdx] = initScale
                targetScale[slotIdx] = initScale
                val initPitch = if (placement.isTray) -25f else 0f
                currentPitch[slotIdx] = initPitch
                targetPitch[slotIdx] = initPitch
                val initExtraZ = if (placement.isTray) 0.06f else 0f
                currentExtraZ[slotIdx] = initExtraZ
                targetExtraZ[slotIdx] = initExtraZ
                currentExtraY[slotIdx] = 0f
                targetExtraY[slotIdx] = 0f

                scene3d.bindSlotPorts(slotIdx, def.inputType, def.outputType, isStale = false, panelScale = initScale)
            }

            rebuildRigRegistrations()

            for ((fromId, toId) in recipe.initialEdges) {
                graph.connect(fromId, toId)
            }
            val evalMs = graph.evaluate()
            applyAllSlotTransformsImmediate()

            val leadPort = when (recipe.id) {
                CardCatalog.RECIPE_POSTER -> PortType.VISUAL
                else -> PortType.TABLE
            }
            refreshAllUi(statusZh = "${recipe.nameZh} · 已咬合 (${formatMs(evalMs)})")
            SpatialProbe.emit(
                app = "sunmao",
                event = "RECIPE_LOADED",
                fields = mapOf(
                    "recipeId" to recipe.id,
                    "cards" to graph.nodes.size,
                    "edges" to graph.edges.size,
                    "evalMs" to round2(evalMs),
                ),
            )
            emitDownstreamTelemetry("RECIPE_LOADED", evalMs)
            audio.playMortiseSnap(leadPort)
        } finally {
            isInternalPoseUpdate = false
        }
    }

    fun resetCurrentRecipe() {
        loadRecipe(activeRecipe.id)
    }

    fun beginDrag(slotIndex: Int) {
        val sid = SunMao3DScene.slotId(slotIndex)
        lastMovedSlotId = sid
        rig.beginGrab(sid)
    }

    fun dragCardByMeters(slotIndex: Int, dxMeters: Float, dyMeters: Float) {
        val sid = SunMao3DScene.slotId(slotIndex)
        rig.dragByMeters(sid, dxMeters, dyMeters)
    }

    fun endDrag(slotIndex: Int) {
        val sid = SunMao3DScene.slotId(slotIndex)
        lastMovedSlotId = sid
        rig.endGrab(sid)
    }

    fun cycleCardParam(slotIndex: Int) {
        val cardId = slotToCardId.getOrNull(slotIndex) ?: return
        val node = graph.nodes[cardId] ?: return
        val evalMs = graph.cycleParam(cardId)
        val param = node.definition.defaultParam
        val display = param?.formatDisplay(node.paramValue) ?: ""
        rig.get(SunMao3DScene.slotId(slotIndex))?.kickRecoil(0f, 1f, meters = 0.002f)
        audio.playMortiseSnap(node.definition.outputType ?: node.definition.inputType ?: PortType.VISUAL)
        refreshAllUi(statusZh = "${node.definition.title} → $display (${formatMs(evalMs)})")
        emitDownstreamTelemetry("PARAM_TWEAKED", evalMs)
    }

    fun spawnCatalogCard(definitionId: String) {
        val def = CardCatalog.byId(definitionId) ?: return
        spawnCardDefinition(def)
    }

    fun spawnSavedFoldedCard(title: String) {
        val def = graph.savedFoldedDefinitions.firstOrNull { it.title == title } ?: return
        spawnCardDefinition(def)
    }

    private fun spawnCardDefinition(def: CardDefinition) {
        val slotIdx = firstFreeSlot()
        if (slotIdx == null) {
            updateDockStatus("桌面已满 8 张卡 · 可先折叠或重置")
            audio.playRepulsionThud()
            return
        }

        snapshotCurrentRigPoses()
        val node = graph.addCard(def)
        bindSlot(slotIdx, node.instanceId)

        // Place new spare cards cleanly on the lower angled tool tray (70% scale, worldY = 1.32m)
        val trayCount = trayCardIds.size
        val trayX = (-0.36f + (trayCount % 4) * 0.24f).coerceIn(-0.54f, 0.54f)
        savedCardPoses[node.instanceId] = PanelPose2D(trayX, -0.18f, 0, 0f)
        trayCardIds.add(node.instanceId)

        val initScale = computeDesiredScale(node.instanceId)
        currentScale[slotIdx] = initScale
        targetScale[slotIdx] = initScale
        currentPitch[slotIdx] = -25f
        targetPitch[slotIdx] = -25f
        currentExtraZ[slotIdx] = 0.06f
        targetExtraZ[slotIdx] = 0.06f
        currentExtraY[slotIdx] = 0f
        targetExtraY[slotIdx] = 0f

        scene3d.bindSlotPorts(slotIdx, def.inputType, def.outputType, isStale = false, panelScale = initScale)

        isInternalPoseUpdate = true
        try {
            rebuildRigRegistrations()
            val evalMs = graph.evaluate()
            applyAllSlotTransformsImmediate()
            rig.get(SunMao3DScene.slotId(slotIdx))?.kickRecoil(0f, 1f, meters = 0.004f)
            audio.playMortiseSnap(def.outputType ?: def.inputType ?: PortType.TABLE)
            refreshAllUi(statusZh = "已放入备选托盘：${def.title}")
            emitDownstreamTelemetry("CARD_SPAWNED", evalMs)
        } finally {
            isInternalPoseUpdate = false
        }
    }

    /**
     * Context-aware Hero Artifact Output into the real room ("终点出货"):
     * - Recipe 3 (海报工坊): floats a 1.55x museum-framed poster copy onto the real bedroom wall (z=-1.65m, y=1.66m)
     * - Recipe 1 (小票秒出图) / Recipe 2 (行程算预算): extrudes a cream thermal paper receipt strip out of the sink card!
     */
    fun toggleHeroArtifactOutput() {
        if (activeRecipe.id == CardCatalog.RECIPE_POSTER) {
            val nextPinned = wallPosterTarget < 0.5f
            wallPosterTarget = if (nextPinned) 1f else 0f
            if (nextPinned) {
                wallPosterEntity?.enabled = true
                audio.playFoldWhoosh(unfold = false)
                refreshAllUi(statusZh = "海报已贴墙展出 · 实时同步滤镜变化")
                SpatialProbe.emit(
                    app = "sunmao",
                    event = "ARTIFACT_PINNED_TO_WALL",
                    fields = mapOf(
                        "recipeId" to activeRecipe.id,
                        "title" to wallPosterState.value.title,
                        "wallZ" to -1.65,
                        "wallY" to 1.92,
                        "scale" to 1.55,
                    ),
                )
            } else {
                audio.playFoldWhoosh(unfold = true)
                refreshAllUi(statusZh = "已收回墙面海报")
            }
        } else {
            val nextPrinted = receiptStripTarget < 0.5f
            receiptStripTarget = if (nextPrinted) 1f else 0f
            if (nextPrinted) {
                receiptStripEntity?.enabled = true
                audio.playMortiseSnap(PortType.TABLE)
                refreshAllUi(statusZh = "已吐出热敏小票 · ${receiptStripState.value.headline}")
                SpatialProbe.emit(
                    app = "sunmao",
                    event = "RECEIPT_PRINTED",
                    fields = mapOf(
                        "recipeId" to activeRecipe.id,
                        "headline" to receiptStripState.value.headline,
                        "total" to receiptStripState.value.totalFormatted,
                    ),
                )
            } else {
                audio.playDetachTick()
                refreshAllUi(statusZh = "已收起热敏小票")
            }
        }
    }

    /**
     * Detaches the middle card TOWARD the user along +Z (+0.15m forward, +0.05m up, 1.08x scale)
     * so it NEVER collides with the lower spare tool tray! Downstream dims to 0.35 alpha with
     * breathing crimson (#FF5A4D) glow on broken sockets. Second invocation snaps it back seamlessly.
     */
    fun toggleDetachMiddleDemo() {
        val existingId = detachedZCardId
        if (existingId != null && graph.nodes.containsKey(existingId)) {
            val slotIdx = cardIdToSlot[existingId] ?: return
            detachedZCardId = null
            updateSlotTransformTargets(slotIdx)

            // Re-establish saved edges through DataflowGraph with real snap feedback
            var lastPort = PortType.VISUAL
            for (edge in detachedSavedEdges) {
                if (graph.nodes.containsKey(edge.fromId) && graph.nodes.containsKey(edge.toId)) {
                    val res = graph.connect(edge.fromId, edge.toId)
                    if (res is ConnectionResult.Connected) {
                        lastPort = res.edge.portType
                        val toSlot = cardIdToSlot[edge.toId]
                        rig.get(SunMao3DScene.slotId(slotIdx))?.kickRecoil(1f, 0f, meters = 0.004f)
                        if (toSlot != null) {
                            rig.get(SunMao3DScene.slotId(toSlot))?.kickRecoil(1f, 0f, meters = 0.003f)
                        }
                        val pose = rig.get(SunMao3DScene.slotId(slotIdx))?.currentPose
                        if (pose != null) {
                            val w = board.boardToWorld(pose.x + CARD_WIDTH_M * 0.5f, pose.y, pose.layer)
                            scene3d.triggerSnapBurst(w.x, w.y, w.z, res.edge.portType)
                        }
                        SpatialProbe.emit(
                            app = "sunmao",
                            event = "CARD_SNAPPED",
                            fields = mapOf(
                                "fromId" to edge.fromId,
                                "toId" to edge.toId,
                                "portType" to res.edge.portType.name,
                                "evalMs" to round2(res.evalDurationMs),
                            ),
                        )
                    }
                }
            }
            detachedSavedEdges = emptyList()
            val evalMs = graph.evaluate()
            audio.playMortiseSnap(lastPort)
            refreshAllUi(statusZh = "中卡已回槽咬合 · 下游恢复实时计算 (${formatMs(evalMs)})")
            emitDownstreamTelemetry("MIDDLE_RESNAPPED_Z", evalMs)
            return
        }

        // Choose middle card (prefer recipe preset, else any bridge node with both in & out edges)
        val targetId = when {
            graph.nodes.containsKey(activeRecipe.demoDetachCardId) &&
                graph.edges.any { it.fromId == activeRecipe.demoDetachCardId || it.toId == activeRecipe.demoDetachCardId } ->
                activeRecipe.demoDetachCardId
            else -> graph.nodes.keys.firstOrNull { id ->
                graph.edges.any { it.toId == id } && graph.edges.any { it.fromId == id }
            } ?: graph.edges.firstOrNull()?.fromId
        }
        if (targetId == null) {
            updateDockStatus("当前无已连接链可抽离")
            return
        }

        val slotIdx = cardIdToSlot[targetId] ?: return
        detachedSavedEdges = graph.edges.filter { it.fromId == targetId || it.toId == targetId }
        detachedZCardId = targetId
        updateSlotTransformTargets(slotIdx)

        // Disconnect edges in DataflowGraph -> immediate <5ms Stale cascade on downstream!
        for (edge in detachedSavedEdges) {
            graph.disconnect(edge.fromId, edge.toId)
        }
        val evalMs = graph.lastEvalDurationMs
        rig.get(SunMao3DScene.slotId(slotIdx))?.kickRecoil(0f, 1f, meters = 0.006f)
        audio.playDetachTick()

        val title = graph.nodes[targetId]?.definition?.title ?: targetId
        refreshAllUi(statusZh = "已沿 +Z 抽出「$title」· 下游 35% 置灰并红灯呼吸")
        SpatialProbe.emit(
            app = "sunmao",
            event = "CARD_DETACHED",
            fields = mapOf(
                "cardId" to targetId,
                "axis" to "+Z",
                "pullMeters" to 0.15,
                "liftMeters" to 0.05,
                "scale" to DETACH_CARD_SCALE,
                "evalMs" to round2(evalMs),
            ),
        )
        emitDownstreamTelemetry("MIDDLE_DETACHED_Z", evalMs)
    }

    /**
     * Deterministic QA & accessibility trigger for physical magnetic repulsion:
     * Moves an incompatible card cleanly against an open port edge, firing opposite bounce recoil,
     * crimson 3D socket flash, low thud, and TYPE_REPELLED telemetry.
     */
    fun triggerRepulsionDemo() {
        var plan = findOpenRepulsionPlan()
        if (plan == null) {
            val anchor = graph.nodes.values.firstOrNull { it.definition.inputType != null || it.definition.outputType != null }
            if (anchor != null) {
                val spawnDefId = if (anchor.definition.inputType == PortType.VISUAL || anchor.definition.outputType == PortType.VISUAL) {
                    CardCatalog.SRC_NUMBER
                } else {
                    CardCatalog.XF_KALEIDOSCOPE
                }
                spawnCatalogCard(spawnDefId)
                plan = findOpenRepulsionPlan()
            }
        }
        val (moverId, approachX, approachY) = plan ?: return
        val moverSlot = cardIdToSlot[moverId] ?: return
        // Lift mover upright if it came from the tray so collision reads crisply in 3D
        trayCardIds.remove(moverId)
        updateSlotTransformTargets(moverSlot)
        val sid = SunMao3DScene.slotId(moverSlot)
        lastMovedSlotId = sid
        rig.setTargetPosition(sid, approachX.coerceIn(-board.halfWidth, board.halfWidth), approachY, snapNow = true)
    }

    private fun findOpenRepulsionPlan(): Triple<String, Float, Float>? {
        val rectsByCard = HashMap<String, PanelRect>()
        for (i in 0 until MAX_CARD_SLOTS) {
            val cid = slotToCardId[i] ?: continue
            val h = rig.get(SunMao3DScene.slotId(i)) ?: continue
            rectsByCard[cid] = h.toRect(useTarget = true)
        }

        fun isSpotFree(moverId: String, cx: Float, cy: Float): Boolean {
            if (cx < -board.halfWidth + 0.02f || cx > board.halfWidth - 0.02f) return false
            if (cy < board.minY || cy > board.maxY) return false
            for ((otherId, r) in rectsByCard) {
                if (otherId == moverId) continue
                if (abs(r.pose.x - cx) < r.width * 0.80f && abs(r.pose.y - cy) < r.height * 0.80f) {
                    return false
                }
            }
            return true
        }

        val candidates = ArrayList<Pair<Int, Triple<String, Float, Float>>>()
        val nodes = graph.nodes.values.toList()
        for (mover in nodes) {
            val moverW = computePanelWidth(mover.instanceId)
            for (anchor in nodes) {
                if (mover.instanceId == anchor.instanceId) continue
                val anchorRect = rectsByCard[anchor.instanceId] ?: continue
                val stepX = (anchorRect.width + moverW) * 0.5f + 0.012f

                // Right side of anchor (anchor -> mover)
                val rightX = anchorRect.pose.x + stepX
                val anchorOut = anchor.definition.outputType
                val moverIn = mover.definition.inputType
                val rightMismatch = anchorOut == null || moverIn == null || !anchorOut.isCompatibleWith(moverIn)
                if (rightMismatch && isSpotFree(mover.instanceId, rightX, anchorRect.pose.y)) {
                    val priority = when {
                        mover.instanceId == activeRecipe.demoRepelCardId && anchor.instanceId == activeRecipe.demoRepelTargetId &&
                            anchorOut != null && moverIn != null -> 0
                        anchor.instanceId !in trayCardIds && anchorOut != null && moverIn != null -> 1
                        anchorOut != null && moverIn != null -> 2
                        else -> 3
                    }
                    candidates.add(priority to Triple(mover.instanceId, rightX, anchorRect.pose.y))
                }

                // Left side of anchor (mover -> anchor)
                val leftX = anchorRect.pose.x - stepX
                val moverOut = mover.definition.outputType
                val anchorIn = anchor.definition.inputType
                val leftMismatch = moverOut == null || anchorIn == null || !moverOut.isCompatibleWith(anchorIn)
                if (leftMismatch && isSpotFree(mover.instanceId, leftX, anchorRect.pose.y)) {
                    val priority = when {
                        mover.instanceId == activeRecipe.demoRepelCardId && anchor.instanceId == activeRecipe.demoRepelTargetId &&
                            moverOut != null && anchorIn != null -> 0
                        anchor.instanceId !in trayCardIds && moverOut != null && anchorIn != null -> 1
                        moverOut != null && anchorIn != null -> 2
                        else -> 3
                    }
                    candidates.add(priority to Triple(mover.instanceId, leftX, anchorRect.pose.y))
                }
            }
        }
        return candidates.minByOrNull { it.first }?.second
    }

    fun toggleFoldOrUnfold() {
        val foldedId = graph.findFoldedCardId()
        if (foldedId != null) {
            unfoldExistingCard(foldedId)
            return
        }

        val chain = selectBestChainToFold()
        if (chain == null) {
            updateDockStatus("需先咬合至少 2 张连续卡片才能折叠")
            audio.playRepulsionThud()
            return
        }

        val customName = if (chain == activeRecipe.defaultFoldChain) {
            activeRecipe.defaultFoldName
        } else {
            val firstTitle = graph.nodes[chain.first()]?.definition?.title?.take(2) ?: "自定"
            "${firstTitle}组合"
        }

        snapshotCurrentRigPoses()
        val chainPoses = chain.mapNotNull { savedCardPoses[it] }
        val midX = if (chainPoses.isNotEmpty()) chainPoses.map { it.x }.average().toFloat() else 0f
        val midY = if (chainPoses.isNotEmpty()) chainPoses.map { it.y }.average().toFloat() else 0.12f

        val result = graph.foldChain(chain, customName)
        when (result) {
            is FoldResult.InvalidChain -> {
                updateDockStatus("无法折叠：${result.reason}")
                audio.playRepulsionThud()
            }
            is FoldResult.Success -> {
                detachedZCardId = null
                detachedSavedEdges = emptyList()

                val reuseSlot = cardIdToSlot[chain.first()] ?: firstFreeSlot() ?: 0
                for (oldId in result.replacedIds) {
                    trayCardIds.remove(oldId)
                    releaseSlotForCard(oldId)
                }
                bindSlot(reuseSlot, result.foldedNode.instanceId)
                savedCardPoses[result.foldedNode.instanceId] = PanelPose2D(midX, midY, 0, 0f)

                val foldedHalfW = computePanelWidth(result.foldedNode.instanceId) * 0.5f
                val incomingEdge = graph.edges.firstOrNull { it.toId == result.foldedNode.instanceId }
                if (incomingEdge != null) {
                    val inHalfW = computePanelWidth(incomingEdge.fromId) * 0.5f
                    savedCardPoses[incomingEdge.fromId] = PanelPose2D(midX - foldedHalfW - inHalfW, midY, 0, 0f)
                }
                val outgoingEdge = graph.edges.firstOrNull { it.fromId == result.foldedNode.instanceId }
                if (outgoingEdge != null) {
                    val outHalfW = computePanelWidth(outgoingEdge.toId) * 0.5f
                    savedCardPoses[outgoingEdge.toId] = PanelPose2D(midX + foldedHalfW + outHalfW, midY, 0, 0f)
                }

                isInternalPoseUpdate = true
                try {
                    rebuildRigRegistrations()
                    applyAllSlotTransformsImmediate()
                    rig.get(SunMao3DScene.slotId(reuseSlot))?.kickRecoil(0f, 1f, meters = 0.005f)
                    val w = board.boardToWorld(midX, midY, 0)
                    scene3d.triggerSnapBurst(
                        w.x,
                        w.y,
                        w.z,
                        result.foldedNode.definition.outputType ?: PortType.VISUAL,
                    )
                    audio.playFoldWhoosh(unfold = false)
                    refreshAllUi(statusZh = "已折叠 ${result.replacedIds.size} 张卡 →「${result.foldedNode.definition.title}」")
                    SpatialProbe.emit(
                        app = "sunmao",
                        event = "CHAIN_FOLDED",
                        fields = mapOf(
                            "foldedId" to result.foldedNode.instanceId,
                            "name" to result.foldedNode.definition.title,
                            "replacedCount" to result.replacedIds.size,
                            "evalMs" to round2(result.evalDurationMs),
                        ),
                    )
                    emitDownstreamTelemetry("CHAIN_FOLDED", result.evalDurationMs)
                } finally {
                    isInternalPoseUpdate = false
                }
            }
        }
    }

    private fun unfoldExistingCard(foldedId: String) {
        snapshotCurrentRigPoses()
        val foldedPose = savedCardPoses[foldedId] ?: PanelPose2D(0f, 0.12f, 0, 0f)

        val result = graph.unfoldCard(foldedId)
        when (result) {
            is UnfoldResult.NotFolded -> Unit
            is UnfoldResult.Success -> {
                releaseSlotForCard(foldedId)
                val count = result.restoredNodes.size
                val startX = foldedPose.x - ((count - 1) * CARD_WIDTH_M) * 0.5f

                for ((idx, node) in result.restoredNodes.withIndex()) {
                    val slotIdx = allocateSlot(node.instanceId) ?: break
                    val px = (startX + idx * CARD_WIDTH_M).coerceIn(-board.halfWidth, board.halfWidth)
                    savedCardPoses[node.instanceId] = PanelPose2D(px, foldedPose.y, 0, 0f)
                    updateSlotTransformTargets(slotIdx)
                }

                val entryId = result.restoredNodes.first().instanceId
                val exitId = result.restoredNodes.last().instanceId
                val inEdge = graph.edges.firstOrNull { it.toId == entryId }
                if (inEdge != null) {
                    val entryX = savedCardPoses[entryId]?.x ?: startX
                    val step = (computePanelWidth(inEdge.fromId) + computePanelWidth(entryId)) * 0.5f
                    savedCardPoses[inEdge.fromId] = PanelPose2D(
                        (entryX - step).coerceIn(-board.halfWidth, board.halfWidth),
                        foldedPose.y,
                        0,
                        0f,
                    )
                }
                val outEdge = graph.edges.firstOrNull { it.fromId == exitId }
                if (outEdge != null) {
                    val exitX = savedCardPoses[exitId]?.x ?: (startX + (count - 1) * CARD_WIDTH_M)
                    val step = (computePanelWidth(exitId) + computePanelWidth(outEdge.toId)) * 0.5f
                    savedCardPoses[outEdge.toId] = PanelPose2D(
                        (exitX + step).coerceIn(-board.halfWidth, board.halfWidth),
                        foldedPose.y,
                        0,
                        0f,
                    )
                }

                isInternalPoseUpdate = true
                try {
                    rebuildRigRegistrations()
                    applyAllSlotTransformsImmediate()
                    audio.playFoldWhoosh(unfold = true)
                    refreshAllUi(statusZh = "已展开还原 ${result.restoredNodes.size} 张原始卡片")
                    SpatialProbe.emit(
                        app = "sunmao",
                        event = "CHAIN_UNFOLDED",
                        fields = mapOf(
                            "foldedId" to foldedId,
                            "restoredCount" to result.restoredNodes.size,
                            "evalMs" to round2(result.evalDurationMs),
                        ),
                    )
                    emitDownstreamTelemetry("CHAIN_UNFOLDED", result.evalDurationMs)
                } finally {
                    isInternalPoseUpdate = false
                }
            }
        }
    }

    private fun reconcileSpatialConnections(movedSlotId: String?) {
        if (isInternalPoseUpdate) return
        val rects = rig.allPanels().map { it.toRect(useTarget = true) }
        val rectBySlot = rects.associateBy { it.id }

        var graphChanged = false
        var lastStatus: String? = null
        var evalMs = graph.lastEvalDurationMs

        // Step 1: Detach any existing edge whose endpoints separated
        val currentEdges = graph.edges.toList()
        for (edge in currentEdges) {
            val fromSlot = cardIdToSlot[edge.fromId]?.let { SunMao3DScene.slotId(it) }
            val toSlot = cardIdToSlot[edge.toId]?.let { SunMao3DScene.slotId(it) }
            val rFrom = fromSlot?.let { rectBySlot[it] }
            val rTo = toSlot?.let { rectBySlot[it] }
            if (rFrom == null || rTo == null || !isHorizontallyAdjacent(rFrom, rTo, maxGap = 0.052f)) {
                graph.disconnect(edge.fromId, edge.toId)
                evalMs = graph.lastEvalDurationMs
                graphChanged = true
                audio.playDetachTick()
                val fromTitle = graph.nodes[edge.fromId]?.definition?.title ?: edge.fromId
                val toTitle = graph.nodes[edge.toId]?.definition?.title ?: edge.toId
                lastStatus = "已断开 $fromTitle ✕ $toTitle · 下游置灰"
                SpatialProbe.emit(
                    app = "sunmao",
                    event = "CARD_DETACHED",
                    fields = mapOf(
                        "fromId" to edge.fromId,
                        "toId" to edge.toId,
                        "evalMs" to round2(evalMs),
                    ),
                )
            }
        }

        // Step 2: Check all horizontal neighbor pairs (A on left, B on right)
        for (i in rects.indices) {
            for (j in i + 1 until rects.size) {
                val ra = rects[i]
                val rb = rects[j]
                val (leftRect, rightRect) = if (ra.pose.x <= rb.pose.x) ra to rb else rb to ra
                if (!isHorizontallyAdjacent(leftRect, rightRect, maxGap = 0.045f)) continue

                val leftSlotIdx = parseSlotIndex(leftRect.id) ?: continue
                val rightSlotIdx = parseSlotIndex(rightRect.id) ?: continue
                val leftCardId = slotToCardId[leftSlotIdx] ?: continue
                val rightCardId = slotToCardId[rightSlotIdx] ?: continue

                // Do not auto-connect cards resting on the spare tray unless user moved one of them
                if (leftCardId in trayCardIds && rightCardId in trayCardIds) continue
                if (leftCardId == detachedZCardId || rightCardId == detachedZCardId) continue

                if (graph.edges.any { it.fromId == leftCardId && it.toId == rightCardId }) {
                    continue
                }

                when (val conn = graph.connect(leftCardId, rightCardId)) {
                    is ConnectionResult.Connected -> {
                        graphChanged = true
                        evalMs = conn.evalDurationMs
                        trayCardIds.remove(leftCardId)
                        trayCardIds.remove(rightCardId)
                        updateSlotTransformTargets(leftSlotIdx)
                        updateSlotTransformTargets(rightSlotIdx)

                        val flushDist = (leftRect.width + rightRect.width) * 0.5f
                        isInternalPoseUpdate = true
                        try {
                            val moverIsLeft = (movedSlotId == leftRect.id)
                            if (moverIsLeft) {
                                rig.setTargetPosition(
                                    leftRect.id,
                                    rightRect.pose.x - flushDist,
                                    rightRect.pose.y,
                                    snapNow = false,
                                )
                            } else {
                                rig.setTargetPosition(
                                    rightRect.id,
                                    leftRect.pose.x + flushDist,
                                    leftRect.pose.y,
                                    snapNow = false,
                                )
                            }
                            rig.get(leftRect.id)?.kickRecoil(-1f, 0f, meters = 0.003f)
                            rig.get(rightRect.id)?.kickRecoil(1f, 0f, meters = 0.003f)
                        } finally {
                            isInternalPoseUpdate = false
                        }

                        val seamWorld = board.boardToWorld(
                            x = leftRect.pose.x + leftRect.width * 0.5f,
                            y = leftRect.pose.y,
                            layer = leftRect.pose.layer,
                        )
                        scene3d.triggerSnapBurst(seamWorld.x, seamWorld.y, seamWorld.z, conn.edge.portType)
                        audio.playMortiseSnap(conn.edge.portType)
                        val fromTitle = graph.nodes[leftCardId]?.definition?.title ?: leftCardId
                        val toTitle = graph.nodes[rightCardId]?.definition?.title ?: rightCardId
                        lastStatus = "榫卯咬合：$fromTitle → $toTitle (${formatMs(evalMs)})"
                        SpatialProbe.emit(
                            app = "sunmao",
                            event = "CARD_SNAPPED",
                            fields = mapOf(
                                "fromId" to leftCardId,
                                "toId" to rightCardId,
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
                            fromType = conn.fromType?.labelZh ?: "无输出",
                            toType = conn.toType?.labelZh ?: "无输入",
                        )
                        lastStatus = "榫头不合弹开：${conn.fromType?.labelZh ?: "无"} ✕ ${conn.toType?.labelZh ?: "无"}"
                    }

                    is ConnectionResult.CycleDetected -> {
                        applyPhysicalRepulsion(
                            leftRect = leftRect,
                            rightRect = rightRect,
                            leftSlotIdx = leftSlotIdx,
                            rightSlotIdx = rightSlotIdx,
                            movedSlotId = movedSlotId,
                            reason = "CYCLE_DETECTED",
                            fromType = "循环",
                            toType = "拒绝",
                        )
                        lastStatus = "禁止回环 · 磁力弹开"
                    }

                    is ConnectionResult.AlreadyConnected, is ConnectionResult.NodeNotFound -> Unit
                }
            }
        }

        if (graphChanged) {
            refreshAllUi(statusZh = lastStatus)
            emitDownstreamTelemetry("GRAPH_UPDATED", evalMs)
        } else if (lastStatus != null) {
            refreshAllUi(statusZh = lastStatus)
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

        val repelledX = (moverRect.pose.x + pushDirX * 0.12f).coerceIn(-board.halfWidth, board.halfWidth)
        val repelledY = if (abs(repelledX - moverRect.pose.x) < 0.06f) {
            (moverRect.pose.y - 0.18f).coerceIn(board.minY, board.maxY)
        } else {
            (moverRect.pose.y - 0.03f).coerceIn(board.minY, board.maxY)
        }

        isInternalPoseUpdate = true
        try {
            rig.setTargetPosition(moverRect.id, repelledX, repelledY, snapNow = false)
            rig.get(moverRect.id)?.kickRecoil(pushDirX, -0.20f, meters = 0.022f)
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
                "repelledSlot" to moverRect.id,
            ),
        )
    }

    private fun stepSlotSpatialOverrides(dt: Float) {
        val lerp = (dt * 12f).coerceIn(0f, 1f)
        for (i in 0 until MAX_CARD_SLOTS) {
            val cid = slotToCardId[i] ?: continue
            val handle = rig.get(SunMao3DScene.slotId(i)) ?: continue
            val entity = slotEntities.getOrNull(i) ?: continue

            updateSlotTransformTargets(i)

            currentScale[i] += (targetScale[i] - currentScale[i]) * lerp
            currentPitch[i] += (targetPitch[i] - currentPitch[i]) * lerp
            currentExtraZ[i] += (targetExtraZ[i] - currentExtraZ[i]) * lerp
            currentExtraY[i] += (targetExtraY[i] - currentExtraY[i]) * lerp

            val world = board.boardToWorld(
                x = handle.spring.currentX + handle.spring.recoilX,
                y = handle.spring.currentY + handle.spring.recoilY + currentExtraY[i],
                layer = handle.spring.target.layer,
                grabLift = false,
                extraZ = handle.spring.currentZ + currentExtraZ[i],
            )
            val s = currentScale[i]
            entity.components.get<TransformComponent>()?.apply {
                position = Vector3(world.x, world.y, world.z)
                eulerAngles = EulerAngles(currentPitch[i], 0f, handle.spring.currentRollDeg)
                scaleVector = Vector3(s, s, 1f)
            }
            // Also keep cid referenced cleanly
            if (cid.isEmpty()) continue
        }
    }

    private fun applyAllSlotTransformsImmediate() {
        for (i in 0 until MAX_CARD_SLOTS) {
            if (slotToCardId[i] == null) continue
            updateSlotTransformTargets(i)
            currentScale[i] = targetScale[i]
            currentPitch[i] = targetPitch[i]
            currentExtraZ[i] = targetExtraZ[i]
            currentExtraY[i] = targetExtraY[i]
        }
        stepSlotSpatialOverrides(1f)
    }

    private fun stepHeroArtifacts(dt: Float) {
        val lerp = (dt * 7.5f).coerceIn(0f, 1f)

        // 1. Real-Room Wall Poster ("贴墙展出")
        val wp = wallPosterEntity
        if (wp != null) {
            wallPosterProgress += (wallPosterTarget - wallPosterProgress) * lerp
            if (wallPosterTarget < 0.5f && wallPosterProgress < 0.02f) {
                wallPosterProgress = 0f
                wp.enabled = false
            } else if (wallPosterProgress > 0.01f) {
                wp.enabled = true
                // Start near Poster Sink card -> fly gracefully back onto real bedroom wall above pipeline (z=-1.65m, y=1.92m, 1.55x)
                val posterSlot = cardIdToSlot["r3_post"]
                val startPose = posterSlot?.let { rig.get(SunMao3DScene.slotId(it))?.currentPose }
                val sx = startPose?.x ?: 0.52f
                val sy = board.centerY + (startPose?.y ?: 0.08f)
                val sz = board.baseZ
                val t = wallPosterProgress
                val x = sx + (0.00f - sx) * t
                val y = sy + (1.92f - sy) * t
                val z = sz + (-1.65f - sz) * t
                val scale = 1.0f + (1.55f - 1.0f) * t
                wp.components.get<TransformComponent>()?.apply {
                    position = Vector3(x, y, z)
                    eulerAngles = EulerAngles(0f, 0f, 0f)
                    scaleVector = Vector3(scale, scale, 1f)
                }
            }
        }

        // 2. Printed Thermal Paper Receipt Strip ("吐出小票")
        val rs = receiptStripEntity
        if (rs != null) {
            receiptStripProgress += (receiptStripTarget - receiptStripProgress) * lerp
            if (receiptStripTarget < 0.5f && receiptStripProgress < 0.02f) {
                receiptStripProgress = 0f
                rs.enabled = false
            } else if (receiptStripProgress > 0.01f) {
                rs.enabled = true
                val sinkId = when (activeRecipe.id) {
                    CardCatalog.RECIPE_BUDGET -> "r2_kpi"
                    else -> "r1_sum"
                }
                val sinkSlot = cardIdToSlot[sinkId]
                val sinkPose = sinkSlot?.let { rig.get(SunMao3DScene.slotId(it))?.currentPose }
                val baseX = sinkPose?.x ?: 0.34f
                val baseY = board.centerY + (sinkPose?.y ?: 0.08f)
                val t = receiptStripProgress
                // Smoothly extrude downward from bottom edge of sum card into open air
                val y = baseY - 0.11f - 0.15f * t
                val z = board.baseZ + 0.04f + 0.05f * t
                rs.components.get<TransformComponent>()?.apply {
                    position = Vector3(baseX, y, z)
                    eulerAngles = EulerAngles(-10f * t, 0f, 0f)
                    scaleVector = Vector3(1f, 0.25f + 0.75f * t, 1f)
                }
            }
        }
    }

    private fun retractHeroArtifactsImmediate() {
        wallPosterProgress = 0f
        wallPosterTarget = 0f
        wallPosterEntity?.enabled = false
        receiptStripProgress = 0f
        receiptStripTarget = 0f
        receiptStripEntity?.enabled = false
    }

    private fun updateSlotTransformTargets(slotIdx: Int) {
        val cid = slotToCardId.getOrNull(slotIdx) ?: return
        val isDetached = (cid == detachedZCardId)
        val isTray = (cid in trayCardIds) && !isDetached
        targetScale[slotIdx] = computeDesiredScale(cid)
        targetPitch[slotIdx] = if (isTray) -25f else 0f
        targetExtraZ[slotIdx] = when {
            isDetached -> 0.15f
            isTray -> 0.06f
            else -> 0f
        }
        targetExtraY[slotIdx] = if (isDetached) 0.05f else 0f
    }

    private fun computeDesiredScale(cardId: String): Float {
        if (cardId == detachedZCardId) return DETACH_CARD_SCALE
        if (cardId in trayCardIds) return TRAY_CARD_SCALE
        val node = graph.nodes[cardId] ?: return 1f
        return if (node.definition.id == CardCatalog.SINK_POSTER) HERO_POSTER_SCALE else 1f
    }

    private fun computePanelWidth(cardId: String): Float {
        val node = graph.nodes[cardId] ?: return CARD_WIDTH_M
        return if (node.definition.id == CardCatalog.SINK_POSTER) {
            CARD_WIDTH_M * HERO_POSTER_SCALE
        } else {
            CARD_WIDTH_M
        }
    }

    private fun computePanelHeight(cardId: String): Float {
        val node = graph.nodes[cardId] ?: return CARD_HEIGHT_M
        return if (node.definition.id == CardCatalog.SINK_POSTER) {
            CARD_HEIGHT_M * HERO_POSTER_SCALE
        } else {
            CARD_HEIGHT_M
        }
    }

    private fun isHorizontallyAdjacent(left: PanelRect, right: PanelRect, maxGap: Float): Boolean {
        val leftRightEdgeX = left.pose.x + left.width * 0.5f
        val rightLeftEdgeX = right.pose.x - right.width * 0.5f
        val gap = abs(rightLeftEdgeX - leftRightEdgeX)
        val dy = abs(right.pose.y - left.pose.y)
        val angleDiff = abs(left.pose.rollDeg - right.pose.rollDeg)
        return gap <= maxGap && dy <= maxOf(left.height, right.height) * 0.50f && angleDiff <= 15f
    }

    private fun selectBestChainToFold(): List<String>? {
        val presetChain = activeRecipe.defaultFoldChain
        if (presetChain.size >= 2 && presetChain.all { graph.nodes.containsKey(it) }) {
            val allConnected = (0 until presetChain.lastIndex).all { i ->
                graph.edges.any { it.fromId == presetChain[i] && it.toId == presetChain[i + 1] }
            }
            if (allConnected) return presetChain
        }
        return graph.findFoldableChain()
    }

    private fun snapshotCurrentRigPoses() {
        for (i in 0 until MAX_CARD_SLOTS) {
            val cardId = slotToCardId[i] ?: continue
            val pose = rig.get(SunMao3DScene.slotId(i))?.targetPose ?: continue
            savedCardPoses[cardId] = pose
        }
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
                entity.enabled = true
                entity.removeFromParent()
                val pose = savedCardPoses[cardId] ?: PanelPose2D(0f, 0.12f, 0, 0f)
                rig.register(
                    id = SunMao3DScene.slotId(i),
                    entity = entity,
                    width = computePanelWidth(cardId),
                    height = computePanelHeight(cardId),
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

    private fun refreshAllUi(statusZh: String? = null) {
        revisionCounter++
        for (i in 0 until MAX_CARD_SLOTS) {
            refreshSlotUi(i)
        }
        refreshHeroArtifactStates()

        val isPosterRecipe = activeRecipe.id == CardCatalog.RECIPE_POSTER
        val isArtifactActive = if (isPosterRecipe) wallPosterTarget > 0.5f else receiptStripTarget > 0.5f
        val artifactLabel = when {
            isPosterRecipe && isArtifactActive -> "收回海报"
            isPosterRecipe -> "贴墙展出"
            activeRecipe.id == CardCatalog.RECIPE_BUDGET && isArtifactActive -> "收起预算"
            activeRecipe.id == CardCatalog.RECIPE_BUDGET -> "导出预算"
            isArtifactActive -> "收起小票"
            else -> "吐出小票"
        }

        val prevStatus = dockState.value.lastStatusZh
        dockState.value = DockUiState(
            activeRecipeId = activeRecipe.id,
            activeCardCount = graph.nodes.size,
            activeEdgeCount = graph.edges.size,
            canFold = selectBestChainToFold() != null,
            hasFoldedCard = graph.findFoldedCardId() != null,
            isMiddleDetached = detachedZCardId != null,
            isArtifactActive = isArtifactActive,
            artifactActionLabel = artifactLabel,
            lastStatusZh = statusZh ?: prevStatus,
            lastEvalMs = graph.lastEvalDurationMs,
            savedFoldedTitles = graph.savedFoldedDefinitions.map { it.title },
        )
    }

    private fun refreshSlotUi(slotIndex: Int) {
        val cardId = slotToCardId.getOrNull(slotIndex)
        val node = cardId?.let { graph.nodes[it] }
        if (node == null) {
            slotStates[slotIndex].value = null
            return
        }
        val out = graph.outputOf(node.instanceId)
        val isStale = out is DataValue.Stale
        val desiredScale = computeDesiredScale(node.instanceId)

        // Sync 3D mortise/tenon sockets + crimson stale breathing immediately!
        scene3d.bindSlotPorts(
            slotIdx = slotIndex,
            inputType = node.definition.inputType,
            outputType = node.definition.outputType,
            isStale = isStale,
            panelScale = desiredScale,
        )

        val paramLabel = node.definition.defaultParam?.let { p ->
            "${p.labelZh}:${p.formatDisplay(node.paramValue)}"
        }
        slotStates[slotIndex].value = CardSlotUiState(
            slotIndex = slotIndex,
            instanceId = node.instanceId,
            definitionId = node.definition.id,
            title = node.definition.title,
            inputType = node.definition.inputType,
            outputType = node.definition.outputType,
            isFolded = node.isFolded,
            foldedMemberCount = node.foldedSpec?.internalNodes?.size ?: 0,
            paramLabel = paramLabel,
            output = out,
            isStale = isStale,
            isRepelled = repelledSlots.containsKey(slotIndex),
            isTray = node.instanceId in trayCardIds,
            isDetachedZ = node.instanceId == detachedZCardId,
            isHeroPoster = node.definition.id == CardCatalog.SINK_POSTER,
            isReceiptPrinted = receiptStripTarget > 0.5f,
            revision = revisionCounter,
        )
    }

    private fun refreshHeroArtifactStates() {
        // Sync Wall Poster state from live Poster Sink output
        val posterVis = graph.nodes.values
            .firstOrNull { it.definition.id == CardCatalog.SINK_POSTER }
            ?.let { graph.outputOf(it.instanceId) as? DataValue.VisualVal }
        val posterTitle = when (posterVis?.paletteName) {
            "落日" -> "暮霞万花 · 02"
            "青墨" -> "青墨万花 · 03"
            "暮紫" -> "紫微万花 · 04"
            else -> "翡翠万花 · 01"
        }
        val folds = posterVis?.symmetryFolds ?: 8
        wallPosterState.value = WallPosterUiState(
            visible = wallPosterTarget > 0.5f,
            visual = posterVis,
            title = posterTitle,
            editionTag = "SUNMAO ED. · ${folds}瓣对称",
        )

        // Sync Printed Receipt Strip state from live Receipt/Budget pipeline
        if (activeRecipe.id == CardCatalog.RECIPE_RECEIPT) {
            val rawTable = graph.outputOf("r1_src") as? DataValue.Table
            val fltTable = graph.outputOf("r1_flt") as? DataValue.Table
            val sumNum = graph.outputOf("r1_sum") as? DataValue.NumberVal
            val rawTotal = rawTable?.rows?.sumOf { it["金额"]?.toDoubleOrNull() ?: 0.0 } ?: 493.0
            val sumVal = sumNum?.value ?: 443.0
            val keptCount = sumNum?.itemCount?.takeIf { it > 0 } ?: fltTable?.rows?.size ?: 4
            val items = fltTable?.rows?.map { row ->
                row["项目"].orEmpty() to "¥${row["金额"].orEmpty()}"
            }.orEmpty()
            receiptStripState.value = PrintedReceiptUiState(
                visible = receiptStripTarget > 0.5f,
                headline = "已筛选 ${keptCount} 项 · 实付 ¥${"%.0f".format(sumVal)}",
                items = items,
                totalFormatted = "¥${"%.0f".format(sumVal)}",
                rawTotalFormatted = "¥${"%.0f".format(rawTotal)}",
            )
        } else if (activeRecipe.id == CardCatalog.RECIPE_BUDGET) {
            val grpTable = graph.outputOf("r2_grp") as? DataValue.Table
            val kpi = graph.outputOf("r2_kpi") as? DataValue.NumberVal
            val sumVal = kpi?.value ?: 7920.0
            val items = grpTable?.rows?.map { row ->
                row["分类"].orEmpty() to "$${row["金额($)"].orEmpty()}"
            }.orEmpty()
            receiptStripState.value = PrintedReceiptUiState(
                visible = receiptStripTarget > 0.5f,
                headline = "行程总预算 · ¥${"%,.0f".format(sumVal)}",
                items = items,
                totalFormatted = "¥${"%,.0f".format(sumVal)}",
                rawTotalFormatted = "$1,100",
            )
        }
    }

    private fun updateDockStatus(msg: String) {
        dockState.value = dockState.value.copy(lastStatusZh = msg)
    }

    private fun emitDownstreamTelemetry(trigger: String, evalMs: Double) {
        val staleCount = graph.nodes.keys.count { graph.outputOf(it) is DataValue.Stale }
        SpatialProbe.emit(
            app = "sunmao",
            event = "DOWNSTREAM_EVALUATED",
            fields = mapOf(
                "trigger" to trigger,
                "nodes" to graph.nodes.size,
                "edges" to graph.edges.size,
                "staleNodes" to staleCount,
                "evalMs" to round2(evalMs),
            ),
        )
    }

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

    private fun releaseSlotForCard(cardId: String) {
        val idx = cardIdToSlot.remove(cardId) ?: return
        slotToCardId[idx] = null
    }

    private fun parseSlotIndex(slotId: String): Int? =
        slotId.removePrefix("card_slot_").toIntOrNull()

    private fun formatMs(ms: Double): String = "%.2fms".format(ms)
    private fun round2(v: Double): Double = kotlin.math.round(v * 100.0) / 100.0
}
