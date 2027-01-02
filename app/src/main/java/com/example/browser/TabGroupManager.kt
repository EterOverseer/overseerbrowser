package com.example.browser

import com.example.data.db.TabEntity
import com.example.data.db.TabGroupEntity

data class TabWorkspaceState(
    val tabs: List<TabEntity>,
    val groups: List<TabGroupEntity>,
)

sealed interface TabStripEntry {
    val stableKey: String

    data class StandaloneTab(
        val tab: TabEntity,
    ) : TabStripEntry {
        override val stableKey: String = "tab_${tab.id}"
    }

    data class GroupChip(
        val group: TabGroupEntity,
        val tabs: List<TabEntity>,
        val containsActiveTab: Boolean,
    ) : TabStripEntry {
        override val stableKey: String = "group_${group.id}"
    }

    data class GroupedChildTab(
        val tab: TabEntity,
        val group: TabGroupEntity,
    ) : TabStripEntry {
        override val stableKey: String = "child_tab_${tab.id}"
    }
}

sealed interface TabSheetEntry {
    val stableKey: String

    data class StandaloneTab(
        val tab: TabEntity,
    ) : TabSheetEntry {
        override val stableKey: String = "sheet_tab_${tab.id}"
    }

    data class GroupSection(
        val group: TabGroupEntity,
        val tabs: List<TabEntity>,
        val containsActiveTab: Boolean,
    ) : TabSheetEntry {
        override val stableKey: String = "sheet_group_${group.id}"
    }
}

sealed interface TabStripDropAction {
    data class ReorderBeforeIndex(val flatTabIndex: Int, val keepGroupId: Long? = null) : TabStripDropAction
    data class DropOntoTab(val targetTabId: Long) : TabStripDropAction
    data class DropOntoGroup(val targetGroupId: Long) : TabStripDropAction
    data class MoveGroupBeforeIndex(val groupId: Long, val flatTabIndex: Int) : TabStripDropAction
}

enum class GroupManagementExitAction {
    SHOW_CONFIRMATION,
    EXIT_IMMEDIATELY,
}

data class GroupOrganizerDraft(
    val tabs: List<TabEntity>,
    val groups: List<TabGroupEntity>,
) {
    fun createGroup(
        title: String,
        newGroupIdProvider: () -> Long = {
            (groups.maxOfOrNull { it.id } ?: 0L).coerceAtLeast(System.currentTimeMillis() - 1L) + 1L
        },
    ): GroupOrganizerDraft {
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) return this
        val nextPos = (groups.maxOfOrNull { it.position } ?: -1) + 1
        val created = TabGroupEntity(
            id = newGroupIdProvider(),
            title = cleanTitle,
            isExpanded = true,
            position = nextPos,
        )
        return copy(groups = groups + created)
    }

    fun renameGroup(groupId: Long, newTitle: String): GroupOrganizerDraft {
        val cleanTitle = newTitle.trim()
        if (cleanTitle.isEmpty()) return this
        return copy(
            groups = groups.map { if (it.id == groupId) it.copy(title = cleanTitle) else it },
        )
    }

    fun assignTabToGroup(tabId: Long, targetGroupId: Long?): GroupOrganizerDraft {
        if (targetGroupId != null && groups.none { it.id == targetGroupId }) return this
        return copy(
            tabs = tabs.map { if (it.id == tabId) it.copy(groupId = targetGroupId) else it },
        )
    }

    fun ungroup(groupId: Long): GroupOrganizerDraft {
        return copy(
            tabs = tabs.map { if (it.groupId == groupId) it.copy(groupId = null) else it },
            groups = groups.filterNot { it.id == groupId },
        )
    }

    fun buildCommitState(): TabWorkspaceState = TabGroupManager.normalize(tabs, groups)

    fun hasChangesComparedTo(original: TabWorkspaceState): Boolean {
        val normOrig = TabGroupManager.normalize(original.tabs, original.groups)
        val normDraft = buildCommitState()
        return normOrig != normDraft || groups.size != normOrig.groups.size || groups != normOrig.groups
    }
}

