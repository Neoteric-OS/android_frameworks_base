/*
 * Copyright (C) 2026 Neoteric OS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.neoteric.livepill.domain

import android.content.Context
import android.content.pm.UserInfo
import android.graphics.drawable.Icon
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.MediaSessionManager
import android.os.UserHandle
import com.android.systemui.dagger.qualifiers.Application
import com.android.systemui.dagger.qualifiers.Background
import com.android.systemui.dagger.qualifiers.Main
import com.android.systemui.media.NotificationMediaManager
import com.android.systemui.media.controls.domain.pipeline.MediaDataManager
import com.android.systemui.media.controls.domain.pipeline.createActionsFromState
import com.android.systemui.media.controls.shared.model.MediaData
import com.android.systemui.media.remedia.data.repository.MediaPipelineRepository
import com.android.systemui.media.remedia.shared.flag.MediaControlsInComposeFlag
import com.android.systemui.settings.UserTracker
import com.android.systemui.utils.coroutines.flow.conflatedCallbackFlow
import com.android.systemui.volume.panel.component.mediaoutput.domain.interactor.MediaControllerInteractor
import com.android.systemui.volume.panel.component.mediaoutput.domain.model.MediaControllerChangeModel
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart

/** QS supplies the players and actions. The app's session determines their lifetime here. */
class LivePillMediaSessions
@Inject
constructor(
    @Application private val context: Context,
    @Main private val main: CoroutineDispatcher,
    @Background private val background: CoroutineDispatcher,
    private val mediaDataManager: MediaDataManager,
    private val pipeline: MediaPipelineRepository,
    private val sessionManager: MediaSessionManager,
    private val controllerInteractor: MediaControllerInteractor,
    private val userTracker: UserTracker,
) {
    val all: Flow<List<MediaData>> =
        flow {
                val selection = LiveMediaPlayers()
                val selected =
                    combine(players(), activeSessions()) { entries, controllers ->
                        val live = controllers.associateBy { it.sessionToken }
                        val ordered = selection.selectAll(entries, live.keys)
                        val entrySet = entries.toSet()
                        ordered.map { player ->
                            val detached =
                                player.takeUnless { it in entrySet }?.token?.let(live::get)
                            player to detached
                        }
                    }
                emitAll(
                    selected.distinctUntilChanged().flatMapLatest { players ->
                        when {
                            players.isEmpty() -> flowOf(emptyList())
                            players.none { it.second != null } -> flowOf(players.map { it.first })
                            else -> {
                                val flows =
                                    players.map { (player, controller) ->
                                        if (controller == null) flowOf(player)
                                        else followSession(player, controller)
                                    }
                                combine(flows) { it.filterNotNull() }
                            }
                        }
                    }
                )
            }
            .flowOn(background)

    private fun players(): Flow<Collection<MediaData>> {
        if (MediaControlsInComposeFlag.isEnabled) {
            return pipeline.currentUserEntries.map { it.values }
        }
        return conflatedCallbackFlow {
                val entries = mutableMapOf<String, MediaData>()
                val listener =
                    object : MediaDataManager.Listener {
                        override fun onMediaDataLoaded(
                            key: String,
                            oldKey: String?,
                            data: MediaData,
                            immediately: Boolean,
                        ) {
                            if (oldKey != null && oldKey != key) entries.remove(oldKey)
                            entries[key] = data
                            trySend(entries.values.toList())
                        }

                        override fun onMediaDataRemoved(key: String, userInitiated: Boolean) {
                            entries.remove(key)
                            trySend(entries.values.toList())
                        }
                    }
                mediaDataManager.addListener(listener)
                trySend(emptyList())
                awaitClose { mediaDataManager.removeListener(listener) }
            }
            .flowOn(main)
    }

    private fun activeSessions(): Flow<List<MediaController>> =
        conflatedCallbackFlow {
                val listener = MediaSessionManager.OnActiveSessionsChangedListener { trySend(Unit) }
                val users =
                    object : UserTracker.Callback {
                        override fun onUserChanged(newUser: Int, userContext: Context) {
                            trySend(Unit)
                        }

                        override fun onProfilesChanged(profiles: List<UserInfo>) {
                            trySend(Unit)
                        }
                    }
                userTracker.addCallback(users, background.asExecutor())
                sessionManager.addOnActiveSessionsChangedListener(
                    null,
                    UserHandle.ALL,
                    background.asExecutor(),
                    listener,
                )
                trySend(Unit)
                awaitClose {
                    sessionManager.removeOnActiveSessionsChangedListener(listener)
                    userTracker.removeCallback(users)
                }
            }
            .map {
                // Each callback contains only the changed user's sessions. Refresh the current
                // profiles.
                userTracker.userProfiles
                    .filter { it.isEnabled && !it.isQuietModeEnabled }
                    .flatMap { sessionManager.getActiveSessionsForUser(null, it.userHandle) }
            }
            .distinctUntilChanged { a, b -> a.map { it.sessionToken } == b.map { it.sessionToken } }

    /** After a QS dismissal the pipeline no longer updates the title or transport actions. */
    private fun followSession(data: MediaData, controller: MediaController): Flow<MediaData?> =
        controllerInteractor
            .stateChanges(controller)
            .filter {
                it is MediaControllerChangeModel.PlaybackStateChanged ||
                    it is MediaControllerChangeModel.MetadataChanged ||
                    it is MediaControllerChangeModel.SessionDestroyed
            }
            .onStart { emit(MediaControllerChangeModel.MetadataChanged(controller.metadata)) }
            .map { change ->
                if (change == MediaControllerChangeModel.SessionDestroyed) return@map null
                val description =
                    when (change) {
                        is MediaControllerChangeModel.MetadataChanged -> change.metadata
                        else -> controller.metadata
                    }?.description
                val playbackState =
                    when (change) {
                        is MediaControllerChangeModel.PlaybackStateChanged -> change.state
                        else -> controller.playbackState
                    }
                data.copy(
                    song = description?.title ?: data.song,
                    artist = description?.subtitle ?: data.artist,
                    artwork =
                        description?.iconBitmap?.let(Icon::createWithBitmap)
                            ?: description?.iconUri?.let(Icon::createWithContentUri)
                            ?: data.artwork,
                    isPlaying =
                        playbackState?.let { NotificationMediaManager.isPlayingState(it.state) },
                    semanticActions =
                        createActionsFromState(context, data.packageName, controller, data.userId)
                            ?: data.semanticActions,
                )
            }
}

/** A swipe in QS can remove a card without releasing the underlying session. */
class LiveMediaPlayers {
    private val known = mutableMapOf<MediaSession.Token, MediaData>()

    /**
     * All live sessions in display priority order: actively playing QS entries first, then other
     * live sessions, preserving [live]'s system priority within each group. Never carries a card
     * over to another session.
     */
    fun selectAll(entries: Collection<MediaData>, live: Set<MediaSession.Token>): List<MediaData> {
        known.keys.retainAll(live)
        for (entry in entries) {
            val token = entry.token ?: continue
            if (!entry.resumption && token in live) known[token] = entry
        }
        val activeEntries = entries.toSet()
        val (playing, other) =
            live.mapNotNull(known::get).partition { it.isPlaying == true && it in activeEntries }
        return playing + other
    }
}
