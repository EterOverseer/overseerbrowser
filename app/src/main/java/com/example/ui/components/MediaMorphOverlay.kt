package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.zIndex
import com.example.R
import com.example.media.BrowserMediaUiState
import com.example.ui.design.LocalReducedMotion
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

const val MEDIA_MORPH_DRAG_RANGE_DP = 120f
const val MEDIA_MORPH_DURATION_MS = 340
const val MEDIA_MORPH_CIRCLE_HIDE_MS = 380
const val MEDIA_MORPH_LANDING_MS = 300
const val MEDIA_MORPH_REDUCED_FADE_MS = 120

private val MediaMorphEaseOut = CubicBezierEasing(0.0f, 0.0f, 0.2f, 1.0f)

/**
 * Real window-coordinate bounds captured via onGloballyPositioned / boundsInWindow().
 * Falls back cleanly to bar-anchored geometry only for levels not yet mounted in this session.
 */
@Stable
data class MediaMorphBounds(
    val barBoundsInWindow: Rect = Rect.Zero,
    val mediaButtonBounds: Rect = Rect.Zero,
    val deckBounds: Rect = Rect.Zero,
    val capsuleBounds: Rect = Rect.Zero,
    val circleBounds: Rect = Rect.Zero,
    val popupFrameBounds: Rect = Rect.Zero,
    val deckArtworkBounds: Rect = Rect.Zero,
    val capsuleArtworkBounds: Rect = Rect.Zero,
) {
    fun resolveLevelRect(
        level: FloatingMediaState,
        density: Float,
    ): Rect {
        return when (level) {
            FloatingMediaState.VIEW_TAB -> popupFrameBounds
            FloatingMediaState.DECK -> if (deckBounds.isUsable()) {
                deckBounds
            } else if (barBoundsInWindow.isUsable()) {
                val deckH = FLOATING_MEDIA_DECK_HEIGHT_DP * density
                Rect(
                    left = barBoundsInWindow.left,
                    top = barBoundsInWindow.top - deckH,
                    right = barBoundsInWindow.right,
                    bottom = barBoundsInWindow.top,
                )
            } else {
                Rect.Zero
            }
            FloatingMediaState.CAPSULE -> if (capsuleBounds.isUsable()) {
                capsuleBounds
            } else if (barBoundsInWindow.isUsable()) {
                val h = 64f * density
                val gap = 11f * density
                Rect(
                    left = barBoundsInWindow.left,
                    top = barBoundsInWindow.top - gap - h,
                    right = barBoundsInWindow.right,
                    bottom = barBoundsInWindow.top - gap,
                )
            } else {
                Rect.Zero
            }
            FloatingMediaState.CIRCLE -> if (circleBounds.isUsable()) {
                circleBounds
            } else if (barBoundsInWindow.isUsable() && mediaButtonBounds.isUsable()) {
                val d = 58f * density
                val centerY = barBoundsInWindow.top - 3f * density
                val centerX = mediaButtonBounds.center.x.coerceIn(
                    barBoundsInWindow.left + d / 2f,
                    (barBoundsInWindow.right - d / 2f).coerceAtLeast(barBoundsInWindow.left + d / 2f),
                )
                Rect(
                    left = centerX - d / 2f,
                    top = centerY - d / 2f,
                    right = centerX + d / 2f,
                    bottom = centerY + d / 2f,
                )
            } else {
                Rect.Zero
            }
            FloatingMediaState.HIDDEN -> mediaButtonBounds
            FloatingMediaState.NONE -> Rect.Zero
        }
    }

    fun resolveArtworkRect(
        level: FloatingMediaState,
        containerRect: Rect,
        density: Float,
    ): Rect {
        if (!containerRect.isUsable()) return Rect.Zero
        return when (level) {
            FloatingMediaState.VIEW_TAB -> containerRect
            FloatingMediaState.DECK -> if (deckArtworkBounds.isUsable()) {
                deckArtworkBounds
            } else {
                val size = 56f * density
                Rect(
                    left = containerRect.left + 14f * density,
                    top = containerRect.top + 88f * density,
                    right = containerRect.left + 14f * density + size,
                    bottom = containerRect.top + 88f * density + size,
                )
            }
            FloatingMediaState.CAPSULE -> if (capsuleArtworkBounds.isUsable()) {
                capsuleArtworkBounds
            } else {
                val size = 36f * density
                val cy = containerRect.center.y
                Rect(
                    left = containerRect.left + 16f * density,
                    top = cy - size / 2f,
                    right = containerRect.left + 16f * density + size,
                    bottom = cy + size / 2f,
                )
            }
            FloatingMediaState.CIRCLE,
            FloatingMediaState.HIDDEN,
            -> containerRect
            FloatingMediaState.NONE -> Rect.Zero
        }
    }

    private fun Rect.isUsable(): Boolean = this != Rect.Zero && width > 1f && height > 1f
}

