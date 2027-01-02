package com.mengding.app.logic

import com.mengding.app.data.ConfigState
import com.mengding.app.data.FarmAnimal
import com.mengding.app.data.FarmState
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class FarmTest {
    private val h = Farm.HOUR
    private val t0 = Time.at(LocalDate.of(2026, 12, 1), "08:00")
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private fun rich(points: Int = 5000) = ConfigState().let { it.copy(economy = it.economy.copy(points = points)) }
    private fun ConfigState.goods(vararg g: Pair<String, Int>) = copy(farm = farm.copy(goods = mapOf(*g)))
    private fun ConfigState.cell(i: Int, id: String = "town_a") = Farm.cells(Farm.field(farm, id))[i]
    private val ConfigState.pts get() = economy.points
    private fun Farm.Out.must(): ConfigState { assertTrue(msg, ok); return st }

    /** 找一个种下去不会来虫（或者会来虫）的时刻 */
    private fun timeFor(cell: Int, bug: Boolean, from: Long = t0): Long =
        generateSequence(from) { it + 60_000 }.first { Farm.buggy("town_a", cell, it) == bug }

    // ---------------- 种田 ----------------

    @Test fun dryCropWaitsAndNeverDies() {
        val t = timeFor(0, false)
        var st = Farm.plant(rich(), "town_a", listOf(0), "greens", t).must()
        st = Farm.refresh(st, t + 240 * h)
        assertEquals(0L, st.cell(0).grown); assertEquals(1, Farm.stage(st.cell(0)))
        st = Farm.water(st, "town_a", 0, t + 240 * h).must()
        assertEquals(2, Farm.stage(Farm.refresh(st, t + 242 * h).cell(0)))
        assertEquals(4, Farm.stage(Farm.refresh(st, t + 244 * h).cell(0)))
    }

    @Test fun oneWateringLastsTwelveHours() {
        var st = Farm.plant(rich(), "town_a", listOf(0), "watermelon", t0).must()
        st = Farm.water(st, "town_a", 0, t0).must()
        assertEquals(12 * h, Farm.refresh(st, t0 + 100 * h).cell(0).grown)
    }

    @Test fun wateringBeforePlantingCounts() {
        var st = Farm.water(rich(), "town_a", 0, t0).must()
        st = Farm.plant(st, "town_a", listOf(0), "corn", t0 + 6 * h).must()
        assertEquals(6 * h, Farm.refresh(st, t0 + 30 * h).cell(0).grown)
    }

    @Test fun sprinklerKeepsFieldWet() {
        var st = Farm.buySprinkler(rich(200), "town_a", t0).must()
        assertEquals(50, st.pts)
        st = Farm.plant(st, "town_a", listOf(0), "lavender", t0).must()
        assertEquals(3, Farm.stage(Farm.refresh(st, t0 + 71 * h).cell(0)))
        assertEquals(4, Farm.stage(Farm.refresh(st, t0 + 72 * h).cell(0)))
        assertFalse(Farm.buySprinkler(st, "town_a", t0).ok)
    }

    @Test fun stagesFollowGrowth() {
        val c = com.mengding.app.data.FarmCell("corn", t0, 0, 100)
        assertEquals(listOf(1, 1, 2, 2, 3, 3, 4), listOf(0L, 29L, 30L, 64L, 65L, 99L, 100L).map { Farm.stage(c.copy(grown = it)) })
        assertEquals(0, Farm.stage(com.mengding.app.data.FarmCell()))
    }

    @Test fun plantingPaysPerCellAndSkipsUsedOnes() {
        val a = Farm.plant(rich(100), "town_a", listOf(0, 1), "carrot", t0)
        assertEquals(96, a.must().pts)
        val b = Farm.plant(a.st, "town_a", listOf(1, 2, 2, 9), "carrot", t0)       // 1 种过，9 还没开
        assertEquals(1, b.n); assertEquals(94, b.st.pts)
        val c = Farm.plant(rich(3), "town_a", listOf(0, 1), "carrot", t0)
        assertFalse(c.ok); assertEquals(3, c.st.pts); assertEquals("", c.st.cell(0).crop)
    }

    @Test fun landIsUnlockedOnce() {
        val st = Farm.unlock(rich(300), "town_a", t0).must()
        assertEquals(240, st.pts); assertEquals(12, Farm.field(st.farm, "town_a").open)
        assertFalse(Farm.unlock(st, "town_a", t0).ok)
        assertEquals(90, Farm.unlock(st, "town_b", t0).must().pts)
        assertEquals(800, Farm.unlock(rich(1000), "forest_a", t0).must().pts)
        assertFalse("没开的田不能种", Farm.plant(rich(), "town_b", listOf(0), "greens", t0).ok)
    }

    @Test fun fertilizerCutsRemainingTimeOnce() {
        var st = Farm.buyPack(rich(), "fert", t0).must()
        assertEquals(6, st.farm.items["fert"])
        st = Farm.water(Farm.plant(st, "town_a", listOf(0), "corn", t0).must(), "town_a", 0, t0).must()
        st = Farm.fertilize(st, "town_a", 0, t0 + 4 * h).must()
        assertEquals(10 * h, st.cell(0).need); assertEquals(5, st.farm.items["fert"])
        assertFalse(Farm.fertilize(st, "town_a", 0, t0 + 5 * h).ok)
        assertEquals(4, Farm.stage(Farm.refresh(st, t0 + 10 * h).cell(0)))
    }

    @Test fun aboutOneInFiveGetsBugs() {
        val n = (0 until 12).sumOf { c -> (0 until 500).count { Farm.buggy("town_a", c, t0 + it * 61_000L) } }
        assertTrue("$n / 6000", n in 1000..1400)
    }

    @Test fun bugsCutHarvestUnlessRemoved() {
        assertEquals(listOf(1, 2, 1, 1, 3, 2), listOf("greens", "carrot", "wheat", "corn", "sunflower", "watermelon").map { Farm.harvestOf(Farm.crop(it)!!, true) })
        val t = timeFor(0, true)
        var st = Farm.buySprinkler(rich(), "town_a", t).must()
        st = Farm.plant(st, "town_a", listOf(0), "carrot", t).must()
        assertFalse("一半以前没有虫", Farm.hasBug("town_a", 0, Farm.refresh(st, t + 3 * h).cell(0)))
        assertTrue(Farm.hasBug("town_a", 0, Farm.refresh(st, t + 4 * h).cell(0)))
        assertEquals(2, Farm.harvest(st, "town_a", 0, t + 8 * h).n)
        val clean = Farm.catchBug(st, "town_a", 0, t + 5 * h).must()
        assertEquals(4, Farm.harvest(clean, "town_a", 0, t + 8 * h).n)
        assertFalse("没有农药", Farm.spray(st, "town_a", t + 5 * h).ok)
        val sprayed = Farm.spray(Farm.buyPack(st, "spray", t + 5 * h).must(), "town_a", t + 5 * h).must()
        assertEquals(1, sprayed.farm.items["spray"])
        assertEquals(4, Farm.harvest(sprayed, "town_a", 0, t + 8 * h).n)
        val again = Farm.spray(sprayed, "town_a", t + 6 * h)
        assertFalse(again.ok); assertEquals("没有虫不用掉农药", 1, again.st.farm.items["spray"])
    }

    @Test fun harvestGivesOnlyOnce() {
        val t = timeFor(0, false)
        var st = Farm.buySprinkler(rich(), "town_a", t).must()
        st = Farm.plant(st, "town_a", listOf(0), "greens", t).must()
        assertFalse("没熟", Farm.harvest(st, "town_a", 0, t + 3 * h).ok)
        st = Farm.harvest(st, "town_a", 0, t + 4 * h).must()
        assertEquals(2, st.farm.goods["greens"])
        val again = Farm.harvest(st, "town_a", 0, t + 4 * h)
        assertFalse(again.ok); assertEquals(2, again.st.farm.goods["greens"])
    }

    @Test fun rowToolsNeedBuying() {
        assertFalse(Farm.waterRow(rich(), "town_a", 0, t0).ok)
        assertFalse(Farm.harvestRow(rich(), "town_a", 0, t0).ok)
        var st = Farm.buyTool(Farm.buyTool(rich(140), "can", t0).must(), "sickle", t0).must()
        assertEquals(0, st.pts); assertFalse(Farm.buyTool(st, "can", t0).ok)
        st = st.copy(economy = st.economy.copy(points = 6))
        st = Farm.plant(st, "town_a", (0 until 6).toList(), "greens", t0).must()
        assertEquals(6, Farm.waterRow(st, "town_a", 0, t0).n)
        assertFalse("第二排没开", Farm.waterRow(st, "town_a", 1, t0).ok)
        st = Farm.waterRow(st, "town_a", 0, t0).must()
        assertTrue(Farm.harvestRow(st, "town_a", 0, t0 + 4 * h).n in 6..12)
    }

    @Test fun fullBarnRejectsWholeCell() {
        val t = timeFor(0, false)
        var st = Farm.buySprinkler(rich(), "town_a", t).must()
        st = Farm.plant(st, "town_a", listOf(0), "greens", t).must().goods("wheat" to 99)
        val no = Farm.harvest(st, "town_a", 0, t + 4 * h)
        assertFalse(no.ok); assertEquals(99, Farm.stored(no.st.farm)); assertEquals(4, Farm.stage(no.st.cell(0)))
        val big = Farm.growBarn(no.st, t + 4 * h).must()
        assertEquals(200, Farm.capacity(big.farm))
        assertEquals(101, Farm.stored(Farm.harvest(big, "town_a", 0, t + 4 * h).must().farm))
        val max = Farm.growBarn(big, t + 4 * h).must()
        assertEquals(400, Farm.capacity(max.farm)); assertFalse(Farm.growBarn(max, t + 4 * h).ok)
    }

    // ---------------- 时间 ----------------

    /** 田里、围栏、谷仓都有东西，谷仓快满、食槽会吃空 */
    private fun busy(): FarmState {
        var st = Farm.unlock(rich(), "town_b", t0).must()
        st = Farm.plant(st, "town_a", (0 until 6).toList(), "blueberry", t0).must()
        st = Farm.plant(st, "town_b", (0 until 12).toList(), "carrot", t0).must()
        (0 until 5).forEach { st = Farm.water(st, "town_a", it, t0).must() }
        st = Farm.buySprinkler(st, "town_b", t0).must()
        for (k in listOf("chick", "calf", "lamb")) { st = Farm.buyAnimal(st, k, Farm.PEN, t0).must(); st = Farm.buyAnimal(st, k, Farm.BARN, t0).must() }
        st = Farm.buyAnimal(st, "duck", Farm.BARN, t0).must()
        val f = st.farm
        return f.copy(goods = mapOf("wheat" to 88), trough = mapOf(Farm.PEN to 20 * Farm.PORTION, Farm.BARN to 60 * Farm.PORTION + 12_345),
            animals = f.animals.mapIndexed { i, a -> a.copy(grown = i * 7 * h) })
    }

    @Test fun manySmallStepsEqualOneBigStep() {
        val f = busy(); val end = t0 + 12 * Farm.DAY
        val once = Farm.settle(f, end)
        assertEquals("谷仓应该正好装到放不下", true, Farm.room(once) < 2)
        for (step in listOf(37 * 60_000L, 5 * h + 1, 26 * h + 777)) {
            var s = f; var t = t0
            while (t < end) { t = minOf(end, t + step); s = Farm.settle(s, t) }
            assertEquals("每步 $step", once, s)
        }
    }

    @Test fun clockMovedBackNeitherTakesNorGives() {
        var st = Farm.buySprinkler(rich(), "town_a", t0).must()
        st = Farm.plant(st, "town_a", listOf(0), "lavender", t0).must()
        val at10 = Farm.settle(st.farm, t0 + 10 * h)
        val back = Farm.settle(at10, t0 + 2 * h)
        assertSame(at10, back)
        assertEquals("追上来之前不多长", 10 * h, Farm.settle(back, t0 + 10 * h).fields.first { it.id == "town_a" }.cells[0].grown)
        assertEquals(11 * h, Farm.settle(back, t0 + 11 * h).fields.first { it.id == "town_a" }.cells[0].grown)
    }

    @Test fun clockThatWasFarAheadDoesNotFreezeTheFarm() {
        var st = Farm.water(rich(), "town_a", 0, t0 + 365 * Farm.DAY).must()          // 手机时间曾经快了一年
        st = Farm.plant(st, "town_a", listOf(0), "corn", t0).must()
        assertEquals("浇的水还剩 12 小时，不会变成一年", 12 * h, Farm.refresh(st, t0 + 40 * h).cell(0).grown)
    }

    // ---------------- 动物 ----------------

    @Test fun troughHoldsThreeDays() {
        var st = Farm.buyAnimal(Farm.buyPack(rich(), "feed", t0, 3).must(), "calf", Farm.BARN, t0).must()
        assertEquals(9, Farm.fillTrough(st, Farm.BARN, t0).n)
        assertFalse(Farm.fillTrough(Farm.fillTrough(st, Farm.BARN, t0).must(), Farm.BARN, t0).ok)
        st = Farm.buyAnimal(st, "calf", Farm.PEN, t0).must()
        assertEquals("围栏吃一半，3 天 4.5 份，整份放 4", 4, Farm.fillTrough(st, Farm.PEN, t0).n)
        assertFalse("没有动物", Farm.fillTrough(rich(), Farm.PEN, t0).ok)
    }

    @Test fun wheatCanReplaceFeed() {
        val st = Farm.buyAnimal(rich(), "calf", Farm.BARN, t0).must().goods("wheat" to 5)
        assertFalse(Farm.fillTrough(st, Farm.BARN, t0).ok)
        val out = Farm.fillTrough(st, Farm.BARN, t0, wheat = true)
        assertEquals(5, out.n); assertEquals(0, out.st.farm.goods["wheat"])
    }

    @Test fun penAnimalGrowsOnlyWhenFedAndKeepsThree() {
        var st = Farm.buyAnimal(Farm.buyPack(rich(), "feed", t0).must(), "chick", Farm.PEN, t0).must()
        assertEquals("没吃的不长", 0L, Farm.refresh(st, t0 + 50 * h).farm.animals[0].grown)
        st = Farm.fillTrough(st, Farm.PEN, t0 + 50 * h).must()                          // 1 份，围栏里够 2 天
        st = Farm.refresh(st, t0 + 500 * h)
        assertTrue(Farm.adult(st.farm.animals[0])); assertTrue(Farm.hungry(st.farm, Farm.PEN)); assertEquals(0, st.farm.animals[0].ready)
        st = Farm.fillTrough(st, Farm.PEN, t0 + 500 * h).must()
        assertEquals(1, Farm.refresh(st, t0 + 512 * h).farm.animals[0].ready)
        st = Farm.refresh(st, t0 + 900 * h)
        assertEquals(Farm.READY_MAX, st.farm.animals[0].ready)
        val id = st.farm.animals[0].id
        val got = Farm.collect(st, id, t0 + 900 * h)
        assertEquals(3, got.n); assertEquals(3, got.must().farm.goods["egg"])
        assertFalse("不能重复收", Farm.collect(got.st, id, t0 + 900 * h).ok)
    }

    @Test fun collectTakesWhatFits() {
        val a = FarmAnimal("a1", "calf", Farm.PEN, 0, 4 * Farm.DAY, 0, 3)
        val st = rich().let { it.copy(farm = FarmState(at = t0, goods = mapOf("wheat" to 95), animals = listOf(a))) }
        val out = Farm.collect(st, "a1", t0)
        assertEquals(4, out.n); assertEquals(1, out.st.farm.animals[0].ready)            // 一份 2 瓶，剩 5 个位置放 2 份
        assertFalse(Farm.collect(out.st, "a1", t0).ok)
    }

    @Test fun barnAnimalStoresByItselfAndWaitsWhenFull() {
        val a = FarmAnimal("a1", "calf", Farm.BARN, 0, 4 * Farm.DAY)
        val st = rich().let { it.copy(farm = FarmState(at = t0, goods = mapOf("pumpkin" to 97), animals = listOf(a), trough = mapOf(Farm.BARN to 9 * Farm.PORTION))) }
        val full = Farm.refresh(st, t0 + 48 * h)
        assertEquals(2, full.farm.goods["milk"]); assertEquals(99, Farm.stored(full.farm))
        assertTrue(Farm.waiting(full.farm.animals[0]))
        val sold = Farm.sell(full, "m_grain", "pumpkin", 1, t0 + 48 * h).must()
        val next = Farm.refresh(sold, t0 + 48 * h + 1)
        assertEquals("腾出地方就放进去，等的时候做好的那份没丢", 4, next.farm.goods["milk"])
        assertFalse(Farm.waiting(next.farm.animals[0]))
    }

    @Test fun roomIsLimitedAndCanGrow() {
        var st = rich()
        repeat(6) { st = Farm.buyAnimal(st, "chick", Farm.BARN, t0).must() }
        assertFalse(Farm.buyAnimal(st, "chick", Farm.BARN, t0).ok)
        st = Farm.widen(st, Farm.BARN, t0).must()
        assertEquals(10, Farm.slots(st.farm, Farm.BARN)); assertFalse(Farm.widen(st, Farm.BARN, t0).ok)
        st = Farm.buyAnimal(st, "chick", Farm.BARN, t0).must()
        assertEquals(7, st.farm.animals.map { it.slot }.toSet().size); assertEquals(7, st.farm.animals.map { it.id }.toSet().size)
        assertEquals(8, Farm.slots(st.farm, Farm.PEN))
        val moved = Farm.moveAnimal(st, st.farm.animals[0].id, Farm.PEN, t0).must()
        assertEquals(6, Farm.herd(moved.farm, Farm.BARN).size)
    }

    @Test fun grownAnimalCanLeaveForHalfPrice() {
        val st = Farm.buyAnimal(rich(160), "calf", Farm.PEN, t0).must()
        val id = st.farm.animals[0].id
        assertFalse("还小", Farm.farewell(st, id, t0).ok)
        val big = st.copy(farm = st.farm.copy(animals = st.farm.animals.map { it.copy(grown = 4 * Farm.DAY) }))
        val out = Farm.farewell(big, id, t0).must()
        assertEquals(80, out.pts); assertTrue(out.farm.animals.isEmpty())
        assertFalse(Farm.farewell(out, id, t0).ok)
    }

    // ---------------- 卖货 ----------------

    @Test fun quotaIsSixtyForEveryoneAndResetsNextDay() {
        val a = Farm.sell(rich(0).goods("wool" to 10, "greens" to 50), "m_grain", "wool", 10, t0)      // 粮商不挑这两样，按原价
        assertEquals(3, a.n); assertEquals(48, a.st.pts); assertEquals(12, Farm.quotaLeft(a.st.farm))
        val b = Farm.sell(a.st, "m_grain", "greens", 50, t0)
        assertEquals(12, b.n); assertEquals(60, b.st.pts); assertEquals(0, Farm.quotaLeft(b.st.farm))
        assertFalse(Farm.sell(b.st, "m_grain", "greens", 1, t0 + 15 * h).ok)              // 当天 23:00
        assertFalse("时间往回调不会多出额度", Farm.sell(b.st, "m_grain", "greens", 1, t0 - 24 * h).ok)
        val c = Farm.sell(b.st, "m_grain", "greens", 1, t0 + 17 * h).must()                // 第二天 01:00
        assertEquals(61, c.pts); assertEquals(37, c.farm.goods["greens"])
    }

    @Test fun onlyBuyersBuy() {
        val st = rich(0).goods("wheat" to 5, "egg" to 5)
        for (m in listOf("m_seed", "m_herd")) { val o = Farm.sell(st, m, "egg", 1, t0); assertFalse(m, o.ok); assertEquals(5, o.st.farm.goods["egg"]) }
        val buyers = listOf("m_grain", "m_wood", "m_sea", "m_caravan")
        for (m in buyers) assertTrue(m, Farm.sell(st, m, "egg", 1, t0).ok)
        assertEquals("订单会轮到每一位", buyers.toSet(), (0L until 60).map { Farm.refresh(rich(), t0 + it * Farm.DAY).farm.trade.order.merchant }.toSet())
        assertFalse(Farm.sell(st, "m_nobody", "egg", 1, t0).ok)
    }

    /** 60 萌点是四位收货商一起用的 */
    @Test fun buyersShareOneQuota() {
        var st = rich(0).goods("greens" to 100)
        for (m in listOf("m_grain", "m_wood", "m_sea")) st = Farm.sell(st, m, "greens", 20, t0).must()
        assertEquals(60, st.pts); assertEquals(0, Farm.quotaLeft(st.farm)); assertFalse(Farm.sell(st, "m_caravan", "greens", 1, t0).ok)
    }

    /** 和场景里摆的田一样：几列几行；五块田每次都一起发 */
    @Test fun plotsMatchTheScene() {
        val scene = mapOf("town_a" to (6 to 2), "town_b" to (4 to 3), "forest_a" to (4 to 2), "harbor_a" to (3 to 2), "sands_a" to (5 to 2))
        assertEquals(scene, Farm.plots.associate { it.id to (it.cols to it.size / it.cols) })
        Farm.plots.forEach { p -> assertEquals(0, p.size % p.cols); assertTrue(p.open); assertTrue(Farm.snapshot(FarmState()).contains("\"${p.id}\"")) }
        var st = Farm.unlock(rich(), "town_b", t0).must()
        st = Farm.waterRow(Farm.buyTool(st, "can", t0).must(), "town_b", 1, t0).must()
        assertEquals("一排 4 格", listOf(4, 5, 6, 7), Farm.cells(Farm.field(st.farm, "town_b")).withIndex().filter { it.value.wetUntil > t0 }.map { it.index })
    }

    @Test fun seedsAreKeptAndUsedFirst() {
        val a = Farm.buySeeds(rich(100), "carrot", 5, t0).must()
        assertEquals("5 份八折", 92, a.pts); assertEquals(5, a.farm.seeds["carrot"])
        assertEquals(84, Farm.buySeeds(a, "greens", 10, t0).must().pts)
        val b = Farm.plant(a, "town_a", listOf(0, 1), "carrot", t0).must()
        assertEquals("有种子就不花钱", 92, b.pts); assertEquals(3, b.farm.seeds["carrot"])
        assertEquals(2, Farm.plantCost(b.farm, "carrot", 4))
        val c = Farm.plant(b, "town_a", (0..5).toList(), "carrot", t0)
        assertEquals("空着 4 格：3 份种子，再原价买 1 份", 4, c.n); assertEquals(90, c.st.pts); assertEquals(0, c.st.farm.seeds["carrot"])
        val poor = Farm.plant(rich(1).copy(farm = b.farm), "town_a", (0..5).toList(), "carrot", t0)
        assertFalse(poor.ok); assertEquals("钱不够，种子也不动", 3, poor.st.farm.seeds["carrot"])
        assertFalse(Farm.buySeeds(rich(7), "carrot", 5, t0).ok); assertFalse(Farm.buySeeds(rich(), "carrot", 0, t0).ok)
    }

    @Test fun signWorksOnTheWholeFieldWithTools() {
        var st = Farm.plant(rich(), "town_a", (0..5).toList(), "greens", t0).must()
        assertFalse(Farm.waterAll(st, "town_a", t0).ok)
        st = Farm.waterAll(Farm.buyTool(st, "can", t0).must(), "town_a", t0).must()
        assertFalse(Farm.harvestAll(st, "town_a", t0 + 4 * h).ok)
        val o = Farm.harvestAll(Farm.buyTool(st, "sickle", t0 + 4 * h).must(), "town_a", t0 + 4 * h)
        assertTrue(o.ok); assertTrue(o.st.farm.fields.single().cells.all { it.crop.isEmpty() }); assertEquals(o.n, o.st.farm.goods["greens"])
    }

    @Test fun orderOnlyAsksForWhatTodayCanGive() {
        fun order(f: FarmState, now: Long) = Farm.refresh(rich().copy(farm = f), now).farm.trade.order
        fun full(crop: String, grown: Long) = Farm.cells(Farm.field(FarmState(), "town_a")).map { com.mengding.app.data.FarmCell(crop, t0, grown, Farm.crop(crop)!!.hours * h) }
        fun farm(crop: String, grown: Long, goods: Map<String, Int> = emptyMap()) =
            FarmState(at = t0, goods = goods, fields = listOf(com.mengding.app.data.FarmField("town_a", 6, cells = full(crop, grown))))
        assertEquals("地占满了、72 小时才熟，今天交不出", 0, order(farm("lavender", 0), t0).n)
        order(farm("lavender", 60 * h), t0).let { assertEquals("lavender", it.good); assertEquals(3, it.n) }        // 还差 12 小时，晚上 8 点熟
        assertEquals("差 17 小时，过了 24 点", 0, order(farm("lavender", 55 * h), t0).n)
        order(farm("lavender", 0, mapOf("wool" to 1)), t0).let { assertEquals("wool", it.good); assertEquals(1, it.n) }
        assertEquals("晚上 9 点才打开，4 小时的也来不及", 0, order(FarmState(), t0 + 13 * h).n)
        for (d in 0L until 20) assertEquals("晚上 7 点只来得及种青菜", "greens", order(FarmState(), t0 + d * Farm.DAY + 11 * h).good)
        assertFalse(Farm.deliver(rich().copy(farm = farm("lavender", 0)), t0).ok)
    }

    @Test fun boughtFoodCannotBeSold() {
        val st = rich().let { it.copy(economy = it.economy.copy(pantry = mapOf("carrot" to 10))) }
        assertFalse(Farm.sell(st, "m_grain", "carrot", 1, t0).ok)
        val out = Farm.toPantry(st.goods("carrot" to 3, "sunflower" to 2, "wheat" to 1), "carrot", 9, t0).must()
        assertEquals(13, out.economy.pantry["carrot"]); assertEquals(0, out.farm.goods["carrot"])
        assertFalse("拿走就不能再卖", Farm.sell(out, "m_grain", "carrot", 1, t0).ok)
        assertEquals(2, Farm.toPantry(out, "sunflower", 2, t0).must().economy.pantry["sunflower_seed"])
        assertFalse(Farm.toPantry(out, "wheat", 1, t0).ok)
    }

    @Test fun wantedGoodsPayHalfMore() {
        val day = LocalDate.of(2026, 12, 1)
        Farm.merchants.filter { it.buys }.forEach { m ->
            val w = Farm.wanted(m, day)
            assertEquals(2, w.toSet().size); assertEquals(w, Farm.wanted(m, day)); assertTrue(w.all { it in m.likes })
            w.forEach { k -> val g = Farm.good(k)!!; assertEquals(Math.ceil(g.price * 1.5).toInt(), Farm.priceFor(m, g, day)) }
        }
        val m = Farm.merchant("m_grain")!!
        assertTrue("会换着来", (0L until 30).map { Farm.wanted(m, day.plusDays(it)).toSet() }.toSet().size > 3)
    }

    @Test fun orderPaysThirtyPercentMoreOutsideQuota() {
        for (d in 0L until 40) {
            val st = Farm.refresh(rich(0), t0 + d * Farm.DAY)
            val o = st.farm.trade.order; val price = Farm.good(o.good)!!.price
            assertEquals("${o.good} × ${o.n}", (o.n * price * 13 + 9) / 10, o.reward)
            assertTrue("开局只有 6 格地，也得种得出来", Farm.crop(o.good)!!.let { it.hours <= 12 && o.n <= 6 * it.yields })
        }
        val st = Farm.refresh(rich(0), t0); val o = st.farm.trade.order
        assertFalse(Farm.deliver(st, t0).ok)
        val done = Farm.deliver(st.goods(o.good to o.n + 1), t0).must()
        assertEquals(o.reward, done.pts); assertEquals(1, done.farm.goods[o.good]); assertTrue(done.farm.trade.sold.isEmpty())
        assertFalse("一天一张", Farm.deliver(done.goods(o.good to 50), t0).ok)
        assertFalse(Farm.refresh(done, t0 + Farm.DAY).farm.trade.order.done)
    }

    // ---------------- 数据 ----------------

    @Test fun catalogIsConsistent() {
        assertEquals(Farm.goods.size, Farm.goods.map { it.key }.toSet().size)
        Farm.merchants.forEach { m -> m.likes.forEach { assertNotNull(it, Farm.good(it)) } }
        Farm.plots.forEach { assertEquals(it.id, 0, it.size % it.cols) }
        val foods = java.io.File("src/main/assets/foods/foods.json").readText()
        Farm.goods.mapNotNull { it.food }.forEach { assertTrue(it, Regex("\"key\"\\s*:\\s*\"$it\"").containsMatchIn(foods)) }
    }

    @Test fun oldSaveOpensAndNewSaveRoundTrips() {
        val old = json.decodeFromString(ConfigState.serializer(), "{}")
        assertEquals(FarmState(), old.farm); assertEquals(6, Farm.cells(Farm.field(old.farm, "town_a")).size)
        val st = rich().copy(farm = Farm.settle(busy(), t0 + 30 * h))
        assertEquals(st, json.decodeFromString(ConfigState.serializer(), json.encodeToString(ConfigState.serializer(), st)))
    }

    private fun act(o: Farm.Out): String { assertTrue(o.msg, o.ok); return Farm.actJson(o.act!!, "farm-1") }
    private fun cellsAct(name: String, cells: String) = """{"op":"farm_act","id":"farm-1","act":"$name","field":"town_a","cells":[$cells]}"""

    @Test fun fieldActsListTheCellsReallyTouched() {
        val t = timeFor(1, true)
        assertEquals(cellsAct("sow", "6,7,8,9,10,11"), act(Farm.unlock(rich(), "town_a", t)))
        val sown = Farm.plant(rich(), "town_a", listOf(1), "greens", t)
        assertEquals(cellsAct("sow", "1"), act(sown))
        assertEquals("种过的格子不列", cellsAct("sow", "0,2,3,4,5"), act(Farm.plant(sown.st, "town_a", (0..5).toList(), "greens", t)))
        val wet = Farm.water(sown.st, "town_a", 1, t)
        assertEquals(cellsAct("water", "1"), act(wet))
        val stocked = Farm.buyPack(Farm.buyPack(wet.st, "fert", t).must(), "spray", t).must()
        assertEquals(cellsAct("fert", "1"), act(Farm.fertilize(stocked, "town_a", 1, t)))
        assertEquals("只列有虫的", cellsAct("spray", "1"), act(Farm.spray(stocked, "town_a", t + 3 * h)))
        assertEquals(cellsAct("catch", "1"), act(Farm.catchBug(stocked, "town_a", 1, t + 3 * h)))
        val tool = Farm.buyTool(stocked, "sickle", t).must()
        assertEquals("没熟的不列", cellsAct("harvest", "1"), act(Farm.harvestAll(tool, "town_a", t + 4 * h)))
    }

    @Test fun animalActs() {
        val a = Farm.buyAnimal(rich(), "chick", Farm.PEN, t0).must()
        val fed = Farm.fillTrough(Farm.buyPack(a, "feed", t0).must(), Farm.PEN, t0)
        assertEquals("""{"op":"farm_act","id":"farm-1","act":"feed","place":"pen"}""", act(fed))
        val full = fed.st.copy(farm = fed.st.farm.copy(animals = fed.st.farm.animals.map { it.copy(ready = 1) }))
        assertEquals("""{"op":"farm_act","id":"farm-1","act":"collect","animal":"${a.farm.animals[0].id}"}""", act(Farm.collect(full, a.farm.animals[0].id, t0)))
    }

    @Test fun nothingToPlayWhenNothingChanged() {
        val full = Farm.plant(rich(), "town_a", listOf(0), "greens", t0).must().let { Farm.water(it, "town_a", 0, t0).must() }.goods("wheat" to 100)
        listOf(Farm.plant(rich(0), "town_a", listOf(0), "greens", t0), Farm.unlock(rich(0), "town_a", t0), Farm.spray(rich(), "town_a", t0),
            Farm.harvest(full, "town_a", 0, t0 + 5 * h), Farm.collect(rich(), "a1", t0)).forEach { assertFalse(it.msg, it.ok); assertEquals(null, it.act) }
        assertEquals("买东西不演", null, Farm.buyTool(rich(), "can", t0).act)
    }

    @Test fun snapshotMatchesTheAgreedShape() {
        val t = timeFor(0, true)
        var st = Farm.buyPack(rich(), "fert", t).must()
        st = Farm.plant(st, "town_a", listOf(0), "corn", t).must()
        st = Farm.water(st, "town_a", 0, t).must()
        st = Farm.fertilize(st, "town_a", 0, t).must()                                   // 12 小时变 9 小时
        st = Farm.buyAnimal(st, "chick", Farm.PEN, t).must()
        st = Farm.refresh(st, t + 6 * h)
        val o = Json.parseToJsonElement(Farm.snapshot(st.farm)).jsonObject
        assertEquals("farm", o["op"]!!.jsonPrimitive.content)
        val fields = o["fields"]!!.jsonArray.map { it.jsonObject }
        assertEquals(Farm.plots.map { it.id }, fields.map { it["id"]!!.jsonPrimitive.content })
        assertEquals(listOf(true, false, false, false, false), fields.map { it["open"]!!.jsonPrimitive.boolean })
        val cells = fields[0]["cells"]!!.jsonArray
        assertEquals(6, cells.size)
        assertEquals(listOf("corn", "3", "1", "1", "1"), cells[0].jsonArray.map { it.jsonPrimitive.content })
        assertEquals(listOf("", "0", "0", "0", "0"), cells[1].jsonArray.map { it.jsonPrimitive.content })
        val a = o["animals"]!!.jsonArray[0].jsonObject
        assertEquals(setOf("id", "kind", "adult", "place", "slot", "full", "ready", "hungry"), a.keys)
        assertTrue(a["hungry"]!!.jsonPrimitive.boolean)
        assertEquals(0, o["trough"]!!.jsonObject["pen"]!!.jsonPrimitive.int); assertEquals(0, o["barn"]!!.jsonPrimitive.int)
    }
}
