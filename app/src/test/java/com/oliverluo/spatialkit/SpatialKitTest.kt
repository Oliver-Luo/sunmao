package com.oliverluo.spatialkit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpatialKitTest {

    @Test
    fun boardLocalAndWorldConversionsRoundTrip() {
        val board = BoardSpec(centerY = 1.50f, baseZ = -1.15f, layerSpacing = 0.04f)
        val pose = PanelPose2D(x = 0.25f, y = -0.10f, layer = 2, rollDeg = 30f)
        val boardPt = board.panelLocalToBoard(pose, 0.12f, -0.05f)
        val localBack = board.boardToPanelLocal(pose, boardPt.x, boardPt.y)
        assertEquals(0.12f, localBack.x, 1e-4f)
        assertEquals(-0.05f, localBack.y, 1e-4f)

        val world = board.boardToWorld(pose, grabLift = true)
        assertEquals(0.25f, world.x, 1e-5f)
        assertEquals(1.40f, world.y, 1e-5f)
        assertEquals(-1.15f + 0.08f + 0.02f, world.z, 1e-5f)
    }

    @Test
    fun rollSnapPrefersCardinalsAndFifteenDegreeSteps() {
        assertEquals(0f, ManipulatorMath.snapRollDeg(4.5f), 1e-4f)
        assertEquals(90f, ManipulatorMath.snapRollDeg(85.2f), 1e-4f)
        assertEquals(-90f, ManipulatorMath.snapRollDeg(-94.9f), 1e-4f)
        assertEquals(180f, ManipulatorMath.snapRollDeg(-176f), 1e-4f)
        assertEquals(30f, ManipulatorMath.snapRollDeg(26f), 1e-4f)
        assertEquals(-45f, ManipulatorMath.snapRollDeg(-41f), 1e-4f)
    }

    @Test
    fun autoLayerLiftsOnOverlapAndDropsWhenClear() {
        val a = PanelRect("A", PanelPose2D(0f, 0f, layer = 0), 0.42f, 0.34f)
        val bOverlapping = PanelRect("B", PanelPose2D(0.15f, 0f, layer = 0), 0.42f, 0.34f)
        assertEquals(1, ManipulatorMath.resolveAutoLayer(bOverlapping, listOf(a)))

        val bClear = PanelRect("B", PanelPose2D(0.55f, 0f, layer = 1), 0.42f, 0.34f)
        assertEquals(0, ManipulatorMath.resolveAutoLayer(bClear, listOf(a)))
    }

    @Test
    fun adjacencyEmitsNearSnapAndDetachLifecycle() {
        val tracker = AdjacencyTracker()
        val a = PanelRect("A", PanelPose2D(0f, 0f, 0, 0f), 0.40f, 0.30f)

        val bNear = PanelRect("B", PanelPose2D(0.46f, 0.01f, 0, 2f), 0.40f, 0.30f)
        val nearEvents = tracker.evaluate(listOf(a, bNear))
        assertTrue(nearEvents.any { it is AdjacencyEvent.Near })

        val bSnap = PanelRect("B", PanelPose2D(0.415f, 0.005f, 0, 4f), 0.40f, 0.30f)
        val snapEvents = tracker.evaluate(listOf(a, bSnap))
        assertTrue(snapEvents.any { it is AdjacencyEvent.Snap })

        val bFar = PanelRect("B", PanelPose2D(0.70f, 0f, 0, 0f), 0.40f, 0.30f)
        val detachEvents = tracker.evaluate(listOf(a, bFar))
        assertTrue(detachEvents.any { it is AdjacencyEvent.Detach })
    }

    @Test
    fun magneticSnapAlignsZeroGapEdgeToEdge() {
        val a = PanelRect("A", PanelPose2D(0f, 0.05f, 0, 0f), 0.40f, 0.30f)
        val b = PanelRect("B", PanelPose2D(0.42f, 0.06f, 0, 4f), 0.40f, 0.30f)
        val snapped = ManipulatorMath.computeMagneticSnapPose(b, listOf(a))
        assertNotNull(snapped)
        assertEquals(0.40f, snapped!!.first.x, 1e-4f)
        assertEquals(0.05f, snapped.first.y, 1e-4f)
        assertEquals(0f, snapped.first.rollDeg, 1e-4f)
    }

    @Test
    fun springConvergesAndRecoilDecays() {
        val spring = SpringPoseState(PanelPose2D(0f, 0f, 0, 0f))
        spring.target = PanelPose2D(0.40f, 0.15f, 0, 45f)
        spring.kickRecoil(1f, 0f, meters = 0.003f)

        var maxRecoil = 0f
        repeat(180) {
            spring.step(1f / 90f)
            if (spring.recoilX > maxRecoil) maxRecoil = spring.recoilX
        }
        assertTrue("Expected visible recoil kick", maxRecoil > 0.001f)
        assertEquals(0.40f, spring.currentX, 1e-3f)
        assertEquals(0.15f, spring.currentY, 1e-3f)
        assertEquals(45f, spring.currentRollDeg, 0.2f)
        assertEquals(0f, spring.recoilX, 1e-3f)
    }
}
