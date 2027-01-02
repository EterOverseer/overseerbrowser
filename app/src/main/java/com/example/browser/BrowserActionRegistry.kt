package com.example.browser

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.LibraryBooks
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.CollectionsBookmark
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.FilterNone
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Workspaces
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp
import com.example.R

enum class MenuStyle(val id: String) {
    STACK("stack"),
    CARDS("cards"),
    SLIDE("slide"),
    CARD("card"),
    LIST("list"),
    ;

    companion object {
        fun fromId(id: String?): MenuStyle =
            entries.firstOrNull { it.id == id } ?: SLIDE
    }
}

/** How many icons the burst menu shows before it scrolls. [DYNAMIC] fits the screen. */
object MenuVisibleCount {
    const val DYNAMIC = 0
    const val MIN = 1
    const val MAX = 12
    const val DEFAULT_FIXED = 5
    const val MAX_RIGHT_DOCK_VISIBLE_COUNT = 5
    const val DEFAULT_RIGHT_DOCK_VISIBLE_COUNT = 5

    fun sanitize(value: Int): Int = if (value <= DYNAMIC) DYNAMIC else value.coerceIn(MIN, MAX)

    fun sanitizeRightDock(value: Int): Int = value.coerceIn(MIN, MAX_RIGHT_DOCK_VISIBLE_COUNT)

    /** Never exceeds what fits on this screen or the number of items. */
    fun resolve(setting: Int, fit: Int, itemCount: Int): Int {
        val room = fit.coerceAtLeast(1)
        val wanted = sanitize(setting).let { if (it == DYNAMIC) room else minOf(it, room) }
        return minOf(wanted, itemCount.coerceAtLeast(0))
    }
}

enum class MenuAnimationSpeed(val id: String, val durationMillis: Int) {
    SLOW("slow", 450),
    NORMAL("normal", 240),
    FAST("fast", 100),
    ;

    companion object {
        fun fromId(id: String?): MenuAnimationSpeed =
            entries.firstOrNull { it.id == id } ?: NORMAL
    }
}

data class MenuAnimationConfig(
    val enabled: Boolean = true,
    val speed: MenuAnimationSpeed = MenuAnimationSpeed.NORMAL,
) {
    val effectiveDurationMillis: Int
        get() = if (enabled) speed.durationMillis else 0
}

data class FilterRulesSectionState(
    val isExpanded: Boolean = false,
) {
    fun toggled(): FilterRulesSectionState = copy(isExpanded = !isExpanded)
}

enum class LayoutGestureRow {
    SWIPE_UP,
    TAP,
    LONG_PRESS,
}

enum class BrowserActionId(val id: String) {
    BACK("back"),
    FORWARD("forward"),
    HOME("home"),
    SAVE_MANGA("save_manga"),
    TABS("tabs"),
    TAB_GROUPS("tab_groups"),
    PROCESS_CENTER("process_center"),
    PROCESS_LOGS("process_logs"),
    RECENT_PAGES("recent_pages"),
    MENU("menu"),
    LIBRARY("library"),
    BOOKMARKS("bookmarks"),
    HISTORY("history"),
    DOWNLOADS("downloads"),
    DESKTOP_MODE("desktop_mode"),
    ADBLOCK("adblock"),
    NEW_TAB("new_tab"),
    RELOAD("reload"),
    SETTINGS("settings"),
    MEDIA_PLAYER("media_player"),
    YOUTUBE("youtube"),
    EXTENSIONS("extensions"),
    INCOGNITO("incognito"),
    NONE("none"),
    ;

    companion object {
        fun fromId(id: String?): BrowserActionId? =
            entries.firstOrNull { it.id == id }
    }
}

val IncognitoGhostIcon: ImageVector by lazy {
    androidx.compose.ui.graphics.vector.ImageVector.Builder(
        name = "IncognitoGhost",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(fill = androidx.compose.ui.graphics.SolidColor(androidx.compose.ui.graphics.Color.White)) {
            moveTo(12f, 2f)
            curveTo(7.58f, 2f, 4f, 5.58f, 4f, 10f)
            verticalLineTo(20.25f)
            curveTo(4f, 20.92f, 4.76f, 21.3f, 5.3f, 20.9f)
            lineTo(7.6f, 19.2f)
            curveTo(8.18f, 18.77f, 8.98f, 18.8f, 9.52f, 19.27f)
            lineTo(10.85f, 20.43f)
            curveTo(11.51f, 21f, 12.49f, 21f, 13.15f, 20.43f)
            lineTo(14.48f, 19.27f)
            curveTo(15.02f, 18.8f, 15.82f, 18.77f, 16.4f, 19.2f)
            lineTo(18.7f, 20.9f)
            curveTo(19.24f, 21.3f, 20f, 20.92f, 20f, 20.25f)
            verticalLineTo(10f)
            curveTo(20f, 5.58f, 16.42f, 2f, 12f, 2f)
            close()
            // Left eye hole
            moveTo(9.2f, 11.4f)
            curveTo(8.43f, 11.4f, 7.8f, 10.77f, 7.8f, 10f)
            curveTo(7.8f, 9.23f, 8.43f, 8.6f, 9.2f, 8.6f)
            curveTo(9.97f, 8.6f, 10.6f, 9.23f, 10.6f, 10f)
            curveTo(10.6f, 10.77f, 9.97f, 11.4f, 9.2f, 11.4f)
            close()
            // Right eye hole
            moveTo(14.8f, 11.4f)
            curveTo(14.03f, 11.4f, 13.4f, 10.77f, 13.4f, 10f)
            curveTo(13.4f, 9.23f, 14.03f, 8.6f, 14.8f, 8.6f)
            curveTo(15.57f, 8.6f, 16.2f, 9.23f, 16.2f, 10f)
            curveTo(16.2f, 10.77f, 15.57f, 11.4f, 14.8f, 11.4f)
            close()
        }
    }.build()
}


val YouTubeActionIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "YouTubeAction",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = androidx.compose.ui.graphics.SolidColor(androidx.compose.ui.graphics.Color.White),
            pathFillType = androidx.compose.ui.graphics.PathFillType.EvenOdd,
        ) {
            moveTo(23.5f, 7.2f)
            curveTo(23.3f, 6.2f, 22.5f, 5.5f, 21.5f, 5.3f)
            curveTo(19.7f, 4.8f, 12f, 4.8f, 12f, 4.8f)
            curveTo(12f, 4.8f, 4.3f, 4.8f, 2.5f, 5.3f)
            curveTo(1.5f, 5.5f, 0.7f, 6.2f, 0.5f, 7.2f)
            curveTo(0f, 9f, 0f, 12f, 0f, 12f)
            curveTo(0f, 12f, 0f, 15f, 0.5f, 16.8f)
            curveTo(0.7f, 17.8f, 1.5f, 18.5f, 2.5f, 18.7f)
            curveTo(4.3f, 19.2f, 12f, 19.2f, 12f, 19.2f)
            curveTo(12f, 19.2f, 19.7f, 19.2f, 21.5f, 18.7f)
            curveTo(22.5f, 18.5f, 23.3f, 17.8f, 23.5f, 16.8f)
            curveTo(24f, 15f, 24f, 12f, 24f, 12f)
            curveTo(24f, 12f, 24f, 9f, 23.5f, 7.2f)
            close()
            moveTo(10f, 8.7f)
            lineTo(16f, 12f)
            lineTo(10f, 15.3f)
            close()
        }
    }.build()
}

