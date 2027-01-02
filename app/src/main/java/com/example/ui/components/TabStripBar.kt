package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FolderCopy
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Workspaces
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.example.R
import com.example.browser.BarHeightRegistry
import com.example.browser.BrowserBarBlock
import com.example.browser.MediaTabManager
import com.example.browser.TabGroupManager
import com.example.browser.TabStripDropAction
import com.example.browser.TabStripEntry
import com.example.browser.UrlUtils
import com.example.data.db.TabEntity
import com.example.data.db.TabGroupEntity
import com.example.ui.design.LocalReducedMotion
import com.example.ui.design.TsRadius
import kotlinx.coroutines.delay
import kotlin.math.min

private enum class InsertionSide { LEFT, RIGHT }

private data class StripDropCandidate(
    val action: TabStripDropAction,
    val highlightedEntryKey: String?,
    val insertionEntryKey: String? = null,
    val insertionSide: InsertionSide? = null,
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TabStripBar(
    entries: List<TabStripEntry>,
    allTabs: List<TabEntity>,
    activeTabId: Long,
    showTopDivider: Boolean,
    showBottomDivider: Boolean,
    onSelectTab: (Long) -> Unit,
    onCloseTab: (Long) -> Unit,
    onNewTab: () -> Unit,
    onToggleGroupExpanded: (Long) -> Unit,
    onRenameGroup: (Long, String) -> Unit,
    onUngroup: (Long) -> Unit,
    onCloseGroup: (Long) -> Unit,
    onApplyDrop: (draggedTabId: Long, action: TabStripDropAction) -> Unit,
    onOpenGroupOrganizer: () -> Unit = {},
    onRestoreClosedTab: () -> Unit = {},
    canDragToMediaPlayer: Boolean = false,
    onMediaDragStart: ((tab: TabEntity, pointerInWindow: Offset) -> Unit)? = null,
    onMediaDragMove: ((pointerInWindow: Offset, deltaX: Float) -> Unit)? = null,
    onMediaDragEnd: ((tab: TabEntity, pointerInWindow: Offset) -> Unit)? = null,
    onMediaDragCancel: (() -> Unit)? = null,
    onPlayInMediaPlayer: ((Long) -> Unit)? = null,
    onStripBoundsChanged: ((Rect) -> Unit)? = null,
    isAtBottom: Boolean = false,
    mediaButtonBoundsInWindow: Rect = Rect.Zero,
    canDragToHomeMode: Boolean = false,
    homeModeTargetCenter: Offset = Offset.Zero,
    onHomeModeDragStateChanged: ((dragging: Boolean, pointer: Offset?) -> Unit)? = null,
    onHomeModeDrop: ((tab: TabEntity, pointer: Offset) -> Unit)? = null,
    onDropDockDragStart: ((tab: TabEntity, pointerInWindow: Offset) -> Unit)? = null,
    onDropDockDragMove: ((pointerInWindow: Offset, deltaX: Float) -> Unit)? = null,
    onDropDockDragEnd: ((tab: TabEntity, pointerInWindow: Offset) -> Unit)? = null,
    onDropDockDragCancel: (() -> Unit)? = null,
    heightDp: Int = BarHeightRegistry.specFor(BrowserBarBlock.TAB_STRIP).defaultHeightDp,
    modifier: Modifier = Modifier,
) {
    val clampedHeightDp = BarHeightRegistry.clamp(BrowserBarBlock.TAB_STRIP, heightDp)
    val haptics = LocalHapticFeedback.current
    val density = androidx.compose.ui.platform.LocalDensity.current
    val closeThresholdPx = with(density) { 36.dp.toPx() }
    val mediaMagnetPx = with(density) { MEDIA_DROP_MAGNET_RADIUS_DP.dp.toPx() }
    val homeMagnetPx = with(density) { HOME_MODE_DROP_MAGNET_RADIUS_DP.dp.toPx() }
    val reducedMotion = LocalReducedMotion.current
    val listState = rememberLazyListState()
    val itemBounds = remember { mutableStateMapOf<String, Rect>() }
    var rowBoundsInWindow by remember { mutableStateOf(Rect.Zero) }
    var draggedTabId by remember { mutableStateOf<Long?>(null) }
    var draggedGroupId by remember { mutableStateOf<Long?>(null) }
    var draggingToMediaPlayer by remember { mutableStateOf(false) }
    var draggingToDropDock by remember { mutableStateOf(false) }
    var draggingToClose by remember { mutableStateOf(false) }
    var dragPointerInWindow by remember { mutableStateOf<Offset?>(null) }
    var activeDropCandidate by remember { mutableStateOf<StripDropCandidate?>(null) }
    var renameTargetGroup by remember { mutableStateOf<TabGroupEntity?>(null) }
    var renameDraft by remember { mutableStateOf("") }
    var openGroupId by remember { mutableStateOf<Long?>(null) }

    val primaryEntries = remember(entries) {
        entries.filterNot { it is TabStripEntry.GroupedChildTab }
    }
    val openGroupEntry = remember(entries, openGroupId) {
        openGroupId?.let { id ->
            entries.filterIsInstance<TabStripEntry.GroupChip>().firstOrNull { it.group.id == id }
        }
    }
    LaunchedEffect(openGroupId, entries) {
        if (openGroupId != null && entries.none { it is TabStripEntry.GroupChip && it.group.id == openGroupId }) {
            openGroupId = null
        }
    }

    val currentEntries by rememberUpdatedState(entries)
    val currentAllTabs by rememberUpdatedState(allTabs)
    val currentOnApplyDrop by rememberUpdatedState(onApplyDrop)
    val currentCanDragToMedia by rememberUpdatedState(canDragToMediaPlayer)
    val currentOnMediaDragStart by rememberUpdatedState(onMediaDragStart)
    val currentOnMediaDragMove by rememberUpdatedState(onMediaDragMove)
    val currentOnMediaDragEnd by rememberUpdatedState(onMediaDragEnd)
    val currentOnMediaDragCancel by rememberUpdatedState(onMediaDragCancel)
    val currentOnCloseTab by rememberUpdatedState(onCloseTab)
    val currentIsAtBottom by rememberUpdatedState(isAtBottom)
    val currentMediaBounds by rememberUpdatedState(mediaButtonBoundsInWindow)
    val currentCanDragToHomeMode by rememberUpdatedState(canDragToHomeMode)
    val currentHomeModeCenter by rememberUpdatedState(homeModeTargetCenter)
    val currentOnHomeModeDragStateChanged by rememberUpdatedState(onHomeModeDragStateChanged)
    val currentOnHomeModeDrop by rememberUpdatedState(onHomeModeDrop)
    val currentOnDropDockStart by rememberUpdatedState(onDropDockDragStart)
    val currentOnDropDockMove by rememberUpdatedState(onDropDockDragMove)
    val currentOnDropDockEnd by rememberUpdatedState(onDropDockDragEnd)
    val currentOnDropDockCancel by rememberUpdatedState(onDropDockDragCancel)

    val flatIndexByTabId = remember(allTabs) {
        allTabs.mapIndexed { index, tab -> tab.id to index }.toMap()
    }
    val currentFlatIndexByTabId by rememberUpdatedState(flatIndexByTabId)

    fun resolveGroupDropCandidate(pointerWindowX: Float, sourceGroupId: Long): StripDropCandidate {
        val entriesSnapshot = currentEntries.filterNot { it is TabStripEntry.GroupedChildTab }
        val tabsSnapshot = currentAllTabs
        val indexMap = currentFlatIndexByTabId
        val rects = entriesSnapshot.mapNotNull { entry ->
            itemBounds[entry.stableKey]?.let { entry to it }
        }.sortedBy { it.second.left }

        if (rects.isEmpty()) {
            return StripDropCandidate(
                action = TabStripDropAction.MoveGroupBeforeIndex(sourceGroupId, 0),
                highlightedEntryKey = null,
            )
        }

        val hit = rects.firstOrNull { (_, rect) ->
            pointerWindowX >= rect.left && pointerWindowX <= rect.right
        }
        if (hit == null) {
            return if (pointerWindowX < rects.first().second.left) {
                StripDropCandidate(
                    action = TabStripDropAction.MoveGroupBeforeIndex(sourceGroupId, 0),
                    highlightedEntryKey = null,
                    insertionEntryKey = rects.first().first.stableKey,
                    insertionSide = InsertionSide.LEFT,
                )
            } else {
                StripDropCandidate(
                    action = TabStripDropAction.MoveGroupBeforeIndex(sourceGroupId, tabsSnapshot.size),
                    highlightedEntryKey = null,
                    insertionEntryKey = rects.last().first.stableKey,
                    insertionSide = InsertionSide.RIGHT,
                )
            }
        }

        val (entry, rect) = hit
        val before = pointerWindowX < rect.center.x
        val targetIndex = when (entry) {
            is TabStripEntry.StandaloneTab -> {
                val index = indexMap[entry.tab.id] ?: 0
                if (before) index else index + 1
            }
            is TabStripEntry.GroupChip -> {
                val first = entry.tabs.firstOrNull()?.let { indexMap[it.id] } ?: 0
                if (entry.group.id == sourceGroupId) {
                    first
                } else {
                    val last = entry.tabs.lastOrNull()?.let { indexMap[it.id] } ?: first
                    if (before) first else last + 1
                }
            }
            is TabStripEntry.GroupedChildTab -> 0
        }
        return StripDropCandidate(
            action = TabStripDropAction.MoveGroupBeforeIndex(sourceGroupId, targetIndex),
            highlightedEntryKey = null,
            insertionEntryKey = entry.stableKey.takeUnless {
                entry is TabStripEntry.GroupChip && entry.group.id == sourceGroupId
            },
            insertionSide = if (before) InsertionSide.LEFT else InsertionSide.RIGHT,
        )
    }

    fun resolveDropCandidate(
        pointerWindowX: Float,
        sourceTabId: Long,
    ): StripDropCandidate {
        val entriesSnapshot = currentEntries
        val tabsSnapshot = currentAllTabs
        val indexMap = currentFlatIndexByTabId
        val rects = entriesSnapshot.mapNotNull { entry ->
            itemBounds[entry.stableKey]?.let { entry to it }
        }.sortedBy { it.second.left }

        if (rects.isEmpty()) {
            return StripDropCandidate(
                action = TabStripDropAction.ReorderBeforeIndex(0, keepGroupId = null),
                highlightedEntryKey = null,
            )
        }

        val hit = rects.firstOrNull { (_, rect) ->
            pointerWindowX >= rect.left && pointerWindowX <= rect.right
        }

        if (hit == null) {
            return if (pointerWindowX < rects.first().second.left) {
                StripDropCandidate(
                    action = TabStripDropAction.ReorderBeforeIndex(0, keepGroupId = null),
                    highlightedEntryKey = null,
                    insertionEntryKey = rects.first().first.stableKey,
                    insertionSide = InsertionSide.LEFT,
                )
            } else {
                StripDropCandidate(
                    action = TabStripDropAction.ReorderBeforeIndex(tabsSnapshot.size, keepGroupId = null),
                    highlightedEntryKey = null,
                    insertionEntryKey = rects.last().first.stableKey,
                    insertionSide = InsertionSide.RIGHT,
                )
            }
        }

        val (entry, rect) = hit
        val edgeZone = min(rect.width * 0.28f, 48f)
        return when (entry) {
            is TabStripEntry.StandaloneTab -> {
                val baseIdx = indexMap[entry.tab.id] ?: 0
                when {
                    entry.tab.id == sourceTabId -> StripDropCandidate(
                        action = TabStripDropAction.ReorderBeforeIndex(baseIdx, keepGroupId = null),
                        highlightedEntryKey = null,
                    )

                    pointerWindowX < rect.left + edgeZone -> StripDropCandidate(
                        action = TabStripDropAction.ReorderBeforeIndex(baseIdx, keepGroupId = null),
                        highlightedEntryKey = null,
                        insertionEntryKey = entry.stableKey,
                        insertionSide = InsertionSide.LEFT,
                    )

                    pointerWindowX > rect.right - edgeZone -> StripDropCandidate(
                        action = TabStripDropAction.ReorderBeforeIndex(baseIdx + 1, keepGroupId = null),
                        highlightedEntryKey = null,
                        insertionEntryKey = entry.stableKey,
                        insertionSide = InsertionSide.RIGHT,
                    )

                    else -> StripDropCandidate(
                        // Sideways drag strictly reorders (prevents accidental grouping when lifting a tab)
                        action = TabStripDropAction.ReorderBeforeIndex(
                            if (pointerWindowX < rect.center.x) baseIdx else baseIdx + 1,
                            keepGroupId = null,
                        ),
                        highlightedEntryKey = null,
                        insertionEntryKey = entry.stableKey,
                        insertionSide = if (pointerWindowX < rect.center.x) InsertionSide.LEFT else InsertionSide.RIGHT,
                    )
                }
            }

            is TabStripEntry.GroupChip -> {
                val firstMemberIdx = entry.tabs.firstOrNull()?.let { indexMap[it.id] } ?: 0
                val afterGroupIdx = (entry.tabs.lastOrNull()?.let { indexMap[it.id] } ?: firstMemberIdx) + 1
                when {
                    pointerWindowX < rect.left + edgeZone -> StripDropCandidate(
                        action = TabStripDropAction.ReorderBeforeIndex(firstMemberIdx, keepGroupId = null),
                        highlightedEntryKey = null,
                        insertionEntryKey = entry.stableKey,
                        insertionSide = InsertionSide.LEFT,
                    )

                    pointerWindowX > rect.right - edgeZone && !entry.group.isExpanded -> StripDropCandidate(
                        action = TabStripDropAction.ReorderBeforeIndex(afterGroupIdx, keepGroupId = null),
                        highlightedEntryKey = null,
                        insertionEntryKey = entry.stableKey,
                        insertionSide = InsertionSide.RIGHT,
                    )

                    else -> StripDropCandidate(
                        action = TabStripDropAction.DropOntoGroup(entry.group.id),
                        highlightedEntryKey = entry.stableKey,
                    )
                }
            }

            is TabStripEntry.GroupedChildTab -> {
                val baseIdx = indexMap[entry.tab.id] ?: 0
                when {
                    entry.tab.id == sourceTabId -> StripDropCandidate(
                        action = TabStripDropAction.ReorderBeforeIndex(baseIdx, keepGroupId = entry.group.id),
                        highlightedEntryKey = null,
                    )

                    pointerWindowX < rect.left + edgeZone -> StripDropCandidate(
                        action = TabStripDropAction.ReorderBeforeIndex(baseIdx, keepGroupId = entry.group.id),
                        highlightedEntryKey = null,
                        insertionEntryKey = entry.stableKey,
                        insertionSide = InsertionSide.LEFT,
                    )

                    pointerWindowX > rect.right - edgeZone -> StripDropCandidate(
                        action = TabStripDropAction.ReorderBeforeIndex(baseIdx + 1, keepGroupId = entry.group.id),
                        highlightedEntryKey = null,
                        insertionEntryKey = entry.stableKey,
                        insertionSide = InsertionSide.RIGHT,
                    )

                    else -> StripDropCandidate(
                        action = TabStripDropAction.DropOntoGroup(entry.group.id),
                        highlightedEntryKey = entry.stableKey,
                    )
                }
            }
        }
    }

    // Smooth horizontal edge auto-scroll while dragging near viewport edges
    LaunchedEffect(draggedTabId, draggedGroupId) {
        while (draggedTabId != null) {
            val pointer = dragPointerInWindow
            val bounds = rowBoundsInWindow
            val activeDragId = draggedTabId
            if (!draggingToMediaPlayer && !draggingToDropDock && pointer != null && bounds.width > 0f && activeDragId != null) {
                val edgeThreshold = 72f
                val delta = when {
                    pointer.x < bounds.left + edgeThreshold -> -18f
                    pointer.x > bounds.right - edgeThreshold -> 18f
                    else -> 0f
                }
                if (delta != 0f) {
                    val consumed = listState.scrollBy(delta)
                    if (consumed != 0f) {
                        val groupId = draggedGroupId
                        activeDropCandidate = if (groupId != null) {
                            resolveGroupDropCandidate(pointer.x, groupId)
                        } else {
                            resolveDropCandidate(pointer.x, activeDragId)
                        }
                    }
                }
            }
            delay(16L)
        }
    }

    // Auto-scroll strip so active tab is fully visible (centered when possible).
    // Never scrolls while dragging a tab or when the tab is already fully visible.
    LaunchedEffect(activeTabId, primaryEntries, draggedTabId, reducedMotion) {
        if (draggedTabId != null) return@LaunchedEffect
        // LazyRow renders primaryEntries only; expanded child rows must not affect its indices.
        val targetIndex = TabGroupManager.indexOfPrimaryStripEntryForTab(primaryEntries, activeTabId)
        if (targetIndex < 0) return@LaunchedEffect

        val layoutInfo = listState.layoutInfo
        val viewportStart = layoutInfo.viewportStartOffset
        val viewportEnd = layoutInfo.viewportEndOffset
        val viewportWidth = viewportEnd - viewportStart
        if (viewportWidth <= 0) return@LaunchedEffect

        val existingItem = layoutInfo.visibleItemsInfo.firstOrNull { it.index == targetIndex }
        if (existingItem != null &&
            existingItem.offset >= viewportStart &&
            existingItem.offset + existingItem.size <= viewportEnd
        ) {
            return@LaunchedEffect
        }

        if (existingItem != null) {
            val itemCenter = existingItem.offset + existingItem.size / 2f
            val viewportCenter = viewportStart + viewportWidth / 2f
            val delta = itemCenter - viewportCenter
            if (reducedMotion) {
                listState.scrollBy(delta)
            } else {
                listState.animateScrollBy(delta)
            }
        } else {
            if (reducedMotion) {
                listState.scrollToItem(targetIndex)
            } else {
                listState.animateScrollToItem(targetIndex)
            }
            val settledInfo = listState.layoutInfo
            val settledItem = settledInfo.visibleItemsInfo.firstOrNull { it.index == targetIndex }
            if (settledItem != null) {
                val settledStart = settledInfo.viewportStartOffset
                val settledWidth = settledInfo.viewportEndOffset - settledStart
                val delta = (settledItem.offset + settledItem.size / 2f) - (settledStart + settledWidth / 2f)
                if (delta != 0f) {
                    if (reducedMotion) {
                        listState.scrollBy(delta)
                    } else {
                        listState.animateScrollBy(delta)
                    }
                }
            }
        }
    }

    if (renameTargetGroup != null) {
        val groupToRename = renameTargetGroup!!
        AlertDialog(
            onDismissRequest = { renameTargetGroup = null },
            title = { Text(stringResource(R.string.tab_group_rename)) },
            text = {
                OutlinedTextField(
                    value = renameDraft,
                    onValueChange = { renameDraft = it },
                    label = { Text(stringResource(R.string.tab_group_rename_hint)) },
                    singleLine = true,
                    shape = RoundedCornerShape(TsRadius.chip),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tab_group_rename_input"),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onRenameGroup(groupToRename.id, renameDraft)
                        renameTargetGroup = null
                    },
                    modifier = Modifier.testTag("tab_group_rename_confirm"),
                ) {
                    Text(stringResource(R.string.action_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { renameTargetGroup = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    val insertionBarColor = MaterialTheme.colorScheme.primary

    Surface(
        color = MaterialTheme.colorScheme.background,
        tonalElevation = 1.dp,
        modifier = modifier
            .fillMaxWidth()
            .zIndex(2f)
            .testTag("tab_strip_bar"),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            if (showTopDivider) {
                HorizontalDivider(
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                )
            }

            val groupRowContent: @Composable () -> Unit = {
                com.example.ui.design.TsAnimatedVisibility(
                    visible = openGroupEntry != null,
                ) {
                    val activeGroup = openGroupEntry ?: return@TsAnimatedVisibility
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("tab_group_second_row"),
                    ) {
                        if (isAtBottom) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(2.dp)
                                    .background(MaterialTheme.colorScheme.primary),
                            )
                        }
                        LazyRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                            contentPadding = PaddingValues(horizontal = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            items(activeGroup.tabs, key = { "group_row_${it.id}" }) { member ->
                                val memberStableKey = "child_tab_${member.id}"
                                val currentMember by rememberUpdatedState(member)
                                val isActiveMember = member.id == activeTabId
                                val isBeingDragged = draggedTabId == member.id
                                val isDropHighlighted =
                                    activeDropCandidate?.highlightedEntryKey == memberStableKey
                                val memberTitle = when {
                                    UrlUtils.isHomeUrl(member.url) -> stringResource(R.string.tabs_home_title)
                                    member.title.isNotBlank() -> member.title
                                    else -> UrlUtils.displayHostOrUrl(member.url)
                                }
                                Surface(
                                    shape = RoundedCornerShape(TsRadius.chip),
                                    color = when {
                                        isDropHighlighted -> MaterialTheme.colorScheme.secondaryContainer
                                        isActiveMember -> MaterialTheme.colorScheme.primaryContainer
                                        else -> MaterialTheme.colorScheme.surface
                                    },
                                    border = BorderStroke(
                                        width = if (isDropHighlighted || isActiveMember) 1.5.dp else 1.dp,
                                        color = when {
                                            isDropHighlighted -> MaterialTheme.colorScheme.secondary
                                            isActiveMember -> MaterialTheme.colorScheme.primary
                                            else -> MaterialTheme.colorScheme.outlineVariant
                                        },
                                    ),
                                    modifier = Modifier
                                        .widthIn(min = 84.dp, max = 148.dp)
                                        .height(38.dp)
                                        .graphicsLayer {
                                            alpha = if (isBeingDragged) 0.62f else 1f
                                            scaleX = if (isBeingDragged) 1.04f else 1f
                                            scaleY = if (isBeingDragged) 1.04f else 1f
                                        }
                                        .onGloballyPositioned { coords ->
                                            itemBounds[memberStableKey] = coords.boundsInWindow()
                                        }
                                        .pointerInput(member.id) {
                                            detectDragGesturesAfterLongPress(
                                                onDragStart = { localOffset ->
                                                    val latestMember = currentMember
                                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    val bounds = itemBounds[memberStableKey] ?: Rect.Zero
                                                    draggedTabId = latestMember.id
                                                    draggedGroupId = null
                                                    draggingToMediaPlayer = false
                                                    draggingToDropDock = false
                                                    draggingToClose = false
                                                    val startWindow = Offset(
                                                        bounds.left + localOffset.x,
                                                        bounds.top + localOffset.y,
                                                    )
                                                    dragPointerInWindow = startWindow
                                                    activeDropCandidate =
                                                        resolveDropCandidate(startWindow.x, latestMember.id)
                                                },
                                                onDrag = { change, dragAmount ->
                                                    change.consume()
                                                    val latestMember = currentMember
                                                    val next = (dragPointerInWindow ?: Offset.Zero) + dragAmount
                                                    dragPointerInWindow = next
                                                    activeDropCandidate =
                                                        resolveDropCandidate(next.x, latestMember.id)
                                                },
                                                onDragEnd = {
                                                    val sourceId = draggedTabId
                                                    val candidate = activeDropCandidate
                                                    draggedTabId = null
                                                    draggingToMediaPlayer = false
                                                    draggingToDropDock = false
                                                    draggingToClose = false
                                                    dragPointerInWindow = null
                                                    activeDropCandidate = null
                                                    if (sourceId != null && candidate != null) {
                                                        currentOnApplyDrop(sourceId, candidate.action)
                                                    }
                                                },
                                                onDragCancel = {
                                                    draggedTabId = null
                                                    draggingToMediaPlayer = false
                                                    draggingToDropDock = false
                                                    draggingToClose = false
                                                    dragPointerInWindow = null
                                                    activeDropCandidate = null
                                                },
                                            )
                                        }
                                        .clickable { onSelectTab(member.id) }
                                        .testTag("tab_group_row_tab_${member.id}"),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = memberTitle,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (isActiveMember) {
                                                MaterialTheme.colorScheme.onPrimaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.onSurface
                                            },
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                        if (!isAtBottom) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(2.dp)
                                    .background(MaterialTheme.colorScheme.primary),
                            )
                        }
                    }
                }
            }

            if (isAtBottom) {
                groupRowContent()
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(clampedHeightDp.dp)
                    .clipToBounds(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LazyRow(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .height(clampedHeightDp.dp)
                        .onGloballyPositioned { coords ->
                            val bounds = coords.boundsInWindow()
                            rowBoundsInWindow = bounds
                            onStripBoundsChanged?.invoke(bounds)
                        },
                    contentPadding = PaddingValues(horizontal = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    items(primaryEntries, key = { it.stableKey }) { entry ->
                        val insertionSide = if (activeDropCandidate?.insertionEntryKey == entry.stableKey) {
                            activeDropCandidate?.insertionSide
                        } else {
                            null
                        }
                        when (entry) {
                            is TabStripEntry.GroupChip -> {
                                var menuOpen by remember(entry.group.id) { mutableStateOf(false) }
                                val isDropHighlighted =
                                    activeDropCandidate?.highlightedEntryKey == entry.stableKey
                                val isGroupDragged = draggedGroupId == entry.group.id
                                val currentGroupEntry by rememberUpdatedState(entry)

                                Box(
                                    modifier = Modifier
                                        .onGloballyPositioned { coords ->
                                            itemBounds[entry.stableKey] = coords.boundsInWindow()
                                        }
                                        .pointerInput(entry.group.id) {
                                            detectDragGesturesAfterLongPress(
                                                onDragStart = { localOffset ->
                                                    val latestGroup = currentGroupEntry
                                                    val sourceTabId = latestGroup.tabs.firstOrNull()?.id
                                                    if (sourceTabId != null) {
                                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                        val bounds = itemBounds[latestGroup.stableKey] ?: Rect.Zero
                                                        draggedGroupId = latestGroup.group.id
                                                        draggedTabId = sourceTabId
                                                        draggingToMediaPlayer = false
                                                        draggingToDropDock = false
                                                        draggingToClose = false
                                                        val startWindow = Offset(
                                                            bounds.left + localOffset.x,
                                                            bounds.top + localOffset.y,
                                                        )
                                                        dragPointerInWindow = startWindow
                                                        activeDropCandidate = resolveGroupDropCandidate(
                                                            startWindow.x, latestGroup.group.id,
                                                        )
                                                    }
                                                },
                                                onDrag = { change, dragAmount ->
                                                    change.consume()
                                                    val groupId = draggedGroupId
                                                    if (groupId != null) {
                                                        val next = (dragPointerInWindow ?: Offset.Zero) + dragAmount
                                                        dragPointerInWindow = next
                                                        activeDropCandidate = resolveGroupDropCandidate(next.x, groupId)
                                                    }
                                                },
                                                onDragEnd = {
                                                    val groupId = draggedGroupId
                                                    val sourceTabId = draggedTabId
                                                    val candidate = activeDropCandidate
                                                    draggedTabId = null
                                                    draggedGroupId = null
                                                    draggingToMediaPlayer = false
                                                    draggingToDropDock = false
                                                    draggingToClose = false
                                                    dragPointerInWindow = null
                                                    activeDropCandidate = null
                                                    if (groupId != null && sourceTabId != null &&
                                                        candidate?.action is TabStripDropAction.MoveGroupBeforeIndex
                                                    ) {
                                                        currentOnApplyDrop(sourceTabId, candidate.action)
                                                    }
                                                },
                                                onDragCancel = {
                                                    draggedTabId = null
                                                    draggedGroupId = null
                                                    draggingToMediaPlayer = false
                                                    draggingToDropDock = false
                                                    draggingToClose = false
                                                    dragPointerInWindow = null
                                                    activeDropCandidate = null
                                                },
                                            )
                                        }
                                        .drawWithContent {
                                            drawContent()
                                            if (insertionSide != null) {
                                                val barWidth = 3.dp.toPx()
                                                val x = if (insertionSide == InsertionSide.LEFT) {
                                                    0f
                                                } else {
                                                    size.width - barWidth
                                                }
                                                drawRect(
                                                    color = insertionBarColor,
                                                    topLeft = Offset(x, 4.dp.toPx()),
                                                    size = androidx.compose.ui.geometry.Size(
                                                        barWidth,
                                                        (size.height - 8.dp.toPx()).coerceAtLeast(4f),
                                                    ),
                                                )
                                            }
                                        },
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(TsRadius.chip),
                                        color = when {
                                            isDropHighlighted -> MaterialTheme.colorScheme.primaryContainer
                                            entry.containsActiveTab -> MaterialTheme.colorScheme.secondaryContainer
                                            else -> MaterialTheme.colorScheme.surfaceVariant
                                        },
                                        border = BorderStroke(
                                            width = if (isDropHighlighted || entry.containsActiveTab) 1.5.dp else 1.dp,
                                            color = when {
                                                isDropHighlighted -> MaterialTheme.colorScheme.primary
                                                entry.containsActiveTab -> MaterialTheme.colorScheme.secondary
                                                else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
                                            },
                                        ),
                                        modifier = Modifier
                                            .widthIn(min = 76.dp, max = 112.dp)
                                            .heightIn(min = 40.dp)
                                            .graphicsLayer {
                                                alpha = if (isGroupDragged) 0.62f else 1f
                                                scaleX = if (isGroupDragged) 1.04f else 1f
                                                scaleY = if (isGroupDragged) 1.04f else 1f
                                            }
                                            .clickable {
                                                openGroupId = if (openGroupId == entry.group.id) null else entry.group.id
                                            }
                                            .testTag("tab_group_chip_${entry.group.id}"),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(start = 6.dp, end = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.FolderCopy,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.secondary,
                                                modifier = Modifier.size(13.dp),
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = stringResource(
                                                    R.string.tab_group_chip_label,
                                                    entry.group.title,
                                                    entry.tabs.size,
                                                ),
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false),
                                            )
                                            Icon(
                                                imageVector = if (openGroupId == entry.group.id) {
                                                    Icons.Rounded.ExpandLess
                                                } else {
                                                    Icons.Rounded.ExpandMore
                                                },
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(14.dp),
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .width(24.dp)
                                                    .heightIn(min = 40.dp)
                                                    .clickable { menuOpen = true }
                                                    .testTag("tab_group_menu_${entry.group.id}"),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.MoreHoriz,
                                                    contentDescription = stringResource(R.string.tab_group_options),
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(14.dp),
                                                )
                                            }
                                        }
                                    }

                                    DropdownMenu(
                                        expanded = menuOpen,
                                        onDismissRequest = { menuOpen = false },
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.group_management_open)) },
                                            leadingIcon = {
                                                Icon(Icons.Rounded.Workspaces, contentDescription = null)
                                            },
                                            onClick = {
                                                menuOpen = false
                                                onOpenGroupOrganizer()
                                            },
                                        )
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.tab_group_rename)) },
                                            leadingIcon = {
                                                Icon(Icons.Rounded.DriveFileRenameOutline, contentDescription = null)
                                            },
                                            onClick = {
                                                menuOpen = false
                                                renameDraft = entry.group.title
                                                renameTargetGroup = entry.group
                                            },
                                        )
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.tab_group_ungroup)) },
                                            leadingIcon = {
                                                Icon(Icons.Rounded.LinkOff, contentDescription = null)
                                            },
                                            onClick = {
                                                menuOpen = false
                                                onUngroup(entry.group.id)
                                            },
                                        )
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    text = stringResource(R.string.tab_group_close),
                                                    color = MaterialTheme.colorScheme.error,
                                                )
                                            },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = Icons.Rounded.Close,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.error,
                                                )
                                            },
                                            onClick = {
                                                menuOpen = false
                                                onCloseGroup(entry.group.id)
                                            },
                                        )
                                    }
                                }
                            }

                            is TabStripEntry.StandaloneTab,
                            is TabStripEntry.GroupedChildTab,
                            -> {
                                val tab = when (entry) {
                                    is TabStripEntry.StandaloneTab -> entry.tab
                                    is TabStripEntry.GroupedChildTab -> entry.tab
                                    is TabStripEntry.GroupChip -> error("unreachable")
                                }
                                val isGrouped = entry is TabStripEntry.GroupedChildTab
                                val isActive = tab.id == activeTabId
                                val isDragged = draggedTabId == tab.id
                                val isDropHighlighted =
                                    activeDropCandidate?.highlightedEntryKey == entry.stableKey
                                val displayTitle = when {
                                    UrlUtils.isHomeUrl(tab.url) -> stringResource(R.string.tabs_home_title)
                                    tab.title.isNotBlank() -> tab.title
                                    else -> UrlUtils.displayHostOrUrl(tab.url)
                                }

                                val playInPlayerLabel = stringResource(R.string.media_tab_action_play_in_player)
                                val closeTabActionLabel = stringResource(R.string.tab_strip_action_close_tab)
                                val cancelSlotLabel = stringResource(R.string.drop_dock_strip_cancel_slot)
                                val currentTab by rememberUpdatedState(tab)
                                val currentEntryKey by rememberUpdatedState(entry.stableKey)
                                val isMovableWebTab = MediaTabManager.isMovableWebUrl(tab.url)
                                val showCancelSlot = isDragged && draggingToDropDock
                                val cancelSlotBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.85f)
                                Surface(
                                    shape = RoundedCornerShape(TsRadius.chip),
                                    shadowElevation = if (isDragged && !showCancelSlot) 6.dp else 0.dp,
                                    color = when {
                                        showCancelSlot -> MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.55f)
                                        isDropHighlighted -> MaterialTheme.colorScheme.secondaryContainer
                                        isActive -> MaterialTheme.colorScheme.primaryContainer
                                        isGrouped -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.35f)
                                        else -> MaterialTheme.colorScheme.surfaceVariant
                                    },
                                    border = if (showCancelSlot) {
                                        null
                                    } else {
                                        BorderStroke(
                                            width = when {
                                                isDropHighlighted || isActive || isDragged -> 1.5.dp
                                                isGrouped -> 1.dp
                                                else -> 0.5.dp
                                            },
                                            color = when {
                                                isDragged -> MaterialTheme.colorScheme.primary
                                                isDropHighlighted -> MaterialTheme.colorScheme.secondary
                                                isActive -> MaterialTheme.colorScheme.primary
                                                isGrouped -> MaterialTheme.colorScheme.secondary.copy(alpha = 0.6f)
                                                else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                                            },
                                        )
                                    },
                                    modifier = Modifier
                                        .widthIn(
                                            min = if (showCancelSlot) 118.dp else 76.dp,
                                            max = if (showCancelSlot) 156.dp else 112.dp,
                                        )
                                        .heightIn(min = 40.dp)
                                        .zIndex(if (isDragged) 10f else 0f)
                                        .graphicsLayer {
                                            alpha = if (isDragged) {
                                                if (draggingToMediaPlayer && !showCancelSlot) 0.45f else 0.96f
                                            } else {
                                                1f
                                            }
                                            scaleX = if (isDragged && !draggingToMediaPlayer && !showCancelSlot) 1.06f else 1f
                                            scaleY = if (isDragged && !draggingToMediaPlayer && !showCancelSlot) 1.06f else 1f
                                        }
                                        .onGloballyPositioned { coords ->
                                            itemBounds[entry.stableKey] = coords.boundsInWindow()
                                        }
                                        .semantics {
                                            val actions = mutableListOf(
                                                CustomAccessibilityAction(label = closeTabActionLabel) {
                                                    currentOnCloseTab(currentTab.id)
                                                    true
                                                },
                                            )
                                            if (canDragToMediaPlayer && isMovableWebTab && onPlayInMediaPlayer != null) {
                                                actions.add(
                                                    CustomAccessibilityAction(label = playInPlayerLabel) {
                                                        onPlayInMediaPlayer(currentTab.id)
                                                        true
                                                    },
                                                )
                                            }
                                            customActions = actions
                                        }
                                        .drawWithContent {
                                            drawContent()
                                            if (showCancelSlot) {
                                                val strokePx = 1.5.dp.toPx()
                                                val cornerPx = TsRadius.chip.toPx()
                                                drawRoundRect(
                                                    color = cancelSlotBorderColor,
                                                    cornerRadius = CornerRadius(cornerPx, cornerPx),
                                                    style = Stroke(
                                                        width = strokePx,
                                                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f),
                                                    ),
                                                )
                                            } else if (insertionSide != null && !draggingToMediaPlayer && !draggingToDropDock) {
                                                val barWidth = 3.dp.toPx()
                                                val x = if (insertionSide == InsertionSide.LEFT) {
                                                    0f
                                                } else {
                                                    size.width - barWidth
                                                }
                                                drawRect(
                                                    color = insertionBarColor,
                                                    topLeft = Offset(x, 4.dp.toPx()),
                                                    size = androidx.compose.ui.geometry.Size(
                                                        barWidth,
                                                        (size.height - 8.dp.toPx()).coerceAtLeast(4f),
                                                    ),
                                                )
                                            }
                                        }
                                        .pointerInput(tab.id) {
                                            detectDragGesturesAfterLongPress(
                                                onDragStart = { localOffset ->
                                                    val latestTab = currentTab
                                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    val selfRect = itemBounds[currentEntryKey] ?: Rect.Zero
                                                    draggedTabId = latestTab.id
                                                    draggedGroupId = null
                                                    draggingToMediaPlayer = false
                                                    draggingToDropDock = false
                                                    draggingToClose = false
                                                    val startWindow = Offset(
                                                        selfRect.left + localOffset.x,
                                                        selfRect.top + localOffset.y,
                                                    )
                                                    dragPointerInWindow = startWindow
                                                    activeDropCandidate =
                                                        resolveDropCandidate(startWindow.x, latestTab.id)
                                                },
                                                onDrag = { change, dragAmount ->
                                                    change.consume()
                                                    val latestTab = currentTab
                                                    val next = (dragPointerInWindow ?: Offset.Zero) + dragAmount
                                                    dragPointerInWindow = next
                                                    val dockHandler = currentOnDropDockStart
                                                    if (dockHandler != null) {
                                                        val leftStrip = if (currentIsAtBottom) {
                                                            rowBoundsInWindow.top > 0f && next.y < rowBoundsInWindow.top - 12f
                                                        } else {
                                                            rowBoundsInWindow.bottom > 0f && next.y > rowBoundsInWindow.bottom + 12f
                                                        }
                                                        if (!draggingToDropDock && leftStrip) {
                                                            draggingToDropDock = true
                                                            activeDropCandidate = null
                                                            dockHandler(latestTab, next)
                                                        } else if (draggingToDropDock) {
                                                            currentOnDropDockMove?.invoke(next, dragAmount.x)
                                                        } else {
                                                            activeDropCandidate = resolveDropCandidate(next.x, latestTab.id)
                                                        }
                                                    } else {
                                                        val awayFromStrip = if (currentIsAtBottom) {
                                                            rowBoundsInWindow.top > 0f && next.y < rowBoundsInWindow.top - closeThresholdPx
                                                        } else {
                                                            rowBoundsInWindow.bottom > 0f && next.y > rowBoundsInWindow.bottom + closeThresholdPx
                                                        }
                                                        val overMedia = currentCanDragToMedia &&
                                                            isWithinMediaDropZone(next, currentMediaBounds, mediaMagnetPx)
                                                        val overHomeMode = currentCanDragToHomeMode &&
                                                            isWithinHomeModeDropZone(next, currentHomeModeCenter, homeMagnetPx)
                                                        val exitedStripForHome = currentCanDragToHomeMode &&
                                                            (awayFromStrip || (rowBoundsInWindow.bottom > 0f && next.y > rowBoundsInWindow.bottom + 12f))
                                                        if (exitedStripForHome) {
                                                            currentOnHomeModeDragStateChanged?.invoke(true, next)
                                                        } else {
                                                            currentOnHomeModeDragStateChanged?.invoke(false, null)
                                                        }
                                                        val exitedStripForMedia = currentCanDragToMedia &&
                                                            !currentIsAtBottom &&
                                                            rowBoundsInWindow.bottom > 0f &&
                                                            next.y > rowBoundsInWindow.bottom + 12f
                                                        if (exitedStripForMedia) {
                                                            if (!draggingToMediaPlayer) {
                                                                draggingToMediaPlayer = true
                                                                activeDropCandidate = null
                                                                currentOnMediaDragStart?.invoke(latestTab, next)
                                                            } else {
                                                                currentOnMediaDragMove?.invoke(next, dragAmount.x)
                                                            }
                                                        } else if (draggingToMediaPlayer && !currentIsAtBottom && next.y <= rowBoundsInWindow.bottom) {
                                                            draggingToMediaPlayer = false
                                                            currentOnMediaDragCancel?.invoke()
                                                            activeDropCandidate = resolveDropCandidate(next.x, latestTab.id)
                                                        } else if (!draggingToMediaPlayer) {
                                                            activeDropCandidate =
                                                                resolveDropCandidate(next.x, latestTab.id)
                                                        } else {
                                                            currentOnMediaDragMove?.invoke(next, dragAmount.x)
                                                        }
                                                        draggingToClose = awayFromStrip && !overMedia && !overHomeMode
                                                    }
                                                },
                                                onDragEnd = {
                                                    val latestTab = currentTab
                                                    val candidate = activeDropCandidate
                                                    val sourceId = draggedTabId
                                                    val wasDockDrag = draggingToDropDock
                                                    val wasMediaDrag = draggingToMediaPlayer
                                                    val shouldClose = draggingToClose
                                                    val lastPtr = dragPointerInWindow ?: Offset.Zero
                                                    draggedTabId = null
                                                    draggedGroupId = null
                                                    draggingToDropDock = false
                                                    draggingToMediaPlayer = false
                                                    draggingToClose = false
                                                    dragPointerInWindow = null
                                                    activeDropCandidate = null
                                                    if (wasDockDrag) {
                                                        currentOnDropDockEnd?.invoke(latestTab, lastPtr)
                                                    } else {
                                                        val overMedia = currentCanDragToMedia &&
                                                            isWithinMediaDropZone(lastPtr, currentMediaBounds, mediaMagnetPx)
                                                        val overHomeMode = currentCanDragToHomeMode &&
                                                            isWithinHomeModeDropZone(lastPtr, currentHomeModeCenter, homeMagnetPx)
                                                        currentOnHomeModeDragStateChanged?.invoke(false, null)
                                                        when {
                                                            overHomeMode -> {
                                                                if (wasMediaDrag) {
                                                                    currentOnMediaDragCancel?.invoke()
                                                                }
                                                                currentOnHomeModeDrop?.invoke(latestTab, lastPtr)
                                                            }
                                                            wasMediaDrag && overMedia -> {
                                                                currentOnMediaDragEnd?.invoke(latestTab, lastPtr)
                                                            }
                                                            shouldClose && sourceId != null -> {
                                                                if (wasMediaDrag) {
                                                                    currentOnMediaDragCancel?.invoke()
                                                                }
                                                                currentOnCloseTab(sourceId)
                                                            }
                                                            wasMediaDrag -> {
                                                                currentOnMediaDragEnd?.invoke(latestTab, lastPtr)
                                                            }
                                                            sourceId != null && candidate != null -> {
                                                                currentOnApplyDrop(sourceId, candidate.action)
                                                            }
                                                        }
                                                    }
                                                },
                                                onDragCancel = {
                                                    val wasDockDrag = draggingToDropDock
                                                    val wasMediaDrag = draggingToMediaPlayer
                                                    draggedTabId = null
                                                    draggedGroupId = null
                                                    draggingToDropDock = false
                                                    draggingToMediaPlayer = false
                                                    draggingToClose = false
                                                    dragPointerInWindow = null
                                                    activeDropCandidate = null
                                                    currentOnHomeModeDragStateChanged?.invoke(false, null)
                                                    if (wasDockDrag) {
                                                        currentOnDropDockCancel?.invoke()
                                                    } else if (wasMediaDrag) {
                                                        currentOnMediaDragCancel?.invoke()
                                                    }
                                                },
                                            )
                                        }
                                        .clickable { onSelectTab(tab.id) }
                                        .testTag(if (showCancelSlot) "tab_strip_cancel_slot" else "tab_strip_pill_${tab.id}"),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = if (showCancelSlot) cancelSlotLabel else displayTitle,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Normal,
                                            color = when {
                                                showCancelSlot -> MaterialTheme.colorScheme.onSurfaceVariant
                                                isActive -> MaterialTheme.colorScheme.onPrimaryContainer
                                                else -> MaterialTheme.colorScheme.onSurface
                                            },
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .combinedClickable(
                            onClick = onNewTab,
                            onLongClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                onRestoreClosedTab()
                            },
                        )
                        .testTag("tab_strip_new_tab_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = stringResource(R.string.tabs_restore_closed_cd),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            if (!isAtBottom) {
                groupRowContent()
            }

            if (showBottomDivider) {
                HorizontalDivider(
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                )
            }
        }
    }
}
