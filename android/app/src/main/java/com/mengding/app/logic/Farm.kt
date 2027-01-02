package com.mengding.app.logic

import com.mengding.app.data.ConfigState
import com.mengding.app.data.FarmAnimal
import com.mengding.app.data.FarmCell
import com.mengding.app.data.FarmField
import com.mengding.app.data.FarmOrder
import com.mengding.app.data.FarmState
import com.mengding.app.data.FarmTrade
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonArray
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import java.util.PriorityQueue

/**
 * 农场（1.4.0）：种田、养动物、谷仓、收货商。全是纯函数：传入旧状态和现在的时间，返回新状态。
 *
 * 原则：
 * - 作物不枯死，动物不病不死；没水、没吃的只是停着不长。
 * - 按真实时间补算（[settle]）：打开 App 时一次算到现在，和中间分很多次算，结果一模一样，所以全用整数毫秒。
 * - 只有谷仓里（[FarmState.goods]）自己种的、养的能卖；拿去喂宠物的进 pantry，不能再拿回来。
 * - 花萌点走 Economy.spend；农场里加萌点只有 [earn] 一处。
 */
object Farm {
    const val HOUR = 3_600_000L
    const val DAY = 24 * HOUR

    // ---------------- 目录 ----------------

    /** food = 拿去喂宠物时在 pantry 里叫什么；null 是不能喂 */
    class Crop(val key: String, val name: String, val seed: Int, val hours: Int, val yields: Int, val price: Int, val food: String?)

    val crops = listOf(
        Crop("greens", tr("小青菜"), 1, 4, 2, 1, "greens"),
        Crop("carrot", tr("胡萝卜"), 2, 8, 4, 1, "carrot"),
        Crop("wheat", tr("小麦"), 1, 12, 3, 1, null),
        Crop("corn", tr("玉米"), 2, 12, 2, 2, "corn"),
        Crop("strawberry", tr("草莓"), 3, 20, 3, 2, "strawberry"),
        Crop("sunflower", tr("向日葵"), 3, 24, 6, 1, "sunflower_seed"),
        Crop("watermelon", tr("西瓜"), 5, 36, 4, 3, "watermelon"),
        Crop("pumpkin", tr("南瓜"), 5, 36, 2, 6, null),
        Crop("blueberry", tr("蓝莓"), 6, 48, 5, 3, "blueberry"),
        Crop("lavender", tr("薰衣草"), 8, 72, 3, 7, null),
    )

    /** eat = 每天吃几份饲料；每 every 小时产 batch 件 good */
    class Animal(val key: String, val name: String, val cost: Int, val days: Int, val eat: Int,
                 val good: String, val goodName: String, val every: Int, val batch: Int, val price: Int, val food: String? = null)

    val animals = listOf(
        Animal("chick", tr("小鸡"), 40, 2, 1, "egg", tr("鸡蛋"), 12, 1, 2),
        Animal("duck", tr("小鸭"), 50, 2, 1, "duck_egg", tr("鸭蛋"), 12, 1, 3),
        Animal("lamb", tr("小羊"), 120, 3, 2, "wool", tr("羊毛"), 48, 1, 16),
        Animal("calf", tr("小牛"), 160, 4, 3, "milk", tr("牛奶"), 12, 2, 3, "milk"),
    )

    class Good(val key: String, val name: String, val price: Int, val food: String?)

    /** 能进谷仓的全部东西 */
    val goods: List<Good> = crops.map { Good(it.key, it.name, it.price, it.food) } + animals.map { Good(it.good, it.goodName, it.price, it.food) }

    /** free = 一开始就送的格数；price = 开出其余格子的价；cols = 一排几格；open = 这一版能不能用 */
    class Plot(val id: String, val region: String, val size: Int, val cols: Int, val free: Int, val price: Int, val open: Boolean)

    val plots = listOf(
        Plot("town_a", "RikaTown", 12, 6, 6, 60, true),
        Plot("town_b", "RikaTown", 12, 4, 0, 150, true),
        Plot("forest_a", "pineforest", 8, 4, 0, 200, true),
        Plot("harbor_a", "coralharbor", 6, 3, 0, 200, true),
        Plot("sands_a", "goldsands", 10, 5, 0, 200, true),
    )

    /** at = 站在哪个场景里；buys = 收不收货；likes = 收货的人「今天想要的」从哪几样里挑，平时什么都收 */
    class Merchant(val id: String, val name: String, val at: String, val buys: Boolean, val open: Boolean = true, val likes: List<String> = emptyList())

    val merchants = listOf(
        Merchant("m_seed", tr("种子铺老板"), "RikaTown", false),
        Merchant("m_herd", tr("牧商"), "farmhouse", false),
        Merchant("m_grain", tr("粮商"), "RikaTown", true, likes = listOf("wheat", "corn", "sunflower", "pumpkin", "lavender")),
        Merchant("m_wood", tr("林货商"), "pineforest", true, likes = listOf("strawberry", "blueberry", "sunflower")),
        Merchant("m_sea", tr("海商"), "coralharbor", true, likes = listOf("egg", "duck_egg", "milk", "corn")),
        Merchant("m_caravan", tr("商队商人"), "goldsands", true, likes = listOf("wool", "lavender", "watermelon")),
    )

