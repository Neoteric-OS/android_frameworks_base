/*
 * Copyright (C) 2026 Neoteric OS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.neoteric.livepill.ui

import android.graphics.Rect
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.util.lerp
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/**
 * All motion of LivePill.
 *
 * The outline is a function of a few independent springs, never of keyframes: each can be grabbed,
 * retargeted or thrown at any time and carries its velocity along. Values are only read while
 * drawing, so a running animation neither recomposes nor lays out anything.
 */
@Stable
class LivePillMotion(private val scope: CoroutineScope, metrics: LivePillMetrics) {

    var metrics by mutableStateOf(metrics)

    /** Whether the capsule is expanded or on its way there. */
    var isExpanded by mutableStateOf(false)
        private set

    /** Whether a finger is down on the capsule. */
    var isTouched by mutableStateOf(false)
        private set

    /** 0 while hidden inside the camera, 1 when out. */
    private val presence = Animatable(0f)

    // Stretch along the edge first, then pull away from it.
    private val spread = Animatable(0f)
    private val drop = Animatable(0f)

    private val compactWidth = Animatable(metrics.rowHeight)
    private val compactDepth = Animatable(metrics.rowHeight)
    private val compactShift = Animatable(0f)
    private var measuredRow: CompactRowSize? = null
    private val expandedHeight = Animatable(metrics.rowHeight * 3)
    private val press = Animatable(0f)
    private val slide = Animatable(0f)

    val expansion: Float
        get() = drop.value.coerceIn(0f, 1f)

    /** How far the content of the open panel has come into focus. */
    val reveal: Float
        get() = ((drop.value - 0.3f) / 0.6f).coerceIn(0f, 1f)

    /** Middle of the heading's text, from the top of the heading. Everything beside it aligns. */
    var headingCenter by mutableFloatStateOf(0f)

    /** Distance from the open position along the expansion axis. */
    val sag: Float
        get() = (drop.value - 1f) * travel

    /** How far the content has been dragged sideways, in pixels. */
    val slideOffset: Offset
        get() = metrics.edge.along * slide.value

    val alpha: Float
        get() = (presence.value * 2.5f).coerceIn(0f, 1f)

    /** Size along the camera edge and perpendicular to it, respectively. */
    val length: Float
        get() {
            val compact = lerp(metrics.rowHeight, compactWidth.value, presence.value)
            val swell = press.value * 7f * metrics.density * (1f - expansion)
            val pull = (drop.velocity * 0.007f).coerceIn(-0.035f, 0.035f)
            val target =
                if (metrics.vertical) expandedHeight.value else metrics.expandedWidth.toFloat()
            val length = lerp(compact, target, spread.value) + swell
            val available = 2f * (minOf(center, metrics.span - center) - metrics.margin * 0.35f)
            return (length * (1f - pull))
                .coerceAtLeast(metrics.rowHeight * 0.6f)
                .coerceAtMost(available.coerceAtLeast(0f))
        }

    private val depth: Float
        get() {
            val swell = press.value * 2.5f * metrics.density * (1f - expansion)
            val scale = lerp(0.5f, 1f, presence.value.coerceAtMost(1f))
            val resting =
                if (metrics.vertical) lerp(metrics.rowHeight, compactDepth.value, presence.value)
                else metrics.rowHeight
            val target =
                if (metrics.vertical) metrics.expandedWidth.toFloat() else expandedHeight.value
            return (lerp(resting, target, drop.value) * scale + swell).coerceAtLeast(
                metrics.rowHeight * 0.45f
            )
        }

    val bounds
        get() = metrics.bounds(center, inset, length, depth)

    val width
        get() = if (metrics.vertical) depth else length

    val height
        get() = if (metrics.vertical) length else depth

    private val center: Float
        get() =
            lerp(metrics.center, metrics.expandedCenter(expandedHeight.value), expansion) +
                compactShift.value * presence.value * (1f - spread.value.coerceIn(0f, 1f)) +
                slide.value * 0.1f

    private val inset: Float
        get() =
            lerp(metrics.inset, metrics.expandedInset, expansion) +
                (metrics.rowHeight - depth).coerceAtLeast(0f) / 2f

    val midpoint: Offset
        get() = metrics.point(center, inset + depth / 2f)

    val centerX
        get() = midpoint.x

    val top
        get() = midpoint.y - height / 2f

    val radius: Float
        get() {
            val half = minOf(width, height) / 2f
            val restingRadius =
                if (metrics.vertical) minOf(half, metrics.rowHeight * 0.6f) else half
            return minOf(
                half,
                lerp(restingRadius, metrics.panelRadius(expandedHeight.value), expansion),
            )
        }

    // Playback clocks and the seek wave are independent of panel movement.
    val isInteracting: Boolean
        get() =
            isTouched ||
                drop.isRunning ||
                spread.isRunning ||
                press.isRunning ||
                slide.isRunning ||
                expandedHeight.isRunning

    val needsTallWindow: Boolean
        get() = isTouched || isExpanded || drop.value > 0.002f

    val isGone: Boolean
        get() = presence.value <= 0.01f && presence.targetValue == 0f

