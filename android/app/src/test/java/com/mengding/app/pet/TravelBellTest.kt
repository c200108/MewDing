package com.mengding.app.pet

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/** 换场景的铃铛声：开头不爆音、不破音，尾巴收得干净 */
class TravelBellTest {
    @Test fun shortAndClean() {
        val s = TravelBell.samples()
        assertEquals(.9f, s.size / 44_100f, .01f)
        val peak = s.maxOf { abs(it.toInt()) }
        assertTrue("$peak", peak in 5_000..16_000)          // 听得见，又比打卡的「叮」轻，离破音还远
        assertTrue(abs(s.first().toInt()) < 50)
        assertTrue(s.takeLast(441).all { abs(it.toInt()) < 60 })
        // 越来越轻
        fun loud(from: Float, to: Float) = (from * 44_100).toInt().until((to * 44_100).toInt()).maxOf { abs(s[it].toInt()) }
        assertTrue(loud(.05f, .15f) > loud(.3f, .4f) && loud(.3f, .4f) > loud(.7f, .8f))
    }
}
