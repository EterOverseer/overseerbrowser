package com.example.ui.components

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.example.R
import com.example.ui.design.LocalReducedMotion
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * Safely captures the current Activity window using PixelCopy.
 * Returns null gracefully when unsupported (e.g. Robolectric, destroyed window, secure surface).
 */
suspend fun captureWindowBitmapSafe(activity: Activity?): Bitmap? {
    if (activity == null || activity.isFinishing || activity.isDestroyed) return null
    val window = activity.window ?: return null
    val decor = window.decorView
    val w = decor.width
    val h = decor.height
    if (w <= 0 || h <= 0) return null
    // Scale down slightly for smooth 60fps Canvas slicing and low memory usage.
    val maxDim = 960
    val scale = if (max(w, h) > maxDim) maxDim.toFloat() / max(w, h).toFloat() else 1f
    val outW = (w * scale).roundToInt().coerceAtLeast(1)
    val outH = (h * scale).roundToInt().coerceAtLeast(1)
    return try {
        val bitmap = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        suspendCancellableCoroutine { cont ->
            try {
                PixelCopy.request(
                    window,
                    Rect(0, 0, w, h),
                    bitmap,
                    { result ->
                        if (cont.isActive) {
                            if (result == PixelCopy.SUCCESS) {
                                cont.resume(bitmap)
                            } else {
                                bitmap.recycle()
                                cont.resume(null)
                            }
                        } else {
                            bitmap.recycle()
                        }
                    },
                    Handler(Looper.getMainLooper()),
                )
            } catch (_: Throwable) {
                bitmap.recycle()
                if (cont.isActive) cont.resume(null)
            }
        }
    } catch (_: Throwable) {
        null
    }
}

/**
 * Manual backup choreography (~3.5s):
 * 1) Screen shrinks into a card (750ms)
 * 2) Card squashes into a folder labelled "2seekr-backup" with jelly bounce
 * 3) Folder stretches & flies into a 3-unit server rack; lights blink while writing
 * 4) Rack squashes into a thin bright line and disappears
 *
 * Never blocks real backup execution; if [backupFailed] flips true, cancels immediately
 * and invokes [onFinished] so the caller shows the error message instead of success.
 */
private fun translateBackupStageToThai(raw: String): String {
    val s = raw.trim()
    if (s.isEmpty()) return "กำลังเตรียมข้อมูล"
    return when {
        s.startsWith("Preparing", ignoreCase = true) -> "กำลังเตรียมข้อมูล"
        s.startsWith("Packing", ignoreCase = true) -> {
            val pct = Regex("""\((\d+%)\)""").find(s)?.groupValues?.getOrNull(1)
            if (pct != null) "กำลังบีบอัดไฟล์สำรอง ($pct)" else "กำลังบีบอัดไฟล์สำรอง"
        }
        s.startsWith("Verifying archive", ignoreCase = true) -> "กำลังตรวจความถูกต้องของไฟล์"
        s.startsWith("Uploading to SMB", ignoreCase = true) -> "กำลังอัปโหลดไปยัง SMB"
        s.startsWith("Verifying SMB", ignoreCase = true) -> "กำลังตรวจไฟล์บน SMB"
        s.startsWith("Applying SMB", ignoreCase = true) -> "กำลังจัดการจำนวนไฟล์บน SMB"
        s.startsWith("Writing to", ignoreCase = true) -> "เขียนลงโฟลเดอร์สำรอง"
        s.startsWith("Verifying checksum", ignoreCase = true) -> "กำลังตรวจค่าตรวจสอบ SHA-256"
        s.startsWith("Applying Max Cap", ignoreCase = true) -> "กำลังจัดการจำนวนไฟล์สำรองสูงสุด"
        s.startsWith("Completed", ignoreCase = true) -> "เสร็จแล้ว ✓"
        else -> s
    }
}

