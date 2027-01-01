package com.example.data.backup

import java.util.UUID

/**
 * Type-safe registry of REAL backup/restore categories mapped 1:1 to [BrowserBackupSnapshot].
 * Never includes passwords, tokens, cookies, API keys, or SMB credentials.
 */
enum class BackupCategory(
    val id: String,
    val label: String,
    val description: String,
    val dependencies: Set<BackupCategory> = emptySet(),
) {
    BOOKMARK_FOLDERS(
        id = "bookmark_folders",
        label = "โฟลเดอร์บุ๊กมาร์ก",
        description = "โครงสร้างโฟลเดอร์บุ๊กมาร์ก (ไม่รวมโฟลเดอร์ระบบ)",
    ),
    BOOKMARKS(
        id = "bookmarks",
        label = "บุ๊กมาร์ก",
        description = "บุ๊กมาร์กทั้งหมด (ต้องใช้โฟลเดอร์บุ๊กมาร์กร่วมด้วย)",
        dependencies = setOf(BOOKMARK_FOLDERS),
    ),
    HISTORY(
        id = "history",
        label = "ประวัติการเข้าชม",
        description = "ประวัติเว็บไซต์ที่เคยเปิด (ไม่รวม Incognito)",
    ),
    TAB_GROUPS(
        id = "tab_groups",
        label = "กลุ่มแท็บ",
        description = "โครงสร้างและชื่อกลุ่มแท็บปกติ",
    ),
    TABS(
        id = "tabs",
        label = "แท็บที่เปิดอยู่",
        description = "แท็บปกติทั้งหมด (ต้องใช้กลุ่มแท็บร่วมด้วย)",
        dependencies = setOf(TAB_GROUPS),
    ),
    INCOGNITO(
        id = "incognito",
        label = "ข้อมูล Incognito",
        description = "แท็บ กลุ่มแท็บ และประวัติ Incognito แยกจากข้อมูลปกติ และสำรอง/กู้คืนแยกจากข้อมูลปกติ",
    ),
    SITE_SETTINGS(
        id = "site_settings",
        label = "ตั้งค่ารายเว็บไซต์",
        description = "ค่าเปิด/ปิด AdBlock ต่อเว็บไซต์",
    ),
    CUSTOM_BLOCK_RULES(
        id = "custom_block_rules",
        label = "กฎบล็อกโฆษณาเอง",
        description = "Host/URL rule ที่ผู้ใช้เพิ่มเอง",
    ),
    AD_FILTER_LISTS(
        id = "ad_filter_lists",
        label = "รายการตัวกรองโฆษณา",
        description = "URL และสถานะเปิด/ปิดของรายการตัวกรอง",
    ),
    SERIES_PRESETS(
        id = "series_presets",
        label = "พรีเซ็ตเรื่องมังงะ",
        description = "แท็ก แนวเรื่อง ผู้แต่ง และภาษาของแต่ละเรื่อง",
    ),
    MANGA_TAGS(
        id = "manga_tags",
        label = "แท็กมังงะ",
        description = "รายการแท็กที่เคยใช้ในคลังมังงะ",
    ),
    READING_PROGRESS(
        id = "reading_progress",
        label = "ความคืบหน้าการอ่าน",
        description = "เลขหน้าล่าสุดของแต่ละตอน",
    ),
    DIRECTORIES(
        id = "directories",
        label = "โฟลเดอร์คลังมังงะ (Metadata)",
        description = "รายการตำแหน่งโฟลเดอร์ SAF (ไม่รวมไฟล์มังงะจริง)",
    ),
    SETTINGS(
        id = "settings",
        label = "การตั้งค่าแอป",
        description = "ธีม เลย์เอาต์ แถบเครื่องมือ และการตั้งค่าทั่วไป (ไม่รวมข้อมูลลับ)",
    ),
    EXTENSIONS(
        id = "extensions",
        label = "รายการส่วนเสริม (Metadata)",
        description = "รายชื่อส่วนเสริมเพื่อให้ผู้ใช้ติดตั้งคืนเองอย่างปลอดภัย",
    ),
    DOWNLOADS(
        id = "downloads",
        label = "ประวัติดาวน์โหลด (Metadata)",
        description = "รายชื่อไฟล์ที่ดาวน์โหลด (ไม่รวมตัวไฟล์จริง)",
    ),
    PROCESS_HISTORY(
        id = "process_history",
        label = "ประวัติการทำงาน",
        description = "เฉพาะงานที่เสร็จสิ้นแล้วและบันทึกกิจกรรมใน Process Center",
    ),
    ;

    companion object {
        val ALL_SET: Set<BackupCategory> = entries.toSet()

        val ESSENTIAL_SET: Set<BackupCategory> = setOf(
            BOOKMARK_FOLDERS,
            BOOKMARKS,
            TAB_GROUPS,
            TABS,
            SITE_SETTINGS,
            CUSTOM_BLOCK_RULES,
            SERIES_PRESETS,
            MANGA_TAGS,
            READING_PROGRESS,
            DIRECTORIES,
            SETTINGS,
        )

        fun fromId(raw: String?): BackupCategory? {
            val cleaned = raw?.trim()?.lowercase().orEmpty()
            return entries.firstOrNull { it.id == cleaned }
        }

        fun expandDependencies(selected: Set<BackupCategory>): Set<BackupCategory> {
            val result = LinkedHashSet<BackupCategory>(selected)
            var changed = true
            while (changed) {
                changed = false
                for (cat in result.toList()) {
                    for (dep in cat.dependencies) {
                        if (result.add(dep)) changed = true
                    }
                }
            }
            return result
        }

        /**
         * Removes [category] and any category that depends on it (e.g. removing Folders removes Bookmarks).
         */
        fun removeWithDependents(selected: Set<BackupCategory>, category: BackupCategory): Set<BackupCategory> {
            val result = LinkedHashSet<BackupCategory>(selected)
            val queue = ArrayDeque<BackupCategory>()
            queue.add(category)
            while (queue.isNotEmpty()) {
                val target = queue.removeFirst()
                if (result.remove(target)) {
                    entries.forEach { candidate ->
                        if (target in candidate.dependencies && candidate in result) {
                            queue.add(candidate)
                        }
                    }
                }
            }
            return result
        }

        /**
         * Returns the real record counts for each category inside [snapshot].
         */
        fun countsForSnapshot(snapshot: BrowserBackupSnapshot): Map<BackupCategory, Int> {
            val s = snapshot.countsSummary()
            return linkedMapOf(
                BOOKMARK_FOLDERS to s.bookmarkFoldersCount,
                BOOKMARKS to s.bookmarksCount,
                HISTORY to (s.historyCount - s.incognitoHistoryCount).coerceAtLeast(0),
                TAB_GROUPS to (s.tabGroupsCount - s.incognitoTabGroupsCount).coerceAtLeast(0),
                TABS to (s.tabsCount - s.incognitoTabsCount).coerceAtLeast(0),
                INCOGNITO to (s.incognitoHistoryCount + s.incognitoTabGroupsCount + s.incognitoTabsCount),
                SITE_SETTINGS to s.siteSettingsCount,
                CUSTOM_BLOCK_RULES to s.customBlockRulesCount,
                AD_FILTER_LISTS to s.adFilterListsCount,
                SERIES_PRESETS to s.seriesPresetsCount,
                MANGA_TAGS to s.mangaTagsCount,
                READING_PROGRESS to s.readingProgressCount,
                DIRECTORIES to s.directoriesCount,
                SETTINGS to s.settingsCount,
                EXTENSIONS to s.extensionsCount,
                DOWNLOADS to s.downloadsCount,
                PROCESS_HISTORY to (s.processJobsCount + s.processLogsCount),
            )
        }

        /**
         * Returns categories declared in manifest metadata, or inferred non-empty categories for legacy archives.
         */
        fun availableCategoriesIn(snapshot: BrowserBackupSnapshot): Set<BackupCategory> {
            val declared = snapshot.includedCategories
                .mapNotNull { fromId(it) }
                .toSet()
            if (declared.isNotEmpty()) return expandDependencies(declared)
            val counts = countsForSnapshot(snapshot)
            val nonEmpty = counts.filterValues { it > 0 }.keys.toMutableSet()
            if (snapshot.settings != null) nonEmpty.add(SETTINGS)
            return expandDependencies(nonEmpty)
        }

        /**
         * Filters [snapshot] so only [includedCategories] (plus dependencies) remain.
         */
        fun filterSnapshot(
            snapshot: BrowserBackupSnapshot,
            includedCategories: Set<BackupCategory>,
            profileId: String = snapshot.profileId,
            profileName: String = snapshot.profileName,
        ): BrowserBackupSnapshot {
            val eff = expandDependencies(includedCategories)
            return snapshot.copy(
                activeTabId = if (TABS in eff) snapshot.activeTabId else null,
                settings = if (SETTINGS in eff) snapshot.settings else null,
                bookmarkFolders = if (BOOKMARK_FOLDERS in eff) snapshot.bookmarkFolders else emptyList(),
                bookmarks = if (BOOKMARKS in eff) snapshot.bookmarks else emptyList(),
                history = if (HISTORY in eff) snapshot.history else emptyList(),
                incognitoHistory = if (INCOGNITO in eff) snapshot.incognitoHistory else emptyList(),
                tabGroups = if (TAB_GROUPS in eff) snapshot.tabGroups else emptyList(),
                tabs = if (TABS in eff) snapshot.tabs else emptyList(),
                incognitoActiveTabId = if (INCOGNITO in eff) snapshot.incognitoActiveTabId else null,
                incognitoTabGroups = if (INCOGNITO in eff) snapshot.incognitoTabGroups else emptyList(),
                incognitoTabs = if (INCOGNITO in eff) snapshot.incognitoTabs else emptyList(),
                siteSettings = if (SITE_SETTINGS in eff) snapshot.siteSettings else emptyList(),
                customBlockRules = if (CUSTOM_BLOCK_RULES in eff) snapshot.customBlockRules else emptyList(),
                seriesPresets = if (SERIES_PRESETS in eff) snapshot.seriesPresets else emptyList(),
                mangaTags = if (MANGA_TAGS in eff) snapshot.mangaTags else emptyList(),
                readingProgress = if (READING_PROGRESS in eff) snapshot.readingProgress else emptyList(),
                directories = if (DIRECTORIES in eff) snapshot.directories else emptyList(),
                adFilterLists = if (AD_FILTER_LISTS in eff) snapshot.adFilterLists else emptyList(),
                extensions = if (EXTENSIONS in eff) snapshot.extensions else emptyList(),
                downloads = if (DOWNLOADS in eff) snapshot.downloads else emptyList(),
                processJobs = if (PROCESS_HISTORY in eff) snapshot.processJobs else emptyList(),
                processActivityLogs = if (PROCESS_HISTORY in eff) snapshot.processActivityLogs else emptyList(),
                profileId = profileId,
                profileName = profileName,
                includedCategories = eff.map { it.id }.toSet(),
            )
        }
    }
}

