package com.oliverluo.sunmao

import com.oliverluo.sunmao.graph.ApprenticeBlueprints
import com.oliverluo.sunmao.graph.CardCatalog
import com.oliverluo.sunmao.graph.CardRole
import com.oliverluo.sunmao.graph.ConnectionResult
import com.oliverluo.sunmao.graph.DataValue
import com.oliverluo.sunmao.graph.DataflowGraph
import com.oliverluo.sunmao.graph.EditableTableRow
import com.oliverluo.sunmao.graph.PersistedWorkbenchState
import com.oliverluo.sunmao.graph.PortType
import com.oliverluo.sunmao.graph.SavedCardPose
import com.oliverluo.sunmao.graph.SavedWidgetPose
import com.oliverluo.sunmao.graph.SunMaoStateCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.round
import kotlin.random.Random

class SunMaoV2GraphTest {

    // ---- Gate 1: Built-in >=18-card catalog & 3 tenon shapes (extensible) ----

    @Test
    fun exact18CardsLibraryAndTenonGroups() {
        val defs = CardCatalog.allDefinitions
        assertTrue("Catalog must contain at least 18 built-in cards", defs.size >= 18)
        assertEquals("All card IDs must be unique", defs.size, defs.map { it.id }.toSet().size)

        val sources = defs.filter { it.role == CardRole.SOURCE }
        val transforms = defs.filter { it.role == CardRole.TRANSFORM }
        val sinks = defs.filter { it.role == CardRole.SINK }
        assertTrue("Expected >= 4 sources", sources.size >= 4)
        assertTrue("Expected >= 10 transforms", transforms.size >= 10)
        assertTrue("Expected >= 4 sinks", sinks.size >= 4)
        assertEquals(defs.size, sources.size + transforms.size + sinks.size)

        // Verify all 3 tenon shapes exist and partition all catalog cards
        assertEquals(3, PortType.entries.size)
        val byTable = CardCatalog.byTenonGroup(PortType.TABLE)
        val byImage = CardCatalog.byTenonGroup(PortType.IMAGE)
        val byNumber = CardCatalog.byTenonGroup(PortType.NUMBER)
        assertTrue(byTable.isNotEmpty())
        assertTrue(byImage.isNotEmpty())
        assertTrue(byNumber.isNotEmpty())
        assertEquals(defs.size, byTable.size + byImage.size + byNumber.size)

        // Verify all 2-input merge cards expose 2 slots and 2 labels
        val twoInputs = defs.filter { it.isTwoInput }
        assertTrue(
            twoInputs.map { it.id }.toSet().containsAll(
                setOf(CardCatalog.XF_COMPARE, CardCatalog.XF_JOIN, CardCatalog.XF_BLEND),
            ),
        )
        for (def in twoInputs) {
            assertEquals(2, def.inputPorts.size)
            assertEquals(2, def.inputPortLabels.size)
        }
    }

    // ---- Gate 2: Full N x N (+ slot 1) connection legality matrix ----

    @Test
    fun full18x18ConnectionLegalityMatrix() {
        val defs = CardCatalog.allDefinitions
        assertTrue(defs.size >= 18)

        var checkedPairs = 0
        var legalPairs = 0
        var illegalPairs = 0

        for (fromDef in defs) {
            for (toDef in defs) {
                checkedPairs++
                val expectedLegal = fromDef.outputType != null &&
                    toDef.inputPorts.isNotEmpty() &&
                    fromDef.outputType.isCompatibleWith(toDef.inputPorts[0])

                assertEquals(
                    "CardCatalog.isConnectionLegal(${fromDef.id} -> ${toDef.id}, slot=0)",
                    expectedLegal,
                    CardCatalog.isConnectionLegal(fromDef.id, toDef.id, 0),
                )

                val g = DataflowGraph()
                g.addCard(fromDef, instanceId = "from_n")
                g.addCard(toDef, instanceId = "to_n")
                val res = g.connect("from_n", "to_n", toInputSlot = 0)

                if (expectedLegal) {
                    legalPairs++
                    assertTrue(
                        "Expected Connected for ${fromDef.id} -> ${toDef.id}, got $res",
                        res is ConnectionResult.Connected,
                    )
                    val edge = (res as ConnectionResult.Connected).edge
                    assertEquals(fromDef.outputType, edge.portType)
                    assertEquals(0, edge.toInputSlot)
                } else {
                    illegalPairs++
                    assertTrue(
                        "Expected TypeMismatch for ${fromDef.id} -> ${toDef.id}, got $res",
                        res is ConnectionResult.TypeMismatch,
                    )
                    assertTrue("Rejected edge must not be stored", g.edges.isEmpty())
                }

                // Also verify slot 1 on every 2-input card
                if (toDef.isTwoInput) {
                    val expectedSlot1 = fromDef.outputType != null &&
                        fromDef.outputType.isCompatibleWith(toDef.inputPorts[1])
                    assertEquals(
                        "CardCatalog.isConnectionLegal(${fromDef.id} -> ${toDef.id}, slot=1)",
                        expectedSlot1,
                        CardCatalog.isConnectionLegal(fromDef.id, toDef.id, 1),
                    )
                    val g2 = DataflowGraph()
                    g2.addCard(fromDef, instanceId = "from_n")
                    g2.addCard(toDef, instanceId = "to_n")
                    val res1 = g2.connect("from_n", "to_n", toInputSlot = 1)
                    if (expectedSlot1) {
                        assertTrue("Slot 1 should connect for ${fromDef.id} -> ${toDef.id}", res1 is ConnectionResult.Connected)
                        assertEquals(1, (res1 as ConnectionResult.Connected).edge.toInputSlot)
                    } else {
                        assertTrue("Slot 1 should TypeMismatch for ${fromDef.id} -> ${toDef.id}", res1 is ConnectionResult.TypeMismatch)
                    }
                }
            }
        }

        assertEquals(defs.size * defs.size, checkedPairs)
        assertTrue("Expected non-zero legal pairs", legalPairs > 0)
        assertTrue("Expected non-zero illegal pairs", illegalPairs > 0)

        // Verify InvalidSlot and NodeNotFound and AlreadyConnected
        val g = DataflowGraph()
        g.addCard(CardCatalog.byId(CardCatalog.SRC_DIAL)!!, "d")
        g.addCard(CardCatalog.byId(CardCatalog.SINK_GAUGE)!!, "g")
        assertTrue(g.connect("d", "g", toInputSlot = 2) is ConnectionResult.InvalidSlot)
        assertTrue(g.connect("missing", "g", toInputSlot = 0) is ConnectionResult.NodeNotFound)
        assertTrue(g.connect("d", "g", toInputSlot = 0) is ConnectionResult.Connected)
        assertTrue(g.connect("d", "g", toInputSlot = 0) is ConnectionResult.AlreadyConnected)
    }

