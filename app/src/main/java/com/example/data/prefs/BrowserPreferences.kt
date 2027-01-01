package com.example.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.browser.BarHeightRegistry
import com.example.browser.BrowserBarBlock
import com.example.browser.BrowserBarDesignConfig
import com.example.browser.BrowserCustomLayoutConfig
import com.example.browser.MenuAnimationSpeed
import com.example.browser.MenuStyle
import com.example.browser.NavigationProfileId
import com.example.browser.NavigationProfilesConfig
import com.example.browser.ProcessWidgetDisplayMode
import com.example.browser.SearchEngine
import com.example.manga.LibraryDirectoryConfig
import com.example.ui.theme.ThemeAccentPreset
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.browserDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "trueseekr_preferences",
)

data class BrowserSettingsState(
    val homepageUrl: String = "",
    val searchEngine: SearchEngine = SearchEngine.GOOGLE,
    val globalAdBlockEnabled: Boolean = true,
    val popupBlockerEnabled: Boolean = true,
    val darkThemeEnabled: Boolean = true,
    /** New theme-mode preference; defaults to DARK (Night Amber). */
    val themeMode: ThemeMode = ThemeMode.DARK,
    /** Accent preset; defaults to Night Amber. */
    val themeAccentPreset: ThemeAccentPreset = ThemeAccentPreset.NIGHT_AMBER,
    /** Reduce motion across all animations. */
    val reducedMotionEnabled: Boolean = false,
    val mangaLibraryUri: String = "",
    val converterOutputUri: String = "",
    val excluderMangaUri: String = "",
    val workspaceFolderUri: String = "",
    val initialSetupCompleted: Boolean = false,
    val deleteAfterConvertedEnabled: Boolean = false,
    val refixDeleteSucceededSources: Boolean = false,
    val libraryDirectoriesConfig: LibraryDirectoryConfig = LibraryDirectoryConfig(),
    val selectedLibraryDirectoryId: String = "",
    val menuStyle: MenuStyle = MenuStyle.SLIDE,
    val menuVisibleCount: Int = com.example.browser.MenuVisibleCount.DEFAULT_FIXED,
    val menuRightVisibleCount: Int = com.example.browser.MenuVisibleCount.DEFAULT_RIGHT_DOCK_VISIBLE_COUNT,
    val menuAnimationEnabled: Boolean = true,
    val menuAnimationSpeed: MenuAnimationSpeed = MenuAnimationSpeed.NORMAL,
    val customLayoutConfig: BrowserCustomLayoutConfig = BrowserCustomLayoutConfig.decode(null),
    val barDesignConfig: BrowserBarDesignConfig = BrowserBarDesignConfig.defaultConfig(),
    val barHeights: Map<BrowserBarBlock, Int> = BarHeightRegistry.defaultHeightsMap(),
    val libraryGridView: Boolean = false,
    val confirmBeforeExitingGroup: Boolean = true,
    /** Side tab panel placement: "right" (default) or "left". */
    val tabsPanelSide: String = "right",
    /** Registered menu action ids already known to this user (empty = not seeded yet). */
    val knownMenuActionIds: Set<String> = emptySet(),
    /** Newly discovered menu action ids waiting to be tapped once to clear their "ใหม่" badge. */
    val unseenNewMenuActionIds: Set<String> = emptySet(),
    val processCenterEnabled: Boolean = true,
    val processCenterShowCapsuleWhenIdle: Boolean = false,
    val processCenterGlassStyle: Boolean = true,
    val processCenterCompactRows: Boolean = false,
    val processCenterAutoCollapseOnComplete: Boolean = true,
    val processCenterShowCompletedInCapsule: Boolean = true,
    val processCenterAnimationsEnabled: Boolean = true,
    val notificationAnimationStyle: String = "D",
    val processCenterLogRetentionDays: Int = 90,
    val smartNavHapticsEnabled: Boolean = true,
    val smartNavShowHoldIndicator: Boolean = true,
    val activeNavProfileId: NavigationProfileId = NavigationProfileId.DEFAULT,
    val navProfilesConfig: NavigationProfilesConfig = NavigationProfilesConfig.defaultConfig(),
    val processWidgetDisplayMode: ProcessWidgetDisplayMode = ProcessWidgetDisplayMode.STANDARD,
    val enhancerConfigJson: String = "",
    val enhancerModelsMetadataJson: String = "",
    val schedulerPolicyJson: String = "",
    val schedulerNotificationsEnabled: Boolean = true,
    val schedulerIncludeHistoryInBackup: Boolean = false,
    val adBlockProtectionMode: String = "aggressive",
    val filterUpdateFrequency: String = "weekly",
    val adBlockCosmeticFiltering: Boolean = true,
    val adBlockTrackingProtection: Boolean = true,
    val adBlockRedirectBlocking: Boolean = true,
    val adBlockExternalAppBlocking: Boolean = true,
    val mediaAutoDetectEnabled: Boolean = true,
    val mediaBackgroundPlaybackEnabled: Boolean = true,
    val mediaMiniControlsEnabled: Boolean = true,
    val refixScanLimitsEncoded: String = "",
    val duplicateAutoSelectConfigEncoded: String = "",
    val backupFolderUri: String = "",
    val backupExtensionsToReinstallJson: String = "",
    val backupScheduleEnabled: Boolean = false,
    val backupScheduleFrequency: String = com.example.data.backup.BackupScheduleFrequency.DAILY.id,
    val backupScheduleWeekday: Int = 1,
    val backupScheduleMonthDay: Int = 1,
    val backupScheduleHour: Int = 3,
    val backupScheduleMinute: Int = 0,
    val backupMaxCap: Int = com.example.data.backup.BackupScheduleConfig.DEFAULT_MAX_CAP,
    val skipBackupRetentionWarning: Boolean = false,
    val backupLastRunPeriodKey: String = "",
    val backupLastRunAtMs: Long = 0L,
    val backupProfilesJson: String = "",
    val activeBackupProfileId: String = com.example.data.backup.BackupProfile.FULL_ID,
    val scheduledBackupProfileId: String = com.example.data.backup.BackupProfile.FULL_ID,
    val scheduledBackupDestinationType: String = com.example.data.backup.BackupDestinationType.LOCAL.id,
    val scheduledBackupSmbId: String = "",
    val smbServersJson: String = "",
    val browserHomeCopiedItemsJson: String = "",
    val browserHomeTileOrderJson: String = "",
    val browserHomeLocked: Boolean = false,
    val deleteZoneSide: String = "both",
    val deleteZoneWidthDp: Int = 68,
    val initialPreparingCompleted: Boolean = false,
) {
    fun backupScheduleConfig(): com.example.data.backup.BackupScheduleConfig =
        com.example.data.backup.BackupScheduleConfig(
            enabled = backupScheduleEnabled,
            frequency = com.example.data.backup.BackupScheduleFrequency.fromId(backupScheduleFrequency),
            weekday = backupScheduleWeekday,
            monthDay = backupScheduleMonthDay,
            hour = backupScheduleHour,
            minute = backupScheduleMinute,
            maxCap = backupMaxCap,
            profileId = scheduledBackupProfileId.ifBlank { com.example.data.backup.BackupProfile.FULL_ID },
            destinationType = com.example.data.backup.BackupDestinationType.fromId(scheduledBackupDestinationType),
            smbServerId = scheduledBackupSmbId,
        ).normalized()

    fun backupProfilesConfig(): com.example.data.backup.BackupProfilesConfig =
        com.example.data.backup.BackupProfilesConfig.decode(backupProfilesJson)

    fun smbStorageConfig(): com.example.data.backup.SmbStorageConfig =
        com.example.data.backup.SmbStorageConfig.decode(smbServersJson)
    fun barHeightFor(block: BrowserBarBlock): Int =
        BarHeightRegistry.clamp(
            block,
            barHeights[block] ?: barDesignConfig.heightFor(block),
        )
}

class BrowserPreferences(private val context: Context) {

