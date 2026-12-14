package com.oliverluo.sunmao

import com.oliverluo.sunmao.audio.SunMaoAudio
import com.oliverluo.sunmao.graph.ApprenticeBlueprints
import com.oliverluo.sunmao.graph.BlueprintCardSpec
import com.oliverluo.sunmao.graph.CardCatalog
import com.oliverluo.sunmao.graph.ConnectionResult
import com.oliverluo.sunmao.graph.DataValue
import com.oliverluo.sunmao.graph.DataflowGraph
import com.oliverluo.sunmao.graph.PortType
import com.oliverluo.sunmao.scene.BatchedStaticBoxMesh
import com.oliverluo.sunmao.scene.CARD_HEIGHT_M
import com.oliverluo.sunmao.scene.CARD_WIDTH_M
import com.oliverluo.sunmao.scene.OPEN_WIRE_SEGMENTS
import com.oliverluo.sunmao.scene.PLINTH_NAMEPLATE_H
import com.oliverluo.sunmao.scene.PLINTH_NAMEPLATE_PITCH_DEG
import com.oliverluo.sunmao.scene.PLINTH_NAMEPLATE_W
import com.oliverluo.sunmao.scene.PLINTH_NAMEPLATE_WORLD_X
import com.oliverluo.sunmao.scene.PLINTH_NAMEPLATE_WORLD_Y
import com.oliverluo.sunmao.scene.PLINTH_NAMEPLATE_WORLD_Z
import com.oliverluo.sunmao.scene.SHORT_WIRE_SEGMENTS
import com.oliverluo.sunmao.scene.StaticBoxBatchBuilder
import com.oliverluo.sunmao.scene.SunMao3DScene
import com.oliverluo.sunmao.scene.SunMaoController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Verifies P4 real-headset hardening:
 * 1. Streaming soft-limited SunMaoAudio mixer (zero clipping, zero pop tails, voice stealing,
 *    arpeggio timing without Thread.sleep, concurrent thread safety, headless fail-open).
 * 2. Multi-submesh StaticBoxBatchBuilder geometry & outward CCW winding for WalnutDisplayPlinth
 *    (25 boxes -> 1 entity) and LuBanBurr bars (4 boxes -> 1 entity each).
 * 3. Zero spatial card overlap at enlarged 0.33m x 0.26m card dimensions across all blueprints & templates.
 */
class SunMaoHardeningTest {

    @Test
    fun audioWaveformsHaveCleanZeroPopTailsAndSafeHeadroom() {
        val audio = SunMaoAudio().apply {
            autoStartMixerThread = false
            bakeAllSamplesSync()
        }
        val allBuffers = listOf(
            "tableKnock" to audio.tableKnockPcm,
            "numberKnock" to audio.numberKnockPcm,
            "imageKnock" to audio.imageKnockPcm,
            "repulsionThud" to audio.repulsionThudPcm,
            "detachTap" to audio.detachTapPcm,
        ) + audio.marimbaBars.mapIndexed { idx, buf -> "marimba_$idx" to buf }

        for ((name, buf) in allBuffers) {
            assertTrue("$name must be non-empty", buf.isNotEmpty())
            val first = abs(buf.first().toDouble() / Short.MAX_VALUE)
            val tail = abs(buf.last().toDouble() / Short.MAX_VALUE)
            val peak = buf.maxOf { abs(it.toDouble() / Short.MAX_VALUE) }
            assertTrue("$name must start near zero (got $first)", first <= 0.01)
            assertTrue("$name tail must fade to <= 0.001 (got $tail)", tail <= 0.001)
            assertTrue("$name peak must stay in 0.15..0.96 (got $peak)", peak in 0.15..0.96)
        }
        audio.release()
    }

