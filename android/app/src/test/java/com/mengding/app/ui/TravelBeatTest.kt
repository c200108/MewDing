package com.mengding.app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.ceil
import kotlin.math.hypot

/** 换场景的画面：节拍（等铃铛响完、等新场景画好、地名停多久）、格子、猫头和铃铛的形状 */
class TravelBeatTest {
    private val dt = 1 / 60f
    private fun TravelBeat.run(sec: Float, arrived: Boolean) { repeat((sec / dt).toInt()) { step(dt, arrived) } }

    /** 新场景好得再快，铃铛也要先响一下；进屋等得比去大地图短 */
    @Test fun waitsForTheBell() {
        for (door in listOf(true, false)) {
            val b = TravelBeat(door); var t = 0f
            while (!b.opening) { b.step(dt, true); t += dt }
            assertTrue("$door $t", t >= b.least && t < b.least + 2 * dt)
        }
        assertTrue(TravelBeat(true).least < TravelBeat(false).least)
    }

    /** 新场景没好就一直等，铃铛隔一会儿再响一声，不会自己推开 */
    @Test fun keepsRingingUntilArrived() {
        val b = TravelBeat(false)
        assertEquals(-1, b.ring)
        b.run(.2f, false); assertEquals(0, b.ring)
        b.run(2f, false); assertEquals(2, b.ring); assertFalse(b.opening)
        b.step(dt, true); assertTrue(b.opening)
    }

    /** 波纹越推越大，推满后还要留一会儿给地名，然后全部结束 */
    @Test fun opensThenShowsTheNameThenEnds() {
        for (door in listOf(true, false)) {
            val b = TravelBeat(door); while (!b.opening) b.step(dt, true)
            var last = -1f; var more = true; var named = 0f; var n = 0
            while (more) {
                more = b.step(dt, true); n++
                if (!b.opened) { assertTrue(b.open >= last); last = b.open }
                if (b.nameOn) named += dt
                assertTrue(n < 600)
            }
            assertTrue(b.opened); assertEquals(1f, b.open, 0f); assertFalse(b.nameOn)
            assertTrue("$named", named > if (door) 1.1f else 1.45f)
        }
    }

    /** 卡住很久才来下一帧，也不会一下跳过去 */
    @Test fun aLongFrameDoesNotSkip() {
        val b = TravelBeat(true); b.step(3f, true)
        assertTrue(b.t <= .05f + 1e-6f); assertFalse(b.opening)
    }

    /** 拍不到画面：从那一刻起收拢，收好了才算盖住 */
    @Test fun blindClosesFirst() {
        val b = TravelBeat(true); b.run(.2f, false)
        assertEquals(1f, b.closing, 0f); assertFalse(b.blind)
        b.shut(); assertTrue(b.blind); assertFalse(b.closed)
        b.run(.1f, false); assertTrue(b.closing > 0f && b.closing < 1f)
        b.run(.25f, false); assertTrue(b.closed); assertEquals(0f, b.closing, 0f)
    }

    @Test fun gridFollowsTheScreen() {
        val g = TravelGrid(2400, 1080)
        assertEquals(6, g.c); assertEquals(400, g.w); assertEquals(180, g.h)
        assertEquals(2, TravelGrid(300, 200).c)   // 再小一格也有两个像素
        // 没带宠物在中间；宠物走到画面外面也留在屏幕里
        assertEquals(200 to 81, g.spot(null, null, 0f))
        val (x, y) = g.spot(1.4f, -.3f, .1f)
        assertTrue(x in 0 until g.w && y in 0 until g.h)
    }

    /** 波纹推到最大时，四个角都在猫头里面（不会有没露出来的角落） */
    @Test fun fullWaveCoversEveryCorner() {
        for ((w, h) in listOf(2400 to 1080, 1080 to 2400, 1000 to 745, 720 to 540)) {
            val g = TravelGrid(w, h)
            for (u in listOf(0f, .5f, 1f)) for (v in listOf(0f, .5f, 1f)) {
                val (x, y) = g.spot(u, v, .1f); val r = g.reach(x, y); val out = IntArray(6)
                for (row in 0 until g.h) {
                    val n = TravelShapes.cat(row - y, r, out)
                    assertTrue("$w×$h ($u, $v) 第 $row 行", (0 until n step 2).any { x + out[it] <= 0 && x + out[it + 1] >= g.w })
                }
            }
        }
    }

    /** 猫头左右对称、有两只分开的耳朵，每一行的几段从左到右、不重叠 */
    @Test fun catHasTwoEars() {
        val out = IntArray(6); val r = 60f; var ears = 0
        for (dy in -ceil(r * TravelShapes.TOP).toInt()..ceil(r).toInt()) {
            val n = TravelShapes.cat(dy, r, out)
            for (i in 0 until n step 2) assertTrue(out[i] <= out[i + 1])
            for (i in 2 until n step 2) assertTrue(out[i] > out[i - 1])
            if (n > 0) assertEquals("第 $dy 行", -out[0].toFloat(), out[n - 1].toFloat(), 1f)
            if (n == 4) ears++
        }
        assertTrue("$ears", ears > r * .3f)
        assertEquals(0, TravelShapes.cat(0, 0f, out)); assertEquals(0, TravelShapes.cat((r * 1.3f).toInt(), r, out))
    }

    /** 铃铛四周有一圈完整的描边，画在格子里没有被切掉 */
    @Test fun bellFitsItsBox() {
        val n = TravelShapes.N; val g = TravelShapes.BELL
        assertEquals(n * n, g.size)
        val used = g.indices.filter { g[it] != 0 }
        assertTrue(used.size > 250)
        assertTrue(used.all { it % n in 1..n - 2 && it / n in 1..n - 2 })
        assertTrue(used.all { hypot(it % n - 13.5f, it / n - 14f) < 15f })
    }
}
