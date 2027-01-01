package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import com.example.media.BrowserMediaUiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Holds morph bounds, active transition state, and arrival effects outside
 * TrueSeekrBrowserScreen to keep the root composable compact and well below
 * JVM method size limits.
 */
@Stable
class MediaMorphController(
    initialState: FloatingMediaState,
    val effects: MediaMorphEffects = MediaMorphEffects(),
) {
    var bounds by mutableStateOf(MediaMorphBounds())
        private set
    var morphState by mutableStateOf<MediaMorphState?>(null)
        private set
    var lastObservedMediaState by mutableStateOf(initialState)
        private set
    private var pendingViewCloseSnapshot: Bitmap? = null
    private var pendingViewCloseOwnsSnapshot: Boolean = false
    var isCapturingViewClose by mutableStateOf(false)
        private set

    val isMorphingView: Boolean
        get() = morphState != null &&
            !morphState!!.isDragging &&
            (morphState!!.from == FloatingMediaState.VIEW_TAB ||
                morphState!!.to == FloatingMediaState.VIEW_TAB)

    val isDeckHiddenForMorph: Boolean
        get() = morphState != null &&
            (morphState!!.from == FloatingMediaState.DECK ||
                morphState!!.to == FloatingMediaState.DECK)

    val isCapsuleHiddenForMorph: Boolean
        get() = morphState != null &&
            (morphState!!.from == FloatingMediaState.CAPSULE ||
                morphState!!.to == FloatingMediaState.CAPSULE)

    val isCircleHiddenForMorph: Boolean
        get() = morphState != null &&
            (morphState!!.from == FloatingMediaState.CIRCLE ||
                morphState!!.to == FloatingMediaState.CIRCLE)

    val overlayMorphState: MediaMorphState?
        get() = morphState?.takeUnless {
            it.isDragging && it.from == FloatingMediaState.VIEW_TAB
        }

    fun updateMediaButtonBounds(rect: Rect) {
        if (rect != Rect.Zero && rect.width > 1f && rect.height > 1f) {
            bounds = bounds.copy(mediaButtonBounds = rect)
        }
    }

    fun updateBarBounds(rect: Rect) {
        if (rect.width > 1f && rect.height > 1f) {
            bounds = bounds.copy(barBoundsInWindow = rect)
        }
    }

    fun updateDeckBounds(rect: Rect) {
        if (rect.width > 1f && rect.height > 1f) {
            bounds = bounds.copy(deckBounds = rect)
        }
    }

    fun updateDeckArtworkBounds(rect: Rect) {
        if (rect.width > 1f && rect.height > 1f) {
            bounds = bounds.copy(deckArtworkBounds = rect)
        }
    }

    fun updateCapsuleBounds(rect: Rect) {
        if (rect.width > 1f && rect.height > 1f) {
            bounds = bounds.copy(capsuleBounds = rect)
        }
    }

    fun updateCapsuleArtworkBounds(rect: Rect) {
        if (rect.width > 1f && rect.height > 1f) {
            bounds = bounds.copy(capsuleArtworkBounds = rect)
        }
    }

    fun updateCircleBounds(rect: Rect) {
        if (rect.width > 1f && rect.height > 1f) {
            bounds = bounds.copy(circleBounds = rect)
        }
    }

    fun updatePopupFrameBounds(rect: Rect) {
        if (rect.width > 1f && rect.height > 1f) {
            bounds = bounds.copy(popupFrameBounds = rect)
        }
    }

    fun onDragProgress(
        from: FloatingMediaState,
        to: FloatingMediaState,
        progress: Float,
        reducedMotion: Boolean,
        isFullscreen: Boolean,
        isImeOpen: Boolean,
        fallbackSnapshot: Bitmap?,
    ) {
        if (reducedMotion || isFullscreen || isImeOpen) return
        val cur = morphState
        if (cur != null && cur.isDragging && cur.from == from && cur.to == to) {
            morphState = cur.copy(dragProgress = progress)
        } else {
            morphState = MediaMorphState(
                from = from,
                to = to,
                isDragging = true,
                dragProgress = progress,
                snapshot = fallbackSnapshot,
                ownsSnapshot = false,
            )
        }
    }

    fun onDragCancel() {
        val cur = morphState
        if (cur != null && cur.isDragging) {
            if (cur.ownsSnapshot && cur.snapshot != null && !cur.snapshot.isRecycled) {
                cur.snapshot.recycle()
            }
            morphState = null
        }
    }

    fun onDisplayStateChanged(
        next: FloatingMediaState,
        isFullscreen: Boolean,
        isImeOpen: Boolean,
        fallbackSnapshot: Bitmap?,
    ) {
        val prev = lastObservedMediaState
        if (isFullscreen || isImeOpen || prev == FloatingMediaState.NONE || next == FloatingMediaState.NONE) {
            val cur = morphState
            if (cur != null && cur.ownsSnapshot && cur.snapshot != null && !cur.snapshot.isRecycled) {
                cur.snapshot.recycle()
            }
            morphState = null
            if (pendingViewCloseOwnsSnapshot && pendingViewCloseSnapshot != null && !pendingViewCloseSnapshot!!.isRecycled) {
                pendingViewCloseSnapshot!!.recycle()
            }
            pendingViewCloseSnapshot = null
            pendingViewCloseOwnsSnapshot = false
            lastObservedMediaState = next
            return
        }
        if (next != prev) {
            lastObservedMediaState = next
            if (isMorphableMediaTransition(prev, next)) {
                val cur = morphState
                val startProgress = if (cur != null && cur.isDragging && cur.from == prev && cur.to == next) {
                    cur.dragProgress.coerceIn(0f, 1f)
                } else {
                    0f
                }
                val isViewToDeck = prev == FloatingMediaState.VIEW_TAB && next == FloatingMediaState.DECK
                val snap: Bitmap?
                val ownsSnap: Boolean
                if (isViewToDeck && pendingViewCloseSnapshot != null) {
                    snap = pendingViewCloseSnapshot
                    ownsSnap = pendingViewCloseOwnsSnapshot
                    pendingViewCloseSnapshot = null
                    pendingViewCloseOwnsSnapshot = false
                } else {
                    snap = fallbackSnapshot
                    ownsSnap = false
                }
                if (cur != null && cur.ownsSnapshot && cur.snapshot != null && cur.snapshot !== snap && !cur.snapshot.isRecycled) {
                    cur.snapshot.recycle()
                }
                morphState = MediaMorphState(
                    from = prev,
                    to = next,
                    isDragging = false,
                    dragProgress = startProgress,
                    startProgress = startProgress,
                    snapshot = snap,
                    ownsSnapshot = ownsSnap,
                )
            }
        }
    }

    fun captureAndReturnFromMediaTab(
        scope: CoroutineScope,
        tabId: Long?,
        reducedMotion: Boolean,
        fallbackSnapshot: Bitmap?,
        captureTabSnapshot: (Long, (Bitmap?) -> Unit) -> Unit,
        onCommit: () -> Unit,
    ) {
        if (reducedMotion || tabId == null || isCapturingViewClose) {
            onCommit()
            return
        }
        isCapturingViewClose = true
        scope.launch {
            val captured: Bitmap? = withTimeoutOrNull(120L) {
                suspendCancellableCoroutine { cont ->
                    captureTabSnapshot(tabId) { bmp ->
                        if (cont.isActive) {
                            cont.resume(bmp) {}
                        } else if (bmp != null && !bmp.isRecycled) {
                            bmp.recycle()
                        }
                    }
                }
            }
            val chosen = captured ?: fallbackSnapshot
            val owns = captured != null && captured !== fallbackSnapshot
            val stalePending = pendingViewCloseSnapshot
            if (pendingViewCloseOwnsSnapshot && stalePending != null && stalePending !== chosen && !stalePending.isRecycled) {
                stalePending.recycle()
            }
            pendingViewCloseSnapshot = chosen
            pendingViewCloseOwnsSnapshot = owns
            onCommit()
            isCapturingViewClose = false
        }
    }

    fun onMorphFinished(
        finished: MediaMorphState,
        onHiddenArrivalHaptic: () -> Unit,
    ) {
        if (morphState?.transitionId == finished.transitionId) {
            morphState = null
        }
        when {
            finished.from == FloatingMediaState.DECK && finished.to == FloatingMediaState.CAPSULE -> {
                effects.capsuleSquashKey++
                effects.navbarDipKey++
            }
            finished.from == FloatingMediaState.CAPSULE && finished.to == FloatingMediaState.CIRCLE -> {
                effects.circleJellyKey++
            }
            finished.from == FloatingMediaState.CIRCLE && finished.to == FloatingMediaState.HIDDEN -> {
                effects.hiddenArrivalKey++
                onHiddenArrivalHaptic()
            }
        }
        if (finished.ownsSnapshot && finished.snapshot != null && !finished.snapshot.isRecycled) {
            finished.snapshot.recycle()
        }
    }
}

