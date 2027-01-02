package com.mengding.app.ui

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mengding.app.data.FarmState
import com.mengding.app.data.Store
import com.mengding.app.logic.Farm
import com.mengding.app.logic.FarmSpot
import com.mengding.app.logic.FarmText
import com.mengding.app.logic.Places
import com.mengding.app.logic.Travel
import com.mengding.app.logic.tr
import com.mengding.app.unity.UnityHost
import kotlinx.coroutines.delay

/** 面板最多占场景多高 */
private const val COVER = .5f

/**
 * 首页场景上的农场：把农场的样子发给场景，收场景里的点击，在下面弹小面板。
 * 场景 ready 里带 "farm":1 才会用到这里（UnityHost.farmOn）。
 */
@Composable
internal fun BoxWithConstraintsScope.FarmScene(expanded: Boolean) {
    val f = rememberFarm()
    val shot = remember(f) { Farm.snapshot(f) }
    LaunchedEffect(shot, UnityHost.ready) { UnityHost.farm(shot) }
    LaunchedEffect(Unit) {
        UnityHost.events.collect { e ->
            if (e.optString("evt") == "farm_tap")
                FarmUi.tap(FarmSpot(e.optString("kind"), e.optString("id"), e.optInt("index", -1)), if (e.has("y")) e.optDouble("y").toFloat() else null)
        }
    }
    FarmTravel(f)
    LaunchedEffect(expanded) { if (!expanded) { FarmUi.target = null; FarmUi.going = null } }
    // 换了场景（或者动物搬走了），上一处的面板收掉；大场景里只是走过了边界不算
    val gone = FarmUi.target?.let { t -> FarmText.sceneOf(f, t).let { it == null || !Places.joined(it, UnityHost.scene) } } == true
    LaunchedEffect(gone) { if (gone) FarmUi.target = null }
    val target = FarmUi.target?.takeIf { expanded && !gone && UnityHost.trip == null }
    LaunchedEffect(target, UnityHost.ready) { if (UnityHost.ready) UnityHost.farmFocus(target, COVER) }
    BackHandler(target != null) { FarmUi.target = null }
    if (target == null) return
    // 场景会把点中的地方挪到面板上面；报上来的位置本来就在下半边的，面板先放到上面去，免得盖住
    val top = (FarmUi.tapY ?: 0f) > 1 - COVER
    Column(Modifier.align(if (top) Alignment.TopCenter else Alignment.BottomCenter).widthIn(max = 620.dp).fillMaxWidth()
        .padding(top = if (top) 8.dp else 0.dp).heightIn(max = maxHeight * COVER)
        .then(if (top) Modifier.mdPanel(strong = true) else Modifier.mdSheet())
        .clickable(remember { MutableInteractionSource() }, null) {}      // 点在面板上不会点到场景
        .padding(horizontal = 14.dp, vertical = 8.dp)) {
        key(target) { FarmPanel(f, target) { FarmUi.target = null } }
    }
}

/** 点了多久还没轮到就算了，免得过后突然自己走 */
private const val GO_WAIT = 60_000L
/** 叫场景换地方，多久没动身（或者去了别处）就算没成 */
private const val MOVE_WAIT = 8_000L

/** 总览里点的地方：先到那个场景（去别的大地图要花萌点，先问），到了再叫宠物走过去、弹面板。每一步都有时限，不会一直等 */
@Composable
private fun FarmTravel(f: FarmState) {
    val ctx = LocalContext.current
    val go = FarmUi.going ?: return
    val dest = FarmText.sceneOf(f, go.spot)
    val here = UnityHost.scene
    val idle = UnityHost.ready && UnityHost.trip == null
    val cost = if (dest == null || go.paid) 0 else Travel.direct(here, dest)
    LaunchedEffect(go, dest, here, idle) {
        when {
            dest == null -> FarmUi.going = null
            !idle -> if (!go.sent) {
                delay((go.at + GO_WAIT - SystemClock.uptimeMillis()).coerceAtLeast(0))
                FarmUi.going = null
            }
            here == dest -> {
                FarmUi.going = null; FarmUi.tapY = null; FarmUi.target = go.spot.takeIf { it.kind != "merchant" }      // 商人没有小面板，走过去就行
                UnityHost.farmGo(go.spot)
            }
            go.sent -> { delay(MOVE_WAIT); FarmUi.going = null; MdToasts.show(tr("没去成，再点一次试试")) }
            cost == 0 -> { FarmUi.going = go.copy(sent = true); UnityHost.gotoScene(dest) }
        }
    }
    if (dest != null && idle && !go.sent && here != dest && cost > 0) {
        val points = Store.config.collectAsState().value.economy.points
        MdConfirm(tr("去「{0}」？", Places.title(dest)), tr("世界地图传送要花 {0} 萌点（现在有 {1}）", cost, points), tr("传送"), onDismiss = { FarmUi.going = null }) {
            if (FarmUi.going === go) {
                val err = Travel.pay(ctx, cost)
                FarmUi.going = if (err == null) go.copy(paid = true) else null
                if (err != null) MdToasts.show(err)
            }
        }
    }
}