data class BrowserActionSpec(
    val id: String,
    @StringRes val labelRes: Int,
    val icon: ImageVector,
    val supportsBottomBar: Boolean = true,
    val supportsMenu: Boolean = true,
    val supportsShortPress: Boolean = true,
    val supportsLongPress: Boolean = true,
    val supportsSwipeUp: Boolean = supportsLongPress,
    val isAvailable: Boolean = true,
    val lockedInBottomBar: Boolean = false,
    val lockedInMenu: Boolean = false,
)

object BrowserActionRegistry {
    const val MAX_BOTTOM_BAR_BUTTONS = 6

    /**
     * Single source of truth for every browser & Smart Navigation action.
     * Adding a new feature here automatically surfaces it in Custom Layout,
     * Short Press pickers, Long Press pickers, and Swipe-Up pickers.
     */
    val allActions: List<BrowserActionSpec> = listOf(
        BrowserActionSpec(
            id = BrowserActionId.BACK.id,
            labelRes = R.string.cd_back,
            icon = Icons.AutoMirrored.Rounded.ArrowBack,
        ),
        BrowserActionSpec(
            id = BrowserActionId.FORWARD.id,
            labelRes = R.string.cd_forward,
            icon = Icons.AutoMirrored.Rounded.ArrowForward,
        ),
        BrowserActionSpec(
            id = BrowserActionId.HOME.id,
            labelRes = R.string.cd_home,
            icon = Icons.Rounded.Home,
        ),
        BrowserActionSpec(
            id = BrowserActionId.TABS.id,
            labelRes = R.string.cd_tabs,
            icon = Icons.Rounded.FilterNone,
        ),
        BrowserActionSpec(
            id = BrowserActionId.TAB_GROUPS.id,
            labelRes = R.string.nav_action_tab_groups,
            icon = Icons.Rounded.Workspaces,
            supportsBottomBar = true,
            supportsMenu = true,
        ),
        BrowserActionSpec(
            id = BrowserActionId.PROCESS_CENTER.id,
            labelRes = R.string.nav_action_process_center,
            icon = Icons.Rounded.Sync,
            supportsBottomBar = true,
            supportsMenu = true,
        ),
        BrowserActionSpec(
            id = BrowserActionId.EXTENSIONS.id,
            labelRes = R.string.nav_action_extensions,
            icon = Icons.Rounded.Extension,
            supportsBottomBar = true,
            supportsMenu = true,
        ),
        BrowserActionSpec(
            id = BrowserActionId.PROCESS_LOGS.id,
            labelRes = R.string.nav_action_process_logs,
            icon = Icons.Rounded.Terminal,
            supportsBottomBar = true,
            supportsMenu = true,
        ),
        BrowserActionSpec(
            id = BrowserActionId.RECENT_PAGES.id,
            labelRes = R.string.nav_action_recent_pages,
            icon = Icons.Rounded.Schedule,
            supportsBottomBar = true,
            supportsMenu = true,
        ),
        BrowserActionSpec(
            id = BrowserActionId.SAVE_MANGA.id,
            labelRes = R.string.manga_save_button,
            icon = Icons.Rounded.CollectionsBookmark,
        ),
        BrowserActionSpec(
            id = BrowserActionId.MENU.id,
            labelRes = R.string.cd_menu,
            icon = Icons.Rounded.MoreVert,
            supportsBottomBar = true,
            supportsMenu = false,
            lockedInBottomBar = false,
        ),
        BrowserActionSpec(
            id = BrowserActionId.LIBRARY.id,
            labelRes = R.string.menu_library,
            icon = Icons.AutoMirrored.Rounded.LibraryBooks,
        ),
        BrowserActionSpec(
            id = BrowserActionId.BOOKMARKS.id,
            labelRes = R.string.menu_bookmark_merged,
            icon = Icons.Rounded.Bookmarks,
        ),
        BrowserActionSpec(
            id = BrowserActionId.HISTORY.id,
            labelRes = R.string.menu_history,
            icon = Icons.Rounded.History,
        ),
        BrowserActionSpec(
            id = BrowserActionId.DOWNLOADS.id,
            labelRes = R.string.menu_downloads,
            icon = Icons.Rounded.Download,
        ),
        BrowserActionSpec(
            id = BrowserActionId.DESKTOP_MODE.id,
            labelRes = R.string.menu_desktop_mode,
            icon = Icons.Rounded.DesktopWindows,
        ),
        BrowserActionSpec(
            id = BrowserActionId.ADBLOCK.id,
            labelRes = R.string.menu_adblock_collapsed,
            icon = Icons.Rounded.Shield,
        ),
        BrowserActionSpec(
            id = BrowserActionId.NEW_TAB.id,
            labelRes = R.string.tabs_new,
            icon = Icons.Rounded.Add,
        ),
        BrowserActionSpec(
            id = BrowserActionId.RELOAD.id,
            labelRes = R.string.cd_reload,
            icon = Icons.Rounded.Refresh,
        ),
        BrowserActionSpec(
            id = BrowserActionId.SETTINGS.id,
            labelRes = R.string.menu_settings,
            icon = Icons.Rounded.Settings,
            supportsBottomBar = true,
            supportsMenu = true,
            lockedInMenu = true,
        ),
        BrowserActionSpec(
            id = BrowserActionId.MEDIA_PLAYER.id,
            labelRes = R.string.nav_action_media_player,
            icon = Icons.Rounded.MusicNote,
            supportsBottomBar = true,
            supportsMenu = true,
        ),
        BrowserActionSpec(
            id = BrowserActionId.YOUTUBE.id,
            labelRes = R.string.nav_action_youtube,
            icon = YouTubeActionIcon,
            supportsBottomBar = true,
            supportsMenu = true,
        ),
        BrowserActionSpec(
            id = BrowserActionId.INCOGNITO.id,
            labelRes = R.string.nav_action_incognito,
            icon = IncognitoGhostIcon,
            supportsBottomBar = true,
            supportsMenu = true,
            supportsShortPress = true,
            supportsLongPress = true,
            supportsSwipeUp = true,
        ),
        BrowserActionSpec(
            id = BrowserActionId.NONE.id,
            labelRes = R.string.nav_action_none,
            icon = Icons.Rounded.Block,
            supportsBottomBar = false,
            supportsMenu = false,
            supportsShortPress = false,
            supportsLongPress = true,
            supportsSwipeUp = true,
        ),
    )