    // ---- Gate 3: Functional tests for all 4 Sources, 10 Transforms, 4 Sinks ----

    @Test
    fun allFourLiveSourcesAndEditableTable() {
        val g = DataflowGraph()

        // 1. Dial
        g.addCard(CardCatalog.byId(CardCatalog.SRC_DIAL)!!, "dial")
        assertEquals(45.0, (g.outputOf("dial") as DataValue.NumberVal).value, 1e-6)
        g.setParam("dial", 80.0)
        assertEquals(80.0, (g.outputOf("dial") as DataValue.NumberVal).value, 1e-6)
        g.setParam("dial", 999.0) // clamps to max 100
        assertEquals(100.0, (g.outputOf("dial") as DataValue.NumberVal).value, 1e-6)

        // 2. Clock (s / m / h)
        g.addCard(CardCatalog.byId(CardCatalog.SRC_CLOCK)!!, "clk", clockSeconds = 125.0)
        val sVal = g.outputOf("clk") as DataValue.NumberVal
        assertEquals(5.0, sVal.value, 1e-6)
        assertEquals("s", sVal.unit)
        g.setParam("clk", 1.0) // minutes
        val mVal = g.outputOf("clk") as DataValue.NumberVal
        assertEquals(2.08, mVal.value, 0.02)
        assertEquals("m", mVal.unit)
        g.setParam("clk", 2.0) // hours
        val hVal = g.outputOf("clk") as DataValue.NumberVal
        assertEquals("h", hVal.unit)
        assertEquals(24.0, hVal.maxHint, 1e-6)

        // 3. Timer (running vs paused)
        g.addCard(CardCatalog.byId(CardCatalog.SRC_TIMER)!!, "tmr", initialParam = 60.0, secondaryParam = 1.0)
        assertEquals(60.0, (g.outputOf("tmr") as DataValue.NumberVal).value, 1e-6)
        g.advanceLiveTime(15.0)
        assertEquals(45.0, (g.outputOf("tmr") as DataValue.NumberVal).value, 1e-6)
        g.setSecondaryParam("tmr", 0.0) // pause
        g.advanceLiveTime(20.0)
        assertEquals(45.0, (g.outputOf("tmr") as DataValue.NumberVal).value, 1e-6)

        // 4. 5-Row Editable Table (all 3 presets + live row edit)
        g.addCard(CardCatalog.byId(CardCatalog.SRC_TABLE)!!, "tbl")
        g.addCard(CardCatalog.byId(CardCatalog.XF_FILTER)!!, "flt")
        g.addCard(CardCatalog.byId(CardCatalog.XF_SUM)!!, "sum_all")
        g.addCard(CardCatalog.byId(CardCatalog.XF_SUM)!!, "sum_flt")
        g.connect("tbl", "sum_all")
        g.connect("tbl", "flt")
        g.connect("flt", "sum_flt")

        // Preset 0: 今日小票 -> sum 481, >50 -> 4 rows, sum 443, 1 filtered out row (手冲咖啡 38)
        assertEquals(5, (g.outputOf("tbl") as DataValue.Table).rows.size)
        assertEquals(481.0, (g.outputOf("sum_all") as DataValue.NumberVal).value, 1e-6)
        val fltOut = g.outputOf("flt") as DataValue.Table
        assertEquals(4, fltOut.rows.size)
        assertEquals(1, fltOut.filteredOutRows.size)
        assertEquals("手冲咖啡", fltOut.filteredOutRows[0]["项目"])
        assertEquals(443.0, (g.outputOf("sum_flt") as DataValue.NumberVal).value, 1e-6)

        // Live edit row 0 (手冲咖啡: 38 + 20 = 58 -> crosses >50 filter threshold!)
        g.updateTableRowAmount("tbl", 0, 20.0)
        assertEquals(501.0, (g.outputOf("sum_all") as DataValue.NumberVal).value, 1e-6)
        assertEquals(5, (g.outputOf("flt") as DataValue.Table).rows.size)
        assertEquals(501.0, (g.outputOf("sum_flt") as DataValue.NumberVal).value, 1e-6)

        // Live decrement clamped at 0
        g.updateTableRowAmount("tbl", 0, -500.0)
        assertEquals(0.0, g.nodes["tbl"]!!.editableRows[0].amount, 1e-6)

        // Switch preset 1 ("旅行预算" -> sum 1008) & preset 2 ("木工耗材" -> sum 410)
        g.setParam("tbl", 1.0)
        assertEquals(1008.0, (g.outputOf("sum_all") as DataValue.NumberVal).value, 1e-6)
        g.setParam("tbl", 2.0)
        assertEquals(410.0, (g.outputOf("sum_all") as DataValue.NumberVal).value, 1e-6)

        // Custom setEditableRows
        g.setEditableRows(
            "tbl",
            listOf(
                EditableTableRow("榫头", "木工", 120.0),
                EditableTableRow("卯眼", "木工", 80.0),
            ),
        )
        assertEquals(200.0, (g.outputOf("sum_all") as DataValue.NumberVal).value, 1e-6)
    }

