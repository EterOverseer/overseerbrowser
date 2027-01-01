package com.example.browser

enum class OrbitIconMotion {
    SPIN,
    DROP,
    WIGGLE,
    POP,
}

/**
 * Single mapping from action id to tap icon motion; unknown/new actions default to POP.
 */
fun orbitIconMotionFor(actionId: String): OrbitIconMotion = when (BrowserActionId.fromId(actionId)) {
    BrowserActionId.SETTINGS,
    BrowserActionId.HISTORY,
    -> OrbitIconMotion.SPIN

    BrowserActionId.DOWNLOADS,
    BrowserActionId.BOOKMARKS,
    -> OrbitIconMotion.DROP

    BrowserActionId.EXTENSIONS -> OrbitIconMotion.WIGGLE

    else -> OrbitIconMotion.POP
}

data class MenuDiscoveryResult(
    val effectiveMenuIds: List<String>,
    val updatedKnownMenuIds: Set<String>,
    val newlyAddedIds: Set<String>,
    val shouldPersist: Boolean,
)

data class DownloadsBadgeSummary(
    val activeCount: Int = 0,
    val aggregateProgressFraction: Float? = null,
)

object MenuActionDiscovery {
    val HERO_ACTION_ID: String = BrowserActionId.SAVE_MANGA.id
    val TOGGLE_ACTION_IDS: Set<String> = setOf(
        BrowserActionId.ADBLOCK.id,
        BrowserActionId.DESKTOP_MODE.id,
    )

    /**
     * Discovers newly registered `supportsMenu = true` actions without ever re-adding
     * an action that the user previously knew about and removed in Custom Layout.
     *
     * On first run ([knownMenuIds] is empty), seeds [updatedKnownMenuIds] with all
     * currently registered menu action ids with zero badges and zero layout edits.
     */
    fun resolve(
        registeredMenuIds: List<String>,
        knownMenuIds: Set<String>,
        currentMenuIds: List<String>,
    ): MenuDiscoveryResult {
        val registeredSet = registeredMenuIds.toSet()
        if (knownMenuIds.isEmpty()) {
            return MenuDiscoveryResult(
                effectiveMenuIds = currentMenuIds,
                updatedKnownMenuIds = registeredSet,
                newlyAddedIds = emptySet(),
                shouldPersist = registeredSet.isNotEmpty(),
            )
        }

        val newlyDiscovered = registeredMenuIds.filter { it !in knownMenuIds }
        if (newlyDiscovered.isEmpty()) {
            return MenuDiscoveryResult(
                effectiveMenuIds = currentMenuIds,
                updatedKnownMenuIds = knownMenuIds,
                newlyAddedIds = emptySet(),
                shouldPersist = false,
            )
        }

        val existingSet = currentMenuIds.toSet()
        val appended = newlyDiscovered.filter { it !in existingSet }
        return MenuDiscoveryResult(
            effectiveMenuIds = currentMenuIds + appended,
            updatedKnownMenuIds = knownMenuIds + newlyDiscovered,
            newlyAddedIds = appended.toSet(),
            shouldPersist = true,
        )
    }

    /**
     * Reorders only the grid items of `menuIds`, keeping hero and toggle presence
     * and relative anchors intact.
     */
    fun applyGridOrder(
        currentMenuIds: List<String>,
        reorderedGridIds: List<String>,
    ): List<String> {
        val specialSet = TOGGLE_ACTION_IDS + HERO_ACTION_ID
        val currentGridIds = currentMenuIds.filter { it !in specialSet }
        val allowedSet = currentGridIds.toSet()
        val cleanReordered = reorderedGridIds
            .filter { it in allowedSet }
            .distinct()
            .toMutableList()
        currentGridIds.forEach { id ->
            if (id !in cleanReordered) cleanReordered.add(id)
        }

        var cursor = 0
        return currentMenuIds.map { id ->
            if (id in specialSet) {
                id
            } else {
                cleanReordered[cursor++]
            }
        }
    }

    /**
     * Computes live Downloads badge count and aggregate progress fraction from real
     * DownloadItemUi entries. Returns null progress when total byte size is unknown.
     */
    fun computeDownloadsSummary(downloads: List<DownloadItemUi>): DownloadsBadgeSummary {
        val active = downloads.filter {
            it.status == DownloadStatus.PENDING || it.status == DownloadStatus.RUNNING
        }
        if (active.isEmpty()) return DownloadsBadgeSummary()

        val totalBytes = active.sumOf { if (it.totalBytes > 0L) it.totalBytes else 0L }
        val hasAllTotals = active.all { it.totalBytes > 0L }
        val fraction = if (hasAllTotals && totalBytes > 0L) {
            val doneBytes = active.sumOf { it.downloadedBytes.coerceIn(0L, it.totalBytes) }
            (doneBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
        } else {
            val percents = active.mapNotNull { it.progressPercent }
            if (percents.size == active.size) {
                (percents.average().toFloat() / 100f).coerceIn(0f, 1f)
            } else {
                null
            }
        }
        return DownloadsBadgeSummary(
            activeCount = active.size,
            aggregateProgressFraction = fraction,
        )
    }

    fun encodeIdSet(ids: Set<String>): String =
        ids.asSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .sorted()
            .joinToString(",")

    fun decodeIdSet(raw: String?): Set<String> {
        if (raw.isNullOrBlank()) return emptySet()
        return raw.split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toSet()
    }
}