    /** 耗材一次买一包：萌点、几份 */
    class Pack(val key: String, val name: String, val price: Int, val n: Int)
    val packs = listOf(Pack("fert", tr("化肥"), 4, 6), Pack("spray", tr("农药"), 4, 2), Pack("feed", tr("饲料"), 8, 10))

    class Tool(val key: String, val name: String, val price: Int)
    val tools = listOf(Tool("can", tr("大水壶"), 60), Tool("sickle", tr("镰刀"), 80))

    const val SPRINKLER = 150
    const val WET = 12 * HOUR
    /** 所有收货商合计每天最多收多少萌点的货；订单不占 */
    const val QUOTA = 60
    const val WANTED = 2
    /** 围栏里每只最多攒几份 */
    const val READY_MAX = 3
    const val TROUGH_DAYS = 3
    const val WIDEN = 120
    const val PEN = "pen"
    const val BARN = "barn"
    private val CAPACITY = listOf(100, 200, 400)
    private val CAPACITY_PRICE = listOf(80, 200)

    /** 一份饲料在食槽里记成多少。围栏里的动物每毫秒吃掉 eat，谷仓里的吃 eat × 2，正好是「吃一半」和「吃全份」，不出小数 */
    const val PORTION = 2 * DAY

    fun crop(key: String) = crops.firstOrNull { it.key == key }
    fun animal(kind: String) = animals.firstOrNull { it.key == kind }
    fun good(key: String) = goods.firstOrNull { it.key == key }
    fun plot(id: String) = plots.firstOrNull { it.id == id }
    fun merchant(id: String) = merchants.firstOrNull { it.id == id }

    // ---------------- 查 ----------------

    fun field(f: FarmState, id: String): FarmField = f.fields.firstOrNull { it.id == id } ?: FarmField(id, plot(id)?.free ?: 0)

    /** 开出来的每一格 */
    fun cells(fd: FarmField): List<FarmCell> = List(fd.open) { fd.cells.getOrElse(it) { FarmCell() } }

    /** 0 空地；1～4 按长了多少：0、30%、65%、长成 */
    fun stage(c: FarmCell): Int = when {
        c.crop.isEmpty() -> 0
        c.grown >= c.need -> 4
        c.grown * 100 >= c.need * 65 -> 3
        c.grown * 100 >= c.need * 30 -> 2
        else -> 1
    }

    fun wet(f: FarmState, fd: FarmField, c: FarmCell): Boolean = fd.sprinkler || c.wetUntil > f.at

    /** 这一茬会不会来虫：约五分之一，由格子编号和播种时间定死，重开 App 不会变 */
    fun buggy(field: String, cell: Int, plantedAt: Long): Boolean = roll("bug|$field|$cell|$plantedAt", 5) == 0

    /** 现在有没有虫：长到一半才来，捉掉就不再来 */
    fun hasBug(field: String, cell: Int, c: FarmCell): Boolean =
        c.crop.isNotEmpty() && !c.clean && c.grown * 2 >= c.need && buggy(field, cell, c.plantedAt)

    fun harvestOf(d: Crop, bug: Boolean): Int = if (bug) (d.yields * 6 / 10).coerceAtLeast(1) else d.yields

    fun stored(f: FarmState): Int = f.goods.values.sum()
    fun capacity(f: FarmState): Int = CAPACITY[f.barnLevel.coerceIn(0, CAPACITY.lastIndex)]
    fun room(f: FarmState): Int = (capacity(f) - stored(f)).coerceAtLeast(0)
    /** 下一次扩谷仓的价；null = 已经最大 */
    fun capacityPrice(f: FarmState): Int? = CAPACITY_PRICE.getOrNull(f.barnLevel)

    fun slots(f: FarmState, place: String): Int = (if (place == PEN) 8 else 6) + if (place in f.wide) 4 else 0
    fun herd(f: FarmState, place: String): List<FarmAnimal> = f.animals.filter { it.place == place }
    fun adult(a: FarmAnimal): Boolean = animal(a.kind)?.let { a.grown >= it.days * DAY } == true

    /** 有做好的东西等着：围栏里攒着的，或者谷仓满了放不进去的 */
    fun waiting(a: FarmAnimal): Boolean = a.ready > 0 || (a.place == BARN && animal(a.kind)?.let { a.prod >= it.every * HOUR } == true)

    /** 这一处的动物每毫秒吃掉多少 */
    private fun appetite(f: FarmState, place: String): Long =
        herd(f, place).sumOf { (animal(it.kind)?.eat ?: 0).toLong() } * if (place == PEN) 1 else 2

    fun troughCap(f: FarmState, place: String): Long = appetite(f, place) * TROUGH_DAYS * DAY
    fun hungry(f: FarmState, place: String): Boolean = appetite(f, place).let { it > 0 && (f.trough[place] ?: 0) < it }

    // ---------------- 时间补算 ----------------

    /** 手机时间比上次记的早：差这么多以内就等它追上来（不长也不扣）；差得更多是以前时间调错了，从现在重新接着算，免得一直停着 */
    const val WAIT_BACK = 2 * DAY

