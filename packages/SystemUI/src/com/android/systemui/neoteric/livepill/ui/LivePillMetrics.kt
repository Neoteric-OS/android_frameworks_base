/*
 * Copyright (C) 2026 Neoteric OS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.neoteric.livepill.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.util.lerp
import kotlin.math.abs
import kotlin.math.roundToInt

/** Maximum space needed by a card, including spring overshoot. */
const val MAX_PANEL_HEIGHT_DP = 440
private const val MAX_PANEL_WIDTH_DP = 420

/** The resting row runs along the edge. Pulling perpendicular to it opens the card. */
enum class LivePillEdge(val rotation: Float, val along: Offset, val inward: Offset) {
    Top(0f, Offset(1f, 0f), Offset(0f, 1f)),
    Left(-90f, Offset(0f, 1f), Offset(1f, 0f)),
    Right(90f, Offset(0f, 1f), Offset(-1f, 0f));

    fun along(x: Float, y: Float) = x * along.x + y * along.y

    fun inward(x: Float, y: Float) = x * inward.x + y * inward.y
}

/**
 * Measured size of the resting capsule: [width] runs along the camera edge, [shift] displaces it
 * from the camera center along that edge, and [depth] (when positive) widens it perpendicular to
 * the edge so upright text fits in landscape.
 */
data class CompactRowSize(val width: Int, val shift: Float, val depth: Int = 0)

/** In edge coordinates, x runs along the display edge and y increases into the display. */
class LivePillBeam(
    val camera: Rect,
    val panel: Rect,
    private val radius: Float,
    rim: Float,
    topRim: Float,
    travel: Float,
    fade: Float,
) {
    private val progress = ((panel.top - camera.top) / maxOf(travel, rim)).coerceIn(0f, 1f)
    private val eased = 1f - (1f - progress) * (1f - progress)
    private val capProgress = ((panel.top - camera.top) / maxOf(topRim * 2f, 1f)).coerceIn(0f, 1f)
    // Sculpt a balanced rounded peak over the cutout while keeping the top arc and sides clear.
    val source = Offset(camera.center.x, lerp(panel.top, camera.top - topRim, capProgress))
    private val fullHalfWidth = camera.width / 2f + rim * 0.47f
    private val halfWidth = fullHalfWidth * capProgress
    private val maxRise = minOf(topRim * 0.74f, camera.height * 0.19f)
    private val rise = maxRise * capProgress
    val arcControl = Offset(source.x, source.y - rise)
    private val capSlope = (2f * maxRise) / fullHalfWidth
    // Straight inward fade: stays solid black across the full cutout, then fades smoothly
    // down into the top of the expanded card while expanding with it.
    val fadeStart = camera.bottom
    private val fullFadeEnd = maxOf(panel.top + fade, camera.bottom + camera.height * 0.8f)
    private val startFadeEnd = camera.bottom + camera.height * 0.6f
    val fadeEnd = lerp(startFadeEnd, fullFadeEnd, eased)
    val fadeSpan = (fadeEnd - fadeStart).coerceAtLeast(1f)
    val left = Side(panel.left + radius, -1f)
    val right = Side(panel.right - radius, 1f)

    inner class Side(cornerX: Float, direction: Float) {
        val corner = Offset(cornerX, panel.top + radius)
        val tip = Offset(source.x + direction * halfWidth, source.y + rise)
        // Aim the corner tangent toward the outer edge of the cap so wide cutouts never pinch.
        private val targetX =
            if ((tip.x - cornerX) * direction < 0f) tip.x else cornerX - direction * radius * 0.25f
        private val tangent = Offset(targetX - cornerX, (source.y - panel.top) * 0.38f)
        val join =
            corner + Offset(-tangent.y, tangent.x) * (direction * radius / tangent.getDistance())
        val control = join + tangent * 0.76f
        // Continue the tangent of the central arc into each side of the beam.
        private val span = abs(join.x - tip.x)
        private val handle = maxOf(span * 0.17f, halfWidth * 0.44f).coerceAtMost(span * 0.44f)
        val cap = tip + Offset(direction * handle, handle * capSlope)

        /** Only called when the status icon layout changes. The cubic rises monotonically. */
        fun xAt(y: Float): Float {
            if (y >= join.y) return join.x + (y - join.y) * tangent.x / tangent.y
            if (y <= tip.y) return tip.x
            var low = 0f
            var high = 1f
            repeat(14) {
                val t = (low + high) / 2f
                val u = 1f - t
                val depth =
                    u * u * (u * tip.y + 3f * t * cap.y) + t * t * (3f * u * control.y + t * join.y)
                if (depth < y) low = t else high = t
            }
            val t = (low + high) / 2f
            val u = 1f - t
            return u * u * (u * tip.x + 3f * t * cap.x) + t * t * (3f * u * control.x + t * join.x)
        }
    }

    fun boundsThrough(bottom: Float) =
        Rect(
            minOf(camera.left, left.xAt(bottom)),
            source.y,
            maxOf(camera.right, right.xAt(bottom)),
            bottom,
        )
}

