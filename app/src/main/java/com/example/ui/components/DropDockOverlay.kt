package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.example.R
import com.example.browser.IncognitoGhostIcon
import com.example.browser.MediaTabManager
import com.example.browser.UrlUtils
import com.example.data.db.TabEntity
import com.example.ui.design.LocalReducedMotion
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

const val DROP_DOCK_PAD_HEIGHT_DP = 150
const val DROP_DOCK_HIT_ABOVE_DP = 36f
const val DROP_DOCK_CARD_WIDTH_DP = 150
const val DROP_DOCK_CARD_THUMB_HEIGHT_DP = 76
const val DROP_DOCK_SUCK_MS = 340
const val DROP_DOCK_CLOSE_FALL_MS = 700

const val DROP_GATE_DIAMETER_DP = 92
const val DROP_GATE_HIT_RADIUS_DP = 72f
const val DROP_GATE_LEAN_RADIUS_DP = 140f
const val DROP_GATE_OFFSET_FROM_STRIP_DP = 40
const val DROP_CANCEL_ZONE_HEIGHT_DP = 54
const val DROP_MAX_DISSOLVE_PARTICLES = 200
private const val DROP_MAX_SHED_PARTICLES = 18

val IncognitoAmberAccent = Color(0xFF8AA1BC)

enum class DropDockSource {
    TAB_STRIP,
    TABS_PANEL,
}

enum class DropDockZone {
    NONE,
    STRIP_CANCEL,
    MODE_PAD,
    MEDIA_PAD,
    MEDIA_PAD_INVALID,
    CLOSE,
}

data class DropDockBounds(
    val modePadBounds: Rect = Rect.Zero,
    val mediaPadBounds: Rect = Rect.Zero,
    val stripBounds: Rect = Rect.Zero,
    val leftDeleteBarBounds: Rect = Rect.Zero,
    val rightDeleteBarBounds: Rect = Rect.Zero,
    val hitAboveExtensionPx: Float = 0f,
    val isMediaAllowed: Boolean = true,
    /**
     * When > 0, hit-testing uses circular gate detection centered at each gate's bounds center
     * with this radius (Drop Gates v2: 72dp). When 0, falls back to rectangular pad + extension.
     */
    val gateHitRadiusPx: Float = 0f,
) {
    fun expandedModePadBounds(): Rect = if (modePadBounds != Rect.Zero && modePadBounds.width > 0f) {
        Rect(
            left = modePadBounds.left,
            top = (modePadBounds.top - hitAboveExtensionPx).coerceAtLeast(0f),
            right = modePadBounds.right,
            bottom = modePadBounds.bottom,
        )
    } else {
        Rect.Zero
    }

    fun expandedMediaPadBounds(): Rect = if (mediaPadBounds != Rect.Zero && mediaPadBounds.width > 0f) {
        Rect(
            left = mediaPadBounds.left,
            top = (mediaPadBounds.top - hitAboveExtensionPx).coerceAtLeast(0f),
            right = mediaPadBounds.right,
            bottom = mediaPadBounds.bottom,
        )
    } else {
        Rect.Zero
    }
}

/**
 * Pure window-coordinate hit-testing for Drop Gates v2 (and legacy rectangular pad fallback).
 * Priority:
 * 1. Back inside tab strip -> STRIP_CANCEL
 * 2. Mode gate (72dp radius from center, or legacy rect) -> MODE_PAD
 * 3. Media gate (72dp radius from center, or legacy rect) -> MEDIA_PAD or MEDIA_PAD_INVALID
 * 4. Anywhere else -> CLOSE (when [allowCloseZone] is true) or NONE
 */
fun resolveDropDockZone(
    pointer: Offset,
    bounds: DropDockBounds,
    isMovableWeb: Boolean,
    allowCloseZone: Boolean = true,
): DropDockZone {
    if (bounds.stripBounds != Rect.Zero && bounds.stripBounds.contains(pointer)) {
        return DropDockZone.STRIP_CANCEL
    }

    val useCircularGates = bounds.gateHitRadiusPx > 0f
    if (useCircularGates) {
        val modeHit = bounds.modePadBounds != Rect.Zero &&
            distanceBetween(pointer, bounds.modePadBounds.center) <= bounds.gateHitRadiusPx
        val mediaHit = bounds.mediaPadBounds != Rect.Zero &&
            distanceBetween(pointer, bounds.mediaPadBounds.center) <= bounds.gateHitRadiusPx
        if (modeHit && mediaHit) {
            val dMode = distanceBetween(pointer, bounds.modePadBounds.center)
            val dMedia = distanceBetween(pointer, bounds.mediaPadBounds.center)
            return if (dMode <= dMedia) {
                DropDockZone.MODE_PAD
            } else if (bounds.isMediaAllowed && isMovableWeb) {
                DropDockZone.MEDIA_PAD
            } else {
                DropDockZone.MEDIA_PAD_INVALID
            }
        }
        if (modeHit) return DropDockZone.MODE_PAD
        if (mediaHit) {
            return if (bounds.isMediaAllowed && isMovableWeb) {
                DropDockZone.MEDIA_PAD
            } else {
                DropDockZone.MEDIA_PAD_INVALID
            }
        }
    } else {
        val modeRect = bounds.expandedModePadBounds()
        if (modeRect != Rect.Zero && modeRect.contains(pointer)) {
            return DropDockZone.MODE_PAD
        }
        val mediaRect = bounds.expandedMediaPadBounds()
        if (mediaRect != Rect.Zero && mediaRect.contains(pointer)) {
            return if (bounds.isMediaAllowed && isMovableWeb) {
                DropDockZone.MEDIA_PAD
            } else {
                DropDockZone.MEDIA_PAD_INVALID
            }
        }
    }

    if (allowCloseZone) {
        val inLeftBar = bounds.leftDeleteBarBounds != Rect.Zero &&
            bounds.leftDeleteBarBounds.contains(pointer)
        val inRightBar = bounds.rightDeleteBarBounds != Rect.Zero &&
            bounds.rightDeleteBarBounds.contains(pointer)
        if (inLeftBar || inRightBar) {
            return DropDockZone.CLOSE
        }
    }

    return DropDockZone.NONE
}

internal fun distanceBetween(a: Offset, b: Offset): Float =
    hypot((a.x - b.x).toDouble(), (a.y - b.y).toDouble()).toFloat()

