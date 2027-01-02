package com.mengding.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mengding.app.data.FarmState
import com.mengding.app.logic.Farm
import com.mengding.app.logic.FarmText
import com.mengding.app.logic.tr
import java.time.LocalDate

/** 两列货架，和商店里的一个样子 */
@Composable
private fun <T> Shelf(list: List<T>, cell: @Composable ColumnScope.(T) -> Unit) {
    list.chunked(2).forEach { pair ->
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max).padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            pair.forEach { t ->
                Column(Modifier.weight(1f).fillMaxHeight().padding(end = 3.dp, bottom = 3.dp).mdTile(radius = 20.dp).padding(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) { cell(t) }
            }
            if (pair.size == 1) Spacer(Modifier.weight(1f))
        }
    }
}

/** 货架上一件：图、件数、名字、几行说明；按钮跟在后面，同一排对齐 */
@Composable
private fun ColumnScope.Item(key: String, name: String, have: Int, flag: String?, vararg lines: String) {
    Box(Modifier.size(72.dp), contentAlignment = Alignment.Center) {
        FarmIcon(key, name, 64.dp)
        if (have > 0) Text("×$have", Modifier.align(Alignment.BottomEnd).mdTag().padding(horizontal = 5.dp), fontSize = 11.sp, color = tagInk())
    }
    Text(name, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = P.ink, textAlign = TextAlign.Center)
    if (flag != null) Text(flag, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = P.pink, textAlign = TextAlign.Center)
    lines.forEach { Text(it, fontSize = 11.sp, color = P.sub, textAlign = TextAlign.Center) }
    Spacer(Modifier.weight(1f))
    Gap(6.dp)
}

