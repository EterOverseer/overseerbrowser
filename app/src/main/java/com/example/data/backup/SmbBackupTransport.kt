package com.example.data.backup

import com.hierynomus.msdtyp.AccessMask
import com.hierynomus.msfscc.FileAttributes
import com.hierynomus.msfscc.fileinformation.FileIdBothDirectoryInformation
import com.hierynomus.mssmb2.SMB2CreateDisposition
import com.hierynomus.mssmb2.SMB2CreateOptions
import com.hierynomus.mssmb2.SMB2ShareAccess
import com.hierynomus.smbj.SMBClient
import com.hierynomus.smbj.SmbConfig
import com.hierynomus.smbj.auth.AuthenticationContext
import com.hierynomus.smbj.share.DiskShare
import com.hierynomus.smbj.share.File as SmbFile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.EnumSet
import java.util.concurrent.TimeUnit

/**
 * Real SMB2/SMB3 backup transport built on `com.hierynomus:smbj`.
 *
 * SECURITY INVARIANTS:
 * - Never logs passwords, credentials, or auth tokens.
 * - Strictly enforces [BackupService.BACKUP_FILE_REGEX] on delete and prune operations.
 * - Uploads to a `.tmp` file, verifies remote file size & integrity before renaming atomically,
 *   and deletes orphaned `.tmp` files on failure or cancellation.
 */
object SmbBackupTransport {

    private const val CONNECT_TIMEOUT_SEC = 15L
    private const val SOCKET_TIMEOUT_SEC = 30L
    private const val IO_BUFFER_BYTES = 16 * 1024

    data class UploadOutcome(
        val fileName: String,
        val remoteUri: String,
        val sizeBytes: Long,
        val deletedOldFiles: List<String>,
    )

    suspend fun testConnection(
        profile: SmbServerProfile,
        password: String?,
    ): Result<String> = withContext(Dispatchers.IO) {
        val validationError = profile.validate()
        if (validationError != null) {
            return@withContext Result.failure(IllegalArgumentException(validationError))
        }
        runCatching {
            withShare(profile, password) { share ->
                val remoteDir = ensureRemoteDirectory(share, profile.normalizedRemotePath())
                // Verify list access on target directory.
                share.list(remoteDir)
                val targetLabel = buildSmbUri(profile, "")
                "เชื่อมต่อสำเร็จ ($targetLabel)"
            }
        }.onFailure { if (it is CancellationException) throw it }
    }

    suspend fun listBackups(
        profile: SmbServerProfile,
        password: String?,
    ): Result<List<BackupFileItem>> = withContext(Dispatchers.IO) {
        val validationError = profile.validate()
        if (validationError != null) {
            return@withContext Result.failure(IllegalArgumentException(validationError))
        }
        val coroutineContext = currentCoroutineContext()
        runCatching {
            withShare(profile, password) { share ->
                val remoteDir = toSmbPath(profile.normalizedRemotePath())
                if (remoteDir.isNotEmpty() && !share.folderExists(remoteDir)) {
                    return@withShare emptyList()
                }
                val entries: List<FileIdBothDirectoryInformation> = share.list(remoteDir)
                entries.mapNotNull { info ->
                    val name = info.fileName?.trim().orEmpty()
                    if (name.isEmpty() || name == "." || name == "..") return@mapNotNull null
                    val isDir = (info.fileAttributes and FileAttributes.FILE_ATTRIBUTE_DIRECTORY.value) != 0L
                    if (isDir) return@mapNotNull null
                    val parsed = BackupService.parseBackupFileName(name) ?: return@mapNotNull null
                    val modifiedMs = info.lastWriteTime?.toEpochMillis() ?: parsed.timestampMs
                    BackupFileItem(
                        fileName = name,
                        docUri = buildSmbUri(profile, name),
                        sizeBytes = info.endOfFile.coerceAtLeast(0L),
                        createdAtMs = parsed.timestampMs.takeIf { it > 0L } ?: modifiedMs,
                        isAuto = parsed.isAuto,
                        source = BackupDestinationType.SMB,
                        smbServerId = profile.id,
                        isLocked = readBackupLockState(
                            share,
                            joinSmbPath(remoteDir, name),
                            coroutineContext,
                        ),
                    )
                }.sortedWith(
                    compareByDescending<BackupFileItem> { it.createdAtMs }
                        .thenByDescending { it.fileName },
                )
            }
        }.onFailure { if (it is CancellationException) throw it }
    }

