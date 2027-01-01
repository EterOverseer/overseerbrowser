package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.example.R
import com.example.browser.BrowserActionId
import com.example.browser.BrowserActionSpec
import com.example.browser.DownloadsBadgeSummary
import com.example.browser.MenuStyle
import com.example.browser.MenuVisibleCount
import kotlinx.coroutines.delay
import kotlin.math.min

private val BurstOvershoot = CubicBezierEasing(0.2f, 1.35f, 0.4f, 1f)

private fun mix(from: Float, to: Float, t: Float): Float = from + (to - from) * t

/**
 * Right-side burst menu (stack / stacked cards / edge slide).
 * The first action sits nearest the menu button; anything past the visible count scrolls.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun BurstMenuContent(
    style: MenuStyle,
    visibleCountSetting: Int,
    visible: Boolean,
    orderedSpecs: List<BrowserActionSpec>,
    dockAlignment: Alignment.Horizontal = Alignment.End,
    unseenNewActionIds: Set<String>,
    isWebPage: Boolean,
    isDesktopMode: Boolean,
    isGlobalAdBlockEnabled: Boolean,
    mangaJobActive: Boolean,
    mangaDoneCount: Int,
    mangaTotalCount: Int,
    processActiveCount: Int,
    downloadsSummary: DownloadsBadgeSummary,
    menuButtonBoundsInWindow: Rect,
    rootBoundsInWindow: Rect,
    bottomBarOffsetDp: Int,
    animationsEnabled: Boolean,
    animDurationMillis: Int,
    onMarkActionSeen: (String) -> Unit,
    onExecuteAction: (String) -> Unit,
    onToggleGlobalAdBlock: (Boolean) -> Unit,
    onToggleDesktopMode: () -> Unit,
    onOpenShieldDetails: () -> Unit,
    onShowMessage: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .testTag(if (dockAlignment == Alignment.Start) "browser_menu_left_dock" else "browser_menu_sheet"),
    ) {
        // Sit just above the real menu button when its position is known.
        val bottomPadding = if (
            menuButtonBoundsInWindow != Rect.Zero && rootBoundsInWindow != Rect.Zero
        ) {
            with(density) { (rootBoundsInWindow.bottom - menuButtonBoundsInWindow.top).toDp() } + 10.dp
        } else {
            bottomBarOffsetDp.dp + navInset + 8.dp
        }
        val isLeftDock = dockAlignment == Alignment.Start
        val rowHeight = if (isLeftDock) 112.dp else (58f * density.fontScale.coerceAtLeast(1f)).dp
        val available = (maxHeight - bottomPadding - topInset - 48.dp).coerceAtLeast(rowHeight)
        val fit = (available / rowHeight).toInt()
        val shown = if (isLeftDock) minOf(2, orderedSpecs.size) else MenuVisibleCount.resolve(
            MenuVisibleCount.sanitizeRightDock(visibleCountSetting),
            fit.coerceAtMost(MenuVisibleCount.MAX_RIGHT_DOCK_VISIBLE_COUNT),
            orderedSpecs.size,
        )
        val scrollable = !isLeftDock && orderedSpecs.size > shown
        val rowPx = with(density) { rowHeight.toPx() }

        Column(
            horizontalAlignment = dockAlignment,
            modifier = Modifier
                .align(if (dockAlignment == Alignment.Start) Alignment.BottomStart else Alignment.BottomEnd)
                .padding(
                    start = if (isLeftDock) 16.dp else 0.dp,
                    end = 0.dp,
                    bottom = bottomPadding,
                ),
        ) {
            if (scrollable) {
                Icon(
                    imageVector = Icons.Rounded.ExpandLess,
                    contentDescription = stringResource(R.string.menu_burst_more),
                    tint = cs.primary,
                    modifier = Modifier.padding(end = 20.dp),
                )
            }
            Column(
                horizontalAlignment = dockAlignment,
                modifier = Modifier
                    .height(rowHeight * shown)
                    .verticalScroll(rememberScrollState(), reverseScrolling = true)
                    .testTag(if (dockAlignment == Alignment.Start) "menu_burst_left_list" else "menu_burst_list"),
            ) {
                for (index in orderedSpecs.indices.reversed()) {
                    val spec = orderedSpecs[index]
                    key(spec.id) {
                        val progress = remember(spec.id, style) {
                            Animatable(if (animationsEnabled) 0f else 1f)
                        }
                        val order = min(index, shown)
                        LaunchedEffect(style, visible, animationsEnabled, animDurationMillis) {
                            if (!animationsEnabled) {
                                progress.snapTo(1f)
                            } else if (visible) {
                                progress.snapTo(0f)
                                val stagger = when (style) {
                                    MenuStyle.CARDS -> 0.04f
                                    MenuStyle.SLIDE -> 0.18f
                                    else -> 0.13f
                                }
                                val length = if (style == MenuStyle.CARDS) 2.4f else 1.3f
                                delay((order * animDurationMillis * stagger).toLong())
                                progress.animateTo(
                                    1f,
                                    tween(
                                        durationMillis = (animDurationMillis * length).toInt(),
                                        easing = if (style == MenuStyle.CARDS) LinearEasing else BurstOvershoot,
                                    ),
                                )
                            } else {
                                progress.animateTo(0f, tween((animDurationMillis * 0.6f).toInt()))
                            }
                        }

                        val isNew = spec.id in unseenNewActionIds
                        val isAdBlock = spec.id == BrowserActionId.ADBLOCK.id
                        val isToggleOn = (isAdBlock && isGlobalAdBlockEnabled) ||
                            (spec.id == BrowserActionId.DESKTOP_MODE.id && isDesktopMode)
                        val badge = when (spec.id) {
                            BrowserActionId.PROCESS_CENTER.id -> processActiveCount.takeIf { it > 0 }
                            BrowserActionId.DOWNLOADS.id -> downloadsSummary.activeCount.takeIf { it > 0 }
                            else -> null
                        }
                        var label = stringResource(spec.labelRes)
                        if (spec.id == BrowserActionId.SAVE_MANGA.id && mangaJobActive) {
                            label = "$label $mangaDoneCount/$mangaTotalCount"
                        }
                        if (badge != null) label = "$label ($badge)"
                        if (isNew) label = "$label • ${stringResource(R.string.menu_burst_new)}"

                        val onTap = {
                            if (isNew) onMarkActionSeen(spec.id)
                            when {
                                isAdBlock -> onToggleGlobalAdBlock(!isGlobalAdBlockEnabled)
                                spec.id == BrowserActionId.DESKTOP_MODE.id -> onToggleDesktopMode()
                                spec.id == BrowserActionId.SAVE_MANGA.id && !isWebPage && !mangaJobActive ->
                                    onShowMessage("เปิดหน้าเว็บเพื่อเริ่มบันทึกมังงะ")
                                else -> onExecuteAction(spec.id)
                            }
                        }
                        val click = Modifier
                            .combinedClickable(
                                onClick = onTap,
                                onLongClick = if (isAdBlock) onOpenShieldDetails else null,
                            )
                            .testTag("menu_burst_${spec.id}")

                        Box(
                            contentAlignment = if (dockAlignment == Alignment.Start) Alignment.CenterStart else Alignment.CenterEnd,
                            modifier = Modifier
                                .zIndex((orderedSpecs.size - index).toFloat())
                                .height(rowHeight)
                                .graphicsLayer {
                                    val p = progress.value
                                    when (style) {
                                        MenuStyle.SLIDE -> translationX =
                                            (1f - p) * size.width * 1.1f *
                                                if (dockAlignment == Alignment.Start) -1f else 1f
                                        MenuStyle.CARDS -> {
                                            // Phase 1: gather into a pile. Phase 2: fan upwards.
                                            val tilt = (if (index % 2 == 0) -1f else 1f) * (2 + index % 3)
                                            val pileY = order * rowPx - order * 4.dp.toPx()
                                            val scale: Float
                                            if (p < 0.35f) {
                                                val t = FastOutSlowInEasing.transform(p / 0.35f)
                                                translationY = mix(order * rowPx + 80.dp.toPx(), pileY, t)
                                                rotationZ = tilt
                                                scale = mix(0.6f, 0.94f, t)
                                                alpha = t
                                            } else {
                                                val t = FastOutSlowInEasing.transform((p - 0.35f) / 0.65f)
                                                translationY = mix(pileY, 0f, t)
                                                rotationZ = mix(tilt, 0f, t)
                                                scale = mix(0.94f, 1f, t)
                                            }
                                            scaleX = scale
                                            scaleY = scale
                                        }
                                        else -> {
                                            translationY = (1f - p) * (order * rowPx + 40.dp.toPx())
                                            scaleX = mix(0.3f, 1f, p)
                                            scaleY = mix(0.3f, 1f, p)
                                            alpha = p.coerceIn(0f, 1f)
                                        }
                                    }
                                },
                        ) {
                            val fill = if (isToggleOn) cs.primary else cs.surfaceContainerHigh
                            val text = if (isToggleOn) cs.onPrimary else cs.onSurface
                            val iconTint = if (isToggleOn) cs.onPrimary else cs.primary
                            if (isLeftDock) {
                                Surface(
                                    shape = RoundedCornerShape(22.dp),
                                    color = fill,
                                    border = BorderStroke(1.dp, cs.outlineVariant),
                                    shadowElevation = 8.dp,
                                    modifier = Modifier.size(104.dp).then(click),
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center,
                                    ) {
                                        Icon(spec.icon, contentDescription = label, tint = iconTint, modifier = Modifier.size(34.dp))
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Text(
                                            text = label.substringBefore(" • "),
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = text,
                                            maxLines = 2,
                                            textAlign = TextAlign.Center,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.padding(horizontal = 6.dp),
                                        )
                                    }
                                }
                            } else {
                                // Unified right-edge bar for STACK, CARDS and SLIDE.
                                Surface(
                                    shape = RoundedCornerShape(topStart = 18.dp, bottomStart = 18.dp, topEnd = 0.dp, bottomEnd = 0.dp),
                                    color = fill,
                                    border = BorderStroke(1.dp, cs.outlineVariant),
                                    shadowElevation = 8.dp,
                                    modifier = Modifier.width(216.dp).height(rowHeight - 4.dp),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        modifier = click.padding(horizontal = 14.dp),
                                    ) {
                                        Icon(spec.icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(22.dp))
                                        Text(
                                            text = label.substringBefore(" • "),
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            color = text,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
