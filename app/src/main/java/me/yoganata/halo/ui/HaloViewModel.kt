package me.yoganata.halo.ui

import android.app.Application
import android.provider.Settings as AndroidSettings
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.yoganata.halo.HaloApplication
import me.yoganata.halo.R
import me.yoganata.halo.domain.action.RecordingState
import me.yoganata.halo.domain.action.RootStatus
import me.yoganata.halo.domain.bloom.BloomActionId
import me.yoganata.halo.domain.bloom.BloomActionPolicy
import me.yoganata.halo.domain.model.BubbleDefaults
import me.yoganata.halo.domain.model.BubbleFailure
import me.yoganata.halo.domain.model.BubbleStatus
import me.yoganata.halo.domain.model.HaloSettings
import me.yoganata.halo.domain.model.LaunchableApp
import me.yoganata.halo.domain.model.VolumeLevel
import me.yoganata.halo.domain.onboarding.OnboardingPolicy
import me.yoganata.halo.domain.onboarding.OnboardingStep
import me.yoganata.halo.domain.onboarding.StepProgress
import me.yoganata.halo.service.BubbleServiceController

class HaloViewModel(application: Application) : AndroidViewModel(application) {

    private val app: HaloApplication = application as HaloApplication
    private val container = app.container

    private val permissions = MutableStateFlow(readPermissions())
    private val notice = MutableStateFlow<String?>(null)
    private val rootRequestInProgress = MutableStateFlow(false)
    private val launchableApps = MutableStateFlow<List<LaunchableApp>>(emptyList())
    private var launchableAppsJob: Job? = null

    val volumeLevel: StateFlow<VolumeLevel> = container.volumeController
        .observeMusicLevel()
        .catch { error ->
            if (error is CancellationException) throw error
            Log.w(TAG, "Volume observer unavailable in the UI", error)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = container.volumeController.currentMusicLevel(),
        )

    private val localState = combine(
        permissions,
        notice,
        rootRequestInProgress,
        launchableApps,
    ) { currentPermissions, currentNotice, requestingRoot, apps ->
        LocalState(
            permissions = currentPermissions,
            notice = currentNotice,
            rootRequestInProgress = requestingRoot,
            launchableApps = apps,
        )
    }

    private val runtimeState = combine(
        container.settingsRepository.settings,
        container.rootShell.status,
        container.recordingRepository.state,
    ) { settings, rootStatus, recordingState ->
        RuntimeState(
            settings = settings,
            rootStatus = rootStatus,
            recordingState = recordingState,
        )
    }

    private val uiEnv = combine(localState, runtimeState) { local, runtime ->
        UiEnv(local = local, runtime = runtime)
    }

    val uiState: StateFlow<HaloUiState> = combine(
        uiEnv,
        container.bubbleStatus.status,
        container.bubbleStatus.alert,
        volumeLevel,
    ) { env, status, alert, volume ->
        buildUiState(env, status, alert, volume)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = buildUiState(
            env = UiEnv(
                local = LocalState(permissions.value, null, false, launchableApps.value),
                runtime = RuntimeState(HaloSettings(), RootStatus.UNKNOWN, RecordingState.Idle),
            ),
            status = container.bubbleStatus.status.value,
            alert = container.bubbleStatus.alert.value,
            volume = volumeLevel.value,
        ),
    )

    init {
        refreshPermissions()
        syncPersistedState()
    }

    /** Called on every Activity resume and when returning from a system settings screen. */
    fun refreshPermissions() {
        val current = readPermissions()
        permissions.value = current
        val status = container.bubbleStatus.status.value

        if (!current.overlayGranted && status is BubbleStatus.Active) {
            // The user revoked overlay access while the bubble was running; never leave a ghost service.
            container.bubbleStatus.reportFailure(BubbleFailure.OVERLAY_PERMISSION_REVOKED)
            BubbleServiceController.stop(app)
            return
        }

        if (current.overlayGranted && status is BubbleStatus.Failed) {
            when (status.failure) {
                BubbleFailure.OVERLAY_PERMISSION_MISSING,
                BubbleFailure.OVERLAY_PERMISSION_REVOKED,
                -> container.bubbleStatus.clearFailure()

                else -> Unit
            }
        }
    }

    fun onOverlaySettingsUnavailable() {
        notice.value = app.getString(R.string.error_overlay_settings_unavailable)
    }

    fun onNotificationSettingsUnavailable() {
        notice.value = app.getString(R.string.error_notification_settings_unavailable)
    }