    /** 算到 now。只看时间，不看日期；分几次算和一次算到底结果一样 */
    fun settle(f: FarmState, now: Long): FarmState {
        if (now <= f.at) {
            val back = f.at - now
            if (back <= WAIT_BACK) return f
            return f.copy(at = now, fields = f.fields.map { fd -> fd.copy(cells = fd.cells.map { it.copy(wetUntil = (it.wetUntil - back).coerceAtLeast(0)) }) })
        }
        val grown = f.copy(at = now, fields = f.fields.map { fd ->
            fd.copy(cells = fd.cells.map { c ->
                if (c.crop.isEmpty() || c.grown >= c.need) return@map c
                val wetTime = if (fd.sprinkler) now - f.at else (minOf(now, c.wetUntil) - f.at).coerceAtLeast(0)
                c.copy(grown = minOf(c.need, c.grown + wetTime))
            })
        })
        return feedTime(feedTime(grown, PEN, now - f.at), BARN, now - f.at)
    }

    /** 一处的动物过了 dt：先看食槽够吃多久，只有吃得上的那段时间长大、产东西 */
    private fun feedTime(f: FarmState, place: String, dt: Long): FarmState {
        val rate = appetite(f, place)
        if (rate == 0L) return f
        val have = f.trough[place] ?: 0
        val fed = minOf(dt, have / rate)
        val left = f.copy(trough = f.trough + (place to have - fed * rate))
        return if (place == PEN) left.copy(animals = left.animals.map { if (it.place == PEN) penTime(it, fed) else it }) else barnTime(left, fed)
    }

    /** 围栏：产出攒在身边等人收，攒满就停 */
    private fun penTime(a: FarmAnimal, fed: Long): FarmAnimal {
        val d = animal(a.kind) ?: return a
        val g = minOf(fed, (d.days * DAY - a.grown).coerceAtLeast(0))
        val total = a.prod + fed - g
        val n = total / (d.every * HOUR)
        return if (a.ready + n >= READY_MAX) a.copy(grown = a.grown + g, ready = maxOf(a.ready, READY_MAX), prod = 0)
        else a.copy(grown = a.grown + g, ready = a.ready + n.toInt(), prod = total - n * d.every * HOUR)
    }

    /** 谷仓：产出自动入库。按先后一份一份放，放不下的那只就停在「做好了」，等腾出地方再放进去 */
    private fun barnTime(f: FarmState, fed: Long): FarmState {
        class Run(val i: Int, val a: FarmAnimal, val d: Animal) {
            val g = minOf(fed, (d.days * DAY - a.grown).coerceAtLeast(0))
            val every = d.every * HOUR
            var at = (d.days * DAY - a.grown).coerceAtLeast(0) + (every - a.prod).coerceAtLeast(0)
            var made = 0L
            var stuck = false
        }
        val runs = f.animals.mapIndexedNotNull { i, a -> if (a.place != BARN) null else animal(a.kind)?.let { Run(i, a, it) } }
        val queue = PriorityQueue(compareBy<Run>({ it.at }, { it.i }))
        runs.filterTo(queue) { it.at <= fed }
        val goods = f.goods.toMutableMap()
        var room = room(f)
        while (queue.isNotEmpty()) {
            val r = queue.poll()!!
            if (room < r.d.batch) { r.stuck = true; continue }
            room -= r.d.batch
            goods[r.d.good] = (goods[r.d.good] ?: 0) + r.d.batch
            r.made++
            r.at += r.every
            if (r.at <= fed) queue += r
        }
        val next = f.animals.toMutableList()
        runs.forEach { r -> next[r.i] = r.a.copy(grown = r.a.grown + r.g, prod = if (r.stuck) r.every else r.a.prod + fed - r.g - r.made * r.every) }
        return f.copy(goods = goods, animals = next)
    }

    /** 每个操作的第一步：时间补算到现在，换了一天就换订单、清额度 */
    fun refresh(st: ConfigState, now: Long): ConfigState = st.copy(farm = newDay(settle(st.farm, now)))

    /** 日期也不往回走（调时间、换时区）；差两天以上是以前调错了，用现在的 */
    private fun newDay(f: FarmState): FarmState {
        val today = Time.dateOf(f.at)
        val last = runCatching { LocalDate.parse(f.trade.day) }.getOrNull()
        val day = if (last != null && last.isAfter(today) && ChronoUnit.DAYS.between(today, last) <= 2) last else today
        return if (f.trade.day == day.toString()) f else f.copy(trade = FarmTrade(day.toString(), order = makeOrder(f, day)))
    }

    // ---------------- 种田 ----------------

    /** 操作的结果。ok = false 时 st 只做了时间补算，什么都没动；n = 收了、卖了几件，或者做了几格；act = 做成了让宠物演的动作 */
    class Out(val st: ConfigState, val ok: Boolean, val msg: String, val n: Int = 0, val act: Act? = null)

    /** 宠物演的一下：sow 翻土、播种、开垦 / water / fert / spray / catch / harvest 用 field 和 cells（真的动到的那几格），feed 用 place，collect 用 animal */
    class Act(val name: String, val field: String = "", val cells: List<Int> = emptyList(), val place: String = "", val animal: String = "")