/** Describes an active programmatic morph or finger-driven morph preview between two adjacent levels. */
data class MediaMorphState(
    val from: FloatingMediaState,
    val to: FloatingMediaState,
    val isDragging: Boolean = false,
    val dragProgress: Float = 0f,
    val snapshot: Bitmap? = null,
    val ownsSnapshot: Boolean = false,
    val startProgress: Float = 0f,
    val transitionId: Long = System.nanoTime(),
) {
    fun durationMs(): Int = when {
        (from == FloatingMediaState.CIRCLE && to == FloatingMediaState.HIDDEN) ||
            (from == FloatingMediaState.HIDDEN && to == FloatingMediaState.CIRCLE) -> MEDIA_MORPH_CIRCLE_HIDE_MS
        else -> MEDIA_MORPH_DURATION_MS
    }

    fun cornerRadiusDp(level: FloatingMediaState, rect: Rect, density: Float): Float = when (level) {
        FloatingMediaState.VIEW_TAB -> MEDIA_VIEW_FRAME_RADIUS_DP.toFloat()
        FloatingMediaState.DECK, FloatingMediaState.CAPSULE -> 28f
        FloatingMediaState.CIRCLE, FloatingMediaState.HIDDEN ->
            (minOf(rect.width, rect.height) / 2f) / density.coerceAtLeast(1f)
        FloatingMediaState.NONE -> 0f
    }
}

/**
 * Pure check deciding whether a transition between [from] and [to] should animate as a morph.
 */
fun isMorphableMediaTransition(
    from: FloatingMediaState,
    to: FloatingMediaState,
): Boolean {
    if (from == to || from == FloatingMediaState.NONE || to == FloatingMediaState.NONE) return false
    return true
}

/**
 * Computes interpolated rectangle between [start] and [end] at [fraction] in 0..1.
 */
fun lerpRect(start: Rect, end: Rect, fraction: Float): Rect = Rect(
    left = lerp(start.left, end.left, fraction),
    top = lerp(start.top, end.top, fraction),
    right = lerp(start.right, end.right, fraction),
    bottom = lerp(start.bottom, end.bottom, fraction),
)

/**
 * Arrival visual effects driven by morph completions (all no-ops under LocalReducedMotion).
 */
@Stable
class MediaMorphEffects {
    var capsuleSquashKey by mutableIntStateOf(0)
    var circleJellyKey by mutableIntStateOf(0)
    var hiddenArrivalKey by mutableIntStateOf(0)
    var navbarDipKey by mutableIntStateOf(0)

    var capsuleSquashScaleY by mutableFloatStateOf(1f)
    var circleJellyScaleX by mutableFloatStateOf(1f)
    var circleJellyScaleY by mutableFloatStateOf(1f)
    var mediaButtonBounceScale by mutableFloatStateOf(1f)
    var navbarDipOffsetPx by mutableFloatStateOf(0f)
}

/**
 * Full-screen non-touch-consuming overlay drawing:
 * 1. The morphing ghost surface + interpolated artwork + cross-fading text/controls.
 * 2. Liquid goo neck connecting the circle and navbar media button on API 31+.
 * 3. Arrival rings (3 staggered 90ms) and 3 floating music notes when Circle drops into Gone.
 */
