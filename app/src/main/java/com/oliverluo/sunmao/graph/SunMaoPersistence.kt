package com.oliverluo.sunmao.graph

data class SavedCardPose(
    val x: Float,
    val y: Float,
    val layer: Int = 0,
    val rollDeg: Float = 0f,
)

data class SavedWidgetPose(
    val widgetId: String,
    val x: Float,
    val y: Float,
    val z: Float,
    val pitchDeg: Float = 0f,
    val scale: Float = 1f,
    val visible: Boolean = false,
)

data class PersistedNode(
    val instanceId: String,
    val definitionId: String,
    val paramValue: Double,
    val secondaryParam: Double,
    val editableRows: List<EditableTableRow>,
    val clockSeconds: Double,
)

data class PersistedWorkbenchState(
    val version: Int = 3,
    val activeBlueprintIndex: Int = 1,
    val completedBlueprints: Set<Int> = emptySet(),
    val unlockedCardIds: Set<String> = ApprenticeBlueprints.starterUnlockedCardIds,
    val unlockAllMode: Boolean = false,
    val nodes: List<PersistedNode> = emptyList(),
    val edges: List<GraphEdge> = emptyList(),
    val cardPoses: Map<String, SavedCardPose> = emptyMap(),
    val widgetPoses: Map<String, SavedWidgetPose> = emptyMap(),
    val luBanLock: LuBanLockState? = null,
    val savedCompoundCards: List<SavedCompoundCardSpec> = emptyList(),
)

object SunMaoStateCodec {