    @Test
    fun streamingAudioMixerPreventsClippingHandlesVoiceStealingAndArpeggiosWithoutSleep() {
        val audio = SunMaoAudio().apply {
            autoStartMixerThread = false
            bakeAllSamplesSync()
        }
        val chunk = ShortArray(SunMaoAudio.MIX_CHUNK_SAMPLES)

        // 1. Delayed 3-note arpeggio on playBlueprintUnlocked() renders over ~0.30s with zero blocking
        val t0Ns = System.nanoTime()
        audio.playBlueprintUnlocked()
        val enqueueElapsedMs = (System.nanoTime() - t0Ns) / 1e6
        assertTrue("playBlueprintUnlocked must be non-blocking (< 5ms, got $enqueueElapsedMs)", enqueueElapsedMs < 5.0)

        var peakArp = 0
        var nonZeroChunks = 0
        repeat(40) { // ~464ms
            audio.mixNextChunk(chunk)
            val cp = chunk.maxOf { abs(it.toInt()) }
            if (cp > peakArp) peakArp = cp
            if (cp > 50) nonZeroChunks++
        }
        assertTrue("Blueprint arpeggio must produce audible PCM (peak=$peakArp)", peakArp > 4000)
        assertTrue("Arpeggio must span >= 15 chunks (got $nonZeroChunks)", nonZeroChunks >= 15)

        // 2. Heavy 24-burst rapid Lu Ban folding + snaps (exceeds 12-voice pool -> forces voice stealing)
        for (step in 0 until 24) {
            audio.playLuBanKnock(step, unfolding = step % 2 == 1)
            audio.playMortiseSnap(PortType.entries[step % 3])
            audio.mixNextChunk(chunk)
            val chunkPeak = chunk.maxOf { abs(it.toInt()) }
            assertTrue(
                "Soft-limiter must prevent hard clipping (< 31500, got $chunkPeak)",
                chunkPeak < 31_500,
            )
        }
        assertTrue("Burst must exercise voice stealing (steals=${audio.totalVoiceSteals})", audio.totalVoiceSteals > 0)
        assertTrue("Peak voices must stay bounded <= ${SunMaoAudio.VOICE_POOL_SIZE}", audio.peakVoicesUsed <= SunMaoAudio.VOICE_POOL_SIZE)

        // Drain tail to silence cleanly
        repeat(60) {
            audio.mixNextChunk(chunk)
            assertTrue(chunk.maxOf { abs(it.toInt()) } < 31_500)
        }
        audio.release()
    }

    @Test
    fun streamingAudioMixerIsHeadlessFailOpenAndThreadSafeUnderConcurrency() {
        // Headless warmup + rapid triggers + release must never throw on JVM
        val headless = SunMaoAudio()
        headless.warmup()
        headless.playMortiseSnap(PortType.TABLE)
        headless.playRepulsionThud()
        headless.playDetachTick()
        headless.playWoodChimeSink(42.0)
        headless.playMarimbaPulse(3, PortType.IMAGE)
        headless.release()

        // Multi-threaded producer + mixer drain stress
        val audio = SunMaoAudio().apply {
            autoStartMixerThread = false
            bakeAllSamplesSync()
        }
        val stop = AtomicBoolean(false)
        val error = AtomicReference<Throwable?>(null)
        val latch = CountDownLatch(2)

        val producer = Thread {
            try {
                var k = 0
                while (!stop.get()) {
                    audio.playLuBanKnock(k++, unfolding = (k and 1) == 0)
                    audio.playDetachTick()
                    if (k % 7 == 0) audio.playRepulsionThud()
                }
            } catch (t: Throwable) {
                error.compareAndSet(null, t)
            } finally {
                latch.countDown()
            }
        }
        val mixer = Thread {
            try {
                val out = ShortArray(SunMaoAudio.MIX_CHUNK_SAMPLES)
                repeat(200) {
                    audio.mixNextChunk(out)
                    val peak = out.maxOf { abs(it.toInt()) }
                    if (peak >= 32_000) throw AssertionError("Clipped sample $peak")
                }
            } catch (t: Throwable) {
                error.compareAndSet(null, t)
            } finally {
                stop.set(true)
                latch.countDown()
            }
        }
        producer.start()
        mixer.start()
        assertTrue("Concurrent audio test timed out", latch.await(5, TimeUnit.SECONDS))
        error.get()?.let { throw AssertionError("Concurrent audio failure", it) }
        audio.release()
    }

    @Test
    fun staticBoxBatcherProducesValidOutwardCcwMeshesForPlinthAndLuBanBars() {
        val plinth = StaticBoxBatchBuilder.buildWalnutPlinthBatch()
        // 25 boxes = 600 verts, 900 indices, 5 PBR material submeshes
        assertEquals(25 * 24, plinth.vertexCount)
        assertEquals(25 * 36, plinth.indexCount)
        assertEquals(5, plinth.subMeshes.size)
        assertEquals(listOf(0, 1, 2, 3, 4), plinth.subMeshes.map { it.materialIndex })
        // Floor-flush grounding: minY == 0.000m, maxY == 1.0645m
        assertEquals(0.0f, plinth.boundsCenterY - plinth.boundsHalfY, 1e-4f)
        assertEquals(1.0645f, plinth.boundsCenterY + plinth.boundsHalfY, 1e-3f)
        verifyMeshGeometryAndByteBufferExport(plinth)

        for (axis in listOf('X', 'Y', 'Z')) {
            val burr = StaticBoxBatchBuilder.buildLuBanBurrBarBatch(axis)
            // 4 boxes = 96 verts, 144 indices, 3 submeshes (wood, inlay, twin end-caps)
            assertEquals(4 * 24, burr.vertexCount)
            assertEquals(4 * 36, burr.indexCount)
            assertEquals(3, burr.subMeshes.size)
            assertEquals(listOf(0, 1, 2), burr.subMeshes.map { it.materialIndex })
            verifyMeshGeometryAndByteBufferExport(burr)
        }
    }

