package com.example.ui.components

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.compose.ui.res.stringResource
import com.example.R
import com.example.ui.design.LocalReducedMotion
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import androidx.compose.runtime.withFrameNanos
import kotlin.coroutines.resume
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

private const val DESIGN_W = 390f
private const val DESIGN_H = 780f
private const val RESTORE_SUCCESS_START_MS = 9_800L
private const val RESTORE_SUCCESS_MESSAGE_MS = 600L
private const val RESTORE_HOME_REVEAL_MS = 800L
private val SpaceColor = Color(0xFF02040D)
private val Cyan = Color(0xFF66D3E0)
private val Success = Color(0xFF7DF0A8)
private val Failure = Color(0xFFFF5470)
private val HudPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    typeface = Typeface.create("sans-serif-condensed", Typeface.NORMAL)
    textAlign = Paint.Align.LEFT
}
private val SmallPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    typeface = Typeface.create("sans-serif-monospace", Typeface.NORMAL)
    textAlign = Paint.Align.LEFT
}

private data class SpaceStar(val x: Float, val y: Float, val z: Float)
private data class ScreenShard(
    val path: Path,
    val cx: Float,
    val cy: Float,
    val dx: Float,
    val dy: Float,
    val rotation: Float,
    val flip: Float,
    val scale: Float,
    val delay: Float,
)

private fun seededStars(): List<SpaceStar> {
    val random = Random(0x5EED)
    return List(130) {
        SpaceStar(random.nextFloat() * DESIGN_W, random.nextFloat() * DESIGN_H, 0.2f + random.nextFloat() * 0.8f)
    }
}

private fun seededShards(): List<ScreenShard> {
    val random = Random(0x70A57)
    val grid = Array(8) { row ->
        Array(6) { col ->
            val edge = row == 0 || row == 7 || col == 0 || col == 5
            val x = col * DESIGN_W / 5f + if (edge) 0f else random.nextFloat() * 44f - 22f
            val y = row * DESIGN_H / 7f + if (edge) 0f else random.nextFloat() * 44f - 22f
            Offset(x, y)
        }
    }
    val result = ArrayList<ScreenShard>(70)
    for (row in 0 until 7) for (col in 0 until 5) {
        val a = grid[row][col]
        val b = grid[row][col + 1]
        val c = grid[row + 1][col]
        val d = grid[row + 1][col + 1]
        val triangles = if ((row + col) % 2 == 0) {
            listOf(Triple(a, b, d), Triple(a, d, c))
        } else {
            listOf(Triple(a, b, c), Triple(b, d, c))
        }
        triangles.forEach { tri ->
            val cx = (tri.first.x + tri.second.x + tri.third.x) / 3f
            val cy = (tri.first.y + tri.second.y + tri.third.y) / 3f
            val path = Path().apply {
                moveTo(tri.first.x, tri.first.y)
                lineTo(tri.second.x, tri.second.y)
                lineTo(tri.third.x, tri.third.y)
                close()
            }
            val angle = kotlin.math.atan2(cy - 330f, cx - 195f) + random.nextFloat() - 0.5f
            val radius = 50f + random.nextFloat() * 180f
            result += ScreenShard(
                path = path,
                cx = cx,
                cy = cy,
                dx = cos(angle) * radius * 0.7f,
                dy = sin(angle) * radius,
                rotation = (random.nextFloat() * 4f - 2f),
                flip = (random.nextFloat() * 4f - 2f),
                scale = 0.6f + random.nextFloat() * 0.8f,
                delay = random.nextFloat(),
            )
        }
    }
    return result
}

private fun clamp01(value: Float) = value.coerceIn(0f, 1f)
private fun progress(t: Float, a: Float, b: Float) = clamp01((t - a) / (b - a))
private fun easeOutQuart(x: Float): Float {
    val v = 1f - clamp01(x)
    return 1f - v * v * v * v
}
private fun easeInOutQuint(x: Float): Float {
    val v = clamp01(x)
    return if (v < 0.5f) 16f * v * v * v * v * v else 1f - (-(2f * v - 2f)).let { it * it * it * it * it } / 2f
}
private fun easeOutBack(x: Float): Float {
    val v = clamp01(x) - 1f
    return 1f + 1.6f * v * v * v + 0.6f * v * v
}

suspend fun captureWindowBitmapSafe(activity: Activity?): Bitmap? {
    if (activity == null || activity.isFinishing || activity.isDestroyed) return null
    val window = activity.window ?: return null
    val decor = window.decorView
    val width = decor.width
    val height = decor.height
    if (width <= 0 || height <= 0) return null
    val maxDimension = 960
    val scale = if (max(width, height) > maxDimension) maxDimension.toFloat() / max(width, height).toFloat() else 1f
    val outWidth = (width * scale).toInt().coerceAtLeast(1)
    val outHeight = (height * scale).toInt().coerceAtLeast(1)
    return try {
        val bitmap = Bitmap.createBitmap(outWidth, outHeight, Bitmap.Config.ARGB_8888)
        suspendCancellableCoroutine { continuation ->
            try {
                PixelCopy.request(
                    window,
                    Rect(0, 0, width, height),
                    bitmap,
                    { result ->
                        if (continuation.isActive) {
                            if (result == PixelCopy.SUCCESS) continuation.resume(bitmap)
                            else {
                                bitmap.recycle()
                                continuation.resume(null)
                            }
                        } else bitmap.recycle()
                    },
                    Handler(Looper.getMainLooper()),
                )
            } catch (_: Throwable) {
                bitmap.recycle()
                if (continuation.isActive) continuation.resume(null)
            }
        }
    } catch (_: Throwable) {
        null
    }
}

