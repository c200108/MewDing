package com.mengding.app.unity

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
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
        assertEquals(SceneStart.FRAMES, n)
    }

    @Test fun startsEvenIfNoFrameEverComes() = runBlocking {
        withTimeout(2000) { SceneStart.await(false, wait = 50) { awaitCancellation() } }
        assertTrue("保底不能太久", SceneStart.WAIT in 5000..10_000)
    }

    /** 欢迎页还在放就不数帧，也不走保底；放完才开始数 */
    @Test fun waitsForWelcomeFirst() = runBlocking {
        val over = CompletableDeferred<Unit>(); var n = 0; var go = false
        val job = launch { SceneStart.await(false, wait = 20, welcome = { over.await() }) { n++ }; go = true }
        delay(80)
        assertEquals(0, n); assertFalse("欢迎页没放完就启动了", go)
        over.complete(Unit); withTimeout(2000) { job.join() }
        assertEquals(SceneStart.FRAMES, n); assertTrue(go)
    }

    /** 从后台回来不放欢迎页：启动过的直接返回，不看欢迎页 */
    @Test fun startedSkipsWelcome() = runBlocking {
        withTimeout(2000) { SceneStart.await(true, welcome = { awaitCancellation() }) { error("不该等") } }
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
        withTimeout(2000) { SceneStart.awaitPicture(least = 1, every = 1) { n++; when { n < 3 -> SceneStart.NOT_YET; n < 6 -> px(9, 0, 0); else -> px(9, 9, -1) } } }
        assertEquals(6, n)
    }

    /** 画面来得再晚也不露黑底；很暗的画面等一会儿也认 */
    @Test fun coverNeverLiftsOnBlack() = runBlocking {
        val black = launch { SceneStart.awaitPicture(least = 1, every = 1, eager = 5) { px(9, 0, 0) } }
        val none = launch { SceneStart.awaitPicture(least = 1, every = 1, eager = 5) { SceneStart.NOT_YET } }
        delay(200)
        assertTrue("一直是黑的就不揭开", black.isActive); assertTrue("一直没画面就不揭开", none.isActive)
        black.cancelAndJoin(); none.cancelAndJoin()
        withTimeout(2000) { SceneStart.awaitPicture(least = 1, every = 1, eager = 5) { px(9, 9, 0xFF060504.toInt()) } }
    }

    /** 手机取不了样：没法判断，过一会儿照旧揭开，别一直盖着好好的画面 */
    @Test fun coverLiftsWhenSamplingIsImpossible() = runBlocking {
        withTimeout(2000) { SceneStart.awaitPicture(least = 1, every = 1, eager = 20) { null } }
        withTimeout(2000) { SceneStart.awaitPicture(least = 1, every = 1, eager = 20) { error("取不到") } }
        assertTrue(SceneStart.SLOW in 30_000..60_000)
    }

    @Test fun alreadyStartedDoesNotWait() = runBlocking {
        SceneStart.await(true) { error("启动过就不该再等") }
    }
}