    fun activate() {
        val current = readPermissions()
        permissions.value = current

        if (!current.overlayGranted) {
            notice.value = app.getString(R.string.error_overlay_missing)
            return
        }
        val status = container.bubbleStatus.status.value
        if (status is BubbleStatus.Active || status is BubbleStatus.Starting) return

        notice.value = null
        container.bubbleStatus.markStarting()
        try {
            BubbleServiceController.start(app)
        } catch (error: RuntimeException) {
            // Covers ForegroundServiceStartNotAllowedException, SecurityException and similar refusals.
            Log.w(TAG, "Could not start the bubble service", error)
            container.bubbleStatus.reportFailure(
                BubbleFailure.FOREGROUND_SERVICE_DENIED,
                "${error.javaClass.simpleName}: ${error.message}",
            )
        }
    }

    fun deactivate() {
        val wasRunning = BubbleServiceController.stop(app)
        if (!wasRunning) {
            container.bubbleStatus.markStopped()
        }
    }

    fun setRootMode(enabled: Boolean) {
        if (enabled) {
            notice.value = null
            requestRootAccess()
        } else {
            if (rootRequestInProgress.value) return
            viewModelScope.launch {
                persistRootMode(false)
            }
        }
    }

    fun stopRecording() {
        if (!container.actionCoordinator.stopRecording()) {
            Log.w(TAG, "Stop recording was requested from the UI without an active session")
        }
    }

    fun setBloomActions(actions: List<BloomActionId>) {
        val normalized = BloomActionPolicy.normalize(actions)
        viewModelScope.launch {
            persistCustomization {
                container.settingsRepository.setBloomActions(normalized)
            }
        }
    }

    fun setIdleOpacity(opacity: Float) {
        val clamped = BubbleDefaults.clampIdleOpacity(opacity)
        viewModelScope.launch {
            persistCustomization {
                container.settingsRepository.setIdleOpacity(clamped)
            }
        }
    }

    fun setStartOnBoot(enabled: Boolean) {
        viewModelScope.launch {
            persistCustomization {
                container.settingsRepository.setStartOnBoot(enabled)
            }
        }
    }

    fun setOpenAppPackage(packageName: String?) {
        val normalized = packageName?.trim()?.takeIf { it.isNotEmpty() }
        viewModelScope.launch {
            persistCustomization {
                container.settingsRepository.setOpenAppPackage(normalized)
            }
        }
    }

    /** Loads launcher entries only when the app picker opens, not on every Activity resume. */
    fun refreshLaunchableApps() {
        if (launchableAppsJob?.isActive == true) return
        launchableAppsJob = viewModelScope.launch {
            try {
                val apps = withContext(Dispatchers.IO) { container.appCatalog.launchableApps() }
                launchableApps.value = apps
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Log.w(TAG, "Could not load launcher apps", error)
            } finally {
                launchableAppsJob = null
            }
        }
    }

    private suspend fun persistCustomization(write: suspend () -> Unit) {
        try {
            write()
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Log.w(TAG, "Could not persist customization", error)
            notice.value = app.getString(R.string.error_settings_save)
        }
    }

    fun dismissError() {
        val alert = container.bubbleStatus.alert.value
        if (alert?.failure == BubbleFailure.RECORDING_FAILED) {
            container.notifier.cancelRecordingAlert()
        }
        notice.value = null
        container.bubbleStatus.dismissMessages()
    }

    private fun syncPersistedState() {
        viewModelScope.launch {
            val persisted = try {
                container.settingsRepository.settings.first()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Log.w(TAG, "Could not read persisted state", error)
                return@launch
            }
            if (persisted.bubbleWasActive && container.bubbleStatus.status.value is BubbleStatus.Inactive) {
                Log.i(TAG, "Previous bubble service disappeared before it could clean up")
                container.bubbleStatus.reportFailure(BubbleFailure.SYSTEM_STOPPED)
                persistWasActive(false)
            }
            if (persisted.rootModeEnabled && container.rootShell.currentStatus != RootStatus.GRANTED) {
                requestRootAccess()
            }
        }
    }

