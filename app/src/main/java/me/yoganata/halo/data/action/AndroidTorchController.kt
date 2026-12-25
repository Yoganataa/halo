package me.yoganata.halo.data.action

import android.annotation.SuppressLint
import android.content.Context
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Handler
import android.os.Looper
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import me.yoganata.halo.domain.action.TorchController
import me.yoganata.halo.domain.action.TorchResult

/** Toggles the rear flash through CameraManager.setTorchMode (no CAMERA permission needed). */
class AndroidTorchController(context: Context) : TorchController {

    private val cameraManager = context.applicationContext.getSystemService(CameraManager::class.java)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val lock = Any()
    private val torchState = MutableStateFlow(false)

    override val isOn: StateFlow<Boolean> = torchState.asStateFlow()

    private var torchCameraId: String? = null
    private var callbackRegistered = false

    private val torchCallback = object : CameraManager.TorchCallback() {
        override fun onTorchModeUnavailable(cameraId: String) {
            if (cameraId == torchCameraId) {
                torchState.value = false
            }
        }

        override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
            if (cameraId == torchCameraId) {
                torchState.value = enabled
            }
        }
    }

    @SuppressLint("MissingPermission")
    override fun toggle(): TorchResult = synchronized(lock) {
        val manager = cameraManager ?: return TorchResult.Failed("Camera service unavailable")
        try {
            ensureTorchCallback(manager)
            val cameraId = torchCameraId ?: findFlashCamera(manager)?.also { torchCameraId = it }
            if (cameraId == null) {
                torchState.value = false
                return TorchResult.Failed("No flash unit available")
            }
            val target = !torchState.value
            manager.setTorchMode(cameraId, target)
            torchState.value = target
            TorchResult.Changed(target)
        } catch (error: CameraAccessException) {
            val busy = error.reason == CameraAccessException.CAMERA_IN_USE ||
                error.reason == CameraAccessException.MAX_CAMERAS_IN_USE
            if (!busy) {
                torchCameraId = null
            }
            torchState.value = false
            Log.w(TAG, "Torch failed (reason=${error.reason}, busy=$busy)", error)
            TorchResult.Failed("CameraAccessException(${error.reason})", busy = busy)
        } catch (error: IllegalArgumentException) {
            torchCameraId = null
            torchState.value = false
            Log.w(TAG, "Torch is not available on this camera", error)
            TorchResult.Failed("IllegalArgumentException: ${error.message.orEmpty()}")
        } catch (error: SecurityException) {
            torchState.value = false
            Log.w(TAG, "Torch access was rejected", error)
            TorchResult.Failed("SecurityException: ${error.message.orEmpty()}")
        } catch (error: RuntimeException) {
            torchState.value = false
            Log.w(TAG, "Torch toggle failed", error)
            TorchResult.Failed("${error.javaClass.simpleName}: ${error.message.orEmpty()}")
        }
    }

    private fun ensureTorchCallback(manager: CameraManager) {
        if (callbackRegistered) return
        try {
            manager.registerTorchCallback(torchCallback, mainHandler)
            callbackRegistered = true
        } catch (error: RuntimeException) {
            // Toggling still works; only external torch state changes would be missed.
            Log.w(TAG, "Could not register torch callback", error)
        }
    }

    private fun findFlashCamera(manager: CameraManager): String? {
        val ids = try {
            manager.cameraIdList
        } catch (error: CameraAccessException) {
            Log.w(TAG, "Camera list unavailable", error)
            return null
        }
        // Prefer the back camera because it normally carries the flash.
        return ids.firstOrNull { id ->
            try {
                val characteristics = manager.getCameraCharacteristics(id)
                characteristics.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true &&
                    characteristics.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
            } catch (error: CameraAccessException) {
                Log.w(TAG, "Could not inspect camera $id", error)
                false
            } catch (error: RuntimeException) {
                Log.w(TAG, "Could not inspect camera $id", error)
                false
            }
        } ?: ids.firstOrNull { id ->
            try {
                manager.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } catch (error: CameraAccessException) {
                Log.w(TAG, "Could not inspect camera $id", error)
                false
            } catch (error: RuntimeException) {
                Log.w(TAG, "Could not inspect camera $id", error)
                false
            }
        }
    }

    private companion object {
        const val TAG = "HaloTorch"
    }
}