    @Test
    fun allTenTransformsAndFourSinksFunctional() {
        val g = DataflowGraph()

        // Sort + Receipt
        g.addCard(CardCatalog.byId(CardCatalog.SRC_TABLE)!!, "t0", initialParam = 0.0)
        g.addCard(CardCatalog.byId(CardCatalog.XF_SORT)!!, "sort", initialParam = 0.0) // desc
        g.addCard(CardCatalog.byId(CardCatalog.SINK_RECEIPT)!!, "rcpt")
        g.connect("t0", "sort")
        g.connect("sort", "rcpt")
        val descRows = (g.outputOf("rcpt") as DataValue.Table).rows
        assertEquals("蓝牙耳机", descRows.first()["项目"])
        assertEquals("手冲咖啡", descRows.last()["项目"])
        g.cycleParam("sort") // asc
        val ascRows = (g.outputOf("rcpt") as DataValue.Table).rows
        assertEquals("手冲咖啡", ascRows.first()["项目"])
        assertEquals("蓝牙耳机", ascRows.last()["项目"])

        // Join (2-input table merge: concat & group-by-category)
        g.addCard(CardCatalog.byId(CardCatalog.SRC_TABLE)!!, "t2", initialParam = 2.0) // 木工耗材
        g.addCard(CardCatalog.byId(CardCatalog.XF_JOIN)!!, "join")
        g.connect("t0", "join", 0)
        g.connect("t2", "join", 1)
        val joinedConcat = g.outputOf("join") as DataValue.Table
        assertEquals(10, joinedConcat.rows.size)
        g.setParam("join", 1.0) // 按类合并
        val joinedGrouped = g.outputOf("join") as DataValue.Table
        assertEquals(listOf("分类", "金额"), joinedGrouped.columns)
        val woodRow = joinedGrouped.rows.first { it["分类"] == "木材" }
        assertEquals("275", woodRow["金额"]) // 花梨木 180 + 老杉方 95

        // Scale + FX + Compare + Gauge + Chime
        g.addCard(CardCatalog.byId(CardCatalog.SRC_DIAL)!!, "da", initialParam = 50.0)
        g.addCard(CardCatalog.byId(CardCatalog.SRC_DIAL)!!, "db", initialParam = 25.0)
        g.addCard(CardCatalog.byId(CardCatalog.XF_SCALE)!!, "sc", initialParam = 2.0) // 100
        g.addCard(CardCatalog.byId(CardCatalog.XF_FX)!!, "fx", initialParam = 0.0) // *7.2 = 720
        g.addCard(CardCatalog.byId(CardCatalog.XF_COMPARE)!!, "cmp")
        g.addCard(CardCatalog.byId(CardCatalog.SINK_GAUGE)!!, "gauge")
        g.addCard(CardCatalog.byId(CardCatalog.SINK_CHIME)!!, "chime")

        g.connect("da", "sc")
        assertEquals(100.0, (g.outputOf("sc") as DataValue.NumberVal).value, 1e-6)
        g.connect("sc", "fx")
        assertEquals(720.0, (g.outputOf("fx") as DataValue.NumberVal).value, 1e-6)
        assertEquals("¥", (g.outputOf("fx") as DataValue.NumberVal).unit)
        g.setParam("fx", 1.0) // JPY *0.05 = 5.0
        assertEquals(5.0, (g.outputOf("fx") as DataValue.NumberVal).value, 1e-6)
        g.setParam("fx", 2.0) // EUR *7.8 = 780.0
        assertEquals(780.0, (g.outputOf("fx") as DataValue.NumberVal).value, 1e-6)

        // Compare: slot 0 only -> pass-through "待接B"
        g.connect("sc", "cmp", 0)
        val partialCmp = g.outputOf("cmp") as DataValue.NumberVal
        assertEquals(100.0, partialCmp.value, 1e-6)
        assertEquals("待接B", partialCmp.label)

        // Connect slot 1 -> diff (100 - 25 = 75), max (100), ratio (400%)
        g.connect("db", "cmp", 1)
        g.connect("cmp", "gauge")
        assertEquals(75.0, (g.outputOf("gauge") as DataValue.NumberVal).value, 1e-6)
        g.setParam("cmp", 1.0)
        assertEquals(100.0, (g.outputOf("gauge") as DataValue.NumberVal).value, 1e-6)
        g.setParam("cmp", 2.0)
        assertEquals(400.0, (g.outputOf("gauge") as DataValue.NumberVal).value, 1e-6)
        assertEquals("%", (g.outputOf("gauge") as DataValue.NumberVal).unit)

        // Chime: pentatonic C4..A5 + Hz label
        g.connect("da", "chime")
        val chimeOut = g.outputOf("chime") as DataValue.NumberVal
        assertTrue(chimeOut.unit in setOf("C4", "D4", "E4", "G4", "A4", "C5", "D5", "E5", "G5", "A5"))
        assertTrue(chimeOut.label.endsWith("Hz"))

        // Noise (3 styles) + Kaleidoscope (4 presets) + Blend (3 modes) + Poster
        g.addCard(CardCatalog.byId(CardCatalog.XF_NOISE)!!, "n1", initialParam = 0.0)
        g.addCard(CardCatalog.byId(CardCatalog.XF_NOISE)!!, "n2", initialParam = 2.0)
        g.addCard(CardCatalog.byId(CardCatalog.XF_KALEIDO)!!, "kal", initialParam = 0.0)
        g.addCard(CardCatalog.byId(CardCatalog.XF_BLEND)!!, "bld", initialParam = 0.0)
        g.addCard(CardCatalog.byId(CardCatalog.SINK_POSTER)!!, "post")

        g.connect("da", "n1")
        g.connect("db", "n2")
        g.connect("n1", "kal")
        g.connect("kal", "bld", 0)
        g.connect("n2", "bld", 1)
        g.connect("bld", "post")

        val postImg = g.outputOf("post") as DataValue.ImageVal
        assertEquals(64, postImg.width)
        assertEquals(64, postImg.height)
        assertEquals(4096, postImg.pixels.size)
        assertEquals("滤色", postImg.blendMode)
        assertEquals(8, postImg.symmetryFolds)

        // Check all 3 noise styles & 4 kaleido presets & 3 blend modes produce distinct pixels
        val pStyle0 = (g.outputOf("n1") as DataValue.ImageVal).pixels.copyOf()
        g.setParam("n1", 1.0) // 细胞
        val pStyle1 = (g.outputOf("n1") as DataValue.ImageVal).pixels.copyOf()
        g.setParam("n1", 2.0) // 年轮
        val pStyle2 = (g.outputOf("n1") as DataValue.ImageVal).pixels.copyOf()
        assertFalse(pStyle0.contentEquals(pStyle1))
        assertFalse(pStyle1.contentEquals(pStyle2))

        val kFolds = listOf(8, 6, 8, 4)
        for (idx in 0..3) {
            g.setParam("kal", idx.toDouble())
            val kOut = g.outputOf("kal") as DataValue.ImageVal
            assertEquals(kFolds[idx], kOut.symmetryFolds)
        }

        val bModes = listOf("滤色", "柔光", "波纹")
        for (idx in 0..2) {
            g.setParam("bld", idx.toDouble())
            assertEquals(bModes[idx], (g.outputOf("post") as DataValue.ImageVal).blendMode)
        }
    }

