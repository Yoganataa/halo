package me.yoganata.halo.service

import android.Manifest
import android.app.Activity
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.MediaRecorder
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.DisplayMetrics
import android.util.Log
import android.view.Surface
import android.view.WindowManager
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import me.yoganata.halo.HaloApplication
import me.yoganata.halo.R
import me.yoganata.halo.data.media.RecordingMediaOutput
import me.yoganata.halo.di.AppContainer
import me.yoganata.halo.domain.action.RecordingKind
import me.yoganata.halo.domain.action.RecordingState
import me.yoganata.halo.domain.model.BubbleFailure

/**
 * Foreground service for the single active screen or voice recording. It uses MediaProjection
 * (screen) or MediaRecorder with the microphone, writes through MediaStore, and keeps the
 * recording notification with a stop action. Only one recording session runs at a time.
 */
class HaloRecordingService : Service() {

    private val mainHandler = Handler(Looper.getMainLooper())
    private lateinit var container: AppContainer

    private var activeKind: RecordingKind? = null
    private var mediaRecorder: MediaRecorder? = null
    private var captureSurface: Surface? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var mediaProjection: MediaProjection? = null
    private var projectionCallback: MediaProjection.Callback? = null
    private var output: RecordingMediaOutput? = null
    private var startedForeground = false
    private var stopping = false
    private var destroyed = false

