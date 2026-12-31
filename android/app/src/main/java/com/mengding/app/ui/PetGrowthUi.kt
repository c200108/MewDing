package com.mengding.app.ui

import com.mengding.app.logic.tr

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mengding.app.data.ConfigState
import com.mengding.app.data.Pet
import com.mengding.app.data.PetMemory
import com.mengding.app.data.Store
import com.mengding.app.logic.AlbumPhotos
import com.mengding.app.logic.CareActions
import com.mengding.app.logic.Feeding
import com.mengding.app.logic.PetGrowth
import com.mengding.app.logic.Time
import com.mengding.app.pet.PetFx
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 宠物详情里的「你们俩」：在一起多少天、亲密度、相册入口 */
@Composable
fun GrowthCard(p: Pet) {
    val today = Time.today()
    val bond = PetGrowth.bond(p, today)
    val k = PetGrowth.stage(bond)
    val now = PetGrowth.stages[k]
    val next = PetGrowth.stages.getOrNull(k + 1)
    MCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(now.name, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = P.pink)
            Spacer(Modifier.weight(1f))
            Text(tr("在一起第 {0} 天", PetGrowth.daysTogether(p, today)), fontSize = 13.sp, color = P.sub)
        }
        PetGrowth.anniversary(p, today)?.let { Text(tr("今天是你们在一起 {0} 的日子！", it), Modifier.padding(top = 4.dp), fontSize = 13.sp, color = P.ink) }
        Gap(8.dp)
        StatBar(tr("亲密度"), if (next == null) 100f else (bond - now.need) * 100f / (next.need - now.need), P.pink)
        Gap(8.dp)
        Text(next?.let { tr("再攒 {0} 点就是「{1}」。", it.need - bond, it.name) + if (k + 1 == PetGrowth.COMBO_STAGE) tr("到时候桌面长按菜单里会多一个「连招」。") else "" }
            ?: tr("你们已经是最好的朋友啦。"), fontSize = 12.sp, color = P.sub)
        Text(tr("每天在一起、摸摸它、喂它、带它出门都会变亲密。你自己有没有打卡不影响它。"), Modifier.padding(top = 2.dp), fontSize = 12.sp, color = P.sub)
        Gap(4.dp)
        NavRow(Ic.Image, tr("回忆相册"), tr("领养、升级、纪念日和拍的照片都在这里")) { Nav.go("album:${p.id}") }
    }
}

/** 回忆相册。arg = 宠物 id，或 all。文字回忆和场景照片按时间排在一起，照片点开看大图 */
@Composable
fun AlbumPage(arg: String) {
    val cfg by Store.config.collectAsState()
    val pet = cfg.pets.firstOrNull { it.id == arg }
    val list = remember(cfg.album, arg) { PetGrowth.shown(cfg, pet?.id) }
    var open by remember { mutableStateOf<PetMemory?>(null) }
    Box(Modifier.fillMaxSize()) {
        PageScaffold(pet?.let { tr("{0}的相册", it.name) } ?: tr("回忆相册"), scroll = false) {
            LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (list.isEmpty()) item { MCard { Text(tr("相册还是空的，回首页待一会儿就会有第一张。"), fontSize = 14.sp, color = P.sub) } }
                val photos = AlbumPhotos.count(cfg)
                if (photos > 0) item(key = "count") {
                    Text(tr("所有宠物一共 {0} 张照片，最多放 {1} 张", photos, AlbumPhotos.MAX), Modifier.padding(start = 4.dp), fontSize = 12.sp, color = P.sub)
                }
                items(list, key = { it.key }) { m ->
                    MCard(if (m.photo.isEmpty()) Modifier else Modifier.clickable { open = m }, padding = 12.dp) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (m.photo.isEmpty()) PetSprite(m.species, "energetic", 80.dp, outfits = m.worn) else PhotoThumb(m)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(m.title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = P.ink)
                                Text(memoryLine(m), Modifier.padding(top = 4.dp), fontSize = 12.sp, color = P.sub)
                            }
                        }
                    }
                }
                item { Gap(16.dp) }
            }
        }
        open?.let { m -> PhotoViewer(m) { open = null } }
    }
}

private fun memoryLine(m: PetMemory): String {
    val d = Time.dateOf(m.t)
    return if (m.name.isEmpty()) tr("{0}年{1}月{2}日", d.year, d.monthValue, d.dayOfMonth)
        else tr("{0} · {1}年{2}月{3}日", m.name, d.year, d.monthValue, d.dayOfMonth)
}

/** 来回滑时不重复读文件；只留最近几十张小图 */
private val thumbs = android.util.LruCache<String, ImageBitmap>(40)

@Composable
private fun PhotoThumb(m: PetMemory) {
    val ctx = LocalContext.current
    val edge = with(LocalDensity.current) { 80.dp.roundToPx() }
    val img by produceState<ImageBitmap?>(thumbs.get(m.photo), m.photo) {
        if (value == null) value = withContext(Dispatchers.IO) { AlbumPhotos.load(ctx, m.photo, edge)?.asImageBitmap() }?.also { thumbs.put(m.photo, it) }
    }
    Box(Modifier.size(80.dp).clip(RoundedCornerShape(10.dp)).background(P.line)) {
        img?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
    }
}