    // ---- Gate 4: Branching, 2-input merging, cycle detection, detach -> Stale cascade ----

    @Test
    fun dagBranchingMergingCycleDetectionAndStaleCascade() {
        val g = DataflowGraph()
        g.addCard(CardCatalog.byId(CardCatalog.SRC_DIAL)!!, "d", initialParam = 40.0)
        g.addCard(CardCatalog.byId(CardCatalog.XF_SCALE)!!, "s1", initialParam = 2.0)
        g.addCard(CardCatalog.byId(CardCatalog.XF_SCALE)!!, "s2", initialParam = 3.0)
        g.addCard(CardCatalog.byId(CardCatalog.XF_COMPARE)!!, "cmp", initialParam = 0.0) // A - B
        g.addCard(CardCatalog.byId(CardCatalog.SINK_GAUGE)!!, "gauge")

        // Diamond DAG: d -> s1 (80) & d -> s2 (120) -> cmp (80 - 120 = -40) -> gauge
        assertTrue(g.connect("d", "s1") is ConnectionResult.Connected)
        assertTrue(g.connect("d", "s2") is ConnectionResult.Connected)
        assertTrue(g.connect("s1", "cmp", 0) is ConnectionResult.Connected)
        assertTrue(g.connect("s2", "cmp", 1) is ConnectionResult.Connected)
        assertTrue(g.connect("cmp", "gauge") is ConnectionResult.Connected)
        assertEquals(-40.0, (g.outputOf("gauge") as DataValue.NumberVal).value, 1e-6)

        // Cycle rejections: self-loop, 2-node, 3-node
        assertTrue(g.connect("s1", "s1") is ConnectionResult.CycleDetected)
        assertTrue(g.connect("cmp", "s1") is ConnectionResult.CycleDetected)

        // Detach s2 -> cmp slot 1 had input -> Stale cascades to cmp AND gauge!
        val removed = g.detachCard("s2")
        assertEquals(2, removed.size)
        assertEquals(DataValue.Stale, g.outputOf("s2"))
        assertEquals(DataValue.Stale, g.outputOf("cmp"))
        assertEquals(DataValue.Stale, g.outputOf("gauge"))

        // Reconnect recovers live value immediately
        assertTrue(g.connect("d", "s2") is ConnectionResult.Connected)
        assertTrue(g.connect("s2", "cmp", 1) is ConnectionResult.Connected)
        assertEquals(-40.0, (g.outputOf("gauge") as DataValue.NumberVal).value, 1e-6)
    }

    // ---- Gate 5: All Apprentice Blueprints solvability & full catalog unlock progression ----

    @Test
    fun allTwelveApprenticeBlueprintsSolvableAndUnlockAll18Cards() {
        val bps = ApprenticeBlueprints.blueprints
        assertTrue("Expected at least 12 built-in blueprints", bps.size >= 12)
        assertEquals((1..bps.size).toList(), bps.map { it.index })
        assertEquals(bps.size, bps.map { it.id }.toSet().size)

        // Verify union of starterUnlockedCardIds + all taughtCardIds == all catalog cards
        val unlocked = ApprenticeBlueprints.starterUnlockedCardIds.toMutableSet()
        val seenCardDefs = HashSet<String>()

        for (bp in bps) {
            assertEquals(bp, ApprenticeBlueprints.byIndex(bp.index))
            val g = DataflowGraph()
            for (c in bp.starterCards) {
                val def = CardCatalog.byId(c.definitionId)
                assertNotNull("Unknown starter card ${c.definitionId} in ${bp.id}", def)
                seenCardDefs.add(c.definitionId)
                g.addCard(def!!, c.instanceId, c.initialParam, c.secondaryParam)
            }
            for (e in bp.starterEdges) {
                val res = g.connect(e.fromId, e.toId, e.toInputSlot)
                assertTrue("Starter edge $e failed in ${bp.id}: $res", res is ConnectionResult.Connected)
            }

            // Initially incomplete before ghost placement
            assertFalse("Blueprint ${bp.index} should not start completed", ApprenticeBlueprints.isBlueprintCompleted(bp, g))

            // Place & snap ghost card
            val ghostDef = CardCatalog.byId(bp.ghost.definitionId)
            assertNotNull("Unknown ghost card ${bp.ghost.definitionId}", ghostDef)
            seenCardDefs.add(bp.ghost.definitionId)
            g.addCard(ghostDef!!, bp.ghost.instanceId)
            for (re in bp.ghost.requiredEdges) {
                val res = g.connect(re.fromId, re.toId, re.toInputSlot)
                assertTrue("Required edge $re failed in ${bp.id}: $res", res is ConnectionResult.Connected)
            }

            assertTrue("Blueprint ${bp.index} (${bp.id}) must be completed after ghost snap", ApprenticeBlueprints.isBlueprintCompleted(bp, g))
            unlocked.add(bp.taughtCardId)
        }

        val allCards = CardCatalog.allDefinitions.map { it.id }.toSet()
        assertEquals("Completing all blueprints must unlock all catalog cards", allCards, unlocked)
        assertEquals("All catalog cards must appear across blueprints", allCards, seenCardDefs)

        // Also verify Blueprint 1 works when player spawns a fresh card with auto-generated ID
        val bp1 = ApprenticeBlueprints.byIndex(1)
        val gAuto = DataflowGraph()
        for (c in bp1.starterCards) {
            gAuto.addCard(CardCatalog.byId(c.definitionId)!!, c.instanceId, c.initialParam)
        }
        val spawned = gAuto.addCard(CardCatalog.byId(bp1.ghost.definitionId)!!)
        assertTrue(gAuto.connect("bp1_dial", spawned.instanceId) is ConnectionResult.Connected)
        assertTrue(ApprenticeBlueprints.isBlueprintCompleted(bp1, gAuto))
    }

