/*
 * Copyright (C) 2025 The Android Open Source Project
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

@file:OptIn(ExperimentalMaterial3Api::class)

package com.android.systemui.media.remedia.ui.compose

import android.graphics.Bitmap
import android.util.Log
import android.view.ViewConfiguration
import androidx.compose.animation.Animatable as ColorAnimatable
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.graphics.res.animatedVectorResource
import androidx.compose.animation.graphics.res.rememberAnimatedVectorPainter
import androidx.compose.animation.graphics.vector.AnimatedImageVector
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderColors
import androidx.compose.material3.SliderDefaults.colors
import androidx.compose.material3.SliderState
import androidx.compose.material3.Text
import androidx.compose.material3.carousel.CarouselItemScope
import androidx.compose.material3.carousel.CarouselState
import androidx.compose.material3.carousel.HorizontalCenteredHeroCarousel
import androidx.compose.material3.carousel.rememberCarouselState
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.node.Ref
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.fastCoerceIn
import androidx.compose.ui.util.fastForEach
import androidx.compose.ui.util.fastForEachIndexed
import androidx.compose.ui.util.fastRoundToInt
import com.android.compose.PlatformButton
import com.android.compose.PlatformIconButton
import com.android.compose.PlatformOutlinedButton
import com.android.compose.animation.Expandable
import com.android.compose.animation.rememberExpandableController
import com.android.compose.animation.scene.ContentScope
import com.android.compose.animation.scene.ElementKey
import com.android.compose.animation.scene.SceneKey
import com.android.compose.animation.scene.SceneTransitionLayout
import com.android.compose.animation.scene.TransitionBuilder
import com.android.compose.animation.scene.rememberMutableSceneTransitionLayoutState
import com.android.compose.animation.scene.transitions
import com.android.compose.gesture.effect.rememberOffsetOverscrollEffect
import com.android.compose.gesture.overscrollToDismiss
import com.android.compose.modifiers.height
import com.android.compose.modifiers.thenIf
import com.android.compose.ui.graphics.painter.rememberDrawablePainter
import com.android.systemui.animation.Expandable
import com.android.systemui.common.shared.model.Icon
import com.android.systemui.common.shared.model.asImageBitmap
import com.android.systemui.common.ui.compose.Icon
import com.android.systemui.common.ui.compose.byLayoutId
import com.android.systemui.common.ui.compose.load
import com.android.systemui.common.ui.compose.singleton
import com.android.systemui.compose.modifiers.sysuiResTag
import com.android.systemui.lifecycle.rememberViewModel
import com.android.systemui.media.remedia.shared.model.MediaCardActionButtonLayout
import com.android.systemui.media.remedia.shared.model.MediaColorScheme
import com.android.systemui.media.remedia.shared.model.MediaSessionState
import com.android.systemui.media.remedia.ui.viewmodel.MediaCardGutsViewModel
import com.android.systemui.media.remedia.ui.viewmodel.MediaCardViewModel
import com.android.systemui.media.remedia.ui.viewmodel.MediaCarouselVisibility
import com.android.systemui.media.remedia.ui.viewmodel.MediaDeviceChipViewModel
import com.android.systemui.media.remedia.ui.viewmodel.MediaNavigationViewModel
import com.android.systemui.media.remedia.ui.viewmodel.MediaPlayPauseActionViewModel
import com.android.systemui.media.remedia.ui.viewmodel.MediaSecondaryActionViewModel
import com.android.systemui.media.remedia.ui.viewmodel.MediaSettingsButtonViewModel
import com.android.systemui.media.remedia.ui.viewmodel.MediaViewModel
import com.android.systemui.qs.panels.ui.compose.infinitegrid.verticalSquish
import com.android.systemui.qs.shared.ui.QuickSettings
import com.android.systemui.res.R
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Renders a media controls UI element.
 *
 * This composable supports a multitude of presentation styles/layouts controlled by the
 * [presentationStyle] parameter. If the card carousel can be swiped away to dismiss by the user,
 * the [onDismissed] callback will be invoked when/if that happens.
 */
