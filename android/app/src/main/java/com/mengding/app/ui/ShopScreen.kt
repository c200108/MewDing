package com.mengding.app.ui

import com.mengding.app.logic.tr

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mengding.app.data.Store
import com.mengding.app.logic.Actions
import com.mengding.app.logic.Catalog
import com.mengding.app.logic.Festivals
import com.mengding.app.logic.PetSim
import com.mengding.app.pet.Foods

/**
 * 商店（底部标签）：食物 / 饮料 / 服装 / 游戏 / 风格，每类一个像素分类图标。
 * 食物和饮料买了放进"库存"，喂宠物时先用库存；服装买了放进衣柜。价格按实际价值：清水 1 萌点、蛋糕 12 萌点、小皇冠 300 萌点。
 */
@Composable
fun ShopScreen() {
    val cfg by Store.config.collectAsState()
    var cat by rememberSaveable { mutableStateOf(Nav.shopCategory) }
    // 从首页"食物 / 饮料 / 服装"按钮进来时切到对应分类
    val scroll = rememberScrollState()
    androidx.compose.runtime.LaunchedEffect(Nav.shopCategory) {
        // 换了分类，上次停的位置就不算数了
        if (cat != Nav.shopCategory) { cat = Nav.shopCategory; scroll.scrollTo(0) }
    }
    CoachFor("shop", listOf(Coach.Tip("shop_bulk", tr("一次买 5 个打八折，买了放进库存，喂宠物时先用库存"))))
    PageScaffold(tr("商店"), state = scroll) {
        HRow {
            Text(tr("我的萌点"), fontSize = 14.sp, color = P.sub)
            PointsIcon(20.dp)
            Text("${cfg.economy.points}", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = P.ink)
            Spacer(Modifier.weight(1f))
            Text(tr("签到、打卡、玩小游戏攒萌点"), fontSize = 11.sp, color = P.sub)
        }
        Gap(10.dp)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(Triple("food", tr("食物"), "cat_food"), Triple("drink", tr("饮料"), "cat_drink"), Triple("outfit", tr("服装"), "cat_outfit"),
                Triple("game", tr("游戏"), "cat_game"), Triple("style", tr("风格"), "cat_style"))
                .forEach { (k, label, icon) ->
                    val sel = cat == k
                    Column(
                        Modifier.weight(1f).padding(end = 3.dp, bottom = 3.dp).mdTile(sel, radius = 20.dp)
                            .clickable { cat = k; Nav.shopCategory = k }.padding(vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        ShopIcon(icon, 40.dp)
                        TabLabel(label, fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal,
                            color = if (sel) tagInk() else P.ink)
                    }
                }
        }
        Gap(12.dp)
        when (cat) {
            "outfit" -> OutfitShopContent()
            "game" -> GameItemShop()
            "style" -> StyleShelf()
            else -> FoodShop(drink = cat == "drink")
        }
    }
}

/** 五个分类挤一排：放不下（小屏、大字号、英文）就把字缩小，不换行也不截断 */
@Composable
private fun TabLabel(text: String, fontWeight: FontWeight, color: androidx.compose.ui.graphics.Color) {
    var size by androidx.compose.runtime.remember(text, androidx.compose.ui.platform.LocalDensity.current.fontScale) { mutableStateOf(14f) }
    Text(text, fontSize = size.sp, fontWeight = fontWeight, color = color, maxLines = 1, softWrap = false,
        onTextLayout = { if (it.didOverflowWidth && size > 7f) size -= 1f })
}

@Composable
private fun ShopIcon(name: String, size: androidx.compose.ui.unit.Dp) {
    val ctx = LocalContext.current
    val img = androidx.compose.runtime.remember(name) {
        ctx.assets.open("shop/$name.png").use { s ->
            android.graphics.BitmapFactory.decodeStream(s, null, android.graphics.BitmapFactory.Options().apply { inScaled = false })!!
        }.asImageBitmap()
    }
    Image(img, null, Modifier.size(size), filterQuality = FilterQuality.None)
}

internal val FOOD_ALL = tr("全部")
internal val FOOD_FAV = tr("最爱")

internal fun Foods.Item.inGroup(g: String, species: String?) =
    g == FOOD_ALL || (g == FOOD_FAV && species != null && species in favorite) || group == g

/** 食物、饮料上面的一排筛选：全部 / 它最爱的 / 各个分组。货架和部屋里的喂食卡片共用 */
@Composable
internal fun FoodGroupPills(drink: Boolean, species: String?, picked: String, onPick: (String) -> Unit) {
    val groups = Foods.groups(LocalContext.current, drink)
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        (listOf(FOOD_ALL) + (if (species != null) listOf(FOOD_FAV) else emptyList()) + groups).forEach { g -> Pill(g, picked == g) { onPick(g) } }
    }
}