    // ---- Gate 6: 8-card Lu Ban Lock signature moment test ----

    @Test
    fun eightCardLuBanLockLiveEvaluationWhileCollapsedAndExactExpansion() {
        val g = DataflowGraph()
        for (c in ApprenticeBlueprints.luBanRoadshowCards) {
            g.addCard(CardCatalog.byId(c.definitionId)!!, c.instanceId, c.initialParam, c.secondaryParam)
        }
        for (e in ApprenticeBlueprints.luBanRoadshowEdges) {
            assertTrue(g.connect(e.fromId, e.toId, e.toInputSlot) is ConnectionResult.Connected)
        }

        val candidates = g.findLuBanCandidateNodes()
        assertEquals("Lu Ban candidates should select the 8 core DAG cards", 8, candidates.size)
        assertFalse("Wall Poster must stay outside the Lu Ban Lock", "lb_poster" in candidates)

        assertTrue(g.collapseToLuBanLock(candidates, name = "八卡鲁班锁"))
        assertNotNull(g.luBanLock)
        assertTrue(g.luBanLock!!.isCollapsed)
        assertEquals(8, g.luBanLock!!.memberNodeIds.size)

        var prevPixels = (g.outputOf("lb_poster") as DataValue.ImageVal).pixels.copyOf()
        for (tick in 1..5) {
            val pulseOrder = g.advanceLiveTime(1.0)
            assertTrue("Pulse order must contain lb_clock", "lb_clock" in pulseOrder)
            assertTrue("Pulse order must contain lb_poster", "lb_poster" in pulseOrder)
            assertTrue("Pulse order must contain lb_chime", "lb_chime" in pulseOrder)
            // Verify topological ordering of marimba pulse trace
            assertTrue(pulseOrder.indexOf("lb_clock") < pulseOrder.indexOf("lb_noise_a"))
            assertTrue(pulseOrder.indexOf("lb_noise_a") < pulseOrder.indexOf("lb_kal_a"))
            assertTrue(pulseOrder.indexOf("lb_kal_a") < pulseOrder.indexOf("lb_blend"))
            assertTrue(pulseOrder.indexOf("lb_blend") < pulseOrder.indexOf("lb_poster"))
            assertTrue(pulseOrder.indexOf("lb_clock") < pulseOrder.indexOf("lb_chime"))

            val nextImg = g.outputOf("lb_poster") as DataValue.ImageVal
            assertFalse(
                "Wall Poster pixels must actively update on tick $tick while Lu Ban Lock is collapsed",
                prevPixels.contentEquals(nextImg.pixels),
            )
            prevPixels = nextImg.pixels.copyOf()
        }

        // Expand Lu Ban Lock and assert exact node & edge restoration
        val nodeIdsBefore = g.nodes.keys.toSet()
        val edgesBefore = g.edges.toSet()
        val restored = g.expandLuBanLock()
        assertNull(g.luBanLock)
        assertEquals(candidates, restored)
        assertEquals(nodeIdsBefore, g.nodes.keys.toSet())
        assertEquals(edgesBefore, g.edges.toSet())
    }

    // ---- Gate 7: 10,000 random DAG operations stress test (0 exceptions, 0 cycles) ----

    @Test
    fun tenThousandRandomDagsStressTest() {
        val rng = Random(20260420L)
        val defs = CardCatalog.allDefinitions
        val g = DataflowGraph()

        var totalOps = 0
        var totalConnections = 0
        var totalCyclesBlocked = 0
        var totalTypeMismatches = 0

        for (step in 1..10_000) {
            totalOps++
            // Periodically start a fresh random graph to test diverse topologies
            if (step % 250 == 1 || g.nodes.isEmpty()) {
                g.clear()
                val initialCount = rng.nextInt(4, 14)
                repeat(initialCount) {
                    val def = defs[rng.nextInt(defs.size)]
                    g.addCard(def)
                }
            }

            val ids = g.nodes.keys.toList()
            when (rng.nextInt(100)) {
                in 0..14 -> {
                    if (ids.size < 24) {
                        val def = defs[rng.nextInt(defs.size)]
                        g.addCard(def, secondaryParam = if (def.id == CardCatalog.SRC_TIMER) 1.0 else 0.0)
                    } else {
                        g.removeCard(ids[rng.nextInt(ids.size)])
                    }
                }
                in 15..54 -> {
                    if (ids.size >= 2) {
                        val u = ids[rng.nextInt(ids.size)]
                        val v = ids[rng.nextInt(ids.size)]
                        val slot = rng.nextInt(-1, 2)
                        when (g.connect(u, v, slot)) {
                            is ConnectionResult.Connected -> totalConnections++
                            is ConnectionResult.CycleDetected -> totalCyclesBlocked++
                            is ConnectionResult.TypeMismatch -> totalTypeMismatches++
                            else -> {}
                        }
                    }
                }
                in 55..66 -> {
                    val id = ids[rng.nextInt(ids.size)]
                    g.cycleParam(id)
                }
                in 67..74 -> {
                    val tableIds = ids.filter { g.nodes[it]?.definition?.id == CardCatalog.SRC_TABLE }
                    if (tableIds.isNotEmpty()) {
                        val tid = tableIds[rng.nextInt(tableIds.size)]
                        g.updateTableRowAmount(tid, rng.nextInt(0, 5), rng.nextDouble(-30.0, 60.0))
                    } else {
                        g.advanceLiveTime(rng.nextDouble(0.5, 3.0))
                    }
                }
                in 75..82 -> {
                    g.advanceLiveTime(rng.nextDouble(0.25, 2.0))
                }
                in 83..89 -> {
                    val id = ids[rng.nextInt(ids.size)]
                    g.detachCard(id)
                }
                in 90..94 -> {
                    if (g.luBanLock == null) {
                        val cand = g.findLuBanCandidateNodes()
                        if (cand.size >= 2) {
                            g.collapseToLuBanLock(cand)
                        }
                    } else {
                        g.expandLuBanLock()
                    }
                }
                else -> {
                    if (ids.size > 4) {
                        g.removeCard(ids[rng.nextInt(ids.size)])
                    }
                }
            }

            // Every 25 steps assert full DAG invariants: 0 cycles, all edges strictly type-legal, bounded size
            if (step % 25 == 0) {
                assertTrue("Node count bounded <= 24", g.nodes.size <= 24)
                assertTrue("Edge count bounded <= 48", g.edges.size <= 48)
                assertDagIsAcyclicAndTypeLegal(g)
            }
        }

        assertDagIsAcyclicAndTypeLegal(g)
        assertEquals(10_000, totalOps)
        assertTrue("Expected significant random connections, got $totalConnections", totalConnections > 500)
        assertTrue("Expected type mismatches caught, got $totalTypeMismatches", totalTypeMismatches > 500)
        println(
            "[Stress10k] ops=$totalOps connected=$totalConnections " +
                "typeMismatches=$totalTypeMismatches cyclesBlocked=$totalCyclesBlocked",
        )
    }