    private val byId: Map<String, BrowserActionSpec> = allActions.associateBy { it.id }

    private val legacyDefaultBottomBarIds: List<String> = listOf(
        BrowserActionId.BACK.id,
        BrowserActionId.FORWARD.id,
        BrowserActionId.HOME.id,
        BrowserActionId.SAVE_MANGA.id,
        BrowserActionId.TABS.id,
        BrowserActionId.MENU.id,
    )

    private val legacyFiveButtonDefaultIds: List<String> = listOf(
        BrowserActionId.BACK.id,
        BrowserActionId.FORWARD.id,
        BrowserActionId.HOME.id,
        BrowserActionId.TABS.id,
        BrowserActionId.PROCESS_CENTER.id,
    )

    private val legacyProcessCenterDefaultIds: List<String> = listOf(
        BrowserActionId.BACK.id,
        BrowserActionId.FORWARD.id,
        BrowserActionId.HOME.id,
        BrowserActionId.TABS.id,
        BrowserActionId.PROCESS_CENTER.id,
        BrowserActionId.MENU.id,
    )

    val defaultBottomBarIds: List<String> = listOf(
        BrowserActionId.BACK.id,
        BrowserActionId.FORWARD.id,
        BrowserActionId.HOME.id,
        BrowserActionId.TABS.id,
        BrowserActionId.MEDIA_PLAYER.id,
        BrowserActionId.MENU.id,
    )

    // The left dock is intentionally fixed at two large square cards.
    // Remaining actions live in the right edge dock, which can scroll independently.
    // Preserve the original global order for CARD and LIST styles. Burst dock sides
    // are an independent presentation assignment.
    val defaultMenuIds: List<String> = listOf(
        BrowserActionId.SAVE_MANGA.id,
        BrowserActionId.LIBRARY.id,
        BrowserActionId.SETTINGS.id,
        BrowserActionId.BOOKMARKS.id,
        BrowserActionId.HISTORY.id,
        BrowserActionId.DOWNLOADS.id,
        BrowserActionId.ADBLOCK.id,
        BrowserActionId.INCOGNITO.id,
        BrowserActionId.EXTENSIONS.id,
        BrowserActionId.PROCESS_CENTER.id,
        BrowserActionId.DESKTOP_MODE.id,
    )
    val defaultMenuLeftIds: List<String> = listOf(
        BrowserActionId.ADBLOCK.id,
        BrowserActionId.DOWNLOADS.id,
    )
    val defaultMenuRightIds: List<String> = defaultMenuIds.filterNot { it in defaultMenuLeftIds }
    val legacyDefaultMenuLeftIds: List<String> = defaultMenuIds.take(5)
    val legacyDefaultMenuRightIds: List<String> = defaultMenuIds.drop(5)

    val defaultShortPressActions: Map<String, String> = mapOf(
        BrowserActionId.BACK.id to BrowserActionId.BACK.id,
        BrowserActionId.FORWARD.id to BrowserActionId.FORWARD.id,
        BrowserActionId.HOME.id to BrowserActionId.HOME.id,
        BrowserActionId.TABS.id to BrowserActionId.TABS.id,
        BrowserActionId.MEDIA_PLAYER.id to BrowserActionId.MEDIA_PLAYER.id,
        BrowserActionId.MENU.id to BrowserActionId.MENU.id,
    )

    val defaultLongPressActions: Map<String, String> = mapOf(
        BrowserActionId.BACK.id to BrowserActionId.NONE.id,
        BrowserActionId.FORWARD.id to BrowserActionId.NONE.id,
        BrowserActionId.HOME.id to BrowserActionId.NONE.id,
        BrowserActionId.TABS.id to BrowserActionId.NONE.id,
        BrowserActionId.MEDIA_PLAYER.id to BrowserActionId.NONE.id,
        BrowserActionId.MENU.id to BrowserActionId.PROCESS_CENTER.id,
    )

    val defaultSwipeUpActions: Map<String, String> = mapOf(
        BrowserActionId.BACK.id to BrowserActionId.NONE.id,
        BrowserActionId.FORWARD.id to BrowserActionId.NONE.id,
        BrowserActionId.HOME.id to BrowserActionId.INCOGNITO.id,
        BrowserActionId.TABS.id to BrowserActionId.YOUTUBE.id,
        BrowserActionId.MEDIA_PLAYER.id to BrowserActionId.NONE.id,
        BrowserActionId.MENU.id to BrowserActionId.SETTINGS.id,
    )

    fun isSwipeUpLocked(buttonId: String): Boolean =
        buttonId == BrowserActionId.MEDIA_PLAYER.id

    fun find(id: String): BrowserActionSpec? = byId[id]

    fun defaultShortPressFor(buttonId: String): String =
        defaultShortPressActions[buttonId] ?: buttonId

    fun defaultLongPressFor(buttonId: String): String =
        defaultLongPressActions[buttonId] ?: BrowserActionId.NONE.id

    fun defaultSwipeUpFor(buttonId: String): String =
        if (isSwipeUpLocked(buttonId)) {
            BrowserActionId.NONE.id
        } else {
            defaultSwipeUpActions[buttonId] ?: BrowserActionId.NONE.id
        }

    fun defaultDisplayModeFor(buttonId: String): NavItemDisplayMode = when (buttonId) {
        BrowserActionId.PROCESS_CENTER.id -> NavItemDisplayMode.MINI_WIDGET
        BrowserActionId.MEDIA_PLAYER.id -> NavItemDisplayMode.MINI_WIDGET
        else -> NavItemDisplayMode.ICON_ONLY
    }

    fun shortPressCandidates(actions: List<BrowserActionSpec> = allActions): List<BrowserActionSpec> =
        actions.filter { it.isAvailable && it.supportsShortPress }

    fun longPressCandidates(actions: List<BrowserActionSpec> = allActions): List<BrowserActionSpec> =
        actions.filter { it.isAvailable && it.supportsLongPress }

    fun swipeUpCandidates(actions: List<BrowserActionSpec> = allActions): List<BrowserActionSpec> =
        actions.filter { it.isAvailable && it.supportsSwipeUp }

    fun isLegacyDefaultBottomBar(bottomBarIds: List<String>): Boolean =
        bottomBarIds == legacyDefaultBottomBarIds ||
            bottomBarIds == legacyFiveButtonDefaultIds ||
            bottomBarIds == legacyProcessCenterDefaultIds

