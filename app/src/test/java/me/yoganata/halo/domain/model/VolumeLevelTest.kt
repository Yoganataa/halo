package me.yoganata.halo.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test

class VolumeLevelTest {

    @Test
    fun `media volume fraction and percent follow the current level`() {
        val level = VolumeLevel(level = 8, maxLevel = 16)
        assertEquals(0.5f, level.fraction, 0.0001f)
        assertEquals(50, level.percent)
    }

    @Test
    fun `percent is rounded to the nearest whole number`() {
        assertEquals(53, VolumeLevel(level = 8, maxLevel = 15).percent)
        assertEquals(71, VolumeLevel(level = 71, maxLevel = 100).percent)
    }

    @Test
    fun `zero or negative max volume is treated as zero instead of dividing by zero`() {
        assertEquals(0f, VolumeLevel(level = 5, maxLevel = 0).fraction, 0.0001f)
        assertEquals(0, VolumeLevel(level = 5, maxLevel = -3).percent)
    }

    @Test
    fun `out of range levels clamp to zero and one hundred percent`() {
        assertEquals(0f, VolumeLevel(level = -4, maxLevel = 15).fraction, 0.0001f)
        assertEquals(1f, VolumeLevel(level = 99, maxLevel = 15).fraction, 0.0001f)
        assertEquals(100, VolumeLevel(level = 99, maxLevel = 15).percent)
    }

    @Test
    fun `muted stream renders as zero even when the stored level is higher`() {
        val muted = VolumeLevel(level = 12, maxLevel = 15, isMuted = true)
        assertEquals(0f, muted.fraction, 0.0001f)
        assertEquals(0, muted.percent)
    }
}