private fun DrawScope.drawLabel(
    value: String,
    x: Float,
    y: Float,
    size: Float,
    color: Color,
    mono: Boolean = false,
    center: Boolean = false,
) {
    val paint = if (mono) SmallPaint else HudPaint
    paint.textSize = size
    paint.color = color.toArgb()
    paint.textAlign = if (center) Paint.Align.CENTER else Paint.Align.LEFT
    drawContext.canvas.nativeCanvas.drawText(value, x, y, paint)
}

private val PixelTechGlyphs = mapOf(
    'R' to listOf("110", "101", "110", "101", "101"),
    'E' to listOf("111", "100", "110", "100", "111"),
    'S' to listOf("111", "100", "111", "001", "111"),
    'T' to listOf("111", "010", "010", "010", "010"),
    'O' to listOf("111", "101", "101", "101", "111"),
    'V' to listOf("101", "101", "101", "101", "010"),
    'I' to listOf("111", "010", "010", "010", "111"),
    'F' to listOf("111", "100", "110", "100", "100"),
    'D' to listOf("110", "101", "101", "101", "110"),
    'N' to listOf("101", "111", "111", "111", "101"),
    'P' to listOf("110", "101", "110", "100", "100"),
    'G' to listOf("111", "100", "101", "101", "111"),
)

/**
 * Compact 3x5 pixel lettering reserved for the restore ring's center status.
 * Drawing the glyphs as square modules keeps the treatment crisp at every canvas scale
 * without changing the surrounding animation or requiring an additional font asset.
 */
private fun DrawScope.drawPixelTechLabel(
    value: String,
    centerX: Float,
    centerY: Float,
    color: Color,
) {
    val text = value.uppercase()
    val module = 1.75f
    val totalWidth = text.fold(0f) { width, character ->
        width + if (character == ' ') 2.15f * module else 3.75f * module
    } - 0.75f * module
    var cursorX = centerX - totalWidth / 2f
    val topY = centerY - 2.5f * module

    text.forEach { character ->
        if (character == ' ') {
            cursorX += 2.15f * module
        } else {
            val glyph = PixelTechGlyphs[character] ?: return@forEach
            glyph.forEachIndexed { row, pattern ->
                pattern.forEachIndexed { column, bit ->
                    if (bit == '1') {
                        val x = cursorX + column * module
                        val y = topY + row * module
                        drawRect(
                            color.copy(alpha = 0.18f),
                            topLeft = Offset(x - 0.35f, y - 0.35f),
                            size = Size(module + 0.7f, module + 0.7f),
                        )
                        drawRect(
                            color,
                            topLeft = Offset(x + 0.12f, y + 0.12f),
                            size = Size(module * 0.76f, module * 0.76f),
                        )
                    }
                }
            }
            cursorX += 3.75f * module
        }
    }
}

private fun DrawScope.drawSpaceBackground(
    time: Float,
    stars: List<SpaceStar>,
    warp: Float = 0f,
) {
    drawRect(SpaceColor, size = Size(DESIGN_W, DESIGN_H))
    drawCircle(
        brush = Brush.radialGradient(
            listOf(Color(0x993B2A8A), Color(0x003B2A8A)),
            center = Offset(330f, 150f),
            radius = 340f,
        ),
        radius = 340f,
        center = Offset(330f, 150f),
    )
    drawCircle(
        brush = Brush.radialGradient(
            listOf(Color(0x660B6F80), Color(0x000B6F80)),
            center = Offset(30f, 620f),
            radius = 340f,
        ),
        radius = 340f,
        center = Offset(30f, 620f),
    )
    val floorAlpha = 0.16f
    for (i in -8..8) {
        drawLine(
            color = Cyan.copy(alpha = floorAlpha),
            start = Offset(195f + 8f * i, 560f),
            end = Offset(195f + 90f * i, 780f),
            strokeWidth = 1f,
        )
    }
    for (i in 0 until 9) {
        val phase = ((i + 0.8f * time) % 9f + 9f) % 9f / 9f
        val y = 560f + 220f * phase * phase
        drawLine(Cyan.copy(alpha = floorAlpha), Offset(0f, y), Offset(DESIGN_W, y), 1f)
    }
    stars.forEach { star ->
        val y = (star.y + 22f * time * star.z) % DESIGN_H
        val x = if (warp > 0f) 195f + (star.x - 195f) * (1f + 0.22f * warp) else star.x
        val radius = 1.8f * star.z
        if (warp > 0.01f) {
            val dx = x - 195f
            val dy = y - 550f
            val length = 160f * warp * star.z
            val mag = kotlin.math.sqrt(dx * dx + dy * dy).coerceAtLeast(1f)
            drawLine(
                color = Color.White.copy(alpha = 0.2f + 0.45f * star.z),
                start = Offset(x - dx / mag * length, y - dy / mag * length),
                end = Offset(x, y),
                strokeWidth = max(0.8f, star.z * 1.8f),
                cap = StrokeCap.Round,
            )
        } else {
            drawCircle(Color.White.copy(alpha = star.z), radius, Offset(x, y))
        }
    }
}

