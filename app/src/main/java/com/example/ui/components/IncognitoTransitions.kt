package com.example.ui.components

import android.animation.ValueAnimator
import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.browser.IncognitoGhostIcon
import com.example.data.db.TabEntity
import com.example.ui.design.LocalReducedMotion
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

const val HOME_MODE_DROP_MAGNET_RADIUS_DP = 52f
const val HOME_MODE_DROP_RING_SIZE_DP = 68f

/**
 * Centralized durations for the "Eye Dive" mode switch transition (~2.15s total).
 */
object EyeDiveDurations {
    const val TV_OFF_MS = 450
    const val GLASS_BREAK_MS = 640
    const val DIVE_TOTAL_MS = 1250
    const val TV_ON_MS = 450
    const val TOTAL_MS = TV_OFF_MS + DIVE_TOTAL_MS + TV_ON_MS // 2150ms
    const val REDUCED_FADE_IN_MS = 120
    const val REDUCED_FADE_OUT_MS = 140

    const val GLASS_COLS = 5
    const val GLASS_ROWS = 8
    const val IRIS_FIBRE_COUNT = 150
    const val IRIS_RING_COUNT = 4
    const val MANGA_PAGE_COUNT = 11
}

private data class EyeGlassTriangle(
    val p0: Offset,
    val p1: Offset,
    val p2: Offset,
    val centroid: Offset,
    /** 0 at screen edges -> 1 at center so cracks & fall-off start from edges inward. */
    val edgeOrder: Float,
    val spinDeg: Float,
    val driftX: Float,
    val driftY: Float,
)

private data class EyeIrisFibre(
    val angleRad: Float,
    val curveAmp: Float,
    val startDelay: Float,
    val speedMul: Float,
    val widthDp: Float,
    val alpha: Float,
    val accentTint: Boolean,
)

private data class EyeIrisRing(
    val baseRadiusFrac: Float,
    val strokeDp: Float,
    val dashOn: Float,
    val dashOff: Float,
    val dir: Float,
    val speedDeg: Float,
)

private data class EyeMangaPage(
    val angleRad: Float,
    val startDelay: Float,
    val speedMul: Float,
    val spinDeg: Float,
    val aspect: Float,
    val splitHorizontal: Boolean,
    val splitRatio: Float,
    val secondSplitRatio: Float,
)

private class EyeDiveGeometry(seed: Long) {
    val triangles: List<EyeGlassTriangle>
    val fibres: List<EyeIrisFibre>
    val rings: List<EyeIrisRing>
    val mangaPages: List<EyeMangaPage>

    init {
        val rng = Random(seed)
        val cols = EyeDiveDurations.GLASS_COLS
        val rows = EyeDiveDurations.GLASS_ROWS

        // Jittered grid vertices in normalized [0..1] space (edges pinned cleanly).
        val grid = Array(rows + 1) { r ->
            Array(cols + 1) { c ->
                val baseX = c.toFloat() / cols
                val baseY = r.toFloat() / rows
                val jx = if (c == 0 || c == cols) 0f else (rng.nextFloat() - 0.5f) * (0.42f / cols)
                val jy = if (r == 0 || r == rows) 0f else (rng.nextFloat() - 0.5f) * (0.42f / rows)
                Offset((baseX + jx).coerceIn(0f, 1f), (baseY + jy).coerceIn(0f, 1f))
            }
        }

        val tris = ArrayList<EyeGlassTriangle>(cols * rows * 2)
        fun addTri(a: Offset, b: Offset, c: Offset) {
            val cx = (a.x + b.x + c.x) / 3f
            val cy = (a.y + b.y + c.y) / 3f
            val dx = cx - 0.5f
            val dy = cy - 0.5f
            val distFromCenter = hypot(dx.toDouble(), dy.toDouble()).toFloat() / 0.7071f
            // Edges have lower edgeOrder (crack & drop first); center drops last.
            val edgeOrder = (1f - distFromCenter).coerceIn(0f, 1f) * 0.78f + rng.nextFloat() * 0.14f
            tris.add(
                EyeGlassTriangle(
                    p0 = a,
                    p1 = b,
                    p2 = c,
                    centroid = Offset(cx, cy),
                    edgeOrder = edgeOrder.coerceIn(0f, 0.92f),
                    spinDeg = (rng.nextFloat() - 0.5f) * 140f,
                    driftX = dx * (0.55f + rng.nextFloat() * 0.65f),
                    driftY = dy * (0.55f + rng.nextFloat() * 0.65f) + 0.12f,
                ),
            )
        }
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val tl = grid[r][c]
                val tr = grid[r][c + 1]
                val bl = grid[r + 1][c]
                val br = grid[r + 1][c + 1]
                if (rng.nextBoolean()) {
                    addTri(tl, tr, br)
                    addTri(tl, br, bl)
                } else {
                    addTri(tl, tr, bl)
                    addTri(tr, br, bl)
                }
            }
        }
        triangles = tris

        fibres = List(EyeDiveDurations.IRIS_FIBRE_COUNT) { idx ->
            EyeIrisFibre(
                angleRad = (idx.toFloat() / EyeDiveDurations.IRIS_FIBRE_COUNT) * 2f * PI.toFloat() +
                    (rng.nextFloat() - 0.5f) * 0.08f,
                curveAmp = (rng.nextFloat() - 0.5f) * 0.45f,
                startDelay = rng.nextFloat() * 0.42f,
                speedMul = 0.75f + rng.nextFloat() * 0.75f,
                widthDp = 0.9f + rng.nextFloat() * 2.1f,
                alpha = 0.35f + rng.nextFloat() * 0.65f,
                accentTint = rng.nextFloat() < 0.72f,
            )
        }

        rings = listOf(
            EyeIrisRing(0.18f, 3.0f, 34f, 20f, 1f, 140f),
            EyeIrisRing(0.30f, 2.2f, 24f, 28f, -1f, 195f),
            EyeIrisRing(0.44f, 3.6f, 44f, 22f, 1f, 115f),
            EyeIrisRing(0.58f, 1.8f, 18f, 26f, -1f, 230f),
        )

        mangaPages = List(EyeDiveDurations.MANGA_PAGE_COUNT) { idx ->
            EyeMangaPage(
                angleRad = (idx.toFloat() / EyeDiveDurations.MANGA_PAGE_COUNT) * 2f * PI.toFloat() +
                    (rng.nextFloat() - 0.5f) * 0.35f,
                startDelay = (idx.toFloat() / EyeDiveDurations.MANGA_PAGE_COUNT) * 0.45f,
                speedMul = 0.85f + rng.nextFloat() * 0.5f,
                spinDeg = (if (rng.nextBoolean()) 1f else -1f) * (70f + rng.nextFloat() * 140f),
                aspect = 0.70f,
                splitHorizontal = rng.nextBoolean(),
                splitRatio = 0.35f + rng.nextFloat() * 0.30f,
                secondSplitRatio = 0.35f + rng.nextFloat() * 0.30f,
            )
        }
    }
}

