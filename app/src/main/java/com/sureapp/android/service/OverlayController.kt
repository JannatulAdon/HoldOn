package com.sureapp.android.service

import android.content.Context
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.sureapp.android.data.PurposeCategory
import com.sureapp.android.domain.GateUiState
import com.sureapp.android.ui.overlay.GateOverlayCallbacks
import com.sureapp.android.ui.overlay.GateOverlayScreen
import com.sureapp.android.ui.theme.SureTheme
import kotlinx.coroutines.flow.MutableStateFlow
import java.util.function.Consumer

/**
 * Manages the WindowManager [WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY] lifecycle,
 * pre-warming Compose/HWUI shaders on service connect and pre-allocating a fresh single-use
 * [OverlayLifecycleOwner] + [ComposeView] so unlock popups attach with minimal latency.
 */
class OverlayController(private val serviceContext: Context) {

    private data class PreparedOverlay(
        val owner: OverlayLifecycleOwner,
        val container: OverlayContainerView,
        val compose: ComposeView,
    )

    private val windowManager =
        serviceContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val mainHandler = Handler(Looper.getMainLooper())

    private val gateStateFlow = MutableStateFlow<GateUiState>(GateUiState.Hidden)
    private val callbacksFlow = MutableStateFlow<GateOverlayCallbacks?>(null)

    private var containerView: OverlayContainerView? = null
    private var composeView: ComposeView? = null
    private var lifecycleOwner: OverlayLifecycleOwner? = null
    private var currentParams: WindowManager.LayoutParams? = null
    private var blurEnabledListener: Consumer<Boolean>? = null
    private val pendingRefreshRunnables = mutableListOf<Runnable>()

    private var preparedOverlay: PreparedOverlay? = null
    private var prepareRunnable: Runnable? = null
    private var warmUpContainer: FrameLayout? = null
    private var warmUpCompose: ComposeView? = null
    private var warmUpOwner: OverlayLifecycleOwner? = null
    private var warmUpStarted = false
    private var disposed = false

    fun warmUp(categories: List<PurposeCategory>) {
        runOnMain {
            if (disposed || warmUpStarted || containerView != null) return@runOnMain
            warmUpStarted = true

            val owner = OverlayLifecycleOwner()
            val container = FrameLayout(serviceContext).apply {
                alpha = 0f
                setViewTreeLifecycleOwner(owner)
                setViewTreeSavedStateRegistryOwner(owner)
                setViewTreeViewModelStoreOwner(owner)
                addOnAttachStateChangeListener(
                    object : View.OnAttachStateChangeListener {
                        override fun onViewAttachedToWindow(v: View) = Unit
                        override fun onViewDetachedFromWindow(v: View) {
                            owner.detach()
                        }
                    },
                )
            }

            val noOpCallbacks = GateOverlayCallbacks(
                onCategoryAndDurationSelected = { _, _, _ -> },
                onFrictionCompleted = {},
                onBackFromFriction = {},
                onExtendSelected = {},
                onLockRequested = {},
            )

            val compose = ComposeView(serviceContext).apply {
                setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
                setViewTreeLifecycleOwner(owner)
                setViewTreeSavedStateRegistryOwner(owner)
                setViewTreeViewModelStoreOwner(owner)
                setContent {
                    SureTheme(darkTheme = true) {
                        GateOverlayScreen(
                            gateState = GateUiState.UnlockPrompt(
                                categories = categories,
                                isTestMode = true,
                            ),
                            callbacks = noOpCallbacks,
                        )
                    }
                }
            }
            container.addView(compose)

            @Suppress("DEPRECATION")
            val warmParams = WindowManager.LayoutParams(
                1,
                1,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
                PixelFormat.TRANSLUCENT,
            ).apply {
                gravity = Gravity.TOP or Gravity.START
            }

            try {
                windowManager.addView(container, warmParams)
                warmUpContainer = container
                warmUpCompose = compose
                warmUpOwner = owner
                owner.attach()
                container.post {
                    cleanupWarmUp()
                    if (!disposed && containerView == null && preparedOverlay == null) {
                        preparedOverlay = createPreparedOverlay {}
                    }
                }
            } catch (_: Throwable) {
                compose.disposeComposition()
                owner.detach()
                if (!disposed && containerView == null && preparedOverlay == null) {
                    preparedOverlay = createPreparedOverlay {}
                }
            }
        }
    }