    fun encode(state: PersistedWorkbenchState): String {
        val sb = StringBuilder(2048)
        sb.append('{')
        sb.append("\"version\":").append(state.version)
        sb.append(",\"activeBlueprintIndex\":").append(state.activeBlueprintIndex)

        sb.append(",\"completedBlueprints\":[")
        val sortedBp = state.completedBlueprints.sorted()
        for ((i, bp) in sortedBp.withIndex()) {
            if (i > 0) sb.append(',')
            sb.append(bp)
        }
        sb.append(']')

        sb.append(",\"unlockedCardIds\":[")
        val sortedUnlocked = state.unlockedCardIds.sorted()
        for ((i, id) in sortedUnlocked.withIndex()) {
            if (i > 0) sb.append(',')
            appendJsonString(sb, id)
        }
        sb.append(']')

        sb.append(",\"unlockAllMode\":").append(state.unlockAllMode)

        sb.append(",\"nodes\":[")
        for ((i, n) in state.nodes.withIndex()) {
            if (i > 0) sb.append(',')
            sb.append('{')
            sb.append("\"instanceId\":"); appendJsonString(sb, n.instanceId)
            sb.append(",\"definitionId\":"); appendJsonString(sb, n.definitionId)
            sb.append(",\"paramValue\":").append(safeDouble(n.paramValue))
            sb.append(",\"secondaryParam\":").append(safeDouble(n.secondaryParam))
            sb.append(",\"clockSeconds\":").append(safeDouble(n.clockSeconds))
            sb.append(",\"editableRows\":[")
            for ((rIdx, row) in n.editableRows.withIndex()) {
                if (rIdx > 0) sb.append(',')
                sb.append('{')
                sb.append("\"item\":"); appendJsonString(sb, row.item)
                sb.append(",\"category\":"); appendJsonString(sb, row.category)
                sb.append(",\"amount\":").append(safeDouble(row.amount))
                sb.append('}')
            }
            sb.append("]}")
        }
        sb.append(']')

        sb.append(",\"edges\":[")
        for ((i, e) in state.edges.withIndex()) {
            if (i > 0) sb.append(',')
            sb.append('{')
            sb.append("\"fromId\":"); appendJsonString(sb, e.fromId)
            sb.append(",\"toId\":"); appendJsonString(sb, e.toId)
            sb.append(",\"toInputSlot\":").append(e.toInputSlot)
            sb.append(",\"portType\":"); appendJsonString(sb, e.portType.name)
            sb.append('}')
        }
        sb.append(']')

        sb.append(",\"cardPoses\":{")
        val sortedPoses = state.cardPoses.entries.sortedBy { it.key }
        for ((i, entry) in sortedPoses.withIndex()) {
            if (i > 0) sb.append(',')
            appendJsonString(sb, entry.key)
            sb.append(":{")
            val p = entry.value
            sb.append("\"x\":").append(safeFloat(p.x))
            sb.append(",\"y\":").append(safeFloat(p.y))
            sb.append(",\"layer\":").append(p.layer)
            sb.append(",\"rollDeg\":").append(safeFloat(p.rollDeg))
            sb.append('}')
        }
        sb.append('}')

        sb.append(",\"widgetPoses\":{")
        val sortedWidgets = state.widgetPoses.entries.sortedBy { it.key }
        for ((i, entry) in sortedWidgets.withIndex()) {
            if (i > 0) sb.append(',')
            appendJsonString(sb, entry.key)
            sb.append(":{")
            val w = entry.value
            sb.append("\"widgetId\":"); appendJsonString(sb, w.widgetId)
            sb.append(",\"x\":").append(safeFloat(w.x))
            sb.append(",\"y\":").append(safeFloat(w.y))
            sb.append(",\"z\":").append(safeFloat(w.z))
            sb.append(",\"pitchDeg\":").append(safeFloat(w.pitchDeg))
            sb.append(",\"scale\":").append(safeFloat(w.scale))
            sb.append(",\"visible\":").append(w.visible)
            sb.append('}')
        }
        sb.append('}')

        sb.append(",\"luBanLock\":")
        val lock = state.luBanLock
        if (lock == null) {
            sb.append("null")
        } else {
            sb.append('{')
            sb.append("\"lockId\":"); appendJsonString(sb, lock.lockId)
            sb.append(",\"name\":"); appendJsonString(sb, lock.name)
            sb.append(",\"isCollapsed\":").append(lock.isCollapsed)
            sb.append(",\"shelfX\":").append(safeFloat(lock.shelfX))
            sb.append(",\"shelfY\":").append(safeFloat(lock.shelfY))
            sb.append(",\"memberNodeIds\":[")
            for ((i, id) in lock.memberNodeIds.withIndex()) {
                if (i > 0) sb.append(',')
                appendJsonString(sb, id)
            }
            sb.append("]}")
        }

        sb.append(",\"savedCompoundCards\":[")
        for ((i, spec) in state.savedCompoundCards.withIndex()) {
            if (i > 0) sb.append(',')
            sb.append('{')
            sb.append("\"id\":"); appendJsonString(sb, spec.id)
            sb.append(",\"title\":"); appendJsonString(sb, spec.title)
            sb.append(",\"inputPorts\":[")
            for ((pIdx, pt) in spec.inputPorts.withIndex()) {
                if (pIdx > 0) sb.append(',')
                appendJsonString(sb, pt.name)
            }
            sb.append(']')
            sb.append(",\"inputBindings\":[")
            for ((bIdx, b) in spec.inputBindings.withIndex()) {
                if (bIdx > 0) sb.append(',')
                sb.append('{')
                sb.append("\"targetNodeId\":"); appendJsonString(sb, b.targetNodeId)
                sb.append(",\"targetSlot\":").append(b.targetSlot)
                sb.append(",\"portType\":"); appendJsonString(sb, b.portType.name)
                sb.append('}')
            }
            sb.append(']')
            sb.append(",\"outputType\":")
            if (spec.outputType == null) sb.append("null") else appendJsonString(sb, spec.outputType.name)
            sb.append(",\"outputNodeId\":")
            if (spec.outputNodeId == null) sb.append("null") else appendJsonString(sb, spec.outputNodeId)
            sb.append(",\"primaryTenonGroup\":"); appendJsonString(sb, spec.primaryTenonGroup.name)
            sb.append(",\"internalNodes\":[")
            for ((nIdx, n) in spec.internalNodes.withIndex()) {
                if (nIdx > 0) sb.append(',')
                appendPersistedNode(sb, n)
            }
            sb.append(']')
            sb.append(",\"internalEdges\":[")
            for ((eIdx, e) in spec.internalEdges.withIndex()) {
                if (eIdx > 0) sb.append(',')
                sb.append('{')
                sb.append("\"fromId\":"); appendJsonString(sb, e.fromId)
                sb.append(",\"toId\":"); appendJsonString(sb, e.toId)
                sb.append(",\"toInputSlot\":").append(e.toInputSlot)
                sb.append(",\"portType\":"); appendJsonString(sb, e.portType.name)
                sb.append('}')
            }
            sb.append("]}")
        }
        sb.append(']')

        sb.append('}')
        return sb.toString()
    }