    object Keys {
        val ACTIVE_TAB_ID = longPreferencesKey("active_tab_id")
        val ACTIVE_INCOGNITO_TAB_ID = longPreferencesKey("active_incognito_tab_id")
        val MEDIA_TAB_ID = longPreferencesKey("media_tab_id")
        val HOMEPAGE_URL = stringPreferencesKey("homepage_url")
        val SEARCH_ENGINE = stringPreferencesKey("search_engine")
        val GLOBAL_ADBLOCK = booleanPreferencesKey("global_adblock_enabled")
        val POPUP_BLOCKER = booleanPreferencesKey("popup_blocker_enabled")
        val DARK_THEME = booleanPreferencesKey("dark_theme_enabled")
        /** New: ThemeMode id string — takes precedence over DARK_THEME when present. */
        val THEME_MODE = stringPreferencesKey("theme_mode")
        /** New: accent preset id string. */
        val THEME_ACCENT_PRESET = stringPreferencesKey("theme_accent_preset")
        /** New: reduced motion toggle. */
        val REDUCED_MOTION_ENABLED = booleanPreferencesKey("reduced_motion_enabled")
        val MANGA_LIBRARY_URI = stringPreferencesKey("manga_library_uri")
        val CONVERTER_OUTPUT_URI = stringPreferencesKey("converter_output_uri")
        val EXCLUDER_MANGA_URI = stringPreferencesKey("excluder_manga_uri")
        val WORKSPACE_FOLDER_URI = stringPreferencesKey("workspace_folder_uri")
        val INITIAL_SETUP_COMPLETED = booleanPreferencesKey("initial_setup_completed")
        val DELETE_AFTER_CONVERTED_ENABLED = booleanPreferencesKey("delete_after_converted_enabled")
        val REFIX_DELETE_SUCCEEDED_SOURCES = booleanPreferencesKey("refix_delete_succeeded_sources")
        val LIBRARY_DIRECTORIES_CONFIG = stringPreferencesKey("library_directories_config")
        val SELECTED_LIBRARY_DIRECTORY_ID = stringPreferencesKey("selected_library_directory_id")
        val MENU_STYLE = stringPreferencesKey("menu_style")
        val MENU_VISIBLE_COUNT = androidx.datastore.preferences.core.intPreferencesKey("menu_visible_count")
        val MENU_RIGHT_VISIBLE_COUNT = androidx.datastore.preferences.core.intPreferencesKey("menu_right_visible_count")
        val MENU_ANIMATION_ENABLED = booleanPreferencesKey("menu_animation_enabled")
        val MENU_ANIMATION_SPEED = stringPreferencesKey("menu_animation_speed")
        val CUSTOM_LAYOUT_CONFIG = stringPreferencesKey("custom_layout_config")
        val BAR_DESIGN_CONFIG = stringPreferencesKey("bar_design_config")
        val BAR_HEIGHT_KEYS: Map<BrowserBarBlock, Preferences.Key<Int>> =
            BarHeightRegistry.specs.associate { spec ->
                spec.block to intPreferencesKey(spec.prefKeyName)
            }
        val BUTTON_BAR_HEIGHT_72_MIGRATED = booleanPreferencesKey("button_bar_height_72_migrated")
        val BUTTON_BAR_HEIGHT_56_MIGRATED_V1 = booleanPreferencesKey("button_bar_height_56_migrated_v1")
        val APP_ICON_GESTURES_MIGRATED_V1 = booleanPreferencesKey("app_icon_gestures_migrated_v1")
        val APP_ICON_GESTURES_RADIAL_MIGRATED_V2 = booleanPreferencesKey("app_icon_gestures_radial_migrated_v2")
        val MENU_STYLE_HEXAGON_MIGRATED_V1 = booleanPreferencesKey("menu_style_hexagon_migrated_v1")
        val MENU_ORDER_RADIAL_MIGRATED_V1 = booleanPreferencesKey("menu_order_radial_migrated_v1")
        val NIGHT_AMBER_THEME_MIGRATED_V1 = booleanPreferencesKey("night_amber_theme_migrated_v1")
        val AMOLED_AURORA_THEME_MIGRATED_V2 = booleanPreferencesKey("amoled_aurora_theme_migrated_v2")
        val MENU_VISIBLE_COUNT_DEFAULT_MIGRATED_V1 = booleanPreferencesKey("menu_visible_count_default_migrated_v1")
        val LIBRARY_GRID_VIEW = booleanPreferencesKey("library_grid_view")
        val CONFIRM_BEFORE_EXITING_GROUP = booleanPreferencesKey("confirm_before_exiting_group")
        val TABS_PANEL_SIDE = stringPreferencesKey("tabs_panel_side")
        val KNOWN_MENU_ACTION_IDS = stringPreferencesKey("known_menu_action_ids")
        val UNSEEN_NEW_MENU_ACTION_IDS = stringPreferencesKey("unseen_new_menu_action_ids")
        val PROCESS_CENTER_ENABLED = booleanPreferencesKey("process_center_enabled")
        val PROCESS_CENTER_SHOW_CAPSULE_WHEN_IDLE = booleanPreferencesKey("process_center_show_capsule_when_idle")
        val PROCESS_CENTER_GLASS_STYLE = booleanPreferencesKey("process_center_glass_style")
        val PROCESS_CENTER_COMPACT_ROWS = booleanPreferencesKey("process_center_compact_rows")
        val PROCESS_CENTER_AUTO_COLLAPSE_ON_COMPLETE = booleanPreferencesKey("process_center_auto_collapse_on_complete")
        val PROCESS_CENTER_SHOW_COMPLETED_IN_CAPSULE = booleanPreferencesKey("process_center_show_completed_in_capsule")
        val PROCESS_CENTER_ANIMATIONS_ENABLED = booleanPreferencesKey("process_center_animations_enabled")
        val PROCESS_CENTER_LOG_RETENTION_DAYS = intPreferencesKey("process_center_log_retention_days")
        val NOTIFICATION_ANIMATION_STYLE = stringPreferencesKey("notification_animation_style")
        val SMART_NAV_HAPTICS_ENABLED = booleanPreferencesKey("smart_nav_haptics_enabled")
        val SMART_NAV_SHOW_HOLD_INDICATOR = booleanPreferencesKey("smart_nav_show_hold_indicator")
        val ACTIVE_NAV_PROFILE_ID = stringPreferencesKey("active_nav_profile_id")
        val NAV_PROFILES_CONFIG = stringPreferencesKey("nav_profiles_config")
        val PROCESS_WIDGET_DISPLAY_MODE = stringPreferencesKey("process_widget_display_mode")
        val ENHANCER_CONFIG_JSON = stringPreferencesKey("enhancer_config_json")
        val ENHANCER_MODELS_METADATA_JSON = stringPreferencesKey("enhancer_models_metadata_json")
        val SCHEDULER_POLICY_JSON = stringPreferencesKey("scheduler_policy_json")
        val SCHEDULER_NOTIFICATIONS_ENABLED = booleanPreferencesKey("scheduler_notifications_enabled")
        val SCHEDULER_INCLUDE_HISTORY_IN_BACKUP = booleanPreferencesKey("scheduler_include_history_in_backup")
        val ADBLOCK_PROTECTION_MODE = stringPreferencesKey("adblock_protection_mode")
        val ADBLOCK_FILTER_UPDATE_FREQUENCY = stringPreferencesKey("adblock_filter_update_frequency")
        val ADBLOCK_COSMETIC_FILTERING = booleanPreferencesKey("adblock_cosmetic_filtering")
        val ADBLOCK_TRACKING_PROTECTION = booleanPreferencesKey("adblock_tracking_protection")
        val ADBLOCK_REDIRECT_BLOCKING = booleanPreferencesKey("adblock_redirect_blocking")
        val ADBLOCK_EXTERNAL_APP_BLOCKING = booleanPreferencesKey("adblock_external_app_blocking")
        val MEDIA_AUTO_DETECT = booleanPreferencesKey("media_auto_detect")
        val MEDIA_BACKGROUND_PLAY = booleanPreferencesKey("media_background_play")
        val MEDIA_MINI_CONTROLS = booleanPreferencesKey("media_mini_controls")
        val REFIX_SCAN_LIMITS = stringPreferencesKey("refix_scan_limits")
        val DUPLICATE_AUTO_SELECT_CONFIG = stringPreferencesKey("duplicate_auto_select_config")
        val BACKUP_FOLDER_URI = stringPreferencesKey("backup_folder_uri")
        val BACKUP_EXTENSIONS_TO_REINSTALL_JSON = stringPreferencesKey("backup_extensions_to_reinstall_json")
        val BACKUP_SCHEDULE_ENABLED = booleanPreferencesKey("backup_schedule_enabled")
        val BACKUP_SCHEDULE_FREQUENCY = stringPreferencesKey("backup_schedule_frequency")
        val BACKUP_SCHEDULE_WEEKDAY = intPreferencesKey("backup_schedule_weekday")
        val BACKUP_SCHEDULE_MONTH_DAY = intPreferencesKey("backup_schedule_month_day")
        val BACKUP_SCHEDULE_HOUR = intPreferencesKey("backup_schedule_hour")
        val BACKUP_SCHEDULE_MINUTE = intPreferencesKey("backup_schedule_minute")
        val BACKUP_MAX_CAP = intPreferencesKey("backup_max_cap")
        val SKIP_BACKUP_RETENTION_WARNING = booleanPreferencesKey("skip_backup_retention_warning")
        val BACKUP_LAST_RUN_PERIOD_KEY = stringPreferencesKey("backup_last_run_period_key")
        val BACKUP_LAST_RUN_AT_MS = longPreferencesKey("backup_last_run_at_ms")
        val BACKUP_PROFILES_JSON = stringPreferencesKey("backup_profiles_json")
        val ACTIVE_BACKUP_PROFILE_ID = stringPreferencesKey("active_backup_profile_id")
        val SCHEDULED_BACKUP_PROFILE_ID = stringPreferencesKey("scheduled_backup_profile_id")
        val SCHEDULED_BACKUP_DESTINATION_TYPE = stringPreferencesKey("scheduled_backup_destination_type")
        val SCHEDULED_BACKUP_SMB_ID = stringPreferencesKey("scheduled_backup_smb_id")
        val SMB_SERVERS_JSON = stringPreferencesKey("smb_servers_json")
        val BROWSER_HOME_COPIED_ITEMS_JSON = stringPreferencesKey("browser_home_copied_items_json")
        val BROWSER_HOME_TILE_ORDER_JSON = stringPreferencesKey("browser_home_tile_order_json")
        val BROWSER_HOME_LOCKED = booleanPreferencesKey("browser_home_locked")
        val DELETE_ZONE_SIDE = stringPreferencesKey("delete_zone_side")
        val DELETE_ZONE_WIDTH_DP = intPreferencesKey("delete_zone_width_dp")
        val INITIAL_PREPARING_COMPLETED = booleanPreferencesKey("initial_preparing_completed")

