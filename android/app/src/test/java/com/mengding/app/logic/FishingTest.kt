package com.mengding.app.logic

import com.mengding.app.data.ConfigState
import com.mengding.app.data.DexState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate

/** 钓鱼：什么时候算钓到、重复消息、每天前几条有奖励 */
class FishingTest {
    private val day = LocalDate.of(2026, 12, 31)
    private fun line(rod: String = "rod_bamboo") = Fishing.Line().apply { assertTrue(start("a", Fishing.window(rod, false))) }

    @Test fun pullInTimeCatches() {
        val l = line(); assertTrue(l.bite("a", 1000))
        assertEquals(Fishing.Pull.CAUGHT, l.pull("a", 3500)); assertNull(l.cast)
    }

    @Test fun tooEarlyOrTooLateLosesIt() {
        assertEquals(Fishing.Pull.EARLY, line().pull("a", 500))
        val l = line(); l.bite("a", 1000)
        assertEquals(Fishing.Pull.LATE, l.pull("a", 3501))
    }

    /** 室外 13 处都能钓（雪岭曾经漏在名单外，一抛竿就被收回来），屋子里不行 */
    @Test fun everyOutdoorPlaceAllowsFishing() {
        val (out, rooms) = Places.ALL.values.partition { it.outdoor }
        assertEquals(13, out.size); assertTrue(rooms.isNotEmpty())
        out.forEach { assertTrue(it.id, Fishing.allowed(it.id)) }; assertTrue(Fishing.allowed("snowridge"))
        rooms.forEach { assertFalse(it.id, Fishing.allowed(it.id)) }; assertFalse(Fishing.allowed(""))
    }

    @Test fun eachCastSettlesOnce() {
        val l = line(); l.bite("a", 1000); l.pull("a", 1500)
        assertNull("重复收竿", l.pull("a", 1600))
        assertFalse("同一个编号不能再抛一次", l.start("a", 2500)); assertFalse(l.bite("a", 1700)); assertFalse(l.start("", 2500))
        assertTrue(l.start("b", 2500)); assertNull("别的编号不算", l.pull("a", 1800))
        assertEquals("b", l.stop()); assertNull("收竿走开后不结算", l.pull("b", 1900)); assertNull(l.stop())
    }

    @Test fun betterRodsGiveMoreTime() {
        assertEquals(listOf(2500L, 3000L, 3500L, 4000L), listOf("rod_bamboo", "rod_maple", "rod_coral", "rod_sakura").map { Fishing.window(it, false) })
        assertEquals(8000L, Fishing.window("rod_bamboo", true)); assertEquals("不认识的竿按最短的算", 2500L, Fishing.window("x", false))
        val shop = Regex("\"key\":\\s*\"(rod_\\w+)\"").findAll(File("src/main/assets/outfits/outfits.json").readText()).map { it.groupValues[1] }.toSet()
        assertEquals("商店里的竿都有收竿时间", shop, Fishing.WINDOW.keys)
    }

    @Test fun fifthFishGoesBack() {
        var st = ConfigState()
        val four = (0 until 4).map { Fishing.land(st, day).let { (n, f) -> st = n; assertTrue(f.kept); assertEquals(5, f.points); f.item.key } }
        assertEquals("按今天的种子依次取", (0 until 4).map { Dex.hidden(Fishing.DEX, it, day).key }, four)
        val (same, f) = Fishing.land(st, day)
        assertSame("存档不变", st, same); assertFalse(f.kept); assertEquals(0, f.points); assertEquals(Fishing.DEX, f.item.scene)
        assertEquals(20, st.economy.points - ConfigState().economy.points)
        assertEquals(4, Fishing.left(st, day.plusDays(1)))
    }

    /** 升级前今天已经钓过两处（不一定是头两处）：只剩两条 */
    @Test fun oldSaveKeepsTodaysCount() {
        var st = ConfigState(dex = DexState(day = day.toString(), taken = listOf("RikaTown:1", "RikaTown:3", "coralharbor:0"), pts = 15))
        assertEquals(2, Fishing.left(st, day))
        val a = Fishing.land(st, day); st = a.first; val b = Fishing.land(st, day); st = b.first
        assertEquals(listOf(0, 2).map { Dex.hidden(Fishing.DEX, it, day).key }, listOf(a.second.item.key, b.second.item.key))
        assertEquals("和采集合计每天最多 20", listOf(5, 0), listOf(a.second.points, b.second.points))
        assertFalse(Fishing.land(st, day).second.kept)
    }
}
