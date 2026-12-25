package me.yoganata.halo.service

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.util.Log
import android.view.accessibility.AccessibilityEvent

/**
 * Executes only the fixed global actions Halo needs (screenshot, lock screen, notifications).
 * It never requests window content and stores nothing. If the service is not connected, actions
 * fall back to guiding the user through accessibility settings or to root mode.
 */
class HaloAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        Log.i(TAG, "Accessibility service connected")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        clearInstance()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        clearInstance()
        super.onDestroy()
    }

    private fun clearInstance() {
        if (instance === this) {
            instance = null
            Log.i(TAG, "Accessibility service disconnected")
        }
    }

    companion object {
        private const val TAG = "HaloAccessibility"

        const val GLOBAL_ACTION_NOTIFICATIONS = android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS
        const val GLOBAL_ACTION_LOCK_SCREEN = android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN
        const val GLOBAL_ACTION_TAKE_SCREENSHOT = android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT

        @Volatile
        private var instance: HaloAccessibilityService? = null

        val isConnected: Boolean get() = instance != null

        fun isEnabledInSettings(context: Context): Boolean {
            val enabledServices = try {
                Settings.Secure.getString(
                    context.contentResolver,
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
                )
            } catch (error: RuntimeException) {
                Log.w(TAG, "Could not read enabled accessibility services", error)
                return false
            } ?: return false
            val expected = ComponentName(context, HaloAccessibilityService::class.java)
            return enabledServices.split(':').any { entry ->
                ComponentName.unflattenFromString(entry.trim()) == expected
            }
        }

        /** Returns true only when the service is connected and the platform accepted the action. */
        fun performGlobalAction(action: Int): Boolean {
            val service = instance ?: return false
            return try {
                service.performGlobalAction(action)
            } catch (error: SecurityException) {
                Log.w(TAG, "Global accessibility action $action was denied", error)
                false
            } catch (error: RuntimeException) {
                Log.w(TAG, "Global accessibility action $action failed", error)
                false
            }
        }
    }
}