    fun isUntouchedOldV2Default(
        bottomBarIds: List<String>,
        shortPressActions: Map<String, String>,
        longPressActions: Map<String, String>,
        displayModes: Map<String, NavItemDisplayMode>,
    ): Boolean {
        if (bottomBarIds != legacyProcessCenterDefaultIds) return false
        val shortUnchanged = bottomBarIds.all { id ->
            val sp = shortPressActions[id] ?: id
            sp == id
        } && shortPressActions.keys.all { it in bottomBarIds }
        val longUnchanged = bottomBarIds.all { id ->
            val lp = longPressActions[id] ?: BrowserActionId.NONE.id
            lp == BrowserActionId.NONE.id
        } && longPressActions.keys.all { it in bottomBarIds }
        val displayUnchanged = bottomBarIds.all { id ->
            val dm = displayModes[id] ?: defaultDisplayModeFor(id)
            dm == defaultDisplayModeFor(id)
        } && displayModes.keys.all { it in bottomBarIds }
        return shortUnchanged && longUnchanged && displayUnchanged
    }

    fun defaultConfig(): BrowserCustomLayoutConfig = BrowserCustomLayoutConfig(
        bottomBarIds = defaultBottomBarIds,
        menuIds = defaultMenuIds,
        shortPressActions = defaultShortPressActions.filterKeys { it in defaultBottomBarIds },
        longPressActions = defaultLongPressActions.filterKeys { it in defaultBottomBarIds },
        swipeUpActions = defaultSwipeUpActions.filterKeys { it in defaultBottomBarIds },
        menuLeftIds = defaultMenuLeftIds,
        menuRightIds = defaultMenuRightIds,
    )
}

