/*
 * Copyright (C) 2026 Neoteric OS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.neoteric.livepill.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlin.math.abs

interface LivePillGestureListener {
    /** Whether there is another activity to swipe to. */
    val canSwitch: Boolean

    fun onTap()

    fun onLongPress()

    /** The drag crossed the point where letting go changes the state, in either direction. */
    fun onThresholdCrossed()

    fun onExpand(velocity: Float)

    fun onCollapse(velocity: Float)

    fun onSwitch(forward: Boolean)
}

/**
 * Pull inward to expand, push back to collapse, swipe along the edge to switch.
 *
 * Content such as buttons and the seek bar sees events first and keeps whatever it consumes.
 */
fun Modifier.livePillGestures(motion: LivePillMotion, listener: () -> LivePillGestureListener) =
    pointerInput(motion, motion.metrics.edge) {
        val edge = motion.metrics.edge
        val switchDistance = 56.dp.toPx()
        val flingSpeed = 600.dp.toPx()
        awaitEachGesture {
            // Buttons claim the press, but a swipe may still begin on one. Content that handles the
            // movement or the release consumes that, which cancels the gesture here.
            val down = awaitFirstDown(requireUnconsumed = false)
            val tracker = VelocityTracker().apply { addPointerInputChange(down) }
            motion.touchDown()
            try {
                val start =
                    if (motion.isExpanded) {
                        // Nothing to long-press, and buttons may be held for as long as one likes.
                        awaitGestureStart(down.id, tracker, edge)
                    } else {
                        withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                            awaitGestureStart(down.id, tracker, edge)
                        }
                    }
                when (start) {
                    // Nothing happened until the timeout.
                    null -> {
                        listener().onLongPress()
                        consumeUntilUp(down.id)
                    }
                    GestureStart.Cancelled -> {}
                    GestureStart.Tap -> listener().onTap()
                    GestureStart.Expansion ->
                        dragExpansion(down.id, tracker, motion, listener(), flingSpeed)
                    GestureStart.Switch ->
                        dragSwitch(down.id, tracker, motion, listener(), flingSpeed, switchDistance)
                }
            } finally {
                motion.touchUp()
            }
        }
    }

private sealed interface GestureStart {
    data object Tap : GestureStart

    data object Expansion : GestureStart

    data object Switch : GestureStart

    data object Cancelled : GestureStart
}

private suspend fun AwaitPointerEventScope.awaitGestureStart(
    id: PointerId,
    tracker: VelocityTracker,
    edge: LivePillEdge,
): GestureStart {
    // The right-hand window changes its origin when it expands. Pointer deltas account for
    // this, while comparing local positions from different frames would look like a swipe.
    var moved = Offset.Zero
    while (true) {
        val change =
            awaitPointerEvent().changes.firstOrNull { it.id == id } ?: return GestureStart.Cancelled
        if (change.isConsumed) return GestureStart.Cancelled
        tracker.addPointerInputChange(change)
        if (change.changedToUp()) {
            change.consume()
            return GestureStart.Tap
        }
        moved += change.positionChange()
        if (moved.getDistance() > viewConfiguration.touchSlop) {
            change.consume()
            return if (abs(edge.along(moved.x, moved.y)) > abs(edge.inward(moved.x, moved.y)))
                GestureStart.Switch
            else GestureStart.Expansion
        }
    }
}

/** Reports the finger's movement until it lifts. Returns its speed, or null if cancelled. */
private suspend fun AwaitPointerEventScope.trackDrag(
    id: PointerId,
    tracker: VelocityTracker,
    onDrag: (Offset) -> Unit,
): Velocity? {
    var total = Offset.Zero
    while (true) {
        val change = awaitPointerEvent().changes.firstOrNull { it.id == id } ?: return null
        if (change.isConsumed) return null
        tracker.addPointerInputChange(change)
        total += change.positionChange()
        val isUp = change.changedToUp()
        change.consume()
        if (isUp) return tracker.calculateVelocity()
        onDrag(total)
    }
}

private suspend fun AwaitPointerEventScope.consumeUntilUp(id: PointerId) {
    while (true) {
        val change = awaitPointerEvent().changes.firstOrNull { it.id == id } ?: return
        change.consume()
        if (!change.pressed) return
    }
}

private suspend fun AwaitPointerEventScope.dragExpansion(
    id: PointerId,
    tracker: VelocityTracker,
    motion: LivePillMotion,
    listener: LivePillGestureListener,
    flingSpeed: Float,
) {
    val edge = motion.metrics.edge
    val wasExpanded = motion.isExpanded
    val origin = if (wasExpanded) 1f else 0f
    // Less than half way is enough; the capsule should feel eager.
    val threshold = if (wasExpanded) 0.72f else 0.32f
    var fraction = origin
    var isPastThreshold = false

    val velocity =
        trackDrag(id, tracker) { total ->
            val distance = edge.inward(total.x, total.y)
            fraction = origin + distance / motion.travel
            motion.dragExpansionTo(fraction)
            val isPast = (fraction > threshold) != wasExpanded
            if (isPast != isPastThreshold) {
                isPastThreshold = isPast
                listener.onThresholdCrossed()
            }
        }

    val speed = velocity?.let { edge.inward(it.x, it.y) } ?: 0f
    val expands =
        when {
            velocity == null -> wasExpanded
            speed > flingSpeed -> true
            speed < -flingSpeed -> false
            else -> fraction > threshold
        }
    if (expands) {
        listener.onExpand(motion.toExpansionVelocity(speed))
    } else {
        listener.onCollapse(motion.toExpansionVelocity(speed))
    }
}

private suspend fun AwaitPointerEventScope.dragSwitch(
    id: PointerId,
    tracker: VelocityTracker,
    motion: LivePillMotion,
    listener: LivePillGestureListener,
    flingSpeed: Float,
    switchDistance: Float,
) {
    val edge = motion.metrics.edge
    var offset = 0f
    var isPastThreshold = false
    val velocity =
        trackDrag(id, tracker) { total ->
            offset = edge.along(total.x, total.y)
            motion.dragSlideTo(if (listener.canSwitch) offset else offset * 0.18f)
            val isPast = listener.canSwitch && abs(offset) > switchDistance
            if (isPast != isPastThreshold) {
                isPastThreshold = isPast
                listener.onThresholdCrossed()
            }
        }
    val speed = velocity?.let { edge.along(it.x, it.y) } ?: 0f
    val isFling = abs(speed) > flingSpeed && speed * offset > 0f
    if (velocity != null && listener.canSwitch && (isFling || abs(offset) > switchDistance)) {
        val flip = !motion.metrics.vertical && motion.metrics.isRtl
        listener.onSwitch(forward = (offset < 0f) != flip)
    }
    motion.releaseSlide()
}