    fun show() = animate { presence.animateTo(1f, spring(0.62f, 420f)) }

    fun hide() {
        isExpanded = false
        animate {
            launch { drop.animateTo(0f, spring(0.95f, 700f)) }
            launch { spread.animateTo(0f, spring(0.95f, 700f)) }
            presence.animateTo(0f, spring(1f, 520f))
        }
    }

    /** [velocity] is in expansions per second; by default the current motion carries on. */
    fun expand(velocity: Float? = null) {
        isExpanded = true
        animate {
            launch { spread.animateTo(1f, spring(0.7f, 330f), velocity ?: spread.velocity) }
            launch { drop.animateTo(1f, spring(0.66f, 210f), velocity ?: drop.velocity) }
        }
    }

    fun collapse(velocity: Float? = null) {
        isExpanded = false
        animate {
            // The sides snap past their rest and back, as if the camera pulled the panel in.
            launch { drop.animateTo(0f, spring(0.8f, 360f), velocity ?: drop.velocity) }
            launch { spread.animateTo(0f, spring(0.68f, 270f), velocity ?: spread.velocity) }
        }
    }

    /** Pulls the capsule to [fraction] of its expansion, with resistance beyond either end. */
    fun dragExpansionTo(fraction: Float) = animate {
        val resisted =
            when {
                fraction > 1f -> 1f + resist(fraction - 1f)
                fraction < 0f -> -resist(-fraction)
                else -> fraction
            }
        val inverse = 1f - resisted.coerceIn(0f, 1f)
        spread.snapTo(1f - inverse * inverse + (resisted - 1f).coerceAtLeast(0f) * 0.3f)
        drop.snapTo(resisted)
    }

    fun dragSlideTo(offset: Float) = animate { slide.snapTo(offset) }

    fun releaseSlide() = animate { slide.animateTo(0f, spring(0.68f, 420f)) }

    /** Converts a finger's inward speed to expansions per second. */
    fun toExpansionVelocity(pixelsPerSecond: Float) = pixelsPerSecond / travel

    /** Height of the open panel at rest. */
    val openHeight: Float
        get() = expandedHeight.targetValue

    /** How far the finger has to move to expand the capsule. */
    val travel: Float
        get() {
            val target = if (metrics.vertical) metrics.expandedWidth.toFloat() else openHeight
            return (target - restingDepth + metrics.expandedInset - metrics.inset).coerceAtLeast(
                metrics.rowHeight
            )
        }

    fun touchDown() {
        isTouched = true
        animate { press.animateTo(1f, spring(0.6f, 900f)) }
    }

    fun touchUp() {
        isTouched = false
        animate { press.animateTo(0f, spring(0.42f, 380f)) }
    }

    fun setCompactSize(row: CompactRowSize) {
        val width = row.width.toFloat().coerceAtLeast(metrics.rowHeight)
        val depth =
            if (row.depth > 0) {
                row.depth.toFloat().coerceIn(metrics.rowHeight, metrics.maxCompactDepth.toFloat())
            } else {
                metrics.rowHeight
            }
        val target = CompactRowSize(width.roundToInt(), row.shift, depth.roundToInt())
        if (measuredRow == target) return
        measuredRow = target
        animate {
            if (presence.value < 0.05f) {
                compactWidth.snapTo(width)
                compactDepth.snapTo(depth)
                compactShift.snapTo(row.shift)
            } else {
                val spec = spring<Float>(0.62f, 240f)
                launch { compactWidth.animateTo(width, spec) }
                launch { compactDepth.animateTo(depth, spec) }
                compactShift.animateTo(row.shift, spec)
            }
        }
    }

    fun setExpandedHeight(height: Int) = animate {
        val target = height.toFloat()
        if (drop.value < 0.01f) {
            expandedHeight.snapTo(target)
        } else {
            expandedHeight.animateTo(target, spring(0.8f, 420f))
        }
    }

    /** Where the outline is headed; used for touch, where chasing the animation is pointless. */
    fun touchBounds(outRect: Rect) {
        val slop = (6 * metrics.density).toInt()
        val bounds = if (isExpanded) metrics.expandedBounds(openHeight) else restingBounds
        outRect.set(
            (bounds.left.toInt() - slop).coerceAtLeast(0),
            (bounds.top.toInt() - slop).coerceAtLeast(0),
            bounds.right.toInt() + slop,
            bounds.bottom.toInt() + slop,
        )
    }

    private val restingDepth: Float
        get() = if (metrics.vertical) compactDepth.targetValue else metrics.rowHeight

    val restingBounds
        get() = metrics.restingBounds(restingWidth, compactShift.targetValue, restingDepth)

    val restingWidth: Float
        get() = compactWidth.targetValue

    /** Undispatched, so that a gesture and the frame that follows it always agree. */
    private fun animate(block: suspend CoroutineScope.() -> Unit) {
        scope.launch(start = CoroutineStart.UNDISPATCHED) { coroutineScope(block) }
    }

    private fun resist(overshoot: Float) = overshoot / (1f + overshoot * 3f) * 0.55f
}
