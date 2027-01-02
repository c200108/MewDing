package com.mengding.app.logic

import com.mengding.app.data.ConfigState
import com.mengding.app.data.DexState
import java.time.LocalDate
import kotlin.random.Random

/**
 * 图鉴：海边捡贝壳、林地采蘑菇，每天刷新 [SPOTS] 个小光点，宠物走过去就捡到；鱼要拿着鱼竿去钓（规则见 [Fishing]），每天也是 [SPOTS] 条。
 * 今天哪一处是什么由日期定，重开 App 不会变，也就不用反复刷。
 */
object Dex {
    /** scene = 在哪个大场景；rare：1 常见，2 少见，3 难得 */
    class Item(val key: String, val name: String, val scene: String, val rare: Int)

    val all = listOf(
        Item("shell_scallop", tr("粉扇贝"), "coralharbor", 1),
        Item("shell_spiral", tr("海螺"), "coralharbor", 1),
        Item("shell_cone", tr("塔螺"), "coralharbor", 1),
        Item("starfish", tr("海星"), "coralharbor", 1),
        Item("sand_dollar", tr("沙钱"), "coralharbor", 1),
        Item("sea_glass", tr("海玻璃"), "coralharbor", 1),
        Item("coral", tr("珊瑚枝"), "coralharbor", 2),
        Item("hermit", tr("寄居蟹"), "coralharbor", 3),
        Item("pearl", tr("珍珠贝"), "coralharbor", 3),
        Item("drift_bottle", tr("漂流瓶"), "coralharbor", 3),
        Item("crab", tr("小螃蟹"), "coralharbor", 2),
        Item("sea_urchin", tr("海胆壳"), "coralharbor", 2),
        Item("m_red", tr("红伞伞"), "pineforest", 1),
        Item("m_brown", tr("牛肝菌"), "pineforest", 1),
        Item("m_yellow", tr("鸡油菌"), "pineforest", 1),
        Item("m_blue", tr("蓝铃菇"), "pineforest", 2),
        Item("m_glow", tr("月光菇"), "pineforest", 3),
        Item("m_white", tr("口蘑"), "pineforest", 1),
        Item("m_trio", tr("金针小簇"), "pineforest", 2),
        Item("pinecone", tr("松果"), "pineforest", 3),
        Item("acorn", tr("橡果"), "pineforest", 1),
        Item("blueberry", tr("野蓝莓"), "pineforest", 2),
        Item("fern", tr("卷卷蕨"), "pineforest", 1),
        Item("feather", tr("蓝羽毛"), "pineforest", 3),
        Item("f_gold", tr("小金鱼"), "RikaTown", 1),
        Item("f_koi", tr("锦鲤"), "RikaTown", 2),
        Item("f_crucian", tr("鲫鱼"), "RikaTown", 1),
        Item("f_rainbow", tr("彩虹鱼"), "RikaTown", 3),
        Item("f_stripe", tr("斑马小鱼"), "RikaTown", 1),
        Item("f_loach", tr("小泥鳅"), "RikaTown", 1),
        Item("f_puffer", tr("圆鼓鼓河豚"), "RikaTown", 2),
        Item("f_shrimp", tr("小河虾"), "RikaTown", 1),
        Item("f_snail", tr("田螺"), "RikaTown", 1),
        Item("f_tadpole", tr("小蝌蚪"), "RikaTown", 2),
        Item("f_boot", tr("旧雨靴"), "RikaTown", 3),
        Item("f_crownfish", tr("国王鱼"), "RikaTown", 3),
    )
    val scenes = listOf("coralharbor", "pineforest", "RikaTown")
    const val SPOTS = 4
    const val DAILY_POINTS = 20
    const val NEW = 5
    const val AGAIN = 1

    fun of(key: String) = all.firstOrNull { it.key == key }

    /** 小光点摆在哪：发给场景的种子，同一天同一处不变 */
    fun seed(scene: String, day: LocalDate): Int = (day.toEpochDay().toInt() * 31 + scenes.indexOf(scene) + 1) and 0x7FFFFF

    fun today(st: ConfigState, day: LocalDate): DexState = if (st.dex.day == day.toString()) st.dex else st.dex.copy(day = day.toString(), taken = emptyList(), pts = 0)

    /** 今天这个场景里还没捡的是第几处 */
    fun left(st: ConfigState, scene: String, day: LocalDate): List<Int> {
        if (scene !in scenes) return emptyList()
        val d = today(st, day)
        return (0 until SPOTS).filter { "$scene:$it" !in d.taken }
    }

    /** 这一处藏着什么；同一天同一个场景的四处不重样 */
    fun hidden(scene: String, spot: Int, day: LocalDate): Item {
        val rnd = Random(seed(scene, day))
        val bag = all.filter { it.scene == scene }.toMutableList()
        var got = bag.first()
        repeat(spot + 1) {
            var n = rnd.nextInt(bag.sumOf { weight(it) })
            got = bag.first { n -= weight(it); n < 0 }
            bag.remove(got)
        }
        return got
    }
    /** 随便来一种，不看日期 */
    fun any(scene: String, rnd: Random): Item {
        val bag = all.filter { it.scene == scene }
        var n = rnd.nextInt(bag.sumOf { weight(it) })
        return bag.first { n -= weight(it); n < 0 }
    }
    private fun weight(i: Item) = when (i.rare) { 1 -> 10; 2 -> 5; else -> 2 }

    class Got(val item: Item, val points: Int, val fresh: Boolean)

    /** 捡起来；已经捡过、不是这种场景返回 null */
    fun take(st0: ConfigState, scene: String, spot: Int, day: LocalDate): Pair<ConfigState, Got>? {
        if (spot !in left(st0, scene, day)) return null
        val d = today(st0, day)
        val item = hidden(scene, spot, day)
        val fresh = item.key !in d.found
        val gain = (if (fresh) NEW else AGAIN).coerceAtMost(DAILY_POINTS - d.pts).coerceAtLeast(0)
        val next = d.copy(found = d.found + (item.key to (d.found[item.key] ?: 0) + 1), taken = d.taken + "$scene:$spot", pts = d.pts + gain)
        return st0.copy(dex = next, economy = st0.economy.copy(points = st0.economy.points + gain)) to Got(item, gain, fresh)
    }
}