@Composable
fun Media(
    viewModelFactory: MediaViewModel.Factory,
    presentationStyle: MediaPresentationStyle,
    behavior: MediaUiBehavior,
    onDismissed: () -> Unit,
    modifier: Modifier = Modifier,
    visible: () -> Boolean = { true },
    mediaSquishiness: () -> Float = { 1f },
    location: Media.Location,
    expansion: () -> Float = { 0F },
    onCardsChanged: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val viewModel: MediaViewModel =
        rememberViewModel("Media.viewModel") {
            viewModelFactory.create(
                context = context,
                carouselVisibility = behavior.carouselVisibility,
            )
        }

    LaunchedEffect(visible) { viewModel.setVisibility(visible) }

    val currentLocation by rememberUpdatedState(location)
    var lastLoggedLocation by remember(viewModel) { mutableStateOf<Media.Location?>(null) }
    LifecycleStartEffect(viewModel) {
        lastLoggedLocation = currentLocation
        viewModel.mediaUiEventLogger.logCarouselLocation(currentLocation)
        onStopOrDispose { lastLoggedLocation = null }
    }
    LaunchedEffect(viewModel, location) {
        if (lastLoggedLocation != null && lastLoggedLocation != location) {
            lastLoggedLocation = location
            viewModel.mediaUiEventLogger.logCarouselLocation(location)
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    var isLifecycleStarted by remember(lifecycleOwner) {
        mutableStateOf(
            lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        )
    }
    LifecycleStartEffect(Unit, lifecycleOwner = lifecycleOwner) {
        isLifecycleStarted = true
        onStopOrDispose { isLifecycleStarted = false }
    }
    val mediaActive: () -> Boolean =
        remember(visible, lifecycleOwner) {
            val state = derivedStateOf { isLifecycleStarted && visible() }
            val getter: () -> Boolean = { state.value }
            getter
        }

    CompositionLocalProvider(LocalMediaActive provides mediaActive) {
        CardCarousel(
            viewModel = viewModel,
            presentationStyle = presentationStyle,
            behavior = behavior,
            onDismissed = onDismissed,
            modifier =
                modifier.then(
                    if (location == Media.Location.LOCKSCREEN) {
                        Modifier.heightIn(min = Media.DEFAULT_HEIGHT)
                    } else {
                        Modifier
                    }
                ),
            mediaSquishiness = mediaSquishiness,
            expansion = expansion,
        )
    }
    if (onCardsChanged != null) {
        MediaCardsChangedEffect(viewModel = viewModel, onCardsChanged = onCardsChanged)
    }
}

@Composable
private fun MediaCardsChangedEffect(
    viewModel: MediaViewModel,
    onCardsChanged: () -> Unit,
) {
    val currentOnCardsChanged by rememberUpdatedState(onCardsChanged)
    val cards = viewModel.cards
    val cardCount = cards.size
    val firstCardKey = cards.firstOrNull()?.key
    LaunchedEffect(cardCount, firstCardKey) {
        currentOnCardsChanged()
    }
}

/**
 * Renders a media controls carousel of cards.
 *
 * This composable supports a multitude of presentation styles/layouts controlled by the
 * [presentationStyle] parameter. The behavior is controlled by [behavior]. If
 * [MediaUiBehavior.isCarouselDismissible] is `true`, the [onDismissed] callback will be invoked
 * when/if that happens.
 */
@Composable
private fun CardCarousel(
    viewModel: MediaViewModel,
    presentationStyle: MediaPresentationStyle,
    behavior: MediaUiBehavior,
    onDismissed: () -> Unit,
    modifier: Modifier = Modifier,
    mediaSquishiness: () -> Float,
    expansion: () -> Float,
) {
    val isActiveProvider = LocalMediaActive.current
    val isVisible = viewModel.isCarouselVisible(behavior.carouselVisibility)
    val visibilityTracker = remember { TransitionAnimTracker(isVisible) }
    if (visibilityTracker.lastValue != isVisible) {
        visibilityTracker.animate = Snapshot.withoutReadObservation { isActiveProvider() }
        visibilityTracker.lastValue = isVisible
    }
    AnimatedVisibility(
        visible = isVisible,
        modifier = modifier,
        enter =
            if (!visibilityTracker.animate) {
                EnterTransition.None
            } else if (behavior.isCarouselSizeAnimationEnabled) {
                expandVertically(expandFrom = Alignment.Top)
            } else {
                fadeIn()
            },
        exit =
            if (!visibilityTracker.animate) {
                ExitTransition.None
            } else if (behavior.isCarouselSizeAnimationEnabled) {
                shrinkVertically(shrinkTowards = Alignment.Top)
            } else {
                fadeOut()
            },
    ) {
        CardCarouselContent(
            viewModel = viewModel,
            presentationStyle = presentationStyle,
            behavior = behavior,
            onDismissed = onDismissed,
            mediaSquishiness = mediaSquishiness,
            expansion = expansion,
        )
    }
}

@Composable
private fun CardCarouselActiveEffects(
    viewModel: MediaViewModel,
    carouselState: CarouselState,
    presentationStyle: MediaPresentationStyle,
    snapNextStyleChangeRef: Ref<Boolean>,
    getUserTappedIndex: () -> Int?,
    setUserTappedIndex: (Int?) -> Unit,
) {
    val isActive = rememberIsMediaActive()
    val isActiveProvider = LocalMediaActive.current
    val wasActiveRef = remember { Ref<Boolean>().apply { value = isActive } }
    LaunchedEffect(viewModel.currentIndex, isActive) {
        val justBecameActive = wasActiveRef.value == false && isActive
        wasActiveRef.value = isActive
        if (isActive && viewModel.currentIndex != carouselState.currentItem) {
            if (justBecameActive) {
                snapNextStyleChangeRef.value = true
                setUserTappedIndex(null)
                try {
                    carouselState.scrollToItem(viewModel.currentIndex)
                    withFrameNanos {}
                } finally {
                    snapNextStyleChangeRef.value = false
                }
            } else {
                setUserTappedIndex(viewModel.currentIndex)
                try {
                    carouselState.animateScrollToItem(viewModel.currentIndex)
                } finally {
                    setUserTappedIndex(null)
                }
            }
        }
    }
    LaunchedEffect(carouselState.currentItem, viewModel.cards.size) {
        if (
            isActiveProvider() &&
                snapNextStyleChangeRef.value != true &&
                carouselState.currentItem < viewModel.cards.size
        ) {
            // This effect is triggered from both a swipe between items in the carousel, and the
            // user tapping on a thumbnail, which could animate more than one index away.
            // In the second case, we need to ignore the intermediate events caused by
            // `animateScrollToItem`, so that scrolling can fully complete.
            val tappedIndex = getUserTappedIndex()
            if (tappedIndex == null || carouselState.currentItem == tappedIndex) {
                viewModel.onCardSelected(carouselState.currentItem)

                val areDeviceChipsVisible =
                    presentationStyle !in
                        listOf(MediaPresentationStyle.Thumbnail, MediaPresentationStyle.Compact)
                viewModel.onCardVisible(carouselState.currentItem, areDeviceChipsVisible)

                setUserTappedIndex(null)
            }
        }
    }
    LaunchedEffect(isActive, viewModel.cards.size) {
        if (isActive && viewModel.currentIndex < viewModel.cards.size) {
            val areDeviceChipsVisible =
                presentationStyle !in
                    listOf(MediaPresentationStyle.Thumbnail, MediaPresentationStyle.Compact)
            viewModel.onCardVisible(viewModel.currentIndex, areDeviceChipsVisible)
        }
    }
    LaunchedEffect(viewModel.scrollToFirst, isActive) {
        if (viewModel.scrollToFirst && viewModel.cards.isNotEmpty()) {
            if (isActive && carouselState.currentItem != 0) {
                setUserTappedIndex(0)
                try {
                    carouselState.animateScrollToItem(0)
                } finally {
                    if (getUserTappedIndex() == 0) {
                        setUserTappedIndex(null)
                    }
                }
            } else if (carouselState.currentItem != 0) {
                carouselState.scrollToItem(0)
            }
            viewModel.onScrollToFirstCard()
        }
    }
}

@Composable
private fun CardCarouselContent(
    viewModel: MediaViewModel,
    presentationStyle: MediaPresentationStyle,
    behavior: MediaUiBehavior,
    onDismissed: () -> Unit,
    modifier: Modifier = Modifier,
    mediaSquishiness: () -> Float,
    expansion: () -> Float,
) {
    val currentBehavior by rememberUpdatedState(behavior)
    val carouselState = rememberCarouselState {
        if (currentBehavior.isCarouselScrollingEnabled) {
            viewModel.cards.size
        } else {
            1
        }
    }
    val isActiveProvider = LocalMediaActive.current
    val snapNextStyleChangeRef = remember { Ref<Boolean>().apply { value = false } }
    val userTappedIndexState = remember { mutableStateOf<Int?>(null) }
    val getUserTappedIndex: () -> Int? = remember(userTappedIndexState) { { userTappedIndexState.value } }
    val setUserTappedIndex: (Int?) -> Unit =
        remember(userTappedIndexState) { { userTappedIndexState.value = it } }
    val shouldSnapSceneProvider: () -> Boolean =
        remember(isActiveProvider, snapNextStyleChangeRef) {
            { !isActiveProvider() || snapNextStyleChangeRef.value == true }
        }
    CardCarouselActiveEffects(
        viewModel = viewModel,
        carouselState = carouselState,
        presentationStyle = presentationStyle,
        snapNextStyleChangeRef = snapNextStyleChangeRef,
        getUserTappedIndex = getUserTappedIndex,
        setUserTappedIndex = setUserTappedIndex,
    )
    val isSwipingEnabled = behavior.isCarouselScrollingEnabled
    val isDismissible = behavior.isCarouselDismissible
    val canDismiss: () -> Boolean =
        remember { { currentBehavior.isCarouselDismissFalseTouch?.invoke() != true } }

    val roundedCornerShape = remember { RoundedCornerShape(32.dp) }

    Box(
        modifier =
            modifier
                .graphicsLayer {
                    shape = roundedCornerShape
                    clip = true
                }
    ) {
        // Keep SwipeToReveal permanently composed and pass the pager as an isolated content slot
        // so switching between QQS (dismissible) and QS (swipe-to-reveal) updates only the swipe
        // container without recomposing HorizontalCenteredHeroCarousel or any of the media cards.
        // Attach overscrollToDismiss only while dismissible so a completed dismiss does not leave
        // OverscrollToDismissNode stuck off-screen when switching to QS or reactivating media.
        CardCarouselSwipeContainer(
            isSwipingEnabled = isSwipingEnabled,
            isDismissible = isDismissible,
            canDismiss = canDismiss,
            onDismissed = onDismissed,
            settingsButtonViewModel = viewModel.settingsButtonViewModel,
        ) {
            CardCarouselPager(
                viewModel = viewModel,
                carouselState = carouselState,
                presentationStyle = presentationStyle,
                isSwipingEnabled = isSwipingEnabled,
                shouldSnapScene = shouldSnapSceneProvider,
                getUserTappedIndex = getUserTappedIndex,
                roundedCornerShape = roundedCornerShape,
                mediaSquishiness = mediaSquishiness,
                expansion = expansion,
            )
        }
    }
}

@Composable
private fun CardCarouselSwipeContainer(
    isSwipingEnabled: Boolean,
    isDismissible: Boolean,
    canDismiss: () -> Boolean,
    onDismissed: () -> Unit,
    settingsButtonViewModel: MediaSettingsButtonViewModel,
    content: @Composable () -> Unit,
) {
    val overscrollEffect = rememberOffsetOverscrollEffect()
    SwipeToReveal(
        foregroundContent = {
            Box(
                modifier =
                    Modifier.thenIf(isSwipingEnabled && isDismissible) {
                        Modifier.overscrollToDismiss(
                            orientation = Orientation.Horizontal,
                            enabled = true,
                            canDismiss = canDismiss,
                            onDismissed = onDismissed,
                        )
                    }
            ) {
                content()
            }
        },
        foregroundContentEffect = overscrollEffect,
        revealedContent = { revealAmount ->
            RevealedContent(
                viewModel = settingsButtonViewModel,
                revealAmount = revealAmount,
            )
        },
        isSwipingEnabled = isSwipingEnabled && !isDismissible,
    )
}

@Composable
private fun CardCarouselPager(
    viewModel: MediaViewModel,
    carouselState: CarouselState,
    presentationStyle: MediaPresentationStyle,
    isSwipingEnabled: Boolean,
    shouldSnapScene: () -> Boolean,
    getUserTappedIndex: () -> Int?,
    roundedCornerShape: RoundedCornerShape,
    mediaSquishiness: () -> Float,
    expansion: () -> Float,
) {
    val defaultCardHeightPxState = remember { mutableIntStateOf(0) }
    val defaultCardHeightPx: () -> Int =
        remember(defaultCardHeightPxState) { { defaultCardHeightPxState.intValue } }
    val onDefaultCardHeightMeasured: (Int) -> Unit =
        remember(defaultCardHeightPxState) {
            { height ->
                if (height > 0 && defaultCardHeightPxState.intValue != height) {
                    defaultCardHeightPxState.intValue = height
                }
            }
        }
    val isCarouselScrolling: () -> Boolean =
        remember(carouselState) { { carouselState.isScrollInProgress } }

    Box(modifier = Modifier.sysuiResTag(MediaRes.MEDIA_CAROUSEL_SCROLLER)) {
        HorizontalCenteredHeroCarousel(
            state = carouselState,
            modifier = Modifier.sysuiResTag(MediaRes.MEDIA_CAROUSEL),
            userScrollEnabled = isSwipingEnabled,
            itemSpacing = 8.dp,
            minSmallItemWidth = 48.dp,
            maxSmallItemWidth = 48.dp,
            contentPadding = PaddingValues.Zero,
        ) { pageIndex: Int ->
            if ((isSwipingEnabled || pageIndex == 0) && pageIndex < viewModel.cards.size) {
                if (Media.DEBUG) {
                    Log.d(
                        Media.TAG,
                        "composing media card ${viewModel.cards[pageIndex].key}",
                    )
                }
                val activeCardIndex = getUserTappedIndex() ?: carouselState.currentItem
                val presentation =
                    if (pageIndex == activeCardIndex || !isSwipingEnabled) {
                        presentationStyle
                    } else {
                        MediaPresentationStyle.Thumbnail
                    }
                val cardModifier =
                    if (viewModel.cards.size > 1) {
                        roundedMaskClip(32.dp)
                    } else {
                        Modifier.clip(roundedCornerShape)
                    }
                Card(
                    mediaViewModel = viewModel,
                    cardIndex = pageIndex,
                    cardStyle = presentation,
                    carouselStyle = presentationStyle,
                    shouldSnapScene = shouldSnapScene,
                    mediaSquishiness = mediaSquishiness,
                    expansion = expansion,
                    isCarouselScrolling = isCarouselScrolling,
                    defaultCardHeightPx = defaultCardHeightPx,
                    onDefaultCardHeightMeasured = onDefaultCardHeightMeasured,
                    modifier =
                        cardModifier
                            .fillMaxWidth()
                            .sysuiResTag(MediaRes.MEDIA_CONTROLS),
                )
            }
        }
    }
}

/**
 * Hardware-accelerated rounded carousel mask clip.
 *
 * Replaces Material3's [CarouselItemScope.maskClip], which wraps the shape in a `GenericShape`
 * (`Outline.Generic(Path)`) and forces a slow MSAA stencil `clipPath` pass on every QS scroll
 * frame when 2+ cards are present. Emitting [Outline.Rounded] directly keeps HWUI on its hardware
 * `setRoundRect` fast path while preserving identical rounded masking during carousel scrolls.
 */
@Composable
private fun CarouselItemScope.roundedMaskClip(cornerRadius: Dp): Modifier {
    val drawInfo = carouselItemDrawInfo
    val shape =
        remember(drawInfo, cornerRadius) {
            object : Shape {
                override fun createOutline(
                    size: Size,
                    layoutDirection: LayoutDirection,
                    density: Density,
                ): Outline {
                    val mask = drawInfo.maskRect
                    val left = max(mask.left, 0f)
                    val top = max(mask.top, 0f)
                    val right = min(mask.right, size.width)
                    val bottom = min(mask.bottom, size.height)
                    val width = right - left
                    val height = bottom - top
                    if (width <= 0f || height <= 0f) {
                        return Outline.Rectangle(Rect.Zero)
                    }
                    val maxRadius = min(width, height) * 0.5f
                    val radiusPx = min(with(density) { cornerRadius.toPx() }, maxRadius)
                    return Outline.Rounded(
                        RoundRect(
                            left = left,
                            top = top,
                            right = right,
                            bottom = bottom,
                            cornerRadius = CornerRadius(radiusPx),
                        )
                    )
                }
            }
        }
    return Modifier.clip(shape)
}

/** Renders the UI of a single media card. */
@Composable
private fun Card(
    mediaViewModel: MediaViewModel,
    cardIndex: Int,
    cardStyle: MediaPresentationStyle,
    carouselStyle: MediaPresentationStyle,
    shouldSnapScene: () -> Boolean,
    modifier: Modifier = Modifier,
    mediaSquishiness: () -> Float,
    expansion: () -> Float,
    isCarouselScrolling: () -> Boolean = { false },
    defaultCardHeightPx: () -> Int = { 0 },
    onDefaultCardHeightMeasured: (Int) -> Unit = {},
) {
    val viewModel = mediaViewModel.cards[cardIndex]
    val colorScheme = rememberAnimatedColorScheme(viewModel.colorScheme)
    val primaryTargetColor = viewModel.colorScheme?.primary ?: MaterialTheme.colorScheme.primaryFixed
    val currentPrimaryTargetColor by rememberUpdatedState(primaryTargetColor)

    val cardScope = rememberCoroutineScope()
    val rippleController =
        remember(cardScope) {
            MediaTouchRippleController(
                coroutineScope = cardScope,
                initialTintRgb = currentPrimaryTargetColor.toArgb() and 0x00FFFFFF,
            )
        }
    DisposableEffect(rippleController) {
        onDispose {
            rippleController.clear()
        }
    }
    val localCardBounds = remember { MediaCardBounds() }
    val rippleTrigger: (LayoutCoordinates) -> Unit =
        remember(rippleController, localCardBounds) {
            { buttonCoordinates: LayoutCoordinates ->
                rippleController.playRipple(
                    buttonCoordinates = buttonCoordinates,
                    cardCoordinates = localCardBounds.coordinates,
                    cardSize = localCardBounds.size,
                    tintRgb = currentPrimaryTargetColor.toArgb() and 0x00FFFFFF,
                )
            }
        }

    CompositionLocalProvider(LocalMediaTouchRippleTrigger provides rippleTrigger) {
        Box(
            modifier =
                modifier.onPlaced {
                    localCardBounds.coordinates = it
                    localCardBounds.size =
                        Size(it.size.width.toFloat(), it.size.height.toFloat())
                }
        ) {
            if (carouselStyle != MediaPresentationStyle.Compact) {
                CardBackground(
                    image = viewModel.background,
                    colorScheme = colorScheme,
                    modifier =
                        Modifier.matchParentSize()
                            .sysuiResTag(MediaRes.BACKGROUND),
                )
                if (cardStyle != MediaPresentationStyle.Thumbnail || rippleController.hasActiveRipple) {
                    MediaTouchRippleOverlay(
                        rippleController = rippleController,
                        primaryColor = primaryTargetColor,
                        modifier =
                            Modifier.matchParentSize()
                                .sysuiResTag(MediaRes.TOUCH_RIPPLE_VIEW),
                    )
                }
            }

            Expandable(
                controller =
                    rememberExpandableController(color = Color.Transparent, shape = RectangleShape),
                useModifierBasedImplementation = true,
                modifier = Modifier.verticalSquish(mediaSquishiness),
            ) { expandable ->
                if (carouselStyle == MediaPresentationStyle.Default) {
                    // Fast path for Default carousels (portrait QS, QQS, lockscreen): avoid a
                    // nested SceneTransitionLayout/LookaheadScope per card. Peeking Thumbnail
                    // cards defer composing CardForeground until the card is selected or the user
                    // starts swiping the carousel, then latch it permanently at alpha=0 so
                    // subsequent swipes animate only GPU RenderNode alpha with zero churn.
                    val isThumbnail = cardStyle == MediaPresentationStyle.Thumbnail
                    val isThumbnailState = rememberUpdatedState(isThumbnail)
                    val foregroundComposedRef = remember {
                        Ref<Boolean>().apply { value = !isThumbnail }
                    }
                    val shouldComposeForeground by
                        remember(isCarouselScrolling) {
                            derivedStateOf {
                                if (foregroundComposedRef.value == true) {
                                    true
                                } else if (!isThumbnailState.value || isCarouselScrolling()) {
                                    foregroundComposedRef.value = true
                                    true
                                } else {
                                    false
                                }
                            }
                        }
                    val foregroundAlpha = remember { Animatable(if (isThumbnail) 0f else 1f) }
                    LaunchedEffect(isThumbnail) {
                        val target = if (isThumbnail) 0f else 1f
                        if (foregroundAlpha.value != target) {
                            if (shouldSnapScene()) {
                                foregroundAlpha.snapTo(target)
                            } else {
                                foregroundAlpha.animateTo(
                                    targetValue = target,
                                    animationSpec = tween(durationMillis = 200),
                                )
                            }
                        }
                    }
                    val parentActive = LocalMediaActive.current
                    val isSelectedState = rememberUpdatedState(!isThumbnail)
                    val cardActive: () -> Boolean =
                        remember(parentActive) {
                            val state = derivedStateOf { parentActive() && isSelectedState.value }
                            val getter: () -> Boolean = { state.value }
                            getter
                        }
                    CompositionLocalProvider(
                        LocalMediaActive provides cardActive,
                        LocalCardContentScope provides null,
                    ) {
                        Box {
                            if (shouldComposeForeground) {
                                CardForeground(
                                    expandable = expandable,
                                    mediaViewModel = mediaViewModel,
                                    cardIndex = cardIndex,
                                    colorScheme = colorScheme,
                                    threeRows = true,
                                    fillHeight = false,
                                    foregroundAlpha = { foregroundAlpha.value },
                                    modifier =
                                        Modifier.onSizeChanged { size ->
                                            if (!isThumbnailState.value && size.height > 0) {
                                                onDefaultCardHeightMeasured(size.height)
                                            }
                                        },
                                )
                            } else {
                                Spacer(
                                    modifier =
                                        Modifier.fillMaxWidth().height {
                                            val h = defaultCardHeightPx()
                                            if (h > 0) h else Media.DEFAULT_HEIGHT.roundToPx()
                                        }
                                )
                            }
                            if (isThumbnail) {
                                Spacer(
                                    modifier =
                                        Modifier.matchParentSize()
                                            .clickable(
                                                interactionSource =
                                                    remember { MutableInteractionSource() },
                                                indication = null,
                                                onClick = { viewModel.onClick(expandable) },
                                            )
                                )
                            }
                        }
                    }
                } else {
                    val stlState =
                        rememberMutableSceneTransitionLayoutState(
                            initialScene = cardStyle.toScene(),
                            transitions = Media.Transitions,
                        )
                    LaunchedEffect(cardStyle) {
                        val targetScene = cardStyle.toScene()
                        if (shouldSnapScene()) {
                            stlState.snapTo(targetScene)
                        } else {
                            stlState.setTargetScene(targetScene = targetScene, animationScope = this)
                        }
                    }
                    key(stlState) {
                        SceneTransitionLayout(state = stlState, debugName = "Media Card") {
                            scene(Media.Scenes.Default) {
                                CompositionLocalProvider(LocalCardContentScope provides this) {
                                    CardForeground(
                                        expandable = expandable,
                                        mediaViewModel = mediaViewModel,
                                        cardIndex = cardIndex,
                                        colorScheme = colorScheme,
                                        threeRows = true,
                                        fillHeight = false,
                                    )
                                }
                            }

                            scene(Media.Scenes.Large) {
                                CompositionLocalProvider(LocalCardContentScope provides this) {
                                    CardForeground(
                                        expandable = expandable,
                                        mediaViewModel = mediaViewModel,
                                        cardIndex = cardIndex,
                                        colorScheme = colorScheme,
                                        threeRows = true,
                                        fillHeight = true,
                                    )
                                }
                            }

                            scene(Media.Scenes.Compressed) {
                                CompositionLocalProvider(LocalCardContentScope provides this) {
                                    CardForeground(
                                        expandable = expandable,
                                        mediaViewModel = mediaViewModel,
                                        cardIndex = cardIndex,
                                        colorScheme = colorScheme,
                                        threeRows = false,
                                        fillHeight = false,
                                    )
                                }
                            }

                            scene(Media.Scenes.Compact) {
                                CompositionLocalProvider(LocalCardContentScope provides this) {
                                    CompactCardForeground(
                                        expandable = expandable,
                                        viewModel = viewModel,
                                    )
                                }
                            }

                            scene(Media.Scenes.Thumbnail) {
                                // Thumbnail is album art only, no foreground elements
                                var thumbnailModifier =
                                    Modifier.clickable(onClick = { viewModel.onClick(expandable) })
                                        .height {
                                            when (carouselStyle) {
                                                MediaPresentationStyle.Default ->
                                                    Media.DEFAULT_HEIGHT
                                                // Large is only used for communal, which isn't
                                                // scrollable
                                                MediaPresentationStyle.Large -> Dp.Unspecified
                                                MediaPresentationStyle.Compressed ->
                                                    lerp(
                                                        Media.COMPRESSED_HEIGHT,
                                                        Media.DEFAULT_HEIGHT,
                                                        expansion(),
                                                    )
                                                MediaPresentationStyle.Compact ->
                                                    Media.COMPACT_HEIGHT
                                                else ->
                                                    throw IllegalArgumentException(
                                                        "Invalid carousel presentation"
                                                    )
                                            }.roundToPx()
                                        }
                                if (carouselStyle == MediaPresentationStyle.Compact) {
                                    thumbnailModifier =
                                        thumbnailModifier.then(
                                            Modifier.background(
                                                MaterialTheme.colorScheme.surfaceContainer
                                            )
                                        )
                                }
                                Spacer(modifier = Modifier.fillMaxWidth().then(thumbnailModifier))
                            }
                        }
                    }

                    LaunchedEffect(cardStyle) {
                        launch {
                            if (
                                cardStyle != MediaPresentationStyle.Thumbnail &&
                                    carouselStyle == MediaPresentationStyle.Compressed
                            ) {
                                synchronizeMediaState(
                                    stlState,
                                    expansion,
                                    Media.Scenes.Compressed,
                                    Media.Scenes.Default,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OptionalElement(
    key: ElementKey,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val contentScope = LocalCardContentScope.current
    if (contentScope != null) {
        with(contentScope) { Element(key = key, modifier = modifier, content = content) }
    } else {
        Box(modifier = modifier, content = content)
    }
}

@Composable
private fun rememberAnimatedColorScheme(colorScheme: MediaColorScheme?): AnimatedColorScheme {
    val isActiveProvider = LocalMediaActive.current
    val primaryColor = colorScheme?.primary ?: MaterialTheme.colorScheme.primaryFixed
    val onPrimaryColor = colorScheme?.onPrimary ?: MaterialTheme.colorScheme.onPrimaryFixed
    val backgroundColor = colorScheme?.background ?: MaterialTheme.colorScheme.onSurface
    val animatedPrimary = remember { ColorAnimatable(primaryColor) }
    val animatedOnPrimary = remember { ColorAnimatable(onPrimaryColor) }
    val animatedBackground = remember { ColorAnimatable(backgroundColor) }
    LaunchedEffect(primaryColor) {
        if (animatedPrimary.value != primaryColor) {
            if (isActiveProvider()) {
                animatedPrimary.animateTo(primaryColor)
            } else {
                animatedPrimary.snapTo(primaryColor)
            }
        }
    }
    LaunchedEffect(onPrimaryColor) {
        if (animatedOnPrimary.value != onPrimaryColor) {
            if (isActiveProvider()) {
                animatedOnPrimary.animateTo(onPrimaryColor)
            } else {
                animatedOnPrimary.snapTo(onPrimaryColor)
            }
        }
    }
    LaunchedEffect(backgroundColor) {
        if (animatedBackground.value != backgroundColor) {
            if (isActiveProvider()) {
                animatedBackground.animateTo(backgroundColor)
            } else {
                animatedBackground.snapTo(backgroundColor)
            }
        }
    }

    return remember(animatedPrimary, animatedOnPrimary, animatedBackground) {
        object : AnimatedColorScheme {
            override val primary: Color
                get() = animatedPrimary.value

            override val onPrimary: Color
                get() = animatedOnPrimary.value

            override val background: Color
                get() = animatedBackground.value
        }
    }
}

/**
 * Renders the foreground of a card, including all UI content and the internal "guts".
 *
 * If [threeRows] is `true`, the layout will be organized as three horizontal rows; if `false`, two
 * rows will be used, resulting in a more compact layout.
 *
 * If [fillHeight] is `true`, the card will grow vertically to fill all available space in its
 * parent. If not, it'll only be as tall as needed to show its UI.
 */
@Composable
private fun CardForeground(
    expandable: Expandable,
    mediaViewModel: MediaViewModel,
    cardIndex: Int,
    colorScheme: AnimatedColorScheme,
    threeRows: Boolean,
    fillHeight: Boolean,
    modifier: Modifier = Modifier,
    foregroundAlpha: () -> Float = { 1f },
) {
    val viewModel = mediaViewModel.cards[cardIndex]
    // Can't use a Crossfade composable because of the custom layout logic below. Animate the alpha
    // of the guts (and, indirectly, of the content) from here.
    val gutsAlphaAnimatable = remember { Animatable(0f) }
    val isGutsVisible = viewModel.guts.isVisible
    var isGutsAnimating by remember { mutableStateOf(false) }
    LaunchedEffect(isGutsVisible) {
        val target = if (isGutsVisible) 1f else 0f
        if (gutsAlphaAnimatable.value != target) {
            isGutsAnimating = true
            try {
                gutsAlphaAnimatable.animateTo(target)
            } finally {
                isGutsAnimating = false
            }
        }
    }
    val shouldComposeGuts = isGutsVisible || isGutsAnimating

    // Use a custom layout to measure the content even if the content is being hidden because the
    // internal guts are showing. This is needed because only the content knows the size the of the
    // card and the guts are set to be the same size of the content.
    Layout(
        content = {
            CardForegroundContent(
                expandable = expandable,
                mediaViewModel = mediaViewModel,
                cardIndex = cardIndex,
                threeRows = threeRows,
                fillHeight = fillHeight,
                colorScheme = colorScheme,
                modifier =
                    Modifier.layoutId(Media.LayoutId.CardForeground).graphicsLayer {
                        compositingStrategy = CompositingStrategy.ModulateAlpha
                        alpha = foregroundAlpha() * (1f - gutsAlphaAnimatable.value)
                    },
            )

            if (shouldComposeGuts) {
                CardGuts(
                    viewModel = viewModel.guts,
                    colorScheme = colorScheme,
                    modifier =
                        Modifier.layoutId(Media.LayoutId.CardGuts).graphicsLayer {
                            compositingStrategy = CompositingStrategy.ModulateAlpha
                            alpha = gutsAlphaAnimatable.value
                        },
                )
            }
        },
        modifier = modifier,
    ) { measurables, constraints ->
        val measurableByLayoutId = measurables.byLayoutId<Media.LayoutId>()
        val contentPlaceable =
            measurableByLayoutId[Media.LayoutId.CardForeground]!!.measure(constraints)
        // Guts should always have the exact dimensions as the content, even if we don't show the
        // content.
        val gutsPlaceable =
            measurableByLayoutId[Media.LayoutId.CardGuts]?.measure(
                Constraints.fixed(contentPlaceable.width, contentPlaceable.height)
            )

        layout(contentPlaceable.measuredWidth, contentPlaceable.measuredHeight) {
            // Place content so its modifiers stay active and don't wait for previous pointer events
            // after the switch from guts to content.
            contentPlaceable.place(0, 0)
            if (gutsPlaceable != null && (isGutsVisible || gutsAlphaAnimatable.isRunning)) {
                gutsPlaceable.place(0, 0)
            }
        }
    }
}

@Composable
private fun CardForegroundContent(
    expandable: Expandable,
    mediaViewModel: MediaViewModel,
    cardIndex: Int,
    threeRows: Boolean,
    fillHeight: Boolean,
    colorScheme: AnimatedColorScheme,
    modifier: Modifier = Modifier,
) {
    val viewModel = mediaViewModel.cards[cardIndex]
    Column(
        modifier =
            modifier
                .combinedClickable(
                    onClick = { viewModel.onClick(expandable) },
                    onLongClick = viewModel.onLongClick,
                )
                .semantics { contentDescription = viewModel.contentDescription }
    ) {
        // Always add the first/top row, regardless of presentation style.
        Box(modifier = Modifier.fillMaxWidth()) {
            // Icon.
            OptionalElement(key = Media.Elements.AppIcon, modifier = Modifier) {
                Icon(
                    icon = viewModel.icon,
                    tint = colorScheme.primary,
                    modifier =
                        Modifier.align(Alignment.TopStart)
                            .padding(top = 16.dp, start = 16.dp)
                            .size(24.dp),
                )
            }

            OptionalElement(
                key = Media.Elements.OutputSwitcherButton,
                modifier = Modifier.align(Alignment.TopEnd),
            ) {
                val cardMaxWidth = mediaViewModel.cardMaxWidth
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier =
                        Modifier
                            // Output switcher chip must be limited to at most 40% of the
                            // maximum width of the card.
                            //
                            // This saves the maximum possible width of the card so it can be
                            // referred to by child custom layout code below.
                            //
                            // The assumption is that the row can be as wide as the entire card.
                            .layout { measurable, constraints ->
                                val newMaxWidth = cardMaxWidth.coerceAtLeast(constraints.maxWidth)
                                if (newMaxWidth != mediaViewModel.cardMaxWidth) {
                                    mediaViewModel.cardMaxWidth = newMaxWidth
                                }
                                val placeable = measurable.measure(constraints)

                                layout(placeable.measuredWidth, placeable.measuredHeight) {
                                    placeable.place(0, 0)
                                }
                            },
                ) {
                    AnimatedVisibility(
                        visible = viewModel.deviceSuggestionChip != null,
                        enter = fadeIn(),
                        exit = fadeOut(),
                    ) {
                        rememberLastNonNull(viewModel.deviceSuggestionChip)?.let {
                            DeviceChip(
                                viewModel = it,
                                style =
                                    DeviceChipStyle(
                                        fillColor = Color.Transparent,
                                        contentColor = colorScheme.primary,
                                        borderColor = colorScheme.primary,
                                    ),
                                modifier =
                                    Modifier.fractionalMaxWidth(
                                            containerMaxWidth = cardMaxWidth,
                                            fraction = 0.5f,
                                        )
                                        .sysuiResTag(MediaRes.SUGGESTED_DEVICE_CHIP),
                            )
                        }
                    }

                    DeviceChip(
                        viewModel = viewModel.outputSwitcherChip,
                        style =
                            if (viewModel.outputSwitcherChip.text.isNullOrBlank()) {
                                DeviceChipStyle(
                                    fillColor = Color.Transparent,
                                    contentColor = colorScheme.primary,
                                    borderColor = colorScheme.primary,
                                )
                            } else {
                                DeviceChipStyle(
                                    fillColor = colorScheme.primary,
                                    contentColor = colorScheme.onPrimary,
                                )
                            },
                        modifier =
                            Modifier
                                // The chip must be limited to 40% of the width of the card at
                                // most.
                                //
                                // The underlying assumption is that there'll never be more than
                                // one chip with text and one more icon-only chip.
                                // Only the one with text can ever end up being too wide.
                                .fractionalMaxWidth(
                                    containerMaxWidth = cardMaxWidth,
                                    fraction = 0.4f,
                                )
                                .padding(end = 16.dp)
                                .sysuiResTag(MediaRes.OUTPUT_CHIP),
                    )
                }
            }
        }

        // If the card is taller than necessary to show all the rows, this adds spacing
        // between the top row and the rows below, anchoring the next rows to the bottom
        // of the card.
        if (fillHeight) {
            Spacer(Modifier.weight(1f))
        }

        if (threeRows) {
            // Three row presentation style.
            //
            // Second row.
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp).heightIn(min = 48.dp),
            ) {
                Metadata(
                    title = viewModel.title,
                    subtitle = viewModel.subtitle,
                    isExplicit = viewModel.isExplicit,
                    color = Color.White,
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                    animateSize = true,
                )

                if (viewModel.actionButtonLayout == MediaCardActionButtonLayout.WithPlayPause) {
                    AnimatedVisibility(visible = viewModel.playPauseAction != null) {
                        PlayPauseAction(
                            viewModel = viewModel.playPauseAction,
                            buttonColor = colorScheme.primary,
                            iconColor = colorScheme.onPrimary,
                            buttonCornerRadius = { isPlaying -> if (isPlaying) 16.dp else 48.dp },
                        )
                    }
                } else {
                    Spacer(Modifier.size(width = 0.dp, height = 48.dp))
                }
            }

            // Third row.
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(top = 8.dp, bottom = 8.dp),
                ) {
                    val areActionsVisible =
                        viewModel.actionButtonLayout == MediaCardActionButtonLayout.WithPlayPause
                    Navigation(
                        cardViewModel = viewModel,
                        isSeekBarVisible = true,
                        isLeftActionVisible = areActionsVisible,
                        isRightActionVisible = areActionsVisible,
                        modifier = Modifier.weight(1f),
                    )

                    viewModel.additionalActions.fastForEachIndexed { index, action ->
                        SecondaryAction(
                            viewModel = action,
                            resId = "action$index",
                            element = Media.Elements.additionalActionButton(index),
                        )
                    }
                }
            }
        } else {
            // Two row presentation style.
            //
            // Bottom row.
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
            ) {
                Metadata(
                    title = viewModel.title,
                    subtitle = viewModel.subtitle,
                    isExplicit = viewModel.isExplicit,
                    color = Color.White,
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                    animateSize = true,
                )

                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    val areActionsVisible =
                        viewModel.actionButtonLayout == MediaCardActionButtonLayout.WithPlayPause
                    Navigation(
                        cardViewModel = viewModel,
                        isSeekBarVisible = false,
                        isLeftActionVisible = false,
                        isRightActionVisible = areActionsVisible,
                        modifier = Modifier.padding(end = 8.dp),
                    )

                    if (
                        viewModel.actionButtonLayout
                            is MediaCardActionButtonLayout.SecondaryActionsOnly
                    ) {
                        (viewModel.actionButtonLayout
                                as MediaCardActionButtonLayout.SecondaryActionsOnly)
                            .indicesForCompressed
                            .fastForEach { index ->
                                SecondaryAction(
                                    viewModel = viewModel.additionalActions[index],
                                    resId = "action$index",
                                    element = Media.Elements.additionalActionButton(index),
                                    modifier = Modifier.padding(end = 8.dp),
                                )
                            }
                    }
                }

                if (viewModel.actionButtonLayout == MediaCardActionButtonLayout.WithPlayPause) {
                    AnimatedVisibility(visible = viewModel.playPauseAction != null) {
                        PlayPauseAction(
                            viewModel = viewModel.playPauseAction,
                            buttonColor = colorScheme.primary,
                            iconColor = colorScheme.onPrimary,
                            buttonCornerRadius = { isPlaying -> if (isPlaying) 16.dp else 48.dp },
                        )
                    }
                } else {
                    Spacer(Modifier.size(width = 0.dp, height = 48.dp))
                }
            }
        }
    }
}

/**
 * Renders a simplified version of [CardForeground] that puts everything on a single row and doesn't
 * support the guts.
 */
@Composable
private fun CompactCardForeground(
    expandable: Expandable,
    viewModel: MediaCardViewModel,
    modifier: Modifier = Modifier,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            modifier
                .clickable(onClick = { viewModel.onClick(expandable) })
                .semantics { contentDescription = viewModel.contentDescription }
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .padding(16.dp),
    ) {
        Icon(
            icon = viewModel.icon,
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(24.dp),
        )

        Metadata(
            title = viewModel.title,
            subtitle = viewModel.subtitle,
            isExplicit = viewModel.isExplicit,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )

        SecondaryAction(
            viewModel = viewModel.outputSwitcherChipButton,
            resId = MediaRes.OUTPUT_CHIP,
            element = Media.Elements.OutputSwitcherButton,
            iconColor = MaterialTheme.colorScheme.onSurface,
        )

        val rightAction = viewModel.navigation.right
        if (rightAction !is MediaSecondaryActionViewModel.None) {
            SecondaryAction(
                viewModel = rightAction,
                resId = MediaRes.NEXT_BTN,
                element = Media.Elements.NextButton,
                iconColor = MaterialTheme.colorScheme.onSurface,
            )
        }

        AnimatedVisibility(visible = viewModel.playPauseAction != null) {
            PlayPauseAction(
                viewModel = viewModel.playPauseAction,
                buttonColor = MaterialTheme.colorScheme.primaryContainer,
                iconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                buttonCornerRadius = { isPlaying -> if (isPlaying) 16.dp else 24.dp },
            )
        }
    }
}

/** Renders the background of a card, loading the artwork and showing an overlay on top of it. */
@Composable
private fun CardBackground(
    image: Icon?,
    colorScheme: AnimatedColorScheme,
    modifier: Modifier = Modifier,
) {
    val isActiveProvider = LocalMediaActive.current
    val imageTracker = remember { TransitionAnimTracker(image) }
    if (imageTracker.lastValue != image) {
        imageTracker.animate = Snapshot.withoutReadObservation { isActiveProvider() }
        imageTracker.lastValue = image
    }
    Crossfade(
        targetState = image,
        modifier = modifier,
        animationSpec = if (imageTracker.animate) tween() else snap(),
    ) { imageOrNull ->
        val backgroundImage =
            remember(imageOrNull) { imageOrNull?.let { (it as Icon.Loaded).asImageBitmap() } }
        if (backgroundImage != null) {
            // Loaded art. Read colorScheme.background inside drawWithCache so color animations
            // don't recompose CardBackground and the radial gradient Brush is cached per size/color.
            Image(
                bitmap = backgroundImage,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier =
                    Modifier.fillMaxSize().drawWithCache {
                        val gradientBaseColor = colorScheme.background
                        val radius = max(size.width, size.height) / 2f
                        val overlayBrush =
                            if (image != null && radius > 0f) {
                                Brush.radialGradient(
                                    0f to gradientBaseColor.copy(alpha = 0.65f),
                                    1f to gradientBaseColor.copy(alpha = 0.75f),
                                    center = size.center,
                                    radius = radius,
                                )
                            } else {
                                null
                            }
                        onDrawWithContent {
                            // Draw the content (loaded art).
                            drawContent()
                            if (overlayBrush != null) {
                                drawRect(brush = overlayBrush)
                            }
                        }
                    },
            )
        } else {
            // Placeholder.
            Spacer(Modifier.fillMaxSize().drawBehind { drawRect(colorScheme.background) })
        }
    }
}

private val LocalMediaActive = compositionLocalOf<() -> Boolean> { { true } }

private val LocalCardContentScope = compositionLocalOf<ContentScope?> { null }

private class MediaCardBounds {
    var coordinates: LayoutCoordinates? = null
    var size: Size = Size.Zero
}

private val LocalMediaTouchRippleTrigger =
    compositionLocalOf<((LayoutCoordinates) -> Unit)?> { null }

/**
 * Pre-baked 64x64 pre-tinted soft radial masks for the circular media touch ripple.
 * Precomputing the alpha table once and baking the target RGB directly into each cached 16KB
 * ImageBitmap eliminates ColorFilter shader passes, keeps textures L1-cache resident, and allows
 * ripple animation to update only RenderNode graphicsLayer properties (translation, scale, alpha)
 * with zero per-frame DisplayList re-recording.
 */
private object MediaRippleMasks {
    const val MASK_SIZE = 64
    const val MASK_HALF = MASK_SIZE * 0.5f
    const val RING_INNER_EDGE = 0.32f
    private const val MAX_CACHE_ENTRIES = 8

    class TintedMasks(val fillMask: ImageBitmap, val ringMask: ImageBitmap)

    private val fillAlpha: IntArray by lazy(LazyThreadSafetyMode.NONE) {
        createAlphaTable(isRing = false)
    }
    private val ringAlpha: IntArray by lazy(LazyThreadSafetyMode.NONE) {
        createAlphaTable(isRing = true)
    }

    private val cache = LinkedHashMap<Int, TintedMasks>(MAX_CACHE_ENTRIES + 2)

    fun get(rgb: Int): TintedMasks {
        val key = rgb and 0x00FFFFFF
        cache[key]?.let { return it }
        if (cache.size >= MAX_CACHE_ENTRIES) {
            val iterator = cache.entries.iterator()
            if (iterator.hasNext()) {
                iterator.next()
                iterator.remove()
            }
        }
        return TintedMasks(
                fillMask = createTintedBitmap(fillAlpha, key),
                ringMask = createTintedBitmap(ringAlpha, key),
            )
            .also { cache[key] = it }
    }

    private fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
        val t = ((x - edge0) / (edge1 - edge0)).fastCoerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    private fun createAlphaTable(isRing: Boolean): IntArray {
        val alphas = IntArray(MASK_SIZE * MASK_SIZE)
        val center = (MASK_SIZE - 1) * 0.5f
        for (y in 0 until MASK_SIZE) {
            val dy = y - center
            val rowOffset = y * MASK_SIZE
            for (x in 0 until MASK_SIZE) {
                val dx = x - center
                val d = hypot(dx, dy) / center
                val a =
                    if (d >= 1f) {
                        0f
                    } else if (!isRing) {
                        1f - smoothstep(0.45f, 1f, d)
                    } else {
                        val inner = smoothstep(RING_INNER_EDGE, 0.68f, d)
                        val outer = 1f - smoothstep(0.68f, 1f, d)
                        min(inner, outer)
                    }
                alphas[rowOffset + x] = (a * 255f).fastRoundToInt().coerceIn(0, 255) shl 24
            }
        }
        return alphas
    }

    private fun createTintedBitmap(alphaTable: IntArray, rgb: Int): ImageBitmap {
        val pixels = IntArray(alphaTable.size) { i -> alphaTable[i] or rgb }
        val bitmap = Bitmap.createBitmap(MASK_SIZE, MASK_SIZE, Bitmap.Config.ARGB_8888)
        bitmap.setPixels(pixels, 0, MASK_SIZE, 0, 0, MASK_SIZE, MASK_SIZE)
        bitmap.prepareToDraw()
        return bitmap.asImageBitmap()
    }
}

internal class RippleSlot(initialTintRgb: Int) {
    val progress: Animatable<Float, AnimationVector1D> = Animatable(1f)
    var active: Boolean by mutableStateOf(false)
    var fillActive: Boolean by mutableStateOf(false)
    var centerX: Float = 0f
    var centerY: Float = 0f
    var maxSize: Float = 0f
    var maxCornerDist: Float = 0f
    var tintRgb: Int by mutableIntStateOf(initialTintRgb)
    var generation: Int = 0
    var job: Job? = null
}

internal class MediaTouchRippleController(
    private val coroutineScope: CoroutineScope,
    initialTintRgb: Int,
) {
    val slots: Array<RippleSlot> = Array(POOL_SIZE) { RippleSlot(initialTintRgb) }
    val hasActiveRipple: Boolean
        get() = slots.any { it.active }
    private var nextReuseIndex: Int = 0

    fun prewarmColor(rgb: Int) {
        val key = rgb and 0x00FFFFFF
        MediaRippleMasks.get(key)
        for (slot in slots) {
            if (!slot.active) {
                slot.tintRgb = key
            }
        }
    }

    fun clear() {
        for (slot in slots) {
            slot.generation++
            slot.job?.cancel()
            slot.job = null
            slot.fillActive = false
            slot.active = false
        }
    }

    fun playRipple(
        buttonCoordinates: LayoutCoordinates,
        cardCoordinates: LayoutCoordinates?,
        cardSize: Size,
        tintRgb: Int,
    ) {
        val card = cardCoordinates
        val centerInCard =
            if (card != null && card.isAttached && buttonCoordinates.isAttached) {
                val centerInBtn =
                    Offset(
                        buttonCoordinates.size.width / 2f,
                        buttonCoordinates.size.height / 2f,
                    )
                runCatching { card.localPositionOf(buttonCoordinates, centerInBtn) }
                    .getOrDefault(Offset(cardSize.width / 2f, cardSize.height / 2f))
            } else {
                Offset(cardSize.width / 2f, cardSize.height / 2f)
            }

        val width = if (cardSize.width > 0f) cardSize.width else card?.size?.width?.toFloat() ?: 0f
        val height =
            if (cardSize.height > 0f) cardSize.height else card?.size?.height?.toFloat() ?: 0f
        val maxDx = max(centerInCard.x, width - centerInCard.x)
        val maxDy = max(centerInCard.y, height - centerInCard.y)
        val maxEdgeRadius = max(maxDx, maxDy)
        val maxSize = max(width * 2f, maxEdgeRadius * 2f)
        if (maxSize <= 0f) return

        val slot =
            slots.firstOrNull { !it.active }
                ?: slots[nextReuseIndex].also {
                    nextReuseIndex = (nextReuseIndex + 1) % POOL_SIZE
                }

        slot.job?.cancel()
        val gen = ++slot.generation
        slot.centerX = centerInCard.x
        slot.centerY = centerInCard.y
        slot.maxSize = maxSize
        slot.maxCornerDist = hypot(maxDx, maxDy)
        slot.tintRgb = tintRgb and 0x00FFFFFF
        slot.fillActive = true
        slot.active = true

        slot.job =
            coroutineScope.launch {
                try {
                    slot.progress.snapTo(0f)
                    slot.progress.animateTo(
                        targetValue = 1f,
                        animationSpec =
                            tween(
                                durationMillis = RIPPLE_DURATION_MS,
                                easing = LinearEasing,
                            ),
                    ) {
                        if (value >= 0.6f && slot.fillActive) {
                            slot.fillActive = false
                        }
                    }
                } finally {
                    if (slot.generation == gen) {
                        slot.fillActive = false
                        slot.active = false
                        slot.job = null
                    }
                }
            }
    }

    companion object {
        private const val POOL_SIZE = 2
        private const val RIPPLE_DURATION_MS = 1500
        const val RIPPLE_ALPHA = 100f / 255f
        val STANDARD_EASING = CubicBezierEasing(0.2f, 0f, 0f, 1f)

        fun computeFadeFill(rawProgress: Float): Float {
            if (rawProgress <= 0f || rawProgress >= 0.6f) return 0f
            return 1f - (rawProgress / 0.6f)
        }

        fun computeFadeRing(rawProgress: Float): Float {
            if (rawProgress <= 0f || rawProgress >= 1f) return 0f
            val fadeIn = (rawProgress / 0.1f).fastCoerceIn(0f, 1f)
            val fadeOut =
                if (rawProgress <= 0.3f) {
                    1f
                } else {
                    1f - ((rawProgress - 0.3f) / 0.7f).fastCoerceIn(0f, 1f)
                }
            return min(fadeIn, fadeOut)
        }
    }
}

/** Renders the touch ripple overlay on top of the card background. */
@Composable
private fun MediaTouchRippleOverlay(
    rippleController: MediaTouchRippleController,
    primaryColor: Color,
    modifier: Modifier = Modifier,
) {
    LaunchedEffect(rippleController, primaryColor) {
        rippleController.prewarmColor(primaryColor.toArgb() and 0x00FFFFFF)
    }
    // Card is already clipped by CardCarouselContent (1 card) or roundedMaskClip (2+ cards), so
    // avoid a redundant nested clipToBounds RenderNode here.
    Box(modifier = modifier) {
        for (slot in rippleController.slots) {
            MediaRippleLayer(slot = slot)
        }
    }
}

private val FixedRippleMaskModifier =
    Modifier.layout { measurable, _ ->
        val p =
            measurable.measure(
                Constraints.fixed(MediaRippleMasks.MASK_SIZE, MediaRippleMasks.MASK_SIZE)
            )
        layout(p.width, p.height) { p.place(0, 0) }
    }

@Composable
private fun MediaRippleLayer(slot: RippleSlot) {
    // Center fill layer: permanent warm RenderNode with pre-tinted 64x64 mask; per-frame animation
    // updates only RenderNode scale/translation/alpha with ModulateAlpha (no offscreen FBO, no
    // ColorFilter, no Canvas re-recording, no LayoutNode churn on tap). Gating on slot.fillActive
    // stops reading slot.progress once fadeFill reaches 0 (t >= 0.6) to avoid 72 wasted updates.
    Spacer(
        modifier =
            FixedRippleMaskModifier
                .graphicsLayer {
                    compositingStrategy = CompositingStrategy.ModulateAlpha
                    if (!slot.fillActive) {
                        alpha = 0f
                        scaleX = 1f
                        scaleY = 1f
                        translationX = 0f
                        translationY = 0f
                        return@graphicsLayer
                    }
                    val rawProgress = slot.progress.value
                    val fadeFill = MediaTouchRippleController.computeFadeFill(rawProgress)
                    if (fadeFill <= 0.005f) {
                        alpha = 0f
                        scaleX = 1f
                        scaleY = 1f
                        translationX = 0f
                        translationY = 0f
                        return@graphicsLayer
                    }
                    val easedProgress =
                        MediaTouchRippleController.STANDARD_EASING.transform(rawProgress)
                    val radius = slot.maxSize * easedProgress * 0.5f
                    if (radius <= 0.5f) {
                        alpha = 0f
                        scaleX = 1f
                        scaleY = 1f
                        translationX = 0f
                        translationY = 0f
                        return@graphicsLayer
                    }
                    val blurHalf = (1.25f + (0.5f - 1.25f) * easedProgress) * 0.5f
                    val maxVisibleRadius = radius * 1.25f * (1f + blurHalf)
                    val fadeRing = MediaTouchRippleController.computeFadeRing(rawProgress)
                    val scale = (maxVisibleRadius * 2f) / MediaRippleMasks.MASK_SIZE
                    translationX = slot.centerX - MediaRippleMasks.MASK_HALF
                    translationY = slot.centerY - MediaRippleMasks.MASK_HALF
                    scaleX = scale
                    scaleY = scale
                    alpha =
                        (fadeFill * (1f - 0.35f * fadeRing) *
                                MediaTouchRippleController.RIPPLE_ALPHA)
                            .fastCoerceIn(0f, 1f)
                }
                .drawBehind {
                    drawImage(image = MediaRippleMasks.get(slot.tintRgb).fillMask)
                }
    )

    // Expanding ring layer: permanent warm RenderNode with pre-tinted 64x64 mask.
    Spacer(
        modifier =
            FixedRippleMaskModifier
                .graphicsLayer {
                    compositingStrategy = CompositingStrategy.ModulateAlpha
                    if (!slot.active) {
                        alpha = 0f
                        scaleX = 1f
                        scaleY = 1f
                        translationX = 0f
                        translationY = 0f
                        return@graphicsLayer
                    }
                    val rawProgress = slot.progress.value
                    val fadeRing = MediaTouchRippleController.computeFadeRing(rawProgress)
                    if (fadeRing <= 0.005f) {
                        alpha = 0f
                        scaleX = 1f
                        scaleY = 1f
                        translationX = 0f
                        translationY = 0f
                        return@graphicsLayer
                    }
                    val easedProgress =
                        MediaTouchRippleController.STANDARD_EASING.transform(rawProgress)
                    val radius = slot.maxSize * easedProgress * 0.5f
                    if (radius <= 0.5f) {
                        alpha = 0f
                        scaleX = 1f
                        scaleY = 1f
                        translationX = 0f
                        translationY = 0f
                        return@graphicsLayer
                    }
                    val blurHalf = (1.25f + (0.5f - 1.25f) * easedProgress) * 0.5f
                    val maxVisibleRadius = radius * 1.25f * (1f + blurHalf)
                    if (
                        MediaRippleMasks.RING_INNER_EDGE * maxVisibleRadius >=
                            slot.maxCornerDist
                    ) {
                        alpha = 0f
                        scaleX = 1f
                        scaleY = 1f
                        translationX = 0f
                        translationY = 0f
                        return@graphicsLayer
                    }
                    val scale = (maxVisibleRadius * 2f) / MediaRippleMasks.MASK_SIZE
                    translationX = slot.centerX - MediaRippleMasks.MASK_HALF
                    translationY = slot.centerY - MediaRippleMasks.MASK_HALF
                    scaleX = scale
                    scaleY = scale
                    alpha =
                        (fadeRing * MediaTouchRippleController.RIPPLE_ALPHA).fastCoerceIn(0f, 1f)
                }
                .drawBehind {
                    drawImage(image = MediaRippleMasks.get(slot.tintRgb).ringMask)
                }
    )
}

/**
 * Renders the navigation UI (seek bar and/or previous/next buttons).
 *
 * If [isSeekBarVisible] is `false`, the seek bar will not be included in the layout, even if it
 * would otherwise be showing based on the view-model alone. This is meant for callers to decide
 * whether they'd like to show the seek bar in addition to the prev/next buttons or just show the
 * buttons.
 *
 * If [areActionsVisible] is `false`, the left/right buttons to the left and right of the seek bar
 * will not be included in the layout.
 */
@Composable
private fun Navigation(
    cardViewModel: MediaCardViewModel,
    isSeekBarVisible: Boolean,
    isLeftActionVisible: Boolean,
    isRightActionVisible: Boolean,
    modifier: Modifier = Modifier,
) {
    val isActive = rememberIsMediaActive()
    val lastNavigationRef = remember(cardViewModel) { Ref<MediaNavigationViewModel>() }
    val viewModel =
        if (isActive || lastNavigationRef.value == null) {
            cardViewModel.navigation.also { lastNavigationRef.value = it }
        } else {
            lastNavigationRef.value!!
        }
    when (viewModel) {
        is MediaNavigationViewModel.Showing -> {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = modifier,
            ) {
                if (viewModel.isScrubbing) {
                    TimestampText(viewModel.progressText)
                } else if (
                    !isLeftActionVisible || viewModel.left is MediaSecondaryActionViewModel.None
                ) {
                    Spacer(Modifier.size(width = 16.dp, height = 48.dp))
                } else {
                    SecondaryAction(
                        viewModel = viewModel.left,
                        modifier = Modifier.sysuiResTag(MediaRes.PREV_BTN),
                        element = Media.Elements.PrevButton,
                    )
                }

                if (isSeekBarVisible) {
                    // To allow the seek bar slider to fade in and out, it's tagged as an element.
                    OptionalElement(
                        key = Media.Elements.SeekBarSlider,
                        modifier = Modifier.weight(1f),
                    ) {
                        MediaSeekBar(
                            progress = viewModel.progress,
                            isSquiggly = viewModel.isSquiggly,
                            onScrubChange = viewModel.onScrubChange,
                            onScrubFinished = viewModel.onScrubFinished,
                            contentDescription = viewModel.contentDescription,
                        )
                    }
                }

                if (viewModel.isScrubbing) {
                    TimestampText(viewModel.durationText)
                } else if (
                    !isRightActionVisible || viewModel.right is MediaSecondaryActionViewModel.None
                ) {
                    Spacer(Modifier.size(width = 16.dp, height = 48.dp))
                } else {
                    SecondaryAction(
                        viewModel = viewModel.right,
                        modifier = Modifier.sysuiResTag(MediaRes.NEXT_BTN),
                        element = Media.Elements.NextButton,
                    )
                }
            }
        }

        is MediaNavigationViewModel.Hidden -> {
            if (!isLeftActionVisible || viewModel.left is MediaSecondaryActionViewModel.None) {
                Spacer(Modifier.size(width = 16.dp, height = 48.dp))
            } else {
                SecondaryAction(
                    viewModel = viewModel.left,
                    modifier = Modifier.sysuiResTag(MediaRes.PREV_BTN),
                    element = Media.Elements.PrevButton,
                )
            }
            if (!isRightActionVisible || viewModel.right is MediaSecondaryActionViewModel.None) {
                Spacer(Modifier.size(width = 16.dp, height = 48.dp))
            } else {
                SecondaryAction(
                    viewModel = viewModel.right,
                    modifier = Modifier.sysuiResTag(MediaRes.NEXT_BTN),
                    element = Media.Elements.NextButton,
                )
            }
        }
    }
}

/** Renders the seek bar slider in an isolated scope with stable callbacks. */
@Composable
internal fun MediaSeekBar(
    progress: Float,
    isSquiggly: Boolean,
    onScrubChange: ((Float) -> Unit)?,
    onScrubFinished: ((Offset, Boolean) -> Unit)?,
    contentDescription: String,
    modifier: Modifier = Modifier,
    waveClock: FloatState? = null,
) {
    val colors =
        colors(
            activeTrackColor = Color.White,
            inactiveTrackColor = Color.White.copy(alpha = 0.3f),
            thumbColor = Color.White,
        )
    val interactionSource = remember { MutableInteractionSource() }
    val dragState = remember {
        object {
            var delta = Offset.Zero
            var isDrag = false
            var isDragStartedOnThumb = false
        }
    }
    val isEnabled = onScrubChange != null
    val velocityTracker = remember { VelocityTracker() }
    val context = LocalContext.current
    val flingVelocity =
        remember(context) { ViewConfiguration.get(context).scaledMinimumFlingVelocity * 10 }
    val currentProgress by rememberUpdatedState(progress)
    val currentOnScrubChange by rememberUpdatedState(onScrubChange)
    val currentOnScrubFinished by rememberUpdatedState(onScrubFinished)
    val onValueChangeCallback: (Float) -> Unit =
        remember(dragState) {
            { newProgress ->
                if (!dragState.isDrag || dragState.isDragStartedOnThumb) {
                    currentOnScrubChange?.invoke(newProgress)
                }
            }
        }
    val onValueChangeFinishedCallback: () -> Unit =
        remember(dragState, velocityTracker, flingVelocity) {
            {
                val velocity = velocityTracker.calculateVelocity().x
                if (!dragState.isDrag || dragState.isDragStartedOnThumb) {
                    currentOnScrubFinished?.invoke(
                        dragState.delta,
                        abs(velocity) < abs(flingVelocity),
                    )
                }
                dragState.isDragStartedOnThumb = false
                dragState.isDrag = false
            }
        }
    Slider(
        interactionSource = interactionSource,
        value = progress,
        enabled = isEnabled,
        onValueChange = onValueChangeCallback,
        onValueChangeFinished = onValueChangeFinishedCallback,
        colors = colors,
        thumb = {
            if (isEnabled) {
                SeekBarThumb(
                    interactionSource = interactionSource,
                    colors = colors,
                )
            }
        },
        track = { sliderState ->
            SeekBarTrack(
                sliderState = sliderState,
                isSquiggly = isSquiggly,
                waveClock = waveClock,
                colors = colors,
                isThumbEnabled = isEnabled,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        modifier =
            modifier.fillMaxWidth()
                .thenIf(contentDescription.isNotEmpty()) {
                    Modifier.semantics { stateDescription = contentDescription }
                }
                .pointerInput(Unit) {
                    // Track and report the drag delta to the view-model so it can decide whether
                    // to accept the next onValueChangeFinished or reject it if the drag was overly
                    // vertical.
                    awaitPointerEventScope {
                        var down: PointerInputChange? = null
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)

                            event.changes.forEach { change ->
                                // Feed the velocity tracker to detect flings
                                velocityTracker.addPosition(
                                    change.uptimeMillis,
                                    change.position,
                                )
                            }
                            when (event.type) {
                                PointerEventType.Press -> {
                                    // A new gesture has begun.
                                    // Record the initial down input change.
                                    down = event.changes.last()
                                    dragState.isDrag = false
                                }

                                PointerEventType.Move -> {
                                    // The pointer has moved. If it's the same pointer as the
                                    // latest down, calculate and report the drag delta.
                                    val change = event.changes.last()

                                    if (change.id == down?.id) {
                                        if (!dragState.isDrag) {
                                            val thumbX = size.width * currentProgress
                                            // Add some forgiveness to hit target by 20dp radius
                                            dragState.isDragStartedOnThumb =
                                                abs(down.position.x - thumbX) < 20.dp.toPx()
                                        }
                                        dragState.isDrag = true
                                        if (dragState.isDragStartedOnThumb) {
                                            dragState.delta = change.position - down.position
                                        }
                                    }
                                }
                            }
                        }
                    }
                },
    )
}

/** Renders the thumb of the seek bar. */
@Composable
private fun SeekBarThumb(
    interactionSource: MutableInteractionSource,
    colors: SliderColors,
    modifier: Modifier = Modifier,
) {
    Spacer(
        modifier
            .size(width = 4.dp, height = 16.dp)
            .hoverable(interactionSource = interactionSource)
            .background(color = colors.thumbColor, shape = RoundedCornerShape(16.dp))
    )
}

/**
 * Renders the track of the seek bar.
 *
 * If [isSquiggly] is `true`, the part to the left of the thumb will animate a squiggly line that
 * oscillates up and down. The [waveLength] and [amplitude] control the geometry of the squiggle and
 * the [waveSpeedDpPerSec] controls the speed by which it seems to "move" horizontally.
 */
@Composable
private fun SeekBarTrack(
    sliderState: SliderState,
    isSquiggly: Boolean,
    waveClock: FloatState?,
    colors: SliderColors,
    isThumbEnabled: Boolean,
    modifier: Modifier = Modifier,
    waveLength: Dp = 20.dp,
    amplitude: Dp = 3.dp,
    waveSpeedDpPerSec: Dp = 8.dp,
) {
    val isActive = rememberIsMediaActive()
    val isActiveProvider = LocalMediaActive.current
    // Animating the amplitude allows the squiggle to gradually grow to its full height or shrink
    // back to a flat line as needed. Snap immediately when inactive so closed-shade state changes
    // don't queue animations onto the first pull-down.
    val targetAmplitude = if (isSquiggly) amplitude else 0.dp
    val animatedAmplitudeState = remember { Animatable(targetAmplitude, Dp.VectorConverter) }
    LaunchedEffect(targetAmplitude) {
        if (animatedAmplitudeState.value != targetAmplitude) {
            if (isActiveProvider()) {
                animatedAmplitudeState.animateTo(
                    targetValue = targetAmplitude,
                    animationSpec = tween(durationMillis = 200),
                )
            } else {
                animatedAmplitudeState.snapTo(targetAmplitude)
            }
        }
    }

    // An always-visible overlay can supply a slower clock in seconds. Keep both clocks out of
    // composition so only the wave layer has to move.
    val period = waveLength / waveSpeedDpPerSec
    val waveOffset =
        if (waveClock != null) {
            remember(waveClock, period) { derivedStateOf { (waveClock.floatValue / period) % 1f } }
        } else {
            val offset = remember { Animatable(0f) }
            LaunchedEffect(isSquiggly, isActive, period) {
                if (isSquiggly && isActive) {
                    offset.snapTo(0f)
                    offset.animateTo(
                        targetValue = 1f,
                        animationSpec =
                            infiniteRepeatable(
                                animation =
                                    tween(
                                        durationMillis = (1000 * period).toInt(),
                                        easing = LinearEasing,
                                    ),
                                repeatMode = RepeatMode.Restart,
                            ),
                    )
                }
            }
            offset.asState()
        }

    val density = LocalDensity.current
    val trackStrokeWidthPx = remember(density) { with(density) { 2.dp.toPx() } }
    val trackStroke =
        remember(trackStrokeWidthPx) {
            Stroke(width = trackStrokeWidthPx, cap = StrokeCap.Round)
        }
    val waveLengthPx = remember(density, waveLength) { with(density) { waveLength.toPx() } }
    val halfWaveLengthPx = waveLengthPx * 0.5f

    if (isThumbEnabled) {
        val trackHeight = amplitude * 2 + 4.dp
        val extraWidthPx = waveLengthPx.fastRoundToInt() + 2
        val maxAmplitudePx = remember(density, amplitude) { with(density) { amplitude.toPx() } }
        val flatThresholdDp = amplitude * 0.05f
        val showFlatActiveLineState =
            remember(animatedAmplitudeState, flatThresholdDp) {
                derivedStateOf { animatedAmplitudeState.value <= flatThresholdDp }
            }
        Box(
            modifier =
                modifier
                    .height(trackHeight)
                    .drawBehind {
                        val centerY = size.height * 0.5f
                        val thumbPositionPx = size.width * sliderState.value
                        drawLine(
                            color = colors.inactiveTrackColor,
                            start = Offset(thumbPositionPx, centerY),
                            end = Offset(size.width, centerY),
                            strokeWidth = trackStrokeWidthPx,
                            cap = StrokeCap.Round,
                        )
                        if (showFlatActiveLineState.value && thumbPositionPx > 0f) {
                            drawLine(
                                color = colors.activeTrackColor,
                                start = Offset(0f, centerY),
                                end = Offset(thumbPositionPx, centerY),
                                strokeWidth = trackStrokeWidthPx,
                                cap = StrokeCap.Round,
                            )
                        }
                    }
        ) {
            // Clip the active wave to [0, thumbPositionPx]. Invalidates only when sliderState.value
            // ticks (every 500ms or while scrubbing), never on the 120Hz wave-offset tick.
            Box(
                modifier =
                    Modifier.fillMaxSize().drawWithContent {
                        val thumbPositionPx = size.width * sliderState.value
                        if (thumbPositionPx > 0f) {
                            clipRect(
                                left = 0f,
                                top = 0f,
                                right = thumbPositionPx,
                                bottom = size.height,
                            ) {
                                this@drawWithContent.drawContent()
                            }
                        }
                    }
            ) {
                // Pre-rasterized static periodic wave: rasterized ONCE into a small cached
                // ImageBitmap so both play/pause scaleY morph and 120Hz translationX scroll draw
                // a single textured quad with zero Vulkan path tessellation or CTM cache misses.
                Spacer(
                    modifier =
                        Modifier.layout { measurable, constraints ->
                                val baseW = if (constraints.hasBoundedWidth) constraints.maxWidth else 0
                                val h = if (constraints.hasBoundedHeight) constraints.maxHeight else 0
                                val w = (baseW + extraWidthPx).coerceAtLeast(0)
                                val p = measurable.measure(Constraints.fixed(w, h))
                                layout(baseW, h) { p.place(0, 0) }
                            }
                            .graphicsLayer {
                                compositingStrategy = CompositingStrategy.ModulateAlpha
                                val ampRatio =
                                    if (maxAmplitudePx > 0f) {
                                        (animatedAmplitudeState.value.toPx() / maxAmplitudePx)
                                            .fastCoerceIn(0f, 1f)
                                    } else {
                                        0f
                                    }
                                if (ampRatio <= 0.05f) {
                                    alpha = 0f
                                    translationX = 0f
                                    scaleY = 1f
                                } else {
                                    alpha = 1f
                                    translationX = -waveLengthPx * waveOffset.value
                                    scaleY = ampRatio
                                }
                            }
                            .drawWithCache {
                                val bmpW = size.width.fastRoundToInt()
                                val bmpH = size.height.fastRoundToInt()
                                if (
                                    bmpW <= 0 ||
                                        bmpH <= 0 ||
                                        maxAmplitudePx <= 0.01f ||
                                        halfWaveLengthPx <= 0f
                                ) {
                                    onDrawBehind {}
                                } else {
                                    val centerY = bmpH * 0.5f
                                    val halfWaveCount = (bmpW / halfWaveLengthPx).toInt() + 2
                                    val androidPath =
                                        android.graphics.Path().apply {
                                            moveTo(0f, centerY)
                                            for (index in 0 until halfWaveCount) {
                                                rQuadTo(
                                                    halfWaveLengthPx * 0.5f,
                                                    if (index % 2 == 0) {
                                                        -maxAmplitudePx
                                                    } else {
                                                        maxAmplitudePx
                                                    },
                                                    halfWaveLengthPx,
                                                    0f,
                                                )
                                            }
                                        }
                                    val paint =
                                        android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
                                            .apply {
                                                style = android.graphics.Paint.Style.STROKE
                                                strokeWidth = trackStrokeWidthPx
                                                strokeCap = android.graphics.Paint.Cap.ROUND
                                                color = colors.activeTrackColor.toArgb()
                                            }
                                    val bitmap =
                                        Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
                                    android.graphics.Canvas(bitmap).drawPath(androidPath, paint)
                                    bitmap.prepareToDraw()
                                    val waveBitmap = bitmap.asImageBitmap()
                                    onDrawBehind { drawImage(image = waveBitmap) }
                                }
                            }
                )
            }
        }
        return
    }

    val path = remember { Path() }

    // Non-scrubbable tracks (no thumb) taper amplitude near the progress point; render in an
    // isolated graphicsLayer so invalidations stay local to the track.
    Canvas(modifier = modifier.graphicsLayer()) {
        val thumbPositionPx = size.width * sliderState.value
        val animatedAmplitudePx = animatedAmplitudeState.value.toPx()
        if (animatedAmplitudePx <= 0.01f) {
            drawLine(
                color = colors.inactiveTrackColor,
                start = Offset(0f, 0f),
                end = Offset(size.width, 0f),
                strokeWidth = trackStrokeWidthPx,
                cap = StrokeCap.Round,
            )
            if (thumbPositionPx > 0f) {
                drawLine(
                    color = colors.activeTrackColor,
                    start = Offset(0f, 0f),
                    end = Offset(thumbPositionPx, 0f),
                    strokeWidth = trackStrokeWidthPx,
                    cap = StrokeCap.Round,
                )
            }
            return@Canvas
        }

        val amplitudePx = amplitude.toPx()
        val offsetPx = waveLengthPx * waveOffset.value
        val pathMaxWidth = size.width + waveLengthPx
        val halfWaveCount = (pathMaxWidth / halfWaveLengthPx).toInt()

        var currentX = 0f
        path.reset()
        path.apply {
            repeat(halfWaveCount + 3) { index ->
                val centerX = currentX + (halfWaveLengthPx / 2)
                val posDiff = centerX - (offsetPx + thumbPositionPx)
                val transitionRatio =
                    when {
                        posDiff <= 0 -> 1f // Active part
                        posDiff < waveLengthPx ->
                            1f - (posDiff / waveLengthPx) // Active -> Inactive
                        else -> 0f // Inactive part (flat)
                    }
                val calculatedAmplitude = animatedAmplitudePx * transitionRatio

                relativeQuadraticTo(
                    dx1 = halfWaveLengthPx / 2,
                    dy1 = if (index % 2 == 0) -calculatedAmplitude else calculatedAmplitude,
                    dx2 = halfWaveLengthPx,
                    dy2 = 0f,
                )

                currentX += halfWaveLengthPx
            }
        }

        translate(left = -offsetPx, top = 0f) {
            clipRect(
                left = offsetPx,
                top = -amplitudePx * 2,
                right = size.width + offsetPx,
                bottom = amplitudePx * 2,
            ) {
                drawPath(
                    path = path,
                    color = colors.inactiveTrackColor,
                    style = trackStroke,
                )
            }

            clipRect(
                left = offsetPx,
                top = -amplitudePx * 2,
                right = thumbPositionPx + offsetPx,
                bottom = amplitudePx * 2,
            ) {
                drawPath(
                    path = path,
                    color = colors.activeTrackColor,
                    style = trackStroke,
                )
            }
        }
    }
}

/** Renders the internal "guts" of a card. */
@Composable
private fun CardGuts(
    viewModel: MediaCardGutsViewModel,
    colorScheme: AnimatedColorScheme,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier =
            modifier.pointerInput(Unit) {
                detectTapGestures(onTap = {}, onLongPress = { viewModel.onLongClick() })
            }
    ) {
        // Settings button.
        Icon(
            icon = checkNotNull(viewModel.settingsButton.icon),
            modifier =
                Modifier.align(Alignment.TopEnd).padding(top = 16.dp, end = 16.dp).clickable {
                    viewModel.settingsButton.onClick()
                },
            tint = Color.White,
        )

        //  Content.
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier =
                Modifier.align(Alignment.Center)
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 32.dp, top = 16.dp),
        ) {
            Text(
                text = viewModel.text,
                color = Color.White,
                style = MaterialTheme.typography.labelMedium,
                fontSize = 14.sp,
                textAlign = TextAlign.Center,
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PlatformButton(
                    onClick = viewModel.primaryAction.onClick,
                    modifier = Modifier.sysuiResTag(MediaRes.HIDE_BTN),
                    colors = ButtonDefaults.buttonColors(containerColor = colorScheme.primary),
                ) {
                    Text(
                        text = checkNotNull(viewModel.primaryAction.text),
                        color = colorScheme.onPrimary,
                        style = MaterialTheme.typography.labelMedium,
                        fontSize = 14.sp,
                    )
                }

                viewModel.secondaryAction?.let { button ->
                    PlatformOutlinedButton(
                        onClick = button.onClick,
                        border = BorderStroke(width = 1.dp, color = colorScheme.primary),
                    ) {
                        Text(
                            text = checkNotNull(button.text),
                            color = Color.White,
                            style = MaterialTheme.typography.labelMedium,
                            fontSize = 14.sp,
                        )
                    }
                }
            }
        }
    }
}

