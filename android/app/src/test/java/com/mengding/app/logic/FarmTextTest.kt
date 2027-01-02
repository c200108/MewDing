package com.mengding.app.logic

import com.mengding.app.data.ConfigState
import com.mengding.app.data.FarmState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate

class FarmTextTest {
    private val h = Farm.HOUR
    private val t0 = Time.at(LocalDate.of(2026, 12, 1), "08:00")
    private val rich = ConfigState().let { it.copy(economy = it.economy.copy(points = 5000)) }
    /** 几格都不来虫的时刻 */
    private val calm = generateSequence(t0) { it + 60_000 }.first { t -> (0..2).none { Farm.buggy("town_a", it, t) } }
    private fun what(f: FarmState) = FarmText.todos(f).map { it.spot }

    @Test fun spanRoundsUpAndNeverSaysZero() {
        assertEquals("1 分钟", FarmText.span(0)); assertEquals("1 分钟", FarmText.span(59_000)); assertEquals("2 分钟", FarmText.span(60_001))
        assertEquals("1 小时", FarmText.span(h)); assertEquals("3 小时 20 分钟", FarmText.span(3 * h + 20 * 60_000))
        assertEquals("1 天", FarmText.span(24 * h)); assertEquals("2 天 5 小时", FarmText.span(53 * h))
    }

    @Test fun dryThenRipe() {
        assertTrue("空地没有要做的", what(Farm.refresh(rich, calm).farm).isEmpty())
        var st = Farm.plant(rich, "town_a", listOf(1, 2), "greens", calm).st
        assertEquals(listOf(FarmSpot("cell", "town_a", 1)), what(st.farm)); assertTrue(FarmText.dry(st.farm, "town_a", Farm.cells(Farm.field(st.farm, "town_a"))[1]))
        st = Farm.water(Farm.water(st, "town_a", 1, calm).st, "town_a", 2, calm).st
        assertTrue("浇过了", what(st.farm).isEmpty())
        val ripe = Farm.refresh(st, calm + 30 * h).farm
        assertEquals("熟了以后土干着也不催", listOf(FarmSpot("cell", "town_a", 1)), what(ripe)); assertTrue(FarmText.todos(ripe)[0].text.contains("熟"))
    }

    @Test fun hungryAnimalsAndFullBarnShowUp() {
        assertNull(Farm.troughLeft(rich.farm, Farm.PEN))
        var st = Farm.buyAnimal(rich, "chick", Farm.PEN, t0).st
        assertEquals(listOf(FarmSpot("trough", Farm.PEN)), what(st.farm)); assertEquals(0L, Farm.troughLeft(st.farm, Farm.PEN))
        st = Farm.fillTrough(Farm.buyPack(st, "feed", t0).st, Farm.PEN, t0).st
        assertTrue(what(st.farm).isEmpty()); assertTrue(Farm.troughLeft(st.farm, Farm.PEN)!! > 24 * h)
        val full = st.farm.copy(goods = mapOf("wheat" to 100))
        assertEquals(listOf("store"), what(full).map { it.kind })
    }

    @Test fun everySpotKnowsItsScene() {
        val st = Farm.buyAnimal(Farm.buyAnimal(rich, "chick", Farm.PEN, t0).st, "duck", Farm.BARN, t0).st.farm
        fun at(kind: String, id: String) = FarmText.sceneOf(st, FarmSpot(kind, id))
        assertEquals(Places.TOWN, at("sign", "town_b")); assertEquals("pineforest", at("cell", "forest_a"))
        st.animals.forEach { assertEquals(if (it.place == Farm.BARN) "barn" else Places.TOWN, at("animal", it.id)) }
        assertEquals(Places.TOWN, at("trough", Farm.PEN)); assertEquals("barn", at("trough", Farm.BARN)); assertEquals("barn", at("store", Farm.BARN))
        assertEquals(listOf(Places.TOWN, "farmhouse", Places.TOWN, "pineforest", "coralharbor", "goldsands"), Farm.merchants.map { at("merchant", it.id) })
        Farm.merchants.forEach { assertTrue(it.id, it.at in Places.ALL) }
        assertTrue(Places.joined("towngate", Places.TOWN)); 
        // 室外 13 处两两都连着，和导航数据里那一整片对得上；屋子和外面不算
        val nav = MapNav.read(java.io.File("src/main/assets/hd2d/nav.bin").readBytes()); val out = Places.ALL.values.filter { it.outdoor }.map { it.id }
        assertEquals(13, out.size)
        for (a in out) for (b in out) assertEquals("$a $b", nav.area(a)!!.id == nav.area(b)!!.id, Places.joined(a, b))
        assertTrue(Places.joined("coralharbor", "goldsands")); assertFalse(Places.joined("PetRoom", "barn")); assertFalse(Places.joined("farmhouse", Places.TOWN))
        assertNull(at("animal", "nobody"))
        Farm.plots.forEach { assertTrue(it.id, Places.isOutdoor(it.region)) }
    }

    /** 界面上要画的每一样都有图：农场自己的，或者商店里现成的食物图 */
    @Test fun everythingHasAnIcon() {
        val a = File("src/main/assets")
        val keys = Farm.goods.map { it.key } + Farm.animals.map { it.key } + Farm.packs.map { it.key } + Farm.tools.map { it.key }
        val gone = keys.filterNot { k -> File(a, "farm/farm_${if (k == "can") "can2" else k}.png").exists() || File(a, "foods/${k}_icon.png").exists() }
        assertEquals(emptyList<String>(), gone)
        assertFalse("没有场景支持时默认不显示", com.mengding.app.data.Settings().farmScene)
        assertFalse("farm" in HomeWidgets.DEFAULT); assertTrue("farm" in HomeWidgets.ALL)
    }
}
