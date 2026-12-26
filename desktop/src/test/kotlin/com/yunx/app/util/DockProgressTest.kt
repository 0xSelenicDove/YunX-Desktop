package com.yunx.app.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DockProgressTest {
    @Test
    fun percentStaysWithinDockRange() {
        assertEquals(0, DockProgress.percent(5, 0))
        assertEquals(42, DockProgress.percent(42, 100))
        assertEquals(100, DockProgress.percent(130, 100))
        assertEquals(50, DockProgress.percent(Long.MAX_VALUE / 2, Long.MAX_VALUE))
    }

    @Test
    fun badgeShowsCompactSpeedOnlyWhenEnabled() {
        assertEquals("3.2MB", DockProgress.badge("3.2 MB/s ↓"))
        assertNull(DockProgress.badge(""))
    }
}