@Composable
private fun FarmPanel(f: FarmState, s: FarmSpot, close: () -> Unit) {
    val animal = f.animals.firstOrNull { it.id == s.id }
    val title = when (s.kind) {
        "cell", "sign" -> FarmText.plotName(s.id)
        "trough" -> tr("{0}的食槽", FarmText.placeName(s.id))
        else -> animal?.let { Farm.animal(it.kind)?.name }.orEmpty()
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = P.ink)
        // 木牌：种了几格、开地放在这一行，下面的高度留给种子
        if (s.kind == "sign") SignHead(f, s.id, Modifier.weight(1f)) else Spacer(Modifier.weight(1f))
        Text(tr("收起"), Modifier.clickable(onClick = close).padding(horizontal = 10.dp, vertical = 6.dp), fontSize = 13.sp, color = P.mintDeep)
    }
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
        when (s.kind) {
            "cell" -> CellBody(f, s.id, s.index)
            "sign" -> SignBody(f, s.id)
            "trough" -> TroughBody(f, s.id)
            else -> if (animal != null) AnimalBody(f, s.id) else LaunchedEffect(Unit) { close() }     // 刚被接走
        }
    }
}

// ---------------- 一格地 ----------------

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CellBody(f: FarmState, plot: String, i: Int) {
    val desk = rememberFarmDesk()
    val p = Farm.plot(plot) ?: return
    val fd = Farm.field(f, plot)
    if (i >= fd.open) {
        Text(tr("这块地还没开"), fontSize = 14.sp, color = P.ink)
        Gap(6.dp)
        UnlockButton(p, fd.open, desk)
        return
    }
    val cells = Farm.cells(fd)
    val c = cells[i]
    if (c.crop.isEmpty()) { SeedRow(f, plot, i, cells.count { it.crop.isEmpty() }, desk); return }
    val d = Farm.crop(c.crop)
    val ripe = Farm.stage(c) == 4
    val dry = FarmText.dry(f, plot, c)
    val bug = Farm.hasBug(plot, i, c)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        FarmIcon(c.crop, d?.name.orEmpty(), 48.dp)
        Column(Modifier.weight(1f).padding(start = 10.dp)) {
            Text(d?.name.orEmpty(), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = P.ink)
            Text(if (ripe) tr("熟了，能收 {0} 件", d?.let { Farm.harvestOf(it, bug) } ?: 0) else tr("还要长 {0}", FarmText.span(c.need - c.grown)), fontSize = 13.sp, color = P.ink)
            if (dry) Text(tr("土干了，浇了水才接着长"), fontSize = 13.sp, color = P.danger)
            if (bug && d != null) Text(tr("有虫，不捉会少收 {0} 个", d.yields - Farm.harvestOf(d, true)), fontSize = 13.sp, color = P.danger)
            if (!ripe && c.fert) Text(tr("施过肥了"), fontSize = 12.sp, color = P.sub)
        }
    }
    Gap(8.dp)
    val row = i / p.cols
    if (ripe) {
        val whole = "sickle" in f.tools
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (bug) BugButtons(f, plot, i)
            PrimaryButton(if (whole) tr("收割这一排") else tr("收割")) {
                FarmUi.act("reap") { st, now -> if (whole) Farm.harvestRow(st, plot, row, now) else Farm.harvest(st, plot, i, now) }
            }
        }
        return
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (!fd.sprinkler) {
            val whole = "can" in f.tools
            GhostButton(if (whole) tr("浇这一排") else tr("浇水")) { FarmUi.act("water") { st, now -> if (whole) Farm.waterRow(st, plot, row, now) else Farm.water(st, plot, i, now) } }
        }
        if (!c.fert) {
            val n = f.items["fert"] ?: 0
            if (n > 0) GhostButton(tr("施肥（还有 {0} 份）", n)) { FarmUi.act("fert") { st, now -> Farm.fertilize(st, plot, i, now) } }
            else PackButton("fert", desk)
        }
        if (bug) BugButtons(f, plot, i)
    }
}

/** 捉这一格；有农药的话还能整块田打一次。i = null 只给打药 */
@Composable
private fun BugButtons(f: FarmState, plot: String, i: Int?) {
    if (i != null) GhostButton(tr("捉虫")) { FarmUi.act("bug") { st, now -> Farm.catchBug(st, plot, i, now) } }
    val n = f.items["spray"] ?: 0
    if (n > 0) GhostButton(tr("整块田打药（还有 {0} 份）", n)) { FarmUi.act("spray") { st, now -> Farm.spray(st, plot, now) } }
}

