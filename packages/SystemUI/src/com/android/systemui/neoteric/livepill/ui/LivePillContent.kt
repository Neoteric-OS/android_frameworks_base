/*
 * Copyright (C) 2026 Neoteric OS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.neoteric.livepill.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon as MaterialIcon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.android.compose.animation.Expandable
import com.android.systemui.common.ui.compose.Icon
import com.android.systemui.flashlight.ui.composable.VerticalFlashlightSlider
import com.android.systemui.haptics.slider.compose.ui.SliderHapticsViewModel
import com.android.systemui.neoteric.livepill.shared.LivePillAction
import com.android.systemui.neoteric.livepill.shared.LivePillActivity
import com.android.systemui.neoteric.livepill.shared.LivePillActivity.Rank
import com.android.systemui.neoteric.livepill.shared.LivePillMedia
import com.android.systemui.neoteric.livepill.shared.LivePillTorchStrength
import com.android.systemui.res.R
import com.android.systemui.statusbar.chips.ui.model.OngoingActivityChipModel.Content
import com.android.systemui.statusbar.chips.ui.viewmodel.formatTimeRemainingData
import com.android.systemui.statusbar.chips.ui.viewmodel.rememberChronometerState
import com.android.systemui.statusbar.chips.ui.viewmodel.rememberTimeRemainingState
import com.android.systemui.statusbar.chips.ui.viewmodel.toFormatter
import java.text.NumberFormat
import kotlin.math.roundToInt

/** Distance from the edge of the open panel to its content, on all sides. */
val PanelPadding = 18.dp

/** Horizontal strip reserved on the inward edge for vertical page indicators in landscape. */
internal val LandscapeDotsWidth = 16.dp

/** The theme's colors in the roles LivePill has for them. */
@Immutable
data class LivePillColors(
    val ink: Color,
    val quietInk: Color,
    /** Belongs to the activity: a recording is red in any theme. */
    val accent: Color,
    val primary: Color,
    val onPrimary: Color,
    val error: Color,
    val onError: Color,
    /** Container of secondary elements. */
    val wash: Color,
    /** Translucent, for use over blur. */
    val surface: Color,
    val opaqueSurface: Color,
)

/**
 * The resting capsule: a picture on one side of the camera, a live value on the other.
 *
 * The picture and the waveform are [LivePillEmblems]; this only keeps their places.
 */
