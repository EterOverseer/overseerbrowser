package com.example.data.backup

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Log
import com.example.BuildConfig
import com.example.browser.AdFilterController
import com.example.data.db.ProcessActivityLogEntity
import com.example.data.db.ProcessJobEntity
import com.example.data.repository.BrowserRepository
import com.example.manga.LibraryDirectoryConfig
import com.example.manga.SafLibrarySaver
import com.example.process.GlobalProcessCenter
import com.example.process.JobSubmissionRequest
import com.example.process.JobSubmissionResult
import com.example.process.ProcessJobStatus
import com.example.process.ProcessJobType
import com.example.process.ProcessLogSeverity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

data class BackupFileItem(
    val fileName: String,
    val docUri: String,
    val sizeBytes: Long,
    val createdAtMs: Long,
    val isAuto: Boolean,
    val source: BackupDestinationType = BackupDestinationType.LOCAL,
    val smbServerId: String = "",
    val isLocked: Boolean = false,
)

sealed interface BackupRunResult {
    data class Success(
        val fileName: String,
        val fileUri: String,
        val sizeBytes: Long,
        val createdAtMs: Long,
        val deletedOldFiles: List<String> = emptyList(),
        val snapshot: BrowserBackupSnapshot,
        val destinationType: BackupDestinationType = BackupDestinationType.LOCAL,
    ) : BackupRunResult

    data class Failure(
        val reason: String,
        val missingFolderPermission: Boolean = false,
        val throwable: Throwable? = null,
    ) : BackupRunResult
}

data class BackupValidationResult(
    val fileName: String,
    val uriString: String,
    val rawSizeBytes: Long,
    val parseResult: BackupParseResult,
    val readErrorMessage: String? = null,
)

/**
 * Standalone Backup & Restore service.
 *
 * Uses streaming chunked ZIP creation & verification ([BrowserBackupZipCodec.encodeToZipFile] /
 * [BrowserBackupZipCodec.decodeZipFromFile]), supports Local SAF and real SMB2/SMB3 destinations
 * via [SmbBackupTransport] + [SmbCredentialVault], and enforces strict cleanup of temp files.
 *
 * Safety invariants:
 * - Never exports passwords, tokens, cookies, site storage, extension storage, or SMB credentials. Incognito records use dedicated, separate ZIP sections.
 * - Never modifies or deletes manga files or the user's legacy `2seekr-gecko` folder.
 * - Never leaves a half-written backup file on failure or cancellation.
 * - Never deletes existing backups when a new backup fails verification.
 * - Only deletes files strictly matching [BACKUP_FILE_REGEX] during delete or Max Cap pruning.
 */
