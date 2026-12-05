package com.oliverluo.sunmao.graph

data class ValidationIssue(
    val severity: Severity,
    val scope: String,
    val message: String,
) {
    enum class Severity {
        ERROR,
        WARNING,
    }
}

/**
 * Pure-Kotlin structural, type-safety, DAG acyclicity, and progression validator
 * for SunMao's card catalog, apprentice blueprints, living-room templates, and
 * Lu Ban roadshow graph (zero Android dependencies; runs directly in JVM unit tests).
 */
object SunMaoCatalogValidator {
    const val DEFAULT_MAX_CARD_SLOTS: Int = 12
    private const val MIN_BOARD_X: Float = -0.92f
    private const val MAX_BOARD_X: Float = 0.92f
    private const val MIN_BOARD_Y: Float = -0.34f
    private const val MAX_BOARD_Y: Float = 0.48f

    fun validateAll(
        cards: List<CardDefinition> = CardCatalog.allDefinitions,
        starterUnlocked: Set<String> = ApprenticeBlueprints.starterUnlockedCardIds,
        blueprints: List<ApprenticeBlueprint> = ApprenticeBlueprints.blueprints,
        templates: List<LivingRoomTemplate> = ApprenticeBlueprints.livingRoomTemplates,
        roadshowCards: List<BlueprintCardSpec> = ApprenticeBlueprints.luBanRoadshowCards,
        roadshowEdges: List<BlueprintEdgeSpec> = ApprenticeBlueprints.luBanRoadshowEdges,
        maxCardSlots: Int = DEFAULT_MAX_CARD_SLOTS,
    ): List<ValidationIssue> {
        val issues = mutableListOf<ValidationIssue>()

        if (cards.isEmpty()) {
            issues += ValidationIssue(ValidationIssue.Severity.ERROR, "catalog", "卡片目录不能为空")
            return issues
        }

        // 1. Card catalog contract checks (unique IDs, non-empty labels, valid ports & params)
        val seenCardIds = HashSet<String>(cards.size * 2)
        val cardMap = LinkedHashMap<String, CardDefinition>(cards.size * 2)
        for (card in cards) {
            val scope = "card:${card.id.ifBlank { "<blank>" }}"
            if (card.id.isBlank()) {
                issues += ValidationIssue(ValidationIssue.Severity.ERROR, scope, "CardDefinition.id 不能为空")
                continue
            }
            if (!seenCardIds.add(card.id)) {
                issues += ValidationIssue(ValidationIssue.Severity.ERROR, scope, "存在重复 CardDefinition.id: ${card.id}")
            } else {
                cardMap[card.id] = card
            }

            if (card.title.isBlank()) {
                issues += ValidationIssue(ValidationIssue.Severity.ERROR, scope, "卡片标题不能为空")
            } else if (card.title.length > 4) {
                issues += ValidationIssue(ValidationIssue.Severity.WARNING, scope, "标题建议 1..4 字，避免空间卡面截断")
            }

            if (card.inputPorts.size > 2) {
                issues += ValidationIssue(ValidationIssue.Severity.ERROR, scope, "3D 卡面当前仅支持 0..2 个输入榫槽")
            }
            if (card.inputPorts.size == 2) {
                if (card.inputPortLabels.size != 2 || card.inputPortLabels.any { it.isBlank() }) {
                    issues += ValidationIssue(ValidationIssue.Severity.ERROR, scope, "双入卡必须提供 2 个非空 inputPortLabels")
                }
            } else if (card.inputPortLabels.any { it.isBlank() }) {
                issues += ValidationIssue(ValidationIssue.Severity.ERROR, scope, "inputPortLabels 中存在空标签")
            }

            when (card.role) {
                CardRole.SOURCE -> if (card.inputPorts.isNotEmpty() || card.outputType == null) {
                    issues += ValidationIssue(ValidationIssue.Severity.ERROR, scope, "SOURCE 必须 0 输入且有输出榫形")
                }
                CardRole.TRANSFORM -> if (card.inputPorts.isEmpty() || card.outputType == null) {
                    issues += ValidationIssue(ValidationIssue.Severity.ERROR, scope, "TRANSFORM 必须至少 1 个输入且有输出榫形")
                }
                CardRole.SINK -> if (card.inputPorts.isEmpty() || card.outputType != null) {
                    issues += ValidationIssue(ValidationIssue.Severity.ERROR, scope, "SINK 必须至少 1 个输入且无输出榫形")
                }
            }

            card.defaultParam?.let { p ->
                if (p.key.isBlank() || p.labelZh.isBlank()) {
                    issues += ValidationIssue(ValidationIssue.Severity.ERROR, scope, "CardParam 的 key 与 labelZh 不能为空")
                }
                val finite = p.min.isFinite() && p.max.isFinite() && p.value.isFinite() && p.step.isFinite()
                if (!finite || p.min > p.max || p.value !in p.min..p.max || p.step <= 0.0) {
                    issues += ValidationIssue(ValidationIssue.Severity.ERROR, scope, "参数范围/默认值/步长非法: $p")
                }
                if (p.optionLabels.any { it.isBlank() }) {
                    issues += ValidationIssue(ValidationIssue.Severity.ERROR, scope, "CardParam.optionLabels 中存在空标签")
                }
            }
        }

        for (id in starterUnlocked) {
            if (!cardMap.containsKey(id)) {
                issues += ValidationIssue(ValidationIssue.Severity.ERROR, "progression", "starterUnlockedCardIds 引用了未知卡片: $id")
            }
        }

        // 2. Apprentice blueprints: unique IDs, contiguous indices, valid DAG wiring, acyclic, solvable & unlock coverage
        if (blueprints.isEmpty()) {
            issues += ValidationIssue(ValidationIssue.Severity.ERROR, "blueprints", "学徒图谱列表不能为空")
        }
        val expectedIndices = (1..blueprints.size).toList()
        if (blueprints.map { it.index } != expectedIndices) {
            issues += ValidationIssue(ValidationIssue.Severity.ERROR, "blueprints", "图谱 index 必须从 1 连续递增")
        }

        val seenBpIds = HashSet<String>(blueprints.size * 2)
        val unlocked = starterUnlocked.filter { cardMap.containsKey(it) }.toMutableSet()

        for (bp in blueprints) {
            val scope = "blueprint:${bp.id.ifBlank { "#${bp.index}" }}"
            if (bp.id.isBlank()) {
                issues += ValidationIssue(ValidationIssue.Severity.ERROR, scope, "图谱 id 不能为空")
            } else if (!seenBpIds.add(bp.id)) {
                issues += ValidationIssue(ValidationIssue.Severity.ERROR, scope, "存在重复图谱 id: ${bp.id}")
            }
            if (bp.titleZh.isBlank()) {
                issues += ValidationIssue(ValidationIssue.Severity.ERROR, scope, "图谱 titleZh 不能为空")
            }
            if (bp.hintZh.isBlank()) {
                issues += ValidationIssue(ValidationIssue.Severity.ERROR, scope, "图谱 hintZh 不能为空")
            }
            if (!cardMap.containsKey(bp.taughtCardId)) {
                issues += ValidationIssue(ValidationIssue.Severity.ERROR, scope, "taughtCardId 引用未知卡片: ${bp.taughtCardId}")
            }

            val ghostSpec = BlueprintCardSpec(
                instanceId = bp.ghost.instanceId,
                definitionId = bp.ghost.definitionId,
                boardX = bp.ghost.boardX,
                boardY = bp.ghost.boardY,
            )
            val allSpecs = bp.starterCards + ghostSpec
            val allEdges = bp.starterEdges + bp.ghost.requiredEdges

            if (allSpecs.size > maxCardSlots) {
                issues += ValidationIssue(
                    ValidationIssue.Severity.ERROR,
                    scope,
                    "卡片数 ${allSpecs.size} 超过工作台上限 MAX_CARD_SLOTS=$maxCardSlots",
                )
            }

            val seenInstances = HashSet<String>(allSpecs.size * 2)
            for (sc in allSpecs) {
                if (sc.instanceId.isBlank()) {
                    issues += ValidationIssue(ValidationIssue.Severity.ERROR, scope, "卡片 instanceId 不能为空")
                } else if (!seenInstances.add(sc.instanceId)) {
                    issues += ValidationIssue(ValidationIssue.Severity.ERROR, scope, "存在重复 instanceId: ${sc.instanceId}")
                }
                if (!cardMap.containsKey(sc.definitionId)) {
                    issues += ValidationIssue(ValidationIssue.Severity.ERROR, scope, "未知卡片 ID: ${sc.definitionId}")
                }
                if (sc.boardX !in MIN_BOARD_X..MAX_BOARD_X || sc.boardY !in MIN_BOARD_Y..MAX_BOARD_Y) {
                    issues += ValidationIssue(
                        ValidationIssue.Severity.WARNING,
                        scope,
                        "${sc.instanceId} 坐标 (${sc.boardX}, ${sc.boardY}) 超出 BoardSpec 范围",
                    )
                }
            }

            if (hasDirectedCycle(seenInstances, allEdges)) {
                issues += ValidationIssue(ValidationIssue.Severity.ERROR, scope, "图谱连边存在有向回环")
            }

            val g = DataflowGraph()
            var starterValid = true
            for (sc in bp.starterCards) {
                val def = cardMap[sc.definitionId]
                if (def == null) {
                    starterValid = false
                    continue
                }
                g.addCard(def, sc.instanceId, sc.initialParam, sc.secondaryParam)
            }
            for (e in bp.starterEdges) {
                val res = g.connect(e.fromId, e.toId, e.toInputSlot)
                if (res !is ConnectionResult.Connected) {
                    starterValid = false
                    issues += ValidationIssue(
                        ValidationIssue.Severity.ERROR,
                        scope,
                        "起始边 ${e.fromId}->${e.toId}[${e.toInputSlot}] 非法: $res",
                    )
                }
            }
            if (starterValid && ApprenticeBlueprints.isBlueprintCompleted(bp, g)) {
                issues += ValidationIssue(ValidationIssue.Severity.ERROR, scope, "未放置幽灵卡时图谱不应已判定通关")
            }

            val ghostDef = cardMap[bp.ghost.definitionId]
            var ghostValid = ghostDef != null
            if (ghostDef != null) {
                g.addCard(ghostDef, bp.ghost.instanceId)
            }
            if (bp.ghost.requiredEdges.isEmpty()) {
                issues += ValidationIssue(ValidationIssue.Severity.ERROR, scope, "ghost.requiredEdges 不能为空")
                ghostValid = false
            }
            for (e in bp.ghost.requiredEdges) {
                val res = g.connect(e.fromId, e.toId, e.toInputSlot)
                if (res !is ConnectionResult.Connected) {
                    ghostValid = false
                    issues += ValidationIssue(
                        ValidationIssue.Severity.ERROR,
                        scope,
                        "目标边 ${e.fromId}->${e.toId}[${e.toInputSlot}] 非法: $res",
                    )
                }
            }
            if (starterValid && ghostValid && !ApprenticeBlueprints.isBlueprintCompleted(bp, g)) {
                issues += ValidationIssue(ValidationIssue.Severity.ERROR, scope, "幽灵入榫后仍未判定通关")
            }

            if (cardMap.containsKey(bp.taughtCardId)) {
                unlocked += bp.taughtCardId
            }
        }

        val unreachable = cardMap.keys - unlocked
        if (unreachable.isNotEmpty()) {
            issues += ValidationIssue(
                ValidationIssue.Severity.ERROR,
                "progression",
                "以下卡片无法通过学徒图谱解锁: $unreachable",
            )
        }

        // 3. Living-room templates topology & acyclicity checks
        val seenTemplateIds = HashSet<String>(templates.size * 2)
        for (tmpl in templates) {
            val scope = "template:${tmpl.id.ifBlank { "<blank>" }}"
            if (tmpl.id.isBlank()) {
                issues += ValidationIssue(ValidationIssue.Severity.ERROR, scope, "模板 id 不能为空")
            } else if (!seenTemplateIds.add(tmpl.id)) {
                issues += ValidationIssue(ValidationIssue.Severity.ERROR, scope, "存在重复模板 id: ${tmpl.id}")
            }
            if (tmpl.titleZh.isBlank() || tmpl.subtitleZh.isBlank()) {
                issues += ValidationIssue(ValidationIssue.Severity.ERROR, scope, "模板标题与副标题不能为空")
            }
            validateStaticGraphSpec(
                scope = scope,
                cards = tmpl.cards,
                edges = tmpl.edges,
                cardMap = cardMap,
                maxCardSlots = maxCardSlots,
                issues = issues,
            )
        }

        // 4. Lu Ban roadshow graph checks
        if (roadshowCards.isNotEmpty() || roadshowEdges.isNotEmpty()) {
            validateStaticGraphSpec(
                scope = "roadshow:luban",
                cards = roadshowCards,
                edges = roadshowEdges,
                cardMap = cardMap,
                maxCardSlots = maxCardSlots,
                issues = issues,
            )
        }

        return issues
    }

