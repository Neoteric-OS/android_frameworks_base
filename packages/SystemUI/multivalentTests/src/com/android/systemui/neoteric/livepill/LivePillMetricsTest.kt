/*
 * Copyright (C) 2026 Neoteric OS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.neoteric.livepill

import androidx.compose.ui.geometry.Rect
import com.android.systemui.neoteric.livepill.ui.LivePillBeam
import com.android.systemui.neoteric.livepill.ui.LivePillEdge
import com.android.systemui.neoteric.livepill.ui.measureLivePill
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LivePillMetricsTest {
    @Test
    fun portrait_topPaddingAlignsCapsuleWithIconsWithoutResizing() {
        val camera = Rect(518f, 47f, 562f, 91f)
        val metrics = measureLivePill(1080, 2392, 126, 2.625f, false, LivePillEdge.Top, camera, 12)
        val row = metrics.compactRowSize(89, 74, rtl = false, centerMedia = true)
        val bounds = metrics.restingBounds(row.width.toFloat(), row.shift)
        assertEquals(69f, metrics.statusBarContentCenterY, 0f)
        assertEquals(camera.center, bounds.center)
        assertEquals(89.25f, bounds.height, 0f)
        assertEquals(228f, bounds.width, 0f)
        assertEquals(147f, metrics.expandedInset, 0f)
    }

    @Test
    fun portrait_largePaddingKeepsCapsuleInBarAndCutoutCovered() {
        for (top in listOf(3f, 8f)) {
            val camera = Rect(172f, top, 188f, top + 16f)
            val metrics = measureLivePill(360, 800, 32, 1f, false, LivePillEdge.Top, camera, 12)
            val bounds = metrics.restingBounds(120f)
            assertTrue(bounds.top <= camera.top && bounds.bottom >= camera.bottom)
            assertTrue(bounds.top >= 0f && bounds.bottom <= metrics.statusBarHeight)
        }
    }

    @Test
    fun landscape_ignoresStatusBarTopPadding() {
        val camera = Rect(6f, 146f, 30f, 170f)
        val metrics = measureLivePill(800, 360, 24, 1f, false, LivePillEdge.Left, camera)
        val padded = measureLivePill(800, 360, 24, 1f, false, LivePillEdge.Left, camera, 12)
        assertEquals(metrics, padded)
    }

    @Test
    fun portrait_cardClearsCutoutAndStatusBar() {
        val camera = Rect(168f, 5f, 192f, 29f)
        val metrics = measureLivePill(360, 800, 32, 1f, false, LivePillEdge.Top, camera)
        assertTrue(metrics.expandedBounds(210f).top > camera.bottom)
        assertTrue(metrics.expandedBounds(210f).top > metrics.statusBarHeight)
        assertTrue(metrics.expandedInset >= metrics.inset)
    }

    @Test
    fun beam_wrapsTheCameraAndKeepsTheCardBelowStatusIcons() {
        val camera = Rect(595f, 50f, 666f, 121f)
        val metrics = measureLivePill(1260, 2800, 162, 3f, false, LivePillEdge.Top, camera)
        val card = metrics.expandedBounds(600f)
        val beam = checkNotNull(metrics.beam(card, metrics.expandedRadius))
        assertTrue(card.top > metrics.statusBarHeight)
        assertEquals(camera.center.x, beam.source.x, 0f)
        assertTrue(beam.source.y < camera.top)
        val lens = beam.boundsThrough(camera.center.y)
        val halfway = beam.boundsThrough((camera.center.y + card.top) / 2f)
        assertTrue(lens.width > beam.camera.width)
        assertTrue(halfway.width > lens.width)
        assertTrue(halfway.width < beam.boundsThrough(card.top).width)
    }

    @Test
    fun beam_leavesBothCornerArcsWhileTheyAreStillRising() {
        val camera = Rect(174f, 6f, 198f, 30f)
        val metrics = measureLivePill(412, 800, 36, 1f, false, LivePillEdge.Top, camera)
        val card = metrics.expandedBounds(200f)
        val beam = checkNotNull(metrics.beam(card, metrics.expandedRadius))
        assertTrue(beam.left.join.x < beam.left.corner.x)
        assertTrue(beam.right.join.x > beam.right.corner.x)
        for (side in listOf(beam.left, beam.right)) {
            assertTrue(side.join.y > card.top && side.join.y < side.corner.y)
            val radial = side.join - side.corner
            val slope = side.control - side.join
            assertEquals(metrics.expandedRadius, radial.getDistance(), 0.001f)
            assertEquals(0f, radial.x * slope.x + radial.y * slope.y, 0.01f)
        }
    }

    @Test
    fun beam_scalesFromSmallPunchHolesToWideNotches() {
        for (cameraDp in
            listOf(
                Rect(172f, 9f, 188f, 25f),
                Rect(167f, 4f, 193f, 30f),
                Rect(154f, 4f, 206f, 22f),
                Rect(116f, 0f, 244f, 34f),
            )) {
            for (density in listOf(1f, 2.625f, 4f)) {
                val camera = Rect(cameraDp.topLeft * density, cameraDp.bottomRight * density)
                val metrics =
                    measureLivePill(
                        (360 * density).toInt(),
                        (800 * density).toInt(),
                        (36 * density).toInt(),
                        density,
                        false,
                        LivePillEdge.Top,
                        camera,
                    )
                val card = metrics.expandedBounds(200f * density)
                val beam = checkNotNull(metrics.beam(card, metrics.expandedRadius))
                assertEquals(camera.center.x, beam.source.x, 0f)
                assertTrue(beam.source.y < camera.top)
                assertEquals(beam.source.y, metrics.backdropBounds(card).top, 0.001f)
                assertTrue(beam.left.join.x >= card.left && beam.right.join.x <= card.right)
                assertCoversCutout(beam)
                assertTrue(beam.boundsThrough(29f * density).width < card.width)
            }
        }
    }

    @Test
    fun beam_fadesStraightFromCutoutAndReservesTheCurvedSpanForStatusIcons() {
        val camera = Rect(168f, 7f, 192f, 31f)
        val metrics = measureLivePill(360, 800, 36, 1f, false, LivePillEdge.Top, camera)
        val card = metrics.expandedBounds(200f)
        val beam = checkNotNull(metrics.beam(card, metrics.expandedRadius))
        assertEquals(camera.bottom, beam.fadeStart, 0.001f)
        assertTrue(beam.fadeEnd > card.top)
        for (side in listOf(beam.left, beam.right)) {
            val curve = (side.tip + side.cap * 3f + side.control * 3f + side.join) / 8f
            assertEquals(curve.x, side.xAt(curve.y), 0.01f)
        }
    }

    @Test
    fun beam_landscapeMirrorsTheLensAndJoinsBothCornersOnShortCards() {
        for (edge in listOf(LivePillEdge.Left, LivePillEdge.Right)) {
            val camera =
                if (edge == LivePillEdge.Left) Rect(6f, 168f, 30f, 192f)
                else Rect(770f, 168f, 794f, 192f)
            val metrics = measureLivePill(800, 360, 24, 1f, false, edge, camera)
            val card = metrics.expandedBounds(88f)
            val radius = metrics.panelRadius(card.height)
            val beam = checkNotNull(metrics.beam(card, radius))
            assertEquals(camera.center, metrics.point(beam.camera.center.x, beam.camera.center.y))
            assertEquals(metrics.expandedInset, beam.panel.top, 0f)
            val crop = metrics.backdropBounds(card)
            val cameraEdge = metrics.point(beam.source.x, beam.source.y)
            assertCoversCutout(beam)
            assertEquals(camera.center.y, cameraEdge.y, 0.001f)
            assertTrue(
                if (edge == LivePillEdge.Left) cameraEdge.x < camera.left
                else cameraEdge.x > camera.right
            )
            assertEquals(
                cameraEdge.x,
                if (edge == LivePillEdge.Left) crop.left else crop.right,
                0.001f,
            )
            assertTrue(beam.left.join.x in beam.panel.left..beam.left.corner.x)
            assertTrue(beam.right.join.x in beam.right.corner.x..beam.panel.right)
            assertEquals(radius, (beam.left.join - beam.left.corner).getDistance(), 0.001f)
            assertEquals(radius, (beam.right.join - beam.right.corner).getDistance(), 0.001f)
        }
    }

    private fun assertCoversCutout(beam: LivePillBeam) {
        val camera = beam.camera
        assertTrue(beam.left.tip.y < camera.top && beam.right.tip.y < camera.top)
        assertTrue(beam.left.tip.x < camera.left && beam.right.tip.x > camera.right)
        for (i in 0..16) {
            val y = camera.top + i * camera.height / 16f
            assertTrue(beam.left.xAt(y) <= camera.left)
            assertTrue(beam.right.xAt(y) >= camera.right)
        }
        assertTrue(beam.fadeStart >= camera.bottom)
        assertTrue(beam.fadeEnd > beam.panel.top)
    }

    @Test
    fun beam_skipsMissingCutoutAndRestingCapsule() {
        val metrics = measureLivePill(360, 800, 32, 1f, false, LivePillEdge.Top, null)
        val card = metrics.expandedBounds(210f)
        assertTrue(card.top > metrics.statusBarHeight)
        assertNull(metrics.beam(card, metrics.expandedRadius))
        val withCamera = metrics.copy(cutout = Rect(168f, 5f, 192f, 29f))
        assertNull(withCamera.beam(withCamera.restingBounds(120f), withCamera.rowHeight / 2f))
    }

    @Test
    fun landscape_centersOnCameraAndOpensInwardOnBothSides() {
        for (edge in listOf(LivePillEdge.Left, LivePillEdge.Right)) {
            val left = edge == LivePillEdge.Left
            val camera = if (left) Rect(6f, 146f, 30f, 170f) else Rect(770f, 146f, 794f, 170f)
            val metrics = measureLivePill(800, 360, 24, 1f, false, edge, camera)
            val compact = metrics.restingBounds(120f)
            val card = metrics.expandedBounds(210f)
            assertEquals(camera.center, compact.center)
            val row = metrics.compactRowSize(32, 56, rtl = false)
            assertEquals(
                camera.center,
                metrics.restingBounds(row.width.toFloat(), row.shift).center,
            )
            assertEquals(112 + metrics.cutoutWidth, row.width)
            assertTrue(compact.height > compact.width)
            assertTrue(metrics.cutoutWidth > camera.height)
            assertEquals(420f, card.width, 0f)
            assertEquals(210f, card.height, 0f)
            assertTrue(if (left) card.left > camera.right else card.right < camera.left)
            assertTrue(edge.inward(card.center.x - compact.center.x, 0f) > 0f)
            assertEquals(0f, edge.along(10f, 0f), 0f)
            val tall = metrics.expandedBounds(330f)
            assertTrue(tall.top >= 0f && tall.bottom <= 360f)
        }
    }

    @Test
    fun rightCameraRemainsFixedWhenTheWindowResizes() {
        val camera = Rect(1540f, 336f, 1588f, 384f)
        val full = measureLivePill(1600, 720, 48, 2f, false, LivePillEdge.Right, camera)
        val narrow = full.copy(windowWidth = 80)
        val compact = narrow.restingBounds(220f)
        assertEquals(camera.center.x, compact.center.x + 1520f, 0f)
        assertEquals(camera.center.y, compact.center.y, 0f)
        assertEquals(camera.center, full.restingBounds(220f).center)
    }

    @Test
    fun landscapeWithoutCameraLimitsCardToShortDisplay() {
        val metrics = measureLivePill(420, 280, 24, 1f, false, LivePillEdge.Left, null)
        val bounds = metrics.expandedBounds(metrics.maxPanelHeight.toFloat())
        assertTrue(bounds.top >= 0f && bounds.bottom <= 280f)
        assertTrue(bounds.left >= 0f && bounds.right <= 420f)
        assertEquals(0, metrics.cutoutWidth)
    }

    @Test
    fun compactMedia_centersUnequalEmblemsWithoutChangingWidth() {
        val camera = Rect(595f, 50f, 666f, 121f)
        val metrics = measureLivePill(1260, 2800, 162, 3f, false, LivePillEdge.Top, camera)
        for (rtl in listOf(false, true)) {
            val row = metrics.compactRowSize(102, 84, rtl, centerMedia = true)
            val bounds = metrics.restingBounds(row.width.toFloat(), row.shift)
            assertEquals(camera.center.x, bounds.center.x, 0f)
            assertEquals(102 + metrics.compactGap + 84, row.width)
            assertEquals(81f, bounds.center.y, 0f)
            assertEquals(102f, bounds.height, 0f)
        }
    }

    @Test
    fun compactStatus_growsOnlyOnTheLabelSideOfTheCamera() {
        val camera = Rect(168f, 5f, 192f, 29f)
        val metrics = measureLivePill(360, 800, 32, 1f, false, LivePillEdge.Top, camera)
        for (label in listOf(28, 52, 87)) {
            val row = metrics.compactRowSize(32, label, rtl = false)
            val bounds = metrics.restingBounds(row.width.toFloat(), row.shift)
            assertEquals(camera.left - 4f - 32f, bounds.left, 0f)
            assertEquals(camera.right + 4f + label, bounds.right, 0f)
            val rtl = metrics.compactRowSize(32, label, rtl = true)
            assertEquals(-row.shift, rtl.shift, 0f)
            assertEquals(row.width, rtl.width)
        }
    }

    @Test
    fun compactRowWithoutCutout_wrapsBothSidesAtTheDisplayCenter() {
        val metrics = measureLivePill(360, 800, 32, 1f, false, LivePillEdge.Top, null)
        val row = metrics.compactRowSize(28, 61, false)
        assertEquals(28 + 6 + 61, row.width)
        assertEquals(0f, row.shift, 0f)
    }

    @Test
    fun landscape_widenedRestingCapsuleStaysAnchoredToEdgeAndCoversCamera() {
        for (edge in listOf(LivePillEdge.Left, LivePillEdge.Right)) {
            val left = edge == LivePillEdge.Left
            val camera = if (left) Rect(6f, 168f, 30f, 192f) else Rect(770f, 168f, 794f, 192f)
            val metrics = measureLivePill(800, 360, 24, 1f, false, edge, camera)
            assertTrue(metrics.maxCompactDepth > metrics.rowHeight)
            val widened = metrics.restingBounds(120f, depth = metrics.maxCompactDepth.toFloat())
            assertEquals(metrics.maxCompactDepth.toFloat(), widened.width, 0.001f)
            assertEquals(120f, widened.height, 0.001f)
            assertEquals(camera.center.y, widened.center.y, 0.001f)
            assertTrue(widened.left <= camera.left && widened.right >= camera.right)
            if (left) {
                assertEquals(metrics.inset, widened.left, 0.001f)
            } else {
                assertEquals(800f - metrics.inset, widened.right, 0.001f)
            }
        }
        val portrait = measureLivePill(360, 800, 32, 1f, false, LivePillEdge.Top, null)
        assertEquals(portrait.rowHeight.toInt(), portrait.maxCompactDepth)
    }

    @Test
    fun restingBoundsCoverOnlyTheCapsuleOnEveryEdge() {
        for (edge in LivePillEdge.entries) {
            for (rtl in listOf(false, true)) {
                val metrics = measureLivePill(800, 360, 24, 1f, rtl, edge, null)
                val compact = metrics.restingBounds(120f)
                assertEquals(120f, if (metrics.vertical) compact.height else compact.width, 0f)
                assertEquals(
                    metrics.point(metrics.center, metrics.inset + metrics.rowHeight / 2f),
                    compact.center,
                )
            }
        }
    }
}
