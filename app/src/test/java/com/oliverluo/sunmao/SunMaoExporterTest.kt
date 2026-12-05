package com.oliverluo.sunmao

import com.oliverluo.sunmao.graph.ApprenticeBlueprints
import com.oliverluo.sunmao.graph.CardCatalog
import com.oliverluo.sunmao.graph.ConnectionResult
import com.oliverluo.sunmao.graph.DataValue
import com.oliverluo.sunmao.graph.DataflowGraph
import com.oliverluo.sunmao.graph.EditableTableRow
import com.oliverluo.sunmao.graph.ImportedWorkshopSnapshot
import com.oliverluo.sunmao.graph.SavedCardPose
import com.oliverluo.sunmao.graph.SavedWidgetPose
import com.oliverluo.sunmao.graph.SunMaoExporter
import com.oliverluo.sunmao.graph.SunMaoStateCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class SunMaoExporterTest {

    private fun buildBudgetStationGraph(): DataflowGraph {
        val tmpl = requireNotNull(ApprenticeBlueprints.templateById(ApprenticeBlueprints.TEMPLATE_BUDGET_ID))
        val g = DataflowGraph()
        for (c in tmpl.cards) {
            g.addCard(CardCatalog.byId(c.definitionId)!!, c.instanceId, c.initialParam, c.secondaryParam)
        }
        for (e in tmpl.edges) {
            assertTrue(g.connect(e.fromId, e.toId, e.toInputSlot) is ConnectionResult.Connected)
        }
        g.evaluateIncremental(null)
        return g
    }

    private fun assertValidMarkdownTables(markdown: String) {
        val lines = markdown.lines()
        val separatorRegex = Regex("""^\|(\s*:?---+:?\s*\|)+$""")
        var tableCount = 0
        var i = 0
        while (i < lines.size) {
            val line = lines[i].trim()
            if (line.startsWith("|") && line.endsWith("|")) {
                val block = ArrayList<String>()
                while (i < lines.size && lines[i].trim().startsWith("|") && lines[i].trim().endsWith("|")) {
                    block.add(lines[i].trim())
                    i++
                }
                assertTrue("Markdown table must have at least header + separator rows", block.size >= 2)
                assertTrue("Invalid Markdown table separator row: ${block[1]}", separatorRegex.matches(block[1]))
                val expectedCols = countUnescapedPipes(block[0]) - 1
                assertTrue("Header must have >= 2 columns", expectedCols >= 2)
                for ((rowIdx, row) in block.withIndex()) {
                    assertEquals(
                        "Column count mismatch on table row $rowIdx: $row",
                        expectedCols,
                        countUnescapedPipes(row) - 1,
                    )
                }
                tableCount++
            } else {
                i++
            }
        }
        assertTrue("Report must contain at least one valid Markdown table", tableCount > 0)
    }

    private fun countUnescapedPipes(row: String): Int {
        var count = 0
        var escaped = false
        for (ch in row) {
            if (escaped) {
                escaped = false
                continue
            }
            if (ch == '\\') {
                escaped = true
            } else if (ch == '|') {
                count++
            }
        }
        return count
    }

    @Test
    fun markdownReportOnBudgetStationContainsEditedWoodworkingRowsFilteredSumAndDagEdges() {
        val g = buildBudgetStationGraph()

        // Switch to preset 2 ("木工耗材": 花梨木 180, 老杉方 95, 蜂蜡油 42, 黄铜包角 65, 砂纸组 28)
        g.setParam("bt_table", 2.0)
        // Edit row 3 (黄铜包角: 65 + 15 = 80) and row 2 (蜂蜡油: 42 + 20 = 62 -> crosses >50 filter!)
        g.updateTableRowAmount("bt_table", 3, 15.0)
        g.updateTableRowAmount("bt_table", 2, 20.0)

        // Filtered (>50): 花梨木 180 + 老杉方 95 + 蜂蜡油 62 + 黄铜包角 80 = 417; dropped: 砂纸组 28
        assertEquals(417.0, (g.outputOf("bt_gauge") as DataValue.NumberVal).value, 1e-6)

        val state = SunMaoStateCodec.captureFromGraph(
            graph = g,
            cardPoses = mapOf("bt_table" to SavedCardPose(-0.46f, 0.14f)),
            widgetPoses = emptyMap(),
            activeBlueprintIndex = 1,
            completedBlueprints = setOf(1, 5, 6),
            unlockedCardIds = CardCatalog.allDefinitions.map { it.id }.toSet(),
            unlockAllMode = true,
        )
        val snapshot = SunMaoExporter.captureGraphSnapshot(
            state = state,
            graph = g,
            activeTemplateId = ApprenticeBlueprints.TEMPLATE_BUDGET_ID,
        )
        val report = SunMaoExporter.formatMarkdownReport(
            state = state,
            graphSnapshot = snapshot,
            timestampIso = "2026-12-05T06:20:00Z",
        )

        // Workspace title, timestamp, edited rows, woodworking preset labels
        assertTrue("Report must include 个人预算仪 title", report.contains("个人预算仪"))
        assertTrue("Report must include ISO timestamp", report.contains("2026-12-05T06:20:00Z"))
        assertTrue("Report must include 老杉方", report.contains("老杉方"))
        assertTrue("Report must include 黄铜包角", report.contains("黄铜包角"))
        assertTrue("Report must include edited 黄铜包角 amount 80", report.contains("| 黄铜包角 | 铜饰 | 80 |"))
        assertTrue("Report must include edited 蜂蜡油 amount 62", report.contains("| 蜂蜡油 | 涂装 | 62 |"))
        assertTrue("Report must include 花梨木", report.contains("| 花梨木 | 木材 | 180 |"))

        // Filtered sum & filtered-out row summary
        assertTrue("Report must include filtered sum ¥417", report.contains("¥417"))
        assertTrue("Report must include unfiltered sum ¥445", report.contains("¥445"))
        assertTrue("Report must include filtered-out item 砂纸组", report.contains("砂纸组"))
        assertTrue("Report must summarize filtered-out row count", report.contains("已筛除 **1** 行"))

        // Typed mortise-and-tenon DAG connections
        assertTrue("Report must document TABLE edge type", report.contains("方榫·表格"))
        assertTrue("Report must document NUMBER edge type", report.contains("圆榫·数值"))
        assertTrue("Report must include bt_table -> bt_filter edge", report.contains("bt_table") && report.contains("bt_filter"))
        assertTrue("Report must include bt_sum -> bt_gauge edge", report.contains("bt_sum") && report.contains("bt_gauge"))

        // Strict Markdown table structural validation across all tables in the report
        assertValidMarkdownTables(report)

        // Clipboard summary stays concise and carries key totals & items
        val summary = SunMaoExporter.formatClipboardSummary(state, snapshot, "2026-12-05T06:20:00Z")
        assertTrue(summary.contains("【榫卯工坊】个人预算仪"))
        assertTrue(summary.contains("¥417"))
        assertTrue(summary.contains("黄铜包角"))
        assertTrue(summary.contains("老杉方"))
    }

    @Test
    fun markdownReportOnPomodoroTemplateAndCollapsedLuBanLock() {
        val tmpl = requireNotNull(ApprenticeBlueprints.templateById(ApprenticeBlueprints.TEMPLATE_POMODORO_ID))
        val g = DataflowGraph()
        for (c in tmpl.cards) {
            g.addCard(CardCatalog.byId(c.definitionId)!!, c.instanceId, c.initialParam, c.secondaryParam)
        }
        for (e in tmpl.edges) {
            assertTrue(g.connect(e.fromId, e.toId, e.toInputSlot) is ConnectionResult.Connected)
        }
        g.advanceLiveTime(12.0)

        val candidates = g.findLuBanCandidateNodes()
        assertTrue(candidates.size >= 2)
        assertTrue(g.collapseToLuBanLock(candidates, name = "番茄鲁班锁"))

        val state = SunMaoStateCodec.captureFromGraph(
            graph = g,
            cardPoses = emptyMap(),
            widgetPoses = emptyMap(),
            activeBlueprintIndex = 12,
            completedBlueprints = setOf(1, 2, 12),
            unlockedCardIds = CardCatalog.allDefinitions.map { it.id }.toSet(),
            unlockAllMode = true,
        )
        val snapshot = SunMaoExporter.captureGraphSnapshot(state, g)
        val report = SunMaoExporter.formatMarkdownReport(state, snapshot, "2026-12-05T06:22:00Z")

        assertEquals("番茄专注氛围台", snapshot.workspaceTitle)
        assertEquals(ApprenticeBlueprints.TEMPLATE_POMODORO_ID, snapshot.activeTemplateId)
        assertTrue(report.contains("番茄专注氛围台"))
        assertTrue(report.contains("已折叠为「番茄鲁班锁」"))
        assertTrue(report.contains("288s"))
        assertTrue(report.contains("64×64"))
        assertTrue(report.contains("[入槽0·底图]"))
        assertTrue(report.contains("[入槽1·叠图]"))
        assertValidMarkdownTables(report)
    }

    @Test
    fun jsonSnapshotRoundTripPreservesAllStateAndSha256Parity() {
        val g1 = buildBudgetStationGraph()
        g1.setParam("bt_table", 2.0)
        g1.setParam("bt_filter", 75.0)
        val customRows = listOf(
            EditableTableRow("花梨木·精选", "木材", 210.5),
            EditableTableRow("老杉方\\烘干", "木材", 95.0),
            EditableTableRow("黄铜\"包角\"|精铸", "铜饰", 88.25),
            EditableTableRow("蜂蜡油\t小瓶", "涂装", 42.0),
        )
        g1.setEditableRows("bt_table", customRows)

        // Collapse into Lu Ban Lock and also include a saved 1-level compound card spec
        val candidates = g1.findLuBanCandidateNodes()
        assertTrue(candidates.size >= 2)
        assertTrue(g1.collapseToLuBanLock(candidates, name = "预算鲁班锁", shelfX = -0.74f, shelfY = -0.22f))
        val savedSpec = requireNotNull(
            g1.extractCompoundCardSpec(compoundId = "compound_budget_1", titleOverride = "预算鲁班块"),
        )

        val poses = mapOf(
            "bt_table" to SavedCardPose(-0.46f, 0.14f, layer = 0, rollDeg = 0f),
            "bt_filter" to SavedCardPose(-0.14f, 0.14f, layer = 1, rollDeg = 2.5f),
            "bt_sum" to SavedCardPose(0.18f, 0.14f, layer = 0, rollDeg = 0f),
        )
        val widgets = mapOf(
            "widget_desk_gauge" to SavedWidgetPose("widget_desk_gauge", -0.60f, 1.24f, -1.00f, -18f, 1.0f, true),
            "widget_receipt_strip" to SavedWidgetPose("widget_receipt_strip", 0.60f, 1.26f, -1.02f, -12f, 1.0f, true),
        )

        val stateBefore = SunMaoStateCodec.captureFromGraph(
            graph = g1,
            cardPoses = poses,
            widgetPoses = widgets,
            activeBlueprintIndex = 8,
            completedBlueprints = setOf(1, 5, 6, 8),
            unlockedCardIds = CardCatalog.allDefinitions.map { it.id }.toSet(),
            unlockAllMode = true,
            savedCompoundCards = listOf(savedSpec),
        )
        val hashBefore = SunMaoStateCodec.computeFullStateHash(stateBefore, g1)
        val snapshotBefore = SunMaoExporter.captureGraphSnapshot(
            state = stateBefore,
            graph = g1,
            activeTemplateId = ApprenticeBlueprints.TEMPLATE_BUDGET_ID,
        )

        val json = SunMaoExporter.formatJsonSnapshot(
            state = stateBefore,
            graphSnapshot = snapshotBefore,
            timestampIso = "2026-12-05T06:25:00Z",
        )
        assertTrue("JSON must declare schemaVersion: 1", json.contains("\"schemaVersion\": 1"))
        assertTrue("JSON must carry workspaceTitle", json.contains("\"workspaceTitle\": \"个人预算仪\""))
        assertTrue("JSON must record luBanCollapsed=true", json.contains("\"luBanCollapsed\": true"))

        // Parse JSON back into ImportedWorkshopSnapshot
        val parsed = SunMaoExporter.parseJsonSnapshot(json)
        assertTrue("Expected Valid snapshot, got ${parsed.errorMessage}", parsed is ImportedWorkshopSnapshot.Valid)
        val valid = parsed as ImportedWorkshopSnapshot.Valid
        assertEquals(SunMaoExporter.SCHEMA_VERSION, valid.schemaVersion)
        assertEquals("2026-12-05T06:25:00Z", valid.exportedAt)
        assertEquals("个人预算仪", valid.workspaceTitle)
        assertEquals(ApprenticeBlueprints.TEMPLATE_BUDGET_ID, valid.activeTemplateId)
        assertEquals(hashBefore, valid.stateHash)
        assertTrue("SHA-256 hash parity must verify cleanly", valid.hashVerified)

        // Restore into a fresh DataflowGraph and verify 100% parity
        val g2 = DataflowGraph()
        SunMaoStateCodec.restoreIntoGraph(valid.state, g2)
        val stateAfter = SunMaoStateCodec.captureFromGraph(
            graph = g2,
            cardPoses = valid.state.cardPoses,
            widgetPoses = valid.state.widgetPoses,
            activeBlueprintIndex = valid.state.activeBlueprintIndex,
            completedBlueprints = valid.state.completedBlueprints,
            unlockedCardIds = valid.state.unlockedCardIds,
            unlockAllMode = valid.state.unlockAllMode,
            savedCompoundCards = valid.state.savedCompoundCards,
        )
        val hashAfter = SunMaoStateCodec.computeFullStateHash(stateAfter, g2)

        assertEquals("Full SHA-256 state hash must match 100%", hashBefore, hashAfter)
        assertEquals("Graph SHA-256 state hash must match 100%", g1.computeStateHash(), g2.computeStateHash())
        assertEquals(g1.nodes.keys, g2.nodes.keys)
        assertEquals(g1.edges, g2.edges)
        assertEquals(customRows, g2.nodes["bt_table"]!!.editableRows)
        assertEquals(75.0, g2.nodes["bt_filter"]!!.paramValue, 1e-6)
        assertEquals(g1.luBanLock, g2.luBanLock)
        assertEquals(listOf(savedSpec), valid.state.savedCompoundCards)

        for (id in g1.nodes.keys) {
            assertEquals("Evaluated output mismatch on $id", g1.outputOf(id), g2.outputOf(id))
        }

        // Also ensure Markdown report escapes special pipe/tab characters cleanly without breaking table syntax
        val report = SunMaoExporter.formatMarkdownReport(stateBefore, snapshotBefore, "2026-12-05T06:25:00Z")
        assertTrue(report.contains("黄铜\"包角\"\\|精铸"))
        assertValidMarkdownTables(report)
    }

    @Test
    fun exportToDirectoryWritesTimestampedAndLatestFilesAtomically() {
        val tempDir = Files.createTempDirectory("sunmao_export_test").toFile()
        try {
            val g = buildBudgetStationGraph()
            val state1 = SunMaoStateCodec.captureFromGraph(
                graph = g,
                cardPoses = emptyMap(),
                widgetPoses = emptyMap(),
                activeBlueprintIndex = 1,
                completedBlueprints = emptySet(),
                unlockedCardIds = CardCatalog.allDefinitions.map { it.id }.toSet(),
                unlockAllMode = true,
            )

            val res1 = SunMaoExporter.exportToDirectory(
                dir = tempDir,
                state = state1,
                graph = g,
                activeTemplateId = ApprenticeBlueprints.TEMPLATE_BUDGET_ID,
                timestampIso = "2026-12-05T06:30:00Z",
            )

            assertEquals("sunmao_report_20261205_063000.md", res1.reportFile.name)
            assertEquals("sunmao_workspace_20261205_063000.json", res1.jsonFile.name)
            assertTrue(res1.reportFile.exists())
            assertTrue(res1.jsonFile.exists())
            assertNotNull(res1.latestReportFile)
            assertNotNull(res1.latestJsonFile)
            assertEquals(SunMaoExporter.LATEST_REPORT_FILENAME, res1.latestReportFile!!.name)
            assertEquals(SunMaoExporter.LATEST_WORKSPACE_FILENAME, res1.latestJsonFile!!.name)
            assertTrue(res1.latestReportFile!!.exists())
            assertTrue(res1.latestJsonFile!!.exists())
            assertEquals(6, res1.cardCount)
            assertEquals(4, res1.rowCount)

            val reportDisk = res1.reportFile.readText(Charsets.UTF_8)
            val jsonDisk = res1.jsonFile.readText(Charsets.UTF_8)
            assertEquals(res1.markdownPreview, reportDisk)
            assertEquals(reportDisk, res1.latestReportFile!!.readText(Charsets.UTF_8))
            assertEquals(jsonDisk, res1.latestJsonFile!!.readText(Charsets.UTF_8))
            assertValidMarkdownTables(reportDisk)

            // No leftover .tmp files after atomic writes
            val leftovers = tempDir.listFiles().orEmpty().filter { it.name.endsWith(".tmp") }
            assertTrue("Atomic export must leave zero .tmp files, found $leftovers", leftovers.isEmpty())

            // Re-parse written JSON from disk
            val imported1 = SunMaoExporter.parseJsonSnapshot(jsonDisk)
            assertTrue(imported1 is ImportedWorkshopSnapshot.Valid)
            assertTrue((imported1 as ImportedWorkshopSnapshot.Valid).hashVerified)

            // Mutate budget row 0 (+20 -> 58 crosses >50 filter) & export a second snapshot
            g.updateTableRowAmount("bt_table", 0, 20.0)
            val state2 = SunMaoStateCodec.captureFromGraph(
                graph = g,
                cardPoses = emptyMap(),
                widgetPoses = emptyMap(),
                activeBlueprintIndex = 1,
                completedBlueprints = emptySet(),
                unlockedCardIds = CardCatalog.allDefinitions.map { it.id }.toSet(),
                unlockAllMode = true,
            )
            val res2 = SunMaoExporter.exportToDirectory(
                dir = tempDir,
                state = state2,
                graph = g,
                activeTemplateId = ApprenticeBlueprints.TEMPLATE_BUDGET_ID,
                timestampIso = "2026-12-05T06:35:00Z",
            )
            assertEquals(5, res2.rowCount)
            assertTrue(res2.latestReportFile!!.readText(Charsets.UTF_8).contains("¥501"))
            // Earlier timestamped snapshot remains preserved alongside latest pointers
            assertTrue(res1.reportFile.exists())
            assertTrue(res2.reportFile.exists())
        } finally {
            deleteRecursively(tempDir)
        }
    }

    @Test
    fun malformedJsonFailsSafelyWithClearErrorAndZeroCrash() {
        val malformedInputs = listOf(
            "",
            "   \n\t  ",
            "{",
            "[]",
            "null",
            "\"plain text\"",
            "42",
            "{\"schemaVersion\": 1, \"workbench\": {",
            "{\"schemaVersion\": 99, \"exportedAt\": \"2026-12-05T06:00:00Z\", \"workspaceTitle\": \"x\", \"workbench\": {}}",
            "{\"schemaVersion\": 1.5, \"exportedAt\": \"2026-12-05T06:00:00Z\", \"workspaceTitle\": \"x\", \"workbench\": {}}",
            "{\"schemaVersion\": \"1\", \"exportedAt\": \"2026-12-05T06:00:00Z\", \"workspaceTitle\": \"x\", \"workbench\": {}}",
            "{\"schemaVersion\": 1, \"workspaceTitle\": \"x\", \"workbench\": {}}",
            "{\"schemaVersion\": 1, \"exportedAt\": \"2026-12-05T06:00:00Z\", \"workbench\": {}}",
            "{\"schemaVersion\": 1, \"exportedAt\": \"2026-12-05T06:00:00Z\", \"workspaceTitle\": \"x\"}",
            "{\"schemaVersion\": 1, \"exportedAt\": \"2026-12-05T06:00:00Z\", \"workspaceTitle\": \"x\", \"activeTemplateId\": 123, \"workbench\": {}}",
            "{\"schemaVersion\": 1, \"exportedAt\": \"2026-12-05T06:00:00Z\", \"workspaceTitle\": \"x\", \"workbench\": {\"version\": 3, \"completedBlueprints\": [], \"unlockedCardIds\": [], \"nodes\": [], \"edges\": [{\"fromId\":\"a\",\"toId\":\"b\",\"portType\":\"BOGUS\"}], \"cardPoses\": {}, \"widgetPoses\": {}}}",
            "{".repeat(100) + "}".repeat(100),
            "{\"schemaVersion\": 1} trailing garbage",
        )

        for (bad in malformedInputs) {
            val result = SunMaoExporter.parseJsonSnapshot(bad)
            assertTrue("Expected Invalid for input: $bad", result is ImportedWorkshopSnapshot.Invalid)
            assertFalse(result.isValid)
            assertNull(result.stateOrNull())
            assertTrue(
                "Error message must be non-blank for input: $bad",
                !result.errorMessage.isNullOrBlank(),
            )
        }
    }

    private fun deleteRecursively(file: File) {
        if (file.isDirectory) {
            file.listFiles()?.forEach { deleteRecursively(it) }
        }
        file.delete()
    }
}
