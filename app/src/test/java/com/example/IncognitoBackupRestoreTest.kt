package com.example

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.backup.BackupCategory
import com.example.data.backup.BackupHistoryRecord
import com.example.data.backup.BackupTabGroupRecord
import com.example.data.backup.BackupTabRecord
import com.example.data.backup.BrowserBackupSnapshot
import com.example.data.backup.ImportMode
import com.example.data.db.BrowserDatabase
import com.example.data.prefs.BrowserPreferences
import com.example.data.repository.BrowserRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class IncognitoBackupRestoreTest {

    @Test
    fun `restore replaces normal and incognito workspace and history without crossing modes`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val database = Room.inMemoryDatabaseBuilder(context, BrowserDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repository = BrowserRepository(database, BrowserPreferences(context))
            val snapshot = BrowserBackupSnapshot(
                version = BrowserBackupSnapshot.CURRENT_VERSION,
                activeTabId = 101L,
                incognitoActiveTabId = 201L,
                history = listOf(
                    BackupHistoryRecord("Normal history", "https://normal.example", 100L),
                ),
                incognitoHistory = listOf(
                    BackupHistoryRecord("Private history", "https://private.example", 200L),
                ),
                tabGroups = listOf(
                    BackupTabGroupRecord(102L, "Normal group", true, 0, 100L),
                ),
                tabs = listOf(
                    BackupTabRecord(101L, "https://normal.example", "Normal tab", position = 0, groupId = 102L),
                ),
                incognitoTabGroups = listOf(
                    BackupTabGroupRecord(202L, "Private group", true, 0, 200L),
                ),
                incognitoTabs = listOf(
                    BackupTabRecord(201L, "https://private.example", "Private tab", position = 0, groupId = 202L),
                ),
                includedCategories = setOf("history", "tab_groups", "tabs", "incognito"),
            )

            repository.applyBackupSnapshot(
                snapshot = snapshot,
                mode = ImportMode.REPLACE,
                fallbackHomeTitle = "Home",
                selectedCategories = setOf(
                    BackupCategory.HISTORY,
                    BackupCategory.TAB_GROUPS,
                    BackupCategory.TABS,
                    BackupCategory.INCOGNITO,
                ),
            )

            val restoredTabs = repository.getTabsOnce()
            val restoredGroups = repository.getTabGroupsOnce()
            val normalTabs = restoredTabs.filterNot { it.isIncognito }
            val incognitoTabs = restoredTabs.filter { it.isIncognito }
            val normalGroups = restoredGroups.filterNot { it.isIncognito }
            val incognitoGroups = restoredGroups.filter { it.isIncognito }

            assertEquals(1, normalTabs.size)
            assertEquals(1, incognitoTabs.size)
            assertEquals(1, normalGroups.size)
            assertEquals(1, incognitoGroups.size)
            assertEquals(normalGroups.single().id, normalTabs.single().groupId)
            assertEquals(incognitoGroups.single().id, incognitoTabs.single().groupId)
            assertFalse(normalTabs.single().isIncognito)
            assertTrue(incognitoTabs.single().isIncognito)
            assertFalse(normalTabs.single().id == incognitoTabs.single().id)

            assertEquals(listOf("https://normal.example"), repository.history.first().map { it.url })
            assertEquals(listOf("https://private.example"), repository.incognitoHistory.value.map { it.url })
            assertEquals(incognitoTabs.single().id, repository.activeIncognitoTabId.first())

            val exported = repository.exportBackupSnapshot()
            assertEquals(listOf("https://normal.example"), exported.tabs.map { it.url })
            assertEquals(listOf("https://private.example"), exported.incognitoTabs.map { it.url })
            assertEquals(listOf("https://normal.example"), exported.history.map { it.url })
            assertEquals(listOf("https://private.example"), exported.incognitoHistory.map { it.url })
            assertEquals(exported.incognitoTabs.single().id, exported.incognitoActiveTabId)
        } finally {
            database.close()
        }
    }
    @Test
    fun `backup descriptions no longer claim incognito or its history are excluded`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertFalse(BackupCategory.INCOGNITO.description.contains("หน่วยความจำเท่านั้น"))
        val excludedNote = context.getString(R.string.backup_import_excluded_note)
        assertFalse(excludedNote.contains("Incognito", ignoreCase = true))
        assertFalse(excludedNote.contains("ประวัติ"))
    }

}
