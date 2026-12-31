/*
 * Copyright (C) 2026 Neoteric OS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.neoteric.livepill.ui

import android.graphics.Canvas
import android.view.View
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.android.internal.graphics.drawable.BackgroundBlurDrawable
import com.android.systemui.media.controls.ui.controller.MediaControlPanel
import com.android.systemui.res.R
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * What LivePill is made of.
 *
 * At rest it is black, as if it were part of the camera. Opening turns it into blurred background
 * under a translucent layer of the theme's surface color, the same as the volume panel.
 */
@Composable
fun Modifier.livePillSurface(
    motion: LivePillMotion,
    colors: LivePillColors,
    isBlurSupported: Boolean,
    isExpandedNeeded: Boolean,
): Modifier {
    val view = LocalView.current
    val blurRadius = dimensionResource(R.dimen.volume_dialog_background_surface_blur_radius)
    var blur by remember { mutableStateOf<LivePillBlur?>(null) }
    DisposableEffect(view, isBlurSupported) {
        val regions = if (isBlurSupported) LivePillBlur.create(view) else null
        blur = regions
        onDispose {
            regions?.clear()
            blur = null
        }
    }
    // Read the animation only while drawing. A collapsed capsule is always black.
    val openFill = if (blur != null) colors.surface else colors.opaqueSurface
    val animatedFill =
        if (isExpandedNeeded) {
            animateColorAsState(openFill, tween(BACKDROP_FADE_MS), label = "LivePillSurface")
        } else null
    return drawWithCache {
        val panel = Path()
        val radiusPx = blurRadius.roundToPx()
        onDrawWithContent {
            val opacity = motion.alpha
            if (opacity <= 0f) {
                blur?.clear()
                return@onDrawWithContent
            }
            val bounds = motion.bounds
            val radius = motion.radius
            val card = RoundRect(bounds, CornerRadius(radius))
            panel.rewind()
            panel.addRoundRect(card, Path.Direction.Clockwise)
            val open = motion.expansion
            val metrics = motion.metrics
            val beam = if (open > 0f) metrics.beam(bounds, radius) else null
            if (beam != null) panel.addBeam(beam, metrics)
            val openness = ((open - 0.08f) * 1.9f).coerceIn(0f, 1f)
            val fill = lerp(Color.Black, animatedFill?.value ?: openFill, openness)
            blur?.let { regions ->
                if (fill.alpha < 1f) {
                    drawIntoCanvas {
                        regions.draw(it.nativeCanvas, card, beam, metrics, radiusPx, opacity)
                    }
                } else {
                    regions.clear()
                }
            }
            drawPath(panel, fill.copy(alpha = fill.alpha * opacity))
            clipPath(panel) { this@onDrawWithContent.drawContent() }
        }
    }
}

/**
 * Draws the black cutout beam fade above the panel fill and album art, but below foreground card
 * content so top-row icons and text are never dimmed.
 */
@Composable
fun LivePillBeamShade(motion: LivePillMotion) {
    Canvas(Modifier.fillMaxSize()) {
        val opacity = motion.alpha
        val open = motion.expansion
        if (opacity <= 0f || open <= 0f) return@Canvas
        val metrics = motion.metrics
        val beam = metrics.beam(motion.bounds, motion.radius) ?: return@Canvas
        val span = beam.fadeSpan
        val origin = metrics.point(0f, beam.fadeStart)
        val left = minOf(beam.panel.left, beam.left.tip.x)
        val right = maxOf(beam.panel.right, beam.right.tip.x)
        val top = (beam.source.y - beam.fadeStart) / span
        withTransform({
            translate(origin.x, origin.y)
            rotate(metrics.edge.rotation, Offset.Zero)
            scale(1f, span, Offset.Zero)
        }) {
            drawRect(LENS_SHADE, Offset(left, top), Size(right - left, 1f - top), opacity)
        }
    }
}

