package me.yoganata.halo.domain.bubble

import me.yoganata.halo.domain.model.BubbleAnchor
import me.yoganata.halo.domain.model.BubbleDefaults
import me.yoganata.halo.domain.model.BubbleSide
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BubbleGeometryTest {

    // 360dp-wide screen at 3x density, 56dp bubble (168px), 8dp margin (24px).
    private val bounds = BubbleBounds(
        screenWidthPx = 1080,
        screenHeightPx = 2400,
        topInsetPx = 80,
        bottomInsetPx = 120,
        bubbleSizePx = 168,
        edgeMarginPx = 24,
    )

    // half = 84, minX = 108, maxX = 972, minY = 188, maxY = 2172
    private val tolerance = 0.001f

    @Test
    fun `right anchor docks at the right edge and interpolates vertically`() {
        val center = BubbleGeometry.centerFor(BubbleAnchor(BubbleSide.RIGHT, 0.5f), bounds)
        assertEquals(972f, center.x, tolerance)
        assertEquals(1180f, center.y, tolerance)
    }

    @Test
    fun `left anchor docks at the left edge`() {
        val center = BubbleGeometry.centerFor(BubbleAnchor(BubbleSide.LEFT, 0f), bounds)
        assertEquals(108f, center.x, tolerance)
        assertEquals(188f, center.y, tolerance)
    }

    @Test
    fun `fraction one sits above the bottom inset`() {
        val center = BubbleGeometry.centerFor(BubbleAnchor(BubbleSide.RIGHT, 1f), bounds)
        assertEquals(2172f, center.y, tolerance)
    }

    @Test
    fun `clamp keeps the bubble inside status bar and navigation bar`() {
        val tooHigh = BubbleGeometry.clampCenter(BubblePoint(500f, -400f), bounds)
        val tooLow = BubbleGeometry.clampCenter(BubblePoint(500f, 99_000f), bounds)
        val tooFarLeft = BubbleGeometry.clampCenter(BubblePoint(-300f, 1000f), bounds)
        val tooFarRight = BubbleGeometry.clampCenter(BubblePoint(5000f, 1000f), bounds)

        assertEquals(188f, tooHigh.y, tolerance)
        assertEquals(2172f, tooLow.y, tolerance)
        assertEquals(108f, tooFarLeft.x, tolerance)
        assertEquals(972f, tooFarRight.x, tolerance)
    }

    @Test
    fun `releasing a drag snaps to the nearest edge`() {
        val nearLeft = BubbleGeometry.anchorFor(BubblePoint(300f, 1000f), bounds)
        val nearRight = BubbleGeometry.anchorFor(BubblePoint(800f, 1000f), bounds)

        assertEquals(BubbleSide.LEFT, nearLeft.side)
        assertEquals(BubbleSide.RIGHT, nearRight.side)
    }

    @Test
    fun `side kick window docks flush at the anchored edge with the same vertical centre`() {
        val right = BubbleGeometry.sideKickTopLeft(
            center = BubblePoint(972f, 1180f),
            side = BubbleSide.RIGHT,
            screenWidthPx = 1080,
            widthPx = 144,
            heightPx = 150,
        )
        assertEquals(936f, right.x, tolerance)
        assertEquals(1105f, right.y, tolerance)

        val left = BubbleGeometry.sideKickTopLeft(
            center = BubblePoint(108f, 500f),
            side = BubbleSide.LEFT,
            screenWidthPx = 1080,
            widthPx = 144,
            heightPx = 150,
        )
        assertEquals(0f, left.x, tolerance)
        assertEquals(425f, left.y, tolerance)
    }

    @Test
    fun `center position ties snap to left`() {
        val middle = BubbleGeometry.anchorFor(BubblePoint(540f, 1000f), bounds)
        assertEquals(BubbleSide.LEFT, middle.side)
    }

    @Test
    fun `anchor round trip restores the clamped center`() {
        val dragged = BubblePoint(250f, 1000f)
        val anchor = BubbleGeometry.anchorFor(dragged, bounds)
        val restored = BubbleGeometry.centerFor(anchor, bounds)

        assertEquals(BubbleSide.LEFT, anchor.side)
        assertEquals(108f, restored.x, tolerance)
        assertEquals(1000f, restored.y, tolerance)
    }

    @Test
    fun `anchor fraction is relative to the usable vertical range`() {
        val anchor = BubbleGeometry.anchorFor(BubblePoint(108f, 1180f), bounds)
        assertEquals(0.5f, anchor.yFraction, tolerance)
    }

    @Test
    fun `drag outside the screen is clamped before choosing an anchor`() {
        val belowScreen = BubbleGeometry.anchorFor(BubblePoint(900f, 50_000f), bounds)
        assertEquals(BubbleSide.RIGHT, belowScreen.side)
        assertEquals(1f, belowScreen.yFraction, tolerance)
    }

    @Test
    fun `top left subtracts half the bubble size`() {
        val topLeft = BubbleGeometry.topLeft(BubblePoint(972f, 1180f), 168)
        assertEquals(888f, topLeft.x, tolerance)
        assertEquals(1096f, topLeft.y, tolerance)
    }

    @Test
    fun `degenerate tiny screen collapses instead of throwing`() {
        val tiny = BubbleBounds(
            screenWidthPx = 40,
            screenHeightPx = 60,
            topInsetPx = 10,
            bottomInsetPx = 10,
            bubbleSizePx = 168,
            edgeMarginPx = 24,
        )
        val center = BubbleGeometry.centerFor(BubbleAnchor(BubbleSide.RIGHT, 0.5f), tiny)

        assertEquals(tiny.minCenterX, center.x, tolerance)
        assertEquals(tiny.minCenterY, center.y, tolerance)
        assertTrue(tiny.maxCenterX >= tiny.minCenterX)
        assertTrue(tiny.maxCenterY >= tiny.minCenterY)
    }

    @Test
    fun `non finite coordinates fall back to the top left limit`() {
        val center = BubbleGeometry.clampCenter(BubblePoint(Float.NaN, Float.POSITIVE_INFINITY), bounds)
        assertEquals(bounds.minCenterX, center.x, tolerance)
        assertEquals(bounds.minCenterY, center.y, tolerance)
    }

    @Test
    fun `non finite anchor fraction uses the default and out of range values clamp`() {
        val defaults = BubbleDefaults.DEFAULT_Y_FRACTION
        assertEquals(defaults, BubbleAnchor(BubbleSide.RIGHT, Float.NaN).normalized().yFraction, tolerance)
        assertEquals(0f, BubbleAnchor(BubbleSide.LEFT, -3f).normalized().yFraction, tolerance)
        assertEquals(1f, BubbleAnchor(BubbleSide.LEFT, 3f).normalized().yFraction, tolerance)
    }
}
