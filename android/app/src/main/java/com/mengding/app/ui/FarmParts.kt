package com.mengding.app.ui

import android.content.Context
import android.graphics.BitmapFactory
import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.sp
import com.mengding.app.data.ConfigState
import com.mengding.app.data.FarmState
import com.mengding.app.data.Store
import com.mengding.app.logic.Farm
import com.mengding.app.logic.FarmSpot
import com.mengding.app.logic.PetSim
import com.mengding.app.logic.ScenePack
import com.mengding.app.logic.Time
import com.mengding.app.logic.tr
import com.mengding.app.unity.UnityHost
import kotlinx.coroutines.delay

// 农场界面共用的几样：入口、图标、点按钮怎么算。规则全在 logic/Farm.kt，这里只调它

/** 首页场景和农场界面之间 */
object FarmUi {
    /** 场景上弹着哪一处的面板；null = 没弹 */
    var target by mutableStateOf<FarmSpot?>(null)
    /** 点中的地方在画面里多高（0 顶上～1 底下），场景没说是 null */
    var tapY by mutableStateOf<Float?>(null)
    /** 要带宠物去的地方；at = 点的时刻，paid = 路费付过了，sent = 已经叫场景换地方了 */
    internal data class Going(val spot: FarmSpot, val at: Long, val paid: Boolean = false, val sent: Boolean = false)
    internal var going by mutableStateOf<Going?>(null)

    /** 农场的入口出不出现 */
    fun shown(st: ConfigState): Boolean = st.settings.farmScene && UnityHost.supported && ScenePack.on(st)

    /** 场景里点了农场的一处（farm_tap）。商人和谷仓货架各有一页；格子、木牌、动物、食槽在场景上弹面板，没展开时不弹。宠物由场景自己带过去，这里不再发 farm_goto */
    fun tap(s: FarmSpot, y: Float?) {
        going = null
        when (s.kind) {
            "merchant" -> if (Farm.merchant(s.id)?.open != true) MdToasts.show(tr("他还没来")) else { UnityHost.collapse(); Nav.go("farm_shop:" + s.id) }
            "store" -> { UnityHost.collapse(); Nav.go("farm_barn") }
            else -> if (UnityHost.expanded && valid(s)) { tapY = y; target = s }
        }
    }

    /** 从总览点过来：回首页、展开场景；在别的场景里的，到了那里再走过去、弹面板（FarmScene） */
    fun go(s: FarmSpot) {
        Nav.stack.clear(); Nav.tab = "home"
        if (s.kind == "store") { Nav.go("farm_barn"); return }
        if (PetSim.outing(Store.cfg) == null) MdToasts.show(tr("现在没有宠物出门，去宠物部屋选一只带出门才能互动"))
        UnityHost.expand("farm")
        target = null; going = Going(s, SystemClock.uptimeMillis())
    }

    private fun valid(s: FarmSpot): Boolean = when (s.kind) {
        "cell" -> Farm.plot(s.id)?.let { it.open && s.index in 0 until it.size } == true
        "sign" -> Farm.plot(s.id)?.open == true
        "animal" -> Store.cfg.farm.animals.any { it.id == s.id }
        "trough" -> s.id == Farm.PEN || s.id == Farm.BARN
        else -> false
    }

    private var lastBuy = ""
    private var lastAt = 0L

    /** 做一件事，结果说一句。buy = 会花萌点的：同一个按钮连着点只算一次 */
    fun act(key: String, buy: Boolean = false, f: (ConfigState, Long) -> Farm.Out): Farm.Out? {
        if (buy) {
            val t = SystemClock.uptimeMillis()
            if (key == lastBuy && t - lastAt < 600) return null
            lastBuy = key; lastAt = t
        }
        var out: Farm.Out? = null
        Store.update { st -> f(st, Time.now()).also { out = it }.st }
        return out?.also { o -> if (o.ok) o.act?.let { UnityHost.farmAct(o.st.farm, it) }; MdToasts.show(o.msg) }
    }
}

/** 花 20 萌点以上的先问一句，少的直接买 */
class FarmDesk {
    internal class Ask(val key: String, val title: String, val note: String?, val f: (ConfigState, Long) -> Farm.Out)
    internal var ask by mutableStateOf<Ask?>(null)

    fun buy(key: String, cost: Int, title: String, note: String? = null, f: (ConfigState, Long) -> Farm.Out) {
        if (cost >= ASK_FROM) ask = Ask(key, title, note, f) else FarmUi.act(key, true, f)
    }
    /** 不花萌点但回不了头的，也先问 */
    fun confirm(key: String, title: String, note: String?, f: (ConfigState, Long) -> Farm.Out) { ask = Ask(key, title, note, f) }

    companion object { const val ASK_FROM = 20 }
}

@Composable
fun rememberFarmDesk(): FarmDesk {
    val d = remember { FarmDesk() }
    d.ask?.let { a ->
        MdConfirm(a.title, a.note, tr("确定"), onDismiss = { d.ask = null }) {
            if (d.ask === a) { d.ask = null; FarmUi.act(a.key, true, a.f) }
        }
    }
    return d
}

/** 算到现在的农场，每 20 秒往前走一点。只是看，不写存档；换了一天才存一次，把今天的订单定下来 */
@Composable
fun rememberFarm(): FarmState {
    val cfg by Store.config.collectAsState()
    var now by remember { mutableLongStateOf(Time.now()) }
    LaunchedEffect(Unit) { while (true) { delay(20_000); now = Time.now() } }
    val f = remember(cfg.farm, now) { Farm.refresh(cfg, now).farm }
    LaunchedEffect(f.trade.day) { if (Store.cfg.farm.trade.day != f.trade.day) Store.update { Farm.refresh(it, Time.now()) } }
    return f
}

// ---------------- 图标 ----------------

private object FarmArt {
    private val cache = HashMap<String, ImageBitmap?>()

    /** 农场自己的图在 assets/farm，其余用商店里的食物图；都没有返回 null，不报错 */
    @Synchronized
    fun img(ctx: Context, key: String): ImageBitmap? = cache.getOrPut(key) {
        listOf("farm/farm_${if (key == "can") "can2" else key}.png", "foods/${key}_icon.png").firstNotNullOfOrNull { path ->
            runCatching { ctx.assets.open(path).use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inScaled = false })?.asImageBitmap() } }.getOrNull()
        }
    }
}

/** 32×32 的像素图标，按整数倍放大、居中，不糊。缺图时写名字的第一个字 */
@Composable
fun FarmIcon(key: String, name: String, size: Dp) {
    val ctx = LocalContext.current
    val img = remember(key) { FarmArt.img(ctx, key) }
    if (img == null) {
        Box(Modifier.size(size).mdTag().clearAndSetSemantics {}, contentAlignment = Alignment.Center) {
            Text(name.take(1), fontSize = (size.value * .42f).sp, fontWeight = FontWeight.Bold, color = tagInk())
        }
        return
    }
    Canvas(Modifier.size(size)) {
        val box = this.size.minDimension.toInt()
        val side = if (box >= img.width) box / img.width * img.width else box
        drawImage(img, dstOffset = IntOffset((this.size.width.toInt() - side) / 2, (this.size.height.toInt() - side) / 2), dstSize = IntSize(side, side),
            filterQuality = FilterQuality.None)
    }
}