    private fun requestRootAccess() {
        if (rootRequestInProgress.value) return
        rootRequestInProgress.value = true
        viewModelScope.launch {
            val status = try {
                container.rootShell.requestAccess()
            } catch (error: CancellationException) {
                rootRequestInProgress.value = false
                throw error
            } catch (error: Exception) {
                Log.w(TAG, "Root access request failed", error)
                RootStatus.UNAVAILABLE
            }
            if (status == RootStatus.GRANTED) {
                persistRootMode(true)
                if (notice.value == app.getString(R.string.error_root_unavailable)) {
                    notice.value = null
                }
            } else {
                persistRootMode(false)
                notice.value = app.getString(R.string.error_root_unavailable)
            }
            rootRequestInProgress.value = false
        }
    }

    private suspend fun persistRootMode(enabled: Boolean) {
        try {
            container.settingsRepository.setRootModeEnabled(enabled)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Log.w(TAG, "Could not persist root mode", error)
            notice.value = app.getString(R.string.error_unknown)
        }
    }

    private fun persistWasActive(active: Boolean) {
        container.applicationScope.launch {
            try {
                container.settingsRepository.setBubbleWasActive(active)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Log.w(TAG, "Could not update persisted active flag", error)
            }
        }
    }

    private fun readPermissions(): PermissionSnapshot = PermissionSnapshot(
        overlayGranted = AndroidSettings.canDrawOverlays(app),
        serviceNotificationHidden = container.notifier.isServiceNotificationHidden(),
    )

    private fun buildUiState(
        env: UiEnv,
        status: BubbleStatus,
        alert: me.yoganata.halo.domain.model.BubbleAlert?,
        volume: VolumeLevel,
    ): HaloUiState {
        val local = env.local
        val runtime = env.runtime
        val perms = local.permissions
        val step = OnboardingPolicy.nextStep(overlayGranted = perms.overlayGranted)
        val progress = OnboardingPolicy.progress(step)
        val errorMessage = local.notice
            ?: alert?.failure?.let(::messageFor)
            ?: (status as? BubbleStatus.Failed)?.failure?.let(::messageFor)
        val settings = runtime.settings

        return HaloUiState(
            overlayGranted = perms.overlayGranted,
            serviceNotificationHidden = perms.serviceNotificationHidden,
            step = step,
            stepProgress = progress,
            bubbleStatus = status,
            volumeLevel = volume,
            idleOpacity = runtime.settings.idleOpacity,
            errorMessage = errorMessage,
            deviceSupport = container.deviceSupport,
            recordingState = runtime.recordingState,
            rootModeEnabled = settings.rootModeEnabled,
            rootStatus = runtime.rootStatus,
            rootRequestInProgress = local.rootRequestInProgress,
            startOnBoot = settings.startOnBoot,
            bloomActions = settings.bloomActions,
            openAppPackage = settings.openAppPackage,
            launchableApps = local.launchableApps,
        )
    }

    private fun messageFor(failure: BubbleFailure): String = app.getString(
        when (failure) {
            BubbleFailure.OVERLAY_PERMISSION_MISSING -> R.string.error_overlay_missing
            BubbleFailure.OVERLAY_PERMISSION_REVOKED -> R.string.error_overlay_revoked
            BubbleFailure.OVERLAY_ATTACH_FAILED -> R.string.error_overlay_attach_failed
            BubbleFailure.FOREGROUND_SERVICE_DENIED -> R.string.error_foreground_denied
            BubbleFailure.SYSTEM_STOPPED -> R.string.error_system_stopped
            BubbleFailure.VOLUME_PANEL_FAILED -> R.string.error_volume_panel_failed
            BubbleFailure.VOLUME_CHANGE_FAILED -> R.string.error_volume_change_failed
            BubbleFailure.VOLUME_CHANGE_BLOCKED -> R.string.error_volume_blocked
            BubbleFailure.RECORDING_FAILED -> R.string.error_recording_failed
            BubbleFailure.UNKNOWN -> R.string.error_unknown
        },
    )

    private data class PermissionSnapshot(
        val overlayGranted: Boolean,
        val serviceNotificationHidden: Boolean,
    )

    private data class LocalState(
        val permissions: PermissionSnapshot,
        val notice: String?,
        val rootRequestInProgress: Boolean,
        val launchableApps: List<LaunchableApp>,
    )

    private data class RuntimeState(
        val settings: HaloSettings,
        val rootStatus: RootStatus,
        val recordingState: RecordingState,
    )

    private data class UiEnv(
        val local: LocalState,
        val runtime: RuntimeState,
    )

    companion object {
        private const val TAG = "HaloViewModel"
        private const val STOP_TIMEOUT_MS = 5_000L

        fun factory(application: Application): ViewModelProvider.Factory = viewModelFactory {
            initializer { HaloViewModel(application) }
        }
    }
}