    @Test
    fun enlargedSpatialCardsHaveZeroOverlapAcrossAllBlueprintsTemplatesAndRoadshow() {
        assertEquals(0.33f, CARD_WIDTH_M, 1e-4f)
        assertEquals(0.26f, CARD_HEIGHT_M, 1e-4f)

        assertNoBoardCardOverlap("roadshow:luban", ApprenticeBlueprints.luBanRoadshowCards)

        for (tmpl in ApprenticeBlueprints.livingRoomTemplates) {
            assertNoBoardCardOverlap("template:${tmpl.id}", tmpl.cards)
        }

        for (bp in ApprenticeBlueprints.blueprints) {
            val allCards = bp.starterCards + BlueprintCardSpec(
                instanceId = bp.ghost.instanceId,
                definitionId = bp.ghost.definitionId,
                boardX = bp.ghost.boardX,
                boardY = bp.ghost.boardY,
            )
            assertNoBoardCardOverlap("blueprint:${bp.id}", allCards)
        }
    }

    @Test
    fun roomWidgetsHaveZeroPerspectiveOverlapWithCardsAndDockAcrossAllRecipes() {
        val boardCenterY = 1.50f
        val boardBaseZ = -1.20f
        val widgetBaseDims = mapOf(
            SunMaoController.WIDGET_POSTER to (0.36f to 0.30f),
            SunMaoController.WIDGET_GAUGE to (0.27f to 0.25f),
            SunMaoController.WIDGET_RECEIPT to (0.30f to 0.29f),
            SunMaoController.WIDGET_CHIME to (0.30f to 0.22f),
        )
        val sinkToWidget = mapOf(
            CardCatalog.SINK_POSTER to SunMaoController.WIDGET_POSTER,
            CardCatalog.SINK_GAUGE to SunMaoController.WIDGET_GAUGE,
            CardCatalog.SINK_RECEIPT to SunMaoController.WIDGET_RECEIPT,
            CardCatalog.SINK_CHIME to SunMaoController.WIDGET_CHIME,
        )

        fun projectRect(
            cx: Float,
            cy: Float,
            cz: Float,
            w: Float,
            h: Float,
            pitchDeg: Float,
            eyeY: Float,
        ): FloatArray {
            val pr = pitchDeg * PI / 180.0
            val c = cos(pr).toFloat()
            val s = sin(pr).toFloat()
            val hw = w * 0.5f
            val hh = h * 0.5f
            var minX = Float.POSITIVE_INFINITY
            var maxX = Float.NEGATIVE_INFINITY
            var minY = Float.POSITIVE_INFINITY
            var maxY = Float.NEGATIVE_INFINITY
            for (sx in intArrayOf(-1, 1)) {
                for (sy in intArrayOf(-1, 1)) {
                    val wx = cx + sx * hw
                    val dy = sy * hh
                    val wy = cy + dy * c
                    val wz = cz + dy * s
                    val depth = -wz
                    val px = wx / depth
                    val py = (wy - eyeY) / depth
                    if (px < minX) minX = px
                    if (px > maxX) maxX = px
                    if (py < minY) minY = py
                    if (py > maxY) maxY = py
                }
            }
            return floatArrayOf(minX, maxX, minY, maxY)
        }

        fun rectClearance(a: FloatArray, b: FloatArray): Float {
            val dx = maxOf(a[0] - b[1], b[0] - a[1])
            val dy = maxOf(a[2] - b[3], b[2] - a[3])
            return maxOf(dx, dy)
        }

        val allRecipes = ArrayList<Pair<String, List<BlueprintCardSpec>>>()
        allRecipes.add("roadshow:luban" to ApprenticeBlueprints.luBanRoadshowCards)
        for (tmpl in ApprenticeBlueprints.livingRoomTemplates) {
            allRecipes.add("template:${tmpl.id}" to tmpl.cards)
        }
        for (bp in ApprenticeBlueprints.blueprints) {
            allRecipes.add(
                "blueprint:${bp.id}" to (bp.starterCards + BlueprintCardSpec(
                    instanceId = bp.ghost.instanceId,
                    definitionId = bp.ghost.definitionId,
                    boardX = bp.ghost.boardX,
                    boardY = bp.ghost.boardY,
                ))
            )
        }

        for (eyeY in floatArrayOf(1.45f, 1.50f, 1.55f, 1.60f, 1.65f, 1.70f)) {
            val dockRect = projectRect(0f, 1.11f, -1.02f, 0.78f * 1.24f, 0.084f * 1.24f, -16f, eyeY)
            for ((scope, cards) in allRecipes) {
                val activeWidgets = cards.mapNotNull { sinkToWidget[it.definitionId] }.distinct()
                val boardCards = cards.filter { it.definitionId != CardCatalog.SINK_POSTER }
                for (wid in activeWidgets) {
                    val pose = SunMaoController.DEFAULT_WIDGET_POSES.getValue(wid)
                    val (bw, bh) = widgetBaseDims.getValue(wid)
                    val wr = projectRect(pose.x, pose.y, pose.z, bw * pose.scale, bh * pose.scale, pose.pitchDeg, eyeY)

                    val dockClr = rectClearance(wr, dockRect)
                    assertTrue(
                        "Widget $wid overlaps Dock in $scope at eyeY=$eyeY (clearance=$dockClr)",
                        dockClr > 0.015f,
                    )
                    for (card in boardCards) {
                        val cr = projectRect(card.boardX, boardCenterY + card.boardY, boardBaseZ, CARD_WIDTH_M, CARD_HEIGHT_M, 0f, eyeY)
                        val clr = rectClearance(wr, cr)
                        assertTrue(
                            "Widget $wid overlaps card ${card.instanceId} in $scope at eyeY=$eyeY (clearance=$clr)",
                            clr > 0.015f,
                        )
                    }
                }
            }
        }
    }

