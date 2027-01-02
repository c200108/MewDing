package com.mengding.app.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mengding.app.data.Store
import com.mengding.app.logic.Dex
import com.mengding.app.logic.Fishing
import com.mengding.app.logic.Places
import com.mengding.app.logic.Time
import com.mengding.app.logic.tr
import com.mengding.app.unity.UnityHost

/** 下次打开图鉴先看哪一栏，用一次就清掉 */
private var dexOpen: String? = null

/** 首页「陪伴」→ 图鉴 */
@Composable
fun DexPage() {
    val cfg by Store.config.collectAsState()
    var scene by rememberSaveable { mutableStateOf(dexOpen ?: UnityHost.scene.takeIf { it in Dex.scenes } ?: Dex.scenes.first()) }
    LaunchedEffect(Unit) { dexOpen = null }
    PageScaffold(tr("图鉴")) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Dex.scenes.forEach { s -> Pill(Places.title(s), scene == s) { scene = s } } }
        Gap()
        MCard {
            val items = Dex.all.filter { it.scene == scene }
            val n = items.count { it.key in cfg.dex.found }; val left = Dex.left(cfg, scene, Time.today()).size
            Text(if (scene == Fishing.DEX) tr("找到 {0} / {1} 种，今天鱼篓还能放 {2} 条", n, items.size, left) else tr("找到 {0} / {1} 种，今天还有 {2} 处没捡", n, items.size, left),
                fontSize = 14.sp, color = P.ink)
            Text(when (scene) {
                "coralharbor" -> tr("带宠物去珊瑚港，走到发光的地方就能捡到。")
                "pineforest" -> tr("带宠物去松果林地，走到发光的地方就能采到。")
                else -> tr("给宠物拿上鱼竿，展开场景点水面就能钓鱼。室外有水的地方都能钓。")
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

/** 首页：把今天还没捡的几处告诉场景；宠物走到了就弹出捡到什么。鱼要拿着鱼竿钓（FishingHost），小镇没有小光点 */
@Composable
fun DexFinds(day: java.time.LocalDate) {
    val cfg by Store.config.collectAsState()
    val scene = UnityHost.scene
    val left = if (scene == Fishing.DEX) emptyList() else Dex.left(cfg, scene, day)
    LaunchedEffect(scene, left, day, UnityHost.ready) { UnityHost.finds(scene, Dex.seed(scene, day), left) }
    var got by remember { mutableStateOf<Dex.Got?>(null) }
    fun take(s: String, i: Int) {
        Store.update { st -> Dex.take(st, s, i, Time.today())?.let { (next, g) -> got = g; next } ?: st }
    }
    LaunchedEffect(Unit) {
        UnityHost.events.collect { e ->
            if (e.optString("evt") != "found" || got != null) return@collect
            val s = e.optString("prop"); val i = e.optString("text").toIntOrNull() ?: return@collect
            if (s == Fishing.DEX || i !in Dex.left(Store.cfg, s, Time.today())) return@collect
            take(s, i)
        }
    }
    got?.let { g -> DexGotDialog(g, if (g.fresh) tr("新发现！") else tr("又找到一个"), g.item.scene) { got = null } }
}

/** 捡到、钓到以后弹的小卡片。page = 点「看图鉴」先看哪一栏 */
@Composable
internal fun DexGotDialog(g: Dex.Got, title: String, page: String, onClose: () -> Unit) {
    MdDialog(
        onDismissRequest = onClose,
        title = { Text(title) },
        text = {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                DexIcon(g.item.key, 96.dp)
                Text(g.item.name, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = P.ink)
                if (g.points > 0) Text(tr("萌点 +{0}", g.points), fontSize = 13.sp, color = P.sub)
            }
        },
        confirmButton = { TextButton(onClose) { Text(tr("收好")) } },
        dismissButton = { TextButton({ onClose(); dexOpen = page; Nav.go("dex") }) { Text(tr("看图鉴")) } },
    )
}