    private fun no(st: ConfigState, msg: String) = Out(st, false, msg)
    private fun poor(st: ConfigState, cost: Int) = no(st, tr("萌点不够了，还差 {0}", cost - st.economy.points))
    private fun ConfigState.farm(f: FarmState) = copy(farm = f)
    private fun FarmState.put(fd: FarmField) = copy(fields = fields.filterNot { it.id == fd.id } + fd)
    private fun FarmState.use(item: String, n: Int) = copy(items = items + (item to (items[item] ?: 0) - n))
    private fun FarmState.store(good: String, n: Int) = copy(goods = goods + (good to (goods[good] ?: 0) + n))

    /** 开地：这块田剩下的格子一次全开 */
    fun unlock(st0: ConfigState, id: String, now: Long): Out {
        val st = refresh(st0, now)
        val p = plot(id)?.takeIf { it.open } ?: return no(st, tr("这块田还没开放"))
        val fd = field(st.farm, id)
        if (fd.open >= p.size) return no(st, tr("这块田已经全开好了"))
        val paid = Economy.spend(st, p.price) ?: return poor(st, p.price)
        return Out(paid.farm(paid.farm.put(fd.copy(open = p.size))), true, tr("新地开好了（-{0} 萌点）", p.price), p.size - fd.open,
            Act("sow", id, (fd.open until p.size).toList()))
    }

    /** 种 n 格还要花多少萌点：先用存着的种子，不够的按原价现买 */
    fun plantCost(f: FarmState, crop: String, n: Int): Int = (n - (f.seeds[crop] ?: 0)).coerceAtLeast(0) * (crop(crop)?.seed ?: 0)

    /** 种子一次买 n 份，5 份起打八折（和商店一样） */
    fun buySeeds(st0: ConfigState, crop: String, n: Int, now: Long): Out {
        val st = refresh(st0, now)
        val d = crop(crop)?.takeIf { n > 0 } ?: return no(st, tr("没有这种种子"))
        val cost = Economy.bulkPrice(d.seed, n)
        val paid = Economy.spend(st, cost) ?: return poor(st, cost)
        val f = paid.farm
        return Out(paid.farm(f.copy(seeds = f.seeds + (d.key to (f.seeds[d.key] ?: 0) + n))), true, tr("买了 {0} 份{1}种子（-{2} 萌点）", n, d.name, cost), n)
    }

    /** 在这些空格里种下 crop，先用存着的种子，不够的现买；种过的格子跳过，钱不够全种就一格都不种 */
    fun plant(st0: ConfigState, id: String, at: List<Int>, crop: String, now: Long): Out {
        val st = refresh(st0, now)
        val d = crop(crop) ?: return no(st, tr("没有这种种子"))
        val fd = field(st.farm, id); val cells = cells(fd)
        val empty = at.distinct().filter { it in cells.indices && cells[it].crop.isEmpty() }
        if (empty.isEmpty()) return no(st, tr("这里种不了，先空出一格地"))
        val cost = plantCost(st.farm, d.key, empty.size)
        val paid = (if (cost == 0) st else Economy.spend(st, cost)) ?: return poor(st, cost)
        val left = ((st.farm.seeds[d.key] ?: 0) - empty.size).coerceAtLeast(0)
        val next = cells.mapIndexed { i, c -> if (i in empty) FarmCell(d.key, st.farm.at, 0, d.hours * HOUR, c.wetUntil) else c }
        return Out(paid.farm(paid.farm.copy(seeds = paid.farm.seeds + (d.key to left)).put(fd.copy(cells = next))), true,
            tr("种下 {0} 格{1}", empty.size, d.name) + if (cost > 0) tr("（-{0} 萌点）", cost) else "", empty.size, Act("sow", id, empty))
    }

    private fun rowOf(id: String, row: Int): List<Int> = plot(id)?.let { p -> (row * p.cols until (row + 1) * p.cols).filter { it in 0 until p.size } }.orEmpty()

    fun water(st0: ConfigState, id: String, cell: Int, now: Long): Out = pour(refresh(st0, now), id, listOf(cell))

    /** 大水壶：一次一排 */
    fun waterRow(st0: ConfigState, id: String, row: Int, now: Long): Out {
        val st = refresh(st0, now)
        return if ("can" in st.farm.tools) pour(st, id, rowOf(id, row)) else no(st, tr("要先买大水壶"))
    }

    /** 田头木牌：有大水壶就能一次浇整块田 */
    fun waterAll(st0: ConfigState, id: String, now: Long): Out {
        val st = refresh(st0, now)
        return if ("can" in st.farm.tools) pour(st, id, cells(field(st.farm, id)).indices.toList()) else no(st, tr("要先买大水壶"))
    }

    private fun pour(st: ConfigState, id: String, at: List<Int>): Out {
        val fd = field(st.farm, id); val cells = cells(fd)
        if (fd.sprinkler) return no(st, tr("喷水器一直在浇，不用管"))
        val hit = at.filter { it in cells.indices }
        if (hit.isEmpty()) return no(st, tr("这块地还没开"))
        return Out(st.farm(st.farm.put(fd.copy(cells = cells.mapIndexed { i, c -> if (i in hit) c.copy(wetUntil = st.farm.at + WET) else c }))), true, tr("浇好了，能管 12 小时"), hit.size, Act("water", id, hit))
    }

