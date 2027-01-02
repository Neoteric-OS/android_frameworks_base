/*
 * Copyright (C) 2026 Neoteric OS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.neoteric.livepill.ui

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.Region
import android.view.Gravity
import android.view.MotionEvent
import android.view.Surface
import android.view.SurfaceControl
import android.view.View
import android.view.ViewRootImpl
import android.view.WindowInsets
import android.view.WindowManager
import android.view.WindowManager.LayoutParams as WindowParams
import android.widget.FrameLayout
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toComposeRect
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.android.compose.theme.PlatformTheme
import com.android.internal.policy.SystemBarUtils
import com.android.internal.util.neoteric.cutout.LivePillCutout
import com.android.systemui.CoreStartable
import com.android.systemui.Flags.notificationShadeBlur
import com.android.systemui.compose.ComposeInitializer
import com.android.systemui.dagger.SysUISingleton
import com.android.systemui.dagger.qualifiers.Application
import com.android.systemui.dagger.qualifiers.Background
import com.android.systemui.haptics.slider.compose.ui.SliderHapticsViewModel
import com.android.systemui.neoteric.livepill.data.LivePillFootprint
import com.android.systemui.neoteric.livepill.data.LivePillRepository
import com.android.systemui.neoteric.livepill.domain.LivePillContent
import com.android.systemui.neoteric.livepill.domain.LivePillInteractor
import com.android.systemui.res.R
import com.android.systemui.statusbar.policy.KeyguardStateController
import com.android.systemui.window.domain.interactor.WindowRootViewBlurInteractor
import javax.inject.Inject
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Keeps LivePill's window around for exactly as long as there is something in it. */
@SysUISingleton
class LivePillStartable
@Inject
constructor(
    @Application private val context: Context,
    @Application private val scope: CoroutineScope,
    @Background override val bgDispatcher: CoroutineDispatcher,
    private val windowManager: WindowManager,
    private val interactor: LivePillInteractor,
    private val repository: LivePillRepository,
    private val sliderHapticsFactory: SliderHapticsViewModel.Factory,
    private val keyguardStateController: KeyguardStateController,
    private val blurInteractor: WindowRootViewBlurInteractor,
) : CoreStartable, LivePillHost {

    override val outsideTouches = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    private val content: StateFlow<LivePillContent> by lazy {
        interactor.content.stateIn(scope, SharingStarted.Eagerly, LivePillContent())
    }
    private var window: LivePillWindowView? = null

    override fun start() {
        keyguardStateController.addCallback(
            object : KeyguardStateController.Callback {
                override fun onKeyguardShowingChanged() {
                    // This window contains unredacted activity content; don't animate it over
                    // keyguard. Re-attach on unlock if content became ready before keyguard hid.
                    if (keyguardStateController.isShowing) detach()
                    else if (!content.value.isEmpty) attach()
                }
            }
        )
        scope.launch { interactor.run() }
        scope.launch { content.collect { if (!it.isEmpty) attach() } }
    }

    private fun attach() {
        if (window != null || keyguardStateController.isShowing) return
        val view = LivePillWindowView(context, windowManager, outsideTouches)
        view.setContent { metrics ->
            val content by content.collectAsStateWithLifecycle()
            val isBlurSupported by
                blurInteractor.isBlurCurrentlySupported.collectAsStateWithLifecycle()
            LivePill(
                content,
                metrics,
                isBlurSupported && notificationShadeBlur(),
                host = this,
                sliderHapticsFactory = sliderHapticsFactory,
            )
        }
        window = view
        windowManager.addView(view, view.params)
    }

    override fun onGone() {
        if (content.value.isEmpty) detach()
    }

    private fun detach() {
        val view = window ?: return
        window = null
        repository.footprint.value = null
        windowManager.removeViewImmediate(view)
        interactor.holdGlance(false)
    }

    override fun setTallWindow(isTall: Boolean) {
        window?.setTall(isTall)
    }

    override fun setInteracting(interacting: Boolean) {
        window?.setInteracting(interacting)
    }

    override fun setTouchBounds(bounds: Rect) {
        window?.viewRootImpl?.setTouchableRegion(Region(bounds))
    }

    override fun onFootprintChanged(footprint: LivePillFootprint?) {
        repository.footprint.value = footprint
    }

    override fun dismissGlance() = interactor.dismissGlance()

    override fun holdGlance(held: Boolean) = interactor.holdGlance(held)
}

