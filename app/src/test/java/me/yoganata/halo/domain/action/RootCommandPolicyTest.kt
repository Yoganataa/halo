package me.yoganata.halo.domain.action

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RootCommandPolicyTest {

    private val cacheDir = "/data/user/0/me.yoganata.halo/cache"

    @Test
    fun `screenshot builds fixed capture and chmod commands for a validated cache path`() {
        val path = RootCommandPolicy.screenshotPath(cacheDir, 123456789L)
        assertEquals("$cacheDir/halo_screenshot_123456789.png", path)
        assertEquals(
            listOf(
                "screencap -p '$path'",
                "chmod 644 '$path'",
            ),
            RootCommandPolicy.buildCommands(RootCommand.Screenshot(path), cacheDir),
        )
    }

    @Test
    fun `screenshot rejects paths outside the cache directory or with shell characters`() {
        val badPaths = listOf(
            "/data/local/tmp/halo_screenshot_1.png",
            "$cacheDir/../halo_screenshot_1.png",
            "$cacheDir/halo_screenshot_1.png; reboot",
            "$cacheDir/other.png",
            "$cacheDir/halo_screenshot_1.png'",
        )
        badPaths.forEach { path ->
            assertNull(path, RootCommandPolicy.buildCommands(RootCommand.Screenshot(path), cacheDir))
        }
    }

    @Test
    fun `system commands are fixed and contain no free-form arguments`() {
        assertEquals(listOf("input keyevent 223"), RootCommandPolicy.buildCommands(RootCommand.LockScreen, cacheDir))
        assertEquals(
            listOf("cmd statusbar expand-notifications"),
            RootCommandPolicy.buildCommands(RootCommand.ExpandNotifications, cacheDir),
        )
        assertEquals(listOf("reboot"), RootCommandPolicy.buildCommands(RootCommand.Reboot, cacheDir))
        assertEquals(
            listOf("am force-stop 'com.example.app'"),
            RootCommandPolicy.buildCommands(RootCommand.ForceStop("com.example.app"), cacheDir),
        )
    }

    @Test
    fun `force stop rejects invalid package names`() {
        val badPackages = listOf(
            "single",
            "com.example.app; reboot",
            "com.example.app'",
            "com.example-app",
            "",
            "1com.example.app",
        )
        badPackages.forEach { packageName ->
            assertNull(packageName, RootCommandPolicy.buildCommands(RootCommand.ForceStop(packageName), cacheDir))
        }
    }

    @Test
    fun `destructive commands require explicit confirmation`() {
        assertFalse(RootCommandPolicy.isAuthorized(RootCommand.Reboot, confirmed = false))
        assertTrue(RootCommandPolicy.isAuthorized(RootCommand.Reboot, confirmed = true))
        assertFalse(RootCommandPolicy.isAuthorized(RootCommand.ForceStop("com.example.app"), confirmed = false))
        assertTrue(RootCommandPolicy.isAuthorized(RootCommand.ForceStop("com.example.app"), confirmed = true))
        assertTrue(RootCommandPolicy.isAuthorized(RootCommand.LockScreen, confirmed = false))
        assertTrue(RootCommandPolicy.isAuthorized(RootCommand.ExpandNotifications, confirmed = false))
        assertTrue(
            RootCommandPolicy.isAuthorized(
                RootCommand.Screenshot("$cacheDir/halo_screenshot_1.png"),
                confirmed = false,
            ),
        )
    }
}
