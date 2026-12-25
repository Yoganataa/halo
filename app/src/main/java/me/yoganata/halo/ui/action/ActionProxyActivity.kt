package me.yoganata.halo.ui.action

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import me.yoganata.halo.HaloApplication
import me.yoganata.halo.R
import me.yoganata.halo.di.AppContainer
import me.yoganata.halo.domain.action.RecordingState
import me.yoganata.halo.domain.bloom.BloomActionId
import me.yoganata.halo.domain.model.BubbleFailure
import me.yoganata.halo.service.HaloAccessibilityService
import me.yoganata.halo.service.action.ActionCoordinator
import me.yoganata.halo.service.action.ActionProxyRequest
import me.yoganata.halo.ui.theme.HaloTheme

/**
 * Invisible helper Activity for bloom actions that need a foreground context or user consent:
 * runtime microphone/storage permissions, MediaProjection consent, and accessibility guidance.
 * It finishes as soon as the gate is resolved and never exposes app content.
 */
class ActionProxyActivity : ComponentActivity() {

    private lateinit var coordinator: ActionCoordinator
    private lateinit var container: AppContainer
    private val mainHandler = Handler(Looper.getMainLooper())

    private var token: String = ""
    private var requestType: ActionProxyRequest? = null
    private var actionId: BloomActionId? = null
    private var startedFlow = false
    private var microphoneAttempted = false
    private var storageAttempted = false
    private var storagePurpose: StoragePurpose? = null
    private var openedAccessibilitySettings = false
    private var openedAppSettings = false
    private var accessibilityWaitAttempts = 0

    private var prompt by mutableStateOf<PromptSpec?>(null)

    private val accessibilityPoll = object : Runnable {
        override fun run() {
            if (isFinishing || isDestroyed) return
            if (HaloAccessibilityService.isConnected) {
                prompt = null
                coordinator.retryActionAfterProxy(token)
                finish()
                return
            }
            if (accessibilityWaitAttempts < MAX_ACCESSIBILITY_WAIT_ATTEMPTS) {
                accessibilityWaitAttempts++
                mainHandler.postDelayed(this, ACCESSIBILITY_POLL_INTERVAL_MS)
                return
            }
            val enabledInSettings = HaloAccessibilityService.isEnabledInSettings(this@ActionProxyActivity)
            prompt = accessibilityPrompt(
                messageRes = if (enabledInSettings) {
                    R.string.permission_accessibility_not_ready
                } else {
                    R.string.permission_accessibility_still_off
                },
            )
        }
    }

    private val recordingStartWatch = object : Runnable {
        override fun run() {
            if (isFinishing || isDestroyed) return
            val state = container.recordingRepository.state.value
            val failed = container.bubbleStatus.alert.value?.failure == BubbleFailure.RECORDING_FAILED
            if (state is RecordingState.Active || failed || SystemClock.uptimeMillis() >= recordingWatchDeadlineMs) {
                finish()
            } else {
                mainHandler.postDelayed(this, RECORDING_WATCH_INTERVAL_MS)
            }
        }
    }
    private var recordingWatchDeadlineMs = 0L

