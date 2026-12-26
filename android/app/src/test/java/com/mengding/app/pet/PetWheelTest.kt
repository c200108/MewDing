package com.mengding.app.pet

import com.mengding.app.data.ConfigState
import com.mengding.app.data.Pet
import com.mengding.app.logic.Catalog
import com.mengding.app.logic.Feeding
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

/** 桌面宠物转盘：贴哪条边、哪个角，每一格都在屏幕里；点到哪格就是哪格 */
class PetWheelTest {
    private val screens = listOf(411f to 891f, 360f to 640f, 320f to 568f, 891f to 411f, 640f to 360f)
    private val ins = WheelLayout.Insets(top = 40f, bottom = 24f)

    private fun check(w: Float, h: Float, x: Float, y: Float, o: Int, n: Int, sub: Boolean = false): WheelLayout.Wheel {
        val q = WheelLayout.place(x, y, w, h, o, n, ins, sub)
        assertEquals(o + n, q.sectors.size)
        val at = "屏幕 $w×$h 宠物 ($x,$y) $o+$n"
        for ((i, s) in q.sectors.withIndex()) {
            // 每一格的四角和弧线都在屏幕里
            for (k in 0..8) for (r in listOf(s.r0, s.r1)) {
                val a = Math.toRadians((s.a0 + (s.a1 - s.a0) * k / 8).toDouble())
                val px = q.cx + r * q.scale * cos(a); val py = q.cy + r * q.scale * sin(a)
                assertTrue("$at 第 $i 格出界 ($px,$py)", px >= -.5 && px <= w + .5 && py >= -.5 && py <= h + .5)
            }
            val (cx, cy) = q.center(i)
            assertEquals("$at 点第 $i 格", i, q.hit(cx, cy))
        }
        assertEquals("点宠物不算", -1, q.hit(q.cx, q.cy))
        assertTrue(q.scale <= 1f && q.scale > .5f)
        return q
    }

    @Test fun everyEdgeCornerAndMiddle() {
        for ((w, h) in screens) for (x in listOf(36f, w / 4, w / 2, w - 36)) for (y in listOf(36f, h / 3, h / 2, h - 36)) for ((o, n) in listOf(7 to 3, 5 to 3, 4 to 2, 3 to 0, 1 to 3)) {
            check(w, h, x, y, o, n)
        }
    }

    /** 每一层都放得下，圆心和大小与第一层一样；里圈只有「返回」；每层都能回到第一层 */
    @Test fun everyPageFitsAndGoesBack() {
        val root = WheelMenu.PAGES.getValue(WheelMenu.ROOT)
        for ((key, p) in WheelMenu.PAGES) {
            if (key == WheelMenu.ROOT) continue
            assertEquals(listOf(WheelMenu.BACK), p.inner)
            assertTrue(p.parent in WheelMenu.PAGES); assertTrue("$key 从上一层点得到", key in WheelMenu.PAGES.getValue(p.parent!!).run { outer + inner })
            for ((w, h) in screens) for (x in listOf(36f, w / 2, w - 36)) for (y in listOf(36f, h / 2, h - 36)) for (n in listOf(1, 2, p.outer.size, 7)) {
                val a = check(w, h, x, y, root.outer.size, root.inner.size); val b = check(w, h, x, y, n, 1, sub = true)
                assertEquals(listOf(a.cx, a.cy, a.scale, a.base), listOf(b.cx, b.cy, b.scale, b.base))
            }
        }
        val all = WheelMenu.PAGES.values.flatMap { it.outer + it.inner }
        assertEquals("同一格不重复出现", all.size, all.toSet().size)
        assertEquals(setOf("act"), WheelMenu.items(ConfigState(), all).filter { it.more }.map { it.key }.toSet())
    }

    /** 锁格子的提示：任何位置都整块在屏幕里，也不和转盘叠着 */
    @Test fun tipNeverUnderTheWheel() {
        for ((w, h) in screens) for (x in listOf(36f, w / 2, w - 36)) for (y in listOf(36f, h / 2, h - 36)) for ((bw, bh) in listOf(if (w > h) 146f to 50f else 210f to 50f, 130f to 34f)) {
            val q = WheelLayout.place(x, y, w, h, 5, 1, ins, sub = true)
            val (l, t) = WheelLayout.tip(q, bw, bh, w, h, ins)
            val at = "屏幕 $w×$h 宠物 ($x,$y) 提示 $bw×$bh 在 ($l,$t)"
            assertTrue(at, l >= 0 && t >= ins.top && l + bw <= w && t + bh <= h - ins.bottom)
            val dx = (q.cx - q.cx.coerceIn(l, l + bw)); val dy = (q.cy - q.cy.coerceIn(t, t + bh))
            assertTrue("$at 压住转盘", kotlin.math.hypot(dx, dy) >= q.base * q.scale)
        }
    }

