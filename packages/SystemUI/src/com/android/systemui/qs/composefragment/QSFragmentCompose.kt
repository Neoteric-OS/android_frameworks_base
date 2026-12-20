/*
 * Copyright (C) 2024 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.android.systemui.qs.composefragment

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Path
import android.graphics.PointF
import android.graphics.Rect
import android.os.Bundle
import android.os.Trace
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.annotation.VisibleForTesting
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.ScrollableDefaults
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement.spacedBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeightIn
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.approachLayout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onLayoutRectChanged
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.round
import androidx.compose.ui.util.fastRoundToInt
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.android.app.tracing.coroutines.launchTraced
import com.android.compose.animation.scene.ContentKey
import com.android.compose.animation.scene.ContentScope
import com.android.compose.animation.scene.ElementKey
import com.android.compose.animation.scene.ElementMatcher
import com.android.compose.animation.scene.MutableSceneTransitionLayoutState
import com.android.compose.animation.scene.SceneKey
import com.android.compose.animation.scene.SceneTransitionLayout
import com.android.compose.animation.scene.SceneTransitionLayoutState
import com.android.compose.animation.scene.content.state.TransitionState
import com.android.compose.animation.scene.rememberMutableSceneTransitionLayoutState
import com.android.compose.animation.scene.transitions
import com.android.compose.gesture.gesturesDisabled
import com.android.compose.modifiers.height
import com.android.compose.modifiers.padding
import com.android.compose.modifiers.thenIf
import com.android.compose.theme.PlatformTheme
import com.android.systemui.Dumpable
import com.android.systemui.Flags
import com.android.systemui.Flags.notificationShadeBlur
import com.android.systemui.brightness.ui.compose.BrightnessSliderContainer
import com.android.systemui.brightness.ui.compose.ContainerColors
import com.android.systemui.compose.modifiers.sysUiResTagContainer
import com.android.systemui.compose.modifiers.sysuiResTag
import com.android.systemui.dagger.qualifiers.Background
import com.android.systemui.dump.DumpManager
import com.android.systemui.initOnBackPressedDispatcherOwner
import com.android.systemui.keyboard.shortcut.ui.composable.InteractionsConfig
import com.android.systemui.keyboard.shortcut.ui.composable.ProvideShortcutHelperIndication
import com.android.systemui.lifecycle.repeatWhenAttached
import com.android.systemui.lifecycle.setSnapshotBinding
import com.android.systemui.log.table.TableLogBuffer
import com.android.systemui.media.controls.ui.view.MediaHost
import com.android.systemui.media.remedia.shared.flag.MediaControlsInComposeFlag
import com.android.systemui.media.remedia.ui.compose.Media
import com.android.systemui.media.remedia.ui.compose.MediaPresentationStyle
import com.android.systemui.plugins.qs.QS
import com.android.systemui.plugins.qs.QSContainerController
import com.android.systemui.qs.composefragment.SceneKeys.QuickQuickSettings
import com.android.systemui.qs.composefragment.SceneKeys.QuickSettings
import com.android.systemui.qs.composefragment.SceneKeys.debugName
import com.android.systemui.qs.composefragment.SceneKeys.toIdleSceneKey
import com.android.systemui.qs.composefragment.ui.GridAnchor
import com.android.systemui.qs.composefragment.ui.NotificationScrimClipParams
import com.android.systemui.qs.composefragment.ui.quickQuickSettingsToQuickSettings
import com.android.systemui.qs.composefragment.ui.toEditMode
import com.android.systemui.qs.composefragment.viewmodel.QSFragmentComposeViewModel
import com.android.systemui.qs.footer.ui.compose.FooterActions
import com.android.systemui.qs.panels.shared.model.QSFragmentComposeClippingTableLog
import com.android.systemui.qs.panels.ui.compose.EditMode
import com.android.systemui.qs.panels.ui.compose.QuickQuickSettings
import com.android.systemui.qs.panels.ui.compose.TileGrid
import com.android.systemui.qs.shared.ui.QuickSettings.Elements
import com.android.systemui.qs.shared.ui.QuickSettings.SHARED_MEDIA_PICKER_THRESHOLD
import com.android.systemui.qs.ui.composable.QuickSettingsShade
import com.android.systemui.qs.ui.composable.QuickSettingsShade.systemGestureExclusionInShade
import com.android.systemui.qs.ui.composable.QuickSettingsTheme
import com.android.systemui.qs.ui.composable.rememberBrightnessSliderSettings
import com.android.systemui.res.R
import com.android.systemui.shade.ShadeDisplayAware
import com.android.systemui.statusbar.policy.ConfigurationController
import com.android.systemui.statusbar.policy.ConfigurationController.ConfigurationListener
import com.android.systemui.util.LifecycleFragment
import com.android.systemui.util.asIndenting
import com.android.systemui.util.kotlin.pairwise
import com.android.systemui.util.printSection
import com.android.systemui.util.println
import java.io.PrintWriter
import java.util.function.Consumer
import javax.inject.Inject
import kotlin.math.abs
import kotlin.math.min
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

@SuppressLint("ValidFragment")
class QSFragmentCompose
@Inject
constructor(
    private val qsFragmentComposeViewModelFactory: QSFragmentComposeViewModel.Factory,
    @QSFragmentComposeClippingTableLog private val qsClippingTableLogBuffer: TableLogBuffer,
    private val dumpManager: DumpManager,
    @Background private val backgroundDispatcher: CoroutineDispatcher,
    @ShadeDisplayAware private val configurationController: ConfigurationController,
) : LifecycleFragment(), QS, Dumpable {

    private val scrollListener = MutableStateFlow<QS.ScrollListener?>(null)
    private val collapsedMediaVisibilityChangedListener =
        MutableStateFlow<(Consumer<Boolean>)?>(null)
    private val heightListener = MutableStateFlow<QS.HeightListener?>(null)
    private val qqsHeightListener = MutableStateFlow<QS.QqsHeightListener?>(null)
    private val qsContainerController = MutableStateFlow<QSContainerController?>(null)

    private lateinit var viewModel: QSFragmentComposeViewModel

    private val qqsVisible = MutableStateFlow(false)
    private val qqsPositionOnRoot = Rect()
    private val composeViewPositionOnScreen = Rect()
    private val scrollState = ScrollState(0)
    private val locationTemp = IntArray(2)
    private var bottomBarPositionInRoot = IntRect(IntOffset(0, 0), 0)
    private var bottomContentPadding by mutableIntStateOf(0)
    private var allowClosedPreLayout by mutableStateOf(false)
    private var preMeasurePending = false
    private val containerView: FrameLayoutTouchPassthrough?
        get() = view as? FrameLayoutTouchPassthrough

    override fun onStart() {
        super.onStart()
        registerDumpable()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        viewModel = qsFragmentComposeViewModelFactory.create(lifecycleScope)

        setListenerCollections()
        lifecycleScope.launch { viewModel.activate() }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        val context = inflater.context
        val composeView =
            ComposeView(context).apply {
                id = R.id.quick_settings_container
                repeatWhenAttached {
                    repeatOnLifecycle(Lifecycle.State.CREATED) {
                        initOnBackPressedDispatcherOwner(this@repeatWhenAttached.lifecycle)
                        setContent {
                            this@QSFragmentCompose.Content(Modifier.sysUiResTagContainer())
                        }
                    }
                }
            }

        val canScrollQs =
            object : CanScrollQs {
                override fun forward(): Boolean {
                    return (scrollState.canScrollForward && viewModel.isQsFullyExpanded) ||
                        isCustomizing
                }

                override fun backward(): Boolean {
                    return (scrollState.canScrollBackward && viewModel.isQsFullyExpanded) ||
                        isCustomizing
                }
            }

        val frame =
            FrameLayoutTouchPassthrough(
                context,
                // Only allow scrolling when we are fully expanded. That way, we don't intercept
                // swipes in lockscreen (when somehow QS is receiving touches).
                canScrollQs,
                viewModel::emitMotionEventForFalsingSwipeNested,
                qsClippingTableLogBuffer,
                backgroundDispatcher,
                isInBottomReservedArea = { x, y ->
                    viewModel.isEditing &&
                        bottomBarPositionInRoot.contains(IntOffset(x.toInt(), y.toInt()))
                },
            )
        frame.addView(
            composeView,
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT,
        )
        return frame
    }

    @Composable
    private fun Content(modifier: Modifier = Modifier) {
        PlatformTheme(isDarkTheme = if (notificationShadeBlur()) isSystemInDarkTheme() else true) {
            ProvideShortcutHelperIndication(interactionsConfig = interactionsConfig()) {
                Box(
                    modifier =
                        modifier
                            .layout { measurable, constraints ->
                                measurable.measure(constraints).run {
                                    layout(width, height) {
                                        if (
                                            viewModel.isQsVisibleAndAnyShadeExpanded ||
                                                allowClosedPreLayout
                                        ) {
                                            place(0, 0)
                                        }
                                    }
                                }
                            }
                            .graphicsLayer {
                                alpha = viewModel.viewAlpha
                                compositingStrategy = CompositingStrategy.ModulateAlpha
                            }
                            .thenIf(!Flags.notificationShadeBlur()) {
                                Modifier.offset {
                                    IntOffset(
                                        x = 0,
                                        y = viewModel.viewTranslationY.fastRoundToInt(),
                                    )
                                }
                            }
                            // Disable touches in the whole composable while the mirror is
                            // showing. While the mirror is showing, an ancestor of the
                            // ComposeView is made alpha 0, but touches are still being captured
                            // by the composables.
                            .thenIf(viewModel.showingMirror) { Modifier.gesturesDisabled() }
                ) {
                    CollapsableQuickSettingsSTL()
                }
            }
        }
    }

    /**
     * STL that contains both QQS (tiles) and QS (brightness, tiles, footer actions), but no Edit
     * mode. It tracks [QSFragmentComposeViewModel.expansionState] to drive the transition between
     * [SceneKeys.QuickQuickSettings] and [SceneKeys.QuickSettings].
     */
    @Composable
    private fun CollapsableQuickSettingsSTL() {
        val nextCookie = remember {
            object {
                var value = 0
            }
        }
        val transitionToCookie = remember { mutableMapOf<TransitionState.Transition, Int>() }
        val sceneState =
            rememberMutableSceneTransitionLayoutState(
                initialScene = remember { viewModel.expansionState.toIdleSceneKey() },
                transitions =
                    transitions {
                        from(QuickQuickSettings, QuickSettings) {
                            quickQuickSettingsToQuickSettings(viewModel::animateTilesExpansion::get)
                        }
                        to(SceneKeys.EditMode) {
                            spec = tween(durationMillis = EDIT_MODE_TIME_MILLIS)
                            toEditMode()
                        }
                    },
                onTransitionStart = { transition ->
                    val cookie = nextCookie.value++
                    transitionToCookie[transition] = cookie
                    Trace.beginAsyncSection(
                        "CollapsableQuickSettingsSTL ${transition.debugName}",
                        cookie,
                    )
                },
                onTransitionEnd = { transition ->
                    Trace.endAsyncSection(
                        "CollapsableQuickSettingsSTL ${transition.debugName}",
                        transitionToCookie.remove(transition) ?: -1,
                    )
                },
            )

        LaunchedEffect(Unit) {
            launch {
                synchronizeQsState(
                    sceneState,
                    viewModel.containerViewModel.editModeViewModel.isEditing,
                    snapshotFlow { viewModel.expansionState.progress },
                )
            }
            // Normally, the Edit mode will stop if the composable leaves, but if the shade
            // is closed, because we are always composed, we don't stop edit mode.
            launch {
                snapshotFlow { viewModel.isQsVisibleAndAnyShadeExpanded }
                    .collect {
                        if (!it) {
                            viewModel.containerViewModel.editModeViewModel.stopEditing()
                        }
                    }
            }
            launch {
                snapshotFlow { viewModel.isQsFullyExpanded }
                    .collect {
                        if (!it && viewModel.isEditing) {
                            viewModel.containerViewModel.editModeViewModel.stopEditing()
                        }
                    }
            }
        }

        val mediaSlotState = remember(viewModel) { MediaOverlaySlotState() }
        val sharedMediaVisible: () -> Boolean =
            remember(viewModel) {
                val state = derivedStateOf {
                    viewModel.isQsVisibleAndAnyShadeExpanded &&
                        !viewModel.isEditing &&
                        (viewModel.qqsMediaVisible ||
                            (viewModel.qsMediaVisible && viewModel.expansionState.progress > 0f))
                }
                val getter: () -> Boolean = { state.value }
                getter
            }
        val sharedMediaExpansion: () -> Float =
            remember(viewModel) { { viewModel.expansionState.progress } }

        val isQsSettledState =
            remember(sceneState) {
                derivedStateOf {
                    val ts = sceneState.transitionState
                    ts is TransitionState.Idle && ts.currentScene == QuickSettings
                }
            }
        val isQsSettledGetter: () -> Boolean =
            remember(isQsSettledState) { { isQsSettledState.value } }

        Box(
            modifier =
                Modifier.fillMaxSize().onPlaced { coords ->
                    if (coords.isAttached) {
                        mediaSlotState.rootCoordinates = coords
                    }
                }
        ) {
            SceneTransitionLayout(
                state = sceneState,
                modifier = Modifier.fillMaxSize(),
                debugName = "QuickSettings",
            ) {
                scene(QuickSettings, alwaysCompose = true) {
                    LaunchedEffect(Unit) { viewModel.onQSOpen() }
                    Element(QuickSettings.rootElementKey, Modifier) {
                        QuickSettingsElement(
                            mediaSlotState = mediaSlotState,
                            isQsSettled = isQsSettledGetter,
                        )
                    }
                }

                scene(QuickQuickSettings, alwaysCompose = true) {
                    LaunchedEffect(Unit) { viewModel.onQQSOpen() }
                    // Cannot pass the element modifier in because the top element has a `testTag`
                    // and this would overwrite it.
                    Element(QuickQuickSettings.rootElementKey, Modifier) {
                        QuickQuickSettingsElement(
                            mediaSlotState = mediaSlotState,
                            isQsSettled = isQsSettledGetter,
                        )
                    }
                }

                scene(SceneKeys.EditMode) {
                    Box(Modifier.fillMaxSize()) {
                        Element(SceneKeys.EditMode.rootElementKey, Modifier) { EditModeElement() }
                        /*
                         * This provides the position of the bottom nav bar wrt to the root. As it's
                         * full screen (and the container view has the same bounds) this can be used to
                         * filter out touches in this bottom bar, and allow the shade to process them
                         * if necessary.
                         */
                        Spacer(
                            Modifier
                                // default debounce 64ms (4+ frames of stability)
                                .onLayoutRectChanged { bottomBarPositionInRoot = it.boundsInRoot }
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .windowInsetsBottomHeight(WindowInsets.systemBars)
                        )
                    }
                }
            }

            if (MediaControlsInComposeFlag.isEnabled) {
                MediaOverlay(
                    viewModel = viewModel,
                    sceneState = sceneState,
                    mediaSlotState = mediaSlotState,
                    sharedMediaVisible = sharedMediaVisible,
                    sharedMediaExpansion = sharedMediaExpansion,
                    isQsSettledState = isQsSettledState,
                    scrollState = scrollState,
                    onMediaCardsChanged = ::preMeasureComposeViewWhileClosed,
                )
            }
            PreMeasureClosedMediaEffect(
                viewModel = viewModel,
                onPreMeasure = ::preMeasureComposeViewWhileClosed,
            )
        }
    }

    @Composable
    private fun MediaOverlay(
        viewModel: QSFragmentComposeViewModel,
        sceneState: SceneTransitionLayoutState,
        mediaSlotState: MediaOverlaySlotState,
        sharedMediaVisible: () -> Boolean,
        sharedMediaExpansion: () -> Float,
        isQsSettledState: State<Boolean>,
        scrollState: ScrollState,
        onMediaCardsChanged: () -> Unit,
    ) {
        val lastIdleInQsMedia =
            remember(viewModel) {
                object {
                    var value = sceneState.currentScene != QuickQuickSettings
                }
            }
        val isInQsMedia by
            remember(viewModel, sceneState) {
                derivedStateOf {
                    !viewModel.qqsMediaVisible ||
                        when (val state = sceneState.transitionState) {
                            is TransitionState.Idle -> {
                                (state.currentScene != QuickQuickSettings).also {
                                    lastIdleInQsMedia.value = it
                                }
                            }
                            is TransitionState.Transition ->
                                if (!viewModel.qqsMediaInRow) {
                                    // In portrait, QQS and QS share the same Default presentation
                                    // style; defer switching dismissible/reveal behavior until idle
                                    // so progress == 0.85 doesn't recompose Media mid-fling.
                                    lastIdleInQsMedia.value
                                } else if (
                                    state.isTransitioning(QuickQuickSettings, QuickSettings)
                                ) {
                                    state.progress > 1f - SHARED_MEDIA_PICKER_THRESHOLD
                                } else if (
                                    state.isTransitioning(QuickSettings, QuickQuickSettings)
                                ) {
                                    state.progress < SHARED_MEDIA_PICKER_THRESHOLD
                                } else {
                                    state.currentScene != QuickQuickSettings
                                }
                        }
                }
            }
        val overlayMediaAlphaState =
            remember(viewModel, sceneState, mediaSlotState) {
                derivedStateOf {
                    if (
                        !viewModel.isQsEnabled ||
                            viewModel.isEditing ||
                            !mediaSlotState.hasPlacement ||
                            (!viewModel.qqsMediaVisible && !viewModel.qsMediaVisible)
                    ) {
                        0f
                    } else {
                        val state = sceneState.transitionState
                        val inEditMode =
                            (state is TransitionState.Idle &&
                                state.currentScene == SceneKeys.EditMode) ||
                                (state is TransitionState.Transition &&
                                    (state.isTransitioning(to = SceneKeys.EditMode) ||
                                        state.isTransitioning(from = SceneKeys.EditMode)))
                        if (inEditMode) {
                            0f
                        } else if (!viewModel.qqsMediaVisible) {
                            ((viewModel.expansionState.progress - 0.5f) / 0.5f).coerceIn(0f, 1f)
                        } else {
                            1f
                        }
                    }
                }
            }
        val shouldPlaceOverlayMediaState =
            remember(overlayMediaAlphaState) {
                derivedStateOf { overlayMediaAlphaState.value > 0f }
            }
        val isOverlayMediaInteractive by
            remember(overlayMediaAlphaState) {
                derivedStateOf { overlayMediaAlphaState.value >= 0.5f }
            }
        val isOverlayMediaScrollable by
            remember(viewModel, overlayMediaAlphaState) {
                derivedStateOf {
                    overlayMediaAlphaState.value >= 0.5f &&
                        viewModel.isQsFullyExpanded &&
                        !viewModel.isEditing
                }
            }
        val shouldClipToQsViewport by
            remember(isQsSettledState, scrollState) {
                derivedStateOf { scrollState.value > 0 || isQsSettledState.value }
            }
        val onClosedCardsChanged: () -> Unit =
            remember(viewModel, onMediaCardsChanged) {
                {
                    if (!viewModel.isQsVisibleAndAnyShadeExpanded) {
                        onMediaCardsChanged()
                    }
                }
            }

        // Single permanent Media instance hosted as a sibling of SceneTransitionLayout so
        // HorizontalPager is never detached/re-attached via movableContentOf (eliminating
        // LookaheadPassDelegate crashes and 9-13ms subcomposition spikes) and never
        // duplicated (eliminating cold-draw bottom-of-QS stutters and preserving ripples).
        // Skip placing the child whenever the overlay is hidden (e.g., EditMode) so it
        // remains composed and measured without intercepting touches or semantics over
        // SceneTransitionLayout.
        val horizontalMarginPx = with(LocalDensity.current) { qsHorizontalMargin().roundToPx() }
        val layoutDirection = LocalLayoutDirection.current
        Layout(
            modifier = Modifier.fillMaxWidth().clipToBounds(),
            content = {
                val useQsMedia = isInQsMedia
                val presentationStyle =
                    if (!useQsMedia && viewModel.qqsMediaInRow) {
                        MediaPresentationStyle.Compressed
                    } else {
                        MediaPresentationStyle.Default
                    }
                Box(
                    modifier =
                        Modifier.layout { measurable, constraints ->
                                val slotW = mediaSlotState.width
                                val targetWidth =
                                    if (slotW > 0) {
                                        min(slotW, constraints.maxWidth)
                                    } else {
                                        (constraints.maxWidth - 2 * horizontalMarginPx)
                                            .coerceAtLeast(0)
                                    }
                                val placeable =
                                    measurable.measure(
                                        constraints.copy(
                                            minWidth = targetWidth,
                                            maxWidth = targetWidth,
                                            minHeight = 0,
                                            maxHeight = Int.MAX_VALUE,
                                        )
                                    )
                                layout(placeable.width, placeable.height) {
                                    placeable.place(0, 0)
                                }
                            }
                            .thenIf(presentationStyle == MediaPresentationStyle.Compressed) {
                                Modifier.height {
                                    lerp(
                                            Media.COMPRESSED_HEIGHT,
                                            Media.DEFAULT_HEIGHT,
                                            sharedMediaExpansion(),
                                        )
                                        .roundToPx()
                                }
                            }
                            .onSizeChanged {
                                if (
                                    it.height > 0 &&
                                        presentationStyle == MediaPresentationStyle.Default
                                ) {
                                    mediaSlotState.measuredHeightPx = it.height
                                }
                            }
                            .graphicsLayer {
                                val alphaVal = overlayMediaAlphaState.value
                                alpha = alphaVal
                                compositingStrategy = CompositingStrategy.ModulateAlpha
                                val settled = isQsSettledState.value
                                translationX =
                                    if (settled) {
                                        mediaSlotState.x.fastRoundToInt().toFloat()
                                    } else {
                                        mediaSlotState.x
                                    }
                                val rawY =
                                    if (mediaSlotState.inQs) {
                                        mediaSlotState.baseY -
                                            scrollState.value +
                                            viewModel.qsScrollTranslationY
                                    } else {
                                        mediaSlotState.baseY
                                    }
                                translationY =
                                    if (settled) {
                                        rawY.fastRoundToInt().toFloat()
                                    } else {
                                        rawY
                                    }
                            }
                            .thenIf(!isOverlayMediaInteractive) { Modifier.gesturesDisabled() }
                            .scrollable(
                                state = scrollState,
                                orientation = Orientation.Vertical,
                                enabled = isOverlayMediaScrollable,
                                reverseDirection =
                                    ScrollableDefaults.reverseDirection(
                                        layoutDirection,
                                        Orientation.Vertical,
                                        reverseScrolling = false,
                                    ),
                            )
                ) {
                    Media(
                        viewModelFactory = viewModel.mediaViewModelFactory,
                        presentationStyle = presentationStyle,
                        behavior =
                            if (useQsMedia) {
                                viewModel.qsMediaUiBehavior
                            } else {
                                viewModel.qqsMediaUiBehavior
                            },
                        onDismissed = viewModel::onMediaSwipeToDismiss,
                        modifier = Modifier,
                        visible = sharedMediaVisible,
                        location = if (useQsMedia) Media.Location.QS else Media.Location.SHADE,
                        expansion = sharedMediaExpansion,
                        onCardsChanged = onClosedCardsChanged,
                    )
                }
            },
        ) { measurables, constraints ->
            val shouldPlace = shouldPlaceOverlayMediaState.value || allowClosedPreLayout
            val viewportHeight =
                if (!shouldPlace) {
                    0
                } else if (
                    shouldClipToQsViewport &&
                        mediaSlotState.qsViewportBottomPx > 0
                ) {
                    min(
                        mediaSlotState.qsViewportBottomPx,
                        constraints.maxHeight,
                    )
                } else {
                    constraints.maxHeight
                }
            val placeable =
                measurables
                    .firstOrNull()
                    ?.measure(
                        constraints.copy(minWidth = 0, minHeight = 0, maxHeight = Int.MAX_VALUE)
                    )
            layout(if (shouldPlace) constraints.maxWidth else 0, viewportHeight) {
                if (shouldPlace) {
                    placeable?.place(0, 0)
                }
            }
        }
    }

    private fun preMeasureComposeViewWhileClosed() {
        if (preMeasurePending) return
        val composeView = containerView?.getChildAt(0) as? ComposeView ?: return
        preMeasurePending = true
        composeView.post {
            preMeasurePending = false
            if (
                !::viewModel.isInitialized ||
                    viewModel.isQsVisibleAndAnyShadeExpanded ||
                    !composeView.isAttachedToWindow ||
                    composeView.width <= 0 ||
                    composeView.height <= 0
            ) {
                return@post
            }
            val widthSpec =
                View.MeasureSpec.makeMeasureSpec(composeView.width, View.MeasureSpec.EXACTLY)
            val heightSpec =
                View.MeasureSpec.makeMeasureSpec(composeView.height, View.MeasureSpec.EXACTLY)
            allowClosedPreLayout = true
            Snapshot.sendApplyNotifications()
            try {
                composeView.measure(widthSpec, heightSpec)
                composeView.layout(
                    composeView.left,
                    composeView.top,
                    composeView.right,
                    composeView.bottom,
                )
                // If mediaSlotState.measuredHeightPx or width updated during the first pass,
                // run one more measure+layout so QuickQuickSettingsElement, viewModel.qqsHeight,
                // and HorizontalCenteredHeroCarousel keylines/maskRects settle completely before
                // the next pull-down or QQS->QS expansion.
                if (composeView.isLayoutRequested) {
                    composeView.measure(widthSpec, heightSpec)
                    composeView.layout(
                        composeView.left,
                        composeView.top,
                        composeView.right,
                        composeView.bottom,
                    )
                }
            } finally {
                allowClosedPreLayout = false
            }
        }
    }

    override fun setPanelView(notificationPanelView: QS.HeightListener?) {
        heightListener.value = notificationPanelView
    }

    override fun setQqsHeightListener(listener: QS.QqsHeightListener?) {
        qqsHeightListener.value = listener
    }

    override fun hideImmediately() {
        //        view?.animate()?.cancel()
        //        view?.y = -qsMinExpansionHeight.toFloat()
    }

    override fun getQsMinExpansionHeight(): Int {
        return if (viewModel.isInSplitShade) {
            getQsMinExpansionHeightForSplitShade()
        } else {
            viewModel.qqsHeight
        }
    }

    /**
     * Returns the min expansion height for split shade.
     *
     * On split shade, QS is always expanded and goes from the top of the screen to the bottom of
     * the QS container.
     */
    private fun getQsMinExpansionHeightForSplitShade(): Int {
        view?.getLocationOnScreen(locationTemp)
        val top = locationTemp.get(1)
        // We want to get the original top position, so we subtract any translation currently set.
        val originalTop = (top - (view?.translationY ?: 0f)).toInt()
        // On split shade the QS view doesn't start at the top of the screen, so we need to add the
        // top margin.
        return originalTop + (view?.height ?: 0)
    }

    override fun getDesiredHeight(): Int {
        /*
         * Looking at the code, it seems that
         * * If customizing, then the height is that of the view post-layout, which is set by
         *   QSContainerImpl.calculateContainerHeight, which is the height the customizer takes
         * * If not customizing, it's the measured height. So we may want to surface that.
         */
        return view?.height ?: 0
    }

    override fun setHeightOverride(desiredHeight: Int) {
        viewModel.heightOverride = desiredHeight
    }

    override fun setHeaderClickable(qsExpansionEnabled: Boolean) {
        // Empty method
    }

    override fun isCustomizing(): Boolean {
        return viewModel.isEditing
    }

    override fun closeCustomizer() {
        viewModel.containerViewModel.editModeViewModel.stopEditing()
    }

    override fun setOverscrolling(overscrolling: Boolean) {
        viewModel.isStackScrollerOverscrolling = overscrolling
    }

    override fun setPanelExpanded(panelExpanded: Boolean) {
        viewModel.isPanelExpanded = panelExpanded
    }

    override fun setExpanded(qsExpanded: Boolean) {
        viewModel.isQsExpanded = qsExpanded
    }

    override fun setListening(listening: Boolean) {
        // Not needed, views start listening and collection when composed
    }

    override fun setQsVisible(qsVisible: Boolean) {
        containerView?.qsVisible = qsVisible
        viewModel.isQsVisible = qsVisible
    }

    override fun isShowingDetail(): Boolean {
        return isCustomizing
    }

    override fun closeDetail() {
        closeCustomizer()
    }

    override fun animateHeaderSlidingOut() {
        // TODO(b/353254353)
    }

    override fun setQsExpansion(
        qsExpansionFraction: Float,
        panelExpansionFraction: Float,
        headerTranslation: Float,
        squishinessFraction: Float,
    ) {
        viewModel.setQsExpansionValue(qsExpansionFraction)
        viewModel.panelExpansionFraction = panelExpansionFraction
        viewModel.squishinessFraction = squishinessFraction
        viewModel.proposedTranslation = headerTranslation
    }

    override fun setContainerController(controller: QSContainerController?) {
        qsContainerController.value = controller
    }

    override fun setCollapseExpandAction(action: Runnable?) {
        viewModel.collapseExpandAccessibilityAction = action
    }

    override fun setShouldUpdateSquishinessOnMedia(shouldUpdate: Boolean) {
        viewModel.shouldUpdateSquishinessOnMedia = shouldUpdate
    }

    override fun setInSplitShade(isInSplitShade: Boolean) {
        viewModel.isInSplitShade = isInSplitShade
    }

    override fun setTransitionToFullShadeProgress(
        isTransitioningToFullShade: Boolean,
        qsTransitionFraction: Float,
        qsSquishinessFraction: Float,
    ) {
        viewModel.isTransitioningToFullShade = isTransitioningToFullShade
        viewModel.lockscreenToShadeProgress = qsTransitionFraction
        if (isTransitioningToFullShade) {
            viewModel.squishinessFraction = qsSquishinessFraction
        }
    }

    override fun setFancyClipping(
        leftInset: Int,
        top: Int,
        rightInset: Int,
        bottom: Int,
        cornerRadius: Int,
        visible: Boolean,
        fullWidth: Boolean,
    ) {
        containerView?.clipData =
            visible to
                NotificationScrimClipParams(
                    top,
                    bottom,
                    if (fullWidth) 0 else leftInset,
                    if (fullWidth) 0 else rightInset,
                    cornerRadius,
                )
    }

    override fun isFullyCollapsed(): Boolean {
        return viewModel.isQsFullyCollapsed
    }

    override fun setCollapsedMediaVisibilityChangedListener(listener: Consumer<Boolean>?) {
        collapsedMediaVisibilityChangedListener.value = listener
    }

    override fun setScrollListener(scrollListener: QS.ScrollListener?) {
        this.scrollListener.value = scrollListener
    }

    override fun setOverScrollAmount(overScrollAmount: Int) {
        viewModel.overScrollAmount = overScrollAmount
    }

    override fun setIsNotificationPanelFullWidth(isFullWidth: Boolean) {
        viewModel.isSmallScreen = isFullWidth
    }

    override fun getHeaderHeight(): Int {
        return if (::viewModel.isInitialized && viewModel.qqsHeight > 1) {
            viewModel.qqsHeight
        } else {
            super.getHeaderHeight()
        }
    }

    override fun getHeaderTop(): Int {
        return qqsPositionOnRoot.top
    }

    override fun getHeaderBottom(): Int {
        return qqsPositionOnRoot.bottom
    }

    override fun getHeaderLeft(): Int {
        return qqsPositionOnRoot.left
    }

    override fun getHeaderBoundsOnScreen(outBounds: Rect) {
        outBounds.set(qqsPositionOnRoot)
        view?.getBoundsOnScreen(composeViewPositionOnScreen)
            ?: run { composeViewPositionOnScreen.setEmpty() }
        outBounds.offset(composeViewPositionOnScreen.left, composeViewPositionOnScreen.top)
    }

    override fun isHeaderShown(): Boolean {
        return qqsVisible.value &&
            ::viewModel.isInitialized &&
            viewModel.isQsVisibleAndAnyShadeExpanded &&
            !viewModel.isQsFullyExpanded &&
            view?.isShown == true
    }

    override fun setQSContentPaddingBottom(padding: Int) {
        bottomContentPadding = padding
    }

    private val configurationListener =
        object : ConfigurationListener {
            override fun onConfigChanged(newConfig: Configuration) {
                view?.dispatchConfigurationChanged(newConfig)
            }
        }

    private fun setListenerCollections() {
        lifecycleScope.launch {
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                var lastScrollY = -1
                var lastQqsHeight = -1
                var lastQqsMediaVisible: Boolean? = null
                this@QSFragmentCompose.view?.setSnapshotBinding {
                    val currentScrollY = scrollState.value
                    if (lastScrollY != currentScrollY) {
                        lastScrollY = currentScrollY
                        scrollListener.value?.onQsPanelScrollChanged(currentScrollY)
                    }
                    if (lastQqsMediaVisible != viewModel.qqsMediaVisible) {
                        lastQqsMediaVisible = viewModel.qqsMediaVisible
                        collapsedMediaVisibilityChangedListener.value?.accept(
                            viewModel.qqsMediaVisible
                        )
                    }
                    if (lastQqsHeight != viewModel.qqsHeight) {
                        lastQqsHeight = viewModel.qqsHeight
                        qqsHeightListener.value?.onQqsHeightChanged()
                    }
                }
                launch {
                    setListenerJob(
                        heightListener,
                        viewModel.containerViewModel.editModeViewModel.isEditing,
                    ) {
                        onQsHeightChanged()
                    }
                }
                launch {
                    setListenerJob(
                        qsContainerController,
                        viewModel.containerViewModel.editModeViewModel.isEditing,
                    ) {
                        setCustomizerShowing(it, EDIT_MODE_TIME_MILLIS.toLong())
                    }
                }
                launch {
                    try {
                        configurationController.addCallback(configurationListener)
                        awaitCancellation()
                    } finally {
                        configurationController.removeCallback(configurationListener)
                    }
                }
            }
        }
    }

    @Composable
    private fun ContentScope.QuickQuickSettingsElement(
        mediaSlotState: MediaOverlaySlotState,
        isQsSettled: () -> Boolean,
        modifier: Modifier = Modifier,
    ) {
        val qqsPadding = viewModel.qqsHeaderHeight
        val bottomPadding = viewModel.qqsBottomPadding
        DisposableEffect(Unit) {
            qqsVisible.value = true

            onDispose { qqsVisible.value = false }
        }
        val squishinessState =
            viewModel.quickQuickSettingsViewModel.squishinessViewModel.squishiness
                .collectAsStateWithLifecycle()

        Column(modifier = modifier.sysuiResTag(ResIdTags.quickQsPanel)) {
            Box(
                modifier =
                    Modifier.fillMaxWidth()
                        .onPlaced { coordinates ->
                            val (leftFromRoot, topFromRoot) = coordinates.positionInRoot().round()
                            qqsPositionOnRoot.set(
                                leftFromRoot,
                                topFromRoot,
                                leftFromRoot + coordinates.size.width,
                                topFromRoot + coordinates.size.height,
                            )
                            if (squishinessState.value == 1f) {
                                viewModel.qqsHeight = coordinates.size.height
                            }
                        }
                        .onSizeChanged { size ->
                            if (squishinessState.value == 1f && size.height > 0) {
                                viewModel.qqsHeight = size.height
                            }
                        }
                        // Use an approach layout to determien the height without squishiness, as
                        // that's the value that NPVC and QuickSettingsController care about
                        // (measured height).
                        .approachLayout(
                            isMeasurementApproachInProgress = { squishinessState.value < 1f }
                        ) {
                            measurable,
                            constraints ->
                            viewModel.qqsHeight = lookaheadSize.height
                            val placeable = measurable.measure(constraints)
                            layout(placeable.width, placeable.height) { placeable.place(0, 0) }
                        }
                        .padding(top = { qqsPadding }, bottom = { bottomPadding })
            ) {
                // When always compose is false, this will always be true, and we'll be
                // listening whenever this is composed. When always compose is true, we
                // listen if we are visible and not fully expanded
                val isListening: () -> Boolean =
                    remember(viewModel) {
                        val state = derivedStateOf {
                            viewModel.isQsVisibleAndAnyShadeExpanded &&
                                viewModel.expansionState.progress < 1f &&
                                !viewModel.isEditing
                        }
                        val getter: () -> Boolean = { state.value }
                        getter
                    }
                val Tiles =
                    @Composable {
                        QuickQuickSettings(
                            viewModel = viewModel.quickQuickSettingsViewModel,
                            listening = isListening,
                        )
                    }
                val Media =
                    @Composable {
                        if (viewModel.qqsMediaVisible) {
                            MediaObject(
                                // In order to have stable constraints passed to the AndroidView
                                // during expansion (available height changing due to squishiness),
                                // We always allow the media here to be as tall as it wants.
                                // (b/383085298)
                                modifier = Modifier.requiredHeightIn(max = Dp.Infinity),
                                mediaHost = viewModel.qqsMediaHost,
                                mediaPresentationStyle =
                                    if (viewModel.qqsMediaInRow) {
                                        MediaPresentationStyle.Compressed
                                    } else {
                                        MediaPresentationStyle.Default
                                    },
                                expansion = { viewModel.expansionState.progress },
                                mediaSlotState = mediaSlotState,
                                inQs = false,
                                isQsSettled = isQsSettled,
                                isQsScrolling = { scrollState.isScrollInProgress },
                                scrollY = { 0f },
                                scrollTranslationY = { 0f },
                            )
                        }
                    }

                val BrightnessSlider: @Composable () -> Unit = {
                    Element(Elements.BrightnessSlider, modifier = modifier) {
                        BrightnessSlider(viewModel, layoutState)
                    }
                }
                if (viewModel.isQsEnabled) {
                    Box(
                        modifier =
                            Modifier.collapseExpandSemanticAction(
                                    stringResource(
                                        id = R.string.accessibility_quick_settings_expand
                                    )
                                )
                                .padding(horizontal = qsHorizontalMargin())
                    ) {
                        QuickQuickSettingsLayout(
                            brightness = BrightnessSlider,
                            tiles = Tiles,
                            media = Media,
                            mediaInRow = viewModel.qqsMediaInRow,
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.weight(1f))
        }
    }

    @Composable
    private fun ContentScope.QuickSettingsElement(
        mediaSlotState: MediaOverlaySlotState,
        isQsSettled: () -> Boolean,
        modifier: Modifier = Modifier,
    ) {
        val qqsPadding = viewModel.qqsHeaderHeight
        val qsExtraPadding = dimensionResource(R.dimen.qs_panel_padding_top)
        Column(
            modifier =
                modifier.collapseExpandSemanticAction(
                    stringResource(id = R.string.accessibility_quick_settings_collapse)
                )
        ) {
            if (viewModel.isQsEnabled) {
                Element(
                    Elements.QuickSettingsContent,
                    modifier =
                        Modifier.weight(1f).onPlaced { coords ->
                            if (
                                coords.isAttached &&
                                    (isQsSettled() || mediaSlotState.qsViewportBottomPx == 0)
                            ) {
                                val pos = mediaSlotState.localPosition(coords)
                                val newBottom = (pos.y + coords.size.height).fastRoundToInt()
                                if (mediaSlotState.qsViewportBottomPx != newBottom) {
                                    mediaSlotState.qsViewportBottomPx = newBottom
                                }
                            }
                        },
                ) {
                    // scrollState never changes
                    LaunchedEffect(Unit) {
                        snapshotFlow { viewModel.isQsFullyCollapsed }
                            .collect { collapsed ->
                                if (collapsed) {
                                    scrollState.scrollTo(0)
                                }
                            }
                    }

                    Column(
                        modifier =
                            Modifier.fillMaxSize()
                                .thenIf(!MediaControlsInComposeFlag.isEnabled) {
                                    Modifier.onPlaced { coordinates ->
                                        val positionOnScreen = coordinates.positionOnScreen()
                                        val left = positionOnScreen.x
                                        val right = left + coordinates.size.width
                                        val top = positionOnScreen.y
                                        val bottom = top + coordinates.size.height
                                        viewModel.applyNewQsScrollerBounds(
                                            left = left,
                                            top = top,
                                            right = right,
                                            bottom = bottom,
                                        )
                                    }
                                }
                                .offset {
                                    IntOffset(
                                        x = 0,
                                        y = viewModel.qsScrollTranslationY.fastRoundToInt(),
                                    )
                                }
                                .onSizeChanged { viewModel.qsScrollHeight = it.height }
                                .verticalScroll(scrollState)
                                .padding(bottom = 8.dp)
                                .sysuiResTag(ResIdTags.qsScroll)
                    ) {
                        val containerViewModel = viewModel.containerViewModel
                        Spacer(
                            modifier = Modifier.height { qqsPadding + qsExtraPadding.roundToPx() }
                        )
                        val BrightnessSlider: @Composable () -> Unit = {
                            Element(Elements.BrightnessSlider, modifier = modifier) {
                                BrightnessSlider(
                                    viewModel = viewModel,
                                    layoutState = layoutState,
                                    isScrolling = { scrollState.isScrollInProgress },
                                )
                            }
                        }
                        // When always compose is false, this will always be true, and
                        // we'll be listening whenever this is composed. When always
                        // compose is true, we look a the second condition and we'll
                        // listen if QS is visible AND we are not fully collapsed.
                        val isListening: () -> Boolean =
                            remember(viewModel) {
                                val state = derivedStateOf {
                                    viewModel.isQsVisibleAndAnyShadeExpanded &&
                                        viewModel.expansionState.progress >
                                            QSFragmentComposeViewModel.QS_LISTENING_THRESHOLD &&
                                        !viewModel.isEditing &&
                                        !viewModel.isStackScrollerOverscrolling
                                }
                                val getter: () -> Boolean = { state.value }
                                getter
                            }
                        val TileGrid =
                            @Composable {
                                Box {
                                    GridAnchor()

                                    TileGrid(
                                        viewModel = containerViewModel.tileGridViewModel,
                                        modifier = Modifier.fillMaxWidth(),
                                        listening = isListening,
                                    )
                                }
                            }
                        val Media =
                            @Composable {
                                if (viewModel.qsMediaVisible) {
                                    MediaObject(
                                        mediaHost = viewModel.qsMediaHost,
                                        mediaPresentationStyle = MediaPresentationStyle.Default,
                                        expansion = { viewModel.expansionState.progress },
                                        mediaSlotState = mediaSlotState,
                                        inQs = true,
                                        isQsSettled = isQsSettled,
                                        isQsScrolling = { scrollState.isScrollInProgress },
                                        scrollY = { scrollState.value.toFloat() },
                                        scrollTranslationY = { viewModel.qsScrollTranslationY },
                                    )
                                }
                            }
                        Box(
                            modifier =
                                Modifier.fillMaxWidth()
                                    .sysuiResTag(ResIdTags.quickSettingsPanel)
                                    .padding(
                                        top = QuickSettingsShade.Dimensions.VerticalPadding,
                                        start = qsHorizontalMargin(),
                                        end = qsHorizontalMargin(),
                                    )
                        ) {
                            QuickSettingsLayout(
                                brightness =
                                    if (viewModel.isBrightnessSliderVisible) {
                                        BrightnessSlider
                                    } else {
                                        {}
                                    },
                                tiles = TileGrid,
                                media = Media,
                                mediaInRow = viewModel.qsMediaInRow,
                            )
                        }
                    }
                }
                QuickSettingsTheme {
                    Element(
                        Elements.FooterActions,
                        Modifier.sysuiResTag(ResIdTags.qsFooterActions),
                    ) {
                        FooterActions(viewModel = viewModel.footerActionsViewModel)
                    }
                }
            }
            Spacer(Modifier.height { bottomContentPadding }.fillMaxWidth())
        }
    }

    @Composable
    private fun BrightnessSlider(
        viewModel: QSFragmentComposeViewModel,
        layoutState: SceneTransitionLayoutState,
        isScrolling: () -> Boolean = { false },
    ) {
        Box {
            AlwaysDarkMode {
                val defaultContainerColor = ContainerColors.defaultContainerColor
                val containerColors =
                    remember(defaultContainerColor) {
                        ContainerColors(Color.Transparent, defaultContainerColor)
                    }
                BrightnessSliderContainer(
                    viewModel = viewModel.containerViewModel.brightnessSliderViewModel,
                    containerColors = containerColors,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            BrightnessSliderGestureExclusion(
                viewModel = viewModel,
                layoutState = layoutState,
                isScrolling = isScrolling,
                modifier = Modifier.matchParentSize(),
            )
        }
    }

    @Composable
    private fun BrightnessSliderGestureExclusion(
        viewModel: QSFragmentComposeViewModel,
        layoutState: SceneTransitionLayoutState,
        isScrolling: () -> Boolean,
        modifier: Modifier = Modifier,
    ) {
        val currentIsScrolling by rememberUpdatedState(isScrolling)
        val exclusionEnabled by
            remember(layoutState, viewModel) {
                derivedStateOf {
                    /*
                     * While we are transitioning into QS (either from QQS
                     * or from gone) or scrolling QS, the global position of
                     * the brightness slider changes on every frame. This causes
                     * the modifier to send a new gesture exclusion rectangle
                     * via IPC on every frame. Only apply it when settled.
                     */
                    layoutState.transitionState is TransitionState.Idle &&
                        viewModel.isNotTransitioning &&
                        !currentIsScrolling()
                }
            }
        if (exclusionEnabled) {
            Spacer(modifier.systemGestureExclusionInShade(enabled = { true }))
        }
    }

    @Composable
    private fun EditModeElement(modifier: Modifier = Modifier) {
        // No need for top padding, the Scaffold inside takes care of the correct insets
        val horizontalPadding = QuickSettingsShade.Dimensions.HorizontalPadding
        EditMode(
            viewModel = viewModel.containerViewModel.editModeViewModel,
            modifier =
                modifier
                    .fillMaxWidth()
                    .padding(horizontal = { horizontalPadding.roundToPx() })
                    .padding(top = { viewModel.qqsHeaderHeight }),
        )
    }

    private fun Modifier.collapseExpandSemanticAction(label: String): Modifier {
        return viewModel.collapseExpandAccessibilityAction?.let {
            semantics {
                customActions =
                    listOf(
                        CustomAccessibilityAction(label) {
                            it.run()
                            true
                        }
                    )
            }
        } ?: this
    }

    private fun registerDumpable() {
        val instanceId = instanceProvider.getNextId()
        // Add an instanceId because the system may have more than 1 of these when re-inflating and
        // DumpManager doesn't like repeated identifiers. Also, put it first because DumpHandler
        // matches by end.
        val stringId = "$instanceId-QSFragmentCompose"
        lifecycleScope.launch {
            lifecycle.repeatOnLifecycle(Lifecycle.State.CREATED) {
                try {
                    dumpManager.registerNormalDumpable(stringId, this@QSFragmentCompose)
                    awaitCancellation()
                } finally {
                    dumpManager.unregisterDumpable(stringId)
                }
            }
        }
    }

    private val clipData
        get() = containerView?.clipData

    override fun dump(pw: PrintWriter, args: Array<out String>) {
        pw.asIndenting().run {
            printSection("NotificationScrimClippingParams") {
                println("isEnabled", clipData?.first)
                println("params", clipData?.second)
            }
            printSection("QQS positioning") {
                println("qqsHeight", "${headerHeight}px")
                println("qqsTop", "${headerTop}px")
                println("qqsBottom", "${headerBottom}px")
                println("qqsLeft", "${headerLeft}px")
                println("qqsPositionOnRoot", qqsPositionOnRoot)
                val rect = Rect()
                getHeaderBoundsOnScreen(rect)
                println("qqsPositionOnScreen", rect)
            }
            println("QQS visible", qqsVisible.value)
            println("bottom QS padding", bottomContentPadding)
            if (::viewModel.isInitialized) {
                printSection("View Model") { viewModel.dump(this@run, args) }
            }
        }
    }
}

private suspend inline fun <Listener : Any, Data> setListenerJob(
    listenerFlow: MutableStateFlow<Listener?>,
    dataFlow: Flow<Data>,
    crossinline onCollect: suspend Listener.(Data) -> Unit,
) {
    coroutineScope {
        try {
            listenerFlow.collectLatest { listenerOrNull ->
                listenerOrNull?.let { currentListener ->
                    launch {
                        // Called when editing mode changes
                        dataFlow.collect { currentListener.onCollect(it) }
                    }
                }
            }
            awaitCancellation()
        } finally {
            listenerFlow.value = null
        }
    }
}

private val instanceProvider =
    object {
        private var currentId = 0

        fun getNextId(): Int {
            return currentId++
        }
    }

object SceneKeys {
    val QuickQuickSettings = SceneKey("QuickQuickSettingsScene")
    val QuickSettings = SceneKey("QuickSettingsScene")
    val EditMode = SceneKey("EditModeScene")

    val TransitionState.Transition.debugName: String
        get() = "[from=${fromContent.debugName}, to=${toContent.debugName}]"

    fun QSFragmentComposeViewModel.QSExpansionState.toIdleSceneKey(): SceneKey {
        return when {
            progress < 0.5f -> QuickQuickSettings
            else -> QuickSettings
        }
    }

    val QqsTileElementMatcher =
        object : ElementMatcher {
            override fun matches(key: ElementKey, content: ContentKey): Boolean {
                return content == SceneKeys.QuickQuickSettings &&
                    Elements.TileElementMatcher.matches(key, content)
            }
        }
}

private suspend fun synchronizeQsState(
    state: MutableSceneTransitionLayoutState,
    editMode: Flow<Boolean>,
    expansion: Flow<Float>,
) {
    coroutineScope {
        val animationScope = this

        var currentTransition: ExpansionTransition? = null

        fun snapTo(scene: SceneKey) {
            if (currentTransition != null || state.currentScene != scene) {
                state.snapTo(scene)
            }
            currentTransition = null
        }

        editMode.collectLatest { isEditing ->
            if (isEditing && state.currentScene != SceneKeys.EditMode) {
                state.setTargetScene(SceneKeys.EditMode, animationScope)?.second?.join()
            } else if (!isEditing && state.currentScene == SceneKeys.EditMode) {
                state.setTargetScene(SceneKeys.QuickSettings, animationScope)?.second?.join()
            }
            if (!isEditing) {
                expansion.collect { progress ->
                    when (progress) {
                        0f -> snapTo(QuickQuickSettings)
                        1f -> snapTo(QuickSettings)
                        else -> {
                            val transition = currentTransition
                            if (transition != null) {
                                transition.progress = progress
                            } else {
                                val newTransition =
                                    ExpansionTransition(progress).also { currentTransition = it }
                                state.startTransitionImmediately(
                                    animationScope = animationScope,
                                    transition = newTransition,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private class ExpansionTransition(currentProgress: Float) :
    TransitionState.Transition.ChangeScene(
        fromScene = QuickQuickSettings,
        toScene = QuickSettings,
    ) {
    override val currentScene: SceneKey
        get() {
            // This should return the logical scene. If the QS STLState is only driven by
            // synchronizeQSState() then it probably does not matter which one we return, this is
            // only used to compute the current user actions of a STL.
            return QuickQuickSettings
        }

    override var progress: Float by mutableFloatStateOf(currentProgress)

    override val progressVelocity: Float
        get() = 0f

    override val isInitiatedByUserInput: Boolean
        get() = true

    override val isUserInputOngoing: Boolean
        get() = true

    private val finishCompletable = CompletableDeferred<Unit>()

    override suspend fun run() {
        // This transition runs until it is interrupted by another one.
        finishCompletable.await()
    }

    override fun freezeAndAnimateToCurrentState() {
        finishCompletable.complete(Unit)
    }
}

private const val EDIT_MODE_TIME_MILLIS = 500

/**
 * Performs different touch handling based on the state of the ComposeView:
 * * Ignore touches below the value returned by [clipData.second.top], when clipping is enabled, as
 *   per [clipData.first].
 * * Intercept touches that would overscroll QS forward and instead allow them to be used to close
 *   the shade.
 * * Ignore touches in [isInBottomReservedArea] (bottom area when editing). This allows the shade to
 *   close on bottom swipes when editing when using gesture nav.
 */
private class FrameLayoutTouchPassthrough(
    context: Context,
    private val canScrollQs: CanScrollQs,
    private val emitMotionEventForFalsing: () -> Unit,
    private val logBuffer: TableLogBuffer,
    private val backgroundDispatcher: CoroutineDispatcher,
    private val isInBottomReservedArea: (Float, Float) -> Boolean,
) : FrameLayout(context) {

    private val lastConfig = Configuration(context.resources.configuration)

    init {
        repeatWhenAttached {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launchTraced("FrameLayoutTouchPassthrough.logs", backgroundDispatcher) {
                    _clipData
                        .pairwise(initialValue = false to NotificationScrimClipParams())
                        .collect { (prev, new) ->
                            logBuffer.logDiffs(
                                columnPrefix = PREFIX_PARAMS,
                                prevVal = prev.second,
                                newVal = new.second,
                            )
                            if (prev.first != new.first) {
                                logBuffer.logChange(
                                    columnName = COL_CLIP_ENABLED,
                                    value = new.first,
                                    isInitial = false,
                                )
                            }
                        }
                }
            }
        }
    }

    private val currentClippingPath = Path()

    private val _clipData = MutableStateFlow(false to NotificationScrimClipParams())

    // [first] is enabled and [second] is the clipping params
    var clipData
        get() = _clipData.value
        set(value) {
            if (_clipData.value != value) {
                val wasEffective = isClipEffective(_clipData.value)
                _clipData.value = value
                dirtyClipData = true
                if (wasEffective || isClipEffective(value)) {
                    invalidate()
                }
            }
        }

    private fun isClipEffective(data: Pair<Boolean, NotificationScrimClipParams>): Boolean {
        val (enabled, params) = data
        return enabled &&
            params.top < height + translationY &&
            params.bottom > translationY &&
            params.bottom > params.top
    }

    var qsVisible: Boolean = false
        set(value) {
            if (value != field) {
                field = value
                invalidate()
            }
        }

    private var dirtyClipData = false

    private val clipEnabled
        get() = clipData.first

    private val clipParams
        get() = clipData.second

    private fun updateClippingPath() {
        currentClippingPath.rewind()
        val (clipEnabled, clipParams) = clipData
        if (clipEnabled) {
            val right = width + clipParams.rightInset
            val left = -clipParams.leftInset
            val top = clipParams.top
            val bottom = clipParams.bottom
            currentClippingPath.addRoundRect(
                left.toFloat(),
                top.toFloat(),
                right.toFloat(),
                bottom.toFloat(),
                clipParams.radius.toFloat(),
                clipParams.radius.toFloat(),
                Path.Direction.CW,
            )
        }
    }

    override fun dispatchDraw(canvas: Canvas) {
        if (dirtyClipData) {
            dirtyClipData = false
            updateClippingPath()
        }
        if (
            !currentClippingPath.isEmpty &&
                clipParams.top < height + translationY &&
                clipParams.bottom > translationY &&
                clipParams.bottom > clipParams.top
        ) {
            canvas.translate(0f, -translationY)
            if (clipParams.radius <= 0) {
                canvas.clipOutRect(
                    (-clipParams.leftInset).toFloat(),
                    clipParams.top.toFloat(),
                    (width + clipParams.rightInset).toFloat(),
                    clipParams.bottom.toFloat(),
                )
            } else {
                canvas.clipOutPath(currentClippingPath)
            }
            canvas.translate(0f, translationY)
        }
        if (qsVisible) {
            // If QS should not be visible, there's no need to draw this tree at all. We do this
            // in the view (instead of in compose) so it's completely synchronized with the clip.
            // As this FrameLayout doesn't have any content, and the ComposeView is the only child,
            // this is equivalent to blocking the draw in `drawChild`.
            super.dispatchDraw(canvas)
        }
    }

    override fun isTransformedTouchPointInView(
        x: Float,
        y: Float,
        child: View?,
        outLocalPoint: PointF?,
    ): Boolean {
        return if (clipEnabled && y + translationY > clipParams.top) {
            false
        } else if (isInBottomReservedArea(x, y)) { // no translation as it's relative to root
            false
        } else {
            super.isTransformedTouchPointInView(x, y, child, outLocalPoint)
        }
    }

    val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    var downY = 0f
    var downX = 0f
    var preventingIntercept = false

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val action = event.actionMasked
        when (action) {
            MotionEvent.ACTION_DOWN -> {
                preventingIntercept = false
                if (canScrollQs.forward()) {
                    // If we can scroll down, make sure we're not intercepted by the parent
                    preventingIntercept = true
                    parent?.requestDisallowInterceptTouchEvent(true)
                } else if (!canScrollQs.backward()) {
                    // Don't pass on the touch to the view, because scrolling will unconditionally
                    // disallow interception even if we can't scroll.
                    // if a user can't scroll at all, we should never listen to the touch.
                    return false
                }
            }
            MotionEvent.ACTION_UP -> {
                if (preventingIntercept) {
                    emitMotionEventForFalsing()
                }
            }
        }
        return super.onTouchEvent(event)
    }

    override fun dispatchConfigurationChanged(newConfig: Configuration) {
        if (lastConfig.updateFrom(newConfig) != 0) {
            super.dispatchConfigurationChanged(newConfig)
        }
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        // If there's a touch on this view and we can scroll down, we don't want to be intercepted
        val action = ev.actionMasked

        when (action) {
            MotionEvent.ACTION_DOWN -> {
                preventingIntercept = false
                // If we can scroll down, make sure none of our parents intercepts us.
                if (canScrollQs.forward()) {
                    preventingIntercept = true
                    parent?.requestDisallowInterceptTouchEvent(true)
                }
                downY = ev.y
                downX = ev.x
            }

            MotionEvent.ACTION_MOVE -> {
                val y = ev.y
                val x = ev.x
                val yDiff = y - downY
                val xDiff = x - downX
                val collapsing = yDiff < -touchSlop && !canScrollQs.forward()
                val vertical = Math.abs(xDiff) < Math.abs(yDiff)
                if (collapsing && vertical) {
                    return true
                }
            }
        }
        return super.onInterceptTouchEvent(ev)
    }

    private companion object {
        const val COL_CLIP_ENABLED = "enabled"
        const val PREFIX_PARAMS = "params"
    }
}

private interface CanScrollQs {
    fun forward(): Boolean

    fun backward(): Boolean
}

@Composable
private fun PreMeasureClosedMediaEffect(
    viewModel: QSFragmentComposeViewModel,
    onPreMeasure: () -> Unit,
) {
    val qqsMediaVisible = viewModel.qqsMediaVisible
    val qsMediaVisible = viewModel.qsMediaVisible
    LaunchedEffect(qqsMediaVisible, qsMediaVisible) {
        if (!viewModel.isQsVisibleAndAnyShadeExpanded) {
            onPreMeasure()
        }
    }
}

private class MediaOverlaySlotState {
    var rootCoordinates: LayoutCoordinates? = null
    var x: Float by mutableFloatStateOf(0f)
    var baseY: Float by mutableFloatStateOf(0f)
    var width: Int by mutableIntStateOf(0)
    var inQs: Boolean by mutableStateOf(false)
    var hasPlacement: Boolean by mutableStateOf(false)
    var measuredHeightPx: Int by mutableIntStateOf(0)
    var qsViewportBottomPx: Int by mutableIntStateOf(0)

    fun localPosition(coords: LayoutCoordinates): Offset {
        val root = rootCoordinates
        return if (root != null && root.isAttached) {
            runCatching { root.localPositionOf(coords, Offset.Zero) }
                .getOrElse { coords.positionInRoot() }
        } else {
            coords.positionInRoot()
        }
    }

    fun updatePlacement(x: Float, baseY: Float, width: Int, inQs: Boolean) {
        if (!this.hasPlacement || abs(this.x - x) > 0.01f) {
            this.x = x
        }
        if (!this.hasPlacement || abs(this.baseY - baseY) > 0.01f) {
            this.baseY = baseY
        }
        if (width > 0 && this.width != width) {
            this.width = width
        }
        if (this.inQs != inQs) {
            this.inQs = inQs
        }
        if (!this.hasPlacement) {
            this.hasPlacement = true
        }
    }
}

@Composable
private fun ContentScope.MediaObject(
    mediaHost: MediaHost,
    modifier: Modifier = Modifier,
    mediaPresentationStyle: MediaPresentationStyle,
    expansion: () -> Float,
    mediaSlotState: MediaOverlaySlotState,
    inQs: Boolean,
    isQsSettled: () -> Boolean,
    isQsScrolling: () -> Boolean,
    scrollY: () -> Float,
    scrollTranslationY: () -> Float,
) {
    if (MediaControlsInComposeFlag.isEnabled) {
        Element(
            key = Media.Elements.MediaCarousel,
            modifier =
                modifier.thenIf(mediaPresentationStyle == MediaPresentationStyle.Compressed) {
                    Modifier.height {
                        lerp(Media.COMPRESSED_HEIGHT, Media.DEFAULT_HEIGHT, expansion())
                            .roundToPx()
                    }
                },
        ) {
            Spacer(
                modifier =
                    Modifier.fillMaxWidth()
                        .height {
                            if (mediaPresentationStyle == MediaPresentationStyle.Compressed) {
                                lerp(Media.COMPRESSED_HEIGHT, Media.DEFAULT_HEIGHT, expansion())
                                    .roundToPx()
                            } else {
                                val measured = mediaSlotState.measuredHeightPx
                                if (measured > 0) measured else Media.DEFAULT_HEIGHT.roundToPx()
                            }
                        }
                        .onGloballyPositioned { coords ->
                            if (!coords.isAttached) return@onGloballyPositioned
                            if (
                                inQs &&
                                    isQsSettled() &&
                                    isQsScrolling() &&
                                    mediaSlotState.hasPlacement &&
                                    mediaSlotState.inQs
                            ) {
                                return@onGloballyPositioned
                            }
                            val pos = mediaSlotState.localPosition(coords)
                            val baseY =
                                if (inQs) {
                                    pos.y + scrollY() - scrollTranslationY()
                                } else {
                                    pos.y
                                }
                            mediaSlotState.updatePlacement(
                                x = pos.x,
                                baseY = baseY,
                                width = coords.size.width,
                                inQs = inQs,
                            )
                        }
            )
        }
    } else {
        Box {
            AndroidView(
                modifier = modifier,
                factory = {
                    mediaHost.hostView.apply {
                        layoutParams =
                            FrameLayout.LayoutParams(
                                FrameLayout.LayoutParams.MATCH_PARENT,
                                FrameLayout.LayoutParams.WRAP_CONTENT,
                            )
                    }
                },
                onReset = {},
            )
        }
    }
}

@Composable
@VisibleForTesting
fun QuickQuickSettingsLayout(
    brightness: @Composable () -> Unit,
    tiles: @Composable () -> Unit,
    media: @Composable () -> Unit,
    mediaInRow: Boolean,
) {
    val brightnessSettings = rememberBrightnessSliderSettings()
    val sliderAtTop = brightnessSettings.sliderAtTop
    val showSlider = brightnessSettings.showSlider

    Column(verticalArrangement = spacedBy(dimensionResource(R.dimen.qs_tile_margin_vertical))) {
        if (showSlider == 2 && sliderAtTop) {
            brightness()
        }

        if (mediaInRow) {
            Row(
                horizontalArrangement = spacedBy(QuickSettingsShade.Dimensions.HorizontalPadding),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(modifier = Modifier.weight(1f)) { tiles() }
                Box(modifier = Modifier.weight(1f)) { media() }
            }
        } else {
            tiles()
            media()
        }

        if (showSlider == 2 && !sliderAtTop) {
            brightness()
        }
    }
}

/** [brightness] is nullable as it might not be there (e.g. on connected displays). */
@Composable
@VisibleForTesting
fun QuickSettingsLayout(
    brightness: @Composable () -> Unit,
    tiles: @Composable () -> Unit,
    media: @Composable () -> Unit,
    mediaInRow: Boolean,
) {
    val brightnessSettings = rememberBrightnessSliderSettings()
    val sliderAtTop = brightnessSettings.sliderAtTop
    val showSlider = brightnessSettings.showSlider

    Column(
        verticalArrangement = spacedBy(QuickSettingsShade.Dimensions.VerticalPadding),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (showSlider != 0 && sliderAtTop) {
            brightness()
        }

        if (mediaInRow) {
            Row(
                horizontalArrangement = spacedBy(QuickSettingsShade.Dimensions.HorizontalPadding),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(modifier = Modifier.weight(1f)) { tiles() }
                Box(modifier = Modifier.weight(1f)) { media() }
            }
        } else {
            tiles()
            if (showSlider != 0 && !sliderAtTop) {
                brightness()
            }
            media()
        }
    }
}

private object ResIdTags {
    const val quickSettingsPanel = "quick_settings_panel"
    const val quickQsPanel = "quick_qs_panel"
    const val qsScroll = "expanded_qs_scroll_view"
    const val qsFooterActions = "qs_footer_actions"
}

@Composable private fun qsHorizontalMargin() = dimensionResource(id = R.dimen.qs_horizontal_margin)

@Composable
private fun interactionsConfig() =
    InteractionsConfig(
        hoverOverlayColor = MaterialTheme.colorScheme.onSurface,
        hoverOverlayAlpha = 0.11f,
        pressedOverlayColor = MaterialTheme.colorScheme.onSurface,
        pressedOverlayAlpha = 0.15f,
        // we are OK using this as our content is clipped and all corner radius are larger than this
        surfaceCornerRadius = 16.dp,
    )

/**
 * Forces the configuration and themes to be dark theme. This is needed in order to have
 * [colorResource] retrieve the dark mode colors.
 *
 * This should be removed when [notificationShadeBlur] is removed
 */
@Composable
private fun AlwaysDarkMode(content: @Composable () -> Unit) {
    if (notificationShadeBlur()) {
        content()
    } else {
        val currentConfig = LocalConfiguration.current
        val darkConfig =
            Configuration(currentConfig).apply {
                uiMode =
                    (uiMode and (Configuration.UI_MODE_NIGHT_MASK.inv())) or
                        Configuration.UI_MODE_NIGHT_YES
            }
        val newContext = LocalContext.current.createConfigurationContext(darkConfig)
        CompositionLocalProvider(
            LocalConfiguration provides darkConfig,
            LocalContext provides newContext,
        ) {
            content()
        }
    }
}