/** All dimensions are in pixels. Both the resting capsule and the open card stay upright. */
data class LivePillMetrics(
    val edge: LivePillEdge,
    val windowWidth: Int,
    val windowHeight: Int,
    val statusBarHeight: Int,
    val statusBarContentCenterY: Float,
    val center: Float,
    val inset: Float,
    val rowHeight: Float,
    /** The camera's bounding rect, window-relative, or null when there is no cutout. */
    val cutout: Rect?,
    val cutoutWidth: Int,
    val maxCompactWidth: Int,
    val maxTitledWidth: Int,
    val maxCompactDepth: Int,
    val expandedWidth: Int,
    val expandedInset: Float,
    val expandedRadius: Float,
    val margin: Float,
    val density: Float,
    val isRtl: Boolean,
) {
    val vertical
        get() = edge != LivePillEdge.Top

    val span
        get() = if (vertical) windowHeight else windowWidth

    val maxPanelHeight: Int
        get() =
            (if (vertical) windowHeight - 2f * margin
                else minOf(windowHeight - expandedInset, MAX_PANEL_HEIGHT_DP * density))
                .toInt()
                .coerceAtLeast(1)

    fun point(along: Float, depth: Float): Offset =
        when (edge) {
            LivePillEdge.Top -> Offset(along, depth)
            LivePillEdge.Left -> Offset(depth, windowHeight - along)
            LivePillEdge.Right -> Offset(windowWidth - depth, along)
        }

    fun bounds(center: Float, inset: Float, length: Float, depth: Float): Rect {
        val midpoint = point(center, inset + depth / 2f)
        val halfWidth = (if (vertical) depth else length) / 2f
        val halfHeight = (if (vertical) length else depth) / 2f
        return Rect(
            midpoint.x - halfWidth,
            midpoint.y - halfHeight,
            midpoint.x + halfWidth,
            midpoint.y + halfHeight,
        )
    }

    fun expandedBounds(height: Float): Rect =
        bounds(
            expandedCenter(height),
            expandedInset,
            if (vertical) height else expandedWidth.toFloat(),
            if (vertical) expandedWidth.toFloat() else height,
        )

    val compactGap: Int
        get() = if (cutoutWidth > 0) cutoutWidth else (6 * density).roundToInt()

    fun compactRowSize(
        start: Int,
        end: Int,
        rtl: Boolean,
        centerMedia: Boolean = false,
    ): CompactRowSize {
        if (vertical && cutoutWidth > 0) {
            return CompactRowSize(2 * maxOf(start, end) + compactGap, 0f)
        }
        // Artwork and waveform travel with the capsule ends. Keep their combined width
        // centered on the lens, but let a label grow on just its own side of the gap.
        val shift = if (cutoutWidth > 0 && !centerMedia) (end - start) / 2f else 0f
        return CompactRowSize(start + compactGap + end, if (rtl) -shift else shift)
    }

    fun restingBounds(length: Float, shift: Float = 0f, depth: Float = rowHeight): Rect =
        bounds(center + shift, inset, length, depth)

    private fun edgeBounds(rect: Rect): Rect =
        when (edge) {
            LivePillEdge.Top -> rect
            LivePillEdge.Left ->
                Rect(windowHeight - rect.bottom, rect.left, windowHeight - rect.top, rect.right)
            LivePillEdge.Right ->
                Rect(rect.top, windowWidth - rect.right, rect.bottom, windowWidth - rect.left)
        }

    // Give punch holes a generous side halo around the lens without over-padding a wide notch.
    private val beamRim
        get() = cutout?.let { (it.minDimension * 0.4f).coerceIn(6f * density, 10f * density) } ?: 0f

    // Softly rounded peak clearance over the cutout without over-padding a wide notch.
    private val beamTopRim
        get() = cutout?.let { minOf(3.8f * density, it.minDimension * 0.18f) } ?: 0f

    /** Cover the entire outline with one continuous crop, including the area above the card. */
    fun backdropBounds(card: Rect): Rect {
        val camera = cutout?.inflate(beamTopRim) ?: return card
        return when (edge) {
            LivePillEdge.Top -> card.copy(top = minOf(card.top, camera.top))
            LivePillEdge.Left -> card.copy(left = minOf(card.left, camera.left))
            LivePillEdge.Right -> card.copy(right = maxOf(card.right, camera.right))
        }
    }

    /** Keep the two corner centers on opposite sides of the camera on short landscape cards. */
    fun panelRadius(height: Float): Float {
        if (!vertical || cutout == null) return expandedRadius
        val lens = cutout.height + 2f * beamRim
        val available = (height - lens) / 2f - 4f * density
        return available.coerceIn(12f * density, expandedRadius)
    }

    /** Anchor the beam to the outer edge of the cutout in every orientation. */
    fun beam(card: Rect, radius: Float): LivePillBeam? {
        val camera = edgeBounds(cutout ?: return null)
        val panel = edgeBounds(card)
        if (panel.top <= camera.top || panel.width <= 2f * radius) return null
        if (camera.center.x !in (panel.left + radius)..(panel.right - radius)) return null
        val rim = beamRim
        if (rim <= 0f) return null
        return LivePillBeam(
            camera = camera,
            panel = panel,
            radius = radius,
            rim = rim,
            topRim = beamTopRim,
            travel = expandedInset - camera.top,
            fade = 18f * density,
        )
    }

    fun expandedCenter(height: Float): Float {
        if (!vertical) return center
        val limit = (height / 2f + margin).coerceAtMost(span / 2f)
        return center.coerceIn(limit, span - limit)
    }
}

