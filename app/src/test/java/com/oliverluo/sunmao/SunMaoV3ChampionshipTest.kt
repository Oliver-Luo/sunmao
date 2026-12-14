package com.oliverluo.sunmao

import com.oliverluo.sunmao.graph.ApprenticeBlueprints
import com.oliverluo.sunmao.graph.CardCatalog
import com.oliverluo.sunmao.graph.ConnectionResult
import com.oliverluo.sunmao.graph.DataValue
import com.oliverluo.sunmao.graph.DataflowGraph
import com.oliverluo.sunmao.graph.LuBanCyclePhase
import com.oliverluo.sunmao.graph.LuBanCycleSchedule
import com.oliverluo.sunmao.graph.PortType
import com.oliverluo.sunmao.graph.SavedCardPose
import com.oliverluo.sunmao.graph.SavedWidgetPose
import com.oliverluo.sunmao.graph.SunMaoStateCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class SunMaoV3ChampionshipTest {

    // ---- Test 1: 50 consecutive luban_cycle collapse/beam/expand loops with deterministic state & flat heap ----

    @Test
    fun fiftyConsecutiveLuBanCycleStressAndFlatHeap() {
        // Verify cycle timing schedule <= 20s and exact phase progression
        assertTrue(
            "luban_cycle total duration must be <= 20s",
            LuBanCycleSchedule.TOTAL_DURATION_SEC <= 20.0f,
        )
        assertEquals(LuBanCyclePhase.RUNNING_CARDS, LuBanCycleSchedule.phaseAt(0.5f))
        assertEquals(LuBanCyclePhase.COLLAPSING, LuBanCycleSchedule.phaseAt(5.0f))
        assertEquals(LuBanCyclePhase.LOCK_BEAMING, LuBanCycleSchedule.phaseAt(8.5f))
        assertEquals(LuBanCyclePhase.UNFOLDING, LuBanCycleSchedule.phaseAt(13.0f))
        assertEquals(LuBanCyclePhase.SETTLE, LuBanCycleSchedule.phaseAt(14.7f))
        assertEquals(LuBanCyclePhase.RUNNING_CARDS, LuBanCycleSchedule.phaseAt(15.2f))

        val g = DataflowGraph()
        for (c in ApprenticeBlueprints.luBanRoadshowCards) {
            g.addCard(CardCatalog.byId(c.definitionId)!!, c.instanceId, c.initialParam, c.secondaryParam)
        }
        for (e in ApprenticeBlueprints.luBanRoadshowEdges) {
            assertTrue(g.connect(e.fromId, e.toId, e.toInputSlot) is ConnectionResult.Connected)
        }

        val initialNodeIds = g.nodes.keys.toSet()
        val initialEdges = g.edges.toSet()
        assertEquals(9, initialNodeIds.size)
        assertEquals(8, initialEdges.size)

        val runtime = Runtime.getRuntime()
        var baselineHeapBytes = 0L

        for (cycle in 1..50) {
            // Phase 1: Running mid-air cards
            g.advanceLiveTime(1.0)
            val prePixels = (g.outputOf("lb_poster") as DataValue.ImageVal).pixels.copyOf()

            // Phase 2: Knock-by-knock collapse into 8-card Lu Ban Lock
            val candidates = g.findLuBanCandidateNodes()
            assertEquals("Cycle $cycle must select 8 foldable cards", 8, candidates.size)
            assertFalse("Wall poster must stay outside the lock", "lb_poster" in candidates)
            assertTrue("Cycle $cycle collapse failed", g.collapseToLuBanLock(candidates, name = "八卡鲁班锁"))
            assertNotNull(g.luBanLock)
            assertTrue(g.luBanLock!!.isCollapsed)

            // Phase 3: Lock beaming to live Wall Poster (pixels must actively update while folded!)
            val pulsed = g.advanceLiveTime(1.5)
            assertTrue("Cycle $cycle clock must pulse poster while collapsed", "lb_poster" in pulsed)
            val duringPixels = (g.outputOf("lb_poster") as DataValue.ImageVal).pixels
            assertFalse(
                "Cycle $cycle Wall Poster must live-update while collapsed",
                prePixels.contentEquals(duringPixels),
            )

            // Phase 4: Burst unfold back to exact 8 mid-air cards + Wall Poster
            val restored = g.expandLuBanLock()
            assertEquals(8, restored.size)
            assertNull("Cycle $cycle lock must clear after unfold", g.luBanLock)
            assertEquals("Cycle $cycle leaked or lost nodes", initialNodeIds, g.nodes.keys.toSet())
            assertEquals("Cycle $cycle leaked or lost edges", initialEdges, g.edges.toSet())

            if (cycle == 5) {
                System.gc()
                Thread.sleep(15)
                baselineHeapBytes = runtime.totalMemory() - runtime.freeMemory()
            }
        }

        System.gc()
        Thread.sleep(15)
        val finalHeapBytes = runtime.totalMemory() - runtime.freeMemory()
        val heapDeltaBytes = finalHeapBytes - baselineHeapBytes
        println(
            "[LuBanCycle50] cycles=50 nodes=${g.nodes.size} edges=${g.edges.size} " +
                "baselineKB=${baselineHeapBytes / 1024} finalKB=${finalHeapBytes / 1024} deltaKB=${heapDeltaBytes / 1024}",
        )
        // Flat heap guard: < 8 MB delta across 50 consecutive cycles
        assertTrue(
            "Heap growth over 50 cycles must stay flat (< 8 MB), got ${heapDeltaBytes / 1024} KB",
            heapDeltaBytes < 8L * 1024L * 1024L,
        )
    }

    // ---- Test 2: 1-level saved Lu Ban compound block persistence round-trip, live eval, mismatch & no-nesting ----

    @Test
    fun savedOneLevelCompoundBlockPersistenceAndTypeMismatchRejection() {
        // A) Build Filter(>50) -> Sum (inferred: TABLE -> NUMBER) and collapse into a Lu Ban Lock
        val srcGraph = DataflowGraph()
        srcGraph.addCard(CardCatalog.byId(CardCatalog.XF_FILTER)!!, "f1", initialParam = 50.0)
        srcGraph.addCard(CardCatalog.byId(CardCatalog.XF_SUM)!!, "s1")
        assertTrue(srcGraph.connect("f1", "s1") is ConnectionResult.Connected)
        assertTrue(srcGraph.collapseToLuBanLock(listOf("f1", "s1"), name = "筛求鲁班锁"))

        val tableToNumSpec = srcGraph.extractCompoundCardSpec(
            compoundId = "compound_filter_sum",
            titleOverride = "筛求鲁班块",
        )
        assertNotNull("extractCompoundCardSpec must succeed for atomic sub-graph", tableToNumSpec)
        assertEquals(listOf(PortType.TABLE), tableToNumSpec!!.inputPorts)
        assertEquals(PortType.NUMBER, tableToNumSpec.outputType)
        assertEquals("方榫→圆榫", tableToNumSpec.portSignatureZh())

        // B) Build 8-card self-running Lu Ban Lock (inferred: [] -> IMAGE, live clock ticking)
        val artGraph = DataflowGraph()
        for (c in ApprenticeBlueprints.luBanRoadshowCards) {
            artGraph.addCard(CardCatalog.byId(c.definitionId)!!, c.instanceId, c.initialParam, c.secondaryParam)
        }
        for (e in ApprenticeBlueprints.luBanRoadshowEdges) {
            assertTrue(artGraph.connect(e.fromId, e.toId, e.toInputSlot) is ConnectionResult.Connected)
        }
        val core8 = artGraph.findLuBanCandidateNodes()
        assertTrue(artGraph.collapseToLuBanLock(core8, name = "八卡鲁班锁"))
        val liveArtSpec = artGraph.extractCompoundCardSpec(
            compoundId = "compound_art_8",
            titleOverride = "八卡壁画块",
        )
        assertNotNull(liveArtSpec)
        assertTrue("Self-driven 8-card block has 0 external inputs", liveArtSpec!!.inputPorts.isEmpty())
        assertEquals(PortType.IMAGE, liveArtSpec.outputType)

        // C) Spawn BOTH saved compound blocks in a brand-new workbench & wire them live
        val wb1 = DataflowGraph()
        val filterSumDef = DataflowGraph.buildCompoundCardDefinition(tableToNumSpec)!!
        val liveArtDef = DataflowGraph.buildCompoundCardDefinition(liveArtSpec)!!
        assertTrue(filterSumDef.isCompound)
        assertTrue(liveArtDef.isCompound)
        assertTrue(liveArtDef.hasLiveClockOrTimer)

        wb1.addCard(CardCatalog.byId(CardCatalog.SRC_TABLE)!!, "my_tbl", initialParam = 0.0)
        wb1.addCard(CardCatalog.byId(CardCatalog.SRC_DIAL)!!, "wrong_dial", initialParam = 42.0)
        wb1.addCard(filterSumDef, "my_block")
        wb1.addCard(CardCatalog.byId(CardCatalog.SINK_GAUGE)!!, "my_gauge")
        wb1.addCard(liveArtDef, "my_art_block")
        wb1.addCard(CardCatalog.byId(CardCatalog.SINK_POSTER)!!, "my_poster")

        // Mismatched tenon rejection: NUMBER dial -> TABLE compound block MUST fail with TypeMismatch!
        val badIn = wb1.connect("wrong_dial", "my_block", 0)
        assertTrue("Expected TypeMismatch for NUMBER -> TABLE compound block, got $badIn", badIn is ConnectionResult.TypeMismatch)
        assertEquals(PortType.NUMBER, (badIn as ConnectionResult.TypeMismatch).fromType)
        assertEquals(PortType.TABLE, badIn.toType)

        // Mismatched tenon rejection: IMAGE compound block -> NUMBER gauge MUST fail with TypeMismatch!
        val badOut = wb1.connect("my_art_block", "my_gauge", 0)
        assertTrue("Expected TypeMismatch for IMAGE -> NUMBER gauge, got $badOut", badOut is ConnectionResult.TypeMismatch)

        // Strict 1-level NO NESTING guard: cannot fold or extract a lock containing a compound card!
        assertFalse(
            "Nesting a compound card inside another Lu Ban Lock must be rejected",
            wb1.collapseToLuBanLock(listOf("my_tbl", "my_block")),
        )
        assertNull(
            "extractCompoundCardSpec must reject member lists containing a compound card",
            wb1.extractCompoundCardSpec("nested_bad", explicitMemberIds = listOf("my_tbl", "my_block")),
        )

        // Connect valid types and verify live evaluation
        assertTrue(wb1.connect("my_tbl", "my_block", 0) is ConnectionResult.Connected)
        assertTrue(wb1.connect("my_block", "my_gauge", 0) is ConnectionResult.Connected)
        assertTrue(wb1.connect("my_art_block", "my_poster", 0) is ConnectionResult.Connected)
        assertEquals(443.0, (wb1.outputOf("my_gauge") as DataValue.NumberVal).value, 1e-6)
        assertTrue(wb1.outputOf("my_poster") is DataValue.ImageVal)

        // D) Atomic JSON Persistence round-trip (simulate app kill & relaunch)
        val savedSpecs = listOf(tableToNumSpec, liveArtSpec)
        val poses = mapOf(
            "my_tbl" to SavedCardPose(-0.45f, 0.10f),
            "my_block" to SavedCardPose(0.0f, 0.10f),
            "my_gauge" to SavedCardPose(0.45f, 0.10f),
        )
        val widgets = mapOf(
            "widget_wall_poster" to SavedWidgetPose("widget_wall_poster", 0.68f, 1.84f, -1.46f, 0f, 1.32f, true),
        )
        val stateBefore = SunMaoStateCodec.captureFromGraph(
            graph = wb1,
            cardPoses = poses,
            widgetPoses = widgets,
            activeBlueprintIndex = 12,
            completedBlueprints = setOf(1, 2, 12),
            unlockedCardIds = CardCatalog.allDefinitions.map { it.id }.toSet(),
            unlockAllMode = true,
            savedCompoundCards = savedSpecs,
        )
        val hashBefore = SunMaoStateCodec.computeFullStateHash(stateBefore, wb1)

        val json = SunMaoStateCodec.encode(stateBefore)
        val decoded = SunMaoStateCodec.decode(json)
        assertNotNull("v3 state JSON with savedCompoundCards must decode cleanly", decoded)
        assertEquals(2, decoded!!.savedCompoundCards.size)
        assertEquals(listOf(PortType.TABLE), decoded.savedCompoundCards[0].inputPorts)
        assertEquals(PortType.NUMBER, decoded.savedCompoundCards[0].outputType)
        assertEquals(PortType.IMAGE, decoded.savedCompoundCards[1].outputType)

        val wb2 = DataflowGraph()
        SunMaoStateCodec.restoreIntoGraph(decoded, wb2)
        val stateAfter = SunMaoStateCodec.captureFromGraph(
            graph = wb2,
            cardPoses = decoded.cardPoses,
            widgetPoses = decoded.widgetPoses,
            activeBlueprintIndex = decoded.activeBlueprintIndex,
            completedBlueprints = decoded.completedBlueprints,
            unlockedCardIds = decoded.unlockedCardIds,
            unlockAllMode = decoded.unlockAllMode,
            savedCompoundCards = decoded.savedCompoundCards,
        )
        val hashAfter = SunMaoStateCodec.computeFullStateHash(stateAfter, wb2)
        assertEquals("Full state SHA-256 hash must survive restart identically", hashBefore, hashAfter)

        // Verify restored compound card preserves exact PortTypes, live edits, AND mismatch rejection
        val restoredBlock = wb2.nodes["my_block"]!!
        assertTrue(restoredBlock.definition.isCompound)
        assertEquals(listOf(PortType.TABLE), restoredBlock.definition.inputPorts)
        assertEquals(PortType.NUMBER, restoredBlock.definition.outputType)
        assertEquals(443.0, (wb2.outputOf("my_gauge") as DataValue.NumberVal).value, 1e-6)

        // Live edit row 0 (+20 -> 58 > 50) propagates cleanly through restored compound block!
        wb2.updateTableRowAmount("my_tbl", 0, 20.0)
        assertEquals(501.0, (wb2.outputOf("my_gauge") as DataValue.NumberVal).value, 1e-6)

        // Mismatch rejection still enforced after restart
        assertTrue(wb2.connect("wrong_dial", "my_block", 0) is ConnectionResult.TypeMismatch)

        // Restored live 8-card art compound block still ticks forward on advanceLiveTime!
        val beforeArt = (wb2.outputOf("my_poster") as DataValue.ImageVal).pixels.copyOf()
        val pulsedAfter = wb2.advanceLiveTime(2.0)
        assertTrue("my_art_block" in pulsedAfter)
        assertTrue("my_poster" in pulsedAfter)
        val afterArt = (wb2.outputOf("my_poster") as DataValue.ImageVal).pixels
        assertFalse("Restored live compound art block must animate on clock ticks", beforeArt.contentEquals(afterArt))
    }

    // ---- Test 3: Budget Station template end-to-end live evaluation ----

    @Test
    fun budgetStationTemplateEndToEndLiveEvaluation() {
        val tmpl = ApprenticeBlueprints.templateById(ApprenticeBlueprints.TEMPLATE_BUDGET_ID)
        assertNotNull("Budget Station template must exist", tmpl)

        val g = DataflowGraph()
        for (c in tmpl!!.cards) {
            g.addCard(CardCatalog.byId(c.definitionId)!!, c.instanceId, c.initialParam, c.secondaryParam)
        }
        for (e in tmpl.edges) {
            assertTrue("Edge $e must connect", g.connect(e.fromId, e.toId, e.toInputSlot) is ConnectionResult.Connected)
        }

        // Initial state: preset 0 (>50 keeps 4 items = 443, filters out 手冲咖啡 38)
        val gauge0 = g.outputOf("bt_gauge") as DataValue.NumberVal
        val receipt0 = g.outputOf("bt_receipt") as DataValue.Table
        val chime0 = g.outputOf("bt_chime") as DataValue.NumberVal
        assertEquals(443.0, gauge0.value, 1e-6)
        assertEquals("¥", gauge0.unit)
        assertEquals(4, receipt0.rows.size)
        assertEquals(1, receipt0.filteredOutRows.size)
        assertTrue(chime0.label.endsWith("Hz"))

        // Live edit row 0 (+20 -> 58 crosses >50 filter): Gauge, Receipt, and Chime all update live!
        g.updateTableRowAmount("bt_table", 0, 20.0)
        val gauge1 = g.outputOf("bt_gauge") as DataValue.NumberVal
        val receipt1 = g.outputOf("bt_receipt") as DataValue.Table
        val chime1 = g.outputOf("bt_chime") as DataValue.NumberVal
        assertEquals(501.0, gauge1.value, 1e-6)
        assertEquals(5, receipt1.rows.size)
        assertEquals(0, receipt1.filteredOutRows.size)
        assertEquals(501.0, chime1.value, 1e-6)
    }

    // ---- Test 4: Pomodoro Ambience template end-to-end live evaluation ----

    @Test
    fun pomodoroAmbienceTemplateEndToEndLiveEvaluation() {
        val tmpl = ApprenticeBlueprints.templateById(ApprenticeBlueprints.TEMPLATE_POMODORO_ID)
        assertNotNull("Pomodoro Ambience template must exist", tmpl)

        val g = DataflowGraph()
        for (c in tmpl!!.cards) {
            g.addCard(CardCatalog.byId(c.definitionId)!!, c.instanceId, c.initialParam, c.secondaryParam)
        }
        for (e in tmpl.edges) {
            assertTrue("Edge $e must connect", g.connect(e.fromId, e.toId, e.toInputSlot) is ConnectionResult.Connected)
        }

        val timer0 = g.outputOf("pm_timer") as DataValue.NumberVal
        assertEquals(300.0, timer0.value, 1e-6)
        val poster0 = (g.outputOf("pm_poster") as DataValue.ImageVal).pixels.copyOf()
        val chime0 = g.outputOf("pm_chime") as DataValue.NumberVal
        assertTrue(chime0.label.endsWith("Hz"))

        // Advance live focus time -> timer counts down & Wall Poster shifts smoothly
        val pulsed = g.advanceLiveTime(5.0)
        assertTrue("pm_timer" in pulsed)
        assertTrue("pm_poster" in pulsed)
        assertTrue("pm_chime" in pulsed)
        assertEquals(295.0, (g.outputOf("pm_timer") as DataValue.NumberVal).value, 1e-6)
        val poster1 = (g.outputOf("pm_poster") as DataValue.ImageVal).pixels
        assertFalse("Pomodoro Wall Poster must evolve as focus timer runs", poster0.contentEquals(poster1))

        // Advance to completion -> countdown clamps cleanly at 0.0s
        g.advanceLiveTime(310.0)
        assertEquals(0.0, (g.outputOf("pm_timer") as DataValue.NumberVal).value, 1e-6)
    }

    // ---- Test 5: Artistic organic noise thumbnail smoothness (no 8x8 mosaic seams) & catalog invariant ----

    @Test
    fun organicNoiseThumbnailIsSmoothAndAtomicCatalogStays18() {
        // Extensible baseline guardrail: built-in atomic catalog stays >= 18 cards with unique IDs
        assertTrue(
            "Atomic catalog must contain at least 18 built-in cards",
            CardCatalog.allDefinitions.size >= 18,
        )
        assertEquals(
            "All atomic card IDs must be unique",
            CardCatalog.allDefinitions.size,
            CardCatalog.allDefinitions.map { it.id }.toSet().size,
        )

        val g = DataflowGraph()
        g.addCard(CardCatalog.byId(CardCatalog.SRC_DIAL)!!, "d", initialParam = 35.0)
        g.addCard(CardCatalog.byId(CardCatalog.XF_NOISE)!!, "n", initialParam = 0.0)
        assertTrue(g.connect("d", "n") is ConnectionResult.Connected)

        val img = g.outputOf("n") as DataValue.ImageVal
        assertEquals(64, img.width)
        assertEquals(64, img.height)

        // Measure average horizontal luminance step AT 8-pixel boundaries vs interior steps
        var boundaryDiffSum = 0.0
        var boundaryCount = 0
        var interiorDiffSum = 0.0
        var interiorCount = 0
        var rMinusBSum = 0.0

        for (y in 0 until img.height) {
            val rowOff = y * img.width
            for (x in 0 until img.width - 1) {
                val p0 = img.pixels[rowOff + x]
                val p1 = img.pixels[rowOff + x + 1]
                val r0 = (p0 ushr 16) and 0xFF
                val g0 = (p0 ushr 8) and 0xFF
                val b0 = p0 and 0xFF
                rMinusBSum += abs(r0 - b0)
                val l0 = (r0 * 77 + g0 * 150 + b0 * 29) ushr 8
                val l1 = ((((p1 ushr 16) and 0xFF) * 77) + (((p1 ushr 8) and 0xFF) * 150) + ((p1 and 0xFF) * 29)) ushr 8
                val diff = abs(l1 - l0).toDouble()
                if (x % 8 == 7) {
                    boundaryDiffSum += diff
                    boundaryCount++
                } else {
                    interiorDiffSum += diff
                    interiorCount++
                }
            }
        }
        val boundaryMean = boundaryDiffSum / boundaryCount
        val interiorMean = (interiorDiffSum / interiorCount).coerceAtLeast(0.1)
        val seamRatio = boundaryMean / interiorMean
        println(
            "[NoiseSmoothness] boundaryMean=${"%.2f".format(boundaryMean)} " +
                "interiorMean=${"%.2f".format(interiorMean)} ratio=${"%.2f".format(seamRatio)}",
        )
        assertTrue("Organic noise must have no 8x8 mosaic seam discontinuity (ratio=${"%.2f".format(seamRatio)})", seamRatio < 1.35)
        assertTrue("Organic jade/gold marble must have rich color warmth (not flat grey)", rMinusBSum / (64 * 63) > 8.0)
    }

    // ---- Test 6: Lean 3-card default showcase and full 8-card real-time DAG coexist cleanly ----

    @Test
    fun leanDefaultShowcaseAndEightCardRoadshowCoexistCleanly() {
        val lean = ApprenticeBlueprints.templateById(ApprenticeBlueprints.TEMPLATE_LEAN_SHOWCASE_ID)
        assertNotNull("Lean 3-card default showcase must exist", lean)
        assertEquals(3, lean!!.cards.count { it.definitionId != CardCatalog.SINK_POSTER })
        assertEquals(8, ApprenticeBlueprints.luBanRoadshowCards.count { it.definitionId != CardCatalog.SINK_POSTER })

        val g = DataflowGraph()
        // 1. Load lean 3-card default showcase & verify exporter resolution
        for (c in lean.cards) {
            g.addCard(CardCatalog.byId(c.definitionId)!!, c.instanceId, c.initialParam, c.secondaryParam)
        }
        for (e in lean.edges) {
            assertTrue(g.connect(e.fromId, e.toId, e.toInputSlot) is ConnectionResult.Connected)
        }
        assertEquals(
            ApprenticeBlueprints.TEMPLATE_LEAN_SHOWCASE_ID,
            com.oliverluo.sunmao.graph.SunMaoExporter.resolveActiveTemplateId(g),
        )
        val leanCandidates = g.findLuBanCandidateNodes()
        assertEquals(3, leanCandidates.size)
        assertTrue(g.collapseToLuBanLock(leanCandidates, name = "三卡鲁班锁"))
        assertEquals(3, g.expandLuBanLock().size)

        // 2. Switch cleanly to full 8-card real-time DAG preset & verify all 8 board cards + Wall Poster remain intact
        g.clear()
        for (c in ApprenticeBlueprints.luBanRoadshowCards) {
            g.addCard(CardCatalog.byId(c.definitionId)!!, c.instanceId, c.initialParam, c.secondaryParam)
        }
        for (e in ApprenticeBlueprints.luBanRoadshowEdges) {
            assertTrue(g.connect(e.fromId, e.toId, e.toInputSlot) is ConnectionResult.Connected)
        }
        assertEquals(9, g.nodes.size)
        assertEquals(8, g.edges.size)
        val fullCandidates = g.findLuBanCandidateNodes()
        assertEquals(8, fullCandidates.size)
        assertTrue(g.collapseToLuBanLock(fullCandidates, name = "八卡鲁班锁"))
        assertEquals(8, g.expandLuBanLock().size)
    }
}
