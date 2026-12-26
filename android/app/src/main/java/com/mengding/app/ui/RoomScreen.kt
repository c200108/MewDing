package com.mengding.app.ui

import com.mengding.app.logic.tr

import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import com.mengding.app.data.Pet
import com.mengding.app.data.Store
import com.mengding.app.R
import com.mengding.app.logic.Actions
import com.mengding.app.logic.Catalog
import com.mengding.app.logic.PetSim
import com.mengding.app.pet.PetFx
import com.mengding.app.pet.Outfits

/** 宠物部屋（需求 E3f/E3g）：所有宠物都在这里，同一时间只有一只出门 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RoomScreen() {
    val cfg by Store.config.collectAsState()
    CoachFor("room", listOf(Coach.Tip("room_house", tr("只有带出门的那只能在首页互动；屋里的宠物点开可以喂、换装、带它出门"))))
    PageScaffold(tr("宠物部屋")) {
        // 屋子：所有宠物在地板上各自待着
        Box(
            Modifier.fillMaxWidth().height(170.dp).coachTarget("room_house").clip(RoundedCornerShape(26.dp)),
        ) {
            // 4.0.27：换成重做的部屋（壁炉前），白天夜里各一张；贴着下沿裁，屏幕再宽脚下也是地板
            val hour = remember { java.time.LocalTime.now().hour }
            Image(painterResource(if (com.mengding.app.logic.Time.isNight(hour)) R.drawable.room_hd2d_night else R.drawable.room_hd2d_day), null,
                Modifier.fillMaxWidth().height(170.dp), alignment = Alignment.BottomCenter, contentScale = ContentScale.Crop)
            RoomPets(cfg, Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp))
            Text(
                if (cfg.pets.size <= 1) tr("屋里空空的，领养一只新伙伴吧") else tr("出门的那只不在屋里"),
                Modifier.align(Alignment.TopStart).padding(10.dp).clip(RoundedCornerShape(10.dp)).background(P.card.copy(alpha = .86f))
                    .padding(horizontal = 9.dp, vertical = 4.dp), fontSize = 12.sp, color = P.ink,
            )
        }
        Row(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(tr("我的宠物（{0}）", cfg.pets.size), Modifier.weight(1f), fontSize = 14.sp, color = P.sub, fontWeight = FontWeight.SemiBold)
            GhostButton(tr("换装商店"), icon = Ic.Gift) { Nav.go("shop") }
            Spacer(Modifier.width(8.dp))
            GhostButton(tr("领养"), icon = Ic.Heart) { Nav.go("adopt") }
        }
        Gap(6.dp)
        FeedAllCard()
        Gap(10.dp)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            cfg.pets.forEach { p -> PetCard(p, p.id == cfg.outingId) { Nav.go("pet:${p.id}") } }
        }
        Gap(14.dp)
        Text(tr("部屋里的宠物饿得比出门时慢一半，记得进来喂一喂。体力耗尽的宠物会沉睡，不愿意出门。"),
            fontSize = 12.sp, color = P.sub)
    }
}

@Composable
private fun PetCard(p: Pet, outing: Boolean, onClick: () -> Unit) {
    val cfg = Store.cfg
    Column(
        Modifier.width(164.dp).padding(end = 3.dp, bottom = 3.dp).mdTile(outing, radius = 20.dp)
            .clickable(onClick = onClick).padding(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(p.name, Modifier.weight(1f), fontWeight = FontWeight.Bold, color = P.ink, maxLines = 1)
            Text("Lv.${Catalog.level(p.exp)}", fontSize = 12.sp, color = if (outing) tagInk() else P.mintDeep)
        }
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            PetSprite(p.species, PetFx.actionFor(p, cfg, isOuting = outing), 96.dp, outfits = p.worn)
        }
        if (outing) Text(tr("出门陪你中"), fontSize = 12.sp, color = if (Md.kind == MdKind.PIXEL) P.mint else tagInk(), fontWeight = FontWeight.SemiBold)
        else Text(PetSim.describe(p), fontSize = 12.sp, color = P.sub)
        Gap(6.dp)
        StatBar(tr("体力"), p.stamina, P.mint)
        Gap(4.dp)
        StatBar(tr("饱食"), p.satiety, P.gold)
        Gap(4.dp)
        StatBar(tr("水分"), p.hydration, P.blue)
    }
}

@Composable
fun PetDetailPage(id: String) {
    val ctx = LocalContext.current
    val toast = toaster()
    val cfg by Store.config.collectAsState()
    val p = cfg.pets.firstOrNull { it.id == id } ?: run { Nav.back(); return }
    val outing = p.id == cfg.outingId
    var renaming by remember { mutableStateOf(false) }
    PageScaffold(p.name) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            PetSprite(p.species, PetFx.actionFor(p, cfg, isOuting = outing), 200.dp, outfits = p.worn, modifier =
                Modifier.clickable { com.mengding.app.pet.PetVoice.play(ctx, p.species); toast(Actions.petPet(ctx, p.id)) })
        }
        Text("${Catalog.of(p.species).name} · ${Catalog.of(p.species).intro}", fontSize = 13.sp, color = P.sub)
        Gap()
        MCard {
            StatBar(tr("体力"), p.stamina, P.mint); Gap(8.dp)
            StatBar(tr("饱食"), p.satiety, P.gold); Gap(8.dp)
            StatBar(tr("水分"), p.hydration, P.blue)
        }
        Gap()
        HRow {
            if (outing) PrimaryButton(tr("召回"), Modifier.weight(1f)) { toast(Actions.recall(ctx, p.id)) }
            else PrimaryButton(tr("让它出门"), Modifier.weight(1f)) { toast(Actions.setOuting(ctx, p.id)) }
            GhostButton(tr("改名"), icon = Ic.Edit) { renaming = true }
        }
        Gap(10.dp)
        if (outing) Text(tr("它现在正在出门，召回后会回到部屋。人的喝水和吃饭记录不会改变宠物状态。"), fontSize = 13.sp, color = P.sub)
        MCard {
            HRow {
                Text(tr("萌度"), fontSize = 14.sp, color = P.sub)
                Spacer(Modifier.weight(1f))
                Text("${Outfits.cuteness(ctx, p.worn)}", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = P.pink)
            }
            Text(tr("根据当前穿着的服装价格计算，穿得越贵萌度越高。"), fontSize = 12.sp, color = P.sub)
        }
        SectionTitle(tr("你们俩"))
        GrowthCard(p)
        SectionTitle(tr("喂食"))
        FoodPicker(p)
        if (p.sleeping) {
            Gap(8.dp)
            GhostButton(tr("叫醒它"), icon = Ic.Bell) { toast(Actions.wakePet(ctx, p.id)) }
        }

        SectionTitle(tr("等级"))
        MCard {
            val lv = Catalog.level(p.exp)
            val (lo, hi) = Catalog.expRange(p.exp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Lv.$lv", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = P.mintDeep)
                Spacer(Modifier.width(10.dp))
                Text(if (hi > lo) tr("经验 {0} / {1}", p.exp - lo, hi - lo) else tr("已满级"), fontSize = 13.sp, color = P.sub)
            }
            Gap(8.dp)
            StatBar(tr("经验"), if (hi > lo) (p.exp - lo) * 100f / (hi - lo) else 100f, P.purple)
            Gap(10.dp)
            Text(tr("陪伴、被摸、宠物喂食都会涨经验；人的喝水和吃饭只记录在首页。"), fontSize = 12.sp, color = P.sub)
            Gap(8.dp)
            Catalog.unlocks.forEach { (need, name) ->
                Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(if (lv >= need) Ic.Check else Ic.Lock, null, Modifier.size(16.dp), tint = if (lv >= need) P.mint else P.sub)
                    Spacer(Modifier.width(6.dp))
                    Text(tr("Lv.{0} 解锁「{1}」", need, name), fontSize = 14.sp, color = if (lv >= need) P.ink else P.sub)
                }
            }
            Text(tr("已解锁动作可以在桌面长按菜单中手动触发，空闲时也会随机出现。"), fontSize = 12.sp, color = P.sub)
        }

        SectionTitle(tr("换装"))
        WardrobeCard(p)
    }
    if (renaming) {
        var name by remember { mutableStateOf(p.name) }
        AlertDialog(
            onDismissRequest = { renaming = false },
            title = { Text(tr("改名")) },
            text = { OutlinedTextField(name, { name = it.take(8) }, singleLine = true) },
            confirmButton = { TextButton({
                val msg = Actions.rename(ctx, p.id, name)
                toast(msg)
                if (msg.startsWith(tr("改名成功"))) renaming = false
            }) { Text(tr("确定")) } },
            dismissButton = { TextButton({ renaming = false }) { Text(tr("取消")) } },
        )
    }
}

@Composable
fun AdoptPage() {
    val ctx = LocalContext.current
    val toast = toaster()
    val cfg by Store.config.collectAsState()
    var picking by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    val price = Catalog.price(cfg.pets.size)
    PageScaffold(tr("领养新伙伴")) {
        MCard {
            HRow {
                PointsIcon(24.dp)
                Text(tr("我的萌点：{0}", cfg.economy.points), Modifier.weight(1f), fontSize = 15.sp, color = P.ink)
                Text(tr("这一只 {0} 萌点", price), fontSize = 13.sp, color = P.sub)
            }
            Gap(8.dp)
            Text(tr("打卡领养：连续 7 天喝水达标，或连续 7 天按时睡觉，各送一次免费领养。"), fontSize = 12.sp, color = P.sub)
            Text(tr("喝水连续 {0} 天 · 按时睡觉连续 {1} 天 · 免费次数 {2}", cfg.economy.waterStreak, cfg.economy.sleepStreak, cfg.economy.freeAdopts),
                fontSize = 12.sp, color = P.mintDeep)
        }
        Gap()
        Catalog.all.forEach { sp ->
            val owned = cfg.pets.count { it.species == sp.key }
            MCard(Modifier.padding(bottom = 10.dp)) {
                HRow(gap = 12.dp) {
                    PetSprite(sp.key, "idle", 72.dp)
                    Column(Modifier.weight(1f)) {
                        Text(sp.name + if (owned > 0) tr("（已有 {0} 只）", owned) else "", fontWeight = FontWeight.SemiBold, color = P.ink)
                        Text(sp.intro, fontSize = 12.sp, color = P.sub)
                    }
                }
                Gap(8.dp)
                HRow {
                    GhostButton(tr("{0} 萌点领养", price), Modifier.weight(1f), enabled = cfg.economy.points >= price) { picking = sp.key to false }
                    if (cfg.economy.freeAdopts > 0) PrimaryButton(tr("免费领养"), Modifier.weight(1f)) { picking = sp.key to true }
                }
            }
        }
    }
    picking?.let { (key, free) ->
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { picking = null },
            title = { Text(tr("给它起个名字")) },
            text = { OutlinedTextField(name, { name = it.take(8) }, placeholder = { Text(Catalog.of(key).defaultName) }, singleLine = true) },
            confirmButton = { TextButton({ toast(Actions.adopt(ctx, key, name, free)); picking = null }) { Text(tr("领养")) } },
            dismissButton = { TextButton({ picking = null }) { Text(tr("取消")) } },
        )
    }
}

/** 宠物详情里的"衣柜"：按分类列出已买的服装，点一下穿上（同分类换下旧的），再点一下脱下 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WardrobeCard(p: Pet) {
    val ctx = LocalContext.current
    val cfg by Store.config.collectAsState()
    val all = com.mengding.app.pet.Outfits.all(ctx)
    val owned = all.filter { it.key in cfg.economy.ownedOutfits }
    MCard {
        if (owned.isEmpty()) Text(tr("衣柜还是空的，去换装商店用萌点买吧。"), fontSize = 14.sp, color = P.sub)
        com.mengding.app.pet.Outfits.CATEGORIES.reversed().forEach { cat ->
            val list = owned.filter { it.category == cat }
            if (list.isEmpty()) return@forEach
            Text(tr(cat), Modifier.padding(top = 6.dp, bottom = 6.dp), fontSize = 13.sp, color = P.sub, fontWeight = FontWeight.SemiBold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                list.forEach { o ->
                    val on = o.key in p.worn
                    Column(
                        Modifier.width(72.dp).padding(end = 3.dp, bottom = 3.dp).mdTile(on, radius = 14.dp)
                            .clickable { Actions.wear(ctx, p.id, o.key, !on) }.padding(6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        PixelIcon(o.key, 48.dp)
                        Text(if (on) tr("穿着中") else o.name, fontSize = 11.sp, color = if (on) tagInk() else P.ink, maxLines = 1)
                    }
                }
            }
        }
        Gap(10.dp)
        HRow {
            GhostButton(tr("去换装商店"), icon = Ic.Gift) { Nav.go("shop") }
            if (p.worn.isNotEmpty()) GhostButton(tr("全部脱下")) { Actions.undress(ctx, p.id) }
        }
    }
}

/** 32×32 像素图标（服装或食物），最近邻放大 */
@Composable
fun PixelIcon(key: String, size: androidx.compose.ui.unit.Dp, food: Boolean = false) {
    val ctx = LocalContext.current
    val img = remember(key) {
        (if (food) com.mengding.app.pet.Foods.iconBitmap(ctx, key) else com.mengding.app.pet.Outfits.iconBitmap(ctx, key)).asImageBitmap()
    }
    androidx.compose.foundation.Canvas(Modifier.size(size)) {
        drawImage(img, dstSize = androidx.compose.ui.unit.IntSize(this.size.width.toInt(), this.size.height.toInt()),
            filterQuality = androidx.compose.ui.graphics.FilterQuality.None)
    }
}