    fun buySprinkler(st0: ConfigState, id: String, now: Long): Out {
        val st = refresh(st0, now)
        val fd = field(st.farm, id)
        if (plot(id)?.open != true || fd.open == 0) return no(st, tr("这块地还没开"))
        if (fd.sprinkler) return no(st, tr("这块田已经有喷水器了"))
        val paid = Economy.spend(st, SPRINKLER) ?: return poor(st, SPRINKLER)
        return Out(paid.farm(paid.farm.put(fd.copy(sprinkler = true))), true, tr("喷水器装好了，以后不用浇水（-{0} 萌点）", SPRINKLER))
    }

    /** 施肥：一茬一次，剩下的时间打七五折 */
    fun fertilize(st0: ConfigState, id: String, cell: Int, now: Long): Out {
        val st = refresh(st0, now)
        val fd = field(st.farm, id); val cells = cells(fd)
        val c = cells.getOrNull(cell)
        if (c == null || stage(c) !in 1..3) return no(st, tr("现在不用施肥"))
        if (c.fert) return no(st, tr("这一茬已经施过肥了"))
        if ((st.farm.items["fert"] ?: 0) <= 0) return no(st, tr("化肥用完了"))
        val next = c.copy(fert = true, need = c.grown + (c.need - c.grown) * 3 / 4)
        return Out(st.farm(st.farm.use("fert", 1).put(fd.copy(cells = cells.toMutableList().also { it[cell] = next }))), true, tr("施好肥了，会长得快一点"), 1, Act("fert", id, listOf(cell)))
    }

    /** 捉虫：免费，一格一格来 */
    fun catchBug(st0: ConfigState, id: String, cell: Int, now: Long): Out {
        val st = refresh(st0, now)
        val fd = field(st.farm, id); val cells = cells(fd)
        val c = cells.getOrNull(cell)?.takeIf { hasBug(id, cell, it) } ?: return no(st, tr("这里没有虫"))
        return Out(st.farm(st.farm.put(fd.copy(cells = cells.toMutableList().also { it[cell] = c.copy(clean = true) }))), true, tr("虫子捉走了"), 1, Act("catch", id, listOf(cell)))
    }

    /** 农药：一份清掉整块田现在的虫；没有虫就不用掉 */
    fun spray(st0: ConfigState, id: String, now: Long): Out {
        val st = refresh(st0, now)
        val fd = field(st.farm, id); val cells = cells(fd)
        val bad = cells.indices.filter { hasBug(id, it, cells[it]) }; val n = bad.size
        if (n == 0) return no(st, tr("这里没有虫"))
        if ((st.farm.items["spray"] ?: 0) <= 0) return no(st, tr("农药用完了"))
        return Out(st.farm(st.farm.use("spray", 1).put(fd.copy(cells = cells.mapIndexed { i, c -> if (i in bad) c.copy(clean = true) else c }))), true, tr("清掉了 {0} 格虫", n), n, Act("spray", id, bad))
    }

    fun harvest(st0: ConfigState, id: String, cell: Int, now: Long): Out = reap(refresh(st0, now), id, listOf(cell))

    /** 镰刀：一次一排 */
    fun harvestRow(st0: ConfigState, id: String, row: Int, now: Long): Out {
        val st = refresh(st0, now)
        return if ("sickle" in st.farm.tools) reap(st, id, rowOf(id, row)) else no(st, tr("要先买镰刀"))
    }

    /** 田头木牌：有镰刀就能一次收整块田 */
    fun harvestAll(st0: ConfigState, id: String, now: Long): Out {
        val st = refresh(st0, now)
        return if ("sickle" in st.farm.tools) reap(st, id, cells(field(st.farm, id)).indices.toList()) else no(st, tr("要先买镰刀"))
    }

    /** 收割。谷仓放不下一整格的收成，这一格就不收、留在地里 */
    private fun reap(st: ConfigState, id: String, at: List<Int>): Out {
        val fd = field(st.farm, id)
        val cells = cells(fd).toMutableList()
        var f = st.farm; var got = 0; var full = false; val done = mutableListOf<Int>()
        for (i in at) {
            val c = cells.getOrNull(i)?.takeIf { stage(it) == 4 } ?: continue
            val d = crop(c.crop) ?: continue
            val n = harvestOf(d, hasBug(id, i, c))
            if (n > room(f)) { full = true; continue }
            f = f.store(d.key, n)
            cells[i] = FarmCell(wetUntil = c.wetUntil)
            got += n; done += i
        }
        if (got == 0) return no(st, if (full) tr("谷仓放不下了，先卖掉一些") else tr("还没有熟的"))
        return Out(st.farm(f.put(fd.copy(cells = cells))), true, if (full) tr("收了 {0} 件，谷仓满了，剩下的还在地里", got) else tr("收了 {0} 件，放进谷仓了", got), got, Act("harvest", id, done))
    }

