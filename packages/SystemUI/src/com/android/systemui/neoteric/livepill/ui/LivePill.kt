/*
 * Copyright (C) 2026 Neoteric OS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.neoteric.livepill.ui

import android.graphics.Rect
import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideIn
import androidx.compose.animation.slideOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.android.compose.theme.LocalAndroidColorScheme
import com.android.internal.graphics.ColorUtils
import com.android.systemui.Flags.notificationShadeBlur
import com.android.systemui.haptics.slider.compose.ui.SliderHapticsViewModel
import com.android.systemui.neoteric.livepill.data.LivePillFootprint
import com.android.systemui.neoteric.livepill.domain.LivePillContent
import com.android.systemui.neoteric.livepill.shared.LivePillActivity
import com.android.systemui.neoteric.livepill.shared.resolveSelection
import com.android.systemui.res.R
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

/** What LivePill needs from the window it lives in, and from the rest of the feature. */
interface LivePillHost {
    val bgDispatcher: CoroutineDispatcher

    /** Emits when the user touches anything but LivePill. */
    val outsideTouches: Flow<Unit>

    fun setTallWindow(isTall: Boolean)

    fun setInteracting(interacting: Boolean)

    fun setTouchBounds(bounds: Rect)

    /** Space to reserve for the resting capsule or the camera connection. */
    fun onFootprintChanged(footprint: LivePillFootprint?)

    /** The exit animation finished and nothing is on screen anymore. */
    fun onGone()

    fun dismissGlance()

    fun holdGlance(held: Boolean)
}

