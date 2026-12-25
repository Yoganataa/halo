package me.yoganata.halo.service

import android.util.Log
import me.yoganata.halo.domain.model.BubbleFailure
import me.yoganata.halo.domain.repository.BubbleStatusRepository

/**
 * Shared alert bookkeeping for the quick volume rail and the system volume panel action.
 * Dedupes per failure and clears stale volume alerts on the next successful volume operation.
 */
internal class VolumeAlertReporter(
    private val bubbleStatus: BubbleStatusRepository,
    private val notifier: HaloNotifier,
) {
    fun panelShown() = clear()

    fun volumeApplied() = clear()

    fun panelBlocked(reason: String) {
        Log.w(TAG, "System volume panel blocked by platform: $reason")
        report(BubbleFailure.VOLUME_CHANGE_BLOCKED, reason)
    }

    fun panelFailed(reason: String) {
        Log.w(TAG, "System volume panel failed: $reason")
        report(BubbleFailure.VOLUME_PANEL_FAILED, reason)
    }

    fun volumeBlocked(reason: String) {
        Log.w(TAG, "Volume gesture blocked by platform: $reason")
        report(BubbleFailure.VOLUME_CHANGE_BLOCKED, reason)
    }

    fun volumeFailed(reason: String) {
        Log.w(TAG, "Volume gesture failed: $reason")
        report(BubbleFailure.VOLUME_CHANGE_FAILED, reason)
    }

    private fun report(failure: BubbleFailure, detail: String?) {
        val existing = bubbleStatus.alert.value
        bubbleStatus.reportAlert(failure, detail)
        if (existing?.failure != failure) {
            notifier.notifyVolumeProblem(failure, detail)
        }
    }

    private fun clear() {
        val alert = bubbleStatus.alert.value ?: return
        if (alert.failure in VOLUME_ALERTS) {
            bubbleStatus.clearAlert()
            notifier.cancelVolumeAlert()
        }
    }

    private companion object {
        const val TAG = "HaloService"
        val VOLUME_ALERTS = setOf(
            BubbleFailure.VOLUME_PANEL_FAILED,
            BubbleFailure.VOLUME_CHANGE_FAILED,
            BubbleFailure.VOLUME_CHANGE_BLOCKED,
        )
    }
}