/** Renders the metadata labels of a track. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Metadata(
    title: String,
    subtitle: String,
    isExplicit: Boolean,
    color: Color,
    modifier: Modifier = Modifier,
    animateSize: Boolean = false,
) {
    // This element can be animated when switching between scenes inside a media card.
    val isActiveProvider = LocalMediaActive.current
    val targetLabel = title to subtitle
    val labelTracker = remember { TransitionAnimTracker(targetLabel, animate = true) }
    if (labelTracker.lastValue != targetLabel) {
        labelTracker.animate = Snapshot.withoutReadObservation { isActiveProvider() }
        labelTracker.lastValue = targetLabel
    }
    val elementModifier =
        if (animateSize) {
            modifier.animateContentSize(
                animationSpec = if (labelTracker.animate) MetadataSizeAnimSpec else snap()
            )
        } else {
            modifier
        }
    OptionalElement(key = Media.Elements.Metadata, modifier = elementModifier) {
        // When the title and/or subtitle change, crossfade between the old and the new.
        Crossfade(
            targetState = targetLabel,
            animationSpec = if (labelTracker.animate) tween() else snap(),
            label = "Labels.crossfade",
        ) { (title, subtitle)
            ->
            Column {
                Text(
                    text = title,
                    modifier = Modifier.sysuiResTag(MediaRes.TITLE),
                    style = MaterialTheme.typography.titleMediumEmphasized,
                    color = color,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isExplicit) {
                        Icon(
                            icon =
                                Icon.Resource(
                                    resId = R.drawable.ic_media_explicit_indicator,
                                    contentDescription = null,
                                ),
                            modifier =
                                Modifier.sysuiResTag(MediaRes.EXPLICIT_INDICATOR)
                                    .padding(end = 8.dp)
                                    .size(13.dp),
                            tint = color,
                        )
                    }

                    Text(
                        text = subtitle,
                        modifier = Modifier.sysuiResTag(MediaRes.ARTIST),
                        style = MaterialTheme.typography.bodyMedium,
                        color = color,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun DeviceChip(
    viewModel: MediaDeviceChipViewModel,
    style: DeviceChipStyle,
    modifier: Modifier = Modifier,
) {
    // For accessibility reasons, the touch area for the chip needs to be at least 48dp in height.
    // At the same time, the rounded corner chip should only be as tall as it needs to be to contain
    // its contents and look like a nice design; also, the ripple effect should only be shown within
    // the bounds of the chip.
    //
    // This is achieved by sharing this InteractionSource between the outer and inner composables.
    //
    // The outer composable hosts that clickable that writes user events into the InteractionSource.
    // The inner composable consumes the user events from the InteractionSource and feeds them into
    // its indication.
    val clickInteractionSource = remember { MutableInteractionSource() }
    val expandable = remember { Expandable() }
    Box(
        modifier =
            modifier
                .padding(top = 16.dp, bottom = 0.dp)
                .heightIn(min = 48.dp)
                .clickable(interactionSource = clickInteractionSource, indication = null) {
                    viewModel.onClick(expandable)
                }
                .clearAndSetSemantics {
                    contentDescription = viewModel.text?.toString() ?: viewModel.defaultDescription
                }
    ) {
        Expandable(
            expandable = expandable,
            controller =
                rememberExpandableController(
                    color = style.fillColor,
                    shape = RoundedCornerShape(12.dp),
                ),
            useModifierBasedImplementation = false,
            defaultMinSize = false,
            modifier = Modifier.wrapContentSize(),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier =
                    Modifier.clip(RoundedCornerShape(12.dp))
                        .background(style.fillColor)
                        .thenIf(style.borderColor != null) {
                            Modifier.border(
                                width = 1.dp,
                                color = style.borderColor!!,
                                shape = RoundedCornerShape(12.dp),
                            )
                        }
                        .indication(clickInteractionSource, ripple())
                        .padding(horizontal = 8.dp, vertical = 4.dp),
            ) {
                if (viewModel.isConnecting) {
                    CircularProgressIndicator(
                        color = style.contentColor,
                        modifier = Modifier.size(12.dp),
                        strokeWidth = 1.dp,
                    )
                } else {
                    Icon(
                        icon = viewModel.icon,
                        tint = style.contentColor,
                        modifier = Modifier.size(16.dp),
                    )
                }
                AnimatedVisibility(visible = viewModel.text != null) {
                    rememberLastNonNull(viewModel.text)?.let {
                        Text(
                            text = it.toString(),
                            style = MaterialTheme.typography.labelMedium,
                            color = style.contentColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )
                    }
                }
            }
        }
    }
}

/** Renders the primary action of media controls: the play/pause button. */
@Composable
private fun PlayPauseAction(
    viewModel: MediaPlayPauseActionViewModel?,
    buttonColor: Color,
    iconColor: Color,
    buttonCornerRadius: (isPlaying: Boolean) -> Dp,
    modifier: Modifier = Modifier,
) {
    if (viewModel == null) return

    val isActiveProvider = LocalMediaActive.current
    val buttonSize = DpSize(width = 72.dp, height = 48.dp)
    val targetCornerRadius =
        buttonCornerRadius(viewModel.state != MediaSessionState.Paused)
            .coerceAtMost(buttonSize.height / 2)
    val cornerRadiusState = remember { Animatable(targetCornerRadius, Dp.VectorConverter) }
    LaunchedEffect(targetCornerRadius) {
        if (cornerRadiusState.value != targetCornerRadius) {
            if (isActiveProvider()) {
                cornerRadiusState.animateTo(
                    targetValue = targetCornerRadius,
                    animationSpec = tween(durationMillis = 200),
                )
            } else {
                cornerRadiusState.snapTo(targetCornerRadius)
            }
        }
    }
    val buttonShape =
        remember(cornerRadiusState) {
            RoundedCornerShape(
                object : CornerSize {
                    override fun toPx(shapeSize: Size, density: Density): Float {
                        return with(density) { cornerRadiusState.value.toPx() }
                    }
                }
            )
        }

    val scaleAnimatable = remember { Animatable(1.0f) }
    val scope = rememberCoroutineScope()
    val rippleTrigger = LocalMediaTouchRippleTrigger.current
    val buttonCoordinates = remember { Ref<LayoutCoordinates>() }

    // This element can be animated when switching between scenes inside a media card.
    OptionalElement(key = Media.Elements.PlayPauseButton, modifier = modifier) {
        CompositionLocalProvider(LocalRippleConfiguration provides null) {
            PlatformButton(
                onClick = {
                    if (viewModel.onClick != null) {
                        buttonCoordinates.value?.let { coords ->
                            rippleTrigger?.invoke(coords)
                        }
                        viewModel.onClick.invoke()
                        scope.launch {
                            scaleAnimatable.animateTo(
                                targetValue = 1.125f,
                                animationSpec = tween(durationMillis = 250),
                            )
                            scaleAnimatable.animateTo(
                                targetValue = 1.0f,
                                animationSpec = tween(durationMillis = 250),
                            )
                        }
                    }
                },
                enabled = viewModel.onClick != null,
                colors = ButtonDefaults.buttonColors(containerColor = buttonColor),
                shape = buttonShape,
                modifier =
                    Modifier.size(buttonSize)
                        .onPlaced { buttonCoordinates.value = it }
                        .graphicsLayer {
                            val s = scaleAnimatable.value
                            scaleX = s
                            scaleY = s
                        },
            ) {
                when (viewModel.state) {
                    is MediaSessionState.Playing,
                    is MediaSessionState.Paused -> {
                        val painterOrNull =
                            when (viewModel.icon) {
                                is Icon.Resource ->
                                    rememberAnimatedVectorPainter(
                                        animatedImageVector =
                                            AnimatedImageVector.animatedVectorResource(
                                                id = viewModel.icon.resId
                                            ),
                                        atEnd = viewModel.state == MediaSessionState.Playing,
                                    )
                                is Icon.Loaded -> rememberDrawablePainter(viewModel.icon.drawable)
                                null -> null
                            }
                        painterOrNull?.let { painter ->
                            Icon(
                                painter = painter,
                                contentDescription = viewModel.icon?.contentDescription?.load(),
                                tint = iconColor,
                                modifier = Modifier.size(24.dp).sysuiResTag(MediaRes.PLAY_PAUSE_BTN),
                            )
                        }
                    }
                    is MediaSessionState.Buffering -> {
                        CircularProgressIndicator(color = iconColor, modifier = Modifier.size(24.dp))
                    }
                }
            }
        }
    }
}