    fun decode(json: String): PersistedWorkbenchState? {
        if (json.isBlank()) return null
        return try {
            val root = parseJsonValue(json) as? Map<*, *> ?: return null
            decodeFromMap(root)
        } catch (_: Throwable) {
            null
        }
    }

    internal fun parseJsonValue(json: String): Any? = JsonParser(json).parseRoot()

    internal fun decodeFromMap(root: Map<*, *>): PersistedWorkbenchState? {
        return try {
            val version = root.reqInt("version") ?: return null
            if (version < 1) return null

            val activeBlueprintIndex = root.optInt("activeBlueprintIndex", 1)

            val completedList = root["completedBlueprints"] as? List<*> ?: return null
            val completedBlueprints = LinkedHashSet<Int>()
            for (item in completedList) {
                val v = (item as? Number)?.toInt() ?: return null
                completedBlueprints.add(v)
            }

            val unlockedList = root["unlockedCardIds"] as? List<*> ?: return null
            val unlockedCardIds = LinkedHashSet<String>()
            for (item in unlockedList) {
                val s = item as? String ?: return null
                unlockedCardIds.add(s)
            }

            val unlockAllMode = root["unlockAllMode"] as? Boolean ?: false

            val rawNodes = root["nodes"] as? List<*> ?: return null
            val nodes = ArrayList<PersistedNode>(rawNodes.size)
            for (raw in rawNodes) {
                val obj = raw as? Map<*, *> ?: return null
                val instanceId = obj["instanceId"] as? String ?: return null
                val definitionId = obj["definitionId"] as? String ?: return null
                val paramValue = obj.reqDouble("paramValue") ?: return null
                val secondaryParam = obj.optDouble("secondaryParam", 0.0)
                val clockSeconds = obj.optDouble("clockSeconds", 0.0)
                val rawRows = obj["editableRows"] as? List<*> ?: emptyList<Any?>()
                val editableRows = ArrayList<EditableTableRow>(rawRows.size)
                for (rawRow in rawRows) {
                    val rObj = rawRow as? Map<*, *> ?: return null
                    val item = rObj["item"] as? String ?: return null
                    val cat = rObj["category"] as? String ?: return null
                    val amt = rObj.reqDouble("amount") ?: return null
                    editableRows.add(EditableTableRow(item, cat, amt))
                }
                nodes.add(
                    PersistedNode(
                        instanceId = instanceId,
                        definitionId = definitionId,
                        paramValue = paramValue,
                        secondaryParam = secondaryParam,
                        editableRows = editableRows,
                        clockSeconds = clockSeconds,
                    ),
                )
            }

            val rawEdges = root["edges"] as? List<*> ?: return null
            val edges = ArrayList<GraphEdge>(rawEdges.size)
            for (raw in rawEdges) {
                val obj = raw as? Map<*, *> ?: return null
                val fromId = obj["fromId"] as? String ?: return null
                val toId = obj["toId"] as? String ?: return null
                val toInputSlot = obj.optInt("toInputSlot", 0)
                val portTypeName = obj["portType"] as? String ?: return null
                val portType = PortType.entries.firstOrNull { it.name == portTypeName } ?: return null
                edges.add(GraphEdge(fromId, toId, toInputSlot, portType))
            }

            val rawCardPoses = root["cardPoses"] as? Map<*, *> ?: return null
            val cardPoses = LinkedHashMap<String, SavedCardPose>(rawCardPoses.size)
            for ((k, v) in rawCardPoses) {
                val key = k as? String ?: return null
                val obj = v as? Map<*, *> ?: return null
                val x = obj.reqFloat("x") ?: return null
                val y = obj.reqFloat("y") ?: return null
                val layer = obj.optInt("layer", 0)
                val rollDeg = obj.optFloat("rollDeg", 0f)
                cardPoses[key] = SavedCardPose(x = x, y = y, layer = layer, rollDeg = rollDeg)
            }

            val rawWidgetPoses = root["widgetPoses"] as? Map<*, *> ?: return null
            val widgetPoses = LinkedHashMap<String, SavedWidgetPose>(rawWidgetPoses.size)
            for ((k, v) in rawWidgetPoses) {
                val key = k as? String ?: return null
                val obj = v as? Map<*, *> ?: return null
                val widgetId = obj["widgetId"] as? String ?: key
                val x = obj.reqFloat("x") ?: return null
                val y = obj.reqFloat("y") ?: return null
                val z = obj.reqFloat("z") ?: return null
                val pitchDeg = obj.optFloat("pitchDeg", 0f)
                val scale = obj.optFloat("scale", 1f)
                val visible = obj["visible"] as? Boolean ?: false
                widgetPoses[key] = SavedWidgetPose(
                    widgetId = widgetId,
                    x = x,
                    y = y,
                    z = z,
                    pitchDeg = pitchDeg,
                    scale = scale,
                    visible = visible,
                )
            }

            val rawLock = root["luBanLock"]
            val luBanLock: LuBanLockState? = when (rawLock) {
                null -> null
                is Map<*, *> -> {
                    val lockId = rawLock["lockId"] as? String ?: return null
                    val name = rawLock["name"] as? String ?: return null
                    val isCollapsed = rawLock["isCollapsed"] as? Boolean ?: return null
                    val shelfX = rawLock.optFloat("shelfX", -0.58f)
                    val shelfY = rawLock.optFloat("shelfY", -0.10f)
                    val rawMembers = rawLock["memberNodeIds"] as? List<*> ?: return null
                    val members = ArrayList<String>(rawMembers.size)
                    for (m in rawMembers) {
                        val ms = m as? String ?: return null
                        members.add(ms)
                    }
                    LuBanLockState(
                        lockId = lockId,
                        name = name,
                        memberNodeIds = members,
                        isCollapsed = isCollapsed,
                        shelfX = shelfX,
                        shelfY = shelfY,
                    )
                }
                else -> return null
            }

            val rawCompounds = root["savedCompoundCards"]
            val savedCompoundCards = ArrayList<SavedCompoundCardSpec>()
            if (rawCompounds != null) {
                val cList = rawCompounds as? List<*> ?: return null
                for (rawC in cList) {
                    val cObj = rawC as? Map<*, *> ?: return null
                    val cId = cObj["id"] as? String ?: return null
                    val cTitle = cObj["title"] as? String ?: return null
                    val rawInPorts = cObj["inputPorts"] as? List<*> ?: return null
                    val inPorts = ArrayList<PortType>(rawInPorts.size)
                    for (pItem in rawInPorts) {
                        val pName = pItem as? String ?: return null
                        val pt = PortType.entries.firstOrNull { it.name == pName } ?: return null
                        inPorts.add(pt)
                    }
                    val rawBindings = cObj["inputBindings"] as? List<*> ?: return null
                    val bindings = ArrayList<CompoundInputBinding>(rawBindings.size)
                    for (bItem in rawBindings) {
                        val bObj = bItem as? Map<*, *> ?: return null
                        val tNode = bObj["targetNodeId"] as? String ?: return null
                        val tSlot = bObj.optInt("targetSlot", 0)
                        val pName = bObj["portType"] as? String ?: return null
                        val pt = PortType.entries.firstOrNull { it.name == pName } ?: return null
                        bindings.add(CompoundInputBinding(tNode, tSlot, pt))
                    }
                    val outTypeRaw = cObj["outputType"]
                    val outType: PortType? = when (outTypeRaw) {
                        null -> null
                        is String -> PortType.entries.firstOrNull { it.name == outTypeRaw } ?: return null
                        else -> return null
                    }
                    val outNodeIdRaw = cObj["outputNodeId"]
                    val outNodeId: String? = when (outNodeIdRaw) {
                        null -> null
                        is String -> outNodeIdRaw
                        else -> return null
                    }
                    val primName = cObj["primaryTenonGroup"] as? String ?: return null
                    val primGroup = PortType.entries.firstOrNull { it.name == primName } ?: return null

                    val rawIntNodes = cObj["internalNodes"] as? List<*> ?: return null
                    val intNodes = ArrayList<PersistedNode>(rawIntNodes.size)
                    for (rawN in rawIntNodes) {
                        val parsedN = parsePersistedNode(rawN) ?: return null
                        // Strict 1-level invariant: reject any nested compound node inside a saved block
                        if (CardCatalog.byId(parsedN.definitionId) == null) return null
                        intNodes.add(parsedN)
                    }
                    val rawIntEdges = cObj["internalEdges"] as? List<*> ?: return null
                    val intEdges = ArrayList<GraphEdge>(rawIntEdges.size)
                    for (rawE in rawIntEdges) {
                        val eObj = rawE as? Map<*, *> ?: return null
                        val fromId = eObj["fromId"] as? String ?: return null
                        val toId = eObj["toId"] as? String ?: return null
                        val toSlot = eObj.optInt("toInputSlot", 0)
                        val pName = eObj["portType"] as? String ?: return null
                        val pt = PortType.entries.firstOrNull { it.name == pName } ?: return null
                        intEdges.add(GraphEdge(fromId, toId, toSlot, pt))
                    }
                    savedCompoundCards.add(
                        SavedCompoundCardSpec(
                            id = cId,
                            title = cTitle,
                            inputPorts = inPorts,
                            inputBindings = bindings,
                            outputType = outType,
                            outputNodeId = outNodeId,
                            primaryTenonGroup = primGroup,
                            internalNodes = intNodes,
                            internalEdges = intEdges,
                        ),
                    )
                }
            }

            PersistedWorkbenchState(
                version = version,
                activeBlueprintIndex = activeBlueprintIndex,
                completedBlueprints = completedBlueprints,
                unlockedCardIds = unlockedCardIds,
                unlockAllMode = unlockAllMode,
                nodes = nodes,
                edges = edges,
                cardPoses = cardPoses,
                widgetPoses = widgetPoses,
                luBanLock = luBanLock,
                savedCompoundCards = savedCompoundCards,
            )
        } catch (_: Throwable) {
            null
        }
    }

