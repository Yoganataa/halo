package me.yoganata.halo.service

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat

/** Small entry point so the Activity/ViewModel never builds service intents itself. */
object BubbleServiceController {
    fun start(context: Context) {
        val intent = Intent(context, VolumeBubbleService::class.java)
            .setAction(VolumeBubbleService.ACTION_START)
        ContextCompat.startForegroundService(context, intent)
    }

    fun stop(context: Context): Boolean =
        context.stopService(Intent(context, VolumeBubbleService::class.java))
}