private fun DrawScope.drawHud(
    label: String,
    actualPercent: Int?,
    progressWidth: Float,
    spinnerAngle: Float,
    paintColor: Color = Cyan,
) {
    val inset = 10f
    val length = 24f
    val points = listOf(
        Offset(inset, inset) to Offset(inset + length, inset),
        Offset(inset, inset) to Offset(inset, inset + length),
        Offset(DESIGN_W - inset, inset) to Offset(DESIGN_W - inset - length, inset),
        Offset(DESIGN_W - inset, inset) to Offset(DESIGN_W - inset, inset + length),
        Offset(inset, DESIGN_H - inset) to Offset(inset + length, DESIGN_H - inset),
        Offset(inset, DESIGN_H - inset) to Offset(inset, DESIGN_H - inset - length),
        Offset(DESIGN_W - inset, DESIGN_H - inset) to Offset(DESIGN_W - inset - length, DESIGN_H - inset),
        Offset(DESIGN_W - inset, DESIGN_H - inset) to Offset(DESIGN_W - inset, DESIGN_H - inset - length),
    )
    points.forEach { drawLine(paintColor.copy(alpha = 0.7f), it.first, it.second, 2f) }
    drawLabel(label.uppercase().take(32), 24f, 32f, 10f, paintColor, mono = true)
    if (actualPercent != null) {
        drawLabel(actualPercent.coerceIn(0, 100).toString().padStart(3, ' ') + "%", 366f, 32f, 10f, paintColor, mono = true)
    } else {
        drawArc(
            color = paintColor,
            startAngle = spinnerAngle,
            sweepAngle = 90f,
            useCenter = false,
            topLeft = Offset(354f, 20f),
            size = Size(12f, 12f),
            style = Stroke(1.7f),
        )
    }
    drawRect(paintColor.copy(alpha = 0.22f), Offset(24f, 40f), Size(342f, 2f))
    if (actualPercent != null) {
        drawRect(paintColor, Offset(24f, 40f), Size(342f * actualPercent.coerceIn(0, 100) / 100f, 2f))
    } else if (progressWidth > 0f) {
        drawRect(paintColor, Offset(24f, 40f), Size(342f * clamp01(progressWidth), 2f))
    }
}

private fun DrawScope.drawRestoreShard(
    image: androidx.compose.ui.graphics.ImageBitmap,
    shard: ScreenShard,
    time: Float,
) {
    val explode = easeOutQuart(progress(time, 0.7f, 1.9f))
    val start = 2.2f + 2.4f * shard.delay
    val settle = progress(time, start, start + 1f)
    val k = explode * (1f - easeOutBack(settle))
    val x = shard.cx + shard.dx * k
    val y = shard.cy + shard.dy * k + sin(1.7f * time + 9f * shard.delay) * 6f * k
    val scale = 1f + (shard.scale - 1f) * k
    val fold = cos(shard.flip * k).coerceAtLeast(0.05f)
    withTransform({
        translate(x - shard.cx, y - shard.cy)
        rotate(shard.rotation * k * 57.29578f, Offset(shard.cx, shard.cy))
        scale(scale * fold, scale, Offset(shard.cx, shard.cy))
    }) {
        clipPath(shard.path) {
            drawImage(
                image,
                dstOffset = IntOffset(0, 0),
                dstSize = IntSize(DESIGN_W.toInt(), DESIGN_H.toInt()),
            )
        }
        val edgeAlpha = if (settle < 1f) min(1f, abs(k) * 4f) * 0.7f
        else 1f - progress(time, start + 1f, start + 1.4f)
        drawPath(
            shard.path,
            color = (if (settle < 1f) Cyan else Color.White).copy(alpha = edgeAlpha.coerceIn(0f, 1f)),
            style = Stroke(if (settle < 1f) 1f else 1.4f),
        )
    }
}

private fun DrawScope.drawCursor(x: Float, y: Float, alpha: Float) {
    if (alpha <= 0.01f) return
    val pointer = Path().apply {
        moveTo(x, y)
        lineTo(x, y + 18f)
        lineTo(x + 4f, y + 14f)
        lineTo(x + 8f, y + 21f)
        lineTo(x + 12f, y + 19f)
        lineTo(x + 8f, y + 12f)
        lineTo(x + 14f, y + 12f)
        close()
    }
    drawPath(pointer, Color.White.copy(alpha = alpha))
    drawPath(pointer, Cyan.copy(alpha = alpha), style = Stroke(1.5f))
}

