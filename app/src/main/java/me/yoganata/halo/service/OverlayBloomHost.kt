package me.yoganata.halo.service

import android.content.Context
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import me.yoganata.halo.domain.bloom.BloomActionId
import me.yoganata.halo.domain.bloom.BloomLayout
import me.yoganata.halo.domain.bloom.BloomWindowBounds
import me.yoganata.halo.domain.bubble.BubblePoint
import me.yoganata.halo.domain.model.BubbleSide
import me.yoganata.halo.domain.model.VolumeLevel
import me.yoganata.halo.ui.bloom.BloomOverlayContent
import me.yoganata.halo.ui.bloom.BloomScene
import me.yoganata.halo.ui.bloom.BloomStage
import me.yoganata.halo.ui.bubble.XiaomiBubblePalette
import me.yoganata.halo.ui.rememberAppShortcut

/**
 * Owns the second overlay window that draws the bloom panel and quick volume rail. It is added
 * before the bubble window so the bubble stays on top. Hidden and volume states stay a tiny
 * non-touchable 1x1 surface; the bloom panel expands to a full-screen, focusable, touchable
 * surface so taps on the action discs, outside taps and Back all reach it while the bubble
 * window above still receives its own taps.
 *
 * The Compose content is created lazily on the first touch/interaction and removed again a few
 * seconds after the panel hides, so an idle Halo keeps only the tiny 50dp bubble composition.
 */
