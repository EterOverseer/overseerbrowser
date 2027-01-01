package com.example.ui.components

import android.Manifest
import android.app.Activity
import android.graphics.Bitmap
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.TrueSeekrApplication
import com.example.data.backup.BackupCategory
import com.example.data.backup.BackupDestinationType
import com.example.data.backup.BackupFileItem
import com.example.data.backup.BackupRunResult
import com.example.data.backup.ImportMode
import com.example.ui.BrowserViewModel
import com.example.ui.design.LocalReducedMotion
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Owns backup management/storage/profile sheet visibility, manual backup animation, and restore loading.
 * Enforces single authoritative snackbar feedback after restore (no duplicate error alerts).
 */
class BackupHostController internal constructor(
    private val activity: Activity?,
    private val viewModel: BrowserViewModel,
    private val snackbarHostState: SnackbarHostState,
    private val scope: kotlinx.coroutines.CoroutineScope,
    private val reducedMotionProvider: () -> Boolean,
    private val backupSavedOkFormat: String,
    private val backupSavedFailedFormat: String,
    private val restoreFailedFallback: String,
) {
    var showManagementsSheet by mutableStateOf(false)
        private set
    var showStorageSheet by mutableStateOf(false)
        private set
    var showProfileManagerSheet by mutableStateOf(false)
        private set

    var backupAnimActive by mutableStateOf(false)
        private set
    var backupAnimBitmap by mutableStateOf<Bitmap?>(null)
        private set
    var backupAnimDone by mutableStateOf(false)
        private set
    var backupAnimFailed by mutableStateOf(false)
        private set
    var backupAnimFailureReason by mutableStateOf<String?>(null)
        private set
    var pendingRetentionWarningFiles by mutableStateOf<List<BackupFileItem>>(emptyList())
        private set
    var skipRetentionWarningForFuture by mutableStateOf(false)
        private set
    private var pendingBackupOverrideCategories: Set<BackupCategory>? = null
    private var backupDismissedToBackground by mutableStateOf(false)
    private var pendingBackupErrorMsg: String? = null
    private var pendingBackupSuccessName: String? = null

    var restoreLoadingActive by mutableStateOf(false)
        private set
    var restoreLoadingResult by mutableStateOf<Boolean?>(null)
        private set
    var restoreLoadingBitmap by mutableStateOf<Bitmap?>(null)
        private set
    var restoreLoadingStage by mutableStateOf("กำลังนำเข้าข้อมูลจากไฟล์สำรอง")
        private set
    var restoreFailureReason by mutableStateOf<String?>(null)
        private set
    private var pendingRestoreMessage: String? = null
    private var lastRestoreItem: BackupFileItem? = null
    private var lastRestoreMode: ImportMode = ImportMode.REPLACE
    private var lastRestoreCategories: Set<BackupCategory>? = null

    fun openManagements() {
        viewModel.refreshBackupFiles()
        showManagementsSheet = true
    }

    fun closeManagements() {
        showManagementsSheet = false
    }

    fun openStorageManagement() {
        showStorageSheet = true
    }

    fun closeStorageManagement() {
        showStorageSheet = false
    }

    fun openProfileManager() {
        showProfileManagerSheet = true
    }

    fun closeProfileManager() {
        showProfileManagerSheet = false
    }

    fun showMinCapMessage(message: String) {
        scope.launch {
            snackbarHostState.showSnackbar(
                message = message,
                duration = SnackbarDuration.Short,
            )
        }
    }

    fun triggerManualBackup(overrideCategories: Set<BackupCategory>? = null) {
        if (backupAnimActive || pendingRetentionWarningFiles.isNotEmpty()) return
        viewModel.previewManualBackupRetention { previewResult, warningDisabled ->
            if (backupAnimActive || pendingRetentionWarningFiles.isNotEmpty()) return@previewManualBackupRetention
            previewResult.fold(
                onSuccess = { oldestFiles ->
                    if (oldestFiles.isNotEmpty() && !warningDisabled) {
                        pendingRetentionWarningFiles = oldestFiles
                        pendingBackupOverrideCategories = overrideCategories
                        skipRetentionWarningForFuture = false
                    } else {
                        startManualBackup(overrideCategories)
                    }
                },
                onFailure = { error ->
                    scope.launch {
                        snackbarHostState.showSnackbar(
                            message = "ตรวจสอบรายการไฟล์สำรองเก่าไม่สำเร็จ: ${error.message ?: "ไม่ทราบสาเหตุ"}",
                            duration = SnackbarDuration.Long,
                        )
                    }
                },
            )
        }
    }

    fun updateSkipRetentionWarningForFuture(skip: Boolean) {
        skipRetentionWarningForFuture = skip
    }

    fun cancelRetentionWarning() {
        pendingRetentionWarningFiles = emptyList()
        pendingBackupOverrideCategories = null
        skipRetentionWarningForFuture = false
    }

    fun confirmRetentionWarning() {
        if (pendingRetentionWarningFiles.isEmpty()) return
        val categories = pendingBackupOverrideCategories
        val skipFuture = skipRetentionWarningForFuture
        pendingRetentionWarningFiles = emptyList()
        pendingBackupOverrideCategories = null
        viewModel.setSkipBackupRetentionWarning(skipFuture)
        startManualBackup(categories)
    }

    private fun startManualBackup(overrideCategories: Set<BackupCategory>?) {
        if (backupAnimActive) return
        scope.launch {
            val captured = if (reducedMotionProvider()) null else captureWindowBitmapSafe(activity)
            showManagementsSheet = false
            backupAnimBitmap = captured
            backupAnimDone = false
            backupAnimFailed = false
            backupAnimFailureReason = null
            backupDismissedToBackground = false
            pendingBackupErrorMsg = null
            pendingBackupSuccessName = null
            backupAnimActive = true

            viewModel.performManualBackupToVault(
                overrideCategories = overrideCategories,
            ) { result ->
                if (backupDismissedToBackground) {
                    backupDismissedToBackground = false
                    when (result) {
                        is BackupRunResult.Success -> {
                            viewModel.refreshBackupFiles()
                            scope.launch {
                                snackbarHostState.showSnackbar(
                                    message = String.format(Locale.getDefault(), backupSavedOkFormat, result.fileName),
                                    duration = SnackbarDuration.Short,
                                )
                            }
                        }
                        is BackupRunResult.Failure -> {
                            scope.launch {
                                snackbarHostState.showSnackbar(
                                    message = String.format(Locale.getDefault(), backupSavedFailedFormat, result.reason),
                                    duration = SnackbarDuration.Long,
                                )
                            }
                        }
                    }
                    return@performManualBackupToVault
                }
                when (result) {
                    is BackupRunResult.Success -> {
                        pendingBackupSuccessName = result.fileName
                        backupAnimDone = true
                    }
                    is BackupRunResult.Failure -> {
                        pendingBackupErrorMsg = result.reason
                        backupAnimFailureReason = result.reason
                        backupAnimFailed = true
                    }
                }
            }
        }
    }

    fun continueBackupInBackground() {
        backupDismissedToBackground = true
        backupAnimActive = false
        backupAnimBitmap = null
        backupAnimDone = false
        backupAnimFailed = false
        backupAnimFailureReason = null
    }

    fun onBackupAnimationFinished() {
        val failed = backupAnimFailed
        val errorMsg = pendingBackupErrorMsg
        val successName = pendingBackupSuccessName
        backupAnimActive = false
        backupAnimBitmap = null
        backupAnimDone = false
        backupAnimFailed = false
        backupAnimFailureReason = null
        pendingBackupErrorMsg = null
        pendingBackupSuccessName = null

        if (failed) {
            scope.launch {
                snackbarHostState.showSnackbar(
                    message = String.format(Locale.getDefault(), backupSavedFailedFormat, errorMsg ?: "error"),
                    duration = SnackbarDuration.Long,
                )
            }
        } else {
            viewModel.refreshBackupFiles()
            showManagementsSheet = true
            if (!successName.isNullOrBlank()) {
                scope.launch {
                    snackbarHostState.showSnackbar(
                        message = String.format(Locale.getDefault(), backupSavedOkFormat, successName),
                        duration = SnackbarDuration.Short,
                    )
                }
            }
        }
    }

    fun requestRestoreFromVaultItem(item: BackupFileItem) {
        lastRestoreItem = item
        viewModel.requestBackupFileRestore(item) { ok, _ ->
            if (ok) showManagementsSheet = false
        }
    }

    fun retryRestore() {
        val item = lastRestoreItem ?: return
        val mode = lastRestoreMode
        val categories = lastRestoreCategories
        // Dispose the failed overlay/bitmap before capturing the screen for the retry.
        restoreLoadingActive = false
        restoreLoadingResult = null
        restoreLoadingBitmap = null
        restoreFailureReason = null
        pendingRestoreMessage = null
        scope.launch {
            kotlinx.coroutines.delay(100L)
            viewModel.requestBackupFileRestore(item) { ok, _ ->
                if (ok) startRestore(mode, categories)
            }
        }
    }

    fun startRestore(
        mode: ImportMode,
        selectedCategories: Set<BackupCategory>? = null,
    ) {
        if (restoreLoadingActive) return
        lastRestoreMode = mode
        lastRestoreCategories = selectedCategories
        showManagementsSheet = false
        restoreLoadingResult = null
        pendingRestoreMessage = null
        restoreFailureReason = null
        restoreLoadingStage = "กำลังตรวจสอบข้อมูลสำรอง"
        restoreLoadingActive = true
        scope.launch {
            restoreLoadingBitmap = if (reducedMotionProvider()) null else captureWindowBitmapSafe(activity)
            viewModel.confirmApplyBackupImport(
                mode = mode,
                selectedCategories = selectedCategories,
                onFinished = { ok, message ->
                    pendingRestoreMessage = message ?: if (!ok) restoreFailedFallback else null
                    restoreFailureReason = if (!ok) message ?: restoreFailedFallback else null
                    // Keep the current viewport stable while the success animation plays.
                    // Navigation is performed after the overlay has fully finished.
                    restoreLoadingResult = ok
                },
                onStageChanged = { stage -> restoreLoadingStage = stage },
            )
        }
    }

    fun onRestoreLoadingFinished(succeeded: Boolean) {
        val message = pendingRestoreMessage
        restoreLoadingActive = false
        restoreLoadingResult = null
        restoreLoadingBitmap = null
        restoreLoadingStage = "กำลังนำเข้าข้อมูลจากไฟล์สำรอง"
        restoreFailureReason = null
        pendingRestoreMessage = null

        if (succeeded) {
            viewModel.refreshBackupFiles()
            // Restore can be started while the dedicated media tab is visible.
            // Clear that mode first because goHome() otherwise returns early.
            viewModel.closeMediaTabView()
            viewModel.goHome()
        }
        if (!message.isNullOrBlank()) {
            scope.launch {
                snackbarHostState.showSnackbar(
                    message = message,
                    duration = if (succeeded) SnackbarDuration.Short else SnackbarDuration.Long,
                )
            }
        }
    }
}