    override fun onCreate() {
        super.onCreate()
        container = (application as HaloApplication).container
        container.notifier.ensureChannels()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START_SCREEN -> handleStartScreen(intent)
            ACTION_START_VOICE -> handleStartVoice()
            ACTION_STOP -> {
                if (activeKind != null || hasOpenResources()) {
                    finishRecording(systemStopped = false, fromDestroy = false)
                } else {
                    stopForegroundAndSelf(fromDestroy = false)
                }
            }

            else -> {
                Log.w(TAG, "Ignoring unexpected recording action: ${intent?.action}")
                stopSelf(startId)
            }
        }
        return START_NOT_STICKY
    }

    private fun handleStartScreen(intent: Intent) {
        if (rejectIfBusy()) return
        val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
        val data = captureData(intent)
        if (resultCode != Activity.RESULT_OK || data == null) {
            Log.w(TAG, "Screen capture consent missing (resultCode=$resultCode)")
            container.notifier.showToast(getString(R.string.screen_record_permission_cancelled))
            stopSelf()
            return
        }
        if (!enterForeground(RecordingKind.SCREEN)) {
            abortStart(RuntimeException("Foreground service start was denied"), reportFailure = true)
            return
        }
        try {
            val manager = getSystemService(MediaProjectionManager::class.java)
                ?: throw IllegalStateException("MediaProjectionManager unavailable")
            val projection = manager.getMediaProjection(resultCode, data)
                ?: throw IllegalStateException("MediaProjection consent returned no projection")
            mediaProjection = projection
            val callback = object : MediaProjection.Callback() {
                override fun onStop() {
                    if (stopping) return
                    Log.i(TAG, "MediaProjection was stopped by the system")
                    finishRecording(systemStopped = true, fromDestroy = destroyed)
                }
            }
            projection.registerCallback(callback, mainHandler)
            projectionCallback = callback

            val mediaOutput = container.mediaStore.openRecordingOutput(
                kind = RecordingKind.SCREEN,
                timestampMs = System.currentTimeMillis(),
            )
            output = mediaOutput

            val dimensions = captureDimensions()
            val recorder = newMediaRecorder()
            mediaRecorder = recorder
            recorder.setVideoSource(MediaRecorder.VideoSource.SURFACE)
            recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            recorder.setOutputFile(mediaOutput.fileDescriptor.fileDescriptor)
            recorder.setVideoEncoder(MediaRecorder.VideoEncoder.H264)
            recorder.setVideoSize(dimensions.width, dimensions.height)
            recorder.setVideoFrameRate(SCREEN_FRAME_RATE)
            recorder.setVideoEncodingBitRate(
                (dimensions.width.toLong() * dimensions.height * 4L)
                    .coerceIn(MIN_SCREEN_BITRATE, MAX_SCREEN_BITRATE)
                    .toInt(),
            )
            recorder.prepare()
            val surface = recorder.surface
                ?: throw IllegalStateException("MediaRecorder did not provide a capture surface")
            captureSurface = surface
            recorder.start()
            val display = projection.createVirtualDisplay(
                "HaloScreen",
                dimensions.width,
                dimensions.height,
                dimensions.densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                surface,
                null,
                mainHandler,
            ) ?: throw IllegalStateException("VirtualDisplay could not be created")
            virtualDisplay = display

            markRecordingActive(RecordingKind.SCREEN)
            Log.i(TAG, "Screen recording started (${dimensions.width}x${dimensions.height})")
        } catch (error: Exception) {
            Log.e(TAG, "Screen recording could not start", error)
            abortStart(error, reportFailure = true)
        }
    }

    private fun handleStartVoice() {
        if (rejectIfBusy()) return
        if (!hasRecordAudioPermission()) {
            Log.w(TAG, "Voice recording requested without RECORD_AUDIO")
            abortStart(SecurityException("RECORD_AUDIO permission is not granted"), reportFailure = true)
            return
        }
        if (!enterForeground(RecordingKind.VOICE)) {
            abortStart(RuntimeException("Foreground service start was denied"), reportFailure = true)
            return
        }
        try {
            val mediaOutput = container.mediaStore.openRecordingOutput(
                kind = RecordingKind.VOICE,
                timestampMs = System.currentTimeMillis(),
            )
            output = mediaOutput

            val recorder = newMediaRecorder()
            mediaRecorder = recorder
            recorder.setAudioSource(MediaRecorder.AudioSource.MIC)
            recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            recorder.setOutputFile(mediaOutput.fileDescriptor.fileDescriptor)
            recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            recorder.setAudioSamplingRate(VOICE_SAMPLE_RATE)
            recorder.setAudioEncodingBitRate(VOICE_BITRATE)
            recorder.prepare()
            recorder.start()

            markRecordingActive(RecordingKind.VOICE)
            Log.i(TAG, "Voice recording started")
        } catch (error: Exception) {
            Log.e(TAG, "Voice recording could not start", error)
            abortStart(error, reportFailure = true)
        }
    }

    private fun rejectIfBusy(): Boolean {
        if (stopping) return true
        val current = activeKind
        if (current != null) {
            val message = getString(
                if (current == RecordingKind.SCREEN) {
                    R.string.recording_busy_screen
                } else {
                    R.string.recording_busy_voice
                },
            )
            container.notifier.showToast(message)
            return true
        }
        if (hasOpenResources()) {
            Log.w(TAG, "Rejecting start while previous recording resources are still open")
            return true
        }
        return false
    }

    private fun hasOpenResources(): Boolean =
        mediaRecorder != null ||
            virtualDisplay != null ||
            mediaProjection != null ||
            output != null ||
            captureSurface != null

    private fun enterForeground(kind: RecordingKind): Boolean {
        val type = foregroundTypeFor(kind)
        return try {
            ServiceCompat.startForeground(
                this,
                RECORDING_NOTIFICATION_ID,
                container.notifier.buildRecordingNotification(kind),
                type,
            )
            startedForeground = true
            true
        } catch (error: RuntimeException) {
            Log.e(TAG, "Recording service could not enter the foreground", error)
            false
        }
    }

    private fun foregroundTypeFor(kind: RecordingKind): Int = when {
        kind == RecordingKind.SCREEN && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q ->
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION

        kind == RecordingKind.VOICE && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R ->
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE

        else -> 0
    }

    private fun markRecordingActive(kind: RecordingKind) {
        activeKind = kind
        container.recordingRepository.markActive(kind)
        if (container.bubbleStatus.alert.value?.failure == BubbleFailure.RECORDING_FAILED) {
            container.bubbleStatus.clearAlert()
        }
        container.notifier.cancelRecordingAlert()
    }

    private fun finishRecording(systemStopped: Boolean, fromDestroy: Boolean) {
        if (stopping) return
        stopping = true
        val kind = activeKind
        activeKind = null
        var failure: Throwable? = null
        var discard = kind == null

        val display = virtualDisplay
        virtualDisplay = null
        try {
            display?.release()
        } catch (error: RuntimeException) {
            Log.w(TAG, "VirtualDisplay release failed", error)
            if (failure == null) failure = error
            discard = true
        }

        val recorder = mediaRecorder
        mediaRecorder = null
        if (recorder != null) {
            try {
                recorder.stop()
            } catch (error: RuntimeException) {
                Log.w(TAG, "MediaRecorder stop failed", error)
                if (failure == null) failure = error
                discard = true
            } finally {
                try {
                    recorder.reset()
                } catch (error: RuntimeException) {
                    Log.w(TAG, "MediaRecorder reset failed", error)
                }
                try {
                    recorder.release()
                } catch (error: RuntimeException) {
                    Log.w(TAG, "MediaRecorder release failed", error)
                }
            }
        }

        val surface = captureSurface
        captureSurface = null
        try {
            surface?.release()
        } catch (error: RuntimeException) {
            Log.w(TAG, "Capture surface release failed", error)
        }

        val callback = projectionCallback
        projectionCallback = null
        val projection = mediaProjection
        mediaProjection = null
        if (projection != null && callback != null) {
            try {
                projection.unregisterCallback(callback)
            } catch (error: RuntimeException) {
                Log.w(TAG, "MediaProjection callback unregister failed", error)
            }
        }
        if (projection != null) {
            try {
                projection.stop()
            } catch (error: RuntimeException) {
                Log.w(TAG, "MediaProjection stop failed", error)
            }
        }

        val recordingOutput = output
        output = null
        if (recordingOutput != null) {
            try {
                recordingOutput.fileDescriptor.close()
            } catch (error: Exception) {
                Log.w(TAG, "Recording file descriptor close failed", error)
            }
            if (!discard) {
                try {
                    container.mediaStore.publishRecording(recordingOutput)
                } catch (error: Exception) {
                    Log.e(TAG, "Recording could not be published", error)
                    if (failure == null) failure = error
                    discard = true
                }
            }
            if (discard) {
                container.mediaStore.discardRecording(recordingOutput)
            }
        }

        if (kind != null) {
            container.recordingRepository.markIdle()
            if (!discard && failure == null) {
                val savedMessage = when {
                    kind == RecordingKind.SCREEN && systemStopped ->
                        R.string.recording_saved_screen_system

                    kind == RecordingKind.SCREEN -> R.string.recording_saved_screen
                    else -> R.string.recording_saved_voice
                }
                container.notifier.showToast(getString(savedMessage), long = true)
                Log.i(TAG, "${kind.name} recording saved (systemStopped=$systemStopped)")
            } else {
                reportFailure(failure)
            }
        } else if (failure != null) {
            reportFailure(failure)
        }

        stopForegroundAndSelf(fromDestroy)
        stopping = false
    }

    private fun abortStart(error: Throwable?, reportFailure: Boolean) {
        if (stopping) return
        stopping = true
        releasePartialResources()
        container.recordingRepository.markIdle()
        if (reportFailure) reportFailure(error)
        stopForegroundAndSelf(fromDestroy = false)
        stopping = false
    }

    private fun releasePartialResources() {
        val display = virtualDisplay
        virtualDisplay = null
        try {
            display?.release()
        } catch (error: RuntimeException) {
            Log.w(TAG, "VirtualDisplay cleanup failed", error)
        }
        val recorder = mediaRecorder
        mediaRecorder = null
        if (recorder != null) {
            try {
                recorder.reset()
            } catch (error: RuntimeException) {
                Log.w(TAG, "MediaRecorder cleanup reset failed", error)
            }
            try {
                recorder.release()
            } catch (error: RuntimeException) {
                Log.w(TAG, "MediaRecorder cleanup release failed", error)
            }
        }
        val surface = captureSurface
        captureSurface = null
        try {
            surface?.release()
        } catch (error: RuntimeException) {
            Log.w(TAG, "Capture surface cleanup failed", error)
        }
        val callback = projectionCallback
        projectionCallback = null
        val projection = mediaProjection
        mediaProjection = null
        if (projection != null && callback != null) {
            try {
                projection.unregisterCallback(callback)
            } catch (error: RuntimeException) {
                Log.w(TAG, "MediaProjection cleanup unregister failed", error)
            }
        }
        if (projection != null) {
            try {
                projection.stop()
            } catch (error: RuntimeException) {
                Log.w(TAG, "MediaProjection cleanup stop failed", error)
            }
        }
        val recordingOutput = output
        output = null
        if (recordingOutput != null) {
            try {
                recordingOutput.fileDescriptor.close()
            } catch (error: Exception) {
                Log.w(TAG, "Recording output cleanup close failed", error)
            }
            container.mediaStore.discardRecording(recordingOutput)
        }
    }

    private fun reportFailure(error: Throwable?) {
        val detail = error?.let { "${it.javaClass.simpleName}: ${it.message.orEmpty()}" }
        Log.w(TAG, "Recording failed${detail?.let { ": $it" }.orEmpty()}", error)
        container.bubbleStatus.reportAlert(BubbleFailure.RECORDING_FAILED, detail)
        container.notifier.notifyRecordingProblem()
    }

    private fun stopForegroundAndSelf(fromDestroy: Boolean) {
        if (startedForeground) {
            try {
                ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            } catch (error: RuntimeException) {
                Log.w(TAG, "Could not remove recording foreground notification", error)
            }
            startedForeground = false
        }
        if (!fromDestroy) stopSelf()
    }

    private fun hasRecordAudioPermission(): Boolean = ContextCompat.checkSelfPermission(
        this,
        Manifest.permission.RECORD_AUDIO,
    ) == PackageManager.PERMISSION_GRANTED

    @Suppress("DEPRECATION")
    private fun newMediaRecorder(): MediaRecorder =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(this) else MediaRecorder()

    private fun captureDimensions(): CaptureDimensions {
        val densityDpi = resources.displayMetrics.densityDpi
        val fallbackWidth = resources.displayMetrics.widthPixels
        val fallbackHeight = resources.displayMetrics.heightPixels
        val rawWidth: Int
        val rawHeight: Int
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = getSystemService(WindowManager::class.java)?.currentWindowMetrics?.bounds
            rawWidth = bounds?.width() ?: fallbackWidth
            rawHeight = bounds?.height() ?: fallbackHeight
        } else {
            val metrics = DisplayMetrics()
            @Suppress("DEPRECATION")
            getSystemService(WindowManager::class.java)?.defaultDisplay?.getRealMetrics(metrics)
            rawWidth = if (metrics.widthPixels > 0) metrics.widthPixels else fallbackWidth
            rawHeight = if (metrics.heightPixels > 0) metrics.heightPixels else fallbackHeight
        }
        return CaptureDimensions(
            width = (rawWidth and 0xFFFFFFFE.toInt()).coerceAtLeast(2),
            height = (rawHeight and 0xFFFFFFFE.toInt()).coerceAtLeast(2),
            densityDpi = densityDpi,
        )
    }

    @Suppress("DEPRECATION")
    private fun captureData(intent: Intent): Intent? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(EXTRA_SCREEN_CAPTURE_DATA, Intent::class.java)
        } else {
            intent.getParcelableExtra(EXTRA_SCREEN_CAPTURE_DATA)
        }

    override fun onDestroy() {
        destroyed = true
        if (activeKind != null || hasOpenResources()) {
            finishRecording(systemStopped = true, fromDestroy = true)
        }
        container.recordingRepository.markIdle()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private data class CaptureDimensions(
        val width: Int,
        val height: Int,
        val densityDpi: Int,
    )

    companion object {
        const val ACTION_START_SCREEN = "me.yoganata.halo.action.START_SCREEN_RECORD"
        const val ACTION_START_VOICE = "me.yoganata.halo.action.START_VOICE_RECORD"
        const val ACTION_STOP = "me.yoganata.halo.action.STOP_RECORDING"
        const val EXTRA_RESULT_CODE = "me.yoganata.halo.extra.RESULT_CODE"
        const val EXTRA_SCREEN_CAPTURE_DATA = "me.yoganata.halo.extra.SCREEN_CAPTURE_DATA"
        const val RECORDING_NOTIFICATION_ID = 4201

        private const val TAG = "HaloRecording"
        private const val SCREEN_FRAME_RATE = 30
        private const val MIN_SCREEN_BITRATE = 2_000_000L
        private const val MAX_SCREEN_BITRATE = 8_000_000L
        private const val VOICE_SAMPLE_RATE = 44_100
        private const val VOICE_BITRATE = 128_000
    }
}