/**
 * Renders an icon button for an action that's not the play/pause action.
 *
 * If [element] is provided, the secondary action element will be able to animate when switching
 * between scenes inside a media card.
 */
@Composable
private fun SecondaryAction(
    viewModel: MediaSecondaryActionViewModel,
    modifier: Modifier = Modifier,
    resId: String = MediaRes.EMPTY_STRING,
    element: ElementKey? = null,
    iconColor: Color = Color.White,
) {
    if (viewModel !is MediaSecondaryActionViewModel.None && element != null) {
        OptionalElement(key = element, modifier = modifier) {
            SecondaryActionContent(viewModel = viewModel, iconColor = iconColor, resId = resId)
        }
    } else {
        SecondaryActionContent(
            viewModel = viewModel,
            iconColor = iconColor,
            resId = resId,
            modifier = modifier,
        )
    }
}

/** The content of a [SecondaryAction]. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SecondaryActionContent(
    viewModel: MediaSecondaryActionViewModel,
    iconColor: Color,
    resId: String,
    modifier: Modifier = Modifier,
) {
    val rippleTrigger = LocalMediaTouchRippleTrigger.current
    val buttonCoordinates = remember { Ref<LayoutCoordinates>() }
    val sharedModifier =
        modifier
            .size(48.dp)
            .onPlaced { buttonCoordinates.value = it }
            .padding(13.dp)
    when (viewModel) {
        is MediaSecondaryActionViewModel.Action ->
            CompositionLocalProvider(LocalRippleConfiguration provides null) {
		        when (viewModel.icon) {
		            is Icon.Resource ->
		                PlatformIconButton(
		                    onClick = {
		                        if (viewModel.onClick != null) {
		                            buttonCoordinates.value?.let { coords ->
		                                rippleTrigger?.invoke(coords)
		                            }
		                            viewModel.onClick.invoke()
		                        }
		                    },
		                    modifier = sharedModifier.sysuiResTag(resId),
		                    enabled = viewModel.onClick != null,
		                    shape = RectangleShape,
		                    colors = IconButtonDefaults.iconButtonColors(contentColor = iconColor),
		                    iconResource = viewModel.icon.resId,
		                    contentDescription = viewModel.icon.contentDescription?.load(),
		                )

		            is Icon.Loaded ->
		                PlatformIconButton(
		                    onClick = {
		                        if (viewModel.onClick != null) {
		                            buttonCoordinates.value?.let { coords ->
		                                rippleTrigger?.invoke(coords)
		                            }
		                            viewModel.onClick.invoke()
		                        }
		                    },
		                    modifier = sharedModifier.sysuiResTag(resId),
		                    enabled = viewModel.onClick != null,
		                    shape = RectangleShape,
		                    colors = IconButtonDefaults.iconButtonColors(contentColor = iconColor),
		                    iconDrawable = viewModel.icon.drawable,
		                    contentDescription = viewModel.icon.contentDescription?.load(),
		                )
		        }
            }

        is MediaSecondaryActionViewModel.ReserveSpace -> Spacer(modifier = sharedModifier)

        is MediaSecondaryActionViewModel.None -> Unit
    }
}

@Composable
private fun TimestampText(text: String) {
    Text(
        text = text,
        modifier = Modifier.widthIn(min = 48.dp).padding(4.dp),
        color = Color.White,
        style = MaterialTheme.typography.labelMedium,
        fontSize = 12.sp,
        textAlign = TextAlign.Center,
        maxLines = 1,
    )
}

/**
 * Renders the revealed content on the sides of the horizontal pager.
 *
 * @param revealAmount A callback that can return the amount of revealing done. This value will be
 *   in a range slightly larger than `-1` to `+1` where `1` is fully revealed on the left-hand side,
 *   `-1` is fully revealed on the right-hand side, and `0` is not revealed at all. Numbers lower
 *   than `-1` or greater than `1` are possible when the overscroll effect adds additional pixels of
 *   offset.
 */
