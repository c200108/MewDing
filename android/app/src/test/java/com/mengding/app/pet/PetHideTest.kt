package com.mengding.app.pet

import com.mengding.app.data.Settings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PetHideTest {
    private val now = 9_000_000L

    @Test fun hidesAfterTheChosenTimeOnlyWhenIdle() {
        for (n in PetHide.CHOICES.filter { it > 0 }) {
            assertFalse(PetHide.due(now + n * 1000L - 1, now, n, false))
            assertTrue(PetHide.due(now + n * 1000L, now, n, false))
            assertFalse("说着话、开着转盘、走着路都不躲", PetHide.due(now + n * 1000L, now, n, true))
        }
        assertFalse("选了不躲", PetHide.due(now, 0, 0, false))
    }

    @Test fun goesBackSoonAfterAReminder() {
        for (n in PetHide.CHOICES.filter { it > 0 }) {
            val t = PetHide.soon(now, n); val wait = minOf(20, n) * 1000L
            assertFalse(PetHide.due(now + wait - 1, t, n, false))
            assertTrue(PetHide.due(now + wait, t, n, false))
        }
    }

    @Test fun oldMinutesStillCount() {
        assertEquals(listOf(0, 60, 180, 180, 180), listOf(0, 1, 3, 5, 15).map { PetHide.secs(Settings(petHideMin = it)) })
        assertEquals("新选的优先", 5, PetHide.secs(Settings(petHideMin = 15, petHideSec = 5)))
        assertEquals("新选了不躲", 0, PetHide.secs(Settings(petHideMin = 3, petHideSec = 0)))
        assertEquals("全新安装", 30, PetHide.secs(Settings()))
    }

    @Test fun bubbleLeavesTimeToRead() {
        assertEquals("刚碰过的不变", now - 1000, PetHide.hold(now, now - 1000, 5))
        val t = PetHide.hold(now, 0, 5)
        assertFalse(PetHide.due(now + 2_999, t, 5, false)); assertTrue(PetHide.due(now + 3_000, t, 5, false))
    }
}