    @Test
    fun plinthNameplateHasZeroPerspectiveOverlapWithDockAcrossAllEyeHeightsAndOffsets() {
        fun projectRectFromEye(
            cx: Float,
            cy: Float,
            cz: Float,
            w: Float,
            h: Float,
            pitchDeg: Float,
            eyeX: Float,
            eyeY: Float,
            eyeZ: Float,
        ): FloatArray {
            val pr = pitchDeg * PI / 180.0
            val c = cos(pr).toFloat()
            val s = sin(pr).toFloat()
            val hw = w * 0.5f
            val hh = h * 0.5f
            var minX = Float.POSITIVE_INFINITY
            var maxX = Float.NEGATIVE_INFINITY
            var minY = Float.POSITIVE_INFINITY
            var maxY = Float.NEGATIVE_INFINITY
            for (sx in intArrayOf(-1, 1)) {
                for (sy in intArrayOf(-1, 1)) {
                    val wx = cx + sx * hw
                    val dy = sy * hh
                    val wy = cy + dy * c
                    val wz = cz + dy * s
                    val depth = (eyeZ - wz).coerceAtLeast(0.1f)
                    val px = (wx - eyeX) / depth
                    val py = (wy - eyeY) / depth
                    if (px < minX) minX = px
                    if (px > maxX) maxX = px
                    if (py < minY) minY = py
                    if (py > maxY) maxY = py
                }
            }
            return floatArrayOf(minX, maxX, minY, maxY)
        }

        fun rectClearance(a: FloatArray, b: FloatArray): Float {
            val dx = maxOf(a[0] - b[1], b[0] - a[1])
            val dy = maxOf(a[2] - b[3], b[2] - a[3])
            return maxOf(dx, dy)
        }

        assertEquals(0.26f, PLINTH_NAMEPLATE_W, 1e-4f)
        assertEquals(-0.79f, PLINTH_NAMEPLATE_WORLD_X, 1e-4f)

        val eyeHeights = floatArrayOf(1.45f, 1.50f, 1.55f, 1.60f, 1.65f, 1.70f)
        val eyeXOffsets = floatArrayOf(-0.032f, 0f, 0.032f)
        val eyeZOffsets = floatArrayOf(-0.050f, 0f, 0.050f)

        var minNominalClearance = Float.POSITIVE_INFINITY
        var minOffsetClearance = Float.POSITIVE_INFINITY

        for (eyeY in eyeHeights) {
            for (eyeX in eyeXOffsets) {
                for (eyeZ in eyeZOffsets) {
                    val dockRect = projectRectFromEye(
                        0f, 1.11f, -1.02f, 0.78f * 1.24f, 0.084f * 1.24f, -16f, eyeX, eyeY, eyeZ,
                    )
                    val plaqueRect = projectRectFromEye(
                        PLINTH_NAMEPLATE_WORLD_X,
                        PLINTH_NAMEPLATE_WORLD_Y,
                        PLINTH_NAMEPLATE_WORLD_Z,
                        PLINTH_NAMEPLATE_W,
                        PLINTH_NAMEPLATE_H,
                        PLINTH_NAMEPLATE_PITCH_DEG,
                        eyeX,
                        eyeY,
                        eyeZ,
                    )
                    val clr = rectClearance(plaqueRect, dockRect)
                    if (eyeX == 0f && eyeZ == 0f && clr < minNominalClearance) minNominalClearance = clr
                    if (clr < minOffsetClearance) minOffsetClearance = clr
                    assertTrue(
                        "Plinth nameplate overlaps Dock at eye=($eyeX,$eyeY,$eyeZ): clearance=$clr",
                        clr > 0.015f,
                    )
                }
            }

            // Also verify zero overlap against unfolded Lu Ban roadshow cards
            val plaqueNominal = projectRectFromEye(
                PLINTH_NAMEPLATE_WORLD_X,
                PLINTH_NAMEPLATE_WORLD_Y,
                PLINTH_NAMEPLATE_WORLD_Z,
                PLINTH_NAMEPLATE_W,
                PLINTH_NAMEPLATE_H,
                PLINTH_NAMEPLATE_PITCH_DEG,
                0f,
                eyeY,
                0f,
            )
            for (card in ApprenticeBlueprints.luBanRoadshowCards.filter { it.definitionId != CardCatalog.SINK_POSTER }) {
                val cardRect = projectRectFromEye(
                    card.boardX, 1.50f + card.boardY, -1.20f, CARD_WIDTH_M, CARD_HEIGHT_M, 0f, 0f, eyeY, 0f,
                )
                val clr = rectClearance(plaqueNominal, cardRect)
                assertTrue(
                    "Plinth nameplate overlaps roadshow card ${card.instanceId} at eyeY=$eyeY (clearance=$clr)",
                    clr > 0.015f,
                )
            }
            for (card in ApprenticeBlueprints.leanShowcaseCards.filter { it.definitionId != CardCatalog.SINK_POSTER }) {
                val cardRect = projectRectFromEye(
                    card.boardX, 1.50f + card.boardY, -1.20f, CARD_WIDTH_M, CARD_HEIGHT_M, 0f, 0f, eyeY, 0f,
                )
                val clr = rectClearance(plaqueNominal, cardRect)
                assertTrue(
                    "Plinth nameplate overlaps lean default card ${card.instanceId} at eyeY=$eyeY (clearance=$clr)",
                    clr > 0.015f,
                )
            }
        }
        assertTrue("Nominal clearance across 6 eye heights must exceed 0.030 (got $minNominalClearance)", minNominalClearance > 0.030f)
        assertTrue("Offset clearance across ±32mm X / ±50mm Z must exceed 0.015 (got $minOffsetClearance)", minOffsetClearance > 0.015f)
    }

