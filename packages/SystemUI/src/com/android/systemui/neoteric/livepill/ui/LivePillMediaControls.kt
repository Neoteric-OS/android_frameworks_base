/*
 * Copyright (C) 2026 Neoteric OS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.neoteric.livepill.ui

import android.text.format.DateUtils
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon as MaterialIcon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.center
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.toOffset
import com.android.compose.animation.Expandable
import com.android.compose.animation.rememberExpandableController
import com.android.compose.ui.graphics.painter.rememberDrawablePainter
import com.android.systemui.animation.Expandable
import com.android.systemui.media.controls.shared.MediaControlDrawables
import com.android.systemui.media.controls.shared.model.MediaAction
import com.android.systemui.media.remedia.ui.compose.MediaSeekBar
import com.android.systemui.neoteric.livepill.shared.LivePillMedia
import com.android.systemui.res.R
import kotlin.math.abs
import kotlinx.coroutines.delay

private val PlayPauseButtonSize = 48.dp
private val PlayPauseIconSize = 24.dp
private val AppActionIconSize = 22.dp
// QS's skip vectors fill their bounds. The play/pause glyph occupies 14 dp of its viewport.
private val SkipIconSize = 14.dp

/** Everything below the heading of a media panel. */
@Composable
fun LivePillMediaControls(
    media: LivePillMedia,
    playback: Playback?,
    motion: LivePillMotion,
    effects: LivePillTouchEffects,
    colors: LivePillColors,
) {
    LaunchedEffect(media.isPlaying) { effects.onPlayingChanged(media.isPlaying, colors.primary) }
    if (playback != null) {
        Scrubber(playback, media.isPlaying, colors, Modifier.hangFromEdge(motion, 0.28f))
    }
    // Keep Compose from extending the smaller buttons into the gaps between controls.
    val configuration = LocalViewConfiguration.current
    val transportConfiguration =
        remember(configuration) {
            object : ViewConfiguration by configuration {
                override val minimumTouchTargetSize = DpSize(PlayPauseIconSize, PlayPauseIconSize)
            }
        }
    CompositionLocalProvider(
        LocalLayoutDirection provides LayoutDirection.Ltr,
        LocalViewConfiguration provides transportConfiguration,
    ) {
        // The outer slots stay when empty, so that play is always in the middle.
        Row(
            Modifier.fillMaxWidth().hangFromEdge(motion, 0.5f),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val isPlaying = media.isPlaying
            Slot { media.extras.getOrNull(0)?.let { MediaButton(it, isPlaying, effects, colors) } }
            Slot { media.previous?.let { MediaButton(it, isPlaying, effects, colors) } }
            Slot {
                media.playPause?.let { MediaButton(it, isPlaying, effects, colors, isMain = true) }
            }
            Slot { media.next?.let { MediaButton(it, isPlaying, effects, colors) } }
            Slot { media.extras.getOrNull(1)?.let { MediaButton(it, isPlaying, effects, colors) } }
        }
    }
}

@Composable
private fun RowScope.Slot(content: @Composable () -> Unit) {
    Box(Modifier.weight(1f).height(PlayPauseButtonSize), contentAlignment = Alignment.Center) {
        content()
    }
}

/**
 * Only play, the [isMain] button, has a container: a square while playing that rounds into a circle
 * when paused. The others are just their symbols.
 */
@Composable
private fun MediaButton(
    button: MediaAction,
    isPlaying: Boolean,
    effects: LivePillTouchEffects,
    colors: LivePillColors,
    isMain: Boolean = false,
) {
    val run = button.action
    val description = button.contentDescription?.toString()
    val interactions = remember { MutableInteractionSource() }
    val icon = button.icon ?: return
    // Apps can supply custom actions in the previous and next slots too.
    val iconSize =
        when {
            isMain -> PlayPauseIconSize
            MediaControlDrawables.isSkipIcon(icon) -> SkipIconSize
            else -> AppActionIconSize
        }
    // Only needed when pressed, so it doesn't have to be observable.
    val placement = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val content = if (isMain) colors.onPrimary else colors.ink
    val buttonSize = if (isMain) PlayPauseButtonSize else PlayPauseIconSize
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            Modifier.onPlaced { placement[0] = it }
                .pressable(interactions)
                .size(buttonSize)
                .then(
                    if (isMain) {
                        val squareness =
                            animateFloatAsState(
                                if (isPlaying) 1f else 0f,
                                spring(0.6f, 320f),
                                label = "squareness",
                            )
                        Modifier.graphicsLayer {
                                clip = true
                                shape = SquircleShape(squareness.value)
                            }
                            .background(colors.primary)
                    } else {
                        Modifier
                    }
                )
                .clickable(
                    interactionSource = interactions,
                    indication =
                        ripple(
                            bounded = isMain,
                            radius = if (isMain) 26.dp else buttonSize / 2,
                            color = content,
                        ),
                    enabled = run != null,
                    role = Role.Button,
                ) {
                    if (isMain && !isPlaying) effects.onPlayRequested()
                    run?.run()
                    placement[0]
                        ?.takeIf { it.isAttached }
                        ?.let { it.localToRoot(it.size.center.toOffset()) }
                        ?.let { effects.ripple(it, colors.primary) }
                }
                .semantics { if (description != null) contentDescription = description }
                .graphicsLayer { alpha = if (run != null) 1f else 0.38f },
    ) {
        // DrawablePainter owns its callback and bounds. Leave QS's instance alone.
        val drawable = remember(icon) { icon.constantState?.newDrawable()?.mutate() ?: icon }
        MaterialIcon(
            rememberDrawablePainter(drawable),
            contentDescription = null,
            tint = content,
            modifier = Modifier.size(iconSize).clipToBounds(),
        )
    }
}