@Composable
internal fun UnlockButton(p: Farm.Plot, open: Int, desk: FarmDesk) = PriceButton(p.price, label = tr("开出剩下的 {0} 格", p.size - open)) {
    desk.buy("unlock|${p.id}", p.price, tr("花 {0} 萌点开地？", p.price), tr("{0}剩下的 {1} 格一次全开出来。", FarmText.plotName(p.id), p.size - open)) { st, now -> Farm.unlock(st, p.id, now) }
}

// ---------------- 田头木牌：整块田一起 ----------------

@Composable
private fun SignHead(f: FarmState, plot: String, modifier: Modifier) {
    val p = Farm.plot(plot) ?: return
    val fd = Farm.field(f, plot)
    val empty = Farm.cells(fd).count { it.crop.isEmpty() }
    Row(modifier.padding(start = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(if (fd.open == 0) tr("还没开") else tr("种了 {0} 格，空着 {1} 格", fd.open - empty, empty), Modifier.weight(1f), fontSize = 13.sp, color = P.sub)
        if (fd.open < p.size) UnlockButton(p, fd.open, rememberFarmDesk())
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SignBody(f: FarmState, plot: String) {
    val desk = rememberFarmDesk()
    val cells = Farm.cells(Farm.field(f, plot))
    val empty = cells.count { it.crop.isEmpty() }
    val ripe = cells.count { Farm.stage(it) == 4 }
    val dry = cells.count { FarmText.dry(f, plot, it) }
    val bugs = cells.withIndex().count { (i, c) -> Farm.hasBug(plot, i, c) }
    // 几句话排成一行，放不下再折：竖着排会把下面的按钮挤出去
    FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        if (ripe > 0) Text(tr("{0} 格熟了", ripe) + if ("sickle" in f.tools) "" else tr("，有镰刀才能一次收整块田"), fontSize = 13.sp, color = P.ink)
        if (dry > 0) Text(tr("{0} 格干了", dry) + if ("can" in f.tools) "" else tr("，有大水壶才能一次浇整块田"), fontSize = 13.sp, color = P.danger)
        if (bugs > 0) Text(tr("{0} 格有虫，不捉会少收", bugs), fontSize = 13.sp, color = P.danger)
    }
    if (ripe + dry + bugs > 0) Gap(8.dp)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (bugs > 0) { if ((f.items["spray"] ?: 0) > 0) BugButtons(f, plot, null) else PackButton("spray", desk) }
        if (ripe > 0 && "sickle" in f.tools) PrimaryButton(tr("收割整块田")) { FarmUi.act("reap") { st, now -> Farm.harvestAll(st, plot, now) } }
        if (dry > 0 && "can" in f.tools) GhostButton(tr("浇整块田")) { FarmUi.act("water") { st, now -> Farm.waterAll(st, plot, now) } }
    }
    if (empty > 0) { if (ripe + dry + bugs > 0) Gap(8.dp); SeedRow(f, plot, null, empty, desk) }
}

/** 耗材用完了，就地买一包 */
@Composable
internal fun PackButton(key: String, desk: FarmDesk) {
    val p = Farm.packs.first { it.key == key }
    PriceButton(p.price, label = tr("买 {0} 份{1}", p.n, p.name), primary = false) { desk.buy("pack|$key", p.price, tr("买{0}？", p.name)) { st, now -> Farm.buyPack(st, key, now) } }
}

/** 横着一排种子，点了就种第 i 格；下面的按钮把这块田的空地全种上。i = null 是木牌，只能全种。先用存着的种子，不够的按原价现买 */
@Composable
private fun SeedRow(f: FarmState, plot: String, i: Int?, empty: Int, desk: FarmDesk) {
    Text((if (i == null) tr("空地种什么？") else tr("种点什么？点一下种这一格。")) + tr("先用存着的种子，没有就按原价现买"), fontSize = 12.sp, color = P.sub)
    Gap(4.dp)
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Farm.crops.forEach { d ->
            val cost = Farm.plantCost(f, d.key, empty)
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                // 图标在左、字在右：面板只有半个场景高，竖着摆下面的按钮就露不出来
                Row(Modifier.width(150.dp).padding(end = 3.dp, bottom = 3.dp).mdTile(radius = 16.dp)
                    .then(if (i == null) Modifier else Modifier.clickable(onClickLabel = tr("种下")) { FarmUi.act("plant|$plot|$i", true) { st, now -> Farm.plant(st, plot, listOf(i), d.key, now) } }).padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    FarmIcon(d.key, d.name, 36.dp)
                    Column(Modifier.weight(1f).padding(start = 6.dp)) {
                        Text(d.name, fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold, color = P.ink, maxLines = 1)
                        Text(tr("{0} 萌点 · {1}", d.seed, FarmText.span(d.hours * Farm.HOUR)), fontSize = 11.sp, lineHeight = 15.sp, color = P.sub, maxLines = 1)
                        Text(tr("有 {0} 份种子", f.seeds[d.key] ?: 0), fontSize = 11.sp, lineHeight = 15.sp, color = P.sub, maxLines = 1)
                    }
                }
                if (empty > 1 || i == null) {
                    fun fill() = desk.buy("fill|$plot", cost, tr("种满这块田？"), tr("{0} 格空地全种{1}：用掉 {2} 份种子，再花 {3} 萌点。", empty, d.name, minOf(empty, f.seeds[d.key] ?: 0), cost)) { st, now ->
                        Farm.plant(st, plot, Farm.cells(Farm.field(st.farm, plot)).indices.toList(), d.key, now)
                    }
                    if (cost > 0) PriceButton(cost, label = tr("种满 {0} 格", empty), primary = false) { fill() } else GhostButton(tr("种满 {0} 格", empty)) { fill() }
                }
            }
        }
    }
}

