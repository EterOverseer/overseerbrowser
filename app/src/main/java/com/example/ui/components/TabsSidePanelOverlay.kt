package com.example.ui.components

import android.graphics.Bitmap
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FolderCopy
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Workspaces
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.R
import com.example.browser.GroupManagementExitAction
import com.example.browser.GroupOrganizerDraft
import com.example.browser.MediaTabManager
import com.example.browser.TabGroupManager
import com.example.browser.TabSheetEntry
import com.example.browser.TabWorkspaceState
import com.example.browser.UrlUtils
import com.example.data.db.TabEntity
import com.example.data.db.TabGroupEntity
import com.example.ui.design.LocalReducedMotion
import com.example.ui.design.TsRadius
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Reusable snapshot-blur backdrop shared by TabsSidePanelOverlay and Orbit Menu.
 * Never attaches RenderEffect to a SurfaceView-backed GeckoView: blurs the captured bitmap
 * on API 31+ with ~40% black dim, or uses a ~65% black dim when bitmap is null or < API 31.
 */
@Composable
fun SnapshotBlurScrim(
    snapshot: Bitmap?,
    alphaProgress: Float,
    onTapOutside: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val clamped = alphaProgress.coerceIn(0f, 1f)
    val canBlurBitmap = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
        snapshot != null &&
        !snapshot.isRecycled
    val imageBitmap = remember(snapshot) {
        if (snapshot != null && !snapshot.isRecycled) {
            runCatching { snapshot.asImageBitmap() }.getOrNull()
        } else {
            null
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .then(
                if (onTapOutside != null) {
                    Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onTapOutside,
                    )
                } else {
                    Modifier
                },
            ),
    ) {
        if (canBlurBitmap && imageBitmap != null) {
            Image(
                bitmap = imageBitmap,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = clamped }
                    .blur(20.dp),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.40f * clamped)),
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.65f * clamped)),
            )
        }
    }
}

/**
 * Optional extra bubble slot rendered alongside Group and New Tab (used by Incognito Part 2).
 */
data class TabsPanelExtraBubble(
    val label: String,
    val icon: @Composable () -> Unit,
    val containerColor: Color,
    val contentColor: Color,
    val testTag: String,
    val onClick: () -> Unit,
)

