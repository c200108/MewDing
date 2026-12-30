package com.mengding.app.ui

import com.mengding.app.logic.tr

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.toSize
import com.mengding.app.data.Store
import com.mengding.app.logic.PetSim
import kotlin.math.roundToInt

/**
 * 新手轻提示（需求 F）：第一次进某个页面时，宠物带着小气泡站到目标旁边，发光圈依次指 1–4 处，点任意处下一条，
 * 右上「跳过全部」。每个页面只出一次（记在 settings.tipsSeen）；「我的 → 重新显示新手提示」清空后再出。
 * 只盖一层在最上面，不改页面本身的功能。
 */
object Coach {
    /** 一条提示：target 是 [coachTarget] 登记的位置，null = 不指具体地方（气泡放中间） */
    data class Tip(val target: String?, val text: String)

    /** 页面上被指的东西现在在屏幕上的位置（根坐标） */
    val rects = mutableStateMapOf<String, Rect>()
    /** 目标滚到屏幕外面时，用它滚回来 */
    @OptIn(ExperimentalFoundationApi::class) internal val bring = HashMap<String, BringIntoViewRequester>()
    var page by mutableStateOf<String?>(null)
    var tips by mutableStateOf<List<Tip>>(emptyList())

    fun seen(page: String) = page in Store.cfg.settings.tipsSeen

    fun markSeen(vararg pages: String) =
        Store.update { it.copy(settings = it.settings.copy(tipsSeen = (it.settings.tipsSeen + pages).distinct())) }

    /** 所有页面的提示都不再出（「跳过全部」） */
    val ALL = listOf("home", "home_widgets", "notes", "shop", "games", "room", "floating")
}

/** 登记一个可以被提示指着的位置；离开页面就注销，不会指着空地方 */
@OptIn(ExperimentalFoundationApi::class)
fun Modifier.coachTarget(key: String) = composed {
    val bring = remember { BringIntoViewRequester() }
    DisposableEffect(key) {
        Coach.bring[key] = bring
        onDispose { if (Coach.bring[key] === bring) { Coach.bring.remove(key); Coach.rects.remove(key) } }
    }
    bringIntoViewRequester(bring).onGloballyPositioned { Coach.rects[key] = it.boundsInRoot() }
}

/** 宠物和气泡这一组放哪。都是像素；只算数，单测覆盖 */
object CoachPlace {
    /** 宠物站在离目标近的那一侧：目标在右半边就站右边 */
    fun petRight(target: Rect?, w: Float) = target != null && target.center.x > w / 2

    /**
     * 整组（宠物 + 气泡）左上角的位置：目标下面放得下就放下面，不行放上面，都不行放空的多的那边、贴着屏幕边。
     * top、bottom 是上下不能用的地方（状态栏和「跳过全部」、导航条）
     */
    fun at(target: Rect?, size: Size, w: Float, h: Float, top: Float, bottom: Float, gap: Float): Offset {
        val lo = top; val hi = (h - bottom - size.height).coerceAtLeast(lo)
        if (target == null) return Offset((w - size.width) / 2, ((h - size.height) / 2).coerceIn(lo, hi))
        val under = target.bottom + gap; val over = target.top - gap - size.height
        val y = when {
            under <= hi -> under
            over >= lo -> over
            h - bottom - target.bottom >= target.top - top -> hi
            else -> lo
        }
        val x = (target.center.x - size.width / 2).coerceIn(gap, (w - size.width - gap).coerceAtLeast(gap))
        return Offset(x, y.coerceIn(lo, hi))
    }
}

/** 页面里调：这个页面没看过提示就排上（等 0.6 秒，页面排好版、目标位置都登记了再出） */
@Composable
fun CoachFor(page: String, tips: List<Coach.Tip>) {
    LaunchedEffect(page) {
        kotlinx.coroutines.delay(600)
        if (!Coach.seen(page) && Coach.page == null && tips.isNotEmpty()) { Coach.tips = tips; Coach.page = page }
    }
}