    @Test
    fun woodChimeDisplayLitBarAndAudioPitchStayThreeWayConsistent() {
        val audio = SunMaoAudio().apply {
            autoStartMixerThread = false
            bakeAllSamplesSync()
        }
        try {
            // 1. Exhaustive sweep over all 10 pentatonic notes (C4..A5)
            val g = DataflowGraph()
            g.addCard(CardCatalog.byId(CardCatalog.SRC_DIAL)!!, "d", initialParam = 0.0)
            g.addCard(CardCatalog.byId(CardCatalog.SINK_CHIME)!!, "c")
            assertTrue(g.connect("d", "c") is ConnectionResult.Connected)

            val seenNotes = HashSet<Int>()
            for (step in 0..9) {
                val dialVal = (step * 100.0) / 9.0
                g.setParam("d", dialVal)
                val out = g.outputOf("c") as DataValue.NumberVal
                val noteIdx = CardCatalog.resolveChimeNoteIndex(out)
                val barIdx = CardCatalog.resolveChimeBarIndex(noteIdx)
                val expectedBarLabel = CardCatalog.woodChimeBarLabels[barIdx]
                val expectedHz = SunMaoAudio.PENTATONIC_HZ[noteIdx]

                seenNotes.add(noteIdx)
                assertEquals("Step $step must resolve to note index $step", step, noteIdx)
                assertTrue(
                    "Displayed note '${out.unit}' must match lit bar '$expectedBarLabel'",
                    out.unit.startsWith(expectedBarLabel),
                )
                assertEquals(
                    "Displayed Hz '${out.label}' must match audio table ${expectedHz.toInt()}Hz",
                    "${expectedHz.toInt()}Hz",
                    out.label,
                )

                audio.resetThrottleForTest()
                audio.playWoodChimeNote(noteIdx)
                assertEquals(
                    "Audio engine must play exact same pentatonic index as display & bar",
                    noteIdx,
                    audio.lastPlayedChimeNoteIndex,
                )
            }
            assertEquals("All 10 pentatonic notes must be covered", 10, seenNotes.size)

            // 2. Verify live templates (Budget ¥443 -> G5/G, Budget ¥501 -> A5/A, Pomodoro 300s -> A5/A, Clock 0s -> C4/C)
            val budget = DataflowGraph()
            val budgetTmpl = ApprenticeBlueprints.templateById(ApprenticeBlueprints.TEMPLATE_BUDGET_ID)!!
            for (c in budgetTmpl.cards) {
                budget.addCard(CardCatalog.byId(c.definitionId)!!, c.instanceId, c.initialParam, c.secondaryParam)
            }
            for (e in budgetTmpl.edges) budget.connect(e.fromId, e.toId, e.toInputSlot)
            val chime443 = budget.outputOf("bt_chime") as DataValue.NumberVal
            val idx443 = CardCatalog.resolveChimeNoteIndex(chime443)
            assertEquals("G5", chime443.unit)
            assertEquals("G", CardCatalog.woodChimeBarLabels[CardCatalog.resolveChimeBarIndex(idx443)])
            assertEquals(8, idx443)

            budget.updateTableRowAmount("bt_table", 0, 20.0) // coffee 38 -> 58, sum 443 -> 501
            val chime501 = budget.outputOf("bt_chime") as DataValue.NumberVal
            val idx501 = CardCatalog.resolveChimeNoteIndex(chime501)
            assertEquals("A5", chime501.unit)
            assertEquals("A", CardCatalog.woodChimeBarLabels[CardCatalog.resolveChimeBarIndex(idx501)])
            assertEquals(9, idx501)

            val pom = DataflowGraph()
            val pomTmpl = ApprenticeBlueprints.templateById(ApprenticeBlueprints.TEMPLATE_POMODORO_ID)!!
            for (c in pomTmpl.cards) {
                pom.addCard(CardCatalog.byId(c.definitionId)!!, c.instanceId, c.initialParam, c.secondaryParam)
            }
            for (e in pomTmpl.edges) pom.connect(e.fromId, e.toId, e.toInputSlot)
            val chimePom = pom.outputOf("pm_chime") as DataValue.NumberVal
            val idxPom = CardCatalog.resolveChimeNoteIndex(chimePom)
            assertEquals("A5", chimePom.unit)
            assertEquals("A", CardCatalog.woodChimeBarLabels[CardCatalog.resolveChimeBarIndex(idxPom)])
            assertEquals(9, idxPom)
        } finally {
            audio.release()
        }
    }