@Composable
fun LivePill(
    content: LivePillContent,
    metrics: LivePillMetrics,
    isBlurSupported: Boolean,
    host: LivePillHost,
    sliderHapticsFactory: SliderHapticsViewModel.Factory,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val motion = remember { LivePillMotion(scope, metrics) }
    SideEffect { motion.metrics = metrics }

    var selectedKey by remember { mutableStateOf<String?>(null) }
    var topKeyWhenSelected by remember { mutableStateOf<String?>(null) }
    var isForward by remember { mutableStateOf(true) }
    // Keeps what was there while the capsule animates out.
    var displayed by remember { mutableStateOf<LivePillActivity?>(null) }

    val activities = content.activities
    val selected = resolveSelection(activities, selectedKey, topKeyWhenSelected)
    // Don't replace what the user is looking at with an announcement.
    val glance = content.glance?.takeUnless { motion.isExpanded && displayed?.key != it.key }
    val presented = glance ?: selected
    if (presented != null && presented != displayed) displayed = presented
    val activity = displayed
    val isGlance = glance != null

    val view = LocalView.current

    LivePillEffects(motion, presented, host)

    if (activity == null) return

    val colors = rememberPanelColors(activity)
    val pillColors = rememberPillColors(activity, colors)

    val currentActivity by rememberUpdatedState(activity)
    // A fresh listener on every composition would invalidate readers of canSwitch each frame.
    val listener =
        remember(activities, activity, isGlance, host, motion, view) {
            object : LivePillGestureListener {
                override val canSwitch = activities.size > 1 && !isGlance

                override fun onTap() {
                    if (!motion.isExpanded) motion.expand()
                }

                override fun onLongPress() {
                    if (!motion.isExpanded) {
                        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                        openApp()
                    }
                }

                override fun onThresholdCrossed() {
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                }

                override fun onExpand(velocity: Float) = motion.expand(velocity)

                override fun onCollapse(velocity: Float) = motion.collapse(velocity)

                override fun onSwitch(forward: Boolean) {
                    val index = activities.indexOfFirst { it.key == activity.key }
                    if (index < 0) return
                    val step = if (forward) 1 else -1
                    isForward = forward
                    topKeyWhenSelected = activities.first().key
                    selectedKey = activities[(index + step).mod(activities.size)].key
                }

                fun openApp() {
                    val launch = activity.open
                    if (launch != null) {
                        launch()
                        motion.collapse()
                    } else if (!motion.isExpanded) {
                        motion.expand()
                    }
                    if (isGlance && launch != null) host.dismissGlance()
                }
            }
        }
    val currentListener by rememberUpdatedState(listener)

    Box(modifier.fillMaxSize().livePillGestures(motion) { currentListener }) {
        // Only exists while needed, and leaves the composition once collapsed.
        val isExpandedNeeded by remember { derivedStateOf { motion.needsTallWindow } }
        Box(
            Modifier.fillMaxSize()
                .livePillSurface(motion, colors, isBlurSupported, isExpandedNeeded)
        ) {
            if (isExpandedNeeded) {
                LivePillBackdropLayer(activity.media?.backdrop, colors.surface, motion)
                LivePillBeamShade(motion)
                val effects = remember { LivePillTouchEffects(motion) }
                if (activity.media != null) effects.Layer()
                ActivitySwitcher(
                    activity,
                    isForward,
                    Modifier.placeInCapsule(motion, metrics.expandedWidth, expanded = true) {
                        val reveal = motion.reveal
                        alpha = reveal * motion.alpha
                        // Comes into focus while growing with the panel.
                        transformOrigin =
                            when (metrics.edge) {
                                LivePillEdge.Top -> TransformOrigin(0.5f, 0f)
                                LivePillEdge.Left -> TransformOrigin(0f, 0.5f)
                                LivePillEdge.Right -> TransformOrigin(1f, 0.5f)
                            }
                        val scale = lerp(0.84f, 1f, reveal)
                        scaleX = scale
                        scaleY = scale
                        val blur = (1f - reveal) * 9.dp.toPx()
                        renderEffect =
                            if (blur > 0.5f && reveal > 0f) {
                                BlurEffect(blur, blur, TileMode.Decal)
                            } else {
                                null
                            }
                    },
                    edge = metrics.edge,
                ) { shown ->
                    val current = if (shown.key == currentActivity.key) currentActivity else shown
                    var measuredHeight by remember { mutableIntStateOf(0) }
                    LaunchedEffect(currentActivity.key, measuredHeight) {
                        if (shown.key == currentActivity.key && measuredHeight > 0) {
                            motion.setExpandedHeight(measuredHeight)
                        }
                    }
                    LivePillExpanded(
                        activity = current,
                        // Keep the seek row in place until the outgoing player has faded away.
                        playback =
                            if (current.media != null) rememberPlayback(current, host.bgDispatcher)
                            else null,
                        position = activities.indexOfFirst { it.key == shown.key },
                        count = if (isGlance) 1 else activities.size,
                        motion = motion,
                        effects = effects,
                        colors =
                            if (shown.key == currentActivity.key) colors
                            else rememberPanelColors(shown),
                        sliderHapticsFactory = sliderHapticsFactory,
                        onOpen =
                            current.open?.let { launch ->
                                {
                                    launch()
                                    motion.collapse()
                                    if (isGlance) host.dismissGlance()
                                }
                            },
                        onAction = { motion.collapse() },
                        modifier = Modifier.onSizeChanged { measuredHeight = it.height },
                        onHeadingCentered = {
                            if (shown.key == currentActivity.key) motion.headingCenter = it
                        },
                    )
                }
            }
            CompactLayer(
                activity,
                isGlance,
                isForward,
                metrics,
                motion,
                pillColors,
                onOpen = activity.open,
                onNext = { listener.onSwitch(forward = true) }.takeIf { listener.canSwitch },
            )
            LivePillEmblems(
                activity,
                motion,
                pillColors,
                colors,
                hasPageDots = !isGlance && activities.size > 1,
            )
        }
    }
}

/** Connects the motion to the content and to the window. */
@Composable
private fun LivePillEffects(
    motion: LivePillMotion,
    presented: LivePillActivity?,
    host: LivePillHost,
) {
    val isPresent = presented != null
    LaunchedEffect(isPresent) {
        if (isPresent) {
            motion.show()
        } else {
            motion.hide()
            snapshotFlow { motion.isGone }.first { it }
            host.onGone()
        }
    }
    LaunchedEffect(Unit) {
        host.outsideTouches.collect { if (motion.isExpanded) motion.collapse() }
    }
    LaunchedEffect(Unit) { snapshotFlow { motion.needsTallWindow }.collect(host::setTallWindow) }
    LaunchedEffect(Unit) { snapshotFlow { motion.isInteracting }.collect(host::setInteracting) }
    LaunchedEffect(Unit) {
        snapshotFlow { motion.isExpanded || motion.isTouched }.collect(host::holdGlance)
    }
    LaunchedEffect(Unit) {
        // A new instance per change; snapshotFlow compares them by value.
        snapshotFlow { Rect().also(motion::touchBounds) }.collect(host::setTouchBounds)
    }
    val iconHeight = dimensionResource(R.dimen.status_bar_icon_container_height)
    val iconHeightPx = with(LocalDensity.current) { iconHeight.toPx() }
    LaunchedEffect(iconHeightPx) {
        snapshotFlow {
                val metrics = motion.metrics
                if (metrics.vertical) return@snapshotFlow null
                val bounds =
                    when {
                        motion.isExpanded -> {
                            val card = metrics.expandedBounds(motion.openHeight)
                            val iconBottom = metrics.statusBarContentCenterY + iconHeightPx / 2f
                            metrics
                                .beam(card, metrics.expandedRadius)
                                ?.boundsThrough(iconBottom)
                                ?.inflate(4f * metrics.density)
                        }
                        metrics.inset < metrics.statusBarHeight -> motion.restingBounds
                        else -> null
                    } ?: return@snapshotFlow null
                LivePillFootprint(bounds.left.toInt(), bounds.right.toInt())
            }
            .collect(host::onFootprintChanged)
    }
}