private val OutputChipShape = RoundedCornerShape(12.dp)

/**
 * Names where the sound goes, and lets the user send it somewhere else.
 *
 * Looks like the one in the shade's media controls. Like there, it can be touched well beyond its
 * edges, which takes more height than the line it is on has.
 */
@Composable
fun LivePillOutputChip(
    media: LivePillMedia,
    colors: LivePillColors,
    modifier: Modifier = Modifier,
) {
    val changeOutput = stringResource(R.string.live_pill_change_output)
    val interactions = remember { MutableInteractionSource() }
    val expandable = remember { Expandable() }
    val label = media.outputName
    val fill = if (label == null) Color.Transparent else colors.primary
    val content = if (label == null) colors.primary else colors.onPrimary
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            modifier
                .wrapContentHeight(unbounded = true)
                .heightIn(min = 48.dp)
                .clickable(
                    interactionSource = interactions,
                    indication = null,
                    onClickLabel = changeOutput,
                    role = Role.Button,
                ) {
                    media.openOutputSwitcher(expandable)
                }
                .semantics { contentDescription = label ?: changeOutput },
    ) {
        Expandable(
            expandable = expandable,
            controller = rememberExpandableController(fill, OutputChipShape),
            defaultMinSize = false,
            modifier = Modifier.pressable(interactions),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier =
                    Modifier.clip(OutputChipShape)
                        .background(fill)
                        .then(
                            if (label == null)
                                Modifier.border(1.dp, colors.primary, OutputChipShape)
                            else Modifier
                        )
                        .indication(interactions, ripple(color = content))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
            ) {
                MaterialIcon(
                    media.outputIcon?.let { rememberDrawablePainter(it) }
                        ?: painterResource(R.drawable.ic_media_home_devices),
                    contentDescription = null,
                    tint = content,
                    modifier = Modifier.size(16.dp),
                )
                if (label != null) {
                    Text(
                        label,
                        style = MaterialTheme.typography.labelMedium,
                        color = content,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }
            }
        }
    }
}

/** Keep the displayed time at the requested position until the player catches up. */
@Composable
private fun Scrubber(
    playback: Playback,
    isPlaying: Boolean,
    colors: LivePillColors,
    modifier: Modifier = Modifier,
) {
    var scrub by remember { mutableStateOf<Float?>(null) }
    // Where the user let go, until the player reports that it got there.
    var requested by remember { mutableStateOf<Float?>(null) }
    LaunchedEffect(playback.trackId, playback.durationMs) {
        scrub = null
        requested = null
    }
    LaunchedEffect(requested) {
        if (requested == null) return@LaunchedEffect
        delay(SEEK_TIMEOUT_MS)
        requested = null
    }
    LaunchedEffect(playback) {
        val target = requested ?: return@LaunchedEffect
        val distance = abs(playback.fraction - target) * playback.durationMs
        if (distance < SEEK_TOLERANCE_MS) requested = null
    }

    val fraction = scrub ?: requested ?: playback.fraction
    val showWave = isPlaying && scrub == null
    val waveClock = rememberPlayClock(showWave && fraction > 0f)
    val style =
        MaterialTheme.typography.labelMedium
            .tabular()
            .copy(fontSize = 12.sp, textDirection = TextDirection.Ltr)
    val elapsed = (playback.durationMs * fraction).toLong()
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(elapsed.asDuration(), style = style, color = colors.ink)
        MediaSeekBar(
            progress = fraction,
            isSquiggly = showWave,
            waveClock = waveClock,
            onScrubChange = if (playback.canSeek) ({ scrub = it }) else null,
            onScrubFinished = { delta, validVelocity ->
                val target = scrub
                if (target != null && validVelocity && abs(delta.x) >= abs(delta.y)) {
                    requested = target
                    playback.seekTo(target)
                }
                scrub = null
            },
            contentDescription = stringResource(R.string.live_pill_seek),
            modifier = Modifier.weight(1f).height(32.dp),
        )
        Text(
            "-" + (playback.durationMs - elapsed).coerceAtLeast(0L).asDuration(),
            style = style,
            color = colors.ink,
        )
    }
}

/** "2:22" rather than "02:22". */
private fun Long.asDuration(): String {
    val text = DateUtils.formatElapsedTime(this / 1000)
    return if (text.length == 5 && Character.getNumericValue(text[0]) == 0) text.drop(1) else text
}

private const val SEEK_TIMEOUT_MS = 2_000L
private const val SEEK_TOLERANCE_MS = 1_500f