        val ALL_DECLARED_KEY_NAMES: Set<String> = setOf(
            ACTIVE_TAB_ID.name,
            ACTIVE_INCOGNITO_TAB_ID.name,
            MEDIA_TAB_ID.name,
            HOMEPAGE_URL.name,
            SEARCH_ENGINE.name,
            GLOBAL_ADBLOCK.name,
            POPUP_BLOCKER.name,
            DARK_THEME.name,
            THEME_MODE.name,
            THEME_ACCENT_PRESET.name,
            REDUCED_MOTION_ENABLED.name,
            MANGA_LIBRARY_URI.name,
            CONVERTER_OUTPUT_URI.name,
            EXCLUDER_MANGA_URI.name,
            WORKSPACE_FOLDER_URI.name,
            INITIAL_SETUP_COMPLETED.name,
            DELETE_AFTER_CONVERTED_ENABLED.name,
            REFIX_DELETE_SUCCEEDED_SOURCES.name,
            LIBRARY_DIRECTORIES_CONFIG.name,
            SELECTED_LIBRARY_DIRECTORY_ID.name,
            MENU_STYLE.name,
            MENU_STYLE_HEXAGON_MIGRATED_V1.name,
            MENU_ORDER_RADIAL_MIGRATED_V1.name,
            APP_ICON_GESTURES_RADIAL_MIGRATED_V2.name,
            MENU_VISIBLE_COUNT.name,
            MENU_RIGHT_VISIBLE_COUNT.name,
            MENU_ANIMATION_ENABLED.name,
            MENU_ANIMATION_SPEED.name,
            CUSTOM_LAYOUT_CONFIG.name,
            BAR_DESIGN_CONFIG.name,
            BUTTON_BAR_HEIGHT_72_MIGRATED.name,
            LIBRARY_GRID_VIEW.name,
            CONFIRM_BEFORE_EXITING_GROUP.name,
            TABS_PANEL_SIDE.name,
            KNOWN_MENU_ACTION_IDS.name,
            UNSEEN_NEW_MENU_ACTION_IDS.name,
            PROCESS_CENTER_ENABLED.name,
            PROCESS_CENTER_SHOW_CAPSULE_WHEN_IDLE.name,
            PROCESS_CENTER_GLASS_STYLE.name,
            PROCESS_CENTER_COMPACT_ROWS.name,
            PROCESS_CENTER_AUTO_COLLAPSE_ON_COMPLETE.name,
            PROCESS_CENTER_SHOW_COMPLETED_IN_CAPSULE.name,
            PROCESS_CENTER_ANIMATIONS_ENABLED.name,
            PROCESS_CENTER_LOG_RETENTION_DAYS.name,
            NOTIFICATION_ANIMATION_STYLE.name,
            SMART_NAV_HAPTICS_ENABLED.name,
            SMART_NAV_SHOW_HOLD_INDICATOR.name,
            ACTIVE_NAV_PROFILE_ID.name,
            NAV_PROFILES_CONFIG.name,
            PROCESS_WIDGET_DISPLAY_MODE.name,
            ENHANCER_CONFIG_JSON.name,
            ENHANCER_MODELS_METADATA_JSON.name,
            SCHEDULER_POLICY_JSON.name,
            SCHEDULER_NOTIFICATIONS_ENABLED.name,
            SCHEDULER_INCLUDE_HISTORY_IN_BACKUP.name,
            ADBLOCK_PROTECTION_MODE.name,
            ADBLOCK_FILTER_UPDATE_FREQUENCY.name,
            ADBLOCK_COSMETIC_FILTERING.name,
            ADBLOCK_TRACKING_PROTECTION.name,
            ADBLOCK_REDIRECT_BLOCKING.name,
            ADBLOCK_EXTERNAL_APP_BLOCKING.name,
            MEDIA_AUTO_DETECT.name,
            MEDIA_BACKGROUND_PLAY.name,
            MEDIA_MINI_CONTROLS.name,
            REFIX_SCAN_LIMITS.name,
            DUPLICATE_AUTO_SELECT_CONFIG.name,
            BACKUP_FOLDER_URI.name,
            BACKUP_EXTENSIONS_TO_REINSTALL_JSON.name,
            BACKUP_SCHEDULE_ENABLED.name,
            BACKUP_SCHEDULE_FREQUENCY.name,
            BACKUP_SCHEDULE_WEEKDAY.name,
            BACKUP_SCHEDULE_MONTH_DAY.name,
            BACKUP_SCHEDULE_HOUR.name,
            BACKUP_SCHEDULE_MINUTE.name,
            BACKUP_MAX_CAP.name,
            SKIP_BACKUP_RETENTION_WARNING.name,
            BACKUP_LAST_RUN_PERIOD_KEY.name,
            BACKUP_LAST_RUN_AT_MS.name,
            BACKUP_PROFILES_JSON.name,
            ACTIVE_BACKUP_PROFILE_ID.name,
            SCHEDULED_BACKUP_PROFILE_ID.name,
            SCHEDULED_BACKUP_DESTINATION_TYPE.name,
            SCHEDULED_BACKUP_SMB_ID.name,
            SMB_SERVERS_JSON.name,
            BROWSER_HOME_COPIED_ITEMS_JSON.name,
            BROWSER_HOME_TILE_ORDER_JSON.name,
            BROWSER_HOME_LOCKED.name,
            DELETE_ZONE_SIDE.name,
            DELETE_ZONE_WIDTH_DP.name,
            INITIAL_PREPARING_COMPLETED.name,
        ) + BAR_HEIGHT_KEYS.values.map { it.name }
    }