/** 看大图：盖住整页，点空白处或返回键收起 */
@Composable
private fun PhotoViewer(m: PetMemory, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var ask by remember { mutableStateOf(false) }
    var missing by remember(m) { mutableStateOf(false) }
    val img by produceState<ImageBitmap?>(null, m) {
        value = withContext(Dispatchers.IO) { AlbumPhotos.load(ctx, m.photo, AlbumPhotos.EDGE)?.asImageBitmap() }
        missing = value == null
    }
    BackHandler(onBack = onClose)
    Column(Modifier.fillMaxSize().background(Color(0xF5141218))
        .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onClose).systemBarsPadding().padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            img?.let { Image(it, m.title, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
            if (missing) Text(tr("这张照片的文件找不到了"), fontSize = 14.sp, color = Color.White)
        }
        Gap(8.dp)
        Text(m.title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
        Text(memoryLine(m), Modifier.padding(top = 2.dp), fontSize = 12.sp, color = Color(0xCCFFFFFF))
        Row {
            TextButton({ ask = true }) { Text(tr("删除"), color = Color(0xFFFF9C9C)) }
            Spacer(Modifier.width(24.dp))
            TextButton(onClose) { Text(tr("关闭"), color = Color.White) }
        }
    }
    if (ask) MdConfirm(tr("删除这张照片？"), tr("只删萌叮里的这一份，删了找不回来。系统相册里的那张不受影响。"), tr("删除"), danger = true, onDismiss = { ask = false }) {
        ask = false
        scope.launch { withContext(Dispatchers.IO + NonCancellable) { AlbumPhotos.delete(ctx, m) }; onClose() }
    }
}

/** 部屋顶图里的宠物：全都在，站不下就左右滑 */
@Composable
fun RoomPets(cfg: ConfigState, modifier: Modifier = Modifier) {
    val pets = cfg.pets.filter { it.id != cfg.outingId }
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val w = maxWidth
        Row(Modifier.horizontalScroll(rememberScrollState())) {
            Row(Modifier.widthIn(min = w).padding(horizontal = 10.dp), horizontalArrangement = Arrangement.spacedBy((-14).dp, Alignment.CenterHorizontally)) {
                pets.forEach { p ->
                    Box(Modifier.clickable { Nav.go("pet:${p.id}") }) {
                        PetSprite(p.species, PetFx.actionFor(p, cfg, isOuting = false), 80.dp, outfits = p.worn)
                    }
                }
            }
        }
    }
}

/** 部屋里的「一键喂食」和「自动食盆」 */
@Composable
fun FeedAllCard() {
    val ctx = LocalContext.current
    val toast = toaster()
    val cfg by Store.config.collectAsState()
    var plan by remember { mutableStateOf<Feeding.Plan?>(null) }
    val hungry = cfg.pets.count { Feeding.needs(it) }
    MCard(padding = 12.dp) {
        HRow {
            Column(Modifier.weight(1f)) {
                Text(tr("一键喂食"), fontSize = 15.sp, color = P.ink)
                Text(if (hungry > 0) tr("有 {0} 只饿了或渴了，先用库存，不够再花萌点", hungry) else tr("大家都吃饱喝足啦"), fontSize = 12.sp, color = P.sub)
            }
            PrimaryButton(tr("喂大家"), enabled = hungry > 0) {
                val p = CareActions.feedPlan(ctx)
                if (p.serves.isEmpty()) toast(tr("库存空了，萌点也不够，去签个到吧")) else plan = p
            }
        }
        Divider()
        ToggleRow(tr("自动食盆"), tr("部屋里的宠物饿了自己吃库存；只用你买好的，不花萌点，也不长经验"), cfg.settings.autoBowl) { v ->
            Store.update { it.copy(settings = it.settings.copy(autoBowl = v)) }
            if (v && cfg.economy.pantry.values.none { it > 0 }) toast(tr("食盆开好了，不过库存是空的，去商店买一点吧"))
        }
    }
    plan?.let { p ->
        AlertDialog(
            onDismissRequest = { plan = null },
            title = { Text(tr("喂 {0} 只宠物", p.serves.map { it.petId }.distinct().size)) },
            text = {
                Column {
                    if (p.stock > 0) Text(tr("用掉库存 {0} 份", p.stock), fontSize = 14.sp)
                    if (p.bought > 0) Text(tr("现买 {0} 份，花 {1} 萌点（你有 {2}）", p.bought, p.cost, cfg.economy.points), fontSize = 14.sp)
                    p.serves.groupBy { it.food.name }.entries.joinToString(tr("、")) { "${it.key} ×${it.value.size}" }
                        .let { Text(it, Modifier.padding(top = 6.dp), fontSize = 13.sp, color = P.sub) }
                    if (p.stillHungry > 0) Text(tr("萌点不够，还有 {0} 只喂不饱", p.stillHungry), Modifier.padding(top = 6.dp), fontSize = 13.sp, color = P.danger)
                }
            },
            confirmButton = { TextButton({ toast(CareActions.feedAll(ctx, p)); plan = null }) { Text(if (p.cost > 0) tr("花 {0} 萌点喂", p.cost) else tr("喂")) } },
            dismissButton = { TextButton({ plan = null }) { Text(tr("取消")) } },
        )
    }
}