    // ---------------- 买东西 ----------------

    fun buyPack(st0: ConfigState, key: String, now: Long, times: Int = 1): Out {
        val st = refresh(st0, now)
        val p = packs.firstOrNull { it.key == key }?.takeIf { times > 0 } ?: return no(st, tr("没有这样东西"))
        val cost = p.price * times
        val paid = Economy.spend(st, cost) ?: return poor(st, cost)
        return Out(paid.farm(paid.farm.use(key, -p.n * times)), true, tr("买了 {0} 份{1}（-{2} 萌点）", p.n * times, p.name, cost), p.n * times)
    }

    fun buyTool(st0: ConfigState, key: String, now: Long): Out {
        val st = refresh(st0, now)
        val t = tools.firstOrNull { it.key == key } ?: return no(st, tr("没有这样东西"))
        if (key in st.farm.tools) return no(st, tr("已经有{0}了", t.name))
        val paid = Economy.spend(st, t.price) ?: return poor(st, t.price)
        return Out(paid.farm(paid.farm.copy(tools = paid.farm.tools + key)), true, tr("买好{0}了（-{1} 萌点）", t.name, t.price))
    }

    fun growBarn(st0: ConfigState, now: Long): Out {
        val st = refresh(st0, now)
        val cost = capacityPrice(st.farm) ?: return no(st, tr("谷仓已经最大了"))
        val paid = Economy.spend(st, cost) ?: return poor(st, cost)
        val f = paid.farm.copy(barnLevel = paid.farm.barnLevel + 1)
        return Out(paid.farm(f), true, tr("谷仓能放 {0} 件了（-{1} 萌点）", capacity(f), cost))
    }

    /** 围栏、谷仓多 4 个位置 */
    fun widen(st0: ConfigState, place: String, now: Long): Out {
        val st = refresh(st0, now)
        if (place != PEN && place != BARN || place in st.farm.wide) return no(st, tr("这里不能再扩了"))
        val paid = Economy.spend(st, WIDEN) ?: return poor(st, WIDEN)
        val f = paid.farm.copy(wide = paid.farm.wide + place)
        return Out(paid.farm(f), true, tr("现在能住 {0} 只了（-{1} 萌点）", slots(f, place), WIDEN))
    }

    // ---------------- 养动物 ----------------

    private fun freeSlot(f: FarmState, place: String): Int? {
        val used = herd(f, place).map { it.slot }.toSet()
        return (0 until slots(f, place)).firstOrNull { it !in used }
    }

    fun buyAnimal(st0: ConfigState, kind: String, place: String, now: Long): Out {
        val st = refresh(st0, now)
        val d = animal(kind)?.takeIf { place == PEN || place == BARN } ?: return no(st, tr("没有这种动物"))
        val slot = freeSlot(st.farm, place) ?: return no(st, tr("住不下了，先扩一扩"))
        val paid = Economy.spend(st, d.cost) ?: return poor(st, d.cost)
        val f = paid.farm
        return Out(paid.farm(f.copy(animals = f.animals + FarmAnimal("a${f.nextId}", d.key, place, slot), nextId = f.nextId + 1)), true, tr("{0}住进来了（-{1} 萌点）", d.name, d.cost))
    }

    /** 在围栏和谷仓之间搬家；手上有没收的东西先收，免得丢 */
    fun moveAnimal(st0: ConfigState, id: String, place: String, now: Long): Out {
        val st = refresh(st0, now)
        val a = st.farm.animals.firstOrNull { it.id == id }?.takeIf { (place == PEN || place == BARN) && it.place != place } ?: return no(st, tr("不用搬"))
        if (waiting(a)) return no(st, tr("先把它产的东西收了"))
        val slot = freeSlot(st.farm, place) ?: return no(st, tr("住不下了，先扩一扩"))
        return Out(st.farm(st.farm.copy(animals = st.farm.animals.map { if (it.id == id) it.copy(place = place, slot = slot) else it })), true, tr("搬好了"))
    }

    /** 往食槽里添，最多 3 天的量，整份整份地放。wheat = 饲料不够时用谷仓里的小麦顶，1 个顶 1 份 */
    fun fillTrough(st0: ConfigState, place: String, now: Long, wheat: Boolean = false): Out {
        val st = refresh(st0, now); val f = st.farm
        if (appetite(f, place) == 0L) return no(st, tr("这里还没有动物"))
        val have = f.trough[place] ?: 0
        val want = ((troughCap(f, place) - have) / PORTION).toInt()
        if (want <= 0) return no(st, tr("食槽还很满"))
        val feed = minOf(want, f.items["feed"] ?: 0)
        val grain = if (wheat) minOf(want - feed, f.goods["wheat"] ?: 0) else 0
        if (feed + grain == 0) return no(st, tr("饲料用完了"))
        return Out(st.farm(f.use("feed", feed).store("wheat", -grain).copy(trough = f.trough + (place to have + (feed + grain) * PORTION))), true, tr("添了 {0} 份", feed + grain), feed + grain, Act("feed", place = place))
    }