    val activeTabId: Flow<Long> = context.browserDataStore.data.map { prefs ->
        prefs[Keys.ACTIVE_TAB_ID] ?: -1L
    }

    val activeIncognitoTabId: Flow<Long> = context.browserDataStore.data.map { prefs ->
        prefs[Keys.ACTIVE_INCOGNITO_TAB_ID] ?: -1L
    }

    val mediaTabId: Flow<Long> = context.browserDataStore.data.map { prefs ->
        prefs[Keys.MEDIA_TAB_ID] ?: -1L
    }

    val settings: Flow<BrowserSettingsState> = context.browserDataStore.data.map { prefs ->
        val rawDesign = BrowserBarDesignConfig.decode(prefs[Keys.BAR_DESIGN_CONFIG])
        val mergedHeights = BrowserBarBlock.entries.associateWith { block ->
            val key = Keys.BAR_HEIGHT_KEYS[block]
            val stored = key?.let { prefs[it] }
            BarHeightRegistry.clamp(block, stored ?: rawDesign.heightFor(block))
        }
        val synchronizedDesign = BrowserBarDesignConfig.sanitize(
            rawDesign.copy(barHeights = mergedHeights),
        )
        BrowserSettingsState(
            homepageUrl = prefs[Keys.HOMEPAGE_URL].orEmpty(),
            searchEngine = SearchEngine.fromId(prefs[Keys.SEARCH_ENGINE]),
            globalAdBlockEnabled = prefs[Keys.GLOBAL_ADBLOCK] ?: true,
            popupBlockerEnabled = prefs[Keys.POPUP_BLOCKER] ?: true,
            darkThemeEnabled = prefs[Keys.DARK_THEME] ?: true,
            themeMode = run {
                val storedMode = prefs[Keys.THEME_MODE]
                val legacyDark = prefs[Keys.DARK_THEME]
                when {
                    storedMode != null -> ThemeMode.fromId(storedMode)
                    legacyDark != null -> ThemeMode.fromLegacyBool(legacyDark)
                    else -> ThemeMode.DEFAULT
                }
            },
            themeAccentPreset = ThemeAccentPreset.fromId(prefs[Keys.THEME_ACCENT_PRESET]),
            reducedMotionEnabled = prefs[Keys.REDUCED_MOTION_ENABLED] ?: false,
            mangaLibraryUri = prefs[Keys.MANGA_LIBRARY_URI].orEmpty(),
            converterOutputUri = prefs[Keys.CONVERTER_OUTPUT_URI].orEmpty(),
            excluderMangaUri = prefs[Keys.EXCLUDER_MANGA_URI].orEmpty(),
            workspaceFolderUri = prefs[Keys.WORKSPACE_FOLDER_URI].orEmpty(),
            initialSetupCompleted = prefs[Keys.INITIAL_SETUP_COMPLETED] ?: false,
            deleteAfterConvertedEnabled = prefs[Keys.DELETE_AFTER_CONVERTED_ENABLED] ?: false,
            refixDeleteSucceededSources = prefs[Keys.REFIX_DELETE_SUCCEEDED_SOURCES] ?: false,
            libraryDirectoriesConfig = LibraryDirectoryConfig.decode(prefs[Keys.LIBRARY_DIRECTORIES_CONFIG]),
            selectedLibraryDirectoryId = prefs[Keys.SELECTED_LIBRARY_DIRECTORY_ID].orEmpty(),
            menuStyle = MenuStyle.fromId(prefs[Keys.MENU_STYLE]),
            menuVisibleCount = com.example.browser.MenuVisibleCount.sanitize(prefs[Keys.MENU_VISIBLE_COUNT] ?: com.example.browser.MenuVisibleCount.DEFAULT_FIXED),
            menuRightVisibleCount = com.example.browser.MenuVisibleCount.sanitizeRightDock(prefs[Keys.MENU_RIGHT_VISIBLE_COUNT] ?: com.example.browser.MenuVisibleCount.DEFAULT_RIGHT_DOCK_VISIBLE_COUNT),
            menuAnimationEnabled = prefs[Keys.MENU_ANIMATION_ENABLED] ?: true,
            menuAnimationSpeed = MenuAnimationSpeed.fromId(prefs[Keys.MENU_ANIMATION_SPEED]),
            customLayoutConfig = BrowserCustomLayoutConfig.decode(prefs[Keys.CUSTOM_LAYOUT_CONFIG]),
            barDesignConfig = synchronizedDesign,
            barHeights = synchronizedDesign.barHeights,
            libraryGridView = prefs[Keys.LIBRARY_GRID_VIEW] ?: false,
            confirmBeforeExitingGroup = prefs[Keys.CONFIRM_BEFORE_EXITING_GROUP] ?: true,
            tabsPanelSide = if (prefs[Keys.TABS_PANEL_SIDE] == "left") "left" else "right",
            knownMenuActionIds = com.example.browser.MenuActionDiscovery.decodeIdSet(prefs[Keys.KNOWN_MENU_ACTION_IDS]),
            unseenNewMenuActionIds = com.example.browser.MenuActionDiscovery.decodeIdSet(prefs[Keys.UNSEEN_NEW_MENU_ACTION_IDS]),
            processCenterEnabled = prefs[Keys.PROCESS_CENTER_ENABLED] ?: true,
            processCenterShowCapsuleWhenIdle = prefs[Keys.PROCESS_CENTER_SHOW_CAPSULE_WHEN_IDLE] ?: false,
            processCenterGlassStyle = prefs[Keys.PROCESS_CENTER_GLASS_STYLE] ?: true,
            processCenterCompactRows = prefs[Keys.PROCESS_CENTER_COMPACT_ROWS] ?: false,
            processCenterAutoCollapseOnComplete = prefs[Keys.PROCESS_CENTER_AUTO_COLLAPSE_ON_COMPLETE] ?: true,
            processCenterShowCompletedInCapsule = prefs[Keys.PROCESS_CENTER_SHOW_COMPLETED_IN_CAPSULE] ?: true,
            processCenterAnimationsEnabled = prefs[Keys.PROCESS_CENTER_ANIMATIONS_ENABLED] ?: true,
            notificationAnimationStyle = prefs[Keys.NOTIFICATION_ANIMATION_STYLE]
                ?.trim()
                ?.uppercase()
                ?.takeIf { it in setOf("A", "B", "C", "D") } ?: "D",
            processCenterLogRetentionDays = (prefs[Keys.PROCESS_CENTER_LOG_RETENTION_DAYS] ?: 90).coerceIn(7, 365),
            smartNavHapticsEnabled = prefs[Keys.SMART_NAV_HAPTICS_ENABLED] ?: true,
            smartNavShowHoldIndicator = prefs[Keys.SMART_NAV_SHOW_HOLD_INDICATOR] ?: true,
            activeNavProfileId = NavigationProfileId.fromId(prefs[Keys.ACTIVE_NAV_PROFILE_ID]),
            navProfilesConfig = NavigationProfilesConfig.decode(prefs[Keys.NAV_PROFILES_CONFIG]),
            processWidgetDisplayMode = ProcessWidgetDisplayMode.fromId(prefs[Keys.PROCESS_WIDGET_DISPLAY_MODE]),
            enhancerConfigJson = prefs[Keys.ENHANCER_CONFIG_JSON].orEmpty(),
            enhancerModelsMetadataJson = prefs[Keys.ENHANCER_MODELS_METADATA_JSON].orEmpty(),
            schedulerPolicyJson = prefs[Keys.SCHEDULER_POLICY_JSON].orEmpty(),
            schedulerNotificationsEnabled = prefs[Keys.SCHEDULER_NOTIFICATIONS_ENABLED] ?: true,
            schedulerIncludeHistoryInBackup = prefs[Keys.SCHEDULER_INCLUDE_HISTORY_IN_BACKUP] ?: false,
            adBlockProtectionMode = prefs[Keys.ADBLOCK_PROTECTION_MODE] ?: "aggressive",
            filterUpdateFrequency = prefs[Keys.ADBLOCK_FILTER_UPDATE_FREQUENCY] ?: "weekly",
            adBlockCosmeticFiltering = prefs[Keys.ADBLOCK_COSMETIC_FILTERING] ?: true,
            adBlockTrackingProtection = prefs[Keys.ADBLOCK_TRACKING_PROTECTION] ?: true,
            adBlockRedirectBlocking = prefs[Keys.ADBLOCK_REDIRECT_BLOCKING] ?: true,
            adBlockExternalAppBlocking = prefs[Keys.ADBLOCK_EXTERNAL_APP_BLOCKING] ?: true,
            mediaAutoDetectEnabled = prefs[Keys.MEDIA_AUTO_DETECT] ?: true,
            mediaBackgroundPlaybackEnabled = prefs[Keys.MEDIA_BACKGROUND_PLAY] ?: true,
            mediaMiniControlsEnabled = prefs[Keys.MEDIA_MINI_CONTROLS] ?: true,
            refixScanLimitsEncoded = prefs[Keys.REFIX_SCAN_LIMITS].orEmpty(),
            duplicateAutoSelectConfigEncoded = prefs[Keys.DUPLICATE_AUTO_SELECT_CONFIG].orEmpty(),
            backupFolderUri = prefs[Keys.BACKUP_FOLDER_URI].orEmpty(),
            backupExtensionsToReinstallJson = prefs[Keys.BACKUP_EXTENSIONS_TO_REINSTALL_JSON].orEmpty(),
            backupScheduleEnabled = prefs[Keys.BACKUP_SCHEDULE_ENABLED] ?: false,
            backupScheduleFrequency = com.example.data.backup.BackupScheduleFrequency.fromId(
                prefs[Keys.BACKUP_SCHEDULE_FREQUENCY],
            ).id,
            backupScheduleWeekday = (prefs[Keys.BACKUP_SCHEDULE_WEEKDAY] ?: 1).coerceIn(1, 7),
            backupScheduleMonthDay = (prefs[Keys.BACKUP_SCHEDULE_MONTH_DAY] ?: 1).coerceIn(1, 31),
            backupScheduleHour = (prefs[Keys.BACKUP_SCHEDULE_HOUR] ?: 3).coerceIn(0, 23),
            backupScheduleMinute = (prefs[Keys.BACKUP_SCHEDULE_MINUTE] ?: 0).coerceIn(0, 59),
            backupMaxCap = com.example.data.backup.BackupScheduleConfig.clampMaxCap(
                prefs[Keys.BACKUP_MAX_CAP] ?: com.example.data.backup.BackupScheduleConfig.DEFAULT_MAX_CAP,
            ),
            skipBackupRetentionWarning = prefs[Keys.SKIP_BACKUP_RETENTION_WARNING] ?: false,
            backupLastRunPeriodKey = prefs[Keys.BACKUP_LAST_RUN_PERIOD_KEY].orEmpty(),
            backupLastRunAtMs = prefs[Keys.BACKUP_LAST_RUN_AT_MS] ?: 0L,
            backupProfilesJson = prefs[Keys.BACKUP_PROFILES_JSON].orEmpty(),
            activeBackupProfileId = prefs[Keys.ACTIVE_BACKUP_PROFILE_ID]
                ?.takeIf { it.isNotBlank() } ?: com.example.data.backup.BackupProfile.FULL_ID,
            scheduledBackupProfileId = prefs[Keys.SCHEDULED_BACKUP_PROFILE_ID]
                ?.takeIf { it.isNotBlank() } ?: com.example.data.backup.BackupProfile.FULL_ID,
            scheduledBackupDestinationType = com.example.data.backup.BackupDestinationType.fromId(
                prefs[Keys.SCHEDULED_BACKUP_DESTINATION_TYPE],
            ).id,
            scheduledBackupSmbId = prefs[Keys.SCHEDULED_BACKUP_SMB_ID].orEmpty(),
            smbServersJson = prefs[Keys.SMB_SERVERS_JSON].orEmpty(),
            browserHomeCopiedItemsJson = prefs[Keys.BROWSER_HOME_COPIED_ITEMS_JSON].orEmpty(),
            browserHomeTileOrderJson = prefs[Keys.BROWSER_HOME_TILE_ORDER_JSON].orEmpty(),
            browserHomeLocked = prefs[Keys.BROWSER_HOME_LOCKED] ?: false,
            deleteZoneSide = when (prefs[Keys.DELETE_ZONE_SIDE]?.trim()?.lowercase()) {
                "left" -> "left"
                "right" -> "right"
                else -> "both"
            },
            deleteZoneWidthDp = when (prefs[Keys.DELETE_ZONE_WIDTH_DP]) {
                48 -> 48
                96 -> 96
                else -> 68
            },
            initialPreparingCompleted = prefs[Keys.INITIAL_PREPARING_COMPLETED] ?: false,
        )
    }