    fun captureFromGraph(
        graph: DataflowGraph,
        cardPoses: Map<String, SavedCardPose>,
        widgetPoses: Map<String, SavedWidgetPose>,
        activeBlueprintIndex: Int,
        completedBlueprints: Set<Int>,
        unlockedCardIds: Set<String>,
        unlockAllMode: Boolean,
        savedCompoundCards: List<SavedCompoundCardSpec> = emptyList(),
    ): PersistedWorkbenchState {
        val persistedNodes = graph.nodes.values.map { n ->
            PersistedNode(
                instanceId = n.instanceId,
                definitionId = n.definition.id,
                paramValue = n.paramValue,
                secondaryParam = n.secondaryParam,
                editableRows = n.editableRows.toList(),
                clockSeconds = n.clockSeconds,
            )
        }
        return PersistedWorkbenchState(
            version = 3,
            activeBlueprintIndex = activeBlueprintIndex,
            completedBlueprints = completedBlueprints.toSet(),
            unlockedCardIds = unlockedCardIds.toSet(),
            unlockAllMode = unlockAllMode,
            nodes = persistedNodes,
            edges = graph.edges,
            cardPoses = LinkedHashMap(cardPoses),
            widgetPoses = LinkedHashMap(widgetPoses),
            luBanLock = graph.luBanLock,
            savedCompoundCards = savedCompoundCards.toList(),
        )
    }

