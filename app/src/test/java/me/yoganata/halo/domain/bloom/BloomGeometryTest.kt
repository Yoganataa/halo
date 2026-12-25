package me.yoganata.halo.domain.bloom

import me.yoganata.halo.domain.bubble.BubbleBounds
import me.yoganata.halo.domain.bubble.BubblePoint
import me.yoganata.halo.domain.model.BubbleSide
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot

class BloomGeometryTest {

    // 360dp wide, 3x density: Quick Ball radius 95.25dp = 285.75px, icon radius 26dp = 78px.
    private val bounds = BubbleBounds(
        screenWidthPx = 1080,
        screenHeightPx = 1800,
        topInsetPx = 80,
        bottomInsetPx = 120,
        bubbleSizePx = 150,
        edgeMarginPx = 24,
    )
    private val radius = 285.75f
    private val iconRadius = 78f
    private val edgeMargin = 24f
    private val gaugeInset = 0f
    private val gaugeHalfWidth = 60f
    private val gaugeHalfHeight = 300f
    private val windowPadding = 24f

    private fun layoutAt(bubbleCenter: BubblePoint, side: BubbleSide, count: Int = 5) =
        BloomGeometry.layout(
            bubbleCenter = bubbleCenter,
            side = side,
            bounds = bounds,
            actionCount = count,
            radiusPx = radius,
            iconRadiusPx = iconRadius,
            edgeMarginPx = edgeMargin,
            gaugeInsetPx = gaugeInset,
            gaugeHalfWidthPx = gaugeHalfWidth,
            gaugeHalfHeightPx = gaugeHalfHeight,
        )

    private fun windowFor(layout: BloomLayout) = BloomGeometry.windowBounds(
        layout = layout,
        gaugeHalfWidthPx = gaugeHalfWidth,
        gaugeHalfHeightPx = gaugeHalfHeight,
        iconRadiusPx = iconRadius,
        paddingPx = windowPadding,
        screenWidthPx = bounds.screenWidthPx,
        screenHeightPx = bounds.screenHeightPx,
    )

    @Test
    fun `bloom defaults match the Quick Ball specification`() {
        assertEquals(5, BloomDefaults.MAX_ACTIONS)
        assertEquals(95.25f, BloomDefaults.ACTION_RADIUS_DP, 0f)
        assertEquals(26f, BloomDefaults.ICON_RADIUS_DP, 0f)
        assertEquals(34f, BloomDefaults.HIT_RADIUS_DP, 0f)
        assertEquals(
            listOf(
                BloomActionId.SCREENSHOT,
                BloomActionId.SCREEN_RECORD,
                BloomActionId.VOICE_RECORD,
                BloomActionId.ASSISTANT,
                BloomActionId.VOLUME_PANEL,
            ),
            BloomDefaults.DEFAULT_ACTIONS,
        )
    }

    private fun assertAngles(expected: List<Float>, actual: List<Float>) {
        assertEquals(expected.size, actual.size)
        expected.zip(actual).forEach { (want, got) ->
            assertEquals(want, got, 0.001f)
        }
    }

    @Test
    fun `five actions use the Quick Ball half-circle arc angles`() {
        val angles = BloomGeometry.anglesFor(5)
        assertAngles(listOf(-84.96f, -42.48f, 0f, 42.48f, 84.96f), angles)
        assertEquals(0f, angles.sum(), 0.01f)
    }

    @Test
    fun `four actions use the Quick Ball half-circle arc angles`() {
        val angles = BloomGeometry.anglesFor(4)
        assertAngles(listOf(-79.65f, -26.55f, 26.55f, 79.65f), angles)
        assertEquals(0f, angles.sum(), 0.01f)
    }

    @Test
    fun `fewer actions stay centred on the inward axis and zero stays empty`() {
        assertAngles(listOf(0f), BloomGeometry.anglesFor(1))
        assertAngles(listOf(-53.1f, 53.1f), BloomGeometry.anglesFor(2))
        assertAngles(listOf(-70.8f, 0f, 70.8f), BloomGeometry.anglesFor(3))
        assertEquals(emptyList<Float>(), BloomGeometry.anglesFor(0))
        assertEquals(5, BloomGeometry.anglesFor(9).size)
    }

