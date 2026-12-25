package me.yoganata.halo.data.apps

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import me.yoganata.halo.domain.model.LaunchableApp

/** Read-only view of installed launcher apps; Halo only looks at launcher entries, never data. */
class AndroidAppCatalog(context: Context) {
    private val appContext = context.applicationContext
    private val packageManager = appContext.packageManager

    suspend fun launchableApps(): List<LaunchableApp> = withContext(Dispatchers.IO) {
        val query = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.queryIntentActivities(query, PackageManager.ResolveInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            packageManager.queryIntentActivities(query, 0)
        }
        resolved.mapNotNull { info ->
            val packageName = info.activityInfo?.packageName ?: return@mapNotNull null
            val label = info.loadLabel(packageManager).toString().trim()
            LaunchableApp(packageName, label.ifEmpty { packageName })
        }.distinctBy { it.packageName }.sortedBy { it.label.lowercase() }
    }

    fun launchIntentFor(packageName: String): Intent? = try {
        packageManager.getLaunchIntentForPackage(packageName)?.addFlags(
            Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED,
        )
    } catch (error: RuntimeException) {
        Log.w(TAG, "Could not resolve launch intent for $packageName", error)
        null
    }

    private companion object {
        const val TAG = "HaloAppCatalog"
    }
}
