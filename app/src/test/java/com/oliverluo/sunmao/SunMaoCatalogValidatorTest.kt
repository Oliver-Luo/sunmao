package com.oliverluo.sunmao

import com.oliverluo.sunmao.graph.ApprenticeBlueprint
import com.oliverluo.sunmao.graph.ApprenticeBlueprints
import com.oliverluo.sunmao.graph.BlueprintCardSpec
import com.oliverluo.sunmao.graph.BlueprintEdgeSpec
import com.oliverluo.sunmao.graph.CardCatalog
import com.oliverluo.sunmao.graph.CardDefinition
import com.oliverluo.sunmao.graph.CardParam
import com.oliverluo.sunmao.graph.CardRole
import com.oliverluo.sunmao.graph.ConnectionResult
import com.oliverluo.sunmao.graph.DataValue
import com.oliverluo.sunmao.graph.DataflowGraph
import com.oliverluo.sunmao.graph.GhostTargetSpec
import com.oliverluo.sunmao.graph.PortType
import com.oliverluo.sunmao.graph.SunMaoCatalogValidator
import com.oliverluo.sunmao.graph.ValidationIssue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.round

class SunMaoCatalogValidatorTest {

    @Test
    fun builtInCatalogBlueprintsAndTemplatesPassValidatorWithZeroIssues() {
        val issues = SunMaoCatalogValidator.validateAll()
        assertTrue(
            "Built-in catalog/blueprints/templates must pass validation with 0 issues, got: $issues",
            issues.isEmpty(),
        )
        assertFalse(SunMaoCatalogValidator.hasErrors(issues))
    }

