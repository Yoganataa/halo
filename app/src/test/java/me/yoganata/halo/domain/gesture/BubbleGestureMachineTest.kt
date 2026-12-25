package me.yoganata.halo.domain.gesture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BubbleGestureMachineTest {

    // 3x density: slop 24px, volume step 48px (16dp).
    private val config = GestureConfig(
        touchSlopPx = 24f,
        holdDurationMs = 400L,
        volumeStepPx = 48f,
    )

    private fun machine() = BubbleGestureMachine(config)

    @Test
    fun `gesture defaults match the tap bloom and hold volume specification`() {
        assertEquals(400L, GestureDefaults.HOLD_DURATION_MS)
        assertEquals(16f, GestureDefaults.VOLUME_STEP_DP, 0f)
    }

    @Test
    fun `tap before the hold fires emits Tap`() {
        val m = machine()
        assertTrue(m.onDown(500f, 1000f, 0L).isEmpty())
        assertTrue(m.onMove(507f, 1004f).isEmpty())
        assertEquals(listOf(GestureEffect.Tap), m.onUp(507f, 1004f))
        assertEquals(GesturePhase.IDLE, m.phase)
    }

    @Test
    fun `moving past touch slop before hold starts dragging and ends the hold timer`() {
        val m = machine()
        m.onDown(500f, 1000f, 0L)
        assertEquals(listOf(GestureEffect.DragStarted(530f, 1000f)), m.onMove(530f, 1000f))
        assertEquals(GesturePhase.DRAGGING, m.phase)
        assertTrue(m.onHoldElapsed(1000L).isEmpty())
        assertEquals(listOf(GestureEffect.DragMoved(560f, 1010f)), m.onMove(560f, 1010f))
        assertEquals(listOf(GestureEffect.DragEnded(600f, 1020f)), m.onUp(600f, 1020f))
        assertEquals(GesturePhase.IDLE, m.phase)
    }

    @Test
    fun `hold fires only at 400ms and opens the volume rail directly`() {
        val m = machine()
        m.onDown(470f, 1010f, 100L)
        m.onMove(480f, 1005f)
        assertTrue(m.onHoldElapsed(499L).isEmpty())
        assertEquals(GesturePhase.PENDING, m.phase)
        assertEquals(listOf(GestureEffect.VolumeStarted), m.onHoldElapsed(500L))
        assertEquals(GesturePhase.VOLUME, m.phase)
    }

    @Test
    fun `releasing while holding volume ends it without emitting a tap`() {
        val m = machine()
        m.onDown(500f, 1000f, 0L)
        assertEquals(listOf(GestureEffect.VolumeStarted), m.onHoldElapsed(400L))
        assertEquals(listOf(GestureEffect.VolumeEnded), m.onUp(500f, 1000f))
        assertEquals(GesturePhase.IDLE, m.phase)
    }

    @Test
    fun `volume anchors at the finger position when the hold fires`() {
        val m = machine()
        m.onDown(500f, 1000f, 0L)
        // Still inside the 24px touch slop, so the hold still fires at the drifted Y.
        m.onMove(510f, 1015f)
        assertEquals(listOf(GestureEffect.VolumeStarted), m.onHoldElapsed(400L))
        // 47px above the 1015 anchor is not a full 16dp step yet.
        assertTrue(m.onMove(500f, 968f).isEmpty())
        assertEquals(listOf(GestureEffect.VolumeStep(1)), m.onMove(500f, 967f))
    }

    @Test
    fun `volume steps one per 16dp vertical with reversal and release catching up`() {
        val m = machine()
        m.onDown(500f, 1000f, 0L)
        m.onHoldElapsed(400L)
        // Anchor is y=1000. Move up 47px: no full 48px step yet.
        assertTrue(m.onMove(500f, 953f).isEmpty())
        assertEquals(listOf(GestureEffect.VolumeStep(1)), m.onMove(500f, 952f))
        assertEquals(listOf(GestureEffect.VolumeStep(1)), m.onMove(500f, 904f))
        assertEquals(listOf(GestureEffect.VolumeStep(1)), m.onMove(500f, 856f))
        // Horizontal movement has no effect.
        assertTrue(m.onMove(250f, 856f).isEmpty())
        // Moving down one step reverses once.
        assertEquals(listOf(GestureEffect.VolumeStep(-1)), m.onMove(500f, 904f))
        // Release at y=952 is one step above the anchor, so one more step down from the last emitted 2.
        assertEquals(
            listOf(GestureEffect.VolumeStep(-1), GestureEffect.VolumeEnded),
            m.onUp(500f, 952f),
        )
        assertEquals(GesturePhase.IDLE, m.phase)
    }

    @Test
    fun `volume down below the anchor emits negative steps`() {
        val m = machine()
        m.onDown(500f, 1000f, 0L)
        m.onHoldElapsed(400L)
        assertEquals(listOf(GestureEffect.VolumeStep(-1)), m.onMove(500f, 1048f))
        assertEquals(listOf(GestureEffect.VolumeStep(-2)), m.onMove(500f, 1144f))
        assertEquals(
            listOf(GestureEffect.VolumeStep(3), GestureEffect.VolumeEnded),
            m.onUp(500f, 1000f),
        )
    }

    @Test
    fun `volume step delta can be larger than one for a fast move`() {
        val m = machine()
        m.onDown(500f, 1000f, 0L)
        m.onHoldElapsed(400L)
        assertEquals(listOf(GestureEffect.VolumeStep(3)), m.onMove(500f, 856f))
        assertEquals(listOf(GestureEffect.VolumeStep(-3), GestureEffect.VolumeEnded), m.onUp(500f, 1000f))
    }

    @Test
    fun `cancel reports the right cleanup for every phase`() {
        val idle = machine()
        assertTrue(idle.onCancel().isEmpty())

        val pending = machine()
        pending.onDown(500f, 1000f, 0L)
        assertEquals(listOf(GestureEffect.Cancelled), pending.onCancel())
        assertEquals(GesturePhase.IDLE, pending.phase)

        val dragging = machine()
        dragging.onDown(500f, 1000f, 0L)
        dragging.onMove(540f, 1000f)
        assertEquals(listOf(GestureEffect.DragCancelled), dragging.onCancel())
        assertEquals(GesturePhase.IDLE, dragging.phase)

        val volume = machine()
        volume.onDown(500f, 1000f, 0L)
        volume.onHoldElapsed(400L)
        volume.onMove(500f, 904f)
        assertEquals(listOf(GestureEffect.VolumeEnded), volume.onCancel())
        assertEquals(GesturePhase.IDLE, volume.phase)
    }

    @Test
    fun `pending touch cancel does not emit a tap`() {
        val m = machine()
        m.onDown(500f, 1000f, 0L)
        assertEquals(listOf(GestureEffect.Cancelled), m.onCancel())
        assertEquals(GesturePhase.IDLE, m.phase)
    }
}