    private val microphoneLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        mainHandler.post {
            if (!isFinishing && !isDestroyed) handleMicrophoneResult(granted)
        }
    }

    private val storageLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        mainHandler.post {
            if (!isFinishing && !isDestroyed) handleStorageResult(granted)
        }
    }

    private val screenCaptureLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        mainHandler.post {
            if (!isFinishing && !isDestroyed) {
                handleScreenCaptureResult(result.resultCode, result.data)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        container = (application as HaloApplication).container
        coordinator = container.actionCoordinator
        token = intent.getStringExtra(EXTRA_TOKEN).orEmpty()
        requestType = intent.getStringExtra(EXTRA_REQUEST_TYPE)?.let { name ->
            ActionProxyRequest.entries.firstOrNull { it.name == name }
        }
        actionId = intent.getStringExtra(EXTRA_ACTION_ID)?.let { name ->
            BloomActionId.entries.firstOrNull { it.name == name }
        }
        if (
            token.isEmpty() ||
            requestType == null ||
            actionId == null ||
            !coordinator.isProxyTicketValid(token)
        ) {
            Log.w(TAG, "Action proxy request is missing or no longer valid")
            finish()
            return
        }

        setContent {
            HaloTheme {
                val currentPrompt = prompt
                if (currentPrompt != null) {
                    ProxyDialog(spec = currentPrompt, onDismiss = ::cancelFlow)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (token.isEmpty() || requestType == null || isFinishing) return
        if (!startedFlow) {
            startedFlow = true
            startFlow()
            return
        }
        if (openedAccessibilitySettings) {
            openedAccessibilitySettings = false
            accessibilityWaitAttempts = 0
            mainHandler.removeCallbacks(accessibilityPoll)
            prompt = accessibilityPrompt(messageRes = R.string.permission_accessibility_not_ready)
            accessibilityPoll.run()
        }
        if (openedAppSettings) {
            openedAppSettings = false
            resumeAfterAppSettings()
        }
    }

    private fun startFlow() {
        when (requestType) {
            ActionProxyRequest.ACCESSIBILITY_ACTION -> {
                if (HaloAccessibilityService.isConnected) {
                    retryAndFinish()
                } else {
                    prompt = accessibilityPrompt(messageRes = null)
                }
            }

            ActionProxyRequest.START_VOICE_RECORD -> proceedVoice()
            ActionProxyRequest.START_SCREEN_RECORD -> proceedScreen()
            ActionProxyRequest.LEGACY_STORAGE_ACTION -> proceedLegacyStorage()
            null -> finish()
        }
    }

    private fun proceedVoice() {
        if (!hasMicrophonePermission()) {
            if (microphoneAttempted) {
                prompt = microphoneDeniedPrompt()
            } else {
                prompt = microphoneRationalePrompt()
            }
            return
        }
        if (needsLegacyStoragePermission()) {
            storagePurpose = StoragePurpose.VOICE
            if (storageAttempted) {
                prompt = storageDeniedPrompt()
            } else {
                prompt = storageRationalePrompt()
            }
            return
        }
        startVoiceRecording()
    }

    private fun proceedScreen() {
        if (needsLegacyStoragePermission()) {
            storagePurpose = StoragePurpose.SCREEN
            if (storageAttempted) {
                prompt = storageDeniedPrompt()
            } else {
                prompt = storageRationalePrompt()
            }
            return
        }
        launchScreenCaptureConsent()
    }

    private fun proceedLegacyStorage() {
        if (!needsLegacyStoragePermission()) {
            retryAndFinish()
            return
        }
        storagePurpose = StoragePurpose.LEGACY
        if (storageAttempted) {
            prompt = storageDeniedPrompt()
        } else {
            prompt = storageRationalePrompt()
        }
    }

    private fun microphoneRationalePrompt(): PromptSpec = PromptSpec(
        title = getString(R.string.permission_microphone_title),
        body = getString(R.string.permission_microphone_body),
        primaryLabel = getString(R.string.permission_microphone_allow),
        onPrimary = {
            prompt = null
            microphoneAttempted = true
            microphoneLauncher.launch(Manifest.permission.RECORD_AUDIO)
        },
        secondaryLabel = getString(R.string.permission_cancel),
        onSecondary = ::cancelFlow,
    )

    private fun microphoneDeniedPrompt(): PromptSpec {
        val canAskAgain = shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO)
        return if (canAskAgain) {
            PromptSpec(
                title = getString(R.string.permission_microphone_title),
                body = getString(R.string.permission_microphone_body),
                message = getString(R.string.permission_microphone_denied),
                primaryLabel = getString(R.string.permission_retry),
                onPrimary = {
                    prompt = null
                    microphoneLauncher.launch(Manifest.permission.RECORD_AUDIO)
                },
                secondaryLabel = getString(R.string.permission_open_settings),
                onSecondary = ::openAppSettings,
            )
        } else {
            PromptSpec(
                title = getString(R.string.permission_microphone_title),
                body = getString(R.string.permission_microphone_body),
                message = getString(R.string.permission_microphone_blocked),
                primaryLabel = getString(R.string.permission_open_settings),
                onPrimary = ::openAppSettings,
                secondaryLabel = getString(R.string.permission_cancel),
                onSecondary = ::cancelFlow,
            )
        }
    }

    private fun storageRationalePrompt(): PromptSpec = PromptSpec(
        title = getString(R.string.permission_storage_title),
        body = getString(R.string.permission_storage_body),
        primaryLabel = getString(R.string.permission_storage_allow),
        onPrimary = {
            prompt = null
            storageAttempted = true
            storageLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        },
        secondaryLabel = getString(R.string.permission_cancel),
        onSecondary = ::cancelFlow,
    )

    private fun storageDeniedPrompt(): PromptSpec {
        val canAskAgain = shouldShowRequestPermissionRationale(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        return if (canAskAgain) {
            PromptSpec(
                title = getString(R.string.permission_storage_title),
                body = getString(R.string.permission_storage_body),
                message = getString(R.string.permission_storage_denied),
                primaryLabel = getString(R.string.permission_retry),
                onPrimary = {
                    prompt = null
                    storageLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                },
                secondaryLabel = getString(R.string.permission_open_settings),
                onSecondary = ::openAppSettings,
            )
        } else {
            PromptSpec(
                title = getString(R.string.permission_storage_title),
                body = getString(R.string.permission_storage_body),
                message = getString(R.string.permission_storage_blocked),
                primaryLabel = getString(R.string.permission_open_settings),
                onPrimary = ::openAppSettings,
                secondaryLabel = getString(R.string.permission_cancel),
                onSecondary = ::cancelFlow,
            )
        }
    }

    private fun accessibilityPrompt(messageRes: Int?): PromptSpec = PromptSpec(
        title = getString(R.string.permission_accessibility_title),
        body = getString(R.string.permission_accessibility_body),
        message = messageRes?.let { getString(it) },
        primaryLabel = getString(R.string.permission_accessibility_allow),
        onPrimary = {
            mainHandler.removeCallbacks(accessibilityPoll)
            openAccessibilitySettings()
        },
        secondaryLabel = getString(R.string.permission_cancel),
        onSecondary = ::cancelFlow,
    )

    private fun handleMicrophoneResult(granted: Boolean) {
        if (granted) {
            prompt = null
            proceedVoice()
        } else {
            prompt = microphoneDeniedPrompt()
        }
    }

    private fun handleStorageResult(granted: Boolean) {
        if (granted) {
            prompt = null
            when (storagePurpose) {
                StoragePurpose.VOICE -> proceedVoice()
                StoragePurpose.SCREEN -> proceedScreen()
                StoragePurpose.LEGACY -> retryAndFinish()
                null -> finish()
            }
        } else {
            prompt = storageDeniedPrompt()
        }
    }

    private fun launchScreenCaptureConsent() {
        val manager = getSystemService(MediaProjectionManager::class.java)
        if (manager == null) {
            coordinator.failProxyStart(token, "MediaProjectionManager unavailable")
            finish()
            return
        }
        try {
            screenCaptureLauncher.launch(manager.createScreenCaptureIntent())
        } catch (error: ActivityNotFoundException) {
            Log.w(TAG, "Screen capture consent activity is unavailable", error)
            coordinator.failProxyStart(token, "No MediaProjection consent activity")
            finish()
        } catch (error: SecurityException) {
            Log.w(TAG, "Screen capture consent was denied", error)
            coordinator.failProxyStart(token, "SecurityException: ${error.message.orEmpty()}")
            finish()
        } catch (error: RuntimeException) {
            Log.w(TAG, "Screen capture consent could not be launched", error)
            coordinator.failProxyStart(token, "${error.javaClass.simpleName}: ${error.message.orEmpty()}")
            finish()
        }
    }

    private fun handleScreenCaptureResult(resultCode: Int, data: Intent?) {
        prompt = null
        if (resultCode == Activity.RESULT_OK && data != null) {
            val started = coordinator.startScreenFromProxy(token, this, resultCode, data)
            if (started) {
                awaitRecordingStart()
            } else {
                finish()
            }
        } else {
            Log.i(TAG, "Screen recording consent was cancelled")
            coordinator.finishProxy(token)
            container.notifier.showToast(getString(R.string.screen_record_permission_cancelled))
            finish()
        }
    }

    private fun startVoiceRecording() {
        prompt = null
        val started = coordinator.startVoiceFromProxy(token, this)
        if (started) {
            awaitRecordingStart()
        } else {
            finish()
        }
    }

    /**
     * Keeps this transparent Activity resumed until the recording foreground service reports
     * Active, so Android 14+ can verify a foreground context for the microphone service.
     */
    private fun awaitRecordingStart() {
        recordingWatchDeadlineMs = SystemClock.uptimeMillis() + RECORDING_START_TIMEOUT_MS
        mainHandler.removeCallbacks(recordingStartWatch)
        mainHandler.postDelayed(recordingStartWatch, RECORDING_WATCH_INTERVAL_MS)
    }

    private fun openAppSettings() {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            "package:$packageName".toUri(),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            startActivity(intent)
            openedAppSettings = true
        } catch (error: ActivityNotFoundException) {
            Log.w(TAG, "Application details settings are unavailable", error)
            container.notifier.showToast(getString(R.string.permission_settings_unavailable))
        } catch (error: SecurityException) {
            Log.w(TAG, "Application details settings were denied", error)
            container.notifier.showToast(getString(R.string.permission_settings_unavailable))
        } catch (error: RuntimeException) {
            Log.w(TAG, "Could not open application details settings", error)
            container.notifier.showToast(getString(R.string.permission_settings_unavailable))
        }
    }

    private fun resumeAfterAppSettings() {
        when (requestType) {
            ActionProxyRequest.START_VOICE_RECORD -> proceedVoice()
            ActionProxyRequest.START_SCREEN_RECORD -> proceedScreen()
            ActionProxyRequest.LEGACY_STORAGE_ACTION -> proceedLegacyStorage()
            else -> Unit
        }
    }

    private fun openAccessibilitySettings() {
        val candidates = listOf(
            Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS),
            Intent(Settings.ACTION_SETTINGS),
        )
        for (intent in candidates) {
            try {
                openedAccessibilitySettings = true
                startActivity(intent)
                return
            } catch (error: ActivityNotFoundException) {
                openedAccessibilitySettings = false
                Log.w(TAG, "Accessibility settings are unavailable; trying fallback", error)
            } catch (error: SecurityException) {
                openedAccessibilitySettings = false
                Log.w(TAG, "Accessibility settings were denied; trying fallback", error)
            } catch (error: RuntimeException) {
                openedAccessibilitySettings = false
                Log.w(TAG, "Could not open accessibility settings; trying fallback", error)
            }
        }
        container.notifier.showToast(getString(R.string.permission_settings_unavailable))
    }

    private fun retryAndFinish() {
        prompt = null
        coordinator.retryActionAfterProxy(token)
        finish()
    }

    private fun cancelFlow() {
        prompt = null
        mainHandler.removeCallbacks(accessibilityPoll)
        mainHandler.removeCallbacks(recordingStartWatch)
        coordinator.finishProxy(token)
        finish()
    }

    private fun hasMicrophonePermission(): Boolean = ContextCompat.checkSelfPermission(
        this,
        Manifest.permission.RECORD_AUDIO,
    ) == PackageManager.PERMISSION_GRANTED

    private fun storagePermissionGranted(): Boolean = ContextCompat.checkSelfPermission(
        this,
        Manifest.permission.WRITE_EXTERNAL_STORAGE,
    ) == PackageManager.PERMISSION_GRANTED

    private fun needsLegacyStoragePermission(): Boolean =
        Build.VERSION.SDK_INT <= Build.VERSION_CODES.P && !storagePermissionGranted()

    override fun onDestroy() {
        mainHandler.removeCallbacksAndMessages(null)
        if (::coordinator.isInitialized && !isChangingConfigurations) {
            coordinator.finishProxy(token)
        }
        super.onDestroy()
    }

    private enum class StoragePurpose {
        VOICE,
        SCREEN,
        LEGACY,
    }

    companion object {
        private const val TAG = "HaloActionProxy"
        private const val EXTRA_TOKEN = "me.yoganata.halo.extra.PROXY_TOKEN"
        private const val EXTRA_REQUEST_TYPE = "me.yoganata.halo.extra.PROXY_REQUEST"
        private const val EXTRA_ACTION_ID = "me.yoganata.halo.extra.PROXY_ACTION"
        private const val MAX_ACCESSIBILITY_WAIT_ATTEMPTS = 10
        private const val ACCESSIBILITY_POLL_INTERVAL_MS = 150L
        private const val RECORDING_START_TIMEOUT_MS = 2_500L
        private const val RECORDING_WATCH_INTERVAL_MS = 50L

        fun createIntent(
            context: Context,
            token: String,
            request: ActionProxyRequest,
            actionId: BloomActionId,
        ): Intent = Intent(context, ActionProxyActivity::class.java)
            .addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_NO_ANIMATION or
                    Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS,
            )
            .putExtra(EXTRA_TOKEN, token)
            .putExtra(EXTRA_REQUEST_TYPE, request.name)
            .putExtra(EXTRA_ACTION_ID, actionId.name)
    }
}

private data class PromptSpec(
    val title: String,
    val body: String,
    val message: String? = null,
    val primaryLabel: String,
    val onPrimary: () -> Unit,
    val secondaryLabel: String? = null,
    val onSecondary: (() -> Unit)? = null,
)

@Composable
private fun ProxyDialog(spec: PromptSpec, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(text = spec.title, style = MaterialTheme.typography.titleLarge)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(text = spec.body, style = MaterialTheme.typography.bodyMedium)
                spec.message?.let { message ->
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = spec.onPrimary,
                shape = CircleShape,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(text = spec.primaryLabel, style = MaterialTheme.typography.labelLarge)
            }
        },
        dismissButton = if (spec.secondaryLabel != null) {
            {
                TextButton(
                    onClick = spec.onSecondary ?: onDismiss,
                    shape = CircleShape,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(
                        text = spec.secondaryLabel,
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        } else {
            null
        },
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
