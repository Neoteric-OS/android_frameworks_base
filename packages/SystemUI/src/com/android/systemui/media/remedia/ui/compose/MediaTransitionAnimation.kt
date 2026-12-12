/*
 * Copyright (C) 2026 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.android.systemui.media.remedia.ui.compose

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import com.android.compose.animation.scene.MutableSceneTransitionLayoutState
import com.android.compose.animation.scene.SceneKey
import com.android.compose.animation.scene.content.state.TransitionState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged

internal suspend fun synchronizeMediaState(
    state: MutableSceneTransitionLayoutState,
    expansion: () -> Float,
    from: SceneKey = Media.Scenes.Compressed,
    to: SceneKey = Media.Scenes.Default,
) {
    coroutineScope {
        val animationScope = this

        var currentTransition: ExpansionTransition? = null

        // Let layout read continuous progress directly. The collector only manages the
        // lifetime of a transition as expansion enters or leaves an endpoint.
        fun endpoint(): SceneKey? =
            when (expansion()) {
                0f -> from
                1f -> to
                else -> null
            }

        snapshotFlow { endpoint() }
            .distinctUntilChanged()
            .collectLatest { scene ->
            val transition = currentTransition
            if (scene == null) {
                if (transition == null) {
                    val next = ExpansionTransition(expansion, from, to)
                    currentTransition = next
                    state.startTransitionImmediately(animationScope, next)
                }
            } else if (transition != null) {
                // Progress already shows the endpoint. Let QS settle before disposing the
                // outgoing card scene. A reversal keeps the same transition alive.
                withFrameNanos {}
                if (endpoint() == scene) {
                    transition.finishAt(scene)
                    currentTransition = null
                }
            } else if (!state.transitionState.isIdle(scene)) {
                state.snapTo(scene)
            }
        }
    }
}

private class ExpansionTransition(
    private val expansion: () -> Float,
    from: SceneKey,
    to: SceneKey,
) : TransitionState.Transition.ChangeScene(fromScene = from, toScene = to) {
    override var currentScene: SceneKey by mutableStateOf(from)
        private set

    override val progress: Float
        get() =
            if (finishCompletable.isCompleted) {
                if (currentScene == toScene) 1f else 0f
            } else {
                expansion()
            }

    override val progressVelocity: Float
        get() = 0f

    override val isInitiatedByUserInput: Boolean
        get() = true

    override val isUserInputOngoing: Boolean
        get() = true

    private val finishCompletable = CompletableDeferred<Unit>()

    override suspend fun run() {
        finishCompletable.await()
    }

    fun finishAt(scene: SceneKey) {
        currentScene = scene
        finishCompletable.complete(Unit)
    }

    override fun freezeAndAnimateToCurrentState() {
        finishCompletable.complete(Unit)
    }
}
