package com.example

import com.example.browser.MenuVisibleCount
import org.junit.Assert.assertEquals
import org.junit.Test

class MenuVisibleCountUnitTest {
    @Test
    fun `dynamic fills the screen but never exceeds the item count`() {
        assertEquals(8, MenuVisibleCount.resolve(MenuVisibleCount.DYNAMIC, fit = 8, itemCount = 11))
        assertEquals(5, MenuVisibleCount.resolve(MenuVisibleCount.DYNAMIC, fit = 8, itemCount = 5))
    }

    @Test
    fun `fixed count is limited by what fits on a small screen`() {
        assertEquals(6, MenuVisibleCount.resolve(6, fit = 9, itemCount = 11))
        assertEquals(4, MenuVisibleCount.resolve(10, fit = 4, itemCount = 11))
        assertEquals(1, MenuVisibleCount.resolve(6, fit = 0, itemCount = 11))
    }

    @Test
    fun `stored values are sanitized`() {
        assertEquals(MenuVisibleCount.DYNAMIC, MenuVisibleCount.sanitize(-4))
        assertEquals(MenuVisibleCount.MIN, MenuVisibleCount.sanitize(1))
        assertEquals(MenuVisibleCount.MAX, MenuVisibleCount.sanitize(99))
        assertEquals(5, MenuVisibleCount.sanitizeRightDock(99))
        assertEquals(1, MenuVisibleCount.sanitizeRightDock(0))
    }
}
