package com.example.data.backup

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.BufferedWriter
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.io.OutputStreamWriter
import java.security.DigestInputStream
import java.security.DigestOutputStream
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Streaming pure-Kotlin ZIP backup archive codec producing and verifying:
 * - `manifest.json` (format, schema version, app version, timestamp, profile metadata,
 *   includedCategories, SHA-256 checksums, real counts)
 * - `data/app-data.json` (history, activeTabId, tabs [no WebView blobs], tabGroups, bookmarks,
 *   readingProgress, seriesPresets, mangaTags, siteSettings, customBlockRules, extensions,
 *   downloads, finished process jobs & logs)
 * - `data/settings.json` (non-sensitive preferences via BackupSettingsRegistry, directories config,
 *   and ad filter list URLs/states)
 *
 * Uses buffered chunked I/O and streaming SHA-256 ([DigestOutputStream] / [DigestInputStream])
 * so large archives do not hold multiple full copies in RAM. Also preserves [encodeToZipBytes]
 * and [decodeZip] wrappers for unit tests and legacy `.json` auto-detection via [decodeAuto].
 */
object BrowserBackupZipCodec {

    const val ENTRY_MANIFEST = "manifest.json"
    const val ENTRY_APP_DATA = "data/app-data.json"
    const val ENTRY_SETTINGS = "data/settings.json"

    private const val IO_BUFFER_BYTES = 16 * 1024
    private const val MAX_ENTRY_BYTES = 32 * 1024 * 1024 // 32 MiB defensive limit
    private const val MAX_STREAM_ENTRY_BYTES = 64L * 1024L * 1024L // 64 MiB streaming safety cap

    /**
     * Streams [snapshot] directly to [outputFile] using small buffered temp files for single-pass
     * SHA-256 computation so `manifest.json` remains the first entry in the archive.
     */
    fun encodeToZipFile(
        snapshot: BrowserBackupSnapshot,
        outputFile: File,
        tempDir: File = outputFile.parentFile ?: File(System.getProperty("java.io.tmpdir") ?: "."),
        checkCancelled: () -> Unit = {},
        onProgress: (Int) -> Unit = {},
    ): File {
        if (!tempDir.exists()) tempDir.mkdirs()
        val boundedSnapshot = trimAppDataToFitLimit(snapshot)
        val appDataTmp = File.createTempFile("ts_app_", ".json", tempDir)
        val settingsTmp = File.createTempFile("ts_set_", ".json", tempDir)
        try {
            checkCancelled()
            onProgress(15)
            val appDataSha = writeStreamWithSha256(appDataTmp) { writer ->
                writeAppDataJson(writer, boundedSnapshot)
            }

            checkCancelled()
            onProgress(40)
            val settingsSha = writeStreamWithSha256(settingsTmp) { writer ->
                writeSettingsJson(writer, boundedSnapshot)
            }

            checkCancelled()
            onProgress(60)
            val manifestBytes = encodeManifestJson(
                snapshot = boundedSnapshot,
                appDataSha256 = appDataSha,
                settingsSha256 = settingsSha,
            ).toByteArray(Charsets.UTF_8)

            BufferedOutputStream(FileOutputStream(outputFile), IO_BUFFER_BYTES).use { bos ->
                ZipOutputStream(bos).use { zos ->
                    checkCancelled()
                    zos.putNextEntry(ZipEntry(ENTRY_MANIFEST))
                    zos.write(manifestBytes)
                    zos.closeEntry()
                    onProgress(70)

                    streamFileIntoZip(zos, ENTRY_APP_DATA, appDataTmp, checkCancelled)
                    onProgress(88)

                    streamFileIntoZip(zos, ENTRY_SETTINGS, settingsTmp, checkCancelled)
                    onProgress(98)
                }
            }
            return outputFile
        } finally {
            runCatching { if (appDataTmp.exists()) appDataTmp.delete() }
            runCatching { if (settingsTmp.exists()) settingsTmp.delete() }
        }
    }

