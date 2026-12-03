package com.oliverluo.sunmao.graph

import java.security.MessageDigest
import kotlin.math.abs
import kotlin.math.round

sealed class ConnectionResult {
    data class Connected(val edge: GraphEdge, val evalDurationMs: Double) : ConnectionResult()
    data class AlreadyConnected(val edge: GraphEdge) : ConnectionResult()
    data class TypeMismatch(val fromType: PortType?, val toType: PortType?, val targetSlot: Int) : ConnectionResult()
    data class CycleDetected(val fromId: String, val toId: String) : ConnectionResult()
    data class NodeNotFound(val missingId: String) : ConnectionResult()
    data class InvalidSlot(val toId: String, val slot: Int) : ConnectionResult()
}

class DataflowGraph {
    private val nodeMap = LinkedHashMap<String, CardNode>()
    private val edgeList = ArrayList<GraphEdge>()
    private val incomingByNode = HashMap<String, ArrayList<GraphEdge>>()
    private val outgoingByNode = HashMap<String, ArrayList<GraphEdge>>()
    private val outputMap = HashMap<String, DataValue>()
    private val everHadInputSlots = HashMap<String, HashSet<Int>>()

    private var nodeCounter: Int = 0
    private var lockCounter: Int = 0

    val nodes: Map<String, CardNode>
        get() = LinkedHashMap(nodeMap)

    val edges: List<GraphEdge>
        get() = edgeList.toList()

    var luBanLock: LuBanLockState? = null
        private set

    var lastEvalDurationMs: Double = 0.0
        private set

    var evalCount: Long = 0L
        private set

    fun clear() {
        nodeMap.clear()
        edgeList.clear()
        incomingByNode.clear()
        outgoingByNode.clear()
        outputMap.clear()
        everHadInputSlots.clear()
        luBanLock = null
        lastEvalDurationMs = 0.0
        nodeCounter = 0
        lockCounter = 0
    }

    fun addCard(
        definition: CardDefinition,
        instanceId: String? = null,
        initialParam: Double? = null,
        secondaryParam: Double = 0.0,
        editableRows: List<EditableTableRow>? = null,
        clockSeconds: Double = 0.0,
    ): CardNode {
        val id = if (!instanceId.isNullOrBlank()) {
            instanceId
        } else {
            var candidate: String
            do {
                candidate = "card_${++nodeCounter}"
            } while (nodeMap.containsKey(candidate))
            candidate
        }

        val defaultVal = definition.defaultParam?.value ?: 0.0
        val paramVal = if (initialParam != null) {
            val p = definition.defaultParam
            if (p != null) initialParam.coerceIn(p.min, p.max) else initialParam
        } else {
            defaultVal
        }

        val initialRows = when {
            editableRows != null -> editableRows.toMutableList()
            definition.id == CardCatalog.SRC_TABLE ->
                CardCatalog.defaultEditableRowsForPreset(round(paramVal).toInt()).toMutableList()
            else -> mutableListOf()
        }

        val node = CardNode(
            instanceId = id,
            definition = definition,
            paramValue = paramVal,
            secondaryParam = secondaryParam,
            editableRows = initialRows,
            clockSeconds = clockSeconds,
        )
        nodeMap[id] = node
        incomingByNode[id] = ArrayList(2)
        outgoingByNode[id] = ArrayList(2)
        outputMap[id] = if (definition.inputPorts.isEmpty()) {
            safeEvaluate(definition, emptyList(), node.toLiveState())
        } else {
            DataValue.Empty
        }
        return node
    }

    fun removeCard(instanceId: String): Boolean {
        if (!nodeMap.containsKey(instanceId)) return false

        val downstream = outgoingByNode[instanceId]?.map { it.toId }?.distinct().orEmpty()

        val inc = incomingByNode.remove(instanceId).orEmpty()
        for (e in inc) {
            outgoingByNode[e.fromId]?.removeAll { it.toId == instanceId }
        }
        val out = outgoingByNode.remove(instanceId).orEmpty()
        for (e in out) {
            incomingByNode[e.toId]?.removeAll { it.fromId == instanceId }
        }
        edgeList.removeAll { it.fromId == instanceId || it.toId == instanceId }

        nodeMap.remove(instanceId)
        outputMap.remove(instanceId)
        everHadInputSlots.remove(instanceId)

        val currentLock = luBanLock
        if (currentLock != null && instanceId in currentLock.memberNodeIds) {
            val remaining = currentLock.memberNodeIds.filterNot { it == instanceId }
            luBanLock = if (remaining.size >= 2) {
                currentLock.copy(memberNodeIds = remaining)
            } else {
                null
            }
        }

        if (downstream.isNotEmpty()) {
            evaluateIncremental(downstream)
        }
        return true
    }

