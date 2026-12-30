package com.mengding.app.pet

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PetHideTest {
    private val min = 60_000L

    @Test fun hidesAfterTheChosenMinutesOnlyWhenIdle() {
        assertFalse(PetHide.due(100 * min, 98 * min, 3, false))
        assertTrue(PetHide.due(101 * min, 98 * min, 3, false))
        assertFalse("说着话、开着转盘、走着路都不躲", PetHide.due(101 * min, 98 * min, 3, true))
        assertFalse("选了不躲", PetHide.due(9999 * min, 0, 0, false))
        assertTrue(com.mengding.app.data.Settings().petHideMin in PetHide.CHOICES)
    }

    @Test fun goesBackSoonAfterAReminder() {
        for (m in PetHide.CHOICES.filter { it > 0 }) {
            val t = PetHide.soon(100 * min, m)
            assertFalse(PetHide.due(100 * min + 19_000, t, m, false))
            assertTrue(PetHide.due(100 * min + 20_000, t, m, false))
        }
        assertEquals(3, com.mengding.app.data.Settings().petHideMin)
    }
}
