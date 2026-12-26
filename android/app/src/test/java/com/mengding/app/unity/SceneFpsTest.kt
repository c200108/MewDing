package com.mengding.app.unity

import org.junit.Assert.assertEquals
import org.junit.Test

/** 立体场景帧率：屏幕支持什么就列什么，跑不到的不列 */
class SceneFpsTest {
    private fun fps(vararg hz: Float) = SceneFps.steps(hz.toList()).map { it.fps to it.real }

    @Test fun listsOnlyWhatTheScreenCanDo() {
        assertEquals(listOf(30 to 30, 60 to 60), fps(60f))
        assertEquals(listOf(30 to 30, 60 to 60), fps(59.94f))
        assertEquals(listOf(30 to 30, 60 to 60, 90 to 90), fps(60f, 90f))
        assertEquals("120 Hz 的屏跑不了 90", listOf(30 to 30, 60 to 60, 120 to 120), fps(60f, 120f))
        assertEquals(listOf(30 to 30, 60 to 60, 90 to 90, 120 to 120), fps(60f, 90f, 120f, 144f))
        assertEquals("144 Hz 的屏 90 实际跑 72", listOf(30 to 30, 60 to 60, 90 to 72), fps(60f, 144f))
        assertEquals("读不到也有 30", 30, SceneFps.steps(emptyList()).first().fps)
    }

    @Test fun fallsBackWhenSavedStepIsMissing() {
        val s = SceneFps.steps(listOf(60f, 90f))
        assertEquals(90, SceneFps.pick(s, 120).fps)
        assertEquals(30, SceneFps.pick(s, 30).fps)
        assertEquals("存了奇怪的数也能用", 30, SceneFps.pick(s, 0).fps)
    }

    @Test fun onlyAsksForAnotherRefreshRateWhenNeeded() {
        val s = SceneFps.steps(listOf(60f, 90f, 120f))
        fun ask(f: Int, now: Float) = SceneFps.ask(SceneFps.pick(s, f), now)
        assertEquals("120 Hz 时跑 60 不用动屏幕", 0f, ask(60, 120f), .01f)
        assertEquals(0f, ask(30, 60f), .01f)
        assertEquals(120f, ask(120, 60f), .01f)
        assertEquals(90f, ask(90, 120f), .01f)
        assertEquals("30 在 90 Hz 下正好整除", 0f, ask(30, 90f), .01f)
    }
}
