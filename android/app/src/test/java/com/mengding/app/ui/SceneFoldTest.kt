package com.mengding.app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class SceneFoldTest {
    /** 十张一张不少；写在下面的钟点和「跟着时间换」真正用的一致 */
    @Test fun cardsMatchTheClock() {
        assertEquals(Scenes.ALL.keys, SceneFold.cards.map { it.key }.toSet()); assertEquals(10, SceneFold.cards.size)
        fun at(h: Int, m: Int = 0, month: Int = 6) = Scenes.auto(LocalDateTime.of(2026, month, 10, h, m), false)
        val ends = mapOf("dawn_cottage" to (at(5) to at(7, 59)), "river_spring" to (at(8) to at(11, 59)), "village" to (at(12) to at(15, 59)),
            "autumn" to (at(16) to at(18, 59)), "night_bridge" to (at(19) to at(20, 29)), "night_river" to (at(20, 30) to at(21, 59)),
            "moon_swing" to (at(22) to at(23, 59)), "bedroom" to (at(0) to at(4, 59)))
        ends.forEach { (k, v) -> assertEquals(k, k to k, v) }
        assertEquals("christmas", at(21, month = 12))
    }

    @Test fun rowFillsTheWidth() {
        for (sel in 0 until 10) {
            val l = SceneFold.layout(904f, 10f, 11f, List(10) { if (it == sel) 1f else 0f })
            assertEquals(904f, l.last().let { it.first + it.second } + if (sel == 9) 11f else 0f, .1f)
            assertEquals(904 * SceneFold.OPEN, l[sel].second, .1f)
        }
        // 展开到一半也不会伸出去
        assertEquals(904f, SceneFold.layout(904f, 10f, 11f, List(10) { if (it < 2) .5f else 0f }).last().let { it.first + it.second }, .1f)
    }

    /** 手指划到哪张，哪张展开后正好在手指下面 */
    @Test fun openCardStaysUnderFinger() {
        for (x in 0..903 step 3) {
            val i = SceneFold.under(x.toFloat(), 904f)
            val (left, w) = SceneFold.layout(904f, 10f, 11f, List(10) { if (it == i) 1f else 0f })[i]
            assertTrue("$x 在第 $i 张 $left..${left + w}", x >= left - 21f && x <= left + w + 21f)
        }
    }
}