@Composable
fun rememberMediaMorphController(
    displayState: FloatingMediaState,
    mediaButtonBounds: Rect,
    isFullscreenVideo: Boolean,
    isImeOpen: Boolean,
    reducedMotion: Boolean,
    fallbackArtwork: Bitmap?,
): MediaMorphController {
    val controller = remember { MediaMorphController(initialState = displayState) }
    LaunchedEffect(mediaButtonBounds) {
        controller.updateMediaButtonBounds(mediaButtonBounds)
    }
    LaunchedEffect(displayState, isFullscreenVideo, isImeOpen, reducedMotion) {
        controller.onDisplayStateChanged(
            next = displayState,
            isFullscreen = isFullscreenVideo,
            isImeOpen = isImeOpen,
            fallbackSnapshot = fallbackArtwork,
        )
    }
    return controller
}

@Composable
fun MediaMorphOverlayHost(
    controller: MediaMorphController,
    mediaState: BrowserMediaUiState,
    fallbackArtwork: Bitmap?,
    hapticsEnabled: Boolean,
) {
    val haptics = LocalHapticFeedback.current
    MediaMorphGhostOverlay(
        morphState = controller.overlayMorphState,
        bounds = controller.bounds,
        mediaState = mediaState,
        fallbackArtwork = fallbackArtwork,
        effects = controller.effects,
        onMorphFinished = { finished ->
            controller.onMorphFinished(finished) {
                if (hapticsEnabled) {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
            }
        },
    )
}