@Composable
fun BackupVaultAnimationOverlay(
    capturedBitmap: Bitmap?,
    backupDone: Boolean,
    backupFailed: Boolean,
    stageLabel: String,
    progressPercent: Int = 0,
    elapsedMs: Long = 0L,
    onContinueInBackground: (() -> Unit)? = null,
    onFinished: () -> Unit,
) {
    val reducedMotion = LocalReducedMotion.current
    val cs = MaterialTheme.colorScheme
    val progress = remember { Animatable(0f) }
    val folderBounce = remember { Animatable(1f) }
    var blinkPhase by remember { mutableIntStateOf(0) }
    var finished by remember { mutableStateOf(false) }

    DisposableEffect(capturedBitmap) {
        onDispose {
            if (capturedBitmap != null && !capturedBitmap.isRecycled) {
                capturedBitmap.recycle()
            }
        }
    }

    val latestDone by androidx.compose.runtime.rememberUpdatedState(backupDone)
    val latestFailed by androidx.compose.runtime.rememberUpdatedState(backupFailed)

    LaunchedEffect(Unit) {
        // Presentation-only minimum: keep the feedback overlay visible for at least
        // two seconds without delaying the backup operation or its I/O.
        val overlayStartedAt = android.os.SystemClock.elapsedRealtime()
        suspend fun waitForMinimumPresentation() {
            val remaining = 2_000L - (android.os.SystemClock.elapsedRealtime() - overlayStartedAt)
            if (remaining > 0L) delay(remaining)
        }

        if (reducedMotion) {
            while (!latestDone && !latestFailed) {
                delay(80L)
            }
            waitForMinimumPresentation()
            if (!finished) {
                finished = true
                onFinished()
            }
            return@LaunchedEffect
        }

        // Keep the visual choreography perceptible even when the real backup finishes quickly.
        // The animation never delays or changes backup I/O; it only controls the overlay presentation.
        progress.animateTo(0.25f, animationSpec = tween(420, easing = FastOutSlowInEasing))
        if (latestFailed) {
            waitForMinimumPresentation()
            if (!finished) {
                finished = true
                onFinished()
            }
            return@LaunchedEffect
        }

        progress.animateTo(0.50f, animationSpec = tween(360, easing = FastOutSlowInEasing))
        folderBounce.snapTo(1.20f)
        folderBounce.animateTo(
            1f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioLowBouncy,
                stiffness = Spring.StiffnessMediumLow,
            ),
        )
        if (latestFailed) {
            waitForMinimumPresentation()
            if (!finished) {
                finished = true
                onFinished()
            }
            return@LaunchedEffect
        }

        progress.animateTo(0.75f, animationSpec = tween(420, easing = FastOutSlowInEasing))

        // Wait strictly for real completion or failure (no fake-success timeout).
        while (!latestDone && !latestFailed) {
            blinkPhase = (blinkPhase + 1) % 6
            delay(120L)
        }
        if (latestFailed) {
            waitForMinimumPresentation()
            if (!finished) {
                finished = true
                onFinished()
            }
            return@LaunchedEffect
        }

        // Give the rack a readable finish-and-collapse beat before closing the overlay.
        progress.animateTo(1f, animationSpec = tween(360, easing = FastOutSlowInEasing))
        waitForMinimumPresentation()
        if (!finished) {
            finished = true
            onFinished()
        }
    }

    val p = progress.value
    val bitmapImage = remember(capturedBitmap) {
        capturedBitmap?.takeIf { !it.isRecycled }?.asImageBitmap()
    }
    val thaiStage = translateBackupStageToThai(stageLabel)
    val clampedPct = (if (backupDone) 100 else progressPercent).coerceIn(0, 100)
    val elapsedSec = elapsedMs / 1000f

    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(90f)
            .background(cs.background.copy(alpha = if (reducedMotion) 0.9f else (p * 3.5f).coerceIn(0.6f, 0.96f)))
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        event.changes.forEach { it.consume() }
                    }
                }
            }
            .testTag("backup_vault_animation_overlay"),
        contentAlignment = Alignment.Center,
    ) {
        if (reducedMotion) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(24.dp),
            ) {
                BackupTwinRailProgressCard(
                    title = if (backupDone) "เสร็จแล้ว ✓" else "กำลังสำรอง",
                    percent = clampedPct,
                    stageText = thaiStage,
                    elapsedSeconds = elapsedSec,
                )
                if (onContinueInBackground != null && !backupDone && !backupFailed) {
                    OutlinedButton(onClick = onContinueInBackground) {
                        Text("ทำต่อในเบื้องหลัง")
                    }
                }
            }
        } else {
            // Phase 1 & early Phase 2: Captured screen shrinking into a card
            if (p < 0.45f) {
                val cardT = (p / 0.25f).coerceIn(0f, 1f)
                val squashT = ((p - 0.25f) / 0.20f).coerceIn(0f, 1f)
                val scaleX = (1f - 0.56f * cardT) * (1f - 0.55f * squashT)
                val scaleY = (1f - 0.56f * cardT) * (1f - 0.72f * squashT)
                val cornerDp = (28f * cardT).dp
                val alpha = (1f - squashT * 1.1f).coerceIn(0f, 1f)

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            this.scaleX = scaleX
                            this.scaleY = scaleY
                            this.alpha = alpha
                            translationY = squashT * 40f
                        }
                        .clip(RoundedCornerShape(cornerDp))
                        .border(2.dp, cs.primary.copy(alpha = 0.85f * cardT), RoundedCornerShape(cornerDp))
                        .background(cs.surfaceVariant),
                    contentAlignment = Alignment.Center,
                ) {
                    if (bitmapImage != null) {
                        Image(
                            bitmap = bitmapImage,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Folder,
                            contentDescription = null,
                            tint = cs.primary,
                            modifier = Modifier.size(96.dp),
                        )
                    }
                }
            }

            // Phase 2 & 3: "2seekr-backup" folder with jelly bounce, then stretching into rack
            if (p in 0.28f..0.74f) {
                val enterT = ((p - 0.28f) / 0.16f).coerceIn(0f, 1f)
                val flyT = ((p - 0.50f) / 0.24f).coerceIn(0f, 1f)
                val bounce = folderBounce.value
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = cs.surfaceVariant,
                    border = androidx.compose.foundation.BorderStroke(2.dp, cs.primary),
                    modifier = Modifier
                        .graphicsLayer {
                            scaleX = (0.6f + 0.4f * enterT) * bounce * (1f - 0.55f * flyT)
                            scaleY = (0.6f + 0.4f * enterT) * (2f - bounce) * (1f + 0.45f * flyT)
                            translationY = (-240f * flyT)
                            alpha = (enterT * (1f - (flyT - 0.6f).coerceAtLeast(0f) * 2.5f)).coerceIn(0f, 1f)
                        },
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Folder,
                            contentDescription = null,
                            tint = cs.primary,
                            modifier = Modifier.size(56.dp),
                        )
                        Text(
                            text = "2seekr-backup",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = cs.onSurface,
                        )
                    }
                }
            }

            // Phase 3 & 4: 3-unit server rack with blinking lights, squashing into bright line
            if (p >= 0.52f) {
                val rackIn = ((p - 0.52f) / 0.16f).coerceIn(0f, 1f)
                val squashOut = ((p - 0.80f) / 0.14f).coerceIn(0f, 1f)
                val fadeLine = ((p - 0.94f) / 0.06f).coerceIn(0f, 1f)
                Column(
                    modifier = Modifier
                        .graphicsLayer {
                            scaleX = (0.85f + 0.15f * rackIn) * (1f + 0.25f * squashOut)
                            scaleY = ((0.85f + 0.15f * rackIn) * (1f - 0.97f * squashOut)).coerceAtLeast(0.02f)
                            alpha = (rackIn * (1f - fadeLine)).coerceIn(0f, 1f)
                        }
                        .width(240.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(if (squashOut > 0.7f) cs.primary else cs.surfaceVariant)
                        .border(2.dp, cs.primary.copy(alpha = 0.85f), RoundedCornerShape(18.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    repeat(3) { unitIdx ->
                        val lit = ((blinkPhase + unitIdx) % 3 == 0)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(32.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(cs.surface)
                                .border(1.dp, cs.outline.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                                .padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(88.dp)
                                    .height(4.dp)
                                    .clip(CircleShape)
                                    .background(cs.onSurfaceVariant.copy(alpha = 0.35f)),
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(if (lit) cs.primary else cs.outline.copy(alpha = 0.3f)),
                                )
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (!lit && unitIdx == 1) cs.secondary else cs.outline.copy(alpha = 0.3f),
                                        ),
                                )
                            }
                        }
                    }
                }
            }

            // Twin-rail progress card with real percentage, Thai stage text, and elapsed seconds.
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 20.dp, vertical = 48.dp)
                    .alpha((1f - ((p - 0.92f) / 0.08f).coerceIn(0f, 1f))),
            ) {
                BackupTwinRailProgressCard(
                    title = if (backupDone) "เสร็จแล้ว ✓" else "กำลังสำรอง",
                    percent = clampedPct,
                    stageText = thaiStage,
                    elapsedSeconds = elapsedSec,
                )
                if (onContinueInBackground != null && !backupDone && !backupFailed) {
                    OutlinedButton(onClick = onContinueInBackground) {
                        Text("ทำต่อในเบื้องหลัง")
                    }
                }
            }
        }
    }
}