/** 食物 / 饮料货架：分组筛选、像素图标、效果、谁最爱吃、价格、库存 */
@Composable
private fun FoodShop(drink: Boolean) {
    val ctx = LocalContext.current
    val toast = toaster()
    val cfg by Store.config.collectAsState()
    val pet = PetSim.outing(cfg)
    var group by rememberSaveable(drink) { mutableStateOf(FOOD_ALL) }
    Text((if (drink) tr("饮料补水分，有的还能补体力。") else tr("食物补饱食，甜点还能补体力。节日食物到了节日那几天半价。")) +
        tr("买了放进库存，在宠物部屋喂它时先用库存；一次买 5 个打八折。"), fontSize = 12.sp, color = P.sub)
    Gap(8.dp)
    FoodGroupPills(drink, pet?.species, group) { group = it }
    Gap(10.dp)
    val shelf = Foods.all(ctx).filter { it.drink == drink }.sortedBy { it.price }
    val shown = shelf.filter { it.inGroup(group, pet?.species) }
    val firstKey = shown.firstOrNull()?.key
    shown.chunked(2).forEach { pair ->
      Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max).padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        pair.forEach { f ->
            val have = cfg.economy.pantry[f.key] ?: 0
            val fav = pet != null && pet.species in f.favorite
            val price = Foods.price(f)
            val sale = Festivals.sale(f.key)?.let { tr(it) }
            Column(
                Modifier.weight(1f).fillMaxHeight().padding(end = 3.dp, bottom = 3.dp).mdTile(fav, P.pink, radius = 20.dp).padding(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(Modifier.size(72.dp), contentAlignment = Alignment.Center) {
                    PixelIcon(f.key, 64.dp, food = true)
                    if (have > 0) Text("×$have", Modifier.align(Alignment.BottomEnd).mdTag().padding(horizontal = 5.dp), fontSize = 11.sp, color = tagInk())
                    if (fav) Icon(Ic.Heart, tr("最爱"), Modifier.align(Alignment.TopEnd).size(16.dp), tint = P.pink)
                }
                Text(f.name, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = P.ink)
                Text(Foods.effect(f, pet?.species), fontSize = 11.sp, color = P.sub, textAlign = TextAlign.Center, maxLines = 2)
                if (f.favorite.isNotEmpty()) {
                    Text(f.favorite.joinToString(tr("、")) { Catalog.of(it).name } + tr("最爱"), fontSize = 10.sp, color = P.pink,
                        textAlign = TextAlign.Center, maxLines = 2)
                }
                if (sale != null) Text(tr("{0}半价，原价 {1}", sale, f.price), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = P.pink)
                Spacer(Modifier.weight(1f))   // 同一排两张卡片一样高，价格按钮对齐
                Gap(6.dp)
                PriceButton(price, Modifier.fillMaxWidth()) { toast(Actions.buyFood(ctx, f.key, 1)) }
                Gap(4.dp)
                PriceButton(com.mengding.app.logic.Economy.bulkPrice(price, 5),
                    Modifier.fillMaxWidth().then(if (f.key == firstKey) Modifier.coachTarget("shop_bulk") else Modifier),
                    label = tr("5个 八折"), primary = false) {
                    toast(Actions.buyFood(ctx, f.key, 5))
                }
            }
        }
        if (pair.size == 1) Spacer(Modifier.weight(1f))
      }
    }
}

/** 游戏道具货架（萌宠连连看用）：在这里买是原价，游戏里临时买要 1.2 倍 */
@Composable
private fun GameItemShop() {
    val toast = toaster()
    val cfg by Store.config.collectAsState()
    Text(tr("萌宠连连看的道具。在这里买是原价，一次买 5 个打八折；游戏里用完了临时买要贵两成。"), fontSize = 12.sp, color = P.sub)
    Gap(8.dp)
    com.mengding.app.logic.GameItems.all.chunked(2).forEach { pair ->
        Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            pair.forEach { it ->
                val have = cfg.economy.gameItems[it.key] ?: 0
                Column(
                    Modifier.weight(1f).padding(end = 3.dp, bottom = 3.dp).mdTile(radius = 20.dp).padding(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(Modifier.size(64.dp), contentAlignment = Alignment.Center) {
                        PixelImg(it.icon, 56.dp)
                        if (have > 0) Text("×$have", Modifier.align(Alignment.BottomEnd).mdTag().padding(horizontal = 5.dp), fontSize = 11.sp, color = tagInk())
                    }
                    Text(it.name, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = P.ink)
                    Text(it.desc, fontSize = 11.sp, color = P.sub, textAlign = TextAlign.Center, maxLines = 2)
                    Text(tr("游戏里临时买 {0} 萌点", com.mengding.app.logic.GameItems.tempPrice(it)), fontSize = 10.sp, color = P.pink)
                    Gap(6.dp)
                    PriceButton(it.price, Modifier.fillMaxWidth()) {
                        val m = com.mengding.app.logic.GameItems.buy(it, 1); toast(m)
                        if (m.startsWith(tr("买了"))) GameAudio.play("buy")
                    }
                    Gap(4.dp)
                    PriceButton(com.mengding.app.logic.Economy.bulkPrice(it.price, 5), Modifier.fillMaxWidth(), label = tr("5个 八折"), primary = false) {
                        val m = com.mengding.app.logic.GameItems.buy(it, 5); toast(m)
                        if (m.startsWith(tr("买了"))) GameAudio.play("buy")
                    }
                }
            }
            if (pair.size == 1) Spacer(Modifier.weight(1f))
        }
    }
}