@Composable
fun LivePillCompact(
    activity: LivePillActivity,
    isGlance: Boolean,
    metrics: LivePillMetrics,
    motion: LivePillMotion,
    colors: LivePillColors,
    onMeasured: (CompactRowSize) -> Unit,
    modifier: Modifier = Modifier,
) {
    val metric = metricText(activity.metric)
    val number = metric ?: activity.levelText()
    val isNumber = number != null
    val label = activity.title.takeIf { number == null && activity.media == null }
    val value = number ?: label
    val showsRing = activity.rank == Rank.Task && metric == null && activity.level != null
    val showTitle = isGlance && number != null && !activity.isCompactStatus
    val style = panelText(if (metrics.vertical) 12.sp else 14.sp, FontWeight.SemiBold).tabular()

    // Both sides stay with their end of the capsule while it stretches.
    val stretch = { (motion.length - motion.restingWidth) / 2f }
    val maxLength =
        if (showTitle || label != null) metrics.maxTitledWidth else metrics.maxCompactWidth

    if (metrics.vertical) {
        StraddlingColumn(
            metrics = metrics,
            maxLength = maxLength,
            onMeasured = onMeasured,
            modifier = modifier,
            leading = {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.graphicsLayer { translationY = -stretch() },
                ) {
                    val spacing =
                        when {
                            showTitle -> 2.dp
                            metrics.cutoutWidth > 0 -> 4.dp
                            else -> 0.dp
                        }
                    Spacer(Modifier.height(activity.restingEmblemExtent + spacing))
                    if (showTitle) {
                        Text(
                            activity.title,
                            style = style,
                            color = colors.ink,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            modifier =
                                Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                    .basicMarquee(iterations = 1, initialDelayMillis = 1_000),
                        )
                    }
                }
            },
            trailing = {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.graphicsLayer { translationY = stretch() },
                ) {
                    when {
                        activity.media != null -> Spacer(Modifier.height(RestingWaveExtent))
                        showsRing ->
                            ProgressRing(
                                activity.level ?: 0f,
                                colors.accent,
                                colors.accent.copy(alpha = 0.28f),
                                Modifier.padding(vertical = 6.dp).size(18.dp),
                            )
                        value != null ->
                            Text(
                                value,
                                style = style,
                                color = if (isNumber) colors.accent else colors.ink,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                modifier =
                                    Modifier.padding(
                                        start = 7.dp,
                                        top = if (metrics.cutoutWidth > 0) 4.dp else 2.dp,
                                        end = 7.dp,
                                        bottom = 8.dp,
                                    ),
                            )
                    }
                }
            },
        )
        return
    }

    val direction = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f
    StraddlingRow(
        metrics = metrics,
        maxWidth = maxLength,
        centerMedia = activity.media != null && !showTitle,
        onMeasured = onMeasured,
        modifier = modifier,
        leading = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.graphicsLayer { translationX = -stretch() * direction },
            ) {
                val spacing =
                    when {
                        showTitle -> 5.dp
                        metrics.cutoutWidth > 0 -> 4.dp
                        else -> 0.dp
                    }
                Spacer(Modifier.width(activity.restingEmblemExtent + spacing))
                if (showTitle) {
                    Text(
                        activity.title,
                        style = style,
                        color = colors.ink,
                        maxLines = 1,
                        modifier =
                            Modifier.padding(end = 4.dp)
                                .basicMarquee(iterations = 1, initialDelayMillis = 1_000),
                    )
                }
            }
        },
        trailing = {
            Box(
                contentAlignment = Alignment.CenterEnd,
                modifier = Modifier.graphicsLayer { translationX = stretch() * direction },
            ) {
                when {
                    activity.media != null -> Spacer(Modifier.width(RestingWaveExtent))
                    showsRing ->
                        ProgressRing(
                            activity.level ?: 0f,
                            colors.accent,
                            colors.accent.copy(alpha = 0.28f),
                            Modifier.padding(end = 9.dp).size(18.dp),
                        )
                    value != null ->
                        Text(
                            value,
                            style = style,
                            color = if (isNumber) colors.accent else colors.ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier =
                                Modifier.padding(
                                    start = if (metrics.cutoutWidth > 0) 3.dp else 0.dp,
                                    end = 10.dp,
                                ),
                        )
                }
            }
        },
    )
}

/** Vertical counterpart to [StraddlingRow] for landscape edges, keeping text upright. */
@Composable
private fun StraddlingColumn(
    metrics: LivePillMetrics,
    maxLength: Int,
    onMeasured: (CompactRowSize) -> Unit,
    leading: @Composable () -> Unit,
    trailing: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    Layout(contents = listOf(leading, trailing), modifier = modifier) { (start, end), constraints ->
        val maxDepth = constraints.maxWidth.coerceAtMost(metrics.maxCompactDepth)
        val available = (maxLength - metrics.compactGap).coerceAtLeast(0)
        val endLimit =
            if (metrics.cutoutWidth > 0) available / 2
            else (available - 32.dp.roundToPx()).coerceAtLeast(0)
        val trailingItem =
            end.first().measure(Constraints(maxWidth = maxDepth, maxHeight = endLimit))
        val startLimit =
            if (metrics.cutoutWidth > 0) available / 2 else available - trailingItem.height
        val leadingItem =
            start.first().measure(Constraints(maxWidth = maxDepth, maxHeight = startLimit))
        val base = metrics.compactRowSize(leadingItem.height, trailingItem.height, rtl = false)
        val depth =
            maxOf(metrics.rowHeight.roundToInt(), leadingItem.width, trailingItem.width)
                .coerceAtMost(maxDepth)
        val row = base.copy(depth = depth)
        layout(depth, row.width) {
            onMeasured(row)
            leadingItem.place((depth - leadingItem.width) / 2, 0)
            val trailingSlotStart =
                if (metrics.cutoutWidth > 0) (row.width + metrics.compactGap) / 2
                else leadingItem.height + metrics.compactGap
            val trailingSlotHeight =
                (row.width - trailingSlotStart).coerceAtLeast(trailingItem.height)
            trailingItem.place(
                (depth - trailingItem.width) / 2,
                trailingSlotStart + (trailingSlotHeight - trailingItem.height) / 2,
            )
        }
    }
}