private fun DrawScope.drawRestoreFrame(
    timeMs: Long,
    image: androidx.compose.ui.graphics.ImageBitmap,
    stars: List<SpaceStar>,
    shards: List<ScreenShard>,
    stageLabel: String,
    restoreSucceeded: Boolean,
    successElapsedMs: Long,
    homeRevealElapsedMs: Long,
) {
    val time = timeMs / 1000f
    drawSpaceBackground(time, stars)
    if (time < 0.7f) {
        drawImage(image, dstOffset = IntOffset.Zero, dstSize = IntSize(390, 780))
        val amount = (time / 0.7f) * 30f
        for (i in 0 until 14) {
            val y = i * DESIGN_H / 14f
            val h = (DESIGN_H / 14f) * (0.4f + (i % 4) * 0.15f)
            val offset = sin((i * 17f) + time * 62f) * amount
            drawImage(
                image,
                srcOffset = IntOffset(0, y.toInt()),
                srcSize = IntSize(390, h.toInt().coerceAtLeast(1).coerceAtMost(780 - y.toInt())),
                dstOffset = IntOffset(offset.toInt(), y.toInt()),
                dstSize = IntSize(390, h.toInt().coerceAtLeast(1)),
            )
            drawRect(
                if (i % 2 == 0) Color(0x55FF286E) else Color(0x5528F0FF),
                Offset(offset - 30f, y),
                Size(390f, 2f + amount * 0.2f),
            )
        }
    } else {
        if (time < 5.6f) {
            shards.forEach { shard -> drawRestoreShard(image, shard, time) }
        } else {
            drawImage(image, dstOffset = IntOffset.Zero, dstSize = IntSize(390, 780))
        }
        val explode = easeOutQuart(progress(time, 0.7f, 1.9f))
        if (time < 1.9f) {
            drawCircle(
                color = Cyan.copy(alpha = 1f - progress(time, 0.7f, 1.9f)),
                radius = explode * 440f,
                center = Offset(195f, 330f),
                style = Stroke(6f),
            )
        }
        if (time in 1.4f..5.9f) {
            shards.forEach { shard ->
                val start = 2.2f + 2.4f * shard.delay
                val phase = progress(time, start - 0.8f, start)
                val eased = easeInOutQuint(phase)
                val x = shard.cx + shard.dx * (1f - eased) * 2.4f
                val y = shard.cy + shard.dy * (1f - eased) * 2.4f
                val current = progress(time, start - 0.8f, start + 1.3f)
                val alpha = (1f - progress(time, start + 1f, start + 1.3f)).coerceIn(0f, 1f)
                if (alpha > 0.01f) {
                    drawLine(Cyan.copy(alpha = alpha * 0.45f), Offset(x, y), Offset(shard.cx, shard.cy), 1.5f)
                    drawCursor(
                        x = x + (shard.cx - x) * current,
                        y = y + (shard.cy - y) * current,
                        alpha = alpha,
                    )
                }
            }
        }
    }
    if (time in 5.9f..6.6f) {
        val y = progress(time, 5.9f, 6.6f) * 870f
        drawRect(
            Brush.verticalGradient(
                listOf(Color.Transparent, Cyan.copy(alpha = 0.24f), Color.Transparent),
                startY = y - 90f,
                endY = y,
            ),
            Offset(0f, y - 90f),
            Size(DESIGN_W, 90f),
        )
        drawRect(Color.White.copy(alpha = 0.85f), Offset(0f, y), Size(DESIGN_W, 2f))
    }
    if (time >= 0.7f && time < 5.9f) {
        drawHud("REBUILDING INTERFACE", null, progress(time, 2.2f, 5.9f), time * 160f)
    } else if (time >= 5.9f) {
        drawHud("RESTORE PROCESS", null, 0f, time * 160f)
    }
    if (time >= 6.5f) {
        val panelIn = easeOutQuart(progress(time, 6.5f, 6.9f))
        drawRect(Color(0xCC00040A).copy(alpha = panelIn), Offset.Zero, Size(DESIGN_W, DESIGN_H))
        val ringSweep = if (restoreSucceeded) 360f else 90f
        drawCircle(Cyan.copy(alpha = 0.2f * panelIn), 70f, Offset(195f, 240f), style = Stroke(8f))
        drawArc(
            color = if (restoreSucceeded) Success else Cyan,
            startAngle = -90f,
            sweepAngle = ringSweep,
            useCenter = false,
            topLeft = Offset(125f, 170f),
            size = Size(140f, 140f),
            style = Stroke(8f, cap = StrokeCap.Round),
        )
        if (!restoreSucceeded) {
            drawArc(
                color = Cyan.copy(alpha = 0.9f),
                startAngle = time * 110f,
                sweepAngle = 70f,
                useCenter = false,
                topLeft = Offset(105f, 150f),
                size = Size(180f, 180f),
                style = Stroke(1.5f),
            )
        }
        val liveLabel = stageLabel.ifBlank { "กำลังประมวลผลการกู้คืนข้อมูล" }
        drawPixelTechLabel(if (restoreSucceeded) "RESTORE VERIFIED" else "RESTORE IN PROGRESS", centerX = 195f, centerY = 240f, color = if (restoreSucceeded) Success else Cyan)
        drawRoundRect(
            Color(0xFF121618),
            Offset(28f, 362f),
            Size(334f, 184f),
            CornerRadius(10f),
        )
        drawRoundRect(
            Cyan.copy(alpha = 0.75f * panelIn),
            Offset(28f, 362f),
            Size(334f, 184f),
            CornerRadius(10f),
            style = Stroke(1.2f),
        )
        drawLabel("> " + liveLabel.take(38), 46f, 410f, 14f, Color.White)
        drawLabel(
            if (restoreSucceeded) "OK" else "WAIT",
            342f,
            410f,
            12f,
            if (restoreSucceeded) Success else Cyan,
            mono = true,
        )
        drawLine(Cyan.copy(alpha = 0.18f), Offset(46f, 430f), Offset(344f, 430f), 1f)
        drawLabel("สถานะจากการทำงานจริง", 46f, 458f, 11f, Color(0xFF9CB9C0))
        drawLabel(
            if (restoreSucceeded) "ข้อมูลได้รับการตรวจสอบและใช้แล้ว" else "รอผลจากฐานข้อมูลและระบบจัดเก็บ",
            46f,
            485f,
            11f,
            Color.White.copy(alpha = 0.9f),
        )
        drawRect(Cyan.copy(alpha = 0.18f), Offset(46f, 526f), Size(298f, 4f))
        drawRect(
            if (restoreSucceeded) Success else Cyan,
            Offset(46f, 526f),
            Size(if (restoreSucceeded) 298f else 44f, 4f),
        )
        if (restoreSucceeded) {
            val elapsed = successElapsedMs.coerceAtLeast(0L)
            if (homeRevealElapsedMs < 0L) {
                // Claude draft: hold the verified SUCCESS state before navigating Home.
                val pulse = easeOutQuart(
                    progress(elapsed.toFloat() / 1000f, 0f, RESTORE_SUCCESS_MESSAGE_MS / 1000f),
                )
                drawCircle(
                    color = Success.copy(alpha = 0.9f - pulse * 0.18f),
                    radius = 70f + 34f * pulse,
                    center = Offset(195f, 240f),
                    style = Stroke(4f),
                )
                drawLabel("SUCCESS", 195f, 612f, 30f + 6f * pulse, Success, center = true)
                drawLabel("กำลังกลับสู่หน้าแรก", 195f, 644f, 12f, Color.White.copy(alpha = 0.86f), center = true)
            } else {
                // The app has already prepared Home behind this overlay. Reveal it
                // through the 800 ms circular aperture before disposing the overlay.
                val reveal = easeInOutQuint(
                    progress(homeRevealElapsedMs.toFloat() / 1000f, 0f, RESTORE_HOME_REVEAL_MS / 1000f),
                )
                val radius = 520f * reveal
                if (reveal > 0f) {
                    drawCircle(
                        Color.Transparent,
                        radius = radius,
                        center = Offset(195f, 390f),
                        blendMode = BlendMode.Clear,
                    )
                    drawCircle(
                        Cyan.copy(alpha = 1f - 0.62f * reveal),
                        radius,
                        Offset(195f, 390f),
                        style = Stroke(4f),
                    )
                }
            }
        }
    }
}

