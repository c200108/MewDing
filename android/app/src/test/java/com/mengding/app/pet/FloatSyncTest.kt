package com.mengding.app.pet

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 1.1.0 的闪退：没给悬浮窗权限、点了「收起」时，applySettings 和 refresh 来回互相调用 */
class FloatSyncTest {
    private var on = true
    private var hidden = false
    private var allowed = true
    private var systemRefuses = false
    private var shown = false
    private var applied = 0
    private var refreshed = 0

    private val sync: FloatSync = FloatSync({ shown }, { on && !hidden && allowed }, ::applyNow)

    /** 和 PetService 一样：先按设置放 / 收窗口，最后刷新一次 */
    private fun applyNow() {
        applied++
        shown = sync.wanted() && !systemRefuses
        refresh()
    }
    private fun refresh() {
        if (sync.settle()) return
        refreshed++
    }

    @Test fun noPermissionDoesNotLoop() {
        allowed = false
        sync.apply(); refresh()
        assertFalse(shown); assertEquals(1, applied); assertEquals(2, refreshed)
        // 给了权限，下一次刷新就出来
        allowed = true; refresh()
        assertTrue(shown); assertEquals(2, applied)
    }

    @Test fun putAwayDoesNotLoop() {
        sync.apply(); assertTrue(shown)
        hidden = true; sync.apply()
        assertFalse(shown); assertEquals(2, applied)
        refresh(); assertEquals(2, applied)
    }

    @Test fun permissionTakenAwayWhileShown() {
        sync.apply(); allowed = false; refresh()
        assertFalse(shown); assertEquals(2, applied)
    }

    /** 权限说有、系统却没让放：每次刷新只试一次，不绕圈 */
    @Test fun systemRefusalDoesNotLoop() {
        systemRefuses = true
        sync.apply(); refresh()
        assertFalse(shown); assertEquals(2, applied)
    }
}