    suspend fun setActiveTabId(tabId: Long) {
        context.browserDataStore.edit { it[Keys.ACTIVE_TAB_ID] = tabId }
    }

    suspend fun setActiveIncognitoTabId(tabId: Long) {
        context.browserDataStore.edit { it[Keys.ACTIVE_INCOGNITO_TAB_ID] = tabId }
    }

    suspend fun setMediaTabId(tabId: Long) {
        context.browserDataStore.edit { it[Keys.MEDIA_TAB_ID] = tabId }
    }

    suspend fun setHomepageUrl(url: String) {
        context.browserDataStore.edit { it[Keys.HOMEPAGE_URL] = url.trim() }
    }

    suspend fun setSearchEngine(engine: SearchEngine) {
        context.browserDataStore.edit { it[Keys.SEARCH_ENGINE] = engine.id }
    }

    suspend fun setGlobalAdBlockEnabled(enabled: Boolean) {
        context.browserDataStore.edit { it[Keys.GLOBAL_ADBLOCK] = enabled }
    }

    suspend fun setPopupBlockerEnabled(enabled: Boolean) {
        context.browserDataStore.edit { it[Keys.POPUP_BLOCKER] = enabled }
    }

    suspend fun setDarkThemeEnabled(enabled: Boolean) {
        context.browserDataStore.edit {
            it[Keys.DARK_THEME] = enabled
            // Keep the legacy toggle and the new mode picker in sync.
            it[Keys.THEME_MODE] = ThemeMode.fromLegacyBool(enabled).id
        }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.browserDataStore.edit {
            it[Keys.THEME_MODE] = mode.id
            // Keep legacy key in sync
            it[Keys.DARK_THEME] = mode != ThemeMode.LIGHT
        }
    }

    suspend fun setThemeAccentPreset(preset: ThemeAccentPreset) {
        context.browserDataStore.edit { it[Keys.THEME_ACCENT_PRESET] = preset.id }
    }

    suspend fun setReducedMotionEnabled(enabled: Boolean) {
        context.browserDataStore.edit { it[Keys.REDUCED_MOTION_ENABLED] = enabled }
    }

    suspend fun setMangaLibraryUri(uri: String) {
        context.browserDataStore.edit { it[Keys.MANGA_LIBRARY_URI] = uri }
    }

    suspend fun setConverterOutputUri(uri: String) {
        context.browserDataStore.edit { it[Keys.CONVERTER_OUTPUT_URI] = uri }
    }

    suspend fun setExcluderMangaUri(uri: String) {
        context.browserDataStore.edit { it[Keys.EXCLUDER_MANGA_URI] = uri }
    }

    suspend fun setWorkspaceFolderUri(uri: String) {
        context.browserDataStore.edit { it[Keys.WORKSPACE_FOLDER_URI] = uri.trim() }
    }