private fun DrawScope.drawBackupDocument(
    image: androidx.compose.ui.graphics.ImageBitmap?,
    time: Float,
) {
    val k = easeInOutQuint(progress(time, 0.7f, 1.8f))
    val m = easeInOutQuint(progress(time, 2f, 3.1f))
    val centerX = 195f + 80f * sin(PI.toFloat() * m)
    val centerY = (390f + (270f - 390f) * k) * (1f - m) + 566f * m
    val shrink = 1f + (0.45f - 1f) * m
    val width = (390f + (130f - 390f) * k) * shrink
    val height = (780f + (165f - 780f) * k) * shrink
    val left = centerX - width / 2f
    val top = centerY - height / 2f
    val fold = 36f * k * shrink
    if (time >= 3.15f) return
    val shape = Path().apply {
        moveTo(left, top)
        lineTo(left + width - fold, top)
        lineTo(left + width, top + fold)
        lineTo(left + width, top + height)
        lineTo(left, top + height)
        close()
    }
    withTransform({
        rotate((1f - m) * 2.5f * sin(time * 3f), Offset(centerX, centerY))
    }) {
        clipPath(shape) {
            if (image != null) {
                drawImage(
                    image,
                    dstOffset = IntOffset(left.toInt(), top.toInt()),
                    dstSize = IntSize(width.toInt().coerceAtLeast(1), height.toInt().coerceAtLeast(1)),
                )
            } else {
                drawRect(Color(0xFF121618), Offset(left, top), Size(width, height))
            }
            drawRect(Color(0xE606303C), Offset(left, top), Size(width, height))
            for (i in 0 until 7) {
                val barW = if (i % 3 == 2) width * 0.4f else width * 0.7f
                drawRoundRect(
                    Cyan.copy(alpha = 0.54f),
                    Offset(centerX - barW / 2f, centerY - height * 0.26f + height * 0.1f * i),
                    Size(barW, max(2f, height * 0.025f)),
                    CornerRadius(2f),
                )
            }
        }
        drawPath(shape, Color.White.copy(alpha = k), style = Stroke(2f))
        drawPath(shape, Cyan.copy(alpha = 0.65f * k), style = Stroke(4f))
    }
}

private fun DrawScope.drawDestination(server: Boolean, time: Float) {
    val up = easeOutQuart(progress(time, 1.3f, 2.1f))
    val alpha = up.coerceIn(0f, 1f)
    if (server) {
        for (i in 0 until 3) {
            val top = 510f + i * 36f + (1f - up) * 80f
            drawRoundRect(Color(0xFF16353C).copy(alpha = alpha), Offset(125f, top), Size(140f, 32f), CornerRadius(5f))
            drawRoundRect(Cyan.copy(alpha = 0.75f * alpha), Offset(125f, top), Size(140f, 32f), CornerRadius(5f), style = Stroke(1.2f))
            drawCircle(if ((time * 6.25f).toInt() % 3 == i) Success.copy(alpha = alpha) else Cyan.copy(alpha = 0.5f * alpha), 4f, Offset(238f, top + 16f))
        }
        drawLabel("SERVER / SMB", 195f, 655f, 12f, Cyan, mono = true, center = true)
    } else {
        val tabTop = 482f + (1f - up) * 80f
        val bodyTop = 496f + (1f - up) * 80f
        drawRoundRect(Color(0xFF1F6D79).copy(alpha = alpha), Offset(115f, tabTop), Size(70f, 26f), CornerRadius(7f))
        drawRoundRect(Color(0xFF3AA9B8).copy(alpha = alpha), Offset(115f, bodyTop), Size(160f, 108f), CornerRadius(10f))
        drawRoundRect(Color.White.copy(alpha = 0.65f * alpha), Offset(115f, bodyTop), Size(160f, 108f), CornerRadius(10f), style = Stroke(1f))
        drawLabel("2SEEKR BACKUP", 195f, 650f, 12f, Cyan, mono = true, center = true)
    }
}