    // ---- Gate 8: Realistic 24-card branching+merging DAG benchmark <= 2.0 ms ----

    @Test
    fun benchmark24CardsUnder2Ms() {
        val g = build24CardShowcaseDag()
        assertEquals(24, g.nodes.size)
        assertDagIsAcyclicAndTypeLegal(g)

        // Verify all 4 sinks have valid live outputs
        assertTrue(g.outputOf("b_poster1") is DataValue.ImageVal)
        assertTrue(g.outputOf("b_poster2") is DataValue.ImageVal)
        assertTrue(g.outputOf("b_gauge") is DataValue.NumberVal)
        assertTrue(g.outputOf("b_receipt") is DataValue.Table)
        assertTrue(g.outputOf("b_chime") is DataValue.NumberVal)

        // Warmup JVM JIT
        repeat(200) { i ->
            g.advanceLiveTime(0.5)
            g.evaluateIncremental(null)
            if (i % 10 == 0) g.updateTableRowAmount("b_tbl1", 0, 1.0)
        }

        // Measure 100 full 24-card evaluations
        val fullSamples = DoubleArray(100) {
            g.evaluateIncremental(null)
        }
        val fullMean = fullSamples.average()
        val fullSorted = fullSamples.sortedArray()
        val fullP95 = fullSorted[94]
        val fullMax = fullSorted[99]

        // Measure 100 incremental evaluations (clock tick + table edit alternating)
        val incSamples = DoubleArray(100) { i ->
            if (i % 2 == 0) {
                g.advanceLiveTime(1.0)
                g.lastEvalDurationMs
            } else {
                g.updateTableRowAmount("b_tbl1", i % 5, if (i % 4 == 1) 5.0 else -5.0)
            }
        }
        val incMean = incSamples.average()
        val incSorted = incSamples.sortedArray()
        val incP95 = incSorted[94]

        println(
            "[Bench24Cards] fullMean=${fmt3(fullMean)}ms fullP95=${fmt3(fullP95)}ms fullMax=${fmt3(fullMax)}ms | " +
                "incMean=${fmt3(incMean)}ms incP95=${fmt3(incP95)}ms",
        )

        assertTrue("24-card full mean ${fmt3(fullMean)}ms must be <= 2.0ms", fullMean <= 2.0)
        assertTrue("24-card full p95 ${fmt3(fullP95)}ms must be <= 2.0ms", fullP95 <= 2.0)
        assertTrue("24-card incremental mean ${fmt3(incMean)}ms must be <= 2.0ms", incMean <= 2.0)
        assertTrue("24-card incremental p95 ${fmt3(incP95)}ms must be <= 2.0ms", incP95 <= 2.0)
    }

    // ---- Gate 9: 50/50 randomized kill-&-relaunch persistence SHA-256 hash test ----