    /**
     * Streams a ZIP archive from [zipFile], verifying entry sizes and SHA-256 checksums
     * incrementally using temp files instead of loading the entire ZIP into heap memory.
     */
    fun decodeZipFromFile(
        zipFile: File,
        tempDir: File = zipFile.parentFile ?: File(System.getProperty("java.io.tmpdir") ?: "."),
        checkCancelled: () -> Unit = {},
        onProgress: (Int) -> Unit = {},
    ): BackupParseResult {
        if (!zipFile.exists() || !zipFile.isFile || zipFile.length() < 4L) {
            return BackupParseResult.Invalid(BackupInvalidReason.CORRUPT_ARCHIVE)
        }
        val header = ByteArray(4)
        val headerRead = runCatching {
            FileInputStream(zipFile).use { it.read(header) }
        }.getOrDefault(0)
        if (headerRead < 4 || !looksLikeZip(header)) {
            return BackupParseResult.Invalid(BackupInvalidReason.CORRUPT_ARCHIVE)
        }
        if (!tempDir.exists()) tempDir.mkdirs()

        val entryFiles = LinkedHashMap<String, File>()
        val entryShas = LinkedHashMap<String, String>()
        try {
            BufferedInputStream(FileInputStream(zipFile), IO_BUFFER_BYTES).use { bis ->
                ZipInputStream(bis).use { zis ->
                    var sawAnyEntry = false
                    val buffer = ByteArray(IO_BUFFER_BYTES)
                    while (true) {
                        checkCancelled()
                        val entry = zis.nextEntry ?: break
                        sawAnyEntry = true
                        val normalizedName = entry.name.replace('\\', '/').trimStart('/')
                        if (!entry.isDirectory &&
                            !normalizedName.contains("..") &&
                            (normalizedName == ENTRY_MANIFEST ||
                                normalizedName == ENTRY_APP_DATA ||
                                normalizedName == ENTRY_SETTINGS)
                        ) {
                            val tmp = File.createTempFile("ts_unz_", ".json", tempDir)
                            entryFiles[normalizedName] = tmp
                            val digest = MessageDigest.getInstance("SHA-256")
                            var total = 0L
                            BufferedOutputStream(FileOutputStream(tmp), IO_BUFFER_BYTES).use { fos ->
                                // Do not close DigestInputStream: its close() delegates to the parent ZipInputStream.
                                val dis = DigestInputStream(zis, digest)
                                while (true) {
                                    checkCancelled()
                                    val read = dis.read(buffer)
                                    if (read == -1) break
                                    total += read
                                    if (total > MAX_STREAM_ENTRY_BYTES) {
                                        return BackupParseResult.Invalid(BackupInvalidReason.CORRUPT_ARCHIVE)
                                    }
                                    fos.write(buffer, 0, read)
                                }
                                fos.flush()
                            }
                            entryShas[normalizedName] = bytesToHex(digest.digest())
                            onProgress(
                                when (normalizedName) {
                                    ENTRY_MANIFEST -> 25
                                    ENTRY_APP_DATA -> 60
                                    else -> 85
                                },
                            )
                        }
                        zis.closeEntry()
                    }
                    if (!sawAnyEntry) {
                        return BackupParseResult.Invalid(BackupInvalidReason.CORRUPT_ARCHIVE)
                    }
                }
            }

            val manifestFile = entryFiles[ENTRY_MANIFEST]
            val appDataFile = entryFiles[ENTRY_APP_DATA]
            val settingsFile = entryFiles[ENTRY_SETTINGS]
            if (manifestFile == null || appDataFile == null || settingsFile == null) {
                return BackupParseResult.Invalid(BackupInvalidReason.UNRECOGNIZED_STRUCTURE)
            }

            val manifestObj = parseJsonFileOrNull(manifestFile)
                ?: return BackupParseResult.Invalid(BackupInvalidReason.EMPTY_OR_MALFORMED_JSON)

            val format = manifestObj.stringOrNull("format")?.trim().orEmpty()
            if (format != BrowserBackupSnapshot.ZIP_MANIFEST_FORMAT &&
                format != BrowserBackupSnapshot.CURRENT_FORMAT
            ) {
                return BackupParseResult.Invalid(BackupInvalidReason.UNRECOGNIZED_STRUCTURE)
            }

            val versionRaw = manifestObj.map["backupSchemaVersion"] ?: manifestObj.map["version"]
            val schemaVersion = when (versionRaw) {
                null -> BrowserBackupSnapshot.CURRENT_VERSION
                is Number -> {
                    val asDouble = versionRaw.toDouble()
                    val asInt = versionRaw.toInt()
                    if (asDouble != asInt.toDouble() || asInt < 1) {
                        return BackupParseResult.Invalid(BackupInvalidReason.UNSUPPORTED_VERSION)
                    }
                    asInt
                }
                else -> return BackupParseResult.Invalid(BackupInvalidReason.UNSUPPORTED_VERSION)
            }
            if (schemaVersion > BrowserBackupSnapshot.CURRENT_VERSION) {
                return BackupParseResult.Invalid(BackupInvalidReason.UNSUPPORTED_VERSION)
            }

            val checksumsObj = manifestObj.objectOrNull("checksums")
                ?: return BackupParseResult.Invalid(BackupInvalidReason.UNRECOGNIZED_STRUCTURE)
            val expectedAppDataSha = checksumsObj.stringOrNull(ENTRY_APP_DATA)?.trim()?.lowercase().orEmpty()
            val expectedSettingsSha = checksumsObj.stringOrNull(ENTRY_SETTINGS)?.trim()?.lowercase().orEmpty()
            if (expectedAppDataSha.isEmpty() || expectedSettingsSha.isEmpty()) {
                return BackupParseResult.Invalid(BackupInvalidReason.CHECKSUM_MISMATCH)
            }

            val actualAppDataSha = entryShas[ENTRY_APP_DATA].orEmpty()
            val actualSettingsSha = entryShas[ENTRY_SETTINGS].orEmpty()
            if (actualAppDataSha != expectedAppDataSha || actualSettingsSha != expectedSettingsSha) {
                return BackupParseResult.Invalid(BackupInvalidReason.CHECKSUM_MISMATCH)
            }

            checkCancelled()
            onProgress(95)
            val appDataObj = parseJsonFileOrNull(appDataFile)
                ?: return BackupParseResult.Invalid(BackupInvalidReason.EMPTY_OR_MALFORMED_JSON)
            val settingsRootObj = parseJsonFileOrNull(settingsFile)
                ?: return BackupParseResult.Invalid(BackupInvalidReason.EMPTY_OR_MALFORMED_JSON)

            return buildSnapshotFromObjects(manifestObj, schemaVersion, appDataObj, settingsRootObj)
        } catch (ce: kotlinx.coroutines.CancellationException) {
            throw ce
        } catch (_: Throwable) {
            return BackupParseResult.Invalid(BackupInvalidReason.CORRUPT_ARCHIVE)
        } finally {
            entryFiles.values.forEach { tmp ->
                runCatching { if (tmp.exists()) tmp.delete() }
            }
        }
    }