data class DropDockDragState(
    val tab: TabEntity,
    val pointerInWindow: Offset,
    val lastDeltaX: Float = 0f,
    val snapshot: Bitmap? = null,
    val source: DropDockSource = DropDockSource.TAB_STRIP,
    val isMediaAllowed: Boolean = true,
    val allowCloseZone: Boolean = true,
) {
    val isMovableWeb: Boolean get() = MediaTabManager.isMovableWebUrl(tab.url)
}

sealed interface DropDockFlightState {
    val flightId: Long

    data class SuckIntoModePad(
        val tab: TabEntity,
        val snapshot: Bitmap?,
        val startCenter: Offset,
        val targetCenter: Offset,
        val toIncognito: Boolean,
        override val flightId: Long = System.nanoTime(),
    ) : DropDockFlightState

    data class SuckIntoMediaPad(
        val tab: TabEntity,
        val snapshot: Bitmap?,
        val startCenter: Offset,
        val targetCenter: Offset,
        override val flightId: Long = System.nanoTime(),
    ) : DropDockFlightState

    data class CloseFallFade(
        val tab: TabEntity,
        val snapshot: Bitmap?,
        val startCenter: Offset,
        override val flightId: Long = System.nanoTime(),
    ) : DropDockFlightState

    data class ReturnToStrip(
        val snapshot: Bitmap?,
        val title: String,
        val startRect: Rect,
        val targetCenter: Offset,
        override val flightId: Long = System.nanoTime(),
    ) : DropDockFlightState
}

private data class DissolveParticle(
    val x0: Float,
    val y0: Float,
    val vx: Float,
    val vy: Float,
    val radius: Float,
    val delay: Float,
    val colorMix: Float,
)

private data class ShedParticle(
    val startX: Float,
    val startY: Float,
    val vx: Float,
    val vy: Float,
    val radius: Float,
    val spawnTimeSec: Float,
)

/**
 * Drop Gates v2 full-screen overlay (zIndex 95f: strictly above navbar/media overlays/tabs panel,
 * strictly below dialogs and Eye Dive mode transition at zIndex 120f).
 *
 * - Neutral dashed cancel zone over the tab strip (~54dp)
 * - Full-height red dashed delete zone below (or above if strip is at bottom) with trash icon & labels (no X!)
 * - Two 92dp round gates ~40dp from the strip (Mode left, Media right) with 72dp hit radius & 140dp lean
 * - Dragged card with result pill, dashed edge + shedding particles in delete zone
 * - 700ms <=200-particle dissolve on release-to-delete (visual only; tab closes immediately)
 * - 340ms squash & suck-in on gate drop
 */