fun isWithinHomeModeDropZone(
    pointer: Offset,
    targetCenter: Offset,
    magnetRadiusPx: Float,
): Boolean {
    if (targetCenter == Offset.Zero) return false
    val dx = pointer.x - targetCenter.x
    val dy = pointer.y - targetCenter.y
    return hypot(dx.toDouble(), dy.toDouble()).toFloat() <= magnetRadiusPx
}

/**
 * Active Eye Dive mode-switch transition request (kept under existing name for caller compatibility).
 */
data class BlackHoleTransitionState(
    val id: Long,
    val targetIncognito: Boolean,
    val oldSnapshot: Bitmap?,
    val fallbackBgColor: Color,
    val accentColor: Color,
)

/**
 * Full-screen "Eye Dive" mode-switch transition (~2.15s total):
 * 1) TV off (450ms): old snapshot squashes vertically into a bright horizontal line, then collapses to center.
 * 2) Glass breaks from edges (640ms): 5x8 jittered triangles crack with accent glow edge-first, then fall off.
 * 3) Eye dive (1250ms under step 2): radial iris bg, ~150 curved fibres, 4 counter-rotating dashed rings,
 *    ~11 flying manga pages, black pupil with white glint swallowing screen in last 28%.
 * 4) Switch mode while fully black.
 * 5) TV on (450ms): destination-accent line opens center->width, new screen unfolds with slight overshoot.
 *
 * Keeps snapshot capture/fallback, input blocking, Back blocking, background lifecycle safety,
 * single-commit guarantee, reduced-motion crossfade, and bitmap recycling.
 */