object BackupRestorePermissionGate {
    fun canRestore(hasStoragePermission: Boolean, hasNotificationPermission: Boolean): Boolean =
        hasStoragePermission && hasNotificationPermission
}

data class BackupProfile(
    val id: String,
    val name: String,
    val description: String = "",
    val categories: Set<BackupCategory>,
    val isBuiltIn: Boolean = false,
    val createdAtMs: Long = 0L,
    val updatedAtMs: Long = 0L,
) {
    fun normalized(): BackupProfile = copy(
        id = id.trim().ifBlank { "profile_${UUID.randomUUID().toString().take(8)}" },
        name = name.trim().ifBlank { "Custom Profile" },
        description = description.trim(),
        categories = BackupCategory.expandDependencies(categories),
    )

    companion object {
        const val FULL_ID = "builtin_full"
        const val ESSENTIAL_ID = "builtin_essential"

        fun builtInFull(): BackupProfile = BackupProfile(
            id = FULL_ID,
            name = "Full Backup",
            description = "สำรองข้อมูลครบทุกหมวด (ไม่รวมรหัสผ่าน/Cookies)",
            categories = BackupCategory.ALL_SET,
            isBuiltIn = true,
        )

        fun builtInEssential(): BackupProfile = BackupProfile(
            id = ESSENTIAL_ID,
            name = "Essential Backup",
            description = "บุ๊กมาร์ก แท็บ ข้อมูลมังงะ กฎบล็อก และการตั้งค่า (ไม่รวมประวัติ/Log/ดาวน์โหลด)",
            categories = BackupCategory.ESSENTIAL_SET,
            isBuiltIn = true,
        )

        fun builtInProfiles(): List<BackupProfile> = listOf(builtInFull(), builtInEssential())
    }
}