    /**
     * Auto-detects ZIP archive vs legacy v1 JSON file via streaming file inspection.
     */
    fun decodeAutoFromFile(
        file: File,
        tempDir: File = file.parentFile ?: File(System.getProperty("java.io.tmpdir") ?: "."),
        checkCancelled: () -> Unit = {},
        onProgress: (Int) -> Unit = {},
    ): BackupParseResult {
        if (!file.exists() || !file.isFile || file.length() == 0L) {
            return BackupParseResult.Invalid(BackupInvalidReason.EMPTY_OR_MALFORMED_JSON)
        }
        val header = ByteArray(4)
        val n = runCatching { FileInputStream(file).use { it.read(header) } }.getOrDefault(0)
        return if (n >= 4 && looksLikeZip(header)) {
            decodeZipFromFile(file, tempDir, checkCancelled, onProgress)
        } else {
            val text = runCatching { file.readText(Charsets.UTF_8) }.getOrNull()
                ?: return BackupParseResult.Invalid(BackupInvalidReason.EMPTY_OR_MALFORMED_JSON)
            BrowserDataBackupCodec.decode(text)
        }
    }

    /**
     * Computes SHA-256 hex digest of a file in buffered chunks without loading it into RAM.
     */
    fun sha256FileHex(file: File, checkCancelled: () -> Unit = {}): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(IO_BUFFER_BYTES)
        BufferedInputStream(FileInputStream(file), IO_BUFFER_BYTES).use { bis ->
            DigestInputStream(bis, digest).use { dis ->
                while (true) {
                    checkCancelled()
                    val read = dis.read(buf)
                    if (read <= 0) break
                }
            }
        }
        return bytesToHex(digest.digest())
    }

    /**
     * Copies [input] to [output] in buffered chunks while computing SHA-256 and byte count.
     */
    fun streamCopyWithSha256(
        input: InputStream,
        output: OutputStream,
        maxBytes: Long = MAX_STREAM_ENTRY_BYTES,
        checkCancelled: () -> Unit = {},
    ): Pair<Long, String> {
        val digest = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(IO_BUFFER_BYTES)
        var total = 0L
        DigestInputStream(input, digest).use { dis ->
            while (true) {
                checkCancelled()
                val read = dis.read(buf)
                if (read <= 0) break
                total += read
                if (total > maxBytes) {
                    throw IllegalStateException("Backup file exceeds safety limit ($maxBytes bytes)")
                }
                output.write(buf, 0, read)
            }
            output.flush()
        }
        return total to bytesToHex(digest.digest())
    }

    fun encodeToZipBytes(snapshot: BrowserBackupSnapshot): ByteArray {
        val boundedSnapshot = trimAppDataToFitLimit(snapshot)
        val appDataBytes = encodeAppDataJson(boundedSnapshot).toByteArray(Charsets.UTF_8)
        val settingsBytes = encodeSettingsJson(boundedSnapshot).toByteArray(Charsets.UTF_8)
        val appDataSha = sha256Hex(appDataBytes)
        val settingsSha = sha256Hex(settingsBytes)
        val manifestBytes = encodeManifestJson(
            snapshot = boundedSnapshot,
            appDataSha256 = appDataSha,
            settingsSha256 = settingsSha,
        ).toByteArray(Charsets.UTF_8)

        val baos = ByteArrayOutputStream(appDataBytes.size + settingsBytes.size + manifestBytes.size + 512)
        ZipOutputStream(baos).use { zos ->
            writeZipEntry(zos, ENTRY_MANIFEST, manifestBytes)
            writeZipEntry(zos, ENTRY_APP_DATA, appDataBytes)
            writeZipEntry(zos, ENTRY_SETTINGS, settingsBytes)
        }
        return baos.toByteArray()
    }

    internal fun trimAppDataToFitLimit(
        snapshot: BrowserBackupSnapshot,
        maxEntryBytes: Int = MAX_ENTRY_BYTES,
    ): BrowserBackupSnapshot {
        val filteredJobs = snapshot.processJobs.filter {
            BrowserDataBackupCodec.isFinishedProcessStatus(it.status)
        }
        var current = snapshot.copy(
            processJobs = filteredJobs,
            processActivityLogs = snapshot.processActivityLogs.sortedBy { it.timestampUtcMs },
        )
        var size = estimateAppDataSizeBytes(current)
        while (size > maxEntryBytes && current.processActivityLogs.isNotEmpty()) {
            val dropCount = (current.processActivityLogs.size / 2).coerceAtLeast(1)
            current = current.copy(
                processActivityLogs = current.processActivityLogs.drop(dropCount),
            )
            size = estimateAppDataSizeBytes(current)
        }
        while (size > maxEntryBytes && current.processJobs.isNotEmpty()) {
            val sortedJobs = current.processJobs.sortedBy {
                it.completedAtUtcMs.takeIf { ts -> ts > 0L } ?: it.updatedAtUtcMs
            }
            val dropCount = (sortedJobs.size / 2).coerceAtLeast(1)
            current = current.copy(processJobs = sortedJobs.drop(dropCount))
            size = estimateAppDataSizeBytes(current)
        }
        return current
    }

    fun decodeAuto(rawBytes: ByteArray): BackupParseResult {
        if (rawBytes.isEmpty()) {
            return BackupParseResult.Invalid(BackupInvalidReason.EMPTY_OR_MALFORMED_JSON)
        }
        return if (looksLikeZip(rawBytes)) {
            decodeZip(rawBytes)
        } else {
            val text = try {
                rawBytes.toString(Charsets.UTF_8)
            } catch (_: Throwable) {
                return BackupParseResult.Invalid(BackupInvalidReason.EMPTY_OR_MALFORMED_JSON)
            }
            BrowserDataBackupCodec.decode(text)
        }
    }

    fun decodeZip(zipBytes: ByteArray): BackupParseResult {
        if (zipBytes.size < 4 || !looksLikeZip(zipBytes)) {
            return BackupParseResult.Invalid(BackupInvalidReason.CORRUPT_ARCHIVE)
        }

        val entries = LinkedHashMap<String, ByteArray>()
        try {
            ZipInputStream(ByteArrayInputStream(zipBytes)).use { zis ->
                var sawAnyEntry = false
                while (true) {
                    val entry = zis.nextEntry ?: break
                    sawAnyEntry = true
                    val normalizedName = entry.name.replace('\\', '/').trimStart('/')
                    if (!entry.isDirectory &&
                        !normalizedName.contains("..") &&
                        (normalizedName == ENTRY_MANIFEST ||
                            normalizedName == ENTRY_APP_DATA ||
                            normalizedName == ENTRY_SETTINGS)
                    ) {
                        val buffer = ByteArrayOutputStream()
                        val chunk = ByteArray(IO_BUFFER_BYTES)
                        var total = 0
                        while (true) {
                            val read = zis.read(chunk)
                            if (read <= 0) break
                            total += read
                            if (total > MAX_ENTRY_BYTES) {
                                return BackupParseResult.Invalid(BackupInvalidReason.CORRUPT_ARCHIVE)
                            }
                            buffer.write(chunk, 0, read)
                        }
                        entries[normalizedName] = buffer.toByteArray()
                    }
                    zis.closeEntry()
                }
                if (!sawAnyEntry) {
                    return BackupParseResult.Invalid(BackupInvalidReason.CORRUPT_ARCHIVE)
                }
            }
        } catch (_: Throwable) {
            return BackupParseResult.Invalid(BackupInvalidReason.CORRUPT_ARCHIVE)
        }

        val manifestBytes = entries[ENTRY_MANIFEST]
        val appDataBytes = entries[ENTRY_APP_DATA]
        val settingsBytes = entries[ENTRY_SETTINGS]
        if (manifestBytes == null || appDataBytes == null || settingsBytes == null) {
            return BackupParseResult.Invalid(BackupInvalidReason.UNRECOGNIZED_STRUCTURE)
        }

        val manifestObj = parseJsonObjectOrNull(manifestBytes)
            ?: return BackupParseResult.Invalid(BackupInvalidReason.EMPTY_OR_MALFORMED_JSON)

        val format = manifestObj.stringOrNull("format")?.trim().orEmpty()
        if (format != BrowserBackupSnapshot.ZIP_MANIFEST_FORMAT &&
            format != BrowserBackupSnapshot.CURRENT_FORMAT
        ) {
            return BackupParseResult.Invalid(BackupInvalidReason.UNRECOGNIZED_STRUCTURE)
        }

        val versionRaw = manifestObj.map["backupSchemaVersion"] ?: manifestObj.map["version"]
        val schemaVersion = when (versionRaw) {
            null -> BrowserBackupSnapshot.CURRENT_VERSION
            is Number -> {
                val asDouble = versionRaw.toDouble()
                val asInt = versionRaw.toInt()
                if (asDouble != asInt.toDouble() || asInt < 1) {
                    return BackupParseResult.Invalid(BackupInvalidReason.UNSUPPORTED_VERSION)
                }
                asInt
            }
            else -> return BackupParseResult.Invalid(BackupInvalidReason.UNSUPPORTED_VERSION)
        }
        if (schemaVersion > BrowserBackupSnapshot.CURRENT_VERSION) {
            return BackupParseResult.Invalid(BackupInvalidReason.UNSUPPORTED_VERSION)
        }

        val checksumsObj = manifestObj.objectOrNull("checksums")
            ?: return BackupParseResult.Invalid(BackupInvalidReason.UNRECOGNIZED_STRUCTURE)
        val expectedAppDataSha = checksumsObj.stringOrNull(ENTRY_APP_DATA)?.trim()?.lowercase().orEmpty()
        val expectedSettingsSha = checksumsObj.stringOrNull(ENTRY_SETTINGS)?.trim()?.lowercase().orEmpty()
        if (expectedAppDataSha.isEmpty() || expectedSettingsSha.isEmpty()) {
            return BackupParseResult.Invalid(BackupInvalidReason.CHECKSUM_MISMATCH)
        }

        val actualAppDataSha = sha256Hex(appDataBytes)
        val actualSettingsSha = sha256Hex(settingsBytes)
        if (actualAppDataSha != expectedAppDataSha || actualSettingsSha != expectedSettingsSha) {
            return BackupParseResult.Invalid(BackupInvalidReason.CHECKSUM_MISMATCH)
        }

        val appDataObj = parseJsonObjectOrNull(appDataBytes)
            ?: return BackupParseResult.Invalid(BackupInvalidReason.EMPTY_OR_MALFORMED_JSON)
        val settingsRootObj = parseJsonObjectOrNull(settingsBytes)
            ?: return BackupParseResult.Invalid(BackupInvalidReason.EMPTY_OR_MALFORMED_JSON)

        return buildSnapshotFromObjects(manifestObj, schemaVersion, appDataObj, settingsRootObj)
    }

    private fun buildSnapshotFromObjects(
        manifestObj: BrowserDataBackupCodec.JsonObj,
        schemaVersion: Int,
        appDataObj: BrowserDataBackupCodec.JsonObj,
        settingsRootObj: BrowserDataBackupCodec.JsonObj,
    ): BackupParseResult {
        val bookmarkFolders = BrowserDataBackupCodec.parseBookmarkFolders(appDataObj)
        val validFolderIds = bookmarkFolders.map { it.id }.toSet()
        val bookmarks = BrowserDataBackupCodec.parseBookmarks(appDataObj, validFolderIds)
        val history = BrowserDataBackupCodec.parseHistory(appDataObj)
        val incognitoHistory = BrowserDataBackupCodec.parseHistory(appDataObj, "incognitoHistory")
        val tabGroups = BrowserDataBackupCodec.parseTabGroups(appDataObj)
        val validGroupIds = tabGroups.map { it.id }.toSet()
        val tabs = BrowserDataBackupCodec.parseTabs(appDataObj, validGroupIds)
        val incognitoTabGroups = BrowserDataBackupCodec.parseTabGroups(appDataObj, "incognitoTabGroups")
        val validIncognitoGroupIds = incognitoTabGroups.map { it.id }.toSet()
        val incognitoTabs = BrowserDataBackupCodec.parseTabs(appDataObj, validIncognitoGroupIds, "incognitoTabs")
        val siteSettings = BrowserDataBackupCodec.parseSiteSettings(appDataObj)
        val customBlockRules = BrowserDataBackupCodec.parseCustomBlockRules(appDataObj)
        val seriesPresets = BrowserDataBackupCodec.parseSeriesPresets(appDataObj)
        val mangaTags = BrowserDataBackupCodec.parseMangaTags(appDataObj)
        val readingProgress = BrowserDataBackupCodec.parseReadingProgress(appDataObj)
        val extensions = BrowserDataBackupCodec.parseExtensions(appDataObj)
        val downloads = BrowserDataBackupCodec.parseDownloads(appDataObj)
        val processJobs = BrowserDataBackupCodec.parseProcessJobs(appDataObj)
        val processActivityLogs = BrowserDataBackupCodec.parseProcessActivityLogs(appDataObj)
        val activeTabId = appDataObj.longOrNull("activeTabId")
        val incognitoActiveTabId = appDataObj.longOrNull("incognitoActiveTabId")

        val settingsRecord = settingsRootObj.objectOrNull("settings")?.let {
            BrowserDataBackupCodec.parseSettings(it)
        }
        val directories = BrowserDataBackupCodec.parseDirectories(settingsRootObj)
        val adFilterLists = BrowserDataBackupCodec.parseAdFilterLists(settingsRootObj)

        val profileId = manifestObj.stringOrNull("profileId").orEmpty()
        val profileName = manifestObj.stringOrNull("profileName").orEmpty()
        val rawIncluded = manifestObj.map["includedCategories"] as? List<*>
        val includedCategories = rawIncluded
            ?.mapNotNull { (it as? String)?.trim()?.lowercase()?.takeIf(String::isNotEmpty) }
            ?.toSet()
            .orEmpty()

        val compatibilityWarnings = buildList {
            if (schemaVersion < BrowserBackupSnapshot.CURRENT_VERSION) {
                add("Backup schema v$schemaVersion migrated safely to v${BrowserBackupSnapshot.CURRENT_VERSION} defaults.")
            }
            val rawLayout = settingsRecord?.customLayoutConfigEncoded
            if (!rawLayout.isNullOrBlank()) {
                val report = com.example.browser.BrowserCustomLayoutConfig.decodeWithReport(rawLayout)
                addAll(report.warnings)
            }
        }

        return BackupParseResult.Success(
            BrowserBackupSnapshot(
                format = BrowserBackupSnapshot.ZIP_MANIFEST_FORMAT,
                version = schemaVersion,
                exportedAtMs = manifestObj.longOrDefault("createdAtMs", 0L),
                appVersionName = manifestObj.stringOrNull("appVersionName").orEmpty(),
                appVersionCode = manifestObj.intOrDefault("appVersionCode", 0),
                activeTabId = activeTabId,
                incognitoActiveTabId = incognitoActiveTabId,
                isLocked = manifestObj.map["isLocked"] as? Boolean ?: false,
                settings = settingsRecord,
                bookmarkFolders = bookmarkFolders,
                bookmarks = bookmarks,
                history = history,
                incognitoHistory = incognitoHistory,
                tabGroups = tabGroups,
                tabs = tabs,
                incognitoTabGroups = incognitoTabGroups,
                incognitoTabs = incognitoTabs,
                siteSettings = siteSettings,
                customBlockRules = customBlockRules,
                seriesPresets = seriesPresets,
                mangaTags = mangaTags,
                readingProgress = readingProgress,
                directories = directories,
                adFilterLists = adFilterLists,
                extensions = extensions,
                downloads = downloads,
                processJobs = processJobs,
                processActivityLogs = processActivityLogs,
                compatibilityWarnings = compatibilityWarnings,
                profileId = profileId,
                profileName = profileName,
                includedCategories = includedCategories,
            ),
        )
    }

    internal fun sha256Hex(bytes: ByteArray): String =
        bytesToHex(MessageDigest.getInstance("SHA-256").digest(bytes))

    private fun bytesToHex(digest: ByteArray): String {
        val sb = StringBuilder(digest.size * 2)
        digest.forEach { b ->
            val v = b.toInt() and 0xFF
            sb.append(HEX_CHARS[v ushr 4])
            sb.append(HEX_CHARS[v and 0x0F])
        }
        return sb.toString()
    }

    private fun writeStreamWithSha256(
        targetFile: File,
        block: (BrowserDataBackupCodec.JsonWriter) -> Unit,
    ): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileOutputStream(targetFile).use { fos ->
            BufferedOutputStream(fos, IO_BUFFER_BYTES).use { bos ->
                DigestOutputStream(bos, digest).use { dos ->
                    BufferedWriter(OutputStreamWriter(dos, Charsets.UTF_8), IO_BUFFER_BYTES).use { writer ->
                        block(BrowserDataBackupCodec.JsonWriter(writer))
                        writer.flush()
                    }
                    dos.flush()
                }
            }
        }
        return bytesToHex(digest.digest())
    }

    private fun streamFileIntoZip(
        zos: ZipOutputStream,
        entryName: String,
        sourceFile: File,
        checkCancelled: () -> Unit,
    ) {
        val buffer = ByteArray(IO_BUFFER_BYTES)
        zos.putNextEntry(ZipEntry(entryName))
        BufferedInputStream(FileInputStream(sourceFile), IO_BUFFER_BYTES).use { bis ->
            while (true) {
                checkCancelled()
                val read = bis.read(buffer)
                if (read <= 0) break
                zos.write(buffer, 0, read)
            }
        }
        zos.closeEntry()
    }

    private fun encodeManifestJson(
        snapshot: BrowserBackupSnapshot,
        appDataSha256: String,
        settingsSha256: String,
    ): String {
        val counts = snapshot.countsSummary()
        val sb = StringBuilder(512)
        val writer = BrowserDataBackupCodec.JsonWriter(sb)
        writer.beginObject()
        writer.keyString("format", BrowserBackupSnapshot.ZIP_MANIFEST_FORMAT)
        writer.keyInt("backupSchemaVersion", snapshot.version.coerceAtLeast(BrowserBackupSnapshot.CURRENT_VERSION))
        writer.keyString("appVersionName", snapshot.appVersionName)
        writer.keyInt("appVersionCode", snapshot.appVersionCode)
        writer.keyLong("createdAtMs", snapshot.exportedAtMs)
        if (snapshot.isLocked) writer.keyBoolean("isLocked", true)
        if (snapshot.profileId.isNotBlank()) {
            writer.keyString("profileId", snapshot.profileId)
        }
        if (snapshot.profileName.isNotBlank()) {
            writer.keyString("profileName", snapshot.profileName)
        }
        if (snapshot.includedCategories.isNotEmpty()) {
            writer.key("includedCategories")
            writer.beginArray()
            snapshot.includedCategories.sorted().forEach { catId ->
                writer.arrayString(catId)
            }
            writer.endArray()
        }

        writer.key("checksums")
        writer.beginObject()
        writer.keyString(ENTRY_APP_DATA, appDataSha256)
        writer.keyString(ENTRY_SETTINGS, settingsSha256)
        writer.endObject()

        writer.key("counts")
        writer.beginObject()
        writer.keyInt("bookmarkFoldersCount", counts.bookmarkFoldersCount)
        writer.keyInt("bookmarksCount", counts.bookmarksCount)
        writer.keyInt("historyCount", counts.historyCount)
        writer.keyInt("incognitoHistoryCount", counts.incognitoHistoryCount)
        writer.keyInt("tabsCount", counts.tabsCount)
        writer.keyInt("tabGroupsCount", counts.tabGroupsCount)
        writer.keyInt("incognitoTabsCount", counts.incognitoTabsCount)
        writer.keyInt("incognitoTabGroupsCount", counts.incognitoTabGroupsCount)
        writer.keyInt("readingProgressCount", counts.readingProgressCount)
        writer.keyInt("seriesPresetsCount", counts.seriesPresetsCount)
        writer.keyInt("mangaTagsCount", counts.mangaTagsCount)
        writer.keyInt("siteSettingsCount", counts.siteSettingsCount)
        writer.keyInt("customBlockRulesCount", counts.customBlockRulesCount)
        writer.keyInt("directoriesCount", counts.directoriesCount)
        writer.keyInt("adFilterListsCount", counts.adFilterListsCount)
        writer.keyInt("extensionsCount", counts.extensionsCount)
        writer.keyInt("downloadsCount", counts.downloadsCount)
        writer.keyInt("processJobsCount", counts.processJobsCount)
        writer.keyInt("processLogsCount", counts.processLogsCount)
        writer.keyInt("settingsCount", counts.settingsCount)
        writer.endObject()

        writer.endObject()
        return sb.toString()
    }

    private fun estimateAppDataSizeBytes(snapshot: BrowserBackupSnapshot): Int =
        encodeAppDataJson(snapshot).toByteArray(Charsets.UTF_8).size

    private fun writeAppDataJson(
        writer: BrowserDataBackupCodec.JsonWriter,
        snapshot: BrowserBackupSnapshot,
    ) {
        writer.beginObject()
        snapshot.activeTabId?.let { writer.keyLong("activeTabId", it) }
        snapshot.incognitoActiveTabId?.let { writer.keyLong("incognitoActiveTabId", it) }
        BrowserDataBackupCodec.writeAppDataArrays(writer, snapshot)
        writer.endObject()
    }

    private fun writeSettingsJson(
        writer: BrowserDataBackupCodec.JsonWriter,
        snapshot: BrowserBackupSnapshot,
    ) {
        writer.beginObject()
        if (snapshot.settings != null) {
            writer.key("settings")
            BrowserDataBackupCodec.writeSettings(writer, snapshot.settings)
        }
        BrowserDataBackupCodec.writeDirectoriesArray(writer, snapshot.directories)
        BrowserDataBackupCodec.writeAdFilterListsArray(writer, snapshot.adFilterLists)
        writer.endObject()
    }

    private fun encodeAppDataJson(snapshot: BrowserBackupSnapshot): String {
        val sb = StringBuilder(2048)
        writeAppDataJson(BrowserDataBackupCodec.JsonWriter(sb), snapshot)
        return sb.toString()
    }

    private fun encodeSettingsJson(snapshot: BrowserBackupSnapshot): String {
        val sb = StringBuilder(1024)
        writeSettingsJson(BrowserDataBackupCodec.JsonWriter(sb), snapshot)
        return sb.toString()
    }

    private fun writeZipEntry(zos: ZipOutputStream, name: String, bytes: ByteArray) {
        val entry = ZipEntry(name)
        zos.putNextEntry(entry)
        zos.write(bytes)
        zos.closeEntry()
    }

    private fun looksLikeZip(bytes: ByteArray): Boolean =
        bytes.size >= 4 &&
            bytes[0] == 0x50.toByte() &&
            bytes[1] == 0x4B.toByte() &&
            ((bytes[2] == 0x03.toByte() && bytes[3] == 0x04.toByte()) ||
                (bytes[2] == 0x05.toByte() && bytes[3] == 0x06.toByte()))

    private fun parseJsonObjectOrNull(bytes: ByteArray): BrowserDataBackupCodec.JsonObj? {
        return try {
            val text = bytes.toString(Charsets.UTF_8).removePrefix("\uFEFF").trim()
            if (text.isEmpty()) null else BrowserDataBackupCodec.JsonParser(text).parseRootObject()
        } catch (_: Throwable) {
            null
        }
    }

    private fun parseJsonFileOrNull(file: File): BrowserDataBackupCodec.JsonObj? {
        return try {
            val text = file.readText(Charsets.UTF_8).removePrefix("\uFEFF").trim()
            if (text.isEmpty()) null else BrowserDataBackupCodec.JsonParser(text).parseRootObject()
        } catch (_: Throwable) {
            null
        }
    }

    private const val HEX_CHARS = "0123456789abcdef"
}