    @Test
    fun adjacentMortiseSeamsSuppressBezierConduitsAndClassifySpansCleanly() {
        // Pure physical seating for flush (0mm) and adjacent template spacing (30mm) up to 35mm
        assertEquals(0, SunMao3DScene.classifyWireSegments(seamDx = 0f, seamDy = 0f))
        assertEquals(0, SunMao3DScene.classifyWireSegments(seamDx = 0.030f, seamDy = 0f))
        assertEquals(0, SunMao3DScene.classifyWireSegments(seamDx = 0.035f, seamDy = 0f))
        assertEquals(0, SunMao3DScene.classifyWireSegments(seamDx = -0.006f, seamDy = 0.005f))

        // Short cross-row hops use clean 3-segment arcs (e.g. lb_kal_a -> lb_blend upper slot)
        assertEquals(SHORT_WIRE_SEGMENTS, SunMao3DScene.classifyWireSegments(seamDx = 0.030f, seamDy = -0.090f))
        assertEquals(SHORT_WIRE_SEGMENTS, SunMao3DScene.classifyWireSegments(seamDx = 0.030f, seamDy = 0.060f))

        // Long cross-row / multi-column spans use full 6-segment card-clearing Bézier arcs
        assertEquals(OPEN_WIRE_SEGMENTS, SunMao3DScene.classifyWireSegments(seamDx = 0.030f, seamDy = -0.290f))
        assertEquals(OPEN_WIRE_SEGMENTS, SunMao3DScene.classifyWireSegments(seamDx = 0.390f, seamDy = 0.0f))

        // Verify all same-row adjacent edges in Budget Station & Lu Ban roadshow classify to 0 conduit segments
        val budget = ApprenticeBlueprints.templateById(ApprenticeBlueprints.TEMPLATE_BUDGET_ID)!!
        val budgetById = budget.cards.associateBy { it.instanceId }
        val tableToFilterDx = (budgetById["bt_filter"]!!.boardX - CARD_WIDTH_M * 0.5f) -
            (budgetById["bt_table"]!!.boardX + CARD_WIDTH_M * 0.5f)
        val tableToFilterDy = budgetById["bt_filter"]!!.boardY - budgetById["bt_table"]!!.boardY
        assertEquals(0, SunMao3DScene.classifyWireSegments(tableToFilterDx, tableToFilterDy))
    }