@Composable
fun DropDockOverlay(
    dragState: DropDockDragState?,
    flightState: DropDockFlightState?,
    isIncognitoMode: Boolean,
    isStripAtBottom: Boolean,
    bottomStripOffsetDp: Int,
    stripBoundsInWindow: Rect,
    mediaPadAllowed: Boolean,
    shakeTriggerKey: Int,
    hapticsEnabled: Boolean,
    animationsEnabled: Boolean,
    deleteZoneSide: String = "both",
    deleteZoneWidthDp: Int = 68,
    onBoundsChanged: (DropDockBounds) -> Unit,
    onFlightFinished: (DropDockFlightState) -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val reducedMotion = LocalReducedMotion.current
    val motionEnabled = animationsEnabled && !reducedMotion
    val colorScheme = MaterialTheme.colorScheme

    var modeGateBounds by remember { mutableStateOf(Rect.Zero) }
    var mediaGateBounds by remember { mutableStateOf(Rect.Zero) }
    var leftDeleteBarBounds by remember { mutableStateOf(Rect.Zero) }
    var rightDeleteBarBounds by remember { mutableStateOf(Rect.Zero) }
    val showLeftDeleteBar = deleteZoneSide == "left" || deleteZoneSide == "both"
    val showRightDeleteBar = deleteZoneSide == "right" || deleteZoneSide == "both"
    val clampedDeleteWidthDp = deleteZoneWidthDp.coerceIn(48, 96)
    val gateHitRadiusPx = with(density) { DROP_GATE_HIT_RADIUS_DP.dp.toPx() }
    val gateLeanRadiusPx = with(density) { DROP_GATE_LEAN_RADIUS_DP.dp.toPx() }
    val gateMaxLeanPx = with(density) { 10.dp.toPx() }

    val effectiveMediaAllowed = dragState?.isMediaAllowed ?: mediaPadAllowed
    val currentBounds = remember(
        modeGateBounds,
        mediaGateBounds,
        stripBoundsInWindow,
        leftDeleteBarBounds,
        rightDeleteBarBounds,
        showLeftDeleteBar,
        showRightDeleteBar,
        gateHitRadiusPx,
        effectiveMediaAllowed,
    ) {
        DropDockBounds(
            modePadBounds = modeGateBounds,
            mediaPadBounds = mediaGateBounds,
            stripBounds = stripBoundsInWindow,
            leftDeleteBarBounds = if (showLeftDeleteBar) leftDeleteBarBounds else Rect.Zero,
            rightDeleteBarBounds = if (showRightDeleteBar) rightDeleteBarBounds else Rect.Zero,
            hitAboveExtensionPx = 0f,
            isMediaAllowed = effectiveMediaAllowed,
            gateHitRadiusPx = gateHitRadiusPx,
        )
    }
    val latestOnBoundsChanged by rememberUpdatedState(onBoundsChanged)
    LaunchedEffect(currentBounds) {
        latestOnBoundsChanged(currentBounds)
    }

    // Horizontal shake when dropping an ineligible tab onto the Media gate
    val shakeAnim = remember { Animatable(0f) }
    LaunchedEffect(shakeTriggerKey, motionEnabled) {
        if (shakeTriggerKey > 0 && motionEnabled) {
            shakeAnim.snapTo(0f)
            shakeAnim.animateTo(1f, tween(durationMillis = 360, easing = LinearEasing))
            shakeAnim.snapTo(0f)
        }
    }
    val shakeOffsetPx = if (shakeAnim.value > 0f && motionEnabled) {
        sin(shakeAnim.value * PI.toFloat() * 5f) *
            (1f - shakeAnim.value) *
            with(density) { 10.dp.toPx() }
    } else {
        0f
    }

    // One-shot flight animation (suck into gate ~340ms, dissolve particles ~700ms, return ~380ms)
    val activeFlightId = flightState?.flightId
    val latestFlight by rememberUpdatedState(flightState)
    val latestOnFlightFinished by rememberUpdatedState(onFlightFinished)
    val flightProgress = remember(activeFlightId) { Animatable(0f) }

    LaunchedEffect(activeFlightId, motionEnabled) {
        val active = latestFlight ?: return@LaunchedEffect
        if (!motionEnabled) {
            flightProgress.snapTo(1f)
            latestOnFlightFinished(active)
        } else {
            val durationMs = when (active) {
                is DropDockFlightState.SuckIntoModePad,
                is DropDockFlightState.SuckIntoMediaPad,
                -> DROP_DOCK_SUCK_MS
                is DropDockFlightState.CloseFallFade -> DROP_DOCK_CLOSE_FALL_MS
                is DropDockFlightState.ReturnToStrip -> MEDIA_RETURN_ANIMATION_MS
            }
            flightProgress.snapTo(0f)
            flightProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = durationMs,
                    easing = if (active is DropDockFlightState.CloseFallFade) LinearEasing else FastOutSlowInEasing,
                ),
            )
            latestOnFlightFinished(latestFlight ?: active)
        }
    }

    val isDissolving = flightState is DropDockFlightState.CloseFallFade
    val showGatesOverlay = dragState != null ||
        flightState is DropDockFlightState.SuckIntoModePad ||
        flightState is DropDockFlightState.SuckIntoMediaPad ||
        shakeAnim.value > 0f

    LaunchedEffect(showGatesOverlay) {
        if (!showGatesOverlay) {
            modeGateBounds = Rect.Zero
            mediaGateBounds = Rect.Zero
            leftDeleteBarBounds = Rect.Zero
            rightDeleteBarBounds = Rect.Zero
            latestOnBoundsChanged(
                DropDockBounds(
                    stripBounds = stripBoundsInWindow,
                    isMediaAllowed = mediaPadAllowed,
                    gateHitRadiusPx = gateHitRadiusPx,
                ),
            )
        }
    }

    val reveal by animateFloatAsState(
        targetValue = if (showGatesOverlay) 1f else 0f,
        animationSpec = if (!motionEnabled) {
            tween(durationMillis = 0)
        } else if (showGatesOverlay) {
            spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow)
        } else {
            tween(durationMillis = 170, easing = FastOutSlowInEasing)
        },
        label = "drop_gates_reveal",
    )

    val currentZone = if (dragState != null) {
        resolveDropDockZone(
            pointer = dragState.pointerInWindow,
            bounds = currentBounds,
            isMovableWeb = dragState.isMovableWeb,
            allowCloseZone = dragState.allowCloseZone,
        )
    } else {
        DropDockZone.NONE
    }

    // Single haptic tick when entering either gate
    var previousZone by remember { mutableStateOf(DropDockZone.NONE) }
    LaunchedEffect(currentZone, dragState != null) {
        val enteredGate = dragState != null &&
            currentZone != previousZone &&
            (currentZone == DropDockZone.MODE_PAD ||
                currentZone == DropDockZone.MEDIA_PAD ||
                currentZone == DropDockZone.MEDIA_PAD_INVALID)
        if (enteredGate && hapticsEnabled) {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        previousZone = if (dragState != null) currentZone else DropDockZone.NONE
    }

    // Precomputed dissolve particles (capped at 200) for release-to-delete burst
    val dissolveParticles = remember(activeFlightId, density) {
        if (flightState !is DropDockFlightState.CloseFallFade) {
            emptyList()
        } else {
            val rng = Random(activeFlightId ?: 7L)
            val cardW = with(density) { DROP_DOCK_CARD_WIDTH_DP.dp.toPx() }
            val cardH = with(density) { (DROP_DOCK_CARD_THUMB_HEIGHT_DP + 36).dp.toPx() }
            val speedMax = with(density) { 180.dp.toPx() }
            List(DROP_MAX_DISSOLVE_PARTICLES) {
                val angle = rng.nextFloat() * 2f * PI.toFloat()
                val speed = speedMax * (0.18f + rng.nextFloat() * 0.82f)
                DissolveParticle(
                    x0 = (rng.nextFloat() - 0.5f) * cardW,
                    y0 = (rng.nextFloat() - 0.5f) * cardH,
                    vx = cos(angle) * speed,
                    vy = sin(angle) * speed + with(density) { 42.dp.toPx() },
                    radius = with(density) { (1.8f + rng.nextFloat() * 2.8f).dp.toPx() },
                    delay = rng.nextFloat() * 0.16f,
                    colorMix = rng.nextFloat(),
                )
            }
        }
    }

    // Shedding sparks while card hovers in the delete zone (frame loop stops immediately when not needed)
    val shouldShed = motionEnabled && dragState != null && currentZone == DropDockZone.CLOSE
    var shedClockSec by remember { mutableFloatStateOf(0f) }
    var shedParticles by remember { mutableStateOf<List<ShedParticle>>(emptyList()) }
    val latestDragState by rememberUpdatedState(dragState)
    LaunchedEffect(shouldShed) {
        if (!shouldShed) {
            shedParticles = emptyList()
            shedClockSec = 0f
            return@LaunchedEffect
        }
        val rng = Random(System.nanoTime())
        var startNanos = -1L
        var lastSpawnSec = -1f
        val list = ArrayList<ShedParticle>(DROP_MAX_SHED_PARTICLES)
        while (true) {
            withFrameNanos { frameTime ->
                if (startNanos < 0L) startNanos = frameTime
                val tSec = (frameTime - startNanos) / 1_000_000_000f
                shedClockSec = tSec
                list.removeAll { tSec - it.spawnTimeSec > 0.65f }
                val ptr = latestDragState?.pointerInWindow
                if (ptr != null && list.size < DROP_MAX_SHED_PARTICLES && (tSec - lastSpawnSec) >= 0.055f) {
                    lastSpawnSec = tSec
                    val cardW = with(density) { DROP_DOCK_CARD_WIDTH_DP.dp.toPx() }
                    val cardH = with(density) { (DROP_DOCK_CARD_THUMB_HEIGHT_DP + 36).dp.toPx() }
                    val gap = with(density) { 26.dp.toPx() }
                    list.add(
                        ShedParticle(
                            startX = ptr.x + (rng.nextFloat() - 0.5f) * cardW * 0.85f,
                            startY = (ptr.y - cardH * 0.5f - gap) + (rng.nextFloat() - 0.5f) * cardH * 0.7f,
                            vx = (rng.nextFloat() - 0.5f) * with(density) { 64.dp.toPx() },
                            vy = with(density) { (36f + rng.nextFloat() * 54f).dp.toPx() },
                            radius = with(density) { (1.8f + rng.nextFloat() * 2.0f).dp.toPx() },
                            spawnTimeSec = tSec,
                        ),
                    )
                }
                shedParticles = list.toList()
            }
        }
    }

    if (!showGatesOverlay && reveal <= 0.01f && flightState == null) return

    // Infinite spinning dashed ring ONLY while gates are visible & motion enabled
    val infinite = if ((showGatesOverlay || reveal > 0.01f) && motionEnabled) {
        rememberInfiniteTransition(label = "drop_gates_rings")
    } else {
        null
    }
    val slowRingRotation by if (infinite != null) {
        infinite.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 6800, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "drop_gates_slow_ring",
        )
    } else {
        remember { mutableFloatStateOf(0f) }
    }
    val hoverSwirlRotation by if (infinite != null) {
        infinite.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1100, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "drop_gates_hover_swirl",
        )
    } else {
        remember { mutableFloatStateOf(0f) }
    }

    val pFlight = flightProgress.value.coerceIn(0f, 1f)
    val modePulseBoost = if (flightState is DropDockFlightState.SuckIntoModePad && pFlight > 0.55f && motionEnabled) {
        sin(((pFlight - 0.55f) / 0.45f) * PI).toFloat() * 0.22f
    } else {
        0f
    }
    val mediaPulseBoost = if (flightState is DropDockFlightState.SuckIntoMediaPad && pFlight > 0.55f && motionEnabled) {
        sin(((pFlight - 0.55f) / 0.45f) * PI).toFloat() * 0.22f
    } else {
        0f
    }

    val isHoverMode = currentZone == DropDockZone.MODE_PAD
    val isHoverMedia = currentZone == DropDockZone.MEDIA_PAD
    val isHoverMediaInvalid = currentZone == DropDockZone.MEDIA_PAD_INVALID
    val isHoverCancel = currentZone == DropDockZone.STRIP_CANCEL
    val isHoverDelete = currentZone == DropDockZone.CLOSE
    val isTabIneligibleForMedia = dragState != null && (!dragState.isMediaAllowed || !dragState.isMovableWeb)

    val modeTargetIncognito = !isIncognitoMode
    val modeAccent = if (modeTargetIncognito) IncognitoAmberAccent else colorScheme.primary
    val mediaAccent = colorScheme.primary
    val deleteAccent = colorScheme.error
    val cancelAccent = colorScheme.outline

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .zIndex(95f)
            .testTag("drop_dock_overlay"),
    ) {
        val screenHeightPx = with(density) { maxHeight.toPx() }
        val stripTopDp = with(density) {
            if (stripBoundsInWindow != Rect.Zero) stripBoundsInWindow.top.toDp() else 0.dp
        }
        val stripBottomDp = with(density) {
            if (stripBoundsInWindow != Rect.Zero && stripBoundsInWindow.bottom > 0f) {
                stripBoundsInWindow.bottom.toDp()
            } else {
                DROP_CANCEL_ZONE_HEIGHT_DP.dp
            }
        }
        val stripHeightDp = with(density) {
            if (stripBoundsInWindow != Rect.Zero && stripBoundsInWindow.height > 0f) {
                stripBoundsInWindow.height.toDp().coerceAtLeast(DROP_CANCEL_ZONE_HEIGHT_DP.dp)
            } else {
                DROP_CANCEL_ZONE_HEIGHT_DP.dp
            }
        }

        // Background dim while dragging or sucking into a gate
        val scrimAlpha = (if (isDissolving) 0.2f else 0.42f) * reveal.coerceIn(0f, 1f)
        if (scrimAlpha > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = scrimAlpha)),
            )
        }

        if (showGatesOverlay || reveal > 0.01f) {
            val revealAlpha = reveal.coerceIn(0f, 1f)

            // 1. Cancel zone covering the tab strip (~54dp, neutral dashed panel)
            val cancelTopOffset = if (stripBoundsInWindow != Rect.Zero) {
                stripTopDp
            } else if (isStripAtBottom) {
                (maxHeight - stripHeightDp - bottomStripOffsetDp.dp).coerceAtLeast(0.dp)
            } else {
                0.dp
            }
            val cancelStrokeColor = if (isHoverCancel) colorScheme.onSurface else cancelAccent.copy(alpha = 0.8f)
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp)
                    .offset(y = cancelTopOffset)
                    .height(stripHeightDp)
                    .graphicsLayer { alpha = revealAlpha }
                    .clip(RoundedCornerShape(16.dp))
                    .background(
                        if (isHoverCancel) {
                            colorScheme.surfaceContainerHighest.copy(alpha = 0.94f)
                        } else {
                            colorScheme.surfaceContainerHigh.copy(alpha = 0.82f)
                        },
                    )
                    .drawBehind {
                        drawRoundRect(
                            color = cancelStrokeColor,
                            cornerRadius = CornerRadius(16.dp.toPx(), 16.dp.toPx()),
                            style = Stroke(
                                width = if (isHoverCancel) 2.2.dp.toPx() else 1.4.dp.toPx(),
                                pathEffect = if (isHoverCancel) {
                                    null
                                } else {
                                    PathEffect.dashPathEffect(floatArrayOf(12f, 10f), 0f)
                                },
                            ),
                        )
                    }
                    .testTag("drop_gates_cancel_zone"),
            ) {
                Text(
                    text = stringResource(
                        if (isStripAtBottom) R.string.drop_gates_cancel_bottom else R.string.drop_gates_cancel_top,
                    ),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (isHoverCancel) FontWeight.Bold else FontWeight.Medium,
                    color = if (isHoverCancel) colorScheme.onSurface else colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            // 2. Side delete bars (dashed error color, rounded on inner side, trash icon + "ลบ")
            val deleteTopDp = if (isStripAtBottom) 8.dp else (stripBottomDp + 8.dp)
            val deleteBottomDp = if (isStripAtBottom) {
                ((maxHeight - cancelTopOffset) + 8.dp).coerceAtLeast(8.dp)
            } else {
                (bottomStripOffsetDp.dp + 12.dp)
            }
            val deleteFillAlpha = if (isHoverDelete) 0.30f else 0.12f
            val deleteBorderAlpha = if (isHoverDelete) 0.98f else 0.65f
            val deleteCorner = 20.dp
            val deleteBorderColor = deleteAccent.copy(alpha = deleteBorderAlpha)

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(
                        top = deleteTopDp,
                        bottom = deleteBottomDp,
                    )
                    .graphicsLayer { alpha = revealAlpha }
                    .testTag("drop_dock_container"),
            ) {
                if (dragState == null || dragState.allowCloseZone) {
                    if (showLeftDeleteBar) {
                        val leftShape = RoundedCornerShape(
                            topStart = 0.dp,
                            bottomStart = 0.dp,
                            topEnd = deleteCorner,
                            bottomEnd = deleteCorner,
                        )
                        val leftHovered = isHoverDelete && leftDeleteBarBounds.contains(dragState?.pointerInWindow ?: Offset.Unspecified)
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .width(clampedDeleteWidthDp.dp)
                                .fillMaxHeight()
                                .onGloballyPositioned { coords ->
                                    leftDeleteBarBounds = coords.boundsInWindow()
                                }
                                .clip(leftShape)
                                .background(deleteAccent.copy(alpha = if (leftHovered) 0.34f else deleteFillAlpha))
                                .drawBehind {
                                    drawRoundRect(
                                        color = if (leftHovered) deleteAccent else deleteBorderColor,
                                        cornerRadius = CornerRadius(deleteCorner.toPx(), deleteCorner.toPx()),
                                        style = Stroke(
                                            width = if (leftHovered) 2.5.dp.toPx() else 1.5.dp.toPx(),
                                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f), 0f),
                                        ),
                                    )
                                }
                                .testTag("drop_dock_delete_left"),
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "ลบ",
                                    tint = deleteAccent,
                                    modifier = Modifier.size(if (leftHovered) 30.dp else 24.dp),
                                )
                                Text(
                                    text = "ลบ",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = deleteAccent,
                                )
                            }
                        }
                    }

                    if (showRightDeleteBar) {
                        val rightShape = RoundedCornerShape(
                            topStart = deleteCorner,
                            bottomStart = deleteCorner,
                            topEnd = 0.dp,
                            bottomEnd = 0.dp,
                        )
                        val rightHovered = isHoverDelete && rightDeleteBarBounds.contains(dragState?.pointerInWindow ?: Offset.Unspecified)
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .width(clampedDeleteWidthDp.dp)
                                .fillMaxHeight()
                                .onGloballyPositioned { coords ->
                                    rightDeleteBarBounds = coords.boundsInWindow()
                                }
                                .clip(rightShape)
                                .background(deleteAccent.copy(alpha = if (rightHovered) 0.34f else deleteFillAlpha))
                                .drawBehind {
                                    drawRoundRect(
                                        color = if (rightHovered) deleteAccent else deleteBorderColor,
                                        cornerRadius = CornerRadius(deleteCorner.toPx(), deleteCorner.toPx()),
                                        style = Stroke(
                                            width = if (rightHovered) 2.5.dp.toPx() else 1.5.dp.toPx(),
                                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f), 0f),
                                        ),
                                    )
                                }
                                .testTag("drop_dock_delete_right"),
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "ลบ",
                                    tint = deleteAccent,
                                    modifier = Modifier.size(if (rightHovered) 30.dp else 24.dp),
                                )
                                Text(
                                    text = "ลบ",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = deleteAccent,
                                )
                            }
                        }
                    }
                }

                // 3. Two 92dp round gates floating ~40dp from the strip inside the delete zone
                val modeLean = computeGateLean(
                    pointer = dragState?.pointerInWindow,
                    gateCenter = modeGateBounds.center,
                    gateMeasured = modeGateBounds != Rect.Zero,
                    leanRadiusPx = gateLeanRadiusPx,
                    maxLeanPx = gateMaxLeanPx,
                    enabled = motionEnabled && dragState != null,
                )
                val mediaLean = computeGateLean(
                    pointer = dragState?.pointerInWindow,
                    gateCenter = mediaGateBounds.center,
                    gateMeasured = mediaGateBounds != Rect.Zero,
                    leanRadiusPx = gateLeanRadiusPx,
                    maxLeanPx = gateMaxLeanPx,
                    enabled = motionEnabled && dragState != null,
                )

                Row(
                    modifier = Modifier
                        .align(if (isStripAtBottom) Alignment.BottomCenter else Alignment.TopCenter)
                        .fillMaxWidth()
                        .padding(
                            top = if (isStripAtBottom) 0.dp else DROP_GATE_OFFSET_FROM_STRIP_DP.dp,
                            bottom = if (isStripAtBottom) DROP_GATE_OFFSET_FROM_STRIP_DP.dp else 0.dp,
                            start = 28.dp,
                            end = 28.dp,
                        ),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.Top,
                ) {
                    RoundDropGate(
                        label = stringResource(
                            if (modeTargetIncognito) {
                                R.string.drop_dock_mode_incognito_title
                            } else {
                                R.string.drop_dock_mode_normal_title
                            },
                        ),
                        subtitle = stringResource(R.string.drop_dock_mode_subtitle),
                        icon = if (modeTargetIncognito) IncognitoGhostIcon else Icons.Rounded.Home,
                        accentColor = modeAccent,
                        onAccentColor = if (modeTargetIncognito) Color.Black else colorScheme.onPrimary,
                        isHovered = isHoverMode,
                        isDisabled = false,
                        isInvalidHover = false,
                        pulseBoost = modePulseBoost,
                        leanOffset = modeLean,
                        slowRingRotation = slowRingRotation,
                        hoverSwirlRotation = hoverSwirlRotation,
                        motionEnabled = motionEnabled,
                        testTag = "drop_dock_pad_mode",
                        onCirclePositioned = { rect -> modeGateBounds = rect },
                    )

                    RoundDropGate(
                        label = if (isTabIneligibleForMedia || !effectiveMediaAllowed || shakeAnim.value > 0f) {
                            stringResource(R.string.drop_dock_media_invalid_subtitle)
                        } else {
                            stringResource(R.string.drop_gates_media_short)
                        },
                        subtitle = stringResource(
                            if (isTabIneligibleForMedia || !effectiveMediaAllowed || shakeAnim.value > 0f) {
                                R.string.drop_dock_media_invalid_subtitle
                            } else {
                                R.string.drop_dock_media_subtitle
                            },
                        ),
                        icon = Icons.Rounded.MusicNote,
                        accentColor = if (isHoverMediaInvalid || shakeAnim.value > 0f) {
                            colorScheme.error
                        } else {
                            mediaAccent
                        },
                        onAccentColor = if (isHoverMediaInvalid || shakeAnim.value > 0f) {
                            colorScheme.onError
                        } else {
                            colorScheme.onPrimary
                        },
                        isHovered = isHoverMedia,
                        isDisabled = isTabIneligibleForMedia || !effectiveMediaAllowed,
                        isInvalidHover = isHoverMediaInvalid || shakeAnim.value > 0f,
                        pulseBoost = mediaPulseBoost,
                        leanOffset = mediaLean.copy(x = mediaLean.x + shakeOffsetPx),
                        slowRingRotation = slowRingRotation,
                        hoverSwirlRotation = hoverSwirlRotation,
                        motionEnabled = motionEnabled,
                        testTag = "drop_dock_pad_media",
                        onCirclePositioned = { rect -> mediaGateBounds = rect },
                    )
                }
            }
        }

        // Shedding particles while hovering inside delete zone
        if (shedParticles.isNotEmpty() && motionEnabled) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val now = shedClockSec
                for (pt in shedParticles) {
                    val age = ((now - pt.spawnTimeSec) / 0.65f).coerceIn(0f, 1f)
                    val cx = pt.startX + pt.vx * age
                    val cy = pt.startY + pt.vy * age * (1f + age * 0.6f)
                    val alpha = (1f - age) * 0.85f
                    if (alpha > 0.02f) {
                        drawCircle(
                            color = deleteAccent.copy(alpha = alpha),
                            radius = pt.radius * (1f - age * 0.5f),
                            center = Offset(cx, cy),
                        )
                    }
                }
            }
        }

        // Dragged tab preview card floating just above the finger (~150dp wide) with result pill underneath
        if (dragState != null) {
            val targetScale = when {
                isHoverMode || isHoverMedia || isHoverMediaInvalid -> 0.72f
                else -> 1f
            }
            val cardScale by animateFloatAsState(
                targetValue = targetScale,
                animationSpec = if (motionEnabled) {
                    spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMedium)
                } else {
                    tween(0)
                },
                label = "drop_gates_card_scale",
            )
            val targetTilt = if (!motionEnabled) {
                0f
            } else {
                when {
                    isHoverMode -> -7f
                    isHoverMedia -> 7f
                    else -> (dragState.lastDeltaX * 0.35f).coerceIn(-6f, 6f)
                }
            }
            val cardTilt by animateFloatAsState(
                targetValue = targetTilt,
                animationSpec = if (motionEnabled) tween(110) else tween(0),
                label = "drop_gates_card_tilt",
            )

            val resultColor = when (currentZone) {
                DropDockZone.MODE_PAD -> modeAccent
                DropDockZone.MEDIA_PAD -> mediaAccent
                DropDockZone.MEDIA_PAD_INVALID, DropDockZone.CLOSE -> deleteAccent
                DropDockZone.STRIP_CANCEL -> colorScheme.outline
                DropDockZone.NONE -> colorScheme.outlineVariant
            }
            val badgeFg = when (currentZone) {
                DropDockZone.MODE_PAD -> if (modeTargetIncognito) Color.Black else colorScheme.onPrimary
                DropDockZone.MEDIA_PAD -> colorScheme.onPrimary
                DropDockZone.MEDIA_PAD_INVALID, DropDockZone.CLOSE -> colorScheme.onError
                DropDockZone.STRIP_CANCEL, DropDockZone.NONE -> colorScheme.onSurface
            }
            val badgeBg = when (currentZone) {
                DropDockZone.STRIP_CANCEL -> colorScheme.surfaceContainerHighest
                DropDockZone.NONE -> colorScheme.surfaceContainerHigh
                else -> resultColor
            }
            val fallbackTitle = when {
                UrlUtils.isHomeUrl(dragState.tab.url) -> stringResource(R.string.tabs_home_title)
                dragState.tab.title.isNotBlank() -> dragState.tab.title
                else -> UrlUtils.displayHostOrUrl(dragState.tab.url)
            }
            val pillLabel = when (currentZone) {
                DropDockZone.MODE_PAD -> stringResource(
                    if (modeTargetIncognito) R.string.drop_gates_pill_incognito else R.string.drop_gates_pill_normal,
                )
                DropDockZone.MEDIA_PAD -> stringResource(R.string.drop_gates_pill_media)
                DropDockZone.MEDIA_PAD_INVALID -> stringResource(R.string.drop_gates_pill_media_invalid)
                DropDockZone.STRIP_CANCEL -> stringResource(R.string.drop_gates_pill_cancel)
                DropDockZone.CLOSE -> stringResource(R.string.drop_gates_pill_delete)
                DropDockZone.NONE -> fallbackTitle
            }

            val cardWidthPx = with(density) { DROP_DOCK_CARD_WIDTH_DP.dp.toPx() }
            val cardHeightApproxPx = with(density) { (DROP_DOCK_CARD_THUMB_HEIGHT_DP + 46).dp.toPx() }
            val fingerGapPx = with(density) { 26.dp.toPx() }
            val rawY = (dragState.pointerInWindow.y - cardHeightApproxPx - fingerGapPx)
                .coerceIn(
                    minimumValue = with(density) { 12.dp.toPx() },
                    maximumValue = (screenHeightPx - cardHeightApproxPx - 12f).coerceAtLeast(12f),
                )

            DraggedTabDockCard(
                snapshot = dragState.snapshot,
                title = fallbackTitle,
                label = pillLabel,
                borderColor = resultColor,
                badgeBg = badgeBg,
                badgeFg = badgeFg,
                dashedBorder = (currentZone == DropDockZone.CLOSE),
                modifier = Modifier
                    .offset {
                        IntOffset(
                            x = (dragState.pointerInWindow.x - cardWidthPx / 2f).roundToInt(),
                            y = rawY.roundToInt(),
                        )
                    }
                    .width(DROP_DOCK_CARD_WIDTH_DP.dp)
                    .graphicsLayer {
                        scaleX = cardScale
                        scaleY = cardScale
                        rotationZ = cardTilt
                    }
                    .testTag("drop_dock_drag_card"),
            )
        }

        // One-shot release flights
        if (flightState != null && motionEnabled) {
            val t = pFlight
            val cardWidthPx = with(density) { DROP_DOCK_CARD_WIDTH_DP.dp.toPx() }
            val cardHeightPx = with(density) { (DROP_DOCK_CARD_THUMB_HEIGHT_DP + 46).dp.toPx() }
            when (flightState) {
                is DropDockFlightState.SuckIntoModePad -> {
                    val cx = flightState.startCenter.x + (flightState.targetCenter.x - flightState.startCenter.x) * t
                    val cy = flightState.startCenter.y + (flightState.targetCenter.y - flightState.startCenter.y) * t
                    val shrink = (1f - t).coerceAtLeast(0f)
                    val stretchX = shrink * (1f + sin(t * PI).toFloat() * 0.44f)
                    val stretchY = shrink * (1f - sin(t * PI).toFloat() * 0.2f).coerceAtLeast(0.24f)
                    val accent = if (flightState.toIncognito) IncognitoAmberAccent else colorScheme.primary
                    DraggedTabDockCard(
                        snapshot = flightState.snapshot,
                        title = flightState.tab.title.ifBlank { UrlUtils.displayHostOrUrl(flightState.tab.url) },
                        label = stringResource(
                            if (flightState.toIncognito) R.string.drop_gates_pill_incognito else R.string.drop_gates_pill_normal,
                        ),
                        borderColor = accent,
                        badgeBg = accent,
                        badgeFg = if (flightState.toIncognito) Color.Black else colorScheme.onPrimary,
                        dashedBorder = false,
                        modifier = Modifier
                            .offset {
                                IntOffset(
                                    x = (cx - cardWidthPx / 2f).roundToInt(),
                                    y = (cy - cardHeightPx / 2f).roundToInt(),
                                )
                            }
                            .width(DROP_DOCK_CARD_WIDTH_DP.dp)
                            .graphicsLayer {
                                scaleX = stretchX
                                scaleY = stretchY
                                rotationZ = t * 540f
                                alpha = shrink.coerceIn(0f, 1f)
                            }
                            .testTag("drop_dock_suck_card"),
                    )
                }

                is DropDockFlightState.SuckIntoMediaPad -> {
                    val cx = flightState.startCenter.x + (flightState.targetCenter.x - flightState.startCenter.x) * t
                    val cy = flightState.startCenter.y + (flightState.targetCenter.y - flightState.startCenter.y) * t
                    val shrink = (1f - t).coerceAtLeast(0f)
                    val stretchX = shrink * (1f + sin(t * PI).toFloat() * 0.44f)
                    val stretchY = shrink * (1f - sin(t * PI).toFloat() * 0.2f).coerceAtLeast(0.24f)
                    DraggedTabDockCard(
                        snapshot = flightState.snapshot,
                        title = flightState.tab.title.ifBlank { UrlUtils.displayHostOrUrl(flightState.tab.url) },
                        label = stringResource(R.string.drop_gates_pill_media),
                        borderColor = mediaAccent,
                        badgeBg = mediaAccent,
                        badgeFg = colorScheme.onPrimary,
                        dashedBorder = false,
                        modifier = Modifier
                            .offset {
                                IntOffset(
                                    x = (cx - cardWidthPx / 2f).roundToInt(),
                                    y = (cy - cardHeightPx / 2f).roundToInt(),
                                )
                            }
                            .width(DROP_DOCK_CARD_WIDTH_DP.dp)
                            .graphicsLayer {
                                scaleX = stretchX
                                scaleY = stretchY
                                rotationZ = t * 540f
                                alpha = shrink.coerceIn(0f, 1f)
                            }
                            .testTag("drop_dock_suck_card"),
                    )
                }

                is DropDockFlightState.CloseFallFade -> {
                    // Purely visual ~700ms particle dissolve (tab is already closed on release!).
                    val origin = flightState.startCenter
                    val primarySoft = colorScheme.surfaceVariant
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("drop_dock_dissolve_particles"),
                    ) {
                        for (pt in dissolveParticles) {
                            val localT = ((t - pt.delay) / (1f - pt.delay)).coerceIn(0f, 1f)
                            if (localT >= 1f) continue
                            val drag = 1f - localT * 0.35f
                            val px = origin.x + pt.x0 + pt.vx * localT * drag
                            val py = origin.y + pt.y0 + pt.vy * localT * drag + localT * localT * 90f
                            val alpha = (1f - localT).coerceIn(0f, 1f)
                            val col = if (pt.colorMix > 0.3f) deleteAccent else primarySoft
                            drawCircle(
                                color = col.copy(alpha = alpha),
                                radius = pt.radius * (1f - localT * 0.45f),
                                center = Offset(px, py),
                            )
                        }
                    }
                }

                is DropDockFlightState.ReturnToStrip -> {
                    val startCenter = flightState.startRect.center
                    val curX = startCenter.x + (flightState.targetCenter.x - startCenter.x) * t
                    val curY = startCenter.y + (flightState.targetCenter.y - startCenter.y) * t
                    val curW = flightState.startRect.width +
                        (with(density) { 96.dp.toPx() } - flightState.startRect.width) * t
                    val curH = flightState.startRect.height +
                        (with(density) { 36.dp.toPx() } - flightState.startRect.height) * t
                    val bmp = remember(flightState.snapshot) {
                        flightState.snapshot?.takeIf { !it.isRecycled }?.let {
                            runCatching { it.asImageBitmap() }.getOrNull()
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.5.dp, colorScheme.primary),
                        modifier = Modifier
                            .offset {
                                IntOffset(
                                    x = (curX - curW / 2f).roundToInt(),
                                    y = (curY - curH / 2f).roundToInt(),
                                )
                            }
                            .size(
                                width = with(density) { curW.toDp() },
                                height = with(density) { curH.toDp() },
                            )
                            .graphicsLayer { alpha = (1f - 0.25f * t).coerceIn(0f, 1f) },
                    ) {
                        if (bmp != null) {
                            Image(
                                bitmap = bmp,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                Text(
                                    text = flightState.title,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 8.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun computeGateLean(
    pointer: Offset?,
    gateCenter: Offset,
    gateMeasured: Boolean,
    leanRadiusPx: Float,
    maxLeanPx: Float,
    enabled: Boolean,
): Offset {
    if (!enabled || pointer == null || !gateMeasured || leanRadiusPx <= 0f) return Offset.Zero
    val dx = pointer.x - gateCenter.x
    val dy = pointer.y - gateCenter.y
    val dist = hypot(dx.toDouble(), dy.toDouble()).toFloat()
    if (dist <= 0.1f || dist > leanRadiusPx) return Offset.Zero
    val strength = (1f - dist / leanRadiusPx).coerceIn(0f, 1f)
    return Offset(
        x = (dx / dist) * maxLeanPx * strength,
        y = (dy / dist) * maxLeanPx * strength,
    )
}

@Composable
private fun RoundDropGate(
    label: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accentColor: Color,
    onAccentColor: Color,
    isHovered: Boolean,
    isDisabled: Boolean,
    isInvalidHover: Boolean,
    pulseBoost: Float,
    leanOffset: Offset,
    slowRingRotation: Float,
    hoverSwirlRotation: Float,
    motionEnabled: Boolean,
    testTag: String,
    onCirclePositioned: (Rect) -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val gateScale by animateFloatAsState(
        targetValue = (if (isHovered || isInvalidHover) 1.28f else 1f) + pulseBoost,
        animationSpec = if (motionEnabled) {
            spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMedium)
        } else {
            tween(0)
        },
        label = "gate_scale_$testTag",
    )
    val tintColor = if (isDisabled && !isInvalidHover) {
        colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
    } else {
        accentColor
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .graphicsLayer {
                translationX = leanOffset.x
                translationY = leanOffset.y
                alpha = if (isDisabled && !isInvalidHover) 0.58f else 1f
            }
            .semantics { contentDescription = "$label: $subtitle" }
            .testTag(testTag),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(DROP_GATE_DIAMETER_DP.dp)
                .onGloballyPositioned { coords -> onCirclePositioned(coords.boundsInWindow()) }
                .graphicsLayer {
                    scaleX = gateScale
                    scaleY = gateScale
                },
        ) {
            // Glow halo when hit
            Canvas(modifier = Modifier.fillMaxSize()) {
                val radius = size.minDimension / 2f - 4.dp.toPx()
                if (isHovered || isInvalidHover || pulseBoost > 0f) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                accentColor.copy(alpha = 0.55f),
                                accentColor.copy(alpha = 0.12f),
                                Color.Transparent,
                            ),
                        ),
                        radius = size.minDimension / 2f + 12.dp.toPx(),
                    )
                }
                drawCircle(
                    color = colorScheme.surfaceContainerHigh.copy(alpha = 0.94f),
                    radius = radius,
                )
                drawCircle(
                    color = accentColor.copy(
                        alpha = if (isHovered || isInvalidHover) 0.34f else if (isDisabled) 0.04f else 0.16f,
                    ),
                    radius = radius,
                )
                if (isHovered || isInvalidHover) {
                    rotate(degrees = hoverSwirlRotation) {
                        drawCircle(
                            brush = Brush.sweepGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    accentColor,
                                    Color.White.copy(alpha = 0.9f),
                                    accentColor.copy(alpha = 0.45f),
                                    Color.Transparent,
                                ),
                            ),
                            radius = radius + 2.dp.toPx(),
                            style = Stroke(width = 3.5.dp.toPx(), cap = StrokeCap.Round),
                        )
                    }
                } else {
                    rotate(degrees = slowRingRotation) {
                        drawCircle(
                            color = tintColor.copy(alpha = if (isDisabled) 0.35f else 0.85f),
                            radius = radius,
                            style = Stroke(
                                width = 2.2.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 11f), 0f),
                                cap = StrokeCap.Round,
                            ),
                        )
                    }
                }
            }

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(
                        if (isHovered || isInvalidHover) {
                            accentColor
                        } else {
                            tintColor.copy(alpha = if (isDisabled) 0.14f else 0.24f)
                        },
                    ),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (isHovered || isInvalidHover) onAccentColor else tintColor,
                    modifier = Modifier.size(30.dp),
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(100.dp),
            color = if (isHovered || isInvalidHover) accentColor else colorScheme.surfaceContainerHigh.copy(alpha = 0.88f),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = when {
                    isHovered || isInvalidHover -> onAccentColor
                    isDisabled -> colorScheme.onSurfaceVariant
                    else -> colorScheme.onSurface
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
private fun DraggedTabDockCard(
    snapshot: Bitmap?,
    title: String,
    label: String,
    borderColor: Color,
    badgeBg: Color,
    badgeFg: Color,
    dashedBorder: Boolean,
    modifier: Modifier = Modifier,
) {
    val bmp = remember(snapshot) {
        snapshot?.takeIf { !it.isRecycled }?.let {
            runCatching { it.asImageBitmap() }.getOrNull()
        }
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier,
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = if (dashedBorder) null else BorderStroke(2.dp, borderColor),
            shadowElevation = 12.dp,
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    if (dashedBorder) {
                        drawRoundRect(
                            color = borderColor,
                            size = Size(size.width, size.height),
                            cornerRadius = CornerRadius(16.dp.toPx(), 16.dp.toPx()),
                            style = Stroke(
                                width = 2.4.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f),
                            ),
                        )
                    }
                },
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(DROP_DOCK_CARD_THUMB_HEIGHT_DP.dp)
                    .background(MaterialTheme.colorScheme.surfaceContainerLowest),
            ) {
                if (bmp != null) {
                    Image(
                        bitmap = bmp,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(horizontal = 10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Public,
                            contentDescription = null,
                            tint = borderColor,
                            modifier = Modifier.size(22.dp),
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = title,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
        // Result pill underneath the card
        Surface(
            shape = RoundedCornerShape(100.dp),
            color = badgeBg,
            border = BorderStroke(1.dp, borderColor.copy(alpha = 0.85f)),
            shadowElevation = 6.dp,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = badgeFg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            )
        }
    }
}
