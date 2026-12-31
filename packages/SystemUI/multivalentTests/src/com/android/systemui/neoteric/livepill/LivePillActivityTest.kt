/*
 * Copyright (C) 2026 Neoteric OS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.neoteric.livepill

import android.app.Notification
import android.app.PendingIntent
import android.app.Person
import android.content.Intent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SmallTest
import com.android.systemui.SysuiTestCase
import com.android.systemui.neoteric.livepill.domain.LivePillNotificationSource.Companion.progress
import com.android.systemui.neoteric.livepill.domain.LivePillNotificationSource.Companion.rankOf
import com.android.systemui.neoteric.livepill.shared.LivePillActivity
import com.android.systemui.neoteric.livepill.shared.LivePillActivity.Rank
import com.android.systemui.neoteric.livepill.shared.LivePillActivityOrder
import com.android.systemui.neoteric.livepill.shared.LivePillMedia
import com.android.systemui.neoteric.livepill.shared.resolveSelection
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith

@SmallTest
@RunWith(AndroidJUnit4::class)
class LivePillActivityTest : SysuiTestCase() {

    private val order = LivePillActivityOrder()
    private val torch = activity("flashlight", Rank.Tool)
    private val call = activity("call", Rank.Call, uid = 1)
    private val timer = activity("timer", Rank.Live, uid = 2)
    private val ride = activity("ride", Rank.Live, uid = 3)
    private val music = activity("music", Rank.Media, uid = 4)

    @Test
    fun ranking_preservesOrderWithinNewNotificationBatch() {
        val download = activity("download", Rank.Task)
        rank(music)
        val ranked = rank(download, ride, timer, call, music)
        assertThat(ranked).containsExactly(download, ride, timer, call, music).inOrder()
    }

    @Test
    fun torchTakesOverMediaAndReturnsToItWhenTurnedOff() {
        rank(music)
        assertThat(rank(music, torch)).containsExactly(torch, music).inOrder()
        val changed = music.copy(title = "Next track")
        assertThat(rank(changed, torch)).containsExactly(torch, changed).inOrder()
        assertThat(rank(changed)).containsExactly(changed)
    }

    @Test
    fun latestStartWinsAcrossSourcesAndRestartingCountsAsNew() {
        rank(torch)
        assertThat(rank(music, torch)).containsExactly(music, torch).inOrder()
        assertThat(rank(timer, music, torch)).containsExactly(timer, music, torch).inOrder()
        rank(timer, music)
        val ranked = rank(timer, music, torch)
        assertThat(ranked).containsExactly(torch, timer, music).inOrder()
        assertThat(resolveSelection(ranked, music.key, timer.key)).isEqualTo(torch)
    }

    @Test
    fun openingPlayerHidesMediaUntilLeavingTheApp() {
        assertThat(rank(music)).containsExactly(music)
        val player = setOf(checkNotNull(music.uid))
        assertThat(order.rankActivities(listOf(music), player)).isEmpty()
        val next = music.copy(title = "Next track")
        assertThat(order.rankActivities(listOf(next), player)).isEmpty()
        assertThat(rank(next)).containsExactly(next)
    }

    @Test
    fun hiddenMediaReturningDoesNotDisplaceNewerTorch() {
        order.rankActivities(listOf(music), setOf(4))
        assertThat(order.rankActivities(listOf(music, torch), setOf(4))).containsExactly(torch)
        assertThat(rank(music, torch)).containsExactly(torch, music).inOrder()
    }

    @Test
    fun pausedMediaResumingPlaybackPromotesAboveOtherSessions() {
        val first = mediaActivity("media:a:0", isPlaying = true, uid = 10)
        val second = mediaActivity("media:b:0", isPlaying = false, uid = 11)
        assertThat(rank(first, second)).containsExactly(first, second).inOrder()
        val firstPaused = first.copy(media = first.media?.copy(isPlaying = false))
        val secondPlaying = second.copy(media = second.media?.copy(isPlaying = true))
        val ranked = rank(firstPaused, secondPlaying)
        assertThat(ranked).containsExactly(secondPlaying, firstPaused).inOrder()
        assertThat(resolveSelection(ranked, first.key, first.key)).isEqualTo(secondPlaying)
    }

    @Test
    fun hidingForegroundPlayerFallsBackToSecondActiveMediaSession() {
        val first = mediaActivity("media:a:0", isPlaying = true, uid = 10)
        val second = mediaActivity("media:b:0", isPlaying = false, uid = 11)
        assertThat(order.rankActivities(listOf(first, second), setOf(10))).containsExactly(second)
    }

    @Test
    fun ranking_hidesActivityWhileItsAppIsVisible() {
        assertThat(order.rankActivities(listOf(call, music), setOf(1))).containsExactly(music)
    }

    @Test
    fun selection_withoutChoice_isNewest() {
        rank(music)
        assertThat(resolveSelection(rank(call, music), null, null)).isEqualTo(call)
        assertThat(resolveSelection(emptyList(), "music", "call")).isNull()
    }

    @Test
    fun selection_survivesUnrelatedActivityEndingAndUpdates() {
        rank(ride, music)
        val ranked = rank(timer, ride, music)
        assertThat(resolveSelection(ranked, music.key, timer.key)).isEqualTo(music)
        val updated = rank(timer.copy(title = "Updated timer"), music)
        assertThat(resolveSelection(updated, music.key, timer.key)).isEqualTo(music)
    }

    @Test
    fun selection_yieldsToNewNotificationEvenAtSamePriority() {
        val ranked = rank(ride, timer, music)
        assertThat(resolveSelection(ranked, timer.key, timer.key)).isEqualTo(ride)
        assertThat(resolveSelection(ranked, music.key, timer.key)).isEqualTo(ride)
        assertThat(resolveSelection(ranked, timer.key, ride.key)).isEqualTo(timer)
    }

    @Test
    fun selection_fallsBackToNextVisibleNotificationBeforeMedia() {
        val ranked = order.rankActivities(listOf(ride, call, timer, music), setOf(1, 3))
        assertThat(resolveSelection(ranked, ride.key, ride.key)).isEqualTo(timer)
    }

    @Test
    fun selection_fallsBackWhenChosenActivityEnds() {
        assertThat(resolveSelection(rank(timer), "music", timer.key)).isEqualTo(timer)
    }

    @Test
    fun notificationsWithoutDeterminateOngoingWork_areNotLiveActivities() {
        assertThat(rankOf(builder().build())).isNull()
        assertThat(rankOf(builder().setOngoing(true).build())).isNull()
        assertThat(rankOf(builder().setProgress(100, 40, false).build())).isNull()
        assertThat(rankOf(builder().setOngoing(true).setProgress(0, 0, true).build())).isNull()
    }

    @Test
    fun ongoingWork_isRankedByKind() {
        val download = builder().setOngoing(true).setProgress(100, 40, false).build()
        val stopwatch = builder().setOngoing(true).setUsesChronometer(true).build()
        val hangUp =
            PendingIntent.getBroadcast(mContext, 0, Intent("x"), PendingIntent.FLAG_IMMUTABLE)
        val person = Person.Builder().setName("Ada").build()
        val ongoingCall =
            builder().setStyle(Notification.CallStyle.forOngoingCall(person, hangUp)).build()

        assertThat(rankOf(download)).isEqualTo(Rank.Task)
        assertThat(rankOf(stopwatch)).isEqualTo(Rank.Live)
        assertThat(rankOf(ongoingCall)).isEqualTo(Rank.Call)
    }

    @Test
    fun progress_staysInRangeWhenAppOvershoots() {
        assertThat(builder().setProgress(50, 20, false).build().progress()).isEqualTo(0.4f)
        assertThat(builder().setProgress(50, 80, false).build().progress()).isEqualTo(1f)
        assertThat(builder().setProgress(50, -5, false).build().progress()).isEqualTo(0f)
    }

    private fun rank(vararg activities: LivePillActivity) =
        order.rankActivities(activities.toList(), emptySet())

    private fun builder() =
        Notification.Builder(mContext, "channel").setSmallIcon(android.R.drawable.star_on)

    private fun mediaActivity(key: String, isPlaying: Boolean, uid: Int) =
        LivePillActivity(
            key = key,
            rank = Rank.Media,
            icon = null,
            source = key,
            title = key,
            uid = uid,
            media =
                LivePillMedia(
                    appIcon = null,
                    artwork = null,
                    backdrop = null,
                    colorScheme = null,
                    isPlaying = isPlaying,
                    previous = null,
                    playPause = null,
                    next = null,
                    extras = emptyList(),
                    controller = null,
                    outputName = null,
                    outputIcon = null,
                    openOutputSwitcher = {},
                ),
        )

    private fun activity(key: String, rank: Rank, uid: Int? = null) =
        LivePillActivity(key = key, rank = rank, icon = null, source = key, title = key, uid = uid)
}
