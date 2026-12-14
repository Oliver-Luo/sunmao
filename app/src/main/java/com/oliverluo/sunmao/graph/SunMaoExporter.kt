package com.oliverluo.sunmao.graph

import java.io.File
import java.time.Instant
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.round

data class EvaluatedCardEntry(
    val instanceId: String,
    val definitionId: String,
    val title: String,
    val role: CardRole,
    val inputPorts: List<PortType>,
    val outputType: PortType?,
    val paramSummary: String?,
    val isCompound: Boolean = false,
    val output: DataValue = DataValue.Empty,
)

data class WorkshopGraphSnapshot(
    val workspaceTitle: String,
    val activeTemplateId: String? = null,
    val cards: List<EvaluatedCardEntry>,
    val edges: List<GraphEdge>,
    val luBanLock: LuBanLockState? = null,
    val stateHash: String = "",
    val evalDurationMs: Double = 0.0,
)

sealed class ImportedWorkshopSnapshot {
    data class Valid(
        val schemaVersion: Int,
        val exportedAt: String,
        val workspaceTitle: String,
        val activeTemplateId: String?,
        val stateHash: String,
        val state: PersistedWorkbenchState,
        val hashVerified: Boolean,
    ) : ImportedWorkshopSnapshot()

    data class Invalid(
        val reason: String,
    ) : ImportedWorkshopSnapshot()

    val isValid: Boolean
        get() = this is Valid

    val errorMessage: String?
        get() = (this as? Invalid)?.reason

    fun stateOrNull(): PersistedWorkbenchState? = (this as? Valid)?.state
}

data class ExportResult(
    val reportFile: File,
    val jsonFile: File,
    val markdownPreview: String,
    val cardCount: Int,
    val rowCount: Int,
    val latestReportFile: File? = null,
    val latestJsonFile: File? = null,
    val clipboardSummary: String = "",
    val workspaceTitle: String = "",
    val stateHash: String = "",
)

/**
 * Pure-Kotlin workshop exporter & versioned snapshot serializer for P4《榫卯》.
 * Generates publication-quality Chinese Markdown receipts/reports and lossless
 * schemaVersion=1 JSON snapshots without any Android runtime dependency.
 */
object SunMaoExporter {
    const val SCHEMA_VERSION: Int = 1
    const val LATEST_REPORT_FILENAME: String = "latest_report.md"
    const val LATEST_WORKSPACE_FILENAME: String = "latest_workspace.json"

    private val ISO_STAMP_REGEX = Regex("""^(\d{4})-(\d{2})-(\d{2})[T ](\d{2}):(\d{2}):(\d{2})""")

    fun currentTimestampIso(): String =
        Instant.now().truncatedTo(ChronoUnit.SECONDS).toString()

    fun resolveActiveTemplateId(
        graph: DataflowGraph,
        explicitTemplateId: String? = null,
    ): String? {
        if (!explicitTemplateId.isNullOrBlank()) return explicitTemplateId
        val ids = graph.nodes.keys
        return when {
            "ls_clock" in ids && ("ls_noise" in ids || "ls_kaleido" in ids) ->
                ApprenticeBlueprints.TEMPLATE_LEAN_SHOWCASE_ID
            "bt_table" in ids && ("bt_filter" in ids || "bt_sum" in ids || "bt_receipt" in ids) ->
                ApprenticeBlueprints.TEMPLATE_BUDGET_ID
            "pm_timer" in ids && ("pm_clock" in ids || "pm_poster" in ids) ->
                ApprenticeBlueprints.TEMPLATE_POMODORO_ID
            else -> null
        }
    }

    fun resolveWorkspaceTitle(
        state: PersistedWorkbenchState,
        graph: DataflowGraph,
        activeTemplateId: String? = null,
        explicitTitle: String? = null,
    ): String {
        if (!explicitTitle.isNullOrBlank()) return explicitTitle.trim()

        val resolvedTemplate = resolveActiveTemplateId(graph, activeTemplateId)
        if (resolvedTemplate != null) {
            ApprenticeBlueprints.templateById(resolvedTemplate)?.let { return it.titleZh }
        }

        val ids = graph.nodes.keys
        if ("lb_clock" in ids && ("lb_blend" in ids || "lb_poster" in ids)) {
            return "自由工坊 · 八卡鲁班"
        }

        if (state.activeBlueprintIndex in 1..ApprenticeBlueprints.blueprints.size) {
            val bp = ApprenticeBlueprints.byIndex(state.activeBlueprintIndex)
            val bpNodeIds = buildSet {
                bp.starterCards.forEach { add(it.instanceId) }
                add(bp.ghost.instanceId)
            }
            if (ids.any { it in bpNodeIds }) {
                return "图谱${bp.index} · ${bp.titleZh}"
            }
        }

        return "当前工坊拓扑"
    }