object TabGroupManager {

    /**
     * Returns only tabs and groups belonging to [isIncognito].
     */
    fun filterForMode(
        workspace: TabWorkspaceState,
        isIncognito: Boolean,
    ): TabWorkspaceState {
        val modeTabs = workspace.tabs.filter { it.isIncognito == isIncognito }
        val modeGroups = workspace.groups.filter { it.isIncognito == isIncognito }
        return normalize(modeTabs, modeGroups)
    }

    /**
     * Ensures:
     * - Groups with 0 tabs are removed.
     * - Tabs never attach to a group from the opposite incognito mode.
     * - Tabs inside a group are contiguous at the position of their earliest member.
     * - Tab positions are contiguous 0..n-1 and group positions match their first child.
     */
    fun normalize(
        tabs: List<TabEntity>,
        groups: List<TabGroupEntity>,
    ): TabWorkspaceState {
        val sortedTabs = tabs.sortedWith(compareBy<TabEntity> { it.position }.thenBy { it.id })
        val groupsById = groups.associateBy { it.id }
        val sanitizedTabs = sortedTabs.map { tab ->
            val group = tab.groupId?.let { groupsById[it] }
            if (tab.groupId != null && (group == null || group.isIncognito != tab.isIncognito)) {
                tab.copy(groupId = null)
            } else {
                tab
            }
        }

        val tabsByGroup = sanitizedTabs
            .filter { it.groupId != null }
            .groupBy { it.groupId!! }

        val emittedGroups = mutableSetOf<Long>()
        val orderedTabs = mutableListOf<TabEntity>()

        sanitizedTabs.forEach { tab ->
            val gid = tab.groupId
            if (gid == null) {
                orderedTabs.add(tab)
            } else if (emittedGroups.add(gid)) {
                orderedTabs.addAll(tabsByGroup[gid].orEmpty())
            }
        }

        val normalizedTabs = orderedTabs.mapIndexed { idx, tab ->
            if (tab.position == idx) tab else tab.copy(position = idx)
        }

        val groupFirstIndex = mutableMapOf<Long, Int>()
        normalizedTabs.forEachIndexed { idx, tab ->
            val gid = tab.groupId
            if (gid != null && gid !in groupFirstIndex) {
                groupFirstIndex[gid] = idx
            }
        }

        val normalizedGroups = groups
            .filter { it.id in groupFirstIndex }
            .map { grp -> grp.copy(position = groupFirstIndex[grp.id] ?: grp.position) }
            .sortedBy { it.position }

        return TabWorkspaceState(
            tabs = normalizedTabs,
            groups = normalizedGroups,
        )
    }

    fun buildStripEntries(
        state: TabWorkspaceState,
        activeTabId: Long,
    ): List<TabStripEntry> {
        val normalized = normalize(state.tabs, state.groups)
        val groupMap = normalized.groups.associateBy { it.id }
        val tabsByGroup = normalized.tabs
            .filter { it.groupId != null }
            .groupBy { it.groupId!! }
        val emittedGroups = mutableSetOf<Long>()
        val entries = mutableListOf<TabStripEntry>()

        normalized.tabs.forEach { tab ->
            val gid = tab.groupId
            val group = if (gid != null) groupMap[gid] else null
            if (group == null) {
                entries.add(TabStripEntry.StandaloneTab(tab))
            } else if (emittedGroups.add(group.id)) {
                val members = tabsByGroup[group.id].orEmpty()
                entries.add(
                    TabStripEntry.GroupChip(
                        group = group,
                        tabs = members,
                        containsActiveTab = members.any { it.id == activeTabId },
                    ),
                )
                if (group.isExpanded) {
                    members.forEach { member ->
                        entries.add(TabStripEntry.GroupedChildTab(tab = member, group = group))
                    }
                }
            }
        }
        return entries
    }