    fun restoreIntoGraph(state: PersistedWorkbenchState, graph: DataflowGraph) {
        graph.clear()
        val compoundDefs = HashMap<String, CardDefinition>()
        for (spec in state.savedCompoundCards) {
            DataflowGraph.buildCompoundCardDefinition(spec)?.let { def ->
                compoundDefs[spec.id] = def
            }
        }
        for (pn in state.nodes) {
            val def = CardCatalog.byId(pn.definitionId) ?: compoundDefs[pn.definitionId] ?: continue
            graph.addCard(
                definition = def,
                instanceId = pn.instanceId,
                initialParam = pn.paramValue,
                secondaryParam = pn.secondaryParam,
                editableRows = pn.editableRows,
                clockSeconds = pn.clockSeconds,
            )
        }
        for (e in state.edges) {
            graph.connect(e.fromId, e.toId, e.toInputSlot)
        }
        graph.restoreLuBanLockState(state.luBanLock)
        graph.evaluateIncremental(null)
    }

    fun computeFullStateHash(state: PersistedWorkbenchState, graph: DataflowGraph): String {
        val sb = StringBuilder(1024)
        sb.append("SUNMAO_WORKBENCH_V").append(state.version).append('\n')
        sb.append("BP:").append(state.activeBlueprintIndex)
            .append('|').append(state.completedBlueprints.sorted().joinToString(","))
            .append('|').append(state.unlockedCardIds.sorted().joinToString(","))
            .append('|').append(state.unlockAllMode)
            .append('\n')

        for (spec in state.savedCompoundCards.sortedBy { it.id }) {
            sb.append("CC:").append(spec.id)
                .append('|').append(spec.title)
                .append('|').append(spec.inputPorts.joinToString(",") { it.name })
                .append('|').append(spec.outputType?.name ?: "NONE")
                .append('|').append(spec.outputNodeId ?: "NONE")
                .append('|').append(spec.primaryTenonGroup.name)
                .append('|').append(spec.internalNodes.size)
                .append('|').append(spec.internalEdges.size)
                .append('\n')
        }

        for ((id, pose) in state.cardPoses.entries.sortedBy { it.key }) {
            sb.append("CP:").append(id)
                .append('|').append(DataflowGraph.canonFloat4(pose.x))
                .append('|').append(DataflowGraph.canonFloat4(pose.y))
                .append('|').append(pose.layer)
                .append('|').append(DataflowGraph.canonFloat4(pose.rollDeg))
                .append('\n')
        }

        for ((id, wp) in state.widgetPoses.entries.sortedBy { it.key }) {
            sb.append("WP:").append(id)
                .append('|').append(wp.widgetId)
                .append('|').append(DataflowGraph.canonFloat4(wp.x))
                .append('|').append(DataflowGraph.canonFloat4(wp.y))
                .append('|').append(DataflowGraph.canonFloat4(wp.z))
                .append('|').append(DataflowGraph.canonFloat4(wp.pitchDeg))
                .append('|').append(DataflowGraph.canonFloat4(wp.scale))
                .append('|').append(wp.visible)
                .append('\n')
        }

        sb.append("GH:").append(graph.computeStateHash()).append('\n')
        return DataflowGraph.sha256Hex(sb.toString())
    }

