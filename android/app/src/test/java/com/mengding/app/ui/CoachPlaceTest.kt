package com.mengding.app.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 新手提示：宠物和气泡放得下就不挡着目标，永远在屏幕里 */
class CoachPlaceTest {
    private val w = 1080f; private val h = 2400f; private val top = 230f; private val bottom = 150f; private val gap = 40f
    private fun at(t: Rect?, s: Size) = CoachPlace.at(t, s, w, h, top, bottom, gap)

    @Test fun neverCoversTheTargetWhenThereIsRoom() {
        for (ty in 0..2300 step 50) for (th in listOf(80f, 400f, 900f)) for (tx in listOf(0f, 500f, 980f)) for (sh in listOf(260f, 420f, 600f)) {
            val t = Rect(tx, ty.toFloat(), (tx + 100f), minOf(h, ty + th)); val s = Size(900f, sh)
            val r = Rect(at(t, s), s)
            assertTrue("在屏幕里 $t $r", r.top >= top && r.bottom <= h - bottom && r.left >= 0f && r.right <= w)
            val room = t.top - top >= sh + gap || h - bottom - t.bottom >= sh + gap
            if (room) assertFalse("挡住了 $t $r", r.overlaps(t))
        }
    }

    @Test fun petStandsOnTheSideOfTheTarget() {
        assertTrue(CoachPlace.petRight(Rect(900f, 0f, 1000f, 100f), w))
        assertFalse(CoachPlace.petRight(Rect(0f, 0f, 100f, 100f), w))
        assertFalse(CoachPlace.petRight(null, w))
    }

    @Test fun noTargetGoesToTheMiddle() {
        assertEquals(Offset(90f, 1000f), at(null, Size(900f, 400f)))
        assertEquals("字很大、比屏幕还高时从上边开始", top, at(null, Size(900f, 2300f)).y)
    }
}