    /**
     * Resolves a tab to its item in the top LazyRow. Expanded group children are
     * represented by their GroupChip because child rows are rendered separately.
     */
    fun indexOfPrimaryStripEntryForTab(entries: List<TabStripEntry>, tabId: Long): Int {
        var primaryIndex = 0
        entries.forEach { entry ->
            if (entry is TabStripEntry.GroupedChildTab) return@forEach
            val matches = when (entry) {
                is TabStripEntry.StandaloneTab -> entry.tab.id == tabId
                is TabStripEntry.GroupChip -> entry.tabs.any { it.id == tabId }
                is TabStripEntry.GroupedChildTab -> false
            }
            if (matches) return primaryIndex
            primaryIndex++
        }
        return -1
    }

    /** Immediate right neighbour after a close; falls back to the left at the end. */
    fun nextTabIdAfterClose(remainingTabs: List<TabEntity>, closedTabIndexBeforeClose: Int): Long? {
        return remainingTabs.getOrNull(closedTabIndexBeforeClose)?.id
            ?: remainingTabs.getOrNull(closedTabIndexBeforeClose - 1)?.id
            ?: remainingTabs.firstOrNull()?.id
    }

    fun buildSheetEntries(
        state: TabWorkspaceState,
        activeTabId: Long,
    ): List<TabSheetEntry> {
        val normalized = normalize(state.tabs, state.groups)
        val groupMap = normalized.groups.associateBy { it.id }
        val tabsByGroup = normalized.tabs
            .filter { it.groupId != null }
            .groupBy { it.groupId!! }
        val emittedGroups = mutableSetOf<Long>()
        val entries = mutableListOf<TabSheetEntry>()

        normalized.tabs.forEach { tab ->
            val gid = tab.groupId
            val group = if (gid != null) groupMap[gid] else null
            if (group == null) {
                entries.add(TabSheetEntry.StandaloneTab(tab))
            } else if (emittedGroups.add(group.id)) {
                val members = tabsByGroup[group.id].orEmpty()
                entries.add(
                    TabSheetEntry.GroupSection(
                        group = group,
                        tabs = members,
                        containsActiveTab = members.any { it.id == activeTabId },
                    ),
                )
            }
        }
        return entries
    }

    fun applyStripDrop(
        state: TabWorkspaceState,
        draggedTabId: Long,
        action: TabStripDropAction,
        defaultGroupNameProvider: (Int) -> String = { n -> "กลุ่ม $n" },
        newGroupIdProvider: () -> Long = {
            (state.groups.maxOfOrNull { it.id } ?: 0L).coerceAtLeast(System.currentTimeMillis() - 1L) + 1L
        },
    ): TabWorkspaceState {
        return when (action) {
            is TabStripDropAction.DropOntoTab -> groupTabsOnDrop(
                state = state,
                draggedTabId = draggedTabId,
                targetTabId = action.targetTabId,
                defaultGroupNameProvider = defaultGroupNameProvider,
                newGroupIdProvider = newGroupIdProvider,
            )

            is TabStripDropAction.DropOntoGroup -> addTabToGroup(
                state = state,
                draggedTabId = draggedTabId,
                targetGroupId = action.targetGroupId,
            )

            is TabStripDropAction.ReorderBeforeIndex -> reorderTab(
                state = state,
                draggedTabId = draggedTabId,
                targetFlatIndex = action.flatTabIndex,
                targetGroupId = action.keepGroupId,
            )

            is TabStripDropAction.MoveGroupBeforeIndex -> moveGroupBeforeIndex(
                state = state,
                groupId = action.groupId,
                targetFlatIndex = action.flatTabIndex,
            )
        }
    }