    suspend fun setInitialSetupCompleted(completed: Boolean) {
        context.browserDataStore.edit { it[Keys.INITIAL_SETUP_COMPLETED] = completed }
    }

    suspend fun setDeleteAfterConvertedEnabled(enabled: Boolean) {
        context.browserDataStore.edit { it[Keys.DELETE_AFTER_CONVERTED_ENABLED] = enabled }
    }

    suspend fun setRefixDeleteSucceededSources(enabled: Boolean) {
        context.browserDataStore.edit { it[Keys.REFIX_DELETE_SUCCEEDED_SOURCES] = enabled }
    }

    suspend fun setLibraryDirectoriesConfig(config: LibraryDirectoryConfig) {
        context.browserDataStore.edit { it[Keys.LIBRARY_DIRECTORIES_CONFIG] = config.encode() }
    }

    suspend fun setSelectedLibraryDirectoryId(directoryId: String) {
        context.browserDataStore.edit { it[Keys.SELECTED_LIBRARY_DIRECTORY_ID] = directoryId.trim() }
    }

    /** Migrate the old built-in menu order only when the user has not customized it. */
    suspend fun migrateLegacyMenuOrderToRadialSlotsIfNeeded() {
        context.browserDataStore.edit { prefs ->
            if (prefs[Keys.MENU_ORDER_RADIAL_MIGRATED_V1] == true) return@edit
            val raw = prefs[Keys.CUSTOM_LAYOUT_CONFIG]
            if (!raw.isNullOrBlank()) {
                val decoded = BrowserCustomLayoutConfig.decode(raw)
                val oldDefault = listOf(
                    com.example.browser.BrowserActionId.SAVE_MANGA.id,
                    com.example.browser.BrowserActionId.LIBRARY.id,
                    com.example.browser.BrowserActionId.EXTENSIONS.id,
                    com.example.browser.BrowserActionId.PROCESS_CENTER.id,
                    com.example.browser.BrowserActionId.BOOKMARKS.id,
                    com.example.browser.BrowserActionId.HISTORY.id,
                    com.example.browser.BrowserActionId.DOWNLOADS.id,
                    com.example.browser.BrowserActionId.DESKTOP_MODE.id,
                    com.example.browser.BrowserActionId.ADBLOCK.id,
                    com.example.browser.BrowserActionId.INCOGNITO.id,
                    com.example.browser.BrowserActionId.SETTINGS.id,
                )
                if (decoded.menuIds == oldDefault) {
                    prefs[Keys.CUSTOM_LAYOUT_CONFIG] = decoded.copy(
                        menuIds = com.example.browser.BrowserActionRegistry.defaultMenuIds,
                    ).encode()
                }
            }
            prefs[Keys.MENU_ORDER_RADIAL_MIGRATED_V1] = true
        }
    }

    /** Migrate only the untouched legacy CARD default; preserve LIST and explicit user choices. */
    suspend fun migrateLegacyMenuStyleIfNeeded() {
        context.browserDataStore.edit { prefs ->
            if (prefs[Keys.MENU_STYLE_HEXAGON_MIGRATED_V1] == true) return@edit
            if (prefs[Keys.MENU_STYLE] == MenuStyle.CARD.id) {
                prefs[Keys.MENU_STYLE] = MenuStyle.SLIDE.id
            }
            prefs[Keys.MENU_STYLE_HEXAGON_MIGRATED_V1] = true
        }
    }

    suspend fun setMenuStyle(style: MenuStyle) {
        context.browserDataStore.edit { it[Keys.MENU_STYLE] = style.id }
    }

    suspend fun setMenuVisibleCount(count: Int) {
        context.browserDataStore.edit {
            it[Keys.MENU_VISIBLE_COUNT] = com.example.browser.MenuVisibleCount.sanitize(count)
        }
    }

    suspend fun setMenuRightVisibleCount(count: Int) {
        context.browserDataStore.edit {
            it[Keys.MENU_RIGHT_VISIBLE_COUNT] = com.example.browser.MenuVisibleCount.sanitizeRightDock(count)
        }
    }

    suspend fun setMenuAnimationEnabled(enabled: Boolean) {
        context.browserDataStore.edit { it[Keys.MENU_ANIMATION_ENABLED] = enabled }
    }

    suspend fun setMenuAnimationSpeed(speed: MenuAnimationSpeed) {
        context.browserDataStore.edit { it[Keys.MENU_ANIMATION_SPEED] = speed.id }
    }

    suspend fun setCustomLayoutConfig(config: BrowserCustomLayoutConfig) {
        context.browserDataStore.edit { it[Keys.CUSTOM_LAYOUT_CONFIG] = config.encode() }
    }

    suspend fun setBarDesignConfig(config: BrowserBarDesignConfig) {
        val sanitized = BrowserBarDesignConfig.sanitize(config)
        context.browserDataStore.edit { prefs ->
            prefs[Keys.BAR_DESIGN_CONFIG] = sanitized.encode()
            Keys.BAR_HEIGHT_KEYS.forEach { (block, key) ->
                prefs[key] = sanitized.heightFor(block)
            }
        }
    }

    suspend fun setBarHeightDp(block: BrowserBarBlock, heightDp: Int) {
        val clamped = BarHeightRegistry.clamp(block, heightDp)
        context.browserDataStore.edit { prefs ->
            Keys.BAR_HEIGHT_KEYS[block]?.let { prefs[it] = clamped }
            val currentDesign = BrowserBarDesignConfig.decode(prefs[Keys.BAR_DESIGN_CONFIG])
            prefs[Keys.BAR_DESIGN_CONFIG] = currentDesign.withHeight(block, clamped).encode()
        }
    }

    /**
     * Runs once per install: migrates legacy saved BUTTON_BAR height 52dp -> 72dp.
     * Leaves any other user-chosen height untouched and persists the migration flag so it never repeats.
     */
    suspend fun migrateLegacyButtonBarHeightIfNeeded() {
        context.browserDataStore.edit { prefs ->
            if (prefs[Keys.BUTTON_BAR_HEIGHT_56_MIGRATED_V1] == true) return@edit
            val buttonBarKey = Keys.BAR_HEIGHT_KEYS[BrowserBarBlock.BUTTON_BAR]
            val rawDesign = BrowserBarDesignConfig.decode(prefs[Keys.BAR_DESIGN_CONFIG])
            val storedHeight = buttonBarKey?.let { prefs[it] } ?: rawDesign.heightFor(BrowserBarBlock.BUTTON_BAR)
            val migratedHeight = BarHeightRegistry.migrateLegacyButtonBarHeight(
                savedHeightDp = storedHeight,
                alreadyMigrated = false,
            )
            if (migratedHeight != storedHeight) {
                if (buttonBarKey != null) {
                    prefs[buttonBarKey] = migratedHeight
                }
                prefs[Keys.BAR_DESIGN_CONFIG] = rawDesign.withHeight(BrowserBarBlock.BUTTON_BAR, migratedHeight).encode()
            }
            prefs[Keys.BUTTON_BAR_HEIGHT_72_MIGRATED] = true
            prefs[Keys.BUTTON_BAR_HEIGHT_56_MIGRATED_V1] = true
        }
    }

    /** Preserve the historical migration marker; the V2 migration below owns current defaults. */
    suspend fun migrateAppIconGesturesIfNeeded() {
        // Retain the old migration marker for compatibility. The current migration below
        // handles only the exact previous default (tap=SETTINGS, swipe-up=MENU).
        context.browserDataStore.edit { prefs ->
            prefs[Keys.APP_ICON_GESTURES_MIGRATED_V1] = true
        }
    }