@Composable
private fun BackupTwinRailProgressCard(
    title: String,
    percent: Int,
    stageText: String,
    elapsedSeconds: Float,
) {
    val cs = MaterialTheme.colorScheme
    val locale = LocalConfiguration.current.locales[0]
    val fraction = (percent / 100f).coerceIn(0f, 1f)
    Surface(
        shape = RoundedCornerShape(topStart = 6.dp, topEnd = 20.dp, bottomEnd = 6.dp, bottomStart = 20.dp),
        color = cs.surfaceContainer,
        border = androidx.compose.foundation.BorderStroke(1.dp, cs.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("backup_twin_rail_progress_card"),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = cs.onSurface,
                )
                Text(
                    text = "$percent%",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = cs.primary,
                )
            }
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp),
            ) {
                val railOffset = 3.5.dp.toPx()
                val cy = size.height / 2f
                val fillW = size.width * fraction
                val trackColor = cs.outlineVariant
                val progressColor = cs.primary
                // Upper and lower parallel rails (track)
                drawLine(trackColor, Offset(0f, cy - railOffset), Offset(size.width, cy - railOffset), strokeWidth = 1.5.dp.toPx())
                drawLine(trackColor, Offset(0f, cy + railOffset), Offset(size.width, cy + railOffset), strokeWidth = 1.5.dp.toPx())
                // Filled progress rails
                if (fillW > 0f) {
                    drawLine(progressColor, Offset(0f, cy - railOffset), Offset(fillW, cy - railOffset), strokeWidth = 2.dp.toPx())
                    drawLine(progressColor, Offset(0f, cy + railOffset), Offset(fillW, cy + railOffset), strokeWidth = 2.dp.toPx())
                }
                // Center dots every 12dp
                val step = 12.dp.toPx()
                var x = 4.dp.toPx()
                while (x <= size.width - 2.dp.toPx()) {
                    drawCircle(
                        color = if (x <= fillW) progressColor else trackColor,
                        radius = 1.5.dp.toPx(),
                        center = Offset(x, cy),
                    )
                    x += step
                }
            }
            Text(
                text = stageText,
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant,
            )
            Text(
                text = String.format(locale, "ใช้เวลา %.1f วินาที", elapsedSeconds),
                style = MaterialTheme.typography.labelSmall,
                color = cs.onSurfaceVariant.copy(alpha = 0.8f),
            )
        }
    }
}

