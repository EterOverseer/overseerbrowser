package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.PanToolAlt
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.R
import com.example.browser.BrowserActionId
import com.example.browser.BrowserActionRegistry
import com.example.browser.BrowserActionSpec
import com.example.browser.BrowserCustomLayoutConfig
import com.example.browser.BrowserCustomLayoutManager
import com.example.browser.LayoutGestureRow
import com.example.browser.ProcessWidgetDisplayMode
import kotlin.math.roundToInt

private data class GridSlotKey(
    val row: LayoutGestureRow,
    val column: Int,
)

private sealed class DragPayload {
    data class FromPalette(val actionId: String) : DragPayload()
    data class FromSlot(val key: GridSlotKey, val actionId: String) : DragPayload()
}

/**
 * Icon-only 3-row × 6-column bottom bar gesture editor (Incognito Part 3 of 3):
 * - Top row: ปัดขึ้น (Swipe Up)
 * - Middle row: แตะ (Tap, larger navbar look)
 * - Bottom row: กดค้าง (Long Press)
 * Fits 360dp wide screens with zero horizontal scroll and ≥48dp touch targets per slot.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IconOnlyBottomBarGestureEditor(
    config: BrowserCustomLayoutConfig,
    manager: BrowserCustomLayoutManager,
    hapticsEnabled: Boolean,
    showHoldProgressIndicator: Boolean,
    processWidgetDisplayMode: ProcessWidgetDisplayMode,
    onUpdateConfig: (BrowserCustomLayoutConfig) -> Unit,
    onToggleHaptics: (Boolean) -> Unit,
    onToggleHoldIndicator: (Boolean) -> Unit,
    onSelectProcessWidgetMode: (ProcessWidgetDisplayMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    val sanitized = remember(config) { manager.sanitize(config) }
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current

    val maxCols = BrowserActionRegistry.MAX_BOTTOM_BAR_BUTTONS
    val paletteSpecs = remember {
        BrowserActionRegistry.allActions.filter {
            it.isAvailable && it.id != BrowserActionId.NONE.id &&
                (it.supportsBottomBar || it.supportsLongPress || it.supportsSwipeUp)
        }
    }
    val shortPressCandidates = remember(manager) { manager.availableShortPressActions() }
    val longPressCandidates = remember(manager) { manager.availableLongPressActions() }

    var selectedPaletteActionId by remember { mutableStateOf<String?>(null) }
    var feedbackMessage by remember { mutableStateOf<String?>(null) }
    var optionsButtonId by remember { mutableStateOf<String?>(null) }

    // Shared drag-and-drop state
    val slotBounds = remember { mutableStateMapOf<GridSlotKey, Rect>() }
    var editorOriginInWindow by remember { mutableStateOf(Offset.Zero) }
    var gridBoundsInWindow by remember { mutableStateOf(Rect.Zero) }
    var activeDrag by remember { mutableStateOf<DragPayload?>(null) }
    var dragPointerInWindow by remember { mutableStateOf<Offset?>(null) }
    var hoveredSlot by remember { mutableStateOf<GridSlotKey?>(null) }

    val currentConfig by rememberUpdatedState(sanitized)
    val currentOnUpdate by rememberUpdatedState(onUpdateConfig)

    val lockedMediaHint = stringResource(R.string.layout_media_swipe_locked_hint)
    val emptyColHint = stringResource(R.string.layout_column_empty_hint)
    val duplicateBlockedHint = stringResource(R.string.layout_duplicate_blocked_hint)

    fun resolveHoveredSlot(pointer: Offset, payload: DragPayload): GridSlotKey? {
        val hit = slotBounds.entries.firstOrNull { (_, rect) -> rect.contains(pointer) }?.key ?: return null
        return when (payload) {
            is DragPayload.FromSlot -> if (hit.row == payload.key.row) hit else null
            is DragPayload.FromPalette -> hit
        }
    }

    fun applyDrop(payload: DragPayload, ptr: Offset) {
        val target = resolveHoveredSlot(ptr, payload)
        when (payload) {
            is DragPayload.FromPalette -> {
                if (target != null) {
                    val colBtn = currentConfig.bottomBarIds.getOrNull(target.column)
                    when {
                        target.row != LayoutGestureRow.TAP && colBtn == null -> {
                            feedbackMessage = emptyColHint
                        }
                        target.row == LayoutGestureRow.SWIPE_UP &&
                            colBtn != null &&
                            BrowserActionRegistry.isSwipeUpLocked(colBtn) -> {
                            feedbackMessage = lockedMediaHint
                        }
                        else -> {
                            val updated = manager.assignSlot(currentConfig, target.row, target.column, payload.actionId)
                            currentOnUpdate(updated)
                            feedbackMessage = null
                        }
                    }
                }
            }

            is DragPayload.FromSlot -> {
                if (target != null && target != payload.key) {
                    val updated = manager.swapSlots(
                        config = currentConfig,
                        row = payload.key.row,
                        fromColumn = payload.key.column,
                        toColumn = target.column,
                    )
                    currentOnUpdate(updated)
                    feedbackMessage = null
                } else if (!gridBoundsInWindow.inflate(with(density) { 20.dp.toPx() }).contains(ptr)) {
                    // Dragged outside grid -> clear slot
                    val updated = manager.clearSlot(currentConfig, payload.key.row, payload.key.column)
                    currentOnUpdate(updated)
                    feedbackMessage = null
                }
            }
        }
    }

    fun handleSlotTap(row: LayoutGestureRow, col: Int) {
        val buttonId = currentConfig.bottomBarIds.getOrNull(col)
        val isMediaSwipeLocked = row == LayoutGestureRow.SWIPE_UP &&
            buttonId != null &&
            BrowserActionRegistry.isSwipeUpLocked(buttonId)

        if (isMediaSwipeLocked) {
            feedbackMessage = lockedMediaHint
            return
        }

        val pendingAction = selectedPaletteActionId
        if (pendingAction != null) {
            if (row != LayoutGestureRow.TAP && buttonId == null) {
                feedbackMessage = emptyColHint
                return
            }
            if (row == LayoutGestureRow.TAP && pendingAction in currentConfig.bottomBarIds && currentConfig.bottomBarIds.indexOf(pendingAction) != col) {
                // Allow swapping or show subtle feedback
                val updated = manager.assignSlot(currentConfig, row, col, pendingAction)
                currentOnUpdate(updated)
                selectedPaletteActionId = null
                feedbackMessage = null
                return
            }
            val updated = manager.assignSlot(currentConfig, row, col, pendingAction)
            currentOnUpdate(updated)
            selectedPaletteActionId = null
            feedbackMessage = null
            return
        }

        // No palette icon selected: if tapping an occupied TAP slot, open options sheet
        if (row == LayoutGestureRow.TAP && buttonId != null) {
            optionsButtonId = buttonId
        } else if (row != LayoutGestureRow.TAP && buttonId == null) {
            feedbackMessage = emptyColHint
        }
    }

    val rowSwipeLabel = stringResource(R.string.layout_row_swipe_up)
    val rowTapLabel = stringResource(R.string.layout_row_tap)
    val rowLongLabel = stringResource(R.string.layout_row_long_press)
    val emptyLabel = stringResource(R.string.layout_slot_empty)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .onGloballyPositioned { coords ->
                editorOriginInWindow = coords.boundsInWindow().topLeft
            }
            .testTag("icon_only_gesture_editor"),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // 3×6 Aligned Grid Frame
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .onGloballyPositioned { coords ->
                        gridBoundsInWindow = coords.boundsInWindow()
                    },
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    // Row 1: ปัดขึ้น (Swipe Up)
                    GestureRowHeader(
                        icon = Icons.Rounded.KeyboardArrowUp,
                        title = rowSwipeLabel,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        for (col in 0 until maxCols) {
                            val buttonId = sanitized.bottomBarIds.getOrNull(col)
                            val isEmptyCol = buttonId == null
                            val isLocked = buttonId != null && BrowserActionRegistry.isSwipeUpLocked(buttonId)
                            val actionId = when {
                                isEmptyCol || isLocked -> null
                                else -> sanitized.swipeUpActionFor(buttonId).takeIf { it != BrowserActionId.NONE.id }
                            }
                            val spec = actionId?.let { BrowserActionRegistry.find(it) }
                            val key = GridSlotKey(LayoutGestureRow.SWIPE_UP, col)
                            val cdText = stringResource(
                                R.string.layout_slot_cd,
                                rowSwipeLabel,
                                col + 1,
                                when {
                                    isLocked -> lockedMediaHint
                                    spec != null -> stringResource(spec.labelRes)
                                    else -> emptyLabel
                                },
                            )
                            GestureGridSlot(
                                spec = spec,
                                isMiddleRow = false,
                                isEmptyColumn = isEmptyCol,
                                isLocked = isLocked,
                                isHighlighted = hoveredSlot == key,
                                isSelectedTarget = selectedPaletteActionId != null && !isEmptyCol && !isLocked,
                                contentDescription = cdText,
                                testTag = "gesture_slot_swipe_$col",
                                onBoundsChanged = { slotBounds[key] = it },
                                onTap = { handleSlotTap(LayoutGestureRow.SWIPE_UP, col) },
                                onDragStart = if (spec != null && !isLocked) {
                                    { startPtr ->
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        activeDrag = DragPayload.FromSlot(key, spec.id)
                                        dragPointerInWindow = startPtr
                                        hoveredSlot = key
                                    }
                                } else {
                                    null
                                },
                                onDragMove = { delta ->
                                    val next = (dragPointerInWindow ?: Offset.Zero) + delta
                                    dragPointerInWindow = next
                                    activeDrag?.let { hoveredSlot = resolveHoveredSlot(next, it) }
                                },
                                onDragEnd = {
                                    val payload = activeDrag
                                    val ptr = dragPointerInWindow
                                    activeDrag = null
                                    dragPointerInWindow = null
                                    hoveredSlot = null
                                    if (payload != null && ptr != null) {
                                        applyDrop(payload, ptr)
                                    }
                                },
                                onDragCancel = {
                                    activeDrag = null
                                    dragPointerInWindow = null
                                    hoveredSlot = null
                                },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(2.dp))

                    // Row 2: แตะ (Tap — larger, styled like the real bottom navbar)
                    GestureRowHeader(
                        icon = Icons.Rounded.TouchApp,
                        title = rowTapLabel,
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            for (col in 0 until maxCols) {
                                val buttonId = sanitized.bottomBarIds.getOrNull(col)
                                val spec = buttonId?.let { BrowserActionRegistry.find(it) }
                                val key = GridSlotKey(LayoutGestureRow.TAP, col)
                                val cdText = stringResource(
                                    R.string.layout_slot_cd,
                                    rowTapLabel,
                                    col + 1,
                                    spec?.let { stringResource(it.labelRes) } ?: emptyLabel,
                                )
                                GestureGridSlot(
                                    spec = spec,
                                    isMiddleRow = true,
                                    isEmptyColumn = false,
                                    isLocked = spec?.lockedInBottomBar == true,
                                    isHighlighted = hoveredSlot == key,
                                    isSelectedTarget = selectedPaletteActionId != null,
                                    contentDescription = cdText,
                                    testTag = "gesture_slot_tap_$col",
                                    onBoundsChanged = { slotBounds[key] = it },
                                    onTap = { handleSlotTap(LayoutGestureRow.TAP, col) },
                                    onDragStart = if (spec != null) {
                                        { startPtr ->
                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                            activeDrag = DragPayload.FromSlot(key, spec.id)
                                            dragPointerInWindow = startPtr
                                            hoveredSlot = key
                                        }
                                    } else {
                                        null
                                    },
                                    onDragMove = { delta ->
                                        val next = (dragPointerInWindow ?: Offset.Zero) + delta
                                        dragPointerInWindow = next
                                        activeDrag?.let { hoveredSlot = resolveHoveredSlot(next, it) }
                                    },
                                    onDragEnd = {
                                        val payload = activeDrag
                                        val ptr = dragPointerInWindow
                                        activeDrag = null
                                        dragPointerInWindow = null
                                        hoveredSlot = null
                                        if (payload != null && ptr != null) {
                                            applyDrop(payload, ptr)
                                        }
                                    },
                                    onDragCancel = {
                                        activeDrag = null
                                        dragPointerInWindow = null
                                        hoveredSlot = null
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(2.dp))

                    // Row 3: กดค้าง (Long Press)
                    GestureRowHeader(
                        icon = Icons.Rounded.PanToolAlt,
                        title = rowLongLabel,
                        tint = MaterialTheme.colorScheme.secondary,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        for (col in 0 until maxCols) {
                            val buttonId = sanitized.bottomBarIds.getOrNull(col)
                            val isEmptyCol = buttonId == null
                            val actionId = buttonId?.let {
                                sanitized.longPressActionFor(it).takeIf { a -> a != BrowserActionId.NONE.id }
                            }
                            val spec = actionId?.let { BrowserActionRegistry.find(it) }
                            val key = GridSlotKey(LayoutGestureRow.LONG_PRESS, col)
                            val cdText = stringResource(
                                R.string.layout_slot_cd,
                                rowLongLabel,
                                col + 1,
                                spec?.let { stringResource(it.labelRes) } ?: emptyLabel,
                            )
                            GestureGridSlot(
                                spec = spec,
                                isMiddleRow = false,
                                isEmptyColumn = isEmptyCol,
                                isLocked = false,
                                isHighlighted = hoveredSlot == key,
                                isSelectedTarget = selectedPaletteActionId != null && !isEmptyCol,
                                contentDescription = cdText,
                                testTag = "gesture_slot_long_$col",
                                onBoundsChanged = { slotBounds[key] = it },
                                onTap = { handleSlotTap(LayoutGestureRow.LONG_PRESS, col) },
                                onDragStart = if (spec != null) {
                                    { startPtr ->
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        activeDrag = DragPayload.FromSlot(key, spec.id)
                                        dragPointerInWindow = startPtr
                                        hoveredSlot = key
                                    }
                                } else {
                                    null
                                },
                                onDragMove = { delta ->
                                    val next = (dragPointerInWindow ?: Offset.Zero) + delta
                                    dragPointerInWindow = next
                                    activeDrag?.let { hoveredSlot = resolveHoveredSlot(next, it) }
                                },
                                onDragEnd = {
                                    val payload = activeDrag
                                    val ptr = dragPointerInWindow
                                    activeDrag = null
                                    dragPointerInWindow = null
                                    hoveredSlot = null
                                    if (payload != null && ptr != null) {
                                        applyDrop(payload, ptr)
                                    }
                                },
                                onDragCancel = {
                                    activeDrag = null
                                    dragPointerInWindow = null
                                    hoveredSlot = null
                                },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    Text(
                        text = stringResource(R.string.layout_grid_hint),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                    )
                }
            }

            // Inline feedback / media-lock explanation banner
            if (!feedbackMessage.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = feedbackMessage!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.weight(1f),
                        )
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.action_cancel),
                            tint = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier
                                .size(18.dp)
                                .clickable { feedbackMessage = null },
                        )
                    }
                }
            }

            // Selected palette action indicator chip (tap-to-assign fallback)
            val selSpec = selectedPaletteActionId?.let { BrowserActionRegistry.find(it) }
            if (selSpec != null) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = selSpec.icon,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(
                                R.string.layout_selected_action_chip,
                                stringResource(selSpec.labelRes),
                            ),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = { selectedPaletteActionId = null }) {
                            Text(stringResource(R.string.action_cancel))
                        }
                    }
                }
            }

            // Dedicated Options button row for existing bottom bar settings (haptic, hold ring, display mode, short-press)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.layout_palette_title),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                if (sanitized.bottomBarIds.isNotEmpty()) {
                    TextButton(
                        onClick = { optionsButtonId = sanitized.bottomBarIds.first() },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("layout_open_button_options"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.layout_button_options))
                    }
                }
            }

            // Icon-only palette grid (6 columns per row, ≥48dp touch targets)
            val rows = remember(paletteSpecs) { paletteSpecs.chunked(6) }
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                rows.forEach { rowSpecs ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        rowSpecs.forEach { spec ->
                            val isSelected = selectedPaletteActionId == spec.id
                            val actionLabel = stringResource(spec.labelRes)
                            var cellBounds by remember { mutableStateOf(Rect.Zero) }
                            val currentSpec by rememberUpdatedState(spec)
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant
                                },
                                contentColor = if (isSelected) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                border = BorderStroke(
                                    width = if (isSelected) 2.dp else 1.dp,
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                                    },
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .onGloballyPositioned { coords ->
                                        cellBounds = coords.boundsInWindow()
                                    }
                                    .semantics { contentDescription = actionLabel }
                                    .pointerInput(spec.id) {
                                        detectDragGesturesAfterLongPress(
                                            onDragStart = { localOffset ->
                                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                val startPtr = cellBounds.topLeft + localOffset
                                                activeDrag = DragPayload.FromPalette(currentSpec.id)
                                                dragPointerInWindow = startPtr
                                                hoveredSlot = resolveHoveredSlot(startPtr, DragPayload.FromPalette(currentSpec.id))
                                            },
                                            onDrag = { change, dragAmount ->
                                                change.consume()
                                                val next = (dragPointerInWindow ?: Offset.Zero) + dragAmount
                                                dragPointerInWindow = next
                                                activeDrag?.let { hoveredSlot = resolveHoveredSlot(next, it) }
                                            },
                                            onDragEnd = {
                                                val payload = activeDrag
                                                val ptr = dragPointerInWindow
                                                activeDrag = null
                                                dragPointerInWindow = null
                                                hoveredSlot = null
                                                if (payload != null && ptr != null) {
                                                    applyDrop(payload, ptr)
                                                }
                                            },
                                            onDragCancel = {
                                                activeDrag = null
                                                dragPointerInWindow = null
                                                hoveredSlot = null
                                            },
                                        )
                                    }
                                    .clickable {
                                        selectedPaletteActionId = if (isSelected) null else spec.id
                                        feedbackMessage = null
                                    }
                                    .testTag("layout_palette_${spec.id}"),
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.fillMaxSize().padding(vertical = 10.dp),
                                ) {
                                    if (spec.id == BrowserActionId.MENU.id) {
                                        TrueSeekrAppIconNavBadge(size = 22.dp)
                                    } else {
                                        Icon(
                                            imageVector = spec.icon,
                                            contentDescription = null,
                                            modifier = Modifier.size(22.dp),
                                        )
                                    }
                                }
                            }
                        }
                        repeat(6 - rowSpecs.size) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        // Floating chip above finger showing dragged action name
        val dragging = activeDrag
        val ptr = dragPointerInWindow
        if (dragging != null && ptr != null) {
            val actId = when (dragging) {
                is DragPayload.FromPalette -> dragging.actionId
                is DragPayload.FromSlot -> dragging.actionId
            }
            val dragSpec = BrowserActionRegistry.find(actId)
            if (dragSpec != null) {
                val rel = ptr - editorOriginInWindow
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    shadowElevation = 10.dp,
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                x = (rel.x - with(density) { 56.dp.toPx() }).roundToInt(),
                                y = (rel.y - with(density) { 52.dp.toPx() }).roundToInt(),
                            )
                        }
                        .zIndex(50f)
                        .testTag("layout_drag_floating_chip"),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    ) {
                        Icon(
                            imageVector = dragSpec.icon,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(dragSpec.labelRes),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }

    // Per-button options bottom sheet preserving ALL existing settings
    val sheetBtnId = optionsButtonId?.takeIf { it in sanitized.bottomBarIds }
    if (sheetBtnId != null) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { optionsButtonId = null },
            sheetState = sheetState,
        ) {
            val selectedIndex = sanitized.bottomBarIds.indexOf(sheetBtnId)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SelectedButtonConfigCard(
                    buttonId = sheetBtnId,
                    config = sanitized,
                    shortPressCandidates = shortPressCandidates,
                    longPressCandidates = longPressCandidates,
                    hapticsEnabled = hapticsEnabled,
                    showHoldProgressIndicator = showHoldProgressIndicator,
                    processWidgetDisplayMode = processWidgetDisplayMode,
                    onMoveLeft = {
                        if (selectedIndex > 0) {
                            onUpdateConfig(
                                manager.swapSlots(sanitized, LayoutGestureRow.TAP, selectedIndex, selectedIndex - 1),
                            )
                        }
                    },
                    onMoveRight = {
                        if (selectedIndex in 0 until sanitized.bottomBarIds.lastIndex) {
                            onUpdateConfig(
                                manager.swapSlots(sanitized, LayoutGestureRow.TAP, selectedIndex, selectedIndex + 1),
                            )
                        }
                    },
                    onSelectShortPress = { actionId ->
                        onUpdateConfig(manager.setShortPressAction(sanitized, sheetBtnId, actionId))
                    },
                    onSelectLongPress = { actionId ->
                        onUpdateConfig(manager.setLongPressAction(sanitized, sheetBtnId, actionId))
                    },
                    onToggleHaptics = onToggleHaptics,
                    onToggleHoldIndicator = onToggleHoldIndicator,
                    onSelectProcessWidgetMode = onSelectProcessWidgetMode,
                    onSelectDisplayMode = { mode ->
                        onUpdateConfig(manager.setDisplayMode(sanitized, sheetBtnId, mode))
                    },
                )
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun GestureRowHeader(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    tint: Color,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(horizontal = 4.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(14.dp),
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = tint,
        )
    }
}

@Composable
private fun GestureGridSlot(
    spec: BrowserActionSpec?,
    isMiddleRow: Boolean,
    isEmptyColumn: Boolean,
    isLocked: Boolean,
    isHighlighted: Boolean,
    isSelectedTarget: Boolean,
    contentDescription: String,
    testTag: String,
    onBoundsChanged: (Rect) -> Unit,
    onTap: () -> Unit,
    onDragStart: ((Offset) -> Unit)?,
    onDragMove: (Offset) -> Unit,
    onDragEnd: () -> Unit,
    onDragCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val slotHeight = if (isMiddleRow) 56.dp else 48.dp
    val cornerRadius = if (isMiddleRow) 18.dp else 14.dp
    val dashColor = when {
        isHighlighted -> MaterialTheme.colorScheme.primary
        isSelectedTarget -> MaterialTheme.colorScheme.primary.copy(alpha = 0.72f)
        isEmptyColumn -> MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
        else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
    }
    var selfBounds by remember { mutableStateOf(Rect.Zero) }
    val currentOnDragStart by rememberUpdatedState(onDragStart)
    val currentOnDragMove by rememberUpdatedState(onDragMove)
    val currentOnDragEnd by rememberUpdatedState(onDragEnd)
    val currentOnDragCancel by rememberUpdatedState(onDragCancel)

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .heightIn(min = slotHeight)
            .clip(RoundedCornerShape(cornerRadius))
            .background(
                when {
                    isHighlighted -> MaterialTheme.colorScheme.primaryContainer
                    isLocked && !isMiddleRow -> MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.65f)
                    spec != null && isMiddleRow -> MaterialTheme.colorScheme.surface
                    spec != null -> MaterialTheme.colorScheme.surfaceVariant
                    else -> Color.Transparent
                },
            )
            .onGloballyPositioned { coords ->
                val b = coords.boundsInWindow()
                selfBounds = b
                onBoundsChanged(b)
            }
            .semantics { this.contentDescription = contentDescription }
            .then(
                if (onDragStart != null) {
                    Modifier.pointerInput(spec?.id, testTag) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = { localOffset ->
                                currentOnDragStart?.invoke(selfBounds.topLeft + localOffset)
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                currentOnDragMove(dragAmount)
                            },
                            onDragEnd = { currentOnDragEnd() },
                            onDragCancel = { currentOnDragCancel() },
                        )
                    }
                } else {
                    Modifier
                },
            )
            .clickable(onClick = onTap)
            .testTag(testTag),
    ) {
        if (spec == null && !isLocked) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawRoundRect(
                    color = dashColor,
                    cornerRadius = CornerRadius(cornerRadius.toPx(), cornerRadius.toPx()),
                    style = Stroke(
                        width = if (isHighlighted || isSelectedTarget) 2.dp.toPx() else 1.25.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f),
                    ),
                )
            }
        }
        when {
            isLocked && !isMiddleRow -> Icon(
                imageVector = Icons.Rounded.Lock,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                modifier = Modifier.size(18.dp),
            )
            spec != null -> {
                if (spec.id == BrowserActionId.MENU.id) {
                    TrueSeekrAppIconNavBadge(size = if (isMiddleRow) 24.dp else 20.dp)
                } else {
                    Icon(
                        imageVector = spec.icon,
                        contentDescription = null,
                        tint = if (isHighlighted) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else if (isMiddleRow) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(if (isMiddleRow) 24.dp else 20.dp),
                    )
                }
            }
            !isEmptyColumn -> Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier.size(16.dp),
            )
        }
    }
}