    fun show(
        gateState: GateUiState,
        overlayCallbacks: GateOverlayCallbacks,
        onBackIntercepted: () -> Unit,
    ) {
        runOnMain {
            if (disposed) return@runOnMain
            if (gateState is GateUiState.Hidden) {
                hideInternal()
                return@runOnMain
            }

            cancelScheduledPrepare()
            cleanupWarmUp()

            callbacksFlow.value = overlayCallbacks
            gateStateFlow.value = gateState

            val existingContainer = containerView
            if (existingContainer != null) {
                existingContainer.onBackIntercepted = onBackIntercepted
                existingContainer.requestFocus()
                return@runOnMain
            }

            val prepared = preparedOverlay?.also { preparedOverlay = null }
                ?: createPreparedOverlay(onBackIntercepted)
            val container = prepared.container
            val compose = prepared.compose
            val owner = prepared.owner
            container.onBackIntercepted = onBackIntercepted

            val scaledBlurPx = (BLUR_RADIUS_DP * serviceContext.resources.displayMetrics.density)
                .toInt()
                .coerceAtLeast(16)

            @Suppress("DEPRECATION")
            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED or
                    WindowManager.LayoutParams.FLAG_DIM_BEHIND,
                PixelFormat.TRANSLUCENT,
            ).apply {
                dimAmount = 0.45f
                softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                layoutInDisplayCutoutMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                } else {
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && windowManager.isCrossWindowBlurEnabled) {
                    flags = flags or WindowManager.LayoutParams.FLAG_BLUR_BEHIND
                    blurBehindRadius = scaledBlurPx
                }
            }