@Composable
fun MediaMorphGhostOverlay(
    morphState: MediaMorphState?,
    bounds: MediaMorphBounds,
    mediaState: BrowserMediaUiState,
    fallbackArtwork: Bitmap?,
    effects: MediaMorphEffects,
    onMorphFinished: (MediaMorphState) -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val densityPx = density.density
    val reducedMotion = LocalReducedMotion.current
    val colorScheme = MaterialTheme.colorScheme

    val activeId = morphState?.transitionId
    val animProgress = remember(activeId) { Animatable(morphState?.startProgress ?: 0f) }

    // Programmatic morph progression (skipped during live finger dragging)
    LaunchedEffect(activeId, morphState?.isDragging, reducedMotion) {
        val current = morphState ?: return@LaunchedEffect
        if (current.isDragging) return@LaunchedEffect
        val fromRect = bounds.resolveLevelRect(current.from, densityPx)
        val toRect = bounds.resolveLevelRect(current.to, densityPx)
        if (fromRect == Rect.Zero || toRect == Rect.Zero) {
            onMorphFinished(current)
            return@LaunchedEffect
        }
        val duration = if (reducedMotion) MEDIA_MORPH_REDUCED_FADE_MS else current.durationMs()
        val easing = if (reducedMotion) {
            FastOutSlowInEasing
        } else if (
            (current.from == FloatingMediaState.CIRCLE && current.to == FloatingMediaState.HIDDEN) ||
            (current.from == FloatingMediaState.HIDDEN && current.to == FloatingMediaState.CIRCLE)
        ) {
            FastOutSlowInEasing
        } else {
            MediaMorphEaseOut
        }
        val startVal = current.startProgress.coerceIn(0f, 1f)
        animProgress.snapTo(startVal)
        val remainingMs = ((1f - startVal) * duration).roundToInt().coerceAtLeast(1)
        animProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = remainingMs, easing = easing),
        )
        onMorphFinished(current)
    }

    // Arrival effects (rings + floating music notes + button bounce) for Circle -> Gone
    val ring1 = remember { Animatable(0f) }
    val ring2 = remember { Animatable(0f) }
    val ring3 = remember { Animatable(0f) }
    val notesProgress = remember { Animatable(0f) }
    val arrivalKey = effects.hiddenArrivalKey
    var showArrivalBurst by remember { mutableStateOf(false) }
    var arrivalCenter by remember { mutableStateOf(Offset.Zero) }

    LaunchedEffect(arrivalKey, reducedMotion) {
        if (arrivalKey <= 0 || reducedMotion) {
            showArrivalBurst = false
            effects.mediaButtonBounceScale = 1f
            return@LaunchedEffect
        }
        val center = bounds.mediaButtonBounds.center
        if (center == Offset.Zero) return@LaunchedEffect
        arrivalCenter = center
        showArrivalBurst = true
        ring1.snapTo(0f)
        ring2.snapTo(0f)
        ring3.snapTo(0f)
        notesProgress.snapTo(0f)

        val bounceJob = launch {
            val anim = Animatable(1f)
            anim.animateTo(1.24f, tween(95, easing = MediaMorphEaseOut)) {
                effects.mediaButtonBounceScale = value
            }
            anim.animateTo(0.92f, tween(95, easing = FastOutSlowInEasing)) {
                effects.mediaButtonBounceScale = value
            }
            anim.animateTo(1f, tween(110, easing = FastOutSlowInEasing)) {
                effects.mediaButtonBounceScale = value
            }
            effects.mediaButtonBounceScale = 1f
        }
        val notesJob = launch {
            notesProgress.animateTo(1f, tween(durationMillis = 760, easing = MediaMorphEaseOut))
        }
        val r1Job = launch {
            ring1.animateTo(1f, tween(durationMillis = 480, easing = MediaMorphEaseOut))
        }
        val r2Job = launch {
            delay(90L)
            ring2.animateTo(1f, tween(durationMillis = 480, easing = MediaMorphEaseOut))
        }
        val r3Job = launch {
            delay(180L)
            ring3.animateTo(1f, tween(durationMillis = 480, easing = MediaMorphEaseOut))
        }
        bounceJob.join()
        r1Job.join()
        r2Job.join()
        r3Job.join()
        notesJob.join()
        showArrivalBurst = false
    }

    // Capsule landing squash: scaleY 0.84 -> 1.08 -> 1 (300ms)
    LaunchedEffect(effects.capsuleSquashKey, reducedMotion) {
        if (effects.capsuleSquashKey <= 0 || reducedMotion) {
            effects.capsuleSquashScaleY = 1f
            return@LaunchedEffect
        }
        val anim = Animatable(0.84f)
        effects.capsuleSquashScaleY = 0.84f
        anim.animateTo(1.08f, tween(durationMillis = 150, easing = MediaMorphEaseOut)) {
            effects.capsuleSquashScaleY = value
        }
        anim.animateTo(1f, tween(durationMillis = 150, easing = FastOutSlowInEasing)) {
            effects.capsuleSquashScaleY = value
        }
        effects.capsuleSquashScaleY = 1f
    }

    // Navbar 5dp dip on Deck -> Capsule landing
    val dipPx = with(density) { 5.dp.toPx() }
    LaunchedEffect(effects.navbarDipKey, reducedMotion) {
        if (effects.navbarDipKey <= 0 || reducedMotion) {
            effects.navbarDipOffsetPx = 0f
            return@LaunchedEffect
        }
        val anim = Animatable(0f)
        anim.animateTo(dipPx, tween(durationMillis = 110, easing = MediaMorphEaseOut)) {
            effects.navbarDipOffsetPx = value
        }
        anim.animateTo(0f, tween(durationMillis = 180, easing = FastOutSlowInEasing)) {
            effects.navbarDipOffsetPx = value
        }
        effects.navbarDipOffsetPx = 0f
    }

    // Circle landing jelly pop: (1.25, 0.8) -> (0.88, 1.14) -> (1, 1)
    LaunchedEffect(effects.circleJellyKey, reducedMotion) {
        if (effects.circleJellyKey <= 0 || reducedMotion) {
            effects.circleJellyScaleX = 1f
            effects.circleJellyScaleY = 1f
            return@LaunchedEffect
        }
        val sx = Animatable(1.25f)
        val sy = Animatable(0.8f)
        effects.circleJellyScaleX = 1.25f
        effects.circleJellyScaleY = 0.8f
        val j1 = launch {
            sx.animateTo(0.88f, tween(120, easing = MediaMorphEaseOut)) { effects.circleJellyScaleX = value }
            sx.animateTo(1f, tween(160, easing = FastOutSlowInEasing)) { effects.circleJellyScaleX = value }
            effects.circleJellyScaleX = 1f
        }
        val j2 = launch {
            sy.animateTo(1.14f, tween(120, easing = MediaMorphEaseOut)) { effects.circleJellyScaleY = value }
            sy.animateTo(1f, tween(160, easing = FastOutSlowInEasing)) { effects.circleJellyScaleY = value }
            effects.circleJellyScaleY = 1f
        }
        j1.join()
        j2.join()
    }

    val gooEffect = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val blur = RenderEffect.createBlurEffect(18f, 18f, Shader.TileMode.CLAMP)
            val matrix = ColorMatrix(
                floatArrayOf(
                    1f, 0f, 0f, 0f, 0f,
                    0f, 1f, 0f, 0f, 0f,
                    0f, 0f, 1f, 0f, 0f,
                    0f, 0f, 0f, 18f, -1800f,
                ),
            )
            val threshold = RenderEffect.createColorFilterEffect(ColorMatrixColorFilter(matrix))
            RenderEffect.createChainEffect(threshold, blur).asComposeRenderEffect()
        } else {
            null
        }
    }

    if (morphState == null && !showArrivalBurst) return

    Box(
        modifier = modifier
            .fillMaxSize()
            .zIndex(45f)
            .testTag("media_morph_overlay"),
    ) {
        // Arrival rings & 3 floating music notes after Circle -> Gone
        if (showArrivalBurst && arrivalCenter != Offset.Zero) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val rings = floatArrayOf(ring1.value, ring2.value, ring3.value)
                val baseR = 16.dp.toPx()
                val maxR = 46.dp.toPx()
                for (rp in rings) {
                    if (rp in 0.01f..0.99f) {
                        val r = lerp(baseR, maxR, rp)
                        val alpha = (1f - rp) * 0.68f
                        drawCircle(
                            color = colorScheme.primary.copy(alpha = alpha),
                            radius = r,
                            center = arrivalCenter,
                            style = Stroke(width = 2.5.dp.toPx() * (1f - rp * 0.45f)),
                        )
                    }
                }
            }
            val np = notesProgress.value.coerceIn(0f, 1f)
            val noteOffsetsX = floatArrayOf(-18f, 2f, 20f)
            val noteMaxRiseDp = floatArrayOf(46f, 58f, 40f)
            for (i in 0..2) {
                val localP = ((np - i * 0.08f) / 0.84f).coerceIn(0f, 1f)
                if (localP > 0f && localP < 1f) {
                    val swayX = sin(localP * PI * 2f + i).toFloat() * 6f
                    val xPx = arrivalCenter.x + with(density) { (noteOffsetsX[i] + swayX).dp.toPx() }
                    val yPx = arrivalCenter.y - with(density) { (10f + noteMaxRiseDp[i] * localP).dp.toPx() }
                    val alpha = if (localP < 0.2f) localP / 0.2f else 1f - ((localP - 0.2f) / 0.8f)
                    Icon(
                        imageVector = Icons.Rounded.MusicNote,
                        contentDescription = null,
                        tint = colorScheme.primary,
                        modifier = Modifier
                            .offset { IntOffset((xPx - 8.dp.toPx()).roundToInt(), (yPx - 8.dp.toPx()).roundToInt()) }
                            .size(16.dp)
                            .graphicsLayer {
                                this.alpha = alpha.coerceIn(0f, 1f)
                                rotationZ = (i - 1) * 18f + swayX * 1.4f
                            },
                    )
                }
            }
        }

        // Morphing ghost surface + artwork
        if (morphState != null) {
            val fromRect = bounds.resolveLevelRect(morphState.from, densityPx)
            val toRect = bounds.resolveLevelRect(morphState.to, densityPx)
            if (fromRect != Rect.Zero && toRect != Rect.Zero) {
                val rawProgress = if (morphState.isDragging) {
                    morphState.dragProgress.coerceIn(0f, 1f)
                } else {
                    animProgress.value.coerceIn(0f, 1f)
                }

                val isCircleHidePair =
                    (morphState.from == FloatingMediaState.CIRCLE && morphState.to == FloatingMediaState.HIDDEN) ||
                        (morphState.from == FloatingMediaState.HIDDEN && morphState.to == FloatingMediaState.CIRCLE)

                val currentRect = lerpRect(fromRect, toRect, rawProgress)
                val fromCorner = morphState.cornerRadiusDp(morphState.from, fromRect, densityPx)
                val toCorner = morphState.cornerRadiusDp(morphState.to, toRect, densityPx)
                val cornerDp = lerp(fromCorner, toCorner, rawProgress).coerceAtLeast(0f).dp
                val artFrom = bounds.resolveArtworkRect(morphState.from, fromRect, densityPx)
                val artTo = bounds.resolveArtworkRect(morphState.to, toRect, densityPx)
                val artRect = lerpRect(artFrom, artTo, rawProgress)

                val displayBmp = morphState.snapshot ?: fallbackArtwork ?: mediaState.artworkBitmap
                val outAlpha = (1f - rawProgress / 0.4f).coerceIn(0f, 1f)
                val inAlpha = ((rawProgress - 0.6f) / 0.4f).coerceIn(0f, 1f)
                val isGoingDown = morphState.to.level < morphState.from.level
                val circleFade = if (isCircleHidePair && !reducedMotion) {
                    if (isGoingDown) {
                        if (gooEffect != null) 1f - (rawProgress * 0.55f) else 1f - rawProgress
                    } else {
                        if (gooEffect != null) 0.45f + rawProgress * 0.55f else rawProgress
                    }
                } else {
                    1f
                }

                // Liquid goo neck behind sharp ghost (API 31+ only) for Circle <-> Gone
                if (isCircleHidePair && gooEffect != null && !reducedMotion && rawProgress in 0.04f..0.94f) {
                    val neckAnchor = bounds.mediaButtonBounds.center
                    val circleCenter = currentRect.center
                    val neckStrength = sin(rawProgress * PI).toFloat().coerceIn(0f, 1f)
                    if (neckAnchor != Offset.Zero) {
                        Canvas(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer { renderEffect = gooEffect },
                        ) {
                            val r1 = (minOf(currentRect.width, currentRect.height) / 2f).coerceAtLeast(8f)
                            val r2 = lerp(10.dp.toPx(), 18.dp.toPx(), neckStrength)
                            drawCircle(
                                color = colorScheme.primary.copy(alpha = 0.9f),
                                radius = r1 * 0.85f,
                                center = circleCenter,
                            )
                            drawCircle(
                                color = colorScheme.primary.copy(alpha = 0.9f),
                                radius = r2,
                                center = neckAnchor,
                            )
                            val mid = Offset(
                                x = (circleCenter.x + neckAnchor.x) / 2f,
                                y = (circleCenter.y + neckAnchor.y) / 2f,
                            )
                            drawCircle(
                                color = colorScheme.primary.copy(alpha = 0.85f),
                                radius = lerp(6.dp.toPx(), 14.dp.toPx(), neckStrength),
                                center = mid,
                            )
                        }
                    }
                }

                // Main ghost container surface (single family theme roles)
                if (reducedMotion) {
                    // Reduced motion: simple 120ms cross-fade surface, no resize morphing
                    Box(
                        modifier = Modifier
                            .offset { IntOffset(toRect.left.roundToInt(), toRect.top.roundToInt()) }
                            .size(
                                width = with(density) { toRect.width.toDp() },
                                height = with(density) { toRect.height.toDp() },
                            )
                            .graphicsLayer { alpha = rawProgress }
                            .clip(RoundedCornerShape(toCorner.dp))
                            .background(colorScheme.surfaceContainerHigh)
                            .border(1.dp, colorScheme.outlineVariant, RoundedCornerShape(toCorner.dp)),
                    )
                } else {
                    val ghostShape = RoundedCornerShape(cornerDp)
                    val safeW = with(density) { currentRect.width.coerceAtLeast(1f).toDp() }
                    val safeH = with(density) { currentRect.height.coerceAtLeast(1f).toDp() }
                    val surfaceAlpha = if (isCircleHidePair) circleFade else 1f
                    val useViewSnapshotFull =
                        (morphState.from == FloatingMediaState.VIEW_TAB && morphState.to == FloatingMediaState.DECK) ||
                            (morphState.from == FloatingMediaState.DECK && morphState.to == FloatingMediaState.VIEW_TAB)

                    Box(
                        modifier = Modifier
                            .offset {
                                IntOffset(
                                    x = currentRect.left.roundToInt(),
                                    y = currentRect.top.roundToInt(),
                                )
                            }
                            .size(width = safeW, height = safeH)
                            .graphicsLayer {
                                alpha = surfaceAlpha
                                if (isCircleHidePair && isGoingDown) {
                                    val s = lerp(1f, 0.58f, rawProgress)
                                    scaleX = s
                                    scaleY = s
                                }
                            }
                            .shadow(elevation = 6.dp, shape = ghostShape, clip = false)
                            .clip(ghostShape)
                            .background(colorScheme.surfaceContainerHigh)
                            .border(1.dp, colorScheme.outlineVariant, ghostShape)
                            .testTag("media_morph_ghost"),
                    ) {
                        // Cross-fade outgoing / incoming simplified content (never recomposes MainActivity)
                        if (outAlpha > 0.01f && !useViewSnapshotFull) {
                            GhostLevelChrome(
                                level = morphState.from,
                                mediaState = mediaState,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer { alpha = outAlpha },
                            )
                        }
                        if (inAlpha > 0.01f && !useViewSnapshotFull) {
                            GhostLevelChrome(
                                level = morphState.to,
                                mediaState = mediaState,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer { alpha = inAlpha },
                            )
                        }
                    }

                    // Interpolated artwork (or page snapshot for Expanded <-> Deck)
                    if (artRect.width > 2f && artRect.height > 2f && !isCircleHidePair) {
                        val artShape = if (
                            (morphState.from == FloatingMediaState.VIEW_TAB || morphState.to == FloatingMediaState.VIEW_TAB) &&
                            useViewSnapshotFull
                        ) {
                            val r = if (morphState.from == FloatingMediaState.VIEW_TAB) {
                                lerp(MEDIA_VIEW_FRAME_RADIUS_DP.toFloat(), 28f, rawProgress)
                            } else {
                                lerp(28f, MEDIA_VIEW_FRAME_RADIUS_DP.toFloat(), rawProgress)
                            }
                            RoundedCornerShape(r.dp)
                        } else {
                            CircleShape
                        }
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .offset {
                                    IntOffset(
                                        x = artRect.left.roundToInt(),
                                        y = artRect.top.roundToInt(),
                                    )
                                }
                                .size(
                                    width = with(density) { artRect.width.toDp() },
                                    height = with(density) { artRect.height.toDp() },
                                )
                                .graphicsLayer {
                                    alpha = if (useViewSnapshotFull) {
                                        if (morphState.from == FloatingMediaState.VIEW_TAB) {
                                            (1f - rawProgress * 0.25f).coerceIn(0f, 1f)
                                        } else {
                                            (0.75f + rawProgress * 0.25f).coerceIn(0f, 1f)
                                        }
                                    } else {
                                        1f
                                    }
                                }
                                .clip(artShape)
                                .background(colorScheme.surfaceContainerHighest)
                                .border(1.dp, colorScheme.outlineVariant, artShape),
                        ) {
                            if (displayBmp != null && !displayBmp.isRecycled) {
                                Image(
                                    bitmap = displayBmp.asImageBitmap(),
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.MusicNote,
                                    contentDescription = null,
                                    tint = colorScheme.primary,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }
                    }

                    // Show artwork cleanly inside the shrinking circle for Circle <-> Gone
                    if (isCircleHidePair && displayBmp != null && !displayBmp.isRecycled) {
                        Box(
                            modifier = Modifier
                                .offset {
                                    IntOffset(
                                        x = currentRect.left.roundToInt(),
                                        y = currentRect.top.roundToInt(),
                                    )
                                }
                                .size(width = safeW, height = safeH)
                                .graphicsLayer {
                                    alpha = (surfaceAlpha * 0.85f).coerceIn(0f, 1f)
                                    val s = if (isGoingDown) lerp(1f, 0.58f, rawProgress) else lerp(0.58f, 1f, rawProgress)
                                    scaleX = s
                                    scaleY = s
                                }
                                .clip(CircleShape),
                        ) {
                            Image(
                                bitmap = displayBmp.asImageBitmap(),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GhostLevelChrome(
    level: FloatingMediaState,
    mediaState: BrowserMediaUiState,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val title = mediaState.title.ifBlank { stringResource(R.string.media_player_title) }
    when (level) {
        FloatingMediaState.DECK -> {
            Column(
                modifier = modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .width(36.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(colorScheme.onSurfaceVariant.copy(alpha = 0.42f)),
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 68.dp),
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(colorScheme.primary),
                    ) {
                        Icon(
                            imageVector = if (mediaState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            tint = colorScheme.onPrimary,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
            }
        }
        FloatingMediaState.CAPSULE -> {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = modifier.padding(horizontal = 16.dp),
            ) {
                Spacer(modifier = Modifier.width(46.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    imageVector = if (mediaState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = colorScheme.primary,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
        FloatingMediaState.CIRCLE -> {
            Box(contentAlignment = Alignment.Center, modifier = modifier) {
                Icon(
                    imageVector = Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = colorScheme.primary,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
        else -> Unit
    }
}

/**
 * Computes normalized finger drag progress (0..1) relative to [MEDIA_MORPH_DRAG_RANGE_DP].
 */
fun computeMediaDragProgress(dragDistancePx: Float, densityPx: Float): Float {
    val rangePx = (MEDIA_MORPH_DRAG_RANGE_DP * densityPx).coerceAtLeast(1f)
    return (abs(dragDistancePx) / rangePx).coerceIn(0f, 1f)
}