    /**
     * Reorders [draggedTabId] to [targetFlatIndex] in the normalized tab list.
     * If [targetGroupId] is null and the dragged tab belonged to a group, dragging it out removes it from that group.
     */
    fun reorderTab(
        state: TabWorkspaceState,
        draggedTabId: Long,
        targetFlatIndex: Int,
        targetGroupId: Long? = null,
    ): TabWorkspaceState {
        val normalized = normalize(state.tabs, state.groups)
        val currentIdx = normalized.tabs.indexOfFirst { it.id == draggedTabId }
        if (currentIdx < 0) return normalized

        val list = normalized.tabs.toMutableList()
        val dragged = list.removeAt(currentIdx).copy(groupId = targetGroupId)
        val adjustedTarget = if (targetFlatIndex > currentIdx) {
            (targetFlatIndex - 1).coerceIn(0, list.size)
        } else {
            targetFlatIndex.coerceIn(0, list.size)
        }
        list.add(adjustedTarget, dragged)
        // normalize() sorts by persisted position first; rewrite positions to preserve
        // the newly requested visual order before normalization.
        val reordered = list.mapIndexed { index, tab -> tab.copy(position = index) }
        return normalize(reordered, normalized.groups)
    }

    /**
     * Moves all tabs in a group as one contiguous block. The target index is an
     * insertion boundary in the original normalized tab list, before removal.
     */
    fun moveGroupBeforeIndex(
        state: TabWorkspaceState,
        groupId: Long,
        targetFlatIndex: Int,
    ): TabWorkspaceState {
        val normalized = normalize(state.tabs, state.groups)
        if (normalized.groups.none { it.id == groupId }) return normalized
        val members = normalized.tabs.filter { it.groupId == groupId }
        if (members.isEmpty()) return normalized
        val sourceIndex = normalized.tabs.indexOfFirst { it.groupId == groupId }
        if (sourceIndex < 0) return normalized

        val remaining = normalized.tabs.filterNot { it.groupId == groupId }.toMutableList()
        val adjustedTarget = (if (targetFlatIndex > sourceIndex) {
            targetFlatIndex - members.size
        } else {
            targetFlatIndex
        }).coerceIn(0, remaining.size)
        remaining.addAll(adjustedTarget, members)
        // normalize() sorts by position, so persist the new list order before calling it.
        val reordered = remaining.mapIndexed { index, tab -> tab.copy(position = index) }
        return normalize(reordered, normalized.groups)
    }

    /**
     * Drops [draggedTabId] onto [targetTabId].
     * - If [targetTabId] is already in a group, joins that group.
     * - Otherwise creates a new group containing both tabs in place.
     */
    fun groupTabsOnDrop(
        state: TabWorkspaceState,
        draggedTabId: Long,
        targetTabId: Long,
        defaultGroupNameProvider: (Int) -> String = { n -> "กลุ่ม $n" },
        newGroupIdProvider: () -> Long = {
            (state.groups.maxOfOrNull { it.id } ?: 0L).coerceAtLeast(System.currentTimeMillis() - 1L) + 1L
        },
    ): TabWorkspaceState {
        val normalized = normalize(state.tabs, state.groups)
        if (draggedTabId == targetTabId) return normalized
        val targetTab = normalized.tabs.firstOrNull { it.id == targetTabId } ?: return normalized
        val draggedTab = normalized.tabs.firstOrNull { it.id == draggedTabId } ?: return normalized

        val existingTargetGroupId = targetTab.groupId
        if (existingTargetGroupId != null) {
            return addTabToGroup(normalized, draggedTabId, existingTargetGroupId)
        }

        val nextNumber = normalized.groups.size + 1
        val newGroupId = newGroupIdProvider()
        val newGroup = TabGroupEntity(
            id = newGroupId,
            title = defaultGroupNameProvider(nextNumber),
            isExpanded = true,
            position = targetTab.position,
        )

        val remaining = normalized.tabs.filterNot { it.id == draggedTabId }.toMutableList()
        val targetIdx = remaining.indexOfFirst { it.id == targetTabId }
        if (targetIdx < 0) return normalized

        remaining[targetIdx] = targetTab.copy(groupId = newGroupId)
        remaining.add(targetIdx + 1, draggedTab.copy(groupId = newGroupId))

        return normalize(
            tabs = remaining,
            groups = normalized.groups + newGroup,
        )
    }

