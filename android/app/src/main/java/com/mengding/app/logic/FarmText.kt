package com.mengding.app.logic

import com.mengding.app.data.FarmCell
import com.mengding.app.data.FarmState

/** 场景里点得到、去得了的一处，和场景之间的消息用同样的说法：kind = cell 格子 / sign 田头木牌 / animal 动物 / trough 食槽 / store 谷仓货架 / merchant 商人；id 是田、动物、地方、商人的编号；index 是第几格，没有就是 -1 */
data class FarmSpot(val kind: String, val id: String, val index: Int = -1)

/** 农场界面上的字和「现在该做什么」（纯计算）。f 都要先 Farm.refresh 过 */
object FarmText {
    fun plotName(id: String): String = when (id) {
        "town_a" -> tr("南田"); "town_b" -> tr("北田"); "forest_a" -> tr("林地的田"); "harbor_a" -> tr("港口的田"); else -> tr("金沙原的田")
    }
    fun placeName(place: String): String = if (place == Farm.BARN) tr("谷仓") else tr("围栏")

    /** 这一处在哪个场景里：田在它那张大地图上，围栏在小镇，商人各在各的地方，谷仓里的动物、食槽、货架在谷仓那间屋子里。动物已经不在了返回 null */
    fun sceneOf(f: FarmState, s: FarmSpot): String? = when (s.kind) {
        "cell", "sign" -> Farm.plot(s.id)?.region
        "animal" -> f.animals.firstOrNull { it.id == s.id }?.let { if (it.place == Farm.BARN) "barn" else Places.TOWN }
        "trough" -> if (s.id == Farm.BARN) "barn" else Places.TOWN
        "store" -> "barn"
        "merchant" -> Farm.merchant(s.id)?.at
        else -> Places.TOWN
    }

    /** 还要多久，往上取整到分钟，不会写成 0 分钟 */
    fun span(ms: Long): String {
        val m = ((ms + 59_999) / 60_000).coerceAtLeast(1)
        return when {
            m < 60 -> tr("{0} 分钟", m)
            m < 24 * 60 -> if (m % 60 == 0L) tr("{0} 小时", m / 60) else tr("{0} 小时 {1} 分钟", m / 60, m % 60)
            else -> (m / 60).let { h -> if (h % 24 == 0L) tr("{0} 天", h / 24) else tr("{0} 天 {1} 小时", h / 24, h % 24) }
        }
    }

    /** 种着东西、还没熟、土干了：停着不长 */
    fun dry(f: FarmState, plot: String, c: FarmCell): Boolean = Farm.stage(c) in 1..3 && !Farm.wet(f, Farm.field(f, plot), c)

    /** 该做的一件事；spot = 点了带宠物去哪 */
    class Todo(val text: String, val icon: String, val spot: FarmSpot)

    fun todos(f: FarmState): List<Todo> = buildList {
        val open = Farm.plots.filter { it.open }
        fun each(icon: String, text: (String, Int) -> String, hit: (String, Int, FarmCell) -> Boolean) = open.forEach { p ->
            val at = Farm.cells(Farm.field(f, p.id)).withIndex().filter { (i, c) -> hit(p.id, i, c) }.map { it.index }
            if (at.isNotEmpty()) add(Todo(text(plotName(p.id), at.size), icon, FarmSpot("cell", p.id, at[0])))
        }
        each("sickle", { n, k -> tr("{0}有 {1} 格熟了", n, k) }) { _, _, c -> Farm.stage(c) == 4 }
        each("can", { n, k -> tr("{0}有 {1} 格干了，要浇水", n, k) }) { id, _, c -> dry(f, id, c) }
        each("spray", { n, k -> tr("{0}有 {1} 格来虫了", n, k) }) { id, i, c -> Farm.hasBug(id, i, c) }
        listOf(Farm.PEN, Farm.BARN).forEach { if (Farm.hungry(f, it)) add(Todo(tr("{0}的食槽空了", placeName(it)), "feed", FarmSpot("trough", it))) }
        val wait = Farm.herd(f, Farm.PEN).filter { it.ready > 0 }
        wait.firstOrNull()?.let { a -> add(Todo(tr("围栏里有 {0} 只攒着东西", wait.size), Farm.animal(a.kind)?.good ?: "egg", FarmSpot("animal", a.id))) }
        if (Farm.room(f) == 0) add(Todo(tr("谷仓满了，先卖掉一些"), "wheat", FarmSpot("store", Farm.BARN)))
    }
}