    fun captureGraphSnapshot(
        state: PersistedWorkbenchState,
        graph: DataflowGraph,
        workspaceTitle: String? = null,
        activeTemplateId: String? = null,
    ): WorkshopGraphSnapshot {
        val resolvedTemplateId = resolveActiveTemplateId(graph, activeTemplateId)
        val resolvedTitle = resolveWorkspaceTitle(
            state = state,
            graph = graph,
            activeTemplateId = resolvedTemplateId,
            explicitTitle = workspaceTitle,
        )

        val entries = graph.nodes.values.map { node ->
            val def = node.definition
            val paramText = def.defaultParam?.let { p ->
                "${p.labelZh}:${p.formatDisplay(node.paramValue)}"
            } ?: if (def.id == CardCatalog.SRC_TIMER) {
                if (node.secondaryParam >= 0.5) "状态:运行中" else "状态:已暂停"
            } else {
                null
            }
            EvaluatedCardEntry(
                instanceId = node.instanceId,
                definitionId = def.id,
                title = def.title,
                role = def.role,
                inputPorts = def.inputPorts,
                outputType = def.outputType,
                paramSummary = paramText,
                isCompound = def.isCompound,
                output = graph.outputOf(node.instanceId),
            )
        }

        return WorkshopGraphSnapshot(
            workspaceTitle = resolvedTitle,
            activeTemplateId = resolvedTemplateId,
            cards = entries,
            edges = graph.edges,
            luBanLock = graph.luBanLock ?: state.luBanLock,
            stateHash = SunMaoStateCodec.computeFullStateHash(state, graph),
            evalDurationMs = graph.lastEvalDurationMs,
        )
    }

