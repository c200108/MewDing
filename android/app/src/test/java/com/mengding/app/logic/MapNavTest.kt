package com.mengding.app.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.hypot

/** 世界地图导航：数据读得出来、坐标对得上、哪儿都走得到、路线不穿墙 */
class MapNavTest {
    private val nav = MapNav.read(File("src/main/assets/hd2d/nav.bin").readBytes())
    private val town = nav.area("RikaTown")!!      // 大场景：小镇、林地、雪岭……连在一张图里
    private val square = nav.goal("town", "喷泉广场")!!
    private val whole = nav.maps.size == 1        // 珊瑚港、金沙原也接进大场景了；没接进来的场景包它们是单独两张图，走光圈

    @Test fun reads() {
        assertEquals(if (whole) listOf("world") else listOf("world", "coralharbor", "goldsands"), nav.maps.map { it.id })
        assertEquals(107, nav.maps.sumOf { it.dest.size })
        // 每间屋子都有门，门口走得到；大地图之间的光圈两头都有
        for (p in Places.ALL.values) if (p.outdoor) assertNotNull(p.id, nav.area(p.id)) else assertNotNull(p.id, nav.door(p.id))
        for (a in nav.maps) for (g in a.gates) { val b = nav.area(g.map)!!; assertTrue(a.id + ">" + g.to, b.gates.any { it.map == a.id && it.at.to(g.out) < 2 }); assertTrue(b.snap(g.out.x, g.out.y, 2f) >= 0) }
        for (id in listOf("RikaTown", "pineforest", "mapleterrace", "deerlake", "snowridge", "earhill", "southcoast") + (if (whole) listOf("coralharbor", "goldsands") else emptyList())) assertEquals("world", nav.area(id)!!.id)
        assertNull(nav.spot("别处", 0f, 0f))
        for (a in nav.maps) for (d in a.dest) { assertTrue("${d.name} 门口走不到", a.open(a.cell(d.at.x, d.at.y))); assertEquals(d.name, d.place, a.place(d.at.x, d.at.y)); assertTrue(Places.isOutdoor(d.place)); if (d.room.isNotEmpty()) assertEquals(d.place, Places.region(d.room)) }
    }

    /** 站在一栋房子门口，地图上的小标就在那栋房子旁边；点大场景地图上的一处，换过去再换回来是同一处 */
    @Test fun coordinates() {
        for (a in nav.maps) for (d in a.dest) { val m = a.pin(d.at.x, d.at.y); assertTrue("${d.name} 差 ${hypot(m.x - d.u, m.y - d.v)}", hypot(m.x - d.u, m.y - d.v) < 12) }
        var n = 0
        for (c in 0 until town.nx * town.ny step 97) if (town.open(c)) {
            val p = town.center(c); val m = town.toMap(p.x, p.y); val g = nav.tapped(m.x, m.y)
            assertNotNull("$p", g); assertTrue("$p → ${g!!.at}", g.at.to(p) < 2.5f); n++
        }
        assertTrue(n > 300)
        assertNull("海上", nav.tapped(1000f, 2200f)); assertNull("雪山顶上", nav.tapped(1100f, 1050f)); assertEquals("snowridge", nav.goal("snow", "雪人")!!.place)
    }

    /** 从广场去哪儿都有路；一步不穿墙；跨图的那几段首尾接得上 */
    @Test fun reachesEverywhere() {
        val t0 = System.nanoTime()
        for (a in nav.maps) for (d in a.dest) {
            val p = nav.plan("RikaTown", square.at, d); assertNotNull(d.name, p); p!!
            assertEquals(d.map, p.legs.last().map); assertEquals("", p.legs.last().gate); assertEquals(if (d.map == "world") 0 else p.hops.coerceIn(1, 2), p.hops)
            for ((i, l) in p.legs.withIndex()) {
                val m = nav.area(l.map)!!
                assertTrue(l.path.pts.all { m.open(m.cell(it.x, it.y)) })
                for (k in 1 until l.path.pts.size) assertTrue(l.path.pts[k - 1].to(l.path.pts[k]) < 1.6f)
                if (l.gate.isNotEmpty()) { val g = m.gates.first { it.to == l.gate && it.at.to(l.path.pts.last()) < 2.5f }; assertEquals(nav.area(g.map)!!.id, p.legs[i + 1].map) }
            }
            assertTrue(p.legs.last().path.pts.last().to(d.at) < 1f)
            for (k in 1 until p.line.size) assertTrue(p.line[k].d >= p.line[k - 1].d)
            assertEquals(p.len, p.line.last().d, .1f)
        }
        println("107 条路线 ${(System.nanoTime() - t0) / 1000000} 毫秒")
    }

    /** 去金沙原：一路走过去；没接进来的时候是走到松果林地北边过一个光圈，从珊瑚港回雪岭也是一个光圈 */
    @Test fun gates() {
        if (whole) { for (d in listOf(nav.goal("sands", "观星台")!!, nav.goal("harbor", "灯塔")!!)) { val w = nav.plan("RikaTown", square.at, d)!!; assertEquals(0, w.hops); assertTrue("${d.name} ${w.len}", w.len < square.at.to(d.at) * 1.7f) }; return }
        val p = nav.plan("RikaTown", square.at, nav.goal("sands", "观星台")!!)
        assertEquals(1, p!!.hops); assertEquals("goldsands", p.legs[0].gate)
        val back = nav.plan("coralharbor", nav.goal("harbor", "灯塔")!!.at, nav.goal("snow", "雪人")!!)!!; assertEquals(1, back.hops); assertTrue(back.legs[0].gate == "RikaTown" || back.legs[0].gate == "pineforest")
        // 屋子里出发：从门口算起
        val (a, at) = nav.spot("inn", 0f, 0f)!!; assertEquals("world", a.id)
        val q = nav.plan(a.id, at, nav.goal("town", "旅馆")!!)!!; assertTrue("${q.len}", q.len < 2)
    }

    /** 尽量走路上：从广场到农舍，走在便宜格子上的占大半；不比直线绕远太多 */
    @Test fun prefersRoads() {
        val to = nav.goal("town", "农舍")!!; val p = nav.plan("RikaTown", square.at, to)!!
        val pts = p.legs[0].path.pts; val road = pts.count { (town.cost[town.cell(it.x, it.y)].toInt() and 255) < 50 }
        assertTrue("$road / ${pts.size}", road > pts.size * .6f); assertTrue("${p.len}", p.len < square.at.to(to.at) * 1.6f)
    }
}