    suspend fun setBackupLocked(
        profile: SmbServerProfile,
        password: String?,
        fileName: String,
        locked: Boolean,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val validationError = profile.validate()
        if (validationError != null) {
            return@withContext Result.failure(IllegalArgumentException(validationError))
        }
        if (!BackupService.BACKUP_FILE_REGEX.matches(fileName)) {
            return@withContext Result.failure(IllegalArgumentException("ชื่อไฟล์สำรองไม่ถูกต้อง"))
        }
        val context = currentCoroutineContext()
        runCatching {
            withShare(profile, password) { share ->
                val remoteDir = toSmbPath(profile.normalizedRemotePath())
                val originalPath = joinSmbPath(remoteDir, fileName)
                if (!share.fileExists(originalPath)) throw IllegalStateException("ไม่พบไฟล์สำรองบน SMB")
                val tempDir = File(System.getProperty("java.io.tmpdir") ?: ".", "overseer_backup_lock").apply { mkdirs() }
                val originalTemp = File.createTempFile("original_", ".zip", tempDir)
                val updatedTemp = File.createTempFile("updated_", ".zip", tempDir)
                val verifyTemp = File.createTempFile("verify_", ".zip", tempDir)
                val remoteTempPath = originalPath + "." + java.util.UUID.randomUUID() + ".locktmp"
                val remoteBackupPath = originalPath + "." + java.util.UUID.randomUUID() + ".lockbak"
                try {
                    downloadRemoteFile(share, originalPath, originalTemp, context)
                    val parsed = BrowserBackupZipCodec.decodeZipFromFile(originalTemp, tempDir)
                    val snapshot = (parsed as? BackupParseResult.Success)?.snapshot
                        ?: throw IllegalStateException("ตรวจสอบไฟล์สำรองบน SMB ไม่ผ่าน")
                    if (snapshot.isLocked == locked) return@withShare Unit

                    BrowserBackupZipCodec.encodeToZipFile(snapshot.copy(isLocked = locked), updatedTemp, tempDir)
                    val verifiedLocal = BrowserBackupZipCodec.decodeZipFromFile(updatedTemp, tempDir)
                    val updatedSnapshot = (verifiedLocal as? BackupParseResult.Success)?.snapshot
                        ?: throw IllegalStateException("ตรวจสอบไฟล์สำรองหลังแก้สถานะล็อกไม่ผ่าน")
                    check(updatedSnapshot.isLocked == locked) { "สถานะล็อกใน ZIP ไม่ตรงกัน" }

                    uploadRemoteFile(share, remoteTempPath, updatedTemp, context)
                    downloadRemoteFile(share, remoteTempPath, verifyTemp, context)
                    val expectedSha = BrowserBackupZipCodec.sha256FileHex(updatedTemp) { context.ensureActive() }
                    val actualSha = BrowserBackupZipCodec.sha256FileHex(verifyTemp) { context.ensureActive() }
                    check(expectedSha.equals(actualSha, ignoreCase = true)) { "ตรวจสอบ SHA-256 ของไฟล์ล็อกบน SMB ไม่ผ่าน" }
                    val verifiedRemote = BrowserBackupZipCodec.decodeZipFromFile(verifyTemp, tempDir)
                    val remoteSnapshot = (verifiedRemote as? BackupParseResult.Success)?.snapshot
                        ?: throw IllegalStateException("อ่านไฟล์สำรองที่อัปโหลดขึ้น SMB กลับมาไม่ได้")
                    check(remoteSnapshot.isLocked == locked) { "สถานะล็อกที่อ่านจาก SMB ไม่ตรงกัน" }

                    renameRemoteFile(share, originalPath, remoteBackupPath)
                    try {
                        renameRemoteFile(share, remoteTempPath, originalPath)
                    } catch (replaceError: Throwable) {
                        runCatching { renameRemoteFile(share, remoteBackupPath, originalPath) }
                        throw replaceError
                    }
                    runCatching { if (share.fileExists(remoteBackupPath)) share.rm(remoteBackupPath) }
                    Unit
                } catch (t: Throwable) {
                    runCatching { if (share.fileExists(remoteTempPath)) share.rm(remoteTempPath) }
                    throw t
                } finally {
                    originalTemp.delete()
                    updatedTemp.delete()
                    verifyTemp.delete()
                }
            }
        }.onFailure { if (it is CancellationException) throw it }
    }