    fun formatMarkdownReport(
        state: PersistedWorkbenchState,
        graphSnapshot: WorkshopGraphSnapshot,
        timestampIso: String = currentTimestampIso(),
    ): String {
        val title = graphSnapshot.workspaceTitle.ifBlank { "当前工坊拓扑" }
        val hash = resolveStateHash(state, graphSnapshot)
        val lock = graphSnapshot.luBanLock ?: state.luBanLock
        val cardById = graphSnapshot.cards.associateBy { it.instanceId }

        val sb = StringBuilder(2048)
        sb.append("# 榫卯工坊成果报告 · ").append(title).append("\n\n")
        sb.append("- **导出时间**：`").append(timestampIso).append("`\n")
        sb.append("- **拓扑规模**：").append(graphSnapshot.cards.size).append(" 张卡片 · ")
            .append(graphSnapshot.edges.size).append(" 条榫卯连接\n")
        sb.append("- **鲁班锁状态**：")
        if (lock != null && lock.isCollapsed) {
            sb.append("已折叠为「").append(lock.name).append("」（含 ")
                .append(lock.memberNodeIds.size).append(" 卡，实时驱动中）\n")
        } else {
            sb.append("未折叠（展开运行中）\n")
        }
        sb.append("- **状态校验 (SHA-256)**：`").append(hash.take(16)).append("`\n\n")

        // 1. Key live output highlights (conclusion first)
        val highlightLines = buildHighlightLines(graphSnapshot)
        if (highlightLines.isNotEmpty()) {
            sb.append("## 核心成果摘要\n\n")
            for (line in highlightLines) {
                sb.append("- ").append(line).append('\n')
            }
            sb.append('\n')
        }

        // 2. Evaluated Table Outputs
        val tableCards = graphSnapshot.cards.filter { it.output is DataValue.Table }
        if (tableCards.isNotEmpty()) {
            sb.append("## 账单与表格明细\n\n")
            for (card in tableCards) {
                val table = card.output as DataValue.Table
                sb.append("### ").append(card.title).append(" (`").append(card.instanceId).append("`)")
                if (!card.paramSummary.isNullOrBlank()) {
                    sb.append(" · ").append(card.paramSummary)
                }
                sb.append("\n\n")
                appendMarkdownTable(sb, table)
                sb.append('\n')
            }
        }

        // 3. Evaluated Numeric & Image Readouts
        val numericCards = graphSnapshot.cards.filter { it.output is DataValue.NumberVal }
        val imageCards = graphSnapshot.cards.filter { it.output is DataValue.ImageVal }
        val inactiveCards = graphSnapshot.cards.filter { it.output is DataValue.Stale || it.output is DataValue.Empty }

        if (numericCards.isNotEmpty() || imageCards.isNotEmpty() || inactiveCards.isNotEmpty()) {
            sb.append("## 实时读数与终端输出\n\n")
            if (numericCards.isNotEmpty()) {
                sb.append("| 卡片 | 实例 ID | 指标 | 当前读数 |\n")
                sb.append("| --- | --- | --- | ---: |\n")
                for (card in numericCards) {
                    val num = card.output as DataValue.NumberVal
                    val metric = num.label.ifBlank { card.title }
                    sb.append("| ").append(escapeMdCell(card.title))
                        .append(" | `").append(escapeMdCell(card.instanceId)).append('`')
                        .append(" | ").append(escapeMdCell(metric))
                        .append(" | ").append(escapeMdCell(formatNumericOutput(card, num)))
                        .append(" |\n")
                }
                sb.append('\n')
            }
            if (imageCards.isNotEmpty()) {
                for (card in imageCards) {
                    val img = card.output as DataValue.ImageVal
                    val palette = img.paletteName.ifBlank { "程序化纹理" }
                    val blend = if (img.blendMode.isNotBlank()) " · 混合「${img.blendMode}」" else ""
                    sb.append("- **").append(card.title).append("** (`").append(card.instanceId)
                        .append("`)：").append(palette)
                        .append(" · ").append(img.symmetryFolds).append("瓣对称")
                        .append(blend)
                        .append(" (").append(img.width).append('×').append(img.height).append(")\n")
                }
                sb.append('\n')
            }
            if (inactiveCards.isNotEmpty()) {
                for (card in inactiveCards) {
                    val status = if (card.output is DataValue.Stale) "上游已断开（待重连）" else "尚未接入上游"
                    sb.append("- **").append(card.title).append("** (`").append(card.instanceId)
                        .append("`)：").append(status).append('\n')
                }
                sb.append('\n')
            }
        }

        // 4. Card Inventory
        sb.append("## 卡片清单\n\n")
        if (graphSnapshot.cards.isEmpty()) {
            sb.append("- （当前工坊暂无卡片）\n\n")
        } else {
            sb.append("| 实例 ID | 卡片 | 角色 | 输入榫槽 | 输出榫头 | 当前参数 |\n")
            sb.append("| --- | --- | --- | --- | --- | --- |\n")
            for (card in graphSnapshot.cards) {
                val roleZh = when (card.role) {
                    CardRole.SOURCE -> "数据源"
                    CardRole.TRANSFORM -> "变换卡"
                    CardRole.SINK -> "终端组件"
                }
                val inDesc = if (card.inputPorts.isEmpty()) {
                    "无"
                } else {
                    card.inputPorts.joinToString(" + ") { "${it.shapeZh}(${it.labelZh})" }
                }
                val outDesc = card.outputType?.let { "${it.shapeZh}(${it.labelZh})" } ?: "无"
                val paramDesc = card.paramSummary ?: if (card.isCompound) "鲁班复合块" else "—"
                sb.append("| `").append(escapeMdCell(card.instanceId)).append('`')
                    .append(" | ").append(escapeMdCell(card.title))
                    .append(" | ").append(roleZh)
                    .append(" | ").append(escapeMdCell(inDesc))
                    .append(" | ").append(escapeMdCell(outDesc))
                    .append(" | ").append(escapeMdCell(paramDesc))
                    .append(" |\n")
            }
            sb.append('\n')
        }

        // 5. Typed Mortise-and-Tenon DAG Connections
        sb.append("## 榫卯连接拓扑\n\n")
        if (graphSnapshot.edges.isEmpty()) {
            sb.append("- （当前尚无已咬合的榫卯连接）\n")
        } else {
            for (edge in graphSnapshot.edges) {
                val fromCard = cardById[edge.fromId]
                val toCard = cardById[edge.toId]
                val fromLabel = fromCard?.let { "${it.title} (`${it.instanceId}`)" } ?: "`${edge.fromId}`"
                val toLabel = toCard?.let { "${it.title} (`${it.instanceId}`)" } ?: "`${edge.toId}`"
                val slotTag = if (toCard != null && toCard.inputPorts.size > 1) {
                    val slotName = CardCatalog.byId(toCard.definitionId)?.inputPortLabels?.getOrNull(edge.toInputSlot)
                    if (!slotName.isNullOrBlank()) " [入槽${edge.toInputSlot}·$slotName]" else " [入槽${edge.toInputSlot}]"
                } else {
                    ""
                }
                sb.append("- ").append(fromLabel)
                    .append(" ──[").append(edge.portType.shapeZh).append('·').append(edge.portType.labelZh).append("]──> ")
                    .append(toLabel).append(slotTag).append('\n')
            }
        }

        sb.append("\n---\n")
        sb.append("*由 PICO Spatial 应用《榫卯》SunMao 离线导出 · 可配合同名 `.json` 快照跨会话/跨设备无损恢复。*\n")
        return sb.toString()
    }

