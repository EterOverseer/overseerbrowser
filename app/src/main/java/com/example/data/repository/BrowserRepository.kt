package com.example.data.repository

import androidx.room.withTransaction
import com.example.browser.AdBlockEngine
import com.example.browser.BrowserBarBlock
import com.example.browser.BrowserBarDesignConfig
import com.example.browser.BrowserCustomLayoutConfig
import com.example.browser.BrowserCustomLayoutManager
import com.example.browser.MenuAnimationSpeed
import com.example.browser.MenuStyle
import com.example.browser.SearchEngine
import com.example.browser.TabGroupManager
import com.example.browser.TabWorkspaceState
import com.example.browser.UrlUtils
import com.example.data.backup.BackupAdFilterRecord
import com.example.data.backup.BackupApplyReport
import com.example.data.backup.BackupBookmarkFolderRecord
import com.example.data.backup.BackupBookmarkRecord
import com.example.data.backup.BackupCategory
import com.example.data.backup.BackupCustomBlockRuleRecord
import com.example.data.backup.BackupDirectoryRecord
import com.example.data.backup.BackupDownloadRecord
import com.example.data.backup.BackupExtensionRecord
import com.example.data.backup.BackupHistoryRecord
import com.example.data.backup.BackupMangaTagRecord
import com.example.data.backup.BackupProcessJobRecord
import com.example.data.backup.BackupProcessLogRecord
import com.example.data.backup.BackupReadingProgressRecord
import com.example.data.backup.BackupSeriesPresetRecord
import com.example.data.backup.BackupSettingsRecord
import com.example.data.backup.BackupSiteSettingRecord
import com.example.data.backup.BackupTabGroupRecord
import com.example.data.backup.BackupTabRecord
import com.example.data.backup.BrowserBackupSnapshot
import com.example.data.backup.BrowserDataBackupCodec
import com.example.data.backup.ImportMode
import com.example.manga.LibraryDirectoryConfig
import com.example.manga.LibraryDirectoryManager
import com.example.data.db.BookmarkEntity
import com.example.data.db.BookmarkFolderEntity
import com.example.data.db.BrowserDatabase
import com.example.data.db.CustomBlockRuleEntity
import com.example.data.db.DownloadEntity
import com.example.data.db.HistoryEntity
import com.example.data.db.MangaTagEntity
import com.example.data.db.ProcessActivityLogEntity
import com.example.data.db.ProcessJobEntity
import com.example.data.db.ProcessWorkflowStepEntity
import com.example.data.db.ReadingProgressEntity
import com.example.data.db.SeriesPresetEntity
import com.example.data.db.SiteSettingEntity
import com.example.data.db.TabEntity
import com.example.data.db.TabGroupEntity
import com.example.data.prefs.BrowserPreferences
import com.example.data.prefs.BrowserSettingsState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import java.util.UUID

sealed interface AddBookmarkResult {
    data class Added(
        val bookmark: BookmarkEntity,
        val folder: BookmarkFolderEntity,
    ) : AddBookmarkResult

    data class AlreadyExists(
        val bookmark: BookmarkEntity,
        val folder: BookmarkFolderEntity,
    ) : AddBookmarkResult

    data object InvalidUrl : AddBookmarkResult
}

sealed interface ToggleBookmarkResult {
    data class Added(
        val bookmark: BookmarkEntity,
        val folder: BookmarkFolderEntity,
    ) : ToggleBookmarkResult

    data object Removed : ToggleBookmarkResult
    data object InvalidUrl : ToggleBookmarkResult
}

