package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.browser.UrlUtils
import com.example.data.db.BookmarkEntity
import com.example.data.db.BookmarkFolderEntity
import com.example.ui.design.TsRadius
import kotlin.math.abs

@Composable
fun StartPage(
    bookmarks: List<BookmarkEntity>,
    bookmarkFolders: List<BookmarkFolderEntity> = BookmarkFolderEntity.defaultSystemFolders(),
    isProtectionActive: Boolean,
    isIncognito: Boolean = false,
    browserHomeCopiedItemsJson: String = "",
    browserHomeTileOrderJson: String = "",
    browserHomeLocked: Boolean = false,
    onOpenSearchOverlay: (() -> Unit)? = null,
    onAddBookmarkToBrowserHome: ((BookmarkEntity) -> Unit)? = null,
    onReorderBrowserHomeTiles: ((List<String>) -> Unit)? = null,
    onRemoveBrowserHomeTile: ((BrowserHomeTile) -> Unit)? = null,
    onToggleBrowserHomeLocked: (() -> Unit)? = null,
    onSubmitQuery: (String) -> Unit,
    onOpenUrl: (String) -> Unit,
    onOpenUrlInNewTab: ((String) -> Unit)? = null,
    onMoveBookmark: ((Long, String) -> Unit)? = null,
    onDeleteBookmark: ((Long) -> Unit)? = null,
    onCreateBookmarkFolder: ((String, String?) -> Unit)? = null,
    onRenameBookmarkFolder: ((String, String) -> Unit)? = null,
    onDeleteBookmarkFolder: ((String) -> Unit)? = null,
    onOpenLibrary: () -> Unit,
    onImportZip: () -> Unit,
    onQuickConverter: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var query by remember { mutableStateOf("") }
    var isSearchFocused by remember { mutableStateOf(false) }
    var showAddUrlPicker by remember { mutableStateOf(false) }
    var tilePendingRemove by remember { mutableStateOf<BrowserHomeTile?>(null) }

    val primaryAccent = MaterialTheme.colorScheme.primary
    val borderColor = MaterialTheme.colorScheme.outline

    val searchFieldShape = RoundedCornerShape(
        topStart = 22.dp,
        topEnd = 6.dp,
        bottomEnd = 22.dp,
        bottomStart = 6.dp,
    )
    val cardShape = RoundedCornerShape(
        topStart = 18.dp,
        topEnd = 4.dp,
        bottomEnd = 18.dp,
        bottomStart = 4.dp,
    )

    val homeTiles = remember(bookmarks, browserHomeCopiedItemsJson, browserHomeTileOrderJson) {
        BrowserHomeHelper.buildTiles(
            bookmarks = bookmarks,
            copiedItemsJson = browserHomeCopiedItemsJson,
            tileOrderJson = browserHomeTileOrderJson,
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Brand logo — plain circle, no decorative gradient or rainbow ring
            Box(
                modifier = Modifier.size(96.dp),
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shadowElevation = 0.dp,
                    modifier = Modifier.size(88.dp),
                ) {
                    Image(
                        painter = painterResource(R.drawable.trueseekr_brand_logo),
                        contentDescription = stringResource(R.string.app_name),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape),
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                ),
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center,
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = stringResource(R.string.home_tagline),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )

            Spacer(modifier = Modifier.height(10.dp))

            // Live AdBlock status badge reflecting actual protection state
            Surface(
                shape = RoundedCornerShape(TsRadius.pill),
                color = if (isProtectionActive) {
                    MaterialTheme.colorScheme.secondary.copy(alpha = 0.14f)
                } else {
                    MaterialTheme.colorScheme.surfaceVariant
                },
                border = BorderStroke(
                    1.dp,
                    if (isProtectionActive) {
                        MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f)
                    } else {
                        borderColor
                    },
                ),
                modifier = Modifier.testTag("home_adblock_status_badge"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = if (isProtectionActive) {
                            Icons.Rounded.Shield
                        } else {
                            Icons.Outlined.Shield
                        },
                        contentDescription = null,
                        tint = if (isProtectionActive) {
                            MaterialTheme.colorScheme.secondary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = stringResource(
                            if (isProtectionActive) {
                                R.string.home_adblock_active_badge
                            } else {
                                R.string.home_adblock_inactive_badge
                            },
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isProtectionActive) {
                            MaterialTheme.colorScheme.secondary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            // Search / URL bar — alternating 6/22dp corners; tapping opens top overlay when wired
            Surface(
                shape = searchFieldShape,
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                border = BorderStroke(
                    width = if (isSearchFocused) 1.5.dp else 1.dp,
                    color = if (isSearchFocused) primaryAccent else borderColor,
                ),
                tonalElevation = 1.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .then(
                        if (onOpenSearchOverlay != null) {
                            Modifier.clickable(onClick = onOpenSearchOverlay)
                        } else {
                            Modifier
                        },
                    ),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = if (isSearchFocused) {
                            primaryAccent
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(20.dp),
                    )

                    Spacer(modifier = Modifier.width(10.dp))

                    if (onOpenSearchOverlay != null) {
                        Text(
                            text = stringResource(R.string.home_search_hint),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("home_search_input"),
                        )
                    } else {
                        BasicTextField(
                            value = query,
                            onValueChange = { query = it },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyLarge.copy(
                                color = MaterialTheme.colorScheme.onSurface,
                            ),
                            cursorBrush = SolidColor(primaryAccent),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(
                                onSearch = {
                                    if (query.isNotBlank()) {
                                        onSubmitQuery(query)
                                    }
                                },
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .onFocusChanged { isSearchFocused = it.isFocused }
                                .testTag("home_search_input"),
                            decorationBox = { innerTextField ->
                                Box(contentAlignment = Alignment.CenterStart) {
                                    if (query.isEmpty()) {
                                        Text(
                                            text = stringResource(R.string.home_search_hint),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    innerTextField()
                                }
                            },
                        )
                    }

                    if (onOpenSearchOverlay == null && query.isNotEmpty()) {
                        IconButton(
                            onClick = { query = "" },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("home_search_clear"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.cd_clear_address),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(4.dp))

                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .heightIn(min = 48.dp)
                            .clip(
                                RoundedCornerShape(
                                    topStart = 18.dp,
                                    topEnd = 6.dp,
                                    bottomEnd = 18.dp,
                                    bottomStart = 6.dp,
                                ),
                            )
                            .background(MaterialTheme.colorScheme.primary)
                            .clickable {
                                if (onOpenSearchOverlay != null) {
                                    onOpenSearchOverlay()
                                } else if (query.isNotBlank()) {
                                    onSubmitQuery(query)
                                }
                            }
                            .padding(horizontal = 20.dp)
                            .testTag("home_search_submit"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "ไป",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimary,
                            maxLines = 1,
                        )
                    }
                }
            }

            // BrowserHome hexagon grid (normal mode; incognito keeps existing bookmark behavior)
            if (!isIncognito) {
                Spacer(modifier = Modifier.height(14.dp))
                BrowserHomeHexGrid(
                    tiles = homeTiles,
                    locked = browserHomeLocked,
                    cardShape = cardShape,
                    onOpenUrl = onOpenUrl,
                    onAddClick = { showAddUrlPicker = true },
                    onToggleLock = onToggleBrowserHomeLocked,
                    onReorder = onReorderBrowserHomeTiles,
                    onRequestRemove = { tile ->
                        if (!browserHomeLocked) {
                            tilePendingRemove = tile
                        }
                    },
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            // 3 Quick Action Cards: Manga Library, Import ZIP, Quick Convert (104dp high, 4/18dp corners)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Max),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                HomeActionCard(
                    icon = Icons.AutoMirrored.Rounded.MenuBook,
                    title = stringResource(R.string.menu_library),
                    subtitle = null,
                    testTag = "home_open_library_button",
                    cardShape = cardShape,
                    onClick = onOpenLibrary,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                )
                HomeActionCard(
                    icon = Icons.Rounded.FolderZip,
                    title = stringResource(R.string.library_import_zip),
                    subtitle = null,
                    testTag = "home_import_zip_button",
                    cardShape = cardShape,
                    onClick = onImportZip,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                )
                HomeActionCard(
                    icon = Icons.Rounded.Sync,
                    title = stringResource(R.string.home_quick_convert_title),
                    subtitle = stringResource(R.string.home_quick_convert_subtitle),
                    testTag = "home_quick_converter_button",
                    cardShape = cardShape,
                    onClick = onQuickConverter,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                )
            }
        }
    }

    if (showAddUrlPicker) {
        val existingUrls = remember(homeTiles) { homeTiles.map { it.url }.toSet() }
        val candidates = remember(bookmarks, existingUrls) {
            bookmarks.filter { it.url !in existingUrls }
        }
        AlertDialog(
            onDismissRequest = { showAddUrlPicker = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("Add URL") },
            text = {
                if (candidates.isEmpty()) {
                    Text(
                        text = if (bookmarks.isEmpty()) {
                            "ยังไม่มีบุ๊กมาร์ก"
                        } else {
                            "บุ๊กมาร์กทั้งหมดอยู่ใน BrowserHome แล้ว"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        candidates.forEach { bm ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        onAddBookmarkToBrowserHome?.invoke(bm)
                                        showAddUrlPicker = false
                                    },
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalArrangement = Arrangement.Center,
                                ) {
                                    Text(
                                        text = bm.title.ifBlank { UrlUtils.displayHostOrUrl(bm.url) },
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = bm.url,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAddUrlPicker = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    tilePendingRemove?.let { target ->
        AlertDialog(
            onDismissRequest = { tilePendingRemove = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("เอาออกจากหน้าแรก") },
            text = {
                Text(
                    text = target.title.ifBlank { UrlUtils.displayHostOrUrl(target.url) },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onRemoveBrowserHomeTile?.invoke(target)
                        tilePendingRemove = null
                    },
                ) {
                    Text(
                        text = "เอาออกจากหน้าแรก",
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { tilePendingRemove = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

@Composable
private fun BrowserHomeHexGrid(
    tiles: List<BrowserHomeTile>,
    locked: Boolean,
    cardShape: RoundedCornerShape,
    onOpenUrl: (String) -> Unit,
    onAddClick: () -> Unit,
    onToggleLock: (() -> Unit)?,
    onReorder: ((List<String>) -> Unit)?,
    onRequestRemove: (BrowserHomeTile) -> Unit,
) {
    val tileBounds = remember { mutableStateMapOf<String, Rect>() }
    var draggingUrl by remember { mutableStateOf<String?>(null) }
    var dragMoved by remember { mutableStateOf(false) }

    Surface(
        shape = cardShape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("browser_home_card"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "BrowserHome",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (onToggleLock != null) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (locked) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainer
                        },
                        border = BorderStroke(
                            1.dp,
                            if (locked) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.outlineVariant
                            },
                        ),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onToggleLock)
                            .testTag("browser_home_lock_button"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = if (locked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                                contentDescription = null,
                                tint = if (locked) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = if (locked) "ล็อกตำแหน่งอยู่" else "ล็อกตำแหน่ง",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (locked) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            // 4-column rows: bookmark tiles followed by last "Add URL" tile
            val totalCount = tiles.size + 1
            val rows = (totalCount + 3) / 4
            for (rowIndex in 0 until rows) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    for (colIndex in 0 until 4) {
                        val idx = rowIndex * 4 + colIndex
                        when {
                            idx < tiles.size -> {
                                val tile = tiles[idx]
                                val label = tile.title.ifBlank { UrlUtils.displayHostOrUrl(tile.url) }
                                val initial = label.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "•"
                                var originInRoot by remember(tile.url) { mutableStateOf(Offset.Zero) }
                                var localPtr by remember(tile.url) { mutableStateOf(Offset.Zero) }
                                var totalDragDist by remember(tile.url) { mutableStateOf(0f) }

                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .onGloballyPositioned { coords ->
                                            tileBounds[tile.url] = coords.boundsInRoot()
                                            originInRoot = coords.positionInRoot()
                                        }
                                        .pointerInput(tile.url, locked, tiles) {
                                            detectDragGesturesAfterLongPress(
                                                onDragStart = { start ->
                                                    if (locked) return@detectDragGesturesAfterLongPress
                                                    draggingUrl = tile.url
                                                    dragMoved = false
                                                    totalDragDist = 0f
                                                    localPtr = start
                                                },
                                                onDrag = { change, amount ->
                                                    if (locked) return@detectDragGesturesAfterLongPress
                                                    change.consume()
                                                    localPtr += amount
                                                    totalDragDist += abs(amount.x) + abs(amount.y)
                                                    val rootPos = originInRoot + localPtr
                                                    val targetUrl = tileBounds.entries
                                                        .firstOrNull { (u, r) -> u != tile.url && r.contains(rootPos) }
                                                        ?.key
                                                    if (targetUrl != null && onReorder != null) {
                                                        val currentOrder = tiles.map { it.url }.toMutableList()
                                                        val from = currentOrder.indexOf(tile.url)
                                                        val to = currentOrder.indexOf(targetUrl)
                                                        if (from >= 0 && to >= 0 && from != to) {
                                                            val item = currentOrder.removeAt(from)
                                                            currentOrder.add(to, item)
                                                            dragMoved = true
                                                            onReorder(currentOrder)
                                                        }
                                                    }
                                                },
                                                onDragEnd = {
                                                    val wasMoved = dragMoved
                                                    val wasDist = totalDragDist
                                                    draggingUrl = null
                                                    dragMoved = false
                                                    totalDragDist = 0f
                                                    if (!locked && !wasMoved && wasDist < 20f) {
                                                        onRequestRemove(tile)
                                                    }
                                                },
                                                onDragCancel = {
                                                    draggingUrl = null
                                                    dragMoved = false
                                                    totalDragDist = 0f
                                                },
                                            )
                                        }
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { onOpenUrl(tile.url) }
                                        .padding(vertical = 4.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Surface(
                                        shape = PointyHexagonShape,
                                        color = if (draggingUrl == tile.url) {
                                            MaterialTheme.colorScheme.primaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.surfaceContainerHigh
                                        },
                                        border = BorderStroke(
                                            1.dp,
                                            if (draggingUrl == tile.url) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.outline
                                            },
                                        ),
                                        modifier = Modifier.size(width = 44.dp, height = 48.dp),
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = initial,
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary,
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center,
                                    )
                                }
                            }
                            idx == tiles.size -> {
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable(onClick = onAddClick)
                                        .padding(vertical = 4.dp)
                                        .testTag("browser_home_add_url_tile"),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Surface(
                                        shape = PointyHexagonShape,
                                        color = MaterialTheme.colorScheme.surfaceContainer,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)),
                                        modifier = Modifier.size(width = 44.dp, height = 48.dp),
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Rounded.Add,
                                                contentDescription = "Add URL",
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(20.dp),
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "Add URL",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        textAlign = TextAlign.Center,
                                    )
                                }
                            }
                            else -> {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeActionCard(
    icon: ImageVector,
    title: String,
    subtitle: String?,
    testTag: String,
    cardShape: RoundedCornerShape,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val primaryAccent = MaterialTheme.colorScheme.primary
    Surface(
        shape = cardShape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.85f)),
        modifier = modifier
            .heightIn(min = 104.dp)
            .clip(cardShape)
            .clickable(onClick = onClick)
            .testTag(testTag),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Surface(
                shape = PointyHexagonShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(width = 40.dp, height = 44.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = primaryAccent,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

