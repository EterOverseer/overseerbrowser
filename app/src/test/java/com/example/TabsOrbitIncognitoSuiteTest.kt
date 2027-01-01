package com.example

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.browser.BrowserActionId
import com.example.browser.BrowserActionRegistry
import com.example.browser.BrowserCustomLayoutConfig
import com.example.browser.BrowserCustomLayoutManager
import com.example.browser.DownloadsBadgeSummary
import com.example.browser.DownloadItemUi
import com.example.browser.DownloadStatus
import com.example.browser.LayoutGestureRow
import com.example.browser.MenuActionDiscovery
import com.example.browser.TabGroupManager
import com.example.browser.TabWorkspaceState
import com.example.data.backup.BackupSettingsRegistry
import com.example.data.db.BrowserDatabase
import com.example.data.db.TabEntity
import com.example.data.db.TabGroupEntity
import com.example.data.prefs.BrowserPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class TabsOrbitIncognitoSuiteTest {

    // ─── Stage 2: Orbit Menu Discovery ───

    @Test
    fun menuDiscovery_firstRunSeedsWithoutBadgesOrLayoutEdits() {
        val registered = listOf("save_manga", "library", "settings", "incognito")
        val current = listOf("save_manga", "library", "settings")
        val result = MenuActionDiscovery.resolve(
            registeredMenuIds = registered,
            knownMenuIds = emptySet(),
            currentMenuIds = current,
        )
        assertEquals(current, result.effectiveMenuIds)
        assertEquals(registered.toSet(), result.updatedKnownMenuIds)
        assertTrue(result.newlyAddedIds.isEmpty())
        assertTrue(result.shouldPersist)
    }

    @Test
    fun menuDiscovery_appendsOnlyUnknownNewAction_neverReAddsRemovedAction() {
        val registered = listOf("save_manga", "library", "history", "settings", "incognito")
        val known = setOf("save_manga", "library", "history", "settings")
        // User removed "history" previously -> must NOT be re-added!
        val current = listOf("save_manga", "library", "settings")
        val result = MenuActionDiscovery.resolve(
            registeredMenuIds = registered,
            knownMenuIds = known,
            currentMenuIds = current,
        )
        assertEquals(listOf("save_manga", "library", "settings", "incognito"), result.effectiveMenuIds)
        assertEquals(setOf("incognito"), result.newlyAddedIds)
        assertFalse("history" in result.effectiveMenuIds)
        assertTrue(result.shouldPersist)
    }

    @Test
    fun menuDiscovery_applyGridOrderPreservesHeroAndToggles() {
        val current = listOf(
            "save_manga",
            "adblock",
            "desktop_mode",
            "library",
            "history",
            "downloads",
            "settings",
        )
        val updated = MenuActionDiscovery.applyGridOrder(
            currentMenuIds = current,
            reorderedGridIds = listOf("downloads", "settings", "library", "history"),
        )
        assertEquals(
            listOf(
                "save_manga",
                "adblock",
                "desktop_mode",
                "downloads",
                "settings",
                "library",
                "history",
            ),
            updated,
        )
    }

    @Test
    fun menuDiscovery_downloadsSummaryHandlesKnownAndUnknownTotalBytes() {
        val unknown = MenuActionDiscovery.computeDownloadsSummary(
            listOf(
                DownloadItemUi(
                    id = 1L,
                    fileName = "a.zip",
                    url = "https://example.com/a.zip",
                    mimeType = "application/zip",
                    status = DownloadStatus.RUNNING,
                    progressPercent = null,
                    downloadedBytes = 100L,
                    totalBytes = -1L,
                ),
            ),
        )
        assertEquals(1, unknown.activeCount)
        assertEquals(null, unknown.aggregateProgressFraction)

        val known = MenuActionDiscovery.computeDownloadsSummary(
            listOf(
                DownloadItemUi(
                    id = 2L,
                    fileName = "b.zip",
                    url = "https://example.com/b.zip",
                    mimeType = "application/zip",
                    status = DownloadStatus.RUNNING,
                    progressPercent = 25,
                    downloadedBytes = 250L,
                    totalBytes = 1000L,
                ),
                DownloadItemUi(
                    id = 3L,
                    fileName = "c.zip",
                    url = "https://example.com/c.zip",
                    mimeType = "application/zip",
                    status = DownloadStatus.PENDING,
                    progressPercent = 75,
                    downloadedBytes = 750L,
                    totalBytes = 1000L,
                ),
            ),
        )
        assertEquals(DownloadsBadgeSummary(activeCount = 2, aggregateProgressFraction = 0.5f), known)
    }

    // ─── Stage 3: Backup Pref Keys & Mode Isolation ───

    @Test
    fun backupRegistry_coversAllDeclaredPreferenceKeys() {
        val uncovered = BackupSettingsRegistry.findUncoveredPrefKeys(
            BrowserPreferences.Keys.ALL_DECLARED_KEY_NAMES,
        )
        assertTrue("Uncovered pref keys: $uncovered", uncovered.isEmpty())
    }

    @Test
    fun tabGroupManager_filtersAndPreventsCrossModeGroupAttachment() {
        val normalGroup = TabGroupEntity(id = 10L, title = "Normal", position = 0, isIncognito = false)
        val incognitoGroup = TabGroupEntity(id = 20L, title = "Ghost", position = 0, isIncognito = true)
        val t1 = TabEntity(id = 1L, url = "https://a.com", title = "A", position = 0, groupId = 10L, isIncognito = false)
        val t2 = TabEntity(id = 2L, url = "https://b.com", title = "B", position = 0, groupId = 20L, isIncognito = true)
        // Corrupt cross-mode reference should be stripped cleanly by normalize
        val corrupt = TabEntity(id = 3L, url = "https://c.com", title = "C", position = 1, groupId = 10L, isIncognito = true)

        val raw = TabWorkspaceState(tabs = listOf(t1, t2, corrupt), groups = listOf(normalGroup, incognitoGroup))
        val normalOnly = TabGroupManager.filterForMode(raw, isIncognito = false)
        val incognitoOnly = TabGroupManager.filterForMode(raw, isIncognito = true)

        assertEquals(listOf(1L), normalOnly.tabs.map { it.id })
        assertEquals(listOf(10L), normalOnly.groups.map { it.id })
        assertEquals(listOf(2L, 3L), incognitoOnly.tabs.map { it.id })
        assertEquals(listOf(20L), incognitoOnly.groups.map { it.id })
        assertEquals(null, incognitoOnly.tabs.first { it.id == 3L }.groupId)
    }

    @Test
    fun roomMigration_8to9_preservesExistingTabsGroupsBookmarksHistoryWithIncognitoFalse() {
        val context: Context = ApplicationProvider.getApplicationContext()
        val dbName = "migration_8_9_test.db"
        context.deleteDatabase(dbName)

        // Create schema v8 database with seed data matching BrowserEntities.kt v8 columns
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(8) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL(
                            "CREATE TABLE IF NOT EXISTS `tabs` (`id` INTEGER NOT NULL, " +
                                "`url` TEXT NOT NULL, `title` TEXT NOT NULL, `isDesktopMode` INTEGER NOT NULL, " +
                                "`position` INTEGER NOT NULL, `lastAccessedAt` INTEGER NOT NULL, " +
                                "`savedStateBlob` BLOB, `groupId` INTEGER DEFAULT NULL, PRIMARY KEY(`id`))",
                        )
                        db.execSQL(
                            "CREATE TABLE IF NOT EXISTS `tab_groups` (`id` INTEGER NOT NULL, " +
                                "`title` TEXT NOT NULL, `isExpanded` INTEGER NOT NULL, " +
                                "`position` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`))",
                        )
                        db.execSQL(
                            "CREATE TABLE IF NOT EXISTS `bookmarks` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                                "`title` TEXT NOT NULL, `url` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, " +
                                "`folderId` TEXT NOT NULL DEFAULT 'system_local')",
                        )
                        db.execSQL(
                            "CREATE TABLE IF NOT EXISTS `history` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                                "`title` TEXT NOT NULL, `url` TEXT NOT NULL, `visitedAt` INTEGER NOT NULL)",
                        )
                        db.execSQL(
                            "INSERT INTO `tab_groups` (`id`, `title`, `isExpanded`, `position`, `createdAt`) VALUES (1, 'Work', 1, 0, 100)",
                        )
                        db.execSQL(
                            "INSERT INTO `tabs` (`id`, `url`, `title`, `isDesktopMode`, `position`, `lastAccessedAt`, `savedStateBlob`, `groupId`) " +
                                "VALUES (10, 'https://example.com', 'Example', 0, 0, 200, NULL, 1)",
                        )
                        db.execSQL(
                            "INSERT INTO `bookmarks` (`id`, `title`, `url`, `createdAt`, `folderId`) " +
                                "VALUES (1, 'Example BM', 'https://example.com', 300, 'system_local')",
                        )
                        db.execSQL(
                            "INSERT INTO `history` (`id`, `title`, `url`, `visitedAt`) " +
                                "VALUES (1, 'Example Hist', 'https://example.com', 400)",
                        )
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build(),
        )

        try {
            val db = helper.writableDatabase
            BrowserDatabase.MIGRATION_8_9.migrate(db)

            db.query("SELECT id, url, groupId, isIncognito FROM tabs").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(10L, c.getLong(0))
                assertEquals("https://example.com", c.getString(1))
                assertEquals(1L, c.getLong(2))
                assertEquals(0, c.getInt(3))
            }
            db.query("SELECT id, title, isIncognito FROM tab_groups").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(1L, c.getLong(0))
                assertEquals("Work", c.getString(1))
                assertEquals(0, c.getInt(2))
            }
            db.query("SELECT url FROM bookmarks").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("https://example.com", c.getString(0))
            }
            db.query("SELECT url FROM history").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("https://example.com", c.getString(0))
            }
        } finally {
            helper.close()
            context.deleteDatabase(dbName)
        }
    }

    // ─── Stage 4 & 5: Swipe-Up Actions & 3×6 Layout Manager ───

    @Test
    fun swipeUp_legacyLayoutGetsDefaultHomeIncognito_andClearedHomeStaysCleared() {
        // Legacy v2 string without su= segment
        val legacyRaw = "v2|b=back,forward,home,tabs,media_player,menu|m=settings|sp=back:back,forward:forward,home:home,tabs:tabs,media_player:media_player,menu:menu|lp=back:none,forward:none,home:none,tabs:none,media_player:none,menu:process_center"
        val legacyDecoded = BrowserCustomLayoutConfig.decode(legacyRaw)
        assertEquals(BrowserActionId.INCOGNITO.id, legacyDecoded.swipeUpActionFor(BrowserActionId.HOME.id))
        assertEquals(BrowserActionId.NONE.id, legacyDecoded.swipeUpActionFor(BrowserActionId.BACK.id))
        assertEquals(BrowserActionId.NONE.id, legacyDecoded.swipeUpActionFor(BrowserActionId.MEDIA_PLAYER.id))

        // Clearing Home explicitly emits "home:none" and survives re-decode
        val manager = BrowserCustomLayoutManager()
        val cleared = manager.clearSlot(legacyDecoded, LayoutGestureRow.SWIPE_UP, columnIndex = 2)
        val encoded = cleared.encode()
        assertTrue("Expected explicit home:none in $encoded", encoded.contains("home:none"))
        val redecoded = BrowserCustomLayoutConfig.decode(encoded)
        assertEquals(BrowserActionId.NONE.id, redecoded.swipeUpActionFor(BrowserActionId.HOME.id))
    }

    @Test
    fun swipeUp_mediaButtonIsStrictlyBlocked() {
        val manager = BrowserCustomLayoutManager()
        val base = manager.resetToDefaults()
        val mediaCol = base.bottomBarIds.indexOf(BrowserActionId.MEDIA_PLAYER.id)
        assertTrue(mediaCol >= 0)

        val attempted = manager.assignSlot(base, LayoutGestureRow.SWIPE_UP, mediaCol, BrowserActionId.INCOGNITO.id)
        assertEquals(BrowserActionId.NONE.id, attempted.swipeUpActionFor(BrowserActionId.MEDIA_PLAYER.id))

        // Also blocked during decode of tampered string
        val tampered = "v2|b=back,forward,home,tabs,media_player,menu|m=settings|sp=back:back,forward:forward,home:home,tabs:tabs,media_player:media_player,menu:menu|lp=menu:process_center|su=home:incognito,media_player:incognito"
        val report = BrowserCustomLayoutConfig.decodeWithReport(tampered)
        assertEquals(BrowserActionId.NONE.id, report.config.swipeUpActionFor(BrowserActionId.MEDIA_PLAYER.id))
        assertTrue(report.warnings.any { it.contains("media_player") })
    }

    @Test
    fun layoutManager_3x6_swapTapCarriesGesturesAndEmptyColumnRejectsAssignments() {
        val manager = BrowserCustomLayoutManager()
        var cfg = manager.resetToDefaults()
        // Set distinctive long-press on back
        cfg = manager.assignSlot(cfg, LayoutGestureRow.LONG_PRESS, columnIndex = 0, BrowserActionId.HISTORY.id)
        // Swap back (col 0) and home (col 2) in TAP row
        cfg = manager.swapSlots(cfg, LayoutGestureRow.TAP, fromColumn = 0, toColumn = 2)
        assertEquals(BrowserActionId.HOME.id, cfg.bottomBarIds[0])
        assertEquals(BrowserActionId.BACK.id, cfg.bottomBarIds[2])
        // Assignments moved WITH the buttons
        assertEquals(BrowserActionId.INCOGNITO.id, cfg.swipeUpActionFor(BrowserActionId.HOME.id))
        assertEquals(BrowserActionId.HISTORY.id, cfg.longPressActionFor(BrowserActionId.BACK.id))

        // Remove last button so col 5 is empty
        cfg = manager.clearSlot(cfg, LayoutGestureRow.TAP, columnIndex = 5)
        assertEquals(5, cfg.bottomBarIds.size)
        // Empty column rejects swipe-up and long-press assignments
        val afterEmptySwipe = manager.assignSlot(cfg, LayoutGestureRow.SWIPE_UP, columnIndex = 5, BrowserActionId.INCOGNITO.id)
        assertEquals(cfg, afterEmptySwipe)
        val afterEmptyLong = manager.assignSlot(cfg, LayoutGestureRow.LONG_PRESS, columnIndex = 5, BrowserActionId.SETTINGS.id)
        assertEquals(cfg, afterEmptyLong)

        // Duplicates allowed on swipe-up / long-press rows
        cfg = manager.assignSlot(cfg, LayoutGestureRow.SWIPE_UP, columnIndex = 1, BrowserActionId.INCOGNITO.id)
        cfg = manager.assignSlot(cfg, LayoutGestureRow.SWIPE_UP, columnIndex = 2, BrowserActionId.INCOGNITO.id)
        assertEquals(BrowserActionId.INCOGNITO.id, cfg.swipeUpActionFor(cfg.bottomBarIds[1]))
        assertEquals(BrowserActionId.INCOGNITO.id, cfg.swipeUpActionFor(cfg.bottomBarIds[2]))
    }

    @Test
    fun incognitoAction_isRegisteredAndSupportsAllGestures() {
        val spec = BrowserActionRegistry.find(BrowserActionId.INCOGNITO.id)
        assertTrue(spec != null)
        assertTrue(spec!!.supportsBottomBar)
        assertTrue(spec.supportsMenu)
        assertTrue(spec.supportsShortPress)
        assertTrue(spec.supportsLongPress)
        assertTrue(spec.supportsSwipeUp)
    }
}