@Composable
fun rememberBackupHostController(
    viewModel: BrowserViewModel,
    snackbarHostState: SnackbarHostState,
): BackupHostController {
    val context = LocalContext.current
    val activity = context as? Activity
    val scope = rememberCoroutineScope()
    val reducedMotion = LocalReducedMotion.current
    val reducedMotionRef = remember { booleanArrayOf(reducedMotion) }
    reducedMotionRef[0] = reducedMotion

    val savedOkFormat = stringResource(R.string.backup_screen_saved_ok)
    val savedFailedFormat = stringResource(R.string.backup_screen_saved_failed)
    val restoreFailedFallback = stringResource(R.string.backup_import_apply_failed)

    return remember(activity, viewModel, snackbarHostState, savedOkFormat, savedFailedFormat, restoreFailedFallback) {
        BackupHostController(
            activity = activity,
            viewModel = viewModel,
            snackbarHostState = snackbarHostState,
            scope = scope,
            reducedMotionProvider = { reducedMotionRef[0] },
            backupSavedOkFormat = savedOkFormat,
            backupSavedFailedFormat = savedFailedFormat,
            restoreFailedFallback = restoreFailedFallback,
        )
    }
}

@Composable
fun rememberBackupSectionBindings(
    viewModel: BrowserViewModel,
    scheduleConfig: com.example.data.backup.BackupScheduleConfig,
    controller: BackupHostController,
): BackupSectionBindings {
    val backupFiles by viewModel.backupFiles.collectAsStateWithLifecycle()
    val backupBusy by viewModel.backupBusy.collectAsStateWithLifecycle()
    val backupNeedsRootFolder by viewModel.backupNeedsRootFolder.collectAsStateWithLifecycle()
    val extensionsToReinstall by viewModel.extensionsToReinstall.collectAsStateWithLifecycle()
    val profilesConfig by viewModel.backupProfilesConfig.collectAsStateWithLifecycle()
    val activeProfileId by viewModel.activeBackupProfileId.collectAsStateWithLifecycle()
    val smbConfig by viewModel.smbStorageConfig.collectAsStateWithLifecycle()
    return remember(
        scheduleConfig,
        backupFiles,
        backupNeedsRootFolder,
        backupBusy,
        extensionsToReinstall,
        profilesConfig,
        activeProfileId,
        smbConfig,
        controller,
        viewModel,
    ) {
        BackupSectionBindings(
            scheduleConfig = scheduleConfig,
            backupFiles = backupFiles,
            needsRootFolder = backupNeedsRootFolder,
            busy = backupBusy,
            extensionsToReinstall = extensionsToReinstall,
            onScheduleChange = { viewModel.saveBackupScheduleConfig(it) },
            onPickRootFolder = { viewModel.requestBackupRootFolderPicker() },
            onOpenManagements = { controller.openManagements() },
            onOpenStorageManagement = { controller.openStorageManagement() },
            onReinstallExtension = { viewModel.reinstallExtensionFromBackup(it) },
            onDismissExtension = { viewModel.dismissExtensionToReinstall(it) },
            onShowMinCapMessage = { controller.showMinCapMessage(it) },
            profilesConfig = profilesConfig,
            activeProfileId = activeProfileId,
            smbStorageConfig = smbConfig,
            onSelectActiveProfile = { viewModel.selectActiveBackupProfile(it) },
            onOpenProfileManager = { controller.openProfileManager() },
            onSelectDestination = { dest, smbId -> viewModel.setBackupDestination(dest, smbId) },
        )
    }
}

