package me.yoganata.halo.data.volume

import android.app.AppOpsManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.os.Build
import android.os.Process
import android.util.Log
import androidx.core.content.ContextCompat
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.shareIn
import me.yoganata.halo.domain.model.VolumeLevel
import me.yoganata.halo.domain.volume.AudioHardeningPolicy
import me.yoganata.halo.domain.volume.VolumeAdjustResult
import me.yoganata.halo.domain.volume.VolumeController
import me.yoganata.halo.domain.volume.VolumePanelResult

class AndroidVolumeController(
    context: Context,
    scope: CoroutineScope,
) : VolumeController {

    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(AudioManager::class.java)

    override fun currentMusicLevel(): VolumeLevel = readMusicLevel()

    /**
     * One shared receiver for the bubble service and the visible settings screen, so adjusting
     * volume never queries AudioManager twice or wakes both collectors separately. The receiver
     * exists only while at least one collector (service or UI) is active.
     */
    private val sharedMusicLevel: Flow<VolumeLevel> = callbackFlow {
        trySend(readMusicLevel())

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                // Re-read from AudioManager: broadcast extras are hidden API and not reliable on every ROM.
                trySend(readMusicLevel())
            }
        }
        val filter = IntentFilter().apply {
            addAction(ACTION_VOLUME_CHANGED)
            addAction(ACTION_STREAM_MUTE_CHANGED)
        }

        var registered = false
        try {
            // System broadcast: the exported flag is required on Android 14+ for highly privileged senders.
            ContextCompat.registerReceiver(appContext, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
            registered = true
        } catch (error: RuntimeException) {
            Log.w(TAG, "Volume observer could not be registered", error)
        }

        awaitClose {
            if (!registered) return@awaitClose
            try {
                appContext.unregisterReceiver(receiver)
            } catch (error: IllegalArgumentException) {
                Log.w(TAG, "Volume observer was already unregistered", error)
            }
        }
    }.distinctUntilChanged().shareIn(
        scope = scope,
        started = SharingStarted.WhileSubscribed(),
        replay = 1,
    )

    override fun observeMusicLevel(): Flow<VolumeLevel> = sharedMusicLevel

    override fun showSystemVolumePanel(): VolumePanelResult {
        val blockedReason = backgroundVolumeBlockedReason()
        if (blockedReason != null) {
            Log.w(TAG, "System volume panel is blocked by background audio hardening ($blockedReason)")
            return VolumePanelResult.Blocked(blockedReason)
        }
        return try {
            audioManager.adjustStreamVolume(
                AudioManager.STREAM_MUSIC,
                AudioManager.ADJUST_SAME,
                AudioManager.FLAG_SHOW_UI,
            )
            VolumePanelResult.Shown
        } catch (error: SecurityException) {
            Log.w(TAG, "System volume panel was rejected", error)
            VolumePanelResult.Failed(error.javaClass.simpleName)
        } catch (error: RuntimeException) {
            Log.w(TAG, "System volume panel failed", error)
            VolumePanelResult.Failed(error.javaClass.simpleName)
        }
    }

    override fun adjustMusicVolume(steps: Int): VolumeAdjustResult {
        if (steps == 0) return VolumeAdjustResult.Applied(0)
        val blockedReason = backgroundVolumeBlockedReason()
        if (blockedReason != null) {
            Log.w(TAG, "Background volume change is blocked by audio hardening ($blockedReason)")
            return VolumeAdjustResult.Blocked(blockedReason)
        }
        val direction = if (steps > 0) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER
        return try {
            repeat(abs(steps)) {
                audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, 0)
            }
            VolumeAdjustResult.Applied(steps)
        } catch (error: SecurityException) {
            Log.w(TAG, "Volume change was rejected", error)
            VolumeAdjustResult.Failed(error.javaClass.simpleName)
        } catch (error: RuntimeException) {
            Log.w(TAG, "Volume change failed", error)
            VolumeAdjustResult.Failed(error.javaClass.simpleName)
        }
    }

    /**
     * Reads the Android 17 AppOps gates that AudioService uses to silently drop volume calls.
     * Returns null on older releases or when AppOps cannot be queried, so the call still runs
     * and real exceptions are reported by [showSystemVolumePanel] or [adjustMusicVolume].
     */
    private fun backgroundVolumeBlockedReason(): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.CINNAMON_BUN) return null
        val appOps = appContext.getSystemService(AppOpsManager::class.java) ?: return null
        return try {
            val uid = Process.myUid()
            val packageName = appContext.packageName
            val partial = appOps.checkOpNoThrow(OPSTR_CONTROL_AUDIO_PARTIAL, uid, packageName)
            val full = appOps.checkOpNoThrow(OPSTR_CONTROL_AUDIO, uid, packageName)
            AudioHardeningPolicy.blockedReason(partial, full)
        } catch (error: RuntimeException) {
            Log.w(TAG, "Could not check background audio app-ops", error)
            null
        }
    }

    private fun readMusicLevel(): VolumeLevel {
        val maxLevel = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val level = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        val muted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            audioManager.isStreamMute(AudioManager.STREAM_MUSIC)
        } else {
            false
        }
        return VolumeLevel(level = level, maxLevel = maxLevel, isMuted = muted)
    }

    private companion object {
        const val TAG = "HaloVolume"
        const val ACTION_VOLUME_CHANGED = "android.media.VOLUME_CHANGED_ACTION"
        const val ACTION_STREAM_MUTE_CHANGED = "android.media.STREAM_MUTE_CHANGED_ACTION"
        const val OPSTR_CONTROL_AUDIO_PARTIAL = "android:control_audio_partial"
        const val OPSTR_CONTROL_AUDIO = "android:control_audio"
    }
}