    /** 收围栏里一只动物攒的东西；谷仓放不下全部就能收几份收几份，剩下的还留着 */
    fun collect(st0: ConfigState, id: String, now: Long): Out {
        val st = refresh(st0, now); val f = st.farm
        val a = f.animals.firstOrNull { it.id == id }
        val d = a?.let { animal(it.kind) }
        if (a == null || d == null || a.ready <= 0) return no(st, tr("还没有东西可以收"))
        val n = minOf(a.ready, room(f) / d.batch)
        if (n == 0) return no(st, tr("谷仓放不下了，先卖掉一些"))
        return Out(st.farm(f.store(d.good, n * d.batch).copy(animals = f.animals.map { if (it.id == id) it.copy(ready = it.ready - n) else it })), true,
            tr("收了 {0} 份{1}", n * d.batch, d.goodName), n * d.batch, Act("collect", animal = id))
    }

    /** 请牧商把长大的动物接走，退一半买价 */
    fun farewell(st0: ConfigState, id: String, now: Long): Out {
        val st = refresh(st0, now)
        val a = st.farm.animals.firstOrNull { it.id == id }
        val d = a?.let { animal(it.kind) }
        if (a == null || d == null || !adult(a)) return no(st, tr("它还小，长大了才能接走"))
        if (waiting(a)) return no(st, tr("先把它产的东西收了"))
        return Out(earn(st.farm(st.farm.copy(animals = st.farm.animals - a)), d.cost / 2), true, tr("牧商把它接走了（+{0} 萌点）", d.cost / 2), d.cost / 2)
    }

    // ---------------- 谷仓和收货商 ----------------

    /** 农场里加萌点只有这一处 */
    private fun earn(st: ConfigState, pts: Int): ConfigState = st.copy(economy = st.economy.copy(points = st.economy.points + pts))

    /** 从谷仓拿去喂宠物：进 pantry，拿走就不能再卖 */
    fun toPantry(st0: ConfigState, good: String, n: Int, now: Long): Out {
        val st = refresh(st0, now)
        val food = good(good)?.food ?: return no(st, tr("这个宠物不吃"))
        val take = minOf(n, st.farm.goods[good] ?: 0)
        if (take <= 0) return no(st, tr("谷仓里没有这样东西"))
        return Out(st.farm(st.farm.store(good, -take)).let { it.copy(economy = it.economy.copy(pantry = it.economy.pantry + (food to (it.economy.pantry[food] ?: 0) + take))) },
            true, tr("拿了 {0} 份给宠物吃", take), take)
    }

    /** 今天各个收货商想要的两样 */
    fun wanted(m: Merchant, day: LocalDate): List<String> {
        val bag = m.likes.toMutableList()
        return List(minOf(WANTED, bag.size)) { i -> bag.removeAt(roll("want|$day|${m.id}|$i", bag.size)) }
    }

    fun priceFor(m: Merchant, good: Good, day: LocalDate): Int = if (good.key in wanted(m, day)) (good.price * 3 + 1) / 2 else good.price

    /** 今天所有收货商加起来还能收多少萌点的货（先 refresh） */
    fun quotaLeft(f: FarmState): Int = (QUOTA - f.trade.sold.values.sum()).coerceAtLeast(0)

    /** 卖谷仓里的东西。额度或库存不够就能卖几件卖几件 */
    fun sell(st0: ConfigState, merchant: String, good: String, n: Int, now: Long): Out {
        val st = refresh(st0, now); val f = st.farm
        val m = merchant(merchant)?.takeIf { it.open } ?: return no(st, tr("他还没来"))
        if (!m.buys) return no(st, tr("{0}不收货，去找粮商", m.name))
        val g = good(good) ?: return no(st, tr("谷仓里没有这样东西"))
        val have = minOf(n, f.goods[good] ?: 0)
        if (have <= 0) return no(st, tr("谷仓里没有这样东西"))
        val price = priceFor(m, g, LocalDate.parse(f.trade.day))
        val k = minOf(have, quotaLeft(f) / price)
        if (k == 0) return no(st, tr("今天收够了，明天再来"))
        val pts = k * price
        val sold = f.trade.copy(sold = f.trade.sold + (m.id to (f.trade.sold[m.id] ?: 0) + pts))
        return Out(earn(st.farm(f.store(good, -k).copy(trade = sold)), pts), true, tr("卖了 {0} 份{1}（+{2} 萌点）", k, g.name, pts), k)
    }