    fun addTabToGroup(
        state: TabWorkspaceState,
        draggedTabId: Long,
        targetGroupId: Long,
    ): TabWorkspaceState {
        val normalized = normalize(state.tabs, state.groups)
        if (normalized.groups.none { it.id == targetGroupId }) return normalized
        val dragged = normalized.tabs.firstOrNull { it.id == draggedTabId } ?: return normalized
        if (dragged.groupId == targetGroupId) return normalized

        val withoutDragged = normalized.tabs.filterNot { it.id == draggedTabId }.toMutableList()
        val lastGroupMemberIdx = withoutDragged.indexOfLast { it.groupId == targetGroupId }
        val updatedDragged = dragged.copy(groupId = targetGroupId)
        if (lastGroupMemberIdx >= 0) {
            withoutDragged.add(lastGroupMemberIdx + 1, updatedDragged)
        } else {
            withoutDragged.add(updatedDragged)
        }
        return normalize(withoutDragged, normalized.groups)
    }

    fun removeTabFromGroup(
        state: TabWorkspaceState,
        tabId: Long,
    ): TabWorkspaceState {
        val normalized = normalize(state.tabs, state.groups)
        val tab = normalized.tabs.firstOrNull { it.id == tabId } ?: return normalized
        val oldGroupId = tab.groupId ?: return normalized

        val withoutTab = normalized.tabs.filterNot { it.id == tabId }.toMutableList()
        val lastRemainingGroupIdx = withoutTab.indexOfLast { it.groupId == oldGroupId }
        val insertIdx = if (lastRemainingGroupIdx >= 0) lastRemainingGroupIdx + 1 else tab.position.coerceIn(0, withoutTab.size)
        withoutTab.add(insertIdx, tab.copy(groupId = null))

        return normalize(withoutTab, normalized.groups)
    }

    fun toggleGroupExpanded(
        state: TabWorkspaceState,
        groupId: Long,
    ): TabWorkspaceState {
        val updatedGroups = state.groups.map { group ->
            if (group.id == groupId) group.copy(isExpanded = !group.isExpanded) else group
        }
        return normalize(state.tabs, updatedGroups)
    }

    fun renameGroup(
        state: TabWorkspaceState,
        groupId: Long,
        newTitle: String,
    ): TabWorkspaceState {
        val cleanTitle = newTitle.trim()
        if (cleanTitle.isEmpty()) return state
        val updatedGroups = state.groups.map { group ->
            if (group.id == groupId) group.copy(title = cleanTitle) else group
        }
        return normalize(state.tabs, updatedGroups)
    }

    fun ungroup(
        state: TabWorkspaceState,
        groupId: Long,
    ): TabWorkspaceState {
        val updatedTabs = state.tabs.map { tab ->
            if (tab.groupId == groupId) tab.copy(groupId = null) else tab
        }
        val remainingGroups = state.groups.filterNot { it.id == groupId }
        return normalize(updatedTabs, remainingGroups)
    }

    fun closeGroup(
        state: TabWorkspaceState,
        groupId: Long,
    ): Pair<TabWorkspaceState, List<Long>> {
        // Closing a group only removes the group container and ungroups its tabs.
        // Tabs themselves (URL, history, WebView state, active tab) MUST be preserved.
        return ungroup(state, groupId) to emptyList()
    }

    fun resolveExitRequest(confirmBeforeExitingGroup: Boolean): GroupManagementExitAction {
        return if (confirmBeforeExitingGroup) {
            GroupManagementExitAction.SHOW_CONFIRMATION
        } else {
            GroupManagementExitAction.EXIT_IMMEDIATELY
        }
    }

    fun startOrganizerDraft(state: TabWorkspaceState): GroupOrganizerDraft {
        val normalized = normalize(state.tabs, state.groups)
        return GroupOrganizerDraft(tabs = normalized.tabs, groups = normalized.groups)
    }
}