    fun setParam(instanceId: String, newValue: Double): Double {
        val node = nodeMap[instanceId] ?: return 0.0
        val param = node.definition.defaultParam
        val clamped = if (param != null) newValue.coerceIn(param.min, param.max) else newValue
        if (node.definition.id == CardCatalog.SRC_TABLE) {
            val prevIdx = round(node.paramValue).toInt()
            val nextIdx = round(clamped).toInt()
            if (prevIdx != nextIdx) {
                node.editableRows.clear()
                node.editableRows.addAll(CardCatalog.defaultEditableRowsForPreset(nextIdx))
            }
        }
        node.paramValue = clamped
        return evaluateIncremental(listOf(instanceId))
    }

    fun setSecondaryParam(instanceId: String, newValue: Double): Double {
        val node = nodeMap[instanceId] ?: return 0.0
        node.secondaryParam = newValue
        return evaluateIncremental(listOf(instanceId))
    }

    fun cycleParam(instanceId: String): Double {
        val node = nodeMap[instanceId] ?: return 0.0
        val param = node.definition.defaultParam ?: return evaluateIncremental(listOf(instanceId))
        val next = param.nextCycledValue(node.paramValue)
        return setParam(instanceId, next)
    }

    fun updateTableRowAmount(instanceId: String, rowIndex: Int, delta: Double): Double {
        val node = nodeMap[instanceId] ?: return 0.0
        if (node.editableRows.isEmpty() && node.definition.id == CardCatalog.SRC_TABLE) {
            node.editableRows.addAll(CardCatalog.defaultEditableRowsForPreset(round(node.paramValue).toInt()))
        }
        if (rowIndex !in node.editableRows.indices) return 0.0
        val old = node.editableRows[rowIndex]
        val nextAmount = round2((old.amount + delta).coerceAtLeast(0.0))
        node.editableRows[rowIndex] = old.copy(amount = nextAmount)
        return evaluateIncremental(listOf(instanceId))
    }

    fun setEditableRows(instanceId: String, rows: List<EditableTableRow>): Double {
        val node = nodeMap[instanceId] ?: return 0.0
        node.editableRows.clear()
        node.editableRows.addAll(rows)
        return evaluateIncremental(listOf(instanceId))
    }