// ---------------- 食槽、动物 ----------------

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TroughBody(f: FarmState, place: String) {
    val desk = rememberFarmDesk()
    val left = Farm.troughLeft(f, place)
    val feed = f.items["feed"] ?: 0
    val wheat = f.goods["wheat"] ?: 0
    Text(when { left == null -> tr("这里还没有动物"); left <= 0 -> tr("空了，添了才接着长、接着产"); else -> tr("还够吃 {0}", FarmText.span(left)) },
        fontSize = 14.sp, color = if (left != null && left <= 0) P.danger else P.ink)
    Text(tr("最多放 3 天的量。你有饲料 {0} 份、小麦 {1} 个，小麦 1 个顶 1 份。", feed, wheat), fontSize = 12.sp, color = P.sub)
    Gap(8.dp)
    if (left != null) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (feed > 0) GhostButton(tr("添满饲料")) { FarmUi.act("trough") { st, now -> Farm.fillTrough(st, place, now) } }
        if (wheat > 0) GhostButton(tr("不够的用小麦补")) { FarmUi.act("trough") { st, now -> Farm.fillTrough(st, place, now, wheat = true) } }
        PackButton("feed", desk)
    }
}

/** 场景面板和「农场」总览里都用它 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AnimalBody(f: FarmState, id: String) {
    val desk = rememberFarmDesk()
    val a = f.animals.firstOrNull { it.id == id } ?: return
    val d = Farm.animal(a.kind) ?: return
    val adult = Farm.adult(a)
    val left = Farm.troughLeft(f, a.place) ?: 0
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        FarmIcon(d.key, d.name, 48.dp)
        Column(Modifier.weight(1f).padding(start = 10.dp)) {
            Text(if (adult) tr("长大了，每 {0} 小时产 {1} 份{2}", d.every, d.batch, d.goodName) else tr("还要 {0} 长大", FarmText.span(d.days * Farm.DAY - a.grown)), fontSize = 14.sp, color = P.ink)
            Text(if (left <= 0) tr("食槽空了，停着没长") else tr("食槽还够吃 {0}", FarmText.span(left)), fontSize = 13.sp, color = if (left <= 0) P.danger else P.sub)
            if (a.ready > 0) Text(tr("攒了 {0} 份{1}", a.ready * d.batch, d.goodName), fontSize = 13.sp, color = P.ink)
            else if (Farm.waiting(a)) Text(tr("谷仓满了，{0}放不进去", d.goodName), fontSize = 13.sp, color = P.danger)
            Text(if (a.place == Farm.PEN) tr("住在围栏：吃一半，产的东西要你来收") else tr("住在谷仓：吃全份，产的东西自动入库"), fontSize = 12.sp, color = P.sub)
        }
    }
    Gap(8.dp)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (a.ready > 0) PrimaryButton(tr("收{0}", d.goodName)) { FarmUi.act("collect") { st, now -> Farm.collect(st, id, now) } }
        val to = if (a.place == Farm.PEN) Farm.BARN else Farm.PEN
        GhostButton(tr("搬去{0}", FarmText.placeName(to))) { FarmUi.act("move") { st, now -> Farm.moveAnimal(st, id, to, now) } }
        if (adult) GhostButton(tr("请牧商接走")) {
            desk.confirm("bye|$id", tr("让牧商把{0}接走？", d.name), tr("退你 {0} 萌点，接走以后就回不来了。", d.cost / 2)) { st, now -> Farm.farewell(st, id, now) }
        }
    }
}