    @Test fun opensInward() {
        val (w, h) = 411f to 891f
        assertEquals(0, check(w, h, 36f, 400f, 7, 3).face)
        assertEquals(180, check(w, h, w - 36, 400f, 7, 3).face)
        assertEquals(90, check(w, h, 200f, 60f, 7, 3).face)
        assertEquals(-90, check(w, h, 200f, h - 60, 7, 3).face)
        assertTrue(check(w, h, 205f, 445f, 7, 3).full)
        // 四个角都朝左右开，不横着跳到中间去
        for (y in listOf(60f, h - 36)) { assertEquals(0, check(w, h, 36f, y, 7, 3).face); assertEquals(180, check(w, h, w - 36, y, 7, 3).face) }
        assertEquals("标准手机不缩", 1f, check(w, h, 36f, 400f, 7, 3).scale)
    }

    /** 左右开：第一项在最上面；上下开：第一项在最左边 */
    @Test fun firstItemFirst() {
        val (w, h) = 411f to 891f
        for (x in listOf(36f, w - 36)) check(w, h, x, 400f, 7, 3).let { q -> assertEquals(0, (0..6).minBy { q.center(it).second }); assertEquals(7, (7..9).minBy { q.center(it).second }) }
        for (y in listOf(60f, h - 60)) check(w, h, 200f, y, 7, 3).let { q -> assertEquals(0, (0..6).minBy { q.center(it).first }) }
    }

    @Test fun fourOrFewerUseOneRing() {
        assertTrue(check(411f, 891f, 36f, 400f, 1, 3).sectors.map { it.r0 }.toSet().size == 1)
        assertTrue(check(411f, 891f, 36f, 400f, 2, 3).sectors.map { it.r0 }.toSet().size == 2)
    }

    @Test fun locksFollowLevelAndBond() {
        fun lock(exp: Int) = WheelMenu.items(ConfigState(pets = listOf(Pet("a", "cat", "团团", exp = exp)), outingId = "a"), WheelMenu.PAGES.values.flatMap { it.outer + it.inner }, java.time.LocalDate.of(2026, 12, 26)).associate { it.key to it.lock }
        val fresh = lock(0)
        assertNull(fresh["feed"]); assertNull(fresh["drink"]); assertNull(fresh["todo"]); assertNull(fresh["act"])
        assertEquals(listOf("3 级", "5 级", "7 级", "10 级"), listOf("roll", "spin", "bow", "easter").map { fresh[it] })
        assertEquals("形影不离", fresh["combo"])
        val ten = generateSequence(0) { it + 50 }.first { Catalog.level(it) >= 10 }
        assertTrue(listOf("roll", "spin", "bow", "easter").all { lock(ten)[it] == null })
    }

    private val foods = listOf(
        Feeding.Food("rice", "饭团", false, 30, 0, 0, 5, emptyList()), Feeding.Food("fish", "小鱼干", false, 20, 0, 0, 2, listOf("cat")),
        Feeding.Food("water", "清水", true, 0, 25, 0, 1, emptyList()))

    /** 喂食只看库存：最爱的优先；没库存不买；饱了不喂 */
    @Test fun servesFromPantryOnly() {
        val p = Pet("a", "cat", "团团").copy(satiety = 40f, hydration = 40f)
        assertEquals("fish", Feeding.pick(p, false, foods, mapOf("rice" to 3, "fish" to 1)).food?.key)
        assertEquals("rice", Feeding.pick(p, false, foods, mapOf("rice" to 3, "fish" to 0)).food?.key)
        assertEquals("water", Feeding.pick(p, true, foods, mapOf("rice" to 3, "water" to 1)).food?.key)
        assertEquals(Feeding.Pick(false, null), Feeding.pick(p, true, foods, mapOf("rice" to 3)))
        assertEquals(Feeding.Pick(true, null), Feeding.pick(p.copy(satiety = 95f), false, foods, mapOf("rice" to 3)))
        assertEquals("水满了，饭照样喂", "rice", Feeding.pick(p.copy(hydration = 100f), false, foods, mapOf("rice" to 1)).food?.key)
    }
}