/** Allow both sides to wrap independently around the cutout. */
@Composable
private fun StraddlingRow(
    metrics: LivePillMetrics,
    maxWidth: Int,
    centerMedia: Boolean,
    onMeasured: (CompactRowSize) -> Unit,
    leading: @Composable () -> Unit,
    trailing: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    Layout(contents = listOf(leading, trailing), modifier = modifier) { (start, end), constraints ->
        val height = constraints.maxHeight
        val available = (maxWidth - metrics.compactGap).coerceAtLeast(0)
        // Measure the value before a potentially long device name, reserving room for its icon.
        val endLimit =
            if (metrics.cutoutWidth > 0) available / 2
            else (available - 32.dp.roundToPx()).coerceAtLeast(0)
        val trailingItem = end.first().measure(Constraints(maxWidth = endLimit, maxHeight = height))
        val startLimit =
            if (metrics.cutoutWidth > 0) available / 2 else available - trailingItem.width
        val leadingItem =
            start.first().measure(Constraints(maxWidth = startLimit, maxHeight = height))
        val row =
            metrics.compactRowSize(
                leadingItem.width,
                trailingItem.width,
                layoutDirection == LayoutDirection.Rtl,
                centerMedia,
            )
        layout(row.width, height) {
            onMeasured(row)
            leadingItem.placeRelative(0, (height - leadingItem.height) / 2)
            trailingItem.placeRelative(
                row.width - trailingItem.width,
                (height - trailingItem.height) / 2,
            )
        }
    }
}

