package me.yoganata.halo.ui

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import me.yoganata.halo.R

/** Resolved launcher app for the "Buka aplikasi" bloom slot; null fields mean unavailable. */
data class AppShortcutState(
    val appName: String? = null,
    val icon: ImageBitmap? = null,
    val resolved: Boolean = false,
)

/**
 * Bounded icon/label cache: at most four 96x96 icons stay resident, so the bubble and the
 * settings picker do not decode the same launcher icon on every reopen or scroll.
 */
private object AppShortcutCache {
    private const val MAX_ENTRIES = 4
    private val entries = LruCache<String, AppShortcutState>(MAX_ENTRIES)

    fun get(packageName: String): AppShortcutState? = entries.get(packageName)

    fun put(packageName: String, state: AppShortcutState) {
        entries.put(packageName, state)
    }
}

/**
 * Resolves the chosen package (or Halo itself when no package is stored) on an IO thread.
 * The package comes from Halo's own settings, never from an external caller. When [enabled] is
 * false no package lookup, coroutine work or bitmap allocation happens.
 */
@Composable
fun rememberAppShortcut(packageName: String?, enabled: Boolean = true): AppShortcutState {
    val context = LocalContext.current
    val targetPackage = if (enabled) packageName ?: context.packageName else null
    val initialValue = targetPackage?.let(AppShortcutCache::get) ?: AppShortcutState()
    val state by produceState(initialValue = initialValue, key1 = targetPackage) {
        if (targetPackage == null) {
            value = AppShortcutState()
            return@produceState
        }
        value = withContext(Dispatchers.IO) {
            loadAppShortcut(context, targetPackage)
        } ?: AppShortcutState()
    }
    return state
}

@Composable
fun appShortcutActionLabel(shortcut: AppShortcutState): String =
    shortcut.appName?.let { stringResource(R.string.bloom_action_open_format, it) }
        ?: stringResource(R.string.bloom_action_open_app)

internal fun loadAppShortcut(context: Context, packageName: String): AppShortcutState? {
    AppShortcutCache.get(packageName)?.let { return it }
    return try {
        val packageManager = context.packageManager
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            packageManager.getApplicationInfo(packageName, 0)
        }
        val label = packageManager.getApplicationLabel(info).toString()
        val icon = packageManager.getApplicationIcon(info).toBitmap(96, 96).asImageBitmap()
        AppShortcutState(appName = label, icon = icon, resolved = true).also { state ->
            AppShortcutCache.put(packageName, state)
        }
    } catch (error: PackageManager.NameNotFoundException) {
        null
    } catch (error: CancellationException) {
        throw error
    } catch (error: RuntimeException) {
        Log.w(TAG, "Could not resolve app shortcut $packageName", error)
        null
    }
}

private const val TAG = "HaloAppShortcut"