@Composable
private fun RevealedContent(
    viewModel: MediaSettingsButtonViewModel,
    revealAmount: () -> Float,
    modifier: Modifier = Modifier,
) {
    val horizontalPadding = 18.dp

    // This custom layout's purpose is only to place the icon in the center of the revealed content,
    // taking into account the amount of reveal.
    Layout(
        content = {
            Icon(
                icon = viewModel.icon,
                modifier =
                    Modifier.layoutId(Media.LayoutId.CardRevealedContent)
                        .graphicsLayer {
                            compositingStrategy = CompositingStrategy.ModulateAlpha
                            val reveal = revealAmount()
                            val revealAlpha =
                                if (reveal.isNaN()) 0f else abs(reveal).fastCoerceIn(0f, 1f)
                            alpha = revealAlpha
                            rotationZ = if (reveal.isNaN()) 0f else reveal * 90f
                        }
                        .background(
                            color = MaterialTheme.colorScheme.surface,
                            shape = CircleShape,
                        )
                        .size(48.dp)
                        .padding(12.dp)
                        .clickable { viewModel.onClick() },
                tint = MaterialTheme.colorScheme.onSurface,
            )
        },
        modifier = modifier,
    ) { measurables, constraints ->
        val placeable =
            measurables.singleton(Media.LayoutId.CardRevealedContent).measure(constraints)

        val totalWidth =
            min(horizontalPadding.roundToPx() * 2 + placeable.measuredWidth, constraints.maxWidth)

        layout(totalWidth, constraints.maxHeight) {
            coordinates?.size?.let { size ->
                val reveal = revealAmount()
                val x =
                    if (reveal >= 0f) {
                        ((size.width * abs(reveal)) - placeable.measuredWidth) / 2
                    } else {
                        size.width * (1 - abs(reveal) / 2) - placeable.measuredWidth / 2
                    }

                placeable.place(
                    x = x.fastRoundToInt(),
                    y = (size.height - placeable.measuredHeight) / 2,
                )
            }
        }
    }
}

