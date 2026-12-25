package me.yoganata.halo.domain.boot

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BootStartPolicyTest {

    @Test
    fun `boot start needs the option overlay access and device support`() {
        assertTrue(
            BootStartPolicy.shouldStart(
                startOnBoot = true,
                overlayGranted = true,
                deviceSupported = true,
            ),
        )
        assertFalse(
            BootStartPolicy.shouldStart(
                startOnBoot = false,
                overlayGranted = true,
                deviceSupported = true,
            ),
        )
        assertFalse(
            BootStartPolicy.shouldStart(
                startOnBoot = true,
                overlayGranted = false,
                deviceSupported = true,
            ),
        )
        assertFalse(
            BootStartPolicy.shouldStart(
                startOnBoot = true,
                overlayGranted = true,
                deviceSupported = false,
            ),
        )
    }
}