    fun connect(fromId: String, toId: String, toInputSlot: Int = -1): ConnectionResult {
        val fromNode = nodeMap[fromId] ?: return ConnectionResult.NodeNotFound(fromId)
        val toNode = nodeMap[toId] ?: return ConnectionResult.NodeNotFound(toId)

        if (fromId == toId) {
            return ConnectionResult.CycleDetected(fromId, toId)
        }

        val fromType = fromNode.definition.outputType
        val targetPorts = toNode.definition.inputPorts

        if (targetPorts.isEmpty()) {
            return if (toInputSlot <= 0) {
                ConnectionResult.TypeMismatch(fromType, null, 0)
            } else {
                ConnectionResult.InvalidSlot(toId, toInputSlot)
            }
        }

        val resolvedSlot: Int
        if (toInputSlot < 0) {
            // Auto-select: prefer lowest unoccupied compatible slot
            val freeCompatible = targetPorts.indices.firstOrNull { slot ->
                fromType != null &&
                    fromType.isCompatibleWith(targetPorts[slot]) &&
                    incomingEdgeOf(toId, slot) == null
            }
            if (freeCompatible != null) {
                resolvedSlot = freeCompatible
            } else {
                // Check if already connected from fromId on any slot
                val already = incomingByNode[toId]?.firstOrNull { it.fromId == fromId }
                if (already != null) {
                    return ConnectionResult.AlreadyConnected(already)
                }
                val firstCompatible = targetPorts.indices.firstOrNull { slot ->
                    fromType != null && fromType.isCompatibleWith(targetPorts[slot])
                }
                if (firstCompatible != null) {
                    resolvedSlot = firstCompatible
                } else {
                    return ConnectionResult.TypeMismatch(fromType, targetPorts.firstOrNull(), 0)
                }
            }
        } else {
            if (toInputSlot >= targetPorts.size) {
                return ConnectionResult.InvalidSlot(toId, toInputSlot)
            }
            resolvedSlot = toInputSlot
        }

        val toType = targetPorts[resolvedSlot]
        if (fromType == null || !fromType.isCompatibleWith(toType)) {
            return ConnectionResult.TypeMismatch(fromType, toType, resolvedSlot)
        }

        val existing = incomingEdgeOf(toId, resolvedSlot)
        if (existing != null && existing.fromId == fromId) {
            return ConnectionResult.AlreadyConnected(existing)
        }

        if (isReachable(startId = toId, targetId = fromId)) {
            return ConnectionResult.CycleDetected(fromId, toId)
        }

        // Replace any existing edge occupying (toId, resolvedSlot)
        if (existing != null) {
            removeEdgeInternal(existing)
        }

        val edge = GraphEdge(
            fromId = fromId,
            toId = toId,
            toInputSlot = resolvedSlot,
            portType = fromType,
        )
        addEdgeInternal(edge)
        everHadInputSlots.getOrPut(toId) { HashSet() }.add(resolvedSlot)

        val evalMs = evaluateIncremental(listOf(toId))
        return ConnectionResult.Connected(edge, evalMs)
    }

    fun disconnect(fromId: String, toId: String, toInputSlot: Int? = null): Boolean {
        val toRemove = edgeList.filter { e ->
            e.fromId == fromId && e.toId == toId && (toInputSlot == null || e.toInputSlot == toInputSlot)
        }
        if (toRemove.isEmpty()) return false
        for (e in toRemove) {
            removeEdgeInternal(e)
        }
        evaluateIncremental(listOf(toId))
        return true
    }

    fun detachCard(instanceId: String): List<GraphEdge> {
        if (!nodeMap.containsKey(instanceId)) return emptyList()
        val removed = edgeList.filter { it.fromId == instanceId || it.toId == instanceId }
        if (removed.isEmpty()) return emptyList()

        val dirtyRoots = LinkedHashSet<String>()
        dirtyRoots.add(instanceId)
        for (e in removed) {
            if (e.fromId == instanceId) {
                dirtyRoots.add(e.toId)
            }
            removeEdgeInternal(e)
        }
        evaluateIncremental(dirtyRoots)
        return removed
    }

    fun incomingEdgeOf(toId: String, slot: Int = 0): GraphEdge? =
        incomingByNode[toId]?.firstOrNull { it.toInputSlot == slot }

    fun incomingEdgesOf(toId: String): List<GraphEdge> =
        incomingByNode[toId]?.sortedBy { it.toInputSlot }.orEmpty()

    fun outgoingEdgesOf(fromId: String): List<GraphEdge> =
        outgoingByNode[fromId]?.toList().orEmpty()

    fun outputOf(instanceId: String): DataValue = outputMap[instanceId] ?: DataValue.Empty

    fun evaluateIncremental(dirtyRoots: Collection<String>? = null): Double {
        val startNs = System.nanoTime()
        if (dirtyRoots == null) {
            evaluateSubgraph(nodeMap.keys)
        } else {
            val affected = collectDownstreamSubgraph(dirtyRoots)
            if (affected.isNotEmpty()) {
                evaluateSubgraph(affected)
            }
        }
        val elapsedMs = (System.nanoTime() - startNs) / 1_000_000.0
        lastEvalDurationMs = elapsedMs
        evalCount++
        return elapsedMs
    }