// Smooth straight C2 fade: clamps to solid black above y = 0 (across the entire cutout) and
// eases cleanly to transparent by y = 1.
private val LENS_SHADE =
    Brush.verticalGradient(
        0f to Color.Black,
        0.12f to Color.Black.copy(alpha = 0.967f),
        0.24f to Color.Black.copy(alpha = 0.848f),
        0.37f to Color.Black.copy(alpha = 0.650f),
        0.50f to Color.Black.copy(alpha = 0.426f),
        0.64f to Color.Black.copy(alpha = 0.211f),
        0.78f to Color.Black.copy(alpha = 0.067f),
        0.90f to Color.Black.copy(alpha = 0.011f),
        1f to Color.Transparent,
        startY = 0f,
        endY = 1f,
    )

private const val BACKDROP_FADE_MS = 240

/** Add the flare to the same clockwise outline used by the fill, artwork and controls. */
private fun Path.addBeam(beam: LivePillBeam, metrics: LivePillMetrics) {
    fun point(p: Offset) = metrics.point(p.x, p.y)
    val left = point(beam.left.join)
    val leftControl = point(beam.left.control)
    val leftCap = point(beam.left.cap)
    val leftTip = point(beam.left.tip)
    val arc = point(beam.arcControl)
    val rightTip = point(beam.right.tip)
    val rightCap = point(beam.right.cap)
    val rightControl = point(beam.right.control)
    val right = point(beam.right.join)
    moveTo(left.x, left.y)
    cubicTo(leftControl.x, leftControl.y, leftCap.x, leftCap.y, leftTip.x, leftTip.y)
    quadraticTo(arc.x, arc.y, rightTip.x, rightTip.y)
    cubicTo(rightCap.x, rightCap.y, rightControl.x, rightControl.y, right.x, right.y)
    close()
}

/** Keep each cover paired with its own tint while a different card is appearing. */
private data class Backdrop(val image: ImageBitmap, val scrim: Color)

/**
 * The album art across the whole open panel, under a scrim, like in the shade's media controls.
 *
 * It stands still while the panel opens around it.
 */
@Composable
fun LivePillBackdropLayer(backdrop: ImageBitmap?, scrim: Color, motion: LivePillMotion) {
    val target = remember(backdrop, scrim) { backdrop?.let { Backdrop(it, scrim) } }
    AnimatedContent(
        target,
        Modifier.fillMaxSize(),
        transitionSpec = {
            // An incoming cover can obscure the old one. A plain surface needs an explicit exit.
            val fade =
                if (targetState == null) {
                    EnterTransition.None.togetherWith(fadeOut(tween(BACKDROP_FADE_MS)))
                } else {
                    fadeIn(tween(BACKDROP_FADE_MS))
                        .togetherWith(ExitTransition.KeepUntilTransitionsFinished)
                }
            fade.using(null)
        },
        label = "LivePillBackdrop",
    ) { shown ->
        if (shown == null) return@AnimatedContent
        val image = shown.image
        val gradient =
            remember(shown.scrim) {
                Brush.verticalGradient(
                    0f to shown.scrim.copy(alpha = SCRIM_TOP),
                    1f to shown.scrim.copy(alpha = SCRIM_BOTTOM),
                )
            }
        Canvas(Modifier.fillMaxSize()) {
            val opacity = ((motion.expansion - 0.1f) * 1.6f).coerceIn(0f, 1f) * motion.alpha
            if (opacity <= 0f) return@Canvas
            val width = maxOf(motion.width, motion.metrics.expandedWidth.toFloat())
            // While switching cards, follow the animated height, not the incoming card's target.
            val height =
                if (motion.expansion == 1f) motion.height
                else maxOf(motion.height, motion.openHeight)
            val left = motion.centerX - width / 2f
            val top = motion.top
            val crop = motion.metrics.backdropBounds(Rect(left, top, left + width, top + height))
            val zoom =
                maxOf(crop.width / image.width, crop.height / image.height) *
                    (1.12f - 0.12f * motion.expansion)
            val drawnWidth = image.width * zoom
            val drawnHeight = image.height * zoom
            drawImage(
                image,
                dstOffset =
                    IntOffset(
                        (crop.center.x - drawnWidth / 2f).roundToInt(),
                        (crop.center.y - drawnHeight / 2f).roundToInt(),
                    ),
                dstSize = IntSize(drawnWidth.roundToInt(), drawnHeight.roundToInt()),
                alpha = opacity,
            )
            // Move the gradient with the card instead of rebuilding it on every frame.
            inset(crop.left, crop.top, size.width - crop.right, size.height - crop.bottom) {
                drawRect(gradient, alpha = opacity)
            }
        }
    }
}