    private fun readBackupLockState(
        share: DiskShare,
        remotePath: String,
        coroutineContext: kotlin.coroutines.CoroutineContext,
    ): Boolean {
        val tempDir = File(System.getProperty("java.io.tmpdir") ?: ".", "overseer_backup_lock_scan").apply { mkdirs() }
        val temp = runCatching { File.createTempFile("scan_", ".zip", tempDir) }.getOrNull() ?: return true
        return try {
            downloadRemoteFile(share, remotePath, temp, coroutineContext)
            val parsed = BrowserBackupZipCodec.decodeZipFromFile(temp, tempDir)
            (parsed as? BackupParseResult.Success)?.snapshot?.isLocked ?: true
        } catch (_: Throwable) {
            true
        } finally {
            temp.delete()
        }
    }

    private fun downloadRemoteFile(
        share: DiskShare,
        remotePath: String,
        targetFile: File,
        coroutineContext: kotlin.coroutines.CoroutineContext,
    ) {
        share.openFile(
            remotePath,
            EnumSet.of(AccessMask.GENERIC_READ),
            null,
            EnumSet.of(SMB2ShareAccess.FILE_SHARE_READ),
            SMB2CreateDisposition.FILE_OPEN,
            EnumSet.of(SMB2CreateOptions.FILE_NON_DIRECTORY_FILE),
        ).use { remote ->
            val size = remote.fileInformation.standardInformation.endOfFile
            if (size > BackupService.MAX_BACKUP_FILE_BYTES.toLong()) {
                throw IllegalStateException("ไฟล์สำรองบน SMB มีขนาดเกินกำหนด")
            }
            BufferedInputStream(remote.inputStream, IO_BUFFER_BYTES).use { input ->
                BufferedOutputStream(FileOutputStream(targetFile), IO_BUFFER_BYTES).use { output ->
                    val buffer = ByteArray(IO_BUFFER_BYTES)
                    var total = 0L
                    while (true) {
                        coroutineContext.ensureActive()
                        val read = input.read(buffer)
                        if (read <= 0) break
                        total += read
                        if (total > BackupService.MAX_BACKUP_FILE_BYTES) {
                            throw IllegalStateException("ไฟล์สำรองบน SMB มีขนาดเกินกำหนด")
                        }
                        output.write(buffer, 0, read)
                    }
                    output.flush()
                }
            }
        }
    }

    private fun uploadRemoteFile(
        share: DiskShare,
        remotePath: String,
        sourceFile: File,
        coroutineContext: kotlin.coroutines.CoroutineContext,
    ) {
        share.openFile(
            remotePath,
            EnumSet.of(AccessMask.GENERIC_WRITE, AccessMask.GENERIC_READ, AccessMask.DELETE),
            EnumSet.of(FileAttributes.FILE_ATTRIBUTE_NORMAL),
            EnumSet.of(SMB2ShareAccess.FILE_SHARE_READ),
            SMB2CreateDisposition.FILE_CREATE,
            EnumSet.of(SMB2CreateOptions.FILE_NON_DIRECTORY_FILE),
        ).use { remote ->
            BufferedInputStream(FileInputStream(sourceFile), IO_BUFFER_BYTES).use { input ->
                BufferedOutputStream(remote.outputStream, IO_BUFFER_BYTES).use { output ->
                    val buffer = ByteArray(IO_BUFFER_BYTES)
                    while (true) {
                        coroutineContext.ensureActive()
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                    }
                    output.flush()
                }
            }
            check(remote.fileInformation.standardInformation.endOfFile == sourceFile.length()) {
                "ขนาดไฟล์ที่อัปโหลดไป SMB ไม่ตรงกัน"
            }
        }
    }

