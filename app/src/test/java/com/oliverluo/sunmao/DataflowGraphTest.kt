package com.oliverluo.sunmao

import com.oliverluo.sunmao.graph.CardCatalog
import com.oliverluo.sunmao.graph.CardParam
import com.oliverluo.sunmao.graph.CardRole
import com.oliverluo.sunmao.graph.ConnectionResult
import com.oliverluo.sunmao.graph.DataValue
import com.oliverluo.sunmao.graph.DataflowGraph
import com.oliverluo.sunmao.graph.FoldResult
import com.oliverluo.sunmao.graph.PortType
import com.oliverluo.sunmao.graph.RecipePreset
import com.oliverluo.sunmao.graph.UnfoldResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class DataflowGraphTest {

    // =========================================================================
    // Helper: load a RecipePreset into a DataflowGraph
    // =========================================================================
    private fun loadRecipeIntoGraph(graph: DataflowGraph, preset: RecipePreset) {
        graph.clear()
        for (p in preset.cards) {
            val def = requireNotNull(CardCatalog.byId(p.definitionId)) {
                "Missing catalog definition ${p.definitionId}"
            }
            graph.addCard(def, instanceId = p.instanceId, initialParam = p.initialParam)
        }
        for ((fromId, toId) in preset.initialEdges) {
            val res = graph.connect(fromId, toId)
            assertTrue("Expected initial edge $fromId->$toId to connect, got $res", res is ConnectionResult.Connected)
        }
        graph.evaluate()
    }

    private fun hasCycleIndependent(graph: DataflowGraph): Boolean {
        val nodeIds = graph.nodes.keys
        val inDeg = nodeIds.associateWith { 0 }.toMutableMap()
        val adj = nodeIds.associateWith { mutableListOf<String>() }
        for (e in graph.edges) {
            adj[e.fromId]?.add(e.toId)
            inDeg[e.toId] = (inDeg[e.toId] ?: 0) + 1
        }
        val queue = ArrayDeque<String>()
        for ((id, d) in inDeg) {
            if (d == 0) queue.addLast(id)
        }
        var visited = 0
        while (queue.isNotEmpty()) {
            val cur = queue.removeFirst()
            visited++
            for (nxt in adj[cur].orEmpty()) {
                val rem = (inDeg[nxt] ?: 1) - 1
                inDeg[nxt] = rem
                if (rem == 0) queue.addLast(nxt)
            }
        }
        return visited != nodeIds.size
    }

    // =========================================================================
    // Group 1: PortTypes, CardParam & VisualVal
    // =========================================================================

    @Test
    fun portTypeCompatibilityMatrix() {
        val concrete = listOf(PortType.TABLE, PortType.NUMBER, PortType.TEXT, PortType.VISUAL)
        for (a in concrete) {
            assertFalse("$a must reject null target", a.isCompatibleWith(null))
            assertTrue("$a must match ANY", a.isCompatibleWith(PortType.ANY))
            assertTrue("ANY must match $a", PortType.ANY.isCompatibleWith(a))
            for (b in concrete) {
                assertEquals("$a -> $b", a == b, a.isCompatibleWith(b))
            }
        }
        assertFalse("ANY must reject null target", PortType.ANY.isCompatibleWith(null))
        assertTrue("ANY must match ANY", PortType.ANY.isCompatibleWith(PortType.ANY))
    }

    @Test
    fun portTypeMetadataAndColors() {
        assertEquals("表格", PortType.TABLE.labelZh)
        assertEquals(0xFFFFC53DL, PortType.TABLE.colorHex)
        assertEquals("数值", PortType.NUMBER.labelZh)
        assertEquals(0xFF38BDF8L, PortType.NUMBER.colorHex)
        assertEquals("文本", PortType.TEXT.labelZh)
        assertEquals(0xFF10B981L, PortType.TEXT.colorHex)
        assertEquals("视觉", PortType.VISUAL.labelZh)
        assertEquals(0xFFA070FFL, PortType.VISUAL.colorHex)
        assertEquals("通用", PortType.ANY.labelZh)
        assertEquals(0xFFE2E8F0L, PortType.ANY.colorHex)
    }

    @Test
    fun visualValEqualityAndHashCode() {
        val v1 = DataValue.VisualVal(2, 2, intArrayOf(1, 2, 3, 4), paletteName = "玉石", symmetryFolds = 8)
        val v2 = DataValue.VisualVal(2, 2, intArrayOf(1, 2, 3, 4), paletteName = "玉石", symmetryFolds = 8)
        val vDiffPx = DataValue.VisualVal(2, 2, intArrayOf(1, 2, 3, 9), paletteName = "玉石", symmetryFolds = 8)
        val vDiffPal = DataValue.VisualVal(2, 2, intArrayOf(1, 2, 3, 4), paletteName = "落日", symmetryFolds = 8)
        val vDiffSym = DataValue.VisualVal(2, 2, intArrayOf(1, 2, 3, 4), paletteName = "玉石", symmetryFolds = 4)

        assertEquals(v1, v2)
        assertEquals(v1.hashCode(), v2.hashCode())
        assertNotEquals(v1, vDiffPx)
        assertNotEquals(v1, vDiffPal)
        assertNotEquals(v1, vDiffSym)
    }

    @Test
    fun cardParamFormatDisplayAndCycling() {
        val optionParam = CardParam("trip", "行程", 0.0, 0.0, 2.0, 1.0, listOf("京都3日", "东京5日", "大阪4日"))
        assertEquals("京都3日", optionParam.formatDisplay(0.0))
        assertEquals("东京5日", optionParam.formatDisplay(1.0))
        assertEquals("大阪4日", optionParam.formatDisplay(2.0))
        assertEquals(1.0, optionParam.nextCycledValue(0.0), 1e-6)
        assertEquals(2.0, optionParam.nextCycledValue(1.0), 1e-6)
        assertEquals(0.0, optionParam.nextCycledValue(2.0), 1e-6)

        val intParam = CardParam("threshold", "阈值", 50.0, 0.0, 200.0, 25.0)
        assertEquals("50", intParam.formatDisplay(50.0))
        assertEquals(75.0, intParam.nextCycledValue(50.0), 1e-6)
        assertEquals(0.0, intParam.nextCycledValue(200.0), 1e-6)

        val decParam = CardParam("factor", "折扣", 0.5, 0.5, 0.9, 0.1)
        var cur = decParam.value
        val visited = mutableListOf<String>()
        repeat(6) {
            visited.add(decParam.formatDisplay(cur))
            cur = decParam.nextCycledValue(cur)
        }
        assertEquals(listOf("0.5", "0.6", "0.7", "0.8", "0.9", "0.5"), visited)
    }

    @Test
    fun catalogContainsAll19CardsAnd3Recipes() {
        assertEquals(19, CardCatalog.allDefinitions.size)
        assertEquals(19, CardCatalog.allDefinitions.map { it.id }.toSet().size)
        for (def in CardCatalog.allDefinitions) {
            assertEquals(def, CardCatalog.byId(def.id))
            assertTrue("Title must be non-empty: ${def.id}", def.title.isNotBlank())
        }
        assertEquals(3, CardCatalog.recipes.size)
        for (r in CardCatalog.recipes) {
            assertEquals(r, CardCatalog.recipeById(r.id))
            for (c in r.cards) {
                assertNotNull("Recipe ${r.id} missing def ${c.definitionId}", CardCatalog.byId(c.definitionId))
            }
        }
        // Fallback for unknown recipe id returns first recipe (default launch: Recipe 3 Poster Studio)
        assertEquals(CardCatalog.RECIPE_POSTER, CardCatalog.recipeById("unknown_id").id)
    }

    // =========================================================================
    // Group 2: All 19 Catalog Cards Execution
    // =========================================================================

    @Test
    fun allSourceCardsProduceExpectedTypedOutputs() {
        val receipt = CardCatalog.byId(CardCatalog.SRC_RECEIPT)!!.evaluator(DataValue.Empty, 0.0)
        assertTrue(receipt is DataValue.Table)
        assertEquals(6, (receipt as DataValue.Table).rows.size)

        val itinerary = CardCatalog.byId(CardCatalog.SRC_ITINERARY)!!.evaluator(DataValue.Empty, 0.0)
        assertTrue(itinerary is DataValue.Table)
        assertEquals(6, (itinerary as DataValue.Table).rows.size)

        val noise1 = CardCatalog.byId(CardCatalog.SRC_NOISE)!!.evaluator(DataValue.Empty, 1.0)
        val noise2 = CardCatalog.byId(CardCatalog.SRC_NOISE)!!.evaluator(DataValue.Empty, 2.0)
        assertTrue(noise1 is DataValue.VisualVal)
        assertEquals(64, (noise1 as DataValue.VisualVal).width)
        assertEquals(64, noise1.height)
        assertEquals(4096, noise1.pixels.size)
        assertNotEquals(noise1, noise2)

        val num = CardCatalog.byId(CardCatalog.SRC_NUMBER)!!.evaluator(DataValue.Empty, 250.0)
        assertEquals(DataValue.NumberVal(250.0, "¥", "数值"), num)
    }

    @Test
    fun tableTransformsFilterGroupSortSumSummary() {
        val receipt = CardCatalog.byId(CardCatalog.SRC_RECEIPT)!!.evaluator(DataValue.Empty, 0.0) as DataValue.Table

        val filtered = CardCatalog.byId(CardCatalog.XF_FILTER_GT50)!!.evaluator(receipt, 50.0) as DataValue.Table
        assertEquals(4, filtered.rows.size)

        val grouped = CardCatalog.byId(CardCatalog.XF_GROUP_CAT)!!.evaluator(receipt, 0.0) as DataValue.Table
        assertEquals(listOf("分类", "金额"), grouped.columns)
        assertEquals("数码", grouped.rows.first()["分类"])
        assertEquals("249", grouped.rows.first()["金额"])

        val sortedAsc = CardCatalog.byId(CardCatalog.XF_SORT)!!.evaluator(receipt, 1.0) as DataValue.Table
        assertEquals("矿泉水", sortedAsc.rows.first()["项目"])
        val sortedDesc = CardCatalog.byId(CardCatalog.XF_SORT)!!.evaluator(receipt, 0.0) as DataValue.Table
        assertEquals("蓝牙耳机", sortedDesc.rows.first()["项目"])

        val summed = CardCatalog.byId(CardCatalog.XF_SUM)!!.evaluator(receipt, 0.0) as DataValue.NumberVal
        assertEquals(493.0, summed.value, 1e-6)
        assertEquals("¥", summed.unit)

        val summary = CardCatalog.byId(CardCatalog.XF_TEXT_SUMMARY)!!.evaluator(receipt, 0.0) as DataValue.TextVal
        assertTrue(summary.headline.contains("蓝牙耳机"))
        assertTrue(summary.headline.contains("249"))
        assertTrue(summary.text.contains("共6笔"))
        assertTrue(summary.text.contains("493"))

        val emptySummary = CardCatalog.byId(CardCatalog.XF_TEXT_SUMMARY)!!.evaluator(
            receipt.copy(rows = emptyList()),
            0.0,
        ) as DataValue.TextVal
        assertEquals("暂无记录", emptySummary.headline)
    }

    @Test
    fun numberTransformsFxRateAndDiscount() {
        val usd = DataValue.NumberVal(100.0, "$", "合计")
        val cny = CardCatalog.byId(CardCatalog.XF_FX_RATE)!!.evaluator(usd, 7.2) as DataValue.NumberVal
        assertEquals(720.0, cny.value, 1e-6)
        assertEquals("¥", cny.unit)

        val disc = CardCatalog.byId(CardCatalog.XF_DISCOUNT)!!.evaluator(cny, 0.8) as DataValue.NumberVal
        assertEquals(576.0, disc.value, 1e-6)
        assertEquals("¥", disc.unit)
    }

    @Test
    fun visualTransformsKaleidoscopePaletteRipple() {
        val base = CardCatalog.byId(CardCatalog.SRC_NOISE)!!.evaluator(DataValue.Empty, 1.0) as DataValue.VisualVal

        val kal4 = CardCatalog.byId(CardCatalog.XF_KALEIDOSCOPE)!!.evaluator(base, 0.0) as DataValue.VisualVal
        val kal6 = CardCatalog.byId(CardCatalog.XF_KALEIDOSCOPE)!!.evaluator(base, 1.0) as DataValue.VisualVal
        val kal8 = CardCatalog.byId(CardCatalog.XF_KALEIDOSCOPE)!!.evaluator(base, 2.0) as DataValue.VisualVal
        assertEquals(4, kal4.symmetryFolds)
        assertEquals(6, kal6.symmetryFolds)
        assertEquals(8, kal8.symmetryFolds)
        assertNotEquals(kal4, kal8)

        val pal0 = CardCatalog.byId(CardCatalog.XF_PALETTE)!!.evaluator(kal8, 0.0) as DataValue.VisualVal
        val pal1 = CardCatalog.byId(CardCatalog.XF_PALETTE)!!.evaluator(kal8, 1.0) as DataValue.VisualVal
        val pal2 = CardCatalog.byId(CardCatalog.XF_PALETTE)!!.evaluator(kal8, 2.0) as DataValue.VisualVal
        val pal3 = CardCatalog.byId(CardCatalog.XF_PALETTE)!!.evaluator(kal8, 3.0) as DataValue.VisualVal
        assertEquals("玉石", pal0.paletteName)
        assertEquals("落日", pal1.paletteName)
        assertEquals("青墨", pal2.paletteName)
        assertEquals("暮紫", pal3.paletteName)
        assertEquals(8, pal0.symmetryFolds)
        assertNotEquals(pal0, pal1)
        assertNotEquals(pal1, pal2)
        assertNotEquals(pal2, pal3)

        val rip1 = CardCatalog.byId(CardCatalog.XF_RIPPLE)!!.evaluator(pal0, 1.0) as DataValue.VisualVal
        val rip5 = CardCatalog.byId(CardCatalog.XF_RIPPLE)!!.evaluator(pal0, 5.0) as DataValue.VisualVal
        assertNotEquals(pal0, rip1)
        assertNotEquals(rip1, rip5)
        assertEquals("玉石", rip5.paletteName)
    }

    @Test
    fun allFiveSinkCardsPassThroughTypedData() {
        val table = CardCatalog.byId(CardCatalog.SRC_RECEIPT)!!.evaluator(DataValue.Empty, 0.0) as DataValue.Table
        val num = DataValue.NumberVal(7920.0, "¥", "折合")
        val vis = DataValue.VisualVal(2, 2, intArrayOf(11, 22, 33, 44), paletteName = "落日", symmetryFolds = 6)
        val txt = DataValue.TextVal("共6笔 · 合计¥493", "蓝牙耳机 ¥249")

        assertEquals(table, CardCatalog.byId(CardCatalog.SINK_BAR_CHART)!!.evaluator(table, 0.0))
        assertEquals(table, CardCatalog.byId(CardCatalog.SINK_BUDGET_TABLE)!!.evaluator(table, 0.0))
        assertEquals(num, CardCatalog.byId(CardCatalog.SINK_KPI)!!.evaluator(num, 0.0))
        val posterOut = CardCatalog.byId(CardCatalog.SINK_POSTER)!!.evaluator(vis, 0.0) as DataValue.VisualVal
        assertEquals(vis, posterOut)
        assertEquals("落日", posterOut.paletteName)
        assertEquals(6, posterOut.symmetryFolds)
        assertEquals(txt, CardCatalog.byId(CardCatalog.SINK_NOTE)!!.evaluator(txt, 0.0))
    }

    @Test
    fun transformsAndSinksReturnStaleOnMismatchedRawEvaluatorInput() {
        for (def in CardCatalog.allDefinitions) {
            if (def.role == CardRole.TRANSFORM || def.role == CardRole.SINK) {
                assertEquals(
                    "Card ${def.id} should return Stale on Empty input",
                    DataValue.Stale,
                    def.evaluator(DataValue.Empty, def.defaultParam?.value ?: 0.0),
                )
            }
        }
    }

    // =========================================================================
    // Group 3: Three Recipes End-to-End
    // =========================================================================

    @Test
    fun recipe1ReceiptEndToEndDefaultAndBarChartSink() {
        val graph = DataflowGraph()
        loadRecipeIntoGraph(graph, CardCatalog.recipeById(CardCatalog.RECIPE_RECEIPT))

        val sumOut = graph.outputOf("r1_sum") as DataValue.NumberVal
        assertEquals(443.0, sumOut.value, 1e-6)
        assertEquals("¥", sumOut.unit)

        // Bench cards not yet connected start Empty
        assertEquals(DataValue.Empty, graph.outputOf("r1_bar"))
        assertEquals(DataValue.Empty, graph.outputOf("r1_vis"))

        // Connect r1_flt -> r1_bar
        val conn = graph.connect("r1_flt", "r1_bar")
        assertTrue(conn is ConnectionResult.Connected)
        val barTable = graph.outputOf("r1_bar") as DataValue.Table
        assertEquals(4, barTable.rows.size)
        assertEquals(listOf("牛肉面", "有机草莓", "蓝牙耳机", "抹茶蛋糕"), barTable.rows.map { it["项目"] })
    }

    @Test
    fun recipe1UpstreamBatchTweakPropagatesDownstream() {
        val graph = DataflowGraph()
        loadRecipeIntoGraph(graph, CardCatalog.recipeById(CardCatalog.RECIPE_RECEIPT))

        assertEquals(443.0, (graph.outputOf("r1_sum") as DataValue.NumberVal).value, 1e-6)

        graph.cycleParam("r1_src") // 聚餐小票: 198+168+56+88 = 510
        assertEquals(510.0, (graph.outputOf("r1_sum") as DataValue.NumberVal).value, 1e-6)

        graph.cycleParam("r1_src") // 超市小票: 128+159+65+76 = 428
        assertEquals(428.0, (graph.outputOf("r1_sum") as DataValue.NumberVal).value, 1e-6)

        graph.cycleParam("r1_src") // wraps back to 今日小票: 443
        assertEquals(443.0, (graph.outputOf("r1_sum") as DataValue.NumberVal).value, 1e-6)
    }

    @Test
    fun recipe1FilterThresholdTweakPropagatesDownstream() {
        val graph = DataflowGraph()
        loadRecipeIntoGraph(graph, CardCatalog.recipeById(CardCatalog.RECIPE_RECEIPT))

        graph.setParam("r1_flt", 0.0)
        assertEquals(493.0, (graph.outputOf("r1_sum") as DataValue.NumberVal).value, 1e-6)

        graph.setParam("r1_flt", 100.0)
        assertEquals(249.0, (graph.outputOf("r1_sum") as DataValue.NumberVal).value, 1e-6)

        graph.setParam("r1_flt", 50.0)
        assertEquals(443.0, (graph.outputOf("r1_sum") as DataValue.NumberVal).value, 1e-6)
    }

    @Test
    fun recipe2BudgetItineraryEndToEnd() {
        val graph = DataflowGraph()
        loadRecipeIntoGraph(graph, CardCatalog.recipeById(CardCatalog.RECIPE_BUDGET))

        val grouped = graph.outputOf("r2_grp") as DataValue.Table
        assertEquals(5, grouped.rows.size)
        val groupMap = grouped.rows.associate { it["分类"]!! to it[grouped.valueColumn]!!.toDouble() }
        assertEquals(535.0, groupMap["交通"]!!, 1e-6)
        assertEquals(360.0, groupMap["住宿"]!!, 1e-6)
        assertEquals(92.0, groupMap["购物"]!!, 1e-6)
        assertEquals(68.0, groupMap["餐饮"]!!, 1e-6)
        assertEquals(45.0, groupMap["游览"]!!, 1e-6)
        assertEquals(1100.0, groupMap.values.sum(), 1e-6)

        val usdSum = graph.outputOf("r2_sum") as DataValue.NumberVal
        assertEquals(1100.0, usdSum.value, 1e-6)
        assertEquals("$", usdSum.unit)

        val fxOut = graph.outputOf("r2_fx") as DataValue.NumberVal
        assertEquals(7920.0, fxOut.value, 1e-6)
        assertEquals("¥", fxOut.unit)

        val kpi = graph.outputOf("r2_kpi") as DataValue.NumberVal
        assertEquals(7920.0, kpi.value, 1e-6)
        assertEquals("¥", kpi.unit)
    }

    @Test
    fun recipe2TripAndFxRateTweaksUpdateKpiLive() {
        val graph = DataflowGraph()
        loadRecipeIntoGraph(graph, CardCatalog.recipeById(CardCatalog.RECIPE_BUDGET))

        graph.cycleParam("r2_src") // 东京5日: 1600 * 7.2 = 11520
        assertEquals(11520.0, (graph.outputOf("r2_kpi") as DataValue.NumberVal).value, 1e-6)

        graph.cycleParam("r2_fx") // 7.8 -> 1600 * 7.8 = 12480
        assertEquals(12480.0, (graph.outputOf("r2_kpi") as DataValue.NumberVal).value, 1e-6)

        graph.cycleParam("r2_src") // 大阪4日: 1120 * 7.8 = 8736
        assertEquals(8736.0, (graph.outputOf("r2_kpi") as DataValue.NumberVal).value, 1e-6)
    }

    @Test
    fun recipe3PosterPipelineProducesNonUniform64x64Pixels() {
        val graph = DataflowGraph()
        loadRecipeIntoGraph(graph, CardCatalog.recipeById(CardCatalog.RECIPE_POSTER))

        val poster = graph.outputOf("r3_post") as DataValue.VisualVal
        assertEquals(64, poster.width)
        assertEquals(64, poster.height)
        assertEquals(4096, poster.pixels.size)
        assertEquals("玉石", poster.paletteName)
        assertEquals(8, poster.symmetryFolds)

        val distinctColors = poster.pixels.toSet().size
        assertTrue("Expected rich non-uniform pixels, got $distinctColors distinct", distinctColors > 60)
    }

    @Test
    fun recipe3Kaleidoscope8FoldExactSymmetryAndPaletteChange() {
        val graph = DataflowGraph()
        loadRecipeIntoGraph(graph, CardCatalog.recipeById(CardCatalog.RECIPE_POSTER))

        val kalOut = graph.outputOf("r3_kal") as DataValue.VisualVal
        val posterJade = graph.outputOf("r3_post") as DataValue.VisualVal
        val w = kalOut.width
        val h = kalOut.height

        // Verify exact 8-fold dihedral symmetry across the 64x64 grid
        for (y in 0 until h) {
            for (x in 0 until w) {
                val p = kalOut.pixels[y * w + x]
                assertEquals("H-mirror mismatch at ($x,$y)", p, kalOut.pixels[y * w + (w - 1 - x)])
                assertEquals("V-mirror mismatch at ($x,$y)", p, kalOut.pixels[(h - 1 - y) * w + x])
                assertEquals("Diag-mirror mismatch at ($x,$y)", p, kalOut.pixels[x * w + y])

                val pp = posterJade.pixels[y * w + x]
                assertEquals("Poster H-mirror mismatch at ($x,$y)", pp, posterJade.pixels[y * w + (w - 1 - x)])
                assertEquals("Poster Diag-mirror mismatch at ($x,$y)", pp, posterJade.pixels[x * w + y])
            }
        }

        // Switching palette changes pixel distribution & paletteName
        graph.cycleParam("r3_pal") // 玉石 -> 落日
        val posterSunset = graph.outputOf("r3_post") as DataValue.VisualVal
        assertEquals("落日", posterSunset.paletteName)
        assertNotEquals(posterJade, posterSunset)

        // Compare average red vs green channel: Sunset should be warmer (higher R - G) than Jade
        val jadeRG = posterJade.pixels.map { ((it ushr 16) and 0xFF) - ((it ushr 8) and 0xFF) }.average()
        val sunsetRG = posterSunset.pixels.map { ((it ushr 16) and 0xFF) - ((it ushr 8) and 0xFF) }.average()
        assertTrue("Sunset ($sunsetRG) should be warmer than Jade ($jadeRG)", sunsetRG > jadeRG + 20.0)
    }

    @Test
    fun recipe3RippleInsertionAndSeedTweakFastPropagation() {
        val graph = DataflowGraph()
        loadRecipeIntoGraph(graph, CardCatalog.recipeById(CardCatalog.RECIPE_POSTER))

        val beforeRipple = graph.outputOf("r3_post") as DataValue.VisualVal

        // Insert r3_rip between r3_kal and r3_pal
        graph.disconnect("r3_kal", "r3_pal")
        assertTrue(graph.connect("r3_kal", "r3_rip") is ConnectionResult.Connected)
        assertTrue(graph.connect("r3_rip", "r3_pal") is ConnectionResult.Connected)

        val afterRipple = graph.outputOf("r3_post") as DataValue.VisualVal
        assertNotEquals("Ripple must visibly warp poster pixels", beforeRipple, afterRipple)

        // Warm-up JVM JIT once, then verify seed tweak propagates in < 15ms
        graph.cycleParam("r3_noise")
        val beforeSeed = graph.outputOf("r3_post") as DataValue.VisualVal
        val evalMs = graph.cycleParam("r3_noise")
        val afterSeed = graph.outputOf("r3_post") as DataValue.VisualVal
        assertNotEquals("Seed change must propagate through 5-card visual chain", beforeSeed, afterSeed)
        assertTrue("Expected visual propagation < 15ms, got ${evalMs}ms", evalMs < 15.0)
    }

    // =========================================================================
    // Group 4: Type Mismatch & Cycle Rejection
    // =========================================================================

    @Test
    fun typeMismatchVisualToNumberRejected() {
        val graph = DataflowGraph()
        graph.addCard(CardCatalog.byId(CardCatalog.SRC_NOISE)!!, "vis")
        graph.addCard(CardCatalog.byId(CardCatalog.XF_FX_RATE)!!, "num")

        val res = graph.connect("vis", "num")
        assertEquals(ConnectionResult.TypeMismatch(PortType.VISUAL, PortType.NUMBER), res)
        assertTrue(graph.edges.isEmpty())
    }

    @Test
    fun typeMismatchNumberToTableRejected() {
        val graph = DataflowGraph()
        graph.addCard(CardCatalog.byId(CardCatalog.SRC_NUMBER)!!, "num")
        graph.addCard(CardCatalog.byId(CardCatalog.XF_FILTER_GT50)!!, "tbl")

        val res = graph.connect("num", "tbl")
        assertEquals(ConnectionResult.TypeMismatch(PortType.NUMBER, PortType.TABLE), res)
        assertTrue(graph.edges.isEmpty())
    }

    @Test
    fun typeMismatchTableToVisualRejected() {
        val graph = DataflowGraph()
        graph.addCard(CardCatalog.byId(CardCatalog.SRC_RECEIPT)!!, "tbl")
        graph.addCard(CardCatalog.byId(CardCatalog.XF_KALEIDOSCOPE)!!, "vis")

        val res = graph.connect("tbl", "vis")
        assertEquals(ConnectionResult.TypeMismatch(PortType.TABLE, PortType.VISUAL), res)
        assertTrue(graph.edges.isEmpty())
    }

    @Test
    fun typeMismatchTextToNumberRejected() {
        val graph = DataflowGraph()
        graph.addCard(CardCatalog.byId(CardCatalog.XF_TEXT_SUMMARY)!!, "txt")
        graph.addCard(CardCatalog.byId(CardCatalog.SINK_KPI)!!, "kpi")

        val res = graph.connect("txt", "kpi")
        assertEquals(ConnectionResult.TypeMismatch(PortType.TEXT, PortType.NUMBER), res)
        assertTrue(graph.edges.isEmpty())
    }

    @Test
    fun typeMismatchSinkAsSourceAndSourceAsTargetRejected() {
        val graph = DataflowGraph()
        graph.addCard(CardCatalog.byId(CardCatalog.SRC_RECEIPT)!!, "src")
        graph.addCard(CardCatalog.byId(CardCatalog.XF_FILTER_GT50)!!, "xf")
        graph.addCard(CardCatalog.byId(CardCatalog.SINK_BAR_CHART)!!, "sink")

        assertEquals(ConnectionResult.TypeMismatch(null, PortType.TABLE), graph.connect("sink", "xf"))
        assertEquals(ConnectionResult.TypeMismatch(PortType.TABLE, null), graph.connect("xf", "src"))
        assertTrue(graph.edges.isEmpty())
    }

    @Test
    fun cycleDetectionSelfLoopTwoNodeAndThreeNode() {
        val graph = DataflowGraph()
        graph.addCard(CardCatalog.byId(CardCatalog.XF_FILTER_GT50)!!, "a")
        graph.addCard(CardCatalog.byId(CardCatalog.XF_GROUP_CAT)!!, "b")
        graph.addCard(CardCatalog.byId(CardCatalog.XF_SORT)!!, "c")

        // Self-loop A -> A
        assertTrue(graph.connect("a", "a") is ConnectionResult.CycleDetected)
        assertTrue(graph.edges.isEmpty())

        // 2-node cycle A -> B -> A
        assertTrue(graph.connect("a", "b") is ConnectionResult.Connected)
        assertTrue(graph.connect("b", "a") is ConnectionResult.CycleDetected)
        assertEquals(1, graph.edges.size)

        // 3-node cycle A -> B -> C -> A
        assertTrue(graph.connect("b", "c") is ConnectionResult.Connected)
        assertTrue(graph.connect("c", "a") is ConnectionResult.CycleDetected)
        assertEquals(2, graph.edges.size)
        assertFalse(hasCycleIndependent(graph))
    }

    @Test
    fun connectAlreadyConnectedAndNodeNotFoundAndInputReplacement() {
        val graph = DataflowGraph()
        graph.addCard(CardCatalog.byId(CardCatalog.SRC_RECEIPT)!!, "src1")
        graph.addCard(CardCatalog.byId(CardCatalog.SRC_ITINERARY)!!, "src2")
        graph.addCard(CardCatalog.byId(CardCatalog.XF_SUM)!!, "sum")

        assertTrue(graph.connect("missing", "sum") is ConnectionResult.NodeNotFound)
        assertTrue(graph.connect("src1", "missing") is ConnectionResult.NodeNotFound)

        assertTrue(graph.connect("src1", "sum") is ConnectionResult.Connected)
        assertTrue(graph.connect("src1", "sum") is ConnectionResult.AlreadyConnected)
        assertEquals(493.0, (graph.outputOf("sum") as DataValue.NumberVal).value, 1e-6)

        // Connecting src2 -> sum cleanly replaces src1 -> sum
        assertTrue(graph.connect("src2", "sum") is ConnectionResult.Connected)
        assertEquals(1, graph.edges.size)
        assertEquals("src2", graph.incomingEdgeOf("sum")?.fromId)
        assertEquals(1100.0, (graph.outputOf("sum") as DataValue.NumberVal).value, 1e-6)
    }

    // =========================================================================
    // Group 5: Detach -> Stale -> Reconnect Semantics
    // =========================================================================

    @Test
    fun neverConnectedCardIsEmptyNotStale() {
        val graph = DataflowGraph()
        graph.addCard(CardCatalog.byId(CardCatalog.XF_SUM)!!, "sum")
        graph.addCard(CardCatalog.byId(CardCatalog.SINK_KPI)!!, "kpi")
        graph.evaluate()

        assertEquals(DataValue.Empty, graph.outputOf("sum"))
        assertEquals(DataValue.Empty, graph.outputOf("kpi"))
    }

    @Test
    fun detachMiddleCardTriggersImmediateStaleCascadeAndFastReconnect() {
        val graph = DataflowGraph()
        loadRecipeIntoGraph(graph, CardCatalog.recipeById(CardCatalog.RECIPE_BUDGET))
        assertEquals(7920.0, (graph.outputOf("r2_kpi") as DataValue.NumberVal).value, 1e-6)

        // Detach middle card r2_sum completely
        val removed = graph.disconnectAll("r2_sum")
        assertEquals(2, removed)

        // Upstream stays valid; detached middle & all cascaded downstream go Stale immediately
        assertTrue(graph.outputOf("r2_src") is DataValue.Table)
        assertTrue(graph.outputOf("r2_grp") is DataValue.Table)
        assertEquals(DataValue.Stale, graph.outputOf("r2_sum"))
        assertEquals(DataValue.Stale, graph.outputOf("r2_fx"))
        assertEquals(DataValue.Stale, graph.outputOf("r2_kpi"))

        // Reconnect and verify immediate fresh recomputation < 5ms
        assertTrue(graph.connect("r2_grp", "r2_sum") is ConnectionResult.Connected)
        val reconn = graph.connect("r2_sum", "r2_fx") as ConnectionResult.Connected
        assertEquals(7920.0, (graph.outputOf("r2_kpi") as DataValue.NumberVal).value, 1e-6)
        assertTrue("Expected fast numeric recomputation < 5ms, got ${reconn.evalDurationMs}ms", reconn.evalDurationMs < 5.0)
    }

    @Test
    fun detachRecipe1MiddleCardAndReconnect() {
        val graph = DataflowGraph()
        loadRecipeIntoGraph(graph, CardCatalog.recipeById(CardCatalog.RECIPE_RECEIPT))
        assertEquals(443.0, (graph.outputOf("r1_sum") as DataValue.NumberVal).value, 1e-6)

        // Disconnect only upstream edge r1_src -> r1_flt (keeping r1_flt -> r1_sum)
        assertTrue(graph.disconnect("r1_src", "r1_flt"))
        assertEquals(DataValue.Stale, graph.outputOf("r1_flt"))
        assertEquals(DataValue.Stale, graph.outputOf("r1_sum"))

        // Reconnect r1_src -> r1_flt restores fresh value immediately
        assertTrue(graph.connect("r1_src", "r1_flt") is ConnectionResult.Connected)
        assertEquals(443.0, (graph.outputOf("r1_sum") as DataValue.NumberVal).value, 1e-6)
    }

    @Test
    fun removeCardCleansEdgesAndTriggersDownstreamStale() {
        val graph = DataflowGraph()
        loadRecipeIntoGraph(graph, CardCatalog.recipeById(CardCatalog.RECIPE_RECEIPT))
        assertTrue(graph.removeCard("r1_flt"))
        assertFalse(graph.nodes.containsKey("r1_flt"))
        assertTrue(graph.edges.isEmpty())
        assertEquals(DataValue.Stale, graph.outputOf("r1_sum"))
        assertFalse(graph.removeCard("nonexistent"))
    }

    // =========================================================================
    // Group 6: Chain Folding, Bit-Exact Equivalence, Unfolding & Reuse
    // =========================================================================

    @Test
    fun foldTwoCardChainRecipe1ExactEquivalenceAndUnfold() {
        val graph = DataflowGraph()
        loadRecipeIntoGraph(graph, CardCatalog.recipeById(CardCatalog.RECIPE_RECEIPT))
        val before = graph.outputOf("r1_sum")

        val foldRes = graph.foldChain(listOf("r1_flt", "r1_sum"), "大额求和")
        assertTrue("Expected FoldResult.Success, got $foldRes", foldRes is FoldResult.Success)
        val success = foldRes as FoldResult.Success
        val foldedId = success.foldedNode.instanceId

        assertEquals("大额求和", success.foldedNode.definition.title)
        assertEquals(CardRole.FOLDED, success.foldedNode.definition.role)
        assertEquals(PortType.TABLE, success.foldedNode.definition.inputType)
        assertEquals(PortType.NUMBER, success.foldedNode.definition.outputType)
        assertTrue(success.foldedNode.isFolded)
        assertEquals(listOf("r1_flt", "r1_sum"), success.replacedIds)
        assertEquals(before, graph.outputOf(foldedId))
        assertEquals(foldedId, graph.findFoldedCardId())

        // Unfold back to original cards with zero state loss
        val unfoldRes = graph.unfoldCard(foldedId)
        assertTrue(unfoldRes is UnfoldResult.Success)
        val unfolded = unfoldRes as UnfoldResult.Success
        assertEquals(listOf("r1_flt", "r1_sum"), unfolded.restoredNodes.map { it.instanceId })
        assertNull(graph.findFoldedCardId())
        assertEquals(before, graph.outputOf("r1_sum"))
    }

    @Test
    fun foldThreeCardChainRecipe2ExactEquivalenceAndUnfold() {
        val graph = DataflowGraph()
        loadRecipeIntoGraph(graph, CardCatalog.recipeById(CardCatalog.RECIPE_BUDGET))
        val kpiBefore = graph.outputOf("r2_kpi")
        assertEquals(DataValue.NumberVal(7920.0, "¥", "折合"), kpiBefore)

        val foldRes = graph.foldChain(listOf("r2_grp", "r2_sum", "r2_fx"), "总预算器") as FoldResult.Success
        val foldedId = foldRes.foldedNode.instanceId

        assertEquals(3, graph.nodes.size) // r2_src, foldedId, r2_kpi
        assertEquals(2, graph.edges.size) // r2_src -> foldedId -> r2_kpi
        assertEquals(kpiBefore, graph.outputOf("r2_kpi"))
        assertEquals(kpiBefore, graph.outputOf(foldedId))

        // Upstream tweak still flows through folded card live!
        graph.cycleParam("r2_src") // 东京5日: 1600 * 7.2 = 11520
        assertEquals(11520.0, (graph.outputOf("r2_kpi") as DataValue.NumberVal).value, 1e-6)

        // Unfold preserves live upstream connection and exact output
        val unfoldRes = graph.unfoldCard(foldedId) as UnfoldResult.Success
        assertEquals(5, graph.nodes.size)
        assertEquals(4, graph.edges.size)
        assertEquals(3, unfoldRes.restoredNodes.size)
        assertEquals(11520.0, (graph.outputOf("r2_kpi") as DataValue.NumberVal).value, 1e-6)
    }

    @Test
    fun foldVisualFilterChainBitForBitPixelEquivalence() {
        val graph = DataflowGraph()
        loadRecipeIntoGraph(graph, CardCatalog.recipeById(CardCatalog.RECIPE_POSTER))
        val posterBefore = graph.outputOf("r3_post") as DataValue.VisualVal

        val foldRes = graph.foldChain(listOf("r3_kal", "r3_pal"), "玉石滤镜") as FoldResult.Success
        val foldedId = foldRes.foldedNode.instanceId
        val posterWhileFolded = graph.outputOf("r3_post") as DataValue.VisualVal

        // Exact bit-for-bit pixel equality while folded
        assertEquals(posterBefore, posterWhileFolded)
        assertTrue(posterBefore.pixels.contentEquals(posterWhileFolded.pixels))

        // Unfold and verify exact bit-for-bit pixel equality restored
        assertTrue(graph.unfoldCard(foldedId) is UnfoldResult.Success)
        val posterAfterUnfold = graph.outputOf("r3_post") as DataValue.VisualVal
        assertEquals(posterBefore, posterAfterUnfold)
        assertTrue(posterBefore.pixels.contentEquals(posterAfterUnfold.pixels))
    }

    @Test
    fun foldedCardReusedOnDifferentUpstreamSource() {
        val graph = DataflowGraph()
        loadRecipeIntoGraph(graph, CardCatalog.recipeById(CardCatalog.RECIPE_BUDGET))
        val foldRes = graph.foldChain(listOf("r2_grp", "r2_sum", "r2_fx"), "总预算器") as FoldResult.Success
        val foldedId = foldRes.foldedNode.instanceId

        // Detach from itinerary and reconnect to a brand new receipt source
        graph.addCard(CardCatalog.byId(CardCatalog.SRC_RECEIPT)!!, "alt_receipt")
        assertTrue(graph.disconnect("r2_src", foldedId))
        assertEquals(DataValue.Stale, graph.outputOf(foldedId))
        assertEquals(DataValue.Stale, graph.outputOf("r2_kpi"))

        assertTrue(graph.connect("alt_receipt", foldedId) is ConnectionResult.Connected)
        // Receipt sum = 493.0; 493.0 * 7.2 = 3549.6
        val reusedKpi = graph.outputOf("r2_kpi") as DataValue.NumberVal
        assertEquals(3549.6, reusedKpi.value, 1e-6)
        assertEquals("¥", reusedKpi.unit)

        // Unfolding while attached to alt_receipt rewires alt_receipt -> r2_grp -> r2_sum -> r2_fx -> r2_kpi
        assertTrue(graph.unfoldCard(foldedId) is UnfoldResult.Success)
        assertEquals("alt_receipt", graph.incomingEdgeOf("r2_grp")?.fromId)
        assertEquals(3549.6, (graph.outputOf("r2_kpi") as DataValue.NumberVal).value, 1e-6)
    }

    @Test
    fun cloneFromSavedFoldedDefinitionsWorksIndependently() {
        val graph = DataflowGraph()
        loadRecipeIntoGraph(graph, CardCatalog.recipeById(CardCatalog.RECIPE_BUDGET))
        val foldRes = graph.foldChain(listOf("r2_grp", "r2_sum", "r2_fx"), "总预算器") as FoldResult.Success
        assertEquals(1, graph.savedFoldedDefinitions.size)

        // Unfold and re-fold under same title -> no duplicate entries in savedFoldedDefinitions
        graph.unfoldCard(foldRes.foldedNode.instanceId)
        graph.foldChain(listOf("r2_grp", "r2_sum", "r2_fx"), "总预算器")
        assertEquals(1, graph.savedFoldedDefinitions.size)

        val savedDef = graph.savedFoldedDefinitions.first()
        assertEquals("总预算器", savedDef.title)

        // Spawn independent clone on a new source alongside the original folded card
        graph.addCard(CardCatalog.byId(CardCatalog.SRC_RECEIPT)!!, "clone_src")
        val cloneNode = graph.addCard(savedDef, "clone_fn")
        assertTrue(graph.connect("clone_src", cloneNode.instanceId) is ConnectionResult.Connected)

        assertEquals(3549.6, (graph.outputOf(cloneNode.instanceId) as DataValue.NumberVal).value, 1e-6)
        assertEquals(7920.0, (graph.outputOf("r2_kpi") as DataValue.NumberVal).value, 1e-6)
    }

    @Test
    fun foldChainStartingWithSourceCard() {
        val graph = DataflowGraph()
        loadRecipeIntoGraph(graph, CardCatalog.recipeById(CardCatalog.RECIPE_RECEIPT))
        val before = graph.outputOf("r1_sum")

        val foldRes = graph.foldChain(listOf("r1_src", "r1_flt"), "大额小票源") as FoldResult.Success
        val foldedId = foldRes.foldedNode.instanceId
        assertNull(foldRes.foldedNode.definition.inputType)
        assertEquals(PortType.TABLE, foldRes.foldedNode.definition.outputType)
        assertEquals(4, (graph.outputOf(foldedId) as DataValue.Table).rows.size)
        assertEquals(before, graph.outputOf("r1_sum"))

        assertTrue(graph.unfoldCard(foldedId) is UnfoldResult.Success)
        assertEquals(before, graph.outputOf("r1_sum"))
    }

    @Test
    fun findFoldableChainPriorityAcrossAllThreeRecipes() {
        val graph = DataflowGraph()

        loadRecipeIntoGraph(graph, CardCatalog.recipeById(CardCatalog.RECIPE_RECEIPT))
        assertEquals(listOf("r1_flt", "r1_sum"), graph.findFoldableChain())

        loadRecipeIntoGraph(graph, CardCatalog.recipeById(CardCatalog.RECIPE_BUDGET))
        assertEquals(listOf("r2_grp", "r2_sum", "r2_fx"), graph.findFoldableChain())

        loadRecipeIntoGraph(graph, CardCatalog.recipeById(CardCatalog.RECIPE_POSTER))
        assertEquals(listOf("r3_kal", "r3_pal"), graph.findFoldableChain())

        // Empty or disconnected graph returns null
        graph.clear()
        graph.addCard(CardCatalog.byId(CardCatalog.SRC_RECEIPT)!!, "solo")
        assertNull(graph.findFoldableChain())
    }

    @Test
    fun invalidFoldAttemptsDoNotMutateGraphState() {
        val graph = DataflowGraph()
        loadRecipeIntoGraph(graph, CardCatalog.recipeById(CardCatalog.RECIPE_BUDGET))
        // Add an extra sink branching off r2_grp to test external mid-chain branch rejection
        graph.addCard(CardCatalog.byId(CardCatalog.SINK_BAR_CHART)!!, "branch_bar")
        assertTrue(graph.connect("r2_grp", "branch_bar") is ConnectionResult.Connected)

        val nodesBefore = graph.nodes.keys.toList()
        val edgesBefore = graph.edges.toList()
        val kpiBefore = graph.outputOf("r2_kpi")

        // Length 0, 1, 5
        assertTrue(graph.foldChain(emptyList(), "bad") is FoldResult.InvalidChain)
        assertTrue(graph.foldChain(listOf("r2_grp"), "bad") is FoldResult.InvalidChain)
        assertTrue(graph.foldChain(listOf("r2_src", "r2_grp", "r2_sum", "r2_fx", "r2_kpi"), "bad") is FoldResult.InvalidChain)
        // Duplicates & non-existent
        assertTrue(graph.foldChain(listOf("r2_sum", "r2_sum"), "bad") is FoldResult.InvalidChain)
        assertTrue(graph.foldChain(listOf("r2_sum", "ghost"), "bad") is FoldResult.InvalidChain)
        // Disconnected / reversed / non-sequential
        assertTrue(graph.foldChain(listOf("r2_src", "r2_sum"), "bad") is FoldResult.InvalidChain)
        assertTrue(graph.foldChain(listOf("r2_fx", "r2_sum"), "bad") is FoldResult.InvalidChain)
        // Mid-chain external output (r2_grp -> branch_bar)
        assertTrue(graph.foldChain(listOf("r2_grp", "r2_sum", "r2_fx"), "bad") is FoldResult.InvalidChain)

        // Graph state must be 100% untouched
        assertEquals(nodesBefore, graph.nodes.keys.toList())
        assertEquals(edgesBefore, graph.edges)
        assertEquals(kpiBefore, graph.outputOf("r2_kpi"))
        assertTrue(graph.savedFoldedDefinitions.isEmpty())
    }

    @Test
    fun unfoldNonFoldedAndMissingNodeReturnsNotFoldedWithoutMutation() {
        val graph = DataflowGraph()
        loadRecipeIntoGraph(graph, CardCatalog.recipeById(CardCatalog.RECIPE_RECEIPT))
        val nodesBefore = graph.nodes.keys.toList()
        val edgesBefore = graph.edges.toList()

        assertTrue(graph.unfoldCard("r1_flt") is UnfoldResult.NotFolded)
        assertTrue(graph.unfoldCard("does_not_exist") is UnfoldResult.NotFolded)
        assertEquals(nodesBefore, graph.nodes.keys.toList())
        assertEquals(edgesBefore, graph.edges)
    }

    // =========================================================================
    // Group 7: 500-Iteration Seeded Random Stress Test & Clear Semantics
    // =========================================================================

    @Test
    fun seeded500IterationRandomStressTestPreservesAllInvariants() {
        val rng = Random(20260404)
        val graph = DataflowGraph()
        val defs = CardCatalog.allDefinitions
        val maxNodes = 14

        // Seed initial 4 cards
        repeat(4) {
            graph.addCard(defs[rng.nextInt(defs.size)])
        }

        for (step in 0 until 500) {
            val op = rng.nextInt(100)
            val ids = graph.nodes.keys.toList()
            when {
                op < 20 && ids.size < maxNodes -> {
                    if (graph.savedFoldedDefinitions.isNotEmpty() && rng.nextInt(4) == 0) {
                        val saved = graph.savedFoldedDefinitions[rng.nextInt(graph.savedFoldedDefinitions.size)]
                        graph.addCard(saved)
                    } else {
                        graph.addCard(defs[rng.nextInt(defs.size)])
                    }
                }
                op < 48 && ids.size >= 2 -> {
                    val a = ids[rng.nextInt(ids.size)]
                    val b = ids[rng.nextInt(ids.size)]
                    graph.connect(a, b)
                }
                op < 62 && graph.edges.isNotEmpty() -> {
                    val e = graph.edges[rng.nextInt(graph.edges.size)]
                    graph.disconnect(e.fromId, e.toId)
                }
                op < 76 && ids.isNotEmpty() -> {
                    val id = ids[rng.nextInt(ids.size)]
                    graph.cycleParam(id)
                }
                op < 86 -> {
                    val chain = graph.findFoldableChain()
                    if (chain != null) {
                        val res = graph.foldChain(chain, "随机折${step % 7}")
                        assertTrue("findFoldableChain returned invalid chain $chain: $res", res is FoldResult.Success)
                    }
                }
                op < 94 -> {
                    val foldedId = graph.findFoldedCardId()
                    if (foldedId != null) {
                        // Guard against exceeding maxNodes on unfold only if needed
                        val res = graph.unfoldCard(foldedId)
                        assertTrue("Expected unfold success for $foldedId, got $res", res is UnfoldResult.Success)
                    }
                }
                else -> {
                    if (ids.size > 3) {
                        graph.removeCard(ids[rng.nextInt(ids.size)])
                    }
                }
            }

            // Assert strict structural invariants after EVERY iteration
            val curNodes = graph.nodes
            val curEdges = graph.edges
            assertTrue("Node count bounded (got ${curNodes.size})", curNodes.size <= maxNodes + 4)
            assertFalse("Cycle detected at step $step!", hasCycleIndependent(graph))

            val inCount = HashMap<String, Int>()
            for (e in curEdges) {
                val fromNode = curNodes[e.fromId]
                val toNode = curNodes[e.toId]
                assertNotNull("Dangling edge from ${e.fromId} at step $step", fromNode)
                assertNotNull("Dangling edge to ${e.toId} at step $step", toNode)
                val outType = fromNode!!.definition.outputType
                val inType = toNode!!.definition.inputType
                assertNotNull("Edge from null output at step $step", outType)
                assertTrue("Incompatible edge $outType -> $inType at step $step", outType!!.isCompatibleWith(inType))
                inCount[e.toId] = (inCount[e.toId] ?: 0) + 1
                assertTrue("Node ${e.toId} has multiple inputs at step $step", inCount[e.toId]!! <= 1)
            }
        }
    }

    @Test
    fun clearPreservesOrResetsSavedFoldedDefinitionsAsRequested() {
        val graph = DataflowGraph()
        loadRecipeIntoGraph(graph, CardCatalog.recipeById(CardCatalog.RECIPE_RECEIPT))
        assertTrue(graph.foldChain(listOf("r1_flt", "r1_sum"), "大额求和") is FoldResult.Success)
        assertEquals(1, graph.savedFoldedDefinitions.size)

        graph.clear()
        assertTrue(graph.nodes.isEmpty())
        assertTrue(graph.edges.isEmpty())
        assertEquals(1, graph.savedFoldedDefinitions.size)

        graph.clear(clearSavedFolded = true)
        assertTrue(graph.savedFoldedDefinitions.isEmpty())
    }

    @Test
    fun receiptRawSumFilteredSumAndDroppedRowsAreExactAcrossAllPresets() {
        val expected = listOf(
            Triple(0.0, 493.0, 443.0), // 今日小票: dropped 手冲咖啡(38) + 矿泉水(12) = 50
            Triple(1.0, 588.0, 510.0), // 聚餐小票: dropped 梅子气泡(42) + 焦糖布丁(36) = 78
            Triple(2.0, 480.0, 428.0), // 超市小票: dropped 鲜牛奶(28) + 全麦吐司(24) = 52
        )
        val graph = DataflowGraph()
        loadRecipeIntoGraph(graph, CardCatalog.recipeById(CardCatalog.RECIPE_RECEIPT))

        for ((batch, rawTotal, filteredTotal) in expected) {
            graph.setParam("r1_src", batch)
            val srcTable = graph.outputOf("r1_src") as DataValue.Table
            val fltTable = graph.outputOf("r1_flt") as DataValue.Table
            val sumNum = graph.outputOf("r1_sum") as DataValue.NumberVal

            val computedRaw = srcTable.rows.sumOf { it["金额"]!!.toDouble() }
            val computedKept = fltTable.rows.sumOf { it["金额"]!!.toDouble() }
            val computedDropped = fltTable.filteredOutRows.sumOf { it["金额"]!!.toDouble() }

            assertEquals("Batch $batch raw receipt sum", rawTotal, computedRaw, 1e-6)
            assertEquals("Batch $batch kept sum", filteredTotal, computedKept, 1e-6)
            assertEquals("Batch $batch sum output", filteredTotal, sumNum.value, 1e-6)
            assertEquals("Batch $batch itemCount", fltTable.rows.size, sumNum.itemCount)
            assertEquals("Batch $batch kept + dropped = raw", rawTotal, computedKept + computedDropped, 1e-6)
            assertEquals("Batch $batch row count partition", srcTable.rows.size, fltTable.rows.size + fltTable.filteredOutRows.size)
            assertTrue(fltTable.filteredOutRows.all { it["金额"]!!.toDouble() <= 50.0 })
            assertTrue(fltTable.rows.all { it["金额"]!!.toDouble() > 50.0 })
        }
    }

    @Test
    fun defaultReceiptDroppedRowsContainCoffeeAndWaterForStrikethroughUi() {
        val graph = DataflowGraph()
        loadRecipeIntoGraph(graph, CardCatalog.recipeById(CardCatalog.RECIPE_RECEIPT))
        val fltTable = graph.outputOf("r1_flt") as DataValue.Table
        val droppedNames = fltTable.filteredOutRows.map { it["项目"] }
        assertEquals(listOf("手冲咖啡", "矿泉水"), droppedNames)
        assertEquals(4, fltTable.rows.size)
        val sum = graph.outputOf("r1_sum") as DataValue.NumberVal
        assertEquals(443.0, sum.value, 1e-6)
        assertEquals(4, sum.itemCount)
    }

    @Test
    fun defaultLaunchRecipeIsPosterStudioWithTraySpareCards() {
        val first = CardCatalog.recipes.first()
        assertEquals(CardCatalog.RECIPE_POSTER, first.id)
        val trayCards = first.cards.filter { it.isTray }
        val pipelineCards = first.cards.filterNot { it.isTray }
        assertEquals(4, pipelineCards.size)
        assertEquals(2, trayCards.size)
        assertTrue(trayCards.all { it.boardY <= -0.15f })
    }
}
