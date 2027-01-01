package com.example

import com.example.data.backup.BackupBookmarkFolderRecord
import com.example.data.backup.BackupBookmarkRecord
import com.example.data.backup.BackupCategory
import com.example.data.backup.BackupHistoryRecord
import com.example.data.backup.BackupProfile
import com.example.data.backup.BackupProfilesConfig
import com.example.data.backup.BackupTabGroupRecord
import com.example.data.backup.BackupTabRecord
import com.example.data.backup.BrowserBackupSnapshot
import com.example.data.backup.ProfileMutationResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupProfilesUnitTest {

    @Test
    fun `built in templates expose expected categories and dependencies`() {
        val full = BackupProfile.builtInFull()
        val essential = BackupProfile.builtInEssential()

        assertTrue(full.isBuiltIn)
        assertEquals(BackupCategory.ALL_SET, full.categories)

        assertTrue(essential.isBuiltIn)
        assertTrue(BackupCategory.BOOKMARKS in essential.categories)
        assertTrue(BackupCategory.BOOKMARK_FOLDERS in essential.categories)
        assertTrue(BackupCategory.TABS in essential.categories)
        assertTrue(BackupCategory.TAB_GROUPS in essential.categories)
        assertFalse(BackupCategory.HISTORY in essential.categories)
        assertFalse(BackupCategory.PROCESS_HISTORY in essential.categories)
        assertFalse(BackupCategory.DOWNLOADS in essential.categories)
    }

    @Test
    fun `dependency expansion and dependent removal keep bookmark and tab trees valid`() {
        val expanded = BackupCategory.expandDependencies(
            setOf(BackupCategory.BOOKMARKS, BackupCategory.TABS),
        )
        assertTrue(BackupCategory.BOOKMARK_FOLDERS in expanded)
        assertTrue(BackupCategory.TAB_GROUPS in expanded)

        val afterDropFolders = BackupCategory.removeWithDependents(
            expanded,
            BackupCategory.BOOKMARK_FOLDERS,
        )
        assertFalse(BackupCategory.BOOKMARK_FOLDERS in afterDropFolders)
        assertFalse(BackupCategory.BOOKMARKS in afterDropFolders)
        assertTrue(BackupCategory.TABS in afterDropFolders)
        assertTrue(BackupCategory.TAB_GROUPS in afterDropFolders)
    }

    @Test
    fun `profile CRUD enforces validation built-in protection and scheduled backup delete protection`() {
        var config = BackupProfilesConfig()

        // Blank name rejected
        assertTrue(config.createProfile("  ", setOf(BackupCategory.BOOKMARKS)) is ProfileMutationResult.Rejected)
        // Empty categories rejected
        assertTrue(config.createProfile("Empty", emptySet()) is ProfileMutationResult.Rejected)

        // Create custom profile
        val createRes = config.createProfile(
            name = "Manga Only",
            categories = setOf(BackupCategory.SERIES_PRESETS, BackupCategory.MANGA_TAGS, BackupCategory.READING_PROGRESS),
        ) as ProfileMutationResult.Ok
        config = createRes.config
        val created = createRes.affectedProfile!!
        assertFalse(created.isBuiltIn)

        // Rename
        val renameRes = config.renameProfile(created.id, "Manga Vault") as ProfileMutationResult.Ok
        config = renameRes.config
        assertEquals("Manga Vault", config.resolve(created.id).name)

        // Built-in cannot be edited or deleted
        assertTrue(config.renameProfile(BackupProfile.FULL_ID, "Renamed") is ProfileMutationResult.Rejected)
        assertTrue(
            config.deleteProfile(BackupProfile.ESSENTIAL_ID, scheduleEnabled = false, scheduledProfileId = "")
                is ProfileMutationResult.Rejected,
        )

        // Duplicate built-in produces editable custom copy
        val dupRes = config.duplicateProfile(BackupProfile.ESSENTIAL_ID) as ProfileMutationResult.Ok
        config = dupRes.config
        assertFalse(dupRes.affectedProfile!!.isBuiltIn)
        assertEquals(BackupCategory.ESSENTIAL_SET, dupRes.affectedProfile!!.categories)

        // Delete blocked while actively used by enabled scheduled backup
        val blocked = config.deleteProfile(
            profileId = created.id,
            scheduleEnabled = true,
            scheduledProfileId = created.id,
        )
        assertTrue(blocked is ProfileMutationResult.Rejected)

        // Allowed once schedule uses another profile or is disabled
        val allowed = config.deleteProfile(
            profileId = created.id,
            scheduleEnabled = false,
            scheduledProfileId = created.id,
        ) as ProfileMutationResult.Ok
        assertEquals(BackupProfile.FULL_ID, allowed.config.resolve(created.id).id)
    }

    @Test
    fun `profiles config json roundtrip preserves custom profiles and ignores built-in ids`() {
        val base = BackupProfilesConfig()
        val created = (base.createProfile("Travel", setOf(BackupCategory.BOOKMARKS, BackupCategory.HISTORY))
            as ProfileMutationResult.Ok).config
        val encoded = created.encode()
        val decoded = BackupProfilesConfig.decode(encoded)

        assertEquals(1, decoded.customProfiles.size)
        val p = decoded.customProfiles.first()
        assertEquals("Travel", p.name)
        assertTrue(BackupCategory.BOOKMARK_FOLDERS in p.categories)
        assertTrue(BackupCategory.BOOKMARKS in p.categories)
        assertTrue(BackupCategory.HISTORY in p.categories)
    }

    @Test
    fun `filterSnapshot excludes unselected categories and preserves manifest metadata`() {
        val snapshot = BrowserBackupSnapshot(
            exportedAtMs = 1_700_000_000_000L,
            bookmarkFolders = listOf(
                BackupBookmarkFolderRecord(id = "f1", name = "Work", parentFolderId = null, orderIndex = 0, isSystem = false, createdAt = 1L),
            ),
            bookmarks = listOf(
                BackupBookmarkRecord(title = "Example", url = "https://example.com", createdAt = 1L, folderId = "f1"),
            ),
            history = listOf(
                BackupHistoryRecord(title = "Visited", url = "https://visited.test", visitedAt = 2L),
            ),
            tabGroups = listOf(
                BackupTabGroupRecord(id = 1L, title = "G1", isExpanded = true, position = 0, createdAt = 1L),
            ),
            tabs = listOf(
                BackupTabRecord(id = 10L, url = "https://tab.test", title = "Tab", isDesktopMode = false, position = 0, lastAccessedAt = 1L, groupId = 1L),
            ),
        )

        val filtered = BackupCategory.filterSnapshot(
            snapshot = snapshot,
            includedCategories = setOf(BackupCategory.BOOKMARKS),
            profileId = "p1",
            profileName = "Bookmarks Only",
        )
        assertEquals("p1", filtered.profileId)
        assertEquals("Bookmarks Only", filtered.profileName)
        assertEquals(1, filtered.bookmarks.size)
        assertEquals(1, filtered.bookmarkFolders.size)
        assertTrue(filtered.history.isEmpty())
        assertTrue(filtered.tabs.isEmpty())
        assertTrue(filtered.tabGroups.isEmpty())
        assertEquals(
            setOf(BackupCategory.BOOKMARK_FOLDERS.id, BackupCategory.BOOKMARKS.id),
            filtered.includedCategories,
        )
    }
}