class BrowserRepository(
    private val database: BrowserDatabase,
    private val preferences: BrowserPreferences,
) {
    private val tabDao = database.tabDao()
    private val tabGroupDao = database.tabGroupDao()
    private val bookmarkFolderDao = database.bookmarkFolderDao()
    private val bookmarkDao = database.bookmarkDao()
    private val historyDao = database.historyDao()
    private val siteSettingDao = database.siteSettingDao()
    private val downloadDao = database.downloadDao()
    private val seriesPresetDao = database.seriesPresetDao()
    private val mangaTagDao = database.mangaTagDao()
    private val readingProgressDao = database.readingProgressDao()
    private val customBlockRuleDao = database.customBlockRuleDao()
    private val processJobDao = database.processJobDao()
    private val processActivityLogDao = database.processActivityLogDao()
    private val processWorkflowStepDao = database.processWorkflowStepDao()

    val tabs: Flow<List<TabEntity>> = tabDao.observeAll()
    val tabGroups: Flow<List<TabGroupEntity>> = tabGroupDao.observeAll()
    val bookmarkFolders: Flow<List<BookmarkFolderEntity>> = bookmarkFolderDao.observeAll()
    val bookmarks: Flow<List<BookmarkEntity>> = bookmarkDao.observeAll()
    val history: Flow<List<HistoryEntity>> = historyDao.observeRecent()
    // Incognito history is intentionally transient and must never be written to Room.
    private val _incognitoHistory = MutableStateFlow<List<HistoryEntity>>(emptyList())
    val incognitoHistory: StateFlow<List<HistoryEntity>> = _incognitoHistory.asStateFlow()
    val downloads: Flow<List<DownloadEntity>> = downloadDao.observeAll()
    val seriesPresets: Flow<List<SeriesPresetEntity>> = seriesPresetDao.observeAll()
    val mangaTags: Flow<List<MangaTagEntity>> = mangaTagDao.observeRecent()
    val readingProgressMap: Flow<Map<String, ReadingProgressEntity>> =
        readingProgressDao.observeAll().map { list -> list.associateBy { it.chapterKey } }
    val customBlockRules: Flow<List<CustomBlockRuleEntity>> = customBlockRuleDao.observeAll()
    val processJobs: Flow<List<ProcessJobEntity>> = processJobDao.observeAll()
    val processActivityLogs: Flow<List<ProcessActivityLogEntity>> = processActivityLogDao.observeRecent()
    val activeTabId: Flow<Long> = preferences.activeTabId
    val mediaTabId: Flow<Long> = preferences.mediaTabId
    val settings: Flow<BrowserSettingsState> = preferences.settings

    val siteAdBlockOverrides: Flow<Map<String, Boolean>> =
        siteSettingDao.observeAll().map { list ->
            list.associate { it.host to it.adBlockEnabled }
        }

    suspend fun getTabsOnce(): List<TabEntity> = tabDao.getAllOnce()

    suspend fun getTabGroupsOnce(): List<TabGroupEntity> = tabGroupDao.getAllOnce()

    suspend fun upsertTab(tab: TabEntity) = tabDao.upsert(tab)

    val activeIncognitoTabId: Flow<Long> = preferences.activeIncognitoTabId

    suspend fun saveTabWorkspace(
        state: TabWorkspaceState,
        deletedTabIds: List<Long> = emptyList(),
        modeIsIncognito: Boolean? = null,
    ) {
        if (deletedTabIds.isNotEmpty()) {
            tabDao.deleteByIds(deletedTabIds)
        }
        if (state.tabs.isNotEmpty()) {
            tabDao.upsertAll(state.tabs)
        }
        val activeGroupIds = state.groups.map { it.id }.toSet()
        val existingGroups = tabGroupDao.getAllOnce()
        val scopedExistingGroups = if (modeIsIncognito == null) {
            existingGroups
        } else {
            existingGroups.filter { it.isIncognito == modeIsIncognito }
        }
        scopedExistingGroups
            .map { it.id }
            .filterNot { it in activeGroupIds }
            .forEach { removedId ->
                tabGroupDao.deleteById(removedId)
            }
        if (state.groups.isNotEmpty()) {
            tabGroupDao.upsertAll(state.groups)
        }
    }

    suspend fun updateTabState(
        tabId: Long,
        url: String,
        title: String,
        savedStateBlob: ByteArray?,
    ) {
        tabDao.updateState(
            tabId = tabId,
            url = url,
            title = title,
            lastAccessedAt = System.currentTimeMillis(),
            savedStateBlob = savedStateBlob,
        )
    }

    suspend fun updateTabDesktopMode(tabId: Long, isDesktopMode: Boolean) =
        tabDao.updateDesktopMode(tabId, isDesktopMode)

    suspend fun deleteTab(tabId: Long) = tabDao.deleteById(tabId)

    suspend fun setActiveTabId(tabId: Long) = preferences.setActiveTabId(tabId)

    suspend fun setActiveIncognitoTabId(tabId: Long) = preferences.setActiveIncognitoTabId(tabId)

    suspend fun setMediaTabId(tabId: Long) = preferences.setMediaTabId(tabId)

    suspend fun setBrowserHomeCopiedItemsJson(json: String) = preferences.setBrowserHomeCopiedItemsJson(json)
    suspend fun setBrowserHomeTileOrderJson(json: String) = preferences.setBrowserHomeTileOrderJson(json)
    suspend fun setBrowserHomeLocked(locked: Boolean) = preferences.setBrowserHomeLocked(locked)
    suspend fun setDeleteZoneSide(side: String) = preferences.setDeleteZoneSide(side)
    suspend fun setDeleteZoneWidthDp(widthDp: Int) = preferences.setDeleteZoneWidthDp(widthDp)
    suspend fun setInitialPreparingCompleted(completed: Boolean) = preferences.setInitialPreparingCompleted(completed)

    private suspend fun ensureSystemBookmarkFoldersLocked(): Pair<BookmarkFolderEntity, BookmarkFolderEntity> {
        val now = System.currentTimeMillis()
        val existingLocal = bookmarkFolderDao.findById(BookmarkFolderEntity.SYSTEM_LOCAL_ID)
        val local = if (existingLocal == null || !existingLocal.isSystem || existingLocal.name != BookmarkFolderEntity.SYSTEM_LOCAL_NAME || existingLocal.parentFolderId != null) {
            BookmarkFolderEntity(
                id = BookmarkFolderEntity.SYSTEM_LOCAL_ID,
                name = BookmarkFolderEntity.SYSTEM_LOCAL_NAME,
                parentFolderId = null,
                orderIndex = 0,
                isSystem = true,
                createdAt = existingLocal?.createdAt ?: now,
            ).also { bookmarkFolderDao.upsert(it) }
        } else {
            existingLocal
        }
        val existingPrivate = bookmarkFolderDao.findById(BookmarkFolderEntity.SYSTEM_PRIVATE_ID)
        val privateFolder = if (existingPrivate == null || !existingPrivate.isSystem || existingPrivate.name != BookmarkFolderEntity.SYSTEM_PRIVATE_NAME || existingPrivate.parentFolderId != null) {
            BookmarkFolderEntity(
                id = BookmarkFolderEntity.SYSTEM_PRIVATE_ID,
                name = BookmarkFolderEntity.SYSTEM_PRIVATE_NAME,
                parentFolderId = null,
                orderIndex = 1,
                isSystem = true,
                createdAt = existingPrivate?.createdAt ?: now,
            ).also { bookmarkFolderDao.upsert(it) }
        } else {
            existingPrivate
        }
        val existingBrowserHome = bookmarkFolderDao.findById(BookmarkFolderEntity.SYSTEM_BROWSERHOME_ID)
        if (existingBrowserHome == null || !existingBrowserHome.isSystem || existingBrowserHome.name != BookmarkFolderEntity.SYSTEM_BROWSERHOME_NAME || existingBrowserHome.parentFolderId != null) {
            BookmarkFolderEntity(
                id = BookmarkFolderEntity.SYSTEM_BROWSERHOME_ID,
                name = BookmarkFolderEntity.SYSTEM_BROWSERHOME_NAME,
                parentFolderId = null,
                orderIndex = 2,
                isSystem = true,
                createdAt = existingBrowserHome?.createdAt ?: now,
            ).also { bookmarkFolderDao.upsert(it) }
        }
        return local to privateFolder
    }

    suspend fun ensureSystemBookmarkFolders() {
        database.withTransaction {
            ensureSystemBookmarkFoldersLocked()
        }
    }

    suspend fun addBookmarkToLocal(url: String, title: String): AddBookmarkResult {
        if (!UrlUtils.isHttpOrHttps(url)) return AddBookmarkResult.InvalidUrl
        return database.withTransaction {
            val (localFolder, _) = ensureSystemBookmarkFoldersLocked()
            val existing = bookmarkDao.findByUrl(url)
            if (existing != null) {
                val actualFolder = bookmarkFolderDao.findById(existing.folderId) ?: localFolder
                return@withTransaction AddBookmarkResult.AlreadyExists(existing, actualFolder)
            }
            val cleanTitle = title.ifBlank { UrlUtils.displayHostOrUrl(url) }
            val entity = BookmarkEntity(
                title = cleanTitle,
                url = url,
                folderId = BookmarkFolderEntity.SYSTEM_LOCAL_ID,
            )
            val insertedId = bookmarkDao.insert(entity)
            AddBookmarkResult.Added(entity.copy(id = insertedId), localFolder)
        }
    }

    suspend fun toggleBookmarkWithResult(url: String, title: String): ToggleBookmarkResult {
        if (!UrlUtils.isHttpOrHttps(url)) return ToggleBookmarkResult.InvalidUrl
        return database.withTransaction {
            val (localFolder, _) = ensureSystemBookmarkFoldersLocked()
            val existing = bookmarkDao.findByUrl(url)
            if (existing != null) {
                bookmarkDao.deleteByUrl(url)
                ToggleBookmarkResult.Removed
            } else {
                val cleanTitle = title.ifBlank { UrlUtils.displayHostOrUrl(url) }
                val entity = BookmarkEntity(
                    title = cleanTitle,
                    url = url,
                    folderId = BookmarkFolderEntity.SYSTEM_LOCAL_ID,
                )
                val insertedId = bookmarkDao.insert(entity)
                ToggleBookmarkResult.Added(entity.copy(id = insertedId), localFolder)
            }
        }
    }

    suspend fun toggleBookmark(url: String, title: String): Boolean =
        toggleBookmarkWithResult(url, title) is ToggleBookmarkResult.Added

    suspend fun addBookmarkIfMissing(url: String, title: String): Boolean =
        addBookmarkToLocal(url, title) is AddBookmarkResult.Added

    suspend fun moveBookmarkToFolder(bookmarkId: Long, targetFolderId: String): Boolean {
        return database.withTransaction {
            ensureSystemBookmarkFoldersLocked()
            val targetFolder = bookmarkFolderDao.findById(targetFolderId) ?: return@withTransaction false
            val updated = bookmarkDao.updateFolder(bookmarkId, targetFolder.id)
            updated > 0
        }
    }

    suspend fun createBookmarkFolder(
        name: String,
        parentFolderId: String? = BookmarkFolderEntity.SYSTEM_LOCAL_ID,
    ): BookmarkFolderEntity? {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) return null
        return database.withTransaction {
            ensureSystemBookmarkFoldersLocked()
            val resolvedParent = parentFolderId
                ?.takeIf { it.isNotBlank() && bookmarkFolderDao.findById(it) != null }
            val existing = bookmarkFolderDao.getAllOnce()
            val nextOrder = (existing.maxOfOrNull { it.orderIndex } ?: 2) + 1
            val created = BookmarkFolderEntity(
                id = "folder_${UUID.randomUUID()}",
                name = cleanName,
                parentFolderId = resolvedParent,
                orderIndex = nextOrder,
                isSystem = false,
                createdAt = System.currentTimeMillis(),
            )
            bookmarkFolderDao.upsert(created)
            created
        }
    }

    suspend fun renameBookmarkFolder(folderId: String, newName: String): Boolean {
        val cleanName = newName.trim()
        if (cleanName.isEmpty()) return false
        if (folderId == BookmarkFolderEntity.SYSTEM_LOCAL_ID ||
            folderId == BookmarkFolderEntity.SYSTEM_PRIVATE_ID ||
            folderId == BookmarkFolderEntity.SYSTEM_BROWSERHOME_ID
        ) {
            return false
        }
        return database.withTransaction {
            bookmarkFolderDao.renameNonSystem(folderId, cleanName) > 0
        }
    }

    suspend fun deleteBookmarkFolder(folderId: String): Boolean {
        if (folderId == BookmarkFolderEntity.SYSTEM_LOCAL_ID ||
            folderId == BookmarkFolderEntity.SYSTEM_PRIVATE_ID ||
            folderId == BookmarkFolderEntity.SYSTEM_BROWSERHOME_ID
        ) {
            return false
        }
        return database.withTransaction {
            ensureSystemBookmarkFoldersLocked()
            val target = bookmarkFolderDao.findById(folderId) ?: return@withTransaction false
            if (target.isSystem) return@withTransaction false
            val fallbackParent = target.parentFolderId
                ?.takeIf { it != target.id && bookmarkFolderDao.findById(it) != null }
                ?: BookmarkFolderEntity.SYSTEM_LOCAL_ID
            bookmarkFolderDao.reparentChildren(target.id, fallbackParent)
            bookmarkDao.reassignFolder(target.id, BookmarkFolderEntity.SYSTEM_LOCAL_ID)
            bookmarkFolderDao.deleteNonSystem(target.id) > 0
        }
    }

    suspend fun getBookmarkFoldersOnce(): List<BookmarkFolderEntity> =
        database.withTransaction {
            ensureSystemBookmarkFoldersLocked()
            bookmarkFolderDao.getAllOnce()
        }

    suspend fun getBookmarksOnce(): List<BookmarkEntity> = bookmarkDao.getAllOnce()

    suspend fun deleteBookmark(id: Long) = bookmarkDao.deleteById(id)

    suspend fun recordHistory(url: String, title: String) {
        if (!UrlUtils.isHttpOrHttps(url)) return
        val cleanTitle = title.ifBlank { UrlUtils.displayHostOrUrl(url) }
        val latest = historyDao.getLatest()
        val now = System.currentTimeMillis()
        if (latest != null && latest.url == url && (now - latest.visitedAt) < 10_000L) {
            historyDao.updateEntry(latest.id, cleanTitle, now)
        } else {
            historyDao.insert(HistoryEntity(title = cleanTitle, url = url, visitedAt = now))
        }
    }

    suspend fun recordIncognitoHistory(url: String, title: String) {
        if (!UrlUtils.isHttpOrHttps(url)) return
        val cleanTitle = title.ifBlank { UrlUtils.displayHostOrUrl(url) }
        val now = System.currentTimeMillis()
        _incognitoHistory.update { previous ->
            val latest = previous.firstOrNull()
            val updated = if (latest != null && latest.url == url && (now - latest.visitedAt) < 10_000L) {
                listOf(latest.copy(title = cleanTitle, visitedAt = now)) + previous.drop(1)
            } else {
                listOf(HistoryEntity(title = cleanTitle, url = url, visitedAt = now)) + previous
            }
            updated.sortedByDescending { it.visitedAt }.take(500)
        }
    }

    suspend fun clearIncognitoHistory() {
        _incognitoHistory.value = emptyList()
    }

    suspend fun deleteHistoryEntry(id: Long) = historyDao.deleteById(id)

    suspend fun clearHistory() = historyDao.clearAll()

    suspend fun setSiteAdBlock(hostOrUrl: String, enabled: Boolean) {
        val key = AdBlockEngine.normalizeSiteKey(hostOrUrl)
        if (key.isEmpty()) return
        siteSettingDao.upsert(SiteSettingEntity(host = key, adBlockEnabled = enabled))
    }

    suspend fun getSiteOverridesOnce(): Map<String, Boolean> =
        siteSettingDao.getAllOnce().associate { it.host to it.adBlockEnabled }

    suspend fun recordDownload(id: Long, fileName: String, url: String, mimeType: String) {
        downloadDao.insert(
            DownloadEntity(
                downloadManagerId = id,
                fileName = fileName,
                url = url,
                mimeType = mimeType,
            ),
        )
    }

    suspend fun removeDownloadRecord(id: Long) = downloadDao.deleteById(id)

    suspend fun saveSeriesPresetAndTags(preset: SeriesPresetEntity, tagsList: List<String>) {
        if (preset.seriesName.isNotBlank()) {
            seriesPresetDao.upsert(preset)
        }
        val now = System.currentTimeMillis()
        val tagEntities = tagsList
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .map { MangaTagEntity(tag = it, lastUsedAt = now) }
        if (tagEntities.isNotEmpty()) {
            mangaTagDao.upsertAll(tagEntities)
        }
    }

    suspend fun setHomepageUrl(url: String) = preferences.setHomepageUrl(url)

    suspend fun setSearchEngine(engine: SearchEngine) = preferences.setSearchEngine(engine)

    suspend fun setGlobalAdBlockEnabled(enabled: Boolean) =
        preferences.setGlobalAdBlockEnabled(enabled)

    suspend fun setPopupBlockerEnabled(enabled: Boolean) =
        preferences.setPopupBlockerEnabled(enabled)

    suspend fun setDarkThemeEnabled(enabled: Boolean) =
        preferences.setDarkThemeEnabled(enabled)

    suspend fun setThemeMode(mode: com.example.ui.theme.ThemeMode) =
        preferences.setThemeMode(mode)

    suspend fun setThemeAccentPreset(preset: com.example.ui.theme.ThemeAccentPreset) =
        preferences.setThemeAccentPreset(preset)

    suspend fun setReducedMotionEnabled(enabled: Boolean) =
        preferences.setReducedMotionEnabled(enabled)

    suspend fun saveReadingProgress(chapterKey: String, lastPageIndex: Int, totalPages: Int) {
        if (chapterKey.isBlank() || totalPages <= 0) return
        readingProgressDao.upsert(
            ReadingProgressEntity(
                chapterKey = chapterKey,
                lastPageIndex = lastPageIndex.coerceIn(0, (totalPages - 1).coerceAtLeast(0)),
                totalPages = totalPages,
                updatedAt = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun getReadingProgressOnce(chapterKey: String): ReadingProgressEntity? {
        if (chapterKey.isBlank()) return null
        return readingProgressDao.getByKey(chapterKey)
    }

    suspend fun migrateReadingProgress(oldKey: String, newKey: String) {
        if (oldKey.isBlank() || newKey.isBlank() || oldKey == newKey) return
        val existing = readingProgressDao.getByKey(oldKey) ?: return
        readingProgressDao.upsert(existing.copy(chapterKey = newKey, updatedAt = System.currentTimeMillis()))
        readingProgressDao.deleteByKey(oldKey)
    }

    suspend fun setMangaLibraryUri(uri: String) = preferences.setMangaLibraryUri(uri)

    suspend fun setConverterOutputUri(uri: String) = preferences.setConverterOutputUri(uri)

    suspend fun setExcluderMangaUri(uri: String) = preferences.setExcluderMangaUri(uri)

    suspend fun setWorkspaceFolderUri(uri: String) = preferences.setWorkspaceFolderUri(uri)

    suspend fun setInitialSetupCompleted(completed: Boolean) =
        preferences.setInitialSetupCompleted(completed)

    suspend fun setDeleteAfterConvertedEnabled(enabled: Boolean) =
        preferences.setDeleteAfterConvertedEnabled(enabled)

    suspend fun setRefixDeleteSucceededSources(enabled: Boolean) =
        preferences.setRefixDeleteSucceededSources(enabled)

    suspend fun setLibraryDirectoriesConfig(config: LibraryDirectoryConfig) =
        preferences.setLibraryDirectoriesConfig(config)

    suspend fun setSelectedLibraryDirectoryId(directoryId: String) =
        preferences.setSelectedLibraryDirectoryId(directoryId)

    suspend fun setMenuStyle(style: MenuStyle) = preferences.setMenuStyle(style)

    suspend fun setMenuVisibleCount(count: Int) = preferences.setMenuVisibleCount(count)

    suspend fun setMenuRightVisibleCount(count: Int) = preferences.setMenuRightVisibleCount(count)

    suspend fun setMenuAnimationEnabled(enabled: Boolean) =
        preferences.setMenuAnimationEnabled(enabled)

    suspend fun setMenuAnimationSpeed(speed: MenuAnimationSpeed) =
        preferences.setMenuAnimationSpeed(speed)

    suspend fun setCustomLayoutConfig(config: BrowserCustomLayoutConfig) =
        preferences.setCustomLayoutConfig(config)

    suspend fun setBarDesignConfig(config: BrowserBarDesignConfig) =
        preferences.setBarDesignConfig(config)

    suspend fun setBarHeightDp(block: BrowserBarBlock, heightDp: Int) =
        preferences.setBarHeightDp(block, heightDp)

    suspend fun migrateLegacyButtonBarHeightIfNeeded() =
        preferences.migrateLegacyButtonBarHeightIfNeeded()

    suspend fun migrateLegacyNightAmberThemeIfNeeded() =
        preferences.migrateLegacyNightAmberThemeIfNeeded()

    suspend fun migrateAmoledAuroraThemeIfNeeded() =
        preferences.migrateAmoledAuroraThemeIfNeeded()

    suspend fun migrateMenuVisibleCountDefaultIfNeeded() =
        preferences.migrateMenuVisibleCountDefaultIfNeeded()

    suspend fun migrateAppIconGesturesIfNeeded() =
        preferences.migrateAppIconGesturesIfNeeded()

    suspend fun migrateAppIconGesturesToMenuV2IfNeeded() =
        preferences.migrateAppIconGesturesToMenuV2IfNeeded()

    suspend fun migrateLegacyMenuStyleIfNeeded() =
        preferences.migrateLegacyMenuStyleIfNeeded()

    suspend fun migrateLegacyMenuOrderToRadialSlotsIfNeeded() =
        preferences.migrateLegacyMenuOrderToRadialSlotsIfNeeded()

    suspend fun setLibraryGridView(isGrid: Boolean) = preferences.setLibraryGridView(isGrid)

    suspend fun setConfirmBeforeExitingGroup(enabled: Boolean) =
        preferences.setConfirmBeforeExitingGroup(enabled)

    suspend fun setTabsPanelSide(side: String) =
        preferences.setTabsPanelSide(side)

    suspend fun setKnownMenuActionIds(ids: Set<String>) =
        preferences.setKnownMenuActionIds(ids)

    suspend fun setUnseenNewMenuActionIds(ids: Set<String>) =
        preferences.setUnseenNewMenuActionIds(ids)

    suspend fun setProcessCenterEnabled(enabled: Boolean) =
        preferences.setProcessCenterEnabled(enabled)

    suspend fun setProcessCenterShowCapsuleWhenIdle(show: Boolean) =
        preferences.setProcessCenterShowCapsuleWhenIdle(show)

    suspend fun setProcessCenterGlassStyle(glass: Boolean) =
        preferences.setProcessCenterGlassStyle(glass)

    suspend fun setProcessCenterCompactRows(compact: Boolean) =
        preferences.setProcessCenterCompactRows(compact)

    suspend fun setProcessCenterAutoCollapseOnComplete(autoCollapse: Boolean) =
        preferences.setProcessCenterAutoCollapseOnComplete(autoCollapse)

    suspend fun setProcessCenterShowCompletedInCapsule(show: Boolean) =
        preferences.setProcessCenterShowCompletedInCapsule(show)

    suspend fun setProcessCenterAnimationsEnabled(enabled: Boolean) =
        preferences.setProcessCenterAnimationsEnabled(enabled)

    suspend fun setProcessCenterLogRetentionDays(days: Int) =
        preferences.setProcessCenterLogRetentionDays(days)

    suspend fun upsertProcessJob(job: ProcessJobEntity) = processJobDao.upsert(job)

    suspend fun getProcessJobById(jobId: String): ProcessJobEntity? = processJobDao.getById(jobId)

    suspend fun getUnfinishedProcessJobsOnce(): List<ProcessJobEntity> =
        processJobDao.getUnfinishedOnce()

    suspend fun getAllProcessJobsOnce(): List<ProcessJobEntity> = processJobDao.getAllOnce()

    suspend fun pruneFinishedProcessJobsOlderThan(cutoffUtcMs: Long): Int {
        val removed = processJobDao.pruneFinishedOlderThan(cutoffUtcMs)
        processWorkflowStepDao.deleteOrphaned()
        return removed
    }

    suspend fun clearFinishedProcessJobs(): Int {
        val removed = processJobDao.clearFinished()
        processWorkflowStepDao.deleteOrphaned()
        return removed
    }

    suspend fun insertProcessActivityLog(log: ProcessActivityLogEntity): Long =
        processActivityLogDao.insert(log)

    suspend fun getRecentProcessActivityLogsOnce(limit: Int = 2000): List<ProcessActivityLogEntity> =
        processActivityLogDao.getRecentOnce(limit)

    suspend fun getProcessLogsForJobOnce(jobId: String): List<ProcessActivityLogEntity> =
        processActivityLogDao.getByJobIdOnce(jobId)

    suspend fun pruneProcessActivityLogsOlderThan(cutoffUtcMs: Long): Int =
        processActivityLogDao.deleteOlderThanPreservingUnfinished(cutoffUtcMs)

    suspend fun clearFinishedProcessActivityLogs(): Int =
        processActivityLogDao.clearFinishedLogs()

    suspend fun upsertProcessWorkflowStep(step: ProcessWorkflowStepEntity) =
        processWorkflowStepDao.upsert(step)

    suspend fun upsertProcessWorkflowSteps(steps: List<ProcessWorkflowStepEntity>) =
        processWorkflowStepDao.upsertAll(steps)

    suspend fun getAllProcessWorkflowStepsOnce(): List<ProcessWorkflowStepEntity> =
        processWorkflowStepDao.getAllOnce()

    suspend fun getProcessWorkflowStepsForJobOnce(jobId: String): List<ProcessWorkflowStepEntity> =
        processWorkflowStepDao.getForJobOnce(jobId)

    suspend fun clearProcessWorkflowStepsForJob(jobId: String) =
        processWorkflowStepDao.deleteForJob(jobId)

    suspend fun recordMangaTags(tagsList: List<String>) {
        val now = System.currentTimeMillis()
        val existing = mangaTagDao.getAllOnce().map { it.tag.lowercase(java.util.Locale.ROOT) }.toSet()
        val newTags = tagsList.map { it.trim() }
            .filter { it.isNotEmpty() && it.lowercase(java.util.Locale.ROOT) !in existing }
            .distinctBy { it.lowercase(java.util.Locale.ROOT) }
            .map { MangaTagEntity(tag = it, lastUsedAt = now) }
        if (newTags.isNotEmpty()) mangaTagDao.upsertAll(newTags)
    }

    suspend fun exportBackupSnapshot(
        appVersionName: String = "",
        appVersionCode: Int = 0,
        adFilterLists: List<BackupAdFilterRecord> = emptyList(),
        installedExtensions: List<BackupExtensionRecord> = emptyList(),
    ): BrowserBackupSnapshot {
        val currentSettings = settings.first()
        val currentActiveTabId = activeTabId.first().takeIf { it > 0L }
        val currentIncognitoActiveTabId = activeIncognitoTabId.first().takeIf { it > 0L }
        val allTabs = tabDao.getAllOnce()
        val allGroups = tabGroupDao.getAllOnce()
        val tabs = allTabs.filterNot { it.isIncognito }
        val incognitoTabs = allTabs.filter { it.isIncognito }
        val groups = allGroups.filterNot { it.isIncognito }
        val incognitoGroups = allGroups.filter { it.isIncognito }
        val bookmarkFolders = getBookmarkFoldersOnce()
        val bookmarks = bookmarkDao.getAllOnce()
        val historyEntries = historyDao.getAllOnce()
        val incognitoHistoryEntries = _incognitoHistory.value
        val siteSettings = siteSettingDao.getAllOnce()
        val customRules = customBlockRuleDao.getAllOnce()
        val seriesPresets = seriesPresetDao.getAllOnce()
        val mangaTags = mangaTagDao.getAllOnce()
        val readingProgress = readingProgressDao.getAllOnce()
        val downloads = downloadDao.getAllOnce()
        val retentionDays = currentSettings.processCenterLogRetentionDays.coerceIn(7, 365)
        val retentionCutoffMs = System.currentTimeMillis() - (retentionDays.toLong() * 24L * 60L * 60L * 1000L)
        val finishedProcessJobs = processJobDao.getAllOnce().filter { job ->
            BrowserDataBackupCodec.isFinishedProcessStatus(job.status) &&
                (job.completedAtUtcMs.takeIf { it > 0L } ?: job.updatedAtUtcMs) >= retentionCutoffMs
        }
        val processLogs = processActivityLogDao.getRecentOnce(5000).filter { log ->
            log.timestampUtcMs >= retentionCutoffMs
        }

        val syncedDirectories = LibraryDirectoryManager.initializeOrSync(
            config = currentSettings.libraryDirectoriesConfig,
            legacyMangaLibraryUri = currentSettings.mangaLibraryUri,
            legacyConverterOutputUri = currentSettings.converterOutputUri,
            legacyExcluderMangaUri = currentSettings.excluderMangaUri,
        )

        val validFolderIds = bookmarkFolders.map { it.id }.toSet()

        return BrowserBackupSnapshot(
            format = BrowserBackupSnapshot.ZIP_MANIFEST_FORMAT,
            version = BrowserBackupSnapshot.CURRENT_VERSION,
            exportedAtMs = System.currentTimeMillis(),
            appVersionName = appVersionName,
            appVersionCode = appVersionCode,
            activeTabId = currentActiveTabId,
            incognitoActiveTabId = currentIncognitoActiveTabId,
            settings = BackupSettingsRecord.fromSettings(currentSettings),
            bookmarkFolders = bookmarkFolders.map {
                BackupBookmarkFolderRecord(
                    id = it.id,
                    name = it.name,
                    parentFolderId = it.parentFolderId,
                    orderIndex = it.orderIndex,
                    isSystem = it.isSystem,
                    createdAt = it.createdAt,
                )
            },
            bookmarks = bookmarks.map {
                BackupBookmarkRecord(
                    title = it.title,
                    url = it.url,
                    createdAt = it.createdAt,
                    folderId = it.folderId.takeIf { id -> id in validFolderIds }
                        ?: BookmarkFolderEntity.SYSTEM_LOCAL_ID,
                )
            },
            history = historyEntries.map {
                BackupHistoryRecord(
                    title = it.title,
                    url = it.url,
                    visitedAt = it.visitedAt,
                )
            },
            incognitoHistory = incognitoHistoryEntries.map {
                BackupHistoryRecord(
                    title = it.title,
                    url = it.url,
                    visitedAt = it.visitedAt,
                )
            },
            tabGroups = groups.map {
                BackupTabGroupRecord(
                    id = it.id,
                    title = it.title,
                    isExpanded = it.isExpanded,
                    position = it.position,
                    createdAt = it.createdAt,
                )
            },
            tabs = tabs.map {
                BackupTabRecord(
                    id = it.id,
                    url = it.url,
                    title = it.title,
                    isDesktopMode = it.isDesktopMode,
                    position = it.position,
                    lastAccessedAt = it.lastAccessedAt,
                    groupId = it.groupId,
                )
            },
            incognitoTabGroups = incognitoGroups.map {
                BackupTabGroupRecord(
                    id = it.id,
                    title = it.title,
                    isExpanded = it.isExpanded,
                    position = it.position,
                    createdAt = it.createdAt,
                )
            },
            incognitoTabs = incognitoTabs.map {
                BackupTabRecord(
                    id = it.id,
                    url = it.url,
                    title = it.title,
                    isDesktopMode = it.isDesktopMode,
                    position = it.position,
                    lastAccessedAt = it.lastAccessedAt,
                    groupId = it.groupId,
                )
            },
            siteSettings = siteSettings.map {
                BackupSiteSettingRecord(
                    host = it.host,
                    adBlockEnabled = it.adBlockEnabled,
                    updatedAt = it.updatedAt,
                )
            },
            customBlockRules = customRules.map {
                BackupCustomBlockRuleRecord(
                    siteHost = it.siteHost,
                    pattern = it.pattern,
                    isHostRule = it.isHostRule,
                    createdAt = it.createdAt,
                )
            },
            seriesPresets = seriesPresets.map {
                BackupSeriesPresetRecord(
                    seriesName = it.seriesName,
                    tags = it.tags,
                    genre = it.genre,
                    seriesGroup = it.seriesGroup,
                    languageIso = it.languageIso,
                    rightToLeft = it.rightToLeft,
                    writer = it.writer,
                    updatedAt = it.updatedAt,
                )
            },
            mangaTags = mangaTags.map {
                BackupMangaTagRecord(
                    tag = it.tag,
                    lastUsedAt = it.lastUsedAt,
                )
            },
            readingProgress = readingProgress.map {
                BackupReadingProgressRecord(
                    chapterKey = it.chapterKey,
                    lastPageIndex = it.lastPageIndex,
                    totalPages = it.totalPages,
                    updatedAt = it.updatedAt,
                )
            },
            directories = syncedDirectories.entries.mapIndexed { idx, entry ->
                BackupDirectoryRecord.fromEntry(entry, idx)
            },
            adFilterLists = adFilterLists,
            extensions = installedExtensions,
            downloads = downloads.map { dl ->
                BackupDownloadRecord(
                    fileName = dl.fileName,
                    url = dl.url,
                    mimeType = dl.mimeType,
                    createdAt = dl.createdAt,
                )
            },
            processJobs = finishedProcessJobs.map { job ->
                BackupProcessJobRecord(
                    jobId = job.jobId,
                    jobType = job.jobType,
                    displayName = job.displayName,
                    description = job.description,
                    sourceLocation = job.sourceLocation,
                    destinationLocation = job.destinationLocation,
                    createdAtUtcMs = job.createdAtUtcMs,
                    startedAtUtcMs = job.startedAtUtcMs,
                    updatedAtUtcMs = job.updatedAtUtcMs,
                    completedAtUtcMs = job.completedAtUtcMs,
                    status = job.status,
                    currentStage = job.currentStage,
                    completedItems = job.completedItems,
                    totalItems = job.totalItems,
                    failedItems = job.failedItems,
                    skippedItems = job.skippedItems,
                    warningItems = job.warningItems,
                    errorMessage = job.errorMessage,
                )
            },
            processActivityLogs = processLogs.map { log ->
                BackupProcessLogRecord(
                    jobId = log.jobId,
                    timestampUtcMs = log.timestampUtcMs,
                    operationType = log.operationType,
                    category = log.category,
                    severity = log.severity,
                    sourceRef = log.sourceRef,
                    destinationRef = log.destinationRef,
                    fileName = log.fileName,
                    description = log.description,
                    result = log.result,
                    technicalDetails = log.technicalDetails,
                )
            },
        )
    }

    suspend fun applyBackupSnapshot(
        snapshot: BrowserBackupSnapshot,
        mode: ImportMode,
        fallbackHomeTitle: String,
        permissionChecker: (String) -> Boolean = { true },
        installedExtensionIds: Set<String> = emptySet(),
        selectedCategories: Set<BackupCategory>? = null,
    ): BackupApplyReport {
        val currentSettings = settings.first()
        val effectiveCategories = BackupCategory.expandDependencies(
            selectedCategories ?: BackupCategory.ALL_SET,
        )
        var importedBookmarksCount = 0
        var importedBookmarkFoldersCount = 0
        var importedHistoryCount = 0
        var importedTabsCount = 0
        var importedGroupsCount = 0
        var importedPresetsCount = 0
        var importedTagsCount = 0
        var importedProgressCount = 0
        var importedSiteRulesCount = 0
        var importedDirectoriesCount = 0
        var importedDownloadsCount = 0
        var importedProcessJobsCount = 0
        var importedProcessLogsCount = 0

        var activeTabToSelect: Long? = null
        var incognitoActiveTabToSelect: Long? = null
        var shouldUpdateIncognitoActiveTab = false
        var nextIncognitoHistory: List<HistoryEntity>? = null
        val previousActiveTabId = activeTabId.first()
        val existingIncognitoHistory = _incognitoHistory.value

        database.withTransaction {
            ensureSystemBookmarkFoldersLocked()
            when (mode) {
                ImportMode.MERGE -> {
                    if (BackupCategory.BOOKMARK_FOLDERS in effectiveCategories ||
                        BackupCategory.BOOKMARKS in effectiveCategories
                    ) {
                        val incomingBookmarks = if (BackupCategory.BOOKMARKS in effectiveCategories) {
                            snapshot.bookmarks
                        } else {
                            emptyList()
                        }
                        val mergeResult = BrowserDataBackupCodec.mergeBookmarkTree(
                            existingFolders = bookmarkFolderDao.getAllOnce(),
                            existingBookmarks = bookmarkDao.getAllOnce(),
                            importedFolders = snapshot.bookmarkFolders,
                            importedBookmarks = incomingBookmarks,
                        )
                        if (mergeResult.folders.isNotEmpty()) {
                            bookmarkFolderDao.upsertAll(mergeResult.folders)
                        }
                        if (BackupCategory.BOOKMARKS in effectiveCategories && mergeResult.bookmarks.isNotEmpty()) {
                            bookmarkDao.insertAll(mergeResult.bookmarks)
                        }
                        importedBookmarkFoldersCount = mergeResult.addedFoldersCount
                        importedBookmarksCount = if (BackupCategory.BOOKMARKS in effectiveCategories) {
                            mergeResult.addedBookmarksCount
                        } else {
                            0
                        }
                    }

                    if (BackupCategory.HISTORY in effectiveCategories) {
                        val newHistory = BrowserDataBackupCodec.mergeHistory(
                            historyDao.getAllOnce(),
                            snapshot.history,
                        )
                        if (newHistory.isNotEmpty()) {
                            historyDao.insertAll(newHistory)
                        }
                        importedHistoryCount = newHistory.size
                    }

                    if (BackupCategory.SITE_SETTINGS in effectiveCategories) {
                        val newSiteSettings = BrowserDataBackupCodec.mergeSiteSettings(
                            siteSettingDao.getAllOnce(),
                            snapshot.siteSettings,
                        )
                        newSiteSettings.forEach { siteSettingDao.upsert(it) }
                        importedSiteRulesCount += newSiteSettings.size
                    }

                    if (BackupCategory.CUSTOM_BLOCK_RULES in effectiveCategories) {
                        val newBlockRules = BrowserDataBackupCodec.mergeCustomBlockRules(
                            customBlockRuleDao.getAllOnce(),
                            snapshot.customBlockRules,
                        )
                        if (newBlockRules.isNotEmpty()) {
                            customBlockRuleDao.insertAll(newBlockRules)
                        }
                        importedSiteRulesCount += newBlockRules.size
                    }

                    if (BackupCategory.SERIES_PRESETS in effectiveCategories) {
                        val newPresets = BrowserDataBackupCodec.mergeSeriesPresets(
                            seriesPresetDao.getAllOnce(),
                            snapshot.seriesPresets,
                        )
                        if (newPresets.isNotEmpty()) {
                            seriesPresetDao.upsertAll(newPresets)
                        }
                        importedPresetsCount = newPresets.size
                    }

                    if (BackupCategory.MANGA_TAGS in effectiveCategories) {
                        val newTags = BrowserDataBackupCodec.mergeMangaTags(
                            mangaTagDao.getAllOnce(),
                            snapshot.mangaTags,
                        )
                        if (newTags.isNotEmpty()) {
                            mangaTagDao.upsertAll(newTags)
                        }
                        importedTagsCount = newTags.size
                    }

                    if (BackupCategory.READING_PROGRESS in effectiveCategories) {
                        val newProgress = BrowserDataBackupCodec.mergeReadingProgress(
                            readingProgressDao.getAllOnce(),
                            snapshot.readingProgress,
                        )
                        if (newProgress.isNotEmpty()) {
                            readingProgressDao.upsertAll(newProgress)
                        }
                        importedProgressCount = newProgress.size
                    }

                    if (BackupCategory.TAB_GROUPS in effectiveCategories ||
                        BackupCategory.TABS in effectiveCategories
                    ) {
                        val existingWorkspace = TabWorkspaceState(
                            tabs = tabDao.getAllOnce(),
                            groups = tabGroupDao.getAllOnce(),
                        )
                        if (BackupCategory.TABS in effectiveCategories) {
                            val mergedWorkspace = BrowserDataBackupCodec.mergeTabWorkspace(
                                existing = existingWorkspace,
                                importedTabs = snapshot.tabs,
                                importedGroups = snapshot.tabGroups,
                            )
                            if (snapshot.tabs.isNotEmpty()) {
                                tabDao.upsertAll(mergedWorkspace.tabs)
                                if (mergedWorkspace.groups.isNotEmpty()) {
                                    tabGroupDao.upsertAll(mergedWorkspace.groups)
                                }
                            } else if (snapshot.tabGroups.isNotEmpty()) {
                                val mergedGroupsOnly = BrowserDataBackupCodec.mergeTabWorkspace(
                                    existing = existingWorkspace,
                                    importedTabs = emptyList(),
                                    importedGroups = snapshot.tabGroups,
                                )
                                if (mergedGroupsOnly.groups.isNotEmpty()) {
                                    tabGroupDao.upsertAll(mergedGroupsOnly.groups)
                                }
                            }
                            importedTabsCount = (mergedWorkspace.tabs.size - existingWorkspace.tabs.size)
                                .coerceAtLeast(0)
                            importedGroupsCount = (mergedWorkspace.groups.size - existingWorkspace.groups.size)
                                .coerceAtLeast(0)
                        } else {
                            val existingGroupTitles = existingWorkspace.groups
                                .filterNot { it.isIncognito }
                                .map { it.title.trim().lowercase() }
                                .toSet()
                            val maxGroupId = existingWorkspace.groups.maxOfOrNull { it.id } ?: 0L
                            var nextGroupId = maxGroupId + 1L
                            var nextPos = existingWorkspace.groups.size
                            val newGroups = snapshot.tabGroups.filter { g ->
                                g.title.trim().lowercase() !in existingGroupTitles
                            }.map { g ->
                                TabGroupEntity(
                                    id = nextGroupId++,
                                    title = g.title,
                                    isExpanded = g.isExpanded,
                                    position = nextPos++,
                                    createdAt = g.createdAt.takeIf { it > 0L } ?: System.currentTimeMillis(),
                                    isIncognito = false,
                                )
                            }
                            if (newGroups.isNotEmpty()) {
                                tabGroupDao.upsertAll(newGroups)
                            }
                            importedGroupsCount = newGroups.size
                        }
                    }
                }

                ImportMode.REPLACE -> {
                    if (BackupCategory.BOOKMARK_FOLDERS in effectiveCategories &&
                        BackupCategory.BOOKMARKS in effectiveCategories
                    ) {
                        val replaceResult = BrowserDataBackupCodec.prepareReplaceBookmarkTree(
                            importedFolders = snapshot.bookmarkFolders,
                            importedBookmarks = snapshot.bookmarks,
                        )
                        bookmarkDao.clearAll()
                        bookmarkFolderDao.clearAll()
                        bookmarkFolderDao.upsertAll(replaceResult.folders)
                        ensureSystemBookmarkFoldersLocked()
                        if (replaceResult.bookmarks.isNotEmpty()) {
                            bookmarkDao.insertAll(replaceResult.bookmarks)
                        }
                        importedBookmarkFoldersCount = replaceResult.addedFoldersCount
                        importedBookmarksCount = replaceResult.addedBookmarksCount
                    } else if (BackupCategory.BOOKMARK_FOLDERS in effectiveCategories) {
                        val replaceFoldersOnly = BrowserDataBackupCodec.prepareReplaceBookmarkTree(
                            importedFolders = snapshot.bookmarkFolders,
                            importedBookmarks = emptyList(),
                        )
                        val validIds = replaceFoldersOnly.folders.map { it.id }.toSet() +
                            setOf(
                                BookmarkFolderEntity.SYSTEM_LOCAL_ID,
                                BookmarkFolderEntity.SYSTEM_PRIVATE_ID,
                                BookmarkFolderEntity.SYSTEM_BROWSERHOME_ID,
                            )
                        val existingBookmarks = bookmarkDao.getAllOnce()
                        bookmarkFolderDao.clearAll()
                        bookmarkFolderDao.upsertAll(replaceFoldersOnly.folders)
                        ensureSystemBookmarkFoldersLocked()
                        existingBookmarks.forEach { bm ->
                            if (bm.folderId !in validIds) {
                                bookmarkDao.updateFolder(bm.id, BookmarkFolderEntity.SYSTEM_LOCAL_ID)
                            }
                        }
                        importedBookmarkFoldersCount = replaceFoldersOnly.addedFoldersCount
                    }

                    if (BackupCategory.HISTORY in effectiveCategories) {
                        historyDao.clearAll()
                        val historyToInsert = snapshot.history.map {
                            HistoryEntity(
                                title = it.title,
                                url = it.url,
                                visitedAt = it.visitedAt.takeIf { ts -> ts > 0L }
                                    ?: System.currentTimeMillis(),
                            )
                        }
                        if (historyToInsert.isNotEmpty()) {
                            historyDao.insertAll(historyToInsert)
                        }
                        importedHistoryCount = historyToInsert.size
                    }

                    if (BackupCategory.SITE_SETTINGS in effectiveCategories) {
                        siteSettingDao.clearAll()
                        snapshot.siteSettings.forEach {
                            siteSettingDao.upsert(
                                SiteSettingEntity(
                                    host = it.host,
                                    adBlockEnabled = it.adBlockEnabled,
                                    updatedAt = it.updatedAt,
                                ),
                            )
                        }
                        importedSiteRulesCount += snapshot.siteSettings.size
                    }

                    if (BackupCategory.CUSTOM_BLOCK_RULES in effectiveCategories) {
                        customBlockRuleDao.clearAll()
                        val rulesToInsert = snapshot.customBlockRules.map {
                            CustomBlockRuleEntity(
                                siteHost = it.siteHost,
                                pattern = it.pattern,
                                isHostRule = it.isHostRule,
                                createdAt = it.createdAt.takeIf { ts -> ts > 0L }
                                    ?: System.currentTimeMillis(),
                            )
                        }
                        if (rulesToInsert.isNotEmpty()) {
                            customBlockRuleDao.insertAll(rulesToInsert)
                        }
                        importedSiteRulesCount += rulesToInsert.size
                    }

                    if (BackupCategory.SERIES_PRESETS in effectiveCategories) {
                        seriesPresetDao.clearAll()
                        val presetsToInsert = snapshot.seriesPresets.map {
                            SeriesPresetEntity(
                                seriesName = it.seriesName,
                                tags = it.tags,
                                genre = it.genre,
                                seriesGroup = it.seriesGroup,
                                languageIso = it.languageIso,
                                rightToLeft = it.rightToLeft,
                                writer = it.writer,
                                updatedAt = it.updatedAt,
                            )
                        }
                        if (presetsToInsert.isNotEmpty()) {
                            seriesPresetDao.upsertAll(presetsToInsert)
                        }
                        importedPresetsCount = presetsToInsert.size
                    }

                    if (BackupCategory.MANGA_TAGS in effectiveCategories) {
                        mangaTagDao.clearAll()
                        val tagsToInsert = snapshot.mangaTags.map {
                            MangaTagEntity(tag = it.tag, lastUsedAt = it.lastUsedAt)
                        }
                        if (tagsToInsert.isNotEmpty()) {
                            mangaTagDao.upsertAll(tagsToInsert)
                        }
                        importedTagsCount = tagsToInsert.size
                    }

                    if (BackupCategory.READING_PROGRESS in effectiveCategories) {
                        readingProgressDao.clearAll()
                        val progressToInsert = snapshot.readingProgress.map {
                            ReadingProgressEntity(
                                chapterKey = it.chapterKey,
                                lastPageIndex = it.lastPageIndex,
                                totalPages = it.totalPages,
                                updatedAt = it.updatedAt,
                            )
                        }
                        if (progressToInsert.isNotEmpty()) {
                            readingProgressDao.upsertAll(progressToInsert)
                        }
                        importedProgressCount = progressToInsert.size
                    }

                    if (BackupCategory.TAB_GROUPS in effectiveCategories &&
                        BackupCategory.TABS in effectiveCategories
                    ) {
                        // Import REPLACE must never delete incognito tabs or groups
                        tabDao.deleteByMode(isIncognito = false)
                        tabGroupDao.deleteByMode(isIncognito = false)
                        val importedRawTabs = snapshot.tabs.map {
                            TabEntity(
                                id = it.id,
                                url = it.url,
                                title = it.title,
                                isDesktopMode = it.isDesktopMode,
                                position = it.position,
                                lastAccessedAt = it.lastAccessedAt,
                                savedStateBlob = null,
                                groupId = it.groupId,
                            )
                        }
                        val importedRawGroups = snapshot.tabGroups.map {
                            TabGroupEntity(
                                id = it.id,
                                title = it.title,
                                isExpanded = it.isExpanded,
                                position = it.position,
                                createdAt = it.createdAt,
                            )
                        }
                        val normalizedWorkspace = if (importedRawTabs.isNotEmpty()) {
                            TabGroupManager.normalize(importedRawTabs, importedRawGroups)
                        } else {
                            val homeUrl = snapshot.settings?.homepageUrl
                                ?.takeIf { it.isNotBlank() }
                                ?: currentSettings.homepageUrl.takeIf { it.isNotBlank() }
                                ?: UrlUtils.HOME_URL
                            TabWorkspaceState(
                                tabs = listOf(
                                    TabEntity(
                                        id = System.currentTimeMillis(),
                                        url = homeUrl,
                                        title = fallbackHomeTitle,
                                        position = 0,
                                    ),
                                ),
                                groups = emptyList(),
                            )
                        }
                        tabDao.upsertAll(normalizedWorkspace.tabs)
                        if (normalizedWorkspace.groups.isNotEmpty()) {
                            tabGroupDao.upsertAll(normalizedWorkspace.groups)
                        }
                        val preferredActive = snapshot.activeTabId
                            ?.takeIf { desired -> normalizedWorkspace.tabs.any { it.id == desired } }
                        activeTabToSelect = preferredActive ?: normalizedWorkspace.tabs.firstOrNull()?.id
                        importedTabsCount = if (importedRawTabs.isNotEmpty()) normalizedWorkspace.tabs.size else 0
                        importedGroupsCount = normalizedWorkspace.groups.size
                    } else if (BackupCategory.TAB_GROUPS in effectiveCategories) {
                        val existingNormalTabs = tabDao.getAllOnce().filterNot { it.isIncognito }
                        tabGroupDao.deleteByMode(isIncognito = false)
                        val importedRawGroups = snapshot.tabGroups.map {
                            TabGroupEntity(
                                id = it.id,
                                title = it.title,
                                isExpanded = it.isExpanded,
                                position = it.position,
                                createdAt = it.createdAt,
                                isIncognito = false,
                            )
                        }
                        if (importedRawGroups.isNotEmpty()) {
                            tabGroupDao.upsertAll(importedRawGroups)
                        }
                        val validGroupIds = importedRawGroups.map { it.id }.toSet()
                        val detachedTabs = existingNormalTabs.filter {
                            it.groupId != null && it.groupId !in validGroupIds
                        }.map { it.copy(groupId = null) }
                        if (detachedTabs.isNotEmpty()) {
                            tabDao.upsertAll(detachedTabs)
                        }
                        importedGroupsCount = importedRawGroups.size
                    }
                }
            }

            if (BackupCategory.INCOGNITO in effectiveCategories) {
                val incomingHistory = snapshot.incognitoHistory.map { record ->
                    HistoryEntity(
                        title = record.title,
                        url = record.url,
                        visitedAt = record.visitedAt.takeIf { it > 0L } ?: System.currentTimeMillis(),
                    )
                }
                nextIncognitoHistory = if (mode == ImportMode.REPLACE) {
                    incomingHistory.sortedByDescending { it.visitedAt }.take(500)
                } else {
                    (existingIncognitoHistory + incomingHistory)
                        .distinctBy { it.url to it.visitedAt }
                        .sortedByDescending { it.visitedAt }
                        .take(500)
                }

                if (mode == ImportMode.REPLACE) {
                    tabDao.deleteByMode(isIncognito = true)
                    tabGroupDao.deleteByMode(isIncognito = true)
                    shouldUpdateIncognitoActiveTab = true
                }

                val allExistingTabs = tabDao.getAllOnce()
                val allExistingGroups = tabGroupDao.getAllOnce()
                var nextTabId = (allExistingTabs.maxOfOrNull { it.id } ?: 0L).coerceAtLeast(0L) + 1L
                var nextGroupId = (allExistingGroups.maxOfOrNull { it.id } ?: 0L).coerceAtLeast(0L) + 1L
                val groupIdMap = linkedMapOf<Long, Long>()
                val incomingGroups = snapshot.incognitoTabGroups.map { group ->
                    val newId = nextGroupId++
                    groupIdMap[group.id] = newId
                    TabGroupEntity(
                        id = newId,
                        title = group.title,
                        isExpanded = group.isExpanded,
                        position = group.position,
                        createdAt = group.createdAt.takeIf { it > 0L } ?: System.currentTimeMillis(),
                        isIncognito = true,
                    )
                }
                val incomingTabs = snapshot.incognitoTabs.map { tab ->
                    TabEntity(
                        id = nextTabId++,
                        url = tab.url,
                        title = tab.title,
                        isDesktopMode = tab.isDesktopMode,
                        position = tab.position,
                        lastAccessedAt = tab.lastAccessedAt.takeIf { it > 0L } ?: System.currentTimeMillis(),
                        savedStateBlob = null,
                        groupId = tab.groupId?.let { groupIdMap[it] },
                        isIncognito = true,
                    )
                }
                val privateWorkspace = TabGroupManager.normalize(
                    tabs = (if (mode == ImportMode.MERGE) allExistingTabs.filter { it.isIncognito } else emptyList()) + incomingTabs,
                    groups = (if (mode == ImportMode.MERGE) allExistingGroups.filter { it.isIncognito } else emptyList()) + incomingGroups,
                )
                if (privateWorkspace.tabs.isNotEmpty()) tabDao.upsertAll(privateWorkspace.tabs)
                if (privateWorkspace.groups.isNotEmpty()) tabGroupDao.upsertAll(privateWorkspace.groups)
                importedTabsCount += incomingTabs.size
                importedGroupsCount += incomingGroups.size

                val importedActive = snapshot.incognitoActiveTabId?.let { sourceId ->
                    snapshot.incognitoTabs.indexOfFirst { it.id == sourceId }
                        .takeIf { it >= 0 }
                        ?.let { incomingTabs.getOrNull(it)?.id }
                }
                if (importedActive != null) {
                    incognitoActiveTabToSelect = importedActive
                    shouldUpdateIncognitoActiveTab = true
                } else if (mode == ImportMode.REPLACE) {
                    incognitoActiveTabToSelect = privateWorkspace.tabs.firstOrNull()?.id
                }
                importedHistoryCount += incomingHistory.size
            }

            // Downloads list (records only; never re-downloads files automatically)
            if (BackupCategory.DOWNLOADS in effectiveCategories) {
                if (mode == ImportMode.REPLACE) {
                    downloadDao.clearAll()
                    val toInsert = snapshot.downloads.mapIndexed { idx, dl ->
                        DownloadEntity(
                            downloadManagerId = -(idx.toLong() + 1L),
                            fileName = dl.fileName,
                            url = dl.url,
                            mimeType = dl.mimeType,
                            createdAt = dl.createdAt.takeIf { it > 0L } ?: System.currentTimeMillis(),
                        )
                    }
                    if (toInsert.isNotEmpty()) {
                        downloadDao.insertAll(toInsert)
                    }
                    importedDownloadsCount = toInsert.size
                } else if (snapshot.downloads.isNotEmpty()) {
                    val existingDownloads = downloadDao.getAllOnce()
                    val existingKeys = existingDownloads.map {
                        "${it.url.trim().lowercase()}|${it.fileName.trim().lowercase()}|${it.createdAt}"
                    }.toSet()
                    val minExistingId = existingDownloads.minOfOrNull { it.downloadManagerId } ?: 0L
                    var nextSyntheticId = if (minExistingId < 0L) minExistingId - 1L else -1L
                    val toInsert = snapshot.downloads.filter { dl ->
                        val key = "${dl.url.trim().lowercase()}|${dl.fileName.trim().lowercase()}|${dl.createdAt}"
                        key !in existingKeys
                    }.map { dl ->
                        val id = nextSyntheticId--
                        DownloadEntity(
                            downloadManagerId = id,
                            fileName = dl.fileName,
                            url = dl.url,
                            mimeType = dl.mimeType,
                            createdAt = dl.createdAt.takeIf { it > 0L } ?: System.currentTimeMillis(),
                        )
                    }
                    if (toInsert.isNotEmpty()) {
                        downloadDao.insertAll(toInsert)
                    }
                    importedDownloadsCount = toInsert.size
                }
            }

            // Process history: ONLY finished jobs & logs; never delete or restore unfinished jobs.
            if (BackupCategory.PROCESS_HISTORY in effectiveCategories) {
                val finishedIncomingJobs = snapshot.processJobs.filter {
                    BrowserDataBackupCodec.isFinishedProcessStatus(it.status)
                }
                if (mode == ImportMode.REPLACE) {
                    processJobDao.clearFinished()
                    processActivityLogDao.clearFinishedLogs()
                }
                val existingJobIds = if (mode == ImportMode.MERGE) {
                    processJobDao.getAllOnce().map { it.jobId }.toSet()
                } else {
                    emptySet()
                }
                val jobsToInsert = finishedIncomingJobs.filter { it.jobId !in existingJobIds }
                jobsToInsert.forEach { job ->
                    processJobDao.upsert(
                        ProcessJobEntity(
                            jobId = job.jobId,
                            jobType = job.jobType,
                            displayName = job.displayName,
                            description = job.description,
                            sourceLocation = job.sourceLocation,
                            destinationLocation = job.destinationLocation,
                            createdAtUtcMs = job.createdAtUtcMs,
                            startedAtUtcMs = job.startedAtUtcMs,
                            updatedAtUtcMs = job.updatedAtUtcMs,
                            completedAtUtcMs = job.completedAtUtcMs,
                            status = job.status,
                            currentStage = job.currentStage,
                            completedItems = job.completedItems,
                            totalItems = job.totalItems,
                            failedItems = job.failedItems,
                            skippedItems = job.skippedItems,
                            warningItems = job.warningItems,
                            errorMessage = job.errorMessage,
                        ),
                    )
                }
                importedProcessJobsCount = jobsToInsert.size

                val existingLogKeys = if (mode == ImportMode.MERGE) {
                    processActivityLogDao.getRecentOnce(5000).map {
                        "${it.jobId}|${it.timestampUtcMs}|${it.description}"
                    }.toSet()
                } else {
                    emptySet()
                }
                val logsToInsert = snapshot.processActivityLogs.filter { log ->
                    "${log.jobId}|${log.timestampUtcMs}|${log.description}" !in existingLogKeys
                }
                logsToInsert.forEach { log ->
                    processActivityLogDao.insert(
                        ProcessActivityLogEntity(
                            jobId = log.jobId,
                            timestampUtcMs = log.timestampUtcMs,
                            operationType = log.operationType,
                            category = log.category,
                            severity = log.severity,
                            sourceRef = log.sourceRef,
                            destinationRef = log.destinationRef,
                            fileName = log.fileName,
                            description = log.description,
                            result = log.result,
                            technicalDetails = log.technicalDetails,
                        ),
                    )
                }
                importedProcessLogsCount = logsToInsert.size
            }
        }

        nextIncognitoHistory?.let { _incognitoHistory.value = it }

        val currentDirs = LibraryDirectoryManager.initializeOrSync(
            config = currentSettings.libraryDirectoriesConfig,
            legacyMangaLibraryUri = currentSettings.mangaLibraryUri,
            legacyConverterOutputUri = currentSettings.converterOutputUri,
            legacyExcluderMangaUri = currentSettings.excluderMangaUri,
        )

        var resultingDirsConfig = currentDirs
        val applySettings = BackupCategory.SETTINGS in effectiveCategories && snapshot.settings != null
        val applyDirectories = BackupCategory.DIRECTORIES in effectiveCategories
        val settingsApplied = applySettings && mode == ImportMode.REPLACE

        // Apply DataStore changes with rollback to prior snapshot on failure.
        try {
            if (activeTabToSelect != null) {
                preferences.setActiveTabId(activeTabToSelect!!)
            }
            if (shouldUpdateIncognitoActiveTab) {
                preferences.setActiveIncognitoTabId(incognitoActiveTabToSelect ?: -1L)
            }

            if (applySettings || applyDirectories) {
                if (mode == ImportMode.REPLACE) {
                    if (applyDirectories) {
                        val restoredDirConfig = if (snapshot.directories.isNotEmpty()) {
                            LibraryDirectoryManager.initializeOrSync(
                                config = BrowserDataBackupCodec.restoreDirectories(snapshot.directories),
                                legacyMangaLibraryUri = snapshot.settings?.mangaLibraryUri.orEmpty(),
                                legacyConverterOutputUri = snapshot.settings?.converterOutputUri.orEmpty(),
                                legacyExcluderMangaUri = snapshot.settings?.excluderMangaUri.orEmpty(),
                            )
                        } else {
                            LibraryDirectoryConfig()
                        }
                        resultingDirsConfig = restoredDirConfig
                        importedDirectoriesCount = restoredDirConfig.entries.size
                        preferences.setLibraryDirectoriesConfig(restoredDirConfig)
                        val restoredSelectedDirId = snapshot.settings?.selectedLibraryDirectoryId
                            ?.takeIf { id -> id.isNotBlank() && restoredDirConfig.entries.any { it.id == id } }
                            ?: LibraryDirectoryManager.defaultEntryIdOnOpen(restoredDirConfig).orEmpty()
                        preferences.setSelectedLibraryDirectoryId(restoredSelectedDirId)
                        preferences.setMangaLibraryUri(snapshot.settings?.mangaLibraryUri.orEmpty())
                        preferences.setConverterOutputUri(snapshot.settings?.converterOutputUri.orEmpty())
                        preferences.setExcluderMangaUri(snapshot.settings?.excluderMangaUri.orEmpty())
                    }

                    if (applySettings) {
                        val baseNext = snapshot.settings!!.applyOnto(BrowserSettingsState())
                        val sanitizedDesign = BrowserBarDesignConfig.sanitize(
                            baseNext.barDesignConfig.copy(barHeights = baseNext.barHeights),
                        )
                        applyFullSettingsRecord(baseNext, sanitizedDesign, currentSettings)
                    }
                } else {
                    if (applyDirectories) {
                        val mergedDirs = if (snapshot.directories.isNotEmpty()) {
                            BrowserDataBackupCodec.mergeDirectories(currentDirs, snapshot.directories)
                        } else {
                            currentDirs
                        }
                        if (mergedDirs != currentDirs) {
                            preferences.setLibraryDirectoriesConfig(mergedDirs)
                            importedDirectoriesCount = (mergedDirs.entries.size - currentDirs.entries.size)
                                .coerceAtLeast(0)
                        }
                        resultingDirsConfig = mergedDirs
                        val nextManga = currentSettings.mangaLibraryUri.ifBlank {
                            snapshot.settings?.mangaLibraryUri.orEmpty()
                        }
                        val nextConv = currentSettings.converterOutputUri.ifBlank {
                            snapshot.settings?.converterOutputUri.orEmpty()
                        }
                        val nextExcl = currentSettings.excluderMangaUri.ifBlank {
                            snapshot.settings?.excluderMangaUri.orEmpty()
                        }
                        val nextSel = currentSettings.selectedLibraryDirectoryId.ifBlank {
                            snapshot.settings?.selectedLibraryDirectoryId.orEmpty()
                        }
                        if (nextManga != currentSettings.mangaLibraryUri) preferences.setMangaLibraryUri(nextManga)
                        if (nextConv != currentSettings.converterOutputUri) preferences.setConverterOutputUri(nextConv)
                        if (nextExcl != currentSettings.excluderMangaUri) preferences.setExcluderMangaUri(nextExcl)
                        if (nextSel != currentSettings.selectedLibraryDirectoryId) preferences.setSelectedLibraryDirectoryId(nextSel)
                    }
                    if (applySettings) {
                        val nextHome = currentSettings.homepageUrl.ifBlank {
                            snapshot.settings?.homepageUrl.orEmpty()
                        }
                        if (nextHome != currentSettings.homepageUrl) {
                            preferences.setHomepageUrl(nextHome)
                        }
                    }
                }
            }
        } catch (t: Throwable) {
            runCatching {
                preferences.setActiveTabId(previousActiveTabId)
                val prevDesign = BrowserBarDesignConfig.sanitize(
                    currentSettings.barDesignConfig.copy(barHeights = currentSettings.barHeights),
                )
                applyFullSettingsRecord(currentSettings, prevDesign, currentSettings)
                preferences.setLibraryDirectoriesConfig(currentDirs)
                preferences.setSelectedLibraryDirectoryId(currentSettings.selectedLibraryDirectoryId)
                preferences.setMangaLibraryUri(currentSettings.mangaLibraryUri)
                preferences.setConverterOutputUri(currentSettings.converterOutputUri)
                preferences.setExcluderMangaUri(currentSettings.excluderMangaUri)
            }
            throw t
        }

        val reconnectionNeededCount = resultingDirsConfig.entries.count { entry ->
            entry.treeUri.isNotBlank() && !permissionChecker(entry.treeUri)
        }

        // Never install extensions silently — collect any missing extensions for user review.
        val missingExtensions = if (BackupCategory.EXTENSIONS in effectiveCategories) {
            snapshot.extensions.filter { it.id !in installedExtensionIds }
        } else {
            emptyList()
        }

        return BackupApplyReport(
            importedBookmarks = importedBookmarksCount,
            importedBookmarkFolders = importedBookmarkFoldersCount,
            importedHistory = importedHistoryCount,
            importedTabs = importedTabsCount,
            importedTabGroups = importedGroupsCount,
            importedSeriesPresets = importedPresetsCount,
            importedTags = importedTagsCount,
            importedReadingProgress = importedProgressCount,
            importedSiteRules = importedSiteRulesCount,
            importedDirectories = importedDirectoriesCount,
            importedAdFilters = if (BackupCategory.AD_FILTER_LISTS in effectiveCategories) {
                snapshot.adFilterLists.size
            } else {
                0
            },
            importedDownloads = importedDownloadsCount,
            importedProcessJobs = importedProcessJobsCount,
            importedProcessLogs = importedProcessLogsCount,
            extensionsToReinstall = missingExtensions,
            directoriesNeedingReconnection = reconnectionNeededCount,
            settingsApplied = settingsApplied,
        )
    }

    private suspend fun applyFullSettingsRecord(
        baseNext: BrowserSettingsState,
        sanitizedDesign: BrowserBarDesignConfig,
        preserveLocalFrom: BrowserSettingsState,
    ) {
        preferences.setHomepageUrl(baseNext.homepageUrl)
        preferences.setSearchEngine(baseNext.searchEngine)
        preferences.setGlobalAdBlockEnabled(baseNext.globalAdBlockEnabled)
        preferences.setPopupBlockerEnabled(baseNext.popupBlockerEnabled)
        preferences.setDarkThemeEnabled(baseNext.darkThemeEnabled)
        preferences.setInitialSetupCompleted(baseNext.initialSetupCompleted)
        preferences.setDeleteAfterConvertedEnabled(baseNext.deleteAfterConvertedEnabled)
        preferences.setRefixDeleteSucceededSources(baseNext.refixDeleteSucceededSources)
        preferences.setMenuStyle(baseNext.menuStyle)
        preferences.setMenuVisibleCount(baseNext.menuVisibleCount)
        preferences.setMenuRightVisibleCount(baseNext.menuRightVisibleCount)
        preferences.setMenuAnimationEnabled(baseNext.menuAnimationEnabled)
        preferences.setMenuAnimationSpeed(baseNext.menuAnimationSpeed)
        preferences.setCustomLayoutConfig(
            BrowserCustomLayoutManager().sanitize(baseNext.customLayoutConfig),
        )
        preferences.setBarDesignConfig(sanitizedDesign)
        preferences.setLibraryGridView(baseNext.libraryGridView)
        preferences.setConfirmBeforeExitingGroup(baseNext.confirmBeforeExitingGroup)
        preferences.setTabsPanelSide(baseNext.tabsPanelSide)
        preferences.setKnownMenuActionIds(baseNext.knownMenuActionIds)
        preferences.setUnseenNewMenuActionIds(baseNext.unseenNewMenuActionIds)
        preferences.setProcessCenterEnabled(baseNext.processCenterEnabled)
        preferences.setProcessCenterShowCapsuleWhenIdle(baseNext.processCenterShowCapsuleWhenIdle)
        preferences.setProcessCenterGlassStyle(baseNext.processCenterGlassStyle)
        preferences.setProcessCenterCompactRows(baseNext.processCenterCompactRows)
        preferences.setProcessCenterAutoCollapseOnComplete(baseNext.processCenterAutoCollapseOnComplete)
        preferences.setProcessCenterShowCompletedInCapsule(baseNext.processCenterShowCompletedInCapsule)
        preferences.setProcessCenterAnimationsEnabled(baseNext.processCenterAnimationsEnabled)
        preferences.setProcessCenterLogRetentionDays(baseNext.processCenterLogRetentionDays)
        preferences.setSmartNavHapticsEnabled(baseNext.smartNavHapticsEnabled)
        preferences.setSmartNavShowHoldIndicator(baseNext.smartNavShowHoldIndicator)
        preferences.setActiveNavProfileId(baseNext.activeNavProfileId)
        preferences.setNavProfilesConfig(baseNext.navProfilesConfig)
        preferences.setProcessWidgetDisplayMode(baseNext.processWidgetDisplayMode)
        preferences.setEnhancerConfigJson(baseNext.enhancerConfigJson)
        preferences.setEnhancerModelsMetadataJson(baseNext.enhancerModelsMetadataJson)
        preferences.setSchedulerPolicyJson(baseNext.schedulerPolicyJson)
        preferences.setSchedulerNotificationsEnabled(baseNext.schedulerNotificationsEnabled)
        preferences.setSchedulerIncludeHistoryInBackup(baseNext.schedulerIncludeHistoryInBackup)
        preferences.setAdBlockProtectionMode(baseNext.adBlockProtectionMode)
        preferences.setFilterUpdateFrequency(baseNext.filterUpdateFrequency)
        preferences.setAdBlockCosmeticFiltering(baseNext.adBlockCosmeticFiltering)
        preferences.setAdBlockTrackingProtection(baseNext.adBlockTrackingProtection)
        preferences.setAdBlockRedirectBlocking(baseNext.adBlockRedirectBlocking)
        preferences.setAdBlockExternalAppBlocking(baseNext.adBlockExternalAppBlocking)
        preferences.setMediaAutoDetectEnabled(baseNext.mediaAutoDetectEnabled)
        preferences.setMediaBackgroundPlaybackEnabled(baseNext.mediaBackgroundPlaybackEnabled)
        preferences.setMediaMiniControlsEnabled(baseNext.mediaMiniControlsEnabled)
        preferences.setRefixScanLimitsEncoded(baseNext.refixScanLimitsEncoded)
        preferences.setDuplicateAutoSelectConfigEncoded(baseNext.duplicateAutoSelectConfigEncoded)
        preferences.setThemeMode(baseNext.themeMode)
        preferences.setThemeAccentPreset(baseNext.themeAccentPreset)
        preferences.setReducedMotionEnabled(baseNext.reducedMotionEnabled)
        preferences.setBackupProfilesJson(baseNext.backupProfilesJson)
        preferences.setActiveBackupProfileId(baseNext.activeBackupProfileId)
        // Preserve device-local SMB destination binding so restoring across devices never breaks schedules.
        val incomingSchedule = baseNext.backupScheduleConfig()
        preferences.setBackupScheduleConfig(
            incomingSchedule.copy(
                destinationType = preserveLocalFrom.backupScheduleConfig().destinationType,
                smbServerId = preserveLocalFrom.backupScheduleConfig().smbServerId,
            ),
        )
    }

    suspend fun getCustomBlockRulesOnce(): List<CustomBlockRuleEntity> =
        customBlockRuleDao.getAllOnce()

    suspend fun addCustomBlockRule(
        siteHost: String,
        pattern: String,
        isHostRule: Boolean,
    ): Long {
        val cleanSite = AdBlockEngine.normalizeSiteKey(siteHost)
        val cleanPattern = if (isHostRule) {
            AdBlockEngine.normalizeSiteKey(pattern)
        } else {
            pattern.trim()
        }
        if (cleanSite.isEmpty() || cleanPattern.isEmpty()) return -1L
        val existing = customBlockRuleDao.findExact(cleanSite, cleanPattern, isHostRule)
        if (existing != null) return existing.id
        return customBlockRuleDao.insert(
            CustomBlockRuleEntity(
                siteHost = cleanSite,
                pattern = cleanPattern,
                isHostRule = isHostRule,
            ),
        )
    }

    suspend fun removeCustomBlockRule(id: Long) = customBlockRuleDao.deleteById(id)

    suspend fun setSmartNavHapticsEnabled(enabled: Boolean) =
        preferences.setSmartNavHapticsEnabled(enabled)

    suspend fun setSmartNavShowHoldIndicator(enabled: Boolean) =
        preferences.setSmartNavShowHoldIndicator(enabled)

    suspend fun setActiveNavProfileId(profileId: com.example.browser.NavigationProfileId) =
        preferences.setActiveNavProfileId(profileId)

    suspend fun setNavProfilesConfig(config: com.example.browser.NavigationProfilesConfig) =
        preferences.setNavProfilesConfig(config)

    suspend fun setProcessWidgetDisplayMode(mode: com.example.browser.ProcessWidgetDisplayMode) =
        preferences.setProcessWidgetDisplayMode(mode)

    suspend fun setEnhancerConfigJson(json: String) =
        preferences.setEnhancerConfigJson(json)

    suspend fun setEnhancerModelsMetadataJson(json: String) =
        preferences.setEnhancerModelsMetadataJson(json)

    suspend fun setSchedulerPolicyJson(json: String) =
        preferences.setSchedulerPolicyJson(json)

    suspend fun setSchedulerNotificationsEnabled(enabled: Boolean) =
        preferences.setSchedulerNotificationsEnabled(enabled)

    suspend fun setSchedulerIncludeHistoryInBackup(include: Boolean) =
        preferences.setSchedulerIncludeHistoryInBackup(include)

    suspend fun setAdBlockProtectionMode(modeId: String) =
        preferences.setAdBlockProtectionMode(modeId)

    suspend fun setFilterUpdateFrequency(freqId: String) =
        preferences.setFilterUpdateFrequency(freqId)

    suspend fun setAdBlockCosmeticFiltering(enabled: Boolean) =
        preferences.setAdBlockCosmeticFiltering(enabled)

    suspend fun setAdBlockTrackingProtection(enabled: Boolean) =
        preferences.setAdBlockTrackingProtection(enabled)

    suspend fun setAdBlockRedirectBlocking(enabled: Boolean) =
        preferences.setAdBlockRedirectBlocking(enabled)

    suspend fun setAdBlockExternalAppBlocking(enabled: Boolean) =
        preferences.setAdBlockExternalAppBlocking(enabled)

    suspend fun setMediaAutoDetectEnabled(enabled: Boolean) =
        preferences.setMediaAutoDetectEnabled(enabled)

    suspend fun setMediaBackgroundPlaybackEnabled(enabled: Boolean) =
        preferences.setMediaBackgroundPlaybackEnabled(enabled)

    suspend fun setMediaMiniControlsEnabled(enabled: Boolean) =
        preferences.setMediaMiniControlsEnabled(enabled)

    suspend fun setRefixScanLimitsEncoded(encoded: String) =
        preferences.setRefixScanLimitsEncoded(encoded)

    suspend fun setDuplicateAutoSelectConfigEncoded(encoded: String) =
        preferences.setDuplicateAutoSelectConfigEncoded(encoded)

    suspend fun setBackupFolderUri(uri: String) =
        preferences.setBackupFolderUri(uri)

    suspend fun setBackupExtensionsToReinstallJson(json: String) =
        preferences.setBackupExtensionsToReinstallJson(json)

    suspend fun setBackupScheduleConfig(config: com.example.data.backup.BackupScheduleConfig) =
        preferences.setBackupScheduleConfig(config)

    suspend fun setSkipBackupRetentionWarning(skip: Boolean) =
        preferences.setSkipBackupRetentionWarning(skip)

    suspend fun setBackupLastRun(periodKey: String, runAtMs: Long) =
        preferences.setBackupLastRun(periodKey, runAtMs)

    suspend fun setBackupProfilesJson(json: String) =
        preferences.setBackupProfilesJson(json)

    suspend fun setActiveBackupProfileId(profileId: String) =
        preferences.setActiveBackupProfileId(profileId)

    suspend fun setScheduledBackupProfileId(profileId: String) =
        preferences.setScheduledBackupProfileId(profileId)

    suspend fun setScheduledBackupDestination(
        destinationType: com.example.data.backup.BackupDestinationType,
        smbServerId: String,
    ) = preferences.setScheduledBackupDestination(destinationType, smbServerId)

    suspend fun setSmbServersJson(json: String) =
        preferences.setSmbServersJson(json)
}