/** The open panel, except for its [LivePillEmblems]. */
@Composable
fun LivePillExpanded(
    activity: LivePillActivity,
    playback: Playback?,
    position: Int,
    count: Int,
    motion: LivePillMotion,
    effects: LivePillTouchEffects,
    colors: LivePillColors,
    sliderHapticsFactory: SliderHapticsViewModel.Factory,
    onOpen: (() -> Unit)?,
    onAction: () -> Unit,
    onHeadingCentered: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val media = activity.media
    val strength = activity.torchStrength
    var previewLevel by remember(activity.key) { mutableStateOf<Int?>(null) }
    LaunchedEffect(strength?.level) {
        if (previewLevel == 0 && (strength?.level ?: 0) > 0) previewLevel = null
    }
    LaunchedEffect(motion.isExpanded, strength != null) {
        if (!motion.isExpanded) strength?.onAdjusting?.invoke(false)
    }
    // Answering and hanging up sit next to the caller; everything else gets a row of its own.
    val (callActions, rowActions) =
        activity.actions.partition {
            activity.rank == Rank.Call && it.tone != LivePillAction.Tone.Neutral
        }
    val hasBody =
        media != null || strength != null || activity.level != null || rowActions.isNotEmpty()
    val vertical = motion.metrics.vertical
    val showDots = count > 1
    val bottomDots = showDots && !vertical
    val sideDots = showDots && vertical
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val dotsAtStart = (motion.metrics.edge == LivePillEdge.Right) != isRtl

    @Composable
    fun PanelContent(contentModifier: Modifier) {
        Column(contentModifier) {
            if (media != null) {
                PlayerHeading(
                    activity,
                    media,
                    motion,
                    colors,
                    onOpen,
                    onHeadingCentered,
                    Modifier.padding(
                        start = PanelPadding,
                        top = PanelPadding,
                        end = PanelPadding,
                        bottom = if (playback != null) PlayerRowSpacing else PlayerSectionSpacing,
                    ),
                )
            } else {
                Heading(
                    activity,
                    motion,
                    colors,
                    onOpen,
                    onHeadingCentered,
                    value =
                        strength
                            ?.takeIf { it.max > 0 }
                            ?.let { s -> previewLevel?.let { torchPercent(it, s.max) } },
                    isInactive = previewLevel == 0 || strength?.level == 0,
                    modifier =
                        Modifier.padding(
                            start = PanelPadding,
                            top = PanelPadding,
                            end = PanelPadding,
                            bottom = if (hasBody || !bottomDots) PanelPadding else 0.dp,
                        ),
                ) {
                    callActions.forEach { CallButton(it, colors, onAction) }
                }
            }
            if (hasBody || bottomDots) {
                // A tall card (e.g. flashlight strength at large font scales) can exceed the
                // landscape display. Only handle vertical drags here when there is overflow.
                val scroll = rememberScrollState()
                Column(Modifier.verticalScroll(scroll, enabled = scroll.maxValue > 0)) {
                    if (hasBody) {
                        val padding = if (media != null) PanelPadding else 14.dp
                        Column(
                            verticalArrangement =
                                Arrangement.spacedBy(
                                    if (media != null) PlayerRowSpacing else 12.dp
                                ),
                            modifier =
                                Modifier.padding(
                                    start = padding,
                                    end = padding,
                                    bottom = if (bottomDots) 0.dp else padding,
                                ),
                        ) {
                            if (media != null) {
                                LivePillMediaControls(media, playback, motion, effects, colors)
                            } else if (strength != null) {
                                Box(Modifier.hangFromEdge(motion, 0.3f)) {
                                    TorchBeam(
                                        strength,
                                        previewLevel,
                                        { previewLevel = it },
                                        colors,
                                        sliderHapticsFactory,
                                    )
                                }
                            } else if (activity.level != null) {
                                LevelBar(
                                    activity.level,
                                    colors,
                                    Modifier.hangFromEdge(motion, 0.3f),
                                )
                            }
                            if (rowActions.isNotEmpty()) {
                                ButtonGroup(Modifier.hangFromEdge(motion, 0.5f)) {
                                    rowActions.forEachIndexed { index, action ->
                                        ActionButton(
                                            action,
                                            colors,
                                            isFirst = index == 0,
                                            isLast = index == rowActions.lastIndex,
                                            onAction,
                                        )
                                    }
                                }
                            }
                        }
                    }
                    if (bottomDots) {
                        PageDots(
                            position,
                            count,
                            colors,
                            vertical = false,
                            Modifier.hangFromEdge(motion, 0.6f),
                        )
                    }
                }
            }
        }
    }

    if (sideDots) {
        val dotsModifier =
            Modifier.hangFromEdge(motion, 0.6f)
                .padding(
                    start = if (dotsAtStart) 11.dp else 0.dp,
                    end = if (dotsAtStart) 0.dp else 11.dp,
                )
        Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (dotsAtStart) PageDots(position, count, colors, vertical = true, dotsModifier)
            PanelContent(Modifier.weight(1f))
            if (!dotsAtStart) PageDots(position, count, colors, vertical = true, dotsModifier)
        }
    } else {
        PanelContent(modifier.fillMaxWidth())
    }
}

