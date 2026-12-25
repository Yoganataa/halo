package me.yoganata.halo.service

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import me.yoganata.halo.R
import me.yoganata.halo.domain.action.RecordingKind
import me.yoganata.halo.domain.model.BubbleFailure
import me.yoganata.halo.ui.MainActivity

/** Owns Halo's notification channels, recording notifications and problem alerts. */
class HaloNotifier(private val context: Context) {

    fun ensureChannels() {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val serviceChannel = NotificationChannel(
            CHANNEL_SERVICE,
            context.getString(R.string.notification_channel_service_name),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = context.getString(R.string.notification_channel_service_description)
            setShowBadge(false)
            enableVibration(false)
            setSound(null, null)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        val alertChannel = NotificationChannel(
            CHANNEL_ALERTS,
            context.getString(R.string.notification_channel_alert_name),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = context.getString(R.string.notification_channel_alert_description)
            setShowBadge(true)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        val recordingChannel = NotificationChannel(
            CHANNEL_RECORDING,
            context.getString(R.string.notification_channel_recording_name),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = context.getString(R.string.notification_channel_recording_description)
            setShowBadge(false)
            enableVibration(false)
            setSound(null, null)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        manager.createNotificationChannels(listOf(serviceChannel, alertChannel, recordingChannel))
    }

    fun buildServiceNotification(): Notification = NotificationCompat.Builder(context, CHANNEL_SERVICE)
        .setSmallIcon(R.drawable.ic_stat_halo)
        .setColor(ContextCompat.getColor(context, R.color.halo_accent))
        .setContentTitle(context.getString(R.string.notification_title))
        .setContentText(context.getString(R.string.notification_text))
        .setStyle(
            NotificationCompat.BigTextStyle()
                .bigText(context.getString(R.string.notification_text)),
        )
        .setContentIntent(activityPendingIntent(REQUEST_OPEN_FROM_SERVICE, 0))
        .addAction(
            0,
            context.getString(R.string.notification_stop),
            stopPendingIntent(),
        )
        // Not ongoing: Android 13+ lets the user swipe the FGS notification away while the
        // bubble keeps running. Android 12 and lower still treat it as a service notification.
        .setAutoCancel(false)
        .setOnlyAlertOnce(true)
        .setSilent(true)
        .setCategory(NotificationCompat.CATEGORY_SERVICE)
        .setPriority(NotificationCompat.PRIORITY_LOW)
        .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
        .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
        .build()

    /**
     * True when the "Bubble aktif" notification is not shown in the drawer: notifications are off
     * (the Android 13+ default because Halo never prompts) or the user turned off the channel.
     */
    fun isServiceNotificationHidden(): Boolean {
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return true
        val manager = context.getSystemService(NotificationManager::class.java) ?: return false
        val channel = manager.getNotificationChannel(CHANNEL_SERVICE) ?: return false
        return channel.importance == NotificationManager.IMPORTANCE_NONE
    }

    fun buildRecordingNotification(kind: RecordingKind): Notification {
        val titleRes = when (kind) {
            RecordingKind.SCREEN -> R.string.recording_notification_screen_title
            RecordingKind.VOICE -> R.string.recording_notification_voice_title
        }
        return NotificationCompat.Builder(context, CHANNEL_RECORDING)
            .setSmallIcon(R.drawable.ic_stat_halo)
            .setColor(ContextCompat.getColor(context, R.color.halo_recording))
            .setContentTitle(context.getString(titleRes))
            .setContentText(context.getString(R.string.recording_notification_text))
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText(context.getString(R.string.recording_notification_text)),
            )
            .setContentIntent(activityPendingIntent(REQUEST_OPEN_FROM_RECORDING, 0))
            .addAction(
                0,
                context.getString(R.string.action_stop_recording),
                stopRecordingPendingIntent(),
            )
            .setOngoing(true)
            .setAutoCancel(false)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    /**
     * Warns about background audio failures. Uses the alert channel when notifications are allowed
     * and falls back to a toast so the failure is never silent.
     */
    @SuppressLint("MissingPermission")
    fun notifyVolumeProblem(failure: BubbleFailure, detail: String?) {
        val (titleRes, textRes) = when (failure) {
            BubbleFailure.VOLUME_CHANGE_BLOCKED ->
                R.string.alert_volume_blocked_title to R.string.alert_volume_blocked_text
            BubbleFailure.VOLUME_PANEL_FAILED ->
                R.string.alert_volume_panel_title to R.string.alert_volume_panel_text
            BubbleFailure.VOLUME_CHANGE_FAILED ->
                R.string.alert_volume_change_failed_title to R.string.alert_volume_change_failed_text
            else -> return
        }
        ensureChannels()
        val title = context.getString(titleRes)
        val text = context.getString(textRes)
        val notificationManager = NotificationManagerCompat.from(context)

        if (!notificationManager.areNotificationsEnabled()) {
            showToast("$title. $text", long = true)
            return
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.ic_stat_halo)
            .setColor(ContextCompat.getColor(context, R.color.halo_accent))
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ERROR)
            .setAutoCancel(true)
            .setContentIntent(activityPendingIntent(REQUEST_OPEN_FROM_ALERT, 0))
            .build()

        try {
            notificationManager.notify(ALERT_NOTIFICATION_ID, notification)
        } catch (error: SecurityException) {
            Log.w(TAG, "Alert notification was rejected; falling back to toast", error)
            showToast("$title. $text", long = true)
        } catch (error: RuntimeException) {
            Log.w(TAG, "Alert notification failed; falling back to toast", error)
            showToast("$title. $text", long = true)
        }
    }

    /** Reports a failed recording after the service already stopped; falls back to a toast. */
    @SuppressLint("MissingPermission")
    fun notifyRecordingProblem() {
        ensureChannels()
        val title = context.getString(R.string.recording_failed_title)
        val text = context.getString(R.string.recording_failed_text)
        val notificationManager = NotificationManagerCompat.from(context)
        if (!notificationManager.areNotificationsEnabled()) {
            showToast("$title. $text", long = true)
            return
        }
        val notification = NotificationCompat.Builder(context, CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.ic_stat_halo)
            .setColor(ContextCompat.getColor(context, R.color.halo_recording))
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ERROR)
            .setAutoCancel(true)
            .setContentIntent(activityPendingIntent(REQUEST_OPEN_FROM_RECORDING_ALERT, 0))
            .build()
        try {
            notificationManager.notify(RECORDING_ALERT_NOTIFICATION_ID, notification)
        } catch (error: SecurityException) {
            Log.w(TAG, "Recording alert was rejected; falling back to toast", error)
            showToast("$title. $text", long = true)
        } catch (error: RuntimeException) {
            Log.w(TAG, "Recording alert failed; falling back to toast", error)
            showToast("$title. $text", long = true)
        }
    }

    fun cancelVolumeAlert() {
        cancelNotification(ALERT_NOTIFICATION_ID)
    }

    fun cancelRecordingAlert() {
        cancelNotification(RECORDING_ALERT_NOTIFICATION_ID)
    }

    fun showToast(message: String, long: Boolean = false) {
        try {
            Toast.makeText(context, message, if (long) Toast.LENGTH_LONG else Toast.LENGTH_SHORT).show()
        } catch (error: RuntimeException) {
            Log.w(TAG, "Could not show toast: $message", error)
        }
    }

    private fun cancelNotification(id: Int) {
        try {
            NotificationManagerCompat.from(context).cancel(id)
        } catch (error: RuntimeException) {
            Log.w(TAG, "Could not cancel notification $id", error)
        }
    }

    private fun activityPendingIntent(requestCode: Int, flags: Int): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            this.flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE or flags,
        )
    }

    private fun stopPendingIntent(): PendingIntent {
        val intent = Intent(context, VolumeBubbleService::class.java).setAction(VolumeBubbleService.ACTION_STOP)
        return PendingIntent.getService(
            context,
            REQUEST_STOP_SERVICE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun stopRecordingPendingIntent(): PendingIntent {
        val intent = Intent(context, HaloRecordingService::class.java)
            .setAction(HaloRecordingService.ACTION_STOP)
        return PendingIntent.getService(
            context,
            REQUEST_STOP_RECORDING,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    companion object {
        const val CHANNEL_SERVICE = "halo_service"
        const val CHANNEL_ALERTS = "halo_alerts"
        const val CHANNEL_RECORDING = "halo_recording"
        const val ALERT_NOTIFICATION_ID = 4102
        const val RECORDING_ALERT_NOTIFICATION_ID = 4202
        private const val REQUEST_OPEN_FROM_SERVICE = 4103
        private const val REQUEST_OPEN_FROM_ALERT = 4104
        private const val REQUEST_STOP_SERVICE = 4105
        private const val REQUEST_OPEN_FROM_RECORDING = 4203
        private const val REQUEST_OPEN_FROM_RECORDING_ALERT = 4204
        private const val REQUEST_STOP_RECORDING = 4205
        private const val TAG = "HaloNotifier"
    }
}