data class BrowserCustomLayoutConfig(
    val bottomBarIds: List<String>,
    val menuIds: List<String>,
    val shortPressActions: Map<String, String> = emptyMap(),
    val longPressActions: Map<String, String> = emptyMap(),
    val swipeUpActions: Map<String, String> = emptyMap(),
    val displayModes: Map<String, NavItemDisplayMode> = emptyMap(),
    val menuLeftIds: List<String> = BrowserActionRegistry.defaultMenuLeftIds,
    val menuRightIds: List<String> = BrowserActionRegistry.defaultMenuRightIds,
) {
    fun shortPressActionFor(buttonId: String): String =
        shortPressActions[buttonId] ?: BrowserActionRegistry.defaultShortPressFor(buttonId)

    fun longPressActionFor(buttonId: String): String =
        longPressActions[buttonId] ?: BrowserActionRegistry.defaultLongPressFor(buttonId)

    fun swipeUpActionFor(buttonId: String): String =
        if (BrowserActionRegistry.isSwipeUpLocked(buttonId)) {
            BrowserActionId.NONE.id
        } else {
            swipeUpActions[buttonId] ?: BrowserActionRegistry.defaultSwipeUpFor(buttonId)
        }

    fun displayModeFor(buttonId: String): NavItemDisplayMode =
        displayModes[buttonId] ?: BrowserActionRegistry.defaultDisplayModeFor(buttonId)

    fun encode(): String {
        val b = bottomBarIds.joinToString(",")
        val m = menuIds.joinToString(",")
        val sp = bottomBarIds.joinToString(",") { id ->
            "$id:${shortPressActionFor(id)}"
        }
        val lp = bottomBarIds.joinToString(",") { id ->
            "$id:${longPressActionFor(id)}"
        }
        // Always emit su= explicitly for every bottom bar button so clearing Home stays "home:none"
        val su = bottomBarIds.joinToString(",") { id ->
            "$id:${swipeUpActionFor(id)}"
        }
        val customDisplayModes = bottomBarIds.mapNotNull { id ->
            val mode = displayModeFor(id)
            if (mode != BrowserActionRegistry.defaultDisplayModeFor(id)) "$id:${mode.id}" else null
        }
        val ml = menuLeftIds.joinToString(",")
        val mr = menuRightIds.joinToString(",")
        return if (customDisplayModes.isEmpty()) {
            "v2|b=$b|m=$m|sp=$sp|lp=$lp|su=$su|ml=$ml|mr=$mr"
        } else {
            "v2|b=$b|m=$m|sp=$sp|lp=$lp|su=$su|dm=${customDisplayModes.joinToString(",")}|ml=$ml|mr=$mr"
        }
    }

    companion object {
        fun decode(
            raw: String?,
            actions: List<BrowserActionSpec> = BrowserActionRegistry.allActions,
        ): BrowserCustomLayoutConfig = decodeWithReport(raw, actions).config

        fun decodeWithReport(
            raw: String?,
            actions: List<BrowserActionSpec> = BrowserActionRegistry.allActions,
        ): SmartNavDecodeResult {
            val manager = BrowserCustomLayoutManager(actions)
            if (raw.isNullOrBlank()) {
                return SmartNavDecodeResult(config = manager.resetToDefaults())
            }

            val byId = actions.associateBy { it.id }
            val warnings = mutableListOf<String>()
            val trimmed = raw.trim()
            val isV2 = trimmed.startsWith("v2|")
            val isV1Keyed = trimmed.startsWith("v1|")

            var bottom: List<String>? = null
            var menu: List<String>? = null
            var menuLeft: List<String>? = null
            var menuRight: List<String>? = null
            val shortMap = LinkedHashMap<String, String>()
            val longMap = LinkedHashMap<String, String>()
            val swipeUpMap = LinkedHashMap<String, String>()
            var hasExplicitSwipeUp = false
            val displayModeMap = LinkedHashMap<String, NavItemDisplayMode>()
            var migratedFromLegacy = false

            if (isV2 || isV1Keyed) {
                if (isV1Keyed) {
                    migratedFromLegacy = true
                }
                trimmed.split("|").forEach { part ->
                    when {
                        part.startsWith("b=") -> {
                            val content = part.removePrefix("b=")
                            bottom = if (content.isBlank()) emptyList() else content.split(",").filter { it.isNotBlank() }
                        }
                        part.startsWith("m=") -> {
                            val content = part.removePrefix("m=")
                            menu = if (content.isBlank()) emptyList() else content.split(",").filter { it.isNotBlank() }
                        }
                        part.startsWith("ml=") -> {
                            val content = part.removePrefix("ml=")
                            menuLeft = if (content.isBlank()) emptyList() else content.split(",").filter { it.isNotBlank() }
                        }
                        part.startsWith("mr=") -> {
                            val content = part.removePrefix("mr=")
                            menuRight = if (content.isBlank()) emptyList() else content.split(",").filter { it.isNotBlank() }
                        }
                        part.startsWith("sp=") -> {
                            part.removePrefix("sp=").split(",").forEach { entry ->
                                val pair = entry.split(":")
                                if (pair.size == 2 && pair[0].isNotBlank() && pair[1].isNotBlank()) {
                                    shortMap[pair[0]] = pair[1]
                                }
                            }
                        }
                        part.startsWith("lp=") -> {
                            part.removePrefix("lp=").split(",").forEach { entry ->
                                val pair = entry.split(":")
                                if (pair.size == 2 && pair[0].isNotBlank() && pair[1].isNotBlank()) {
                                    longMap[pair[0]] = pair[1]
                                }
                            }
                        }
                        part.startsWith("su=") -> {
                            hasExplicitSwipeUp = true
                            part.removePrefix("su=").split(",").forEach { entry ->
                                val pair = entry.split(":")
                                if (pair.size == 2 && pair[0].isNotBlank() && pair[1].isNotBlank()) {
                                    swipeUpMap[pair[0]] = pair[1]
                                }
                            }
                        }
                        part.startsWith("dm=") -> {
                            part.removePrefix("dm=").split(",").forEach { entry ->
                                val pair = entry.split(":")
                                if (pair.size == 2 && pair[0].isNotBlank() && pair[1].isNotBlank()) {
                                    val mode = NavItemDisplayMode.fromId(pair[1])
                                    if (mode != BrowserActionRegistry.defaultDisplayModeFor(pair[0])) {
                                        displayModeMap[pair[0]] = mode
                                    }
                                }
                            }
                        }
                    }
                }
            } else if (trimmed.contains("|")) {
                // Legacy unversioned "bottom,ids|menu,ids" format
                migratedFromLegacy = true
                val sections = trimmed.split("|")
                bottom = sections.getOrNull(0)?.split(",")?.map { it.trim() }?.filter { it.isNotBlank() }
                menu = sections.getOrNull(1)?.split(",")?.map { it.trim() }?.filter { it.isNotBlank() }
            } else {
                warnings += "Unrecognized layout format; restored Smart Navigation defaults."
                return SmartNavDecodeResult(config = manager.resetToDefaults(), warnings = warnings)
            }

            // Previously Tabs defaulted to no swipe action. Migrate that saved value to
            // YouTube so existing installs receive the new default without resetting layout.
            if (hasExplicitSwipeUp &&
                swipeUpMap[BrowserActionId.TABS.id] == BrowserActionId.NONE.id &&
                BrowserActionId.YOUTUBE.id in byId
            ) {
                swipeUpMap[BrowserActionId.TABS.id] = BrowserActionId.YOUTUBE.id
                warnings += "Tabs swipe-up action migrated from None to YouTube."
            }

            val base = manager.resetToDefaults()
            val isUntouchedOldV2 = isV2 &&
                bottom != null &&
                BrowserActionRegistry.isUntouchedOldV2Default(
                    bottomBarIds = bottom!!,
                    shortPressActions = shortMap,
                    longPressActions = longMap,
                    displayModes = displayModeMap,
                )
            val resolvedBottom = when {
                bottom == null -> base.bottomBarIds
                isUntouchedOldV2 -> {
                    warnings += "Old default v2 layout migrated to new Smart Navigation defaults."
                    base.bottomBarIds
                }
                migratedFromLegacy && BrowserActionRegistry.isLegacyDefaultBottomBar(bottom) -> {
                    warnings += "Legacy default bottom bar migrated to 6-button Smart Navigation layout."
                    base.bottomBarIds
                }
                else -> bottom
            }
            val resolvedShortMap = if (isUntouchedOldV2) {
                LinkedHashMap(base.shortPressActions)
            } else {
                shortMap
            }
            val resolvedLongMap = if (isUntouchedOldV2) {
                LinkedHashMap(base.longPressActions)
            } else if (migratedFromLegacy && !isV1Keyed) {
                if (bottom != null && BrowserActionRegistry.isLegacyDefaultBottomBar(bottom)) {
                    LinkedHashMap(base.longPressActions)
                } else {
                    longMap
                }
            } else {
                longMap
            }
            val resolvedSwipeUpMap = if (!hasExplicitSwipeUp || isUntouchedOldV2) {
                LinkedHashMap(base.swipeUpActions)
            } else {
                swipeUpMap
            }
            val resolvedDisplayModeMap = if (isUntouchedOldV2) {
                LinkedHashMap()
            } else {
                displayModeMap
            }
            val resolvedMenu = menu ?: base.menuIds

            resolvedBottom.forEach { id ->
                val spec = byId[id]
                if (spec == null || !spec.isAvailable || !spec.supportsBottomBar) {
                    warnings += "Skipped unavailable bottom bar action: $id"
                }
            }
            resolvedMenu.forEach { id ->
                val spec = byId[id]
                if (spec == null || !spec.isAvailable || !spec.supportsMenu) {
                    warnings += "Skipped unavailable menu action: $id"
                }
            }
            resolvedShortMap.forEach { (btn, act) ->
                val spec = byId[act]
                if (spec == null || !spec.isAvailable || !spec.supportsShortPress) {
                    warnings += "Reset invalid short-press action '$act' on button '$btn'."
                }
            }
            resolvedLongMap.forEach { (btn, act) ->
                val spec = byId[act]
                if (spec == null || !spec.isAvailable || !spec.supportsLongPress) {
                    warnings += "Reset invalid long-press action '$act' on button '$btn'."
                }
            }
            resolvedSwipeUpMap.forEach { (btn, act) ->
                if (BrowserActionRegistry.isSwipeUpLocked(btn) && act != BrowserActionId.NONE.id) {
                    warnings += "Cleared locked swipe-up action '$act' on button '$btn'."
                } else {
                    val spec = byId[act]
                    if (spec == null || !spec.isAvailable || !spec.supportsSwipeUp) {
                        warnings += "Reset invalid swipe-up action '$act' on button '$btn'."
                    }
                }
            }

            if (migratedFromLegacy && warnings.none { it.contains("migrated") }) {
                warnings += "Legacy layout migrated with default Smart Press actions."
            }

            val sanitized = manager.sanitize(
                BrowserCustomLayoutConfig(
                    bottomBarIds = resolvedBottom,
                    menuIds = resolvedMenu,
                    shortPressActions = resolvedShortMap,
                    longPressActions = resolvedLongMap,
                    swipeUpActions = resolvedSwipeUpMap,
                    displayModes = resolvedDisplayModeMap,
                    // Legacy layouts stored one ordered list. Preserve it while adapting
                    // to the fixed two-card left dock; remaining actions move right.
                    menuLeftIds = menuLeft ?: resolvedMenu.take(2),
                    menuRightIds = menuRight ?: resolvedMenu.drop(2),
                ),
            )
            return SmartNavDecodeResult(
                config = sanitized,
                warnings = warnings,
                migratedFromLegacy = migratedFromLegacy || isUntouchedOldV2,
            )
        }
    }
}