/** The app and output above the song, as in Quick Settings. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun PlayerHeading(
    activity: LivePillActivity,
    media: LivePillMedia,
    motion: LivePillMotion,
    colors: LivePillColors,
    onOpen: (() -> Unit)?,
    onCentered: (Float) -> Unit,
    modifier: Modifier,
) {
    val interactions = remember { MutableInteractionSource() }
    Column(modifier.fillMaxWidth().opens(onOpen, motion, interactions)) {
        // The app's icon is one of the emblems.
        Box(
            Modifier.fillMaxWidth().height(AppIconSize).layout { measurable, constraints ->
                val placeable = measurable.measure(constraints)
                layout(placeable.width, placeable.height) {
                    placeable.place(0, 0)
                    onCentered(placeable.height / 2f)
                }
            },
            contentAlignment = Alignment.CenterEnd,
        ) {
            LivePillOutputChip(
                media,
                colors,
                Modifier.fillMaxWidth(0.4f).wrapContentWidth(Alignment.End),
            )
        }
        Titles(
            activity.title,
            activity.subtitle(),
            colors,
            maxDetailLines = 1,
            Modifier.hangFromEdge(motion, 0.14f)
                .padding(top = PlayerSectionSpacing)
                .pressable(interactions),
            titleStyle = MaterialTheme.typography.titleMediumEmphasized,
            subtitleStyle = MaterialTheme.typography.bodyMedium,
        )
    }
}

/** What this is about. Opens the app, if there is one to open. */
@Composable
private fun Heading(
    activity: LivePillActivity,
    motion: LivePillMotion,
    colors: LivePillColors,
    onOpen: (() -> Unit)?,
    onCentered: (Float) -> Unit,
    value: String?,
    isInactive: Boolean,
    modifier: Modifier,
    trailing: @Composable () -> Unit,
) {
    val interactions = remember { MutableInteractionSource() }
    val metric = value ?: metricText(activity.metric) ?: activity.levelText()

    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.weight(1f).opens(onOpen, motion, interactions).pressable(interactions)) {
            Spacer(Modifier.size(BadgeSize))
            Titles(
                activity.title,
                activity.subtitle(),
                colors,
                maxDetailLines = 2,
                Modifier.weight(1f).padding(start = 13.dp).centerBesideBadge(onCentered),
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier =
                Modifier.graphicsLayer { translationY = motion.headingCenter - size.height / 2f },
        ) {
            if (metric != null) {
                Text(
                    metric,
                    style = panelText(24.sp, FontWeight.Medium).tabular(),
                    color = if (isInactive) colors.quietInk else colors.accent,
                    maxLines = 1,
                )
            }
            trailing()
        }
    }
}

private fun LivePillActivity.subtitle(): String? =
    (text?.takeIf { it.isNotBlank() } ?: source).takeUnless { it.isBlank() || it == title }

@Composable
private fun Modifier.opens(
    onOpen: (() -> Unit)?,
    motion: LivePillMotion,
    interactions: MutableInteractionSource,
): Modifier {
    if (onOpen == null) return this
    // The second tap of a double tap on the capsule must not land here.
    val isSettled by
        remember(motion) { derivedStateOf { motion.isExpanded && motion.expansion > 0.9f } }
    return clickable(
        interactionSource = interactions,
        indication = null,
        enabled = isSettled,
        onClickLabel = stringResource(R.string.live_pill_open),
        onClick = onOpen,
    )
}

@Composable
private fun Titles(
    title: String,
    subtitle: String?,
    colors: LivePillColors,
    maxDetailLines: Int,
    modifier: Modifier,
    titleStyle: TextStyle = panelText(16.sp, FontWeight.SemiBold),
    subtitleStyle: TextStyle = panelText(14.5.sp),
) {
    val direction = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1 else 1
    AnimatedContent(
        targetState = title to subtitle,
        contentKey = { it.first },
        // A new song pushes the old one out, like a record being changed.
        transitionSpec = {
            (fadeIn(spring(1f, 260f)) +
                    slideInHorizontally(spring(0.78f, 260f)) { it / 4 * direction })
                .togetherWith(
                    fadeOut(spring(1f, 900f)) +
                        slideOutHorizontally(spring(1f, 420f)) { -it / 5 * direction }
                )
                .using(SizeTransform(clip = false) { _, _ -> snap() })
        },
        modifier = modifier,
        label = "LivePillTitle",
    ) { (name, detail) ->
        Column(Modifier.fillMaxWidth()) {
            Text(
                name,
                style = titleStyle,
                color = colors.ink,
                maxLines = 1,
                modifier = Modifier.glide(),
            )
            if (detail != null) {
                Text(
                    detail,
                    style = subtitleStyle,
                    color = colors.quietInk,
                    maxLines = maxDetailLines,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 1.dp),
                )
            }
        }
    }
}

/**
 * Lets text that is too long for its line glide past, fading at both ends.
 *
 * The line reaches a little beyond its start. Text only gets there while it moves, so the fade
 * doesn't touch it at rest.
 */
