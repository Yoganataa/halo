package me.yoganata.halo.service

import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

/** Overlay windows follow the system "Remove animations" / animator duration scale setting. */
@Composable
internal fun rememberReduceMotion(): Boolean {
    val currentContext = LocalContext.current
    return remember(currentContext) {
        Settings.Global.getFloat(
            currentContext.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f,
        ) == 0f
    }
}