    @Test
    fun inMemory19thCardAnd13thBlueprintDovetailPassWithoutRuntimeChanges() {
        val dovetailId = "xf_dovetail"
        val dovetailCard = CardDefinition(
            id = dovetailId,
            title = "燕尾合档",
            role = CardRole.TRANSFORM,
            inputPorts = listOf(PortType.TABLE, PortType.NUMBER),
            outputType = PortType.TABLE,
            inputPortLabels = listOf("账表", "限额"),
            defaultParam = CardParam(
                key = "mode",
                labelZh = "模式",
                value = 0.0,
                min = 0.0,
                max = 1.0,
                step = 1.0,
                optionLabels = listOf("限额筛选", "等比压缩"),
            ),
            primaryTenonGroup = PortType.TABLE,
            evaluator = { inputs, state ->
                val in0 = inputs.getOrNull(0) ?: DataValue.Empty
                val in1 = inputs.getOrNull(1) ?: DataValue.Empty
                if (in0 is DataValue.Stale || in1 is DataValue.Stale) {
                    return@CardDefinition DataValue.Stale
                }
                val table = in0 as? DataValue.Table ?: return@CardDefinition DataValue.Stale
                val cap = (in1 as? DataValue.NumberVal)?.value ?: return@CardDefinition table
                val valCol = table.valueColumn.ifBlank { table.columns.lastOrNull().orEmpty() }
                val mode = round(state.paramValue).toInt().coerceIn(0, 1)
                if (mode == 0) {
                    val (kept, dropped) = table.rows.partition { row ->
                        (row[valCol]?.replace("¥", "")?.trim()?.toDoubleOrNull() ?: 0.0) <= cap
                    }
                    table.copy(rows = kept, filteredOutRows = dropped)
                } else {
                    val total = table.rows.sumOf { row ->
                        row[valCol]?.replace("¥", "")?.trim()?.toDoubleOrNull() ?: 0.0
                    }
                    val ratio = if (total > cap && total > 1e-6) cap / total else 1.0
                    val scaledRows = table.rows.map { row ->
                        val v = row[valCol]?.replace("¥", "")?.trim()?.toDoubleOrNull() ?: 0.0
                        val scaled = round(v * ratio)
                        row + (valCol to scaled.toInt().toString())
                    }
                    table.copy(rows = scaledRows, filteredOutRows = emptyList())
                }
            },
        )

        val dovetailBlueprint = ApprenticeBlueprint(
            index = ApprenticeBlueprints.blueprints.size + 1,
            id = "bp_13_dovetail_cap",
            titleZh = "燕尾合榫·预算限额",
            hintZh = "将「燕尾合档」双入槽分别接记账表方榫与旋钮圆榫，按限额筛出明细",
            taughtCardId = dovetailId,
            starterCards = listOf(
                BlueprintCardSpec("bp13_tbl", CardCatalog.SRC_TABLE, -0.44f, 0.18f, initialParam = 2.0),
                BlueprintCardSpec("bp13_dial", CardCatalog.SRC_DIAL, -0.44f, -0.08f, initialParam = 70.0),
                BlueprintCardSpec("bp13_rcpt", CardCatalog.SINK_RECEIPT, 0.38f, 0.05f),
            ),
            starterEdges = emptyList(),
            ghost = GhostTargetSpec(
                instanceId = "bp13_dovetail",
                definitionId = dovetailId,
                boardX = -0.02f,
                boardY = 0.05f,
                requiredEdges = listOf(
                    BlueprintEdgeSpec("bp13_tbl", "bp13_dovetail", 0),
                    BlueprintEdgeSpec("bp13_dial", "bp13_dovetail", 1),
                    BlueprintEdgeSpec("bp13_dovetail", "bp13_rcpt", 0),
                ),
            ),
        )

        val extendedCards = CardCatalog.allDefinitions + dovetailCard
        val extendedBlueprints = ApprenticeBlueprints.blueprints + dovetailBlueprint

        // 1. Validator accepts the 19-card / 13-blueprint in-memory extension with 0 issues
        val issues = SunMaoCatalogValidator.validateAll(
            cards = extendedCards,
            blueprints = extendedBlueprints,
        )
        assertTrue(
            "In-memory 19th card + 13th blueprint must pass validation with 0 issues, got: $issues",
            issues.isEmpty(),
        )

        // 2. Live heterogeneous 2-input DAG execution & type-safety verification
        val g = DataflowGraph()
        g.addCard(CardCatalog.byId(CardCatalog.SRC_TABLE)!!, "bp13_tbl", initialParam = 2.0) // 木工耗材
        g.addCard(CardCatalog.byId(CardCatalog.SRC_DIAL)!!, "bp13_dial", initialParam = 70.0)
        g.addCard(dovetailCard, "bp13_dovetail")
        g.addCard(CardCatalog.byId(CardCatalog.SINK_RECEIPT)!!, "bp13_rcpt")

        assertFalse(ApprenticeBlueprints.isBlueprintCompleted(dovetailBlueprint, g))

        // Heterogeneous slot guards: NUMBER -> TABLE slot 0 & TABLE -> NUMBER slot 1 must both repel!
        assertTrue(g.connect("bp13_dial", "bp13_dovetail", 0) is ConnectionResult.TypeMismatch)
        assertTrue(g.connect("bp13_tbl", "bp13_dovetail", 1) is ConnectionResult.TypeMismatch)

        // Legal wiring: TABLE -> slot 0, NUMBER -> slot 1, TABLE -> receipt
        assertTrue(g.connect("bp13_tbl", "bp13_dovetail", 0) is ConnectionResult.Connected)
        assertTrue(g.connect("bp13_dial", "bp13_dovetail", 1) is ConnectionResult.Connected)
        assertTrue(g.connect("bp13_dovetail", "bp13_rcpt", 0) is ConnectionResult.Connected)
        assertTrue(ApprenticeBlueprints.isBlueprintCompleted(dovetailBlueprint, g))

        // Verify 木工耗材 rows <= 70: keeps 黄铜包角(65), 蜂蜡油(42), 砂纸组(28); drops 花梨木(180), 老杉方(95)
        val out = g.outputOf("bp13_rcpt") as DataValue.Table
        assertEquals(3, out.rows.size)
        assertEquals(2, out.filteredOutRows.size)
        assertTrue(out.rows.any { it["项目"] == "黄铜包角" })
        assertTrue(out.filteredOutRows.any { it["项目"] == "老杉方" })

        // Detaching slot 1 cascades DataValue.Stale cleanly
        g.detachCard("bp13_dial")
        assertEquals(DataValue.Stale, g.outputOf("bp13_dovetail"))
        assertEquals(DataValue.Stale, g.outputOf("bp13_rcpt"))
    }