@Composable
fun TabsSidePanelOverlay(
    visible: Boolean,
    side: String = "right",
    snapshot: Bitmap? = null,
    bottomBarOffsetDp: Int = 84,
    tabs: List<TabEntity>,
    tabGroups: List<TabGroupEntity> = emptyList(),
    tabSheetEntries: List<TabSheetEntry>,
    activeTabId: Long,
    initialOrganizeMode: Boolean = false,
    confirmBeforeExitingGroup: Boolean = true,
    mediaButtonBoundsInWindow: Rect = Rect.Zero,
    homeModeTargetCenter: Offset = Offset.Zero,
    isIncognitoMode: Boolean = false,
    onHomeModeDragStateChanged: ((dragging: Boolean, pointer: Offset?) -> Unit)? = null,
    onHomeModeDrop: ((tab: TabEntity, pointer: Offset) -> Unit)? = null,
    onDropDockDragStart: ((tab: TabEntity, pointerInWindow: Offset) -> Unit)? = null,
    onDropDockDragMove: ((pointerInWindow: Offset, deltaX: Float) -> Unit)? = null,
    onDropDockDragEnd: ((tab: TabEntity, pointerInWindow: Offset) -> DropDockZone)? = null,
    onDropDockDragCancel: (() -> Unit)? = null,
    extraBubble: TabsPanelExtraBubble? = null,
    onSelectTab: (Long) -> Unit,
    onCloseTab: (Long) -> Unit,
    onNewTab: () -> Unit,
    onToggleGroupExpanded: (Long) -> Unit,
    onRenameGroup: (Long, String) -> Unit,
    onUngroup: (Long) -> Unit,
    onCloseGroup: (Long) -> Unit,
    onReorderTab: (tabId: Long, targetIndex: Int) -> Unit = { _, _ -> },
    onCreateGroupWithTabs: (title: String, tabIds: List<Long>) -> Unit = { _, _ -> },
    onAddTabToGroup: ((tabId: Long, groupId: Long) -> Unit)? = null,
    onSaveOrganizedWorkspace: (TabWorkspaceState) -> Unit = {},
    onConsumedInitialOrganizeMode: () -> Unit = {},
    canPlayInMediaPlayer: Boolean = false,
    onPlayInMediaPlayer: ((Long) -> Unit)? = null,
    onCloseAnimationFinished: () -> Unit = {},
    onDismiss: () -> Unit,
) {
    val reducedMotion = LocalReducedMotion.current
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val isLeftSide = side == "left"

    val progress = remember { Animatable(0f) }
    var shouldRender by remember { mutableStateOf(visible) }

    LaunchedEffect(visible, reducedMotion) {
        if (visible) {
            shouldRender = true
            if (reducedMotion) {
                progress.animateTo(1f, tween(durationMillis = 150))
            } else {
                progress.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(
                        dampingRatio = 0.80f,
                        stiffness = 340f, // ~380ms light spring
                    ),
                )
            }
        } else if (shouldRender) {
            progress.animateTo(
                targetValue = 0f,
                animationSpec = tween(
                    durationMillis = if (reducedMotion) 120 else 260,
                    easing = FastOutSlowInEasing,
                ),
            )
            shouldRender = false
            onCloseAnimationFinished()
        }
    }

    if (!shouldRender) return

    var renameTarget by remember { mutableStateOf<TabGroupEntity?>(null) }
    var renameDraft by remember { mutableStateOf("") }
    var isOrganizingGroups by remember { mutableStateOf(false) }
    var organizerDraft by remember { mutableStateOf<GroupOrganizerDraft?>(null) }
    var openedDirectlyToOrganizer by remember { mutableStateOf(false) }
    var showCreateGroupDialog by remember { mutableStateOf(false) }
    var pendingGroupTabIds by remember { mutableStateOf<List<Long>>(emptyList()) }
    var newGroupTitleDraft by remember { mutableStateOf("") }
    var showExitConfirmDialog by remember { mutableStateOf(false) }

    // Selection mode from tapping "จัดกลุ่ม" bubble
    var isSelectionMode by remember { mutableStateOf(false) }
    var selectedTabIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    val groupBoundsMap = remember { mutableStateMapOf<Long, Rect>() }
    var hoveredMergeTabId by remember { mutableStateOf<Long?>(null) }
    var hoveredGroupSectionId by remember { mutableStateOf<Long?>(null) }

    LaunchedEffect(visible, initialOrganizeMode) {
        if (visible && initialOrganizeMode) {
            organizerDraft = TabGroupManager.startOrganizerDraft(TabWorkspaceState(tabs, tabGroups))
            isOrganizingGroups = true
            openedDirectlyToOrganizer = true
            onConsumedInitialOrganizeMode()
        }
        if (!visible) {
            isSelectionMode = false
            selectedTabIds = emptySet()
            hoveredMergeTabId = null
            hoveredGroupSectionId = null
            showExitConfirmDialog = false
            showCreateGroupDialog = false
            pendingGroupTabIds = emptyList()
            isOrganizingGroups = false
            organizerDraft = null
        }
    }

    fun exitGroupOrganizer() {
        showExitConfirmDialog = false
        showCreateGroupDialog = false
        organizerDraft = null
        isOrganizingGroups = false
        if (openedDirectlyToOrganizer) {
            openedDirectlyToOrganizer = false
            onDismiss()
        }
    }

    fun requestExitGroupOrganizer() {
        when (TabGroupManager.resolveExitRequest(confirmBeforeExitingGroup)) {
            GroupManagementExitAction.SHOW_CONFIRMATION -> showExitConfirmDialog = true
            GroupManagementExitAction.EXIT_IMMEDIATELY -> exitGroupOrganizer()
        }
    }

    BackHandler(enabled = visible) {
        when {
            isSelectionMode -> {
                isSelectionMode = false
                selectedTabIds = emptySet()
            }
            isOrganizingGroups -> requestExitGroupOrganizer()
            else -> onDismiss()
        }
    }

    val defaultSuggestedGroupName = stringResource(R.string.tab_group_default_name, tabGroups.size + 1)

    if (renameTarget != null) {
        val group = renameTarget!!
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text(stringResource(R.string.tab_group_rename)) },
            text = {
                OutlinedTextField(
                    value = renameDraft,
                    onValueChange = { renameDraft = it },
                    label = { Text(stringResource(R.string.tab_group_rename_hint)) },
                    singleLine = true,
                    shape = RoundedCornerShape(TsRadius.chip),
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (isOrganizingGroups) {
                            organizerDraft = organizerDraft?.renameGroup(group.id, renameDraft)
                        } else {
                            onRenameGroup(group.id, renameDraft)
                        }
                        renameTarget = null
                    },
                ) {
                    Text(stringResource(R.string.action_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    if (showCreateGroupDialog) {
        AlertDialog(
            onDismissRequest = {
                showCreateGroupDialog = false
                pendingGroupTabIds = emptyList()
            },
            title = { Text(stringResource(R.string.group_management_create_dialog_title)) },
            text = {
                OutlinedTextField(
                    value = newGroupTitleDraft,
                    onValueChange = { newGroupTitleDraft = it },
                    label = { Text(stringResource(R.string.group_management_create_hint)) },
                    singleLine = true,
                    shape = RoundedCornerShape(TsRadius.chip),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("group_create_name_input"),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val title = newGroupTitleDraft.trim()
                        if (pendingGroupTabIds.isNotEmpty()) {
                            onCreateGroupWithTabs(title, pendingGroupTabIds)
                            pendingGroupTabIds = emptyList()
                            isSelectionMode = false
                            selectedTabIds = emptySet()
                        } else {
                            organizerDraft = organizerDraft?.createGroup(title)
                        }
                        newGroupTitleDraft = ""
                        showCreateGroupDialog = false
                    },
                    enabled = newGroupTitleDraft.isNotBlank(),
                    modifier = Modifier.testTag("group_create_confirm_button"),
                ) {
                    Text(stringResource(R.string.action_confirm))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showCreateGroupDialog = false
                        pendingGroupTabIds = emptyList()
                    },
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    if (showExitConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showExitConfirmDialog = false },
            title = { Text(stringResource(R.string.group_exit_confirm_title)) },
            text = { Text(stringResource(R.string.group_exit_confirm_message)) },
            confirmButton = {
                TextButton(
                    onClick = { exitGroupOrganizer() },
                    modifier = Modifier.testTag("group_exit_confirm_button"),
                ) {
                    Text(
                        text = stringResource(R.string.group_exit_confirm_leave),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showExitConfirmDialog = false },
                    modifier = Modifier.testTag("group_exit_stay_button"),
                ) {
                    Text(stringResource(R.string.group_exit_confirm_stay))
                }
            },
        )
    }

    // Drag state shared across panel cards, bubbles, and bottom navbar Media button
    val listState = rememberLazyListState()
    val cardBoundsMap = remember { mutableStateMapOf<Long, Rect>() }
    var listBoundsInWindow by remember { mutableStateOf(Rect.Zero) }
    var overlayOriginInWindow by remember { mutableStateOf(Offset.Zero) }
    var groupBubbleBoundsInWindow by remember { mutableStateOf(Rect.Zero) }
    var draggedTab by remember { mutableStateOf<TabEntity?>(null) }
    var draggingToDropDock by remember { mutableStateOf(false) }
    var dragPointerInWindow by remember { mutableStateOf<Offset?>(null) }
    var dropInsertTargetIndex by remember { mutableStateOf<Int?>(null) }

    val currentTabs by rememberUpdatedState(tabs)
    val currentMediaBounds by rememberUpdatedState(mediaButtonBoundsInWindow)
    val currentCanPlayMedia by rememberUpdatedState(canPlayInMediaPlayer)
    val currentOnPlayInMedia by rememberUpdatedState(onPlayInMediaPlayer)
    val currentOnReorderTab by rememberUpdatedState(onReorderTab)
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    val currentSuggestedName by rememberUpdatedState(defaultSuggestedGroupName)
    val currentHomeModeCenter by rememberUpdatedState(homeModeTargetCenter)
    val currentOnHomeModeDragStateChanged by rememberUpdatedState(onHomeModeDragStateChanged)
    val currentOnHomeModeDrop by rememberUpdatedState(onHomeModeDrop)
    val currentOnDropDockStart by rememberUpdatedState(onDropDockDragStart)
    val currentOnDropDockMove by rememberUpdatedState(onDropDockDragMove)
    val currentOnDropDockEnd by rememberUpdatedState(onDropDockDragEnd)
    val currentOnDropDockCancel by rememberUpdatedState(onDropDockDragCancel)
    val homeMagnetPx = with(density) { HOME_MODE_DROP_MAGNET_RADIUS_DP.dp.toPx() }

    val isOverGroupBubble = draggedTab != null &&
        dragPointerInWindow != null &&
        groupBubbleBoundsInWindow != Rect.Zero &&
        groupBubbleBoundsInWindow.inflate(with(density) { 12.dp.toPx() }).contains(dragPointerInWindow!!)

    val magnetPx = with(density) { MEDIA_DROP_MAGNET_RADIUS_DP.dp.toPx() }
    val isOverMediaButton = draggedTab != null &&
        dragPointerInWindow != null &&
        currentCanPlayMedia &&
        currentOnPlayInMedia != null &&
        MediaTabManager.isMovableWebUrl(draggedTab!!.url) &&
        isWithinMediaDropZone(dragPointerInWindow!!, currentMediaBounds, magnetPx)

    val isOverHomeModeRing = draggedTab != null &&
        dragPointerInWindow != null &&
        currentOnHomeModeDrop != null &&
        isWithinHomeModeDropZone(dragPointerInWindow!!, currentHomeModeCenter, homeMagnetPx)

    // Auto-scroll LazyColumn when dragging near top or bottom edges
    LaunchedEffect(draggedTab?.id) {
        while (draggedTab != null) {
            val ptr = dragPointerInWindow
            val bounds = listBoundsInWindow
            if (ptr != null && bounds.height > 0f && !isOverGroupBubble && !isOverMediaButton) {
                val edgePx = with(density) { 56.dp.toPx() }
                val delta = when {
                    ptr.y < bounds.top + edgePx -> -16f
                    ptr.y > bounds.bottom - edgePx -> 16f
                    else -> 0f
                }
                if (delta != 0f) {
                    listState.scrollBy(delta)
                }
            }
            delay(16L)
        }
    }

    fun resolveReorderTargetIndex(pointerY: Float, sourceTabId: Long): Int? {
        val all = currentTabs.sortedBy { it.position }
        val entries = all.mapNotNull { tab ->
            cardBoundsMap[tab.id]?.let { rect -> tab to rect }
        }.sortedBy { it.second.top }
        if (entries.isEmpty()) return null
        val hit = entries.firstOrNull { (_, r) -> pointerY < r.center.y }
        return if (hit != null) {
            all.indexOfFirst { it.id == hit.first.id }.takeIf { it >= 0 }
        } else {
            // A drop below the last card is an explicit ungroup/reorder-to-end target.
            all.size
        }.takeUnless { targetIdx ->
            val srcIdx = all.indexOfFirst { it.id == sourceTabId }
            srcIdx == targetIdx
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(35f) // Above WebContent, BELOW floating navbar (z:40+) so navbar stays usable
            .onGloballyPositioned { coords ->
                overlayOriginInWindow = coords.boundsInWindow().topLeft
            }
            .testTag("tabs_side_panel_overlay"),
    ) {
        val panelWidth = (maxWidth * 0.62f).coerceIn(220.dp, 380.dp)
        val panelWidthPx = with(density) { panelWidth.toPx() }
        val clampedProgress = progress.value.coerceIn(0f, 1.15f)
        val visualAlpha = progress.value.coerceIn(0f, 1f)

        // Blurred or dimmed backdrop
        SnapshotBlurScrim(
            snapshot = snapshot,
            alphaProgress = visualAlpha,
            onTapOutside = {
                if (isOrganizingGroups) {
                    requestExitGroupOrganizer()
                } else {
                    onDismiss()
                }
            },
            modifier = Modifier.testTag("tabs_side_panel_scrim"),
        )

        // Content container strictly between status bar and bottom navbar
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(top = 8.dp, bottom = (bottomBarOffsetDp + 8).dp),
        ) {
            val bubbleColumnAlignment = if (isLeftSide) Alignment.CenterEnd else Alignment.CenterStart
            val panelAlignment = if (isLeftSide) Alignment.CenterStart else Alignment.CenterEnd

            // Opposite side: vertical round bubbles (76dp)
            if (!isOrganizingGroups) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .align(bubbleColumnAlignment)
                        .padding(horizontal = 16.dp),
                ) {
                    val bubble1Scale = if (reducedMotion) 1f else {
                        ((clampedProgress - 0.12f) / 0.88f).coerceIn(0f, 1.08f)
                    }
                    val bubble2Scale = if (reducedMotion) 1f else {
                        ((clampedProgress - 0.24f) / 0.76f).coerceIn(0f, 1.08f)
                    }
                    val bubble3Scale = if (reducedMotion) 1f else {
                        ((clampedProgress - 0.34f) / 0.66f).coerceIn(0f, 1.08f)
                    }

                    // Bubble 1: จัดกลุ่ม / ✓ รวม (n)
                    val groupLabel = if (isSelectionMode) {
                        stringResource(R.string.tabs_panel_bubble_merge_count, selectedTabIds.size)
                    } else {
                        stringResource(R.string.tabs_panel_bubble_group)
                    }
                    val groupHighlight = isOverGroupBubble || isSelectionMode
                    val groupScaleAnim by animateFloatAsState(
                        targetValue = if (isOverGroupBubble && !reducedMotion) 1.12f else 1f,
                        animationSpec = spring(stiffness = Spring.StiffnessMedium),
                        label = "group_bubble_scale",
                    )
                    Surface(
                        shape = CircleShape,
                        color = if (groupHighlight) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        contentColor = if (groupHighlight) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        shadowElevation = if (groupHighlight) 10.dp else 6.dp,
                        border = BorderStroke(
                            width = if (isOverGroupBubble) 2.5.dp else 1.dp,
                            color = if (groupHighlight) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                            },
                        ),
                        modifier = Modifier
                            .size(76.dp)
                            .graphicsLayer {
                                scaleX = bubble1Scale * groupScaleAnim
                                scaleY = bubble1Scale * groupScaleAnim
                                alpha = visualAlpha
                            }
                            .onGloballyPositioned { coords ->
                                groupBubbleBoundsInWindow = coords.boundsInWindow()
                            }
                            .clip(CircleShape)
                            .clickable {
                                if (isSelectionMode) {
                                    if (selectedTabIds.isNotEmpty()) {
                                        pendingGroupTabIds = selectedTabIds.toList()
                                        newGroupTitleDraft = defaultSuggestedGroupName
                                        showCreateGroupDialog = true
                                    } else {
                                        isSelectionMode = false
                                    }
                                } else {
                                    isSelectionMode = true
                                    selectedTabIds = emptySet()
                                }
                            }
                            .testTag("tabs_panel_bubble_group"),
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(6.dp),
                        ) {
                            Icon(
                                imageVector = if (isSelectionMode) Icons.Rounded.Check else Icons.Rounded.Workspaces,
                                contentDescription = null,
                                modifier = Modifier.size(24.dp),
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = groupLabel,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                lineHeight = 13.sp,
                            )
                        }
                    }

                    // Bubble 2: แท็บใหม่ / ✕ ยกเลิก
                    Surface(
                        shape = CircleShape,
                        color = if (isSelectionMode) {
                            MaterialTheme.colorScheme.errorContainer
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                        contentColor = if (isSelectionMode) {
                            MaterialTheme.colorScheme.onErrorContainer
                        } else {
                            MaterialTheme.colorScheme.onPrimary
                        },
                        shadowElevation = 6.dp,
                        modifier = Modifier
                            .size(76.dp)
                            .graphicsLayer {
                                scaleX = bubble2Scale
                                scaleY = bubble2Scale
                                alpha = visualAlpha
                            }
                            .clip(CircleShape)
                            .clickable {
                                if (isSelectionMode) {
                                    isSelectionMode = false
                                    selectedTabIds = emptySet()
                                } else {
                                    onNewTab()
                                    onDismiss()
                                }
                            }
                            .testTag("tabs_panel_bubble_new_tab"),
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(6.dp),
                        ) {
                            Icon(
                                imageVector = if (isSelectionMode) Icons.Rounded.Close else Icons.Rounded.Add,
                                contentDescription = null,
                                modifier = Modifier.size(24.dp),
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = stringResource(
                                    if (isSelectionMode) {
                                        R.string.tabs_panel_bubble_cancel
                                    } else {
                                        R.string.tabs_panel_bubble_new_tab
                                    },
                                ),
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                lineHeight = 13.sp,
                            )
                        }
                    }

                    // Optional 3rd bubble (used by Incognito Part 2)
                    if (!isSelectionMode && extraBubble != null) {
                        Surface(
                            shape = CircleShape,
                            color = extraBubble.containerColor,
                            contentColor = extraBubble.contentColor,
                            shadowElevation = 6.dp,
                            modifier = Modifier
                                .size(76.dp)
                                .graphicsLayer {
                                    scaleX = bubble3Scale
                                    scaleY = bubble3Scale
                                    alpha = visualAlpha
                                }
                                .clip(CircleShape)
                                .clickable(onClick = extraBubble.onClick)
                                .testTag(extraBubble.testTag),
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                                modifier = Modifier.padding(6.dp),
                            ) {
                                extraBubble.icon()
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = extraBubble.label,
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                    fontWeight = FontWeight.SemiBold,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    lineHeight = 13.sp,
                                )
                            }
                        }
                    }
                }
            }

            // Side Panel (~62% wide, 24dp corners)
            val panelTx = if (reducedMotion) {
                0f
            } else {
                val sign = if (isLeftSide) -1f else 1f
                sign * panelWidthPx * (1f - clampedProgress)
            }
            val actualPanelWidth = if (isOrganizingGroups) {
                (this@BoxWithConstraints.maxWidth - 24.dp).coerceAtMost(560.dp)
            } else {
                panelWidth
            }

            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 3.dp,
                shadowElevation = 14.dp,
                modifier = Modifier
                    .align(panelAlignment)
                    .padding(horizontal = 8.dp)
                    .width(actualPanelWidth)
                    .fillMaxHeight()
                    .graphicsLayer {
                        translationX = panelTx
                        alpha = if (reducedMotion) visualAlpha else 1f
                    }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) {}
                    .testTag("tabs_side_panel"),
            ) {
                if (isOrganizingGroups && organizerDraft != null) {
                    val draft = organizerDraft!!
                    val suggestedGroupName = stringResource(
                        R.string.tab_group_default_name,
                        draft.groups.size + 1,
                    )
                    SidePanelGroupOrganizerContent(
                        draft = draft,
                        activeTabId = activeTabId,
                        onCreateGroupClick = {
                            pendingGroupTabIds = emptyList()
                            newGroupTitleDraft = suggestedGroupName
                            showCreateGroupDialog = true
                        },
                        onRenameGroupClick = { group ->
                            renameDraft = group.title
                            renameTarget = group
                        },
                        onUngroupClick = { groupId ->
                            organizerDraft = organizerDraft?.ungroup(groupId)
                        },
                        onAssignTabToGroup = { tabId, groupId ->
                            organizerDraft = organizerDraft?.assignTabToGroup(tabId, groupId)
                        },
                        onSave = {
                            onSaveOrganizedWorkspace(draft.buildCommitState())
                            exitGroupOrganizer()
                        },
                        canPlayInMediaPlayer = canPlayInMediaPlayer,
                        onPlayInMediaPlayer = onPlayInMediaPlayer,
                        onCloseX = { requestExitGroupOrganizer() },
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.tabs_title, tabs.size),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(
                                onClick = {
                                    organizerDraft = TabGroupManager.startOrganizerDraft(
                                        TabWorkspaceState(tabs, tabGroups),
                                    )
                                    openedDirectlyToOrganizer = false
                                    isOrganizingGroups = true
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("tabs_open_group_management_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Workspaces,
                                    contentDescription = stringResource(R.string.group_management_open),
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("tabs_side_panel_close_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = stringResource(R.string.tabs_panel_close_cd),
                                )
                            }
                        }

                        if (isSelectionMode) {
                            Text(
                                text = stringResource(R.string.tabs_panel_selection_hint),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(bottom = 8.dp),
                            )
                        } else {
                            Spacer(modifier = Modifier.height(6.dp))
                        }

                        LazyColumn(
                            state = listState,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(bottom = 12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .onGloballyPositioned { coords ->
                                    listBoundsInWindow = coords.boundsInWindow()
                                }
                                .testTag("tabs_side_panel_list"),
                        ) {
                            itemsIndexed(
                                items = tabSheetEntries,
                                key = { _, entry -> entry.stableKey },
                            ) { idx, entry ->
                                val staggerOffset = if (reducedMotion) 0f else {
                                    val delayFrac = (idx.coerceAtMost(8) * 0.05f)
                                    val cardP = ((clampedProgress - delayFrac) / (1f - delayFrac).coerceAtLeast(0.2f)).coerceIn(0f, 1f)
                                    (if (isLeftSide) -28f else 28f) * (1f - cardP)
                                }
                                val cardAlpha = if (reducedMotion) 1f else {
                                    val delayFrac = (idx.coerceAtMost(8) * 0.05f)
                                    ((clampedProgress - delayFrac) / (1f - delayFrac).coerceAtLeast(0.2f)).coerceIn(0f, 1f)
                                }

                                Box(
                                    modifier = Modifier.graphicsLayer {
                                        translationX = staggerOffset
                                        alpha = cardAlpha
                                    },
                                ) {
                                    when (entry) {
                                        is TabSheetEntry.StandaloneTab -> {
                                            SidePanelTabCard(
                                                tab = entry.tab,
                                                isActive = entry.tab.id == activeTabId,
                                                isSelected = entry.tab.id in selectedTabIds,
                                                isSelectionMode = isSelectionMode,
                                                isBeingDragged = draggedTab?.id == entry.tab.id,
                                                isGroupDropTarget = hoveredMergeTabId == entry.tab.id &&
                                                    draggedTab != null &&
                                                    draggedTab?.id != entry.tab.id &&
                                                    draggedTab?.isIncognito == entry.tab.isIncognito,
                                                showInsertAbove = hoveredMergeTabId == null &&
                                                    dropInsertTargetIndex != null &&
                                                    currentTabs.indexOfFirst { it.id == entry.tab.id } == dropInsertTargetIndex,
                                                canPlayInMediaPlayer = canPlayInMediaPlayer &&
                                                    onPlayInMediaPlayer != null,
                                                onTap = {
                                                    if (isSelectionMode) {
                                                        selectedTabIds = if (entry.tab.id in selectedTabIds) {
                                                            selectedTabIds - entry.tab.id
                                                        } else {
                                                            selectedTabIds + entry.tab.id
                                                        }
                                                    } else {
                                                        onSelectTab(entry.tab.id)
                                                        onDismiss()
                                                    }
                                                },
                                                onClose = { onCloseTab(entry.tab.id) },
                                                onPlayInMediaPlayer = onPlayInMediaPlayer,
                                                onBoundsChanged = { rect ->
                                                    cardBoundsMap[entry.tab.id] = rect
                                                },
                                                onDragStart = { latestTab, startWindow ->
                                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    draggedTab = latestTab
                                                    draggingToDropDock = false
                                                    dragPointerInWindow = startWindow
                                                    dropInsertTargetIndex = resolveReorderTargetIndex(startWindow.y, latestTab.id)
                                                    if (currentOnDropDockStart == null) {
                                                        currentOnHomeModeDragStateChanged?.invoke(true, startWindow)
                                                    }
                                                },
                                                onDragMove = { dragAmount ->
                                                    val next = (dragPointerInWindow ?: Offset.Zero) + dragAmount
                                                    dragPointerInWindow = next
                                                    val active = draggedTab
                                                    val overGroup = groupBubbleBoundsInWindow != Rect.Zero &&
                                                        groupBubbleBoundsInWindow.inflate(with(density) { 12.dp.toPx() }).contains(next)
                                                    val insideList = listBoundsInWindow.contains(next)
                                                    val mergeTabHit = if (active != null && insideList) {
                                                        cardBoundsMap.entries.firstOrNull { (id, rect) ->
                                                            if (id == active.id) return@firstOrNull false
                                                            val targetTab = currentTabs.firstOrNull { it.id == id }
                                                                ?: return@firstOrNull false
                                                            if (targetTab.isIncognito != active.isIncognito) return@firstOrNull false
                                                            val edge = (rect.height * 0.25f).coerceAtLeast(10f)
                                                            next.x >= rect.left && next.x <= rect.right &&
                                                                next.y >= rect.top + edge && next.y <= rect.bottom - edge
                                                        }?.key
                                                    } else {
                                                        null
                                                    }
                                                    val groupSectionHit = if (active != null && insideList && mergeTabHit == null) {
                                                        groupBoundsMap.entries.firstOrNull { (_, rect) ->
                                                            rect.contains(next)
                                                        }?.key
                                                    } else {
                                                        null
                                                    }
                                                    hoveredMergeTabId = mergeTabHit
                                                    hoveredGroupSectionId = groupSectionHit
                                                    dropInsertTargetIndex = if (active != null && insideList && mergeTabHit == null && groupSectionHit == null) {
                                                        resolveReorderTargetIndex(next.y, active.id)
                                                    } else {
                                                        null
                                                    }
                                                    val dockStart = currentOnDropDockStart
                                                    if (dockStart != null && active != null) {
                                                        if (!insideList && !overGroup) {
                                                            if (!draggingToDropDock) {
                                                                draggingToDropDock = true
                                                                dockStart(active, next)
                                                            } else {
                                                                currentOnDropDockMove?.invoke(next, dragAmount.x)
                                                            }
                                                        } else if (draggingToDropDock) {
                                                            draggingToDropDock = false
                                                            currentOnDropDockCancel?.invoke()
                                                        }
                                                    } else {
                                                        currentOnHomeModeDragStateChanged?.invoke(true, next)
                                                    }
                                                },
                                                onDragEnd = {
                                                    val latestTab = draggedTab
                                                    val ptr = dragPointerInWindow
                                                    val targetIdx = dropInsertTargetIndex
                                                    val mergeTargetId = hoveredMergeTabId
                                                    val groupTargetId = hoveredGroupSectionId
                                                    val wasDockDrag = draggingToDropDock
                                                    draggedTab = null
                                                    draggingToDropDock = false
                                                    dragPointerInWindow = null
                                                    dropInsertTargetIndex = null
                                                    hoveredMergeTabId = null
                                                    hoveredGroupSectionId = null
                                                    currentOnHomeModeDragStateChanged?.invoke(false, null)
                                                    if (latestTab != null && ptr != null) {
                                                        when {
                                                            groupTargetId != null -> {
                                                                if (wasDockDrag) currentOnDropDockCancel?.invoke()
                                                                onAddTabToGroup?.invoke(latestTab.id, groupTargetId)
                                                            }
                                                            mergeTargetId != null -> {
                                                                if (wasDockDrag) currentOnDropDockCancel?.invoke()
                                                                val targetTab = currentTabs.firstOrNull { it.id == mergeTargetId }
                                                                if (targetTab != null && targetTab.isIncognito == latestTab.isIncognito) {
                                                                    val targetGroupId = targetTab.groupId
                                                                    if (targetGroupId != null && onAddTabToGroup != null) {
                                                                        onAddTabToGroup(latestTab.id, targetGroupId)
                                                                    } else {
                                                                        onCreateGroupWithTabs(
                                                                            currentSuggestedName,
                                                                            listOf(targetTab.id, latestTab.id),
                                                                        )
                                                                    }
                                                                }
                                                            }
                                                            groupBubbleBoundsInWindow != Rect.Zero &&
                                                                groupBubbleBoundsInWindow.inflate(with(density) { 12.dp.toPx() }).contains(ptr) -> {
                                                                if (wasDockDrag) currentOnDropDockCancel?.invoke()
                                                                pendingGroupTabIds = listOf(latestTab.id)
                                                                newGroupTitleDraft = currentSuggestedName
                                                                showCreateGroupDialog = true
                                                            }
                                                            wasDockDrag && currentOnDropDockEnd != null -> {
                                                                val zone = currentOnDropDockEnd!!.invoke(latestTab, ptr)
                                                                if (zone == DropDockZone.MODE_PAD || zone == DropDockZone.MEDIA_PAD) {
                                                                    currentOnDismiss()
                                                                }
                                                            }
                                                            currentOnDropDockStart == null &&
                                                                currentOnHomeModeDrop != null &&
                                                                isWithinHomeModeDropZone(ptr, currentHomeModeCenter, homeMagnetPx) -> {
                                                                currentOnDismiss()
                                                                currentOnHomeModeDrop?.invoke(latestTab, ptr)
                                                            }
                                                            currentOnDropDockStart == null &&
                                                                currentCanPlayMedia &&
                                                                currentOnPlayInMedia != null &&
                                                                MediaTabManager.isMovableWebUrl(latestTab.url) &&
                                                                isWithinMediaDropZone(ptr, currentMediaBounds, magnetPx) -> {
                                                                currentOnDismiss()
                                                                currentOnPlayInMedia?.invoke(latestTab.id)
                                                            }
                                                            targetIdx != null -> {
                                                                if (wasDockDrag) currentOnDropDockCancel?.invoke()
                                                                currentOnReorderTab(latestTab.id, targetIdx)
                                                            }
                                                            wasDockDrag -> currentOnDropDockCancel?.invoke()
                                                        }
                                                    } else if (wasDockDrag) {
                                                        currentOnDropDockCancel?.invoke()
                                                    }
                                                },
                                                onDragCancel = {
                                                    val wasDockDrag = draggingToDropDock
                                                    draggedTab = null
                                                    draggingToDropDock = false
                                                    dragPointerInWindow = null
                                                    dropInsertTargetIndex = null
                                                    hoveredMergeTabId = null
                                                    hoveredGroupSectionId = null
                                                    currentOnHomeModeDragStateChanged?.invoke(false, null)
                                                    if (wasDockDrag) currentOnDropDockCancel?.invoke()
                                                },
                                            )
                                        }

                                        is TabSheetEntry.GroupSection -> {
                                            val isGroupDropHighlighted = hoveredGroupSectionId == entry.group.id
                                            Surface(
                                                shape = RoundedCornerShape(18.dp),
                                                color = when {
                                                    isGroupDropHighlighted -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                                                    entry.containsActiveTab -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
                                                    else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                                                },
                                                border = BorderStroke(
                                                    width = if (isGroupDropHighlighted || entry.containsActiveTab) 2.dp else 1.dp,
                                                    color = when {
                                                        isGroupDropHighlighted -> MaterialTheme.colorScheme.primary
                                                        entry.containsActiveTab -> MaterialTheme.colorScheme.secondary
                                                        else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
                                                    },
                                                ),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .onGloballyPositioned { coords ->
                                                        groupBoundsMap[entry.group.id] = coords.boundsInWindow()
                                                    }
                                                    .testTag("tabs_sheet_group_${entry.group.id}"),
                                            ) {
                                                Column(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(8.dp),
                                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                                ) {
                                                    Row(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .minimumInteractiveComponentSize()
                                                            .clickable { onToggleGroupExpanded(entry.group.id) },
                                                        verticalAlignment = Alignment.CenterVertically,
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.FolderCopy,
                                                            contentDescription = null,
                                                            tint = MaterialTheme.colorScheme.secondary,
                                                            modifier = Modifier.size(18.dp),
                                                        )
                                                        Spacer(modifier = Modifier.width(6.dp))
                                                        Text(
                                                            text = stringResource(
                                                                R.string.tab_group_chip_label,
                                                                entry.group.title,
                                                                entry.tabs.size,
                                                            ),
                                                            style = MaterialTheme.typography.titleSmall,
                                                            fontWeight = FontWeight.SemiBold,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                            modifier = Modifier.weight(1f),
                                                        )
                                                        var groupMenuOpen by remember(entry.group.id) { mutableStateOf(false) }
                                                        Box {
                                                            IconButton(
                                                                onClick = { groupMenuOpen = true },
                                                                modifier = Modifier.minimumInteractiveComponentSize(),
                                                            ) {
                                                                Icon(
                                                                    imageVector = Icons.Rounded.DriveFileRenameOutline,
                                                                    contentDescription = stringResource(R.string.tab_group_options),
                                                                    modifier = Modifier.size(18.dp),
                                                                )
                                                            }
                                                            DropdownMenu(
                                                                expanded = groupMenuOpen,
                                                                onDismissRequest = { groupMenuOpen = false },
                                                            ) {
                                                                DropdownMenuItem(
                                                                    text = { Text(stringResource(R.string.tab_group_rename)) },
                                                                    leadingIcon = { Icon(Icons.Rounded.DriveFileRenameOutline, null) },
                                                                    onClick = {
                                                                        groupMenuOpen = false
                                                                        renameDraft = entry.group.title
                                                                        renameTarget = entry.group
                                                                    },
                                                                )
                                                                DropdownMenuItem(
                                                                    text = { Text(stringResource(R.string.tab_group_ungroup)) },
                                                                    leadingIcon = { Icon(Icons.Rounded.LinkOff, null) },
                                                                    onClick = {
                                                                        groupMenuOpen = false
                                                                        onUngroup(entry.group.id)
                                                                    },
                                                                )
                                                                DropdownMenuItem(
                                                                    text = {
                                                                        Text(
                                                                            stringResource(R.string.tab_group_close),
                                                                            color = MaterialTheme.colorScheme.error,
                                                                        )
                                                                    },
                                                                    leadingIcon = {
                                                                        Icon(Icons.Rounded.Close, null, tint = MaterialTheme.colorScheme.error)
                                                                    },
                                                                    onClick = {
                                                                        groupMenuOpen = false
                                                                        onCloseGroup(entry.group.id)
                                                                    },
                                                                )
                                                            }
                                                        }
                                                        Icon(
                                                            imageVector = if (entry.group.isExpanded) {
                                                                Icons.Rounded.ExpandLess
                                                            } else {
                                                                Icons.Rounded.ExpandMore
                                                            },
                                                            contentDescription = null,
                                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        )
                                                    }

                                                    AnimatedVisibility(visible = entry.group.isExpanded) {
                                                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                            entry.tabs.forEach { member ->
                                                                SidePanelTabCard(
                                                                    tab = member,
                                                                    isActive = member.id == activeTabId,
                                                                    isSelected = member.id in selectedTabIds,
                                                                    isSelectionMode = isSelectionMode,
                                                                    isBeingDragged = draggedTab?.id == member.id,
                                                                    showInsertAbove = false,
                                                                    canPlayInMediaPlayer = canPlayInMediaPlayer &&
                                                                        onPlayInMediaPlayer != null,
                                                                    onTap = {
                                                                        if (isSelectionMode) {
                                                                            selectedTabIds = if (member.id in selectedTabIds) {
                                                                                selectedTabIds - member.id
                                                                            } else {
                                                                                selectedTabIds + member.id
                                                                            }
                                                                        } else {
                                                                            onSelectTab(member.id)
                                                                            onDismiss()
                                                                        }
                                                                    },
                                                                    onClose = { onCloseTab(member.id) },
                                                                    onPlayInMediaPlayer = onPlayInMediaPlayer,
                                                                    onBoundsChanged = { rect ->
                                                                        cardBoundsMap[member.id] = rect
                                                                    },
                                                                    onDragStart = { latestTab, startWindow ->
                                                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                                        draggedTab = latestTab
                                                                        draggingToDropDock = false
                                                                        dragPointerInWindow = startWindow
                                                                        dropInsertTargetIndex = resolveReorderTargetIndex(startWindow.y, latestTab.id)
                                                                        if (currentOnDropDockStart == null) {
                                                                            currentOnHomeModeDragStateChanged?.invoke(true, startWindow)
                                                                        }
                                                                    },
                                                                    onDragMove = { dragAmount ->
                                                                        val next = (dragPointerInWindow ?: Offset.Zero) + dragAmount
                                                                        dragPointerInWindow = next
                                                                        val active = draggedTab
                                                                        val overGroup = groupBubbleBoundsInWindow != Rect.Zero &&
                                                                            groupBubbleBoundsInWindow.inflate(with(density) { 12.dp.toPx() }).contains(next)
                                                                        val insideList = listBoundsInWindow.contains(next)
                                                                        dropInsertTargetIndex = if (active != null && insideList) {
                                                                            resolveReorderTargetIndex(next.y, active.id)
                                                                        } else {
                                                                            null
                                                                        }
                                                                        val dockStart = currentOnDropDockStart
                                                                        if (dockStart != null && active != null) {
                                                                            if (!insideList && !overGroup) {
                                                                                if (!draggingToDropDock) {
                                                                                    draggingToDropDock = true
                                                                                    dockStart(active, next)
                                                                                } else {
                                                                                    currentOnDropDockMove?.invoke(next, dragAmount.x)
                                                                                }
                                                                            } else if (draggingToDropDock) {
                                                                                draggingToDropDock = false
                                                                                currentOnDropDockCancel?.invoke()
                                                                            }
                                                                        } else {
                                                                            currentOnHomeModeDragStateChanged?.invoke(true, next)
                                                                        }
                                                                    },
                                                                    onDragEnd = {
                                                                        val latestTab = draggedTab
                                                                        val ptr = dragPointerInWindow
                                                                        val targetIdx = dropInsertTargetIndex
                                                                        val wasDockDrag = draggingToDropDock
                                                                        draggedTab = null
                                                                        draggingToDropDock = false
                                                                        dragPointerInWindow = null
                                                                        dropInsertTargetIndex = null
                                                                        currentOnHomeModeDragStateChanged?.invoke(false, null)
                                                                        if (latestTab != null && ptr != null) {
                                                                            when {
                                                                                groupBubbleBoundsInWindow != Rect.Zero &&
                                                                                    groupBubbleBoundsInWindow.inflate(with(density) { 12.dp.toPx() }).contains(ptr) -> {
                                                                                    if (wasDockDrag) currentOnDropDockCancel?.invoke()
                                                                                    pendingGroupTabIds = listOf(latestTab.id)
                                                                                    newGroupTitleDraft = currentSuggestedName
                                                                                    showCreateGroupDialog = true
                                                                                }
                                                                                wasDockDrag && currentOnDropDockEnd != null -> {
                                                                                    val zone = currentOnDropDockEnd!!.invoke(latestTab, ptr)
                                                                                    if (zone == DropDockZone.MODE_PAD || zone == DropDockZone.MEDIA_PAD) {
                                                                                        currentOnDismiss()
                                                                                    }
                                                                                }
                                                                                currentOnDropDockStart == null &&
                                                                                    currentOnHomeModeDrop != null &&
                                                                                    isWithinHomeModeDropZone(ptr, currentHomeModeCenter, homeMagnetPx) -> {
                                                                                    currentOnDismiss()
                                                                                    currentOnHomeModeDrop?.invoke(latestTab, ptr)
                                                                                }
                                                                                currentOnDropDockStart == null &&
                                                                                    currentCanPlayMedia &&
                                                                                    currentOnPlayInMedia != null &&
                                                                                    MediaTabManager.isMovableWebUrl(latestTab.url) &&
                                                                                    isWithinMediaDropZone(ptr, currentMediaBounds, magnetPx) -> {
                                                                                    currentOnDismiss()
                                                                                    currentOnPlayInMedia?.invoke(latestTab.id)
                                                                                }
                                                                                targetIdx != null -> {
                                                                                    if (wasDockDrag) currentOnDropDockCancel?.invoke()
                                                                                    currentOnReorderTab(latestTab.id, targetIdx)
                                                                                }
                                                                                wasDockDrag -> currentOnDropDockCancel?.invoke()
                                                                            }
                                                                        } else if (wasDockDrag) {
                                                                            currentOnDropDockCancel?.invoke()
                                                                        }
                                                                    },
                                                                    onDragCancel = {
                                                                        val wasDockDrag = draggingToDropDock
                                                                        draggedTab = null
                                                                        draggingToDropDock = false
                                                                        dragPointerInWindow = null
                                                                        dropInsertTargetIndex = null
                                                                        currentOnHomeModeDragStateChanged?.invoke(false, null)
                                                                        if (wasDockDrag) currentOnDropDockCancel?.invoke()
                                                                    },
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
                    }
                }
            }
        }

        // Floating dragged card ghost following finger (hidden when unified Drop Dock card takes over)
        if (!draggingToDropDock) draggedTab?.let { activeDrag ->
            val ptr = dragPointerInWindow ?: Offset.Zero
            val rel = ptr - overlayOriginInWindow
            val label = when {
                isOverHomeModeRing -> stringResource(
                    if (isIncognitoMode) R.string.tab_drag_move_to_normal else R.string.tab_drag_move_to_incognito,
                )
                isOverMediaButton -> stringResource(R.string.media_tab_action_play_in_player)
                isOverGroupBubble -> stringResource(R.string.tabs_panel_bubble_group)
                UrlUtils.isHomeUrl(activeDrag.url) -> stringResource(R.string.tabs_home_title)
                activeDrag.title.isNotBlank() -> activeDrag.title
                else -> UrlUtils.displayHostOrUrl(activeDrag.url)
            }
            val bgColor = when {
                isOverHomeModeRing -> Color(0xFF8AA1BC)
                isOverMediaButton || isOverGroupBubble -> MaterialTheme.colorScheme.primary
                else -> MaterialTheme.colorScheme.primaryContainer
            }
            val fgColor = when {
                isOverHomeModeRing -> Color.Black
                isOverMediaButton || isOverGroupBubble -> MaterialTheme.colorScheme.onPrimary
                else -> MaterialTheme.colorScheme.onPrimaryContainer
            }
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = bgColor,
                contentColor = fgColor,
                shadowElevation = 10.dp,
                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary),
                modifier = Modifier
                    .offset {
                        IntOffset(
                            x = (rel.x - with(density) { 90.dp.toPx() }).roundToInt(),
                            y = (rel.y - with(density) { 26.dp.toPx() }).roundToInt(),
                        )
                    }
                    .width(180.dp)
                    .zIndex(80f)
                    .testTag("tabs_panel_drag_ghost"),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                ) {
                    Icon(
                        imageVector = when {
                            isOverHomeModeRing -> if (isIncognitoMode) {
                                androidx.compose.material.icons.Icons.Rounded.Home
                            } else {
                                com.example.browser.IncognitoGhostIcon
                            }
                            isOverMediaButton -> Icons.Rounded.MusicNote
                            isOverGroupBubble -> Icons.Rounded.Workspaces
                            else -> Icons.Rounded.Public
                        },
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun SidePanelTabCard(
    tab: TabEntity,
    isActive: Boolean,
    isSelected: Boolean,
    isSelectionMode: Boolean,
    isBeingDragged: Boolean,
    isGroupDropTarget: Boolean = false,
    showInsertAbove: Boolean,
    canPlayInMediaPlayer: Boolean,
    onTap: () -> Unit,
    onClose: () -> Unit,
    onPlayInMediaPlayer: ((Long) -> Unit)?,
    onBoundsChanged: (Rect) -> Unit,
    onDragStart: (TabEntity, Offset) -> Unit,
    onDragMove: (Offset) -> Unit,
    onDragEnd: () -> Unit,
    onDragCancel: () -> Unit,
) {
    val isHome = UrlUtils.isHomeUrl(tab.url)
    val title = when {
        isHome -> stringResource(R.string.tabs_home_title)
        tab.title.isNotBlank() -> tab.title
        else -> stringResource(R.string.tabs_untitled)
    }
    val subtitle = if (isHome) {
        stringResource(R.string.app_name)
    } else {
        UrlUtils.displayHostOrUrl(tab.url)
    }
    val playInPlayerLabel = stringResource(R.string.media_tab_action_play_in_player)
    var cardBounds by remember { mutableStateOf(Rect.Zero) }
    val currentTab by rememberUpdatedState(tab)
    val currentOnDragStart by rememberUpdatedState(onDragStart)
    val currentOnDragMove by rememberUpdatedState(onDragMove)
    val currentOnDragEnd by rememberUpdatedState(onDragEnd)
    val currentOnDragCancel by rememberUpdatedState(onDragCancel)
    val currentIsSelection by rememberUpdatedState(isSelectionMode)

    Column(modifier = Modifier.fillMaxWidth()) {
        if (showInsertAbove) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .padding(horizontal = 6.dp)
                    .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(999.dp)),
            )
            Spacer(modifier = Modifier.height(4.dp))
        }
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = when {
                isGroupDropTarget -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.78f)
                isSelected -> MaterialTheme.colorScheme.primaryContainer
                isActive -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                else -> MaterialTheme.colorScheme.surfaceVariant
            },
            border = BorderStroke(
                width = if (isGroupDropTarget || isActive || isSelected) 2.dp else 0.5.dp,
                color = if (isGroupDropTarget || isActive || isSelected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                },
            ),
            modifier = Modifier
                .fillMaxWidth()
                .onGloballyPositioned { coords ->
                    val rect = coords.boundsInWindow()
                    cardBounds = rect
                    onBoundsChanged(rect)
                }
                .graphicsLayer { alpha = if (isBeingDragged) 0.25f else 1f }
                .semantics {
                    if (canPlayInMediaPlayer && MediaTabManager.isMovableWebUrl(currentTab.url) && onPlayInMediaPlayer != null) {
                        customActions = listOf(
                            CustomAccessibilityAction(label = playInPlayerLabel) {
                                onPlayInMediaPlayer(currentTab.id)
                                true
                            },
                        )
                    }
                }
                .pointerInput(tab.id) {
                    detectDragGesturesAfterLongPress(
                        onDragStart = { localOffset ->
                            if (!currentIsSelection) {
                                val startWin = Offset(
                                    cardBounds.left + localOffset.x,
                                    cardBounds.top + localOffset.y,
                                )
                                currentOnDragStart(currentTab, startWin)
                            }
                        },
                        onDrag = { change, dragAmount ->
                            if (!currentIsSelection) {
                                change.consume()
                                currentOnDragMove(dragAmount)
                            }
                        },
                        onDragEnd = { if (!currentIsSelection) currentOnDragEnd() },
                        onDragCancel = { if (!currentIsSelection) currentOnDragCancel() },
                    )
                }
                .clickable(onClick = onTap)
                .testTag("tab_item_${tab.id}"),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 2.dp, top = 8.dp, bottom = 8.dp),
            ) {
                if (isSelectionMode) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        tint = if (isSelected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.outline
                        },
                        modifier = Modifier.size(20.dp),
                    )
                } else {
                    Icon(
                        imageVector = if (tab.isDesktopMode) Icons.Rounded.DesktopWindows else Icons.Rounded.Public,
                        contentDescription = null,
                        tint = if (isActive) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(18.dp),
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (isGroupDropTarget) "ปล่อยเพื่อรวมกลุ่ม" else subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = if (isGroupDropTarget) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (isGroupDropTarget) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (!isSelectionMode) {
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("close_tab_${tab.id}"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.cd_close_tab, title),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SidePanelGroupOrganizerContent(
    draft: GroupOrganizerDraft,
    activeTabId: Long,
    onCreateGroupClick: () -> Unit,
    onRenameGroupClick: (TabGroupEntity) -> Unit,
    onUngroupClick: (Long) -> Unit,
    onAssignTabToGroup: (tabId: Long, targetGroupId: Long?) -> Unit,
    onSave: () -> Unit,
    canPlayInMediaPlayer: Boolean,
    onPlayInMediaPlayer: ((Long) -> Unit)?,
    onCloseX: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onCloseX,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("group_management_close_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.group_management_close_cd),
                )
            }
            Text(
                text = stringResource(R.string.group_management_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Button(
                onClick = onSave,
                shape = RoundedCornerShape(TsRadius.chip),
                modifier = Modifier.testTag("group_management_save_button"),
            ) {
                Text(stringResource(R.string.group_management_save))
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.group_management_tab_move_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            Spacer(modifier = Modifier.width(8.dp))
            OutlinedButton(
                onClick = onCreateGroupClick,
                shape = RoundedCornerShape(TsRadius.chip),
                modifier = Modifier.testTag("group_management_create_button"),
            ) {
                Text(stringResource(R.string.group_management_create_new))
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(draft.groups, key = { "org_group_${it.id}" }) { group ->
                val members = draft.tabs.filter { it.groupId == group.id }
                Surface(
                    shape = RoundedCornerShape(TsRadius.card),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.38f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.65f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.FolderCopy, null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.tab_group_chip_label, group.title, members.size),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(onClick = { onRenameGroupClick(group) }, modifier = Modifier.minimumInteractiveComponentSize()) {
                                Icon(Icons.Rounded.DriveFileRenameOutline, stringResource(R.string.tab_group_rename), modifier = Modifier.size(18.dp))
                            }
                            IconButton(onClick = { onUngroupClick(group.id) }, modifier = Modifier.minimumInteractiveComponentSize()) {
                                Icon(Icons.Rounded.LinkOff, stringResource(R.string.tab_group_ungroup), modifier = Modifier.size(18.dp))
                            }
                        }
                        if (members.isEmpty()) {
                            Text(
                                text = stringResource(R.string.group_management_empty_group_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            members.forEach { member ->
                                SidePanelOrganizerTabRow(
                                    tab = member,
                                    isActive = member.id == activeTabId,
                                    groups = draft.groups,
                                    onAssignToGroup = { onAssignTabToGroup(member.id, it) },
                                    canPlayInMediaPlayer = canPlayInMediaPlayer,
                                    onPlayInMediaPlayer = onPlayInMediaPlayer,
                                )
                            }
                        }
                    }
                }
            }
            val ungrouped = draft.tabs.filter { tab ->
                tab.groupId == null || draft.groups.none { it.id == tab.groupId }
            }
            if (ungrouped.isNotEmpty()) {
                item(key = "org_ungrouped_header") {
                    Text(
                        text = stringResource(R.string.group_management_no_group),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                items(ungrouped, key = { "org_tab_${it.id}" }) { tab ->
                    SidePanelOrganizerTabRow(
                        tab = tab,
                        isActive = tab.id == activeTabId,
                        groups = draft.groups,
                        onAssignToGroup = { onAssignTabToGroup(tab.id, it) },
                        canPlayInMediaPlayer = canPlayInMediaPlayer,
                        onPlayInMediaPlayer = onPlayInMediaPlayer,
                    )
                }
            }
        }
    }
}

@Composable
private fun SidePanelOrganizerTabRow(
    tab: TabEntity,
    isActive: Boolean,
    groups: List<TabGroupEntity>,
    onAssignToGroup: (Long?) -> Unit,
    canPlayInMediaPlayer: Boolean,
    onPlayInMediaPlayer: ((Long) -> Unit)?,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val title = when {
        UrlUtils.isHomeUrl(tab.url) -> stringResource(R.string.tabs_home_title)
        tab.title.isNotBlank() -> tab.title
        else -> stringResource(R.string.tabs_untitled)
    }
    Surface(
        shape = RoundedCornerShape(TsRadius.chip),
        color = if (isActive) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f) else MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = if (tab.isDesktopMode) Icons.Rounded.DesktopWindows else Icons.Rounded.Public,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Box {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.DriveFileMove,
                        contentDescription = stringResource(R.string.group_management_assign_title),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
                DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                    if (canPlayInMediaPlayer && MediaTabManager.isMovableWebUrl(tab.url) && onPlayInMediaPlayer != null) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.media_tab_action_play_in_player)) },
                            leadingIcon = { Icon(Icons.Rounded.MusicNote, null) },
                            onClick = {
                                menuExpanded = false
                                onPlayInMediaPlayer(tab.id)
                            },
                        )
                    }
                    if (tab.groupId != null) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.group_management_no_group)) },
                            onClick = {
                                menuExpanded = false
                                onAssignToGroup(null)
                            },
                        )
                    }
                    groups.forEach { target ->
                        if (target.id != tab.groupId) {
                            DropdownMenuItem(
                                text = { Text(target.title) },
                                leadingIcon = { Icon(Icons.Rounded.FolderCopy, null) },
                                onClick = {
                                    menuExpanded = false
                                    onAssignToGroup(target.id)
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}
