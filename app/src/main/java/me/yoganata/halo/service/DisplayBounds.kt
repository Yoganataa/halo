package me.yoganata.halo.service

import android.content.Context
import android.os.Build
import android.util.DisplayMetrics
import android.view.WindowInsets
import android.view.WindowManager
import me.yoganata.halo.domain.bubble.BubbleBounds

/** Reads the real display area plus system-bar insets for clamping the overlay window. */
object DisplayBounds {

    fun read(
        context: Context,
        windowManager: WindowManager,
        bubbleSizePx: Int,
        edgeMarginPx: Int,
    ): BubbleBounds {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val metrics = windowManager.maximumWindowMetrics
            val insets = metrics.windowInsets.getInsetsIgnoringVisibility(
                WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout(),
            )
            return BubbleBounds(
                screenWidthPx = metrics.bounds.width(),
                screenHeightPx = metrics.bounds.height(),
                topInsetPx = insets.top,
                bottomInsetPx = insets.bottom,
                bubbleSizePx = bubbleSizePx,
                edgeMarginPx = edgeMarginPx,
            )
        }

        @Suppress("DEPRECATION")
        val display = windowManager.defaultDisplay
        val realMetrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        display.getRealMetrics(realMetrics)
        val resources = context.resources
        val density = resources.displayMetrics.density
        return BubbleBounds(
            screenWidthPx = realMetrics.widthPixels,
            screenHeightPx = realMetrics.heightPixels,
            topInsetPx = dimensionPx(resources, "status_bar_height", 24f * density),
            bottomInsetPx = dimensionPx(resources, "navigation_bar_height", 48f * density),
            bubbleSizePx = bubbleSizePx,
            edgeMarginPx = edgeMarginPx,
        )
    }

    private fun dimensionPx(
        resources: android.content.res.Resources,
        name: String,
        fallbackPx: Float,
    ): Int {
        val id = resources.getIdentifier(name, "dimen", "android")
        return if (id > 0) resources.getDimensionPixelSize(id) else fallbackPx.toInt()
    }
}
