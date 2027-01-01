package com.example

import com.example.data.backup.BackupBookmarkRecord
import com.example.data.backup.BackupDownloadRecord
import com.example.data.backup.BackupHistoryRecord
import com.example.data.backup.BackupTabGroupRecord
import com.example.data.backup.BackupTabRecord
import com.example.data.backup.BackupCategory
import com.example.data.backup.BackupRestorePermissionGate
import com.example.data.backup.BackupExtensionRecord
import com.example.data.backup.BackupInvalidReason
import com.example.data.backup.BackupParseResult
import com.example.data.backup.BackupProcessJobRecord
import com.example.data.backup.BackupProcessLogRecord
import com.example.data.backup.BackupScheduleConfig
import com.example.data.backup.BackupScheduleFrequency
import com.example.data.backup.BackupService
import com.example.data.backup.BackupSettingsRecord
import com.example.data.backup.BackupSettingsRegistry
import com.example.data.backup.BrowserBackupSnapshot
import com.example.data.backup.BrowserBackupZipCodec
import com.example.data.backup.BrowserDataBackupCodec
import com.example.data.backup.SensitiveBackupGuard
import com.example.data.prefs.BrowserPreferences
import com.example.data.prefs.BrowserSettingsState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class BackupCoreAndScheduleUnitTest {

    @Test
    fun `v10 zip roundtrip preserves extensions downloads finished jobs and drops unfinished jobs`() {
        val snapshot = BrowserBackupSnapshot(
            version = BrowserBackupSnapshot.CURRENT_VERSION,
            exportedAtMs = 1_735_000_000_000L,
            appVersionName = "1.2.0",
            appVersionCode = 105,
            settings = BackupSettingsRecord.fromSettings(
                BrowserSettingsState(
                    backupScheduleEnabled = true,
                    backupScheduleFrequency = BackupScheduleFrequency.WEEKLY.id,
                    backupScheduleWeekday = 3,
                    backupScheduleMonthDay = 15,
                    backupScheduleHour = 4,
                    backupScheduleMinute = 30,
                    backupMaxCap = 5,
                ),
            ),
            extensions = listOf(
                BackupExtensionRecord(
                    id = "ext-1",
                    name = "uBlock Origin",
                    version = "1.60.0",
                    source = "AMO",
                    enabled = true,
                ),
            ),
            downloads = listOf(
                BackupDownloadRecord(
                    fileName = "guide.pdf",
                    url = "https://example.org/guide.pdf",
                    mimeType = "application/pdf",
                    createdAt = 1_734_999_000_000L,
                ),
            ),
            processJobs = listOf(
                BackupProcessJobRecord(
                    jobId = "job-done",
                    jobType = "EXPORT",
                    displayName = "Manual Backup",
                    status = "COMPLETED",
                    completedAtUtcMs = 1_734_999_500_000L,
                ),
                BackupProcessJobRecord(
                    jobId = "job-running",
                    jobType = "DOWNLOAD",
                    displayName = "In Progress Job",
                    status = "RUNNING",
                ),
            ),
            processActivityLogs = listOf(
                BackupProcessLogRecord(
                    jobId = "job-done",
                    timestampUtcMs = 1_734_999_500_000L,
                    operationType = "EXPORT",
                    category = "BACKUP",
                    severity = "INFO",
                    description = "Verified SHA-256",
                    result = "OK",
                ),
            ),
        )

        val zipBytes = BrowserBackupZipCodec.encodeToZipBytes(snapshot)
        val decoded = BrowserBackupZipCodec.decodeZip(zipBytes)
        assertTrue("Expected Success, got $decoded", decoded is BackupParseResult.Success)
        val restored = (decoded as BackupParseResult.Success).snapshot

        assertEquals(BrowserBackupSnapshot.CURRENT_VERSION, restored.version)
        assertEquals(1, restored.extensions.size)
        assertEquals("uBlock Origin", restored.extensions.first().name)
        assertEquals(1, restored.downloads.size)
        assertEquals("guide.pdf", restored.downloads.first().fileName)
        assertEquals(1, restored.processJobs.size)
        assertEquals("job-done", restored.processJobs.first().jobId)
        assertEquals(1, restored.processActivityLogs.size)
        assertEquals("Verified SHA-256", restored.processActivityLogs.first().description)
        val appliedSettings = restored.settings!!.applyOnto(BrowserSettingsState())
        assertTrue(appliedSettings.backupScheduleEnabled)
        assertEquals("weekly", appliedSettings.backupScheduleFrequency)
        assertEquals(3, appliedSettings.backupScheduleWeekday)
        assertEquals(15, appliedSettings.backupScheduleMonthDay)
        assertEquals(4, appliedSettings.backupScheduleHour)
        assertEquals(30, appliedSettings.backupScheduleMinute)
        assertEquals(5, appliedSettings.backupMaxCap)
    }

    @Test
    fun `trimAppDataToFitLimit drops oldest processActivityLogs first`() {
        val logs = (1..20).map { i ->
            BackupProcessLogRecord(
                jobId = "job-$i",
                timestampUtcMs = i.toLong() * 1000L,
                description = "log-$i-" + "x".repeat(200),
            )
        }
        val snapshot = BrowserBackupSnapshot(
            version = BrowserBackupSnapshot.CURRENT_VERSION,
            processActivityLogs = logs,
        )
        val trimmed = BrowserBackupZipCodec.trimAppDataToFitLimit(snapshot, maxEntryBytes = 2500)
        assertTrue(trimmed.processActivityLogs.size < logs.size)
        if (trimmed.processActivityLogs.isNotEmpty()) {
            assertEquals("job-20", trimmed.processActivityLogs.last().jobId)
        }
    }

    @Test
    fun `decodeAuto supports legacy v1 json and workspace json with empty defaults`() {
        val legacyJson = """
            {
              "version": 1,
              "exportedAt": 1700000000000,
              "bookmarks": [{"title": "Example", "url": "https://example.com", "createdAt": 1}]
            }
        """.trimIndent()
        val parsed = BrowserBackupZipCodec.decodeAuto(legacyJson.toByteArray(Charsets.UTF_8))
        assertTrue(parsed is BackupParseResult.Success)
        val snap = (parsed as BackupParseResult.Success).snapshot
        assertEquals(1, snap.bookmarks.size)
        assertTrue(snap.extensions.isEmpty())
        assertTrue(snap.downloads.isEmpty())
        assertTrue(snap.processJobs.isEmpty())
        assertTrue(snap.processActivityLogs.isEmpty())
    }

    @Test
    fun `decodeZip rejects corrupted archive and checksum mismatch`() {
        val snap = BrowserBackupSnapshot(
            version = BrowserBackupSnapshot.CURRENT_VERSION,
            exportedAtMs = 1_735_000_000_000L,
            downloads = listOf(BackupDownloadRecord("a.cbz", "https://example.com/a.cbz")),
        )
        val zipBytes = BrowserBackupZipCodec.encodeToZipBytes(snap)

        // Tamper app-data.json inside zip while keeping manifest checksum unchanged.
        val entries = LinkedHashMap<String, ByteArray>()
        ZipInputStream(zipBytes.inputStream()).use { zis ->
            while (true) {
                val e = zis.nextEntry ?: break
                entries[e.name] = zis.readBytes()
            }
        }
        val origAppData = entries[BrowserBackupZipCodec.ENTRY_APP_DATA]!!.toString(Charsets.UTF_8)
        entries[BrowserBackupZipCodec.ENTRY_APP_DATA] = origAppData.replace("a.cbz", "b.cbz").toByteArray(Charsets.UTF_8)
        val tamperedZip = ByteArrayOutputStream().use { baos ->
            ZipOutputStream(baos).use { zos ->
                entries.forEach { (name, bytes) ->
                    zos.putNextEntry(ZipEntry(name))
                    zos.write(bytes)
                    zos.closeEntry()
                }
            }
            baos.toByteArray()
        }

        val mismatch = BrowserBackupZipCodec.decodeZip(tamperedZip)
        assertTrue(mismatch is BackupParseResult.Invalid)
        assertEquals(BackupInvalidReason.CHECKSUM_MISMATCH, (mismatch as BackupParseResult.Invalid).reason)

        val garbage = BrowserBackupZipCodec.decodeZip(byteArrayOf(0x50, 0x4B, 0x03, 0x04, 0x01, 0x02))
        assertTrue(garbage is BackupParseResult.Invalid)
    }

    @Test
    fun `SensitiveBackupGuard blocks sensitive credential and cookie keys`() {
        assertFalse(SensitiveBackupGuard.isSensitiveKey("backup_max_cap"))
        assertTrue(SensitiveBackupGuard.isSensitiveKey("user_password"))
        assertTrue(SensitiveBackupGuard.isSensitiveKey("auth_token"))
        assertTrue(SensitiveBackupGuard.isSensitiveKey("session_cookie"))
        assertTrue(SensitiveBackupGuard.isSensitiveKey("api_key"))
        assertTrue(SensitiveBackupGuard.isSensitiveKey("client_secret"))
    }

    @Test
    fun `backup filename regex build and parse match strict pattern`() {
        val ts = LocalDateTime.of(2026, 5, 14, 9, 30, 45)
            .atZone(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()
        val manualName = BackupService.buildBackupFileName(ts, isAuto = false)
        val autoName = BackupService.buildBackupFileName(ts, isAuto = true)
        assertTrue(BackupService.BACKUP_FILE_REGEX.matches(manualName))
        assertTrue(BackupService.BACKUP_FILE_REGEX.matches(autoName))
        assertFalse(BackupService.BACKUP_FILE_REGEX.matches("random-file.zip"))
        assertFalse(BackupService.BACKUP_FILE_REGEX.matches("workspace.json"))
        assertFalse(BackupService.parseBackupFileName(manualName)!!.isAuto)
        assertTrue(BackupService.parseBackupFileName(autoName)!!.isAuto)
    }

    @Test
    fun `writeVerifiedBackupToDirectory verifies before rename keeps old on failure and prunes maxCap`() {
        val tempDir = Files.createTempDirectory("backup_unit_test_").toFile()
        try {
            val baseSnap = BrowserBackupSnapshot(version = BrowserBackupSnapshot.CURRENT_VERSION)
            val baseMs = LocalDateTime.of(2026, 1, 1, 10, 0, 0)
                .atZone(ZoneId.systemDefault())
                .toInstant()
                .toEpochMilli()
            // Unrelated user file must never be touched by pruning.
            val unrelated = File(tempDir, "keep-me-manga.cbz").apply { writeText("manga") }

            // Create 3 valid backups (mix of auto and manual).
            assertTrue(BackupService.writeVerifiedBackupToDirectory(tempDir, baseSnap, baseMs, isAuto = true, maxCap = 3).isSuccess)
            assertTrue(BackupService.writeVerifiedBackupToDirectory(tempDir, baseSnap, baseMs + 60_000L, isAuto = false, maxCap = 3).isSuccess)
            assertTrue(BackupService.writeVerifiedBackupToDirectory(tempDir, baseSnap, baseMs + 120_000L, isAuto = true, maxCap = 3).isSuccess)

            // Failed write must leave NO .tmp file and delete NO existing backup.
            val failed = BackupService.writeVerifiedBackupToDirectory(
                tempDir,
                baseSnap,
                baseMs + 180_000L,
                isAuto = false,
                maxCap = 3,
                corruptBeforeVerify = true,
            )
            assertTrue(failed.isFailure)
            assertEquals(0, tempDir.listFiles()!!.count { it.name.endsWith(".tmp") })
            assertEquals(3, tempDir.listFiles()!!.count { BackupService.BACKUP_FILE_REGEX.matches(it.name) })
            assertTrue(unrelated.exists())

            // 4th valid backup should prune the oldest (baseMs auto backup) and keep 3 total.
            val fourth = BackupService.writeVerifiedBackupToDirectory(tempDir, baseSnap, baseMs + 240_000L, isAuto = false, maxCap = 3)
            assertTrue(fourth.isSuccess)
            val deleted = fourth.getOrThrow().second
            assertEquals(1, deleted.size)
            assertEquals(BackupService.buildBackupFileName(baseMs, isAuto = true), deleted.first())
            assertEquals(3, tempDir.listFiles()!!.count { BackupService.BACKUP_FILE_REGEX.matches(it.name) })
            assertTrue(unrelated.exists())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `schedule math handles daily weekly monthly clamping period dedupe and cap bounds`() {
        val zone = ZoneId.of("UTC")
        assertEquals(3, BackupScheduleConfig.clampMaxCap(0))
        assertEquals(3, BackupScheduleConfig.clampMaxCap(2))
        assertEquals(10, BackupScheduleConfig.clampMaxCap(25))

        // Daily
        val daily = BackupScheduleConfig(enabled = true, frequency = BackupScheduleFrequency.DAILY, hour = 3, minute = 0)
        val beforeDaily = LocalDateTime.of(2026, 3, 10, 2, 0).atZone(zone).toInstant().toEpochMilli()
        val afterDaily = LocalDateTime.of(2026, 3, 10, 4, 0).atZone(zone).toInstant().toEpochMilli()
        assertEquals(
            LocalDateTime.of(2026, 3, 10, 3, 0).atZone(zone).toInstant().toEpochMilli(),
            daily.computeNextRunMs(beforeDaily, zone),
        )
        assertEquals(
            LocalDateTime.of(2026, 3, 11, 3, 0).atZone(zone).toInstant().toEpochMilli(),
            daily.computeNextRunMs(afterDaily, zone),
        )

        // Monthly day 31 clamps to Feb 28 in non-leap year 2026.
        val monthly = BackupScheduleConfig(enabled = true, frequency = BackupScheduleFrequency.MONTHLY, monthDay = 31, hour = 5, minute = 15)
        val febMid = LocalDateTime.of(2026, 2, 10, 0, 0).atZone(zone).toInstant().toEpochMilli()
        assertEquals(
            LocalDateTime.of(2026, 2, 28, 5, 15).atZone(zone).toInstant().toEpochMilli(),
            monthly.computeNextRunMs(febMid, zone),
        )

        // Missed period dedupe
        val dueKey = daily.periodKeyFor(afterDaily, zone)
        assertEquals(dueKey, daily.missedPeriodKey(afterDaily, lastRunPeriodKey = "", lastRunAtMs = beforeDaily, zoneId = zone))
        assertNull(daily.missedPeriodKey(afterDaily, lastRunPeriodKey = dueKey, lastRunAtMs = beforeDaily, zoneId = zone))
        assertNull(daily.missedPeriodKey(afterDaily, lastRunPeriodKey = "", lastRunAtMs = afterDaily, zoneId = zone))

        // Weekly ISO period key stability
        val weekly = BackupScheduleConfig(enabled = true, frequency = BackupScheduleFrequency.WEEKLY, weekday = 1, hour = 8, minute = 0)
        val mon = LocalDateTime.of(2026, 4, 6, 8, 0).atZone(zone).toInstant().toEpochMilli()
        val sun = LocalDateTime.of(2026, 4, 12, 8, 0).atZone(zone).toInstant().toEpochMilli()
        assertEquals(weekly.periodKeyFor(mon, zone), weekly.periodKeyFor(sun, zone))
    }

    @Test
    fun `BackupSettingsRegistry covers every declared preference key`() {
        val uncovered = BackupSettingsRegistry.findUncoveredPrefKeys(BrowserPreferences.declaredPreferenceKeyNames())
        assertTrue("Uncovered preference keys: $uncovered", uncovered.isEmpty())
    }

    @Test
    fun `extensions reinstall list json roundtrip works`() {
        val original = listOf(
            BackupExtensionRecord(id = "a", name = "Dark Reader", version = "4.9", source = "AMO", enabled = true),
            BackupExtensionRecord(id = "b", name = "SponsorBlock", version = "5.0", source = "XPI", enabled = false),
        )
        val encoded = BrowserDataBackupCodec.encodeExtensionsList(original)
        val decoded = BrowserDataBackupCodec.decodeExtensionsList(encoded)
        assertEquals(original, decoded)
        assertNotNull(encoded)
    }

    @Test
    fun `streaming zip codec preserves profile metadata and detects tampering`() {
        val tempDir = Files.createTempDirectory("ts_stream_zip_test").toFile()
        try {
            val zipFile = File(tempDir, "stream-backup.zip")
            val snapshot = BrowserBackupSnapshot(
                version = BrowserBackupSnapshot.CURRENT_VERSION,
                exportedAtMs = 1_735_000_000_000L,
                appVersionName = "1.2.0",
                appVersionCode = 105,
                profileId = "custom_01",
                profileName = "Essential Travel",
                includedCategories = setOf("bookmark_folders", "bookmarks", "history"),
                bookmarks = listOf(
                    BackupBookmarkRecord(
                        title = "Overseer",
                        url = "https://example.org",
                        createdAt = 1_734_999_000_000L,
                    ),
                ),
            )
            BrowserBackupZipCodec.encodeToZipFile(snapshot, zipFile, tempDir)
            assertTrue(zipFile.exists() && zipFile.length() > 0L)

            val parsed = BrowserBackupZipCodec.decodeZipFromFile(zipFile, tempDir)
            assertTrue("Expected success but got $parsed", parsed is BackupParseResult.Success)
            val ok = (parsed as BackupParseResult.Success).snapshot
            assertEquals("custom_01", ok.profileId)
            assertEquals("Essential Travel", ok.profileName)
            assertEquals(setOf("bookmark_folders", "bookmarks", "history"), ok.includedCategories)
            assertEquals(snapshot.bookmarks.size, ok.bookmarks.size)

            // No leftover temp json files inside tempDir
            assertEquals(0, tempDir.listFiles()!!.count { it.name.startsWith("ts_app_") || it.name.startsWith("ts_set_") || it.name.startsWith("ts_unz_") })

            // Flipping a byte fails verification
            val raw = zipFile.readBytes()
            raw[raw.size / 2] = (raw[raw.size / 2].toInt() xor 0xFF).toByte()
            zipFile.writeBytes(raw)
            val tampered = BrowserBackupZipCodec.decodeZipFromFile(zipFile, tempDir)
            assertTrue("Expected invalid result for tampered archive, got $tampered", tampered is BackupParseResult.Invalid)
        } finally {
            tempDir.deleteRecursively()
        }
    }
    @Test
    fun `incognito backup sections roundtrip without mixing normal workspace and history`() {
        val snapshot = BrowserBackupSnapshot(
            version = BrowserBackupSnapshot.CURRENT_VERSION,
            activeTabId = 10L,
            incognitoActiveTabId = 90L,
            history = listOf(BackupHistoryRecord("Normal history", "https://normal.example", 100L)),
            incognitoHistory = listOf(BackupHistoryRecord("Private history", "https://private.example", 200L)),
            tabGroups = listOf(BackupTabGroupRecord(20L, "Normal group", true, 0, 100L)),
            tabs = listOf(BackupTabRecord(10L, "https://normal.example", "Normal tab", position = 0, groupId = 20L)),
            incognitoTabGroups = listOf(BackupTabGroupRecord(80L, "Private group", true, 0, 200L)),
            incognitoTabs = listOf(BackupTabRecord(90L, "https://private.example", "Private tab", position = 0, groupId = 80L)),
            includedCategories = setOf("history", "tab_groups", "tabs", "incognito"),
        )

        val decodedResult = BrowserBackupZipCodec.decodeZip(BrowserBackupZipCodec.encodeToZipBytes(snapshot))
        assertTrue("Expected Success, got $decodedResult", decodedResult is BackupParseResult.Success)
        val decoded = (decodedResult as BackupParseResult.Success).snapshot

        assertEquals(listOf("https://normal.example"), decoded.history.map { it.url })
        assertEquals(listOf("https://private.example"), decoded.incognitoHistory.map { it.url })
        assertEquals(listOf("https://normal.example"), decoded.tabs.map { it.url })
        assertEquals(listOf("https://private.example"), decoded.incognitoTabs.map { it.url })
        assertEquals(20L, decoded.tabs.single().groupId)
        assertEquals(80L, decoded.incognitoTabs.single().groupId)
        assertEquals(90L, decoded.incognitoActiveTabId)

        val counts = decoded.countsSummary()
        assertEquals(1, counts.historyCount - counts.incognitoHistoryCount)
        assertEquals(1, counts.tabsCount - counts.incognitoTabsCount)
        assertEquals(1, counts.tabGroupsCount - counts.incognitoTabGroupsCount)

        val normalOnly = BackupCategory.filterSnapshot(
            snapshot = decoded,
            includedCategories = setOf(BackupCategory.HISTORY, BackupCategory.TAB_GROUPS, BackupCategory.TABS),
        )
        assertEquals(1, normalOnly.history.size)
        assertTrue(normalOnly.incognitoHistory.isEmpty())
        assertEquals(1, normalOnly.tabs.size)
        assertTrue(normalOnly.incognitoTabs.isEmpty())
        assertTrue(normalOnly.incognitoTabGroups.isEmpty())
    }

    @Test
    fun `restore from file requires both storage and notification permissions`() {
        assertFalse(BackupRestorePermissionGate.canRestore(false, false))
        assertFalse(BackupRestorePermissionGate.canRestore(false, true))
        assertFalse(BackupRestorePermissionGate.canRestore(true, false))
        assertTrue(BackupRestorePermissionGate.canRestore(true, true))
    }

}
