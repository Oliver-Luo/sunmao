package com.oliverluo.sunmao

import com.oliverluo.sunmao.audio.SunMaoAudio
import com.oliverluo.sunmao.graph.ApprenticeBlueprints
import com.oliverluo.sunmao.graph.BlueprintCardSpec
import com.oliverluo.sunmao.graph.CardCatalog
import com.oliverluo.sunmao.graph.PortType
import com.oliverluo.sunmao.scene.BatchedStaticBoxMesh
import com.oliverluo.sunmao.scene.CARD_HEIGHT_M
import com.oliverluo.sunmao.scene.CARD_WIDTH_M
import com.oliverluo.sunmao.scene.StaticBoxBatchBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.abs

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
