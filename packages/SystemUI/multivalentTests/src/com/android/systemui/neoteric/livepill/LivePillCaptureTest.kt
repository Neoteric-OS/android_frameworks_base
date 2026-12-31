/*
 * Copyright (C) 2026 Neoteric OS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.neoteric.livepill

import com.android.systemui.animation.Expandable
import com.android.systemui.neoteric.livepill.domain.captureStopAction
import com.android.systemui.neoteric.livepill.shared.LivePillAction
import com.android.systemui.statusbar.chips.screenrecord.ui.viewmodel.ScreenRecordChipViewModel
import com.android.systemui.statusbar.chips.ui.model.OngoingActivityChipModel.ClickBehavior
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LivePillCaptureTest {
    @Test
    fun stopRecordingBypassesToolbar() {
        var stops = 0
        val action =
            captureStopAction(
                ScreenRecordChipViewModel.KEY,
                "Stop",
                ClickBehavior.ExpandAction { error("Opened toolbar") },
            ) {
                stops++
            }
        assertEquals(LivePillAction.Tone.Neutral, action?.tone)
        checkNotNull(action).perform(Expandable())
        assertEquals(1, stops)
    }

    @Test
    fun countdownHasNoStopAction() {
        assertNull(captureStopAction(ScreenRecordChipViewModel.KEY, "Stop", ClickBehavior.None) {})
    }

    @Test
    fun sharingKeepsItsOwnAction() {
        var clicks = 0
        val action =
            captureStopAction("Share", "Stop", ClickBehavior.ExpandAction { clicks++ }) {
                error("Stopped unrelated recording")
            }
        checkNotNull(action).perform(Expandable())
        assertEquals(1, clicks)
    }
}