    fun formatClipboardSummary(
        state: PersistedWorkbenchState,
        graphSnapshot: WorkshopGraphSnapshot,
        timestampIso: String = currentTimestampIso(),
    ): String {
        val title = graphSnapshot.workspaceTitle.ifBlank { "当前工坊拓扑" }
        val lock = graphSnapshot.luBanLock ?: state.luBanLock
        val sb = StringBuilder(512)
        sb.append("【榫卯工坊】").append(title).append(" (").append(timestampIso).append(")\n")
        sb.append("卡片 ").append(graphSnapshot.cards.size).append(" 张 · 连接 ")
            .append(graphSnapshot.edges.size).append(" 条")
        if (lock != null && lock.isCollapsed) {
            sb.append(" · 已折叠为「").append(lock.name).append("」")
        }
        sb.append('\n')

        val primaryTableCard = graphSnapshot.cards.lastOrNull {
            it.definitionId == CardCatalog.SINK_RECEIPT && it.output is DataValue.Table
        } ?: graphSnapshot.cards.lastOrNull {
            it.definitionId == CardCatalog.XF_FILTER && it.output is DataValue.Table
        } ?: graphSnapshot.cards.lastOrNull { it.output is DataValue.Table }

        if (primaryTableCard != null) {
            val table = primaryTableCard.output as DataValue.Table
            val lCol = table.labelColumn.ifBlank { table.columns.firstOrNull().orEmpty() }
            val vCol = table.valueColumn.ifBlank { table.columns.lastOrNull().orEmpty() }
            val prefix = if (vCol == "金额") "¥" else ""
            val sum = table.rows.sumOf { parseNumeric(it[vCol]) }
            sb.append(primaryTableCard.title).append("：共 ").append(table.rows.size).append(" 项")
            if (table.filteredOutRows.isNotEmpty()) {
                sb.append("（筛除 ").append(table.filteredOutRows.size).append(" 项）")
            }
            sb.append("，合计 ").append(prefix).append(formatNumber(sum)).append('\n')
            for (row in table.rows.take(6)) {
                sb.append("  · ").append(row[lCol].orEmpty()).append(" ")
                    .append(prefix).append(row[vCol].orEmpty()).append('\n')
            }
            if (table.rows.size > 6) {
                sb.append("  · ... 共 ").append(table.rows.size).append(" 行\n")
            }
        }

        val gaugeCard = graphSnapshot.cards.lastOrNull {
            it.definitionId == CardCatalog.SINK_GAUGE && it.output is DataValue.NumberVal
        } ?: graphSnapshot.cards.lastOrNull {
            it.definitionId == CardCatalog.XF_SUM && it.output is DataValue.NumberVal
        }
        if (gaugeCard != null) {
            val num = gaugeCard.output as DataValue.NumberVal
            sb.append(gaugeCard.title).append("读数：").append(formatNumericOutput(gaugeCard, num)).append('\n')
        }

        val posterCard = graphSnapshot.cards.lastOrNull {
            it.definitionId == CardCatalog.SINK_POSTER && it.output is DataValue.ImageVal
        }
        if (posterCard != null) {
            val img = posterCard.output as DataValue.ImageVal
            sb.append(posterCard.title).append("：").append(img.paletteName.ifBlank { "纹理" })
                .append(' ').append(img.symmetryFolds).append("瓣对称\n")
        }

        return sb.toString().trimEnd()
    }

