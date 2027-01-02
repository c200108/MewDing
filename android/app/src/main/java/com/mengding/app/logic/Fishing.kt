package com.mengding.app.logic

import com.mengding.app.data.ConfigState
import java.time.LocalDate
import kotlin.random.Random

/**
 * 钓鱼的规则（1.4.3）：拿着鱼竿点水面抛竿 → 等几秒咬钩 → 在收竿时间内收竿就钓到，早了晚了都跑掉，不扣东西。
 * 好竿只是收竿时间宽一点，钓到什么、给多少萌点都一样。都是纯函数，单测覆盖；界面在 ui/FishingUi.kt。
 */
object Fishing {
    /** 图鉴里的鱼、每天几条都记在小镇名下（不管在哪张地图钓的），1.4.3 以前的存档接着用 */
    const val DEX = "RikaTown"
    /** 这个地方让不让钓：室外都行。点的是不是水、够不够得着由场景判断，这边不另列名单，免得加了新地方漏掉 */
    fun allowed(place: String): Boolean = Places.isOutdoor(place)
    /** 抛竿后等多久咬钩（毫秒） */
    val WAIT = 2000L..5000L
    /** 每根竿的收竿时间（毫秒），价格在 outfits.json */
    val WINDOW = mapOf("rod_bamboo" to 2500L, "rod_maple" to 3000L, "rod_coral" to 3500L, "rod_sakura" to 4000L)
    /** 开着读屏时，什么竿都给这么久 */
    const val READER_WINDOW = 8000L

    fun window(rod: String, reader: Boolean): Long = if (reader) READER_WINDOW else WINDOW[rod] ?: WINDOW.values.min()

    enum class Pull { CAUGHT, EARLY, LATE }

    /** 抛出去的一竿。biteAt = 0 还没咬钩 */
    data class Cast(val id: String, val window: Long, val biteAt: Long = 0L)

    /** 正在钓的那一竿。同一时间只有一竿，每个编号只结算一次；场景重复发来的消息都不算 */
    class Line {
        var cast: Cast? = null
            private set
        private val used = ArrayDeque<String>()

        /** 抛竿；这个编号用过了就不理 */
        fun start(id: String, window: Long): Boolean {
            if (id.isBlank() || id in used) return false
            used.addLast(id); if (used.size > 32) used.removeFirst()
            cast = Cast(id, window)
            return true
        }

        fun bite(id: String, now: Long): Boolean {
            val c = cast?.takeIf { it.id == id && it.biteAt == 0L } ?: return false
            cast = c.copy(biteAt = now)
            return true
        }

        /** 收竿并结算；不是正在钓的这一竿（包括已经结算过的）返回 null */
        fun pull(id: String, now: Long): Pull? {
            val c = cast?.takeIf { it.id == id } ?: return null
            cast = null
            return when { c.biteAt == 0L -> Pull.EARLY; now - c.biteAt <= c.window -> Pull.CAUGHT; else -> Pull.LATE }
        }

        /** 收竿走开，不结算；返回停掉的编号，本来就没在钓是 null */
        fun stop(): String? = cast?.id.also { cast = null }
    }

    /** 今天鱼篓里还能放几条 */
    fun left(st: ConfigState, day: LocalDate): Int = Dex.left(st, DEX, day).size

    /** kept = false：今天的鱼篓满了，放回水里，不进图鉴也不给萌点 */
    class Fish(val item: Dex.Item, val points: Int, val fresh: Boolean, val kept: Boolean)

    /** 钓上来一条：前几条按今天的种子依次取，重开 App 不会变 */
    fun land(st: ConfigState, day: LocalDate, rnd: Random = Random.Default): Pair<ConfigState, Fish> {
        val (next, g) = Dex.left(st, DEX, day).firstOrNull()?.let { Dex.take(st, DEX, it, day) } ?: return st to Fish(Dex.any(DEX, rnd), 0, fresh = false, kept = false)
        return next to Fish(g.item, g.points, g.fresh, kept = true)
    }
}