/**
 * Restore melt choreography (~2.5s):
 * 1) Ripple/wobble (0.35s)
 * 2) ~30 vertical strips falling with staggered correlated delays, accelerating, stretching up to 1.55x,
 *    rounded bottom ends + small accent wave rising/draining at bottom
 * 3) Plain background while [restoreResult] is still pending
 * 4) On success: new app launches from below, stretched tall, overshoots, settles with jelly bounce (900ms) + light haptic
 * 5) On failure: bounces back the captured old screen and calls [onFinished]
 *
 * Releases all bitmaps safely on dispose and blocks touch input while active.
 */
/**
 * Full-screen restore loading state. Unlike the previous screen-melt transition,
 * this keeps the user on a clear loading page while the real restore transaction runs.
 */
@Composable
fun BackupRestoreLoadingOverlay(
    restoreResult: Boolean?,
    onFinished: (Boolean) -> Unit,
) {
    val reducedMotion = LocalReducedMotion.current
    val cs = MaterialTheme.colorScheme
    val successReveal = remember { Animatable(0f) }

    LaunchedEffect(restoreResult, reducedMotion) {
        if (restoreResult == true) {
            if (reducedMotion) {
                successReveal.snapTo(1f)
            } else {
                successReveal.snapTo(0f)
                successReveal.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMediumLow,
                    ),
                )
            }
        } else {
            successReveal.snapTo(0f)
        }
    }

    LaunchedEffect(restoreResult) {
        val result = restoreResult ?: return@LaunchedEffect
        // Keep the success badge visible through its complete reveal/bounce.
        delay(
            when {
                reducedMotion -> 250L
                result -> 1_050L
                else -> 650L
            },
        )
        onFinished(result)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(110f)
            .background(cs.background)
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        event.changes.forEach { it.consume() }
                    }
                }
            }
            .testTag("backup_restore_loading_overlay"),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            when (restoreResult) {
                null -> CircularProgressIndicator(
                    color = cs.primary,
                    strokeWidth = 3.dp,
                    modifier = Modifier.size(52.dp),
                )
                true -> {
                    val reveal = successReveal.value.coerceIn(0f, 1f)
                    Box(
                        modifier = Modifier
                            .size(88.dp)
                            .testTag("backup_restore_success_badge"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = cs.primary.copy(alpha = 0.14f),
                            border = BorderStroke(2.dp, cs.primary.copy(alpha = 0.72f)),
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    scaleX = 0.76f + reveal * 0.24f
                                    scaleY = 0.76f + reveal * 0.24f
                                    alpha = reveal
                                },
                        ) {}
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = cs.primary,
                            modifier = Modifier
                                .size(58.dp)
                                .graphicsLayer {
                                    scaleX = 0.58f + reveal * 0.42f
                                    scaleY = 0.58f + reveal * 0.42f
                                    alpha = reveal
                                },
                        )
                    }
                }
                false -> Icon(
                    imageVector = Icons.Rounded.WarningAmber,
                    contentDescription = null,
                    tint = cs.error,
                    modifier = Modifier.size(56.dp),
                )
            }
            Text(
                text = when (restoreResult) {
                    null -> "กำลังกู้คืนข้อมูลสำรอง"
                    true -> "กู้คืนข้อมูลสำเร็จ"
                    false -> "กู้คืนข้อมูลไม่สำเร็จ"
                },
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
                color = cs.onBackground,
            )
            if (restoreResult == null) {
                Text(
                    text = "กำลังตรวจสอบและนำเข้าข้อมูล โปรดอย่าปิดแอป",
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
fun RestoreMeltAnimationOverlay(
    capturedBitmap: Bitmap?,
    restoreResult: Boolean?, // null = applying, true = success, false = failed
    onFinished: (Boolean) -> Unit,
) {
    val reducedMotion = LocalReducedMotion.current
    val cs = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current

    val wobble = remember { Animatable(0f) }
    val meltProgress = remember { Animatable(0f) }
    val waveProgress = remember { Animatable(0f) }
    val launchProgress = remember { Animatable(0f) }
    var phase by remember { mutableStateOf("wobble") } // wobble | melt | waiting | launch | rollback

    val stripCount = 30
    val stripDelays = remember {
        val rng = Random(42)
        val raw = FloatArray(stripCount) { i ->
            val centerBias = kotlin.math.abs(i - stripCount / 2f) / (stripCount / 2f)
            val base = (1f - centerBias) * 0.18f + rng.nextFloat() * 0.22f
            base
        }
        // Smooth neighbouring strips so drips feel cohesive.
        FloatArray(stripCount) { i ->
            val prev = raw[(i - 1).coerceAtLeast(0)]
            val curr = raw[i]
            val next = raw[(i + 1).coerceAtMost(stripCount - 1)]
            ((prev + curr * 2f + next) / 4f).coerceIn(0f, 0.42f)
        }
    }

    DisposableEffect(capturedBitmap) {
        onDispose {
            if (capturedBitmap != null && !capturedBitmap.isRecycled) {
                capturedBitmap.recycle()
            }
        }
    }

    LaunchedEffect(Unit) {
        if (reducedMotion) {
            phase = "waiting"
            var waited = 0L
            while (restoreResult == null && waited < 20_000L) {
                delay(100L)
                waited += 100L
            }
            onFinished(restoreResult == true)
            return@LaunchedEffect
        }

        // 1) Ripple / wobble (350ms)
        phase = "wobble"
        wobble.animateTo(1f, animationSpec = tween(350, easing = LinearEasing))

        // 2) Vertical strips melt down with accent wave
        phase = "melt"
        meltProgress.animateTo(1f, animationSpec = tween(1100, easing = FastOutSlowInEasing))
        waveProgress.animateTo(1f, animationSpec = tween(250, easing = FastOutSlowInEasing))

        // 3) Wait on plain background while DB/prefs restore applies
        phase = "waiting"
        var waited = 0L
        while (restoreResult == null && waited < 20_000L) {
            delay(80L)
            waited += 80L
        }

        val ok = restoreResult == true
        if (ok) {
            phase = "launch"
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            launchProgress.animateTo(
                1f,
                animationSpec = spring(
                    dampingRatio = 0.58f,
                    stiffness = 220f,
                ),
            )
            delay(180L)
            onFinished(true)
        } else {
            // Bounce old screen back up on failure.
            phase = "rollback"
            meltProgress.animateTo(
                0f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioLowBouncy,
                    stiffness = Spring.StiffnessMediumLow,
                ),
            )
            delay(150L)
            onFinished(false)
        }
    }

    val bitmapImage = remember(capturedBitmap) {
        capturedBitmap?.takeIf { !it.isRecycled }?.asImageBitmap()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(95f)
            .background(cs.background)
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        event.changes.forEach { it.consume() }
                    }
                }
            }
            .testTag("restore_melt_animation_overlay"),
        contentAlignment = Alignment.Center,
    ) {
        if (reducedMotion) {
            Text(
                text = stringResource(R.string.backup_anim_restoring),
                style = MaterialTheme.typography.titleMedium,
                color = cs.onBackground,
            )
        } else if (phase == "launch") {
            val lp = launchProgress.value
            val stretchY = (1.28f - 0.28f * lp).coerceAtLeast(0.95f)
            val scaleX = (0.86f + 0.14f * lp)
            Surface(
                color = cs.surfaceVariant,
                shape = RoundedCornerShape(((1f - lp.coerceIn(0f, 1f)) * 32f).dp),
                border = androidx.compose.foundation.BorderStroke(2.dp, cs.primary.copy(alpha = 0.9f)),
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        translationY = (1f - lp) * size.height * 0.9f
                        this.scaleY = stretchY
                        this.scaleX = scaleX
                        alpha = lp.coerceIn(0f, 1f)
                    },
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = stringResource(R.string.backup_screen_title),
                        style = MaterialTheme.typography.headlineSmall,
                        color = cs.primary,
                    )
                }
            }
        } else if (phase == "waiting") {
            Text(
                text = stringResource(R.string.backup_anim_restoring),
                style = MaterialTheme.typography.labelLarge,
                color = cs.onSurfaceVariant,
            )
        } else {
            val primaryColor = cs.primary
            val fallbackCardColor = cs.surfaceVariant
            val wVal = wobble.value
            val mVal = meltProgress.value
            val drain = waveProgress.value

            Canvas(modifier = Modifier.fillMaxSize()) {
                val stripW = size.width / stripCount.toFloat()
                val wobbleOffset = if (phase == "wobble") sin(wVal * 4f * PI.toFloat()) * 14f else 0f

                for (i in 0 until stripCount) {
                    val d = stripDelays[i]
                    val localT = ((mVal - d) / (1f - d)).coerceIn(0f, 1f)
                    val accel = localT * localT
                    val dropY = accel * size.height * 1.12f
                    val stretch = 1f + accel * 0.55f // stretches up to 1.55x
                    val drawW = stripW + 1.5f
                    val left = i * stripW + wobbleOffset * (if (i % 2 == 0) 1f else 0.7f)
                    val drawH = size.height * stretch
                    val corner = (stripW * 0.45f * localT).coerceAtLeast(0f)

                    val path = Path().apply {
                        addRoundRect(
                            androidx.compose.ui.geometry.RoundRect(
                                left = left,
                                top = dropY,
                                right = left + drawW,
                                bottom = dropY + drawH,
                                bottomLeftCornerRadius = CornerRadius(corner, corner),
                                bottomRightCornerRadius = CornerRadius(corner, corner),
                            ),
                        )
                    }
                    clipPath(path) {
                        if (bitmapImage != null) {
                            val srcX = ((i.toFloat() / stripCount) * bitmapImage.width).roundToInt()
                                .coerceIn(0, (bitmapImage.width - 1).coerceAtLeast(0))
                            val srcW = (bitmapImage.width / stripCount.toFloat()).roundToInt()
                                .coerceAtLeast(1)
                                .coerceAtMost((bitmapImage.width - srcX).coerceAtLeast(1))
                            drawImage(
                                image = bitmapImage,
                                srcOffset = IntOffset(srcX, 0),
                                srcSize = IntSize(srcW, bitmapImage.height),
                                dstOffset = IntOffset(left.roundToInt(), dropY.roundToInt()),
                                dstSize = IntSize(drawW.roundToInt().coerceAtLeast(1), drawH.roundToInt().coerceAtLeast(1)),
                            )
                        } else {
                            drawRoundRect(
                                color = fallbackCardColor,
                                topLeft = Offset(left, dropY),
                                size = Size(drawW, drawH),
                                cornerRadius = CornerRadius(corner, corner),
                            )
                        }
                    }
                }

                // Small accent wave rising and draining at the bottom.
                val waveH = (sin(mVal * PI.toFloat()) * 42f * (1f - drain)).coerceAtLeast(0f)
                if (waveH > 1f) {
                    val wavePath = Path().apply {
                        moveTo(0f, size.height)
                        var x = 0f
                        val step = 24f
                        while (x <= size.width + step) {
                            val y = size.height - waveH - sin((x / 90f) + mVal * 8f) * 10f
                            lineTo(x, y)
                            x += step
                        }
                        lineTo(size.width, size.height)
                        close()
                    }
                    drawPath(wavePath, color = primaryColor.copy(alpha = 0.72f))
                }
            }
            if (bitmapImage == null) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = cs.surface.copy(alpha = 0.92f),
                ) {
                    Text(
                        text = stringResource(R.string.backup_anim_restoring),
                        style = MaterialTheme.typography.titleSmall,
                        color = cs.onSurface,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                    )
                }
            }
        }
    }
}
