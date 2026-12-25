package me.yoganata.halo.data.runtime

import me.yoganata.halo.domain.model.BubbleFailure
import me.yoganata.halo.domain.model.BubbleStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InMemoryBubbleStatusRepositoryTest {

    private val repository = InMemoryBubbleStatusRepository()

    @Test
    fun `starting then active moves through the service states`() {
        repository.markStarting()
        assertEquals(BubbleStatus.Starting, repository.status.value)
        repository.markActive()
        assertEquals(BubbleStatus.Active, repository.status.value)
        repository.markStopped()
        assertEquals(BubbleStatus.Inactive, repository.status.value)
    }

    @Test
    fun `a non fatal alert keeps the bubble active`() {
        repository.markActive()
        repository.reportAlert(BubbleFailure.VOLUME_PANEL_FAILED, "SecurityException")
        assertEquals(BubbleStatus.Active, repository.status.value)
        assertEquals(BubbleFailure.VOLUME_PANEL_FAILED, repository.alert.value?.failure)
        repository.clearAlert()
        assertNull(repository.alert.value)
        assertEquals(BubbleStatus.Active, repository.status.value)
    }

    @Test
    fun `stopping the service preserves a fatal failure for the ui`() {
        repository.reportFailure(BubbleFailure.OVERLAY_PERMISSION_REVOKED, "SecurityException")
        repository.markStopped()
        val status = repository.status.value
        assertTrue(status is BubbleStatus.Failed)
        assertEquals(BubbleFailure.OVERLAY_PERMISSION_REVOKED, (status as BubbleStatus.Failed).failure)
    }

    @Test
    fun `starting again clears a previous failure and alert`() {
        repository.reportFailure(BubbleFailure.SYSTEM_STOPPED)
        repository.reportAlert(BubbleFailure.VOLUME_CHANGE_BLOCKED)
        repository.markStarting()
        assertEquals(BubbleStatus.Starting, repository.status.value)
        assertNull(repository.alert.value)
    }

    @Test
    fun `stopping normally clears alerts and never overwrites active with starting`() {
        repository.markActive()
        repository.reportAlert(BubbleFailure.VOLUME_PANEL_FAILED)
        repository.markStarting()
        assertEquals(BubbleStatus.Active, repository.status.value)
        assertNull(repository.alert.value)
        repository.reportAlert(BubbleFailure.VOLUME_PANEL_FAILED)
        repository.markStopped()
        assertEquals(BubbleStatus.Inactive, repository.status.value)
        assertNull(repository.alert.value)
    }

    @Test
    fun `dismissing messages clears both failure and alert`() {
        repository.reportFailure(BubbleFailure.FOREGROUND_SERVICE_DENIED)
        repository.reportAlert(BubbleFailure.VOLUME_PANEL_FAILED)
        repository.dismissMessages()
        assertEquals(BubbleStatus.Inactive, repository.status.value)
        assertNull(repository.alert.value)
    }
}