    @Test
    fun validatorCatchesDuplicateIdsInvalidPortsBlankLabelsAndCycles() {
        val dupCard = CardCatalog.allDefinitions.first()
        val badCard = CardDefinition(
            id = "bad_card",
            title = "",
            role = CardRole.SOURCE,
            inputPorts = listOf(PortType.NUMBER, PortType.TABLE, PortType.IMAGE),
            outputType = null,
            inputPortLabels = listOf("", " "),
            defaultParam = CardParam("k", "", value = 10.0, min = 5.0, max = 1.0, step = 0.0),
            primaryTenonGroup = PortType.NUMBER,
            evaluator = { _, _ -> DataValue.Empty },
        )

        val cyclicBlueprint = ApprenticeBlueprint(
            index = 99,
            id = "bp_cyclic_test",
            titleZh = "",
            hintZh = "",
            taughtCardId = "missing_card_id",
            starterCards = listOf(
                BlueprintCardSpec("c_a", CardCatalog.XF_SCALE, 0.0f, 0.0f),
                BlueprintCardSpec("c_b", CardCatalog.XF_SCALE, 0.2f, 0.0f),
                BlueprintCardSpec("c_tbl", CardCatalog.SRC_TABLE, -0.3f, 0.0f),
            ),
            starterEdges = listOf(
                BlueprintEdgeSpec("c_a", "c_b", 0),
                BlueprintEdgeSpec("c_b", "c_a", 0),
                BlueprintEdgeSpec("c_tbl", "c_a", 0), // TypeMismatch: TABLE -> NUMBER
            ),
            ghost = GhostTargetSpec(
                instanceId = "c_gauge",
                definitionId = CardCatalog.SINK_GAUGE,
                boardX = 0.4f,
                boardY = 0.0f,
                requiredEdges = listOf(BlueprintEdgeSpec("c_b", "c_gauge", 0)),
            ),
        )

        val issues = SunMaoCatalogValidator.validateAll(
            cards = CardCatalog.allDefinitions + dupCard + badCard,
            blueprints = ApprenticeBlueprints.blueprints + cyclicBlueprint,
        )
        val errors = SunMaoCatalogValidator.errors(issues)

        assertTrue(SunMaoCatalogValidator.hasErrors(issues))
        assertTrue("Must detect duplicate card ID", errors.any { it.message.contains("重复 CardDefinition.id") })
        assertTrue("Must detect blank card title", errors.any { it.scope == "card:bad_card" && it.message.contains("标题不能为空") })
        assertTrue("Must detect >2 input ports", errors.any { it.scope == "card:bad_card" && it.message.contains("0..2") })
        assertTrue("Must detect invalid SOURCE contract", errors.any { it.scope == "card:bad_card" && it.message.contains("SOURCE") })
        assertTrue("Must detect invalid CardParam", errors.any { it.scope == "card:bad_card" && it.message.contains("参数范围") })
        assertTrue("Must detect non-contiguous blueprint index", errors.any { it.scope == "blueprints" && it.message.contains("连续递增") })
        assertTrue("Must detect directed cycle in blueprint", errors.any { it.scope == "blueprint:bp_cyclic_test" && it.message.contains("回环") })
        assertTrue("Must detect TypeMismatch edge in blueprint", errors.any { it.scope == "blueprint:bp_cyclic_test" && it.message.contains("TypeMismatch") })
        assertTrue("Must detect unreachable card in progression", errors.any { it.scope == "progression" && it.message.contains("bad_card") })
        assertTrue(errors.all { it.severity == ValidationIssue.Severity.ERROR })
    }

    @Test
    fun woodworkingPresetUsesCulturallyAccurateTerminologyWithUnchangedTotal() {
        val rows = CardCatalog.defaultEditableRowsForPreset(2)
        assertEquals(5, rows.size)
        assertEquals(410.0, rows.sumOf { it.amount }, 1e-6)

        val items = rows.map { it.item }.toSet()
        assertTrue("木工耗材应包含「老杉方」", "老杉方" in items)
        assertTrue("木工耗材应包含「黄铜包角」", "黄铜包角" in items)
        assertFalse("传统榫卯不用金属钉，不应出现「铜榫钉」", "铜榫钉" in items)
        assertFalse("传统中式木作耗材表已替换为「老杉方」", "雪松方" in items)

        val brassRow = rows.first { it.item == "黄铜包角" }
        assertEquals("铜饰", brassRow.category)
        assertEquals(65.0, brassRow.amount, 1e-6)
    }
}
