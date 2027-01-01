package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.design.LocalReducedMotion
import com.example.browser.BrowserActionSpec
import com.example.browser.ProcessButtonIndicator
import com.example.ui.design.TsRadius
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.hypot

/**
 * Reusable Smart Navigation button with reliable Short Press / Long Press separation.
 *
 * Guarantees:
 * - Short Press fires ONLY when released before longPressTimeoutMillis without exceeding slop.
 * - Long Press fires ONLY when held past longPressTimeoutMillis inside bounds without exceeding slop.
 * - Short Press NEVER fires after a successful Long Press on the same gesture.
 * - Cancelling or moving outside bounds / exceeding touchSlop fires NEITHER action.
 * - Supports TalkBack onClick/onLongClick semantics and keyboard keys.
 */
@Composable
fun SmartNavigationButton(
    contentDescription: String,
    shortPressLabel: String,
    longPressLabel: String?,
    hasLongPress: Boolean,
    shortPressEnabled: Boolean,
    longPressEnabled: Boolean = hasLongPress,
    hapticsEnabled: Boolean = true,
    showHoldProgressIndicator: Boolean = true,
    testTag: String,
    onShortPress: () -> Unit,
    onLongPress: () -> Unit,
    onSwipeUp: (() -> Unit)? = null,
    swipeUpThresholdDp: Float = 40f,
    swipeUpIcon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    swipeUpLabel: String? = null,
    showSwipeUpIndicator: Boolean = false,
    onSwipeProgressChanged: ((offsetYPx: Float, armed: Boolean) -> Unit)? = null,
    extraCustomActions: List<CustomAccessibilityAction> = emptyList(),
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val viewConfig = LocalViewConfiguration.current
    val density = androidx.compose.ui.platform.LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val interactionSource = remember { MutableInteractionSource() }
    val reducedMotion = LocalReducedMotion.current

    var isPressed by remember { mutableStateOf(false) }
    var pulseLongPress by remember { mutableStateOf(false) }
    var isSwipingUp by remember { mutableStateOf(false) }
    var isSwipeArmed by remember { mutableStateOf(false) }
    var swipeDragYPx by remember { mutableStateOf(0f) }
    val holdProgress = remember { Animatable(0f) }

    val scale by animateFloatAsState(
        targetValue = when {
            pulseLongPress && !reducedMotion -> 1.12f
            isPressed && !isSwipingUp -> 0.90f
            else -> 1f
        },
        animationSpec = if (reducedMotion) {
            tween(durationMillis = 0)
        } else {
            spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessHigh,
            )
        },
        label = "smart_nav_scale",
    )

    val ringColor = MaterialTheme.colorScheme.primary
    val canAnyInteract = shortPressEnabled || (hasLongPress && longPressEnabled) || onSwipeUp != null
    val swipeUpThresholdPx = with(density) { swipeUpThresholdDp.dp.toPx() }
    val currentOnShortPress by androidx.compose.runtime.rememberUpdatedState(onShortPress)
    val currentOnLongPress by androidx.compose.runtime.rememberUpdatedState(onLongPress)
    val currentOnSwipeUp by androidx.compose.runtime.rememberUpdatedState(onSwipeUp)
    val currentOnSwipeProgress by androidx.compose.runtime.rememberUpdatedState(onSwipeProgressChanged)

    val resolvedCustomActions = remember(extraCustomActions, onSwipeUp, swipeUpLabel) {
        buildList {
            addAll(extraCustomActions)
            if (onSwipeUp != null && !swipeUpLabel.isNullOrBlank() && extraCustomActions.none { it.label == swipeUpLabel }) {
                add(
                    CustomAccessibilityAction(label = swipeUpLabel) {
                        currentOnSwipeUp?.invoke()
                        true
                    },
                )
            }
        }
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .clip(CircleShape)
            .indication(
                interactionSource = interactionSource,
                indication = ripple(bounded = false, radius = 24.dp),
            )
            .focusable(enabled = canAnyInteract)
            .onKeyEvent { event ->
                if (!canAnyInteract) return@onKeyEvent false
                if (event.type == KeyEventType.KeyUp &&
                    (event.key == Key.Enter || event.key == Key.DirectionCenter || event.key == Key.Spacebar)
                ) {
                    if (shortPressEnabled) {
                        currentOnShortPress()
                        true
                    } else {
                        false
                    }
                } else {
                    false
                }
            }
            .semantics {
                this.role = Role.Button
                this.contentDescription = contentDescription
                if (shortPressEnabled) {
                    onClick(label = shortPressLabel) {
                        currentOnShortPress()
                        true
                    }
                }
                if (hasLongPress && longPressEnabled && !longPressLabel.isNullOrBlank()) {
                    onLongClick(label = longPressLabel) {
                        if (hapticsEnabled) {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                        currentOnLongPress()
                        true
                    }
                }
                if (resolvedCustomActions.isNotEmpty()) {
                    customActions = resolvedCustomActions
                }
            }
            .pointerInput(
                shortPressEnabled,
                hasLongPress,
                longPressEnabled,
                hapticsEnabled,
                showHoldProgressIndicator,
                onSwipeUp != null,
                swipeUpThresholdPx,
            ) {
                if (!canAnyInteract) return@pointerInput
                val touchSlop = viewConfig.touchSlop
                val longPressTimeoutMs = viewConfig.longPressTimeoutMillis

                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val downPos = down.position
                    val pressInteraction = PressInteraction.Press(downPos)
                    scope.launch { interactionSource.emit(pressInteraction) }
                    isPressed = true
                    pulseLongPress = false
                    isSwipingUp = false
                    isSwipeArmed = false
                    swipeDragYPx = 0f

                    val progressJob = if (hasLongPress && longPressEnabled && showHoldProgressIndicator) {
                        scope.launch {
                            holdProgress.snapTo(0f)
                            holdProgress.animateTo(
                                targetValue = 1f,
                                animationSpec = tween(
                                    durationMillis = longPressTimeoutMs.toInt().coerceAtLeast(180),
                                    easing = LinearEasing,
                                ),
                            )
                        }
                    } else {
                        null
                    }

                    var cancelled = false
                    var totalDx = 0f
                    var totalDy = 0f
                    var longPressFired = false
                    var swipingUp = false
                    var armed = false
                    var hapticTicked = false

                    try {
                        withTimeout(longPressTimeoutMs) {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Main)
                                val change = event.changes.firstOrNull { it.id == down.id }
                                if (change == null || change.isConsumed) {
                                    cancelled = true
                                    break
                                }
                                val delta = change.positionChange()
                                totalDx += delta.x
                                totalDy += delta.y
                                val distance = hypot(totalDx.toDouble(), totalDy.toDouble()).toFloat()

                                // Cancel long-press immediately once past touch slop
                                if (distance > touchSlop) {
                                    progressJob?.cancel()
                                    scope.launch { holdProgress.snapTo(0f) }
                                }

                                if (currentOnSwipeUp != null &&
                                    !swipingUp &&
                                    totalDy < -touchSlop &&
                                    abs(totalDy) >= abs(totalDx)
                                ) {
                                    swipingUp = true
                                    isSwipingUp = true
                                    cancelled = true
                                    progressJob?.cancel()
                                    scope.launch { holdProgress.snapTo(0f) }
                                }
                                if (swipingUp) {
                                    change.consume()
                                    val upwardPx = (-totalDy).coerceAtLeast(0f)
                                    val nowArmed = upwardPx >= swipeUpThresholdPx && abs(totalDy) >= abs(totalDx)
                                    if (nowArmed && !hapticTicked && hapticsEnabled) {
                                        hapticTicked = true
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    armed = nowArmed
                                    isSwipeArmed = nowArmed
                                    swipeDragYPx = upwardPx
                                    currentOnSwipeProgress?.invoke(upwardPx, nowArmed)
                                    if (!change.pressed) {
                                        break
                                    }
                                    continue
                                }
                                val outOfBounds = change.position.x < -8f ||
                                    change.position.y < -8f ||
                                    change.position.x > size.width + 8f ||
                                    change.position.y > size.height + 8f
                                if (distance > touchSlop || outOfBounds) {
                                    cancelled = true
                                    break
                                }
                                if (!change.pressed) {
                                    change.consume()
                                    break
                                }
                            }
                        }
                    } catch (_: PointerEventTimeoutCancellationException) {
                        if (!cancelled && hasLongPress && longPressEnabled) {
                            longPressFired = true
                            progressJob?.cancel()
                            scope.launch { holdProgress.snapTo(0f) }
                            pulseLongPress = true
                            if (hapticsEnabled) {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            }
                            currentOnLongPress()
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Main)
                                val change = event.changes.firstOrNull { it.id == down.id }
                                if (change == null || !change.pressed) {
                                    change?.consume()
                                    break
                                }
                                change.consume()
                            }
                        } else if (!cancelled && shortPressEnabled) {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Main)
                                val change = event.changes.firstOrNull { it.id == down.id }
                                if (change == null || change.isConsumed) {
                                    cancelled = true
                                    break
                                }
                                val delta = change.positionChange()
                                totalDx += delta.x
                                totalDy += delta.y
                                val distance = hypot(totalDx.toDouble(), totalDy.toDouble()).toFloat()
                                val outOfBounds = change.position.x < -8f ||
                                    change.position.y < -8f ||
                                    change.position.x > size.width + 8f ||
                                    change.position.y > size.height + 8f
                                if (distance > touchSlop || outOfBounds) {
                                    cancelled = true
                                    break
                                }
                                if (!change.pressed) {
                                    change.consume()
                                    break
                                }
                            }
                        }
                    } finally {
                        progressJob?.cancel()
                        scope.launch {
                            holdProgress.snapTo(0f)
                            interactionSource.emit(
                                if (cancelled) {
                                    PressInteraction.Cancel(pressInteraction)
                                } else {
                                    PressInteraction.Release(pressInteraction)
                                },
                            )
                        }
                        isPressed = false
                        isSwipingUp = false
                        isSwipeArmed = false
                        swipeDragYPx = 0f
                        currentOnSwipeProgress?.invoke(0f, false)
                        if (longPressFired) {
                            scope.launch {
                                kotlinx.coroutines.delay(90L)
                                pulseLongPress = false
                            }
                        }
                    }

                    if (swipingUp && currentOnSwipeUp != null) {
                        // Only fire when released while armed; moving back down cancels!
                        if (armed && !longPressFired) {
                            currentOnSwipeUp?.invoke()
                        }
                    } else if (!cancelled && !longPressFired && shortPressEnabled) {
                        currentOnShortPress()
                    }
                }
            }
            .testTag(testTag),
    ) {
        // Tiny top bar cue indicating this button has a Swipe Active action
        if (showSwipeUpIndicator && onSwipeUp != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 3.dp)
                    .size(width = 14.dp, height = 2.5.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(
                        if (isSwipeArmed) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            ringColor.copy(alpha = 0.55f)
                        },
                    )
                    .testTag("${testTag}_swipe_indicator"),
            )
        }
        if (hasLongPress && longPressEnabled && showHoldProgressIndicator && holdProgress.value > 0.01f) {
            Canvas(modifier = Modifier.size(38.dp)) {
                drawArc(
                    color = ringColor.copy(alpha = 0.72f),
                    startAngle = -90f,
                    sweepAngle = 360f * holdProgress.value,
                    useCenter = false,
                    style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round),
                )
            }
        }
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.graphicsLayer {
                scaleX = scale
                scaleY = scale
                if (isSwipingUp && swipeUpIcon != null) {
                    alpha = (1f - (swipeDragYPx / swipeUpThresholdPx).coerceIn(0f, 1f) * 0.55f)
                }
            },
        ) {
            content()
        }
    }
}