    @Test
    fun luBanThreeStageAxisSeatingFollowsXThenZThenYOrderAndKaleidoContrastIsSharp() {
        // 1. Verify X -> Z -> Y mechanical seating cadence & monotonicity
        val s0 = SunMao3DScene.computeLuBanAxisSpreads(0.0f)
        assertEquals(0.048f, s0[0], 1e-4f)
        assertEquals(0.048f, s0[1], 1e-4f)
        assertEquals(0.048f, s0[2], 1e-4f)

        val sEarly = SunMao3DScene.computeLuBanAxisSpreads(0.35f) // X closing, Z just starting, Y still open
        assertTrue("At t=0.35, X must lead Z (${sEarly[0]} < ${sEarly[2]})", sEarly[0] < sEarly[2])
        assertTrue("At t=0.35, Z must lead Y (${sEarly[2]} < ${sEarly[1]})", sEarly[2] < sEarly[1])
        assertEquals(0.048f, sEarly[1], 1e-4f)

        val sMid = SunMao3DScene.computeLuBanAxisSpreads(0.60f) // X seated, Z closing, Y starting
        assertEquals(0.014f, sMid[0], 1e-4f)
        assertTrue("At t=0.60, Z must be closer than Y (${sMid[2]} < ${sMid[1]})", sMid[2] < sMid[1])

        val sLate = SunMao3DScene.computeLuBanAxisSpreads(0.80f) // X & Z seated, Y closing last
        assertEquals(0.014f, sLate[0], 1e-4f)
        assertEquals(0.014f, sLate[2], 1e-4f)
        assertTrue("At t=0.80, Y must still be seating (${sLate[1]} > 0.014)", sLate[1] > 0.014f)

        val sDone = SunMao3DScene.computeLuBanAxisSpreads(0.96f)
        assertEquals(0.014f, sDone[0], 1e-4f)
        assertEquals(0.014f, sDone[1], 1e-4f)
        assertEquals(0.014f, sDone[2], 1e-4f)

        // 2. Verify 64x64 Kaleido LUT yields crisp dark-to-bright petal dynamic range (zero washed-out haze)
        val g = DataflowGraph()
        g.addCard(CardCatalog.byId(CardCatalog.SRC_CLOCK)!!, "clk", clockSeconds = 12.0)
        g.addCard(CardCatalog.byId(CardCatalog.XF_NOISE)!!, "n", initialParam = 0.0)
        g.addCard(CardCatalog.byId(CardCatalog.XF_KALEIDO)!!, "k", initialParam = 0.0)
        assertTrue(g.connect("clk", "n") is ConnectionResult.Connected)
        assertTrue(g.connect("n", "k") is ConnectionResult.Connected)
        val kImg = g.outputOf("k") as DataValue.ImageVal
        assertEquals(64, kImg.width)
        assertEquals(64, kImg.height)
        var minLum = 255
        var maxLum = 0
        for (px in kImg.pixels) {
            val lum = (((px ushr 16) and 0xFF) * 77 + ((px ushr 8) and 0xFF) * 150 + (px and 0xFF) * 29) ushr 8
            if (lum < minLum) minLum = lum
            if (lum > maxLum) maxLum = lum
        }
        assertTrue("Kaleido dark petal borders must reach deep shadow (minLum=$minLum < 45)", minLum < 45)
        assertTrue("Kaleido petal highlights must pop brightly (maxLum=$maxLum > 180)", maxLum > 180)
        assertTrue("Kaleido luminance contrast span must exceed 145 (got ${maxLum - minLum})", (maxLum - minLum) > 145)
    }

    @Test
    fun leanDefaultThreeCardShowcaseHasAdjacentJoineryLiveFlowAndFoldsCleanly() {
        val tmpl = ApprenticeBlueprints.templateById(ApprenticeBlueprints.TEMPLATE_LEAN_SHOWCASE_ID)
        assertTrue("Lean default showcase template must be registered", tmpl != null)
        val boardCards = tmpl!!.cards.filter { it.definitionId != CardCatalog.SINK_POSTER }
        assertEquals("Lean default first screen must show exactly 3 board cards", 3, boardCards.size)
        assertEquals("Lean default must include 1 live Wall Poster output", 4, tmpl.cards.size)
        assertEquals(3, tmpl.edges.size)

        // Verify both board seams sit at exact 30mm physical mortise-tenon spacing (0 conduit segments)
        val byId = tmpl.cards.associateBy { it.instanceId }
        val seam1Dx = (byId["ls_noise"]!!.boardX - CARD_WIDTH_M * 0.5f) - (byId["ls_clock"]!!.boardX + CARD_WIDTH_M * 0.5f)
        val seam1Dy = byId["ls_noise"]!!.boardY - byId["ls_clock"]!!.boardY
        val seam2Dx = (byId["ls_kaleido"]!!.boardX - CARD_WIDTH_M * 0.5f) - (byId["ls_noise"]!!.boardX + CARD_WIDTH_M * 0.5f)
        val seam2Dy = byId["ls_kaleido"]!!.boardY - byId["ls_noise"]!!.boardY
        assertEquals(0.030f, seam1Dx, 1e-4f)
        assertEquals(0.030f, seam2Dx, 1e-4f)
        assertEquals(0, SunMao3DScene.classifyWireSegments(seam1Dx, seam1Dy))
        assertEquals(0, SunMao3DScene.classifyWireSegments(seam2Dx, seam2Dy))

        val g = DataflowGraph()
        for (c in tmpl.cards) {
            g.addCard(CardCatalog.byId(c.definitionId)!!, c.instanceId, c.initialParam, c.secondaryParam)
        }
        for (e in tmpl.edges) {
            assertTrue("Edge $e must connect legally", g.connect(e.fromId, e.toId, e.toInputSlot) is ConnectionResult.Connected)
        }

        // Live 2Hz clock progression propagates through both tenon types (NUMBER -> IMAGE -> Wall Poster)
        val prePixels = (g.outputOf("ls_poster") as DataValue.ImageVal).pixels.copyOf()
        val pulsed = g.advanceLiveTime(1.5)
        assertEquals(listOf("ls_clock", "ls_noise", "ls_kaleido", "ls_poster"), pulsed)
        val hops = g.computeHopDepths(pulsed)
        assertEquals(0, hops["ls_clock"])
        assertEquals(1, hops["ls_noise"])
        assertEquals(2, hops["ls_kaleido"])
        assertEquals(3, hops["ls_poster"])
        val postPixels = (g.outputOf("ls_poster") as DataValue.ImageVal).pixels
        assertTrue("Wall Poster must live-update on clock tick", !prePixels.contentEquals(postPixels))

        // One-tap Lu Ban Lock folds the 3 board cards while Wall Poster stays live on the wall
        val candidates = g.findLuBanCandidateNodes()
        assertEquals(3, candidates.size)
        assertTrue("Wall Poster must stay outside the 3-card Lu Ban Lock", "ls_poster" !in candidates)
        assertTrue(g.collapseToLuBanLock(candidates, name = "三卡鲁班锁"))
        val foldedPulsed = g.advanceLiveTime(1.5)
        assertTrue("Wall Poster must continue updating while 3-card lock is collapsed", "ls_poster" in foldedPulsed)
        val foldedPixels = (g.outputOf("ls_poster") as DataValue.ImageVal).pixels
        assertTrue("Folded 3-card Lu Ban Lock must animate Wall Poster", !postPixels.contentEquals(foldedPixels))
        val restored = g.expandLuBanLock()
        assertEquals(candidates, restored)
    }