    fun formatJsonSnapshot(
        state: PersistedWorkbenchState,
        graphSnapshot: WorkshopGraphSnapshot,
        timestampIso: String = currentTimestampIso(),
    ): String {
        val hash = resolveStateHash(state, graphSnapshot)
        val lock = graphSnapshot.luBanLock ?: state.luBanLock
        val rowCount = countExportedRows(graphSnapshot)

        val compact = StringBuilder(2048)
        compact.append('{')
        compact.append("\"schemaVersion\":").append(SCHEMA_VERSION)
        compact.append(",\"app\":"); SunMaoStateCodec.appendJsonString(compact, "SunMao")
        compact.append(",\"exportedAt\":"); SunMaoStateCodec.appendJsonString(compact, timestampIso)
        compact.append(",\"workspaceTitle\":")
        SunMaoStateCodec.appendJsonString(compact, graphSnapshot.workspaceTitle.ifBlank { "当前工坊拓扑" })
        compact.append(",\"activeTemplateId\":")
        if (graphSnapshot.activeTemplateId == null) {
            compact.append("null")
        } else {
            SunMaoStateCodec.appendJsonString(compact, graphSnapshot.activeTemplateId)
        }
        compact.append(",\"stateHash\":"); SunMaoStateCodec.appendJsonString(compact, hash)
        compact.append(",\"summary\":{")
        compact.append("\"cardCount\":").append(state.nodes.size)
        compact.append(",\"edgeCount\":").append(state.edges.size)
        compact.append(",\"tableRowCount\":").append(rowCount)
        compact.append(",\"luBanCollapsed\":").append(lock?.isCollapsed == true)
        compact.append('}')
        compact.append(",\"workbench\":").append(SunMaoStateCodec.encode(state))
        compact.append('}')

        return prettyFormatJson(compact.toString())
    }

    fun parseJsonSnapshot(json: String): ImportedWorkshopSnapshot {
        if (json.isBlank()) {
            return ImportedWorkshopSnapshot.Invalid("快照 JSON 为空")
        }
        return try {
            val rootAny = SunMaoStateCodec.parseJsonValue(json)
            val root = rootAny as? Map<*, *>
                ?: return ImportedWorkshopSnapshot.Invalid("快照根节点必须是 JSON 对象")

            val rawSchema = root["schemaVersion"] as? Number
                ?: return ImportedWorkshopSnapshot.Invalid("缺少有效的 schemaVersion 字段")
            val schemaDouble = rawSchema.toDouble()
            if (!schemaDouble.isFinite() || schemaDouble != rawSchema.toInt().toDouble()) {
                return ImportedWorkshopSnapshot.Invalid("schemaVersion 必须为整数")
            }
            val schemaVersion = rawSchema.toInt()
            if (schemaVersion != SCHEMA_VERSION) {
                return ImportedWorkshopSnapshot.Invalid(
                    "不支持的快照版本 schemaVersion=$schemaVersion（当前支持 v$SCHEMA_VERSION）",
                )
            }

            val exportedAt = (root["exportedAt"] as? String)?.trim()?.takeIf { it.isNotEmpty() }
                ?: return ImportedWorkshopSnapshot.Invalid("缺少有效的 exportedAt 时间戳")

            val workspaceTitle = root["workspaceTitle"] as? String
                ?: return ImportedWorkshopSnapshot.Invalid("缺少有效的 workspaceTitle 标题")

            val activeTemplateRaw = root["activeTemplateId"]
            val activeTemplateId: String? = when (activeTemplateRaw) {
                null -> null
                is String -> activeTemplateRaw.takeIf { it.isNotBlank() }
                else -> return ImportedWorkshopSnapshot.Invalid("activeTemplateId 字段类型无效")
            }

            val stateHashRaw = root["stateHash"]
            val stateHash: String = when (stateHashRaw) {
                null -> ""
                is String -> stateHashRaw
                else -> return ImportedWorkshopSnapshot.Invalid("stateHash 字段类型无效")
            }

            val workbenchMap = root["workbench"] as? Map<*, *>
                ?: return ImportedWorkshopSnapshot.Invalid("缺少 workbench 工坊拓扑对象")

            val decodedState = SunMaoStateCodec.decodeFromMap(workbenchMap)
                ?: return ImportedWorkshopSnapshot.Invalid("workbench 工坊拓扑数据不完整或已损坏")

            val tempGraph = DataflowGraph()
            SunMaoStateCodec.restoreIntoGraph(decodedState, tempGraph)
            val recomputedHash = SunMaoStateCodec.computeFullStateHash(decodedState, tempGraph)
            val hashVerified = stateHash.isNotEmpty() && stateHash == recomputedHash

            ImportedWorkshopSnapshot.Valid(
                schemaVersion = schemaVersion,
                exportedAt = exportedAt,
                workspaceTitle = workspaceTitle.ifBlank { "当前工坊拓扑" },
                activeTemplateId = activeTemplateId,
                stateHash = stateHash.ifBlank { recomputedHash },
                state = decodedState,
                hashVerified = hashVerified,
            )
        } catch (t: Throwable) {
            val detail = t.message?.takeIf { it.isNotBlank() } ?: t.javaClass.simpleName
            ImportedWorkshopSnapshot.Invalid("JSON 快照解析失败: $detail")
        }
    }

