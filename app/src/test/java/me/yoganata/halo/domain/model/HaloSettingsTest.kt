package me.yoganata.halo.domain.model

import me.yoganata.halo.domain.bloom.BloomActionId
import me.yoganata.halo.domain.bloom.BloomDefaults
import org.junit.Assert.assertEquals
import org.junit.Test

class HaloSettingsTest {

    @Test
    fun `default idle opacity is 35 percent`() {
        assertEquals(0.35f, BubbleDefaults.DEFAULT_IDLE_OPACITY, 0.0001f)
        assertEquals(0.35f, HaloSettings().idleOpacity, 0.0001f)
    }

    @Test
    fun `idle timing matches xiaomi dim and retract delays`() {
        assertEquals(1_500L, BubbleDefaults.IDLE_FADE_DELAY_MS)
        assertEquals(3_000L, BubbleDefaults.IDLE_RETRACT_DELAY_MS)
        assertEquals(300, BubbleDefaults.SIDEKICK_SLIDE_DURATION_MS)
    }

    @Test
    fun `root mode is off by default`() {
        assertEquals(false, HaloSettings().rootModeEnabled)
    }

    @Test
    fun `boot start is opt in and app shortcut has no package by default`() {
        assertEquals(false, HaloSettings().startOnBoot)
        assertEquals(null, HaloSettings().openAppPackage)
    }

    @Test
    fun `app shortcut package is trimmed and blank becomes null`() {
        assertEquals("com.example.app", HaloSettings(openAppPackage = "  com.example.app  ").normalized().openAppPackage)
        assertEquals(null, HaloSettings(openAppPackage = "   ").normalized().openAppPackage)
        assertEquals(null, HaloSettings(openAppPackage = "").normalized().openAppPackage)
    }

    @Test
    fun `bloom actions default to the five standard actions`() {
        assertEquals(BloomDefaults.DEFAULT_ACTIONS, HaloSettings().bloomActions)
        assertEquals(5, HaloSettings().bloomActions.size)
        assertEquals(BloomActionId.VOLUME_PANEL, HaloSettings().bloomActions.last())
    }

    @Test
    fun `settings normalization repairs bloom actions`() {
        val duplicated = HaloSettings(
            bloomActions = listOf(BloomActionId.SCREENSHOT, BloomActionId.SCREENSHOT),
        ).normalized()
        assertEquals(listOf(BloomActionId.SCREENSHOT), duplicated.bloomActions)

        val empty = HaloSettings(bloomActions = emptyList()).normalized()
        assertEquals(BloomDefaults.DEFAULT_ACTIONS, empty.bloomActions)

        val capped = HaloSettings(bloomActions = BloomActionId.entries.toList()).normalized()
        assertEquals(BloomDefaults.MAX_ACTIONS, capped.bloomActions.size)
        assertEquals(BloomActionId.entries.take(BloomDefaults.MAX_ACTIONS), capped.bloomActions)
    }

    @Test
    fun `idle opacity is clamped between 15 and 100 percent`() {
        assertEquals(0.15f, BubbleDefaults.clampIdleOpacity(0.01f), 0.0001f)
        assertEquals(0.15f, BubbleDefaults.clampIdleOpacity(-1f), 0.0001f)
        assertEquals(0.42f, BubbleDefaults.clampIdleOpacity(0.42f), 0.0001f)
        assertEquals(1.0f, BubbleDefaults.clampIdleOpacity(1.7f), 0.0001f)
    }

    @Test
    fun `non finite idle opacity falls back to the default`() {
        assertEquals(0.35f, BubbleDefaults.clampIdleOpacity(Float.NaN), 0.0001f)
        assertEquals(0.35f, BubbleDefaults.clampIdleOpacity(Float.POSITIVE_INFINITY), 0.0001f)
    }

    @Test
    fun `stored side names are parsed defensively`() {
        assertEquals(BubbleSide.LEFT, BubbleSide.fromStorage("LEFT"))
        assertEquals(BubbleSide.RIGHT, BubbleSide.fromStorage("RIGHT"))
        assertEquals(BubbleSide.RIGHT, BubbleSide.fromStorage("left"))
        assertEquals(BubbleSide.RIGHT, BubbleSide.fromStorage(null))
        assertEquals(BubbleSide.RIGHT, BubbleSide.fromStorage("garbage"))
    }

    @Test
    fun `settings normalization fixes both opacity and anchor`() {
        val raw = HaloSettings(
            idleOpacity = 3f,
            bubbleAnchor = BubbleAnchor(BubbleSide.LEFT, Float.NaN),
        )
        val normalized = raw.normalized()

        assertEquals(1f, normalized.idleOpacity, 0.0001f)
        assertEquals(BubbleSide.LEFT, normalized.bubbleAnchor.side)
        assertEquals(BubbleDefaults.DEFAULT_Y_FRACTION, normalized.bubbleAnchor.yFraction, 0.0001f)
    }
}
