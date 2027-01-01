package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.times
import androidx.compose.ui.zIndex
import com.example.R
import com.example.data.backup.BackupCategory
import com.example.data.backup.BackupDestinationType
import com.example.data.backup.BackupExtensionRecord
import com.example.data.backup.BackupFileItem
import com.example.data.backup.BackupProfile
import com.example.data.backup.BackupProfilesConfig
import com.example.data.backup.BackupScheduleConfig
import com.example.data.backup.BackupScheduleFrequency
import com.example.data.backup.SmbStorageConfig
import com.example.ui.design.LocalReducedMotion
import com.example.ui.design.TsRadius
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import java.util.Locale

/**
 * Bundled state and callbacks for the Backup ("สำรองข้อมูล") screen inside Settings > Data.
 */
@androidx.compose.runtime.Immutable
data class BackupSectionBindings(
    val scheduleConfig: BackupScheduleConfig,
    val backupFiles: List<BackupFileItem>,
    val needsRootFolder: Boolean,
    val busy: Boolean,
    val extensionsToReinstall: List<BackupExtensionRecord>,
    val onScheduleChange: (BackupScheduleConfig) -> Unit,
    val onPickRootFolder: () -> Unit,
    val onOpenManagements: () -> Unit,
    val onOpenStorageManagement: () -> Unit,
    val onReinstallExtension: (BackupExtensionRecord) -> Unit,
    val onDismissExtension: (String) -> Unit,
    val onShowMinCapMessage: (String) -> Unit,
    val profilesConfig: BackupProfilesConfig = BackupProfilesConfig(),
    val activeProfileId: String = BackupProfile.FULL_ID,
    val smbStorageConfig: SmbStorageConfig = SmbStorageConfig(),
    val onSelectActiveProfile: (String) -> Unit = {},
    val onOpenProfileManager: () -> Unit = {},
    val onSelectDestination: (BackupDestinationType, String) -> Unit = { _, _ -> },
)

