package me.yoganata.halo.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import me.yoganata.halo.HaloApplication
import me.yoganata.halo.domain.boot.BootStartPolicy
import me.yoganata.halo.domain.device.DeviceSupport
import me.yoganata.halo.domain.model.BubbleFailure

/**
 * Starts the bubble after a reboot when the user enabled "Mulai saat boot", overlay access is
 * still granted and the device is supported. BOOT_COMPLETED is delivered after the user unlocks
 * the device, so credential-protected DataStore settings are readable here.
 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val application = context.applicationContext as? HaloApplication
        if (application == null) {
            Log.w(TAG, "Boot start skipped: unexpected application context")
            return
        }
        val pending = goAsync()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope.launch {
            try {
                val settings = application.container.settingsRepository.settings.first()
                val overlayGranted = Settings.canDrawOverlays(context)
                val supported = application.container.deviceSupport == DeviceSupport.SUPPORTED
                if (!BootStartPolicy.shouldStart(settings.startOnBoot, overlayGranted, supported)) {
                    Log.i(
                        TAG,
                        "Boot start skipped (startOnBoot=${settings.startOnBoot}, " +
                            "overlay=$overlayGranted, supported=$supported)",
                    )
                    return@launch
                }
                try {
                    BubbleServiceController.start(context)
                    Log.i(TAG, "Halo bubble start requested after boot")
                } catch (error: RuntimeException) {
                    Log.w(TAG, "Could not start Halo after boot", error)
                    application.container.bubbleStatus.reportFailure(
                        BubbleFailure.FOREGROUND_SERVICE_DENIED,
                        "Boot start: ${error.javaClass.simpleName}: ${error.message.orEmpty()}",
                    )
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Log.w(TAG, "Could not read settings for boot start", error)
            } finally {
                scope.cancel()
                pending.finish()
            }
        }
    }

    private companion object {
        const val TAG = "HaloBootReceiver"
    }
}