    fun advanceLiveTime(deltaSeconds: Double): List<String> {
        if (deltaSeconds <= 0.0) return emptyList()
        val dirtyRoots = ArrayList<String>()
        for (node in nodeMap.values) {
            when (node.definition.id) {
                CardCatalog.SRC_CLOCK -> {
                    node.clockSeconds = round2(node.clockSeconds + deltaSeconds)
                    dirtyRoots.add(node.instanceId)
                }
                CardCatalog.SRC_TIMER -> {
                    if (node.secondaryParam >= 0.5) {
                        val maxDur = node.paramValue.coerceAtLeast(1.0)
                        node.clockSeconds = round2((node.clockSeconds + deltaSeconds).coerceAtMost(maxDur))
                        dirtyRoots.add(node.instanceId)
                    }
                }
            }
        }
        if (dirtyRoots.isEmpty()) return emptyList()

        val startNs = System.nanoTime()
        val affected = collectDownstreamSubgraph(dirtyRoots)
        val evaluatedOrder = evaluateSubgraph(affected)
        val elapsedMs = (System.nanoTime() - startNs) / 1_000_000.0
        lastEvalDurationMs = elapsedMs
        evalCount++
        return evaluatedOrder
    }

    fun collapseToLuBanLock(
        memberNodeIds: List<String>,
        name: String = "八卡鲁班锁",
        shelfX: Float = -0.58f,
        shelfY: Float = -0.10f,
    ): Boolean {
        val uniqueIds = memberNodeIds.distinct()
        if (uniqueIds.size < 2) return false
        if (!uniqueIds.all { nodeMap.containsKey(it) }) return false

        val lockId = "luban_${++lockCounter}"
        luBanLock = LuBanLockState(
            lockId = lockId,
            name = name.trim().ifEmpty { "八卡鲁班锁" },
            memberNodeIds = uniqueIds,
            isCollapsed = true,
            shelfX = shelfX,
            shelfY = shelfY,
        )
        return true
    }

    fun expandLuBanLock(): List<String> {
        val restored = luBanLock?.memberNodeIds ?: return emptyList()
        luBanLock = null
        return restored
    }

    internal fun restoreLuBanLockState(lock: LuBanLockState?) {
        if (lock == null || !lock.isCollapsed) {
            luBanLock = null
            return
        }
        val validIds = lock.memberNodeIds.distinct().filter { nodeMap.containsKey(it) }
        if (validIds.size >= 2) {
            luBanLock = lock.copy(memberNodeIds = validIds, isCollapsed = true)
        } else {
            luBanLock = null
        }
    }

    fun findLuBanCandidateNodes(): List<String> {
        if (nodeMap.size < 2 || edgeList.isEmpty()) return emptyList()

        // Keep connected SINK_POSTER outside on the wall so it remains a live room display
        val excludedPosterIds = nodeMap.values
            .filter { n ->
                n.definition.id == CardCatalog.SINK_POSTER &&
                    incomingByNode[n.instanceId]?.isNotEmpty() == true
            }
            .map { it.instanceId }
            .toSet()

        val pool = nodeMap.keys.filterNot { it in excludedPosterIds }.toSet()
        val effectivePool = if (pool.size >= 2) pool else nodeMap.keys.toSet()

        // Build undirected adjacency within effectivePool to find largest connected component
        val undir = HashMap<String, ArrayList<String>>(effectivePool.size * 2)
        for (id in effectivePool) {
            undir[id] = ArrayList(2)
        }
        for (e in edgeList) {
            if (e.fromId in effectivePool && e.toId in effectivePool) {
                undir[e.fromId]?.add(e.toId)
                undir[e.toId]?.add(e.fromId)
            }
        }

        val visited = HashSet<String>()
        var bestComponent: List<String> = emptyList()
        for (id in effectivePool) {
            if (id in visited || undir[id].isNullOrEmpty()) continue
            val comp = ArrayList<String>()
            val q = ArrayDeque<String>()
            visited.add(id)
            q.addLast(id)
            while (q.isNotEmpty()) {
                val cur = q.removeFirst()
                comp.add(cur)
                for (nxt in undir[cur].orEmpty()) {
                    if (visited.add(nxt)) {
                        q.addLast(nxt)
                    }
                }
            }
            if (comp.size > bestComponent.size) {
                bestComponent = comp
            }
        }

        if (bestComponent.size < 2) return emptyList()
        val ordered = topologicalOrder(bestComponent.toSet())
        return if (ordered.size > 8) ordered.take(8) else ordered
    }

