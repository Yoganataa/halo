package me.yoganata.halo.service

import android.app.Service
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.util.Log
import android.view.WindowManager
import androidx.core.app.ServiceCompat
import android.content.pm.ServiceInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import me.yoganata.halo.HaloApplication
import me.yoganata.halo.R
import me.yoganata.halo.di.AppContainer
import me.yoganata.halo.domain.action.RecordingState
import me.yoganata.halo.domain.action.RootStatus
import me.yoganata.halo.domain.bloom.BloomActionId
import me.yoganata.halo.domain.bloom.BloomActionPolicy
import me.yoganata.halo.domain.bloom.BubbleAction
import me.yoganata.halo.domain.model.BubbleFailure
import me.yoganata.halo.domain.model.BubbleStatus
import me.yoganata.halo.domain.model.HaloSettings
import me.yoganata.halo.domain.model.VolumeLevel
import me.yoganata.halo.domain.volume.VolumeAdjustResult

/**
 * Foreground service (`specialUse`) that owns the overlay bubble for as long as the user keeps
 * Halo active. It is started only from the visible Activity so Android 17 grants while-in-use
 * capability for background volume APIs.
 */
class VolumeBubbleService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var container: AppContainer

    private var overlayHost: OverlayBubbleHost? = null
    private var settingsJob: Job? = null
    private var volumeJob: Job? = null
    private var recordingJob: Job? = null
    private var startedForeground = false
    private var startInProgress = false
    private var rootAccessRequested = false
    private var destroyed = false
    private lateinit var volumeAlerts: VolumeAlertReporter

    override fun onCreate() {
        super.onCreate()
        container = (application as HaloApplication).container
        volumeAlerts = VolumeAlertReporter(container.bubbleStatus, container.notifier)
        container.notifier.ensureChannels()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        return when (intent?.action) {
            ACTION_START -> {
                startBubble()
                START_NOT_STICKY
            }

            ACTION_STOP -> {
                // User tapped "Hentikan" in the notification; onDestroy performs the cleanup.
                stopSelf()
                START_NOT_STICKY
            }

            else -> {
                Log.w(TAG, "Ignoring unexpected start action: ${intent?.action}")
                container.bubbleStatus.reportFailure(
                    BubbleFailure.FOREGROUND_SERVICE_DENIED,
                    "Unexpected service action: ${intent?.action}",
                )
                stopSelf()
                START_NOT_STICKY
            }
        }
    }

    private fun startBubble() {
        if (startInProgress || overlayHost != null) return
        startInProgress = true
        container.bubbleStatus.markStarting()

        val foregroundType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        try {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                container.notifier.buildServiceNotification(),
                foregroundType,
            )
            startedForeground = true
        } catch (error: RuntimeException) {
            startInProgress = false
            Log.e(TAG, "Could not enter the foreground", error)
            container.bubbleStatus.reportFailure(
                BubbleFailure.FOREGROUND_SERVICE_DENIED,
                "${error.javaClass.simpleName}: ${error.message}",
            )
            stopSelf()
            return
        }

        if (!Settings.canDrawOverlays(this)) {
            startInProgress = false
            container.bubbleStatus.reportFailure(BubbleFailure.OVERLAY_PERMISSION_MISSING)
            stopSelf()
            return
        }

        serviceScope.launch { attachOverlay() }
    }

    private suspend fun attachOverlay() {
        val initialSettings = try {
            container.settingsRepository.settings.first()
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Log.w(TAG, "Could not load settings; using defaults", error)
            HaloSettings()
        }
        if (destroyed || overlayHost != null) return

        if (!Settings.canDrawOverlays(this)) {
            failAndStop(BubbleFailure.OVERLAY_PERMISSION_REVOKED)
            return
        }

        val windowManager = getSystemService(WindowManager::class.java)
        if (windowManager == null) {
            failAndStop(BubbleFailure.OVERLAY_ATTACH_FAILED, detail = "WindowManager unavailable")
            return
        }

        val host = OverlayBubbleHost(
            context = this,
            windowManager = windowManager,
            initialActions = createActions(initialSettings.bloomActions),
            onStopRecordingRequested = ::onStopRecordingTapped,
            onVolumeStep = ::onVolumeStep,
            onAnchorChanged = ::persistAnchor,
            onUnexpectedDetach = { onOverlayLost() },
        )
        host.setIdleOpacity(initialSettings.idleOpacity)
        host.setOpenAppPackage(initialSettings.openAppPackage)
        host.setVolume(container.volumeController.currentMusicLevel())

        try {
            host.attach(initialSettings.bubbleAnchor)
        } catch (error: SecurityException) {
            Log.w(TAG, "Overlay permission was revoked before attach", error)
            failAndStop(BubbleFailure.OVERLAY_PERMISSION_REVOKED, error)
            return
        } catch (error: WindowManager.BadTokenException) {
            Log.w(TAG, "Overlay window token was rejected", error)
            failAndStop(BubbleFailure.OVERLAY_ATTACH_FAILED, error)
            return
        } catch (error: RuntimeException) {
            Log.e(TAG, "Overlay window could not be added", error)
            failAndStop(BubbleFailure.OVERLAY_ATTACH_FAILED, error)
            return
        }

        overlayHost = host
        startInProgress = false

        settingsJob = serviceScope.launch { observeSettings(host, initialSettings.bloomActions) }
        volumeJob = serviceScope.launch { observeVolume(host) }
        recordingJob = serviceScope.launch { observeRecording(host) }

        container.bubbleStatus.markActive()
        container.applicationScope.launch {
            try {
                container.settingsRepository.setBubbleWasActive(true)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Log.w(TAG, "Could not persist that the bubble is active", error)
            }
        }
    }

    private suspend fun observeSettings(host: OverlayBubbleHost, initialActions: List<BloomActionId>) {
        var appliedActionIds = BloomActionPolicy.normalize(initialActions)
        try {
            container.settingsRepository.settings.collect { settings ->
                host.setIdleOpacity(settings.idleOpacity)
                host.setOpenAppPackage(settings.openAppPackage)
                val actionIds = BloomActionPolicy.normalize(settings.bloomActions)
                if (actionIds != appliedActionIds) {
                    appliedActionIds = actionIds
                    host.setActions(createActions(actionIds))
                }
                if (!host.isDragging) {
                    host.applyAnchor(settings.bubbleAnchor)
                }
                if (
                    settings.rootModeEnabled &&
                    container.rootShell.currentStatus == RootStatus.UNKNOWN &&
                    !rootAccessRequested
                ) {
                    rootAccessRequested = true
                    container.applicationScope.launch {
                        container.rootShell.requestAccess()
                    }
                }
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Log.w(TAG, "Settings observer failed; keeping the current bubble state", error)
        }
    }

    private suspend fun observeRecording(host: OverlayBubbleHost) {
        try {
            container.recordingRepository.state.collect { state ->
                host.setRecordingKind((state as? RecordingState.Active)?.kind)
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Log.w(TAG, "Recording observer failed; clearing the stop state", error)
            host.setRecordingKind(null)
        }
    }

    private suspend fun observeVolume(host: OverlayBubbleHost) {
        try {
            container.volumeController.observeMusicLevel().collect { level: VolumeLevel ->
                host.setVolume(level)
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            // The bubble stays usable for taps and dragging, but its bars cannot follow volume.
            Log.w(TAG, "Volume observer stopped unexpectedly", error)
        }
    }

    private fun onStopRecordingTapped() {
        if (container.recordingRepository.state.value is RecordingState.Active) {
            container.actionCoordinator.stopRecording()
        }
    }

    private fun onVolumeStep(steps: Int) {
        when (val result = container.volumeController.adjustMusicVolume(steps)) {
            is VolumeAdjustResult.Applied -> {
                // Refresh immediately instead of waiting for the volume broadcast.
                overlayHost?.setVolume(container.volumeController.currentMusicLevel())
                volumeAlerts.volumeApplied()
            }

            is VolumeAdjustResult.Blocked -> volumeAlerts.volumeBlocked(result.reason)

            is VolumeAdjustResult.Failed -> volumeAlerts.volumeFailed(result.reason)
        }
    }

    /** Builds bubble actions behind [BubbleAction] from the persisted bloom pick. */
    private fun createActions(actionIds: List<BloomActionId>): List<BubbleAction> =
        BloomActionPolicy.normalize(actionIds).map { actionId ->
            container.actionCoordinator.createBubbleAction(actionId)
        }

    private fun persistAnchor(anchor: me.yoganata.halo.domain.model.BubbleAnchor) {
        container.applicationScope.launch {
            try {
                container.settingsRepository.setBubbleAnchor(anchor)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Log.w(TAG, "Could not persist bubble position", error)
            }
        }
    }

    private fun onOverlayLost() {
        if (destroyed) return
        failAndStop(BubbleFailure.OVERLAY_PERMISSION_REVOKED, detail = "Overlay window was removed by the system")
    }

    private fun failAndStop(failure: BubbleFailure, cause: Throwable? = null, detail: String? = null) {
        if (destroyed) return
        val debugDetail = detail ?: cause?.let { "${it.javaClass.simpleName}: ${it.message}" }
        Log.w(TAG, "Stopping bubble: $failure${debugDetail?.let { " ($it)" }.orEmpty()}", cause)
        container.bubbleStatus.reportFailure(failure, debugDetail)
        startInProgress = false
        stopSelf()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        overlayHost?.onDisplayChanged()
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Swiping the Activity away must not remove the bubble; the user stops it explicitly.
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        destroyed = true
        if (container.recordingRepository.state.value is RecordingState.Active) {
            container.actionCoordinator.stopRecording()
        }
        settingsJob?.cancel()
        volumeJob?.cancel()
        recordingJob?.cancel()
        serviceScope.cancel()

        overlayHost?.detach()
        overlayHost = null
        startInProgress = false

        if (startedForeground) {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            startedForeground = false
        }
        container.notifier.cancelVolumeAlert()
        container.bubbleStatus.markStopped()

        container.applicationScope.launch {
            try {
                container.settingsRepository.setBubbleWasActive(false)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Log.w(TAG, "Could not clear persisted active flag", error)
            }
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_START = "me.yoganata.halo.action.START_BUBBLE"
        const val ACTION_STOP = "me.yoganata.halo.action.STOP_BUBBLE"
        const val NOTIFICATION_ID = 4101
        private const val TAG = "HaloService"
    }
}
