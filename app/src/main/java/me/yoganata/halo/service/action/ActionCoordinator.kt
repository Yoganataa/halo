package me.yoganata.halo.service.action

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.core.content.ContextCompat
import android.Manifest
import android.content.pm.PackageManager
import java.io.File
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.yoganata.halo.R
import me.yoganata.halo.data.apps.AndroidAppCatalog
import me.yoganata.halo.data.media.AndroidMediaStore
import me.yoganata.halo.domain.action.ActionBackend
import me.yoganata.halo.domain.action.ActionPolicy
import me.yoganata.halo.domain.action.RecordingKind
import me.yoganata.halo.domain.action.RecordingPolicy
import me.yoganata.halo.domain.action.RecordingState
import me.yoganata.halo.domain.action.RootCommand
import me.yoganata.halo.domain.action.RootCommandPolicy
import me.yoganata.halo.domain.action.RootCommandResult
import me.yoganata.halo.domain.action.RootShell
import me.yoganata.halo.domain.action.RootStatus
import me.yoganata.halo.domain.action.TorchController
import me.yoganata.halo.domain.action.TorchResult
import me.yoganata.halo.domain.bloom.BloomActionId
import me.yoganata.halo.domain.bloom.BubbleAction
import me.yoganata.halo.domain.model.BubbleFailure
import me.yoganata.halo.domain.model.HaloSettings
import me.yoganata.halo.domain.repository.BubbleStatusRepository
import me.yoganata.halo.domain.repository.RecordingRepository
import me.yoganata.halo.domain.repository.SettingsRepository
import me.yoganata.halo.domain.volume.VolumeController
import me.yoganata.halo.domain.volume.VolumePanelResult
import me.yoganata.halo.service.HaloAccessibilityService
import me.yoganata.halo.service.HaloNotifier
import me.yoganata.halo.service.RecordingServiceController
import me.yoganata.halo.service.VolumeAlertReporter
import me.yoganata.halo.ui.MainActivity
import me.yoganata.halo.ui.action.ActionProxyActivity
import me.yoganata.halo.ui.bloom.bloomActionLabelRes

/** What [ActionProxyActivity] needs to collect before the coordinator can run an action. */
enum class ActionProxyRequest {
    ACCESSIBILITY_ACTION,
    START_VOICE_RECORD,
    START_SCREEN_RECORD,
    LEGACY_STORAGE_ACTION,
}

/**
 * Central dispatcher for bloom actions. Chooses the standard or root backend per invocation,
 * launches [ActionProxyActivity] for contextual permission/consent flows, and keeps user-visible
 * errors out of gesture code. All public methods are called on the main thread.
 */