    fun hasErrors(issues: List<ValidationIssue>): Boolean =
        issues.any { it.severity == ValidationIssue.Severity.ERROR }

    fun errors(issues: List<ValidationIssue>): List<ValidationIssue> =
        issues.filter { it.severity == ValidationIssue.Severity.ERROR }

    private fun validateStaticGraphSpec(
        scope: String,
        cards: List<BlueprintCardSpec>,
        edges: List<BlueprintEdgeSpec>,
        cardMap: Map<String, CardDefinition>,
        maxCardSlots: Int,
        issues: MutableList<ValidationIssue>,
    ) {
        if (cards.isEmpty()) {
            issues += ValidationIssue(ValidationIssue.Severity.ERROR, scope, "图谱卡片不能为空")
            return
        }
        if (cards.size > maxCardSlots) {
            issues += ValidationIssue(
                ValidationIssue.Severity.ERROR,
                scope,
                "卡片数 ${cards.size} 超过工作台上限 MAX_CARD_SLOTS=$maxCardSlots",
            )
        }
        val seenInstances = HashSet<String>(cards.size * 2)
        val g = DataflowGraph()
        for (c in cards) {
            if (c.instanceId.isBlank()) {
                issues += ValidationIssue(ValidationIssue.Severity.ERROR, scope, "卡片 instanceId 不能为空")
            } else if (!seenInstances.add(c.instanceId)) {
                issues += ValidationIssue(ValidationIssue.Severity.ERROR, scope, "存在重复 instanceId: ${c.instanceId}")
            }
            val def = cardMap[c.definitionId]
            if (def == null) {
                issues += ValidationIssue(ValidationIssue.Severity.ERROR, scope, "未知卡片 ID: ${c.definitionId}")
            } else {
                g.addCard(def, c.instanceId, c.initialParam, c.secondaryParam)
            }
            if (c.boardX !in MIN_BOARD_X..MAX_BOARD_X || c.boardY !in MIN_BOARD_Y..MAX_BOARD_Y) {
                issues += ValidationIssue(
                    ValidationIssue.Severity.WARNING,
                    scope,
                    "${c.instanceId} 坐标 (${c.boardX}, ${c.boardY}) 超出 BoardSpec 范围",
                )
            }
        }
        if (hasDirectedCycle(seenInstances, edges)) {
            issues += ValidationIssue(ValidationIssue.Severity.ERROR, scope, "连边存在有向回环")
        }
        for (e in edges) {
            val res = g.connect(e.fromId, e.toId, e.toInputSlot)
            if (res !is ConnectionResult.Connected) {
                issues += ValidationIssue(
                    ValidationIssue.Severity.ERROR,
                    scope,
                    "非法连边 ${e.fromId}->${e.toId}[${e.toInputSlot}] -> $res",
                )
            }
        }
    }