class BackupService(
    private val context: Context,
    private val repository: BrowserRepository,
    private val processCenterProvider: () -> GlobalProcessCenter? = { null },
    private val extensionsProvider: () -> List<BackupExtensionRecord> = { emptyList() },
) {
    private val appContext: Context = context.applicationContext
    private val smbVault: SmbCredentialVault by lazy { SmbCredentialVault(appContext) }

    suspend fun resolveOrMigrateBackupFolderUri(): String? = withContext(Dispatchers.IO) {
        val settings = repository.settings.first()
        if (settings.backupFolderUri.isNotBlank() &&
            SafLibrarySaver.hasValidTreePermission(appContext, settings.backupFolderUri)
        ) {
            return@withContext settings.backupFolderUri
        }
        val rootFromManga = legacyRootTreeUriFromFolder(appContext, settings.mangaLibraryUri)
        if (rootFromManga != null && SafLibrarySaver.hasValidTreePermission(appContext, rootFromManga.toString())) {
            val ensured = ensureBackupFolder(appContext, rootFromManga)
            if (ensured != null) {
                repository.setBackupFolderUri(ensured.toString())
                return@withContext ensured.toString()
            }
        }
        val rootFromWorkspace = legacyRootTreeUriFromFolder(appContext, settings.workspaceFolderUri)
        if (rootFromWorkspace != null && SafLibrarySaver.hasValidTreePermission(appContext, rootFromWorkspace.toString())) {
            val ensured = ensureBackupFolder(appContext, rootFromWorkspace)
            if (ensured != null) {
                repository.setBackupFolderUri(ensured.toString())
                return@withContext ensured.toString()
            }
        }
        null
    }

    suspend fun configureRootFolder(rootTreeUri: Uri): Uri? = withContext(Dispatchers.IO) {
        val ensured = ensureBackupFolder(appContext, rootTreeUri) ?: return@withContext null
        repository.setBackupFolderUri(ensured.toString())
        ensured
    }

    suspend fun listBackups(backupFolderUri: String? = null): List<BackupFileItem> = withContext(Dispatchers.IO) {
        val folder = backupFolderUri?.takeIf { it.isNotBlank() }
            ?: resolveOrMigrateBackupFolderUri()
            ?: return@withContext emptyList()
        if (!SafLibrarySaver.hasReadTreePermission(appContext, folder)) return@withContext emptyList()
        listBackupFiles(appContext, folder)
    }

    suspend fun listSmbBackups(server: SmbServerProfile): Result<List<BackupFileItem>> = withContext(Dispatchers.IO) {
        val password = if (server.anonymous) null else smbVault.getPassword(server.id)
        SmbBackupTransport.listBackups(server, password)
    }

    suspend fun listAllBackups(
        backupFolderUri: String? = null,
        includeSmb: Boolean = true,
    ): Pair<List<BackupFileItem>, String?> = withContext(Dispatchers.IO) {
        val localItems = listBackups(backupFolderUri)
        if (!includeSmb) return@withContext localItems to null
        val smbConfig = repository.settings.first().smbStorageConfig()
        val selected = smbConfig.selectedServer() ?: return@withContext localItems to null
        val smbResult = listSmbBackups(selected)
        val smbItems = smbResult.getOrDefault(emptyList())
        val smbError = smbResult.exceptionOrNull()?.message?.takeIf { it.isNotBlank() }
        val combined = (localItems + smbItems).sortedWith(
            compareByDescending<BackupFileItem> { it.createdAtMs }.thenByDescending { it.fileName },
        )
        combined to smbError
    }

    /**
     * Preview the exact oldest files that the next verified backup would prune.
     * This reads the selected destination directly rather than relying on a possibly stale UI list.
     */
    suspend fun previewRetentionCandidates(
        destinationType: BackupDestinationType,
        smbServerId: String,
        maxCap: Int,
    ): List<BackupFileItem> = withContext(Dispatchers.IO) {
        val safeCap = BackupScheduleConfig.clampMaxCap(maxCap)
        val files = when (destinationType) {
            BackupDestinationType.LOCAL -> listBackups()
            BackupDestinationType.SMB -> {
                val smbConfig = repository.settings.first().smbStorageConfig()
                val server = smbConfig.findById(smbServerId) ?: smbConfig.selectedServer()
                    ?: return@withContext emptyList()
                val password = if (server.anonymous) null else smbVault.getPassword(server.id)
                SmbBackupTransport.listBackups(server, password).getOrThrow()
            }
        }.sortedWith(compareByDescending<BackupFileItem> { it.createdAtMs }.thenByDescending { it.fileName })
        val unlocked = files.filterNot { it.isLocked }
        val pruneCount = (unlocked.size + 1 - safeCap).coerceAtLeast(0)
        unlocked.takeLast(pruneCount)
    }

    suspend fun deleteBackup(item: BackupFileItem): Result<Unit> = withContext(Dispatchers.IO) {
        if (!BACKUP_FILE_REGEX.matches(item.fileName)) {
            return@withContext Result.failure(IllegalArgumentException("ไม่อนุญาตให้ลบไฟล์ที่ไม่ตรงรูปแบบ Backup"))
        }
        val latestItem = when (item.source) {
            BackupDestinationType.LOCAL -> listBackups().firstOrNull { it.fileName == item.fileName }
            BackupDestinationType.SMB -> {
                val config = repository.settings.first().smbStorageConfig()
                val server = config.findById(item.smbServerId)
                val password = if (server == null || server.anonymous) null else smbVault.getPassword(server.id)
                server?.let { SmbBackupTransport.listBackups(it, password).getOrNull()?.firstOrNull { f -> f.fileName == item.fileName } }
            }
        }
        if (item.isLocked || latestItem?.isLocked == true) {
            return@withContext Result.failure(IllegalStateException("ต้องปลดล็อกไฟล์สำรองก่อนลบ"))
        }
        when (item.source) {
            BackupDestinationType.LOCAL -> {
                runCatching {
                    val ok = DocumentsContract.deleteDocument(appContext.contentResolver, Uri.parse(item.docUri))
                    if (!ok) throw IllegalStateException("ไม่สามารถลบไฟล์ ${item.fileName} ได้")
                }
            }
            BackupDestinationType.SMB -> {
                val smbConfig = repository.settings.first().smbStorageConfig()
                val server = smbConfig.findById(item.smbServerId)
                    ?: return@withContext Result.failure(IllegalStateException("ไม่พบการตั้งค่าเซิร์ฟเวอร์ SMB สำหรับไฟล์นี้"))
                val password = if (server.anonymous) null else smbVault.getPassword(server.id)
                SmbBackupTransport.deleteBackup(server, password, item.fileName)
            }
        }
    }

    suspend fun setBackupLocked(item: BackupFileItem, locked: Boolean): Result<BackupFileItem> = withContext(Dispatchers.IO) {
        if (!BACKUP_FILE_REGEX.matches(item.fileName)) {
            return@withContext Result.failure(IllegalArgumentException("ไม่ใช่ไฟล์สำรองที่ถูกต้อง"))
        }
        runCatching {
            when (item.source) {
                BackupDestinationType.LOCAL -> rewriteLocalBackupLock(item, locked)
                BackupDestinationType.SMB -> {
                    val config = repository.settings.first().smbStorageConfig()
                    val server = config.findById(item.smbServerId)
                        ?: throw IllegalStateException("ไม่พบการตั้งค่าเซิร์ฟเวอร์ SMB")
                    val password = if (server.anonymous) null else smbVault.getPassword(server.id)
                    SmbBackupTransport.setBackupLocked(server, password, item.fileName, locked).getOrThrow()
                    listSmbBackups(server).getOrThrow().firstOrNull { it.fileName == item.fileName }
                        ?: throw IllegalStateException("เปลี่ยนสถานะล็อกแล้ว แต่ไม่พบไฟล์หลังบันทึก")
                }
            }
        }
    }

    private suspend fun rewriteLocalBackupLock(item: BackupFileItem, locked: Boolean): BackupFileItem {
        val sourceUri = Uri.parse(item.docUri)
        val cacheDir = File(appContext.cacheDir, "backup_lock").apply { mkdirs() }
        val sourceTemp = File.createTempFile("source_", ".zip", cacheDir)
        val rewrittenTemp = File.createTempFile("rewritten_", ".zip", cacheDir)
        var tempDocUri: Uri? = null
        var backupDocUri: Uri? = null
        try {
            appContext.contentResolver.openInputStream(sourceUri)?.use { input ->
                FileOutputStream(sourceTemp).use { output -> input.copyTo(output, IO_BUFFER_BYTES) }
            } ?: throw IllegalStateException("อ่านไฟล์สำรองต้นฉบับไม่ได้")
            val parsed = BrowserBackupZipCodec.decodeZipFromFile(sourceTemp, cacheDir)
            val snapshot = (parsed as? BackupParseResult.Success)?.snapshot
                ?: throw IllegalStateException("ตรวจสอบไฟล์สำรองต้นฉบับไม่ผ่าน")
            if (snapshot.isLocked == locked) return item.copy(isLocked = locked)
            BrowserBackupZipCodec.encodeToZipFile(snapshot.copy(isLocked = locked), rewrittenTemp, cacheDir)
            val verified = BrowserBackupZipCodec.decodeZipFromFile(rewrittenTemp, cacheDir)
            val verifiedSnapshot = (verified as? BackupParseResult.Success)?.snapshot
                ?: throw IllegalStateException("ตรวจสอบไฟล์สำรองหลังแก้สถานะล็อกไม่ผ่าน")
            check(verifiedSnapshot.isLocked == locked) { "สถานะล็อกในไฟล์ไม่ตรงกับค่าที่ต้องการ" }

            val folder = resolveOrMigrateBackupFolderUri()
                ?: throw IllegalStateException("ไม่พบโฟลเดอร์สำรองข้อมูล")
            val treeUri = Uri.parse(folder)
            val parentDocId = SafLibrarySaver.directoryDocumentId(treeUri)
            val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, parentDocId)
            val tempName = "." + item.fileName + "." + UUID.randomUUID() + ".locktmp"
            tempDocUri = DocumentsContract.createDocument(
                appContext.contentResolver,
                parentDocUri,
                "application/zip",
                tempName,
            ) ?: throw IllegalStateException("สร้างไฟล์ชั่วคราวสำหรับล็อกไม่ได้")
            FileInputStream(rewrittenTemp).use { input ->
                appContext.contentResolver.openOutputStream(tempDocUri!!, "wt")?.use { output ->
                    input.copyTo(output, IO_BUFFER_BYTES)
                } ?: throw IllegalStateException("เขียนไฟล์ชั่วคราวสำหรับล็อกไม่ได้")
            }
            verifyDocumentMatches(
                tempDocUri!!,
                rewrittenTemp.length(),
                BrowserBackupZipCodec.sha256FileHex(rewrittenTemp),
            ) {}

            val backupName = "." + item.fileName + "." + UUID.randomUUID() + ".lockbak"
            backupDocUri = DocumentsContract.renameDocument(appContext.contentResolver, sourceUri, backupName)
                ?: throw IllegalStateException("ย้ายไฟล์ต้นฉบับไปยังชื่อสำรองเพื่อความปลอดภัยไม่ได้")
            val finalUri = try {
                DocumentsContract.renameDocument(appContext.contentResolver, tempDocUri!!, item.fileName)
                    ?: throw IllegalStateException("แทนที่ไฟล์สำรองด้วยเวอร์ชันใหม่ไม่ได้")
            } catch (t: Throwable) {
                runCatching { DocumentsContract.renameDocument(appContext.contentResolver, backupDocUri!!, item.fileName) }
                throw t
            }
            tempDocUri = null
            runCatching { DocumentsContract.deleteDocument(appContext.contentResolver, backupDocUri!!) }
            backupDocUri = null
            return BackupFileItem(
                fileName = item.fileName,
                docUri = finalUri.toString(),
                sizeBytes = rewrittenTemp.length(),
                createdAtMs = item.createdAtMs,
                isAuto = item.isAuto,
                source = item.source,
                smbServerId = item.smbServerId,
                isLocked = locked,
            )
        } finally {
            tempDocUri?.let { runCatching { DocumentsContract.deleteDocument(appContext.contentResolver, it) } }
            sourceTemp.delete()
            rewrittenTemp.delete()
        }
    }

    suspend fun buildSnapshot(
        profile: BackupProfile = BackupProfile.builtInFull(),
        overrideCategories: Set<BackupCategory>? = null,
    ): BrowserBackupSnapshot = withContext(Dispatchers.IO) {
        val adFilters = runCatching {
            AdFilterController.getInstance(appContext).exportFilterPreferences().map { spec ->
                BackupAdFilterRecord(
                    name = spec.name,
                    url = spec.url,
                    isEnabled = spec.isEnabled,
                )
            }
        }.getOrDefault(emptyList())
        val extensions = runCatching { extensionsProvider() }.getOrDefault(emptyList())
        val fullSnapshot = repository.exportBackupSnapshot(
            appVersionName = BuildConfig.VERSION_NAME,
            appVersionCode = BuildConfig.VERSION_CODE,
            adFilterLists = adFilters,
            installedExtensions = extensions,
        )
        val effectiveCategories = BackupCategory.expandDependencies(
            overrideCategories ?: profile.categories,
        )
        val label = if (overrideCategories != null) "${profile.name} (Custom)" else profile.name
        val id = if (overrideCategories != null) "${profile.id}:override" else profile.id
        BackupCategory.filterSnapshot(
            snapshot = fullSnapshot,
            includedCategories = effectiveCategories,
            profileId = id,
            profileName = label,
        )
    }

    /**
     * Performs a verified streaming backup into either Local SAF (`2seekr-backup`) or a configured SMB server.
     * Enforces [maxCap] ONLY after the new archive is written, checksum-verified, and committed.
     */
    suspend fun performBackup(
        isAuto: Boolean,
        maxCap: Int? = null,
        explicitFolderUri: String? = null,
        periodKey: String? = null,
        profile: BackupProfile = BackupProfile.builtInFull(),
        overrideCategories: Set<BackupCategory>? = null,
        destinationType: BackupDestinationType = BackupDestinationType.LOCAL,
        smbServerId: String = "",
        onStageChanged: (String) -> Unit = {},
        onProgressChanged: (Int, String) -> Unit = { _, _ -> },
    ): BackupRunResult = withContext(Dispatchers.IO) {
        val ctx = currentCoroutineContext()
        val settings = repository.settings.first()
        val effectiveCap = BackupScheduleConfig.clampMaxCap(maxCap ?: settings.backupMaxCap)
        val nowMs = System.currentTimeMillis()
        val fileName = buildBackupFileName(nowMs, isAuto)
        val jobLabel = if (isAuto) "Auto Backup" else "Manual Backup"

        val smbServer: SmbServerProfile? = if (destinationType == BackupDestinationType.SMB) {
            val smbConfig = settings.smbStorageConfig()
            val resolved = smbConfig.findById(smbServerId) ?: smbConfig.selectedServer()
            if (resolved == null) {
                val reason = "ยังไม่ได้ตั้งค่าเซิร์ฟเวอร์ SMB สำหรับการสำรองข้อมูล"
                recordStandaloneJob(
                    type = ProcessJobType.EXPORT,
                    displayName = jobLabel,
                    status = ProcessJobStatus.FAILED,
                    destination = "SMB",
                    errorMessage = reason,
                    nowMs = nowMs,
                )
                return@withContext BackupRunResult.Failure(reason = reason)
            }
            resolved
        } else {
            null
        }

        val folderUri: String? = if (destinationType == BackupDestinationType.LOCAL) {
            val resolved = explicitFolderUri?.takeIf { it.isNotBlank() }
                ?: resolveOrMigrateBackupFolderUri()
            if (resolved.isNullOrBlank() || !SafLibrarySaver.hasValidTreePermission(appContext, resolved)) {
                val reason = "Backup folder permission missing — please choose your root folder again"
                recordStandaloneJob(
                    type = ProcessJobType.EXPORT,
                    displayName = jobLabel,
                    status = ProcessJobStatus.FAILED,
                    destination = resolved.orEmpty(),
                    errorMessage = reason,
                    nowMs = nowMs,
                )
                return@withContext BackupRunResult.Failure(reason = reason, missingFolderPermission = true)
            }
            resolved
        } else {
            null
        }

        val existingAtTarget = when {
            destinationType == BackupDestinationType.LOCAL && !folderUri.isNullOrBlank() ->
                listBackups(folderUri).firstOrNull { it.fileName == fileName }
            destinationType == BackupDestinationType.SMB && smbServer != null -> {
                val password = if (smbServer.anonymous) null else smbVault.getPassword(smbServer.id)
                SmbBackupTransport.listBackups(smbServer, password).getOrThrow()
                    .firstOrNull { it.fileName == fileName }
            }
            else -> null
        }
        if (existingAtTarget?.isLocked == true) {
            return@withContext BackupRunResult.Failure(
                reason = "ไม่สามารถเขียนทับไฟล์สำรอง $fileName เพราะไฟล์นี้ถูกล็อกอยู่",
            )
        }

        val destinationLabel = if (smbServer != null) {
            "SMB: ${smbServer.effectiveDisplayName()}"
        } else {
            FOLDER_NAME
        }

        val jobHandle = startProcessJob(
            type = ProcessJobType.EXPORT,
            displayName = "$jobLabel ($fileName)",
            description = "${if (isAuto) "Scheduled" else "Manual"} backup • ${profile.name}",
            destination = destinationLabel,
            dedupeKey = if (isAuto) "backup_auto" else "backup_manual",
        )

        val cacheDir = File(appContext.cacheDir, "backup_stream").apply { mkdirs() }
        val localTempZip = File(cacheDir, "$fileName.${UUID.randomUUID()}.tmp")
        var tempDocUri: Uri? = null

        val perfStartMs = android.os.SystemClock.elapsedRealtime()
        val stageTimings = mutableListOf<String>()
        var lastStageStartMs = perfStartMs
        fun markStage(stageKey: String, pct: Int, stageLabel: String) {
            val nowPerf = android.os.SystemClock.elapsedRealtime()
            if (stageTimings.isNotEmpty()) {
                stageTimings[stageTimings.lastIndex] =
                    "${stageTimings.last()}=${nowPerf - lastStageStartMs}ms"
            }
            lastStageStartMs = nowPerf
            stageTimings.add(stageKey)
            onStageChanged(stageLabel)
            onProgressChanged(pct, stageLabel)
        }

        try {
            ctx.ensureActive()
            markStage("prepare", 15, "Preparing data")
            updateJobProgress(jobHandle, 15, "Building snapshot (${profile.name})")
            val snapshot = buildSnapshot(profile = profile, overrideCategories = overrideCategories)

            ctx.ensureActive()
            markStage("pack", 30, "Packing archive")
            updateJobProgress(jobHandle, 35, "Streaming ZIP & SHA-256")
            BrowserBackupZipCodec.encodeToZipFile(
                snapshot = snapshot,
                outputFile = localTempZip,
                tempDir = cacheDir,
                checkCancelled = { ctx.ensureActive() },
                onProgress = { pct ->
                    val overall = (30 + (pct * 0.30f).toInt()).coerceIn(30, 60)
                    onProgressChanged(overall, "Packing archive ($pct%)")
                    if (pct % 25 == 0) onStageChanged("Packing archive ($pct%)")
                },
            )

            ctx.ensureActive()
            markStage("verify_local", 62, "Verifying archive")
            updateJobProgress(jobHandle, 62, "Verifying local archive integrity")
            val localCheck = BrowserBackupZipCodec.decodeZipFromFile(
                zipFile = localTempZip,
                tempDir = cacheDir,
                checkCancelled = { ctx.ensureActive() },
            )
            if (localCheck !is BackupParseResult.Success) {
                throw IllegalStateException("Backup verification failed before transfer: $localCheck")
            }
            val expectedSize = localTempZip.length()
            val expectedSha = BrowserBackupZipCodec.sha256FileHex(localTempZip) { ctx.ensureActive() }

            val finalUriString: String
            val deletedNames: List<String>

            if (smbServer != null) {
                markStage("smb_upload", 75, "Uploading to SMB")
                updateJobProgress(jobHandle, 75, "Uploading to ${smbServer.effectiveDisplayName()}")
                val password = if (smbServer.anonymous) null else smbVault.getPassword(smbServer.id)
                val uploadOutcome = SmbBackupTransport.uploadBackupVerified(
                    profile = smbServer,
                    password = password,
                    localFile = localTempZip,
                    fileName = fileName,
                    maxCap = effectiveCap,
                    onStageChanged = { st ->
                        onStageChanged(st)
                        val mappedPct = when {
                            st.contains("Verifying", ignoreCase = true) -> 88
                            st.contains("retention", ignoreCase = true) || st.contains("Cap", ignoreCase = true) -> 95
                            else -> 78
                        }
                        onProgressChanged(mappedPct, st)
                    },
                ).getOrThrow()
                finalUriString = uploadOutcome.remoteUri
                deletedNames = uploadOutcome.deletedOldFiles
            } else {
                val targetFolderUri = folderUri!!
                markStage("write_saf", 74, "Writing to $FOLDER_NAME")
                updateJobProgress(jobHandle, 74, "Writing archive stream")
                val parentTree = Uri.parse(targetFolderUri)
                val parentDocId = SafLibrarySaver.directoryDocumentId(parentTree)
                val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(parentTree, parentDocId)
                tempDocUri = DocumentsContract.createDocument(
                    appContext.contentResolver,
                    parentDocUri,
                    "application/octet-stream",
                    "$fileName.tmp",
                ) ?: throw IllegalStateException("Could not create temp backup file")

                BufferedInputStream(FileInputStream(localTempZip), IO_BUFFER_BYTES).use { input ->
                    appContext.contentResolver.openOutputStream(tempDocUri!!, "wt")?.use { out ->
                        BufferedOutputStream(out, IO_BUFFER_BYTES).use { bos ->
                            val (written, _) = BrowserBackupZipCodec.streamCopyWithSha256(
                                input = input,
                                output = bos,
                                maxBytes = MAX_BACKUP_FILE_BYTES.toLong(),
                                checkCancelled = { ctx.ensureActive() },
                            )
                            if (written != expectedSize) {
                                throw IllegalStateException("Written backup size mismatch ($written != $expectedSize)")
                            }
                        }
                    } ?: throw IllegalStateException("Could not open temp backup output stream")
                }

                ctx.ensureActive()
                markStage("verify_saf", 86, "Verifying checksums")
                updateJobProgress(jobHandle, 86, "Verifying SHA-256 on storage")
                verifyDocumentMatches(tempDocUri!!, expectedSize, expectedSha) { ctx.ensureActive() }

                val finalUri = try {
                    DocumentsContract.renameDocument(appContext.contentResolver, tempDocUri!!, fileName)
                        ?: throw IllegalStateException("Rename returned null")
                } catch (renameErr: Throwable) {
                    Log.w(TAG, "renameDocument unavailable; using verified create+delete fallback", renameErr)
                    val fallbackDoc = DocumentsContract.createDocument(
                        appContext.contentResolver,
                        parentDocUri,
                        "application/zip",
                        fileName,
                    ) ?: throw IllegalStateException("Could not create final backup file", renameErr)
                    try {
                        BufferedInputStream(FileInputStream(localTempZip), IO_BUFFER_BYTES).use { input ->
                            appContext.contentResolver.openOutputStream(fallbackDoc, "wt")?.use { out ->
                                BufferedOutputStream(out, IO_BUFFER_BYTES).use { bos ->
                                    BrowserBackupZipCodec.streamCopyWithSha256(
                                        input = input,
                                        output = bos,
                                        maxBytes = MAX_BACKUP_FILE_BYTES.toLong(),
                                        checkCancelled = { ctx.ensureActive() },
                                    )
                                }
                            } ?: throw IllegalStateException("Could not open final backup output stream")
                        }
                        verifyDocumentMatches(fallbackDoc, expectedSize, expectedSha) { ctx.ensureActive() }
                        runCatching { DocumentsContract.deleteDocument(appContext.contentResolver, tempDocUri!!) }
                        tempDocUri = null
                        fallbackDoc
                    } catch (e: Throwable) {
                        runCatching { DocumentsContract.deleteDocument(appContext.contentResolver, fallbackDoc) }
                        throw e
                    }
                }
                tempDocUri = null
                finalUriString = finalUri.toString()

                markStage("max_cap", 95, "Applying Max Cap")
                updateJobProgress(jobHandle, 95, "Checking retention limit ($effectiveCap)")
                deletedNames = enforceMaxCap(appContext, targetFolderUri, effectiveCap)
            }

            val finishPerfMs = android.os.SystemClock.elapsedRealtime()
            if (stageTimings.isNotEmpty()) {
                stageTimings[stageTimings.lastIndex] =
                    "${stageTimings.last()}=${finishPerfMs - lastStageStartMs}ms"
            }
            Log.i(
                TAG,
                "Backup timing ($fileName, $expectedSize B, total=${finishPerfMs - perfStartMs}ms): ${stageTimings.joinToString(", ")}",
            )
            onProgressChanged(100, "Completed")

            if (isAuto) {
                val resolvedPeriod = periodKey ?: settings.backupScheduleConfig().periodKeyFor(nowMs)
                repository.setBackupLastRun(resolvedPeriod, nowMs)
            }

            finishProcessJob(
                handle = jobHandle,
                type = ProcessJobType.EXPORT,
                displayName = "$jobLabel ($fileName)",
                status = ProcessJobStatus.COMPLETED,
                summary = if (deletedNames.isNotEmpty()) {
                    "Saved $fileName ($expectedSize bytes), pruned ${deletedNames.size} old backup(s)"
                } else {
                    "Saved $fileName ($expectedSize bytes)"
                },
                destination = "$destinationLabel/$fileName",
                nowMs = nowMs,
            )

            BackupRunResult.Success(
                fileName = fileName,
                fileUri = finalUriString,
                sizeBytes = expectedSize,
                createdAtMs = nowMs,
                deletedOldFiles = deletedNames,
                snapshot = snapshot,
                destinationType = destinationType,
            )
        } catch (ce: CancellationException) {
            if (tempDocUri != null) {
                runCatching { DocumentsContract.deleteDocument(appContext.contentResolver, tempDocUri!!) }
            }
            finishProcessJob(
                handle = jobHandle,
                type = ProcessJobType.EXPORT,
                displayName = "$jobLabel ($fileName)",
                status = ProcessJobStatus.CANCELLED,
                summary = "Backup cancelled",
                destination = destinationLabel,
                nowMs = nowMs,
            )
            throw ce
        } catch (t: Throwable) {
            if (tempDocUri != null) {
                runCatching { DocumentsContract.deleteDocument(appContext.contentResolver, tempDocUri!!) }
            }
            val reason = t.message?.takeIf { it.isNotBlank() } ?: "Backup failed"
            finishProcessJob(
                handle = jobHandle,
                type = ProcessJobType.EXPORT,
                displayName = "$jobLabel ($fileName)",
                status = ProcessJobStatus.FAILED,
                summary = "Backup failed",
                errorMessage = reason,
                destination = destinationLabel,
                nowMs = nowMs,
            )
            BackupRunResult.Failure(reason = reason, throwable = t)
        } finally {
            runCatching { if (localTempZip.exists()) localTempZip.delete() }
        }
    }

    /**
     * Streams a verified backup copy directly to a user-selected SAF document URI.
     */
    suspend fun exportToDocumentUri(
        targetUri: Uri,
        suggestedName: String,
        profile: BackupProfile = BackupProfile.builtInFull(),
        overrideCategories: Set<BackupCategory>? = null,
    ): BackupRunResult = withContext(Dispatchers.IO) {
        val ctx = currentCoroutineContext()
        val nowMs = System.currentTimeMillis()
        val jobHandle = startProcessJob(
            type = ProcessJobType.EXPORT,
            displayName = "Export Backup ($suggestedName)",
            description = "Exporting backup copy • ${profile.name}",
            destination = suggestedName,
            dedupeKey = "backup_export_picker",
        )
        val cacheDir = File(appContext.cacheDir, "backup_stream").apply { mkdirs() }
        val localTempZip = File(cacheDir, "export_${UUID.randomUUID()}.tmp")
        try {
            updateJobProgress(jobHandle, 20, "Building snapshot")
            val snapshot = buildSnapshot(profile = profile, overrideCategories = overrideCategories)
            updateJobProgress(jobHandle, 50, "Streaming ZIP & SHA-256")
            BrowserBackupZipCodec.encodeToZipFile(
                snapshot = snapshot,
                outputFile = localTempZip,
                tempDir = cacheDir,
                checkCancelled = { ctx.ensureActive() },
            )
            val check = BrowserBackupZipCodec.decodeZipFromFile(
                zipFile = localTempZip,
                tempDir = cacheDir,
                checkCancelled = { ctx.ensureActive() },
            )
            if (check !is BackupParseResult.Success) {
                throw IllegalStateException("Backup verification failed before export")
            }
            val expectedSize = localTempZip.length()
            updateJobProgress(jobHandle, 80, "Writing export file")
            BufferedInputStream(FileInputStream(localTempZip), IO_BUFFER_BYTES).use { input ->
                appContext.contentResolver.openOutputStream(targetUri, "wt")?.use { out ->
                    BufferedOutputStream(out, IO_BUFFER_BYTES).use { bos ->
                        BrowserBackupZipCodec.streamCopyWithSha256(
                            input = input,
                            output = bos,
                            maxBytes = MAX_BACKUP_FILE_BYTES.toLong(),
                            checkCancelled = { ctx.ensureActive() },
                        )
                    }
                } ?: throw IllegalStateException("Could not open export destination")
            }

            finishProcessJob(
                handle = jobHandle,
                type = ProcessJobType.EXPORT,
                displayName = "Export Backup ($suggestedName)",
                status = ProcessJobStatus.COMPLETED,
                summary = "Exported $suggestedName ($expectedSize bytes)",
                destination = suggestedName,
                nowMs = nowMs,
            )
            BackupRunResult.Success(
                fileName = suggestedName,
                fileUri = targetUri.toString(),
                sizeBytes = expectedSize,
                createdAtMs = nowMs,
                snapshot = snapshot,
            )
        } catch (ce: CancellationException) {
            finishProcessJob(
                handle = jobHandle,
                type = ProcessJobType.EXPORT,
                displayName = "Export Backup ($suggestedName)",
                status = ProcessJobStatus.CANCELLED,
                summary = "Export cancelled",
                destination = suggestedName,
                nowMs = nowMs,
            )
            throw ce
        } catch (t: Throwable) {
            val reason = t.message?.takeIf { it.isNotBlank() } ?: "Export failed"
            finishProcessJob(
                handle = jobHandle,
                type = ProcessJobType.EXPORT,
                displayName = "Export Backup ($suggestedName)",
                status = ProcessJobStatus.FAILED,
                summary = "Export failed",
                errorMessage = reason,
                destination = suggestedName,
                nowMs = nowMs,
            )
            BackupRunResult.Failure(reason = reason, throwable = t)
        } finally {
            runCatching { if (localTempZip.exists()) localTempZip.delete() }
        }
    }

    /**
     * Streams a local SAF document URI to a temporary cache file and validates it incrementally.
     */
    suspend fun readAndValidate(uri: Uri, fallbackDisplayName: String = "backup.zip"): BackupValidationResult =
        withContext(Dispatchers.IO) {
            val ctx = currentCoroutineContext()
            val fileName = SafLibrarySaver.queryDocumentDisplayName(appContext, uri)
                .takeIf { it.isNotBlank() } ?: fallbackDisplayName
            val cacheDir = File(appContext.cacheDir, "backup_stream").apply { mkdirs() }
            val tempZip = File(cacheDir, "read_${UUID.randomUUID()}.tmp")
            try {
                val rawSize = runCatching {
                    appContext.contentResolver.openInputStream(uri)?.use { input ->
                        BufferedOutputStream(FileOutputStream(tempZip), IO_BUFFER_BYTES).use { out ->
                            BrowserBackupZipCodec.streamCopyWithSha256(
                                input = input,
                                output = out,
                                maxBytes = MAX_BACKUP_FILE_BYTES.toLong(),
                                checkCancelled = { ctx.ensureActive() },
                            ).first
                        }
                    }
                }.getOrNull() ?: return@withContext BackupValidationResult(
                    fileName = fileName,
                    uriString = uri.toString(),
                    rawSizeBytes = 0L,
                    parseResult = BackupParseResult.Invalid(BackupInvalidReason.CORRUPT_ARCHIVE),
                )

                val parseResult = BrowserBackupZipCodec.decodeAutoFromFile(
                    file = tempZip,
                    tempDir = cacheDir,
                    checkCancelled = { ctx.ensureActive() },
                )
                BackupValidationResult(
                    fileName = fileName,
                    uriString = uri.toString(),
                    rawSizeBytes = rawSize,
                    parseResult = parseResult,
                )
            } finally {
                runCatching { if (tempZip.exists()) tempZip.delete() }
            }
        }

    /**
     * Downloads an SMB backup archive into a temporary cache file, validates it via streaming
     * SHA-256 checks, and guarantees cleanup of temp files.
     */
    suspend fun readAndValidateSmbBackup(item: BackupFileItem): BackupValidationResult =
        withContext(Dispatchers.IO) {
            val ctx = currentCoroutineContext()
            val smbConfig = repository.settings.first().smbStorageConfig()
            val server = smbConfig.findById(item.smbServerId)
                ?: return@withContext BackupValidationResult(
                    fileName = item.fileName,
                    uriString = item.docUri,
                    rawSizeBytes = 0L,
                    parseResult = BackupParseResult.Invalid(BackupInvalidReason.CORRUPT_ARCHIVE),
                )
            val password = if (server.anonymous) null else smbVault.getPassword(server.id)
            val cacheDir = File(appContext.cacheDir, "backup_stream").apply { mkdirs() }
            val tempZip = File(cacheDir, "smb_${UUID.randomUUID()}.tmp")
            try {
                val downloadResult = SmbBackupTransport.downloadBackupToFile(
                    profile = server,
                    password = password,
                    fileName = item.fileName,
                    targetFile = tempZip,
                    maxBytes = MAX_BACKUP_FILE_BYTES.toLong(),
                )
                if (downloadResult.isFailure) {
                    return@withContext BackupValidationResult(
                        fileName = item.fileName,
                        uriString = item.docUri,
                        rawSizeBytes = 0L,
                        parseResult = BackupParseResult.Invalid(BackupInvalidReason.CORRUPT_ARCHIVE),
                        readErrorMessage = downloadResult.exceptionOrNull()?.message
                            ?.takeIf { it.isNotBlank() }
                            ?: "ไม่สามารถดาวน์โหลดไฟล์สำรองจาก SMB ได้",
                    )
                }
                val parseResult = BrowserBackupZipCodec.decodeAutoFromFile(
                    file = tempZip,
                    tempDir = cacheDir,
                    checkCancelled = { ctx.ensureActive() },
                )
                BackupValidationResult(
                    fileName = item.fileName,
                    uriString = item.docUri,
                    rawSizeBytes = tempZip.length(),
                    parseResult = parseResult,
                )
            } finally {
                runCatching { if (tempZip.exists()) tempZip.delete() }
            }
        }

    /**
     * Authoritative restore execution for selective or full backups.
     * Single Process Center job lifecycle is managed here (callers should NOT create a duplicate job).
     */
    suspend fun applyRestore(
        snapshot: BrowserBackupSnapshot,
        mode: ImportMode,
        sourceName: String,
        fallbackHomeTitle: String,
        selectedCategories: Set<BackupCategory>? = null,
    ): Result<BackupApplyReport> = withContext(Dispatchers.IO) {
        val nowMs = System.currentTimeMillis()
        val effectiveCategories = BackupCategory.expandDependencies(
            selectedCategories ?: BackupCategory.ALL_SET,
        )
        val jobHandle = startProcessJob(
            type = ProcessJobType.IMPORT,
            displayName = "Restore Backup ($sourceName)",
            description = "Restoring ${effectiveCategories.size} categories (${mode.name})",
            source = sourceName,
            dedupeKey = "backup_import",
            isExclusiveDatabaseJob = true,
        )
        try {
            updateJobProgress(jobHandle, 25, "Applying selected categories")
            val installedIds = runCatching {
                extensionsProvider().map { it.id }.toSet()
            }.getOrDefault(emptySet())
            val report = repository.applyBackupSnapshot(
                snapshot = snapshot,
                mode = mode,
                fallbackHomeTitle = fallbackHomeTitle,
                permissionChecker = { uri -> SafLibrarySaver.hasValidTreePermission(appContext, uri) },
                installedExtensionIds = installedIds,
                selectedCategories = effectiveCategories,
            )

            updateJobProgress(jobHandle, 75, "Updating metadata")
            if (BackupCategory.EXTENSIONS in effectiveCategories) {
                val encodedPending = BrowserDataBackupCodec.encodeExtensionsList(report.extensionsToReinstall)
                repository.setBackupExtensionsToReinstallJson(encodedPending)
            }

            if (BackupCategory.AD_FILTER_LISTS in effectiveCategories &&
                (snapshot.adFilterLists.isNotEmpty() || mode == ImportMode.REPLACE)
            ) {
                runCatching {
                    AdFilterController.getInstance(appContext).applyFilterPreferences(
                        items = snapshot.adFilterLists.map { rec ->
                            AdFilterController.FilterListPreferenceSpec(
                                name = rec.name,
                                url = rec.url,
                                isEnabled = rec.isEnabled,
                            )
                        },
                        replaceExisting = (mode == ImportMode.REPLACE),
                    )
                }
            }

            finishProcessJob(
                handle = jobHandle,
                type = ProcessJobType.IMPORT,
                displayName = "Restore Backup ($sourceName)",
                status = ProcessJobStatus.COMPLETED,
                summary = "Restored ${report.importedBookmarks} bookmarks, ${report.importedTabs} tabs, ${report.importedHistory} history",
                source = sourceName,
                nowMs = nowMs,
            )
            Result.success(report)
        } catch (t: Throwable) {
            val reason = t.message?.takeIf { it.isNotBlank() } ?: "Restore failed"
            finishProcessJob(
                handle = jobHandle,
                type = ProcessJobType.IMPORT,
                displayName = "Restore Backup ($sourceName)",
                status = ProcessJobStatus.FAILED,
                summary = "Restore failed",
                errorMessage = reason,
                source = sourceName,
                nowMs = nowMs,
            )
            Result.failure(t)
        }
    }

    private fun verifyDocumentMatches(
        docUri: Uri,
        expectedSize: Long,
        expectedSha256: String,
        checkCancelled: () -> Unit,
    ) {
        val (size, actualSha) = appContext.contentResolver.openInputStream(docUri)?.use { input ->
            BrowserBackupZipCodec.streamCopyWithSha256(
                input = input,
                output = NullOutputStream,
                maxBytes = MAX_BACKUP_FILE_BYTES.toLong(),
                checkCancelled = checkCancelled,
            )
        } ?: throw IllegalStateException("Could not read back written backup file for verification")
        if (size != expectedSize) {
            throw IllegalStateException("Written backup size mismatch ($size != $expectedSize)")
        }
        if (!actualSha.equals(expectedSha256, ignoreCase = true)) {
            throw IllegalStateException("Written backup SHA-256 checksum mismatch")
        }
    }

    private object NullOutputStream : java.io.OutputStream() {
        override fun write(b: Int) = Unit
        override fun write(b: ByteArray, off: Int, len: Int) = Unit
    }

    private data class JobHandle(val jobId: String?, val managedByCenter: Boolean)

    private suspend fun startProcessJob(
        type: ProcessJobType,
        displayName: String,
        description: String,
        source: String = "",
        destination: String = "",
        dedupeKey: String = "",
        isExclusiveDatabaseJob: Boolean = false,
    ): JobHandle {
        val center = processCenterProvider() ?: return JobHandle(null, false)
        val result = runCatching {
            center.submitJob(
                JobSubmissionRequest(
                    type = type,
                    displayName = displayName,
                    description = description,
                    sourceLocation = source,
                    destinationLocation = destination,
                    totalItems = 100,
                    dedupeKey = dedupeKey,
                    isExclusiveDatabaseJob = isExclusiveDatabaseJob,
                    allowQueueing = false,
                ),
            )
        }.getOrNull()
        return when (result) {
            is JobSubmissionResult.Accepted -> JobHandle(result.job.jobId, true)
            is JobSubmissionResult.Queued -> JobHandle(result.job.jobId, true)
            else -> JobHandle(null, false)
        }
    }

    private suspend fun updateJobProgress(handle: JobHandle, percent: Int, stage: String) {
        if (!handle.managedByCenter || handle.jobId == null) return
        val center = processCenterProvider() ?: return
        runCatching {
            center.updateProgress(
                jobId = handle.jobId,
                completedItems = percent,
                totalItems = 100,
                currentStage = stage,
                progressPercent = percent,
            )
        }
    }

    private suspend fun finishProcessJob(
        handle: JobHandle,
        type: ProcessJobType,
        displayName: String,
        status: ProcessJobStatus,
        summary: String,
        source: String = "",
        destination: String = "",
        errorMessage: String = "",
        nowMs: Long = System.currentTimeMillis(),
    ) {
        if (handle.managedByCenter && handle.jobId != null) {
            val center = processCenterProvider()
            if (center != null) {
                runCatching {
                    center.completeJob(
                        jobId = handle.jobId,
                        finalStatus = status,
                        completedItems = if (status == ProcessJobStatus.COMPLETED) 100 else 0,
                        totalItems = 100,
                        failedItems = if (status == ProcessJobStatus.FAILED) 1 else 0,
                        summaryMessage = summary,
                        errorMessage = errorMessage,
                    )
                }
                return
            }
        }
        recordStandaloneJob(
            type = type,
            displayName = displayName,
            status = status,
            source = source,
            destination = destination,
            summary = summary,
            errorMessage = errorMessage,
            nowMs = nowMs,
        )
    }

    private suspend fun recordStandaloneJob(
        type: ProcessJobType,
        displayName: String,
        status: ProcessJobStatus,
        source: String = "",
        destination: String = "",
        summary: String = "",
        errorMessage: String = "",
        nowMs: Long = System.currentTimeMillis(),
    ) {
        val jobId = "backup-${UUID.randomUUID()}"
        runCatching {
            repository.upsertProcessJob(
                ProcessJobEntity(
                    jobId = jobId,
                    jobType = type.id,
                    displayName = displayName,
                    description = summary.ifBlank { errorMessage },
                    sourceLocation = source,
                    destinationLocation = destination,
                    createdAtUtcMs = nowMs,
                    startedAtUtcMs = nowMs,
                    updatedAtUtcMs = nowMs,
                    completedAtUtcMs = nowMs,
                    status = status.id,
                    currentStage = status.label,
                    progressPercent = if (status == ProcessJobStatus.COMPLETED) 100 else 0,
                    completedItems = if (status == ProcessJobStatus.COMPLETED) 1 else 0,
                    totalItems = 1,
                    failedItems = if (status == ProcessJobStatus.FAILED) 1 else 0,
                    errorMessage = errorMessage,
                ),
            )
            repository.insertProcessActivityLog(
                ProcessActivityLogEntity(
                    jobId = jobId,
                    timestampUtcMs = nowMs,
                    operationType = type.id,
                    category = type.logCategory.id,
                    severity = if (status == ProcessJobStatus.FAILED) {
                        ProcessLogSeverity.ERROR.id
                    } else {
                        ProcessLogSeverity.INFO.id
                    },
                    sourceRef = source,
                    destinationRef = destination,
                    description = if (errorMessage.isNotBlank()) "$displayName: $errorMessage" else "$displayName: $summary",
                    result = status.label,
                ),
            )
        }
    }

    companion object {
        private const val TAG = "BackupService"
        private const val IO_BUFFER_BYTES = 16 * 1024
        const val FOLDER_NAME = "2seekr-backup"
        const val LEGACY_WORKSPACE_FOLDER_NAME = "2seekr-gecko"
        const val MAX_BACKUP_FILE_BYTES = 48 * 1024 * 1024 // 48 MiB safety cap

        val BACKUP_FILE_REGEX = Regex("^2seekr-backup-(\\d{8})-(\\d{6})-(manual|auto)\\.zip$")

        fun buildBackupFileName(
            timestampMs: Long,
            isAuto: Boolean,
            timeZone: TimeZone = TimeZone.getDefault(),
        ): String {
            val fmt = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).apply {
                this.timeZone = timeZone
            }
            val stamp = fmt.format(Date(timestampMs))
            val suffix = if (isAuto) "auto" else "manual"
            return "2seekr-backup-$stamp-$suffix.zip"
        }

        fun parseBackupFileName(
            fileName: String,
            timeZone: TimeZone = TimeZone.getDefault(),
        ): ParsedBackupFileName? {
            val match = BACKUP_FILE_REGEX.matchEntire(fileName.trim()) ?: return null
            val datePart = match.groupValues[1]
            val timePart = match.groupValues[2]
            val isAuto = match.groupValues[3] == "auto"
            val parsedMs = runCatching {
                SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).apply {
                    this.timeZone = timeZone
                    isLenient = false
                }.parse("$datePart-$timePart")?.time
            }.getOrNull() ?: return null
            return ParsedBackupFileName(timestampMs = parsedMs, isAuto = isAuto)
        }

        data class ParsedBackupFileName(val timestampMs: Long, val isAuto: Boolean)

        fun legacyRootTreeUriFromFolder(context: Context, childFolderUri: String): Uri? {
            if (childFolderUri.isBlank()) return null
            return runCatching {
                val childUri = Uri.parse(childFolderUri)
                val treeDocId = DocumentsContract.getTreeDocumentId(childUri)
                val childDocId = SafLibrarySaver.directoryDocumentId(childUri)
                if (treeDocId.isBlank() || childDocId.isBlank() || treeDocId == childDocId) {
                    return@runCatching null
                }
                val name = SafLibrarySaver.suggestFolderDisplayName(context, childUri)
                val matchesKnownChild = name.equals(LibraryDirectoryConfig.DEFAULT_MANGA_LIBRARY_NAME, ignoreCase = true) ||
                    name.equals("Manga", ignoreCase = true) ||
                    name.equals(LEGACY_WORKSPACE_FOLDER_NAME, ignoreCase = true)
                if (!matchesKnownChild) return@runCatching null
                val authority = childUri.authority ?: return@runCatching null
                DocumentsContract.buildTreeDocumentUri(authority, treeDocId)
            }.getOrNull()
        }

        fun ensureBackupFolder(context: Context, rootTreeUri: Uri): Uri? = runCatching {
            SafLibrarySaver.ensureSubdirectoryTreeUri(
                context = context,
                parentTreeUri = rootTreeUri,
                preferredName = FOLDER_NAME,
            )
        }.getOrNull()

        fun listBackupFiles(context: Context, backupFolderUri: String): List<BackupFileItem> = runCatching {
            val treeUri = Uri.parse(backupFolderUri)
            val parentDocId = SafLibrarySaver.directoryDocumentId(treeUri)
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
            val projection = arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
                DocumentsContract.Document.COLUMN_SIZE,
                DocumentsContract.Document.COLUMN_LAST_MODIFIED,
            )
            val items = ArrayList<BackupFileItem>()
            context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                val sizeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
                val modIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
                while (cursor.moveToNext()) {
                    val mime = if (mimeIdx >= 0) cursor.getString(mimeIdx).orEmpty() else ""
                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) continue
                    val name = if (nameIdx >= 0) cursor.getString(nameIdx)?.trim().orEmpty() else ""
                    val parsed = parseBackupFileName(name) ?: continue
                    val docId = if (idIdx >= 0) cursor.getString(idIdx).orEmpty() else continue
                    val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                    val size = if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) cursor.getLong(sizeIdx) else 0L
                    val lastMod = if (modIdx >= 0 && !cursor.isNull(modIdx)) cursor.getLong(modIdx) else parsed.timestampMs
                    items.add(
                        BackupFileItem(
                            fileName = name,
                            docUri = docUri.toString(),
                            sizeBytes = size,
                            createdAtMs = parsed.timestampMs.takeIf { it > 0L } ?: lastMod,
                            isAuto = parsed.isAuto,
                            source = BackupDestinationType.LOCAL,
                        ),
                    )
                }
            }
            items.sortedWith(compareByDescending<BackupFileItem> { it.createdAtMs }.thenByDescending { it.fileName })
                .map { item -> item.copy(isLocked = readBackupLockState(context, item.docUri)) }
        }.getOrDefault(emptyList())

        private fun readBackupLockState(context: Context, docUri: String): Boolean {
            val tempDir = File(context.cacheDir, "backup_lock_scan").apply { mkdirs() }
            val temp = runCatching { File.createTempFile("scan_", ".zip", tempDir) }.getOrNull() ?: return true
            return try {
                context.contentResolver.openInputStream(Uri.parse(docUri))?.use { input ->
                    FileOutputStream(temp).use { output -> input.copyTo(output, IO_BUFFER_BYTES) }
                } ?: return true
                val parsed = BrowserBackupZipCodec.decodeZipFromFile(temp, tempDir)
                (parsed as? BackupParseResult.Success)?.snapshot?.isLocked ?: true
            } catch (_: Throwable) {
                true
            } finally {
                temp.delete()
            }
        }

        fun enforceMaxCap(context: Context, backupFolderUri: String, maxCap: Int): List<String> {
            val safeCap = BackupScheduleConfig.clampMaxCap(maxCap)
            val all = listBackupFiles(context, backupFolderUri).filterNot { it.isLocked }
            if (all.size <= safeCap) return emptyList()
            val toDelete = all.drop(safeCap)
            val deleted = ArrayList<String>(toDelete.size)
            toDelete.forEach { item ->
                if (BACKUP_FILE_REGEX.matches(item.fileName)) {
                    val ok = runCatching {
                        DocumentsContract.deleteDocument(context.contentResolver, Uri.parse(item.docUri))
                    }.getOrDefault(false)
                    if (ok) deleted.add(item.fileName)
                }
            }
            return deleted
        }

        /**
         * Pure-JVM helper implementing the streaming temp -> verify -> rename -> prune pipeline
         * against a local [File] directory (used for unit testing).
         */
        fun writeVerifiedBackupToDirectory(
            directory: File,
            snapshot: BrowserBackupSnapshot,
            timestampMs: Long,
            isAuto: Boolean,
            maxCap: Int,
            corruptBeforeVerify: Boolean = false,
        ): Result<Pair<File, List<String>>> = runCatching {
            if (!directory.exists() && !directory.mkdirs()) {
                throw IllegalStateException("Could not create backup directory")
            }
            val fileName = buildBackupFileName(timestampMs, isAuto)
            val tempFile = File(directory, "$fileName.tmp")
            val finalFile = File(directory, fileName)
            if (finalFile.exists()) {
                val existing = BrowserBackupZipCodec.decodeZipFromFile(finalFile, directory)
                val existingSnapshot = (existing as? BackupParseResult.Success)?.snapshot
                if (existingSnapshot?.isLocked != false) {
                    throw IllegalStateException("ไม่สามารถเขียนทับไฟล์สำรองที่ล็อกหรืออ่านสถานะล็อกไม่ได้")
                }
            }
            try {
                BrowserBackupZipCodec.encodeToZipFile(snapshot, tempFile, directory)
                if (corruptBeforeVerify && tempFile.length() > 16L) {
                    val bytes = tempFile.readBytes()
                    bytes[bytes.size / 2] = (bytes[bytes.size / 2].toInt() xor 0xFF).toByte()
                    tempFile.writeBytes(bytes)
                }
                val verify = BrowserBackupZipCodec.decodeZipFromFile(tempFile, directory)
                if (verify !is BackupParseResult.Success) {
                    throw IllegalStateException("Verification failed: $verify")
                }
                if (!tempFile.renameTo(finalFile)) {
                    tempFile.copyTo(finalFile, overwrite = false)
                    tempFile.delete()
                }
                val deleted = pruneLocalDirectory(directory, BackupScheduleConfig.clampMaxCap(maxCap))
                finalFile to deleted
            } catch (t: Throwable) {
                if (tempFile.exists()) tempFile.delete()
                throw t
            }
        }

        fun pruneLocalDirectory(directory: File, maxCap: Int): List<String> {
            val safeCap = BackupScheduleConfig.clampMaxCap(maxCap)
            val matching = directory.listFiles()
                ?.filter { it.isFile && BACKUP_FILE_REGEX.matches(it.name) }
                ?.mapNotNull { f ->
                    val parsed = parseBackupFileName(f.name) ?: return@mapNotNull null
                    val decoded = BrowserBackupZipCodec.decodeZipFromFile(f, directory)
                    val isLocked = (decoded as? BackupParseResult.Success)?.snapshot?.isLocked ?: true
                    if (isLocked) return@mapNotNull null
                    Triple(f, parsed.timestampMs, f.name)
                }
                ?.sortedWith(compareByDescending<Triple<File, Long, String>> { it.second }.thenByDescending { it.third })
                ?: return emptyList()
            if (matching.size <= safeCap) return emptyList()
            val deleted = mutableListOf<String>()
            matching.drop(safeCap).forEach { (file, _, name) ->
                if (file.delete()) deleted.add(name)
            }
            return deleted
        }
    }
}