    fun exportToDirectory(
        dir: File,
        state: PersistedWorkbenchState,
        graphSnapshot: WorkshopGraphSnapshot,
        timestampIso: String = currentTimestampIso(),
    ): ExportResult {
        dir.mkdirs()
        val stamp = toFileTimestamp(timestampIso)
        val reportText = formatMarkdownReport(state, graphSnapshot, timestampIso)
        val jsonText = formatJsonSnapshot(state, graphSnapshot, timestampIso)
        val clipboardSummary = formatClipboardSummary(state, graphSnapshot, timestampIso)
        val hash = resolveStateHash(state, graphSnapshot)

        val reportFile = File(dir, "sunmao_report_${stamp}.md")
        val jsonFile = File(dir, "sunmao_workspace_${stamp}.json")
        val latestReportFile = File(dir, LATEST_REPORT_FILENAME)
        val latestJsonFile = File(dir, LATEST_WORKSPACE_FILENAME)

        writeFileAtomically(reportFile, reportText)
        writeFileAtomically(jsonFile, jsonText)
        writeFileAtomically(latestReportFile, reportText)
        writeFileAtomically(latestJsonFile, jsonText)

        return ExportResult(
            reportFile = reportFile,
            jsonFile = jsonFile,
            markdownPreview = reportText,
            cardCount = graphSnapshot.cards.size,
            rowCount = countExportedRows(graphSnapshot),
            latestReportFile = latestReportFile,
            latestJsonFile = latestJsonFile,
            clipboardSummary = clipboardSummary,
            workspaceTitle = graphSnapshot.workspaceTitle.ifBlank { "当前工坊拓扑" },
            stateHash = hash,
        )
    }

    fun exportToDirectory(
        dir: File,
        state: PersistedWorkbenchState,
        graph: DataflowGraph,
        workspaceTitle: String? = null,
        activeTemplateId: String? = null,
        timestampIso: String = currentTimestampIso(),
    ): ExportResult {
        val snapshot = captureGraphSnapshot(
            state = state,
            graph = graph,
            workspaceTitle = workspaceTitle,
            activeTemplateId = activeTemplateId,
        )
        return exportToDirectory(dir, state, snapshot, timestampIso)
    }

    // ---- Internal formatting & serialization helpers ----

    private fun buildHighlightLines(snapshot: WorkshopGraphSnapshot): List<String> {
        val lines = ArrayList<String>(4)

        val receiptCards = snapshot.cards.filter {
            it.definitionId == CardCatalog.SINK_RECEIPT && it.output is DataValue.Table
        }
        for (card in receiptCards) {
            val table = card.output as DataValue.Table
            val vCol = table.valueColumn.ifBlank { table.columns.lastOrNull().orEmpty() }
            val sum = table.rows.sumOf { parseNumeric(it[vCol]) }
            val prefix = if (vCol == "金额") "¥" else ""
            val droppedNote = if (table.filteredOutRows.isNotEmpty()) {
                "（已筛除 ${table.filteredOutRows.size} 项）"
            } else {
                ""
            }
            lines.add("**${card.title}** (`${card.instanceId}`)：保留 ${table.rows.size} 项$droppedNote，合计 **$prefix${formatNumber(sum)}**")
        }

        val gaugeOrSumCards = snapshot.cards.filter {
            (it.definitionId == CardCatalog.SINK_GAUGE || it.definitionId == CardCatalog.XF_SUM) &&
                it.output is DataValue.NumberVal
        }
        for (card in gaugeOrSumCards) {
            val num = card.output as DataValue.NumberVal
            val itemsNote = if (num.itemCount > 0) "（${num.itemCount} 项）" else ""
            lines.add("**${card.title}** (`${card.instanceId}`)：${num.label.ifBlank { "读数" }} **${formatNumericOutput(card, num)}**$itemsNote")
        }

        val posterCards = snapshot.cards.filter {
            it.definitionId == CardCatalog.SINK_POSTER && it.output is DataValue.ImageVal
        }
        for (card in posterCards) {
            val img = card.output as DataValue.ImageVal
            val blend = if (img.blendMode.isNotBlank()) " · 混合「${img.blendMode}」" else ""
            lines.add("**${card.title}** (`${card.instanceId}`)：${img.paletteName.ifBlank { "纹理" }} ${img.symmetryFolds}瓣对称$blend")
        }

        val chimeCards = snapshot.cards.filter {
            it.definitionId == CardCatalog.SINK_CHIME && it.output is DataValue.NumberVal
        }
        for (card in chimeCards) {
            val num = card.output as DataValue.NumberVal
            lines.add("**${card.title}** (`${card.instanceId}`)：${formatNumericOutput(card, num)}")
        }

        return lines
    }