class ActionCoordinator(
    context: Context,
    private val settingsRepository: SettingsRepository,
    private val recordingRepository: RecordingRepository,
    private val bubbleStatus: BubbleStatusRepository,
    private val volumeController: VolumeController,
    private val notifier: HaloNotifier,
    private val rootShellProvider: () -> RootShell,
    private val mediaStoreProvider: () -> AndroidMediaStore,
    private val torchControllerProvider: () -> TorchController,
    private val appCatalogProvider: () -> AndroidAppCatalog,
) {
    private val appContext = context.applicationContext
    private val rootShell: RootShell get() = rootShellProvider()
    private val mediaStore: AndroidMediaStore get() = mediaStoreProvider()
    private val torchController: TorchController get() = torchControllerProvider()
    private val appCatalog: AndroidAppCatalog get() = appCatalogProvider()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val ticketLock = Any()
    private val volumeAlerts = VolumeAlertReporter(bubbleStatus, notifier)
    private var proxyTicket: ProxyTicket? = null

    fun createBubbleAction(actionId: BloomActionId): BubbleAction = object : BubbleAction {
        override val id: BloomActionId = actionId

        override fun perform() {
            request(actionId)
        }
    }

    fun request(actionId: BloomActionId) {
        scope.launch {
            performInternal(actionId)
        }
    }

    fun beginProxyRequest(actionId: BloomActionId, request: ActionProxyRequest): Boolean {
        val token = UUID.randomUUID().toString()
        synchronized(ticketLock) {
            if (proxyTicket != null) {
                Log.w(TAG, "Permission flow already open; ignoring ${actionId.name}")
                notifier.showToast(appContext.getString(R.string.permission_flow_in_progress))
                return false
            }
            proxyTicket = ProxyTicket(token, actionId, request)
        }
        val intent = ActionProxyActivity.createIntent(appContext, token, request, actionId)
        return try {
            appContext.startActivity(intent)
            true
        } catch (error: ActivityNotFoundException) {
            Log.w(TAG, "Action permission activity is unavailable", error)
            finishProxy(token)
            notifier.showToast(appContext.getString(R.string.permission_flow_failed))
            false
        } catch (error: SecurityException) {
            Log.w(TAG, "Action permission activity was denied", error)
            finishProxy(token)
            notifier.showToast(appContext.getString(R.string.permission_flow_failed))
            false
        } catch (error: RuntimeException) {
            Log.w(TAG, "Could not open action permission flow", error)
            finishProxy(token)
            notifier.showToast(appContext.getString(R.string.permission_flow_failed))
            false
        }
    }

    fun isProxyTicketValid(token: String?): Boolean = token != null && synchronized(ticketLock) {
        proxyTicket?.token == token
    }

    fun finishProxy(token: String?) {
        if (token == null) return
        synchronized(ticketLock) {
            if (proxyTicket?.token == token) {
                proxyTicket = null
            }
        }
    }

    fun failProxyStart(token: String, detail: String) {
        synchronized(ticketLock) {
            if (proxyTicket?.token != token) return
            proxyTicket = null
        }
        Log.e(TAG, "Recording could not be requested from proxy: $detail")
        reportRecordingStartFailure(detail)
    }

    /** Continues the pending action after the proxy cleared its permission/consent gate. */
    fun retryActionAfterProxy(token: String): Boolean {
        val actionId = synchronized(ticketLock) {
            val ticket = proxyTicket
            if (ticket?.token != token) null else {
                proxyTicket = null
                ticket.actionId
            }
        } ?: return false
        scope.launch {
            performInternal(actionId)
        }
        return true
    }

    /** Starts voice recording while the transparent proxy Activity is resumed (Android 14+). */
    fun startVoiceFromProxy(token: String, activityContext: Context): Boolean {
        if (!consumeProxyTicket(token, ActionProxyRequest.START_VOICE_RECORD)) return false
        return try {
            clearStaleRecordingAlert()
            RecordingServiceController.startVoice(activityContext)
            true
        } catch (error: RuntimeException) {
            Log.e(TAG, "Voice recording service could not be started", error)
            reportRecordingStartFailure("${error.javaClass.simpleName}: ${error.message.orEmpty()}")
            false
        }
    }

    fun startScreenFromProxy(
        token: String,
        activityContext: Context,
        resultCode: Int,
        data: Intent,
    ): Boolean {
        if (!consumeProxyTicket(token, ActionProxyRequest.START_SCREEN_RECORD)) return false
        return try {
            clearStaleRecordingAlert()
            RecordingServiceController.startScreen(activityContext, resultCode, data)
            true
        } catch (error: RuntimeException) {
            Log.e(TAG, "Screen recording service could not be started", error)
            reportRecordingStartFailure("${error.javaClass.simpleName}: ${error.message.orEmpty()}")
            false
        }
    }

    /** Stops the active recording through its foreground service. */
    fun stopRecording(): Boolean {
        if (recordingRepository.state.value !is RecordingState.Active) {
            Log.w(TAG, "Stop recording requested without an active session")
            return false
        }
        val sent = RecordingServiceController.stop(appContext)
        if (!sent) {
            Log.e(TAG, "Recording stop request could not be delivered")
            bubbleStatus.reportAlert(BubbleFailure.RECORDING_FAILED, "Could not send stop request")
            notifier.notifyRecordingProblem()
        }
        return sent
    }

    private fun consumeProxyTicket(token: String, expected: ActionProxyRequest): Boolean =
        synchronized(ticketLock) {
            val ticket = proxyTicket
            if (ticket?.token != token || ticket.request != expected) {
                Log.w(TAG, "Proxy ticket mismatch for $expected")
                false
            } else {
                proxyTicket = null
                true
            }
        }

    private suspend fun performInternal(actionId: BloomActionId) {
        val settings = readSettings()
        val rootStatus = resolveRootStatus(settings, actionId)
        val backend = ActionPolicy.backendFor(actionId, settings.rootModeEnabled, rootStatus)
        when (actionId) {
            BloomActionId.SCREENSHOT -> requestScreenshot(actionId, backend)
            BloomActionId.LOCK_SCREEN -> requestAccessibilityAction(actionId, backend, RootCommand.LockScreen)
            BloomActionId.NOTIFICATION_PANEL ->
                requestAccessibilityAction(actionId, backend, RootCommand.ExpandNotifications)

            BloomActionId.SCREEN_RECORD -> requestRecording(RecordingKind.SCREEN)
            BloomActionId.VOICE_RECORD -> requestRecording(RecordingKind.VOICE)
            BloomActionId.ASSISTANT -> openAssistant()
            BloomActionId.FLASHLIGHT -> toggleFlashlight()
            BloomActionId.OPEN_APP -> openSelectedApp(settings)
            BloomActionId.VOLUME_PANEL -> showVolumePanel()
        }
    }

    private fun showVolumePanel() {
        when (val result = volumeController.showSystemVolumePanel()) {
            VolumePanelResult.Shown -> volumeAlerts.panelShown()
            is VolumePanelResult.Blocked -> volumeAlerts.panelBlocked(result.reason)
            is VolumePanelResult.Failed -> volumeAlerts.panelFailed(result.reason)
        }
    }

    private suspend fun readSettings(): HaloSettings = try {
        settingsRepository.settings.first()
    } catch (error: CancellationException) {
        throw error
    } catch (error: Exception) {
        Log.w(TAG, "Could not read settings for action; using defaults", error)
        HaloSettings()
    }

    private suspend fun resolveRootStatus(settings: HaloSettings, actionId: BloomActionId): RootStatus {
        val current = rootShell.currentStatus
        if (
            settings.rootModeEnabled &&
            actionId in ActionPolicy.ROOT_CAPABLE_ACTIONS &&
            current == RootStatus.UNKNOWN
        ) {
            return rootShell.requestAccess()
        }
        return current
    }

    private suspend fun requestScreenshot(actionId: BloomActionId, backend: ActionBackend) {
        if (backend == ActionBackend.ROOT) {
            if (needsLegacyStorage(actionId, backend, request = ActionProxyRequest.LEGACY_STORAGE_ACTION)) {
                return
            }
            executeRootScreenshot(actionId)
        } else {
            requestAccessibilityAction(actionId, backend, RootCommand.Screenshot(""))
        }
    }

    private suspend fun requestAccessibilityAction(
        actionId: BloomActionId,
        backend: ActionBackend,
        rootCommand: RootCommand,
    ) {
        if (backend == ActionBackend.ROOT) {
            executeRootCommand(actionId, rootCommand)
            return
        }
        if (!HaloAccessibilityService.isConnected) {
            Log.i(TAG, "Accessibility service not connected; asking the user for ${actionId.name}")
            beginProxyRequest(actionId, ActionProxyRequest.ACCESSIBILITY_ACTION)
            return
        }
        val globalAction = globalActionFor(actionId)
        if (globalAction == null) {
            Log.e(TAG, "No accessibility action mapped for ${actionId.name}")
            notifier.showToast(actionFailedMessage(actionId))
            return
        }
        val performed = HaloAccessibilityService.performGlobalAction(globalAction)
        if (performed) {
            if (actionId == BloomActionId.SCREENSHOT) {
                notifier.showToast(appContext.getString(R.string.screenshot_taken))
            }
            Log.i(TAG, "Accessibility action ${actionId.name} completed")
        } else {
            Log.w(TAG, "Accessibility action ${actionId.name} was not performed")
            if (!HaloAccessibilityService.isConnected) {
                beginProxyRequest(actionId, ActionProxyRequest.ACCESSIBILITY_ACTION)
            } else {
                notifier.showToast(appContext.getString(R.string.action_accessibility_not_ready))
            }
        }
    }

    private fun globalActionFor(actionId: BloomActionId): Int? = when (actionId) {
        BloomActionId.SCREENSHOT -> HaloAccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT
        BloomActionId.LOCK_SCREEN -> HaloAccessibilityService.GLOBAL_ACTION_LOCK_SCREEN
        BloomActionId.NOTIFICATION_PANEL -> HaloAccessibilityService.GLOBAL_ACTION_NOTIFICATIONS
        else -> null
    }

    private suspend fun executeRootScreenshot(actionId: BloomActionId) {
        val timestampMs = System.currentTimeMillis()
        val cacheDirectory = appContext.cacheDir.absolutePath
        val path = RootCommandPolicy.screenshotPath(cacheDirectory, timestampMs)
        val file = File(path)
        val result = rootShell.run(RootCommand.Screenshot(path), confirmed = false)
        if (result !is RootCommandResult.Success) {
            Log.w(TAG, "Root screenshot failed: $result")
            showRootFailure(actionId, result)
            deleteCacheFile(file)
            return
        }
        try {
            withContext(Dispatchers.IO) {
                mediaStore.publishScreenshot(file, timestampMs)
            }
            notifier.showToast(appContext.getString(R.string.screenshot_saved))
            Log.i(TAG, "Root screenshot saved through MediaStore")
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Log.e(TAG, "Root screenshot could not be published to MediaStore", error)
            notifier.showToast(actionFailedMessage(actionId))
        } finally {
            deleteCacheFile(file)
        }
    }

    private suspend fun executeRootCommand(actionId: BloomActionId, command: RootCommand) {
        when (val result = rootShell.run(command, confirmed = false)) {
            RootCommandResult.Success -> Log.i(TAG, "Root command ${command.javaClass.simpleName} completed for ${actionId.name}")
            is RootCommandResult.Rejected -> {
                Log.w(TAG, "Root command was rejected: ${result.reason}")
                notifier.showToast(actionFailedMessage(actionId))
            }

            is RootCommandResult.Failed -> {
                Log.w(TAG, "Root command ${command.javaClass.simpleName} failed: ${result.reason}")
                showRootFailure(actionId, result)
            }
        }
    }

    private fun showRootFailure(actionId: BloomActionId, result: RootCommandResult) {
        val fallback = if (rootShell.currentStatus != RootStatus.GRANTED) {
            R.string.error_root_unavailable
        } else {
            R.string.action_failed
        }
        val message = if (fallback == R.string.error_root_unavailable) {
            appContext.getString(fallback)
        } else {
            actionFailedMessage(actionId)
        }
        notifier.showToast(message, long = true)
    }

    private fun requestRecording(kind: RecordingKind) {
        val actionId = if (kind == RecordingKind.SCREEN) {
            BloomActionId.SCREEN_RECORD
        } else {
            BloomActionId.VOICE_RECORD
        }
        when (val decision = RecordingPolicy.request(kind, recordingRepository.state.value)) {
            RecordingPolicy.RequestDecision.Start -> {
                val request = if (kind == RecordingKind.SCREEN) {
                    ActionProxyRequest.START_SCREEN_RECORD
                } else {
                    ActionProxyRequest.START_VOICE_RECORD
                }
                beginProxyRequest(actionId, request)
            }

            RecordingPolicy.RequestDecision.StopCurrent -> {
                stopRecording()
            }

            is RecordingPolicy.RequestDecision.Busy -> {
                val messageRes = if (decision.activeKind == RecordingKind.SCREEN) {
                    R.string.recording_busy_screen
                } else {
                    R.string.recording_busy_voice
                }
                notifier.showToast(appContext.getString(messageRes), long = true)
            }
        }
    }

    private fun needsLegacyStorage(
        actionId: BloomActionId,
        backend: ActionBackend,
        request: ActionProxyRequest,
    ): Boolean {
        if (!ActionPolicy.needsLegacyStoragePermission(actionId, backend, Build.VERSION.SDK_INT)) {
            return false
        }
        val granted = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.WRITE_EXTERNAL_STORAGE,
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) return false
        beginProxyRequest(actionId, request)
        return true
    }

    private fun openAssistant() {
        val intent = Intent(Intent.ACTION_VOICE_COMMAND).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            appContext.startActivity(intent)
        } catch (error: ActivityNotFoundException) {
            Log.w(TAG, "No assistant activity handles ACTION_VOICE_COMMAND", error)
            notifier.showToast(appContext.getString(R.string.assistant_unavailable))
        } catch (error: SecurityException) {
            Log.w(TAG, "Assistant launch was denied", error)
            notifier.showToast(appContext.getString(R.string.assistant_failed))
        } catch (error: RuntimeException) {
            Log.w(TAG, "Assistant could not be opened", error)
            notifier.showToast(appContext.getString(R.string.assistant_failed))
        }
    }

    private fun toggleFlashlight() {
        val result = torchController.toggle()
        when (result) {
            is TorchResult.Changed -> {
                notifier.showToast(
                    appContext.getString(
                        if (result.on) R.string.flashlight_on else R.string.flashlight_off,
                    ),
                )
            }

            is TorchResult.Failed -> {
                Log.w(TAG, "Flashlight failed: ${result.reason} (busy=${result.busy})")
                notifier.showToast(
                    appContext.getString(
                        if (result.busy) R.string.flashlight_busy else R.string.flashlight_unavailable,
                    ),
                    long = result.busy,
                )
            }
        }
    }

    private fun openSelectedApp(settings: HaloSettings) {
        val packageName = settings.openAppPackage
        if (packageName == null) {
            openHalo()
            return
        }
        val intent = appCatalog.launchIntentFor(packageName)
        if (intent == null) {
            Log.w(TAG, "Selected app $packageName has no launch intent")
            notifier.showToast(appContext.getString(R.string.open_app_unavailable), long = true)
            return
        }
        try {
            appContext.startActivity(intent)
            Log.i(TAG, "Opened selected app $packageName")
        } catch (error: ActivityNotFoundException) {
            Log.w(TAG, "Selected app $packageName was not found", error)
            notifier.showToast(appContext.getString(R.string.open_app_unavailable), long = true)
        } catch (error: SecurityException) {
            Log.w(TAG, "Opening selected app $packageName was denied", error)
            notifier.showToast(appContext.getString(R.string.open_app_unavailable), long = true)
        } catch (error: RuntimeException) {
            Log.w(TAG, "Could not open selected app $packageName", error)
            notifier.showToast(appContext.getString(R.string.open_app_unavailable), long = true)
        }
    }

    private fun openHalo() {
        val intent = Intent(appContext, MainActivity::class.java).addFlags(
            Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP,
        )
        try {
            appContext.startActivity(intent)
        } catch (error: ActivityNotFoundException) {
            Log.e(TAG, "Halo activity was not found", error)
            notifier.showToast(actionFailedMessage(BloomActionId.OPEN_APP))
        } catch (error: SecurityException) {
            Log.w(TAG, "Opening Halo was denied", error)
            notifier.showToast(actionFailedMessage(BloomActionId.OPEN_APP))
        } catch (error: RuntimeException) {
            Log.w(TAG, "Could not open Halo", error)
            notifier.showToast(actionFailedMessage(BloomActionId.OPEN_APP))
        }
    }

    private fun actionFailedMessage(actionId: BloomActionId): String {
        val label = appContext.getString(bloomActionLabelRes(actionId))
        return appContext.getString(R.string.action_failed, label)
    }

    private fun reportRecordingStartFailure(detail: String) {
        bubbleStatus.reportAlert(BubbleFailure.RECORDING_FAILED, detail)
        notifier.notifyRecordingProblem()
    }

    private fun clearStaleRecordingAlert() {
        if (bubbleStatus.alert.value?.failure == BubbleFailure.RECORDING_FAILED) {
            bubbleStatus.clearAlert()
        }
        notifier.cancelRecordingAlert()
    }

    private fun deleteCacheFile(file: File) {
        try {
            if (file.exists() && !file.delete()) {
                Log.w(TAG, "Could not delete temporary screenshot ${file.name}")
            }
        } catch (error: RuntimeException) {
            Log.w(TAG, "Could not delete temporary screenshot ${file.name}", error)
        }
    }

    private data class ProxyTicket(
        val token: String,
        val actionId: BloomActionId,
        val request: ActionProxyRequest,
    )

    private companion object {
        const val TAG = "HaloActions"
    }
}