    fun computeStateHash(): String {
        val sb = StringBuilder(512)
        sb.append("SUNMAO_GRAPH_V2\n")

        val sortedNodes = nodeMap.values.sortedBy { it.instanceId }
        for (n in sortedNodes) {
            sb.append("N:")
                .append(n.instanceId).append('|')
                .append(n.definition.id).append('|')
                .append(canonDouble2(n.paramValue)).append('|')
                .append(canonDouble2(n.secondaryParam)).append('|')
                .append(canonDouble2(n.clockSeconds)).append('|')
            for ((idx, row) in n.editableRows.withIndex()) {
                if (idx > 0) sb.append(';')
                sb.append(row.item).append(',').append(row.category).append(',').append(canonDouble2(row.amount))
            }
            sb.append('\n')
        }

        val sortedEdges = edgeList.sortedWith(
            compareBy<GraphEdge>({ it.fromId }, { it.toId }, { it.toInputSlot }, { it.portType.name }),
        )
        for (e in sortedEdges) {
            sb.append("E:")
                .append(e.fromId).append("->")
                .append(e.toId).append(':')
                .append(e.toInputSlot).append(':')
                .append(e.portType.name).append('\n')
        }

        val lock = luBanLock
        if (lock == null) {
            sb.append("L:null\n")
        } else {
            sb.append("L:")
                .append(lock.lockId).append('|')
                .append(lock.name).append('|')
                .append(lock.isCollapsed).append('|')
                .append(canonFloat4(lock.shelfX)).append('|')
                .append(canonFloat4(lock.shelfY)).append('|')
                .append(lock.memberNodeIds.joinToString(","))
                .append('\n')
        }

        return sha256Hex(sb.toString())
    }

    // ---- Internal evaluation & graph helpers ----

    private fun addEdgeInternal(edge: GraphEdge) {
        edgeList.add(edge)
        incomingByNode.getOrPut(edge.toId) { ArrayList(2) }.add(edge)
        outgoingByNode.getOrPut(edge.fromId) { ArrayList(2) }.add(edge)
    }

    private fun removeEdgeInternal(edge: GraphEdge) {
        edgeList.remove(edge)
        incomingByNode[edge.toId]?.remove(edge)
        outgoingByNode[edge.fromId]?.remove(edge)
    }

    private fun collectDownstreamSubgraph(roots: Collection<String>): LinkedHashSet<String> {
        val affected = LinkedHashSet<String>()
        val queue = ArrayDeque<String>()
        for (root in roots) {
            if (nodeMap.containsKey(root) && affected.add(root)) {
                queue.addLast(root)
            }
        }
        while (queue.isNotEmpty()) {
            val cur = queue.removeFirst()
            val outs = outgoingByNode[cur] ?: continue
            for (e in outs) {
                if (nodeMap.containsKey(e.toId) && affected.add(e.toId)) {
                    queue.addLast(e.toId)
                }
            }
        }
        return affected
    }

    private fun topologicalOrder(subset: Set<String>): List<String> {
        val inDegree = HashMap<String, Int>(subset.size * 2)
        for (id in subset) {
            inDegree[id] = 0
        }
        for (id in subset) {
            val outs = outgoingByNode[id] ?: continue
            for (e in outs) {
                if (e.toId in subset) {
                    inDegree[e.toId] = (inDegree[e.toId] ?: 0) + 1
                }
            }
        }

        val queue = ArrayDeque<String>(subset.size)
        for (id in subset) {
            if ((inDegree[id] ?: 0) == 0) {
                queue.addLast(id)
            }
        }

        val ordered = ArrayList<String>(subset.size)
        while (queue.isNotEmpty()) {
            val id = queue.removeFirst()
            ordered.add(id)
            val outs = outgoingByNode[id] ?: continue
            for (e in outs) {
                if (e.toId in subset) {
                    val rem = (inDegree[e.toId] ?: 1) - 1
                    inDegree[e.toId] = rem
                    if (rem == 0) {
                        queue.addLast(e.toId)
                    }
                }
            }
        }
        return ordered
    }

