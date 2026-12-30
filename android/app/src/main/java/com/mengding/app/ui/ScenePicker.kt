package com.mengding.app.ui

import android.graphics.BitmapFactory
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mengding.app.data.Store
import com.mengding.app.logic.ScenePack
import com.mengding.app.logic.Time
import com.mengding.app.logic.tr
import com.mengding.app.unity.UnityHost
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** 折起来的一张：名字、什么时候出现、折窄时露出图里横向哪个位置（0..1） */
internal class SceneCard(val key: String, private val zh: String, private val whenZh: String, val focus: Float) {
    val name: String get() = tr(zh)
    val time: String get() = tr(whenZh)
}

internal object SceneFold {
    // 和 Scenes.auto 的钟点一致，改了要一起改（SceneFoldTest 会查）
    val cards = listOf(
        SceneCard("dawn_cottage", "春日小屋", "清晨 5 点到 8 点", .55f), SceneCard("river_spring", "樱花天鹅游船", "上午 8 点到 12 点", .4f),
        SceneCard("village", "雨天小街", "中午 12 点到 16 点", .2f), SceneCard("autumn", "红枫大道", "傍晚 16 点到 19 点", .3f),
        SceneCard("night_bridge", "霓虹跨海大桥", "19 点到 20 点半", .5f), SceneCard("night_river", "铁塔摩天轮", "20 点半到 22 点", .4f),
        SceneCard("moon_swing", "花拱秋千", "22 点到零点", .5f), SceneCard("bedroom", "千禧少女房间", "零点到 5 点", .6f),
        SceneCard("christmas", "圣诞客厅", "12 月的晚上", .62f), SceneCard("snow_park", "雪夜公园", "下雪的时候", .5f),
    )

    /** 展开的那张占总宽几成 */
    const val OPEN = .414f

    /** 各张的左边和宽度。open[i]：第 i 张展开了几成，加起来是 1；side：展开的那张两边再多空多少，外框不压到旁边 */
    fun layout(width: Float, gap: Float, side: Float, open: List<Float>): List<Pair<Float, Float>> {
        val room = width - gap * (open.size - 1) - side * 2
        val wide = width * OPEN; val thin = (room - wide) / (open.size - 1)
        val sum = open.sum().coerceAtLeast(.001f)
        var x = 0f
        return open.map { o -> val f = o / sum; val w = thin + (wide - thin) * f; ((x + side * f) to w).also { x += w + side * 2 * f + gap } }
    }

    /** 手指在 x 处滑动时该展开哪张：把整排平均分，展开的那张总在手指下面，不会来回跳 */
    fun under(x: Float, width: Float, n: Int = cards.size): Int = (x / width * n).toInt().coerceIn(0, n - 1)
}