@Composable
fun BlackHoleModeTransitionOverlay(
    transition: BlackHoleTransitionState?,
    onCommitSwitch: (Boolean) -> Unit,
    onFinished: (BlackHoleTransitionState) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (transition == null) return

    val reducedMotion = LocalReducedMotion.current
    val systemAnimatorsEnabled = remember(transition.id) {
        runCatching { ValueAnimator.areAnimatorsEnabled() }.getOrDefault(true)
    }
    val useReduced = reducedMotion || !systemAnimatorsEnabled

    val totalMs = EyeDiveDurations.TOTAL_MS.toFloat()
    val tvOffEnd = EyeDiveDurations.TV_OFF_MS / totalMs
    val diveEnd = (EyeDiveDurations.TV_OFF_MS + EyeDiveDurations.DIVE_TOTAL_MS) / totalMs
    val glassFracOfDive = EyeDiveDurations.GLASS_BREAK_MS.toFloat() / EyeDiveDurations.DIVE_TOTAL_MS.toFloat()

    val progress = remember(transition.id) { Animatable(0f) }
    var committed by remember(transition.id) { mutableStateOf(false) }
    var finished by remember(transition.id) { mutableStateOf(false) }

    val latestCommit by rememberUpdatedState(onCommitSwitch)
    val latestFinish by rememberUpdatedState(onFinished)

    fun commitOnce() {
        if (!committed) {
            committed = true
            latestCommit(transition.targetIncognito)
        }
    }

    fun finishOnce() {
        if (!finished) {
            finished = true
            latestFinish(transition)
        }
    }

    // Back press does nothing while the transition is running.
    BackHandler(enabled = true) { }

    // If app goes to background mid-run, finish cleanly with mode switched at most once.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, transition.id) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                commitOnce()
                finishOnce()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(transition.id, useReduced) {
        if (useReduced) {
            progress.animateTo(
                0.5f,
                tween(durationMillis = EyeDiveDurations.REDUCED_FADE_IN_MS, easing = FastOutSlowInEasing),
            )
            commitOnce()
            progress.animateTo(
                1f,
                tween(durationMillis = EyeDiveDurations.REDUCED_FADE_OUT_MS, easing = FastOutSlowInEasing),
            )
        } else {
            // 1) TV off (450ms)
            progress.animateTo(
                tvOffEnd,
                tween(durationMillis = EyeDiveDurations.TV_OFF_MS, easing = FastOutSlowInEasing),
            )
            // 2 + 3) Shattered glass + Eye dive (1250ms total)
            progress.animateTo(
                diveEnd,
                tween(durationMillis = EyeDiveDurations.DIVE_TOTAL_MS, easing = LinearEasing),
            )
            // 4) Switch mode while fully black
            commitOnce()
            // 5) TV on (450ms)
            progress.animateTo(
                1f,
                tween(durationMillis = EyeDiveDurations.TV_ON_MS, easing = FastOutSlowInEasing),
            )
        }
        finishOnce()
    }

    val p = progress.value
    val accent = if (transition.targetIncognito) Color(0xFF8AA1BC) else transition.accentColor
    val geometry = remember(transition.id) { EyeDiveGeometry(transition.id) }
    val reusablePath = remember(transition.id) { Path() }
    val oldBmp = remember(transition.id, transition.oldSnapshot) {
        transition.oldSnapshot?.takeIf { !it.isRecycled }?.let {
            runCatching { it.asImageBitmap() }.getOrNull()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .zIndex(120f)
            // Consume all touches during the transition so rapid taps cannot corrupt state.
            .pointerInput(transition.id) {
                awaitEachGesture {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        event.changes.forEach { it.consume() }
                        if (event.changes.all { !it.pressed }) break
                    }
                }
            }
            .testTag("black_hole_transition_overlay"),
    ) {
        if (useReduced) {
            val fadeAlpha = if (p < 0.5f) p * 2f else (1f - p) * 2f
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = fadeAlpha.coerceIn(0f, 1f))),
            )
        } else if (p < tvOffEnd) {
            // STEP 1: TV OFF (450ms)
            val t = (p / tvOffEnd).coerceIn(0f, 1f)
            val squashT = (t / 0.68f).coerceIn(0f, 1f)
            val shrinkLineT = ((t - 0.68f) / 0.32f).coerceIn(0f, 1f)
            val scaleY = (1f - squashT * 0.985f).coerceAtLeast(0.012f)
            val scaleX = (1f - shrinkLineT * 0.96f).coerceAtLeast(0.02f)

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            this.scaleX = scaleX
                            this.scaleY = scaleY
                            alpha = (1f - shrinkLineT * 0.65f).coerceIn(0f, 1f)
                        },
                ) {
                    if (oldBmp != null) {
                        Image(
                            bitmap = oldBmp,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(transition.fallbackBgColor),
                        )
                    }
                    // Brighten into white/accent CRT line as it squashes.
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.White.copy(alpha = (squashT * 0.92f).coerceIn(0f, 0.95f))),
                    )
                }

                // Crisp horizontal glowing CRT line
                if (squashT > 0.55f) {
                    val lineAlpha = ((squashT - 0.55f) / 0.45f * (1f - shrinkLineT * 0.4f)).coerceIn(0f, 1f)
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .fillMaxSize()
                            .graphicsLayer {
                                this.scaleX = scaleX
                                this.scaleY = (0.016f * (1f - shrinkLineT * 0.5f)).coerceAtLeast(0.006f)
                            }
                            .background(Color.White.copy(alpha = lineAlpha)),
                    )
                }
            }
        } else if (p < diveEnd) {
            // STEP 2 & 3: EYE DIVE underneath + 5x8 edge-first GLASS BREAK on top (~1250ms)
            val diveT = ((p - tvOffEnd) / (diveEnd - tvOffEnd)).coerceIn(0f, 1f)
            val glassT = (diveT / glassFracOfDive).coerceIn(0f, 1f)
            val swallowT = ((diveT - 0.72f) / 0.28f).coerceIn(0f, 1f)

            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val center = Offset(w / 2f, h / 2f)
                val maxR = hypot(w.toDouble(), h.toDouble()).toFloat() * 0.56f

                // Radial iris background: black centre, accent ring, black outside.
                drawRect(color = Color.Black)
                drawCircle(
                    brush = Brush.radialGradient(
                        colorStops = arrayOf(
                            0.00f to Color.Black,
                            0.18f to Color.Black,
                            0.42f to accent.copy(alpha = 0.85f * (1f - swallowT * 0.6f)),
                            0.62f to accent.copy(alpha = 0.32f * (1f - swallowT * 0.8f)),
                            0.85f to Color.Black,
                            1.00f to Color.Black,
                        ),
                        center = center,
                        radius = maxR * (0.72f + diveT * 0.42f),
                    ),
                    radius = maxR * 1.15f,
                    center = center,
                )

                // ~150 curved iris fibres streaming outward and accelerating.
                val fibreBaseStroke = 1.dp.toPx()
                for (f in geometry.fibres) {
                    val lt = ((diveT - f.startDelay) / (1f - f.startDelay)).coerceIn(0f, 1f)
                    if (lt <= 0f) continue
                    val accel = lt * lt * f.speedMul
                    val rStart = maxR * (0.06f + accel * 0.68f)
                    val rEnd = rStart + maxR * (0.14f + accel * 0.22f)
                    val a = f.angleRad + lt * 0.14f
                    val cosA = cos(a)
                    val sinA = sin(a)
                    val midR = (rStart + rEnd) * 0.5f
                    val perpAngle = a + PI.toFloat() * 0.5f
                    val ctrlOffset = maxR * f.curveAmp * 0.12f * (0.3f + lt)
                    reusablePath.reset()
                    reusablePath.moveTo(center.x + cosA * rStart, center.y + sinA * rStart)
                    reusablePath.quadraticTo(
                        center.x + cosA * midR + cos(perpAngle) * ctrlOffset,
                        center.y + sinA * midR + sin(perpAngle) * ctrlOffset,
                        center.x + cosA * rEnd,
                        center.y + sinA * rEnd,
                    )
                    val fibreAlpha = (f.alpha * sin(lt * PI.toFloat()) * (1f - swallowT * 0.85f)).coerceIn(0f, 1f)
                    if (fibreAlpha > 0.02f) {
                        drawPath(
                            path = reusablePath,
                            color = (if (f.accentTint) accent else Color.White).copy(alpha = fibreAlpha),
                            style = Stroke(width = fibreBaseStroke * f.widthDp, cap = StrokeCap.Round),
                        )
                    }
                }

                // 4 broken (dashed) iris rings growing & counter-rotating.
                for (ring in geometry.rings) {
                    val ringR = maxR * (ring.baseRadiusFrac + diveT * 0.58f)
                    val ringAlpha = ((1f - swallowT) * 0.72f).coerceIn(0f, 1f)
                    rotate(degrees = ring.dir * ring.speedDeg * diveT, pivot = center) {
                        drawCircle(
                            color = accent.copy(alpha = ringAlpha),
                            radius = ringR,
                            center = center,
                            style = Stroke(
                                width = ring.strokeDp.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(ring.dashOn, ring.dashOff), 0f),
                                cap = StrokeCap.Round,
                            ),
                        )
                    }
                }

                // ~11 small manga pages flying out of the pupil, growing and rotating.
                val inkColor = Color(0xFF141414)
                for (page in geometry.mangaPages) {
                    val lt = ((diveT - page.startDelay) / (1f - page.startDelay)).coerceIn(0f, 1f)
                    if (lt <= 0f || lt >= 1f) continue
                    val accel = lt * lt * page.speedMul
                    val dist = maxR * (0.04f + accel * 0.92f)
                    val px = center.x + cos(page.angleRad) * dist
                    val py = center.y + sin(page.angleRad) * dist
                    val pw = (14.dp.toPx() + 62.dp.toPx() * accel)
                    val ph = pw / page.aspect
                    val pageAlpha = (sin(lt * PI.toFloat()) * 1.15f * (1f - swallowT)).coerceIn(0f, 1f)
                    if (pageAlpha > 0.04f) {
                        rotate(degrees = page.spinDeg * lt, pivot = Offset(px, py)) {
                            val left = px - pw / 2f
                            val top = py - ph / 2f
                            drawRect(
                                color = Color.White.copy(alpha = pageAlpha),
                                topLeft = Offset(left, top),
                                size = Size(pw, ph),
                            )
                            drawRect(
                                color = inkColor.copy(alpha = pageAlpha),
                                topLeft = Offset(left, top),
                                size = Size(pw, ph),
                                style = Stroke(width = 1.6.dp.toPx()),
                            )
                            val inset = pw * 0.1f
                            if (page.splitHorizontal) {
                                val sy = top + ph * page.splitRatio
                                drawLine(
                                    color = inkColor.copy(alpha = pageAlpha),
                                    start = Offset(left + inset, sy),
                                    end = Offset(left + pw - inset, sy),
                                    strokeWidth = 1.4.dp.toPx(),
                                )
                                val sx = left + pw * page.secondSplitRatio
                                drawLine(
                                    color = inkColor.copy(alpha = pageAlpha),
                                    start = Offset(sx, sy),
                                    end = Offset(sx, top + ph - inset),
                                    strokeWidth = 1.2.dp.toPx(),
                                )
                            } else {
                                val sx = left + pw * page.splitRatio
                                drawLine(
                                    color = inkColor.copy(alpha = pageAlpha),
                                    start = Offset(sx, top + inset),
                                    end = Offset(sx, top + ph - inset),
                                    strokeWidth = 1.4.dp.toPx(),
                                )
                                val sy = top + ph * page.secondSplitRatio
                                drawLine(
                                    color = inkColor.copy(alpha = pageAlpha),
                                    start = Offset(left + inset, sy),
                                    end = Offset(sx, sy),
                                    strokeWidth = 1.2.dp.toPx(),
                                )
                            }
                        }
                    }
                }

                // Black pupil with white glint; swells in last 28% to swallow the screen completely black.
                val pupilBaseR = min(w, h) * 0.11f
                val pupilR = pupilBaseR + (maxR * 1.15f - pupilBaseR) * (swallowT * swallowT)
                drawCircle(color = Color.Black, radius = pupilR, center = center)
                val glintAlpha = (1f - swallowT * 1.2f).coerceIn(0f, 1f)
                if (glintAlpha > 0.02f) {
                    drawCircle(
                        color = Color.White.copy(alpha = glintAlpha),
                        radius = pupilBaseR * 0.22f,
                        center = Offset(center.x - pupilBaseR * 0.34f, center.y - pupilBaseR * 0.34f),
                    )
                }

                // STEP 2 overlay: Black "glass" sheet of 5x8 jittered triangles breaking edge-first.
                if (glassT < 1f) {
                    for (tri in geometry.triangles) {
                        val crackStart = (tri.edgeOrder * 0.42f).coerceIn(0f, 0.42f)
                        val fallStart = (0.18f + tri.edgeOrder * 0.48f).coerceIn(0.18f, 0.68f)
                        val crackT = ((glassT - crackStart) / 0.22f).coerceIn(0f, 1f)
                        val fallT = ((glassT - fallStart) / (1f - fallStart)).coerceIn(0f, 1f)
                        if (fallT >= 1f) continue

                        val accel = fallT * fallT
                        val scale = 1f + accel * 1.35f
                        val cxPx = tri.centroid.x * w + tri.driftX * w * accel * 0.45f
                        val cyPx = tri.centroid.y * h + tri.driftY * h * accel * 0.45f
                        val rotDeg = tri.spinDeg * accel
                        val triAlpha = (1f - accel).coerceIn(0f, 1f)

                        rotate(degrees = rotDeg, pivot = Offset(cxPx, cyPx)) {
                            reusablePath.reset()
                            val x0 = cxPx + (tri.p0.x - tri.centroid.x) * w * scale
                            val y0 = cyPx + (tri.p0.y - tri.centroid.y) * h * scale
                            val x1 = cxPx + (tri.p1.x - tri.centroid.x) * w * scale
                            val y1 = cyPx + (tri.p1.y - tri.centroid.y) * h * scale
                            val x2 = cxPx + (tri.p2.x - tri.centroid.x) * w * scale
                            val y2 = cyPx + (tri.p2.y - tri.centroid.y) * h * scale
                            reusablePath.moveTo(x0, y0)
                            reusablePath.lineTo(x1, y1)
                            reusablePath.lineTo(x2, y2)
                            reusablePath.close()

                            drawPath(
                                path = reusablePath,
                                color = Color.Black.copy(alpha = triAlpha),
                            )
                            if (crackT > 0.02f) {
                                drawPath(
                                    path = reusablePath,
                                    color = accent.copy(alpha = (crackT * triAlpha * 0.9f).coerceIn(0f, 1f)),
                                    style = Stroke(width = 1.8.dp.toPx()),
                                )
                            }
                        }
                    }
                }
            }
        } else {
            // STEP 5: TV ON (450ms) — destination-accent line opens center->width, new screen unfolds vertically with slight overshoot.
            val t = ((p - diveEnd) / (1f - diveEnd)).coerceIn(0f, 1f)
            val lineOpenT = (t / 0.36f).coerceIn(0f, 1f)
            val unfoldT = ((t - 0.32f) / 0.68f).coerceIn(0f, 1f)
            val overshoot = 1f + sin(unfoldT * PI.toFloat()) * 0.06f * (1f - unfoldT * 0.3f)
            val shutterScale = (1f - unfoldT * overshoot).coerceIn(0f, 1f)
            val veilAlpha = ((1f - unfoldT) * 0.65f).coerceIn(0f, 1f)

            Box(modifier = Modifier.fillMaxSize()) {
                // Top and bottom black shutters opening vertically away from center to reveal live new screen.
                if (shutterScale > 0.01f) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxSize(1f)
                            .graphicsLayer {
                                scaleY = shutterScale * 0.5f
                                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0f)
                            }
                            .background(Color.Black),
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxSize(1f)
                            .graphicsLayer {
                                scaleY = shutterScale * 0.5f
                                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 1f)
                            }
                            .background(Color.Black),
                    )
                }

                // Accent flash veil fading smoothly into newly switched mode.
                if (veilAlpha > 0.01f) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(accent.copy(alpha = veilAlpha)),
                    )
                }

                // Expanding destination-accent horizontal line.
                if (t < 0.72f) {
                    val lineFade = (1f - ((t - 0.36f) / 0.36f).coerceIn(0f, 1f)).coerceIn(0f, 1f)
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = lineOpenT.coerceAtLeast(0.02f)
                                scaleY = (0.012f + unfoldT * 0.02f).coerceAtMost(0.032f)
                            }
                            .background(accent.copy(alpha = lineFade)),
                    )
                }
            }
        }
    }
}

