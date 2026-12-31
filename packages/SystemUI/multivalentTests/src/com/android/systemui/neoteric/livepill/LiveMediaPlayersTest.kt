/*
 * Copyright (C) 2026 Neoteric OS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.neoteric.livepill

import android.media.session.MediaSession
import com.android.systemui.media.controls.shared.model.MediaData
import com.android.systemui.neoteric.livepill.domain.LiveMediaPlayers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveMediaPlayersTest {
    private val players = LiveMediaPlayers()
    private val token = MediaSession.Token(1, null)
    private val live = setOf(token)
    private val paused = MediaData(token = token, active = false, isPlaying = false)

    @Test
    fun pausedSessionDoesNotRequirePreviouslyObservedPlayback() {
        assertEquals(listOf(paused), players.selectAll(listOf(paused), live))
    }

    @Test
    fun dismissalKeepsControlsOnlyUntilTheSessionEnds() {
        players.selectAll(listOf(paused), live)
        assertEquals(listOf(paused), players.selectAll(emptyList(), live))
        assertTrue(players.selectAll(emptyList(), emptySet()).isEmpty())
        assertTrue(players.selectAll(emptyList(), live).isEmpty())
    }

    @Test
    fun pinnedResumeCardCannotCreateOrKeepPlayer() {
        val saved = paused.copy(resumption = true)
        assertTrue(players.selectAll(listOf(saved), live).isEmpty())
        players.selectAll(listOf(paused), live)
        assertTrue(players.selectAll(listOf(saved), emptySet()).isEmpty())
    }

    @Test
    fun playingSessionTakesPriorityAndKeepsOtherLiveSessionsSwitchable() {
        val second = MediaSession.Token(2, null)
        val playing = MediaData(token = second, isPlaying = true)
        assertEquals(
            listOf(playing, paused),
            players.selectAll(listOf(paused, playing), setOf(token, second)),
        )
        val updated = playing.copy(isPlaying = false)
        assertEquals(
            listOf(paused, updated),
            players.selectAll(listOf(paused, updated), setOf(token, second)),
        )
    }

    @Test
    fun multipleSessionsKeepDetachedSessionAlongsideActivePlayer() {
        val second = MediaSession.Token(2, null)
        val playing = MediaData(token = second, isPlaying = true)
        players.selectAll(listOf(paused, playing), setOf(token, second))
        // Dismissing the paused card in QS keeps it accessible while its session stays live.
        assertEquals(
            listOf(playing, paused),
            players.selectAll(listOf(playing), setOf(token, second)),
        )
    }
}