// ---------------- 店 ----------------

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FarmShopPage(first: String) {
    val f = rememberFarm()
    val desk = rememberFarmDesk()
    val shops = Farm.merchants.filter { it.open }
    var id by rememberSaveable { mutableStateOf(first) }
    val m = shops.firstOrNull { it.id == id } ?: shops.first()
    val groups = when (m.id) {
        "m_seed" -> listOf("seed" to tr("种子"), "tool" to tr("用品和工具"), "land" to tr("田地"))
        "m_herd" -> listOf("animal" to tr("动物"), "home" to tr("饲料和住处"))
        else -> listOf("sell" to tr("订单和卖货"))
    }
    var picked by rememberSaveable(m.id) { mutableStateOf(groups[0].first) }
    PageScaffold(m.name) {
        // 收货的有好几位，合成一页，底下再挑
        val buyers = shops.filter { it.buys }
        MdTabs(shops.filterNot { it.buys }.map { it.id to it.name } + ("buy" to tr("收货商")), if (m.buys) "buy" else m.id) { id = if (it == "buy") buyers[0].id else it }
        Gap(8.dp)
        if (m.buys) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { buyers.forEach { b -> Pill(b.name, b.id == m.id) { id = b.id } } }
            Gap(8.dp)
        }
        Row(Modifier.fillMaxWidth().clickable(onClickLabel = tr("带宠物过去")) { FarmUi.go(com.mengding.app.logic.FarmSpot("merchant", m.id)) }.padding(vertical = 6.dp)) {
            Text(tr("在{0}", com.mengding.app.logic.Places.title(m.at)), Modifier.weight(1f), fontSize = 13.sp, color = P.sub)
            Text(tr("过去 ›"), fontSize = 13.sp, color = P.mintDeep)
        }
        Gap(4.dp)
        if (groups.size > 1) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { groups.forEach { (k, n) -> Pill(n, picked == k) { picked = k } } }
            Gap(10.dp)
        }
        when (picked) {
            "seed" -> {
                Text(tr("一次买 5 份以上打八折。种地时先用存着的种子，没有就按原价现买。"), fontSize = 12.sp, color = P.sub)
                Gap(8.dp)
                Shelf(Farm.crops) { d ->
                    Item(d.key, tr("{0}种子", d.name), f.seeds[d.key] ?: 0, null, tr("{0}后熟", FarmText.span(d.hours * Farm.HOUR)), tr("一格收 {0} 件，每件卖 {1}", d.yields, d.price))
                    listOf(1, 5, 10).forEachIndexed { i, n ->
                        if (i > 0) Gap(4.dp)
                        val cost = com.mengding.app.logic.Economy.bulkPrice(d.seed, n)
                        PriceButton(cost, Modifier.fillMaxWidth(), label = if (n >= 5) tr("{0} 份 八折", n) else tr("{0} 份", n), primary = i == 0) {
                            desk.buy("seed|${d.key}|$n", cost, tr("花 {0} 萌点买{1}？", cost, tr("{0}种子", d.name)), tr("一共 {0} 份。", n)) { st, now -> Farm.buySeeds(st, d.key, n, now) }
                        }
                    }
                }
            }
            "tool" -> {
                Shelf(Farm.packs.filter { it.key != "feed" }) { p ->
                    Item(p.key, p.name, f.items[p.key] ?: 0, null, if (p.key == "fert") tr("一茬用一次，剩下的时间少四分之一") else tr("一份清掉整块田的虫"))
                    PriceButton(p.price, Modifier.fillMaxWidth(), label = tr("{0} 份", p.n)) { desk.buy("pack|${p.key}", p.price, tr("买{0}？", p.name)) { st, now -> Farm.buyPack(st, p.key, now) } }
                }
                Shelf(Farm.tools) { t ->
                    val own = t.key in f.tools
                    Item(t.key, t.name, 0, if (own) tr("已经有了") else null, if (t.key == "can") tr("一次浇一排") else tr("一次收一排"))
                    if (!own) PriceButton(t.price, Modifier.fillMaxWidth()) { desk.buy("tool|${t.key}", t.price, tr("花 {0} 萌点买{1}？", t.price, t.name), tr("买一次一直能用。")) { st, now -> Farm.buyTool(st, t.key, now) } }
                }
            }
            "land" -> Farm.plots.filter { it.open }.forEach { p ->
                val fd = Farm.field(f, p.id); val name = FarmText.plotName(p.id)
                MCard(Modifier.padding(bottom = 10.dp)) {
                    Text(name, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = P.ink)
                    Text(tr("开了 {0} / {1} 格", fd.open, p.size) + if (fd.sprinkler) " · " + tr("有喷水器，不用浇水") else "", fontSize = 13.sp, color = P.sub)
                    Gap(8.dp)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (fd.open < p.size) UnlockButton(p, fd.open, desk)
                        if (fd.open > 0 && !fd.sprinkler) PriceButton(Farm.SPRINKLER, label = tr("装喷水器"), primary = false) {
                            desk.buy("sprinkler|${p.id}", Farm.SPRINKLER, tr("花 {0} 萌点装喷水器？", Farm.SPRINKLER), tr("{0}以后一直是湿的，不用浇水。", name)) { st, now -> Farm.buySprinkler(st, p.id, now) }
                        }
                    }
                }
            }
            "animal" -> AnimalShelf(f)
            "home" -> {
                Shelf(Farm.packs.filter { it.key == "feed" }) { p ->
                    Item(p.key, p.name, f.items[p.key] ?: 0, null, tr("放进食槽给动物吃"))
                    PriceButton(p.price, Modifier.fillMaxWidth(), label = tr("{0} 份", p.n)) { desk.buy("pack|${p.key}", p.price, tr("买{0}？", p.name)) { st, now -> Farm.buyPack(st, p.key, now) } }
                }
                listOf(Farm.PEN, Farm.BARN).forEach { place ->
                    MCard(Modifier.padding(bottom = 10.dp)) {
                        Text(FarmText.placeName(place), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = P.ink)
                        Text(tr("住了 {0} / {1} 只", Farm.herd(f, place).size, Farm.slots(f, place)), fontSize = 13.sp, color = P.sub)
                        if (place !in f.wide) { Gap(8.dp); PriceButton(Farm.WIDEN, label = tr("多住 4 只")) {
                            desk.buy("widen|$place", Farm.WIDEN, tr("花 {0} 萌点扩大{1}？", Farm.WIDEN, FarmText.placeName(place)), tr("以后能多住 4 只。")) { st, now -> Farm.widen(st, place, now) }
                        } }
                    }
                }
            }
            else -> { OrderCard(f); SellShelf(f, m) }
        }
    }
}