    private fun evaluateSubgraph(subset: Set<String>): List<String> {
        val order = topologicalOrder(subset)
        for (id in order) {
            val node = nodeMap[id] ?: continue
            outputMap[id] = evaluateSingleNode(node)
        }
        // Defensive fallback for any unvisited nodes (unreachable under DAG invariant)
        if (order.size < subset.size) {
            val visited = order.toHashSet()
            for (id in subset) {
                if (id !in visited) {
                    outputMap[id] = DataValue.Stale
                }
            }
        }
        return order
    }

    private fun evaluateSingleNode(node: CardNode): DataValue {
        val ports = node.definition.inputPorts
        if (ports.isEmpty()) {
            return safeEvaluate(node.definition, emptyList(), node.toLiveState())
        }

        val incEdges = incomingByNode[node.instanceId]
        val hadSlots = everHadInputSlots[node.instanceId]
        val inputs = ArrayList<DataValue>(ports.size)
        var anyStale = false
        var allEmpty = true

        for (slot in ports.indices) {
            val edge = incEdges?.firstOrNull { it.toInputSlot == slot }
            val v: DataValue = if (edge != null) {
                outputMap[edge.fromId] ?: DataValue.Empty
            } else if (hadSlots != null && slot in hadSlots) {
                DataValue.Stale
            } else {
                DataValue.Empty
            }
            if (v is DataValue.Stale) anyStale = true
            if (v !is DataValue.Empty) allEmpty = false
            inputs.add(v)
        }

        if (anyStale) return DataValue.Stale
        if (allEmpty) return DataValue.Empty
        return safeEvaluate(node.definition, inputs, node.toLiveState())
    }

    private fun isReachable(startId: String, targetId: String): Boolean {
        if (startId == targetId) return true
        val visited = HashSet<String>()
        val queue = ArrayDeque<String>()
        visited.add(startId)
        queue.addLast(startId)

        while (queue.isNotEmpty()) {
            val cur = queue.removeFirst()
            val outs = outgoingByNode[cur] ?: continue
            for (e in outs) {
                if (e.toId == targetId) return true
                if (visited.add(e.toId)) {
                    queue.addLast(e.toId)
                }
            }
        }
        return false
    }

    private fun safeEvaluate(
        definition: CardDefinition,
        inputs: List<DataValue>,
        state: CardLiveState,
    ): DataValue {
        return try {
            definition.evaluator(inputs, state)
        } catch (_: Throwable) {
            DataValue.Stale
        }
    }

    companion object {
        internal fun round2(v: Double): Double = round(v * 100.0) / 100.0

        internal fun canonDouble2(v: Double): String {
            if (!v.isFinite()) return "0.00"
            val scaled = round(v * 100.0).toLong()
            if (scaled == 0L) return "0.00"
            val sign = if (scaled < 0L) "-" else ""
            val absScaled = abs(scaled)
            val whole = absScaled / 100L
            val frac = absScaled % 100L
            return "$sign$whole.${frac.toString().padStart(2, '0')}"
        }

        internal fun canonFloat4(v: Float): String {
            if (!v.isFinite()) return "0.0000"
            val scaled = round(v.toDouble() * 10000.0).toLong()
            if (scaled == 0L) return "0.0000"
            val sign = if (scaled < 0L) "-" else ""
            val absScaled = abs(scaled)
            val whole = absScaled / 10000L
            val frac = absScaled % 10000L
            return "$sign$whole.${frac.toString().padStart(4, '0')}"
        }

        internal fun sha256Hex(input: String): String {
            val digest = MessageDigest.getInstance("SHA-256")
            val bytes = digest.digest(input.toByteArray(Charsets.UTF_8))
            val hex = CharArray(bytes.size * 2)
            val chars = "0123456789abcdef"
            for (i in bytes.indices) {
                val b = bytes[i].toInt() and 0xFF
                hex[i * 2] = chars[b ushr 4]
                hex[i * 2 + 1] = chars[b and 0x0F]
            }
            return String(hex)
        }
    }
}
