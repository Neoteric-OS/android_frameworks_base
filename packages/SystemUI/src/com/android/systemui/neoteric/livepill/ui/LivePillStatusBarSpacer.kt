/*
 * Copyright (C) 2026 Neoteric OS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.neoteric.livepill.ui

import android.view.View
import com.android.systemui.neoteric.livepill.data.LivePillFootprint
import com.android.systemui.res.R
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.suspendCancellableCoroutine

/** Reserves space for LivePill so status icons can overflow normally on either side. */
class LivePillStatusBarSpacer(statusBar: View) {
    private val sides =
        listOf<View>(
            statusBar.requireViewById(R.id.status_bar_start_side_container),
            statusBar.requireViewById(R.id.status_bar_end_side_container),
        )

    suspend fun keepClear(footprint: Flow<LivePillFootprint?>) {
        var latest: LivePillFootprint? = null
        try {
            footprint.collectLatest { current ->
                latest = current
                val onLayout =
                    View.OnLayoutChangeListener { side, _, _, _, _, _, _, _, _ ->
                        // Changing the padding isn't allowed in the middle of a layout pass.
                        side.post { side.yieldTo(latest) }
                    }
                sides.forEach { it.yieldTo(current) }
                if (current == null) return@collectLatest
                sides.forEach { it.addOnLayoutChangeListener(onLayout) }
                try {
                    suspendCancellableCoroutine<Unit> {}
                } finally {
                    sides.forEach { it.removeOnLayoutChangeListener(onLayout) }
                }
            }
        } finally {
            latest = null
            sides.forEach { it.yieldTo(null) }
        }
    }

    private fun View.yieldTo(footprint: LivePillFootprint?) {
        if (footprint == null) {
            if (paddingLeft != 0 || paddingRight != 0) {
                setPadding(0, paddingTop, 0, paddingBottom)
            }
            return
        }
        val location = IntArray(2).also(::getLocationInWindow)
        val left = location[0]
        val right = left + width
        val isLeftOfLivePill = left + right < footprint.left + footprint.right
        val padding =
            (if (isLeftOfLivePill) right - footprint.left else footprint.right - left).coerceIn(
                0,
                width,
            )
        val newLeft = if (isLeftOfLivePill) 0 else padding
        val newRight = if (isLeftOfLivePill) padding else 0
        if (paddingLeft != newLeft || paddingRight != newRight) {
            setPadding(newLeft, paddingTop, newRight, paddingBottom)
        }
    }
}