    private fun appendMarkdownTable(sb: StringBuilder, table: DataValue.Table) {
        if (table.columns.isEmpty()) {
            sb.append("> （空表格）\n")
            return
        }
        val valCol = table.valueColumn.ifBlank { table.columns.lastOrNull().orEmpty() }
        val lblCol = table.labelColumn.ifBlank { table.columns.firstOrNull().orEmpty() }
        val currencyPrefix = if (valCol == "金额") "¥" else ""

        // Header
        sb.append('|')
        for (col in table.columns) {
            sb.append(' ').append(escapeMdCell(col)).append(" |")
        }
        sb.append('\n')

        // Alignment separator
        sb.append('|')
        for (col in table.columns) {
            if (col == valCol) {
                sb.append(" ---: |")
            } else {
                sb.append(" --- |")
            }
        }
        sb.append('\n')

        // Data rows
        for (row in table.rows) {
            sb.append('|')
            for (col in table.columns) {
                sb.append(' ').append(escapeMdCell(row[col].orEmpty())).append(" |")
            }
            sb.append('\n')
        }

        val keptSum = table.rows.sumOf { parseNumeric(it[valCol]) }
        val hasNumericValues = table.rows.any { parseNumericOrNull(it[valCol]) != null } ||
            table.filteredOutRows.any { parseNumericOrNull(it[valCol]) != null }

        sb.append('\n')
        if (hasNumericValues && valCol.isNotBlank()) {
            sb.append("> 保留 **").append(table.rows.size).append("** 行 · ")
                .append(valCol).append("合计 **").append(currencyPrefix).append(formatNumber(keptSum)).append("**\n")
        } else {
            sb.append("> 保留 **").append(table.rows.size).append("** 行\n")
        }

        if (table.filteredOutRows.isNotEmpty()) {
            val droppedSum = table.filteredOutRows.sumOf { parseNumeric(it[valCol]) }
            val droppedItems = table.filteredOutRows.joinToString("、") { row ->
                val name = escapeMdCell(row[lblCol].orEmpty())
                val rawVal = escapeMdCell(row[valCol].orEmpty())
                "$name ($currencyPrefix$rawVal)"
            }
            sb.append("> 已筛除 **").append(table.filteredOutRows.size).append("** 行")
            if (hasNumericValues && valCol.isNotBlank()) {
                sb.append("（合计 ").append(currencyPrefix).append(formatNumber(droppedSum)).append("）")
            }
            sb.append("：").append(droppedItems).append('\n')
        }
    }

    private fun countExportedRows(snapshot: WorkshopGraphSnapshot): Int {
        val tableCards = snapshot.cards.filter { it.output is DataValue.Table }
        if (tableCards.isEmpty()) return 0
        val tableCardIds = tableCards.mapTo(HashSet()) { it.instanceId }
        val terminalTables = tableCards.filter { card ->
            snapshot.edges.none { e -> e.fromId == card.instanceId && e.toId in tableCardIds }
        }
        val counted = if (terminalTables.isNotEmpty()) terminalTables else listOf(tableCards.last())
        return counted.sumOf { (it.output as DataValue.Table).rows.size }
    }

    private fun resolveStateHash(
        state: PersistedWorkbenchState,
        graphSnapshot: WorkshopGraphSnapshot,
    ): String {
        if (graphSnapshot.stateHash.isNotBlank()) return graphSnapshot.stateHash
        val tempGraph = DataflowGraph()
        SunMaoStateCodec.restoreIntoGraph(state, tempGraph)
        return SunMaoStateCodec.computeFullStateHash(state, tempGraph)
    }

    private fun formatNumericOutput(card: EvaluatedCardEntry, num: DataValue.NumberVal): String {
        val formattedVal = formatNumber(num.value)
        if (card.definitionId == CardCatalog.SINK_CHIME) {
            val note = num.unit.ifBlank { "C5" }
            val freq = num.label.ifBlank { "523Hz" }
            return "$note ($freq) · 触发值 $formattedVal"
        }
        return when {
            num.unit == "¥" -> "¥$formattedVal"
            num.unit.isNotEmpty() -> "$formattedVal${num.unit}"
            else -> formattedVal
        }
    }