sealed interface ProfileMutationResult {
    data class Ok(val config: BackupProfilesConfig, val affectedProfile: BackupProfile? = null) : ProfileMutationResult
    data class Rejected(val reason: String) : ProfileMutationResult
}

data class BackupProfilesConfig(
    val customProfiles: List<BackupProfile> = emptyList(),
) {
    fun allProfiles(): List<BackupProfile> =
        BackupProfile.builtInProfiles() + customProfiles.map { it.normalized() }

    fun resolve(profileId: String?): BackupProfile {
        val id = profileId?.trim().orEmpty()
        return allProfiles().firstOrNull { it.id == id } ?: BackupProfile.builtInFull()
    }

    fun createProfile(
        name: String,
        categories: Set<BackupCategory>,
        description: String = "",
        nowMs: Long = System.currentTimeMillis(),
    ): ProfileMutationResult {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) return ProfileMutationResult.Rejected("กรุณาระบุชื่อโปรไฟล์")
        if (categories.isEmpty()) return ProfileMutationResult.Rejected("กรุณาเลือกอย่างน้อย 1 หมวดข้อมูล")
        val profile = BackupProfile(
            id = "custom_${UUID.randomUUID().toString().replace("-", "").take(12)}",
            name = cleanName,
            description = description.trim(),
            categories = BackupCategory.expandDependencies(categories),
            isBuiltIn = false,
            createdAtMs = nowMs,
            updatedAtMs = nowMs,
        )
        return ProfileMutationResult.Ok(copy(customProfiles = customProfiles + profile), profile)
    }

    fun renameProfile(
        profileId: String,
        newName: String,
        nowMs: Long = System.currentTimeMillis(),
    ): ProfileMutationResult {
        val cleanName = newName.trim()
        if (cleanName.isEmpty()) return ProfileMutationResult.Rejected("กรุณาระบุชื่อโปรไฟล์")
        val idx = customProfiles.indexOfFirst { it.id == profileId }
        if (idx < 0) return ProfileMutationResult.Rejected("ไม่สามารถเปลี่ยนชื่อโปรไฟล์ระบบได้")
        val updated = customProfiles[idx].copy(name = cleanName, updatedAtMs = nowMs)
        val list = customProfiles.toMutableList().apply { set(idx, updated) }
        return ProfileMutationResult.Ok(copy(customProfiles = list), updated)
    }

    fun updateCategories(
        profileId: String,
        categories: Set<BackupCategory>,
        nowMs: Long = System.currentTimeMillis(),
    ): ProfileMutationResult {
        if (categories.isEmpty()) return ProfileMutationResult.Rejected("กรุณาเลือกอย่างน้อย 1 หมวดข้อมูล")
        val idx = customProfiles.indexOfFirst { it.id == profileId }
        if (idx < 0) return ProfileMutationResult.Rejected("ไม่สามารถแก้ไขโปรไฟล์ระบบได้")
        val updated = customProfiles[idx].copy(
            categories = BackupCategory.expandDependencies(categories),
            updatedAtMs = nowMs,
        )
        val list = customProfiles.toMutableList().apply { set(idx, updated) }
        return ProfileMutationResult.Ok(copy(customProfiles = list), updated)
    }

    fun duplicateProfile(
        profileId: String,
        nowMs: Long = System.currentTimeMillis(),
    ): ProfileMutationResult {
        val src = allProfiles().firstOrNull { it.id == profileId }
            ?: return ProfileMutationResult.Rejected("ไม่พบโปรไฟล์ต้นทาง")
        val copyName = "${src.name} (Copy)"
        val duplicated = BackupProfile(
            id = "custom_${UUID.randomUUID().toString().replace("-", "").take(12)}",
            name = copyName,
            description = src.description,
            categories = BackupCategory.expandDependencies(src.categories),
            isBuiltIn = false,
            createdAtMs = nowMs,
            updatedAtMs = nowMs,
        )
        return ProfileMutationResult.Ok(copy(customProfiles = customProfiles + duplicated), duplicated)
    }

    /**
     * Deletes a custom profile unless it is built-in or actively assigned to enabled Scheduled Backup.
     */
    fun deleteProfile(
        profileId: String,
        scheduleEnabled: Boolean,
        scheduledProfileId: String,
    ): ProfileMutationResult {
        val idx = customProfiles.indexOfFirst { it.id == profileId }
        if (idx < 0) return ProfileMutationResult.Rejected("ไม่สามารถลบโปรไฟล์ระบบได้")
        if (scheduleEnabled && scheduledProfileId == profileId) {
            return ProfileMutationResult.Rejected("โปรไฟล์นี้ถูกใช้งานโดยการสำรองอัตโนมัติอยู่ กรุณาเปลี่ยนโปรไฟล์ของ Scheduled Backup ก่อนลบ")
        }
        val removed = customProfiles[idx]
        val list = customProfiles.filterNot { it.id == profileId }
        return ProfileMutationResult.Ok(copy(customProfiles = list), removed)
    }

    fun encode(): String {
        if (customProfiles.isEmpty()) return ""
        val sb = StringBuilder(256)
        val writer = BrowserDataBackupCodec.JsonWriter(sb)
        writer.beginObject()
        writer.key("profiles")
        writer.beginArray()
        customProfiles.forEach { p ->
            val norm = p.normalized()
            writer.beginObject()
            writer.keyString("id", norm.id)
            writer.keyString("name", norm.name)
            writer.keyString("description", norm.description)
            writer.keyLong("createdAtMs", norm.createdAtMs)
            writer.keyLong("updatedAtMs", norm.updatedAtMs)
            writer.key("categories")
            writer.beginArray()
            norm.categories.forEach { cat ->
                writer.beginObject()
                writer.keyString("id", cat.id)
                writer.endObject()
            }
            writer.endArray()
            writer.endObject()
        }
        writer.endArray()
        writer.endObject()
        return sb.toString()
    }

    companion object {
        fun decode(raw: String?): BackupProfilesConfig {
            val cleaned = raw?.trim().orEmpty()
            if (cleaned.isEmpty()) return BackupProfilesConfig()
            return try {
                val root = BrowserDataBackupCodec.JsonParser(cleaned).parseRootObject()
                val profiles = root.arrayOfObjects("profiles").mapNotNull { obj ->
                    val id = obj.stringOrNull("id")?.trim().orEmpty()
                    val name = obj.stringOrNull("name")?.trim().orEmpty()
                    if (id.isEmpty() || name.isEmpty()) return@mapNotNull null
                    if (id == BackupProfile.FULL_ID || id == BackupProfile.ESSENTIAL_ID) return@mapNotNull null
                    val cats = obj.arrayOfObjects("categories")
                        .mapNotNull { BackupCategory.fromId(it.stringOrNull("id")) }
                        .toSet()
                    if (cats.isEmpty()) return@mapNotNull null
                    BackupProfile(
                        id = id,
                        name = name,
                        description = obj.stringOrNull("description").orEmpty(),
                        categories = BackupCategory.expandDependencies(cats),
                        isBuiltIn = false,
                        createdAtMs = obj.longOrDefault("createdAtMs", 0L),
                        updatedAtMs = obj.longOrDefault("updatedAtMs", 0L),
                    )
                }.distinctBy { it.id }
                BackupProfilesConfig(profiles)
            } catch (_: Throwable) {
                BackupProfilesConfig()
            }
        }
    }
}