    /**
     * 今天的订单。只要当天交得出的：仓里（和围栏里攒着）有的、正种着今天会熟的、空地上现在种下去 12 小时内而且今天能熟的、动物今天还能产的。
     * 都按一直有水、有饲料、虫捉掉来算。一样都没有（比如很晚才第一次打开）今天就没有订单，n = 0。
     */
    private fun makeOrder(f: FarmState, day: LocalDate): FarmOrder {
        val left = Time.at(day.plusDays(1), LocalTime.MIDNIGHT) - f.at
        val most = HashMap(f.goods)
        fun add(key: String, n: Int) { most[key] = (most[key] ?: 0) + n }
        var free = 0
        plots.filter { it.open }.forEach { p ->
            cells(field(f, p.id)).forEach { c ->
                if (c.crop.isEmpty()) free++ else if (c.need - c.grown <= left) crop(c.crop)?.let { add(it.key, it.yields) }
            }
        }
        crops.forEach { if (it.hours <= 12 && it.hours * HOUR <= left) add(it.key, free * it.yields) }
        f.animals.forEach { a -> animal(a.kind)?.let { d -> add(d.good, (a.ready + if (adult(a)) ((a.prod + left) / (d.every * HOUR)).toInt() else 0) * d.batch) } }
        val can = goods.filter { (most[it.key] ?: 0) > 0 }
        if (can.isEmpty()) return FarmOrder()
        val g = can[roll("order|$day", can.size)]
        val n = minOf((ORDER_VALUE / g.price).coerceIn(1, 12), most.getValue(g.key))
        val who = merchants.filter { it.open && it.buys }.let { it[roll("order|$day|who", it.size)] }
        return FarmOrder(g.key, n, (n * g.price * 13 + 9) / 10, who.id)
    }
    private const val ORDER_VALUE = 24

    /** 交订单：不占每天的额度 */
    fun deliver(st0: ConfigState, now: Long): Out {
        val st = refresh(st0, now); val f = st.farm; val o = f.trade.order
        if (o.n <= 0) return no(st, tr("今天没有订单"))
        if (o.done) return no(st, tr("今天的订单交过了"))
        val have = f.goods[o.good] ?: 0
        if (have < o.n) return no(st, tr("还差 {0} 份", o.n - have))
        return Out(earn(st.farm(f.store(o.good, -o.n).copy(trade = f.trade.copy(order = o.copy(done = true)))), o.reward), true, tr("订单交好了（+{0} 萌点）", o.reward), o.n)
    }

    /** 由文字定死的「随机数」：0 until n。同样的文字永远同一个结果，不用 Random */
    internal fun roll(seed: String, n: Int): Int {
        var h = -3750763034362895579L                       // FNV-1a
        for (c in seed) { h = h xor c.code.toLong(); h *= 1099511628211L }
        h = (h xor (h ushr 33)) * -49064778989728563L       // 再搅一遍，相邻的格子才不会连着中
        h = h xor (h ushr 33)
        return Math.floorMod(h, n.toLong()).toInt()
    }

    // ---------------- 发给场景 ----------------

    /**
     * 场景照着画的快照，f 要先 refresh 过。cells 只有开出来的格子，每格 [作物, 阶段 0～4, 湿, 虫, 肥]，空地的作物是空字符串。
     * 动物：ready = 有东西可以收；full = 攒满了，不再产。食槽 0～3 是还能吃几天（不满一天算 1），谷仓 0～3 是空、不到一半、过半、满。
     */
    fun snapshot(f: FarmState): String = buildJsonObject {
        put("op", "farm")
        putJsonArray("fields") {
            plots.forEach { p ->
                val fd = field(f, p.id)
                addJsonObject {
                    put("id", p.id); put("open", p.open && fd.open > 0); put("sprinkler", fd.sprinkler)
                    putJsonArray("cells") {
                        cells(fd).forEachIndexed { i, c ->
                            addJsonArray {
                                add(JsonPrimitive(c.crop)); add(JsonPrimitive(stage(c)))
                                listOf(wet(f, fd, c), hasBug(p.id, i, c), c.fert).forEach { add(JsonPrimitive(if (it) 1 else 0)) }
                            }
                        }
                    }
                }
            }
        }
        putJsonArray("animals") {
            f.animals.forEach { a ->
                addJsonObject {
                    put("id", a.id); put("kind", a.kind); put("adult", adult(a)); put("place", a.place); put("slot", a.slot)
                    put("full", if (a.place == PEN) a.ready >= READY_MAX else waiting(a)); put("ready", waiting(a)); put("hungry", hungry(f, a.place))
                }
            }
        }
        putJsonObject("trough") { listOf(PEN, BARN).forEach { put(it, troughLevel(f, it)) } }
        put("barn", when { stored(f) == 0 -> 0; room(f) == 0 -> 3; stored(f) * 2 < capacity(f) -> 1; else -> 2 })
    }.toString()

    /** 让宠物演一下的消息；id 是操作编号，同一次操作只发一次 */
    fun actJson(a: Act, id: String): String = buildJsonObject {
        put("op", "farm_act"); put("id", id); put("act", a.name)
        if (a.field.isNotEmpty()) { put("field", a.field); putJsonArray("cells") { a.cells.forEach { add(JsonPrimitive(it)) } } }
        if (a.place.isNotEmpty()) put("place", a.place)
        if (a.animal.isNotEmpty()) put("animal", a.animal)
    }.toString()

    /** 食槽里的还够吃多久；没有动物是 null */
    fun troughLeft(f: FarmState, place: String): Long? = appetite(f, place).let { if (it == 0L) null else (f.trough[place] ?: 0) / it }

    fun troughLevel(f: FarmState, place: String): Int {
        val perDay = appetite(f, place) * DAY
        val have = f.trough[place] ?: 0
        if (have <= 0) return 0
        if (perDay == 0L) return 1
        return if (hungry(f, place)) 0 else ((have + perDay - 1) / perDay).coerceIn(1, 3).toInt()
    }
}