/** 换装商店：按分类（帽子 / 发饰 / 眼镜 / 颈饰 / 衣服 / 背饰）列出，买之前能先试穿，买完直接给出门的宠物穿上 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ShopPage() {
    val ctx = LocalContext.current
    val toast = toaster()
    val cfg by Store.config.collectAsState()
    val pet = PetSim.outing(cfg)
    var cat by remember { mutableStateOf(tr("全部")) }
    val cats = listOf(tr("全部")) + com.mengding.app.pet.Outfits.CATEGORIES.reversed()
    PageScaffold(tr("换装商店")) {
        MCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                pet?.let { PetSprite(it.species, "energetic", 96.dp, outfits = it.worn) }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(pet?.let { tr("{0} 在试衣镜前", it.name) } ?: tr("试衣镜"), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = P.ink)
                    Text(tr("我的萌点：{0}", cfg.economy.points), fontSize = 13.sp, color = P.sub)
                    Text(tr("每个分类可以穿一件，几件可以一起穿"), fontSize = 12.sp, color = P.sub)
                }
            }
        }
        Gap()
        OutfitShopContent()
    }
}

/** 服装货架：分类筛选 + 像素图标 + 试穿、购买、穿上、脱下 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OutfitShopContent() {
    val ctx = LocalContext.current
    val toast = toaster()
    val cfg by Store.config.collectAsState()
    val pet = PetSim.outing(cfg)
    var cat by remember { mutableStateOf(tr("全部")) }
    val cats = listOf(tr("全部")) + com.mengding.app.pet.Outfits.CATEGORIES.reversed()
    var trying by remember { mutableStateOf<com.mengding.app.pet.Outfits.Item?>(null) }
    fun buy(o: com.mengding.app.pet.Outfits.Item) {
        val m = Actions.buyOutfit(ctx, o.key); toast(m)
        if (m.startsWith(tr("买到了")) && pet != null) Actions.wear(ctx, pet.id, o.key, true)
    }
    trying?.let { o -> if (pet != null) TryOnDialog(pet, o, cfg.economy.points, onBuy = { buy(o); trying = null }) { trying = null } }
    run {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            cats.forEach { c -> Pill(if (c == tr("全部")) c else tr(c), cat == c) { cat = c } }
        }
        Gap()
        val shown = com.mengding.app.pet.Outfits.all(ctx).filter { (cat == tr("全部") || it.category == cat) && (it.festival == null || it.key in cfg.economy.ownedOutfits) }
        shown.chunked(2).forEach { pair -> Row(Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Max).padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            pair.forEach { o ->
                val owned = o.key in cfg.economy.ownedOutfits
                val wearing = pet != null && o.key in pet.worn
                Column(
                    Modifier.weight(1f).fillMaxHeight().padding(end = 3.dp, bottom = 3.dp).mdTile(wearing, radius = 20.dp).padding(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(Modifier.fillMaxWidth().height(96.dp), contentAlignment = Alignment.Center) {
                        PixelIcon(o.key, 80.dp)
                        Text(tr(o.category), Modifier.align(Alignment.TopStart).mdTag()
                            .padding(horizontal = 6.dp, vertical = 1.dp), fontSize = 10.sp, color = tagInk())
                    }
                    Gap(6.dp)
                    Text(o.name, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = P.ink)
                    Spacer(Modifier.weight(1f))   // 同一排两张卡片一样高，按钮对齐
                    Gap(6.dp)
                    when {
                        !owned -> {
                            if (pet != null) {
                                GhostButton(tr("试穿"), Modifier.fillMaxWidth()) { trying = o }
                                Gap(4.dp)
                            }
                            PriceButton(o.price, Modifier.fillMaxWidth()) { buy(o) }
                        }
                        pet == null -> Text(tr("已拥有"), color = P.sub)
                        wearing -> GhostButton(tr("脱下"), Modifier.fillMaxWidth()) { Actions.wear(ctx, pet.id, o.key, false) }
                        else -> GhostButton(tr("穿上"), Modifier.fillMaxWidth()) { Actions.wear(ctx, pet.id, o.key, true) }
                    }
                }
            }
            if (pair.size == 1) Spacer(Modifier.weight(1f))
        } }
    }
}

/** 试穿：不花萌点，看看出门的宠物穿上是什么样。先单看这一件，免得被身上的披风、围巾挡住；再看和身上的搭不搭。满意再买 */
@Composable
internal fun TryOnDialog(pet: Pet, o: com.mengding.app.pet.Outfits.Item, points: Int, onBuy: () -> Unit, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val matched = remember(pet.worn, o.key) { com.mengding.app.pet.Outfits.put(ctx, pet.worn, o.key) }
    var solo by remember(o.key) { mutableStateOf(true) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(tr("{0}试穿{1}", pet.name, o.name)) },
        text = {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                PetSprite(pet.species, "idle", 192.dp, outfits = if (solo) listOf(o.key) else matched)
                if (matched.size > 1) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Pill(tr("只看这件"), solo) { solo = true }
                        Pill(tr("搭配身上的"), !solo) { solo = false }
                    }
                    Gap(10.dp)
                }
                Text(tr("试穿不花萌点。你有 {0} 萌点，这件要 {1}", points, o.price) + if (points < o.price) tr("，还差 {0}。", o.price - points) else tr("。"),
                    fontSize = 13.sp, color = P.sub)
            }
        },
        confirmButton = { TextButton(onBuy, enabled = points >= o.price) { Text(tr("买下穿上")) } },
        dismissButton = { TextButton(onClose) { Text(tr("再看看")) } },
    )
}