/**
 * Flight state for tab dragged onto the Home mode-switch ring.
 */
data class HomeModeSuckInFlight(
    val tab: TabEntity,
    val startCenter: Offset,
    val targetCenter: Offset,
    val toIncognito: Boolean,
)

/**
 * Dashed spinning ring shown above the Home button (or bottom center) while dragging a tab,
 * plus the ~560ms suck-in animation (stretch toward ring, spin ~720° shrinking to 0, glow pulse).
 */
@Composable
fun HomeModeDropOverlay(
    isDraggingTab: Boolean,
    dragPointer: Offset?,
    targetCenterInWindow: Offset,
    isIncognitoMode: Boolean,
    suckInFlight: HomeModeSuckInFlight?,
    onSuckInFinished: (HomeModeSuckInFlight) -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val reducedMotion = LocalReducedMotion.current
    val magnetPx = with(density) { HOME_MODE_DROP_MAGNET_RADIUS_DP.dp.toPx() }
    val ringSizeDp = HOME_MODE_DROP_RING_SIZE_DP.dp

    val isHovering = isDraggingTab && dragPointer != null &&
        isWithinHomeModeDropZone(dragPointer, targetCenterInWindow, magnetPx)

    var ringRotation by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(isDraggingTab, suckInFlight != null, reducedMotion) {
        if (!reducedMotion && (isDraggingTab || suckInFlight != null)) {
            while (true) {
                androidx.compose.runtime.withFrameNanos {
                    ringRotation = (ringRotation + 2.4f) % 360f
                }
            }
        }
    }

    val suckProgress = remember(suckInFlight) { Animatable(0f) }
    LaunchedEffect(suckInFlight, reducedMotion) {
        if (suckInFlight != null) {
            if (reducedMotion) {
                suckProgress.animateTo(1f, tween(durationMillis = 120))
            } else {
                suckProgress.animateTo(1f, tween(durationMillis = 560, easing = FastOutSlowInEasing))
            }
            onSuckInFinished(suckInFlight)
        }
    }

    val showRing = (isDraggingTab && targetCenterInWindow != Offset.Zero) || suckInFlight != null
    if (!showRing) return

    val activeCenter = suckInFlight?.targetCenter ?: targetCenterInWindow
    val targetIncognito = suckInFlight?.toIncognito ?: !isIncognitoMode
    val ringAccent = if (targetIncognito) {
        Color(0xFF8AA1BC) // slate incognito cue
    } else {
        MaterialTheme.colorScheme.primary
    }

    Box(modifier = modifier.fillMaxSize().zIndex(95f)) {
        val ringHalfPx = with(density) { (ringSizeDp / 2f).toPx() }
        val p = suckProgress.value
        val pulseBoost = if (suckInFlight != null && p > 0.7f) {
            sin(((p - 0.7f) / 0.3f) * PI).toFloat() * 0.28f
        } else {
            0f
        }
        val ringScale = (if (isHovering) 1.24f else 1f) + pulseBoost

        // Dashed spinning target ring over Home button
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .offset {
                    IntOffset(
                        x = (activeCenter.x - ringHalfPx).roundToInt(),
                        y = (activeCenter.y - ringHalfPx).roundToInt(),
                    )
                }
                .size(ringSizeDp)
                .graphicsLayer {
                    scaleX = ringScale
                    scaleY = ringScale
                }
                .testTag("home_mode_drop_ring"),
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val strokeWidth = (if (isHovering) 3.5.dp else 2.5.dp).toPx()
                val glowAlpha = if (isHovering || pulseBoost > 0f) 0.42f else 0.14f
                drawCircle(
                    color = ringAccent.copy(alpha = glowAlpha),
                    radius = size.minDimension / 2f + if (pulseBoost > 0f) 10.dp.toPx() * pulseBoost else 0f,
                )
                drawCircle(
                    color = if (isHovering) ringAccent else ringAccent.copy(alpha = 0.28f),
                    radius = size.minDimension / 2f - strokeWidth,
                )
                rotate(degrees = ringRotation) {
                    drawCircle(
                        color = if (isHovering) Color.White else ringAccent,
                        radius = size.minDimension / 2f - strokeWidth / 2f,
                        style = Stroke(
                            width = strokeWidth,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(16f, 12f), 0f),
                            cap = StrokeCap.Round,
                        ),
                    )
                }
            }
            Icon(
                imageVector = if (targetIncognito) IncognitoGhostIcon else Icons.Rounded.Home,
                contentDescription = stringResource(
                    if (targetIncognito) R.string.tab_drag_move_to_incognito else R.string.tab_drag_move_to_normal,
                ),
                tint = if (isHovering) Color.White else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(28.dp),
            )
        }

        // Hover label chip directly above ring
        if (isHovering && suckInFlight == null) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = ringAccent,
                modifier = Modifier
                    .offset {
                        IntOffset(
                            x = (activeCenter.x - with(density) { 68.dp.toPx() }).roundToInt(),
                            y = (activeCenter.y - ringHalfPx - with(density) { 38.dp.toPx() }).roundToInt(),
                        )
                    }
                    .testTag("home_mode_drop_hint"),
            ) {
                Text(
                    text = stringResource(
                        if (targetIncognito) R.string.tab_drag_move_to_incognito else R.string.tab_drag_move_to_normal,
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.Black,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                )
            }
        }

        // Suck-in flying tab chip (~560ms, stretch + 720° spin + shrink to 0)
        if (suckInFlight != null) {
            val t = p.coerceIn(0f, 1f)
            val cx = suckInFlight.startCenter.x + (suckInFlight.targetCenter.x - suckInFlight.startCenter.x) * t
            val cy = suckInFlight.startCenter.y + (suckInFlight.targetCenter.y - suckInFlight.startCenter.y) * t
            val shrink = (1f - t).coerceAtLeast(0f)
            val stretchX = shrink * (1f + sin(t * PI).toFloat() * 0.45f)
            val stretchY = shrink * (1f - sin(t * PI).toFloat() * 0.15f).coerceAtLeast(0.2f)
            val chipHalfW = with(density) { 64.dp.toPx() }
            val chipHalfH = with(density) { 20.dp.toPx() }
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = ringAccent,
                shadowElevation = 8.dp,
                modifier = Modifier
                    .offset {
                        IntOffset(
                            x = (cx - chipHalfW).roundToInt(),
                            y = (cy - chipHalfH).roundToInt(),
                        )
                    }
                    .width(128.dp)
                    .graphicsLayer {
                        scaleX = stretchX
                        scaleY = stretchY
                        rotationZ = t * 720f
                        alpha = shrink.coerceIn(0f, 1f)
                    }
                    .testTag("home_mode_suck_in_chip"),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                ) {
                    Icon(
                        imageVector = if (targetIncognito) IncognitoGhostIcon else Icons.Rounded.Home,
                        contentDescription = null,
                        tint = Color.Black,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = suckInFlight.tab.title.ifBlank { suckInFlight.tab.url },
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.Black,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/**
 * Helper to compute the target ring center: Home button center raised slightly above the bar,
 * or bottom-center fallback when Home is not on the navbar.
 */
fun resolveHomeModeDropCenter(
    homeButtonBounds: Rect,
    screenWidthPx: Float,
    screenHeightPx: Float,
    risePx: Float,
    bottomFallbackPx: Float,
): Offset = if (homeButtonBounds != Rect.Zero && homeButtonBounds.width > 0f) {
    Offset(
        x = homeButtonBounds.center.x,
        y = homeButtonBounds.center.y - risePx,
    )
} else {
    Offset(
        x = screenWidthPx / 2f,
        y = screenHeightPx - bottomFallbackPx,
    )
}

/**
 * Center non-touch banner shown for 2.2s after mode-switch transition finishes.
 */
@Composable
fun IncognitoModeBannerOverlay(
    targetIncognito: Boolean?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (targetIncognito == null) return
    val reducedMotion = LocalReducedMotion.current
    val cs = MaterialTheme.colorScheme
    val offscreenPx = with(LocalDensity.current) { 300.dp.toPx() }
    val slideX = remember(targetIncognito, reducedMotion, offscreenPx) {
        Animatable(if (reducedMotion) 0f else offscreenPx)
    }

    LaunchedEffect(targetIncognito, reducedMotion) {
        if (reducedMotion) {
            slideX.snapTo(0f)
            kotlinx.coroutines.delay(2200L)
        } else {
            slideX.animateTo(0f, tween(durationMillis = 200))
            kotlinx.coroutines.delay(1800L)
            slideX.animateTo(offscreenPx, tween(durationMillis = 200))
        }
        onDismiss()
    }

    BoxWithConstraints(
        contentAlignment = Alignment.TopEnd,
        modifier = modifier
            .fillMaxSize()
            .zIndex(115f),
    ) {
        Surface(
            shape = RoundedCornerShape(topStart = 10.dp, topEnd = 0.dp, bottomEnd = 0.dp, bottomStart = 10.dp),
            color = cs.surfaceContainerHigh.copy(alpha = 0.96f),
            border = androidx.compose.foundation.BorderStroke(1.2.dp, cs.primary.copy(alpha = 0.7f)),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = maxHeight / 3f)
                .offset { IntOffset(slideX.value.roundToInt(), 0) }
                .widthIn(max = 270.dp)
                .testTag("incognito_mode_banner"),
        ) {
            androidx.compose.foundation.layout.Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(start = 12.dp, end = 16.dp, top = 10.dp, bottom = 10.dp),
            ) {
                Icon(
                    imageVector = if (targetIncognito) IncognitoGhostIcon else Icons.Rounded.Home,
                    contentDescription = null,
                    tint = cs.primary,
                    modifier = Modifier.size(24.dp),
                )
                androidx.compose.foundation.layout.Column(
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = if (targetIncognito) "โหมดไม่ระบุตัวตน" else "กลับสู่โหมดปกติ",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = cs.onSurface,
                    )
                    Text(
                        text = if (targetIncognito) "ไม่บันทึกประวัติการเข้าชม" else "ประวัติจะถูกบันทึกตามเดิม",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/**
 * Decorative mode cue that starts only after the existing full-screen mode transition has
 * finished. It is transparent to pointer input and never participates in the mode commit.
 */
@Composable
fun NotificationModeSwitchEffectOverlay(
    animationStyle: String,
    targetIncognito: Boolean,
    triggerKey: Int,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (triggerKey <= 0) return
    val reducedMotion = LocalReducedMotion.current
    val style = animationStyle.uppercase().takeIf { it in setOf("A", "B", "C", "D") } ?: "D"
    val accent = if (targetIncognito) Color(0xFF9DB4D6) else Color(0xFF6EE0A8)
    val progress = remember(triggerKey) { Animatable(0f) }
    val latestOnFinished by rememberUpdatedState(onFinished)
    var visible by remember(triggerKey) { mutableStateOf(true) }

    LaunchedEffect(triggerKey, reducedMotion, style) {
        if (reducedMotion) {
            delay(80L)
        } else {
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = if (style == "A") 760 else 900,
                    easing = FastOutSlowInEasing,
                ),
            )
        }
        visible = false
        latestOnFinished()
    }

    if (visible && !reducedMotion) {
        Canvas(modifier = modifier.fillMaxSize().zIndex(114f)) {
            val p = progress.value.coerceIn(0f, 1f)
            val w = size.width
            val h = size.height
            val maxRadius = hypot(w.toDouble(), h.toDouble()).toFloat()
            when (style) {
                "A" -> {
                    val beamWidth = 190.dp.toPx()
                    val centerX = -beamWidth + (w + beamWidth * 2f) * p
                    drawRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                Color.Transparent,
                                accent.copy(alpha = 0.12f),
                                accent.copy(alpha = 0.52f),
                                Color.White.copy(alpha = 0.72f),
                                accent.copy(alpha = 0.12f),
                                Color.Transparent,
                            ),
                            startX = centerX - beamWidth / 2f,
                            endX = centerX + beamWidth / 2f,
                        ),
                        topLeft = Offset(centerX - beamWidth / 2f, 0f),
                        size = Size(beamWidth, h),
                    )
                }
                "B" -> {
                    val center = Offset(42.dp.toPx(), 48.dp.toPx())
                    repeat(3) { index ->
                        val radius = p * maxRadius * (0.34f + index * 0.22f)
                        drawCircle(
                            color = accent.copy(alpha = (1f - p) * (0.30f - index * 0.045f)),
                            radius = radius,
                            center = center,
                            style = Stroke(width = (4 - index).dp.toPx()),
                        )
                    }
                }
                "C" -> {
                    val shutter = if (p < 0.5f) p * 2f else (1f - p) * 2f
                    val halfHeight = h * 0.5f * shutter
                    val curtain = accent.copy(alpha = 0.60f * shutter)
                    drawRect(curtain, topLeft = Offset.Zero, size = Size(w, halfHeight))
                    drawRect(curtain, topLeft = Offset(0f, h - halfHeight), size = Size(w, halfHeight))
                }
                else -> {
                    val center = Offset(w / 2f, h - 18.dp.toPx())
                    val radius = maxRadius * 1.18f * p
                    drawCircle(accent.copy(alpha = 0.26f * (1f - p)), radius, center)
                    drawCircle(
                        color = accent.copy(alpha = 0.78f * (1f - p)),
                        radius = radius,
                        center = center,
                        style = Stroke(width = 3.dp.toPx()),
                    )
                }
            }
        }
    }
}
