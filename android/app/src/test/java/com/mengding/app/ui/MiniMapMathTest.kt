package com.mengding.app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 4.0.24：小地图换算、单指划动判定（拖镜头 / 滚首页） */
class MiniMapMathTest {
    private val eps = 1e-3f

    @Test fun fitKeepsAspectInsideBox() {
        // 小镇缩略图 320×93（约 3.4:1）：宽先顶满
        val (w, h) = MiniMapMath.fit(320, 93, 132f, 92f)
        assertEquals(132f, w, eps); assertEquals(132f * 93 / 320, h, eps)
        // 林地 320×206：高先顶满
        val (w2, h2) = MiniMapMath.fit(320, 206, 132f, 80f)
        assertEquals(80f, h2, eps); assertEquals(80f * 320 / 206, w2, eps)
        assertEquals(0f to 0f, MiniMapMath.fit(0, 10, 100f, 100f))
    }

    @Test fun uvFlipsYAndClamps() {
        val p = MiniMapMath.toCanvas(.25f, .75f, 200f, 100f)!!
        assertEquals(50f, p.x, eps); assertEquals(25f, p.y, eps)        // 左下原点 → 左上原点
        val out = MiniMapMath.toCanvas(1.3f, -.2f, 200f, 100f)!!
        assertEquals(200f, out.x, eps); assertEquals(100f, out.y, eps)   // 出界夹在框边
        assertNull(MiniMapMath.toCanvas(-1f, -1f, 200f, 100f))           // 宠物没出门
        assertNull(MiniMapMath.toCanvas(Float.NaN, .5f, 200f, 100f))
    }

    /** 展开后点哪看哪：画上去的点再点回来还是它；点在图外面算边上 */
    @Test fun tapGoesBackToTheSameSpot() {
        for (pane in listOf(MiniMapMath.pane(720, 500, 277f, 193f, 1f, .5f, .5f), MiniMapMath.pane(720, 210, 132f, 92f, 2.4f, .8f, .3f)))
            for ((u, v) in listOf(.1f to .9f, .5f to .5f, .83f to .27f)) {
                val (a, b) = pane.uv(pane.at(u, v)!!)
                assertEquals(u, a, eps); assertEquals(v, b, eps)
            }
        assertEquals(1f to 1f, MiniMapMath.pane(100, 100, 50f, 50f, 1f, .5f, .5f).uv(androidx.compose.ui.geometry.Offset(90f, -5f)))
    }

    @Test fun viewQuadNeedsTenNumbersAndIsNotClamped() {
        assertNull(MiniMapMath.viewQuad(FloatArray(6), 100f, 100f))
        val s = floatArrayOf(.5f, .5f, -.1f, 0f, 1.1f, 0f, 1.1f, 1f, -.1f, 1f)
        val q = MiniMapMath.viewQuad(s, 100f, 50f)
        assertNotNull(q)
        assertEquals(4, q!!.size)
        assertEquals(-10f, q[0].x, eps); assertEquals(50f, q[0].y, eps)
        assertEquals(110f, q[2].x, eps); assertEquals(0f, q[2].y, eps)
    }

    /** 大地图只露一块：宠物在中间；走到地图边上时贴着边，不露底 */
    @Test fun paneFollowsThePet() {
        val mid = MiniMapMath.pane(720, 480, 132f, 92f, 2.4f, .5f, .5f)
        assertEquals(132f, mid.w, eps); assertEquals(92f, mid.h, eps)
        val c = mid.at(.5f, .5f)!!
        assertEquals(66f, c.x, eps); assertEquals(46f, c.y, eps)
        for (u in listOf(0f, .03f, .4f, .97f, 1f)) for (v in listOf(0f, .1f, .6f, 1f)) {
            val p = MiniMapMath.pane(720, 480, 132f, 92f, 2.4f, u, v)
            assertTrue(p.x <= eps && p.y <= eps && p.x + p.artW >= p.w - eps && p.y + p.artH >= p.h - eps)
            val at = p.at(u, v)!!
            assertTrue("$u $v → $at", at.x in -eps..p.w + eps && at.y in -eps..p.h + eps)
        }
        // 左上角（uv 是左下原点）
        val corner = MiniMapMath.pane(720, 480, 132f, 92f, 2.4f, 0f, 1f)
        assertEquals(0f, corner.x, eps); assertEquals(0f, corner.y, eps)
    }

    /** 不放大就是整张，和以前一样大 */
    @Test fun paneWithoutZoomIsTheWholeMap() {
        val p = MiniMapMath.pane(320, 93, 132f, 92f, 1f, .1f, .9f)
        val (w, h) = MiniMapMath.fit(320, 93, 132f, 92f)
        assertEquals(w, p.w, eps); assertEquals(h, p.h, eps); assertEquals(0f, p.x, eps); assertEquals(0f, p.y, eps)
        assertEquals(0f, MiniMapMath.pane(0, 10, 132f, 92f, 2f, .5f, .5f).w, eps)
    }

    /** 细长的地图：放大后比盒子矮，盒子跟着矮，照样不露底 */
    @Test fun paneOfALongMap() {
        val p = MiniMapMath.pane(720, 120, 132f, 92f, 2.4f, .5f, .5f)
        assertEquals(132f, p.w, eps); assertEquals(120f * 132 / 720 * 2.4f, p.h, eps); assertEquals(0f, p.y, eps)
    }

    @Test fun gatesOutsideStickToTheEdge() {
        val p = MiniMapMath.pane(720, 480, 132f, 92f, 2.4f, .2f, .2f)
        val q = p.pin(p.at(.95f, .5f)!!, 7f)
        assertEquals(132f - 7f, q.x, eps); assertTrue(q.y in 7f..92f - 7f)
    }

    @Test fun focusFallsBackToTheCamera() {
        val quad = floatArrayOf(.2f, .1f, .6f, .1f, .6f, .5f, .2f, .5f)
        assertEquals(.3f to .7f, MiniMapMath.focus(floatArrayOf(.3f, .7f) + quad))
        val (u, v) = MiniMapMath.focus(floatArrayOf(-1f, -1f) + quad)
        assertEquals(.4f, u, eps); assertEquals(.3f, v, eps)
        assertEquals(.5f to .5f, MiniMapMath.focus(null))
    }

    @Test fun dragIntent() {
        assertEquals(DragIntent.Undecided, DragIntent.of(3f, 4f, 8f))
        assertEquals(DragIntent.Camera, DragIntent.of(20f, 5f, 8f))
        assertEquals(DragIntent.Camera, DragIntent.of(-20f, -12f, 8f))
        assertEquals(DragIntent.Scroll, DragIntent.of(4f, 30f, 8f))
        assertEquals(DragIntent.Scroll, DragIntent.of(10f, -10f, 8f))   // 一样大算滚动，首页滚动优先
    }
}
