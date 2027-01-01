package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.browser.ProcessCometRingState
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private const val ENERGY_BAR_FADE_DELAY_MS = 2200L

private sealed interface EnergyOverlayPhase {
    data object Hidden : EnergyOverlayPhase
    data class Running(
        val label: String,
        val progress: Float?,
        val lastPercent: Int?,
        val isIndeterminate: Boolean,
    ) : EnergyOverlayPhase
    data class Completed(val progress: Float) : EnergyOverlayPhase
    data class Error(val percent: Int?) : EnergyOverlayPhase
}

/**
 * Twin-rail progress bar drawn along the navbar's top edge and upper rounded corners.
 * Driven strictly by [ProcessCometRingState] with zero touch interception.
 */
@Composable
fun ProcessEnergyBar(
    state: ProcessCometRingState,
    navbarHeightDp: Dp,
    animationsEnabled: Boolean,
    modifier: Modifier = Modifier,
    mirrorVertically: Boolean = false,
) {
    val colorScheme = MaterialTheme.colorScheme
    val density = LocalDensity.current

    var prevWasRunning by remember { mutableStateOf(false) }
    var lastRunningPercent by remember { mutableStateOf<Int?>(null) }
    var phase by remember { mutableStateOf<EnergyOverlayPhase>(EnergyOverlayPhase.Hidden) }
    var visible by remember { mutableStateOf(false) }
    val animationScope = rememberCoroutineScope()
    var completionAnimationJob by remember { mutableStateOf<Job?>(null) }

    val fadeAlpha = remember { Animatable(0f) }
    val shakeX = remember { Animatable(0f) }
    val burstProgress = remember { Animatable(0f) }

    LaunchedEffect(state, animationsEnabled) {
        when (state) {
            is ProcessCometRingState.SingleRunning -> {
                completionAnimationJob?.cancel()
                completionAnimationJob = null
                prevWasRunning = true
                lastRunningPercent = state.progressPercent
                val baseName = state.jobName.trim().ifEmpty { "กำลังทำงาน" }
                val label = if (state.progressPercent != null) {
                    "$baseName ${state.progressPercent}%"
                } else {
                    baseName
                }
                phase = EnergyOverlayPhase.Running(
                    label = label,
                    progress = state.progressFraction?.coerceIn(0f, 1f),
                    lastPercent = state.progressPercent,
                    isIndeterminate = state.isIndeterminate,
                )
                visible = true
                fadeAlpha.snapTo(1f)
                shakeX.snapTo(0f)
                burstProgress.snapTo(0f)
            }

            is ProcessCometRingState.MultiRunning -> {
                completionAnimationJob?.cancel()
                completionAnimationJob = null
                prevWasRunning = true
                val fraction = state.progressFraction?.coerceIn(0f, 1f)
                val pct = fraction?.let { (it * 100f).toInt().coerceIn(0, 100) }
                lastRunningPercent = pct
                val extra = (state.activeCount - 1).coerceAtLeast(1)
                val baseName = state.primaryJobName.trim().ifEmpty { "กำลังทำงาน" }
                val label = if (pct != null) {
                    "$baseName $pct% +$extra"
                } else {
                    "$baseName +$extra"
                }
                phase = EnergyOverlayPhase.Running(
                    label = label,
                    progress = fraction,
                    lastPercent = pct,
                    isIndeterminate = fraction == null,
                )
                visible = true
                fadeAlpha.snapTo(1f)
                shakeX.snapTo(0f)
                burstProgress.snapTo(0f)
            }

            is ProcessCometRingState.Completed -> {
                // Completion is an explicit success event. Do not require a prior
                // Running frame: very fast jobs may complete between UI frames.
                prevWasRunning = false
                if (phase !is EnergyOverlayPhase.Completed) {
                    completionAnimationJob?.cancel()
                    phase = EnergyOverlayPhase.Completed(progress = 1f)
                    visible = true
                    fadeAlpha.snapTo(1f)
                    completionAnimationJob = animationScope.launch {
                        if (animationsEnabled) {
                            burstProgress.snapTo(0f)
                            burstProgress.animateTo(1f, tween(durationMillis = 520, easing = LinearEasing))
                        } else {
                            burstProgress.snapTo(1f)
                        }
                        delay(ENERGY_BAR_FADE_DELAY_MS)
                        if (animationsEnabled) {
                            fadeAlpha.animateTo(0f, tween(durationMillis = 280))
                        } else {
                            fadeAlpha.snapTo(0f)
                        }
                        visible = false
                        phase = EnergyOverlayPhase.Hidden
                        completionAnimationJob = null
                    }
                }
            }

            is ProcessCometRingState.Error -> {
                completionAnimationJob?.cancel()
                completionAnimationJob = null
                // Only display error feedback on a real running -> error transition (never stale errors at startup).
                if (prevWasRunning) {
                    prevWasRunning = false
                    val errPct = lastRunningPercent
                    phase = EnergyOverlayPhase.Error(percent = errPct)
                    visible = true
                    fadeAlpha.snapTo(1f)
                    if (animationsEnabled) {
                        val targets = listOf(-6f, 6f, -4f, 4f, -2f, 2f, 0f)
                        targets.forEach { target ->
                            shakeX.animateTo(target, tween(durationMillis = 50, easing = LinearEasing))
                        }
                    } else {
                        shakeX.snapTo(0f)
                    }
                    delay(ENERGY_BAR_FADE_DELAY_MS)
                    if (animationsEnabled) {
                        fadeAlpha.animateTo(0f, tween(durationMillis = 280))
                    } else {
                        fadeAlpha.snapTo(0f)
                    }
                    visible = false
                    phase = EnergyOverlayPhase.Hidden
                } else if (phase !is EnergyOverlayPhase.Error) {
                    visible = false
                    phase = EnergyOverlayPhase.Hidden
                    fadeAlpha.snapTo(0f)
                }
            }

            is ProcessCometRingState.Warning,
            ProcessCometRingState.Idle,
            -> {
                prevWasRunning = false
                // An upstream Running -> Idle transition must not cancel an already
                // accepted success animation. Cancelled/failed jobs never emit Completed.
                if (phase is EnergyOverlayPhase.Running) {
                    if (animationsEnabled) {
                        fadeAlpha.animateTo(0f, tween(durationMillis = 180))
                    } else {
                        fadeAlpha.snapTo(0f)
                    }
                    visible = false
                    phase = EnergyOverlayPhase.Hidden
                }
            }
        }
    }

    if (!visible || phase is EnergyOverlayPhase.Hidden) return

    val activePhase = phase
    val isRunning = activePhase is EnergyOverlayPhase.Running
    val isError = activePhase is EnergyOverlayPhase.Error
    val isCompleted = activePhase is EnergyOverlayPhase.Completed
    val isIndeterminate = (activePhase as? EnergyOverlayPhase.Running)?.isIndeterminate == true

    val railAccent = if (isError) colorScheme.error else colorScheme.primary
    val trackColor = colorScheme.outlineVariant
    val headFillColor = colorScheme.onBackground
    val progressStateDescription = when (activePhase) {
        is EnergyOverlayPhase.Running -> {
            if (activePhase.isIndeterminate || activePhase.progress == null) {
                "Progress indeterminate"
            } else {
                "Progress ${(activePhase.progress.coerceIn(0f, 1f) * 100f).roundToInt()}%"
            }
        }
        is EnergyOverlayPhase.Completed -> "Progress 100%"
        is EnergyOverlayPhase.Error -> "Progress error"
        EnergyOverlayPhase.Hidden -> "Progress unavailable"
    }
    val railHeadFraction = when (activePhase) {
        is EnergyOverlayPhase.Running -> {
            if (activePhase.isIndeterminate) 0f
            else (activePhase.progress ?: 0f).coerceIn(0f, 1f)
        }
        is EnergyOverlayPhase.Completed -> 1f
        is EnergyOverlayPhase.Error -> ((activePhase.percent ?: 0) / 100f).coerceIn(0f, 1f)
        EnergyOverlayPhase.Hidden -> 0f
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(navbarHeightDp)
            .graphicsLayer {
                alpha = fadeAlpha.value
                translationX = shakeX.value
                scaleY = if (mirrorVertically) -1f else 1f
            }
            .testTag("process_energy_bar"),
    ) {
        val barWidthPx = with(density) { maxWidth.toPx() }
        val barHeightPx = with(density) { maxHeight.toPx() }
        val insetPx = with(density) { 1.dp.toPx() }
        val cornerRadiusPx = with(density) { 27.dp.toPx() }
        val railOffsetPx = with(density) { 3.5.dp.toPx() }
        val midY = barHeightPx / 2f

        val outerPath = remember(barWidthPx, barHeightPx, insetPx, cornerRadiusPx, railOffsetPx) {
            buildTopRailPath(
                width = barWidthPx,
                midY = midY,
                inset = insetPx - railOffsetPx.coerceAtMost(insetPx),
                radius = (cornerRadiusPx + railOffsetPx * 0.5f).coerceAtMost(midY),
            )
        }
        val centerPath = remember(barWidthPx, barHeightPx, insetPx, cornerRadiusPx) {
            buildTopRailPath(
                width = barWidthPx,
                midY = midY,
                inset = insetPx,
                radius = cornerRadiusPx.coerceAtMost(midY),
            )
        }
        val innerPath = remember(barWidthPx, barHeightPx, insetPx, cornerRadiusPx, railOffsetPx) {
            buildTopRailPath(
                width = barWidthPx,
                midY = midY,
                inset = insetPx + railOffsetPx,
                radius = (cornerRadiusPx - railOffsetPx).coerceAtLeast(4f),
            )
        }

        val centerMeasure = remember(centerPath) { PathMeasure().apply { setPath(centerPath, false) } }
        val outerMeasure = remember(outerPath) { PathMeasure().apply { setPath(outerPath, false) } }
        val innerMeasure = remember(innerPath) { PathMeasure().apply { setPath(innerPath, false) } }
        val headOffset = remember(centerMeasure, railHeadFraction) {
            val len = centerMeasure.length
            if (len <= 0f) Offset(0f, midY) else centerMeasure.getPosition(len * railHeadFraction)
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(navbarHeightDp)
                .semantics { stateDescription = progressStateDescription }
                .testTag("process_energy_track"),
        ) {
            val trackStroke = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round)
            val progressStroke = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)

            // Tracks
            drawPath(path = outerPath, color = trackColor, style = trackStroke)
            drawPath(path = innerPath, color = trackColor, style = trackStroke)

            // Filled rails
            val fillStart = 0f
            val fillEnd = railHeadFraction
            drawSegment(outerMeasure, fillStart, fillEnd, railAccent, progressStroke)
            drawSegment(innerMeasure, fillStart, fillEnd, railAccent, progressStroke)

            // Completion spark burst at head
            if (isCompleted && animationsEnabled && burstProgress.value < 1f) {
                val t = burstProgress.value
                val sparkAlpha = (1f - t).coerceIn(0f, 1f)
                val baseR = 5.dp.toPx()
                val dist = 10.dp.toPx() * t
                val sparkLen = 4.dp.toPx() * (1f - t * 0.5f)
                repeat(8) { i ->
                    val rad = (i * 45.0) * PI / 180.0
                    val p0 = Offset(
                        headOffset.x + (baseR + dist) * cos(rad).toFloat(),
                        headOffset.y + (baseR + dist) * sin(rad).toFloat(),
                    )
                    val p1 = Offset(
                        headOffset.x + (baseR + dist + sparkLen) * cos(rad).toFloat(),
                        headOffset.y + (baseR + dist + sparkLen) * sin(rad).toFloat(),
                    )
                    drawLine(
                        color = railAccent.copy(alpha = sparkAlpha),
                        start = p0,
                        end = p1,
                        strokeWidth = 2.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
            }

            // No moving head is drawn when progress is unknown; the track stays static.
            val shouldDrawHead = (!isIndeterminate && !isError) ||
                isCompleted ||
                (isError && (activePhase as EnergyOverlayPhase.Error).percent != null)
            if (shouldDrawHead) {
                drawCircle(
                    color = headFillColor,
                    radius = 4.dp.toPx(),
                    center = headOffset,
                )
                drawCircle(
                    color = railAccent,
                    radius = 4.dp.toPx(),
                    center = headOffset,
                    style = Stroke(width = 3.dp.toPx()),
                )
            }
        }


    }
}

private fun buildTopRailPath(
    width: Float,
    midY: Float,
    inset: Float,
    radius: Float,
): Path {
    val left = inset
    val right = (width - inset).coerceAtLeast(left + 2f)
    val top = inset
    val bottom = midY.coerceAtLeast(top + 2f)
    val safeR = radius.coerceAtMost(((right - left) / 2f).coerceAtLeast(1f)).coerceAtMost(bottom - top)

    return Path().apply {
        moveTo(left, bottom)
        lineTo(left, top + safeR)
        quadraticTo(left, top, left + safeR, top)
        lineTo(right - safeR, top)
        quadraticTo(right, top, right, top + safeR)
        lineTo(right, bottom)
    }
}

private fun DrawScope.drawSegment(
    measure: PathMeasure,
    startFraction: Float,
    endFraction: Float,
    color: Color,
    stroke: Stroke,
) {
    val len = measure.length
    if (len <= 0f || endFraction <= startFraction) return
    val seg = Path()
    measure.getSegment(
        startDistance = len * startFraction.coerceIn(0f, 1f),
        stopDistance = len * endFraction.coerceIn(0f, 1f),
        destination = seg,
        startWithMoveTo = true,
    )
    drawPath(path = seg, color = color, style = stroke)
}