    /** Migrate only the known previous app-icon defaults; keep customized gestures unchanged. */
    suspend fun migrateAppIconGesturesToMenuV2IfNeeded() {
        context.browserDataStore.edit { prefs ->
            if (prefs[Keys.APP_ICON_GESTURES_RADIAL_MIGRATED_V2] == true) return@edit
            val raw = prefs[Keys.CUSTOM_LAYOUT_CONFIG]
            if (!raw.isNullOrBlank()) {
                val decoded = BrowserCustomLayoutConfig.decode(raw)
                val menuId = com.example.browser.BrowserActionId.MENU.id
                val settingsId = com.example.browser.BrowserActionId.SETTINGS.id
                val short = decoded.shortPressActionFor(menuId)
                val swipe = decoded.swipeUpActionFor(menuId)
                val isKnownPreviousDefault = short == settingsId && swipe == menuId
                if (isKnownPreviousDefault) {
                    prefs[Keys.CUSTOM_LAYOUT_CONFIG] = decoded.copy(
                        shortPressActions = decoded.shortPressActions + (menuId to menuId),
                        swipeUpActions = decoded.swipeUpActions + (menuId to settingsId),
                    ).encode()
                }
            }
            prefs[Keys.APP_ICON_GESTURES_RADIAL_MIGRATED_V2] = true
        }
    }

    /**
     * Runs once per install: migrates users still on the previous defaults (AMOLED + AMBER)
     * to the new defaults (DARK + NIGHT_AMBER). Leaves every other choice untouched.
     */
    suspend fun migrateLegacyNightAmberThemeIfNeeded() {
        context.browserDataStore.edit { prefs ->
            if (prefs[Keys.NIGHT_AMBER_THEME_MIGRATED_V1] == true) return@edit
            val storedMode = prefs[Keys.THEME_MODE]
            val storedPreset = prefs[Keys.THEME_ACCENT_PRESET]
            val isOldDefaultMode = storedMode == null || storedMode == ThemeMode.AMOLED.id
            val isOldDefaultPreset = storedPreset == null || storedPreset == ThemeAccentPreset.AMBER.id
            if (isOldDefaultMode && isOldDefaultPreset) {
                prefs[Keys.THEME_MODE] = ThemeMode.DARK.id
                prefs[Keys.THEME_ACCENT_PRESET] = ThemeAccentPreset.NIGHT_AMBER.id
                prefs[Keys.DARK_THEME] = true
            }
            prefs[Keys.NIGHT_AMBER_THEME_MIGRATED_V1] = true
        }
    }

    /** Apply AMOLED + Aurora to installs still using the previous untouched defaults. */
    suspend fun migrateAmoledAuroraThemeIfNeeded() {
        context.browserDataStore.edit { prefs ->
            if (prefs[Keys.AMOLED_AURORA_THEME_MIGRATED_V2] == true) return@edit
            val storedMode = prefs[Keys.THEME_MODE]
            val storedPreset = prefs[Keys.THEME_ACCENT_PRESET]
            val oldMode = storedMode == null || storedMode == ThemeMode.DARK.id
            val oldPreset = storedPreset == null || storedPreset == ThemeAccentPreset.NIGHT_AMBER.id
            if (oldMode && oldPreset) {
                prefs[Keys.THEME_MODE] = ThemeMode.AMOLED.id
                prefs[Keys.THEME_ACCENT_PRESET] = ThemeAccentPreset.AURORA.id
                prefs[Keys.DARK_THEME] = true
            }
            prefs[Keys.AMOLED_AURORA_THEME_MIGRATED_V2] = true
        }
    }

    /** Only installs with no saved count receive the new five-icon default. */
    suspend fun migrateMenuVisibleCountDefaultIfNeeded() {
        context.browserDataStore.edit { prefs ->
            if (prefs[Keys.MENU_VISIBLE_COUNT_DEFAULT_MIGRATED_V1] == true) return@edit
            if (prefs[Keys.MENU_VISIBLE_COUNT] == null) {
                prefs[Keys.MENU_VISIBLE_COUNT] = com.example.browser.MenuVisibleCount.DEFAULT_FIXED
            }
            prefs[Keys.MENU_VISIBLE_COUNT_DEFAULT_MIGRATED_V1] = true
        }
    }

    suspend fun setLibraryGridView(isGrid: Boolean) {
        context.browserDataStore.edit { it[Keys.LIBRARY_GRID_VIEW] = isGrid }
    }

    suspend fun setConfirmBeforeExitingGroup(enabled: Boolean) {
        context.browserDataStore.edit { it[Keys.CONFIRM_BEFORE_EXITING_GROUP] = enabled }
    }

    suspend fun setTabsPanelSide(side: String) {
        val normalized = if (side == "left") "left" else "right"
        context.browserDataStore.edit { it[Keys.TABS_PANEL_SIDE] = normalized }
    }

    suspend fun setKnownMenuActionIds(ids: Set<String>) {
        val encoded = com.example.browser.MenuActionDiscovery.encodeIdSet(ids)
        context.browserDataStore.edit { it[Keys.KNOWN_MENU_ACTION_IDS] = encoded }
    }

    suspend fun setUnseenNewMenuActionIds(ids: Set<String>) {
        val encoded = com.example.browser.MenuActionDiscovery.encodeIdSet(ids)
        context.browserDataStore.edit { it[Keys.UNSEEN_NEW_MENU_ACTION_IDS] = encoded }
    }

    suspend fun setProcessCenterEnabled(enabled: Boolean) {
        context.browserDataStore.edit { it[Keys.PROCESS_CENTER_ENABLED] = enabled }
    }

    suspend fun setProcessCenterShowCapsuleWhenIdle(show: Boolean) {
        context.browserDataStore.edit { it[Keys.PROCESS_CENTER_SHOW_CAPSULE_WHEN_IDLE] = show }
    }

    suspend fun setProcessCenterGlassStyle(glass: Boolean) {
        context.browserDataStore.edit { it[Keys.PROCESS_CENTER_GLASS_STYLE] = glass }
    }

    suspend fun setProcessCenterCompactRows(compact: Boolean) {
        context.browserDataStore.edit { it[Keys.PROCESS_CENTER_COMPACT_ROWS] = compact }
    }

    suspend fun setProcessCenterAutoCollapseOnComplete(autoCollapse: Boolean) {
        context.browserDataStore.edit { it[Keys.PROCESS_CENTER_AUTO_COLLAPSE_ON_COMPLETE] = autoCollapse }
    }

    suspend fun setProcessCenterShowCompletedInCapsule(show: Boolean) {
        context.browserDataStore.edit { it[Keys.PROCESS_CENTER_SHOW_COMPLETED_IN_CAPSULE] = show }
    }

    suspend fun setProcessCenterAnimationsEnabled(enabled: Boolean) {
        context.browserDataStore.edit { it[Keys.PROCESS_CENTER_ANIMATIONS_ENABLED] = enabled }
    }

    suspend fun setNotificationAnimationStyle(style: String) {
        val clean = style.trim().uppercase().takeIf { it in setOf("A", "B", "C", "D") } ?: "D"
        context.browserDataStore.edit { it[Keys.NOTIFICATION_ANIMATION_STYLE] = clean }
    }

    suspend fun setProcessCenterLogRetentionDays(days: Int) {
        context.browserDataStore.edit { it[Keys.PROCESS_CENTER_LOG_RETENTION_DAYS] = days.coerceIn(7, 365) }
    }

    suspend fun setSmartNavHapticsEnabled(enabled: Boolean) {
        context.browserDataStore.edit { it[Keys.SMART_NAV_HAPTICS_ENABLED] = enabled }
    }

    suspend fun setSmartNavShowHoldIndicator(enabled: Boolean) {
        context.browserDataStore.edit { it[Keys.SMART_NAV_SHOW_HOLD_INDICATOR] = enabled }
    }

    suspend fun setActiveNavProfileId(profileId: NavigationProfileId) {
        context.browserDataStore.edit { it[Keys.ACTIVE_NAV_PROFILE_ID] = profileId.id }
    }

    suspend fun setNavProfilesConfig(config: NavigationProfilesConfig) {
        context.browserDataStore.edit { it[Keys.NAV_PROFILES_CONFIG] = config.encode() }
    }

    suspend fun setProcessWidgetDisplayMode(mode: ProcessWidgetDisplayMode) {
        context.browserDataStore.edit { it[Keys.PROCESS_WIDGET_DISPLAY_MODE] = mode.id }
    }

