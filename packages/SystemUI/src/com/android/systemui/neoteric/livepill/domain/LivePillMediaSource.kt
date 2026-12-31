/*
 * Copyright (C) 2026 Neoteric OS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.neoteric.livepill.domain

import android.content.Context
import android.content.pm.PackageManager.NameNotFoundException
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.Icon as AndroidIcon
import android.media.session.MediaSession
import android.os.UserHandle
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import com.android.internal.jank.InteractionJankMonitor
import com.android.settingslib.widget.AdaptiveIcon
import com.android.systemui.animation.DialogCuj
import com.android.systemui.common.shared.model.Icon
import com.android.systemui.dagger.SysUISingleton
import com.android.systemui.dagger.qualifiers.Application
import com.android.systemui.dagger.qualifiers.Background
import com.android.systemui.media.controls.domain.pipeline.getNotificationActions
import com.android.systemui.media.controls.shared.model.MediaData
import com.android.systemui.media.controls.util.MediaControllerFactory
import com.android.systemui.media.dialog.MediaOutputDialogManager
import com.android.systemui.media.remedia.data.repository.MediaRepositoryImpl
import com.android.systemui.media.remedia.shared.model.MediaColorScheme
import com.android.systemui.neoteric.livepill.shared.LivePillActivity
import com.android.systemui.neoteric.livepill.shared.LivePillAppIcon
import com.android.systemui.neoteric.livepill.shared.LivePillMedia
import com.android.systemui.plugins.ActivityStarter
import javax.inject.Inject
import kotlin.math.abs
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn

/** Presents the current media session, reusing the pipeline behind the shade's media controls. */
@SysUISingleton
class LivePillMediaSource
@Inject
constructor(
    @Application private val context: Context,
    @Background private val bgDispatcher: CoroutineDispatcher,
    private val sessions: LivePillMediaSessions,
    private val mediaRepository: MediaRepositoryImpl,
    private val mediaControllerFactory: MediaControllerFactory,
    private val mediaOutputDialogManager: MediaOutputDialogManager,
    private val activityStarter: ActivityStarter,
) {
    private class Artwork(
        val icon: AndroidIcon,
        val bitmap: Bitmap?,
        val cover: ImageBitmap? = null,
        val backdrop: ImageBitmap? = null,
    )

    /** Convert all live sessions into the artwork and controls used by LivePill. */
    val activities: Flow<List<LivePillActivity>> =
        flow {
                // Per-session caches: play state changes far more often than covers or icons do.
                val artworkCache = mutableMapOf<String, Artwork>()
                val schemeCache = mutableMapOf<String, MediaColorScheme?>()
                val appIconCache = mutableMapOf<Pair<String, Int>, LivePillAppIcon?>()
                val keyByToken = mutableMapOf<MediaSession.Token, String>()
                var nextKeySuffix = 1
                sessions.all.collect { list ->
                    val liveTokens = list.mapNotNullTo(mutableSetOf()) { it.token }
                    keyByToken.keys.retainAll(liveTokens)

                    val keys = ArrayList<String>(list.size)
                    val usedKeys = mutableSetOf<String>()
                    for (data in list) {
                        val token = data.token
                        val existing = token?.let(keyByToken::get)
                        val key =
                            if (existing != null && usedKeys.add(existing)) {
                                existing
                            } else {
                                val base = "media:${data.packageName}:${data.userId}"
                                val candidate =
                                    if (usedKeys.add(base)) {
                                        base
                                    } else {
                                        var unique = "$base#${nextKeySuffix++}"
                                        while (!usedKeys.add(unique)) {
                                            unique = "$base#${nextKeySuffix++}"
                                        }
                                        unique
                                    }
                                if (token != null) keyByToken[token] = candidate
                                candidate
                            }
                        keys.add(key)
                    }

                    artworkCache.keys.retainAll(usedKeys)
                    schemeCache.keys.retainAll(usedKeys)
                    val activeApps = list.mapTo(mutableSetOf()) { it.packageName to it.userId }
                    appIconCache.keys.retainAll(activeApps)

                    val mapped =
                        list.mapIndexed { index, data ->
                            val key = keys[index]
                            val previous = artworkCache[key]
                            val previousCover = previous?.cover
                            val icon = data.artwork
                            val artwork =
                                if (icon == null) {
                                    artworkCache.remove(key)
                                    null
                                } else if (previous?.icon?.sameAs(icon) == true) {
                                    previous
                                } else {
                                    val loaded = loadArtwork(icon, data.userId)
                                    // Many players post the same cover anew whenever anything
                                    // changes.
                                    val resolved =
                                        if (
                                            previous?.bitmap != null &&
                                                previous.bitmap.sameAs(loaded.bitmap)
                                        ) {
                                            Artwork(
                                                icon,
                                                previous.bitmap,
                                                previous.cover,
                                                previous.backdrop,
                                            )
                                        } else {
                                            loaded
                                        }
                                    artworkCache[key] = resolved
                                    resolved
                                }
                            val appKey = data.packageName to data.userId
                            val appIcon =
                                if (appKey in appIconCache) {
                                    appIconCache[appKey]
                                } else {
                                    loadAppIcon(data).also { appIconCache[appKey] = it }
                                }
                            val scheme =
                                if (key in schemeCache && previousCover === artwork?.cover) {
                                    schemeCache[key]
                                } else {
                                    // QS derives its buttons from the original art, falling back
                                    // to the launcher icon. A cropped thumbnail can give a
                                    // different palette.
                                    mediaRepository
                                        .getScheme(icon, data.packageName, data.userId)
                                        .also { schemeCache[key] = it }
                                }
                            data.toActivity(key, artwork, appIcon, scheme)
                        }
                    emit(mapped)
                }
            }
            .distinctUntilChanged()
            .flowOn(bgDispatcher)

    private fun MediaData.toActivity(
        key: String,
        artwork: Artwork?,
        launcherIcon: LivePillAppIcon?,
        scheme: MediaColorScheme?,
    ): LivePillActivity {
        val buttons = semanticActions
        val notificationActions by
            lazy(LazyThreadSafetyMode.NONE) { getNotificationActions(actions, activityStarter) }
        // Apps without a playback state only offer notification actions, in the order
        // previous, play/pause, next by convention.
        val compact =
            if (buttons == null) {
                actionsToShowInCompact.mapNotNull { notificationActions.getOrNull(it) }
            } else {
                emptyList()
            }
        val hasTransport = compact.size == 3
        return LivePillActivity(
            // A player is its session, not the id QS happens to file it under. QS rebuilds its own
            // card whenever the shade adds one, and that must not read as a new activity here.
            key = key,
            rank = LivePillActivity.Rank.Media,
            uid = token?.uid ?: appUid.takeIf { it >= 0 },
            icon =
                appIcon
                    ?.let { runCatching { it.loadDrawableAsUser(context, userId) }.getOrNull() }
                    ?.let { Icon.Loaded(it, contentDescription = null) },
            source = app.orEmpty(),
            title = song?.toString().orEmpty().ifBlank { app.orEmpty() },
            text = artist?.toString()?.takeIf { it.isNotBlank() },
            media =
                LivePillMedia(
                    appIcon = launcherIcon,
                    artwork = artwork?.cover,
                    backdrop = artwork?.backdrop,
                    colorScheme = scheme,
                    isPlaying = isPlaying == true,
                    previous =
                        buttons?.prevOrCustom ?: compact.firstOrNull().takeIf { hasTransport },
                    playPause =
                        buttons?.playOrPause
                            ?: if (hasTransport) compact[1] else compact.firstOrNull(),
                    next = buttons?.nextOrCustom ?: compact.lastOrNull().takeIf { hasTransport },
                    extras = listOfNotNull(buttons?.custom0, buttons?.custom1),
                    controller = token?.let(mediaControllerFactory::create),
                    outputName =
                        device?.name?.toString()?.takeUnless {
                            it.isBlank() || suggestionData?.suggestedMediaDeviceData != null
                        },
                    outputIcon = device?.icon?.toSymbol(),
                    openOutputSwitcher = { expandable ->
                        mediaOutputDialogManager.createAndShowWithController(
                            packageName,
                            aboveStatusBar = true,
                            controller =
                                expandable.dialogTransitionController(
                                    DialogCuj(
                                        InteractionJankMonitor.CUJ_SHADE_DIALOG_OPEN,
                                        MediaOutputDialogManager.INTERACTION_JANK_TAG,
                                    )
                                ),
                            userHandle =
                                if (appUid >= 0) UserHandle.getUserHandleForUid(appUid)
                                else UserHandle.of(userId),
                            token = token,
                        )
                    },
                ),
            open =
                clickIntent?.let { intent ->
                    { activityStarter.postStartActivityDismissingKeyguard(intent) }
                },
        )
    }

    /** A copy, as the shade draws the same icon in its own size. */
    private fun Drawable.toSymbol(): Drawable {
        // Some devices come on a colored disc.
        val symbol = (this as? AdaptiveIcon)?.getDrawable(1) ?: this
        return symbol.constantState?.newDrawable(context.resources) ?: symbol
    }

    private fun loadAppIcon(data: MediaData): LivePillAppIcon? {
        val packageManager = context.packageManager
        val size =
            (APP_ICON_SIZE_DP * context.resources.displayMetrics.density).toInt().coerceAtLeast(1)
        val icon =
            try {
                packageManager
                    .getApplicationInfoAsUser(data.packageName, /* flags= */ 0, data.userId)
                    .loadIcon(packageManager)
            } catch (e: NameNotFoundException) {
                return null
            }
        val symbol = (icon as? AdaptiveIconDrawable)?.let { it.monochrome ?: it.foreground }
        if (symbol == null) {
            return LivePillAppIcon(icon.toBitmap(size, size).asImageBitmap(), isSymbol = false)
        }
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        // Layers extend beyond what an icon shows of them, by a quarter of its size on each side.
        val overhang = (size * AdaptiveIconDrawable.getExtraInsetFraction()).toInt()
        symbol.setBounds(-overhang, -overhang, size + overhang, size + overhang)
        symbol.draw(Canvas(bitmap))
        if (icon.monochrome == null) bitmap.keepOnlyShading()
        return LivePillAppIcon(bitmap.trimmed().asImageBitmap(), isSymbol = true)
    }

    /** Without the empty space around the picture, which differs from symbol to symbol. */
    private fun Bitmap.trimmed(): Bitmap {
        val pixels = IntArray(width * height)
        getPixels(pixels, 0, width, 0, 0, width, height)
        var left = width
        var top = height
        var right = -1
        var bottom = -1
        for (i in pixels.indices) {
            if (Color.alpha(pixels[i]) < 32) continue
            val x = i % width
            val y = i / width
            left = minOf(left, x)
            right = maxOf(right, x)
            top = minOf(top, y)
            bottom = maxOf(bottom, y)
        }
        if (right < left) return this
        return Bitmap.createBitmap(this, left, top, right - left + 1, bottom - top + 1)
    }

    /**
     * Turns differences in brightness into differences in opacity, so that a colorful picture is
     * still recognizable in a single color. Its predominant tone becomes the most opaque.
     */
    private fun Bitmap.keepOnlyShading() {
        val pixels = IntArray(width * height)
        getPixels(pixels, 0, width, 0, 0, width, height)
        val visible = pixels.filter { Color.alpha(it) > 127 }.map { Color.luminance(it) }
        if (visible.isEmpty()) return
        val darkest = visible.min()
        val range = visible.max() - darkest
        // Already a single tone.
        if (range < 0.1f) return
        val isMostlyLight = visible.average() - darkest > range / 2f
        for (i in pixels.indices) {
            val brightness = ((Color.luminance(pixels[i]) - darkest) / range).coerceIn(0f, 1f)
            val prominence = if (isMostlyLight) brightness else 1f - brightness
            val alpha = Color.alpha(pixels[i]) * (0.25f + 0.75f * prominence)
            pixels[i] = Color.argb(alpha.toInt(), 0, 0, 0)
        }
        setPixels(pixels, 0, width, 0, 0, width, height)
    }

    private fun loadArtwork(icon: AndroidIcon, userId: Int): Artwork {
        val density = context.resources.displayMetrics.density
        val size = (ARTWORK_SIZE_DP * density).toInt().coerceAtLeast(1)
        val source =
            runCatching { icon.loadDrawableAsUser(context, userId) }
                .getOrNull()
                ?.takeIf { it.intrinsicWidth > 0 && it.intrinsicHeight > 0 }
                ?: return Artwork(icon, bitmap = null)
        // Center-crop directly into the target bitmap so extreme aspect ratios never OOM.
        val pictureHeight =
            (source.intrinsicHeight * (1f - 2f * source.letterboxFraction())).coerceAtLeast(1f)
        fun crop(width: Int, height: Int): Bitmap {
            val targetWidth = width.coerceAtLeast(1)
            val targetHeight = height.coerceAtLeast(1)
            val scale =
                maxOf(targetWidth / source.intrinsicWidth.toFloat(), targetHeight / pictureHeight)
            val fullWidth =
                (source.intrinsicWidth * scale)
                    .coerceAtMost(Int.MAX_VALUE / 2f)
                    .toInt()
                    .coerceAtLeast(targetWidth)
            val fullHeight =
                (source.intrinsicHeight * scale)
                    .coerceAtMost(Int.MAX_VALUE / 2f)
                    .toInt()
                    .coerceAtLeast(targetHeight)
            val left = (targetWidth - fullWidth) / 2
            val top = (targetHeight - fullHeight) / 2
            val bitmap = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888)
            source.setBounds(left, top, left + fullWidth, top + fullHeight)
            source.draw(Canvas(bitmap))
            return bitmap
        }
        val cover = crop(size, size)
        val backdrop =
            crop((BACKDROP_WIDTH_DP * density).toInt(), (BACKDROP_HEIGHT_DP * density).toInt())
                .asImageBitmap()
        return Artwork(icon, cover, cover.asImageBitmap(), backdrop)
    }

    /**
     * Height of each of the black bars above and below the picture, relative to the whole.
     *
     * Players that use video thumbnails as covers often pass them on with the bars baked in.
     */
    private fun Drawable.letterboxFraction(): Float {
        val width = LETTERBOX_PROBE_WIDTH
        val height = width * intrinsicHeight / intrinsicWidth
        if (height !in 8..width * 2) return 0f
        val probe = toBitmap(width, height, Bitmap.Config.ARGB_8888)
        try {
            val row = IntArray(width)
            fun isBlack(y: Int): Boolean {
                probe.getPixels(row, 0, width, 0, y, width, 1)
                return row.all { maxOf(Color.red(it), Color.green(it), Color.blue(it)) < 12 }
            }
            val limit = height * 3 / 10
            val above = (0 until limit).takeWhile { isBlack(it) }.size
            val below = (0 until limit).takeWhile { isBlack(height - 1 - it) }.size
            // A cover that is merely dark at one end, or nearly everywhere, has no bars.
            if (minOf(above, below) < 2 || abs(above - below) > 1 || maxOf(above, below) == limit) {
                return 0f
            }
            // The row next to the picture blends into it.
            return (maxOf(above, below) + 1f) / height
        } finally {
            probe.recycle()
        }
    }

    private companion object {
        const val LETTERBOX_PROBE_WIDTH = 64
        /** Larger than shown, as trimming it leaves less. */
        const val APP_ICON_SIZE_DP = 48
        const val ARTWORK_SIZE_DP = 38
        /** Roughly the shape of the open panel; it sits under a scrim, so detail is wasted. */
        const val BACKDROP_WIDTH_DP = 320
        const val BACKDROP_HEIGHT_DP = 180
    }
}