private const val SCRIM_TOP = MediaControlPanel.MEDIA_PLAYER_SCRIM_START_ALPHA
private const val SCRIM_BOTTOM = MediaControlPanel.MEDIA_PLAYER_SCRIM_END_ALPHA

/**
 * Blurs the full LivePill silhouette — both the rounded card and the curved beam above it — using a
 * single shared blur pass in SurfaceFlinger so translucent cards have no seam at the top edge.
 */
private class LivePillBlur(
    private val panel: BackgroundBlurDrawable,
    private val beamSlices: List<BackgroundBlurDrawable>,
) {
    fun draw(
        canvas: Canvas,
        card: RoundRect,
        beam: LivePillBeam?,
        metrics: LivePillMetrics,
        blurRadius: Int,
        opacity: Float,
    ) {
        panel.drawPanel(canvas, card, blurRadius, opacity)
        if (beam == null) {
            clearBeam()
            return
        }
        val edgeStart = maxOf(0f, beam.fadeStart).toInt()
        val edgeEnd = ceil(maxOf(beam.left.join.y, beam.right.join.y)).toInt()
        val span = edgeEnd - edgeStart
        if (span <= 0) {
            clearBeam()
            return
        }
        val alpha = (opacity * 255).roundToInt()
        val count = beamSlices.size
        for (i in 0 until count) {
            val slice = beamSlices[i]
            val s0 = edgeStart + span * i / count
            val s1 = edgeStart + span * (i + 1) / count
            if (s1 <= s0) {
                slice.clear()
                continue
            }
            val lx = maxOf(beam.left.xAt(s0.toFloat()), beam.left.xAt(s1.toFloat())) + 1f
            val rx = minOf(beam.right.xAt(s0.toFloat()), beam.right.xAt(s1.toFloat())) - 1f
            if (lx >= rx) {
                slice.clear()
                continue
            }
            val p0 = metrics.point(lx, s0.toFloat())
            val p1 = metrics.point(rx, s1.toFloat())
            val left = ceil(minOf(p0.x, p1.x)).toInt()
            val top = ceil(minOf(p0.y, p1.y)).toInt()
            val right = floor(maxOf(p0.x, p1.x)).toInt()
            val bottom = floor(maxOf(p0.y, p1.y)).toInt()
            if (left >= right || top >= bottom) {
                slice.clear()
                continue
            }
            slice.setBlurRadius(blurRadius)
            slice.setAlpha(alpha)
            slice.setCornerRadius(0f)
            slice.setBounds(left, top, right, bottom)
            slice.draw(canvas)
        }
    }

    fun clear() {
        panel.clear()
        clearBeam()
    }

    private fun clearBeam() {
        for (slice in beamSlices) slice.clear()
    }

    companion object {
        private const val BEAM_BLUR_SLICES = 12

        fun create(view: View): LivePillBlur? {
            val root = view.viewRootImpl ?: return null
            return LivePillBlur(
                panel = root.createBackgroundBlurDrawable(),
                beamSlices = List(BEAM_BLUR_SLICES) { root.createBackgroundBlurDrawable() },
            )
        }
    }
}

private fun BackgroundBlurDrawable.clear() {
    setBlurRadius(0)
    setBounds(0, 0, 0, 0)
}

/** Keep the compositor blur inside the rounded panel. */
private fun BackgroundBlurDrawable.drawPanel(
    canvas: Canvas,
    block: RoundRect,
    blurRadius: Int,
    opacity: Float,
) {
    val left = block.left.toInt() + 1
    val top = block.top.toInt() + 1
    val right = block.right.toInt()
    val bottom = block.bottom.toInt()
    if (left >= right || top >= bottom) {
        clear()
        return
    }
    setBlurRadius(blurRadius)
    val alpha = (opacity * 255).roundToInt()
    setAlpha(alpha)
    // Regions have whole-pixel bounds. Staying inside the block hides the rounding.
    setBounds(left, top, right, bottom)
    setCornerRadius(
        block.topLeftCornerRadius.x,
        block.topRightCornerRadius.x,
        block.bottomLeftCornerRadius.x,
        block.bottomRightCornerRadius.x,
    )
    draw(canvas)
}
