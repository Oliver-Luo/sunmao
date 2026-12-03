package com.oliverluo.sunmao.graph

sealed class ConnectionResult {
    data class Connected(val edge: GraphEdge, val evalDurationMs: Double) : ConnectionResult()
    data class AlreadyConnected(val edge: GraphEdge) : ConnectionResult()
    data class TypeMismatch(val fromType: PortType?, val toType: PortType?) : ConnectionResult()
    data class CycleDetected(val fromId: String, val toId: String) : ConnectionResult()
    data class NodeNotFound(val missingId: String) : ConnectionResult()
}

sealed class FoldResult {
    data class Success(
        val foldedNode: CardNode,
        val replacedIds: List<String>,
        val evalDurationMs: Double,
    ) : FoldResult()

    data class InvalidChain(val reason: String) : FoldResult()
}

sealed class UnfoldResult {
    data class Success(
        val restoredNodes: List<CardNode>,
        val restoredEdges: List<GraphEdge>,
        val evalDurationMs: Double,
    ) : UnfoldResult()

    data class NotFolded(val nodeId: String = "") : UnfoldResult()
}

class DataflowGraph {
    private val nodeMap = LinkedHashMap<String, CardNode>()
    private val edgeList = ArrayList<GraphEdge>()
    private val outputMap = HashMap<String, DataValue>()
    private val hasEverHadInput = HashSet<String>()
    private val savedFoldedList = ArrayList<CardDefinition>()

    private var nodeCounter: Int = 0
    private var foldedCounter: Int = 0

    val nodes: Map<String, CardNode>
        get() = LinkedHashMap(nodeMap)

    val edges: List<GraphEdge>
        get() = edgeList.toList()

    val savedFoldedDefinitions: List<CardDefinition>
        get() = savedFoldedList.toList()

    var lastEvalDurationMs: Double = 0.0
        private set

    var evalCount: Long = 0L
        private set

    fun addCard(
        definition: CardDefinition,
        instanceId: String? = null,
        initialParam: Double? = null,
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

        val node = CardNode(
            instanceId = id,
            definition = definition,
            paramValue = paramVal,
            foldedSpec = null,
        )
        nodeMap[id] = node
        outputMap[id] = if (definition.inputType == null) {
            safeEvaluate(definition, DataValue.Empty, paramVal)
        } else {
            DataValue.Empty
        }
        return node
    }

    fun removeCard(instanceId: String): Boolean {
        if (!nodeMap.containsKey(instanceId)) return false
        nodeMap.remove(instanceId)
        outputMap.remove(instanceId)
        hasEverHadInput.remove(instanceId)
        edgeList.removeAll { it.fromId == instanceId || it.toId == instanceId }
        evaluate()
        return true
    }

    fun setParam(instanceId: String, newValue: Double): Double {
        val node = nodeMap[instanceId] ?: return 0.0
        val param = node.definition.defaultParam
        node.paramValue = if (param != null) newValue.coerceIn(param.min, param.max) else newValue
        return evaluate()
    }

    fun cycleParam(instanceId: String): Double {
        val node = nodeMap[instanceId] ?: return 0.0
        val param = node.definition.defaultParam ?: return evaluate()
        node.paramValue = param.nextCycledValue(node.paramValue)
        return evaluate()
    }

    fun connect(fromId: String, toId: String): ConnectionResult {
        val fromNode = nodeMap[fromId] ?: return ConnectionResult.NodeNotFound(fromId)
        val toNode = nodeMap[toId] ?: return ConnectionResult.NodeNotFound(toId)

        if (fromId == toId) {
            return ConnectionResult.CycleDetected(fromId, toId)
        }

        val fromType = fromNode.definition.outputType
        val toType = toNode.definition.inputType
        if (fromType == null || !fromType.isCompatibleWith(toType)) {
            return ConnectionResult.TypeMismatch(fromType, toType)
        }

        val existing = edgeList.firstOrNull { it.fromId == fromId && it.toId == toId }
        if (existing != null) {
            return ConnectionResult.AlreadyConnected(existing)
        }

        if (isReachable(startId = toId, targetId = fromId)) {
            return ConnectionResult.CycleDetected(fromId, toId)
        }

        // Single-input port: replace any previous incoming edge on target node
        edgeList.removeAll { it.toId == toId }

        val resolvedPortType = if (fromType == PortType.ANY && toType != null) toType else fromType
        val edge = GraphEdge(fromId = fromId, toId = toId, portType = resolvedPortType)
        edgeList.add(edge)
        hasEverHadInput.add(toId)

        val evalMs = evaluate()
        return ConnectionResult.Connected(edge, evalMs)
    }