@Composable
fun BackupHostOverlays(
    viewModel: BrowserViewModel,
    controller: BackupHostController,
    snackbarHostState: SnackbarHostState,
) {
    val context = LocalContext.current
    val app = context.applicationContext as? TrueSeekrApplication

    val pendingImport by viewModel.pendingImportConfirmation.collectAsStateWithLifecycle()
    val backupFiles by viewModel.backupFiles.collectAsStateWithLifecycle()
    val backupBusy by viewModel.backupBusy.collectAsStateWithLifecycle()
    val backupStageText by viewModel.backupStageText.collectAsStateWithLifecycle()
    val backupProgressPercent by viewModel.backupProgressPercent.collectAsStateWithLifecycle()
    val backupElapsedMs by viewModel.backupElapsedMs.collectAsStateWithLifecycle()
    val backupNeedsRootFolder by viewModel.backupNeedsRootFolder.collectAsStateWithLifecycle()
    val storageFilter by viewModel.backupStorageFilter.collectAsStateWithLifecycle()
    val smbStatusMessage by viewModel.backupSmbStatusMessage.collectAsStateWithLifecycle()
    val smbConfig by viewModel.smbStorageConfig.collectAsStateWithLifecycle()
    val smbTesting by viewModel.backupSmbTesting.collectAsStateWithLifecycle()
    val profilesConfig by viewModel.backupProfilesConfig.collectAsStateWithLifecycle()
    val activeProfileId by viewModel.activeBackupProfileId.collectAsStateWithLifecycle()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val directoryHealth by viewModel.directoryHealth.collectAsStateWithLifecycle()
    val notificationPermissionGranted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        directoryHealth.notificationPermissionGranted
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) {
        viewModel.refreshDirectoryHealth()
    }

    if (controller.pendingRetentionWarningFiles.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { controller.cancelRetentionWarning() },
            title = { Text("ยืนยันการลบไฟล์สำรองเก่า") },
            text = {
                androidx.compose.foundation.layout.Column(
                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp),
                ) {
                    Text("พื้นที่สำรองถึงขีดจำกัดแล้ว ไฟล์ใหม่จะถูกบันทึกและตรวจสอบก่อน จากนั้นระบบจะลบไฟล์เก่าต่อไปนี้:")
                    controller.pendingRetentionWarningFiles.forEach { item ->
                        Text("• ${item.fileName}", style = MaterialTheme.typography.bodySmall)
                    }
                    androidx.compose.foundation.layout.Row(
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = controller.skipRetentionWarningForFuture,
                            onCheckedChange = controller::updateSkipRetentionWarningForFuture,
                        )
                        Text(
                            text = "ไม่แสดงคำเตือนตอนเขียนทับไฟล์เก่า",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { controller.confirmRetentionWarning() }) {
                    Text("ยืนยันและสำรองข้อมูล")
                }
            },
            dismissButton = {
                TextButton(onClick = { controller.cancelRetentionWarning() }) {
                    Text("ยกเลิก")
                }
            },
        )
    }

    val fallbackPermissionFlow = remember { MutableStateFlow(false) }
    val permissionNeeded by (app?.backupPermissionNeeded ?: fallbackPermissionFlow)
        .collectAsStateWithLifecycle()
    val missingFolderMessage = stringResource(R.string.backup_screen_storage_folder_missing)
    val pickFolderLabel = stringResource(R.string.backup_screen_storage_pick_folder)

    LaunchedEffect(permissionNeeded) {
        if (permissionNeeded) {
            val result = snackbarHostState.showSnackbar(
                message = missingFolderMessage,
                actionLabel = pickFolderLabel,
                duration = SnackbarDuration.Long,
            )
            if (result == SnackbarResult.ActionPerformed) {
                viewModel.requestBackupRootFolderPicker()
            }
            app?.clearBackupFolderPermissionNeeded()
        }
    }

    pendingImport?.let { pending ->
        ImportBackupConfirmDialog(
            pending = pending,
            onConfirmMerge = { cats -> controller.startRestore(ImportMode.MERGE, cats) },
            onConfirmReplace = { cats -> controller.startRestore(ImportMode.REPLACE, cats) },
            onRemapPath = { itemId -> viewModel.requestRemapBackupPath(itemId) },
            onRemapRoot = { viewModel.requestRemapBackupRoot() },
            onDismiss = { viewModel.dismissImportBackupConfirm() },
        )
    }

    if (controller.showManagementsSheet) {
        val activeProfile = profilesConfig.resolve(activeProfileId)
        BackupManagementsSheet(
            files = backupFiles,
            busy = backupBusy,
            needsRootFolder = backupNeedsRootFolder,
            notificationPermissionGranted = notificationPermissionGranted,
            onRequestNotificationPermission = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            },
            storageFilter = storageFilter,
            smbStatusMessage = smbStatusMessage,
            activeProfile = activeProfile,
            onStorageFilterChange = { viewModel.setBackupStorageFilter(it) },
            onDismiss = { controller.closeManagements() },
            onPickRootFolder = {
                controller.closeManagements()
                viewModel.requestBackupRootFolderPicker()
            },
            onTriggerBackup = { overrideCats -> controller.triggerManualBackup(overrideCats) },
            onSaveOverrideAsProfile = { name, cats, cb ->
                viewModel.createBackupProfile(name = name, categories = cats, selectAfterCreate = true, onResult = cb)
            },
            onRequestRestore = { item -> controller.requestRestoreFromVaultItem(item) },
            onDeleteFile = { item -> viewModel.deleteBackupFile(item) },
            onToggleLock = { item -> viewModel.toggleBackupFileLock(item) },
            onImportFromFile = {
                controller.closeManagements()
                viewModel.requestImportBackup()
            },
            onExportCopy = {
                viewModel.requestExportBackup()
            },
        )
    }

    if (controller.showStorageSheet) {
        StorageManagementSheet(
            smbConfig = smbConfig,
            testing = smbTesting,
            hasSavedPassword = { id -> viewModel.hasSmbPassword(id) },
            onUpsertServer = { profile, pw, cb -> viewModel.upsertSmbServer(profile, pw, onFinished = cb) },
            onSelectServer = { id -> viewModel.selectSmbServer(id) },
            onDeleteServer = { id -> viewModel.deleteSmbServer(id) },
            onTestServer = { profile, pw, cb -> viewModel.testSmbServer(profile, pw, cb) },
            onDismiss = { controller.closeStorageManagement() },
        )
    }

    if (controller.showProfileManagerSheet) {
        val sched = uiState.settings.backupScheduleConfig()
        BackupProfileManagerSheet(
            profilesConfig = profilesConfig,
            scheduledProfileId = sched.profileId,
            scheduleEnabled = sched.enabled,
            onCreateProfile = { name, cats, cb ->
                viewModel.createBackupProfile(name = name, categories = cats, onResult = cb)
            },
            onRenameProfile = { id, newName, cb -> viewModel.renameBackupProfile(id, newName, cb) },
            onUpdateCategories = { id, cats, cb -> viewModel.updateBackupProfileCategories(id, cats, cb) },
            onDuplicateProfile = { id, cb -> viewModel.duplicateBackupProfile(id, cb) },
            onDeleteProfile = { id, cb -> viewModel.deleteBackupProfile(id, cb) },
            onDismiss = { controller.closeProfileManager() },
        )
    }

    if (controller.backupAnimActive) {
        BackupVaultAnimationOverlay(
            capturedBitmap = controller.backupAnimBitmap,
            backupDone = controller.backupAnimDone,
            backupFailed = controller.backupAnimFailed,
            stageLabel = backupStageText,
            progressPercent = backupProgressPercent,
            elapsedMs = backupElapsedMs,
            failureReason = controller.backupAnimFailureReason,
            destinationIsServer = uiState.settings.backupScheduleConfig().destinationType.name.contains("SMB", ignoreCase = true) ||
                uiState.settings.backupScheduleConfig().destinationType.name.contains("CLOUD", ignoreCase = true),
            onContinueInBackground = { controller.continueBackupInBackground() },
            onFinished = { controller.onBackupAnimationFinished() },
        )
    }

    if (controller.restoreLoadingActive) {
        BackupRestoreLoadingOverlay(
            restoreResult = controller.restoreLoadingResult,
            capturedBitmap = controller.restoreLoadingBitmap,
            stageLabel = controller.restoreLoadingStage,
            failureReason = controller.restoreFailureReason,
            onRetry = { controller.retryRestore() },
            onFinished = { ok -> controller.onRestoreLoadingFinished(ok) },
        )
    }
}