/** 我的 → 界面风格 → 首页动态场景：三选一，下面十张折成一排，手指划到哪张展开哪张 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ScenePicker() {
    val cfg by Store.config.collectAsState()
    val pack by ScenePack.state.collectAsState()
    val can3d = UnityHost.supported
    val on3d = can3d && cfg.settings.home3d && pack == ScenePack.State.Ready
    val fixed = cfg.settings.homeScene.takeIf { k -> SceneFold.cards.any { it.key == k } }
    val mode = if (on3d) "3d" else if (fixed == null) "auto" else "one"
    fun auto() = Scenes.auto(Time.dateTimeOf(Time.now()), Weather.snowy(Weather.code))
    fun index(k: String) = SceneFold.cards.indexOfFirst { it.key == k }.coerceAtLeast(0)
    var cur by rememberSaveable { mutableStateOf(index(fixed ?: auto())) }
    val card = SceneFold.cards[cur]
    fun set(scene: String) = Store.update { it.copy(settings = it.settings.copy(homeScene = scene, home3d = false)) }
    MCard {
        SceneSeg(listOfNotNull("auto" to tr("跟着时间换"), "one" to tr("固定一张"), if (can3d) "3d" to tr("立体场景") else null), mode) {
            when (it) {
                "auto" -> { set("auto"); cur = index(auto()) }
                "one" -> set(card.key)
                else -> if (pack == ScenePack.State.Ready) Store.update { c -> c.copy(settings = c.settings.copy(home3d = true)) } else ScenePackPanel.open = true
            }
        }
        Gap(12.dp)
        FoldRow(cur) { cur = it }
        Gap(12.dp)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            FlowRow(Modifier.weight(1f).padding(end = 8.dp)) {
                Text(card.name, Modifier.padding(end = 8.dp), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = P.ink)
                Text(card.time, Modifier.align(Alignment.CenterVertically), fontSize = 12.sp, color = P.sub)
            }
            val used = mode == "one" && fixed == card.key
            MdButton({ set(card.key) }, Modifier.height(36.dp), enabled = !used, role = MdRole.SOLID,
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp, vertical = 2.dp)) { Text(if (used) tr("已固定") else tr("固定"), fontSize = 14.sp) }
        }
    }
}

/** 十张折成一排。读屏时每张都是一个单选项，双击就展开 */
@Composable
private fun FoldRow(cur: Int, onPick: (Int) -> Unit) {
    val pick by rememberUpdatedState(onPick)
    val now by rememberUpdatedState(cur)
    val haptic = LocalHapticFeedback.current
    val open = SceneFold.cards.mapIndexed { i, _ -> animateFloatAsState(if (i == cur) 1f else 0f, tween(240, easing = FastOutSlowInEasing), label = "fold") }
    val gap = 3.5.dp
    Layout({ SceneFold.cards.forEachIndexed { i, c -> FoldCard(c, i == cur, pick = { onPick(i) }) } },
        Modifier.fillMaxWidth().height(157.dp).pointerInput(Unit) {
            fun go(x: Float) { val i = SceneFold.under(x, size.width.toFloat()); if (i != now) { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); pick(i) } }
            // 横着划才接手，竖着划还是滚页面
            detectHorizontalDragGestures(onDragStart = { go(it.x) }) { e, _ -> e.consume(); go(e.position.x) }
        }) { list, c ->
        val spots = SceneFold.layout(c.maxWidth.toFloat(), gap.toPx(), 4.dp.toPx(), open.map { it.value })
        val put = list.mapIndexed { i, m ->
            val x = spots[i].first.roundToInt(); val end = (spots[i].first + spots[i].second).roundToInt()
            x to m.measure(Constraints.fixed((end - x).coerceAtLeast(1), c.maxHeight))
        }
        layout(c.maxWidth, c.maxHeight) { put.forEachIndexed { i, (x, p) -> p.place(x, 0, zIndex = open[i].value) } }
    }
}

@Composable
private fun FoldCard(c: SceneCard, sel: Boolean, pick: () -> Unit) {
    val ctx = LocalContext.current.applicationContext
    val pic by produceState<ImageBitmap?>(null, c.key) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                ctx.assets.open("scenes/${c.key}/base.png").use {
                    BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inScaled = false; inPreferredConfig = android.graphics.Bitmap.Config.RGB_565 })?.asImageBitmap()
                }
            }.getOrNull()
        }
    }
    val k = Md.kind
    val r = when (k) { MdKind.CREAM -> 9.dp; MdKind.LINE -> 5.5.dp; MdKind.COMIC -> 5.dp; MdKind.PIXEL -> 0.dp }
    val ink = when (k) { MdKind.LINE -> penInk(); MdKind.PIXEL -> MdWoodDark; else -> mdOutline() }
    val paper = mdSurface()
    val main = P.mint
    val gold = Color(0xFFF2C14E)
    Box(
        Modifier
            .drawBehind {
                // 外圈：选中的更粗，都画在图外面，图的大小不变
                fun ring(by: Dp, color: Color, dx: Dp = 0.dp, dy: Dp = 0.dp) {
                    val b = by.toPx(); val rr = if (r == 0.dp) 0f else minOf(r.toPx(), size.width / 2) + b
                    drawRoundRect(color, Offset(dx.toPx() - b, dy.toPx() - b), Size(size.width + 2 * b, size.height + 2 * b), CornerRadius(rr))
                }
                when (k) {
                    MdKind.CREAM -> if (sel) { ring(4.dp, main); ring(2.3.dp, paper) }
                    MdKind.LINE -> if (sel) { ring(2.6.dp, ink); ring(1.3.dp, paper) } else ring(.8.dp, ink)
                    MdKind.COMIC -> if (sel) { ring(2.dp, ink, 2.3.dp, 3.dp); ring(2.3.dp, ink) } else ring(1.3.dp, ink)
                    MdKind.PIXEL -> if (sel) { ring(4.3.dp, gold); ring(1.7.dp, ink) } else ring(1.3.dp, ink)
                }
            }
            .clip(RoundedCornerShape(r)).background(P.line)
            .drawBehind { pic?.let { drawFold(it, c.focus) } }
            .selectable(sel, role = Role.RadioButton, onClick = pick)
            .semantics { contentDescription = c.name + "，" + c.time },
    )
}

