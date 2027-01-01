package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Reorder
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.browser.BrowserActionId
import com.example.browser.BrowserActionSpec
import com.example.browser.DownloadsBadgeSummary
import com.example.browser.MenuActionDiscovery
import com.example.browser.OrbitIconMotion
import com.example.browser.orbitIconMotionFor
import com.example.ui.design.TsLinearProgressIndicator
import com.example.ui.design.TsRadius
import kotlin.math.min
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
internal fun OrbitMenuCardContent(
    visible: Boolean,
    orderedSpecs: List<BrowserActionSpec>,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    isWebPage: Boolean,
    hostKey: String,
    isBookmarked: Boolean,
    isDesktopMode: Boolean,
    isGlobalAdBlockEnabled: Boolean,
    isSiteAdBlockEnabled: Boolean,
    blockedAdsCount: Int,
    blockedPopupsCount: Int,
    adblockExpanded: Boolean,
    onToggleAdBlockExpand: () -> Unit,
    mangaJobActive: Boolean,
    mangaDoneCount: Int,
    mangaTotalCount: Int,
    processActiveCount: Int,
    downloadsSummary: DownloadsBadgeSummary,
    unseenNewActionIds: Set<String>,
    animationsEnabled: Boolean,
    animDurationMillis: Int,
    isReorderMode: Boolean,
    onEnterReorderMode: () -> Unit,
    onExitReorderMode: () -> Unit,
    onSaveMenuGridOrder: (List<String>) -> Unit,
    onMarkActionSeen: (String) -> Unit,
    onExecuteAction: (String) -> Unit,
    onAddCurrentBookmark: () -> Unit,
    onToggleGlobalAdBlock: (Boolean) -> Unit,
    onToggleSiteAdBlock: (Boolean) -> Unit,
    onOpenShieldDetails: () -> Unit,
    onDragHandleDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val focusManager = LocalFocusManager.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val scrollState = rememberScrollState()

    val dismissThresholdPx = with(density) { 60.dp.toPx() }
    val dragOffsetY = remember { Animatable(0f) }
    LaunchedEffect(visible) {
        if (visible) {
            dragOffsetY.snapTo(0f)
        }
    }

    // Filter specs by localized label
    val normalizedQuery = searchQuery.trim().lowercase()
    val labeledSpecs = orderedSpecs.map { spec -> spec to stringResource(spec.labelRes) }
    val matchingSpecs = if (normalizedQuery.isEmpty()) {
        labeledSpecs
    } else {
        labeledSpecs.filter { (_, label) -> label.lowercase().contains(normalizedQuery) }
    }

    val heroEntry = matchingSpecs.firstOrNull { (spec, _) ->
        spec.id == MenuActionDiscovery.HERO_ACTION_ID
    }
    val toggleEntries = matchingSpecs.filter { (spec, _) ->
        spec.id in MenuActionDiscovery.TOGGLE_ACTION_IDS
    }
    val allGridIdsFromLayout = remember(orderedSpecs) {
        orderedSpecs
            .map { it.id }
            .filter { it != MenuActionDiscovery.HERO_ACTION_ID && it !in MenuActionDiscovery.TOGGLE_ACTION_IDS }
    }
    val specById = remember(orderedSpecs) { orderedSpecs.associateBy { it.id } }

    var draftGridIds by remember(allGridIdsFromLayout, isReorderMode) {
        mutableStateOf(allGridIdsFromLayout)
    }
    var selectedSwapId by remember(isReorderMode) { mutableStateOf<String?>(null) }
    var draggingId by remember(isReorderMode) { mutableStateOf<String?>(null) }
    var dragPointerOffset by remember { mutableStateOf(Offset.Zero) }
    val tileBounds = remember { mutableStateMapOf<String, Rect>() }

    val visibleGridSpecs = if (isReorderMode) {
        draftGridIds.mapNotNull { id ->
            val spec = specById[id] ?: return@mapNotNull null
            val label = labeledSpecs.firstOrNull { it.first.id == id }?.second ?: return@mapNotNull null
            spec to label
        }
    } else {
        matchingSpecs.filter { (spec, _) ->
            spec.id != MenuActionDiscovery.HERO_ACTION_ID &&
                spec.id !in MenuActionDiscovery.TOGGLE_ACTION_IDS
        }
    }

    val jiggleTransition = if (isReorderMode && animationsEnabled && visible) {
        rememberInfiniteTransition(label = "orbit_reorder_jiggle")
    } else {
        null
    }
    val jiggleAngle by if (jiggleTransition != null) {
        jiggleTransition.animateFloat(
            initialValue = -2.2f,
            targetValue = 2.2f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 150, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "orbit_jiggle_angle",
        )
    } else {
        remember { mutableFloatStateOf(0f) }
    }

    val currentDraftIds by rememberUpdatedState(draftGridIds)
    val currentOnSaveOrder by rememberUpdatedState(onSaveMenuGridOrder)

    Surface(
        shape = RoundedCornerShape(30.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 4.dp,
        shadowElevation = 18.dp,
        border = BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
        ),
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 620.dp)
            .heightIn(max = 620.dp)
            .padding(horizontal = 8.dp)
            .graphicsLayer {
                translationY = dragOffsetY.value.coerceAtLeast(0f)
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) {}
            .testTag("browser_menu_sheet"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(),
        ) {
            // 1. Drag handle (swipe down >60dp closes; panel follows finger)
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(34.dp)
                    .pointerInput(dismissThresholdPx) {
                        detectVerticalDragGestures(
                            onDragEnd = {
                                scope.launch {
                                    if (dragOffsetY.value > dismissThresholdPx) {
                                        onDragHandleDismiss()
                                    } else {
                                        dragOffsetY.animateTo(
                                            0f,
                                            spring(
                                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                                stiffness = Spring.StiffnessMedium,
                                            ),
                                        )
                                    }
                                }
                            },
                            onDragCancel = {
                                scope.launch { dragOffsetY.animateTo(0f) }
                            },
                            onVerticalDrag = { change, dragAmount ->
                                change.consume()
                                scope.launch {
                                    val next = (dragOffsetY.value + dragAmount).coerceAtLeast(0f)
                                    dragOffsetY.snapTo(next)
                                }
                            },
                        )
                    }
                    .testTag("orbit_menu_drag_handle"),
            ) {
                Box(
                    modifier = Modifier
                        .width(42.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)),
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(scrollState)
                    .padding(horizontal = 14.dp)
                    .padding(bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // 2. Search field (no auto-keyboard; clears on close)
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    border = BorderStroke(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("orbit_menu_search_box"),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(19.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(modifier = Modifier.weight(1f)) {
                            if (searchQuery.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.orbit_menu_search_hint),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            BasicTextField(
                                value = searchQuery,
                                onValueChange = onSearchQueryChange,
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyMedium.copy(
                                    color = MaterialTheme.colorScheme.onSurface,
                                ),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(
                                    onSearch = { focusManager.clearFocus() },
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("orbit_menu_search_input"),
                            )
                        }
                        if (searchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { onSearchQueryChange("") },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("orbit_menu_search_clear"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = stringResource(R.string.orbit_menu_search_clear_cd),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }

                // 3. Manga Hero Card (ONLY if save_manga is in menuIds and passes search)
                if (!isReorderMode && heroEntry != null) {
                    OrbitMangaHeroCard(
                        spec = heroEntry.first,
                        label = heroEntry.second,
                        visible = visible,
                        isWebPage = isWebPage,
                        mangaJobActive = mangaJobActive,
                        mangaDoneCount = mangaDoneCount,
                        mangaTotalCount = mangaTotalCount,
                        animationsEnabled = animationsEnabled,
                        onClick = {
                            if (heroEntry.first.id in unseenNewActionIds) {
                                onMarkActionSeen(heroEntry.first.id)
                            }
                            onExecuteAction(heroEntry.first.id)
                        },
                    )
                }

                // 4. Quick Toggles Row (ONLY for those in menuIds)
                if (!isReorderMode && toggleEntries.isNotEmpty()) {
                    val hasAdBlock = toggleEntries.any { it.first.id == BrowserActionId.ADBLOCK.id }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        toggleEntries.forEach { (spec, label) ->
                            val isAdBlock = spec.id == BrowserActionId.ADBLOCK.id
                            val isActive = if (isAdBlock) {
                                isGlobalAdBlockEnabled && (!isWebPage || isSiteAdBlockEnabled)
                            } else {
                                isDesktopMode
                            }
                            OrbitQuickTogglePill(
                                spec = spec,
                                label = label,
                                isActive = isActive,
                                isAdBlock = isAdBlock,
                                adblockExpanded = adblockExpanded,
                                blockedTotal = blockedAdsCount + blockedPopupsCount,
                                animationsEnabled = animationsEnabled,
                                onClick = {
                                    if (spec.id in unseenNewActionIds) {
                                        onMarkActionSeen(spec.id)
                                    }
                                    if (isAdBlock) {
                                        onToggleAdBlockExpand()
                                    } else {
                                        onExecuteAction(spec.id)
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag(
                                        if (isAdBlock) "menu_card_adblock" else "menu_card_desktop_mode",
                                    ),
                            )
                        }
                    }

                    if (hasAdBlock) {
                        AnimatedVisibility(visible = adblockExpanded) {
                            AdBlockExpandedPanel(
                                isWebPage = isWebPage,
                                hostKey = hostKey,
                                isGlobalAdBlockEnabled = isGlobalAdBlockEnabled,
                                isSiteAdBlockEnabled = isSiteAdBlockEnabled,
                                blockedAdsCount = blockedAdsCount,
                                blockedPopupsCount = blockedPopupsCount,
                                onToggleGlobalAdBlock = onToggleGlobalAdBlock,
                                onToggleSiteAdBlock = onToggleSiteAdBlock,
                                onOpenShieldDetails = onOpenShieldDetails,
                            )
                        }
                    }
                }

                // 5. Tile Grid (4 cols, or 3 if narrow or large font scale)
                if (visibleGridSpecs.isNotEmpty()) {
                    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                        val fontScale = density.fontScale
                        val columns = if (maxWidth < 340.dp || fontScale >= 1.25f) 3 else 4
                        val rows = visibleGridSpecs.chunked(columns)
                        Column(
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            rows.forEachIndexed { rowIdx, rowItems ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    rowItems.forEachIndexed { colIdx, (spec, label) ->
                                        val globalIdx = rowIdx * columns + colIdx
                                        val isNew = spec.id in unseenNewActionIds
                                        val isSelectedSwap = selectedSwapId == spec.id
                                        val isDraggingThis = draggingId == spec.id
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .onGloballyPositioned { coords ->
                                                    tileBounds[spec.id] = coords.boundsInWindow()
                                                }
                                                .then(
                                                    if (isReorderMode) {
                                                        Modifier.pointerInput(spec.id, isReorderMode) {
                                                            detectDragGestures(
                                                                onDragStart = { startOffset ->
                                                                    draggingId = spec.id
                                                                    selectedSwapId = null
                                                                    val bounds = tileBounds[spec.id]
                                                                    dragPointerOffset = if (bounds != null) {
                                                                        bounds.topLeft + startOffset
                                                                    } else {
                                                                        Offset.Zero
                                                                    }
                                                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                                },
                                                                onDragEnd = {
                                                                    draggingId = null
                                                                    currentOnSaveOrder(currentDraftIds)
                                                                },
                                                                onDragCancel = {
                                                                    draggingId = null
                                                                },
                                                                onDrag = { change, dragAmount ->
                                                                    change.consume()
                                                                    dragPointerOffset += dragAmount
                                                                    val targetId = tileBounds.entries.firstOrNull { (id, rect) ->
                                                                        id != spec.id && rect.contains(dragPointerOffset)
                                                                    }?.key
                                                                    if (targetId != null) {
                                                                        val list = currentDraftIds.toMutableList()
                                                                        val from = list.indexOf(spec.id)
                                                                        val to = list.indexOf(targetId)
                                                                        if (from >= 0 && to >= 0 && from != to) {
                                                                            val moved = list.removeAt(from)
                                                                            list.add(to, moved)
                                                                            draftGridIds = list
                                                                        }
                                                                    }
                                                                },
                                                            )
                                                        }
                                                    } else {
                                                        Modifier
                                                    },
                                                )
                                                .graphicsLayer {
                                                    if (isReorderMode && animationsEnabled) {
                                                        rotationZ = if (colIdx % 2 == 0) jiggleAngle else -jiggleAngle
                                                    }
                                                    if (isDraggingThis) {
                                                        scaleX = 1.08f
                                                        scaleY = 1.08f
                                                        alpha = 0.85f
                                                    }
                                                },
                                        ) {
                                            OrbitMenuGridTile(
                                                spec = spec,
                                                label = label,
                                                visible = visible,
                                                staggerIndex = globalIdx,
                                                animationsEnabled = animationsEnabled,
                                                animDurationMillis = animDurationMillis,
                                                isWebPage = isWebPage,
                                                isBookmarked = isBookmarked,
                                                isNew = isNew,
                                                isReorderMode = isReorderMode,
                                                isSelectedSwap = isSelectedSwap,
                                                processActiveCount = if (spec.id == BrowserActionId.PROCESS_CENTER.id) {
                                                    processActiveCount
                                                } else {
                                                    0
                                                },
                                                downloadsSummary = if (spec.id == BrowserActionId.DOWNLOADS.id) {
                                                    downloadsSummary
                                                } else {
                                                    DownloadsBadgeSummary()
                                                },
                                                onAddBookmark = onAddCurrentBookmark,
                                                onLongPressEnterReorder = {
                                                    if (!isReorderMode && normalizedQuery.isEmpty()) {
                                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                        onEnterReorderMode()
                                                    }
                                                },
                                                onClick = {
                                                    if (isReorderMode) {
                                                        val prev = selectedSwapId
                                                        if (prev == null) {
                                                            selectedSwapId = spec.id
                                                        } else if (prev == spec.id) {
                                                            selectedSwapId = null
                                                        } else {
                                                            val list = currentDraftIds.toMutableList()
                                                            val a = list.indexOf(prev)
                                                            val b = list.indexOf(spec.id)
                                                            if (a >= 0 && b >= 0) {
                                                                val tmp = list[a]
                                                                list[a] = list[b]
                                                                list[b] = tmp
                                                                draftGridIds = list
                                                                currentOnSaveOrder(list)
                                                            }
                                                            selectedSwapId = null
                                                        }
                                                    } else {
                                                        if (isNew) onMarkActionSeen(spec.id)
                                                        onExecuteAction(spec.id)
                                                    }
                                                },
                                            )
                                        }
                                    }
                                    repeat(columns - rowItems.size) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                } else if (heroEntry == null && toggleEntries.isEmpty() && normalizedQuery.isNotEmpty()) {
                    Text(
                        text = stringResource(R.string.orbit_menu_no_results),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp)
                            .testTag("orbit_menu_empty_search"),
                    )
                }

                // 6. Footer: hint text + "จัดเรียง" / "เสร็จ"
                val footerHint = when {
                    isReorderMode && selectedSwapId != null -> {
                        val name = selectedSwapId?.let { id ->
                            labeledSpecs.firstOrNull { it.first.id == id }?.second
                        }.orEmpty()
                        stringResource(R.string.orbit_menu_swap_selected_hint, name)
                    }
                    isReorderMode -> stringResource(R.string.orbit_menu_reorder_hint)
                    else -> stringResource(R.string.orbit_menu_footer_hint)
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = footerHint,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(
                        onClick = {
                            if (isReorderMode) {
                                currentOnSaveOrder(currentDraftIds)
                                onExitReorderMode()
                            } else {
                                onSearchQueryChange("")
                                onEnterReorderMode()
                            }
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("orbit_menu_reorder_button"),
                    ) {
                        if (!isReorderMode) {
                            Icon(
                                imageVector = Icons.Rounded.Reorder,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                        }
                        Text(
                            text = stringResource(
                                if (isReorderMode) R.string.orbit_menu_done else R.string.orbit_menu_reorder,
                            ),
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OrbitMangaHeroCard(
    spec: BrowserActionSpec,
    label: String,
    visible: Boolean,
    isWebPage: Boolean,
    mangaJobActive: Boolean,
    mangaDoneCount: Int,
    mangaTotalCount: Int,
    animationsEnabled: Boolean,
    onClick: () -> Unit,
) {
    val enabled = isWebPage || mangaJobActive
    val primary = MaterialTheme.colorScheme.primary
    val tertiary = MaterialTheme.colorScheme.tertiary
    val surfaceVariant = MaterialTheme.colorScheme.surfaceVariant
    val hasRealProgress = mangaJobActive && mangaTotalCount > 0

    // Slow shine sweep ONLY when menu is visible, card is saveable, and animations are enabled
    val shineTransition = if (visible && enabled && animationsEnabled) {
        rememberInfiniteTransition(label = "orbit_manga_shine")
    } else {
        null
    }
    val shineFraction by if (shineTransition != null) {
        shineTransition.animateFloat(
            initialValue = -0.3f,
            targetValue = 1.3f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2800, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "orbit_manga_shine_pos",
        )
    } else {
        remember { mutableFloatStateOf(-1f) }
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = if (enabled) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f) else surfaceVariant.copy(alpha = 0.4f),
        border = BorderStroke(
            width = if (enabled) 1.5.dp else 1.dp,
            color = if (enabled) primary.copy(alpha = 0.65f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
        ),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 68.dp)
            .clip(RoundedCornerShape(22.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .testTag("menu_card_save_manga"),
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            if (enabled) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            Brush.linearGradient(
                                colors = listOf(
                                    primary.copy(alpha = 0.22f),
                                    tertiary.copy(alpha = 0.14f),
                                    primary.copy(alpha = 0.08f),
                                ),
                            ),
                        ),
                )
                if (animationsEnabled && shineFraction >= -0.25f) {
                    Canvas(modifier = Modifier.matchParentSize()) {
                        val bandW = size.width * 0.28f
                        val cx = size.width * shineFraction
                        drawRoundRect(
                            brush = Brush.linearGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    Color.White.copy(alpha = 0.14f),
                                    Color.Transparent,
                                ),
                                start = Offset(cx - bandW, 0f),
                                end = Offset(cx + bandW, size.height),
                            ),
                            cornerRadius = CornerRadius(22.dp.toPx(), 22.dp.toPx()),
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                if (enabled) primary.copy(alpha = 0.2f)
                                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.12f),
                            ),
                    ) {
                        Icon(
                            imageVector = spec.icon,
                            contentDescription = null,
                            tint = if (enabled) primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier.size(24.dp),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val subtitle = when {
                            hasRealProgress -> "${stringResource(R.string.orbit_menu_manga_active_status)} • ${
                                stringResource(R.string.orbit_menu_manga_images_count, mangaDoneCount, mangaTotalCount)
                            }"
                            mangaJobActive -> stringResource(R.string.orbit_menu_manga_active_status)
                            isWebPage -> stringResource(R.string.orbit_menu_manga_ready_hint)
                            else -> stringResource(R.string.orbit_menu_manga_disabled_hint)
                        }
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (enabled) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (hasRealProgress) {
                    val progress = (mangaDoneCount.toFloat() / mangaTotalCount.toFloat()).coerceIn(0f, 1f)
                    TsLinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun OrbitQuickTogglePill(
    spec: BrowserActionSpec,
    label: String,
    isActive: Boolean,
    isAdBlock: Boolean,
    adblockExpanded: Boolean,
    blockedTotal: Int,
    animationsEnabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cornerRadius by animateDpAsState(
        targetValue = if (isActive) 14.dp else 22.dp,
        animationSpec = if (animationsEnabled) {
            spring(dampingRatio = 0.72f, stiffness = 420f)
        } else {
            tween(0)
        },
        label = "orbit_toggle_radius",
    )
    val accentColor = if (isAdBlock) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
    val onAccentColor = if (isAdBlock) MaterialTheme.colorScheme.onSecondary else MaterialTheme.colorScheme.onPrimary
    val bgColor = if (isActive) accentColor else MaterialTheme.colorScheme.surfaceContainerHigh
    val contentColor = if (isActive) onAccentColor else MaterialTheme.colorScheme.onSurface

    Surface(
        shape = RoundedCornerShape(cornerRadius),
        color = bgColor,
        border = BorderStroke(
            width = 1.dp,
            color = if (isActive) accentColor else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
        ),
        modifier = modifier
            .heightIn(min = 52.dp)
            .clip(RoundedCornerShape(cornerRadius))
            .clickable(onClick = onClick),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            Icon(
                imageVector = if (isAdBlock) Icons.Rounded.Shield else Icons.Rounded.DesktopWindows,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(20.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = contentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val statusText = when {
                    isAdBlock && blockedTotal > 0 -> stringResource(R.string.orbit_menu_adblock_count_short, blockedTotal)
                    isActive -> stringResource(R.string.orbit_menu_toggle_on)
                    else -> stringResource(R.string.orbit_menu_toggle_off)
                }
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.labelSmall,
                    color = contentColor.copy(alpha = 0.8f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (isAdBlock) {
                Icon(
                    imageVector = if (adblockExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    tint = contentColor.copy(alpha = 0.85f),
                    modifier = Modifier.size(18.dp),
                )
            }

        }
    }
}

@Composable
private fun OrbitMenuGridTile(
    spec: BrowserActionSpec,
    label: String,
    visible: Boolean,
    staggerIndex: Int,
    animationsEnabled: Boolean,
    animDurationMillis: Int,
    isWebPage: Boolean,
    isBookmarked: Boolean,
    isNew: Boolean,
    isReorderMode: Boolean,
    isSelectedSwap: Boolean,
    processActiveCount: Int,
    downloadsSummary: DownloadsBadgeSummary,
    onAddBookmark: () -> Unit,
    onLongPressEnterReorder: () -> Unit,
    onClick: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val enterProgress = remember { Animatable(if (animationsEnabled) 0f else 1f) }
    LaunchedEffect(visible, animationsEnabled, staggerIndex) {
        if (!visible) {
            enterProgress.snapTo(if (animationsEnabled) 0f else 1f)
            return@LaunchedEffect
        }
        if (!animationsEnabled) {
            enterProgress.snapTo(1f)
            return@LaunchedEffect
        }
        val delayMs = (staggerIndex * 32L).coerceAtMost(320L)
        delay(delayMs)
        enterProgress.animateTo(
            targetValue = 1f,
            animationSpec = spring(
                dampingRatio = 0.72f,
                stiffness = Spring.StiffnessMediumLow,
            ),
        )
    }

    val tapMotion = orbitIconMotionFor(spec.id)
    val motionAnim = remember { Animatable(0f) }

    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.9f else 1f,
        animationSpec = if (animationsEnabled) tween(90) else tween(0),
        label = "orbit_tile_press",
    )

    val indeterminateAngle = if (downloadsSummary.activeCount > 0 &&
        downloadsSummary.aggregateProgressFraction == null &&
        animationsEnabled &&
        visible
    ) {
        val tr = rememberInfiniteTransition(label = "orbit_dl_indet")
        tr.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "orbit_dl_spin",
        ).value
    } else {
        0f
    }

    val activeCdSuffix = when {
        processActiveCount > 0 -> ", ${stringResource(R.string.orbit_menu_active_tasks_cd, processActiveCount)}"
        downloadsSummary.activeCount > 0 -> ", ${stringResource(R.string.orbit_menu_active_downloads_cd, downloadsSummary.activeCount)}"
        else -> ""
    }

    val isBookmarkedAccent = spec.id == BrowserActionId.BOOKMARKS.id && isBookmarked
    val iconBoxColor = when {
        isSelectedSwap -> MaterialTheme.colorScheme.primaryContainer
        isBookmarkedAccent -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val iconTint = when {
        isSelectedSwap || isBookmarkedAccent -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurface
    }
    val ringColor = MaterialTheme.colorScheme.primary
    val trackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .graphicsLayer {
                val p = enterProgress.value.coerceIn(0f, 1.15f)
                alpha = p.coerceIn(0f, 1f)
                val flyScale = 0.65f + 0.35f * p
                scaleX = flyScale * pressScale
                scaleY = flyScale * pressScale
                translationX = (1f - p) * 24f
                translationY = (1f - p) * 28f
            }
            .pointerInput(isReorderMode) {
                if (!isReorderMode) {
                    detectDragGesturesAfterLongPress(
                        onDragStart = { onLongPressEnterReorder() },
                        onDrag = { _, _ -> },
                    )
                }
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
            ) {
                if (animationsEnabled && !isReorderMode) {
                    scope.launch {
                        motionAnim.snapTo(0f)
                        motionAnim.animateTo(1f, tween(220))
                    }
                }
                // Fire immediately without delaying navigation/action
                onClick()
            }
            .semantics {
                contentDescription = label + activeCdSuffix
            }
            .padding(vertical = 4.dp)
            .testTag("menu_card_${spec.id}"),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(62.dp),
        ) {
            // Downloads aggregate progress ring around 54dp rounded square icon
            if (downloadsSummary.activeCount > 0) {
                Canvas(modifier = Modifier.size(60.dp)) {
                    val stroke = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round)
                    val inset = 2.dp.toPx()
                    val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
                    drawArc(
                        color = trackColor,
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arcSize,
                        style = stroke,
                    )
                    val fraction = downloadsSummary.aggregateProgressFraction
                    if (fraction != null) {
                        drawArc(
                            color = ringColor,
                            startAngle = -90f,
                            sweepAngle = (fraction * 360f).coerceAtLeast(18f),
                            useCenter = false,
                            topLeft = Offset(inset, inset),
                            size = arcSize,
                            style = stroke,
                        )
                    } else {
                        drawArc(
                            color = ringColor,
                            startAngle = -90f + indeterminateAngle,
                            sweepAngle = 95f,
                            useCenter = false,
                            topLeft = Offset(inset, inset),
                            size = arcSize,
                            style = stroke,
                        )
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(20.dp),
                color = iconBoxColor,
                border = BorderStroke(
                    width = if (isSelectedSwap || isBookmarkedAccent) 1.5.dp else 1.dp,
                    color = if (isSelectedSwap || isBookmarkedAccent) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                    },
                ),
                modifier = Modifier.size(54.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = spec.icon,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier
                            .size(25.dp)
                            .graphicsLayer {
                                val m = motionAnim.value
                                if (m > 0f && m < 1f) {
                                    when (tapMotion) {
                                        OrbitIconMotion.SPIN -> rotationZ = m * 360f
                                        OrbitIconMotion.DROP -> translationY = kotlin.math.sin(m * Math.PI).toFloat() * 14f
                                        OrbitIconMotion.WIGGLE -> rotationZ = kotlin.math.sin(m * Math.PI * 3).toFloat() * 18f
                                        OrbitIconMotion.POP -> {
                                            val s = 1f + kotlin.math.sin(m * Math.PI).toFloat() * 0.25f
                                            scaleX = s
                                            scaleY = s
                                        }
                                    }
                                }
                            },
                    )
                }
            }

            // Live count badges (Process Center / Downloads)
            val badgeCount = if (processActiveCount > 0) processActiveCount else downloadsSummary.activeCount
            if (badgeCount > 0) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceContainerLow),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .testTag("orbit_badge_count_${spec.id}"),
                ) {
                    Text(
                        text = if (badgeCount > 9) "9+" else badgeCount.toString(),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                    )
                }
            } else if (isNew) {
                Surface(
                    shape = RoundedCornerShape(TsRadius.pill),
                    color = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .testTag("orbit_badge_new_${spec.id}"),
                ) {
                    Text(
                        text = stringResource(R.string.orbit_menu_new_badge),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = MaterialTheme.colorScheme.onTertiary,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                    )
                }
            }

            // Bookmark quick-add "+" button preserved on web pages
            if (spec.id == BrowserActionId.BOOKMARKS.id && isWebPage && !isReorderMode) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .minimumInteractiveComponentSize()
                        .clickable { onAddBookmark() }
                        .testTag("menu_bookmark_quick_add"),
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceContainerLow),
                        modifier = Modifier.size(20.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = stringResource(R.string.menu_bookmark_add),
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(13.dp),
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            lineHeight = 14.sp,
        )
    }
}