    private fun formatNumber(value: Double): String {
        if (!value.isFinite()) return "0"
        val rounded = round(value * 100.0) / 100.0
        val clean = if (abs(rounded) < 1e-9) 0.0 else rounded
        val asLong = round(clean).toLong()
        if (abs(clean - asLong.toDouble()) < 1e-6) {
            return asLong.toString()
        }
        val sign = if (clean < 0.0) "-" else ""
        val scaled = round(abs(clean) * 100.0).toLong()
        val whole = scaled / 100L
        val frac = (scaled % 100L).toInt()
        return if (frac % 10 == 0) {
            "$sign$whole.${frac / 10}"
        } else {
            val fracStr = if (frac < 10) "0$frac" else frac.toString()
            "$sign$whole.$fracStr"
        }
    }

    private fun parseNumeric(raw: String?): Double = parseNumericOrNull(raw) ?: 0.0

    private fun parseNumericOrNull(raw: String?): Double? {
        if (raw.isNullOrBlank()) return null
        val cleaned = raw.trim().removePrefix("¥").replace(",", "")
        return cleaned.toDoubleOrNull()?.takeIf { it.isFinite() }
    }

    private fun escapeMdCell(raw: String): String {
        val cleaned = raw
            .replace("\r\n", " ")
            .replace('\n', ' ')
            .replace('\r', ' ')
            .replace('\t', ' ')
            .replace("|", "\\|")
            .trim()
        return cleaned.ifEmpty { "—" }
    }

    internal fun toFileTimestamp(timestampIso: String): String {
        val m = ISO_STAMP_REGEX.find(timestampIso.trim())
        if (m != null) {
            val (y, mo, d, h, mi, s) = m.destructured
            return "${y}${mo}${d}_${h}${mi}${s}"
        }
        val sb = StringBuilder(timestampIso.length)
        var prevUnderscore = false
        for (ch in timestampIso.trim()) {
            if (ch in 'A'..'Z' || ch in 'a'..'z' || ch in '0'..'9' || ch == '-') {
                sb.append(ch)
                prevUnderscore = false
            } else if (!prevUnderscore) {
                sb.append('_')
                prevUnderscore = true
            }
        }
        val sanitized = sb.toString().trim('_')
        return sanitized.ifEmpty { "export" }
    }

    private fun writeFileAtomically(target: File, content: String) {
        target.parentFile?.mkdirs()
        val tmp = File(target.parentFile, "${target.name}.tmp")
        tmp.writeText(content, Charsets.UTF_8)
        if (!tmp.renameTo(target)) {
            target.writeText(content, Charsets.UTF_8)
            tmp.delete()
        }
    }

    private fun prettyFormatJson(compactJson: String): String {
        val sb = StringBuilder(compactJson.length + 256)
        var indent = 0
        var inString = false
        var escaped = false
        var i = 0
        val len = compactJson.length

        while (i < len) {
            val ch = compactJson[i]
            if (inString) {
                sb.append(ch)
                if (escaped) {
                    escaped = false
                } else if (ch == '\\') {
                    escaped = true
                } else if (ch == '"') {
                    inString = false
                }
                i++
                continue
            }

            when (ch) {
                '"' -> {
                    inString = true
                    sb.append(ch)
                    i++
                }
                '{', '[' -> {
                    val closer = if (ch == '{') '}' else ']'
                    var next = i + 1
                    while (next < len && compactJson[next] in " \t\r\n") next++
                    if (next < len && compactJson[next] == closer) {
                        sb.append(ch).append(closer)
                        i = next + 1
                    } else {
                        sb.append(ch).append('\n')
                        indent += 2
                        repeat(indent) { sb.append(' ') }
                        i++
                    }
                }
                '}', ']' -> {
                    indent = (indent - 2).coerceAtLeast(0)
                    sb.append('\n')
                    repeat(indent) { sb.append(' ') }
                    sb.append(ch)
                    i++
                }
                ',' -> {
                    sb.append(",\n")
                    repeat(indent) { sb.append(' ') }
                    i++
                }
                ':' -> {
                    sb.append(": ")
                    i++
                }
                ' ', '\t', '\r', '\n' -> i++
                else -> {
                    sb.append(ch)
                    i++
                }
            }
        }
        sb.append('\n')
        return sb.toString()
    }
}