            try {
                windowManager.addView(container, params)
                onOverlayAttached(container, compose, owner, params, scaledBlurPx)
            } catch (_: Throwable) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                    (params.flags and WindowManager.LayoutParams.FLAG_BLUR_BEHIND) != 0
                ) {
                    params.flags = params.flags and WindowManager.LayoutParams.FLAG_BLUR_BEHIND.inv()
                    params.blurBehindRadius = 0
                    try {
                        windowManager.addView(container, params)
                        onOverlayAttached(container, compose, owner, params, scaledBlurPx)
                        return@runOnMain
                    } catch (_: Throwable) {
                        // Fall through to clean disposal.
                    }
                }
                compose.disposeComposition()
                owner.detach()
            }
        }
    }

    fun hide() {
        runOnMain {
            hideInternal()
        }
    }

    fun dispose() {
        runOnMain {
            disposed = true
            cancelScheduledPrepare()
            cleanupWarmUp()
            hideInternal()
            preparedOverlay?.let { prepared ->
                prepared.compose.disposeComposition()
                prepared.owner.detach()
            }
            preparedOverlay = null
        }
    }

    private fun createPreparedOverlay(onBackIntercepted: () -> Unit): PreparedOverlay {
        val owner = OverlayLifecycleOwner()
        val container = OverlayContainerView(serviceContext, onBackIntercepted)

        container.setViewTreeLifecycleOwner(owner)
        container.setViewTreeSavedStateRegistryOwner(owner)
        container.setViewTreeViewModelStoreOwner(owner)
        container.addOnAttachStateChangeListener(
            object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) = Unit

                override fun onViewDetachedFromWindow(v: View) {
                    owner.detach()
                }
            },
        )

        val compose = ComposeView(serviceContext).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setViewTreeLifecycleOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            setViewTreeViewModelStoreOwner(owner)
            setContent {
                val state by gateStateFlow.collectAsState()
                val activeCallbacks by callbacksFlow.collectAsState()
                activeCallbacks?.let { cb ->
                    SureTheme(darkTheme = true) {
                        GateOverlayScreen(
                            gateState = state,
                            callbacks = cb,
                        )
                    }
                }
            }
        }
        container.addView(compose)
        return PreparedOverlay(owner = owner, container = container, compose = compose)
    }

    private fun onOverlayAttached(
        container: OverlayContainerView,
        compose: ComposeView,
        owner: OverlayLifecycleOwner,
        params: WindowManager.LayoutParams,
        scaledBlurPx: Int,
    ) {
        containerView = container
        composeView = compose
        lifecycleOwner = owner
        currentParams = params
        owner.attach()

        // Frame-1 focus & relayout, plus delayed refreshes at +120ms and +380ms so blur composites
        // deterministically as soon as SystemUI keyguard-exit animation completes.
        container.post { refreshOverlayWindow(container, params, scaledBlurPx) }
        scheduleRefresh(120L, container, params, scaledBlurPx)
        scheduleRefresh(380L, container, params, scaledBlurPx)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && blurEnabledListener == null) {
            val listener = Consumer<Boolean> { enabled ->
                val activeContainer = containerView ?: return@Consumer
                val activeParams = currentParams ?: return@Consumer
                if (activeContainer !== container) return@Consumer
                if (enabled) {
                    activeParams.flags = activeParams.flags or WindowManager.LayoutParams.FLAG_BLUR_BEHIND
                    activeParams.blurBehindRadius = scaledBlurPx
                } else {
                    activeParams.flags =
                        activeParams.flags and WindowManager.LayoutParams.FLAG_BLUR_BEHIND.inv()
                    activeParams.blurBehindRadius = 0
                }
                runCatching { windowManager.updateViewLayout(activeContainer, activeParams) }
            }
            blurEnabledListener = listener
            runCatching { windowManager.addCrossWindowBlurEnabledListener(listener) }
        }
    }

    private fun scheduleRefresh(
        delayMs: Long,
        container: OverlayContainerView,
        params: WindowManager.LayoutParams,
        scaledBlurPx: Int,
    ) {
        val runnable = Runnable {
            refreshOverlayWindow(container, params, scaledBlurPx)
        }
        pendingRefreshRunnables += runnable
        mainHandler.postDelayed(runnable, delayMs)
    }

    private fun refreshOverlayWindow(
        container: OverlayContainerView,
        params: WindowManager.LayoutParams,
        scaledBlurPx: Int,
    ) {
        if (containerView !== container || !container.isAttachedToWindow) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && windowManager.isCrossWindowBlurEnabled) {
            params.flags = params.flags or WindowManager.LayoutParams.FLAG_BLUR_BEHIND
            params.blurBehindRadius = scaledBlurPx
        }
        container.requestFocus()
        runCatching { windowManager.updateViewLayout(container, params) }
    }

    private fun hideInternal() {
        gateStateFlow.value = GateUiState.Hidden
        pendingRefreshRunnables.forEach { mainHandler.removeCallbacks(it) }
        pendingRefreshRunnables.clear()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            blurEnabledListener?.let { listener ->
                runCatching { windowManager.removeCrossWindowBlurEnabledListener(listener) }
            }
            blurEnabledListener = null
        }

        val compose = composeView
        val container = containerView
        val owner = lifecycleOwner

        composeView = null
        containerView = null
        lifecycleOwner = null
        currentParams = null

        if (container != null) {
            val wasAttached = container.isAttachedToWindow
            try {
                windowManager.removeView(container)
            } catch (_: Throwable) {
                // View may already be detached.
            }
            if (!wasAttached) {
                compose?.disposeComposition()
                owner?.detach()
            }
        } else {
            compose?.disposeComposition()
            owner?.detach()
        }

        if (!disposed && preparedOverlay == null) {
            schedulePrepareNext()
        }
    }

    private fun schedulePrepareNext() {
        cancelScheduledPrepare()
        val runnable = Runnable {
            prepareRunnable = null
            if (!disposed && containerView == null && preparedOverlay == null) {
                preparedOverlay = createPreparedOverlay {}
            }
        }
        prepareRunnable = runnable
        mainHandler.postDelayed(runnable, PREPARE_DELAY_MS)
    }

    private fun cancelScheduledPrepare() {
        prepareRunnable?.let { mainHandler.removeCallbacks(it) }
        prepareRunnable = null
    }

    private fun cleanupWarmUp() {
        val container = warmUpContainer ?: return
        val compose = warmUpCompose
        val owner = warmUpOwner
        warmUpContainer = null
        warmUpCompose = null
        warmUpOwner = null

        val wasAttached = container.isAttachedToWindow
        try {
            windowManager.removeView(container)
        } catch (_: Throwable) {
            // Already detached.
        }
        if (!wasAttached) {
            compose?.disposeComposition()
            owner?.detach()
        }
    }

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }

    companion object {
        private const val BLUR_RADIUS_DP = 22f
        private const val PREPARE_DELAY_MS = 150L
    }
}
