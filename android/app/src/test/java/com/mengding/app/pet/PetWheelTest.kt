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
    private val ins = WheelLayout.Insets(top = 40f, bottom = 48f)

    private fun check(w: Float, h: Float, x: Float, y: Float): WheelLayout.Wheel {
        val q = WheelLayout.place(x, y, w, h, ins)
        val at = "屏幕 $w×$h 宠物 ($x,$y)"
        for ((i, s) in q.sectors.withIndex()) {
            // 用到的每一格，四角和弧线都在屏幕里
            for (k in 0..8) for (r in listOf(WheelLayout.R0, WheelLayout.R1)) {
                val a = Math.toRadians((s.a0 + (s.a1 - s.a0) * k / 8).toDouble())
                val px = q.cx + r * cos(a); val py = q.cy + r * sin(a)
                assertTrue("$at 第 $i 格出界 ($px,$py)", px >= -.5 && px <= w + .5 && py >= -.5 && py <= h + .5)
            }
            val (cx, cy) = q.center(i)
            assertEquals("$at 点第 $i 格", i, q.hit(cx, cy))
        }
        assertEquals("点宠物不算", -1, q.hit(x, y)); assertTrue("宠物在垫子上", q.onPad(x, y))
        assertTrue("$at 只放得下 ${q.sectors.size} 格", q.sectors.size >= 3)
        return q
    }

    @Test fun everyEdgeCornerAndMiddle() {
        for ((w, h) in screens) for (x in listOf(36f, w / 4, w / 2, w - 36)) for (y in listOf(76f, h / 3, h / 2, h - 84)) check(w, h, x, y)
    }

    /** 圆盘跟着宠物走，宠物不挪：贴着左右边时圆心在边外 3，高度和宠物一样 */
    @Test fun wheelFollowsThePet() {
        for (y in listOf(76f, 400f, 807f)) {
            check(411f, 891f, 375f, y).let { assertEquals(414f, it.cx); assertEquals(y, it.cy); assertEquals(180, it.face); assertEquals(411f, it.clip.r) }
            check(411f, 891f, 36f, y).let { assertEquals(-3f, it.cx); assertEquals(y, it.cy); assertEquals(0, it.face); assertEquals(0f, it.clip.l) }
        }
        assertEquals(90, check(411f, 891f, 200f, 76f).face); assertEquals(-90, check(411f, 891f, 200f, 807f).face)
    }

    /** 宠物画面离垫子边线至少 4：先放大圆盘，放大不下就挪圆心；宽不超过屏宽三分之一，高不超过一半 */
    @Test fun wheelGrowsAroundThePet() {
        fun box(l: Float, r: Float) = floatArrayOf(l, -20f, l, 27f, r, -20f, r, 27f)
        for ((l, r) in listOf(-20f to 20f, -30f to 30f, -36f to 36f)) for (x in listOf(36f, 375f)) {
            val pts = box(l, r); val q = WheelLayout.place(x, 400f, 411f, 891f, ins, pts)
            val far = (0..3).maxOf { kotlin.math.hypot(x + pts[it * 2] - q.cx, 400f + pts[it * 2 + 1] - q.cy) }
            assertTrue("画面 $l..$r 在 $x 离垫子边 ${WheelLayout.HUB * q.k - far}", WheelLayout.HUB * q.k - far >= 6f)
            val wide = if (x < 200) q.cx + WheelLayout.RB * q.k else 411f - q.cx + WheelLayout.RB * q.k
            assertTrue("宽 $wide", wide <= 137.7f); assertTrue(WheelLayout.RB * q.k * 2 <= 445.5f)
            assertEquals(7, q.sectors.size); for (i in 0..6) q.center(i).let { (a, b) -> assertEquals(i, q.hit(a, b)) }
        }
        // 窄屏放不大：不超过三分之一
        WheelLayout.place(324f, 300f, 360f, 640f, ins, box(-30f, 30f)).let { assertTrue(360f - it.cx + WheelLayout.RB * it.k <= 120.1f) }
    }

    /** 边上放满七格；角落里格位不变，只剩露得全的四格 */
    @Test fun cornersKeepTheFixedSlots() {
        assertEquals((0..6).toList(), check(411f, 891f, 375f, 400f).sectors.map { it.slot })
        assertEquals(listOf(0, 1, 2, 3), check(411f, 891f, 375f, 807f).sectors.map { it.slot })
        assertEquals(listOf(3, 4, 5, 6), check(411f, 891f, 36f, 76f).sectors.map { it.slot })
    }

    @Test fun cornersFoldTheRestIntoMore() {
        val root = WheelMenu.PAGES.getValue(WheelMenu.ROOT).keys
        assertEquals(listOf(root), WheelMenu.batches(root, 7))
        assertEquals(listOf(listOf("feed", "drink", "todo", "more"), listOf("act", "sleep", "hide", "away")), WheelMenu.batches(root, 4))
        for (p in WheelMenu.PAGES.values) for (room in 2..7) WheelMenu.batches(p.keys, room).let { l ->
            assertTrue(l.all { it.size <= room }); assertEquals("一格不少，顺序不变", p.keys, l.flatten().filter { it != WheelMenu.MORE })
        }
    }

    /** 每一层都放得进七格、能回到第一层 */
    @Test fun everyPageFitsAndGoesBack() {
        for ((key, p) in WheelMenu.PAGES) {
            assertTrue(p.keys.size <= WheelLayout.SLOTS)
            if (key == WheelMenu.ROOT) continue
            assertEquals(WheelMenu.BACK, p.keys.last()); assertTrue("$key 从上一层点得到", key in WheelMenu.PAGES.getValue(p.parent!!).keys)
        }
        val all = WheelMenu.PAGES.values.flatMap { it.keys }
        assertEquals("同一格不重复出现", all.size, all.toSet().size)
        assertEquals(setOf("act"), WheelMenu.items(ConfigState(), all).filter { it.more }.map { it.key }.toSet())
    }

    /** 锁格子的提示：任何位置都整块在屏幕里，也不和转盘叠着 */
    @Test fun tipNeverUnderTheWheel() {
        for ((w, h) in screens) for (x in listOf(36f, w - 36)) for (y in listOf(76f, h / 2, h - 84)) for ((bw, bh) in listOf(if (w > h) 146f to 50f else 210f to 50f, 130f to 34f)) {
            val q = WheelLayout.place(x, y, w, h, ins)
            val (l, t) = WheelLayout.tip(q, bw, bh, w, h, ins)
            val at = "屏幕 $w×$h 宠物 ($x,$y) 提示 $bw×$bh 在 ($l,$t)"
            assertTrue(at, l >= 0 && t >= ins.top && l + bw <= w && t + bh <= h - ins.bottom)
            val dx = (q.cx - q.cx.coerceIn(l, l + bw)); val dy = (q.cy - q.cy.coerceIn(t, t + bh))
            assertTrue("$at 压住转盘", kotlin.math.hypot(dx, dy) >= WheelLayout.RB)
        }
    }

    /** 左右开：第一项在最上面；上下开：第一项在最左边 */
    @Test fun firstItemFirst() {
        for (x in listOf(36f, 375f)) check(411f, 891f, x, 400f).let { q -> assertEquals((0..6).toList(), (0..6).sortedBy { q.center(it).second }) }
        for (y in listOf(76f, 807f)) check(411f, 891f, 200f, y).let { q -> assertEquals((0..6).toList(), (0..6).sortedBy { q.center(it).first }) }
    }

    @Test fun locksFollowLevelAndBond() {
        fun lock(exp: Int) = WheelMenu.items(ConfigState(pets = listOf(Pet("a", "cat", "团团", exp = exp)), outingId = "a"), WheelMenu.PAGES.values.flatMap { it.keys }, java.time.LocalDate.of(2026, 12, 26)).associate { it.key to it.lock }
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
