package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.design.LocalReducedMotion
import com.example.ui.design.TsRadius
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.sin

data class HeaderCapsuleContent(
    val key: String,
    val text: String,
    val kind: String?,
    val isError: Boolean = false,
    val isUpdate: Boolean = false,
    val isIncognito: Boolean = false,
    val isWaiting: Boolean = false,
)

/**
 * One visual notification card for process messages and both mode-switch announcements.
 * Incoming messages are serialized locally so the animation can finish even when the
 * Process Center's own capsule timer advances to the next queued item.
 */
@Composable
fun HeaderNotificationCapsuleSlot(
    capsule: HeaderCapsuleContent?,
    unreadCount: Int,
    onCapsuleClick: (() -> Unit)?,
    notificationAnimationStyle: String = "D",
    isIncognito: Boolean = false,
    onModeSwitchEffect: ((Boolean) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val reducedMotion = LocalReducedMotion.current
    val style = notificationAnimationStyle.uppercase().takeIf { it in setOf("A", "B", "C", "D") } ?: "D"
    var displayedMessage by remember { mutableStateOf<HeaderCapsuleContent?>(null) }
    var queuedMessages by remember { mutableStateOf<List<HeaderCapsuleContent>>(emptyList()) }
    var lastReceivedKey by remember { mutableStateOf<String?>(null) }
    val logoProgress = remember { Animatable(1f) }
    val cardProgress = remember { Animatable(1f) }
    val density = LocalDensity.current
    val bouncePx = with(density) { 12.dp.toPx() }
    val logoSlidePx = with(density) { 20.dp.toPx() }

    LaunchedEffect(capsule?.key) {
        val incoming = capsule?.takeIf { it.kind != null } ?: return@LaunchedEffect
        if (incoming.key == lastReceivedKey) return@LaunchedEffect
        lastReceivedKey = incoming.key
        if (displayedMessage == null) {
            displayedMessage = incoming
        } else if (displayedMessage?.key != incoming.key && queuedMessages.none { it.key == incoming.key }) {
            queuedMessages = (queuedMessages + incoming).takeLast(20)
        }
    }

    LaunchedEffect(displayedMessage?.key) {
        if (displayedMessage?.isIncognito == true) {
            onModeSwitchEffect?.invoke(isIncognito)
        }
    }

    LaunchedEffect(displayedMessage?.key, style, reducedMotion) {
        val active = displayedMessage
        if (active == null) {
            logoProgress.snapTo(1f)
            cardProgress.snapTo(1f)
            return@LaunchedEffect
        }

        logoProgress.snapTo(1f)
        cardProgress.snapTo(0f)
        if (reducedMotion) {
            // Keep the same card and queue without any animated movement.
            logoProgress.snapTo(0f)
            cardProgress.snapTo(1f)
            delay(2_000L)
            cardProgress.snapTo(0f)
            logoProgress.snapTo(1f)
        } else {
            val logoOutMs = when (style) {
                "A" -> 240
                "B" -> 180
                "C" -> 150
                else -> 180
            }
            val logoBackMs = when (style) {
                "A" -> 400
                "B" -> 300
                "C" -> 300
                else -> 350
            }
            val enterMs = when (style) {
                "A" -> 600
                "B" -> 420
                "C" -> 520
                else -> 640
            }
            val holdMs = if (style == "A") 2_400L else 1_800L
            val exitMs = when (style) {
                "A" -> 360
                "B" -> 260
                "C" -> 300
                else -> 320
            }

            logoProgress.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = logoOutMs, easing = FastOutSlowInEasing),
            )
            when (style) {
                "A" -> {
                    cardProgress.animateTo(1.12f, tween(durationMillis = 520, easing = FastOutSlowInEasing))
                    cardProgress.animateTo(1f, tween(durationMillis = 80))
                }
                "C" -> {
                    cardProgress.animateTo(1.08f, tween(durationMillis = 450, easing = FastOutSlowInEasing))
                    cardProgress.animateTo(1f, tween(durationMillis = 70))
                }
                else -> cardProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = enterMs, easing = FastOutSlowInEasing),
                )
            }
            delay(holdMs)
            cardProgress.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = exitMs, easing = FastOutSlowInEasing),
            )
            logoProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = logoBackMs, easing = FastOutSlowInEasing),
            )
        }

        val next = queuedMessages.firstOrNull()
        if (next != null) {
            queuedMessages = queuedMessages.drop(1)
            displayedMessage = next
        } else {
            displayedMessage = null
        }
    }

    val activeMessage = displayedMessage
    val visibleCapsule = activeMessage ?: capsule?.takeIf { it.kind == null }
    val showCard = visibleCapsule != null

    Box(
        modifier = modifier.clipToBounds(),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (!showCard || (activeMessage != null && logoProgress.value > 0.01f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .graphicsLayer {
                        val progress = logoProgress.value.coerceIn(0f, 1f)
                        alpha = progress
                        when (style) {
                            "A" -> translationX = -(1f - progress) * size.width
                            "B" -> scaleX = progress
                            "C" -> translationY = -(1f - progress) * size.height
                            else -> translationX = -(1f - progress) * logoSlidePx
                        }
                    }
                    .then(
                        if (onCapsuleClick != null) Modifier.clickable(onClick = onCapsuleClick) else Modifier,
                    )
                    .testTag("header_brand_row"),
            ) {
                Image(
                    painter = painterResource(R.drawable.trueseekr_brand_logo),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(26.dp).clip(CircleShape),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (unreadCount > 0) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.testTag("header_unread_badge"),
                    ) {
                        Text(
                            text = if (unreadCount > 99) "99+" else unreadCount.toString(),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimary,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
            }
        }

        if (visibleCapsule != null) {
            HeaderCapsulePill(
                capsule = visibleCapsule,
                reducedMotion = reducedMotion,
                onClick = onCapsuleClick,
                isIncognito = isIncognito,
                animationStyle = style,
                animationProgress = if (activeMessage != null) cardProgress.value else 1f,
                modifier = Modifier.graphicsLayer {
                    val progress = if (activeMessage != null) cardProgress.value.coerceIn(0f, 1.12f) else 1f
                    val settled = progress.coerceIn(0f, 1f)
                    transformOrigin = TransformOrigin(0f, 0.5f)
                    alpha = settled
                    when (style) {
                        "A" -> {
                            translationX = -size.width * (1f - settled)
                            translationY = if (progress > 1f) {
                                (progress - 1f) * with(density) { 100.dp.toPx() }
                            } else {
                                sin(settled * PI.toFloat()) * bouncePx
                            }
                            scaleX = 1f + (progress - 1f).coerceAtLeast(0f) * 0.08f
                        }
                        "B" -> scaleX = settled.coerceAtLeast(0.001f)
                        "C" -> {
                            translationY = if (progress > 1f) {
                                (progress - 1f) * with(density) { 160.dp.toPx() }
                            } else {
                                -size.height * 1.35f * (1f - settled) +
                                    sin(settled * PI.toFloat()) * bouncePx
                            }
                        }
                        else -> scaleX = settled.coerceAtLeast(0.001f)
                    }
                },
            )
        }
    }
}

@Composable
private fun HeaderCapsulePill(
    capsule: HeaderCapsuleContent,
    reducedMotion: Boolean,
    onClick: (() -> Unit)?,
    isIncognito: Boolean,
    animationStyle: String,
    animationProgress: Float,
    modifier: Modifier = Modifier,
) {
    val accent = when {
        capsule.isIncognito && isIncognito -> Color(0xFF9DB4D6)
        capsule.isIncognito -> Color(0xFF6EE0A8)
        else -> Color(0xFF66D1DE)
    }
    val containerColor = accent.copy(alpha = 0.16f)
    val borderColor = accent.copy(alpha = 0.82f)
    val contentColor = accent
    val icon = when {
        capsule.isError -> Icons.Rounded.ErrorOutline
        capsule.isUpdate -> Icons.Rounded.SystemUpdate
        capsule.isIncognito -> Icons.Rounded.VisibilityOff
        capsule.isWaiting -> Icons.Rounded.HourglassTop
        else -> Icons.Rounded.Notifications
    }

    val scrollState = rememberScrollState()
    LaunchedEffect(capsule.key, reducedMotion) {
        scrollState.scrollTo(0)
        if (!reducedMotion) {
            delay(650L)
            val distance = scrollState.maxValue
            if (distance > 0) {
                val durationMs = (distance * 22).coerceIn(1200, 6000)
                scrollState.animateScrollTo(
                    value = distance,
                    animationSpec = tween(durationMillis = durationMs, easing = androidx.compose.animation.core.LinearEasing),
                )
            }
        }
    }

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .testTag("header_notification_capsule"),
        contentAlignment = Alignment.CenterStart,
    ) {
        Surface(
            shape = RoundedCornerShape(TsRadius.pill),
            color = containerColor,
            border = BorderStroke(1.dp, borderColor),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = if (capsule.isError) "Error notification" else "Notification",
                    tint = contentColor,
                    modifier = Modifier.size(14.dp),
                )
                Box(
                    modifier = Modifier.weight(1f).horizontalScroll(scrollState, enabled = false),
                ) {
                    Text(
                        text = capsule.text,
                        modifier = Modifier.testTag("header_notification_subtitle"),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = contentColor,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Visible,
                    )
                }
            }
        }
        if (animationStyle == "D" && capsule.kind != null && !reducedMotion) {
            Canvas(
                Modifier.matchParentSize().testTag("header_notification_edge_glow"),
            ) {
                // Keep the glow on the capsule's leading edge for the entire message
                // lifetime. A horizontal stroke crosses the text baseline and looks
                // like a stray line; this vertical accent never overlays the text.
                val progress = animationProgress.coerceIn(0f, 1f)
                val settledAlpha = if (animationProgress < 1f) progress else 0.58f
                val edgeX = 4.dp.toPx()
                val edgeTop = size.height * 0.24f
                val edgeBottom = size.height * 0.76f
                drawLine(
                    color = accent.copy(alpha = 0.92f * settledAlpha),
                    start = androidx.compose.ui.geometry.Offset(edgeX, edgeTop),
                    end = androidx.compose.ui.geometry.Offset(edgeX, edgeBottom),
                    strokeWidth = 8.dp.toPx(),
                    cap = androidx.compose.ui.graphics.StrokeCap.Round,
                )
                drawLine(
                    color = Color.White.copy(alpha = 0.96f * settledAlpha),
                    start = androidx.compose.ui.geometry.Offset(edgeX, edgeTop),
                    end = androidx.compose.ui.geometry.Offset(edgeX, edgeBottom),
                    strokeWidth = 2.dp.toPx(),
                    cap = androidx.compose.ui.graphics.StrokeCap.Round,
                )
            }
        }
    }
}