private fun DrawScope.drawBackupFrame(
    elapsedMs: Long,
    timelineMs: Long,
    image: androidx.compose.ui.graphics.ImageBitmap?,
    stars: List<SpaceStar>,
    stageLabel: String,
    actualPercent: Int,
    server: Boolean,
    done: Boolean,
) {
    val time = timelineMs / 1000f
    val warp = progress(time, 3.8f, 4.7f)
    val acceleratedTime = time + 8f * easeInOutQuint(progress(time, 3.8f, 5f))
    drawSpaceBackground(acceleratedTime, stars, warp)
    if (time < 0.8f) {
        drawRect(Color.White.copy(alpha = 0.04f), Offset.Zero, Size(DESIGN_W, DESIGN_H))
        val scanY = progress(time, 0f, 0.8f) * 870f
        drawRect(
            Brush.verticalGradient(listOf(Color.Transparent, Cyan.copy(alpha = 0.27f), Color.Transparent), scanY - 90f, scanY),
            Offset(0f, scanY - 90f),
            Size(DESIGN_W, 90f),
        )
        drawLine(Color.White, Offset(0f, scanY), Offset(DESIGN_W, scanY), 2f)
    }
    drawDestination(server, time)
    drawBackupDocument(image, time)
    val m = easeInOutQuint(progress(time, 2f, 3.1f))
    if (m > 0f && m < 1f) {
        for (i in 0 until 29) {
            val particleT = (m - 0.012f * i).coerceAtLeast(0f)
            val x = 195f + 80f * sin(PI.toFloat() * particleT) + sin(7f * i + time * 9f) * i
            val y = 390f + 176f * particleT + cos(5f * i + time * 7f) * 0.6f * i
            val radius = 6f * (1f - i / 30f)
            drawRect(Cyan.copy(alpha = 0.72f * (1f - i / 30f)), Offset(x, y), Size(radius, radius), blendMode = BlendMode.Plus)
        }
    }
    val up = easeOutQuart(progress(time, 1.3f, 2.1f))
    val glow = if (time in 3.1f..3.8f) sin(PI.toFloat() * progress(time, 3.1f, 3.8f)) else 0f
    drawCircle(Cyan.copy(alpha = (up * (1f - warp) * (0.14f + 0.24f * glow)).coerceIn(0f, 1f)), 108f + 28f * glow, Offset(195f, 628f))
    drawArc(Cyan.copy(alpha = up * (1f - warp)), 2f * time * 57.29578f, 258f, false, Offset(85f, 518f), Size(220f, 220f), style = Stroke(4f))
    drawArc(Cyan.copy(alpha = up * (1f - warp) * 0.6f), -time * 57.29578f, 172f, false, Offset(55f, 488f), Size(280f, 280f), style = Stroke(2f))
    if (time >= 4.65f) {
        val u = easeOutQuart(progress(time, 4.65f, 5.5f))
        drawCircle(Color.White.copy(alpha = 1f - u), 230f * u, Offset(195f, 550f), style = Stroke(5f))
        drawCircle(Cyan.copy(alpha = 1f - u), 140f * u, Offset(195f, 550f), style = Stroke(2f))
    }
    if (done && time >= 4.8f) {
        val u = progress(time, 4.8f, 5.3f)
        drawLabel("BACKUP COMPLETE", 195f, 400f + 20f * (1f - easeOutQuart(u)), 28f, Success.copy(alpha = u), center = true)
        drawLabel("สำรองข้อมูลสำเร็จ", 195f, 432f, 15f, Success.copy(alpha = u), center = true)
    }
    if (time <= 6f) {
        val phase = when {
            time < 0.8f -> "CAPTURE"
            time < 2f -> "PACKAGE"
            time < 4.7f -> "TRANSFER"
            else -> "COMPLETE"
        }
        val label = if (stageLabel.isBlank()) phase else stageLabel.take(28)
        drawHud(label, if (actualPercent > 0 || done) actualPercent.coerceAtLeast(if (done) 100 else 0) else null, progress(time, 0f, 4.7f), elapsedMs / 4f)
    }
}