    fun disconnect(fromId: String, toId: String): Boolean {
        val removed = edgeList.removeAll { it.fromId == fromId && it.toId == toId }
        if (removed) {
            evaluate()
        }
        return removed
    }

    fun disconnectAll(nodeId: String): Int {
        val before = edgeList.size
        edgeList.removeAll { it.fromId == nodeId || it.toId == nodeId }
        val removed = before - edgeList.size
        if (removed > 0) {
            evaluate()
        }
        return removed
    }

    fun evaluate(): Double {
        val startNs = System.nanoTime()

        val inDegree = HashMap<String, Int>(nodeMap.size * 2)
        val adj = HashMap<String, MutableList<String>>(nodeMap.size * 2)
        val incomingFrom = HashMap<String, String>(nodeMap.size * 2)

        for (id in nodeMap.keys) {
            inDegree[id] = 0
            adj[id] = ArrayList(2)
        }

        for (edge in edgeList) {
            if (nodeMap.containsKey(edge.fromId) && nodeMap.containsKey(edge.toId)) {
                inDegree[edge.toId] = (inDegree[edge.toId] ?: 0) + 1
                adj[edge.fromId]?.add(edge.toId)
                incomingFrom[edge.toId] = edge.fromId
                hasEverHadInput.add(edge.toId)
            }
        }

        val queue = ArrayDeque<String>(nodeMap.size)
        for ((id, deg) in inDegree) {
            if (deg == 0) {
                queue.addLast(id)
            }
        }

        val nextOutputs = HashMap<String, DataValue>(nodeMap.size * 2)
        while (queue.isNotEmpty()) {
            val id = queue.removeFirst()
            val node = nodeMap[id] ?: continue

            val outVal: DataValue = if (node.definition.inputType == null) {
                safeEvaluate(node.definition, DataValue.Empty, node.paramValue)
            } else {
                val upId = incomingFrom[id]
                if (upId == null) {
                    if (id in hasEverHadInput) DataValue.Stale else DataValue.Empty
                } else {
                    val upVal = nextOutputs[upId] ?: DataValue.Empty
                    if (upVal is DataValue.Stale || upVal is DataValue.Empty) {
                        DataValue.Stale
                    } else {
                        safeEvaluate(node.definition, upVal, node.paramValue)
                    }
                }
            }
            nextOutputs[id] = outVal

            val neighbors = adj[id] ?: continue
            for (nextId in neighbors) {
                val rem = (inDegree[nextId] ?: 1) - 1
                inDegree[nextId] = rem
                if (rem == 0) {
                    queue.addLast(nextId)
                }
            }
        }

        // Defensive fallback for any unvisited nodes (unreachable under DAG invariant)
        for (id in nodeMap.keys) {
            if (!nextOutputs.containsKey(id)) {
                nextOutputs[id] = DataValue.Stale
            }
        }

        outputMap.clear()
        outputMap.putAll(nextOutputs)

        val elapsedMs = (System.nanoTime() - startNs) / 1_000_000.0
        lastEvalDurationMs = elapsedMs
        evalCount++
        return elapsedMs
    }

    fun outputOf(instanceId: String): DataValue = outputMap[instanceId] ?: DataValue.Empty

    fun incomingEdgeOf(instanceId: String): GraphEdge? =
        edgeList.firstOrNull { it.toId == instanceId }

    fun outgoingEdgesOf(instanceId: String): List<GraphEdge> =
        edgeList.filter { it.fromId == instanceId }