    /** Kahn's topological sort over explicit node IDs and edge specs to detect any directed cycle. */
    private fun hasDirectedCycle(nodeIds: Set<String>, edges: List<BlueprintEdgeSpec>): Boolean {
        if (nodeIds.isEmpty() || edges.isEmpty()) return false
        val inDeg = HashMap<String, Int>(nodeIds.size * 2)
        val adj = HashMap<String, MutableList<String>>(nodeIds.size * 2)
        for (id in nodeIds) {
            inDeg[id] = 0
            adj[id] = ArrayList(2)
        }
        for (e in edges) {
            if (e.fromId !in nodeIds || e.toId !in nodeIds) continue
            if (e.fromId == e.toId) return true
            adj[e.fromId]!!.add(e.toId)
            inDeg[e.toId] = (inDeg[e.toId] ?: 0) + 1
        }
        val q = ArrayDeque<String>(nodeIds.size)
        for ((id, deg) in inDeg) {
            if (deg == 0) q.addLast(id)
        }
        var visited = 0
        while (q.isNotEmpty()) {
            val cur = q.removeFirst()
            visited++
            for (nxt in adj[cur].orEmpty()) {
                val rem = (inDeg[nxt] ?: 1) - 1
                inDeg[nxt] = rem
                if (rem == 0) q.addLast(nxt)
            }
        }
        return visited < nodeIds.size
    }
}