/** Enumerates all supported media presentation styles. */
enum class MediaPresentationStyle {
    /** The "normal" 3-row carousel look. */
    Default,
    /** Similar to [Default] but with full height. Used in communal hub. */
    Large,
    /** Similar to [Default] but not as tall (2-row carousel look). */
    Compressed,
    /** A special single-row treatment that fits nicely in quick settings. */
    Compact,
    /** A minimal, non-interactive layout. Used for secondary cards in carousel view */
    Thumbnail,
}

data class MediaUiBehavior(
    val isCarouselDismissible: Boolean = true,
    /** If false, carousel will not be scrollable and will only show the first item */
    val isCarouselScrollingEnabled: Boolean = true,
    val carouselVisibility: MediaCarouselVisibility = MediaCarouselVisibility.WhenNotEmpty,
    /** If false, carousel visibility will fade without animating its measured height. */
    val isCarouselSizeAnimationEnabled: Boolean = true,
    /** Checked when deciding whether an overscroll swipe should dismiss the carousel. */
    val isCarouselDismissFalseTouch: (() -> Boolean)? = null,
)

@Stable
private interface AnimatedColorScheme {
    val primary: Color
    val onPrimary: Color
    val background: Color
}

private object MediaRes {
    const val EMPTY_STRING = ""
    const val BACKGROUND = "album_art"
    const val TOUCH_RIPPLE_VIEW = "touch_ripple_view"
    const val PLAY_PAUSE_BTN = "actionPlayPause"
    const val NEXT_BTN = "actionNext"
    const val PREV_BTN = "actionPrev"
    const val MEDIA_CAROUSEL_SCROLLER = "media_carousel_scroller"
    const val MEDIA_CAROUSEL = "media_carousel"
    const val MEDIA_CONTROLS = "qs_media_controls"
    const val OUTPUT_CHIP = "media_seamless"
    const val SUGGESTED_DEVICE_CHIP = "device_suggestion_button"
    const val TITLE = "header_title"
    const val ARTIST = "header_artist"
    const val EXPLICIT_INDICATOR = "media_explicit_indicator"
    const val HIDE_BTN = "dismiss"
}