private fun Modifier.glide() =
    layout { measurable, constraints ->
            val lead = GlideLead.roundToPx()
            val width = constraints.maxWidth
            val placeable =
                measurable.measure(
                    constraints.copy(minWidth = width + lead, maxWidth = width + lead)
                )
            layout(width, placeable.height) { placeable.placeRelative(-lead, 0) }
        }
        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithCache {
            if (size.width <= 0f) return@drawWithCache onDrawWithContent { drawContent() }
            val start = (GlideLead.toPx() / size.width).coerceIn(0f, 0.45f)
            val end = (18.dp.toPx() / size.width).coerceIn(0f, 0.45f)
            val isRtl = layoutDirection == LayoutDirection.Rtl
            val mask =
                Brush.horizontalGradient(
                    0f to Color.Transparent,
                    (if (isRtl) end else start) to Color.Black,
                    1f - (if (isRtl) start else end) to Color.Black,
                    1f to Color.Transparent,
                )
            onDrawWithContent {
                drawContent()
                drawRect(mask, blendMode = BlendMode.DstIn)
            }
        }
        .basicMarquee(
            iterations = Int.MAX_VALUE,
            initialDelayMillis = 1_800,
            repeatDelayMillis = 2_400,
        )
        .padding(start = GlideLead)

private val GlideLead = 10.dp

private fun Modifier.centerBesideBadge(onCentered: (Float) -> Unit) =
    layout { measurable, constraints ->
        val placeable = measurable.measure(constraints.copy(minHeight = 0))
        val top = ((BadgeSize.roundToPx() - placeable.height) / 2).coerceAtLeast(0)
        layout(placeable.width, maxOf(BadgeSize.roundToPx(), placeable.height)) {
            placeable.placeRelative(0, top)
            onCentered(top + placeable.height / 2f)
        }
    }

@Composable
private fun TorchBeam(
    strength: LivePillTorchStrength,
    previewLevel: Int?,
    onPreview: (Int?) -> Unit,
    colors: LivePillColors,
    hapticsFactory: SliderHapticsViewModel.Factory,
) {
    val value = previewLevel ?: strength.level
    DisposableEffect(Unit) { onDispose { strength.onAdjusting(false) } }
    VerticalFlashlightSlider(
        valueRange = 0..strength.max,
        onValueChange = {
            strength.onAdjusting(true)
            if (it != value) {
                onPreview(it)
                strength.preview(it)
            }
        },
        onValueChangeFinished = {
            strength.commit(it)
            if (it > 0) {
                strength.onAdjusting(false)
                onPreview(null)
            }
        },
        isEnabled = true,
        levelValue = value,
        hapticsViewModelFactory = hapticsFactory,
        colors =
            SliderDefaults.colors(
                thumbColor = colors.ink,
                activeTrackColor = colors.accent,
                inactiveTrackColor = colors.wash,
            ),
    )
}

/** Progress of something that will finish by itself. */
@Composable
private fun ProgressRing(
    progress: Float,
    color: Color,
    track: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier.fillMaxSize()) {
        val width = size.minDimension * 0.16f
        val topLeft = Offset(width / 2f, width / 2f)
        val extent = Size(size.width - width, size.height - width)
        val stroke = Stroke(width, cap = StrokeCap.Round)
        drawArc(track, 0f, 360f, useCenter = false, topLeft, extent, style = stroke)
        if (progress > 0f) {
            drawArc(
                color,
                -90f,
                360f * progress,
                useCenter = false,
                topLeft,
                extent,
                style = stroke,
            )
        }
    }
}

@Composable
private fun LevelBar(level: Float, colors: LivePillColors, modifier: Modifier = Modifier) {
    val shown by animateFloatAsState(level, spring(1f, 120f), label = "level")
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Canvas(modifier.fillMaxWidth().height(7.dp)) {
        drawLevel(shown, size.height, colors.wash, colors.accent, isRtl)
    }
}

/** A horizontal track, [height] pixels thick and filled up to [fraction]. */
private fun DrawScope.drawLevel(
    fraction: Float,
    height: Float,
    track: Color,
    fill: Color,
    isRtl: Boolean,
) {
    val top = (size.height - height) / 2f
    val corner = CornerRadius(height / 2f)
    drawRoundRect(track, Offset(0f, top), Size(size.width, height), corner)
    if (fraction <= 0f) return
    val filled = (size.width * fraction).coerceIn(height, size.width)
    drawRoundRect(
        fill,
        Offset(if (isRtl) size.width - filled else 0f, top),
        Size(filled, height),
        corner,
    )
}