/** 图按高度的 1.18 倍铺，横向露出 focus 那一处；像素图不做平滑 */
private fun DrawScope.drawFold(b: ImageBitmap, focus: Float) {
    val h = maxOf(size.height * 1.18f, size.width * b.height / b.width); val w = h * b.width / b.height
    drawImage(b, dstOffset = IntOffset(((size.width - w) * focus).roundToInt(), ((size.height - h) * .6f).roundToInt()),
        dstSize = IntSize(w.roundToInt(), h.roundToInt()), filterQuality = FilterQuality.None)
}

/** 几选一的长条：奶油凹槽里的白胶囊、线条细框、漫画粗框黄块、像素木槽 */
@Composable
private fun SceneSeg(options: List<Pair<String, String>>, selected: String, onSelect: (String) -> Unit) {
    val k = Md.kind; val dark = isSystemInDarkTheme(); val p = P
    fun radius(cream: Dp, line: Dp, comic: Dp) = when (k) { MdKind.CREAM -> RoundedCornerShape(cream); MdKind.LINE -> RoundedCornerShape(line); MdKind.COMIC -> RoundedCornerShape(comic); MdKind.PIXEL -> CutCornerShape(0.dp) }
    val outer = radius(20.dp, 9.dp, 8.dp); val inner = radius(17.dp, 6.5.dp, 5.dp)
    val ink = when (k) { MdKind.LINE -> penInk(); MdKind.PIXEL -> MdWoodDark; else -> mdOutline() }
    val soft = LocalPalette.current.mintSoft
    Row(Modifier.fillMaxWidth().clip(outer)
        .background(when (k) { MdKind.CREAM -> if (dark) p.line else Color(0xFFF5EAD8); MdKind.PIXEL -> if (dark) Color(0xFF3B3327) else Color(0xFFE3CDA0); else -> if (dark) p.card else Color.White })
        .then(when (k) { MdKind.CREAM -> Modifier; MdKind.LINE -> Modifier.border(1.dp, ink.copy(alpha = .5f), outer); MdKind.COMIC -> Modifier.border(2.dp, ink, outer); MdKind.PIXEL -> Modifier.border(1.3.dp, Color(0xFF8A5732), outer) })
        .padding(3.dp), verticalAlignment = Alignment.CenterVertically) {
        options.forEach { (key, name) ->
            val on = key == selected
            Box(Modifier.weight(1f).heightIn(min = 36.dp).clip(inner)
                .then(if (!on) Modifier else when (k) {
                    MdKind.CREAM -> Modifier.background(if (dark) p.card else Color.White)
                    MdKind.LINE -> Modifier.background(soft).border(1.dp, ink, inner)
                    MdKind.COMIC -> Modifier.background(MdYellow)
                    MdKind.PIXEL -> Modifier.background(soft).border(1.3.dp, ink, inner)
                })
                .selectable(on, role = Role.RadioButton) { onSelect(key) }.padding(horizontal = 4.dp, vertical = 5.dp), contentAlignment = Alignment.Center) {
                Text(name, fontSize = 13.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center, lineHeight = 16.sp,
                    color = if (on && k == MdKind.COMIC) MdInk else if (on) p.ink else p.sub)
            }
        }
    }
}