/**
 * "สำรองข้อมูล" screen placed inside Settings > Data.
 * Uses MaterialTheme.colorScheme exclusively so it renders cleanly on AMOLED black + Amber.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BackupSettingsSection(
    scheduleConfig: BackupScheduleConfig,
    backupFiles: List<BackupFileItem>,
    needsRootFolder: Boolean,
    busy: Boolean,
    extensionsToReinstall: List<BackupExtensionRecord>,
    onScheduleChange: (BackupScheduleConfig) -> Unit,
    onPickRootFolder: () -> Unit,
    onOpenManagements: () -> Unit,
    onOpenStorageManagement: () -> Unit,
    onReinstallExtension: (BackupExtensionRecord) -> Unit,
    onDismissExtension: (String) -> Unit,
    onShowMinCapMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
    profilesConfig: BackupProfilesConfig = BackupProfilesConfig(),
    activeProfileId: String = BackupProfile.FULL_ID,
    smbStorageConfig: SmbStorageConfig = SmbStorageConfig(),
    onSelectActiveProfile: (String) -> Unit = {},
    onOpenProfileManager: () -> Unit = {},
    onSelectDestination: (BackupDestinationType, String) -> Unit = { _, _ -> },
) {
    val cs = MaterialTheme.colorScheme
    val reducedMotion = LocalReducedMotion.current
    val minCapMessage = stringResource(R.string.backup_screen_max_cap_min)
    var showMinCapHint by remember { mutableStateOf(false) }

    LaunchedEffect(showMinCapHint) {
        if (showMinCapHint) {
            delay(2200L)
            showMinCapHint = false
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("backup_settings_screen"),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Vault Card — up to 5 stacked cards (newest on top, dashed empty slots, oldest-over-cap marked "ลบรอบหน้า")
        BackupVaultCard(
            files = backupFiles,
            maxCap = scheduleConfig.maxCap,
            scheduleConfig = scheduleConfig,
            onToggleEnabled = { enabled ->
                onScheduleChange(scheduleConfig.copy(enabled = enabled))
            },
        )

        if (needsRootFolder) {
            Surface(
                shape = RoundedCornerShape(TsRadius.card),
                color = cs.errorContainer.copy(alpha = 0.55f),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("backup_folder_missing_banner"),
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
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("backup_pick_root_folder_button"),
                    ) {
                        Text(stringResource(R.string.backup_screen_storage_pick_folder))
                    }
                }
            }
        }

        // 1 · ทุก — Segmented วัน / สัปดาห์ / เดือน with sliding pill
        Surface(
            shape = RoundedCornerShape(TsRadius.card),
            color = cs.surfaceVariant,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = stringResource(R.string.backup_screen_step_freq),
                    style = MaterialTheme.typography.titleSmall,
                    color = cs.onSurface,
                )
                FrequencySegmentedControl(
                    selected = scheduleConfig.frequency,
                    reducedMotion = reducedMotion,
                    onSelect = { freq -> onScheduleChange(scheduleConfig.copy(frequency = freq)) },
                )

                AnimatedVisibility(visible = scheduleConfig.frequency == BackupScheduleFrequency.WEEKLY) {
                    val weekdayLabels = listOf(
                        1 to stringResource(R.string.backup_screen_weekday_mon),
                        2 to stringResource(R.string.backup_screen_weekday_tue),
                        3 to stringResource(R.string.backup_screen_weekday_wed),
                        4 to stringResource(R.string.backup_screen_weekday_thu),
                        5 to stringResource(R.string.backup_screen_weekday_fri),
                        6 to stringResource(R.string.backup_screen_weekday_sat),
                        7 to stringResource(R.string.backup_screen_weekday_sun),
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        weekdayLabels.forEach { (dayNum, label) ->
                            FilterChip(
                                selected = scheduleConfig.weekday == dayNum,
                                onClick = { onScheduleChange(scheduleConfig.copy(weekday = dayNum)) },
                                label = { Text(label) },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("backup_weekday_chip_$dayNum"),
                            )
                        }
                    }
                }

                AnimatedVisibility(visible = scheduleConfig.frequency == BackupScheduleFrequency.MONTHLY) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = stringResource(R.string.backup_screen_month_day_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            (1..31).forEach { day ->
                                FilterChip(
                                    selected = scheduleConfig.monthDay == day,
                                    onClick = { onScheduleChange(scheduleConfig.copy(monthDay = day)) },
                                    label = { Text(day.toString()) },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("backup_monthday_chip_$day"),
                                )
                            }
                        }
                    }
                }
            }
        }

        // 2 · เวลา (two snapping wheel pickers) beside 3 · Max Cap (− number +)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(TsRadius.card),
                color = cs.surfaceVariant,
                modifier = Modifier.weight(1.1f),
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = stringResource(R.string.backup_screen_step_time),
                        style = MaterialTheme.typography.titleSmall,
                        color = cs.onSurface,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SnappingNumberWheel(
                            count = 24,
                            selected = scheduleConfig.hour,
                            onSelected = { h -> onScheduleChange(scheduleConfig.copy(hour = h)) },
                            testTag = "backup_time_hour_wheel",
                        )
                        Text(
                            text = ":",
                            style = MaterialTheme.typography.titleLarge,
                            color = cs.primary,
                            modifier = Modifier.padding(horizontal = 6.dp),
                        )
                        SnappingNumberWheel(
                            count = 60,
                            selected = scheduleConfig.minute,
                            onSelected = { m -> onScheduleChange(scheduleConfig.copy(minute = m)) },
                            testTag = "backup_time_minute_wheel",
                        )
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(TsRadius.card),
                color = cs.surfaceVariant,
                modifier = Modifier.weight(0.9f),
            ) {
                Column(
                    modifier = Modifier
                        .padding(12.dp)
                        .heightIn(min = 148.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = stringResource(R.string.backup_screen_step_cap),
                        style = MaterialTheme.typography.titleSmall,
                        color = cs.onSurface,
                        modifier = Modifier.align(Alignment.Start),
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        IconButton(
                            onClick = {
                                if (scheduleConfig.maxCap <= BackupScheduleConfig.MIN_MAX_CAP) {
                                    showMinCapHint = true
                                    onShowMinCapMessage(minCapMessage)
                                } else {
                                    onScheduleChange(scheduleConfig.copy(maxCap = scheduleConfig.maxCap - 1))
                                }
                            },
                            modifier = Modifier.testTag("backup_max_cap_minus_button"),
                        ) {
                            Icon(Icons.Rounded.Remove, contentDescription = "Decrease Max Cap")
                        }
                        Text(
                            text = scheduleConfig.maxCap.toString(),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = cs.primary,
                            modifier = Modifier.testTag("backup_max_cap_value"),
                        )
                        IconButton(
                            onClick = {
                                if (scheduleConfig.maxCap < BackupScheduleConfig.MAX_MAX_CAP) {
                                    onScheduleChange(scheduleConfig.copy(maxCap = scheduleConfig.maxCap + 1))
                                }
                            },
                            enabled = scheduleConfig.maxCap < BackupScheduleConfig.MAX_MAX_CAP,
                            modifier = Modifier.testTag("backup_max_cap_plus_button"),
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "Increase Max Cap")
                        }
                    }
                    Text(
                        text = if (showMinCapHint) minCapMessage else "${BackupScheduleConfig.MIN_MAX_CAP}–${BackupScheduleConfig.MAX_MAX_CAP}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (showMinCapHint) cs.primary else cs.onSurfaceVariant,
                    )
                }
            }
        }

        // Backup Profile Selector (Manual & Scheduled)
        Surface(
            shape = RoundedCornerShape(TsRadius.card),
            color = cs.surfaceVariant,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("backup_profiles_card"),
        ) {
            val allProfiles = profilesConfig.allProfiles()
            val activeProfile = profilesConfig.resolve(activeProfileId)
            val scheduledProfile = profilesConfig.resolve(scheduleConfig.profileId)
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "โปรไฟล์การสำรองข้อมูล",
                        style = MaterialTheme.typography.titleSmall,
                        color = cs.onSurface,
                    )
                    TextButton(
                        onClick = onOpenProfileManager,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("backup_manage_profiles_button"),
                    ) {
                        Text("จัดการโปรไฟล์")
                    }
                }
                Text(
                    text = "Manual: ${activeProfile.name} (${activeProfile.categories.size}/${BackupCategory.entries.size} หมวด)",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    allProfiles.forEach { profile ->
                        FilterChip(
                            selected = activeProfile.id == profile.id,
                            onClick = { onSelectActiveProfile(profile.id) },
                            label = { Text(profile.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("backup_manual_profile_chip_${profile.id}"),
                        )
                    }
                }
                HorizontalDivider(color = cs.outline.copy(alpha = 0.25f))
                Text(
                    text = "Scheduled Auto Backup: ${scheduledProfile.name}",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    allProfiles.forEach { profile ->
                        FilterChip(
                            selected = scheduledProfile.id == profile.id,
                            onClick = { onScheduleChange(scheduleConfig.copy(profileId = profile.id)) },
                            label = { Text(profile.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("backup_sched_profile_chip_${profile.id}"),
                        )
                    }
                }
            }
        }

        // 4 · Storage — Local or SMB (enabled when server configured)
        Surface(
            shape = RoundedCornerShape(TsRadius.card),
            color = cs.surfaceVariant,
            modifier = Modifier.fillMaxWidth(),
        ) {
            val selectedSmb = smbStorageConfig.selectedServer()
            val isSmbSelected = scheduleConfig.destinationType == BackupDestinationType.SMB && selectedSmb != null
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(R.string.backup_screen_step_storage),
                    style = MaterialTheme.typography.titleSmall,
                    color = cs.onSurface,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    FilterChip(
                        selected = !isSmbSelected,
                        onClick = { onSelectDestination(BackupDestinationType.LOCAL, "") },
                        leadingIcon = {
                            Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        label = { Text(stringResource(R.string.backup_screen_storage_local)) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("backup_storage_chip_local"),
                    )
                    FilterChip(
                        selected = isSmbSelected,
                        enabled = true,
                        onClick = {
                            if (selectedSmb != null) {
                                onSelectDestination(BackupDestinationType.SMB, selectedSmb.id)
                            } else {
                                onOpenStorageManagement()
                            }
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = if (selectedSmb != null) Icons.Rounded.Storage else Icons.Rounded.CloudOff,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                        },
                        label = {
                            Text(
                                text = if (selectedSmb != null) {
                                    "SMB: ${selectedSmb.effectiveDisplayName()}"
                                } else {
                                    "${stringResource(R.string.backup_screen_storage_smb)} (ตั้งค่า)"
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("backup_storage_chip_smb"),
                    )
                }
                if (isSmbSelected && selectedSmb != null) {
                    Text(
                        text = "ปลายทาง: smb://${selectedSmb.host}:${selectedSmb.port}/${selectedSmb.shareName}/${selectedSmb.normalizedRemotePath()}".trimEnd('/'),
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                } else if (selectedSmb == null) {
                    Text(
                        text = "แตะ SMB เพื่อเพิ่มเซิร์ฟเวอร์ NAS / SMB2-3",
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.onSurfaceVariant,
                    )
                }
            }
        }

        // Backup Managements button
        Button(
            onClick = onOpenManagements,
            enabled = !busy,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("backup_managements_button"),
        ) {
            Text(stringResource(R.string.backup_screen_managements_button))
        }

        // Storage Management row
        Surface(
            shape = RoundedCornerShape(TsRadius.card),
            color = cs.surfaceVariant,
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpenStorageManagement)
                .testTag("backup_storage_management_row"),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(Icons.Rounded.Storage, contentDescription = null, tint = cs.primary)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.backup_screen_storage_management_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = cs.onSurface,
                    )
                    Text(
                        text = stringResource(R.string.backup_screen_storage_management_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                    )
                }
                Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = cs.onSurfaceVariant)
            }
        }

        // Extensions to reinstall (shown only after restore when missing extensions exist)
        if (extensionsToReinstall.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(TsRadius.card),
                color = cs.surfaceVariant,
                border = BorderStroke(1.dp, cs.primary.copy(alpha = 0.55f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("extensions_to_reinstall_section"),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = stringResource(R.string.backup_screen_extensions_reinstall_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = cs.primary,
                    )
                    Text(
                        text = stringResource(R.string.backup_screen_extensions_reinstall_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                    )
                    extensionsToReinstall.forEach { ext ->
                        HorizontalDivider(color = cs.outline.copy(alpha = 0.25f))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Rounded.Extension, contentDescription = null, tint = cs.onSurfaceVariant)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = ext.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = cs.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (ext.version.isNotBlank()) {
                                    Text(
                                        text = "v${ext.version} • ${ext.source}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = cs.onSurfaceVariant,
                                    )
                                }
                            }
                            OutlinedButton(
                                onClick = { onReinstallExtension(ext) },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("reinstall_extension_button_${ext.id}"),
                            ) {
                                Text(stringResource(R.string.backup_screen_extensions_reinstall_action))
                            }
                            IconButton(
                                onClick = { onDismissExtension(ext.id) },
                                modifier = Modifier.testTag("dismiss_extension_button_${ext.id}"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = stringResource(R.string.backup_screen_extensions_reinstall_dismiss),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BackupVaultCard(
    files: List<BackupFileItem>,
    maxCap: Int,
    scheduleConfig: BackupScheduleConfig,
    onToggleEnabled: (Boolean) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val visibleCount = 5
    val displayFiles = files.take(visibleCount)
    val deleteNextIndex = if (files.size >= maxCap && displayFiles.isNotEmpty()) {
        (maxCap - 1).coerceAtMost(displayFiles.lastIndex)
    } else {
        -1
    }
    val nextRunText = remember(scheduleConfig) {
        if (!scheduleConfig.enabled) {
            null
        } else {
            formatBackupDate(scheduleConfig.computeNextRunMs(System.currentTimeMillis()))
        }
    }

    Surface(
        shape = RoundedCornerShape(TsRadius.card),
        color = cs.surfaceVariant,
        border = BorderStroke(1.dp, cs.outline.copy(alpha = 0.35f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("backup_vault_card"),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Stacked cards area (up to 5 slots, empty slots dashed)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp),
                contentAlignment = Alignment.TopCenter,
            ) {
                for (slot in (visibleCount - 1) downTo 0) {
                    val file = displayFiles.getOrNull(slot)
                    val isDeleteNext = (slot == deleteNextIndex)
                    val cardScale = 1f - slot * 0.055f
                    val yOffset = slot * 16.dp
                    val cardAlpha = (1f - slot * 0.16f).coerceAtLeast(0.32f)
                    val outlineColor = cs.outline.copy(alpha = 0.45f)

                    if (file != null) {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = cs.surface,
                            border = BorderStroke(
                                width = if (slot == 0) 1.5.dp else 1.dp,
                                color = when {
                                    isDeleteNext -> cs.error.copy(alpha = 0.85f)
                                    slot == 0 -> cs.primary.copy(alpha = 0.8f)
                                    else -> cs.outline.copy(alpha = 0.4f)
                                },
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(64.dp)
                                .offset(y = yOffset)
                                .zIndex((visibleCount - slot).toFloat())
                                .graphicsLayer {
                                    scaleX = cardScale
                                    alpha = cardAlpha
                                },
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = formatBackupDate(file.createdAtMs),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = cs.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = formatFileSize(file.sizeBytes),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = cs.onSurfaceVariant,
                                    )
                                }
                                if (isDeleteNext) {
                                    Surface(
                                        shape = RoundedCornerShape(TsRadius.chip),
                                        color = cs.errorContainer,
                                    ) {
                                        Text(
                                            text = stringResource(R.string.backup_screen_delete_next),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = cs.onErrorContainer,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                        )
                                    }
                                } else {
                                    Text(
                                        text = stringResource(
                                            if (file.isAuto) {
                                                R.string.backup_screen_auto_badge
                                            } else {
                                                R.string.backup_screen_manual_badge
                                            },
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = cs.primary,
                                    )
                                }
                            }
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(64.dp)
                                .offset(y = yOffset)
                                .zIndex((visibleCount - slot).toFloat())
                                .graphicsLayer {
                                    scaleX = cardScale
                                    alpha = cardAlpha
                                }
                                .drawBehind {
                                    drawRoundRect(
                                        color = outlineColor,
                                        cornerRadius = CornerRadius(18.dp.toPx(), 18.dp.toPx()),
                                        style = Stroke(
                                            width = 1.2.dp.toPx(),
                                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f), 0f),
                                        ),
                                    )
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (slot == 0) {
                                Text(
                                    text = stringResource(R.string.backup_screen_empty_slot),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = cs.onSurfaceVariant.copy(alpha = 0.7f),
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = cs.outline.copy(alpha = 0.25f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = if (nextRunText != null) {
                        stringResource(R.string.backup_screen_next_run, nextRunText)
                    } else {
                        stringResource(R.string.backup_screen_schedule_off)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (nextRunText != null) cs.onSurface else cs.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                Switch(
                    checked = scheduleConfig.enabled,
                    onCheckedChange = onToggleEnabled,
                    modifier = Modifier.testTag("backup_schedule_switch"),
                )
            }
        }
    }
}

@Composable
private fun FrequencySegmentedControl(
    selected: BackupScheduleFrequency,
    reducedMotion: Boolean,
    onSelect: (BackupScheduleFrequency) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val options = listOf(
        BackupScheduleFrequency.DAILY to stringResource(R.string.backup_screen_freq_daily),
        BackupScheduleFrequency.WEEKLY to stringResource(R.string.backup_screen_freq_weekly),
        BackupScheduleFrequency.MONTHLY to stringResource(R.string.backup_screen_freq_monthly),
    )
    val selectedIndex = options.indexOfFirst { it.first == selected }.coerceAtLeast(0)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(RoundedCornerShape(100.dp))
            .background(cs.surface),
    ) {
        val segmentWidth = (maxWidth - 8.dp) / options.size
        val pillOffset by animateDpAsState(
            targetValue = 4.dp + segmentWidth * selectedIndex,
            animationSpec = if (reducedMotion) {
                spring(stiffness = Spring.StiffnessHigh)
            } else {
                spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)
            },
            label = "freq_pill",
        )
        Box(
            modifier = Modifier
                .padding(vertical = 4.dp)
                .offset(x = pillOffset)
                .width(segmentWidth)
                .height(40.dp)
                .clip(RoundedCornerShape(100.dp))
                .background(cs.primary),
        )
        Row(modifier = Modifier.fillMaxWidth()) {
            options.forEach { (freq, label) ->
                val isSelected = freq == selected
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(RoundedCornerShape(100.dp))
                        .clickable { onSelect(freq) }
                        .testTag("backup_freq_segment_${freq.id}"),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected) cs.onPrimary else cs.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun SnappingNumberWheel(
    count: Int,
    selected: Int,
    onSelected: (Int) -> Unit,
    testTag: String,
) {
    val cs = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val safeSelected = selected.coerceIn(0, (count - 1).coerceAtLeast(0))
    val itemHeight = 36.dp
    val state = rememberLazyListState(initialFirstVisibleItemIndex = safeSelected)
    val snap = rememberSnapFlingBehavior(lazyListState = state)

    LaunchedEffect(safeSelected) {
        if (!state.isScrollInProgress && state.firstVisibleItemIndex != safeSelected) {
            state.scrollToItem(safeSelected)
        }
    }

    LaunchedEffect(state) {
        snapshotFlow { state.firstVisibleItemIndex }
            .distinctUntilChanged()
            .drop(1)
            .collect { idx ->
                val clamped = idx.coerceIn(0, count - 1)
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onSelected(clamped)
            }
    }

    val activeIndex by remember {
        derivedStateOf { state.firstVisibleItemIndex.coerceIn(0, count - 1) }
    }

    Box(
        modifier = Modifier
            .width(56.dp)
            .height(itemHeight * 3)
            .clip(RoundedCornerShape(12.dp))
            .background(cs.surface)
            .testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(itemHeight)
                .background(cs.primary.copy(alpha = 0.16f)),
        )
        LazyColumn(
            state = state,
            flingBehavior = snap,
            contentPadding = PaddingValues(vertical = itemHeight),
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth(),
        ) {
            itemsIndexed((0 until count).toList()) { _, value ->
                val isCenter = value == activeIndex
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(itemHeight),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = String.format(Locale.US, "%02d", value),
                        style = if (isCenter) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodySmall,
                        fontWeight = if (isCenter) FontWeight.Bold else FontWeight.Normal,
                        color = if (isCenter) cs.primary else cs.onSurfaceVariant.copy(alpha = 0.55f),
                    )
                }
            }
        }
    }
}