object Media {

    /**
     * Scenes.
     *
     * The implementation uses a [SceneTransitionLayout] to smoothly animate transitions between
     * different card layouts. Each card layout is identified as its own "scene" and the STL
     * framework takes care of animating the layouts and their elements as the card morphs between
     * scenes.
     */
    object Scenes {
        /** The "normal" 3-row carousel look. */
        val Default = SceneKey("default")
        /** Similar to [Default] but with full height. Used in communal hub. */
        val Large = SceneKey("large")
        /** Similar to [Default] but not as tall (2-row carousel look). */
        val Compressed = SceneKey("compressed")
        /** A special single-row treatment that fits nicely in quick settings. */
        val Compact = SceneKey("compact")
        /** A minimal, non-interactive layout. Used for secondary cards in carousel view */
        val Thumbnail = SceneKey("thumbnail")
    }

    private fun TransitionBuilder.fadeAll() {
        fade(Elements.AppIcon)
        fade(Elements.PlayPauseButton)
        fade(Elements.Metadata)
        fade(Elements.PrevButton)
        fade(Elements.NextButton)
        fade(Elements.SeekBarSlider)
        fade(Elements.OutputSwitcherButton)
        for (i in 0..5) {
            fade(Elements.additionalActionButton(i))
        }
    }

