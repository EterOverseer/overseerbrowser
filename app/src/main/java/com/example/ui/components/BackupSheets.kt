package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.backup.BackupCategory
import com.example.data.backup.BackupRestorePermissionGate
import com.example.data.backup.BackupDestinationType
import com.example.data.backup.BackupFileItem
import com.example.data.backup.BackupProfile
import com.example.data.backup.BackupProfilesConfig
import com.example.data.backup.ProfileMutationResult
import com.example.data.backup.SmbServerProfile
import com.example.data.backup.SmbStorageConfig
import com.example.ui.BackupStorageFilter
import com.example.ui.design.TsRadius
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Status-first backup lock control:
 * - Red closed lock: the archive is currently protected.
 * - Green open lock: the archive is currently unlocked.
 * Tapping the control toggles the persisted archive lock metadata.
 */
@Composable
internal fun BackupLockToggle(
    isLocked: Boolean,
    enabled: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val unlockedGreen = Color(0xFF45D483)
    IconButton(
        onClick = onToggle,
        enabled = enabled,
        modifier = modifier
            .size(40.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (isLocked) colors.errorContainer.copy(alpha = 0.9f)
                else Color(0xFF123B27),
            ),
    ) {
        Icon(
            imageVector = if (isLocked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
            contentDescription = if (isLocked) {
                "Locked — tap to unlock backup"
            } else {
                "Unlocked — tap to lock backup"
            },
            tint = if (isLocked) colors.error else unlockedGreen,
            modifier = Modifier.size(20.dp),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackupManagementsSheet(
    files: List<BackupFileItem>,
    busy: Boolean,
    needsRootFolder: Boolean,
    notificationPermissionGranted: Boolean = true,
    onRequestNotificationPermission: () -> Unit = {},
    storageFilter: BackupStorageFilter = BackupStorageFilter.ALL,
    smbStatusMessage: String? = null,
    activeProfile: BackupProfile = BackupProfile.builtInFull(),
    onStorageFilterChange: (BackupStorageFilter) -> Unit = {},
    onDismiss: () -> Unit,
    onPickRootFolder: () -> Unit,
    onTriggerBackup: (overrideCategories: Set<BackupCategory>?) -> Unit,
    onSaveOverrideAsProfile: (name: String, categories: Set<BackupCategory>, onResult: (ProfileMutationResult) -> Unit) -> Unit = { _, _, _ -> },
    onRequestRestore: (BackupFileItem) -> Unit,
    onDeleteFile: (BackupFileItem) -> Unit = {},
    onToggleLock: (BackupFileItem) -> Unit = {},
    onImportFromFile: () -> Unit,
    onExportCopy: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val filteredFiles = remember(files, storageFilter) {
        when (storageFilter) {
            BackupStorageFilter.ALL -> files
            BackupStorageFilter.LOCAL -> files.filter { it.source == BackupDestinationType.LOCAL }
            BackupStorageFilter.SMB -> files.filter { it.source == BackupDestinationType.SMB }
        }
    }
    var selectedUri by remember(filteredFiles) {
        mutableStateOf(filteredFiles.firstOrNull()?.docUri)
    }
    var pendingDeleteItem by remember { mutableStateOf<BackupFileItem?>(null) }
    var showOverrideDialog by remember { mutableStateOf(false) }
    val selectedItem = filteredFiles.firstOrNull { it.docUri == selectedUri } ?: filteredFiles.firstOrNull()
    val cs = MaterialTheme.colorScheme

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = cs.surface,
        modifier = Modifier.testTag("backup_managements_sheet"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = stringResource(R.string.backup_screen_managements_button),
                style = MaterialTheme.typography.titleLarge,
                color = cs.onSurface,
            )

            // Active profile & one-time override trigger
            Surface(
                shape = RoundedCornerShape(TsRadius.chip),
                color = cs.surfaceVariant,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "โปรไฟล์: ${activeProfile.name}",
                            style = MaterialTheme.typography.labelLarge,
                            color = cs.onSurface,
                        )
                        Text(
                            text = "เลือกไว้ ${activeProfile.categories.size}/${BackupCategory.entries.size} หมวด",
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.onSurfaceVariant,
                        )
                    }
                    TextButton(
                        onClick = { showOverrideDialog = true },
                        enabled = !busy,
                        modifier = Modifier.testTag("backup_override_categories_button"),
                    ) {
                        Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("ปรับเฉพาะครั้งนี้")
                    }
                }
            }

            // Storage source filter (All / Local / SMB)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BackupStorageFilter.entries.forEach { filter ->
                    FilterChip(
                        selected = storageFilter == filter,
                        onClick = { onStorageFilterChange(filter) },
                        label = { Text(filter.label) },
                        modifier = Modifier.testTag("backup_filter_${filter.name.lowercase()}"),
                    )
                }
            }

            if (!smbStatusMessage.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(TsRadius.chip),
                    color = cs.errorContainer.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "SMB: $smbStatusMessage",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onErrorContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    )
                }
            }

            if (needsRootFolder) {
                Surface(
                    shape = RoundedCornerShape(TsRadius.card),
                    color = cs.errorContainer.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(Icons.Rounded.FolderOpen, contentDescription = null, tint = cs.onErrorContainer)
                        Text(
                            text = stringResource(R.string.backup_screen_storage_folder_missing),
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onErrorContainer,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(
                            onClick = onPickRootFolder,
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Text(stringResource(R.string.backup_screen_storage_pick_folder))
                        }
                    }
                }
            }

            if (!notificationPermissionGranted) {
                Surface(
                    shape = RoundedCornerShape(TsRadius.card),
                    color = cs.errorContainer.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth().testTag("backup_restore_notification_permission_missing"),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = cs.onErrorContainer)
                        Text(
                            "ต้องอนุญาตการแจ้งเตือนก่อนจึงจะใช้ Restore from File ได้",
                            color = cs.onErrorContainer,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = onRequestNotificationPermission) {
                            Text("อนุญาต")
                        }
                    }
                }
            }

            if (filteredFiles.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(TsRadius.card),
                    color = cs.surfaceVariant,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = stringResource(R.string.backup_screen_no_backups),
                        style = MaterialTheme.typography.bodyMedium,
                        color = cs.onSurfaceVariant,
                        modifier = Modifier.padding(20.dp),
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(filteredFiles, key = { "${it.source.id}:${it.docUri}" }) { item ->
                        val isSelected = selectedItem?.docUri == item.docUri
                        Surface(
                            shape = RoundedCornerShape(TsRadius.card),
                            color = if (isSelected) cs.primaryContainer.copy(alpha = 0.5f) else cs.surfaceVariant,
                            border = BorderStroke(
                                width = if (isSelected) 2.dp else 1.dp,
                                color = if (isSelected) cs.primary else cs.outline.copy(alpha = 0.35f),
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(role = Role.RadioButton) { selectedUri = item.docUri }
                                .testTag("backup_file_item_${item.fileName}"),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    imageVector = if (item.source == BackupDestinationType.SMB) {
                                        Icons.Rounded.Storage
                                    } else {
                                        Icons.Rounded.Archive
                                    },
                                    contentDescription = null,
                                    tint = if (isSelected) cs.primary else cs.onSurfaceVariant,
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = formatBackupDate(item.createdAtMs),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = cs.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "${formatFileSize(item.sizeBytes)} • ${if (item.source == BackupDestinationType.SMB) "SMB" else "Local"} • ${item.fileName}${if (item.isLocked) " • Locked" else ""}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = cs.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(TsRadius.chip),
                                    color = if (item.isAuto) cs.secondaryContainer else cs.surface,
                                ) {
                                    Text(
                                        text = stringResource(
                                            if (item.isAuto) {
                                                R.string.backup_screen_auto_badge
                                            } else {
                                                R.string.backup_screen_manual_badge
                                            },
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (item.isAuto) cs.onSecondaryContainer else cs.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                                    )
                                }
                                BackupLockToggle(
                                    isLocked = item.isLocked,
                                    enabled = !busy,
                                    onToggle = { onToggleLock(item) },
                                    modifier = Modifier.testTag("backup_toggle_lock_${item.fileName}"),
                                )
                                IconButton(
                                    onClick = { pendingDeleteItem = item },
                                    enabled = !busy && !item.isLocked,
                                    modifier = Modifier.testTag("backup_delete_item_${item.fileName}"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Delete,
                                        contentDescription = "Delete backup",
                                        tint = cs.error,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = onImportFromFile,
                    enabled = !busy && BackupRestorePermissionGate.canRestore(
                        hasStoragePermission = !needsRootFolder,
                        hasNotificationPermission = notificationPermissionGranted,
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("backup_import_file_button"),
                ) {
                    Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.backup_screen_import_from_file),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                OutlinedButton(
                    onClick = onExportCopy,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("backup_export_copy_button"),
                ) {
                    Text(
                        text = stringResource(R.string.backup_screen_export_copy),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            HorizontalDivider(color = cs.outline.copy(alpha = 0.25f))

            Text(
                text = stringResource(R.string.backup_screen_hold_to_restore),
                style = MaterialTheme.typography.labelSmall,
                color = cs.onSurfaceVariant,
                modifier = Modifier.align(Alignment.End),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Button(
                    onClick = { onTriggerBackup(null) },
                    enabled = !busy,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("backup_sheet_backup_button"),
                ) {
                    Text(stringResource(R.string.backup_screen_action_backup))
                }
                Spacer(modifier = Modifier.width(10.dp))
                HoldToRestoreButton(
                    enabled = !busy && selectedItem != null,
                    onTriggered = {
                        selectedItem?.let(onRequestRestore)
                    },
                )
            }
        }
    }

    pendingDeleteItem?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDeleteItem = null },
            title = { Text("ลบไฟล์สำรองข้อมูล?") },
            text = {
                Text(
                    "ต้องการลบไฟล์ ${target.fileName} (${if (target.source == BackupDestinationType.SMB) "SMB" else "Local"}) อย่างถาวรหรือไม่?",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val toDelete = target
                        pendingDeleteItem = null
                        onDeleteFile(toDelete)
                    },
                    modifier = Modifier.testTag("backup_confirm_delete_button"),
                ) {
                    Text("ลบ", color = cs.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteItem = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    if (showOverrideDialog) {
        BackupCategoryPickerDialog(
            title = "เลือกหมวดข้อมูลสำหรับรอบนี้",
            initialName = "${activeProfile.name} Custom",
            initialCategories = activeProfile.categories,
            showSaveAsProfile = true,
            confirmLabel = "สำรองทันที",
            onDismiss = { showOverrideDialog = false },
            onSaveAsProfile = { name, cats, cb ->
                onSaveOverrideAsProfile(name, cats, cb)
            },
            onConfirm = { _, cats ->
                showOverrideDialog = false
                onTriggerBackup(cats)
            },
        )
    }
}

/**
 * Restore button requiring a continuous 2-second hold with fill progress.
 * Early release cancels safely. Includes an accessibility custom action opening the same confirm dialog.
 */
@Composable
fun HoldToRestoreButton(
    enabled: Boolean,
    onTriggered: () -> Unit,
    holdDurationMs: Int = 2000,
) {
    val cs = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val fill = remember { Animatable(0f) }
    val restoreLabel = stringResource(R.string.backup_screen_action_restore)
    val holdHint = stringResource(R.string.backup_screen_hold_to_restore)

    Surface(
        shape = RoundedCornerShape(100.dp),
        color = if (enabled) cs.surfaceVariant else cs.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(1.5.dp, if (enabled) cs.primary else cs.outline.copy(alpha = 0.3f)),
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(100.dp))
            .semantics {
                if (enabled) {
                    customActions = listOf(
                        CustomAccessibilityAction(label = "$restoreLabel ($holdHint)") {
                            onTriggered()
                            true
                        },
                    )
                }
            }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectTapGestures(
                    onPress = {
                        var completed = false
                        val animJob = scope.launch {
                            try {
                                fill.animateTo(
                                    targetValue = 1f,
                                    animationSpec = tween(holdDurationMs, easing = LinearEasing),
                                )
                                completed = true
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                onTriggered()
                            } catch (_: CancellationException) {
                                // Released early — cancel cleanly.
                            }
                        }
                        tryAwaitRelease()
                        if (!completed) {
                            animJob.cancel()
                            scope.launch { fill.animateTo(0f, tween(180)) }
                        } else {
                            scope.launch { fill.snapTo(0f) }
                        }
                    },
                )
            }
            .testTag("backup_sheet_restore_hold_button"),
    ) {
        Box(
            modifier = Modifier.heightIn(min = 48.dp),
            contentAlignment = Alignment.Center,
        ) {
            Box(modifier = Modifier.matchParentSize()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fill.value.coerceIn(0f, 1f))
                        .fillMaxHeight()
                        .background(cs.primary.copy(alpha = 0.38f)),
                )
            }
            Row(
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Restore,
                    contentDescription = null,
                    tint = if (enabled) cs.primary else cs.onSurfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = restoreLabel,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = if (enabled) cs.onSurface else cs.onSurfaceVariant.copy(alpha = 0.5f),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StorageManagementSheet(
    smbConfig: SmbStorageConfig = SmbStorageConfig(),
    testing: Boolean = false,
    hasSavedPassword: (String) -> Boolean = { false },
    onUpsertServer: (SmbServerProfile, String?, (Boolean, String?) -> Unit) -> Unit = { _, _, _ -> },
    onSelectServer: (String) -> Unit = {},
    onDeleteServer: (String) -> Unit = {},
    onTestServer: (SmbServerProfile, String?, (Boolean, String) -> Unit) -> Unit = { _, _, _ -> },
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val cs = MaterialTheme.colorScheme
    var editingProfile by remember { mutableStateOf<SmbServerProfile?>(null) }
    var isNewProfile by remember { mutableStateOf(false) }
    var pendingDeleteServer by remember { mutableStateOf<SmbServerProfile?>(null) }
    var inlineStatus by remember { mutableStateOf<Pair<Boolean, String>?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = cs.surface,
        modifier = Modifier.testTag("storage_management_sheet"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.backup_screen_storage_management_title),
                style = MaterialTheme.typography.titleLarge,
                color = cs.onSurface,
            )

            // Local storage — locked, cannot be removed.
            Surface(
                shape = RoundedCornerShape(TsRadius.card),
                color = cs.surfaceVariant,
                border = BorderStroke(1.dp, cs.primary.copy(alpha = 0.65f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("storage_local_row"),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(Icons.Rounded.Lock, contentDescription = null, tint = cs.primary)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.backup_screen_storage_local),
                            style = MaterialTheme.typography.titleMedium,
                            color = cs.onSurface,
                        )
                        Text(
                            text = stringResource(R.string.backup_screen_storage_locked_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant,
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "เซิร์ฟเวอร์ SMB (SMB2/SMB3)",
                    style = MaterialTheme.typography.titleSmall,
                    color = cs.onSurface,
                )
                Button(
                    onClick = {
                        inlineStatus = null
                        isNewProfile = true
                        editingProfile = SmbServerProfile()
                    },
                    modifier = Modifier.testTag("storage_add_button"),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("เพิ่ม SMB")
                }
            }

            inlineStatus?.let { (ok, msg) ->
                Surface(
                    shape = RoundedCornerShape(TsRadius.chip),
                    color = if (ok) cs.primaryContainer.copy(alpha = 0.45f) else cs.errorContainer.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (ok) cs.onPrimaryContainer else cs.onErrorContainer,
                        modifier = Modifier.padding(10.dp),
                    )
                }
            }

            if (smbConfig.servers.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(TsRadius.card),
                    color = cs.surfaceVariant.copy(alpha = 0.7f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("storage_smb_row"),
                ) {
                    Text(
                        text = "ยังไม่มีเซิร์ฟเวอร์ SMB กด \"เพิ่ม SMB\" เพื่อเชื่อมต่อ NAS หรือโฟลเดอร์แชร์ในเครือข่าย (รหัสผ่านเข้ารหัสด้วย Android Keystore AES-256-GCM และไม่รวมอยู่ในไฟล์ Backup)",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                        modifier = Modifier.padding(14.dp),
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(smbConfig.servers, key = { it.id }) { server ->
                        val isSelected = smbConfig.selectedServerId == server.id
                        Surface(
                            shape = RoundedCornerShape(TsRadius.card),
                            color = if (isSelected) cs.primaryContainer.copy(alpha = 0.4f) else cs.surfaceVariant,
                            border = BorderStroke(
                                width = if (isSelected) 2.dp else 1.dp,
                                color = if (isSelected) cs.primary else cs.outline.copy(alpha = 0.35f),
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectServer(server.id) }
                                .testTag("storage_smb_item_${server.id}"),
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Icon(
                                        imageVector = if (isSelected) Icons.Rounded.CheckCircle else Icons.Rounded.Storage,
                                        contentDescription = null,
                                        tint = if (isSelected) cs.primary else cs.onSurfaceVariant,
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = server.effectiveDisplayName(),
                                            style = MaterialTheme.typography.titleSmall,
                                            color = cs.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = "smb://${server.host}:${server.port}/${server.shareName}/${server.normalizedRemotePath()}".trimEnd('/'),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = cs.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        val authText = if (server.anonymous) {
                                            "Anonymous"
                                        } else {
                                            val pwMark = if (hasSavedPassword(server.id)) " • บันทึกรหัสผ่านแล้ว" else " • ยังไม่มีรหัสผ่าน"
                                            "${server.domain.takeIf { it.isNotBlank() }?.let { "$it\\" }.orEmpty()}${server.username}$pwMark"
                                        }
                                        Text(
                                            text = authText,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = cs.onSurfaceVariant,
                                        )
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End,
                                ) {
                                    TextButton(
                                        enabled = !testing,
                                        onClick = {
                                            inlineStatus = null
                                            onTestServer(server, null) { ok, msg ->
                                                inlineStatus = ok to msg
                                            }
                                        },
                                    ) {
                                        Text("ทดสอบ")
                                    }
                                    TextButton(
                                        onClick = {
                                            inlineStatus = null
                                            isNewProfile = false
                                            editingProfile = server
                                        },
                                        modifier = Modifier.testTag("storage_edit_button"),
                                    ) {
                                        Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("แก้ไข")
                                    }
                                    TextButton(
                                        onClick = { pendingDeleteServer = server },
                                        modifier = Modifier.testTag("storage_remove_button"),
                                    ) {
                                        Text("ลบ", color = cs.error)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    editingProfile?.let { initial ->
        SmbServerEditorDialog(
            initial = initial,
            isNew = isNewProfile,
            hasExistingPassword = !isNewProfile && hasSavedPassword(initial.id),
            testing = testing,
            onDismiss = { editingProfile = null },
            onTest = { draft, pw, cb -> onTestServer(draft, pw, cb) },
            onSave = { draft, pw, cb ->
                onUpsertServer(draft, pw) { ok, err ->
                    if (ok) {
                        editingProfile = null
                        inlineStatus = true to "บันทึกเซิร์ฟเวอร์ ${draft.effectiveDisplayName()} แล้ว"
                    }
                    cb(ok, err)
                }
            },
        )
    }

    pendingDeleteServer?.let { server ->
        AlertDialog(
            onDismissRequest = { pendingDeleteServer = null },
            title = { Text("ลบเซิร์ฟเวอร์ SMB?") },
            text = {
                Text("ต้องการลบ ${server.effectiveDisplayName()} และรหัสผ่านที่เข้ารหัสไว้ในเครื่องหรือไม่? (ไฟล์สำรองบนเซิร์ฟเวอร์จะไม่ถูกลบ)")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val id = server.id
                        pendingDeleteServer = null
                        onDeleteServer(id)
                    },
                ) {
                    Text("ลบ", color = cs.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteServer = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

@Composable
private fun SmbServerEditorDialog(
    initial: SmbServerProfile,
    isNew: Boolean,
    hasExistingPassword: Boolean,
    testing: Boolean,
    onDismiss: () -> Unit,
    onTest: (SmbServerProfile, String?, (Boolean, String) -> Unit) -> Unit,
    onSave: (SmbServerProfile, String?, (Boolean, String?) -> Unit) -> Unit,
) {
    var displayName by remember(initial) { mutableStateOf(initial.displayName) }
    var host by remember(initial) { mutableStateOf(initial.host) }
    var portText by remember(initial) { mutableStateOf(initial.port.toString()) }
    var shareName by remember(initial) { mutableStateOf(initial.shareName) }
    var remotePath by remember(initial) { mutableStateOf(initial.remotePath) }
    var anonymous by remember(initial) { mutableStateOf(initial.anonymous) }
    var username by remember(initial) { mutableStateOf(initial.username) }
    var domain by remember(initial) { mutableStateOf(initial.domain) }
    // Password lives strictly in transient memory inside this dialog and is cleared on dismiss/save.
    var password by remember(initial) { mutableStateOf("") }
    var statusMessage by remember { mutableStateOf<Pair<Boolean, String>?>(null) }

    fun buildDraft(): SmbServerProfile = initial.copy(
        displayName = displayName.trim(),
        host = host.trim(),
        port = portText.trim().toIntOrNull() ?: SmbServerProfile.DEFAULT_PORT,
        shareName = shareName.trim(),
        remotePath = remotePath.trim(),
        anonymous = anonymous,
        username = if (anonymous) "" else username.trim(),
        domain = if (anonymous) "" else domain.trim(),
    )

    val cs = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isNew) "เพิ่มเซิร์ฟเวอร์ SMB" else "แก้ไขเซิร์ฟเวอร์ SMB") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 440.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = displayName,
                    onValueChange = { displayName = it },
                    label = { Text("ชื่อที่แสดง (เช่น Home NAS)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = host,
                        onValueChange = { host = it },
                        label = { Text("Host / IP") },
                        singleLine = true,
                        modifier = Modifier.weight(1.7f),
                    )
                    OutlinedTextField(
                        value = portText,
                        onValueChange = { portText = it.filter(Char::isDigit).take(5) },
                        label = { Text("Port") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(0.9f),
                    )
                }
                OutlinedTextField(
                    value = shareName,
                    onValueChange = { shareName = it },
                    label = { Text("Share name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = remotePath,
                    onValueChange = { remotePath = it },
                    label = { Text("โฟลเดอร์ปลายทาง") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("เชื่อมต่อแบบ Anonymous / Guest", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = anonymous, onCheckedChange = { anonymous = it })
                }
                if (!anonymous) {
                    OutlinedTextField(
                        value = username,
                        onValueChange = { username = it },
                        label = { Text("Username") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = {
                            Text(if (hasExistingPassword) "Password (เว้นว่างเพื่อใช้ของเดิม)" else "Password")
                        },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = domain,
                        onValueChange = { domain = it },
                        label = { Text("Domain / Workgroup (ไม่บังคับ)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                statusMessage?.let { (ok, msg) ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (ok) cs.primary else cs.error,
                    )
                }
                OutlinedButton(
                    onClick = {
                        statusMessage = null
                        val draft = buildDraft()
                        onTest(draft, password.takeIf { it.isNotEmpty() }) { ok, msg ->
                            statusMessage = ok to msg
                        }
                    },
                    enabled = !testing,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    if (testing) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                    }
                    Text("ทดสอบการเชื่อมต่อ")
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    statusMessage = null
                    val draft = buildDraft()
                    onSave(draft, password.takeIf { it.isNotEmpty() }) { ok, err ->
                        if (!ok && !err.isNullOrBlank()) {
                            statusMessage = false to err
                        }
                    }
                },
                enabled = !testing,
            ) {
                Text("บันทึก")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackupProfileManagerSheet(
    profilesConfig: BackupProfilesConfig,
    scheduledProfileId: String,
    scheduleEnabled: Boolean,
    onCreateProfile: (String, Set<BackupCategory>, (ProfileMutationResult) -> Unit) -> Unit,
    onRenameProfile: (String, String, (ProfileMutationResult) -> Unit) -> Unit,
    onUpdateCategories: (String, Set<BackupCategory>, (ProfileMutationResult) -> Unit) -> Unit,
    onDuplicateProfile: (String, (ProfileMutationResult) -> Unit) -> Unit,
    onDeleteProfile: (String, (ProfileMutationResult) -> Unit) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val cs = MaterialTheme.colorScheme
    var feedback by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var editingProfile by remember { mutableStateOf<BackupProfile?>(null) }
    var pendingDelete by remember { mutableStateOf<BackupProfile?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = cs.surface,
        modifier = Modifier.testTag("backup_profile_manager_sheet"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "จัดการโปรไฟล์สำรองข้อมูล",
                    style = MaterialTheme.typography.titleLarge,
                    color = cs.onSurface,
                )
                Button(
                    onClick = {
                        feedback = null
                        showCreateDialog = true
                    },
                    modifier = Modifier.testTag("profile_create_button"),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("สร้าง")
                }
            }

            feedback?.let { (ok, msg) ->
                Surface(
                    shape = RoundedCornerShape(TsRadius.chip),
                    color = if (ok) cs.primaryContainer.copy(alpha = 0.45f) else cs.errorContainer.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (ok) cs.onPrimaryContainer else cs.onErrorContainer,
                        modifier = Modifier.padding(10.dp),
                    )
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(profilesConfig.allProfiles(), key = { it.id }) { profile ->
                    val isScheduled = scheduleEnabled && scheduledProfileId == profile.id
                    Surface(
                        shape = RoundedCornerShape(TsRadius.card),
                        color = cs.surfaceVariant,
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (isScheduled) cs.primary else cs.outline.copy(alpha = 0.3f),
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("profile_row_${profile.id}"),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = profile.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = cs.onSurface,
                                    )
                                    Text(
                                        text = buildString {
                                            append("${profile.categories.size}/${BackupCategory.entries.size} หมวด")
                                            if (profile.isBuiltIn) append(" • โปรไฟล์ระบบ")
                                            if (isScheduled) append(" • ใช้อยู่กับ Auto Backup")
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isScheduled) cs.primary else cs.onSurfaceVariant,
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                            ) {
                                TextButton(
                                    onClick = {
                                        onDuplicateProfile(profile.id) { res ->
                                            feedback = when (res) {
                                                is ProfileMutationResult.Ok -> true to "คัดลอกเป็น '${res.affectedProfile?.name}' แล้ว"
                                                is ProfileMutationResult.Rejected -> false to res.reason
                                            }
                                        }
                                    },
                                ) {
                                    Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("คัดลอก")
                                }
                                if (!profile.isBuiltIn) {
                                    TextButton(
                                        onClick = {
                                            feedback = null
                                            editingProfile = profile
                                        },
                                    ) {
                                        Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("แก้ไข")
                                    }
                                    TextButton(
                                        onClick = { pendingDelete = profile },
                                    ) {
                                        Text("ลบ", color = cs.error)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        BackupCategoryPickerDialog(
            title = "สร้างโปรไฟล์ใหม่",
            initialName = "",
            initialCategories = BackupCategory.ESSENTIAL_SET,
            showNameField = true,
            confirmLabel = "บันทึกโปรไฟล์",
            onDismiss = { showCreateDialog = false },
            onConfirm = { name, cats ->
                onCreateProfile(name, cats) { res ->
                    when (res) {
                        is ProfileMutationResult.Ok -> {
                            showCreateDialog = false
                            feedback = true to "สร้างโปรไฟล์ '${res.affectedProfile?.name}' แล้ว"
                        }
                        is ProfileMutationResult.Rejected -> feedback = false to res.reason
                    }
                }
            },
        )
    }

    editingProfile?.let { profile ->
        BackupCategoryPickerDialog(
            title = "แก้ไขโปรไฟล์",
            initialName = profile.name,
            initialCategories = profile.categories,
            showNameField = true,
            confirmLabel = "อัปเดต",
            onDismiss = { editingProfile = null },
            onConfirm = { newName, cats ->
                onRenameProfile(profile.id, newName) { renameRes ->
                    if (renameRes is ProfileMutationResult.Rejected) {
                        feedback = false to renameRes.reason
                    } else {
                        onUpdateCategories(profile.id, cats) { catRes ->
                            when (catRes) {
                                is ProfileMutationResult.Ok -> {
                                    editingProfile = null
                                    feedback = true to "อัปเดตโปรไฟล์ '$newName' แล้ว"
                                }
                                is ProfileMutationResult.Rejected -> feedback = false to catRes.reason
                            }
                        }
                    }
                }
            },
        )
    }

    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("ลบโปรไฟล์ ${target.name}?") },
            text = { Text("ไฟล์สำรองข้อมูลที่สร้างไปแล้วจะไม่ถูกลบ") },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDelete = null
                        onDeleteProfile(target.id) { res ->
                            feedback = when (res) {
                                is ProfileMutationResult.Ok -> true to "ลบโปรไฟล์ '${target.name}' แล้ว"
                                is ProfileMutationResult.Rejected -> false to res.reason
                            }
                        }
                    },
                ) {
                    Text("ลบ", color = cs.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BackupCategoryPickerDialog(
    title: String,
    initialName: String,
    initialCategories: Set<BackupCategory>,
    showNameField: Boolean = false,
    showSaveAsProfile: Boolean = false,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onSaveAsProfile: (String, Set<BackupCategory>, (ProfileMutationResult) -> Unit) -> Unit = { _, _, _ -> },
    onConfirm: (String, Set<BackupCategory>) -> Unit,
) {
    var name by remember(initialName) { mutableStateOf(initialName) }
    var selected by remember(initialCategories) {
        mutableStateOf(BackupCategory.expandDependencies(initialCategories))
    }
    var inlineError by remember { mutableStateOf<String?>(null) }
    var saveFeedback by remember { mutableStateOf<String?>(null) }
    val cs = MaterialTheme.colorScheme

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 440.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (showNameField || showSaveAsProfile) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = {
                            name = it
                            inlineError = null
                        },
                        label = { Text("ชื่อโปรไฟล์") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(onClick = { selected = BackupCategory.ALL_SET }) { Text("เลือกทั้งหมด") }
                    TextButton(onClick = { selected = BackupCategory.ESSENTIAL_SET }) { Text("Essential") }
                    TextButton(onClick = { selected = emptySet() }) { Text("ล้าง") }
                }
                BackupCategory.entries.forEach { cat ->
                    val checked = cat in selected
                    val requiredBy = selected.filter { other -> cat in other.dependencies }
                    Surface(
                        color = if (checked) cs.primaryContainer.copy(alpha = 0.35f) else cs.surfaceVariant.copy(alpha = 0.5f),
                        shape = RoundedCornerShape(TsRadius.chip),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selected = if (checked) {
                                        BackupCategory.removeWithDependents(selected, cat)
                                    } else {
                                        BackupCategory.expandDependencies(selected + cat)
                                    }
                                    inlineError = null
                                }
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { isNow ->
                                    selected = if (isNow) {
                                        BackupCategory.expandDependencies(selected + cat)
                                    } else {
                                        BackupCategory.removeWithDependents(selected, cat)
                                    }
                                    inlineError = null
                                },
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(cat.label, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    text = if (requiredBy.isNotEmpty()) {
                                        "จำเป็นสำหรับ: ${requiredBy.joinToString { it.label }}"
                                    } else {
                                        cat.description
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (requiredBy.isNotEmpty()) cs.primary else cs.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
                inlineError?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = cs.error)
                }
                saveFeedback?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = cs.primary)
                }
                if (showSaveAsProfile) {
                    OutlinedButton(
                        enabled = selected.isNotEmpty() && name.trim().isNotEmpty(),
                        onClick = {
                            onSaveAsProfile(name.trim(), selected) { res ->
                                when (res) {
                                    is ProfileMutationResult.Ok -> {
                                        saveFeedback = "บันทึกเป็นโปรไฟล์ '${res.affectedProfile?.name}' แล้ว"
                                        inlineError = null
                                    }
                                    is ProfileMutationResult.Rejected -> {
                                        inlineError = res.reason
                                    }
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("บันทึกเป็นโปรไฟล์ใหม่")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = selected.isNotEmpty() && (!showNameField || name.trim().isNotEmpty()),
                onClick = {
                    if (selected.isEmpty()) {
                        inlineError = "กรุณาเลือกอย่างน้อย 1 หมวดข้อมูล"
                    } else if (showNameField && name.trim().isEmpty()) {
                        inlineError = "กรุณาระบุชื่อโปรไฟล์"
                    } else {
                        onConfirm(name.trim(), selected)
                    }
                },
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}

internal fun formatBackupDate(timestampMs: Long): String {
    if (timestampMs <= 0L) return "—"
    return SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault()).format(Date(timestampMs))
}

internal fun formatFileSize(bytes: Long): String {
    if (bytes < 1024L) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
    val mb = kb / 1024.0
    return String.format(Locale.US, "%.2f MB", mb)
}
