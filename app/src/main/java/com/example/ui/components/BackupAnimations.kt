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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Description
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
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.Stroke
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
import com.example.data.backup.BackupDestinationType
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
    destinationType: BackupDestinationType = BackupDestinationType.LOCAL,
    onContinueInBackground: (() -> Unit)? = null,
    onFinished: () -> Unit,
) {
    val reducedMotion = LocalReducedMotion.current
    val cs = MaterialTheme.colorScheme
    val progress = remember { Animatable(0f) }
    val destinationBounce = remember { Animatable(1f) }
    var blinkPhase by remember { mutableIntStateOf(0) }
    var finished by remember { mutableStateOf(false) }

    DisposableEffect(capturedBitmap) {
        onDispose {
            if (capturedBitmap != null && !capturedBitmap.isRecycled) capturedBitmap.recycle()
        }
    }

    val latestDone by androidx.compose.runtime.rememberUpdatedState(backupDone)
    val latestFailed by androidx.compose.runtime.rememberUpdatedState(backupFailed)

    LaunchedEffect(Unit) {
        val startedAt = android.os.SystemClock.elapsedRealtime()
        suspend fun waitForMinimumPresentation() {
            val remaining = 2_000L - (android.os.SystemClock.elapsedRealtime() - startedAt)
            if (remaining > 0L) delay(remaining)
        }

        if (reducedMotion) {
            while (!latestDone && !latestFailed) delay(80L)
            waitForMinimumPresentation()
            if (!finished) {
                finished = true
                onFinished()
            }
            return@LaunchedEffect
        }

        // Visual choreography only; the real backup continues independently.
        progress.animateTo(0.32f, tween(620, easing = FastOutSlowInEasing))
        if (latestFailed) {
            waitForMinimumPresentation()
            if (!finished) {
                finished = true
                onFinished()
            }
            return@LaunchedEffect
        }
        progress.animateTo(0.58f, tween(520, easing = FastOutSlowInEasing))
        destinationBounce.snapTo(1.16f)
        destinationBounce.animateTo(
            1f,
            spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMediumLow),
        )
        if (latestFailed) {
            waitForMinimumPresentation()
            if (!finished) {
                finished = true
                onFinished()
            }
            return@LaunchedEffect
        }
        progress.animateTo(0.78f, tween(420, easing = FastOutSlowInEasing))
        while (!latestDone && !latestFailed) {
            blinkPhase = (blinkPhase + 1) % 8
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
        progress.animateTo(1f, tween(520, easing = FastOutSlowInEasing))
        waitForMinimumPresentation()
        if (!finished) {
            finished = true
            onFinished()
        }
    }

    val p = progress.value.coerceIn(0f, 1f)
    val bitmapImage = remember(capturedBitmap) {
        capturedBitmap?.takeIf { !it.isRecycled }?.asImageBitmap()
    }
    val thaiStage = translateBackupStageToThai(stageLabel)
    val clampedPct = (if (backupDone) 100 else progressPercent).coerceIn(0, 100)
    val elapsedSec = elapsedMs / 1000f
    val isSmb = destinationType == BackupDestinationType.SMB

    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(90f)
            .background(cs.background.copy(alpha = if (reducedMotion) 0.9f else (p * 3.5f).coerceIn(0.6f, 0.96f)))
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) awaitPointerEvent().changes.forEach { it.consume() }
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
                    OutlinedButton(onClick = onContinueInBackground) { Text("ทำต่อในเบื้องหลัง") }
                }
            }
        } else {
            // The captured app screen compresses into a portable backup document.
            if (p < 0.43f) {
                val collapse = (p / 0.34f).coerceIn(0f, 1f)
                val revealCard = ((p - 0.14f) / 0.24f).coerceIn(0f, 1f)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = 1f - 0.72f * collapse
                            scaleY = 1f - 0.68f * collapse
                            translationY = collapse * 26.dp.toPx()
                            alpha = (1f - collapse * 0.82f).coerceIn(0f, 1f)
                        }
                        .clip(RoundedCornerShape((8f + 24f * collapse).dp))
                        .border(2.dp, cs.primary.copy(alpha = 0.82f * revealCard), RoundedCornerShape((8f + 24f * collapse).dp))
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
                    }
                }
            }

            // The document forms before entering its destination.
            if (p in 0.16f..0.60f) {
                val enter = ((p - 0.16f) / 0.20f).coerceIn(0f, 1f)
                val transfer = ((p - 0.40f) / 0.20f).coerceIn(0f, 1f)
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFFE8F2F8),
                    border = BorderStroke(1.5.dp, Color(0xFF8FD9EE)),
                    modifier = Modifier
                        .width(142.dp)
                        .height(174.dp)
                        .graphicsLayer {
                            val scale = (0.62f + enter * 0.38f) * (1f - transfer * 0.48f)
                            scaleX = scale
                            scaleY = scale
                            translationY = -transfer * 42.dp.toPx()
                            alpha = (enter * (1f - transfer)).coerceIn(0f, 1f)
                        },
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Rounded.Description, contentDescription = null, tint = Color(0xFF147C9A), modifier = Modifier.size(52.dp))
                        Text("BACKUP FILE", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = Color(0xFF12394A))
                        repeat(3) { index ->
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(if (index == 2) 0.58f else 0.92f)
                                    .height(4.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF7AA9B9).copy(alpha = 0.75f)),
                            )
                        }
                        Text("ZIP  •  VERIFIED", style = MaterialTheme.typography.labelSmall, color = Color(0xFF286D80))
                    }
                }
            }

            // Local backups enter a folder; SMB backups enter a server rack.
            if (p >= 0.42f && p < 0.96f) {
                val enter = ((p - 0.42f) / 0.18f).coerceIn(0f, 1f)
                val warp = ((p - 0.72f) / 0.24f).coerceIn(0f, 1f)
                val scale = (0.55f + enter * 0.45f) * destinationBounce.value * (1f - warp * 0.76f)
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = Color(0xE9132231),
                    border = BorderStroke(1.8.dp, Color(0xFF5CE1F4).copy(alpha = 0.85f)),
                    modifier = Modifier.graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationY = -warp * 24.dp.toPx()
                        alpha = (enter * (1f - warp)).coerceIn(0f, 1f)
                    },
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (!isSmb) {
                            Icon(Icons.Rounded.Folder, contentDescription = null, tint = Color(0xFF72E4F5), modifier = Modifier.size(58.dp))
                            Text("2seekr-backup", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = Color.White)
                            Text("LOCAL FOLDER", style = MaterialTheme.typography.labelSmall, color = Color(0xFF8CB6C6))
                        } else {
                            repeat(3) { unit ->
                                Row(
                                    modifier = Modifier
                                        .width(176.dp)
                                        .height(30.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color(0xFF172C3C))
                                        .border(1.dp, Color(0xFF4C8497), RoundedCornerShape(8.dp))
                                        .padding(horizontal = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text("NODE 0\${unit + 1}", style = MaterialTheme.typography.labelSmall, color = Color(0xFFD6F5FC))
                                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                        repeat(2) { led ->
                                            Box(
                                                modifier = Modifier
                                                    .size(7.dp)
                                                    .clip(CircleShape)
                                                    .background(if ((blinkPhase + unit + led) % 3 == 0) Color(0xFF71F6BC) else Color(0xFF426B7B)),
                                            )
                                        }
                                    }
                                }
                            }
                            Text("SMB SERVER", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                    }
                }
            }

            // The folder/server collapses into a cyan warp and disappears only after real success.
            if (p >= 0.62f) {
                Canvas(Modifier.fillMaxSize()) {
                    val warp = ((p - 0.62f) / 0.38f).coerceIn(0f, 1f)
                    val center = Offset(size.width / 2f, size.height / 2f - 10.dp.toPx())
                    val radiusBase = 58.dp.toPx() + warp * 74.dp.toPx()
                    repeat(4) { ring ->
                        val pulse = ((blinkPhase * 0.11f + ring * 0.23f) % 1f)
                        drawCircle(
                            color = Color(0xFF67E8F9).copy(alpha = (0.38f * (1f - warp * 0.45f)).coerceIn(0f, 1f)),
                            radius = radiusBase * (0.52f + ring * 0.18f + pulse * 0.08f),
                            center = center,
                            style = Stroke(width = (2.2f - ring * 0.25f).dp.toPx()),
                        )
                    }
                }
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 20.dp, vertical = 44.dp)
                        .alpha((1f - ((p - 0.90f) / 0.10f).coerceIn(0f, 1f))),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    BackupTwinRailProgressCard(
                        title = if (backupDone) "เสร็จแล้ว ✓" else "กำลังสำรอง",
                        percent = clampedPct,
                        stageText = thaiStage,
                        elapsedSeconds = elapsedSec,
                    )
                    if (onContinueInBackground != null && !backupDone && !backupFailed) {
                        OutlinedButton(onClick = onContinueInBackground) { Text("ทำต่อในเบื้องหลัง") }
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
    capturedBitmap: Bitmap? = null,
    onFinished: (Boolean) -> Unit,
) {
    val reducedMotion = LocalReducedMotion.current
    val fractureProgress = remember { Animatable(0f) }
    val rebuildProgress = remember { Animatable(0f) }
    var activeStep by remember { mutableIntStateOf(0) }
    var finished by remember { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current
    val latestResult by androidx.compose.runtime.rememberUpdatedState(restoreResult)
    val latestOnFinished by androidx.compose.runtime.rememberUpdatedState(onFinished)

    DisposableEffect(capturedBitmap) {
        onDispose {
            if (capturedBitmap != null && !capturedBitmap.isRecycled) capturedBitmap.recycle()
        }
    }

    val bitmapImage = remember(capturedBitmap) {
        capturedBitmap?.takeIf { !it.isRecycled }?.asImageBitmap()
    }
    val stars = remember {
        val random = Random(42)
        List(104) { Offset(random.nextFloat(), random.nextFloat()) }
    }

    LaunchedEffect(Unit) {
        if (reducedMotion) {
            for (step in 0..3) {
                activeStep = step
                delay(560L)
            }
        } else {
            fractureProgress.animateTo(1f, tween(720, easing = FastOutSlowInEasing))
            rebuildProgress.animateTo(1f, tween(1_300, easing = FastOutSlowInEasing))
            activeStep = 0
            delay(760L)
            activeStep = 1
            delay(880L)
            activeStep = 2
            delay(880L)
            activeStep = 3
        }

        // SUCCESS is gated on the real database/preferences restore result.
        while (latestResult == null) delay(100L)
        val succeeded = latestResult == true
        activeStep = 4
        if (succeeded && !reducedMotion) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        delay(if (reducedMotion) 300L else 900L)
        if (!finished) {
            finished = true
            latestOnFinished(succeeded)
        }
    }

    val stageNames = listOf(
        "INITIALIZE DATABASE",
        "RESTORE FROM DIRECTORY",
        "RESTORE SETTINGS",
        "RESTORE TABS",
        if (restoreResult == false) "RESTORE FAILED" else "SUCCESS",
    )
    val isSuccess = restoreResult == true
    val isFailure = restoreResult == false
    val progressFraction = if (isSuccess) 1f else (activeStep / 4f).coerceIn(0f, 0.94f)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(110f)
            .background(Color(0xFF020713))
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) awaitPointerEvent().changes.forEach { it.consume() }
                }
            }
            .testTag("backup_restore_loading_overlay"),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            modifier = Modifier.fillMaxSize().testTag("restore_swarm_rebuild_canvas"),
        ) {
            drawCircle(
                color = Color(0xFF10344F).copy(alpha = 0.26f),
                radius = size.maxDimension * 0.54f,
                center = Offset(size.width * 0.52f, size.height * 0.36f),
            )
            stars.forEachIndexed { index, star ->
                drawCircle(
                    color = Color(0xFFB8F2FF).copy(alpha = if (index % 4 == 0) 0.78f else 0.38f),
                    radius = if (index % 9 == 0) 1.8.dp.toPx() else 0.9.dp.toPx(),
                    center = Offset(star.x * size.width, star.y * size.height),
                )
            }

            val columns = 6
            val rows = 8
            val tileWidth = size.width / columns
            val tileHeight = size.height / rows
            val fracture = fractureProgress.value.coerceIn(0f, 1f)
            val rebuild = rebuildProgress.value.coerceIn(0f, 1f)
            if (!reducedMotion && fracture > 0f && rebuild < 1f) {
                for (row in 0 until rows) {
                    for (column in 0 until columns) {
                        val baseX = column * tileWidth
                        val baseY = row * tileHeight
                        val directionX = (column + 0.5f) / columns - 0.5f
                        val directionY = (row + 0.5f) / rows - 0.5f
                        val scatterX = directionX * size.width * 0.32f * fracture * (1f - rebuild)
                        val scatterY = directionY * size.height * 0.34f * fracture * (1f - rebuild)
                        val left = baseX + scatterX
                        val top = baseY + scatterY
                        val tileW = tileWidth * (1f - 0.08f * fracture * (1f - rebuild))
                        val tileH = tileHeight * (1f - 0.08f * fracture * (1f - rebuild))

                        if (bitmapImage != null) {
                            val srcLeft = (column * bitmapImage.width) / columns
                            val srcTop = (row * bitmapImage.height) / rows
                            val srcRight = ((column + 1) * bitmapImage.width / columns).coerceAtLeast(srcLeft + 1)
                            val srcBottom = ((row + 1) * bitmapImage.height / rows).coerceAtLeast(srcTop + 1)
                            clipRect(left, top, left + tileW, top + tileH) {
                                drawImage(
                                    image = bitmapImage,
                                    srcOffset = IntOffset(srcLeft, srcTop),
                                    srcSize = IntSize(
                                        (srcRight - srcLeft).coerceAtLeast(1),
                                        (srcBottom - srcTop).coerceAtLeast(1),
                                    ),
                                    dstOffset = IntOffset(left.roundToInt(), top.roundToInt()),
                                    dstSize = IntSize(
                                        tileW.roundToInt().coerceAtLeast(1),
                                        tileH.roundToInt().coerceAtLeast(1),
                                    ),
                                )
                            }
                        } else {
                            drawRoundRect(
                                color = Color(0xFF17435B).copy(alpha = 0.72f),
                                topLeft = Offset(left, top),
                                size = Size(tileW, tileH),
                                cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx()),
                            )
                        }
                    }
                }
            }

            // Cursor mouse guides the reconstruction swarm back into alignment.
            if (!reducedMotion && fracture > 0.96f && rebuild < 0.99f) {
                val cursorX = size.width * (0.84f - 0.18f * rebuild)
                val cursorY = size.height * (0.78f - 0.52f * rebuild)
                val cursorPath = Path().apply {
                    moveTo(cursorX, cursorY)
                    lineTo(cursorX + 1.dp.toPx(), cursorY + 30.dp.toPx())
                    lineTo(cursorX + 9.dp.toPx(), cursorY + 22.dp.toPx())
                    lineTo(cursorX + 19.dp.toPx(), cursorY + 42.dp.toPx())
                    lineTo(cursorX + 27.dp.toPx(), cursorY + 38.dp.toPx())
                    lineTo(cursorX + 17.dp.toPx(), cursorY + 18.dp.toPx())
                    lineTo(cursorX + 30.dp.toPx(), cursorY + 17.dp.toPx())
                    close()
                }
                drawLine(
                    color = Color(0xFF56DDF5).copy(alpha = 0.78f),
                    start = Offset(cursorX, cursorY),
                    end = Offset(cursorX - 28.dp.toPx(), cursorY + 46.dp.toPx()),
                    strokeWidth = 2.dp.toPx(),
                )
                drawPath(cursorPath, color = Color(0xFF061522))
                drawPath(cursorPath, color = Color.White, style = Stroke(width = 1.8.dp.toPx()))
            }

            if (!reducedMotion && rebuild >= 0.92f && latestResult == null) {
                drawRoundRect(
                    color = Color(0xFF55DFF5).copy(alpha = 0.78f),
                    topLeft = Offset(size.width * 0.12f, size.height * 0.14f),
                    size = Size(size.width * 0.76f, size.height * 0.66f),
                    cornerRadius = CornerRadius(18.dp.toPx(), 18.dp.toPx()),
                    style = Stroke(width = 1.5.dp.toPx()),
                )
            }
        }

        Column(
            modifier = Modifier.fillMaxWidth().widthIn(max = 360.dp).padding(horizontal = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = Color(0xE90A1728),
                border = BorderStroke(1.2.dp, Color(0xFF55DFF5).copy(alpha = 0.78f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(11.dp),
                ) {
                    Text(
                        text = "SWARM REBUILD  //  RESTORE CORE",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF70E7F8),
                    )
                    Text(
                        text = "กำลังกู้คืนข้อมูลสำรอง",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                    )
                    Text(
                        text = when {
                            isSuccess -> "RECONSTRUCTION COMPLETE"
                            isFailure -> "RESTORE TRANSACTION FAILED"
                            else -> "REASSEMBLING APPLICATION STATE"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF96B8CB),
                    )
                    Box(
                        modifier = Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(Color(0xFF183247)),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(progressFraction)
                                .height(4.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF62E6F7)),
                        )
                    }
                    stageNames.forEachIndexed { index, stage ->
                        val complete = isSuccess && index <= 4 || (!isFailure && index < activeStep)
                        val active = !isSuccess && !isFailure && index == activeStep
                        val isTerminalFailure = isFailure && index == 4
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = when {
                                    complete -> "✓"
                                    active -> "◉"
                                    isTerminalFailure -> "×"
                                    else -> "○"
                                },
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = when {
                                    complete -> Color(0xFF74F0B8)
                                    active -> Color(0xFF6DE5F7)
                                    isTerminalFailure -> Color(0xFFFF7888)
                                    else -> Color(0xFF547286)
                                },
                            )
                            Text(
                                text = stage,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (active || complete || isTerminalFailure) FontWeight.Bold else FontWeight.Medium,
                                color = when {
                                    complete -> Color(0xFFD1FFEB)
                                    active -> Color.White
                                    isTerminalFailure -> Color(0xFFFFA0AA)
                                    else -> Color(0xFF7894A7)
                                },
                            )
                            if (active && !reducedMotion) {
                                Spacer(modifier = Modifier.weight(1f))
                                CircularProgressIndicator(
                                    color = Color(0xFF66DFF2),
                                    strokeWidth = 1.8.dp,
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                        }
                    }
                }
            }
            if (!isSuccess && !isFailure) {
                Text("PLEASE KEEP THE APP OPEN", style = MaterialTheme.typography.labelSmall, color = Color(0xFF8BAABD))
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
