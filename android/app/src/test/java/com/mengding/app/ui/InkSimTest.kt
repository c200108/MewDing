package com.mengding.app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot
import kotlin.random.Random

/** 墨池的水：乱划很久也算得动、颜色不丢，水不会流出池子 */
class InkSimTest {
    private val paper = 0xFFFFF8F2.toInt()
    private val colors = intArrayOf(0xFF3A5C86.toInt(), 0xFFE5606F.toInt(), 0xFFF2BD45.toInt(), 0xFF2FA37E.toInt())
    private fun drip(s: InkSim, x: Float, y: Float, r: Float, c: Int) { s.dripRows(x, y, r, c, 0, s.sh); s.dripDone() }
    private fun shot(s: InkSim) = IntArray(360 * 540).also { s.draw(it, 360, 0, 540, 1f) }
    private fun far(a: Int, b: Int) = maxOf(kotlin.math.abs((a ushr 16 and 255) - (b ushr 16 and 255)), kotlin.math.abs((a ushr 8 and 255) - (b ushr 8 and 255)), kotlin.math.abs((a and 255) - (b and 255)))

    @Test fun dripIsRoundAndClearWipes() {
        val s = InkSim(360f, 540f, 2f, paper)
        drip(s, 180f, 270f, 40f, colors[0])
        val n = shot(s).count { far(it, colors[0]) < 12 }
        assertEquals("一滴的面积", Math.PI * 1600, n.toDouble(), 160.0)
        s.clear(); assertTrue(shot(s).all { it == paper })
    }

    @Test fun oneSwipeKeepsThePaint() {
        val s = InkSim(360f, 540f, 2f, paper); drip(s, 180f, 270f, 50f, colors[1])
        val before = shot(s).count { far(it, paper) > 60 }
        for (i in 0 until 25) s.move(90f + i * 7, 270f, 97f + i * 7, 270f)
        val after = shot(s).count { far(it, paper) > 60 }
        assertEquals("颜料推开了但没有变多变少", 1.0, after.toDouble() / before, .15)
    }

    @Test fun halfMinuteOfWildSwipes() {
        val s = InkSim(360f, 540f, 2f, paper); val r = Random(3)
        colors.forEachIndexed { i, c -> drip(s, 90f + 60 * i, 150f + 80 * i, 50f, c) }
        var x = 170f; var y = 250f; val t0 = System.nanoTime()
        repeat(1800) {
            val a = r.nextFloat() * 360; val b = r.nextFloat() * 540; val k = 60 / hypot(a - x, b - y).coerceAtLeast(60f)
            val nx = x + (a - x) * k; val ny = y + (b - y) * k; s.move(x, y, nx, ny); x = nx; y = ny
        }
        val t1 = System.nanoTime(); val p = shot(s); val t2 = System.nanoTime()
        println("墨池 每帧推水 ${(t1 - t0) / 1_800_000} 微秒，画一张 360×540 ${(t2 - t1) / 1000} 微秒")
        assertTrue("还看得出不止一种颜色", colors.count { c -> p.count { far(it, c) < 30 } > 200 } >= 2)
        // 不会碎成噪点：相邻两点大多同色
        val same = (1 until p.size).count { far(p[it], p[it - 1]) < 24 }
        assertTrue("相邻同色 ${same * 100 / p.size}%", same > p.size * .8)
    }
}