@Composable
private fun AnimalShelf(f: FarmState) {
    var pick by remember { mutableStateOf<Farm.Animal?>(null) }
    Shelf(Farm.animals) { d ->
        Item(d.key, d.name, f.animals.count { it.kind == d.key }, null, tr("{0} 天长大", d.days), tr("每 {0} 小时产 {1} 份{2}", d.every, d.batch, d.goodName), tr("每天吃 {0} 份饲料，围栏里吃一半", d.eat))
        PriceButton(d.cost, Modifier.fillMaxWidth()) { pick = d }
    }
    pick?.let { d ->
        fun free(place: String) = Farm.slots(f, place) - Farm.herd(f, place).size
        var place by remember(d) { mutableStateOf(if (free(Farm.PEN) > 0) Farm.PEN else Farm.BARN) }
        AlertDialog(
            onDismissRequest = { pick = null },
            title = { Text(tr("花 {0} 萌点买{1}？", d.cost, d.name)) },
            text = {
                Column {
                    Text(tr("住在哪里？以后也能搬。"), fontSize = 13.sp, color = P.sub)
                    Gap(8.dp)
                    HRow { listOf(Farm.PEN, Farm.BARN).forEach { k -> Pill(tr("{0}（空 {1}）", FarmText.placeName(k), free(k)), place == k) { place = k } } }
                    Gap(8.dp)
                    Text(if (place == Farm.PEN) tr("住在围栏：吃一半，产的东西要你来收") else tr("住在谷仓：吃全份，产的东西自动入库"), fontSize = 13.sp, color = P.ink)
                }
            },
            confirmButton = { TextButton({ if (pick != null) { pick = null; FarmUi.act("animal|${d.key}", true) { st, now -> Farm.buyAnimal(st, d.key, place, now) } } }) { Text(tr("确定")) } },
            dismissButton = { TextButton({ pick = null }) { Text(tr("取消")) } },
        )
    }
}

@Composable
private fun OrderCard(f: FarmState) {
    val o = f.trade.order
    val g = Farm.good(o.good)
    SectionTitle(tr("今天的订单"))
    MCard(padding = 12.dp) {
        if (g == null || o.n <= 0) { Text(tr("今天没有订单，明天再来看看"), fontSize = 13.sp, color = P.sub); return@MCard }
        val have = f.goods[g.key] ?: 0
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            FarmIcon(g.key, g.name, 48.dp)
            Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                Text(tr("{0}要 {1} 份{2}", Farm.merchant(o.merchant)?.name.orEmpty(), o.n, g.name), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = P.ink)
                Text(tr("报酬 {0} 萌点，不占今天的额度", o.reward), fontSize = 12.sp, color = P.sub)
                Text(if (o.done) tr("交过了，明天有新的") else tr("仓里有 {0} 份", have), fontSize = 12.sp, color = P.sub)
            }
            if (!o.done) GhostButton(tr("交货"), enabled = have >= o.n) { FarmUi.act("deliver") { st, now -> Farm.deliver(st, now) } }
        }
    }
}

/** 仓里能卖的货；今天想要的排在前面、标出来 */
@Composable
private fun SellShelf(f: FarmState, m: Farm.Merchant) {
    val day = LocalDate.parse(f.trade.day)
    val want = Farm.wanted(m, day)
    val left = Farm.quotaLeft(f)
    SectionTitle(tr("卖给{0}", m.name))
    Text(if (left > 0) tr("今天还收 {0} 萌点的货，订单不算在里面。", left) else tr("今天收够了，明天再来"), fontSize = 12.sp, color = P.sub)
    Text(tr("今天想要：{0}，价钱是平时的一倍半", want.mapNotNull { Farm.good(it)?.name }.joinToString(tr("、"))), fontSize = 12.sp, color = P.pink)
    Gap(8.dp)
    val list = Farm.goods.filter { (f.goods[it.key] ?: 0) > 0 }.sortedBy { it.key !in want }
    if (list.isEmpty()) { MdEmpty(tr("仓里还没有东西。种点菜、养只鸡，收来的就能卖")); return }
    Shelf(list) { g ->
        val have = f.goods[g.key] ?: 0
        val price = Farm.priceFor(m, g, day)
        Item(g.key, g.name, have, if (g.key in want) tr("今天想要") else null, tr("一件 {0} 萌点", price))
        GhostButton(tr("卖 1 件"), Modifier.fillMaxWidth(), enabled = left >= price) { FarmUi.act("sell") { st, now -> Farm.sell(st, m.id, g.key, 1, now) } }
        val n = minOf(have, left / price)
        if (n > 1) { Gap(4.dp); PrimaryButton(tr("卖 {0} 件 +{1}", n, n * price), Modifier.fillMaxWidth()) { FarmUi.act("sell") { st, now -> Farm.sell(st, m.id, g.key, n, now) } } }
    }
}

