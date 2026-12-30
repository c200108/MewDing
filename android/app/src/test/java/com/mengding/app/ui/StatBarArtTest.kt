package com.mengding.app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StatBarArtTest {
    /** 时钟绕一圈回到 0 时，四种花纹都刚好走完整数个周期，不会跳一下 */
    @Test fun patternsLoopWithoutJump() = MdKind.entries.forEach { assertEquals("$it", 0, StatBarArt.LAP % StatBarArt.period(it).second) }

    @Test fun patternFollowsDirection() {
        assertEquals(1.8f, StatBarArt.shift(MdKind.LINE, 800f, 1), .001f)
        assertEquals(-1.8f, StatBarArt.shift(MdKind.LINE, 800f, -1), .001f)
        assertEquals("不变时不动", 0f, StatBarArt.shift(MdKind.COMIC, 700f, 0), 0f)
    }

    @Test fun pixelCells() {
        assertEquals(listOf(0, 1, 1, 6, 12, 12), listOf(0f, .5f, 8f, 50f, 99f, 100f).map { StatBarArt.cells(it) })
        // 涨：从左往右亮；掉：从右往左亮
        val at = 2400 * .15f
        assertEquals(.6f, StatBarArt.spark(0, 5, at, 1), .01f); assertEquals(0f, StatBarArt.spark(4, 5, at, 1), .01f)
        assertEquals(.6f, StatBarArt.spark(4, 5, at, -1), .01f); assertEquals(0f, StatBarArt.spark(0, 5, at, -1), .01f)
        assertTrue((0 until 12).all { i -> (0 until 2400 step 40).all { StatBarArt.spark(i, 12, it.toFloat(), 1) in 0f..(.6f) } })
    }
}