    private fun renameRemoteFile(share: DiskShare, sourcePath: String, targetPath: String) {
        share.openFile(
            sourcePath,
            EnumSet.of(AccessMask.DELETE, AccessMask.SYNCHRONIZE),
            EnumSet.of(FileAttributes.FILE_ATTRIBUTE_NORMAL),
            EnumSet.of(
                SMB2ShareAccess.FILE_SHARE_READ,
                SMB2ShareAccess.FILE_SHARE_WRITE,
                SMB2ShareAccess.FILE_SHARE_DELETE,
            ),
            SMB2CreateDisposition.FILE_OPEN,
            EnumSet.of(SMB2CreateOptions.FILE_NON_DIRECTORY_FILE),
        ).use { it.rename(targetPath, false) }
    }

    suspend fun uploadBackupVerified(
        profile: SmbServerProfile,
        password: String?,
        localFile: File,
        fileName: String,
        maxCap: Int,
        onStageChanged: (String) -> Unit = {},
    ): Result<UploadOutcome> = withContext(Dispatchers.IO) {
        val validationError = profile.validate()
        if (validationError != null) {
            return@withContext Result.failure(IllegalArgumentException(validationError))
        }
        if (!BackupService.BACKUP_FILE_REGEX.matches(fileName)) {
            return@withContext Result.failure(IllegalArgumentException("ชื่อไฟล์สำรองไม่ถูกต้อง: $fileName"))
        }
        if (!localFile.exists() || !localFile.isFile) {
            return@withContext Result.failure(IllegalStateException("ไม่พบไฟล์สำรองชั่วคราวสำหรับอัปโหลด"))
        }
        val expectedSize = localFile.length()
        val ctx = currentCoroutineContext()
        runCatching {
            withShare(profile, password) { share ->
                val remoteDir = ensureRemoteDirectory(share, profile.normalizedRemotePath())
                val tempPath = joinSmbPath(remoteDir, "$fileName.tmp")
                val finalPath = joinSmbPath(remoteDir, fileName)
                if (share.fileExists(finalPath) && readBackupLockState(share, finalPath, ctx)) {
                    throw IllegalStateException("ไม่สามารถเขียนทับไฟล์สำรองที่ล็อกหรืออ่านสถานะล็อกไม่ได้")
                }

                try {
                    onStageChanged("Uploading to SMB (${profile.effectiveDisplayName()})")
                    share.openFile(
                        tempPath,
                        EnumSet.of(
                            AccessMask.GENERIC_WRITE,
                            AccessMask.GENERIC_READ,
                            AccessMask.DELETE,
                        ),
                        EnumSet.of(FileAttributes.FILE_ATTRIBUTE_NORMAL),
                        EnumSet.of(SMB2ShareAccess.FILE_SHARE_READ),
                        SMB2CreateDisposition.FILE_OVERWRITE_IF,
                        EnumSet.of(SMB2CreateOptions.FILE_NON_DIRECTORY_FILE),
                    ).use { smbFile ->
                        BufferedInputStream(FileInputStream(localFile), IO_BUFFER_BYTES).use { input ->
                            BufferedOutputStream(smbFile.outputStream, IO_BUFFER_BYTES).use { output ->
                                val buf = ByteArray(IO_BUFFER_BYTES)
                                var written = 0L
                                while (true) {
                                    ctx.ensureActive()
                                    val read = input.read(buf)
                                    if (read <= 0) break
                                    output.write(buf, 0, read)
                                    written += read
                                }
                                output.flush()
                                if (written != expectedSize) {
                                    throw IllegalStateException(
                                        "SMB upload size mismatch ($written != $expectedSize)",
                                    )
                                }
                            }
                        }

                        // Verify remote file length matches local archive before commit.
                        onStageChanged("Verifying SMB file")
                        val remoteSize = smbFile.fileInformation.standardInformation.endOfFile
                        if (remoteSize != expectedSize) {
                            throw IllegalStateException(
                                "SMB remote verification failed ($remoteSize != $expectedSize)",
                            )
                        }
                    }

                    // Rename temp file to final name (re-open with DELETE permission for strict servers).
                    share.openFile(
                        tempPath,
                        EnumSet.of(AccessMask.DELETE, AccessMask.SYNCHRONIZE),
                        EnumSet.of(FileAttributes.FILE_ATTRIBUTE_NORMAL),
                        EnumSet.of(
                            SMB2ShareAccess.FILE_SHARE_READ,
                            SMB2ShareAccess.FILE_SHARE_WRITE,
                            SMB2ShareAccess.FILE_SHARE_DELETE,
                        ),
                        SMB2CreateDisposition.FILE_OPEN,
                        EnumSet.of(SMB2CreateOptions.FILE_NON_DIRECTORY_FILE),
                    ).use { handle: SmbFile ->
                        handle.rename(finalPath, true)
                    }

                    onStageChanged("Applying SMB retention limit")
                    val deletedOld = pruneRemoteBackups(share, remoteDir, maxCap, ctx)
                    UploadOutcome(
                        fileName = fileName,
                        remoteUri = buildSmbUri(profile, fileName),
                        sizeBytes = expectedSize,
                        deletedOldFiles = deletedOld,
                    )
                } catch (t: Throwable) {
                    runCatching {
                        if (share.fileExists(tempPath)) share.rm(tempPath)
                    }
                    throw t
                }
            }
        }.onFailure { if (it is CancellationException) throw it }
    }

