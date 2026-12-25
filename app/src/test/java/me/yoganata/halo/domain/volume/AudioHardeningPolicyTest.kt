package me.yoganata.halo.domain.volume

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AudioHardeningPolicyTest {

    @Test
    fun `both gates allowed means no warning`() {
        assertNull(
            AudioHardeningPolicy.blockedReason(
                partialMode = AudioHardeningPolicy.MODE_ALLOWED,
                fullMode = AudioHardeningPolicy.MODE_ALLOWED,
            ),
        )
    }

    @Test
    fun `denied while-in-use gate reports control_audio`() {
        assertEquals(
            "control_audio=1",
            AudioHardeningPolicy.blockedReason(
                partialMode = AudioHardeningPolicy.MODE_ALLOWED,
                fullMode = AudioHardeningPolicy.MODE_IGNORED,
            ),
        )
    }

    @Test
    fun `denied partial gate wins and reports control_audio_partial`() {
        assertEquals(
            "control_audio_partial=1",
            AudioHardeningPolicy.blockedReason(
                partialMode = AudioHardeningPolicy.MODE_IGNORED,
                fullMode = AudioHardeningPolicy.MODE_IGNORED,
            ),
        )
        assertEquals(
            "control_audio_partial=2",
            AudioHardeningPolicy.blockedReason(
                partialMode = AudioHardeningPolicy.MODE_ERRORED,
                fullMode = AudioHardeningPolicy.MODE_ALLOWED,
            ),
        )
    }

    @Test
    fun `unknown non-denied modes do not raise a false warning`() {
        assertNull(
            AudioHardeningPolicy.blockedReason(
                partialMode = 3,
                fullMode = 4,
            ),
        )
    }
}