    suspend fun setEnhancerConfigJson(json: String) {
        context.browserDataStore.edit { it[Keys.ENHANCER_CONFIG_JSON] = json }
    }

    suspend fun setEnhancerModelsMetadataJson(json: String) {
        context.browserDataStore.edit { it[Keys.ENHANCER_MODELS_METADATA_JSON] = json }
    }

    suspend fun setSchedulerPolicyJson(json: String) {
        context.browserDataStore.edit { it[Keys.SCHEDULER_POLICY_JSON] = json }
    }

    suspend fun setSchedulerNotificationsEnabled(enabled: Boolean) {
        context.browserDataStore.edit { it[Keys.SCHEDULER_NOTIFICATIONS_ENABLED] = enabled }
    }

    suspend fun setSchedulerIncludeHistoryInBackup(include: Boolean) {
        context.browserDataStore.edit { it[Keys.SCHEDULER_INCLUDE_HISTORY_IN_BACKUP] = include }
    }

    suspend fun setAdBlockProtectionMode(modeId: String) {
        context.browserDataStore.edit { it[Keys.ADBLOCK_PROTECTION_MODE] = modeId }
    }

    suspend fun setFilterUpdateFrequency(freqId: String) {
        context.browserDataStore.edit { it[Keys.ADBLOCK_FILTER_UPDATE_FREQUENCY] = freqId }
    }

    suspend fun setAdBlockCosmeticFiltering(enabled: Boolean) {
        context.browserDataStore.edit { it[Keys.ADBLOCK_COSMETIC_FILTERING] = enabled }
    }

    suspend fun setAdBlockTrackingProtection(enabled: Boolean) {
        context.browserDataStore.edit { it[Keys.ADBLOCK_TRACKING_PROTECTION] = enabled }
    }

    suspend fun setAdBlockRedirectBlocking(enabled: Boolean) {
        context.browserDataStore.edit { it[Keys.ADBLOCK_REDIRECT_BLOCKING] = enabled }
    }

    suspend fun setAdBlockExternalAppBlocking(enabled: Boolean) {
        context.browserDataStore.edit { it[Keys.ADBLOCK_EXTERNAL_APP_BLOCKING] = enabled }
    }

    suspend fun setMediaAutoDetectEnabled(enabled: Boolean) {
        context.browserDataStore.edit { it[Keys.MEDIA_AUTO_DETECT] = enabled }
    }

    suspend fun setMediaBackgroundPlaybackEnabled(enabled: Boolean) {
        context.browserDataStore.edit { it[Keys.MEDIA_BACKGROUND_PLAY] = enabled }
    }

    suspend fun setMediaMiniControlsEnabled(enabled: Boolean) {
        context.browserDataStore.edit { it[Keys.MEDIA_MINI_CONTROLS] = enabled }
    }

    suspend fun setRefixScanLimitsEncoded(encoded: String) {
        context.browserDataStore.edit { it[Keys.REFIX_SCAN_LIMITS] = encoded }
    }

    suspend fun setDuplicateAutoSelectConfigEncoded(encoded: String) {
        context.browserDataStore.edit { it[Keys.DUPLICATE_AUTO_SELECT_CONFIG] = encoded }
    }

    suspend fun setBackupFolderUri(uri: String) {
        context.browserDataStore.edit { it[Keys.BACKUP_FOLDER_URI] = uri.trim() }
    }

    suspend fun setBackupExtensionsToReinstallJson(json: String) {
        context.browserDataStore.edit { it[Keys.BACKUP_EXTENSIONS_TO_REINSTALL_JSON] = json }
    }

    suspend fun setBackupScheduleConfig(config: com.example.data.backup.BackupScheduleConfig) {
        val c = config.normalized()
        context.browserDataStore.edit { prefs ->
            prefs[Keys.BACKUP_SCHEDULE_ENABLED] = c.enabled
            prefs[Keys.BACKUP_SCHEDULE_FREQUENCY] = c.frequency.id
            prefs[Keys.BACKUP_SCHEDULE_WEEKDAY] = c.weekday
            prefs[Keys.BACKUP_SCHEDULE_MONTH_DAY] = c.monthDay
            prefs[Keys.BACKUP_SCHEDULE_HOUR] = c.hour
            prefs[Keys.BACKUP_SCHEDULE_MINUTE] = c.minute
            prefs[Keys.BACKUP_MAX_CAP] = c.maxCap
            prefs[Keys.SCHEDULED_BACKUP_PROFILE_ID] = c.profileId
            prefs[Keys.SCHEDULED_BACKUP_DESTINATION_TYPE] = c.destinationType.id
            prefs[Keys.SCHEDULED_BACKUP_SMB_ID] = c.smbServerId
        }
    }

    suspend fun setSkipBackupRetentionWarning(skip: Boolean) {
        context.browserDataStore.edit { it[Keys.SKIP_BACKUP_RETENTION_WARNING] = skip }
    }

    suspend fun setBackupLastRun(periodKey: String, runAtMs: Long) {
        context.browserDataStore.edit { prefs ->
            prefs[Keys.BACKUP_LAST_RUN_PERIOD_KEY] = periodKey
            prefs[Keys.BACKUP_LAST_RUN_AT_MS] = runAtMs
        }
    }

    suspend fun setBackupProfilesJson(json: String) {
        context.browserDataStore.edit { it[Keys.BACKUP_PROFILES_JSON] = json }
    }

    suspend fun setActiveBackupProfileId(profileId: String) {
        context.browserDataStore.edit {
            it[Keys.ACTIVE_BACKUP_PROFILE_ID] = profileId.trim()
                .ifBlank { com.example.data.backup.BackupProfile.FULL_ID }
        }
    }

    suspend fun setScheduledBackupProfileId(profileId: String) {
        context.browserDataStore.edit {
            it[Keys.SCHEDULED_BACKUP_PROFILE_ID] = profileId.trim()
                .ifBlank { com.example.data.backup.BackupProfile.FULL_ID }
        }
    }

    suspend fun setScheduledBackupDestination(
        destinationType: com.example.data.backup.BackupDestinationType,
        smbServerId: String,
    ) {
        context.browserDataStore.edit { prefs ->
            prefs[Keys.SCHEDULED_BACKUP_DESTINATION_TYPE] = destinationType.id
            prefs[Keys.SCHEDULED_BACKUP_SMB_ID] = smbServerId.trim()
        }
    }

    suspend fun setSmbServersJson(json: String) {
        context.browserDataStore.edit { it[Keys.SMB_SERVERS_JSON] = json }
    }

    suspend fun setBrowserHomeCopiedItemsJson(json: String) {
        context.browserDataStore.edit { it[Keys.BROWSER_HOME_COPIED_ITEMS_JSON] = json }
    }

    suspend fun setBrowserHomeTileOrderJson(json: String) {
        context.browserDataStore.edit { it[Keys.BROWSER_HOME_TILE_ORDER_JSON] = json }
    }

    suspend fun setBrowserHomeLocked(locked: Boolean) {
        context.browserDataStore.edit { it[Keys.BROWSER_HOME_LOCKED] = locked }
    }

    suspend fun setDeleteZoneSide(side: String) {
        val clean = when (side.trim().lowercase()) {
            "left" -> "left"
            "right" -> "right"
            else -> "both"
        }
        context.browserDataStore.edit { it[Keys.DELETE_ZONE_SIDE] = clean }
    }

    suspend fun setDeleteZoneWidthDp(widthDp: Int) {
        val clean = when {
            widthDp <= 58 -> 48
            widthDp >= 82 -> 96
            else -> 68
        }
        context.browserDataStore.edit { it[Keys.DELETE_ZONE_WIDTH_DP] = clean }
    }

    suspend fun setInitialPreparingCompleted(completed: Boolean) {
        context.browserDataStore.edit { it[Keys.INITIAL_PREPARING_COMPLETED] = completed }
    }

    companion object {
        fun declaredPreferenceKeyNames(): Set<String> = Keys.ALL_DECLARED_KEY_NAMES
    }
}
