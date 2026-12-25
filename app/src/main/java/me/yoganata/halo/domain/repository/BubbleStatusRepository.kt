package me.yoganata.halo.domain.repository

import kotlinx.coroutines.flow.StateFlow
import me.yoganata.halo.domain.model.BubbleAlert
import me.yoganata.halo.domain.model.BubbleFailure
import me.yoganata.halo.domain.model.BubbleStatus

interface BubbleStatusRepository {
    val status: StateFlow<BubbleStatus>

    /** Last non-fatal problem (for example the system refused to show the volume panel). */
    val alert: StateFlow<BubbleAlert?>

    fun markStarting()

    fun markActive()

    /** Leaves an existing fatal failure untouched so the UI can still explain why the service stopped. */
    fun markStopped()

    fun reportFailure(failure: BubbleFailure, detail: String? = null)

    fun reportAlert(failure: BubbleFailure, detail: String? = null)

    fun clearAlert()

    fun clearFailure()

    fun dismissMessages() {
        clearAlert()
        clearFailure()
    }
}