/** [cutout] is the display-relative rect of the camera on [edge], even for a narrow window. */
fun measureLivePill(
    width: Int,
    height: Int,
    statusBarHeight: Int,
    density: Float,
    isRtl: Boolean,
    edge: LivePillEdge,
    cutout: Rect?,
    statusBarPaddingTop: Int = 0,
): LivePillMetrics {
    fun dp(value: Int) = value * density
    val vertical = edge != LivePillEdge.Top
    val span = if (vertical) height else width
    val margin = dp(10).coerceAtMost(span / 4f)
    val cameraCenter =
        cutout?.let {
            when (edge) {
                LivePillEdge.Top -> it.center.x
                LivePillEdge.Left -> height - it.center.y
                LivePillEdge.Right -> it.center.y
            }
        }
    val cameraEnd =
        when (edge) {
            LivePillEdge.Top -> cutout?.bottom
            LivePillEdge.Left -> cutout?.right
            LivePillEdge.Right -> cutout?.let { width - it.left }
        } ?: 0f
    val cameraSize = if (vertical) cutout?.height else cutout?.width
    val cameraDepth = if (vertical) cutout?.width else cutout?.height
    val rowHeight =
        if (vertical && cameraDepth != null) {
            (cameraDepth + dp(4)).coerceIn(dp(26), dp(38))
        } else {
            (statusBarHeight - dp(4)).coerceIn(dp(22), dp(34))
        }
    // The status bar centers its icons in the space below the top padding.
    val paddingTop = if (vertical) 0 else statusBarPaddingTop
    val statusBarContentCenterY = (statusBarHeight + paddingTop) / 2f
    val inset =
        if (vertical && cameraDepth != null) {
            (cameraEnd - (cameraDepth + rowHeight) / 2f).coerceAtLeast(0f)
        } else {
            // Keep the capsule in the bar and avoid exposing a previously covered cutout.
            val slack = (statusBarHeight - rowHeight).coerceAtLeast(0f)
            val maxInset = cutout?.top?.coerceIn(slack / 2f, slack) ?: slack
            (statusBarContentCenterY - rowHeight / 2f).coerceIn(0f, maxInset)
        }
    val minContentWidth = dp(96)
    val centerInset = (margin + minContentWidth / 2f).coerceAtMost(span / 2f)
    // A corner camera may not have room for content on both sides.
    val center = cameraCenter?.takeIf { it in centerInset..span - centerInset } ?: span / 2f
    val overlaps =
        cameraDepth != null &&
            inset < cameraEnd &&
            inset + rowHeight > cameraEnd - cameraDepth &&
            center == cameraCenter
    val gap = if (overlaps) (cameraSize ?: 0f) + dp(8) else 0f
    val available = 2f * (minOf(center, span - center) - margin)
    fun compactWidth(fraction: Float, limit: Int) =
        (span * fraction)
            .coerceAtMost(dp(limit))
            .coerceAtLeast(gap + minContentWidth)
            .coerceAtMost(available)
            .roundToInt()
            .coerceAtLeast(1)

    val expandedInset =
        when {
            !vertical -> maxOf(inset, maxOf(statusBarHeight.toFloat(), cameraEnd) + dp(8))
            cutout != null -> maxOf(inset, cameraEnd + dp(8))
            else -> inset
        }
    val availableWidth = if (vertical) width - expandedInset - margin else available
    val maxCompactDepth =
        if (vertical) {
            minOf(dp(76), (width - inset - margin).coerceAtLeast(rowHeight))
                .coerceAtLeast(rowHeight)
                .roundToInt()
        } else {
            rowHeight.roundToInt()
        }
    return LivePillMetrics(
        edge = edge,
        windowWidth = width,
        windowHeight = height,
        statusBarHeight = statusBarHeight,
        statusBarContentCenterY = statusBarContentCenterY,
        center = center,
        inset = inset,
        rowHeight = rowHeight,
        cutout = cutout,
        cutoutWidth = gap.roundToInt(),
        maxCompactWidth = compactWidth(0.44f, 220),
        maxTitledWidth = compactWidth(0.62f, 300),
        maxCompactDepth = maxCompactDepth,
        expandedWidth = minOf(dp(MAX_PANEL_WIDTH_DP), availableWidth).roundToInt().coerceAtLeast(1),
        expandedInset = expandedInset,
        expandedRadius = dp(32),
        margin = margin,
        density = density,
        isRtl = isRtl,
    )
}
