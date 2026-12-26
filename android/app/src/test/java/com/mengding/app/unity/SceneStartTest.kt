package com.mengding.app.unity

import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 立体场景等首页上屏再启动：信号不来也会启动，离开首页就作废，回来重新等，启动过就不等 */
class SceneStartTest {
    @Test fun startsAfterFrames() = runBlocking {
        var n = 0
        withTimeout(2000) { SceneStart.await(false, wait = 60_000) { n++ } }
        assertEquals(2, n)
    }

    @Test fun startsEvenIfNoFrameEverComes() = runBlocking {
        withTimeout(2000) { SceneStart.await(false, wait = 50) { awaitCancellation() } }
        assertTrue("保底不能太久", SceneStart.WAIT in 1000..5000)
    }

    @Test fun brokenSignalStillStarts() = runBlocking {
        withTimeout(2000) { SceneStart.await(false, wait = 60_000) { error("取不到信号") } }
    }

    @Test fun leavingHomeCancelsAndComingBackStartsOnce() = runBlocking {
        var starts = 0
        val first = launch { SceneStart.await(false, wait = 60_000) { awaitCancellation() }; starts++ }
        yield(); first.cancelAndJoin()
        assertEquals("已经离开首页，不该启动", 0, starts)
        SceneStart.await(false, wait = 50) { awaitCancellation() }; starts++
        assertEquals(1, starts)
    }

    private fun px(n: Int, lit: Int, c: Int) = IntArray(n) { if (it < lit) c else 0xFF000000.toInt() }

    @Test fun blackIsNotPaintedButNightIs() {
        assertFalse(SceneStart.painted(null))
        assertFalse("纯黑", SceneStart.painted(px(576, 0, 0)))
        assertFalse("几个杂点不算", SceneStart.painted(px(576, 3, 0xFFFFFFFF.toInt())))
        assertTrue("夜里很暗的蓝", SceneStart.painted(px(576, 576, 0xFF0A0E18.toInt())))
        assertTrue("大半是黑，有几盏灯", SceneStart.painted(px(576, 20, 0xFF806020.toInt())))
    }

    @Test fun coverWaitsForPicture() = runBlocking {
        var n = 0
        withTimeout(2000) { SceneStart.awaitPicture(least = 1, most = 60_000, every = 1) { n++; when { n < 3 -> null; n < 6 -> px(9, 0, 0); else -> px(9, 9, -1) } } }
        assertEquals(6, n)
    }

    @Test fun coverLiftsAnywayInTheEnd() = runBlocking {
        withTimeout(2000) { SceneStart.awaitPicture(least = 1, most = 50, every = 5) { px(9, 0, 0) } }
        withTimeout(2000) { SceneStart.awaitPicture(least = 1, most = 60_000) { error("取不到") } }
        assertTrue(SceneStart.COVER in 2000..8000)
    }

    @Test fun alreadyStartedDoesNotWait() = runBlocking {
        SceneStart.await(true) { error("启动过就不该再等") }
    }
}
