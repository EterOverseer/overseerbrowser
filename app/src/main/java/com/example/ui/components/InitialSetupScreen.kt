package com.example.ui.components

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.manga.DirectoryAccessStatus
import com.example.manga.DirectoryHealthSnapshot
import com.example.manga.SystemDirectoryRoleStatus
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.ButtonDefaults
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import com.example.ui.design.LocalReducedMotion
import kotlinx.coroutines.delay
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import com.example.ui.design.TsRadius

@Composable
fun InitialSetupScreen(
    health: DirectoryHealthSnapshot,
    canDismissBack: Boolean,
    initialPreparingCompleted: Boolean = false,
    runtimeReady: Boolean = false,
    bridgeReady: Boolean = false,
    adBlockReady: Boolean = false,
    onEnsureRuntimeStarted: () -> Unit = {},
    onRetryPrepare: () -> Unit = {},
    onPreparingCompleted: () -> Unit = {},
    onChooseRootFolder: () -> Unit,
    onChooseMangaFolder: () -> Unit,
    onChooseConverterPath: () -> Unit,
    onChooseExcluderManga: () -> Unit,
    onNotificationPermissionResult: (Boolean) -> Unit,
    onContinueAllReady: () -> Unit,
    onContinueLimited: () -> Unit,
    onRestoreFromBackup: () -> Unit = {},
    canRestoreFromBackup: Boolean = false,
    autoStartPreparation: Boolean = false,
    onAutoStartPreparationConsumed: () -> Unit = {},
    onOpenNotificationSettings: () -> Unit = {},
) {
    var showPreparing by remember { mutableStateOf(false) }
    var pendingContinueLimited by remember { mutableStateOf(false) }
    var prepareAttempt by remember { mutableIntStateOf(0) }

    val notificationStepComplete = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        health.notificationPermissionGranted

    val startOrFinishContinue: (Boolean) -> Unit = { isLimited ->
        val alreadyAllDone = initialPreparingCompleted && runtimeReady && bridgeReady && adBlockReady
        if (alreadyAllDone || !health.coreLibraryReady) {
            if (isLimited) onContinueLimited() else onContinueAllReady()
        } else {
            pendingContinueLimited = isLimited
            showPreparing = true
            onEnsureRuntimeStarted()
        }
    }

    LaunchedEffect(autoStartPreparation) {
        if (autoStartPreparation) {
            onAutoStartPreparationConsumed()
            startOrFinishContinue(!health.allRequiredReady || !notificationStepComplete)
        }
    }

    if (showPreparing) {
        InitialPreparingScreen(
            folderReady = health.coreLibraryReady,
            runtimeReady = runtimeReady,
            bridgeReady = bridgeReady,
            adBlockReady = adBlockReady,
            attempt = prepareAttempt,
            onRetry = {
                prepareAttempt++
                onRetryPrepare()
                onEnsureRuntimeStarted()
            },
            onSkip = {
                showPreparing = false
                if (pendingContinueLimited) onContinueLimited() else onContinueAllReady()
            },
            onAllReady = {
                onPreparingCompleted()
                showPreparing = false
                if (pendingContinueLimited) onContinueLimited() else onContinueAllReady()
            },
        )
        return
    }

    BackHandler(enabled = canDismissBack) {
        if (health.allRequiredReady) {
            onContinueAllReady()
        } else {
            onContinueLimited()
        }
    }

    val showSingleRootFolderPicker = !health.mangaFolder.isConfigured &&
        !health.cbzConverterPath.isConfigured && !health.excluderManga.isConfigured
    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        onNotificationPermissionResult(granted)
    }

    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = Modifier
            .fillMaxSize()
            .testTag("initial_setup_screen"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing),
        ) {
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .weight(1f)
                    .widthIn(max = 600.dp)
                    .align(Alignment.CenterHorizontally)
                    .fillMaxWidth(),
            ) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                shape = RoundedCornerShape(TsRadius.chip),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.size(44.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Shield,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(10.dp),
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = stringResource(R.string.setup_title),
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (health.anyConfiguredNeedsReconnection) {
                                stringResource(R.string.setup_reconnect_subtitle)
                            } else {
                                stringResource(R.string.setup_subtitle)
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                // First-run order is intentional: the user must handle the notification
                // permission step before any storage-folder picker is offered.
                if (notificationStepComplete) {
                    if (showSingleRootFolderPicker) {
                        item {
                            SetupRootFolderCard(onPick = onChooseRootFolder)
                        }
                    } else {
                        item {
                            SetupDirectoryRoleCard(
                                role = health.mangaFolder,
                                description = stringResource(R.string.settings_manga_folder_desc),
                                onPick = onChooseMangaFolder,
                                testTagPrefix = "setup_manga_folder",
                            )
                        }

                        item {
                            SetupDirectoryRoleCard(
                                role = health.cbzConverterPath,
                                description = stringResource(R.string.settings_converter_output_desc),
                                onPick = onChooseConverterPath,
                                testTagPrefix = "setup_converter_path",
                            )
                        }

                        item {
                            SetupDirectoryRoleCard(
                                role = health.excluderManga,
                                description = stringResource(R.string.settings_excluder_manga_desc),
                                onPick = onChooseExcluderManga,
                                testTagPrefix = "setup_excluder_manga",
                            )
                        }
                    }
                }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(TsRadius.card),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(
                                1.dp,
                                if (health.notificationPermissionGranted) {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                                } else {
                                    MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                                },
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("setup_notification_card"),
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = if (health.notificationPermissionGranted) {
                                            Icons.Rounded.CheckCircle
                                        } else {
                                            Icons.Rounded.NotificationsActive
                                        },
                                        contentDescription = null,
                                        tint = if (health.notificationPermissionGranted) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.secondary
                                        },
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = stringResource(R.string.setup_notifications_title),
                                        style = MaterialTheme.typography.titleMedium,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                Text(
                                    text = stringResource(R.string.setup_notifications_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                if (health.notificationPermissionGranted) {
                                    Text(
                                        text = stringResource(R.string.setup_notifications_granted),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                } else {
                                    Text(
                                        text = stringResource(R.string.setup_notifications_denied_note),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Button(
                                            onClick = {
                                                notificationLauncher.launch(
                                                    Manifest.permission.POST_NOTIFICATIONS,
                                                )
                                            },
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .testTag("setup_grant_notification_button"),
                                        ) {
                                            Text(stringResource(R.string.setup_notifications_grant_button))
                                        }
                                        androidx.compose.material3.TextButton(
                                            onClick = onOpenNotificationSettings,
                                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                            modifier = Modifier
                                                .heightIn(min = 32.dp)
                                                .testTag("setup_open_notification_settings_button"),
                                        ) {
                                            Text(
                                                text = "ตั้งค่า Android",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))

            Column(
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .align(Alignment.CenterHorizontally)
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (!health.coreLibraryReady) {
                    Text(
                        text = stringResource(R.string.setup_required_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                } else if (!health.isExcluderReady) {
                    Text(
                        text = stringResource(R.string.excluder_manga_required_notice),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }

                if (health.allRequiredReady && notificationStepComplete) {
                    Button(
                        onClick = { startOrFinishContinue(false) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("setup_continue_button"),
                    ) {
                        Text(stringResource(R.string.setup_continue_button))
                    }
                } else {
                    Button(
                        onClick = { startOrFinishContinue(true) },
                        enabled = health.coreLibraryReady && notificationStepComplete,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("setup_continue_limited_button"),
                    ) {
                        Text(stringResource(R.string.setup_continue_limited_button))
                    }
                }
                OutlinedButton(
                    onClick = onRestoreFromBackup,
                    enabled = canRestoreFromBackup && notificationStepComplete,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("setup_restore_backup_button"),
                ) {
                    Text(stringResource(R.string.setup_restore_from_backup))
                }
            }
        }
    }
}

@Composable
private fun SetupRootFolderCard(
    onPick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(TsRadius.card),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("setup_root_folder_card"),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.FolderOpen,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.setup_root_folder_title),
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            Text(
                text = stringResource(R.string.setup_root_folder_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(
                onClick = onPick,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("setup_root_folder_button"),
            ) {
                Icon(Icons.Rounded.FolderOpen, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.setup_root_folder_button))
            }
        }
    }
}

@Composable
private fun SetupDirectoryRoleCard(
    role: SystemDirectoryRoleStatus,
    description: String,
    onPick: () -> Unit,
    testTagPrefix: String,
) {
    val isGranted = role.accessStatus == DirectoryAccessStatus.ACCESS_GRANTED
    val needsReconnect = role.accessStatus == DirectoryAccessStatus.NEEDS_RECONNECTION

    Surface(
        shape = RoundedCornerShape(TsRadius.card),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(
            width = 1.dp,
            color = when {
                isGranted -> MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                needsReconnect -> MaterialTheme.colorScheme.error.copy(alpha = 0.7f)
                else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
            },
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("${testTagPrefix}_card"),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = when {
                        isGranted -> Icons.Rounded.CheckCircle
                        needsReconnect -> Icons.Rounded.WarningAmber
                        else -> Icons.Rounded.FolderOpen
                    },
                    contentDescription = null,
                    tint = when {
                        isGranted -> MaterialTheme.colorScheme.primary
                        needsReconnect -> MaterialTheme.colorScheme.error
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = role.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(modifier = Modifier.width(8.dp))
                val badgeText = when (role.accessStatus) {
                    DirectoryAccessStatus.ACCESS_GRANTED ->
                        stringResource(R.string.dir_status_access_granted)
                    DirectoryAccessStatus.NEEDS_RECONNECTION ->
                        stringResource(R.string.dir_status_needs_reconnection)
                    DirectoryAccessStatus.ACCESS_MISSING ->
                        stringResource(R.string.dir_status_access_missing)
                }
                val badgeContainer = when (role.accessStatus) {
                    DirectoryAccessStatus.ACCESS_GRANTED -> MaterialTheme.colorScheme.primaryContainer
                    DirectoryAccessStatus.NEEDS_RECONNECTION -> MaterialTheme.colorScheme.errorContainer
                    DirectoryAccessStatus.ACCESS_MISSING -> MaterialTheme.colorScheme.surface
                }
                val badgeContent = when (role.accessStatus) {
                    DirectoryAccessStatus.ACCESS_GRANTED -> MaterialTheme.colorScheme.onPrimaryContainer
                    DirectoryAccessStatus.NEEDS_RECONNECTION -> MaterialTheme.colorScheme.onErrorContainer
                    DirectoryAccessStatus.ACCESS_MISSING -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                Surface(
                    shape = RoundedCornerShape(TsRadius.chip),
                    color = badgeContainer,
                    modifier = Modifier.testTag("${testTagPrefix}_status_badge"),
                ) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall,
                        color = badgeContent,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }

            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (role.isConfigured) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(TsRadius.chip),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                    ) {
                        Text(
                            text = stringResource(R.string.dir_status_configured),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                    if (role.folderDisplayHint.isNotBlank()) {
                        Text(
                            text = role.folderDisplayHint,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            OutlinedButton(
                onClick = onPick,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("${testTagPrefix}_choose_button"),
            ) {
                Text(
                    text = stringResource(
                        if (needsReconnect) {
                            R.string.setup_reconnect_folder_button
                        } else {
                            R.string.setup_choose_folder_button
                        },
                    ),
                )
            }
        }
    }
}

@Composable
private fun InitialPreparingScreen(
    folderReady: Boolean,
    runtimeReady: Boolean,
    bridgeReady: Boolean,
    adBlockReady: Boolean,
    attempt: Int,
    onRetry: () -> Unit,
    onSkip: () -> Unit,
    onAllReady: () -> Unit,
) {
    val reducedMotion = LocalReducedMotion.current
    val cs = MaterialTheme.colorScheme
    val steps = listOf(
        "ตรวจโฟลเดอร์ที่เลือก" to folderReady,
        "เปิดเครื่องมือแสดงผลเว็บ" to runtimeReady,
        "ติดตั้งตัวช่วยภายในแอป" to bridgeReady,
        "ติดตั้งตัวบล็อกโฆษณา" to adBlockReady,
    )
    val completedCount = steps.count { it.second }
    val allReady = completedCount == steps.size
    val activeStepIndex = steps.indexOfFirst { !it.second }.let { if (it == -1) steps.size else it + 1 }

    var timedOut by remember(attempt) { mutableStateOf(false) }

    LaunchedEffect(attempt, allReady) {
        if (allReady) {
            timedOut = false
            delay(if (reducedMotion) 250L else 600L)
            onAllReady()
        } else {
            timedOut = false
            delay(30_000L)
            timedOut = true
        }
    }

    val ringTransition = rememberInfiniteTransition(label = "preparing_rings")
    val ringAngle by if (!reducedMotion && !allReady) {
        ringTransition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 12_000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "preparing_ring_angle",
        )
    } else {
        remember { mutableStateOf(0f) }
    }
    // A moving highlight makes the current step visibly active without inventing progress.
    val shimmerPhase by if (!reducedMotion && !allReady) {
        ringTransition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1_350, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "initial_setup_progress_shimmer",
        )
    } else {
        remember { mutableStateOf(0f) }
    }

    Surface(
        color = cs.background,
        modifier = Modifier
            .fillMaxSize()
            .testTag("initial_preparing_screen"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(136.dp),
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    rotate(degrees = ringAngle) {
                        drawCircle(
                            color = cs.primary.copy(alpha = 0.65f),
                            radius = size.minDimension * 0.46f,
                            style = Stroke(
                                width = 2.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(20f, 12f, 4f, 10f), 0f),
                                cap = StrokeCap.Round,
                            ),
                        )
                    }
                    drawCircle(
                        color = cs.outlineVariant,
                        radius = size.minDimension * 0.37f,
                        style = Stroke(width = 1.dp.toPx()),
                    )
                }
                Image(
                    painter = painterResource(R.drawable.trueseekr_brand_logo),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(84.dp)
                        .clip(CircleShape),
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            Text(
                text = if (allReady) "พร้อมใช้งาน ✓" else "กำลังเตรียมแอปให้พร้อม",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = if (allReady) cs.primary else cs.onBackground,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "ทำครั้งแรกครั้งเดียว ครั้งต่อไปเข้าแอปได้เลย",
                style = MaterialTheme.typography.bodyMedium,
                color = cs.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )

            Spacer(modifier = Modifier.height(22.dp))

            // 4-segment progress bar (real completion only)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 360.dp)
                    .testTag("initial_setup_progress_track"),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                steps.forEachIndexed { index, (_, done) ->
                    val segmentProgress by androidx.compose.animation.core.animateFloatAsState(
                        targetValue = if (done) 1f else 0f,
                        animationSpec = tween(
                            durationMillis = if (reducedMotion) 0 else 420,
                            easing = androidx.compose.animation.core.FastOutSlowInEasing,
                        ),
                        label = "initial_setup_segment_$index",
                    )
                    val isActiveSegment = !done && index == activeStepIndex - 1
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(6.dp)
                            .clip(CircleShape)
                            .background(cs.outlineVariant),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(segmentProgress)
                                .height(6.dp)
                                .clip(CircleShape)
                                .background(cs.primary),
                        )
                        if (isActiveSegment && !reducedMotion) {
                            Canvas(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .testTag("initial_setup_active_segment_shimmer"),
                            ) {
                                val bandWidth = size.width * 0.34f
                                val bandStart = (size.width + bandWidth) * shimmerPhase - bandWidth
                                drawRect(
                                    brush = Brush.horizontalGradient(
                                        colorStops = arrayOf(
                                            0f to Color.Transparent,
                                            0.28f to cs.primary.copy(alpha = 0.12f),
                                            0.5f to cs.primary.copy(alpha = 0.72f),
                                            0.72f to cs.primary.copy(alpha = 0.12f),
                                            1f to Color.Transparent,
                                        ),
                                        startX = bandStart,
                                        endX = bandStart + bandWidth,
                                    ),
                                    size = size,
                                )
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = if (allReady) "พร้อมใช้งาน ✓" else "ขั้นที่ $activeStepIndex จาก 4",
                style = MaterialTheme.typography.labelMedium,
                color = cs.onSurfaceVariant,
            )

            Spacer(modifier = Modifier.height(22.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 340.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                steps.forEachIndexed { idx, (label, done) ->
                    val isCurrent = !done && (idx == 0 || steps[idx - 1].second)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.size(20.dp),
                        ) {
                            when {
                                done -> Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = cs.primary,
                                    modifier = Modifier.size(18.dp),
                                )
                                isCurrent -> Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    tint = cs.primary,
                                    modifier = Modifier.size(18.dp),
                                )
                                else -> Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(cs.onSurfaceVariant.copy(alpha = 0.45f)),
                                )
                            }
                        }
                        Text(
                            text = label,
                            style = MaterialTheme.typography.bodyMedium,
                            color = when {
                                done || isCurrent -> cs.onBackground
                                else -> cs.onSurfaceVariant.copy(alpha = 0.7f)
                            },
                            fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal,
                        )
                    }
                }
            }

            if (timedOut && !allReady) {
                Spacer(modifier = Modifier.height(28.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 340.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = onSkip,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("preparing_skip_button"),
                    ) {
                        Text("ข้ามไปก่อน")
                    }
                    Button(
                        onClick = onRetry,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = cs.primary,
                            contentColor = cs.onPrimary,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("preparing_retry_button"),
                    ) {
                        Text("ลองอีกครั้ง")
                    }
                }
            }
        }
    }
}
