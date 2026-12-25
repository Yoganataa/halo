package me.yoganata.halo.service

import android.annotation.SuppressLint
import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import me.yoganata.halo.R
import me.yoganata.halo.domain.action.RecordingKind
import me.yoganata.halo.domain.bloom.BloomActionId
import me.yoganata.halo.domain.bloom.BloomDefaults
import me.yoganata.halo.domain.bloom.BloomGeometry
import me.yoganata.halo.domain.bloom.BloomLayout
import me.yoganata.halo.domain.bloom.BloomWindowBounds
import me.yoganata.halo.domain.bloom.BubbleAction
import me.yoganata.halo.domain.bubble.BubbleBounds
import me.yoganata.halo.domain.bubble.BubbleGeometry
import me.yoganata.halo.domain.bubble.BubblePoint
import me.yoganata.halo.domain.gesture.BubbleGestureMachine
import me.yoganata.halo.domain.gesture.GestureConfig
import me.yoganata.halo.domain.gesture.GestureDefaults
import me.yoganata.halo.domain.gesture.GestureEffect
import me.yoganata.halo.domain.gesture.GesturePhase
import me.yoganata.halo.domain.model.BubbleAnchor
import me.yoganata.halo.domain.model.BubbleDefaults
import me.yoganata.halo.domain.model.BubbleSide
import me.yoganata.halo.domain.model.VolumeLevel
import me.yoganata.halo.ui.appShortcutActionLabel
import me.yoganata.halo.ui.bloom.bloomActionLabelRes
import me.yoganata.halo.ui.rememberAppShortcut
import me.yoganata.halo.ui.bubble.BubbleGlyph
import me.yoganata.halo.ui.bubble.BubbleGlyphMode
import me.yoganata.halo.ui.bubble.SideKickGlyph
import me.yoganata.halo.ui.bubble.XiaomiBubblePalette
import me.yoganata.halo.ui.bubble.XiaomiRecordingBubblePalette

private enum class RetractPhase { VISIBLE, RETRACTING, RETRACTED }

/** DecelerateInterpolator-like curve used by Xiaomi's 300ms slide-away. */
private val RetractEasing = Easing { fraction -> 1f - (1f - fraction) * (1f - fraction) }

/**
 * Owns the 50dp Quick Ball bubble window and coordinates the gesture model:
 * tap opens or closes the touchable bloom panel, tap on an action runs that [BubbleAction],
 * drag moves/snaps, and a 400 ms hold opens the quick volume rail directly. Vertical movement
 * steps volume; release closes the rail. While recording, the bubble is replaced by the slim
 * red edge arc: tap stops the recording, hold still opens the quick volume rail, drag is
 * ignored, and the bloom panel stays locked. After 1.5s idle the bubble
 * dims; at 3s it slides off the docked edge into a 48dp sidekick window with the Quick Ball
 * arc, and restores on touch. [OverlayBloomHost] draws the touchable bloom panel and the
 * non-touchable volume rail in a separate window so the bubble window stays 50dp. Everything
 * here runs on the main thread.
 */
