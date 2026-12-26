package com.mengding.app.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mengding.app.data.Store
import com.mengding.app.logic.Dex
import com.mengding.app.logic.Places
import com.mengding.app.logic.Time
import com.mengding.app.logic.tr
import com.mengding.app.unity.UnityHost

/** 首页「陪伴」→ 图鉴 */
@Composable
fun DexPage() {
    val cfg by Store.config.collectAsState()
    var scene by rememberSaveable { mutableStateOf(UnityHost.scene.takeIf { it in Dex.scenes } ?: Dex.scenes.first()) }
    PageScaffold(tr("图鉴")) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Dex.scenes.forEach { s -> Pill(Places.title(s), scene == s) { scene = s } } }
        Gap()
        MCard {
            val items = Dex.all.filter { it.scene == scene }
            Text(tr("找到 {0} / {1} 种，今天还有 {2} 处没捡", items.count { it.key in cfg.dex.found }, items.size, Dex.left(cfg, scene, Time.today()).size),
                fontSize = 14.sp, color = P.ink)
            Text(when (scene) {
                "coralharbor" -> tr("带宠物去珊瑚港，走到发光的地方就能捡到。")
                "pineforest" -> tr("带宠物去松果林地，走到发光的地方就能采到。")
                else -> tr("带宠物去小镇水边发光的地方钓鱼。")
            }, fontSize = 12.sp, color = P.sub)
            Gap()
            items.chunked(4).forEach { row ->
                Row(Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
                    row.forEach { i ->
                        val n = cfg.dex.found[i.key] ?: 0
                        val say = if (n > 0) tr("{0}，{1} 个", i.name, n) else tr("还没找到")
                        Column(Modifier.weight(1f).clearAndSetSemantics { contentDescription = say }, horizontalAlignment = Alignment.CenterHorizontally) {
                            DexIcon(i.key, 48.dp, known = n > 0)
                            Text(if (n > 0) i.name else "？", fontSize = 12.sp, color = if (n > 0) P.ink else P.sub, maxLines = 2, textAlign = TextAlign.Center)
                            if (n > 1) Text("×$n", fontSize = 11.sp, color = P.sub)
                        }
                    }
                }
            }
        }
        Gap()
        Text(tr("第一次找到得 {0} 萌点，再捡到得 {1} 萌点，每天最多 {2}。每天零点换新的。", Dex.NEW, Dex.AGAIN, Dex.DAILY_POINTS), fontSize = 12.sp, color = P.sub)
    }
}

/** 没找到的只给一个影子 */
@Composable
fun DexIcon(key: String, size: Dp, known: Boolean = true) {
    val ctx = LocalContext.current
    val img = remember(key) { ctx.assets.open("dex/$key.png").use { android.graphics.BitmapFactory.decodeStream(it) }.asImageBitmap() }
    Image(img, null, Modifier.size(size), filterQuality = FilterQuality.None, colorFilter = if (known) null else ColorFilter.tint(P.sub.copy(alpha = .38f), BlendMode.SrcIn))
}

/** 首页：把今天还没捡的几处告诉场景；宠物走到了就弹出捡到什么。小镇是钓鱼，先等鱼咬钩 */
@Composable
fun DexFinds(day: java.time.LocalDate) {
    val cfg by Store.config.collectAsState()
    val scene = UnityHost.scene
    val left = Dex.left(cfg, scene, day)
    LaunchedEffect(scene, left, day, UnityHost.ready) { UnityHost.finds(scene, Dex.seed(scene, day), left, water = scene == "RikaTown") }
    var spot by remember { mutableStateOf<Pair<String, Int>?>(null) }
    var got by remember { mutableStateOf<Dex.Got?>(null) }
    fun take(s: String, i: Int) {
        Store.update { st -> Dex.take(st, s, i, Time.today())?.let { (next, g) -> got = g; next } ?: st }
    }
    LaunchedEffect(Unit) {
        UnityHost.events.collect { e ->
            if (e.optString("evt") != "found" || spot != null || got != null) return@collect
            val s = e.optString("prop"); val i = e.optString("text").toIntOrNull() ?: return@collect
            if (i !in Dex.left(Store.cfg, s, Time.today())) return@collect
            if (s == "RikaTown") spot = s to i else take(s, i)
        }
    }
    spot?.let { (s, i) -> FishingDialog(onClose = { spot = null; UnityHost.finds(s, Dex.seed(s, day), Dex.left(Store.cfg, s, Time.today()), water = true) }) { spot = null; take(s, i) } }
    got?.let { g ->
        MdDialog(
            onDismissRequest = { got = null },
            title = { Text(if (g.fresh) tr("新发现！") else tr("又找到一个")) },
            text = {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    DexIcon(g.item.key, 96.dp)
                    Text(g.item.name, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = P.ink)
                    if (g.points > 0) Text(tr("萌点 +{0}", g.points), fontSize = 13.sp, color = P.sub)
                }
            },
            confirmButton = { TextButton({ got = null }) { Text(tr("收好")) } },
            dismissButton = { TextButton({ got = null; Nav.go("dex") }) { Text(tr("看图鉴")) } },
        )
    }
}

private enum class Bite { WAIT, NOW, MISS }

/** 钓鱼：等几秒，看到「咬钩了」再收杆；早了晚了都能重来，不扣东西 */
@Composable
private fun FishingDialog(onClose: () -> Unit, onCaught: () -> Unit) {
    var round by remember { mutableIntStateOf(0) }
    var st by remember { mutableStateOf(Bite.WAIT) }
    LaunchedEffect(round) {
        st = Bite.WAIT
        kotlinx.coroutines.delay(kotlin.random.Random.nextLong(1800, 4500))
        if (st != Bite.WAIT) return@LaunchedEffect
        st = Bite.NOW
        // 给足反应时间，用读屏的人也来得及
        kotlinx.coroutines.delay(2500)
        if (st == Bite.NOW) st = Bite.MISS
    }
    MdDialog(
        onDismissRequest = onClose,
        dismissOnOutside = false,
        title = { Text(tr("钓鱼")) },
        text = {
            Box(Modifier.fillMaxWidth().padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                Text(when (st) { Bite.WAIT -> tr("鱼线放下去了，等一等……"); Bite.NOW -> tr("咬钩了！快收杆！"); Bite.MISS -> tr("让它溜走了，再来一次吧") },
                    Modifier.liveRegionPolite(), fontSize = if (st == Bite.NOW) 20.sp else 16.sp, fontWeight = if (st == Bite.NOW) FontWeight.Bold else FontWeight.Normal,
                    color = if (st == Bite.NOW) P.mintDeep else P.ink, textAlign = TextAlign.Center)
            }
        },
        confirmButton = {
            TextButton({ when (st) { Bite.NOW -> onCaught(); Bite.WAIT -> st = Bite.MISS; Bite.MISS -> round++ } }) { Text(if (st == Bite.MISS) tr("再来一次") else tr("收杆")) }
        },
        dismissButton = { TextButton(onClose) { Text(tr("先不钓了")) } },
    )
}

private fun Modifier.liveRegionPolite() = semantics { liveRegion = LiveRegionMode.Polite }