@Composable
private fun CallButton(action: LivePillAction, colors: LivePillColors, onAction: () -> Unit) {
    val interactions = remember { MutableInteractionSource() }
    val isAnswer = action.tone == LivePillAction.Tone.Positive
    Expandable(
        color = if (isAnswer) colors.primary else colors.error,
        contentColor = if (isAnswer) colors.onPrimary else colors.onError,
        // Told apart by shape as well as by color.
        shape = if (isAnswer) CircleShape else RoundedCornerShape(16.dp),
        onClick = { expandable ->
            action.perform(expandable)
            if (action.collapseOnPerform) onAction()
        },
        interactionSource = interactions,
        defaultMinSize = false,
        modifier =
            Modifier.pressable(interactions).size(46.dp).semantics {
                contentDescription = action.label
            },
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            MaterialIcon(
                painterResource(
                    if (isAnswer) com.android.internal.R.drawable.ic_call_answer
                    else com.android.internal.R.drawable.ic_call_decline
                ),
                contentDescription = null,
                tint = if (isAnswer) colors.onPrimary else colors.onError,
                modifier = Modifier.size(26.dp),
            )
        }
    }
}

@Composable
private fun RowScope.ActionButton(
    action: LivePillAction,
    colors: LivePillColors,
    isFirst: Boolean,
    isLast: Boolean,
    onAction: () -> Unit,
) {
    val interactions = remember { MutableInteractionSource() }
    val (container, content) =
        when (action.tone) {
            LivePillAction.Tone.Neutral -> colors.wash to colors.ink
            LivePillAction.Tone.Positive -> colors.primary to colors.onPrimary
            LivePillAction.Tone.Destructive -> colors.error to colors.onError
        }
    Expandable(
        color = container,
        contentColor = content,
        shape = groupShape(interactions, isFirst, isLast),
        onClick = { expandable ->
            action.perform(expandable)
            if (action.collapseOnPerform) onAction()
        },
        interactionSource = interactions,
        defaultMinSize = false,
        modifier = Modifier.groupWeight(this, interactions).fillMaxHeight(),
    ) {
        Box(
            Modifier.fillMaxSize().padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                action.label,
                style = panelText(14.5.sp, FontWeight.SemiBold),
                color = content,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Buttons that belong together and share their space: a pressed one pushes the others aside. */
@Composable
private fun ButtonGroup(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    Row(
        modifier.fillMaxWidth().height(50.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        content = content,
    )
}

@Composable
private fun Modifier.groupWeight(scope: RowScope, interactions: InteractionSource): Modifier {
    val isPressed by interactions.collectIsPressedAsState()
    val extra by
        animateFloatAsState(if (isPressed) 0.32f else 0f, spring(0.5f, 600f), label = "weight")
    return with(scope) { this@groupWeight.weight(1f + extra) }
}

/** Round at the ends of the group, nearly square inside it, and tighter while pressed. */
@Composable
private fun groupShape(interactions: InteractionSource, isFirst: Boolean, isLast: Boolean): Shape {
    val isPressed by interactions.collectIsPressedAsState()
    val start by corner(isPressed, isFirst)
    val end by corner(isPressed, isLast)
    return RoundedCornerShape(
        topStart = start.coerceAtLeast(0.dp),
        bottomStart = start.coerceAtLeast(0.dp),
        topEnd = end.coerceAtLeast(0.dp),
        bottomEnd = end.coerceAtLeast(0.dp),
    )
}

@Composable
private fun corner(isPressed: Boolean, isRound: Boolean) =
    animateDpAsState(
        if (isPressed) 14.dp else if (isRound) 25.dp else 10.dp,
        spring(0.6f, 500f),
        label = "corner",
    )

/** Which of the running activities is showing. */
@Composable
private fun PageDots(
    position: Int,
    count: Int,
    colors: LivePillColors,
    vertical: Boolean,
    modifier: Modifier,
) {
    val visible = minOf(count, 5)
    val first = (position - visible / 2).coerceIn(0, count - visible)
    val dots: @Composable () -> Unit = {
        repeat(visible) { offset ->
            val color =
                if (first + offset == position) colors.ink else colors.ink.copy(alpha = 0.3f)
            Box(Modifier.size(5.dp).background(color, CircleShape))
        }
    }
    if (vertical) {
        Column(
            verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = modifier.padding(vertical = 12.dp),
        ) {
            dots()
        }
    } else {
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
            modifier = modifier.fillMaxWidth().padding(vertical = 13.dp),
        ) {
            dots()
        }
    }
}

@Composable
fun Glyph(activity: LivePillActivity, tint: Color, size: Dp, modifier: Modifier = Modifier) {
    val icon = activity.icon
    if (icon != null) {
        Icon(icon, modifier.size(size), tint)
    } else {
        Box(modifier.size(size), contentAlignment = Alignment.Center) {
            Box(Modifier.size(size / 2).background(tint, CircleShape))
        }
    }
}

/** How far along or how bright the activity is, if it knows. */
private fun LivePillActivity.levelText(): String? =
    torchStrength?.takeIf { it.max > 0 }?.let { torchPercent(it.level, it.max) }
        ?: level?.let(::asPercent)

/** Formats a flashlight level so any active level (>= 1) displays at least 1%. */
private fun torchPercent(level: Int, max: Int): String {
    if (level <= 0 || max <= 0) return asPercent(0f)
    val percent = (level * 100f / max).roundToInt().coerceIn(1, 100)
    return asPercent(percent / 100f)
}

private fun asPercent(fraction: Float): String = NumberFormat.getPercentInstance().format(fraction)

/** Short text for a chip's [content], ticking if it is a timer. Null if there is none. */
@Composable
private fun metricText(content: Content?): String? =
    when (content) {
        null,
        is Content.IconOnly -> null
        is Content.Text -> content.text
        is Content.TextVariants -> content.textVariants.firstOrNull()
        is Content.Countdown ->
            NumberFormat.getIntegerInstance().format(content.secondsUntilStarted)
        is Content.Timer ->
            rememberChronometerState(
                    chronometer = content.value,
                    formatter = content.format.toFormatter(),
                    timeSource = content.timeSource,
                )
                .currentTimeText
        is Content.ShortTimeDelta ->
            rememberTimeRemainingState(content.time, content.timeSource).timeRemainingData?.let {
                formatTimeRemainingData(it)
            }
    }

/**
 * Lets a row follow the moving edge of the panel by [share] of its movement, so that rows fan out
 * as the panel opens and swing with it when it lands.
 */
fun Modifier.hangFromEdge(motion: LivePillMotion, share: Float) = graphicsLayer {
    val offset = motion.metrics.edge.inward * (motion.sag * share)
    translationX = offset.x
    translationY = offset.y
}

@Composable
fun Modifier.pressable(interactions: InteractionSource): Modifier {
    val isPressed by interactions.collectIsPressedAsState()
    val scale =
        animateFloatAsState(if (isPressed) 0.95f else 1f, spring(0.55f, 600f), label = "press")
    return graphicsLayer {
        scaleX = scale.value
        scaleY = scale.value
    }
}

/** The theme's typeface in the sizes LivePill needs. */
@Composable
fun panelText(size: TextUnit, weight: FontWeight = FontWeight.Medium): TextStyle =
    MaterialTheme.typography.bodyMedium.copy(
        fontSize = size,
        lineHeight = size * 1.25f,
        fontWeight = weight,
        letterSpacing = 0.sp,
    )

/** Digits of equal width, so that ticking timers don't jitter. */
fun TextStyle.tabular() = copy(fontFeatureSettings = "tnum")

// The 16 dp seek thumb is centered in a 32 dp row, leaving 8 dp on either side.
private val PlayerSectionSpacing = 16.dp
private val PlayerRowSpacing = PlayerSectionSpacing - 8.dp