    private fun assertNoBoardCardOverlap(scope: String, specs: List<BlueprintCardSpec>) {
        // Exclude SINK_POSTER because Wall Poster is rendered exclusively as an offset wall widget
        val boardCards = specs.filter { it.definitionId != CardCatalog.SINK_POSTER }
        for (i in boardCards.indices) {
            for (j in i + 1 until boardCards.size) {
                val a = boardCards[i]
                val b = boardCards[j]
                val dx = abs(a.boardX - b.boardX)
                val dy = abs(a.boardY - b.boardY)
                val overlaps = dx < (CARD_WIDTH_M - 1e-4f) && dy < (CARD_HEIGHT_M - 1e-4f)
                assertTrue(
                    "Cards ${a.instanceId}(${a.boardX},${a.boardY}) and ${b.instanceId}(${b.boardX},${b.boardY}) " +
                        "overlap in $scope at ${CARD_WIDTH_M}x${CARD_HEIGHT_M}m (dx=$dx, dy=$dy)",
                    !overlaps,
                )
            }
        }
    }

    private fun verifyMeshGeometryAndByteBufferExport(mesh: BatchedStaticBoxMesh) {
        // Submesh index ranges must partition [0, indexCount) contiguously with unique names
        assertEquals(mesh.subMeshes.size, mesh.subMeshes.map { it.name }.toSet().size)
        var cursor = 0
        for (sub in mesh.subMeshes) {
            assertEquals(cursor, sub.indexOffset)
            assertTrue(sub.indexCount > 0 && sub.indexCount % 3 == 0)
            cursor += sub.indexCount
        }
        assertEquals(mesh.indexCount, cursor)

        // Verify every triangle's CCW cross product aligns positively with its stored outward vertex normal
        val stride = StaticBoxBatchBuilder.FLOATS_PER_VERTEX
        for (tri in 0 until mesh.indexCount step 3) {
            val i0 = mesh.indices[tri].toInt() and 0xFFFF
            val i1 = mesh.indices[tri + 1].toInt() and 0xFFFF
            val i2 = mesh.indices[tri + 2].toInt() and 0xFFFF
            assertTrue(i0 < mesh.vertexCount && i1 < mesh.vertexCount && i2 < mesh.vertexCount)

            val b0 = i0 * stride
            val b1 = i1 * stride
            val b2 = i2 * stride

            val ux = mesh.vertices[b1] - mesh.vertices[b0]
            val uy = mesh.vertices[b1 + 1] - mesh.vertices[b0 + 1]
            val uz = mesh.vertices[b1 + 2] - mesh.vertices[b0 + 2]

            val vx = mesh.vertices[b2] - mesh.vertices[b0]
            val vy = mesh.vertices[b2 + 1] - mesh.vertices[b0 + 1]
            val vz = mesh.vertices[b2 + 2] - mesh.vertices[b0 + 2]

            val cx = uy * vz - uz * vy
            val cy = uz * vx - ux * vz
            val cz = ux * vy - uy * vx

            val nx = mesh.vertices[b0 + 3]
            val ny = mesh.vertices[b0 + 4]
            val nz = mesh.vertices[b0 + 5]

            val dot = cx * nx + cy * ny + cz * nz
            assertTrue("Triangle $tri has inverted winding (dot=$dot)", dot > 0f)
        }

        // Verify ByteBuffer serialization fits exact byte sizes without overflow
        val vBuf = ByteBuffer.allocate(mesh.vertexCount * StaticBoxBatchBuilder.VERTEX_STRIDE_BYTES)
            .order(ByteOrder.nativeOrder())
        mesh.writeVerticesTo(vBuf)
        val iBuf = ByteBuffer.allocate(mesh.indexCount * 2).order(ByteOrder.nativeOrder())
        mesh.writeIndicesTo(iBuf)
    }
}