@Composable
private fun CompactLayer(
    activity: LivePillActivity,
    isGlance: Boolean,
    isForward: Boolean,
    metrics: LivePillMetrics,
    motion: LivePillMotion,
    colors: LivePillColors,
    onOpen: (() -> Unit)?,
    onNext: (() -> Unit)?,
) {
    val rowHeight = with(LocalDensity.current) { metrics.rowHeight.toDp() }
    val expandLabel = stringResource(R.string.live_pill_expand)
    val collapseLabel = stringResource(R.string.live_pill_collapse)
    val openLabel = stringResource(R.string.live_pill_open)
    val nextLabel = stringResource(R.string.live_pill_next)
    val description = listOfNotNull(activity.source, activity.title).distinct().joinToString()

    fun action(label: String, perform: (() -> Unit)?) =
        perform?.let {
            CustomAccessibilityAction(label) {
                it()
                true
            }
        }

    ActivitySwitcher(
        activity,
        isForward,
        Modifier.placeInCapsule(
                motion,
                width = if (metrics.vertical) metrics.maxCompactDepth else metrics.maxTitledWidth,
                expanded = false,
            ) {
                val progress = (motion.expansion * 3.2f).coerceIn(0f, 1f)
                alpha = (1f - progress) * motion.alpha
            }
            .semantics(mergeDescendants = true) {
                contentDescription = description
                if (isGlance) liveRegion = LiveRegionMode.Polite
                onClick(if (motion.isExpanded) collapseLabel else expandLabel) {
                    if (motion.isExpanded) motion.collapse() else motion.expand()
                    true
                }
                customActions = listOfNotNull(action(openLabel, onOpen), action(nextLabel, onNext))
            },
        edge = metrics.edge,
        contentAlignment = Alignment.Center,
    ) { shown ->
        // Keep the compact device icon on the physical left of the camera in every locale.
        val direction =
            if (shown.isCompactStatus && !metrics.vertical) LayoutDirection.Ltr
            else LocalLayoutDirection.current
        CompositionLocalProvider(LocalLayoutDirection provides direction) {
            LivePillCompact(
                activity = if (shown.key == activity.key) activity else shown,
                isGlance = isGlance && shown.key == activity.key,
                metrics = metrics,
                motion = motion,
                colors = colors,
                onMeasured = { if (shown.key == activity.key) motion.setCompactSize(it) },
                modifier = if (metrics.vertical) Modifier else Modifier.height(rowHeight),
            )
        }
    }
}

/** Dissolves one activity into another. Updates of the same activity pass straight through. */
@Composable
private fun ActivitySwitcher(
    activity: LivePillActivity,
    isForward: Boolean,
    modifier: Modifier,
    edge: LivePillEdge = LivePillEdge.Top,
    contentAlignment: Alignment = Alignment.TopCenter,
    content: @Composable (LivePillActivity) -> Unit,
) {
    val flip = edge == LivePillEdge.Top && LocalLayoutDirection.current == LayoutDirection.Rtl
    AnimatedContent(
        targetState = activity,
        contentKey = { it.key },
        contentAlignment = contentAlignment,
        transitionSpec = {
            val direction = if (isForward != flip) 1 else -1
            fun offset(size: IntSize) =
                IntOffset(
                    (edge.along.x * size.width / 5 * direction).toInt(),
                    (edge.along.y * size.height / 5 * direction).toInt(),
                )
            (fadeIn(spring(1f, 380f)) +
                    scaleIn(spring(0.7f, 420f), initialScale = 0.86f) +
                    slideIn(spring(0.8f, 420f)) { offset(it) })
                .togetherWith(
                    fadeOut(spring(1f, 900f)) +
                        scaleOut(spring(1f, 700f), targetScale = 0.9f) +
                        slideOut(spring(1f, 700f)) { -offset(it) }
                )
                // The capsule itself does the resizing.
                .using(SizeTransform(clip = false) { _, _ -> snap() })
        },
        modifier = modifier,
        label = "LivePillActivity",
    ) { shown ->
        content(shown)
    }
}