class OverlayBloomHost(
    private val context: Context,
    private val windowManager: WindowManager,
    private val volume: StateFlow<VolumeLevel>,
    private val onActionSelected: (Int) -> Unit,
    private val onDismissRequest: () -> Unit,
    private val onUnexpectedDetach: () -> Unit,
) {
    private val lifecycleOwner = OverlayLifecycleOwner()
    private val scene = MutableStateFlow<BloomScene?>(null)
    private val mainHandler = Handler(Looper.getMainLooper())

    private var rootView: BloomRootView? = null
    private var contentView: ComposeView? = null
    private var contentRelease: Runnable? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var attached = false
    private var removing = false
    private var unexpectedDetachReported = false

    private class BloomRootView(context: Context) : FrameLayout(context) {
        var backHandler: ((KeyEvent) -> Boolean)? = null

        override fun dispatchKeyEvent(event: KeyEvent): Boolean {
            if (backHandler?.invoke(event) == true) return true
            return super.dispatchKeyEvent(event)
        }
    }

    fun attach() {
        check(!attached) { "OverlayBloomHost is already attached" }
        val params = buildLayoutParams(interactive = false)
        val root = BloomRootView(context).apply {
            setViewTreeLifecycleOwner(lifecycleOwner)
            setViewTreeSavedStateRegistryOwner(lifecycleOwner)
            isFocusable = true
            isFocusableInTouchMode = true
            visibility = View.INVISIBLE
            backHandler = { event ->
                if (
                    scene.value?.stage == BloomStage.BLOOM &&
                    (event.keyCode == KeyEvent.KEYCODE_BACK || event.keyCode == KeyEvent.KEYCODE_ESCAPE)
                ) {
                    if (event.action == KeyEvent.ACTION_UP) onDismissRequest()
                    true
                } else {
                    false
                }
            }
            addOnAttachStateChangeListener(
                object : View.OnAttachStateChangeListener {
                    override fun onViewAttachedToWindow(view: View) = Unit

                    override fun onViewDetachedFromWindow(view: View) {
                        if (!removing && attached) {
                            reportUnexpectedDetach()
                        }
                    }
                },
            )
        }

        lifecycleOwner.attach()
        try {
            windowManager.addView(root, params)
        } catch (error: RuntimeException) {
            removing = true
            lifecycleOwner.destroy()
            throw error
        }

        layoutParams = params
        rootView = root
        attached = true
        removing = false
        unexpectedDetachReported = false
    }

    fun detach() {
        if (removing) return
        removing = true
        scene.value = null
        cancelContentRelease()
        val content = contentView
        contentView = null
        val view = rootView
        rootView = null
        layoutParams = null
        attached = false
        val root = view
        if (root != null) {
            root.visibility = View.INVISIBLE
            if (content != null) {
                try {
                    root.removeView(content)
                } catch (error: RuntimeException) {
                    Log.w(TAG, "Bloom content could not be detached cleanly", error)
                }
            }
            root.clearFocus()
            try {
                windowManager.removeViewImmediate(root)
            } catch (error: IllegalArgumentException) {
                Log.w(TAG, "Bloom window was already removed", error)
            } catch (error: RuntimeException) {
                Log.w(TAG, "Bloom window could not be removed cleanly", error)
            }
        }
        lifecycleOwner.destroy()
    }

    /** Builds the bloom composition while the bubble is being touched so the first tap is instant. */
    fun warmUp() {
        if (!attached || contentView != null) return
        ensureContent()
        scheduleContentRelease()
    }

    /** Expands the bloom window to a touchable, focusable full-screen panel. */
    fun showPanel(
        layout: BloomLayout,
        screenWidthPx: Int,
        screenHeightPx: Int,
        bubbleCenter: BubblePoint,
        side: BubbleSide,
        actions: List<BloomActionId>,
        openAppPackage: String?,
    ): Boolean {
        if (!attached) return false
        val bounds = BloomWindowBounds(
            leftPx = 0,
            topPx = 0,
            widthPx = screenWidthPx.coerceAtLeast(1),
            heightPx = screenHeightPx.coerceAtLeast(1),
        )
        if (!applyWindow(bounds, interactive = true)) return false
        rootView?.visibility = View.VISIBLE
        ensureContent()
        scene.value = BloomScene(
            stage = BloomStage.BLOOM,
            layout = layout,
            origin = BubblePoint(0f, 0f),
            bubbleCenter = bubbleCenter,
            side = side,
            actions = actions,
            openAppPackage = openAppPackage,
        )
        rootView?.requestFocus()
        return true
    }

    /** Shows the quick volume rail in a bounded, non-touchable window around the bubble. */
    fun showVolume(
        layout: BloomLayout,
        windowBounds: BloomWindowBounds,
        bubbleCenter: BubblePoint,
        side: BubbleSide,
    ): Boolean {
        if (!attached) return false
        if (!applyWindow(windowBounds, interactive = false)) return false
        rootView?.visibility = View.VISIBLE
        ensureContent()
        scene.value = BloomScene(
            stage = BloomStage.VOLUME,
            layout = layout,
            origin = BubblePoint(windowBounds.leftPx.toFloat(), windowBounds.topPx.toFloat()),
            bubbleCenter = bubbleCenter,
            side = side,
            actions = emptyList(),
        )
        return true
    }

    fun hide() {
        if (scene.value == null) return
        scene.value = null
        rootView?.clearFocus()
        applyWindow(HIDDEN_BOUNDS, interactive = false)
        rootView?.visibility = View.INVISIBLE
        scheduleContentRelease()
    }

    private fun ensureContent() {
        if (!attached) return
        cancelContentRelease()
        if (contentView != null) return
        val root = rootView ?: return
        val content = ComposeView(context).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindowOrReleasedFromPool)
            setViewTreeLifecycleOwner(lifecycleOwner)
            setViewTreeSavedStateRegistryOwner(lifecycleOwner)
            setContent {
                val currentScene by scene.collectAsState()
                val activeScene = currentScene
                if (activeScene != null) {
                    val level by volume.collectAsState()
                    BloomOverlayContent(
                        scene = activeScene,
                        volumeFraction = level.fraction,
                        volumePercent = level.percent,
                        palette = XiaomiBubblePalette,
                        reduceMotion = rememberReduceMotion(),
                        openAppShortcut = rememberAppShortcut(
                            packageName = activeScene.openAppPackage,
                            enabled = activeScene.stage == BloomStage.BLOOM &&
                                BloomActionId.OPEN_APP in activeScene.actions,
                        ),
                        onActionSelected = onActionSelected,
                        onDismissRequest = onDismissRequest,
                    )
                }
            }
        }
        root.addView(
            content,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            ),
        )
        contentView = content
    }

    private fun scheduleContentRelease() {
        cancelContentRelease()
        val release = Runnable {
            contentRelease = null
            val content = contentView ?: return@Runnable
            if (scene.value != null) return@Runnable
            contentView = null
            try {
                rootView?.removeView(content)
            } catch (error: RuntimeException) {
                Log.w(TAG, "Bloom content could not be released cleanly", error)
            }
        }
        contentRelease = release
        mainHandler.postDelayed(release, CONTENT_IDLE_RELEASE_MS)
    }

    private fun cancelContentRelease() {
        contentRelease?.let(mainHandler::removeCallbacks)
        contentRelease = null
    }

    private fun applyWindow(bounds: BloomWindowBounds, interactive: Boolean): Boolean {
        val view = rootView ?: return false
        val params = layoutParams ?: return false
        if (!attached) return false
        val flags = windowFlags(interactive)
        val sameBounds = params.x == bounds.leftPx &&
            params.y == bounds.topPx &&
            params.width == bounds.widthPx &&
            params.height == bounds.heightPx
        if (sameBounds && params.flags == flags) return true
        if (!interactive) view.clearFocus()
        params.x = bounds.leftPx
        params.y = bounds.topPx
        params.width = bounds.widthPx
        params.height = bounds.heightPx
        params.flags = flags
        return try {
            windowManager.updateViewLayout(view, params)
            true
        } catch (error: IllegalArgumentException) {
            Log.w(TAG, "Could not resize bloom window", error)
            reportUnexpectedDetach()
            false
        } catch (error: RuntimeException) {
            Log.w(TAG, "Bloom window update failed", error)
            reportUnexpectedDetach()
            false
        }
    }

    private fun buildLayoutParams(interactive: Boolean): WindowManager.LayoutParams =
        WindowManager.LayoutParams(
            HIDDEN_BOUNDS.widthPx,
            HIDDEN_BOUNDS.heightPx,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            windowFlags(interactive),
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = HIDDEN_BOUNDS.leftPx
            y = HIDDEN_BOUNDS.topPx
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                fitInsetsTypes = 0
            }
            title = "HaloBloom"
        }

    private fun windowFlags(interactive: Boolean): Int =
        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED or
            if (interactive) {
                0
            } else {
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
            }

    private fun reportUnexpectedDetach() {
        if (unexpectedDetachReported) return
        unexpectedDetachReported = true
        onUnexpectedDetach()
    }

    private companion object {
        const val TAG = "HaloBloomWindow"
        const val CONTENT_IDLE_RELEASE_MS = 5_000L
        val HIDDEN_BOUNDS = BloomWindowBounds(leftPx = 0, topPx = 0, widthPx = 1, heightPx = 1)
    }
}