// ---------------- 谷仓存放清单 ----------------

@Composable
fun FarmBarnPage() {
    val f = rememberFarm()
    val desk = rememberFarmDesk()
    var group by rememberSaveable { mutableStateOf("all") }
    val cap = Farm.capacity(f); val used = Farm.stored(f)
    PageScaffold(tr("谷仓")) {
        MCard(padding = 12.dp) {
            Text(tr("已放 {0} / {1}", used, cap), fontSize = 17.sp, fontWeight = FontWeight.Bold, color = P.ink)
            Gap(8.dp)
            MdMeter(used * 100f / cap, P.mint, warnBelow = 0f)
            Farm.capacityPrice(f)?.let { cost ->
                Gap(10.dp)
                PriceButton(cost, label = tr("扩建"), primary = false) { desk.buy("barn", cost, tr("花 {0} 萌点扩建谷仓？", cost), tr("现在能放 {0} 件，扩建后能放得更多。", cap)) { st, now -> Farm.growBarn(st, now) } }
            }
        }
        Gap(10.dp)
        HRow { listOf("all" to tr("全部"), "crop" to tr("作物"), "made" to tr("产出")).forEach { (k, n) -> Pill(n, group == k) { group = k } } }
        Gap(8.dp)
        Text(tr("拿去厨房的给宠物吃，拿走就不能再卖了。"), fontSize = 12.sp, color = P.sub)
        Gap(8.dp)
        val list = Farm.goods.filter { (f.goods[it.key] ?: 0) > 0 && (group == "all" || (Farm.crop(it.key) != null) == (group == "crop")) }
        if (list.isEmpty()) MdEmpty(tr("这里还是空的"))
        Shelf(list) { g ->
            val have = f.goods[g.key] ?: 0
            Item(g.key, g.name, have, null, tr("平时一件卖 {0}", g.price), if (g.food == null) tr("宠物不吃这个") else "")
            if (g.food != null) {
                GhostButton(tr("拿 1 件去厨房"), Modifier.fillMaxWidth()) { FarmUi.act("kitchen") { st, now -> Farm.toPantry(st, g.key, 1, now) } }
                if (have > 1) { Gap(4.dp); GhostButton(tr("全拿去"), Modifier.fillMaxWidth()) {
                    desk.confirm("kitchen|${g.key}", tr("把 {0} 件{1}都拿去厨房？", have, g.name), tr("拿走就不能再卖了。")) { st, now -> Farm.toPantry(st, g.key, have, now) }
                } }
            }
        }
        GhostButton(tr("去卖货"), Modifier.fillMaxWidth()) { Nav.go("farm_shop:m_grain") }
    }
}

// ---------------- 总览 ----------------

