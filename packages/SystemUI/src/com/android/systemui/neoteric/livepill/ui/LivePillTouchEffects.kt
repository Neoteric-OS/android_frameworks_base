/*
 * Copyright (C) 2026 Neoteric OS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.neoteric.livepill.ui

import android.graphics.BlendMode
import android.graphics.Color as AndroidColor
import android.view.View
import android.widget.FrameLayout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.viewinterop.AndroidView
import com.android.systemui.surfaceeffects.core.ripple.RippleAnimationConfig
import com.android.systemui.surfaceeffects.core.ripple.RippleShader
import com.android.systemui.surfaceeffects.core.turbulencenoise.TurbulenceNoiseAnimationConfig
import com.android.systemui.surfaceeffects.core.turbulencenoise.TurbulenceNoiseShader
import com.android.systemui.surfaceeffects.view.ripple.MultiRippleController
import com.android.systemui.surfaceeffects.view.ripple.MultiRippleView
import com.android.systemui.surfaceeffects.view.ripple.RippleAnimation
import com.android.systemui.surfaceeffects.view.turbulencenoise.TurbulenceNoiseController
import com.android.systemui.surfaceeffects.view.turbulencenoise.TurbulenceNoiseView

/**
 * How a player answers to touch, the same as in the shade: a wave runs from the button across the
 * whole panel, and when music starts, the panel shimmers for a while.
 */
class LivePillTouchEffects(private val motion: LivePillMotion) {
    private var ripples: MultiRippleController? = null
    private var shimmer: TurbulenceNoiseController? = null
    private var isStartRequested = false

    /** Sends a wave out from [center], which is relative to the window. */
    fun ripple(center: Offset, color: Color) {
        val metrics = motion.metrics
        // Far enough to leave the panel from anywhere within it.
        val extent = metrics.expandedWidth * 2f
        ripples?.play(
            RippleAnimation(
                RippleAnimationConfig(
                    RippleShader.RippleShape.CIRCLE,
                    duration = 1_500L,
                    centerX = center.x,
                    centerY = center.y,
                    maxWidth = extent,
                    maxHeight = extent,
                    pixelDensity = metrics.density,
                    color = color.toArgb(),
                    opacity = 100,
                    sparkleStrength = 0f,
                    shouldDistort = false,
                )
            )
        )
    }

    /** The user pressed play. Whether and when that starts the music is up to the player. */
    fun onPlayRequested() {
        isStartRequested = true
    }

    fun onPlayingChanged(isPlaying: Boolean, color: Color) {
        if (isPlaying && isStartRequested) shimmer(color)
        isStartRequested = false
    }

    private fun shimmer(color: Color) {
        shimmer?.play(
            TurbulenceNoiseShader.Companion.Type.SIMPLEX_NOISE,
            TurbulenceNoiseAnimationConfig(
                gridCount = 2.14f,
                luminosityMultiplier = 0.6f,
                noiseMoveSpeedX = 0.42f,
                color = color.toArgb(),
                screenColor = AndroidColor.BLACK,
                width = motion.metrics.expandedWidth.toFloat(),
                height = motion.openHeight,
                maxDuration = SHIMMER_MS,
                fadeInDuration = SHIMMER_FADE_MS,
                fadeOutDuration = SHIMMER_FADE_MS,
                pixelDensity = motion.metrics.density,
                lumaMatteBlendFactor = 0.26f,
                lumaMatteOverallBrightness = 0.09f,
            ),
        )
    }

    /** Draws the effects. Belongs between the album art and the controls. */
    @Composable
    fun Layer() {
        AndroidView(
            factory = { context ->
                val rippleView = MultiRippleView(context, null)
                val shimmerView = TurbulenceNoiseView(context, null)
                shimmerView.setBlendMode(BlendMode.SCREEN)
                ripples = MultiRippleController(rippleView)
                shimmer = TurbulenceNoiseController(shimmerView)
                FrameLayout(context).apply {
                    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
                    addView(rippleView)
                    addView(shimmerView)
                }
            },
            modifier = Modifier.fillMaxSize(),
            onRelease = {
                shimmer?.finish()
                shimmer = null
                ripples = null
            },
        )
    }

    private companion object {
        const val SHIMMER_MS = 5_500f
        const val SHIMMER_FADE_MS = 1_350f
    }
}