/**
 * Sits above the status bar but below the shade, which covers LivePill like it does the status bar.
 *
 * At rest the window is a thin strip along the camera edge.
 */
@SuppressLint("ViewConstructor")
class LivePillWindowView(
    context: Context,
    private val windowManager: WindowManager,
    private val outsideTouches: MutableSharedFlow<Unit>,
) : FrameLayout(context) {

    private var metrics by mutableStateOf<LivePillMetrics?>(null)
    private var isTall = false

    private var interacting = false

    // Only request high refresh during a gesture or its settling animation. At rest the
    // minimum vote lets other apps choose their rate even while the media wave moves.
    private fun updateFrameRate(t: SurfaceControl.Transaction) {
        val surface = viewRootImpl?.surfaceControl ?: return
        if (!surface.isValid) return
        t.setDefaultFrameRateCompatibility(
            surface,
            if (interacting) Surface.FRAME_RATE_COMPATIBILITY_DEFAULT
            else Surface.FRAME_RATE_COMPATIBILITY_MIN,
        )
        t.setFrameRateCategory(
            surface,
            if (interacting) Surface.FRAME_RATE_CATEGORY_HIGH
            else Surface.FRAME_RATE_CATEGORY_DEFAULT,
            /* smoothSwitchOnly= */ false,
        )
    }

    fun setInteracting(active: Boolean) {
        if (interacting == active) return
        interacting = active
        SurfaceControl.Transaction().use {
            updateFrameRate(it)
            it.apply()
        }
    }

    private val surfaceCallback =
        object : ViewRootImpl.SurfaceChangedCallback {
            override fun surfaceCreated(t: SurfaceControl.Transaction) = updateFrameRate(t)

            override fun surfaceReplaced(t: SurfaceControl.Transaction) = surfaceCreated(t)

            override fun surfaceDestroyed() = Unit
        }

    val params =
        WindowParams(
                WindowParams.MATCH_PARENT,
                restingHeight(),
                WindowParams.TYPE_STATUS_BAR_ADDITIONAL,
                WindowParams.FLAG_NOT_FOCUSABLE or
                    WindowParams.FLAG_NOT_TOUCH_MODAL or
                    WindowParams.FLAG_WATCH_OUTSIDE_TOUCH or
                    WindowParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowParams.FLAG_HARDWARE_ACCELERATED,
                PixelFormat.TRANSLUCENT,
            )
            .apply {
                title = "LivePill"
                // Keep ViewRoot's automatic frame rate categories from overriding the layer
                // default.
                setFrameRatePowerSavingsBalanced(false)
                setFrameRateBoostOnTouchEnabled(false)
                gravity = Gravity.TOP
                fitInsetsTypes = 0
                layoutInDisplayCutoutMode = WindowParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                privateFlags =
                    privateFlags or
                        WindowParams.PRIVATE_FLAG_TRUSTED_OVERLAY or
                        WindowParams.SYSTEM_FLAG_SHOW_FOR_ALL_USERS or
                        WindowParams.PRIVATE_FLAG_NO_MOVE_ANIMATION
            }

    fun setContent(content: @Composable (LivePillMetrics) -> Unit) {
        addView(
            ComposeView(context).apply {
                setContent {
                    // Match QSFragmentCompose's theme even on devices without shade blur.
                    PlatformTheme(isDarkTheme = !notificationShadeBlur() || isSystemInDarkTheme()) {
                        metrics?.let { content(it) }
                    }
                }
            },
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT),
        )
    }

    fun setTall(tall: Boolean) {
        if (isTall == tall) return
        isTall = tall
        updateMetrics()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        viewRootImpl.addSurfaceChangedCallback(surfaceCallback)
        ComposeInitializer.onAttachedToWindow(this)
        updateMetrics()
    }

    override fun onDetachedFromWindow() {
        viewRootImpl.removeSurfaceChangedCallback(surfaceCallback)
        super.onDetachedFromWindow()
        ComposeInitializer.onDetachedFromWindow(this)
    }

    override fun onApplyWindowInsets(insets: WindowInsets): WindowInsets {
        updateMetrics()
        return insets
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        updateMetrics()
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_OUTSIDE) {
            outsideTouches.tryEmit(Unit)
            return true
        }
        return super.dispatchTouchEvent(event)
    }

    private fun updateMetrics() {
        // Insets delivered to this view are relative to our small window. Use the full display
        // so the camera doesn't shift when the window grows or changes sides.
        val displayMetrics = windowManager.currentWindowMetrics
        val bounds = displayMetrics.bounds
        val cutout = displayMetrics.windowInsets.displayCutout
        val left = cutout?.boundingRectLeft?.takeUnless { it.isEmpty }
        val right = cutout?.boundingRectRight?.takeUnless { it.isEmpty }
        val edge =
            when {
                bounds.width() <= bounds.height() || cutout?.boundingRectTop?.isEmpty == false ->
                    LivePillEdge.Top
                left != null -> LivePillEdge.Left
                right != null || display?.rotation == Surface.ROTATION_270 -> LivePillEdge.Right
                else -> LivePillEdge.Left
            }
        val camera =
            cutout?.let {
                val boundsOnEdge =
                    when (edge) {
                        LivePillEdge.Top -> it.boundingRectTop
                        LivePillEdge.Left -> it.boundingRectLeft
                        LivePillEdge.Right -> it.boundingRectRight
                    }
                LivePillCutout.getCameraBounds(it, boundsOnEdge)
            }
        val measured =
            measureLivePill(
                width = bounds.width(),
                height = bounds.height(),
                statusBarHeight = SystemBarUtils.getStatusBarHeight(context),
                density = resources.displayMetrics.density,
                isRtl = layoutDirection == View.LAYOUT_DIRECTION_RTL,
                edge = edge,
                cutout = camera?.toComposeRect(),
                statusBarPaddingTop =
                    resources.getDimensionPixelSize(R.dimen.status_bar_padding_top),
            )
        val restingDepth =
            if (measured.vertical) measured.maxCompactDepth.toFloat() else measured.rowHeight
        val resting = (measured.inset + restingDepth).roundToInt() + capsuleOutset()
        val width = if (measured.vertical && !isTall) resting else bounds.width()
        val height =
            when {
                measured.vertical -> bounds.height()
                isTall -> (measured.expandedInset + dp(MAX_PANEL_HEIGHT_DP.toFloat())).roundToInt()
                else -> maxOf(restingHeight(), resting)
            }.coerceAtMost(bounds.height())
        val gravity = Gravity.TOP or if (edge == LivePillEdge.Right) Gravity.RIGHT else Gravity.LEFT
        val windowLeft = if (edge == LivePillEdge.Right) bounds.width() - width else 0
        metrics =
            measured.copy(
                windowWidth = width,
                cutout = measured.cutout?.translate(-windowLeft.toFloat(), 0f),
            )
        if (params.width != width || params.height != height || params.gravity != gravity) {
            params.width = width
            params.height = height
            params.gravity = gravity
            if (isAttachedToWindow) windowManager.updateViewLayout(this, params)
        }
    }

    private fun restingHeight(): Int = SystemBarUtils.getStatusBarHeight(context) + capsuleOutset()

    private fun capsuleOutset(): Int = dp(6f).roundToInt()

    private fun dp(value: Float): Float = value * resources.displayMetrics.density
}