    @Test
    fun fiftyRoundTripKillAndRelaunchPersistenceHashTest() {
        val rng = Random(990817L)
        val defs = CardCatalog.allDefinitions
        var matches = 0

        for (roundIdx in 1..50) {
            val g1 = DataflowGraph()
            val cardPoses = LinkedHashMap<String, SavedCardPose>()

            // Seed a rich mix of sources, editable tables, 2-input merges, and sinks
            val nodeCount = rng.nextInt(8, 16)
            for (i in 0 until nodeCount) {
                val def = defs[rng.nextInt(defs.size)]
                val id = "r${roundIdx}_n$i"
                val initParam = def.defaultParam?.let { p ->
                    val steps = ((p.max - p.min) / p.step).toInt().coerceAtLeast(1)
                    p.min + rng.nextInt(0, steps + 1) * p.step
                }
                val sec = if (def.id == CardCatalog.SRC_TIMER) (if (rng.nextBoolean()) 1.0 else 0.0) else 0.0
                val clk = if (def.id == CardCatalog.SRC_CLOCK || def.id == CardCatalog.SRC_TIMER) {
                    round(rng.nextDouble(0.0, 500.0) * 100.0) / 100.0
                } else {
                    0.0
                }
                g1.addCard(def, id, initParam, sec, clockSeconds = clk)

                if (def.id == CardCatalog.SRC_TABLE) {
                    g1.updateTableRowAmount(id, rng.nextInt(0, 5), rng.nextInt(-20, 80).toDouble())
                    // Also inject special escaped characters on iteration 1
                    if (roundIdx == 1) {
                        g1.setEditableRows(
                            id,
                            listOf(
                                EditableTableRow("咖啡\"拿铁\"\\冰", "餐饮", 42.5),
                                EditableTableRow("花梨木\t榫卯", "木材", 188.0),
                            ),
                        )
                    }
                }

                cardPoses[id] = SavedCardPose(
                    x = (rng.nextInt(-800, 800) / 1000f),
                    y = (rng.nextInt(-400, 400) / 1000f),
                    layer = rng.nextInt(0, 3),
                    rollDeg = (rng.nextInt(-150, 150) / 10f),
                )
            }

            // Wire random legal edges including 2-input merges
            val ids = g1.nodes.keys.toList()
            repeat(nodeCount * 4) {
                val u = ids[rng.nextInt(ids.size)]
                val v = ids[rng.nextInt(ids.size)]
                g1.connect(u, v, rng.nextInt(-1, 2))
            }

            // Toggle Lu Ban Lock collapsed on half of the rounds
            if (roundIdx % 2 == 0) {
                val cand = g1.findLuBanCandidateNodes()
                if (cand.size >= 2) {
                    g1.collapseToLuBanLock(cand, name = "鲁班锁#$roundIdx", shelfX = -0.58f, shelfY = -0.10f)
                }
            }

            // Populate all 4 room widgets
            val widgetPoses = linkedMapOf(
                "wall_poster" to SavedWidgetPose("wall_poster", 0.0f, 1.85f, -2.10f, 0f, 1.25f, rng.nextBoolean()),
                "desk_gauge" to SavedWidgetPose("desk_gauge", -0.72f, 1.22f, -0.95f, -18f, 0.90f, rng.nextBoolean()),
                "receipt_printer" to SavedWidgetPose("receipt_printer", 0.68f, 1.18f, -0.92f, -15f, 1.0f, rng.nextBoolean()),
                "chime_bar" to SavedWidgetPose("chime_bar", 0.0f, 1.10f, -0.88f, -25f, 0.85f, rng.nextBoolean()),
            )

            val bpCount = ApprenticeBlueprints.blueprints.size
            val completedBps = (1..rng.nextInt(1, bpCount + 1)).filter { rng.nextBoolean() }.toSet()
            val unlocked = ApprenticeBlueprints.starterUnlockedCardIds.toMutableSet()
            for (bpIdx in completedBps) {
                unlocked.add(ApprenticeBlueprints.byIndex(bpIdx).taughtCardId)
            }

            val captured1 = SunMaoStateCodec.captureFromGraph(
                graph = g1,
                cardPoses = cardPoses,
                widgetPoses = widgetPoses,
                activeBlueprintIndex = rng.nextInt(1, bpCount + 1),
                completedBlueprints = completedBps,
                unlockedCardIds = unlocked,
                unlockAllMode = rng.nextBoolean(),
            )
            val hashBefore = SunMaoStateCodec.computeFullStateHash(captured1, g1)

            // Simulate kill & relaunch
            val json = SunMaoStateCodec.encode(captured1)
            val decoded = SunMaoStateCodec.decode(json)
            assertNotNull("Round $roundIdx decode returned null", decoded)

            val g2 = DataflowGraph()
            SunMaoStateCodec.restoreIntoGraph(decoded!!, g2)
            val captured2 = SunMaoStateCodec.captureFromGraph(
                graph = g2,
                cardPoses = decoded.cardPoses,
                widgetPoses = decoded.widgetPoses,
                activeBlueprintIndex = decoded.activeBlueprintIndex,
                completedBlueprints = decoded.completedBlueprints,
                unlockedCardIds = decoded.unlockedCardIds,
                unlockAllMode = decoded.unlockAllMode,
            )
            val hashAfter = SunMaoStateCodec.computeFullStateHash(captured2, g2)

            assertEquals("Round $roundIdx full state hash mismatch", hashBefore, hashAfter)
            assertEquals("Round $roundIdx graph state hash mismatch", g1.computeStateHash(), g2.computeStateHash())

            // Verify every single node's live evaluated output matches identically
            for (id in g1.nodes.keys) {
                assertEquals("Round $roundIdx live output mismatch on $id", g1.outputOf(id), g2.outputOf(id))
            }
            matches++
        }
        assertEquals(50, matches)

        // Corrupt / truncated / malformed JSON must gracefully return null without throwing
        val corruptSamples = listOf(
            "",
            "   ",
            "{",
            "[]",
            "null",
            "{\"version\": 2, \"nodes\": [",
            "{\"version\": \"bad\"}",
            "{\"version\": 2, \"completedBlueprints\": [], \"unlockedCardIds\": [], \"nodes\": [], \"edges\": [{\"fromId\":\"a\",\"toId\":\"b\",\"portType\":\"UNKNOWN\"}], \"cardPoses\": {}, \"widgetPoses\": {}}",
            "{\"version\": 2} trailing garbage",
            "{".repeat(100) + "}".repeat(100),
        )
        for (bad in corruptSamples) {
            assertNull("Corrupt JSON must decode to null: $bad", SunMaoStateCodec.decode(bad))
        }

        // Verify a real mutation actually changes the hash
        val ga = DataflowGraph()
        ga.addCard(CardCatalog.byId(CardCatalog.SRC_DIAL)!!, "d", 45.0)
        val h1 = ga.computeStateHash()
        ga.setParam("d", 50.0)
        val h2 = ga.computeStateHash()
        assertNotEquals(h1, h2)
    }

    // ---- Helpers ----