    // ---- Encoding helpers ----

    private fun appendPersistedNode(sb: StringBuilder, n: PersistedNode) {
        sb.append('{')
        sb.append("\"instanceId\":"); appendJsonString(sb, n.instanceId)
        sb.append(",\"definitionId\":"); appendJsonString(sb, n.definitionId)
        sb.append(",\"paramValue\":").append(safeDouble(n.paramValue))
        sb.append(",\"secondaryParam\":").append(safeDouble(n.secondaryParam))
        sb.append(",\"clockSeconds\":").append(safeDouble(n.clockSeconds))
        sb.append(",\"editableRows\":[")
        for ((rIdx, row) in n.editableRows.withIndex()) {
            if (rIdx > 0) sb.append(',')
            sb.append('{')
            sb.append("\"item\":"); appendJsonString(sb, row.item)
            sb.append(",\"category\":"); appendJsonString(sb, row.category)
            sb.append(",\"amount\":").append(safeDouble(row.amount))
            sb.append('}')
        }
        sb.append("]}")
    }

    private fun parsePersistedNode(raw: Any?): PersistedNode? {
        val obj = raw as? Map<*, *> ?: return null
        val instanceId = obj["instanceId"] as? String ?: return null
        val definitionId = obj["definitionId"] as? String ?: return null
        val paramValue = obj.reqDouble("paramValue") ?: return null
        val secondaryParam = obj.optDouble("secondaryParam", 0.0)
        val clockSeconds = obj.optDouble("clockSeconds", 0.0)
        val rawRows = obj["editableRows"] as? List<*> ?: emptyList<Any?>()
        val editableRows = ArrayList<EditableTableRow>(rawRows.size)
        for (rawRow in rawRows) {
            val rObj = rawRow as? Map<*, *> ?: return null
            val item = rObj["item"] as? String ?: return null
            val cat = rObj["category"] as? String ?: return null
            val amt = rObj.reqDouble("amount") ?: return null
            editableRows.add(EditableTableRow(item, cat, amt))
        }
        return PersistedNode(
            instanceId = instanceId,
            definitionId = definitionId,
            paramValue = paramValue,
            secondaryParam = secondaryParam,
            editableRows = editableRows,
            clockSeconds = clockSeconds,
        )
    }

