package me.yoganata.halo.domain.bloom

import me.yoganata.halo.domain.bloom.BloomActionId.ASSISTANT
import me.yoganata.halo.domain.bloom.BloomActionId.FLASHLIGHT
import me.yoganata.halo.domain.bloom.BloomActionId.LOCK_SCREEN
import me.yoganata.halo.domain.bloom.BloomActionId.NOTIFICATION_PANEL
import me.yoganata.halo.domain.bloom.BloomActionId.OPEN_APP
import me.yoganata.halo.domain.bloom.BloomActionId.SCREENSHOT
import me.yoganata.halo.domain.bloom.BloomActionId.SCREEN_RECORD
import me.yoganata.halo.domain.bloom.BloomActionId.VOICE_RECORD
import me.yoganata.halo.domain.bloom.BloomActionId.VOLUME_PANEL
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BloomActionPolicyTest {

    @Test
    fun `defaults keep five actions and every action is listed once`() {
        assertEquals(5, BloomDefaults.DEFAULT_ACTIONS.size)
        assertEquals(VOLUME_PANEL, BloomDefaults.DEFAULT_ACTIONS.last())
        assertEquals(
            BloomActionId.entries.toSet(),
            (BloomDefaults.DEFAULT_ACTIONS + BloomDefaults.OPTIONAL_ACTIONS).toSet(),
        )
        assertEquals(
            BloomActionId.entries.size,
            BloomDefaults.DEFAULT_ACTIONS.size + BloomDefaults.OPTIONAL_ACTIONS.size,
        )
        assertEquals(BloomDefaults.DEFAULT_ACTIONS, BloomActionPolicy.normalize(emptyList()))
    }

    @Test
    fun `normalize removes duplicates caps at five and falls back to defaults`() {
        val raw = listOf(SCREENSHOT, SCREENSHOT, LOCK_SCREEN, FLASHLIGHT, NOTIFICATION_PANEL, OPEN_APP)
        assertEquals(
            listOf(SCREENSHOT, LOCK_SCREEN, FLASHLIGHT, NOTIFICATION_PANEL, OPEN_APP),
            BloomActionPolicy.normalize(raw),
        )
        assertEquals(BloomDefaults.DEFAULT_ACTIONS, BloomActionPolicy.normalize(emptyList()))
    }

    @Test
    fun `parse storage keeps order and ignores invalid tokens`() {
        val value = "open_app, SCREENSHOT, garbage, lock_screen, OPEN_APP"
        assertEquals(
            listOf(OPEN_APP, SCREENSHOT, LOCK_SCREEN),
            BloomActionPolicy.parseStorage(value),
        )
        assertEquals(BloomDefaults.DEFAULT_ACTIONS, BloomActionPolicy.parseStorage(null))
        assertEquals(BloomDefaults.DEFAULT_ACTIONS, BloomActionPolicy.parseStorage(""))
        assertEquals(BloomDefaults.DEFAULT_ACTIONS, BloomActionPolicy.parseStorage("garbage, nope"))
    }

    @Test
    fun `storage value round trips and normalizes`() {
        val chosen = listOf(FLASHLIGHT, SCREEN_RECORD, LOCK_SCREEN)
        val stored = BloomActionPolicy.storageValue(chosen)
        assertEquals("FLASHLIGHT,SCREEN_RECORD,LOCK_SCREEN", stored)
        assertEquals(chosen, BloomActionPolicy.parseStorage(stored))
        assertEquals(
            BloomDefaults.DEFAULT_ACTIONS,
            BloomActionPolicy.parseStorage(BloomActionPolicy.storageValue(emptyList())),
        )
    }

    @Test
    fun `toggle adds available action only when a slot is free`() {
        val full = BloomDefaults.DEFAULT_ACTIONS
        assertEquals(full, BloomActionPolicy.toggle(full, FLASHLIGHT))
        val four = full.take(4)
        assertTrue(BloomActionPolicy.canAdd(four))
        val five = BloomActionPolicy.toggle(four, FLASHLIGHT)
        assertEquals(List(5) { i -> if (i == 4) FLASHLIGHT else four[i] }, five)
        assertFalse(BloomActionPolicy.canAdd(five))
        val three = listOf(SCREENSHOT, SCREEN_RECORD, VOICE_RECORD)
        assertEquals(three + FLASHLIGHT, BloomActionPolicy.toggle(three, FLASHLIGHT))
        assertFalse(BloomActionPolicy.canAdd(full))
    }

    @Test
    fun `toggle removes actions but keeps at least one`() {
        val one = listOf(FLASHLIGHT)
        assertEquals(one, BloomActionPolicy.toggle(one, FLASHLIGHT))
        assertFalse(BloomActionPolicy.canRemove(one))
        val two = listOf(FLASHLIGHT, LOCK_SCREEN)
        assertEquals(listOf(LOCK_SCREEN), BloomActionPolicy.toggle(two, FLASHLIGHT))
        assertEquals(listOf(FLASHLIGHT), BloomActionPolicy.toggle(two, LOCK_SCREEN))
        assertTrue(BloomActionPolicy.canRemove(two))
    }

    @Test
    fun `move swaps with neighbor and stops at boundaries`() {
        val actions = listOf(SCREENSHOT, SCREEN_RECORD, VOICE_RECORD, ASSISTANT, VOLUME_PANEL)
        assertEquals(
            listOf(SCREEN_RECORD, SCREENSHOT, VOICE_RECORD, ASSISTANT, VOLUME_PANEL),
            BloomActionPolicy.move(actions, SCREENSHOT, 1),
        )
        assertEquals(
            listOf(SCREENSHOT, VOICE_RECORD, SCREEN_RECORD, ASSISTANT, VOLUME_PANEL),
            BloomActionPolicy.move(actions, SCREEN_RECORD, 1),
        )
        assertEquals(
            listOf(SCREENSHOT, SCREEN_RECORD, VOICE_RECORD, VOLUME_PANEL, ASSISTANT),
            BloomActionPolicy.move(actions, VOLUME_PANEL, -1),
        )
        assertEquals(actions, BloomActionPolicy.move(actions, SCREENSHOT, -1))
        assertEquals(actions, BloomActionPolicy.move(actions, VOLUME_PANEL, 1))
        assertEquals(actions, BloomActionPolicy.move(actions, FLASHLIGHT, 1))
        assertEquals(actions, BloomActionPolicy.move(actions, SCREENSHOT, 0))
    }

    @Test
    fun `normalize keeps the first five actions in order`() {
        val all = BloomActionId.entries.toList()
        assertEquals(all.take(5), BloomActionPolicy.normalize(all))
    }
}