    suspend fun downloadBackupToFile(
        profile: SmbServerProfile,
        password: String?,
        fileName: String,
        targetFile: File,
        maxBytes: Long = BackupService.MAX_BACKUP_FILE_BYTES.toLong(),
    ): Result<File> = withContext(Dispatchers.IO) {
        val validationError = profile.validate()
        if (validationError != null) {
            return@withContext Result.failure(IllegalArgumentException(validationError))
        }
        if (!BackupService.BACKUP_FILE_REGEX.matches(fileName)) {
            return@withContext Result.failure(IllegalArgumentException("ชื่อไฟล์สำรองไม่ถูกต้อง: $fileName"))
        }
        val ctx = currentCoroutineContext()
        runCatching {
            withShare(profile, password) { share ->
                val remoteDir = toSmbPath(profile.normalizedRemotePath())
                val remotePath = joinSmbPath(remoteDir, fileName)
                if (!share.fileExists(remotePath)) {
                    throw IllegalStateException("ไม่พบไฟล์สำรองบน SMB: $fileName")
                }
                share.openFile(
                    remotePath,
                    EnumSet.of(AccessMask.GENERIC_READ),
                    null,
                    EnumSet.of(SMB2ShareAccess.FILE_SHARE_READ),
                    SMB2CreateDisposition.FILE_OPEN,
                    EnumSet.of(SMB2CreateOptions.FILE_NON_DIRECTORY_FILE),
                ).use { smbFile ->
                    val remoteSize = smbFile.fileInformation.standardInformation.endOfFile
                    if (remoteSize > maxBytes) {
                        throw IllegalStateException("ไฟล์สำรองมีขนาดใหญ่เกินกำหนด ($remoteSize bytes)")
                    }
                    try {
                        BufferedInputStream(smbFile.inputStream, IO_BUFFER_BYTES).use { input ->
                            BufferedOutputStream(FileOutputStream(targetFile), IO_BUFFER_BYTES).use { output ->
                                val buf = ByteArray(IO_BUFFER_BYTES)
                                var total = 0L
                                while (true) {
                                    ctx.ensureActive()
                                    val read = input.read(buf)
                                    if (read <= 0) break
                                    total += read
                                    if (total > maxBytes) {
                                        throw IllegalStateException("ไฟล์สำรองมีขนาดใหญ่เกินกำหนด")
                                    }
                                    output.write(buf, 0, read)
                                }
                                output.flush()
                            }
                        }
                    } catch (t: Throwable) {
                        runCatching { if (targetFile.exists()) targetFile.delete() }
                        throw t
                    }
                }
                targetFile
            }
        }.onFailure { if (it is CancellationException) throw it }
    }

    suspend fun deleteBackup(
        profile: SmbServerProfile,
        password: String?,
        fileName: String,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val validationError = profile.validate()
        if (validationError != null) {
            return@withContext Result.failure(IllegalArgumentException(validationError))
        }
        if (!BackupService.BACKUP_FILE_REGEX.matches(fileName)) {
            return@withContext Result.failure(IllegalArgumentException("ไม่อนุญาตให้ลบไฟล์ที่ไม่ใช่ไฟล์สำรอง: $fileName"))
        }
        runCatching {
            withShare(profile, password) { share ->
                val remoteDir = toSmbPath(profile.normalizedRemotePath())
                val remotePath = joinSmbPath(remoteDir, fileName)
                if (share.fileExists(remotePath)) {
                    share.rm(remotePath)
                }
            }
        }.onFailure { if (it is CancellationException) throw it }
    }