    private fun safeDouble(v: Double): String = if (v.isFinite()) v.toString() else "0.0"

    private fun safeFloat(v: Float): String = if (v.isFinite()) v.toString() else "0.0"

    internal fun appendJsonString(sb: StringBuilder, text: String) {
        sb.append('"')
        for (ch in text) {
            when (ch) {
                '"' -> sb.append("\\\"")
                '\\' -> sb.append("\\\\")
                '\b' -> sb.append("\\b")
                '\u000C' -> sb.append("\\f")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> {
                    val code = ch.code
                    if (code < 0x20) {
                        sb.append("\\u")
                        sb.append(code.toString(16).padStart(4, '0'))
                    } else {
                        sb.append(ch)
                    }
                }
            }
        }
        sb.append('"')
    }

    // ---- Map accessor helpers ----

    private fun Map<*, *>.reqInt(key: String): Int? = (this[key] as? Number)?.toInt()

    private fun Map<*, *>.optInt(key: String, default: Int): Int = (this[key] as? Number)?.toInt() ?: default

    private fun Map<*, *>.reqDouble(key: String): Double? {
        val d = (this[key] as? Number)?.toDouble() ?: return null
        return if (d.isFinite()) d else null
    }

    private fun Map<*, *>.optDouble(key: String, default: Double): Double {
        val d = (this[key] as? Number)?.toDouble() ?: return default
        return if (d.isFinite()) d else default
    }

    private fun Map<*, *>.reqFloat(key: String): Float? {
        val f = (this[key] as? Number)?.toFloat() ?: return null
        return if (f.isFinite()) f else null
    }

    private fun Map<*, *>.optFloat(key: String, default: Float): Float {
        val f = (this[key] as? Number)?.toFloat() ?: return default
        return if (f.isFinite()) f else default
    }

    // ---- Pure-Kotlin recursive-descent RFC 8259 JSON parser ----

    private class JsonParser(private val src: String) {
        private var pos = 0
        private var depth = 0

        fun parseRoot(): Any? {
            skipWs()
            val value = parseValue()
            skipWs()
            if (pos != src.length) {
                throw IllegalArgumentException("Trailing characters at $pos")
            }
            return value
        }

        private fun parseValue(): Any? {
            skipWs()
            if (pos >= src.length) throw IllegalArgumentException("Unexpected EOF")
            return when (src[pos]) {
                '{' -> parseObject()
                '[' -> parseArray()
                '"' -> parseString()
                't' -> parseLiteral("true", true)
                'f' -> parseLiteral("false", false)
                'n' -> parseLiteral("null", null)
                '-', in '0'..'9' -> parseNumber()
                else -> throw IllegalArgumentException("Unexpected char '${src[pos]}' at $pos")
            }
        }

