package me.yoganata.halo.data.media

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import java.io.File
import java.io.IOException
import me.yoganata.halo.domain.action.RecordingKind

/** Open MediaStore target for one recording session. The recorder writes through [fileDescriptor]. */
data class RecordingMediaOutput(
    val uri: Uri,
    val fileDescriptor: ParcelFileDescriptor,
    val legacyFile: File?,
    val mimeType: String,
    val displayName: String,
)

/** Publishes screenshots and recordings into MediaStore buckets (Pictures/Halo, Movies/Halo, Music/Halo). */
class AndroidMediaStore(context: Context) {

    private val appContext = context.applicationContext
    private val resolver = appContext.contentResolver

    fun openRecordingOutput(kind: RecordingKind, timestampMs: Long): RecordingMediaOutput {
        val target = targetFor(kind, timestampMs)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            openScopedOutput(target)
        } else {
            openLegacyOutput(target)
        }
    }

    fun publishRecording(output: RecordingMediaOutput) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.IS_PENDING, 0)
            }
            val updated = resolver.update(output.uri, values, null, null)
            if (updated <= 0) throw IOException("MediaStore pending flag could not be cleared for ${output.displayName}")
        } else {
            val file = output.legacyFile ?: throw IOException("Missing legacy recording path")
            if (!file.exists() || file.length() <= 0L) {
                throw IOException("Recording file is empty: ${file.name}")
            }
            MediaScannerConnection.scanFile(
                appContext,
                arrayOf(file.absolutePath),
                arrayOf(output.mimeType),
                null,
            )
        }
    }

    fun discardRecording(output: RecordingMediaOutput) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                resolver.delete(output.uri, null, null)
            } else {
                val file = output.legacyFile
                if (file != null && file.exists() && !file.delete()) {
                    Log.w(TAG, "Could not delete discarded legacy recording ${file.name}")
                }
            }
        } catch (error: RuntimeException) {
            Log.w(TAG, "Could not discard failed recording ${output.displayName}", error)
        }
    }

    /** Copies a root-captured screenshot from cache into Pictures/Halo through MediaStore. */
    fun publishScreenshot(source: File, timestampMs: Long) {
        if (!source.exists() || source.length() <= 0L) {
            throw IOException("Screenshot capture is empty or missing")
        }
        val displayName = "halo_screenshot_$timestampMs.png"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            publishScopedScreenshot(source, displayName)
        } else {
            publishLegacyScreenshot(source, displayName)
        }
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun openScopedOutput(target: MediaTarget): RecordingMediaOutput {
        val collection = target.scopedCollection
            ?: throw IOException("Missing MediaStore collection for ${target.displayName}")
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, target.displayName)
            put(MediaStore.MediaColumns.MIME_TYPE, target.mimeType)
            put(MediaStore.MediaColumns.RELATIVE_PATH, target.relativePath)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(collection, values)
            ?: throw IOException("MediaStore insert failed for ${target.displayName}")
        val descriptor = try {
            resolver.openFileDescriptor(uri, "w")
        } catch (error: Exception) {
            deleteQuietly(uri)
            throw error
        }
        if (descriptor == null) {
            deleteQuietly(uri)
            throw IOException("MediaStore could not open ${target.displayName}")
        }
        return RecordingMediaOutput(
            uri = uri,
            fileDescriptor = descriptor,
            legacyFile = null,
            mimeType = target.mimeType,
            displayName = target.displayName,
        )
    }

    @Suppress("DEPRECATION")
    private fun openLegacyOutput(target: MediaTarget): RecordingMediaOutput {
        requireLegacyStoragePermission()
        val baseDirectory = Environment.getExternalStoragePublicDirectory(target.legacyDirectory)
        val haloDirectory = File(baseDirectory, HALO_FOLDER)
        if (!haloDirectory.exists() && !haloDirectory.mkdirs()) {
            throw IOException("Could not create ${haloDirectory.absolutePath}")
        }
        val file = File(haloDirectory, target.displayName)
        val descriptor = ParcelFileDescriptor.open(
            file,
            ParcelFileDescriptor.MODE_WRITE_ONLY or
                ParcelFileDescriptor.MODE_CREATE or
                ParcelFileDescriptor.MODE_TRUNCATE,
        )
        return RecordingMediaOutput(
            uri = Uri.fromFile(file),
            fileDescriptor = descriptor,
            legacyFile = file,
            mimeType = target.mimeType,
            displayName = target.displayName,
        )
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun publishScopedScreenshot(source: File, displayName: String) {
        val collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
            put(MediaStore.MediaColumns.MIME_TYPE, MIME_PNG)
            put(MediaStore.MediaColumns.RELATIVE_PATH, "$PICTURES_RELATIVE/$HALO_FOLDER")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(collection, values)
            ?: throw IOException("MediaStore insert failed for $displayName")
        try {
            val output = resolver.openOutputStream(uri, "w")
                ?: throw IOException("MediaStore could not open output for $displayName")
            output.use { stream ->
                source.inputStream().use { input -> input.copyTo(stream) }
            }
            val done = ContentValues().apply {
                put(MediaStore.MediaColumns.IS_PENDING, 0)
            }
            if (resolver.update(uri, done, null, null) <= 0) {
                throw IOException("MediaStore pending flag could not be cleared for $displayName")
            }
        } catch (error: Exception) {
            deleteQuietly(uri)
            throw error
        }
    }

    @Suppress("DEPRECATION")
    private fun publishLegacyScreenshot(source: File, displayName: String) {
        requireLegacyStoragePermission()
        val baseDirectory = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
        val haloDirectory = File(baseDirectory, HALO_FOLDER)
        if (!haloDirectory.exists() && !haloDirectory.mkdirs()) {
            throw IOException("Could not create ${haloDirectory.absolutePath}")
        }
        val target = File(haloDirectory, displayName)
        try {
            target.outputStream().use { output ->
                source.inputStream().use { input -> input.copyTo(output) }
            }
            MediaScannerConnection.scanFile(
                appContext,
                arrayOf(target.absolutePath),
                arrayOf(MIME_PNG),
                null,
            )
        } catch (error: Exception) {
            if (target.exists()) target.delete()
            throw error
        }
    }

    private fun requireLegacyStoragePermission() {
        val granted = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.WRITE_EXTERNAL_STORAGE,
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) {
            throw SecurityException("WRITE_EXTERNAL_STORAGE is required on API 28 to publish media")
        }
    }

    private fun deleteQuietly(uri: Uri) {
        try {
            resolver.delete(uri, null, null)
        } catch (error: RuntimeException) {
            Log.w(TAG, "Could not remove failed MediaStore entry", error)
        }
    }

    private fun targetFor(kind: RecordingKind, timestampMs: Long): MediaTarget {
        val scopedCollection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            scopedCollectionFor(kind)
        } else {
            null
        }
        return when (kind) {
            RecordingKind.SCREEN -> MediaTarget(
                scopedCollection = scopedCollection,
                mimeType = MIME_MP4,
                displayName = "halo_screen_$timestampMs.mp4",
                relativePath = "$MOVIES_RELATIVE/$HALO_FOLDER",
                legacyDirectory = Environment.DIRECTORY_MOVIES,
            )

            RecordingKind.VOICE -> MediaTarget(
                scopedCollection = scopedCollection,
                mimeType = MIME_M4A,
                displayName = "halo_voice_$timestampMs.m4a",
                relativePath = "$MUSIC_RELATIVE/$HALO_FOLDER",
                legacyDirectory = Environment.DIRECTORY_MUSIC,
            )
        }
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun scopedCollectionFor(kind: RecordingKind): Uri = when (kind) {
        RecordingKind.SCREEN -> MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        RecordingKind.VOICE -> MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
    }

    private data class MediaTarget(
        val scopedCollection: Uri?,
        val mimeType: String,
        val displayName: String,
        val relativePath: String,
        val legacyDirectory: String,
    )

    private companion object {
        const val TAG = "HaloMediaStore"
        const val HALO_FOLDER = "Halo"
        const val MIME_PNG = "image/png"
        const val MIME_MP4 = "video/mp4"
        const val MIME_M4A = "audio/mp4"
        const val PICTURES_RELATIVE = "Pictures"
        const val MOVIES_RELATIVE = "Movies"
        const val MUSIC_RELATIVE = "Music"
    }
}
