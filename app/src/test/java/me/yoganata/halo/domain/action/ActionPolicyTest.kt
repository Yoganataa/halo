package me.yoganata.halo.domain.action

import me.yoganata.halo.domain.bloom.BloomActionId
import me.yoganata.halo.domain.bloom.BloomDefaults
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ActionPolicyTest {

    @Test
    fun `root backend is used only for root-capable actions when granted and enabled`() {
        ActionPolicy.ROOT_CAPABLE_ACTIONS.forEach { action ->
            assertEquals(
                ActionBackend.ROOT,
                ActionPolicy.backendFor(action, rootModeEnabled = true, rootStatus = RootStatus.GRANTED),
            )
        }
        assertEquals(
            ActionBackend.STANDARD,
            ActionPolicy.backendFor(BloomActionId.SCREENSHOT, rootModeEnabled = true, rootStatus = RootStatus.UNKNOWN),
        )
        assertEquals(
            ActionBackend.STANDARD,
            ActionPolicy.backendFor(BloomActionId.SCREENSHOT, rootModeEnabled = true, rootStatus = RootStatus.UNAVAILABLE),
        )
        assertEquals(
            ActionBackend.STANDARD,
            ActionPolicy.backendFor(BloomActionId.SCREENSHOT, rootModeEnabled = false, rootStatus = RootStatus.GRANTED),
        )
    }

    @Test
    fun `recording, assistant, flashlight, open app and volume panel always use the standard backend`() {
        val nonRootActions = listOf(
            BloomActionId.SCREEN_RECORD,
            BloomActionId.VOICE_RECORD,
            BloomActionId.ASSISTANT,
            BloomActionId.FLASHLIGHT,
            BloomActionId.OPEN_APP,
            BloomActionId.VOLUME_PANEL,
        )
        nonRootActions.forEach { action ->
            assertFalse(action in ActionPolicy.ROOT_CAPABLE_ACTIONS)
            assertEquals(
                ActionBackend.STANDARD,
                ActionPolicy.backendFor(action, rootModeEnabled = true, rootStatus = RootStatus.GRANTED),
            )
        }
    }

    @Test
    fun `accessibility is required only for standard system actions`() {
        assertEquals(
            ActionPermission.ACCESSIBILITY,
            ActionPolicy.requiredPermission(BloomActionId.SCREENSHOT, ActionBackend.STANDARD),
        )
        assertEquals(
            ActionPermission.ACCESSIBILITY,
            ActionPolicy.requiredPermission(BloomActionId.LOCK_SCREEN, ActionBackend.STANDARD),
        )
        assertEquals(
            ActionPermission.ACCESSIBILITY,
            ActionPolicy.requiredPermission(BloomActionId.NOTIFICATION_PANEL, ActionBackend.STANDARD),
        )
        assertNull(ActionPolicy.requiredPermission(BloomActionId.SCREENSHOT, ActionBackend.ROOT))
        assertNull(ActionPolicy.requiredPermission(BloomActionId.LOCK_SCREEN, ActionBackend.ROOT))
        assertNull(ActionPolicy.requiredPermission(BloomActionId.NOTIFICATION_PANEL, ActionBackend.ROOT))
        assertEquals(
            ActionPermission.SCREEN_CAPTURE,
            ActionPolicy.requiredPermission(BloomActionId.SCREEN_RECORD, ActionBackend.STANDARD),
        )
        assertEquals(
            ActionPermission.MICROPHONE,
            ActionPolicy.requiredPermission(BloomActionId.VOICE_RECORD, ActionBackend.STANDARD),
        )
        assertNull(ActionPolicy.requiredPermission(BloomActionId.ASSISTANT, ActionBackend.STANDARD))
        assertNull(ActionPolicy.requiredPermission(BloomActionId.FLASHLIGHT, ActionBackend.STANDARD))
        assertNull(ActionPolicy.requiredPermission(BloomActionId.OPEN_APP, ActionBackend.STANDARD))
        assertNull(ActionPolicy.requiredPermission(BloomActionId.VOLUME_PANEL, ActionBackend.STANDARD))
    }

    @Test
    fun `legacy storage permission is only needed on API 28`() {
        assertTrue(
            ActionPolicy.needsLegacyStoragePermission(BloomActionId.VOICE_RECORD, ActionBackend.STANDARD, 28),
        )
        assertTrue(
            ActionPolicy.needsLegacyStoragePermission(BloomActionId.SCREEN_RECORD, ActionBackend.STANDARD, 28),
        )
        assertTrue(
            ActionPolicy.needsLegacyStoragePermission(BloomActionId.SCREENSHOT, ActionBackend.ROOT, 28),
        )
        assertFalse(
            ActionPolicy.needsLegacyStoragePermission(BloomActionId.SCREENSHOT, ActionBackend.STANDARD, 28),
        )
        assertFalse(
            ActionPolicy.needsLegacyStoragePermission(BloomActionId.SCREEN_RECORD, ActionBackend.STANDARD, 29),
        )
        assertFalse(
            ActionPolicy.needsLegacyStoragePermission(BloomActionId.VOICE_RECORD, ActionBackend.STANDARD, 29),
        )
        assertFalse(
            ActionPolicy.needsLegacyStoragePermission(BloomActionId.SCREENSHOT, ActionBackend.ROOT, 29),
        )
    }

    @Test
    fun `default bloom actions keep five slots with system volume as the fifth`() {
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
        assertEquals(
            listOf(
                BloomActionId.LOCK_SCREEN,
                BloomActionId.FLASHLIGHT,
                BloomActionId.NOTIFICATION_PANEL,
                BloomActionId.OPEN_APP,
            ),
            BloomDefaults.OPTIONAL_ACTIONS,
        )
        assertEquals(BloomActionId.entries.toSet(), (BloomDefaults.DEFAULT_ACTIONS + BloomDefaults.OPTIONAL_ACTIONS).toSet())
    }
}
