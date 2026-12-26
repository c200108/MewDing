package com.mengding.app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 便签左滑：跟手、过头变沉、松手停在开或关 */
class SwipeMathTest {
    private val open = 300f

    @Test fun followsFinger() {
        assertEquals(-40f, SwipeMath.drag(0f, -40f, open), .01f)
        assertEquals("往右拖不会露出左边", 0f, SwipeMath.drag(0f, 60f, open), .01f)
        assertTrue("过头以后越拖越沉", SwipeMath.drag(-310f, -40f, open) > -330f)
        assertEquals("最多过头这么多", -open * 1.35f, SwipeMath.drag(-400f, -900f, open), .01f)
    }

    @Test fun settlesOpenOrClosed() {
        assertEquals(-open, SwipeMath.settle(-160f, 0f, open, 1000f), .01f)
        assertEquals(0f, SwipeMath.settle(-140f, 0f, open, 1000f), .01f)
        assertEquals("快速往左甩，没过半也打开", -open, SwipeMath.settle(-40f, -1500f, open, 1000f), .01f)
        assertEquals("快速往右甩就收回", 0f, SwipeMath.settle(-290f, 1500f, open, 1000f), .01f)
    }
}
