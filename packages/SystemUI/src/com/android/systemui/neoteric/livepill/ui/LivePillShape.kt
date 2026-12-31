/*
 * Copyright (C) 2026 Neoteric OS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.neoteric.livepill.ui

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.util.lerp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

/**
 * A cookie that turns into a soft square as [squareness] goes from 0 to 1.
 *
 * Both are described by how far their edge is from the center in each direction, so anything in
 * between is a shape as well. [turn] rotates the cookie, in radians; the square stays upright.
 */
class CookieShape(private val squareness: Float, private val turn: Float) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline =
        polarOutline(size) { angle ->
            val cookie = 1f - DENT + DENT * cos(LOBES * (angle + turn))
            lerp(cookie, superellipse(angle, SOFT_SQUARE), squareness)
        }

    private companion object {
        const val LOBES = 9
        const val DENT = 0.055f
    }
}

/** A circle that turns into a soft square as [squareness] goes from 0 to 1. */
class SquircleShape(private val squareness: Float) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        // Below a circle's exponent the sides would cave in.
        val exponent = lerp(CIRCLE, SOFT_SQUARE, squareness).coerceAtLeast(CIRCLE)
        return polarOutline(size) { angle -> superellipse(angle, exponent) }
    }
}

private const val CIRCLE = 2f
private const val SOFT_SQUARE = 5f
private const val OUTLINE_STEPS = 144

private fun superellipse(angle: Float, exponent: Float): Float =
    (abs(cos(angle)).pow(exponent) + abs(sin(angle)).pow(exponent)).pow(-1f / exponent)

/** An outline given by how far it is from the center in each direction, 1 being a circle. */
private inline fun polarOutline(size: Size, reachAt: (Float) -> Float): Outline {
    val path = Path()
    val centerX = size.width / 2f
    val centerY = size.height / 2f
    for (step in 0 until OUTLINE_STEPS) {
        val angle = step * 2f * PI.toFloat() / OUTLINE_STEPS
        val reach = reachAt(angle)
        val x = centerX + centerX * reach * cos(angle)
        val y = centerY + centerY * reach * sin(angle)
        if (step == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    return Outline.Generic(path)
}