class BrowserCustomLayoutManager(
    private val actions: List<BrowserActionSpec> = BrowserActionRegistry.allActions,
) {
    private val byId = actions.associateBy { it.id }

    fun resetToDefaults(): BrowserCustomLayoutConfig = sanitize(
        BrowserCustomLayoutConfig(
            bottomBarIds = BrowserActionRegistry.defaultBottomBarIds,
            menuIds = BrowserActionRegistry.defaultMenuIds,
            shortPressActions = BrowserActionRegistry.defaultShortPressActions,
            longPressActions = BrowserActionRegistry.defaultLongPressActions,
            swipeUpActions = BrowserActionRegistry.defaultSwipeUpActions,
            menuLeftIds = BrowserActionRegistry.defaultMenuLeftIds,
            menuRightIds = BrowserActionRegistry.defaultMenuRightIds,
        ),
    )

    fun sanitize(config: BrowserCustomLayoutConfig): BrowserCustomLayoutConfig {
        val lockedBottomIds = actions.filter { it.isAvailable && it.supportsBottomBar && it.lockedInBottomBar }.map { it.id }
        val lockedMenuIds = actions.filter { it.isAvailable && it.supportsMenu && it.lockedInMenu }.map { it.id }

        val cleanBottom = config.bottomBarIds
            .filter { id -> byId[id]?.let { it.isAvailable && it.supportsBottomBar } == true }
            .distinct()
            .toMutableList()
        lockedBottomIds.forEach { lockedId ->
            if (lockedId !in cleanBottom) {
                cleanBottom.add(lockedId)
            }
        }
        while (cleanBottom.size > BrowserActionRegistry.MAX_BOTTOM_BAR_BUTTONS) {
            val dropIdx = cleanBottom.indexOfLast { it !in lockedBottomIds }
            if (dropIdx >= 0) {
                cleanBottom.removeAt(dropIdx)
            } else {
                break
            }
        }

        val cleanMenu = config.menuIds
            .filter { id -> byId[id]?.let { it.isAvailable && it.supportsMenu } == true }
            .distinct()
            .toMutableList()
        lockedMenuIds.forEach { lockedId ->
            if (lockedId !in cleanMenu) {
                cleanMenu.add(lockedId)
            }
        }

        val cleanShort = LinkedHashMap<String, String>()
        val cleanLong = LinkedHashMap<String, String>()
        val cleanSwipeUp = LinkedHashMap<String, String>()
        cleanBottom.forEach { buttonId ->
            val shortCandidate = config.shortPressActions[buttonId]
                ?: BrowserActionRegistry.defaultShortPressFor(buttonId)
            val shortSpec = byId[shortCandidate]
            cleanShort[buttonId] = if (shortSpec != null && shortSpec.isAvailable && shortSpec.supportsShortPress) {
                shortSpec.id
            } else {
                buttonId
            }

            val longCandidate = config.longPressActions[buttonId]
                ?: BrowserActionRegistry.defaultLongPressFor(buttonId)
            val longSpec = byId[longCandidate]
            cleanLong[buttonId] = if (longSpec != null && longSpec.isAvailable && longSpec.supportsLongPress) {
                longSpec.id
            } else {
                val fallback = BrowserActionRegistry.defaultLongPressFor(buttonId)
                val fallbackSpec = byId[fallback]
                if (fallbackSpec != null && fallbackSpec.isAvailable && fallbackSpec.supportsLongPress) {
                    fallback
                } else {
                    BrowserActionId.NONE.id
                }
            }

            cleanSwipeUp[buttonId] = if (BrowserActionRegistry.isSwipeUpLocked(buttonId)) {
                BrowserActionId.NONE.id
            } else {
                val swipeCandidate = config.swipeUpActions[buttonId]
                    ?: BrowserActionRegistry.defaultSwipeUpFor(buttonId)
                val swipeSpec = byId[swipeCandidate]
                if (swipeSpec != null && swipeSpec.isAvailable && swipeSpec.supportsSwipeUp) {
                    swipeSpec.id
                } else {
                    BrowserActionId.NONE.id
                }
            }
        }

        val cleanDisplayModes = config.displayModes.filter { (id, mode) ->
            id in cleanBottom && mode != BrowserActionRegistry.defaultDisplayModeFor(id)
        }
        val isLegacyDefaultDock = cleanMenu == BrowserActionRegistry.defaultMenuIds &&
            config.menuLeftIds == BrowserActionRegistry.legacyDefaultMenuLeftIds &&
            config.menuRightIds == BrowserActionRegistry.legacyDefaultMenuRightIds
        val requestedLeft = if (isLegacyDefaultDock) {
            BrowserActionRegistry.defaultMenuLeftIds
        } else {
            config.menuLeftIds.filter { it in cleanMenu }.distinct()
        }
        val requestedRight = if (isLegacyDefaultDock) {
            BrowserActionRegistry.defaultMenuRightIds
        } else {
            config.menuRightIds.filter { it in cleanMenu && it !in requestedLeft }.distinct()
        }
        val cleanMenuLeft = requestedLeft.take(2).toMutableList()
        // Preserve overflow from older left docks by moving it to the right before
        // existing right-dock entries; no saved action is discarded.
        val cleanMenuRight = (requestedLeft.drop(2) + requestedRight +
            cleanMenu.filter { it !in requestedLeft && it !in requestedRight })
            .filter { it !in cleanMenuLeft }
            .distinct()
            .toMutableList()
        while (cleanMenuLeft.size < 2 && cleanMenuRight.isNotEmpty()) {
            cleanMenuLeft += cleanMenuRight.removeAt(0)
        }
        return BrowserCustomLayoutConfig(
            bottomBarIds = cleanBottom,
            menuIds = cleanMenu,
            shortPressActions = cleanShort,
            longPressActions = cleanLong,
            swipeUpActions = cleanSwipeUp,
            displayModes = cleanDisplayModes,
            menuLeftIds = cleanMenuLeft,
            menuRightIds = cleanMenuRight,
        )
    }

    fun setDisplayMode(
        config: BrowserCustomLayoutConfig,
        buttonId: String,
        mode: NavItemDisplayMode,
    ): BrowserCustomLayoutConfig {
        if (buttonId !in config.bottomBarIds) return sanitize(config)
        val updatedModes = if (mode == BrowserActionRegistry.defaultDisplayModeFor(buttonId)) {
            config.displayModes - buttonId
        } else {
            config.displayModes + (buttonId to mode)
        }
        return sanitize(config.copy(displayModes = updatedModes))
    }

    fun availableForBottomBar(config: BrowserCustomLayoutConfig): List<BrowserActionSpec> {
        val active = config.bottomBarIds.toSet()
        return actions.filter { it.isAvailable && it.supportsBottomBar && it.id !in active }
    }

    fun availableForMenu(config: BrowserCustomLayoutConfig): List<BrowserActionSpec> {
        val active = config.menuIds.toSet()
        return actions.filter { it.isAvailable && it.supportsMenu && it.id !in active }
    }

    fun availableShortPressActions(): List<BrowserActionSpec> =
        BrowserActionRegistry.shortPressCandidates(actions)

    fun availableLongPressActions(): List<BrowserActionSpec> =
        BrowserActionRegistry.longPressCandidates(actions)

    fun availableSwipeUpActions(): List<BrowserActionSpec> =
        BrowserActionRegistry.swipeUpCandidates(actions)

    fun setShortPressAction(
        config: BrowserCustomLayoutConfig,
        buttonId: String,
        actionId: String,
    ): BrowserCustomLayoutConfig {
        val spec = byId[actionId] ?: return sanitize(config)
        if (!spec.isAvailable || !spec.supportsShortPress || buttonId !in config.bottomBarIds) {
            return sanitize(config)
        }
        return sanitize(config.copy(shortPressActions = config.shortPressActions + (buttonId to actionId)))
    }

    fun setLongPressAction(
        config: BrowserCustomLayoutConfig,
        buttonId: String,
        actionId: String,
    ): BrowserCustomLayoutConfig {
        val spec = byId[actionId] ?: return sanitize(config)
        if (!spec.isAvailable || !spec.supportsLongPress || buttonId !in config.bottomBarIds) {
            return sanitize(config)
        }
        return sanitize(config.copy(longPressActions = config.longPressActions + (buttonId to actionId)))
    }

    fun setSwipeUpAction(
        config: BrowserCustomLayoutConfig,
        buttonId: String,
        actionId: String,
    ): BrowserCustomLayoutConfig {
        if (BrowserActionRegistry.isSwipeUpLocked(buttonId) || buttonId !in config.bottomBarIds) {
            return sanitize(config)
        }
        val spec = byId[actionId] ?: return sanitize(config)
        if (!spec.isAvailable || !spec.supportsSwipeUp) {
            return sanitize(config)
        }
        return sanitize(config.copy(swipeUpActions = config.swipeUpActions + (buttonId to actionId)))
    }

    fun canAddToBottomBar(config: BrowserCustomLayoutConfig, actionId: String): Boolean {
        val spec = byId[actionId] ?: return false
        return spec.isAvailable &&
            spec.supportsBottomBar &&
            actionId !in config.bottomBarIds &&
            config.bottomBarIds.size < BrowserActionRegistry.MAX_BOTTOM_BAR_BUTTONS
    }

    fun addToBottomBar(config: BrowserCustomLayoutConfig, actionId: String): BrowserCustomLayoutConfig {
        if (!canAddToBottomBar(config, actionId)) return sanitize(config)
        return sanitize(
            config.copy(
                bottomBarIds = config.bottomBarIds + actionId,
                shortPressActions = config.shortPressActions + (actionId to BrowserActionRegistry.defaultShortPressFor(actionId)),
                longPressActions = config.longPressActions + (actionId to BrowserActionRegistry.defaultLongPressFor(actionId)),
                swipeUpActions = config.swipeUpActions + (actionId to BrowserActionRegistry.defaultSwipeUpFor(actionId)),
            ),
        )
    }

    fun removeFromBottomBar(config: BrowserCustomLayoutConfig, actionId: String): BrowserCustomLayoutConfig {
        if (byId[actionId]?.lockedInBottomBar == true) return sanitize(config)
        return sanitize(
            config.copy(
                bottomBarIds = config.bottomBarIds.filterNot { it == actionId },
                shortPressActions = config.shortPressActions - actionId,
                longPressActions = config.longPressActions - actionId,
                swipeUpActions = config.swipeUpActions - actionId,
            ),
        )
    }

    fun reorderBottomBar(
        config: BrowserCustomLayoutConfig,
        fromIndex: Int,
        toIndex: Int,
    ): BrowserCustomLayoutConfig {
        val list = config.bottomBarIds.toMutableList()
        if (fromIndex !in list.indices || toIndex !in list.indices || fromIndex == toIndex) {
            return sanitize(config)
        }
        val item = list.removeAt(fromIndex)
        list.add(toIndex, item)
        return sanitize(config.copy(bottomBarIds = list))
    }

    /**
     * Assigns [actionId] to ([row], [columnIndex]) enforcing every bottom bar constraint:
     * - TAP row: max 6, no duplicates, supportsBottomBar.
     * - SWIPE_UP row: column must hold a button, blocked on Media button, duplicates allowed.
     * - LONG_PRESS row: column must hold a button, duplicates allowed.
     */
    fun assignSlot(
        config: BrowserCustomLayoutConfig,
        row: LayoutGestureRow,
        columnIndex: Int,
        actionId: String,
    ): BrowserCustomLayoutConfig {
        val clean = sanitize(config)
        if (columnIndex !in 0 until BrowserActionRegistry.MAX_BOTTOM_BAR_BUTTONS) return clean
        if (actionId == BrowserActionId.NONE.id) {
            return clearSlot(clean, row, columnIndex)
        }
        val spec = byId[actionId] ?: return clean
        if (!spec.isAvailable) return clean

        return when (row) {
            LayoutGestureRow.TAP -> {
                if (!spec.supportsBottomBar) return clean
                val list = clean.bottomBarIds.toMutableList()
                val existingIdx = list.indexOf(actionId)
                if (existingIdx >= 0) {
                    // Already on the bar — swap positions only if targeting an occupied slot
                    if (columnIndex in list.indices && existingIdx != columnIndex) {
                        return swapSlots(clean, LayoutGestureRow.TAP, existingIdx, columnIndex)
                    }
                    return clean
                }
                if (columnIndex in list.indices) {
                    val replacedId = list[columnIndex]
                    if (byId[replacedId]?.lockedInBottomBar == true) return clean
                    list[columnIndex] = actionId
                    sanitize(
                        clean.copy(
                            bottomBarIds = list,
                            shortPressActions = (clean.shortPressActions - replacedId) +
                                (actionId to BrowserActionRegistry.defaultShortPressFor(actionId)),
                            longPressActions = (clean.longPressActions - replacedId) +
                                (actionId to BrowserActionRegistry.defaultLongPressFor(actionId)),
                            swipeUpActions = (clean.swipeUpActions - replacedId) +
                                (actionId to BrowserActionRegistry.defaultSwipeUpFor(actionId)),
                        ),
                    )
                } else {
                    addToBottomBar(clean, actionId)
                }
            }

            LayoutGestureRow.SWIPE_UP -> {
                val buttonId = clean.bottomBarIds.getOrNull(columnIndex) ?: return clean
                if (BrowserActionRegistry.isSwipeUpLocked(buttonId)) return clean
                setSwipeUpAction(clean, buttonId, actionId)
            }

            LayoutGestureRow.LONG_PRESS -> {
                val buttonId = clean.bottomBarIds.getOrNull(columnIndex) ?: return clean
                setLongPressAction(clean, buttonId, actionId)
            }
        }
    }

    /**
     * Swaps two columns within the same [row].
     * - TAP row swaps the buttons themselves, carrying both swipe-up and long-press assignments with them.
     * - SWIPE_UP / LONG_PRESS rows swap only the gesture assignment IDs between the two columns.
     */
    fun swapSlots(
        config: BrowserCustomLayoutConfig,
        row: LayoutGestureRow,
        fromColumn: Int,
        toColumn: Int,
    ): BrowserCustomLayoutConfig {
        val clean = sanitize(config)
        if (fromColumn == toColumn) return clean
        if (fromColumn !in clean.bottomBarIds.indices || toColumn !in clean.bottomBarIds.indices) {
            return clean
        }
        return when (row) {
            LayoutGestureRow.TAP -> {
                val list = clean.bottomBarIds.toMutableList()
                val tmp = list[fromColumn]
                list[fromColumn] = list[toColumn]
                list[toColumn] = tmp
                sanitize(clean.copy(bottomBarIds = list))
            }

            LayoutGestureRow.SWIPE_UP -> {
                val fromBtn = clean.bottomBarIds[fromColumn]
                val toBtn = clean.bottomBarIds[toColumn]
                if (BrowserActionRegistry.isSwipeUpLocked(fromBtn) ||
                    BrowserActionRegistry.isSwipeUpLocked(toBtn)
                ) {
                    return clean
                }
                val fromAct = clean.swipeUpActionFor(fromBtn)
                val toAct = clean.swipeUpActionFor(toBtn)
                sanitize(
                    clean.copy(
                        swipeUpActions = clean.swipeUpActions +
                            (fromBtn to toAct) +
                            (toBtn to fromAct),
                    ),
                )
            }

            LayoutGestureRow.LONG_PRESS -> {
                val fromBtn = clean.bottomBarIds[fromColumn]
                val toBtn = clean.bottomBarIds[toColumn]
                val fromAct = clean.longPressActionFor(fromBtn)
                val toAct = clean.longPressActionFor(toBtn)
                sanitize(
                    clean.copy(
                        longPressActions = clean.longPressActions +
                            (fromBtn to toAct) +
                            (toBtn to fromAct),
                    ),
                )
            }
        }
    }

    /**
     * Clears a slot:
     * - TAP row removes the button and both its swipe-up & long-press assignments.
     * - SWIPE_UP / LONG_PRESS rows explicitly store NONE (blocked for Media swipe-up).
     */
    fun clearSlot(
        config: BrowserCustomLayoutConfig,
        row: LayoutGestureRow,
        columnIndex: Int,
    ): BrowserCustomLayoutConfig {
        val clean = sanitize(config)
        val buttonId = clean.bottomBarIds.getOrNull(columnIndex) ?: return clean
        return when (row) {
            LayoutGestureRow.TAP -> removeFromBottomBar(clean, buttonId)
            LayoutGestureRow.SWIPE_UP -> {
                if (BrowserActionRegistry.isSwipeUpLocked(buttonId)) return clean
                setSwipeUpAction(clean, buttonId, BrowserActionId.NONE.id)
            }
            LayoutGestureRow.LONG_PRESS -> setLongPressAction(clean, buttonId, BrowserActionId.NONE.id)
        }
    }

    fun addToMenu(config: BrowserCustomLayoutConfig, actionId: String): BrowserCustomLayoutConfig {
        val spec = byId[actionId] ?: return sanitize(config)
        if (!spec.isAvailable || !spec.supportsMenu || actionId in config.menuIds) return sanitize(config)
        return sanitize(config.copy(menuIds = config.menuIds + actionId, menuRightIds = config.menuRightIds + actionId))
    }

    fun removeFromMenu(config: BrowserCustomLayoutConfig, actionId: String): BrowserCustomLayoutConfig {
        if (byId[actionId]?.lockedInMenu == true) return sanitize(config)
        return sanitize(
            config.copy(
                menuIds = config.menuIds.filterNot { it == actionId },
                menuLeftIds = config.menuLeftIds.filterNot { it == actionId },
                menuRightIds = config.menuRightIds.filterNot { it == actionId },
            ),
        )
    }

    fun reorderMenuDock(
        config: BrowserCustomLayoutConfig,
        leftSide: Boolean,
        fromIndex: Int,
        toIndex: Int,
    ): BrowserCustomLayoutConfig {
        val source = (if (leftSide) config.menuLeftIds else config.menuRightIds).toMutableList()
        if (fromIndex !in source.indices || toIndex !in source.indices || fromIndex == toIndex) return sanitize(config)
        val item = source.removeAt(fromIndex)
        source.add(toIndex, item)
        val left = if (leftSide) source else config.menuLeftIds
        val right = if (leftSide) config.menuRightIds else source
        return sanitize(config.copy(menuLeftIds = left, menuRightIds = right))
    }

    fun moveMenuActionToDock(
        config: BrowserCustomLayoutConfig,
        actionId: String,
        leftSide: Boolean,
    ): BrowserCustomLayoutConfig {
        if (actionId !in config.menuIds) return sanitize(config)
        val left = config.menuLeftIds.filterNot { it == actionId }.toMutableList()
        val right = config.menuRightIds.filterNot { it == actionId }.toMutableList()
        if (leftSide) {
            if (left.size >= 2) {
                val displaced = left.removeAt(left.lastIndex)
                right.add(0, displaced)
            }
            left += actionId
        } else {
            right += actionId
        }
        return sanitize(config.copy(menuLeftIds = left, menuRightIds = right))
    }

    fun reorderMenu(
        config: BrowserCustomLayoutConfig,
        fromIndex: Int,
        toIndex: Int,
    ): BrowserCustomLayoutConfig {
        val list = config.menuIds.toMutableList()
        if (fromIndex !in list.indices || toIndex !in list.indices || fromIndex == toIndex) {
            return sanitize(config)
        }
        val item = list.removeAt(fromIndex)
        list.add(toIndex, item)
        val leftIds = list.filter { it in config.menuLeftIds }
        val rightIds = list.filter { it in config.menuRightIds }
        return sanitize(
            config.copy(
                menuIds = leftIds + rightIds,
                menuLeftIds = leftIds,
                menuRightIds = rightIds,
            ),
        )
    }
}