/** App 根部画的那一层 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CoachLayer() {
    val page = Coach.page ?: return
    // 有解锁徽章的大动画在放，等它收起再出提示，两层不叠在一起
    if (BadgeFx.queue.isNotEmpty()) return
    val tips = Coach.tips
    var i by remember(page) { mutableIntStateOf(0) }
    val tip = tips.getOrNull(i)
    if (tip == null) { LaunchedEffect(page) { Coach.markSeen(page); Coach.page = null }; return }
    val target = tip.target?.let { Coach.rects[it] }
    val pulse by rememberInfiniteTransition(label = "coach").animateFloat(0f, 1f,
        infiniteRepeatable(tween(1100), RepeatMode.Reverse), label = "pulse")
    // 目标被滚到外面了：先滚回来（发光圈、气泡跟着它走）
    LaunchedEffect(page, i) { tip.target?.let { Coach.bring[it] }?.let { runCatching { it.bringIntoView() } } }
    val pos = remember(page) { Animatable(Offset.Zero, Offset.VectorConverter) }
    val show = remember(page) { Animatable(0f) }
    var size by remember(page) { mutableStateOf(IntSize.Zero) }
    fun next() { if (i + 1 >= tips.size) { Coach.markSeen(page); Coach.page = null } else i++ }
    BoxWithConstraints(Modifier.fillMaxSize()
        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { next() }) {
        val dens = LocalDensity.current
        // 轻轻压暗，目标处挖亮一圈发光
        Canvas(Modifier.fillMaxSize()) {
            drawRect(Color(0x40141432))
            target?.let { r ->
                val pad = 6.dp.toPx() + pulse * 4.dp.toPx()
                val tl = Offset(r.left - pad, r.top - pad); val sz = Size(r.width + pad * 2, r.height + pad * 2)
                drawRoundRect(Color(0x33FFF3B0), tl, sz, CornerRadius(18.dp.toPx()))
                drawRoundRect(Color(0xFFFFD45C).copy(alpha = .55f + .45f * pulse), tl, sz, CornerRadius(18.dp.toPx()), style = Stroke(3.dp.toPx()))
            }
        }
        // 宠物和气泡是一组：站在目标旁边，气泡的尾巴朝着宠物；换下一条时滑过去
        val top = WindowInsets.statusBars.getTop(dens) + with(dens) { 52.dp.toPx() }
        val bottom = WindowInsets.navigationBars.getBottom(dens) + with(dens) { 12.dp.toPx() }
        val right = CoachPlace.petRight(target, constraints.maxWidth.toFloat())
        val to = CoachPlace.at(target, size.toSize(), constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat(), top, bottom, with(dens) { 14.dp.toPx() })
        LaunchedEffect(to, size) {
            if (size == IntSize.Zero) return@LaunchedEffect
            if (show.value == 0f) { pos.snapTo(to); show.animateTo(1f, tween(260)) } else pos.animateTo(to, tween(260))
        }
        val pet = PetSim.outing(Store.cfg) ?: Store.cfg.pets.firstOrNull()
        Row(Modifier.offset { IntOffset(pos.value.x.roundToInt(), pos.value.y.roundToInt()) }.graphicsLayer { alpha = show.value; val z = .85f + .15f * show.value; scaleX = z; scaleY = z }
            .widthIn(max = maxWidth - 28.dp).onSizeChanged { size = it }, verticalAlignment = Alignment.CenterVertically) {
            @Composable fun sprite() { if (pet != null) PetSprite(pet.species, "energetic", 84.dp, outfits = pet.worn) }
            if (!right) sprite()
            PetSpeechBubble(tip.text, Modifier.weight(1f, fill = false).widthIn(max = 250.dp),
                tail = if (pet == null) null else if (right) TailDir.RIGHT else TailDir.LEFT, fontSize = 15.sp) {
                Text(tr("{0} / {1} · 点任意处继续", i + 1, tips.size), Modifier.padding(top = 4.dp), fontSize = 11.sp, color = P.sub,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
            if (right) sprite()
        }
        Text(tr("跳过全部"), Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(12.dp).clip(RoundedCornerShape(14.dp))
            .background(Color(0xE6FFFFFF)).clickable { Coach.markSeen(*Coach.ALL.toTypedArray()); Coach.page = null }
            .padding(horizontal = 12.dp, vertical = 6.dp), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = P.ink)
    }
}