    @Test
    fun `right bubble fans inward on the 95dp arc with the Quick Ball angles`() {
        val bubble = BubblePoint(972f, 1000f)
        val layout = layoutAt(bubble, BubbleSide.RIGHT, count = 4)
        val pivot = layout.pivot
        assertEquals(bubble.x, pivot.x, 0.01f)
        assertEquals(bubble.y, pivot.y, 0.01f)
        assertEquals(4, layout.targets.size)

        val expectedX = floatArrayOf(920.662f, 716.384f, 716.384f, 920.662f)
        val expectedY = floatArrayOf(718.900f, 872.276f, 1127.724f, 1281.100f)
        layout.targets.forEachIndexed { index, target ->
            assertEquals(index, target.actionIndex)
            assertEquals(expectedX[index], target.center.x, 0.05f)
            assertEquals(expectedY[index], target.center.y, 0.05f)
            assertEquals(radius, hypot(target.center.x - pivot.x, target.center.y - pivot.y), 0.05f)
            val angleFromInward = Math.toDegrees(
                atan2((target.center.y - pivot.y).toDouble(), (pivot.x - target.center.x).toDouble()),
            )
            assertEquals(angleFromInward, target.angleDegrees.toDouble(), 0.01)
        }
    }

    @Test
    fun `five actions fan across the arc inside the window`() {
        val bubble = BubblePoint(972f, 1000f)
        val layout = layoutAt(bubble, BubbleSide.RIGHT)
        assertEquals(5, layout.targets.size)
        layout.targets.forEachIndexed { index, target ->
            assertEquals(index, target.actionIndex)
            assertEquals(radius, hypot(target.center.x - layout.pivot.x, target.center.y - layout.pivot.y), 0.05f)
        }
        assertTrue(layout.targets.first().center.y < layout.pivot.y)
        assertEquals(layout.pivot.y, layout.targets[2].center.y, 0.01f)
        assertTrue(layout.targets.last().center.y > layout.pivot.y)
        val window = windowFor(layout)
        layout.targets.forEach { target ->
            assertTrue(target.center.x - iconRadius >= window.leftPx)
            assertTrue(target.center.x + iconRadius <= window.leftPx + window.widthPx)
            assertTrue(target.center.y - iconRadius >= window.topPx)
            assertTrue(target.center.y + iconRadius <= window.topPx + window.heightPx)
        }
    }

    @Test
    fun `left bubble mirrors the fan horizontally and keeps top and bottom`() {
        val left = layoutAt(BubblePoint(108f, 1000f), BubbleSide.LEFT)
        val right = layoutAt(BubblePoint(972f, 1000f), BubbleSide.RIGHT)
        assertEquals(5, left.targets.size)
        left.targets.zip(right.targets).forEach { (leftTarget, rightTarget) ->
            assertEquals(1080f, leftTarget.center.x + rightTarget.center.x, 0.05f)
            assertEquals(rightTarget.center.y, leftTarget.center.y, 0.05f)
        }
        assertTrue(left.targets.first().center.y < left.pivot.y)
        assertTrue(left.targets.last().center.y > left.pivot.y)
        assertTrue(left.targets.first().center.x > 108f)
    }

    @Test
    fun `pivot shifts down near the top so every disc stays below the safe top`() {
        val bubble = BubblePoint(972f, 188f)
        val layout = layoutAt(bubble, BubbleSide.RIGHT)
        val safeTop = 80f + edgeMargin + iconRadius
        assertTrue(layout.pivot.y > bubble.y)
        assertTrue(layout.targets.all { it.center.y >= safeTop - 0.01f })
        assertEquals(safeTop, layout.targets.minOf { it.center.y }, 0.05f)
        assertEquals(
            radius,
            hypot(layout.targets.first().center.x - layout.pivot.x, layout.targets.first().center.y - layout.pivot.y),
            0.05f,
        )
    }

    @Test
    fun `pivot shifts up near the bottom so every disc stays above the bottom inset`() {
        val bubble = BubblePoint(972f, 1572f)
        val layout = layoutAt(bubble, BubbleSide.RIGHT)
        val safeBottom = 1800f - 120f - edgeMargin - iconRadius
        assertTrue(layout.pivot.y < bubble.y)
        assertTrue(layout.targets.all { it.center.y <= safeBottom + 0.01f })
        assertEquals(safeBottom, layout.targets.maxOf { it.center.y }, 0.05f)
    }

    @Test
    fun `volume rail sits behind the bubble and clamps inside the safe area`() {
        val right = layoutAt(BubblePoint(972f, 1000f), BubbleSide.RIGHT)
        assertEquals(972f, right.gaugeCenter.x, 0.01f)
        assertEquals(1000f, right.gaugeCenter.y, 0.01f)

        val left = layoutAt(BubblePoint(108f, 1000f), BubbleSide.LEFT)
        assertEquals(108f, left.gaugeCenter.x, 0.01f)
        assertEquals(1000f, left.gaugeCenter.y, 0.01f)

        val top = layoutAt(BubblePoint(972f, 188f), BubbleSide.RIGHT)
        assertEquals(80f + edgeMargin + gaugeHalfHeight, top.gaugeCenter.y, 0.01f)

        val bottom = layoutAt(BubblePoint(108f, 1572f), BubbleSide.LEFT)
        assertEquals(1800f - 120f - edgeMargin - gaugeHalfHeight, bottom.gaugeCenter.y, 0.01f)
    }