/**
 * Places the compact capsule or expanded card upright over the animated outline. The expanded
 * content is measured at its final width throughout the transition.
 */
private fun Modifier.placeInCapsule(
    motion: LivePillMotion,
    width: Int,
    expanded: Boolean,
    layer: GraphicsLayerScope.() -> Unit,
) = layout { measurable, constraints ->
    val metrics = motion.metrics
    val maxHeight =
        when {
            expanded -> metrics.maxPanelHeight
            metrics.vertical -> metrics.maxTitledWidth
            else -> Constraints.Infinity
        }
    val placeable =
        measurable.measure(
            Constraints(
                minWidth = if (expanded) width else 0,
                maxWidth = width,
                maxHeight = maxHeight,
            )
        )
    layout(constraints.maxWidth, constraints.maxHeight) {
        placeable.placeWithLayer(0, 0) {
            val midpoint = motion.midpoint + motion.slideOffset
            translationX = midpoint.x - size.width / 2f
            translationY =
                if (expanded) motion.top + motion.slideOffset.y else midpoint.y - size.height / 2f
            layer()
        }
    }
}

/** Colors on the open panel. */
@Composable
private fun rememberPanelColors(activity: LivePillActivity): LivePillColors {
    val scheme = MaterialTheme.colorScheme
    val effects = LocalAndroidColorScheme.current
    val isMedia = activity.media != null
    val isCapture = activity.rank == LivePillActivity.Rank.Capture
    val mediaColors = activity.media?.colorScheme
    val isDark = !notificationShadeBlur() || isSystemInDarkTheme()
    val base =
        colorResource(
            if (isDark) com.android.internal.R.color.system_neutral1_900
            else com.android.internal.R.color.system_neutral1_100
        )
    // Match PlatformTheme's effective dark mode so opaque fallback and error colors stay readable.
    val error =
        if (isDark) scheme.error else colorResource(com.android.internal.R.color.system_error_light)
    val onError =
        if (isDark) scheme.onError
        else colorResource(com.android.internal.R.color.system_on_error_light)
    return remember(
        activity.accent,
        isCapture,
        isMedia,
        mediaColors,
        scheme,
        effects,
        base,
        error,
        onError,
    ) {
        val themed =
            LivePillColors(
                ink = scheme.onSurface,
                quietInk = scheme.onSurfaceVariant,
                accent =
                    if (isCapture) scheme.primary
                    else activity.accent?.readableOn(base, scheme.onSurface) ?: scheme.primary,
                primary = scheme.primary,
                onPrimary = scheme.onPrimary,
                error = error,
                onError = onError,
                wash = effects.surfaceEffect1,
                surface = effects.surfaceEffect0,
                opaqueSurface = base,
            )
        if (!isMedia) return@remember themed
        val scrim = mediaColors?.background ?: scheme.onSurface
        val primary = mediaColors?.primary ?: scheme.primaryFixed
        themed.copy(
            ink = Color.White,
            quietInk = Color.White.copy(alpha = 0.8f),
            accent = primary,
            primary = primary,
            onPrimary = mediaColors?.onPrimary ?: scheme.onPrimaryFixed,
            wash = Color.White.copy(alpha = 0.16f),
            surface = scrim,
            opaqueSurface = scrim,
        )
    }
}

/** Colors on the resting capsule, which is black in any theme. */
@Composable
private fun rememberPillColors(activity: LivePillActivity, panel: LivePillColors): LivePillColors {
    return remember(activity.accent, panel) {
        val accent = activity.accent ?: panel.accent.toArgb()
        panel.copy(
            ink = Color.White,
            quietInk = Color.White.copy(alpha = 0.72f),
            accent = accent.readableOn(Color.Black, Color.White),
            wash = Color.White.copy(alpha = 0.15f),
        )
    }
}

/** This color, moved towards [ink] until it can be told apart from [background]. */
private fun Int.readableOn(background: Color, ink: Color): Color {
    var result = this
    for (step in 1..10) {
        if (ColorUtils.calculateContrast(result, background.toArgb()) >= 3.5) break
        result = ColorUtils.blendARGB(this, ink.toArgb(), step / 10f)
    }
    return Color(result)
}
