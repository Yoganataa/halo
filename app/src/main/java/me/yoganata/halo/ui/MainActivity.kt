package me.yoganata.halo.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.provider.Settings as AndroidSettings
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.yoganata.halo.ui.theme.HaloTheme

class MainActivity : ComponentActivity() {

    private val viewModel: HaloViewModel by viewModels { HaloViewModel.factory(application) }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)

        setContent {
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            val lifecycleOwner = LocalLifecycleOwner.current

            DisposableEffect(lifecycleOwner) {
                val observer = LifecycleEventObserver { _, event ->
                    if (event == Lifecycle.Event.ON_RESUME) {
                        // Picks up overlay/notification changes made in system settings.
                        viewModel.refreshPermissions()
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
            }

            HaloTheme {
                HaloHomeScreen(
                    state = state,
                    onOpenOverlaySettings = ::openOverlaySettings,
                    onRefreshPermissions = viewModel::refreshPermissions,
                    onActivate = viewModel::activate,
                    onDeactivate = viewModel::deactivate,
                    onOpenNotificationSettings = ::openNotificationSettings,
                    onDismissError = viewModel::dismissError,
                    onRootModeChanged = viewModel::setRootMode,
                    onStartOnBootChanged = viewModel::setStartOnBoot,
                    onStopRecording = viewModel::stopRecording,
                    onBloomActionsChanged = viewModel::setBloomActions,
                    onIdleOpacityChanged = viewModel::setIdleOpacity,
                    onOpenAppPackageChanged = viewModel::setOpenAppPackage,
                    onRefreshLaunchableApps = viewModel::refreshLaunchableApps,
                )
            }
        }
    }

    private fun openOverlaySettings() {
        val packageUri = "package:$packageName".toUri()
        val candidates = listOf(
            Intent(AndroidSettings.ACTION_MANAGE_OVERLAY_PERMISSION, packageUri),
            Intent(AndroidSettings.ACTION_MANAGE_OVERLAY_PERMISSION),
            Intent(AndroidSettings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri),
        )
        if (!startFirstAvailable(candidates)) {
            viewModel.onOverlaySettingsUnavailable()
        }
    }

    private fun openNotificationSettings() {
        val candidates = listOf(
            Intent(AndroidSettings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(AndroidSettings.EXTRA_APP_PACKAGE, packageName),
            Intent(AndroidSettings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:$packageName".toUri()),
        )
        if (!startFirstAvailable(candidates)) {
            viewModel.onNotificationSettingsUnavailable()
        }
    }

    private fun startFirstAvailable(intents: List<Intent>): Boolean {
        for (intent in intents) {
            try {
                startActivity(intent)
                return true
            } catch (error: ActivityNotFoundException) {
                Log.w(TAG, "No settings screen for ${intent.action}; trying fallback", error)
            } catch (error: SecurityException) {
                Log.w(TAG, "Settings screen ${intent.action} was denied; trying fallback", error)
            } catch (error: RuntimeException) {
                Log.w(TAG, "Could not open settings screen ${intent.action}; trying fallback", error)
            }
        }
        return false
    }

    private companion object {
        const val TAG = "HaloMainActivity"
    }
}
