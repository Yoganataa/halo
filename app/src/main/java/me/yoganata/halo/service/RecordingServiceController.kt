package me.yoganata.halo.service

import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.ContextCompat

/** Starts and stops [HaloRecordingService] without leaking recording intents into the UI. */
object RecordingServiceController {
    private const val TAG = "HaloRecordingCtl"

    fun startScreen(context: Context, resultCode: Int, data: Intent) {
        val intent = Intent(context, HaloRecordingService::class.java)
            .setAction(HaloRecordingService.ACTION_START_SCREEN)
            .putExtra(HaloRecordingService.EXTRA_RESULT_CODE, resultCode)
            .putExtra(HaloRecordingService.EXTRA_SCREEN_CAPTURE_DATA, data)
        ContextCompat.startForegroundService(context, intent)
    }

    fun startVoice(context: Context) {
        val intent = Intent(context, HaloRecordingService::class.java)
            .setAction(HaloRecordingService.ACTION_START_VOICE)
        ContextCompat.startForegroundService(context, intent)
    }

    /** Returns false when the running service could not receive the stop request. */
    fun stop(context: Context): Boolean = try {
        val intent = Intent(context, HaloRecordingService::class.java)
            .setAction(HaloRecordingService.ACTION_STOP)
        context.startService(intent)
        true
    } catch (error: RuntimeException) {
        Log.w(TAG, "Could not send stop request to the recording service", error)
        false
    }
}