@Composable
private fun FrameClock(enabled: Boolean): androidx.compose.runtime.MutableLongState {
    val frameMs = remember { androidx.compose.runtime.mutableLongStateOf(0L) }
    LaunchedEffect(enabled) {
        if (!enabled) return@LaunchedEffect
        var startNanos = 0L
        while (enabled) {
            withFrameNanos { frameNanos ->
                if (startNanos == 0L) startNanos = frameNanos
                frameMs.longValue = ((frameNanos - startNanos) / 1_000_000L).coerceAtLeast(0L)
            }
        }
    }
    return frameMs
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
    failureReason: String? = null,
    destinationIsServer: Boolean = false,
    onFinished: () -> Unit,
) {
    val reducedMotion = LocalReducedMotion.current
    val stars = remember { seededStars() }
    val image = remember(capturedBitmap) { capturedBitmap?.takeIf { !it.isRecycled }?.asImageBitmap() }
    val fallback = reducedMotion || image == null
    val frame = FrameClock(enabled = !fallback)
    var resultAtMs by remember { mutableLongStateOf(-1L) }
    var finished by remember { mutableStateOf(false) }
    // Do not manually recycle capturedBitmap. Compose may still hold its
    // ImageBitmap in a recorded GraphicsLayer for the final frame after this
    // composable leaves the composition; recycle() can crash that pending draw.
    // The Bitmap is reclaimed normally after Compose releases its references.
    LaunchedEffect(backupDone) {
        if (backupDone && resultAtMs < 0L) resultAtMs = frame.longValue
    }
    LaunchedEffect(backupDone, backupFailed, fallback) {
        if (fallback) {
            if (backupDone && !backupFailed) {
                delay(300L)
                if (!finished) {
                    finished = true
                    onFinished()
                }
            }
        } else if (backupDone && !backupFailed) {
            // Wait for the minimum capture/package sequence, then give the real
            // successful write its full warp-and-reveal beat.
            val warpStart = max(3_800L, frame.longValue)
            val finishAt = warpStart + 3_000L
            while (frame.longValue < finishAt) delay(16L)
            if (!finished) {
                finished = true
                onFinished()
            }
        }
    }
    val resultAt = resultAtMs
    Box(
        Modifier.fillMaxSize().zIndex(100f).background(SpaceColor).testTag("backup_vault_animation_overlay"),
    ) {
        if (fallback) {
            BackupPlainProgress(
                title = if (backupFailed) "สำรองข้อมูลไม่สำเร็จ" else if (backupDone) "สำรองข้อมูลสำเร็จ" else "กำลังสำรองข้อมูล",
                detail = failureReason ?: stageLabel.ifBlank { "ระบบกำลังบันทึกและตรวจสอบไฟล์สำรอง" },
                done = backupDone,
                failed = backupFailed,
            )
            if (backupFailed) {
                BackupResultPanel(
                    title = "สำรองข้อมูลไม่สำเร็จ",
                    detail = failureReason ?: stageLabel.ifBlank { "ระบบไม่สามารถยืนยันไฟล์สำรองได้" },
                    success = false,
                    onClose = {
                        if (!finished) {
                            finished = true
                            onFinished()
                        }
                    },
                )
            }
        } else {
            Canvas(
                Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.testTag("backup_cosmic_canvas"),
            ) {
                drawRect(SpaceColor, size = size)
                val scale = min(size.width / DESIGN_W, size.height / DESIGN_H)
                val left = (size.width - DESIGN_W * scale) / 2f
                val top = (size.height - DESIGN_H * scale) / 2f
                withTransform({ translate(left, top); scale(scale, scale, Offset.Zero) }) {
                    val elapsed = frame.longValue
                    val timeline = when {
                        elapsed < 3_800L -> elapsed
                        !backupDone -> 3_800L + (elapsed % 480L)
                        else -> 3_800L + (elapsed - max(3_800L, resultAt))
                    }
                    drawBackupFrame(
                        elapsedMs = elapsedMs,
                        timelineMs = timeline,
                        image = image,
                        stars = stars,
                        stageLabel = stageLabel,
                        actualPercent = progressPercent,
                        server = destinationIsServer,
                        done = backupDone,
                    )
                }
            }
            if (backupFailed) {
                BackupResultPanel(
                    title = "สำรองข้อมูลไม่สำเร็จ",
                    detail = failureReason ?: stageLabel.ifBlank { "ระบบไม่สามารถยืนยันไฟล์สำรองได้" },
                    success = false,
                    onClose = {
                        if (!finished) {
                            finished = true
                            onFinished()
                        }
                    },
                )
            } else if (!backupDone && onContinueInBackground != null) {
                OutlinedButton(
                    onClick = onContinueInBackground,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 26.dp),
                ) { Text("ทำต่อในเบื้องหลัง") }
            }
        }
    }
}