/**
 * Integrated Process Center icon with subtle, non-flashing status indicator badge.
 */
@Composable
fun ProcessCenterNavIcon(
    spec: BrowserActionSpec,
    indicator: ProcessButtonIndicator,
) {
    val badgeColor = when (indicator) {
        ProcessButtonIndicator.Error -> MaterialTheme.colorScheme.error
        ProcessButtonIndicator.Warning -> MaterialTheme.colorScheme.tertiary
        ProcessButtonIndicator.SingleActive,
        is ProcessButtonIndicator.MultiActive,
        -> MaterialTheme.colorScheme.primary
        ProcessButtonIndicator.Idle -> Color.Transparent
    }
    val iconTint = when (indicator) {
        ProcessButtonIndicator.Error -> MaterialTheme.colorScheme.error
        ProcessButtonIndicator.Warning -> MaterialTheme.colorScheme.tertiary
        ProcessButtonIndicator.SingleActive,
        is ProcessButtonIndicator.MultiActive,
        -> MaterialTheme.colorScheme.primary
        ProcessButtonIndicator.Idle -> MaterialTheme.colorScheme.onSurface
    }

    Box(contentAlignment = Alignment.Center) {
        Icon(
            imageVector = spec.icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(23.dp),
        )
        when (indicator) {
            ProcessButtonIndicator.Idle -> Unit
            ProcessButtonIndicator.SingleActive -> ProcessDotBadge(badgeColor, "pc_nav_badge_active")
            ProcessButtonIndicator.Warning -> ProcessDotBadge(badgeColor, "pc_nav_badge_warning")
            ProcessButtonIndicator.Error -> ProcessDotBadge(badgeColor, "pc_nav_badge_error")
            is ProcessButtonIndicator.MultiActive -> {
                val badgeText = if (indicator.count > 9) "9+" else indicator.count.toString()
                Surface(
                    shape = RoundedCornerShape(TsRadius.pill),
                    color = MaterialTheme.colorScheme.primary,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.background),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 8.dp, y = (-6).dp)
                        .testTag("pc_nav_badge_count"),
                ) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.BoxScope.ProcessDotBadge(
    badgeColor: Color,
    tag: String,
) {
    Box(
        modifier = Modifier
            .align(Alignment.TopEnd)
            .offset(x = 4.dp, y = (-3).dp)
            .size(9.dp)
            .background(MaterialTheme.colorScheme.background, CircleShape)
            .padding(1.5.dp)
            .background(badgeColor, CircleShape)
            .testTag(tag),
    )
}

@Composable
fun processBadgeSemanticsSuffix(indicator: ProcessButtonIndicator): String = when (indicator) {
    ProcessButtonIndicator.Idle -> ""
    ProcessButtonIndicator.SingleActive -> ", ${stringResource(R.string.pc_badge_active_one)}"
    is ProcessButtonIndicator.MultiActive -> ", ${stringResource(R.string.pc_badge_active_multi, indicator.count)}"
    ProcessButtonIndicator.Warning -> ", ${stringResource(R.string.pc_badge_warning)}"
    ProcessButtonIndicator.Error -> ", ${stringResource(R.string.pc_badge_error)}"
}