        private fun parseObject(): Map<String, Any?> {
            if (++depth > 64) throw IllegalArgumentException("Max JSON depth exceeded")
            expect('{')
            skipWs()
            val map = LinkedHashMap<String, Any?>()
            if (pos < src.length && src[pos] == '}') {
                pos++
                depth--
                return map
            }
            while (true) {
                skipWs()
                val key = parseString()
                skipWs()
                expect(':')
                val value = parseValue()
                map[key] = value
                skipWs()
                if (pos >= src.length) throw IllegalArgumentException("Unterminated object")
                when (src[pos]) {
                    ',' -> pos++
                    '}' -> {
                        pos++
                        depth--
                        return map
                    }
                    else -> throw IllegalArgumentException("Expected ',' or '}' at $pos")
                }
            }
        }

        private fun parseArray(): List<Any?> {
            if (++depth > 64) throw IllegalArgumentException("Max JSON depth exceeded")
            expect('[')
            skipWs()
            val list = ArrayList<Any?>()
            if (pos < src.length && src[pos] == ']') {
                pos++
                depth--
                return list
            }
            while (true) {
                list.add(parseValue())
                skipWs()
                if (pos >= src.length) throw IllegalArgumentException("Unterminated array")
                when (src[pos]) {
                    ',' -> pos++
                    ']' -> {
                        pos++
                        depth--
                        return list
                    }
                    else -> throw IllegalArgumentException("Expected ',' or ']' at $pos")
                }
            }
        }

        private fun parseString(): String {
            expect('"')
            val sb = StringBuilder()
            while (pos < src.length) {
                val ch = src[pos++]
                when (ch) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (pos >= src.length) throw IllegalArgumentException("Unterminated escape")
                        when (val esc = src[pos++]) {
                            '"' -> sb.append('"')
                            '\\' -> sb.append('\\')
                            '/' -> sb.append('/')
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                if (pos + 4 > src.length) throw IllegalArgumentException("Incomplete unicode escape")
                                val hex = src.substring(pos, pos + 4)
                                pos += 4
                                sb.append(hex.toInt(16).toChar())
                            }
                            else -> throw IllegalArgumentException("Invalid escape '\\$esc'")
                        }
                    }
                    else -> {
                        if (ch.code < 0x20) throw IllegalArgumentException("Unescaped control char")
                        sb.append(ch)
                    }
                }
            }
            throw IllegalArgumentException("Unterminated string")
        }

        private fun parseNumber(): Number {
            val start = pos
            if (pos < src.length && src[pos] == '-') pos++
            if (pos >= src.length || src[pos] !in '0'..'9') {
                throw IllegalArgumentException("Invalid number at $start")
            }
            if (src[pos] == '0') {
                pos++
            } else {
                while (pos < src.length && src[pos] in '0'..'9') pos++
            }
            var isFloat = false
            if (pos < src.length && src[pos] == '.') {
                isFloat = true
                pos++
                if (pos >= src.length || src[pos] !in '0'..'9') {
                    throw IllegalArgumentException("Invalid fractional number at $start")
                }
                while (pos < src.length && src[pos] in '0'..'9') pos++
            }
            if (pos < src.length && (src[pos] == 'e' || src[pos] == 'E')) {
                isFloat = true
                pos++
                if (pos < src.length && (src[pos] == '+' || src[pos] == '-')) pos++
                if (pos >= src.length || src[pos] !in '0'..'9') {
                    throw IllegalArgumentException("Invalid exponent at $start")
                }
                while (pos < src.length && src[pos] in '0'..'9') pos++
            }
            val token = src.substring(start, pos)
            return if (isFloat) {
                token.toDouble()
            } else {
                token.toLongOrNull() ?: token.toDouble()
            }
        }

        private fun parseLiteral(expected: String, result: Any?): Any? {
            if (!src.startsWith(expected, pos)) {
                throw IllegalArgumentException("Expected '$expected' at $pos")
            }
            pos += expected.length
            return result
        }

        private fun expect(ch: Char) {
            if (pos >= src.length || src[pos] != ch) {
                throw IllegalArgumentException("Expected '$ch' at $pos")
            }
            pos++
        }

        private fun skipWs() {
            while (pos < src.length) {
                when (src[pos]) {
                    ' ', '\t', '\r', '\n' -> pos++
                    else -> return
                }
            }
        }
    }
}