private const val FEED_SHOWN = 9

/** 喂食：点一下就喂；带爱心的是这只宠物最爱的。先列最爱的和有库存的，超过三排左右就收起来，免得把下面的等级和衣柜推太远 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FoodPicker(p: Pet) {
    val ctx = LocalContext.current
    val toast = toaster()
    val cfg by Store.config.collectAsState()
    var drink by remember { mutableStateOf(false) }
    var group by remember(drink) { mutableStateOf(FOOD_ALL) }
    MCard {
        HRow {
            Pill(tr("食物"), !drink) { drink = false }
            Pill(tr("饮料"), drink) { drink = true }
            Spacer(Modifier.weight(1f))
            PointsIcon(18.dp)
            Text("${cfg.economy.points}", fontSize = 13.sp, color = P.ink)
        }
        Gap(8.dp)
        FoodGroupPills(drink, p.species, group) { group = it }
        Gap(10.dp)
        // 顺序在切换分组时定好，喂完一份不会忽然换位置
        val list = remember(drink, group, p.id) {
            com.mengding.app.pet.Foods.all(ctx).filter { it.drink == drink && it.inGroup(group, p.species) }
                .sortedBy { f -> if (p.species in f.favorite) 0 else if ((cfg.economy.pantry[f.key] ?: 0) > 0) 1 else 2 }
        }
        var open by remember(drink, group) { mutableStateOf(false) }
        // 一排放几样按屏幕宽度算，排满不留空；同一排一样高
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
          val cols = ((maxWidth + 8.dp) / 104.dp).toInt().coerceIn(2, 6)
          val shown = (FEED_SHOWN + cols - 1) / cols * cols   // 收起时也凑满整排
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            (if (open) list else list.take(shown)).chunked(cols).forEach { line -> Row(Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(8.dp)) { line.forEach { f ->
                val fav = p.species in f.favorite
                Column(
                    Modifier.weight(1f).fillMaxHeight().padding(end = 3.dp, bottom = 3.dp).mdTile(fav, P.pink, radius = 16.dp)
                        .clickable { toast(Actions.feedItem(ctx, p.id, f.key)) }.padding(6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box {
                        PixelIcon(f.key, 48.dp, food = true)
                        if (fav) Icon(Ic.Heart, tr("最爱"), Modifier.align(Alignment.TopEnd).size(14.dp), tint = P.pink)
                    }
                    Text(f.name, fontSize = 12.sp, color = P.ink, maxLines = 1)
                    Text(com.mengding.app.pet.Foods.effect(f, p.species).replace(" · ", "\n"), fontSize = 10.sp, color = P.sub, maxLines = 3,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    Spacer(Modifier.weight(1f))
                    val have = cfg.economy.pantry[f.key] ?: 0
                    Text(if (have > 0) tr("库存 {0}", have) else tr("{0} 萌点", com.mengding.app.pet.Foods.price(f)), fontSize = 11.sp, color = P.mintDeep)
                }
            }
            repeat(cols - line.size) { Spacer(Modifier.weight(1f)) } } }
            if (list.size > shown) GhostButton(if (open) tr("收起") else tr("展开全部 {0} 样", list.size), Modifier.fillMaxWidth()) { open = !open }
          }
        }
    }
}
