package com.example

import com.example.data.backup.BackupParseResult
import com.example.data.backup.BackupService
import com.example.data.backup.BrowserBackupSnapshot
import com.example.data.backup.BrowserBackupZipCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files

class BackupLockUnitTest {

    @Test
    fun `lock metadata survives zip rewrite and locked archives are excluded from retention`() {
        val directory = Files.createTempDirectory("backup-lock-retention").toFile()
        try {
            val locked = BackupService.writeVerifiedBackupToDirectory(
                directory = directory,
                snapshot = BrowserBackupSnapshot(isLocked = true),
                timestampMs = 1_767_000_000_000L,
                isAuto = true,
                maxCap = 1,
            ).getOrThrow().first

            val decodedLocked = BrowserBackupZipCodec.decodeZipFromFile(locked, directory)
            assertTrue(decodedLocked is BackupParseResult.Success)
            assertTrue((decodedLocked as BackupParseResult.Success).snapshot.isLocked)

            val lockedOverwrite = BackupService.writeVerifiedBackupToDirectory(
                directory = directory,
                snapshot = BrowserBackupSnapshot(),
                timestampMs = 1_767_000_000_000L,
                isAuto = true,
                maxCap = 1,
            )
            assertTrue("A locked archive must reject replacement", lockedOverwrite.isFailure)

            val firstUnlocked = BackupService.writeVerifiedBackupToDirectory(
                directory = directory,
                snapshot = BrowserBackupSnapshot(),
                timestampMs = 1_767_000_001_000L,
                isAuto = true,
                maxCap = 1,
            ).getOrThrow().first
            assertTrue(locked.exists())
            assertTrue(firstUnlocked.exists())

            val secondUnlocked = BackupService.writeVerifiedBackupToDirectory(
                directory = directory,
                snapshot = BrowserBackupSnapshot(),
                timestampMs = 1_767_000_002_000L,
                isAuto = true,
                maxCap = 1,
            ).getOrThrow().first

            assertTrue("Locked backup must never be pruned", locked.exists())
            assertTrue("Locked archive must remain after unlocked backups are written", locked.exists())
            assertTrue(secondUnlocked.exists())
            val remaining = directory.listFiles().orEmpty().filter { BackupService.BACKUP_FILE_REGEX.matches(it.name) }
            assertEquals(3, remaining.size)
            assertTrue(remaining.any { it.name == locked.name })
            assertTrue(remaining.any { it.name == firstUnlocked.name })
            assertTrue(remaining.any { it.name == secondUnlocked.name })
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun `legacy backup without lock metadata defaults to unlocked`() {
        val directory = Files.createTempDirectory("backup-lock-legacy").toFile()
        try {
            val archive = BackupService.writeVerifiedBackupToDirectory(
                directory = directory,
                snapshot = BrowserBackupSnapshot(version = 9, isLocked = false),
                timestampMs = 1_767_000_010_000L,
                isAuto = false,
                maxCap = 3,
            ).getOrThrow().first
            val decoded = BrowserBackupZipCodec.decodeZipFromFile(archive, directory)
            assertTrue(decoded is BackupParseResult.Success)
            assertFalse((decoded as BackupParseResult.Success).snapshot.isLocked)
        } finally {
            directory.deleteRecursively()
        }
    }
}