class OverlayBubbleHost(
    private val context: Context,
    private val windowManager: WindowManager,
    initialActions: List<BubbleAction>,
    private val onStopRecordingRequested: () -> Unit,
    private val onVolumeStep: (Int) -> Unit,
    private val onAnchorChanged: (BubbleAnchor) -> Unit,
    private val onUnexpectedDetach: () -> Unit,
) {
    private val density = context.resources.displayMetrics.density
    private val bubbleSizePx = dp(BubbleDefaults.BUBBLE_SIZE_DP)
    private val sideKickWidthPx = dp(BubbleDefaults.SIDEKICK_WINDOW_WIDTH_DP)
    private val edgeMarginPx = dp(BubbleDefaults.EDGE_MARGIN_DP)
    private val touchSlopPx = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
    private var actions: List<BubbleAction> = initialActions.take(BloomDefaults.MAX_ACTIONS)
    private val actionIdsFlow = MutableStateFlow(actions.map { it.id })

    private val gestureConfig = GestureConfig(
        touchSlopPx = touchSlopPx,
        holdDurationMs = GestureDefaults.HOLD_DURATION_MS,
        volumeStepPx = dpF(GestureDefaults.VOLUME_STEP_DP),
    )
    private val gestureMachine = BubbleGestureMachine(gestureConfig)
    private val holdHandler = Handler(Looper.getMainLooper())

    private val lifecycleOwner = OverlayLifecycleOwner()
    private val idleOpacity = MutableStateFlow(BubbleDefaults.DEFAULT_IDLE_OPACITY)
    private val volume = MutableStateFlow(VolumeLevel(level = 0, maxLevel = 15))
    private val interacting = MutableStateFlow(false)
    private val bloomOpen = MutableStateFlow(false)
    private val volumeActive = MutableStateFlow(false)
    private val wakeTick = MutableStateFlow(0)
    private val sideFlow = MutableStateFlow(BubbleSide.RIGHT)
    private val recordingKind = MutableStateFlow<RecordingKind?>(null)
    private val retractPhase = MutableStateFlow(RetractPhase.VISIBLE)
    private val openAppPackageFlow = MutableStateFlow<String?>(null)

    private var composeView: ComposeView? = null
    private var bloomHost: OverlayBloomHost? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var bounds = BubbleBoundsZero
    private var center = BubblePoint(0f, 0f)
    private var anchor = BubbleAnchor()
    private var snapAnimator: ValueAnimator? = null
    private var attached = false
    private var removing = false
    private var unexpectedDetachReported = false

    private var dragging = false
    private var downRawX = 0f
    private var downRawY = 0f
    private var dragStartCenter = BubblePoint(0f, 0f)
    private var touchDownUptimeMs = 0L

    private val holdRunnable = Runnable {
        if (!attached) return@Runnable
        val now = SystemClock.uptimeMillis()
        val effects = gestureMachine.onHoldElapsed(nowMs = now)
        if (effects.isEmpty() && gestureMachine.phase == GesturePhase.PENDING) {
            // The handler occasionally wakes a hair before the 400 ms mark; finish the wait.
            scheduleHoldCheck()
        } else {
            handleEffects(effects)
        }
    }

    val currentSide: StateFlow<BubbleSide> = sideFlow.asStateFlow()
    val isDragging: Boolean get() = dragging

    fun attach(initialAnchor: BubbleAnchor) {
        check(!attached) { "OverlayBubbleHost is already attached" }
        bounds = readBounds()
        anchor = initialAnchor.normalized()
        center = BubbleGeometry.centerFor(anchor, bounds)
        sideFlow.value = anchor.side

        val bloom = OverlayBloomHost(
            context = context,
            windowManager = windowManager,
            volume = volume,
            onActionSelected = ::onBloomActionSelected,
            onDismissRequest = ::dismissBloom,
            onUnexpectedDetach = ::reportUnexpectedDetach,
        )
        // Added first so the 50dp bubble window stays above the bloom panel and volume rail.
        bloom.attach()
        bloomHost = bloom

        val params = buildLayoutParams(center)
        val view = ComposeView(context).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindowOrReleasedFromPool)
            setViewTreeLifecycleOwner(lifecycleOwner)
            setViewTreeSavedStateRegistryOwner(lifecycleOwner)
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
            setContent { BubbleOverlayContent() }
        }

        lifecycleOwner.attach()
        try {
            windowManager.addView(view, params)
        } catch (error: RuntimeException) {
            removing = true
            bloomHost = null
            try {
                bloom.detach()
            } catch (cleanupError: RuntimeException) {
                Log.w(TAG, "Bloom window cleanup after failed attach also failed", cleanupError)
            }
            lifecycleOwner.destroy()
            throw error
        }

        layoutParams = params
        composeView = view
        attached = true
        removing = false
        unexpectedDetachReported = false
    }

    fun detach() {
        if (removing) return
        removing = true
        attached = false
        holdHandler.removeCallbacks(holdRunnable)
        gestureMachine.onCancel()
        snapAnimator?.cancel()
        snapAnimator = null
        dragging = false
        interacting.value = false
        bloomOpen.value = false
        volumeActive.value = false
        retractPhase.value = RetractPhase.VISIBLE
        val bloom = bloomHost
        bloomHost = null
        val view = composeView
        composeView = null
        layoutParams = null
        if (view != null) {
            try {
                windowManager.removeViewImmediate(view)
            } catch (error: IllegalArgumentException) {
                Log.w(TAG, "Bubble window was already removed", error)
            } catch (error: RuntimeException) {
                Log.w(TAG, "Bubble window could not be removed cleanly", error)
            }
        }
        try {
            bloom?.detach()
        } catch (error: RuntimeException) {
            Log.w(TAG, "Bloom window detach failed", error)
        }
        lifecycleOwner.destroy()
    }

    fun setVolume(level: VolumeLevel) {
        volume.value = level
    }

    fun setIdleOpacity(opacity: Float) {
        idleOpacity.value = BubbleDefaults.clampIdleOpacity(opacity)
    }

    /** Updates which app the "Buka aplikasi" slot launches and labels without restarting. */
    fun setOpenAppPackage(packageName: String?) {
        openAppPackageFlow.value = packageName?.trim()?.takeIf { it.isNotEmpty() }
    }

    /**
     * Recording replaces the 50dp circle with the slim red edge arc. Starting a recording closes
     * the bloom panel, moves to the edge-flush sidekick window and cancels in-flight touches;
     * ending it restores the normal bubble at the saved anchor.
     */
    fun setRecordingKind(kind: RecordingKind?) {
        val wasRecording = recordingKind.value != null
        if (kind != null) {
            dismissBloom()
        }
        recordingKind.value = kind
        if (kind != null) {
            val wasCollapsed = retractPhase.value != RetractPhase.VISIBLE
            if (wasCollapsed) retractPhase.value = RetractPhase.VISIBLE
            if (!wasRecording) {
                holdHandler.removeCallbacks(holdRunnable)
                if (gestureMachine.phase != GesturePhase.IDLE) {
                    handleEffects(gestureMachine.onCancel())
                    finishTouch()
                }
            }
            applyWindowGeometry()
            if (wasCollapsed) wakeBubble()
        } else if (wasRecording) {
            retractPhase.value = RetractPhase.VISIBLE
            applyWindowGeometry()
            wakeBubble()
        }
    }

    /**
     * Replaces the bloom action list. An in-flight touch is cancelled and an open panel closes
     * so an old slot index or stale icon list cannot fire.
     */
    fun setActions(newActions: List<BubbleAction>) {
        val capped = newActions.take(BloomDefaults.MAX_ACTIONS)
        val newIds = capped.map { it.id }
        if (newIds == actionIdsFlow.value) return
        if (gestureMachine.phase != GesturePhase.IDLE) {
            handleEffects(gestureMachine.onCancel())
            finishTouch()
        }
        dismissBloom()
        actions = capped
        actionIdsFlow.value = newIds
    }

    /** Applies a persisted/external anchor. Ignored mid-gesture so the finger never fights the save. */
    fun applyAnchor(newAnchor: BubbleAnchor) {
        if (!attached || dragging || gestureMachine.phase != GesturePhase.IDLE) return
        if (bloomOpen.value || volumeActive.value) return
        val normalized = newAnchor.normalized()
        if (normalized == anchor) return
        anchor = normalized
        sideFlow.value = normalized.side
        snapTo(
            BubbleGeometry.centerFor(normalized, bounds),
            animate = retractPhase.value == RetractPhase.VISIBLE,
        )
    }

    /** Recomputes bounds after a rotation or display-size change and clamps back into view. */
    fun onDisplayChanged() {
        if (!attached) return
        holdHandler.removeCallbacks(holdRunnable)
        gestureMachine.onCancel()
        snapAnimator?.cancel()
        snapAnimator = null
        dragging = false
        interacting.value = false
        val wasOpen = bloomOpen.value
        bloomOpen.value = false
        volumeActive.value = false
        bloomHost?.hide()
        val wasCollapsed = retractPhase.value != RetractPhase.VISIBLE
        retractPhase.value = RetractPhase.VISIBLE
        bounds = readBounds()
        setCenter(BubbleGeometry.centerFor(anchor, bounds))
        if (wasCollapsed || wasOpen) wakeBubble()
    }

    private fun finishDrag(releasedCenter: BubblePoint) {
        val newAnchor = BubbleGeometry.anchorFor(releasedCenter, bounds)
        val changed = newAnchor != anchor
        anchor = newAnchor
        sideFlow.value = newAnchor.side
        if (changed) {
            onAnchorChanged(newAnchor)
        }
        snapTo(BubbleGeometry.centerFor(newAnchor, bounds), animate = true)
    }

    private fun moveToSide(side: BubbleSide) {
        if (!attached) return
        val target = anchor.copy(side = side).normalized()
        if (target == anchor) return
        anchor = target
        sideFlow.value = target.side
        onAnchorChanged(target)
        snapTo(BubbleGeometry.centerFor(target, bounds), animate = true)
    }

    private fun wakeBubble() {
        wakeTick.value = wakeTick.value + 1
    }

    private fun snapTo(target: BubblePoint, animate: Boolean) {
        snapAnimator?.cancel()
        snapAnimator = null
        if (!animate || !ValueAnimator.areAnimatorsEnabled() || hypot(target.x - center.x, target.y - center.y) < 0.5f) {
            setCenter(target)
            return
        }
        val start = center
        val animation = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = SNAP_DURATION_MS
            interpolator = DecelerateInterpolator()
            addUpdateListener { animator ->
                val fraction = animator.animatedValue as Float
                setCenter(
                    BubblePoint(
                        x = start.x + (target.x - start.x) * fraction,
                        y = start.y + (target.y - start.y) * fraction,
                    ),
                )
            }
        }
        animation.addListener(
            object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animationDone: Animator) {
                    if (snapAnimator === animationDone) snapAnimator = null
                }
            },
        )
        snapAnimator = animation
        animation.start()
    }

    private fun setCenter(newCenter: BubblePoint) {
        center = newCenter
        applyWindowGeometry()
    }

    /** Uses the narrow edge-flush sidekick window while retracted or recording, else the 50dp bubble. */
    private fun applyWindowGeometry(
        sideKick: Boolean = recordingKind.value != null ||
            retractPhase.value == RetractPhase.RETRACTED,
    ) {
        val params = layoutParams ?: return
        if (!attached) return
        if (sideKick) {
            val topLeft = BubbleGeometry.sideKickTopLeft(
                center = center,
                side = sideFlow.value,
                screenWidthPx = bounds.screenWidthPx,
                widthPx = sideKickWidthPx,
                heightPx = bubbleSizePx,
            )
            params.width = sideKickWidthPx
            params.height = bubbleSizePx
            params.x = topLeft.x.roundToInt()
            params.y = topLeft.y.roundToInt()
        } else {
            val topLeft = BubbleGeometry.topLeft(center, bubbleSizePx)
            params.width = bubbleSizePx
            params.height = bubbleSizePx
            params.x = topLeft.x.roundToInt()
            params.y = topLeft.y.roundToInt()
        }
        updateWindow()
    }

    private fun updateWindow() {
        val view = composeView ?: return
        val params = layoutParams ?: return
        if (!attached) return
        try {
            windowManager.updateViewLayout(view, params)
        } catch (error: IllegalArgumentException) {
            Log.w(TAG, "Could not update bubble window position", error)
            reportUnexpectedDetach()
        } catch (error: RuntimeException) {
            Log.w(TAG, "Bubble window update failed", error)
            reportUnexpectedDetach()
        }
    }

    private fun reportUnexpectedDetach() {
        if (unexpectedDetachReported) return
        unexpectedDetachReported = true
        onUnexpectedDetach()
    }

    private fun readBounds(): BubbleBounds = DisplayBounds.read(
        context = context,
        windowManager = windowManager,
        bubbleSizePx = bubbleSizePx,
        edgeMarginPx = edgeMarginPx,
    )

    private fun buildLayoutParams(position: BubblePoint): WindowManager.LayoutParams {
        val topLeft = BubbleGeometry.topLeft(position, bubbleSizePx)
        return WindowManager.LayoutParams(
            bubbleSizePx,
            bubbleSizePx,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = topLeft.x.roundToInt()
            y = topLeft.y.roundToInt()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                fitInsetsTypes = 0
            }
            title = "HaloBubble"
        }
    }

    private fun dp(value: Int): Int = (value * density).roundToInt()

    private fun dpF(value: Float): Float = value * density

    /** Called by the idle timer in Compose; the slide-out effect calls [finishRetract] when done. */
    private fun requestRetract(immediate: Boolean) {
        if (!attached || retractPhase.value != RetractPhase.VISIBLE) return
        if (recordingKind.value != null || interacting.value || dragging) return
        if (bloomOpen.value || volumeActive.value) return
        if (gestureMachine.phase != GesturePhase.IDLE) return
        retractPhase.value = RetractPhase.RETRACTING
        if (immediate) finishRetract()
    }

    private fun finishRetract() {
        if (!attached || retractPhase.value != RetractPhase.RETRACTING) return
        applyWindowGeometry(sideKick = true)
        retractPhase.value = RetractPhase.RETRACTED
    }

    private fun restoreFromRetract() {
        if (retractPhase.value == RetractPhase.VISIBLE) return
        retractPhase.value = RetractPhase.VISIBLE
        applyWindowGeometry()
        wakeBubble()
    }

    // ---------------------------------------------------------------------------------------------
    // Stage 2 touch handling: tap, drag, hold, bloom and volume via BubbleGestureMachine.
    // ---------------------------------------------------------------------------------------------

    private fun handleTouch(event: MotionEvent): Boolean {
        if (!attached) return false
        if (retractPhase.value != RetractPhase.VISIBLE) {
            if (event.actionMasked == MotionEvent.ACTION_DOWN) {
                restoreFromRetract()
                if (recordingKind.value == null) bloomHost?.warmUp()
            }
            return true
        }
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                snapAnimator?.cancel()
                snapAnimator = null
                downRawX = event.rawX
                downRawY = event.rawY
                dragStartCenter = center
                touchDownUptimeMs = event.eventTime
                gestureMachine.onDown(event.rawX, event.rawY, event.eventTime)
                interacting.value = true
                // A short tap can flip `interacting` back before Compose observes true, so bump the
                // wake tick on touch-down as well to reliably cancel a fade that already finished.
                wakeBubble()
                if (recordingKind.value == null) bloomHost?.warmUp()
                scheduleHoldCheck()
            }

            MotionEvent.ACTION_MOVE -> {
                if (event.pointerCount > 1) {
                    cancelGesture()
                    return true
                }
                handleEffects(gestureMachine.onMove(event.rawX, event.rawY))
            }

            MotionEvent.ACTION_UP -> {
                val effects = gestureMachine.onUp(event.rawX, event.rawY)
                handleEffects(effects)
                finishTouch()
            }

            MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_POINTER_DOWN -> {
                cancelGesture()
            }

            else -> Unit
        }
        return true
    }

    private fun scheduleHoldCheck() {
        holdHandler.removeCallbacks(holdRunnable)
        if (!attached) return
        val elapsed = SystemClock.uptimeMillis() - touchDownUptimeMs
        val remaining = (GestureDefaults.HOLD_DURATION_MS - elapsed).coerceAtLeast(0L)
        holdHandler.postDelayed(holdRunnable, remaining)
    }

    private fun handleEffects(effects: List<GestureEffect>) {
        for (effect in effects) {
            when (effect) {
                GestureEffect.Tap -> onBubbleTapped()

                is GestureEffect.DragStarted -> {
                    holdHandler.removeCallbacks(holdRunnable)
                    if (recordingKind.value != null) {
                        // The recording arc stays docked to its edge; ignore drag attempts.
                        handleEffects(gestureMachine.onCancel())
                        finishTouch()
                        return
                    }
                    dismissBloom()
                    dragging = true
                    applyDrag(effect.x, effect.y)
                }

                is GestureEffect.DragMoved -> applyDrag(effect.x, effect.y)

                is GestureEffect.DragEnded -> {
                    val released = BubbleGeometry.clampCenter(
                        BubblePoint(
                            x = dragStartCenter.x + (effect.x - downRawX),
                            y = dragStartCenter.y + (effect.y - downRawY),
                        ),
                        bounds,
                    )
                    finishDrag(released)
                }

                GestureEffect.DragCancelled -> {
                    snapTo(BubbleGeometry.centerFor(anchor, bounds), animate = true)
                }

                GestureEffect.VolumeStarted -> {
                    holdHandler.removeCallbacks(holdRunnable)
                    dismissBloom()
                    haptic(HapticFeedbackConstants.LONG_PRESS)
                    showVolumeRail()
                }

                is GestureEffect.VolumeStep -> {
                    if (effect.delta != 0) {
                        onVolumeStep(effect.delta)
                        haptic(HapticFeedbackConstants.CLOCK_TICK)
                    }
                }

                GestureEffect.VolumeEnded -> hideVolumeRail()

                GestureEffect.Cancelled -> Unit
            }
        }
    }

    private fun cancelGesture() {
        val effects = gestureMachine.onCancel()
        handleEffects(effects)
        finishTouch()
    }

    private fun finishTouch() {
        holdHandler.removeCallbacks(holdRunnable)
        dragging = false
        interacting.value = false
        if (volumeActive.value) hideVolumeRail()
    }

    private fun onBubbleTapped() {
        if (recordingKind.value != null) {
            onStopRecordingRequested()
            return
        }
        if (bloomOpen.value) {
            dismissBloom()
        } else {
            showBloomPanel()
        }
    }

    private fun showBloomPanel() {
        val layout = buildBloomLayout()
        val shown = bloomHost?.showPanel(
            layout = layout,
            screenWidthPx = bounds.screenWidthPx,
            screenHeightPx = bounds.screenHeightPx,
            bubbleCenter = center,
            side = sideFlow.value,
            actions = actionIdsFlow.value,
            openAppPackage = openAppPackageFlow.value,
        ) == true
        if (shown) {
            bloomOpen.value = true
        }
    }

    private fun dismissBloom() {
        if (!bloomOpen.value) return
        bloomOpen.value = false
        bloomHost?.hide()
        wakeBubble()
    }

    private fun onBloomActionSelected(index: Int) {
        if (!bloomOpen.value || recordingKind.value != null) {
            dismissBloom()
            return
        }
        val action = actions.getOrNull(index) ?: return
        dismissBloom()
        haptic(confirmHaptic())
        action.perform()
    }

    private fun showVolumeRail() {
        val layout = buildBloomLayout()
        val windowBounds = buildBloomWindowBounds(layout)
        val shown = bloomHost?.showVolume(
            layout = layout,
            windowBounds = windowBounds,
            bubbleCenter = center,
            side = sideFlow.value,
        ) == true
        if (shown) {
            volumeActive.value = true
        }
    }

    private fun hideVolumeRail() {
        if (!volumeActive.value) return
        volumeActive.value = false
        if (!bloomOpen.value) {
            bloomHost?.hide()
        }
    }

    private fun applyDrag(rawX: Float, rawY: Float) {
        val proposed = BubblePoint(
            x = dragStartCenter.x + (rawX - downRawX),
            y = dragStartCenter.y + (rawY - downRawY),
        )
        setCenter(BubbleGeometry.clampCenter(proposed, bounds))
    }

    private fun buildBloomLayout(): BloomLayout = BloomGeometry.layout(
        bubbleCenter = center,
        side = sideFlow.value,
        bounds = bounds,
        actionCount = actionIdsFlow.value.size,
        radiusPx = dpF(BloomDefaults.ACTION_RADIUS_DP),
        iconRadiusPx = dpF(BloomDefaults.ICON_RADIUS_DP),
        edgeMarginPx = dpF(BloomDefaults.EDGE_MARGIN_DP),
        gaugeInsetPx = dpF(BloomDefaults.GAUGE_INSET_DP),
        gaugeHalfWidthPx = dpF(BloomDefaults.GAUGE_HALF_WIDTH_DP),
        gaugeHalfHeightPx = dpF(BloomDefaults.GAUGE_HALF_HEIGHT_DP),
    )

    private fun buildBloomWindowBounds(layout: BloomLayout): BloomWindowBounds = BloomGeometry.windowBounds(
        layout = layout,
        gaugeHalfWidthPx = dpF(BloomDefaults.GAUGE_HALF_WIDTH_DP),
        gaugeHalfHeightPx = dpF(BloomDefaults.GAUGE_HALF_HEIGHT_DP),
        iconRadiusPx = dpF(BloomDefaults.ICON_RADIUS_DP),
        paddingPx = dpF(BloomDefaults.WINDOW_PADDING_DP),
        screenWidthPx = bounds.screenWidthPx,
        screenHeightPx = bounds.screenHeightPx,
    )

    private fun haptic(constant: Int) {
        val view = composeView ?: return
        try {
            view.performHapticFeedback(constant)
        } catch (error: RuntimeException) {
            Log.w(TAG, "Haptic feedback was rejected", error)
        }
    }

    @SuppressLint("InlinedApi")
    private fun confirmHaptic(): Int = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        HapticFeedbackConstants.CONFIRM
    } else {
        HapticFeedbackConstants.VIRTUAL_KEY
    }

    // ---------------------------------------------------------------------------------------------
    // Compose content (bubble window only; bloom lives in OverlayBloomHost).
    // ---------------------------------------------------------------------------------------------

    @Composable
    private fun BubbleOverlayContent() {
        val currentVolume by volume.collectAsState()
        val idleAlpha by idleOpacity.collectAsState()
        val isInteracting by interacting.collectAsState()
        val isBloomOpen by bloomOpen.collectAsState()
        val isVolumeStage by volumeActive.collectAsState()
        val wake by wakeTick.collectAsState()
        val side by sideFlow.collectAsState()
        val recording by recordingKind.collectAsState()
        val currentActionIds by actionIdsFlow.collectAsState()
        val openAppPackage by openAppPackageFlow.collectAsState()
        val retractState by retractPhase.collectAsState()
        val isRecording = recording != null
        val reduceMotion = rememberReduceMotion()
        val density = LocalDensity.current
        val slideDistancePx = with(density) { BubbleDefaults.BUBBLE_SIZE_DP.dp.toPx() }
        val slideDirection = if (side == BubbleSide.LEFT) -1f else 1f

        val bubbleAlpha = remember { Animatable(1f) }
        LaunchedEffect(isInteracting, isBloomOpen, wake, idleAlpha, reduceMotion, isRecording) {
            bubbleAlpha.snapTo(1f)
            if (isRecording || isInteracting || isBloomOpen) return@LaunchedEffect
            if (retractPhase.value != RetractPhase.VISIBLE) return@LaunchedEffect
            val idleStartMs = SystemClock.uptimeMillis()
            delay(BubbleDefaults.IDLE_FADE_DELAY_MS)
            if (retractPhase.value != RetractPhase.VISIBLE) return@LaunchedEffect
            if (idleAlpha < 1f) {
                if (reduceMotion) {
                    bubbleAlpha.snapTo(idleAlpha)
                } else {
                    bubbleAlpha.animateTo(
                        targetValue = idleAlpha,
                        animationSpec = tween(
                            durationMillis = BubbleDefaults.IDLE_FADE_DURATION_MS,
                            easing = FastOutSlowInEasing,
                        ),
                    )
                }
            }
            val remainingMs = (
                BubbleDefaults.IDLE_RETRACT_DELAY_MS - (SystemClock.uptimeMillis() - idleStartMs)
            ).coerceAtLeast(0L)
            if (remainingMs > 0L) delay(remainingMs)
            if (retractPhase.value != RetractPhase.VISIBLE) return@LaunchedEffect
            requestRetract(immediate = reduceMotion)
        }

        val slideOut = remember { Animatable(0f) }
        val arcAlpha = remember { Animatable(0f) }
        LaunchedEffect(retractState, reduceMotion) {
            when (retractState) {
                RetractPhase.VISIBLE -> {
                    if (slideOut.value > 0f) {
                        bubbleAlpha.snapTo(1f)
                        if (reduceMotion) {
                            slideOut.snapTo(0f)
                        } else {
                            slideOut.animateTo(
                                targetValue = 0f,
                                animationSpec = tween(
                                    durationMillis = BubbleDefaults.SIDEKICK_SLIDE_DURATION_MS,
                                    easing = RetractEasing,
                                ),
                            )
                        }
                    }
                }

                RetractPhase.RETRACTING -> {
                    if (reduceMotion) {
                        slideOut.snapTo(1f)
                        finishRetract()
                    } else {
                        slideOut.animateTo(
                            targetValue = 1f,
                            animationSpec = tween(
                                durationMillis = BubbleDefaults.SIDEKICK_SLIDE_DURATION_MS,
                                easing = RetractEasing,
                            ),
                        )
                        finishRetract()
                    }
                }

                RetractPhase.RETRACTED -> slideOut.snapTo(1f)
            }
        }
        LaunchedEffect(retractState, reduceMotion) {
            if (retractState == RetractPhase.RETRACTED) {
                if (reduceMotion) {
                    arcAlpha.snapTo(1f)
                } else {
                    arcAlpha.snapTo(0f)
                    arcAlpha.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(
                            durationMillis = BubbleDefaults.SIDEKICK_FADE_DURATION_MS,
                            easing = FastOutSlowInEasing,
                        ),
                    )
                }
            } else {
                arcAlpha.snapTo(0f)
            }
        }

        val pressScale by animateFloatAsState(
            targetValue = if (isBloomOpen || isVolumeStage) 0.88f else 1f,
            animationSpec = if (reduceMotion) {
                snap()
            } else {
                spring(dampingRatio = 0.55f, stiffness = 600f)
            },
            label = "bubblePress",
        )

        val percent = currentVolume.percent
        val description = when (recording) {
            RecordingKind.SCREEN -> stringResource(R.string.bubble_a11y_recording_screen)
            RecordingKind.VOICE -> stringResource(R.string.bubble_a11y_recording_voice)
            null -> stringResource(R.string.bubble_a11y, percent)
        }
        val retractedDescription = stringResource(R.string.bubble_a11y_retracted)
        val openLabel = when {
            isRecording -> stringResource(R.string.bubble_action_stop_recording)
            isBloomOpen -> stringResource(R.string.bubble_action_close_bloom)
            else -> stringResource(R.string.bubble_action_open_bloom)
        }
        val restoreLabel = stringResource(R.string.bubble_action_restore)
        val moveLabel = stringResource(
            if (side == BubbleSide.LEFT) {
                R.string.bubble_action_move_to_right
            } else {
                R.string.bubble_action_move_to_left
            },
        )
        val moveTarget = if (side == BubbleSide.LEFT) BubbleSide.RIGHT else BubbleSide.LEFT
        val volumeUpLabel = stringResource(R.string.bubble_action_volume_up)
        val volumeDownLabel = stringResource(R.string.bubble_action_volume_down)
        val openAppShortcut = rememberAppShortcut(
            packageName = openAppPackage,
            enabled = BloomActionId.OPEN_APP in currentActionIds,
        )
        val openAppLabel = appShortcutActionLabel(openAppShortcut)
        val quickActionLabels = currentActionIds.map { id ->
            if (id == BloomActionId.OPEN_APP) openAppLabel else stringResource(bloomActionLabelRes(id))
        }
        val isCollapsed = retractState != RetractPhase.VISIBLE
        val showSideKick = retractState == RetractPhase.RETRACTED

        Box(
            modifier = Modifier
                .fillMaxSize()
                .semantics {
                    if (isCollapsed) {
                        contentDescription = retractedDescription
                        role = Role.Button
                        onClick(label = restoreLabel) {
                            restoreFromRetract()
                            true
                        }
                    } else {
                        contentDescription = description
                        role = Role.Button
                        onClick(label = openLabel) {
                            wakeBubble()
                            onBubbleTapped()
                            true
                        }
                        customActions = buildList {
                            add(
                                CustomAccessibilityAction(moveLabel) {
                                    wakeBubble()
                                    moveToSide(moveTarget)
                                    true
                                },
                            )
                            add(
                                CustomAccessibilityAction(volumeUpLabel) {
                                    wakeBubble()
                                    onVolumeStep(1)
                                    true
                                },
                            )
                            add(
                                CustomAccessibilityAction(volumeDownLabel) {
                                    wakeBubble()
                                    onVolumeStep(-1)
                                    true
                                },
                            )
                            if (!isRecording) {
                                actions.forEachIndexed { index, action ->
                                    add(
                                        CustomAccessibilityAction(quickActionLabels[index]) {
                                            wakeBubble()
                                            action.perform()
                                            true
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
                .pointerInteropFilter { event -> handleTouch(event) },
            contentAlignment = Alignment.Center,
        ) {
            when {
                isRecording -> SideKickGlyph(
                    leftDocked = side == BubbleSide.LEFT,
                    palette = XiaomiRecordingBubblePalette,
                    modifier = Modifier.fillMaxSize(),
                )

                showSideKick -> SideKickGlyph(
                    leftDocked = side == BubbleSide.LEFT,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { this.alpha = arcAlpha.value },
                )

                else -> Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            this.alpha = bubbleAlpha.value
                            translationX = slideDirection * slideOut.value * slideDistancePx
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    BubbleGlyph(
                        volumeFraction = currentVolume.fraction,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = pressScale
                                scaleY = pressScale
                            },
                        palette = XiaomiBubblePalette,
                        mode = when {
                            isVolumeStage -> BubbleGlyphMode.VOLUME
                            isBloomOpen -> BubbleGlyphMode.OPEN
                            else -> BubbleGlyphMode.IDLE
                        },
                    )
                }
            }
        }
    }

    private companion object {
        const val TAG = "HaloOverlay"
        const val SNAP_DURATION_MS = 220L
        val BubbleBoundsZero = BubbleBounds(
            screenWidthPx = 0,
            screenHeightPx = 0,
            topInsetPx = 0,
            bottomInsetPx = 0,
            bubbleSizePx = 0,
            edgeMarginPx = 0,
        )
    }
}
