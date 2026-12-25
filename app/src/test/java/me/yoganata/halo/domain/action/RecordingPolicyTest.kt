package me.yoganata.halo.domain.action

import me.yoganata.halo.data.runtime.InMemoryRecordingRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecordingPolicyTest {

    @Test
    fun `idle state starts a recording`() {
        assertEquals(
            RecordingPolicy.RequestDecision.Start,
            RecordingPolicy.request(RecordingKind.SCREEN, RecordingState.Idle),
        )
        assertEquals(
            RecordingPolicy.RequestDecision.Start,
            RecordingPolicy.request(RecordingKind.VOICE, RecordingState.Idle),
        )
    }

    @Test
    fun `choosing the active kind stops it and another kind is busy`() {
        val active = RecordingState.Active(RecordingKind.SCREEN)
        assertEquals(
            RecordingPolicy.RequestDecision.StopCurrent,
            RecordingPolicy.request(RecordingKind.SCREEN, active),
        )
        assertEquals(
            RecordingPolicy.RequestDecision.Busy(RecordingKind.SCREEN),
            RecordingPolicy.request(RecordingKind.VOICE, active),
        )
    }

    @Test
    fun `bubble tap stops only while recording`() {
        assertFalse(RecordingPolicy.tapShouldStopRecording(RecordingState.Idle))
        assertTrue(RecordingPolicy.tapShouldStopRecording(RecordingState.Active(RecordingKind.VOICE)))
    }

    @Test
    fun `in memory recording repository tracks one active session`() {
        val repository = InMemoryRecordingRepository()
        assertEquals(RecordingState.Idle, repository.state.value)

        repository.markActive(RecordingKind.VOICE)
        assertEquals(RecordingState.Active(RecordingKind.VOICE), repository.state.value)

        repository.markIdle()
        assertEquals(RecordingState.Idle, repository.state.value)
    }
}