    /** Definitions of how scene changes are transition-animated. */
    val Transitions = transitions {
        from(Scenes.Default, to = Scenes.Compact) {}
        from(Scenes.Default, to = Scenes.Large) {}
        from(Scenes.Default, to = Scenes.Compressed) { fade(Elements.SeekBarSlider) }
        from(Scenes.Compressed, to = Scenes.Default) {
            fractionRange(start = 0.35f) {
                fade(Elements.SeekBarSlider)
                fade(Elements.PrevButton)
                for (i in 0..5) {
                    fade(Elements.additionalActionButton(i))
                }
            }
        }
        from(Scenes.Compact, to = Scenes.Compressed) { fade(Elements.SeekBarSlider) }
        from(Scenes.Thumbnail, to = Scenes.Default) { fadeAll() }
        from(Scenes.Thumbnail, to = Scenes.Compact) { fadeAll() }
        from(Scenes.Thumbnail, to = Scenes.Large) { fadeAll() }
        from(Scenes.Thumbnail, to = Scenes.Compressed) { fadeAll() }
    }

    /**
     * Element keys.
     *
     * Composables that are wrapped in [ContentScope.Element] with one of these as their `key`
     * parameter will automatically be picked up by the STL transition animation framework and will
     * be animated from their bounds in the original scene to their bounds in the destination scene.
     *
     * In addition, tagging such elements with a key allows developers to customize the transition
     * animations even further.
     */
    object Elements {
        val AppIcon = ElementKey("app_icon")
        val PlayPauseButton = ElementKey("play_pause")
        val Metadata = ElementKey("metadata")
        val PrevButton = ElementKey("prev")
        val NextButton = ElementKey("next")
        val SeekBarSlider = ElementKey("seek_bar_slider")
        val OutputSwitcherButton = ElementKey("output_switcher")
        val MediaCarousel =
            ElementKey(
                "media_carousel",
                contentPicker = QuickSettings.SharedQsMediaContentPicker,
            )

        fun additionalActionButton(index: Int): ElementKey {
            val name = "additional_action_$index"
            return ElementKey(debugName = name, identity = name)
        }
    }

    enum class LayoutId {
        CardForeground,
        CardGuts,
        CardRevealedContent,
    }

    enum class Location {
        QS,
        SHADE,
        LOCKSCREEN,
        COMMUNAL_HUB,
        STATUS_BAR_POPUP,
    }

    const val TAG = "Media"
    val DEBUG = Log.isLoggable(TAG, Log.DEBUG)
    val DEFAULT_HEIGHT = 176.dp
    val COMPRESSED_HEIGHT = 128.dp
    val COMPACT_HEIGHT = 80.dp
}

private fun MediaPresentationStyle.toScene(): SceneKey {
    return when (this) {
        MediaPresentationStyle.Default -> Media.Scenes.Default
        MediaPresentationStyle.Large -> Media.Scenes.Large
        MediaPresentationStyle.Compressed -> Media.Scenes.Compressed
        MediaPresentationStyle.Compact -> Media.Scenes.Compact
        MediaPresentationStyle.Thumbnail -> Media.Scenes.Thumbnail
    }
}

/** Allows to set the maxWidth constraint as a fractional value. */
private fun Modifier.fractionalMaxWidth(containerMaxWidth: Int, fraction: Float): Modifier {
    return layout { measurable, constraints ->
        val placeable =
            measurable.measure(
                constraints.copy(
                    maxWidth =
                        min((containerMaxWidth * fraction).fastRoundToInt(), constraints.maxWidth)
                )
            )

        layout(placeable.measuredWidth, placeable.measuredHeight) { placeable.place(0, 0) }
    }
}

private val MetadataSizeAnimSpec =
    spring(
        stiffness = Spring.StiffnessMediumLow,
        visibilityThreshold = IntSize.VisibilityThreshold,
    )

private class TransitionAnimTracker<T>(var lastValue: T, var animate: Boolean = false)

@Composable
private fun rememberIsMediaActive(): Boolean {
    return LocalMediaActive.current()
}

@Composable
fun <T> rememberLastNonNull(value: T?): T? {
    val ref = remember { Ref<T?>() }
    ref.value = value ?: ref.value
    return ref.value
}

private data class DeviceChipStyle(
    val fillColor: Color,
    val contentColor: Color,
    val borderColor: Color? = null,
)