@Composable
fun FarmPage() {
    val f = rememberFarm()
    var animal by remember { mutableStateOf<String?>(null) }
    var trough by remember { mutableStateOf<String?>(null) }
    PageScaffold(tr("农场")) {
        SectionTitle(tr("现在要做的"))
        MCard(padding = 12.dp) {
            val l = FarmText.todos(f)
            if (l.isEmpty()) Text(tr("都照顾好了，过一会儿再来看"), fontSize = 14.sp, color = P.sub)
            l.forEachIndexed { i, t ->
                if (i > 0) Divider()
                Row(Modifier.fillMaxWidth().clickable(onClickLabel = tr("带宠物过去")) { FarmUi.go(t.spot) }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    FarmIcon(t.icon, t.text, 32.dp)
                    Text(t.text, Modifier.weight(1f).padding(start = 10.dp), fontSize = 14.sp, color = P.ink)
                    Text(tr("过去 ›"), fontSize = 13.sp, color = P.mintDeep)
                }
            }
        }
        SectionTitle(tr("田里"))
        MCard(padding = 12.dp) {
            Farm.plots.filter { it.open }.forEachIndexed { i, p ->
                if (i > 0) Divider()
                val fd = Farm.field(f, p.id); val cells = Farm.cells(fd)
                val next = cells.filter { Farm.stage(it) in 1..3 && !FarmText.dry(f, p.id, it) }.minOfOrNull { it.need - it.grown }
                Row(Modifier.fillMaxWidth().clickable(onClickLabel = tr("带宠物过去")) { FarmUi.go(com.mengding.app.logic.FarmSpot("sign", p.id)) }.padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(FarmText.plotName(p.id), fontSize = 15.sp, color = P.ink)
                        Text(if (fd.open == 0) tr("还没开") else tr("种了 {0} 格，空着 {1} 格", cells.count { it.crop.isNotEmpty() }, cells.count { it.crop.isEmpty() }) +
                            (next?.let { " · " + tr("最早 {0}后熟", FarmText.span(it)) } ?: ""), fontSize = 12.sp, color = P.sub)
                    }
                    Text(tr("过去 ›"), fontSize = 13.sp, color = P.mintDeep)
                }
            }
        }
        SectionTitle(tr("动物"))
        MCard(padding = 12.dp) {
            if (f.animals.isEmpty()) Text(tr("还没有动物，去牧商那里看看"), fontSize = 14.sp, color = P.sub)
            else listOf(Farm.PEN, Farm.BARN).forEach { place ->
                val herd = Farm.herd(f, place)
                if (herd.isEmpty()) return@forEach
                ValueRow(tr("{0}的食槽", FarmText.placeName(place)), (Farm.troughLeft(f, place) ?: 0).let { if (it <= 0) tr("空了") else tr("够吃 {0}", FarmText.span(it)) }) { trough = place }
                herd.forEach { a ->
                    val d = Farm.animal(a.kind) ?: return@forEach
                    Divider()
                    Row(Modifier.fillMaxWidth().clickable { animal = a.id }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        FarmIcon(d.key, d.name, 32.dp)
                        Text(d.name, Modifier.weight(1f).padding(start = 10.dp), fontSize = 14.sp, color = P.ink)
                        Text(when { a.ready > 0 -> tr("攒了 {0} 份{1}", a.ready * d.batch, d.goodName); Farm.adult(a) -> tr("长大了"); else -> tr("还要 {0} 长大", FarmText.span(d.days * Farm.DAY - a.grown)) }, fontSize = 12.sp, color = P.sub)
                    }
                }
            }
        }
        SectionTitle(tr("谷仓和店铺"))
        MCard(padding = 12.dp) {
            NavRow(Ic.Box, tr("谷仓"), tr("已放 {0} / {1}", Farm.stored(f), Farm.capacity(f))) { Nav.go("farm_barn") }
            Farm.merchants.filter { it.open }.forEach { m ->
                Divider()
                NavRow(Ic.Bag, m.name, when (m.id) { "m_seed" -> tr("种子、工具、田地"); "m_herd" -> tr("动物、饲料、住处"); else -> tr("在{0}收货", com.mengding.app.logic.Places.title(m.at)) }) { Nav.go("farm_shop:" + m.id) }
            }
        }
    }
    animal?.let { id -> if (f.animals.any { it.id == id }) FarmDialog(Farm.animal(f.animals.first { it.id == id }.kind)?.name.orEmpty(), { animal = null }) { AnimalBody(f, id) } }
    trough?.let { place -> FarmDialog(tr("{0}的食槽", FarmText.placeName(place)), { trough = null }) { TroughBody(f, place) } }
}

@Composable
private fun FarmDialog(title: String, onClose: () -> Unit, body: @Composable () -> Unit) = AlertDialog(
    onDismissRequest = onClose,
    title = { Text(title) },
    text = { Column(Modifier.verticalScroll(rememberScrollState())) { body() } },
    confirmButton = { TextButton(onClose) { Text(tr("收起")) } },
)
