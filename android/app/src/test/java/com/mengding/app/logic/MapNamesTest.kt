package com.mengding.app.logic

import com.mengding.app.logic.MapNames.Box
import com.mengding.app.logic.MapNames.Item
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MapNamesTest {
    private fun house(x: Float, y: Float, w: Float = 100f) = Item(x, y, w, 40f, true, 40f, 40f)

    @Test fun nameSitsUnderItsHouse() {
        val s = MapNames.layout(listOf(house(500f, 500f)), 1080f, 8f)[0]!!
        assertEquals(508f, s.t, .01f); assertEquals(500f, (s.l + s.r) / 2, .01f)
    }

    @Test fun namesNeverOverlapAndKeepOffOtherHouses() {
        val items = (0 until 30).map { house(120f + it % 6 * 130f, 300f + it / 6 * 70f) }
        val taken = listOf(Box(300f, 300f, 620f, 380f))
        val out = MapNames.layout(items, 1080f, 8f, taken).filterNotNull()
        assertTrue(out.size in 5..29)
        val all = out + taken
        for (i in all.indices) for (j in 0 until i) assertTrue("${all[i]} ${all[j]}", !all[i].hits(all[j]))
    }

    @Test fun nameAtTheEdgeIsPulledIn() {
        val s = MapNames.layout(listOf(house(10f, 500f)), 1080f, 8f)[0]!!
        assertEquals(8f, s.l, .01f)
    }

    @Test fun noRoomBecomesDot() {
        val wall = listOf(Box(0f, 0f, 1080f, 2000f))
        assertNull(MapNames.layout(listOf(house(500f, 500f)), 1080f, 8f, wall)[0])
        assertTrue(!MapNames.dotVisible(500f, 500f, wall)); assertTrue(MapNames.dotVisible(500f, 2100f, wall))
        assertNotNull(MapNames.layout(listOf(Item(500f, 500f, 100f, 40f, false)), 1080f, 8f)[0])
    }

    /** 常见手机打开地图：356 格宽的小镇横着放得下，而且名字已经显示出来 */
    @Test fun opensOnWholeTown() {
        for ((w, d) in listOf(1080 to 2.75f, 1080 to 3f, 1260 to 3.5f, 1440 to 3.5f, 1170 to 3f, 720 to 2f)) {
            val s = MapNames.openScale(w, 356f, 5f, 1.1f)
            assertEquals(s.toInt().toFloat(), s, 0f); assertTrue("$w", w / s >= 356f); assertTrue("$w $d", s / d >= MapNames.SHOW_DP)
        }
        assertEquals(4f, MapNames.openScale(2340, 356f, 4f, 1f), 0f)
        assertEquals(5f, MapNames.openScale(1080, 0f, 5f, 1f), 0f)
    }
}