    private fun build24CardShowcaseDag(): DataflowGraph {
        val g = DataflowGraph()
        // Visual branch (11 cards): clock -> noise1 -> kal1 -> blend1(0), dial1 -> scale1 -> noise2 -> kal2 -> blend1(1), blend1 -> poster1, plus timer -> noise3 -> blend2(1) + blend1 -> blend2(0) -> poster2
        g.addCard(CardCatalog.byId(CardCatalog.SRC_CLOCK)!!, "b_clk", initialParam = 0.0, clockSeconds = 12.0)
        g.addCard(CardCatalog.byId(CardCatalog.XF_NOISE)!!, "b_noise1", initialParam = 0.0)
        g.addCard(CardCatalog.byId(CardCatalog.XF_KALEIDO)!!, "b_kal1", initialParam = 0.0)
        g.addCard(CardCatalog.byId(CardCatalog.SRC_DIAL)!!, "b_dial1", initialParam = 55.0)
        g.addCard(CardCatalog.byId(CardCatalog.XF_SCALE)!!, "b_scale1", initialParam = 1.5)
        g.addCard(CardCatalog.byId(CardCatalog.XF_NOISE)!!, "b_noise2", initialParam = 1.0)
        g.addCard(CardCatalog.byId(CardCatalog.XF_KALEIDO)!!, "b_kal2", initialParam = 1.0)
        g.addCard(CardCatalog.byId(CardCatalog.XF_BLEND)!!, "b_blend1", initialParam = 0.0)
        g.addCard(CardCatalog.byId(CardCatalog.SINK_POSTER)!!, "b_poster1")
        g.addCard(CardCatalog.byId(CardCatalog.SRC_TIMER)!!, "b_timer", initialParam = 120.0, secondaryParam = 1.0)
        g.addCard(CardCatalog.byId(CardCatalog.XF_NOISE)!!, "b_noise3", initialParam = 2.0)
        g.addCard(CardCatalog.byId(CardCatalog.XF_BLEND)!!, "b_blend2", initialParam = 2.0)
        g.addCard(CardCatalog.byId(CardCatalog.SINK_POSTER)!!, "b_poster2")

        // Table + Number branch (11 cards -> total 24 cards)
        g.addCard(CardCatalog.byId(CardCatalog.SRC_TABLE)!!, "b_tbl1", initialParam = 0.0)
        g.addCard(CardCatalog.byId(CardCatalog.SRC_TABLE)!!, "b_tbl2", initialParam = 1.0)
        g.addCard(CardCatalog.byId(CardCatalog.XF_FILTER)!!, "b_flt1", initialParam = 50.0)
        g.addCard(CardCatalog.byId(CardCatalog.XF_SORT)!!, "b_sort1", initialParam = 0.0)
        g.addCard(CardCatalog.byId(CardCatalog.XF_JOIN)!!, "b_join", initialParam = 1.0)
        g.addCard(CardCatalog.byId(CardCatalog.SINK_RECEIPT)!!, "b_receipt")
        g.addCard(CardCatalog.byId(CardCatalog.XF_SUM)!!, "b_sum1")
        g.addCard(CardCatalog.byId(CardCatalog.XF_SUM)!!, "b_sum2")
        g.addCard(CardCatalog.byId(CardCatalog.XF_FX)!!, "b_fx", initialParam = 0.0)
        g.addCard(CardCatalog.byId(CardCatalog.XF_COMPARE)!!, "b_cmp", initialParam = 0.0)
        g.addCard(CardCatalog.byId(CardCatalog.SINK_GAUGE)!!, "b_gauge")
        // Wait: count = 13 + 11 = 24? Let's swap b_poster2 for b_chime so all 4 sinks are present & exact 24!
        g.removeCard("b_sum2")
        g.addCard(CardCatalog.byId(CardCatalog.SINK_CHIME)!!, "b_chime")

        // Wire visual DAG
        g.connect("b_clk", "b_noise1")
        g.connect("b_noise1", "b_kal1")
        g.connect("b_dial1", "b_scale1")
        g.connect("b_scale1", "b_noise2")
        g.connect("b_noise2", "b_kal2")
        g.connect("b_kal1", "b_blend1", 0)
        g.connect("b_kal2", "b_blend1", 1)
        g.connect("b_blend1", "b_poster1")
        g.connect("b_timer", "b_noise3")
        g.connect("b_blend1", "b_blend2", 0)
        g.connect("b_noise3", "b_blend2", 1)
        g.connect("b_blend2", "b_poster2")

        // Wire table + number DAG
        g.connect("b_tbl1", "b_flt1")
        g.connect("b_flt1", "b_sort1")
        g.connect("b_sort1", "b_join", 0)
        g.connect("b_tbl2", "b_join", 1)
        g.connect("b_join", "b_receipt")
        g.connect("b_join", "b_sum1")
        g.connect("b_sum1", "b_fx")
        g.connect("b_fx", "b_cmp", 0)
        g.connect("b_scale1", "b_cmp", 1)
        g.connect("b_cmp", "b_gauge")
        g.connect("b_clk", "b_chime")

        return g
    }

    private fun assertDagIsAcyclicAndTypeLegal(g: DataflowGraph) {
        val nodes = g.nodes
        val edges = g.edges
        val inDeg = HashMap<String, Int>()
        val adj = HashMap<String, MutableList<String>>()
        for (id in nodes.keys) {
            inDeg[id] = 0
            adj[id] = ArrayList()
        }
        val occupiedSlots = HashSet<Pair<String, Int>>()
        for (e in edges) {
            val from = nodes[e.fromId]
            val to = nodes[e.toId]
            assertNotNull("Edge references missing source ${e.fromId}", from)
            assertNotNull("Edge references missing target ${e.toId}", to)
            assertTrue(
                "Duplicate incoming edge on slot (${e.toId}, ${e.toInputSlot})",
                occupiedSlots.add(e.toId to e.toInputSlot),
            )
            assertTrue(
                "Illegal edge ${from!!.definition.id} -> ${to!!.definition.id} slot ${e.toInputSlot}",
                CardCatalog.isConnectionLegal(from.definition.id, to.definition.id, e.toInputSlot),
            )
            inDeg[e.toId] = (inDeg[e.toId] ?: 0) + 1
            adj[e.fromId]!!.add(e.toId)
        }

        val q = ArrayDeque<String>()
        for ((id, d) in inDeg) {
            if (d == 0) q.addLast(id)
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
        assertEquals("Graph contains a cycle! visited=$visited total=${nodes.size}", nodes.size, visited)
    }

    private fun fmt3(v: Double): String {
        val scaled = round(v * 1000.0).toLong()
        val sign = if (scaled < 0L) "-" else ""
        val a = abs(scaled)
        return "$sign${a / 1000L}.${(a % 1000L).toString().padStart(3, '0')}"
    }
}