@Composable
private fun BackupPlainProgress(title: String, detail: String, done: Boolean, failed: Boolean) {
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground,
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(28.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (!done && !failed) CircularProgressIndicator()
            Text(title, style = MaterialTheme.typography.headlineSmall)
            Text(detail, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun BackupResultPanel(
    title: String,
    detail: String,
    success: Boolean,
    onClose: () -> Unit,
    onRetry: (() -> Unit)? = null,
) {
    Surface(
        modifier = Modifier.fillMaxSize().zIndex(2f),
        color = Color(0xEE02040D),
        contentColor = Color.White,
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(28.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(if (success) "✓" else "!", style = MaterialTheme.typography.displayLarge, color = if (success) Success else Failure)
            Text(title, style = MaterialTheme.typography.headlineSmall, color = if (success) Success else Failure)
            Text(detail, style = MaterialTheme.typography.bodyMedium)
            if (onRetry != null) {
                Button(onClick = onRetry) { Text("ลองใหม่") }
            }
            OutlinedButton(onClick = onClose) { Text("ปิด") }
        }
    }
}

@Composable
fun BackupRestoreLoadingOverlay(
    restoreResult: Boolean?,
    onFinished: (Boolean) -> Unit,
    onPrepareHome: (onReady: () -> Unit) -> Unit = { onReady -> onReady() },
    capturedBitmap: Bitmap? = null,
    stageLabel: String = "กำลังนำเข้าข้อมูลจากไฟล์สำรอง",
    failureReason: String? = null,
    onRetry: (() -> Unit)? = null,
) {
    val reducedMotion = LocalReducedMotion.current
    val image = remember(capturedBitmap) { capturedBitmap?.takeIf { !it.isRecycled }?.asImageBitmap() }
    val stars = remember { seededStars() }
    val shards = remember { seededShards() }
    val fallback = reducedMotion || image == null
    val frame = FrameClock(enabled = !fallback)
    var successStartMs by remember { mutableLongStateOf(-1L) }
    var homeRevealStartMs by remember { mutableLongStateOf(-1L) }
    var finished by remember { mutableStateOf(false) }
    // Do not manually recycle capturedBitmap. Compose may still hold its
    // ImageBitmap in a recorded GraphicsLayer for the final frame after this
    // composable leaves the composition; recycle() can crash that pending draw.
    // The Bitmap is reclaimed normally after Compose releases its references.
    LaunchedEffect(restoreResult, fallback) {
        when (restoreResult) {
            null -> Unit
            // Keep the failure screen open until the user chooses Retry or Close.
            false -> Unit
            true -> {
                if (fallback) {
                    delay(250L)
                } else {
                    val start = max(frame.longValue, RESTORE_SUCCESS_START_MS)
                    successStartMs = start
                    // SUCCESS remains visible for 600 ms, matching the draft.
                    while (frame.longValue < start + RESTORE_SUCCESS_MESSAGE_MS) delay(16L)
                }

                // Navigate the real browser state while the overlay remains mounted.
                // The circular reveal must not start until Home is ready underneath.
                suspendCancellableCoroutine<Unit> { continuation ->
                    onPrepareHome {
                        if (continuation.isActive) continuation.resume(Unit)
                    }
                }

                if (!fallback) {
                    homeRevealStartMs = frame.longValue
                    while (frame.longValue < homeRevealStartMs + RESTORE_HOME_REVEAL_MS) delay(16L)
                }
                if (!finished) {
                    finished = true
                    onFinished(true)
                }
            }
        }
    }
    Box(
        modifier = Modifier.fillMaxSize().zIndex(110f).background(SpaceColor).testTag("backup_restore_loading_overlay"),
    ) {
        if (fallback) {
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                Column(
                    Modifier.fillMaxSize().padding(28.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    when (restoreResult) {
                        null -> CircularProgressIndicator()
                        true -> Text("✓", style = MaterialTheme.typography.displayLarge, color = Success)
                        false -> Text("!", style = MaterialTheme.typography.displayLarge, color = Failure)
                    }
                    Text(
                        when (restoreResult) {
                            null -> "กำลังกู้คืนข้อมูลสำรอง"
                            true -> "กู้คืนข้อมูลสำเร็จ"
                            false -> "กู้คืนข้อมูลไม่สำเร็จ"
                        },
                        style = MaterialTheme.typography.headlineSmall,
                    )
                    if (restoreResult == null) Text(stageLabel, style = MaterialTheme.typography.bodyMedium)
                    if (restoreResult == false) Text(failureReason ?: "การกู้คืนไม่สำเร็จ", color = MaterialTheme.colorScheme.error)
                }
            }
            if (restoreResult == false) {
                Column(Modifier.align(Alignment.BottomCenter).padding(20.dp)) {
                    if (onRetry != null) Button(onClick = onRetry) { Text("ลองใหม่") }
                    OutlinedButton(onClick = { if (!finished) { finished = true; onFinished(false) } }) { Text("ปิด") }
                }
            }
        } else {
            Canvas(
                Modifier.fillMaxSize()
                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                    .testTag("restore_cosmic_canvas"),
            ) {
                drawRect(SpaceColor, size = size)
                val scale = min(size.width / DESIGN_W, size.height / DESIGN_H)
                val left = (size.width - DESIGN_W * scale) / 2f
                val top = (size.height - DESIGN_H * scale) / 2f
                withTransform({ translate(left, top); scale(scale, scale, Offset.Zero) }) {
                    drawRestoreFrame(
                        timeMs = frame.longValue,
                        image = image,
                        stars = stars,
                        shards = shards,
                        stageLabel = stageLabel,
                        restoreSucceeded = restoreResult == true && successStartMs >= 0L,
                        successElapsedMs = if (successStartMs >= 0L) frame.longValue - successStartMs else 0L,
                        homeRevealElapsedMs = if (homeRevealStartMs >= 0L) frame.longValue - homeRevealStartMs else -1L,
                    )
                }
            }
            if (restoreResult == false) {
                BackupResultPanel(
                    title = "กู้คืนข้อมูลไม่สำเร็จ",
                    detail = failureReason ?: "ระบบไม่สามารถกู้คืนข้อมูลทั้งหมดได้ ข้อมูลบางส่วนอาจถูกเปลี่ยนแปลงแล้ว",
                    success = false,
                    onClose = { if (!finished) { finished = true; onFinished(false) } },
                    onRetry = onRetry,
                )
            }
        }
    }
}
