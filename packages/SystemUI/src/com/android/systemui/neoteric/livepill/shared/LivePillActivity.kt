/*
 * Copyright (C) 2026 Neoteric OS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.neoteric.livepill.shared

import android.graphics.drawable.Drawable
import android.media.session.MediaController
import androidx.annotation.ColorInt
import androidx.compose.ui.graphics.ImageBitmap
import com.android.systemui.animation.Expandable
import com.android.systemui.common.shared.model.Icon
import com.android.systemui.media.controls.shared.model.MediaAction
import com.android.systemui.media.remedia.shared.model.MediaColorScheme
import com.android.systemui.statusbar.chips.ui.model.OngoingActivityChipModel

/** One thing that is happening right now, whatever part of the system it came from. */
data class LivePillActivity(
    val key: String,
    val rank: Rank,
    /** Single-color glyph identifying the activity. */
    val icon: Icon?,
    /** Who is behind the activity, usually an app name. */
    val source: String,
    val title: String,
    val text: String? = null,
    /** Live value such as a timer. Shares its type with the status bar chips it may come from. */
    val metric: OngoingActivityChipModel.Content? = null,
    /** Completion in 0..1, when the activity reports determinate progress. */
    val level: Float? = null,
    @ColorInt val accent: Int? = null,
    val media: LivePillMedia? = null,
    val torchStrength: LivePillTorchStrength? = null,
    val actions: List<LivePillAction> = emptyList(),
    val open: (() -> Unit)? = null,
    /** Uid of the owning app. The activity is not shown while that app is on screen. */
    val uid: Int? = null,
    /** Short device status shown opposite the icon in place of a full heading. */
    val isCompactStatus: Boolean = false,
) {
    enum class Rank {
        /** The screen is being recorded, shared or cast. */
        Capture,
        Call,
        /** Promoted notifications and running timers. */
        Live,
        /** Determinate background work, like a download. */
        Task,
        Media,
        /** Hardware the user left on. */
        Tool,
    }
}

data class LivePillAction(
    val label: String,
    val tone: Tone = Tone.Neutral,
    val collapseOnPerform: Boolean = true,
    val perform: (Expandable) -> Unit,
) {
    enum class Tone {
        Neutral,
        Positive,
        Destructive,
    }
}

/** Brightness controls for a torch that exposes more than one nonzero level. */
data class LivePillTorchStrength(
    val level: Int,
    val max: Int,
    val preview: (Int) -> Unit,
    val commit: (Int) -> Unit,
    val onAdjusting: (Boolean) -> Unit,
)

data class LivePillMedia(
    val appIcon: LivePillAppIcon?,
    /** Square cover. */
    val artwork: ImageBitmap?,
    /** The whole picture, for use behind the controls. Present if [artwork] is. */
    val backdrop: ImageBitmap?,
    val colorScheme: MediaColorScheme?,
    val isPlaying: Boolean,
    val previous: MediaAction?,
    val playPause: MediaAction?,
    val next: MediaAction?,
    /** What the app itself offers, such as liking a song; most important first. */
    val extras: List<MediaAction>,
    /** Null when the session is gone or doesn't expose playback. */
    val controller: MediaController?,
    /** Where the sound goes, or null if that isn't known by name. */
    val outputName: String?,
    /** Symbol of where the sound goes, or null if that isn't known. */
    val outputIcon: Drawable?,
    val openOutputSwitcher: (Expandable) -> Unit,
)

/** The launcher icon of an app. */
data class LivePillAppIcon(
    val image: ImageBitmap,
    /** Whether this is only the symbol, to be drawn in a color of choice. */
    val isSymbol: Boolean,
)

/** Tracks arrival across sources for one enabled LivePill session. */
class LivePillActivityOrder {
    private val active = LinkedHashMap<String, LivePillActivity>()

    fun rankActivities(
        activities: List<LivePillActivity>,
        visibleUids: Set<Int>,
    ): List<LivePillActivity> {
        // Sources deliver simultaneous entries newest first. Replacing an existing key updates
        // its contents without treating a track change or torch level adjustment as a new start,
        // except when a paused media session resumes playback.
        active.keys.retainAll(activities.mapTo(mutableSetOf()) { it.key })
        for (activity in activities.asReversed()) {
            val previous = active[activity.key]
            val resumedPlaying =
                previous?.media?.isPlaying == false && activity.media?.isPlaying == true
            if (resumedPlaying) active.remove(activity.key)
            active[activity.key] = activity
        }

        // Keep hidden entries in the order so returning from their app doesn't promote them.
        return active.values.filter { it.uid == null || it.uid !in visibleUids }.asReversed()
    }
}

/**
 * Which activity to present, given that the user may have switched to [selectedKey].
 *
 * A newly started activity takes precedence over an earlier manual selection.
 */
fun resolveSelection(
    activities: List<LivePillActivity>,
    selectedKey: String?,
    topKeyWhenSelected: String?,
): LivePillActivity? {
    val top = activities.firstOrNull() ?: return null
    if (top.key != topKeyWhenSelected) return top
    return activities.firstOrNull { it.key == selectedKey } ?: top
}