    fun foldChain(chainNodeIds: List<String>, customName: String): FoldResult {
        val invalidReason = validateFoldChain(chainNodeIds)
        if (invalidReason != null) {
            return FoldResult.InvalidChain(invalidReason)
        }

        val chainSet = chainNodeIds.toSet()
        val firstId = chainNodeIds.first()
        val lastId = chainNodeIds.last()
        val entryNode = nodeMap[firstId]!!
        val exitNode = nodeMap[lastId]!!

        val internalNodes = chainNodeIds.map { id ->
            val n = nodeMap[id]!!
            CardNodeSnapshot(
                instanceId = n.instanceId,
                definition = n.definition,
                paramValue = n.paramValue,
            )
        }
        val internalEdges = (0 until chainNodeIds.lastIndex).map { i ->
            val u = chainNodeIds[i]
            val v = chainNodeIds[i + 1]
            edgeList.first { it.fromId == u && it.toId == v }
        }

        val extIn = edgeList.firstOrNull { it.toId == firstId && it.fromId !in chainSet }
        val extOuts = edgeList.filter { it.fromId == lastId && it.toId !in chainSet }
        val inheritedHadInput = (firstId in hasEverHadInput) || (extIn != null)

        var foldedId: String
        do {
            foldedId = "folded_${++foldedCounter}"
        } while (nodeMap.containsKey(foldedId))

        val finalName = customName.trim().ifEmpty { "折叠卡$foldedCounter" }
        val spec = FoldedCardSpec(
            foldedId = foldedId,
            name = finalName,
            internalNodes = internalNodes,
            internalEdges = internalEdges,
            entryNodeId = firstId,
            exitNodeId = lastId,
        )

        val capturedSteps = internalNodes.toList()
        val foldedDef = CardDefinition(
            id = "def_folded_${finalName}_${capturedSteps.joinToString("_") { it.definition.id }}",
            title = finalName,
            role = CardRole.FOLDED,
            inputType = entryNode.definition.inputType,
            outputType = exitNode.definition.outputType,
            defaultParam = null,
            evaluator = { input, _ ->
                var current: DataValue = input
                for ((idx, step) in capturedSteps.withIndex()) {
                    if (idx == 0 && step.definition.inputType == null) {
                        current = safeEvaluate(step.definition, DataValue.Empty, step.paramValue)
                    } else {
                        if (current is DataValue.Stale || current is DataValue.Empty) {
                            current = DataValue.Stale
                            break
                        }
                        current = safeEvaluate(step.definition, current, step.paramValue)
                    }
                }
                current
            },
        )

        val existingSavedIdx = savedFoldedList.indexOfFirst { it.title == finalName }
        if (existingSavedIdx >= 0) {
            savedFoldedList[existingSavedIdx] = foldedDef
        } else {
            savedFoldedList.add(foldedDef)
        }

        // Remove original nodes and all incident edges
        edgeList.removeAll { it.fromId in chainSet || it.toId in chainSet }
        for (id in chainNodeIds) {
            nodeMap.remove(id)
            outputMap.remove(id)
            hasEverHadInput.remove(id)
        }

        val foldedNode = CardNode(
            instanceId = foldedId,
            definition = foldedDef,
            paramValue = 0.0,
            foldedSpec = spec,
        )
        nodeMap[foldedId] = foldedNode
        if (inheritedHadInput) {
            hasEverHadInput.add(foldedId)
        }

        if (extIn != null) {
            edgeList.add(GraphEdge(fromId = extIn.fromId, toId = foldedId, portType = extIn.portType))
        }
        for (eo in extOuts) {
            edgeList.add(GraphEdge(fromId = foldedId, toId = eo.toId, portType = eo.portType))
        }

        val evalMs = evaluate()
        return FoldResult.Success(
            foldedNode = foldedNode,
            replacedIds = chainNodeIds.toList(),
            evalDurationMs = evalMs,
        )
    }

    fun unfoldCard(foldedId: String): UnfoldResult {
        val foldedNode = nodeMap[foldedId]
        val spec = foldedNode?.foldedSpec ?: return UnfoldResult.NotFolded(foldedId)

        val extIn = edgeList.firstOrNull { it.toId == foldedId }
        val extOuts = edgeList.filter { it.fromId == foldedId }
        val hadInput = (foldedId in hasEverHadInput) || (extIn != null)

        // Remove folded node and its incident edges
        edgeList.removeAll { it.fromId == foldedId || it.toId == foldedId }
        nodeMap.remove(foldedId)
        outputMap.remove(foldedId)
        hasEverHadInput.remove(foldedId)

        val restoredNodes = ArrayList<CardNode>(spec.internalNodes.size)
        for (snap in spec.internalNodes) {
            val restored = CardNode(
                instanceId = snap.instanceId,
                definition = snap.definition,
                paramValue = snap.paramValue,
                foldedSpec = null,
            )
            nodeMap[restored.instanceId] = restored
            restoredNodes.add(restored)
        }

        if (hadInput) {
            hasEverHadInput.add(spec.entryNodeId)
        }

        for (ie in spec.internalEdges) {
            edgeList.add(ie)
        }

        if (extIn != null) {
            edgeList.add(GraphEdge(fromId = extIn.fromId, toId = spec.entryNodeId, portType = extIn.portType))
        }
        for (eo in extOuts) {
            edgeList.add(GraphEdge(fromId = spec.exitNodeId, toId = eo.toId, portType = eo.portType))
        }

        val evalMs = evaluate()
        return UnfoldResult.Success(
            restoredNodes = restoredNodes,
            restoredEdges = spec.internalEdges.toList(),
            evalDurationMs = evalMs,
        )
    }