    @Test
    fun `extreme edge targets stay on the inward side of the vertical axis`() {
        val bubbleTop = BubblePoint(972f, 188f)
        val bubbleBottom = BubblePoint(972f, 1572f)
        listOf(
            bubbleTop to layoutAt(bubbleTop, BubbleSide.RIGHT),
            bubbleBottom to layoutAt(bubbleBottom, BubbleSide.RIGHT),
        ).forEach { (bubble, layout) ->
            layout.targets.forEach { target ->
                val inwardDx = bubble.x - target.center.x
                assertTrue("Quick Ball target crossed to the wrong side of the bubble", inwardDx > 0f)
                val angle = Math.toDegrees(
                    atan2((target.center.y - bubble.y).toDouble(), inwardDx.toDouble()),
                )
                assertTrue("edge target angle $angle is too close to vertical", abs(angle) <= 88.0)
            }
        }
    }

    @Test
    fun `window bounds cover discs rail and pivot and stay on screen`() {
        val layouts = listOf(
            layoutAt(BubblePoint(972f, 1000f), BubbleSide.RIGHT),
            layoutAt(BubblePoint(108f, 1000f), BubbleSide.LEFT),
            layoutAt(BubblePoint(972f, 188f), BubbleSide.RIGHT),
            layoutAt(BubblePoint(972f, 1572f), BubbleSide.RIGHT),
        )
        layouts.forEach { layout ->
            val window = windowFor(layout)
            assertTrue(window.widthPx > 0)
            assertTrue(window.heightPx > 0)
            assertTrue(window.leftPx >= 0)
            assertTrue(window.topPx >= 0)
            assertTrue(window.leftPx + window.widthPx <= bounds.screenWidthPx)
            assertTrue(window.topPx + window.heightPx <= bounds.screenHeightPx)

            val left = window.leftPx.toFloat()
            val top = window.topPx.toFloat()
            val right = left + window.widthPx
            val bottom = top + window.heightPx
            assertTrue(layout.pivot.x in left..right)
            assertTrue(layout.pivot.y in top..bottom)
            assertTrue(layout.gaugeCenter.x - gaugeHalfWidth >= left)
            assertTrue(layout.gaugeCenter.x + gaugeHalfWidth <= right)
            assertTrue(layout.gaugeCenter.y - gaugeHalfHeight >= top)
            assertTrue(layout.gaugeCenter.y + gaugeHalfHeight <= bottom)
            layout.targets.forEach { target ->
                assertTrue(target.center.x - iconRadius >= left)
                assertTrue(target.center.x + iconRadius <= right)
                assertTrue(target.center.y - iconRadius >= top)
                assertTrue(target.center.y + iconRadius <= bottom)
            }
        }
    }

    @Test
    fun `tiny degenerate screen still returns finite targets and a valid window`() {
        val tiny = BubbleBounds(
            screenWidthPx = 80,
            screenHeightPx = 80,
            topInsetPx = 0,
            bottomInsetPx = 0,
            bubbleSizePx = 40,
            edgeMarginPx = 4,
        )
        val layout = BloomGeometry.layout(
            bubbleCenter = BubblePoint(60f, 40f),
            side = BubbleSide.RIGHT,
            bounds = tiny,
            actionCount = 5,
            radiusPx = radius,
            iconRadiusPx = iconRadius,
            edgeMarginPx = 4f,
            gaugeInsetPx = gaugeInset,
            gaugeHalfWidthPx = gaugeHalfWidth,
            gaugeHalfHeightPx = gaugeHalfHeight,
        )
        assertEquals(5, layout.targets.size)
        layout.targets.forEach { target ->
            assertTrue(target.center.x.isFinite())
            assertTrue(target.center.y.isFinite())
        }
        assertTrue(layout.gaugeCenter.x.isFinite())
        assertTrue(layout.gaugeCenter.y.isFinite())
        val window = BloomGeometry.windowBounds(
            layout = layout,
            gaugeHalfWidthPx = gaugeHalfWidth,
            gaugeHalfHeightPx = gaugeHalfHeight,
            iconRadiusPx = iconRadius,
            paddingPx = windowPadding,
            screenWidthPx = 80,
            screenHeightPx = 80,
        )
        assertTrue(window.widthPx in 1..80)
        assertTrue(window.heightPx in 1..80)
        assertEquals(0, window.leftPx)
        assertEquals(0, window.topPx)
    }
}