    private fun pruneRemoteBackups(
        share: DiskShare,
        remoteDir: String,
        maxCap: Int,
        coroutineContext: kotlin.coroutines.CoroutineContext,
    ): List<String> {
        val safeCap = BackupScheduleConfig.clampMaxCap(maxCap)
        val matching = runCatching { share.list(remoteDir) }.getOrNull()
            ?.mapNotNull { info ->
                val name = info.fileName?.trim().orEmpty()
                if (name.isEmpty() || name == "." || name == "..") return@mapNotNull null
                val isDir = (info.fileAttributes and FileAttributes.FILE_ATTRIBUTE_DIRECTORY.value) != 0L
                if (isDir) return@mapNotNull null
                val parsed = BackupService.parseBackupFileName(name) ?: return@mapNotNull null
                Triple(name, parsed.timestampMs, joinSmbPath(remoteDir, name))
            }
            ?.sortedWith(compareByDescending<Triple<String, Long, String>> { it.second }.thenByDescending { it.first })
            ?: return emptyList()
        val unlocked = matching.filterNot { (_, _, fullPath) ->
            readBackupLockState(share, fullPath, coroutineContext)
        }
        if (unlocked.size <= safeCap) return emptyList()
        val deleted = mutableListOf<String>()
        unlocked.drop(safeCap).forEach { (name, _, fullPath) ->
            if (BackupService.BACKUP_FILE_REGEX.matches(name)) {
                val ok = runCatching {
                    share.rm(fullPath)
                    true
                }.getOrDefault(false)
                if (ok) deleted.add(name)
            }
        }
        return deleted
    }

    private fun <T> withShare(
        profile: SmbServerProfile,
        password: String?,
        block: (DiskShare) -> T,
    ): T {
        val config = SmbConfig.builder()
            .withTimeout(CONNECT_TIMEOUT_SEC, TimeUnit.SECONDS)
            .withSoTimeout(SOCKET_TIMEOUT_SEC, TimeUnit.SECONDS)
            .withDfsEnabled(true)
            .build()
        val client = SMBClient(config)
        return client.use { c ->
            val connection = c.connect(profile.host.trim(), profile.port.coerceIn(1, 65535))
            connection.use { conn ->
                val authContext = if (profile.anonymous) {
                    AuthenticationContext.anonymous()
                } else {
                    AuthenticationContext(
                        profile.username.trim(),
                        (password ?: "").toCharArray(),
                        profile.domain.trim(),
                    )
                }
                val session = conn.authenticate(authContext)
                session.use { sess ->
                    val share = sess.connectShare(profile.shareName.trim().trim('/', '\\')) as? DiskShare
                        ?: throw IllegalStateException("Share '${profile.shareName}' ไม่ใช่ Disk Share")
                    share.use(block)
                }
            }
        }
    }

    private fun ensureRemoteDirectory(share: DiskShare, normalizedPath: String): String {
        val segments = normalizedPath.split('/').filter { it.isNotBlank() }
        var current = ""
        for (segment in segments) {
            current = if (current.isEmpty()) segment else "$current\\$segment"
            if (!share.folderExists(current)) {
                share.mkdir(current)
            }
        }
        return current
    }

    private fun toSmbPath(normalizedPath: String): String =
        normalizedPath.replace('/', '\\').trim('\\')

    private fun joinSmbPath(dir: String, fileName: String): String =
        if (dir.isBlank()) fileName else "$dir\\$fileName"

    fun buildSmbUri(profile: SmbServerProfile, fileName: String): String {
        val dir = profile.normalizedRemotePath().trim('/')
        val share = profile.shareName.trim().trim('/', '\\')
        val hostPart = "${profile.host.trim()}:${profile.port}"
        val parts = listOf(share, dir, fileName).filter { it.isNotBlank() }
        return "smb://$hostPart/${parts.joinToString("/")}"
    }
}