    fun findFoldableChain(): List<String>? {
        val outMap = HashMap<String, MutableList<String>>(nodeMap.size * 2)
        for (e in edgeList) {
            outMap.getOrPut(e.fromId) { ArrayList(2) }.add(e.toId)
        }

        val candidates = ArrayList<List<String>>()
        val path = ArrayList<String>(4)

        fun dfs(current: String) {
            if (path.size in 2..4) {
                if (validateFoldChain(path) == null) {
                    candidates.add(path.toList())
                }
            }
            if (path.size == 4) return
            val nexts = outMap[current] ?: return
            for (nxt in nexts) {
                if (nxt !in path) {
                    path.add(nxt)
                    dfs(nxt)
                    path.removeAt(path.lastIndex)
                }
            }
        }

        for (startId in nodeMap.keys) {
            path.clear()
            path.add(startId)
            dfs(startId)
        }

        if (candidates.isEmpty()) return null

        return candidates.minByOrNull { chain -> scoreFoldCandidate(chain) }
    }

    fun findFoldedCardId(): String? =
        nodeMap.values.firstOrNull { it.isFolded }?.instanceId

    fun clear(clearSavedFolded: Boolean = false) {
        nodeMap.clear()
        edgeList.clear()
        outputMap.clear()
        hasEverHadInput.clear()
        if (clearSavedFolded) {
            savedFoldedList.clear()
        }
        lastEvalDurationMs = 0.0
    }

    // ---- Internal helpers ----

    private fun validateFoldChain(chainNodeIds: List<String>): String? {
        if (chainNodeIds.size !in 2..4) {
            return "折叠链长度需为 2~4 张卡片"
        }
        val chainSet = chainNodeIds.toSet()
        if (chainSet.size != chainNodeIds.size) {
            return "折叠链包含重复卡片"
        }
        for (id in chainNodeIds) {
            if (!nodeMap.containsKey(id)) {
                return "卡片不存在：$id"
            }
        }
        for (i in 0 until chainNodeIds.lastIndex) {
            val u = chainNodeIds[i]
            val v = chainNodeIds[i + 1]
            if (edgeList.none { it.fromId == u && it.toId == v }) {
                return "卡片未按顺序首尾相连"
            }
        }

        val firstId = chainNodeIds.first()
        val lastId = chainNodeIds.last()
        for (e in edgeList) {
            if (e.toId in chainSet && e.toId != firstId && e.fromId !in chainSet) {
                return "链内中间卡片存在外部输入"
            }
            if (e.fromId in chainSet && e.fromId != lastId && e.toId !in chainSet) {
                return "链内中间卡片存在外部输出"
            }
        }
        return null
    }

    private fun scoreFoldCandidate(chain: List<String>): Int {
        val roles = chain.map { nodeMap[it]!!.definition.role }
        val hasFolded = chain.any { nodeMap[it]!!.isFolded }
        val allTransforms = roles.all { it == CardRole.TRANSFORM }
        val sourcePlusTransforms = roles.first() == CardRole.SOURCE &&
            roles.drop(1).all { it == CardRole.TRANSFORM }

        val baseTier = when {
            allTransforms && chain.size == 3 -> 0
            allTransforms && chain.size == 2 -> 10
            sourcePlusTransforms && chain.size == 3 -> 20
            allTransforms && chain.size == 4 -> 30
            chain.size == 3 -> 40
            chain.size == 2 -> 50
            else -> 60
        }
        return baseTier + if (hasFolded) 100 else 0
    }

    private fun isReachable(startId: String, targetId: String): Boolean {
        if (startId == targetId) return true
        val visited = HashSet<String>()
        val queue = ArrayDeque<String>()
        visited.add(startId)
        queue.addLast(startId)

        while (queue.isNotEmpty()) {
            val cur = queue.removeFirst()
            for (e in edgeList) {
                if (e.fromId == cur) {
                    if (e.toId == targetId) return true
                    if (visited.add(e.toId)) {
                        queue.addLast(e.toId)
                    }
                }
            }
        }
        return false
    }

    private fun safeEvaluate(
        definition: CardDefinition,
        input: DataValue,
        paramValue: Double,
    ): DataValue {
        return try {
            definition.evaluator(input, paramValue)
        } catch (_: Throwable) {
            DataValue.Stale
        }
    }
}
