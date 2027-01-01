package com.example

import com.example.browser.BrowserActionRegistry
import com.example.browser.BrowserCustomLayoutConfig
import com.example.browser.BrowserCustomLayoutManager
import com.example.browser.MenuVisibleCount
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MenuDockLayoutUnitTest {
    private val manager = BrowserCustomLayoutManager()

    @Test
    fun `default menu has two fixed large left cards and five visible right bars`() {
        val config = manager.resetToDefaults()
        assertEquals(2, config.menuLeftIds.size)
        assertEquals(BrowserActionRegistry.defaultMenuLeftIds, config.menuLeftIds)
        assertEquals(9, config.menuRightIds.size)
        assertEquals(5, MenuVisibleCount.resolve(MenuVisibleCount.sanitizeRightDock(5), fit = 8, itemCount = config.menuRightIds.size))
        assertEquals(BrowserActionRegistry.defaultMenuIds, config.menuIds)
        assertEquals(config.menuIds.toSet(), (config.menuLeftIds + config.menuRightIds).toSet())
    }

    @Test
    fun `legacy default dock migrates to ad block and downloads without changing global menu order`() {
        val legacy = manager.resetToDefaults().copy(
            menuLeftIds = BrowserActionRegistry.legacyDefaultMenuLeftIds,
            menuRightIds = BrowserActionRegistry.legacyDefaultMenuRightIds,
        )
        val migrated = manager.sanitize(legacy)

        assertEquals(BrowserActionRegistry.defaultMenuLeftIds, migrated.menuLeftIds)
        assertEquals(BrowserActionRegistry.defaultMenuRightIds, migrated.menuRightIds)
        assertEquals(BrowserActionRegistry.defaultMenuIds, migrated.menuIds)
    }

    @Test
    fun `dock assignments survive layout serialization`() {
        val config = manager.resetToDefaults()
        val decoded = BrowserCustomLayoutConfig.decode(config.encode())

        assertEquals(config.menuLeftIds, decoded.menuLeftIds)
        assertEquals(config.menuRightIds, decoded.menuRightIds)
        assertEquals(config.menuIds, decoded.menuIds)
    }

    @Test
    fun `legacy single menu list preserves its order when split into docks`() {
        val ordered = BrowserActionRegistry.defaultMenuIds.reversed()
        val legacy = "v2|b=back,forward,home,tabs,media_player,menu|m=${ordered.joinToString(",")}"
        val decoded = BrowserCustomLayoutConfig.decode(legacy)

        assertEquals(ordered.take(2), decoded.menuLeftIds)
        assertEquals(ordered.drop(2), decoded.menuRightIds)
        assertEquals(ordered, decoded.menuIds)
    }

    @Test
    fun `menu action can move between docks without being duplicated or lost`() {
        val config = manager.resetToDefaults()
        val actionId = config.menuLeftIds.first()
        val moved = manager.moveMenuActionToDock(config, actionId, leftSide = false)

        assertFalse(actionId in moved.menuLeftIds)
        assertTrue(actionId in moved.menuRightIds)
        assertEquals(config.menuIds.size, moved.menuLeftIds.size + moved.menuRightIds.size)
        assertEquals(moved.menuIds.distinct().size, moved.menuIds.size)
    }

    @Test
    fun `moving a right action into the fixed left dock swaps the displaced card back to the right`() {
        val config = manager.resetToDefaults()
        val incoming = config.menuRightIds.first()
        val displaced = config.menuLeftIds.last()
        val moved = manager.moveMenuActionToDock(config, incoming, leftSide = true)
        assertEquals(2, moved.menuLeftIds.size)
        assertTrue(incoming in moved.menuLeftIds)
        assertFalse(incoming in moved.menuRightIds)
        assertTrue(displaced in moved.menuRightIds)
        assertEquals(config.menuIds.toSet(), moved.menuIds.toSet())
        assertEquals(moved.menuIds.size, moved.menuIds.distinct().size)
    }

    @Test
    fun `each dock can be reordered independently`() {
        val config = manager.resetToDefaults()
        val reordered = manager.reorderMenuDock(config, leftSide = false, fromIndex = 0, toIndex = 1)

        assertEquals(config.menuLeftIds, reordered.menuLeftIds)
        assertEquals(config.menuRightIds[1], reordered.menuRightIds[0])
        assertEquals(config.menuRightIds[0], reordered.menuRightIds[1])
    }
}
