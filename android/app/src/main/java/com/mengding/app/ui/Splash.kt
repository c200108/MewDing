package com.mengding.app.ui

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp
import com.mengding.app.data.Store
import com.mengding.app.logic.tr
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin

/** 欢迎页（启动页）：当前界面风格选的那一张。1.8 秒后自动淡出，点一下可以跳过。 */
@Composable
fun SplashScreen(onDone: () -> Unit) {
    val cfg by Store.config.collectAsState()
    // 只看打开那一刻的选择，中途不换
    val w = remember { StyleLook.welcome(cfg.settings, StyleTrial.effective(cfg)) }
    SceneSplash(w, onDone)
}

/**
 * 底图慢慢缩回原大小，标题、标语出现，三个爪印依次点亮；怎么动看 [Motion]。
 * 时间都从图解码好的那一刻算（WelcomeSpec），只在画的时候读时钟，不重组。系统关了动画时直接是最终画面。
 */
@Composable
private fun SceneSplash(w: Welcome, onDone: () -> Unit) {
    val ctx = LocalContext.current
    val scene = rememberRaw(w.scene)
    val sign = rememberRaw(w.sign.id)
    val tagArt = rememberRaw(w.tag?.id)
    val ms = remember { mutableIntStateOf(0) }
    val whole = remember { Animatable(1f) }
    val done by rememberUpdatedState(onDone)
    val ready = scene != null && sign != null && (w.tag == null || tagArt != null)
    LaunchedEffect(ready) {
        if (!ready) { delay(2500); done(); return@LaunchedEffect }   // 图解不出来也不能卡在这一页
        val still = Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        launch { delay(200); com.mengding.app.pet.Ding.ring(ctx) }
        if (still) { ms.intValue = WelcomeSpec.MS; delay(WelcomeSpec.MS.toLong()) }
        else {
            val t0 = withFrameNanos { it }
            while (ms.intValue < WelcomeSpec.MS) ms.intValue = ((withFrameNanos { it } - t0) / 1_000_000).toInt().coerceAtMost(WelcomeSpec.MS)
        }
        whole.animateTo(0f, tween(280))
        done()
    }
    // 画面铺到最底下：导航栏不要垫白底，按键、状态栏的图标跟着画面深浅换颜色；离开时还原
    val act = remember { generateSequence(ctx) { (it as? android.content.ContextWrapper)?.baseContext }.firstNotNullOfOrNull { it as? android.app.Activity } }
    androidx.compose.runtime.DisposableEffect(scene) {
        val win = act?.window
        if (win == null) return@DisposableEffect onDispose { }
        val bars = androidx.core.view.WindowCompat.getInsetsController(win, win.decorView)
        val nav = bars.isAppearanceLightNavigationBars; val status = bars.isAppearanceLightStatusBars; val veil = win.isNavigationBarContrastEnforced
        win.isNavigationBarContrastEnforced = false
        // 图还没解出来的那一下看底色
        val base = w.base.luminance() > .3f
        bars.isAppearanceLightNavigationBars = scene?.let { bright(it, .95f) } ?: base; bars.isAppearanceLightStatusBars = scene?.let { bright(it, .02f) } ?: base
        onDispose { win.isNavigationBarContrastEnforced = veil; bars.isAppearanceLightNavigationBars = nav; bars.isAppearanceLightStatusBars = status }
    }
    val lit = LocalUiTheme.current.primary
    val style = appText(TextStyle(fontWeight = FontWeight.Bold, letterSpacing = 2.sp))
    val measurer = rememberTextMeasurer()
    val tag = tr("小小提醒，大大快乐")
    val name = tr("萌叮")
    val bottom = WindowInsets.navigationBars.getBottom(LocalDensity.current).toFloat()
    val top = WindowInsets.statusBars.getTop(LocalDensity.current).toFloat()
    // 标语按底图的尺寸排，不跟系统字号放大，免得压到木牌
    val layout = remember(tag, style) {
        fun at(size: Float) = measurer.measure(tag, style.copy(fontSize = size.sp), softWrap = false, maxLines = 1, density = Density(1f, 1f))
        val l = at(58f)
        if (l.size.width > 940) at(58f * 940 / l.size.width) else l
    }
    Box(
        Modifier.fillMaxSize().graphicsLayer { alpha = whole.value }.background(w.base)
            .semantics { contentDescription = name }
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onDone() },
    ) {
        if (ready && scene != null && sign != null) Canvas(Modifier.fillMaxSize()) {
            val t = ms.intValue
            val fit = WelcomeSpec.cover(size.width, size.height)
            scale(WelcomeSpec.zoomAt(t, w.zoom), Offset(size.width / 2, size.height * .45f)) {
                drawWelcomeImage(scene, fit, FULL)
                // 踩在画里的爪印和底图一起缩放、一起裁，不会离开台阶
                w.steps.forEachIndexed { i, p -> WelcomeSpec.stepAt(i, t).let { if (it > 0f) drawStep(p, w.stepLook, fit, lit, it) } }
            }
            if (w.fireflies) FLIES.forEach { f ->
                val k = t / WelcomeSpec.MS.toFloat()
                val c = Offset(fit.dx + (f[0] + f[2] * k + 8f * sin(k * 2 * PI.toFloat() + f[0])) * fit.s, fit.dy + (f[1] + f[3] * k) * fit.s)
                val a = if (k < .4f) k / .4f else 1f - .2f * (k - .4f) / .6f
                drawCircle(Brush.radialGradient(listOf(Color(0xFFC8FF7A).copy(alpha = .55f * a), Color.Transparent), c, 34f * fit.s), 34f * fit.s, c)
                drawCircle(Color(0xFFE6FFB4).copy(alpha = a), 7f * fit.s, c)
            }
            if (w.motion != Motion.PIXEL) {
                drawTitle(w, sign, tagArt, WelcomeSpec.above(w, size.width, size.height, top), t)
                return@Canvas
            }
            val box = w.sign.box
            val g = WelcomeSpec.below(w, size.width, size.height, bottom)
            val (down, alpha) = WelcomeSpec.signAt(t)
            if (alpha > 0f) drawWelcomeImage(sign, g, box.copy(y = box.y + down * box.h), alpha)
            val ta = WelcomeSpec.tagAt(t)
            if (ta > 0f) scale(g.s, Offset.Zero) {
                val at = Offset(g.dx / g.s + (WelcomeSpec.W - layout.size.width) / 2, g.dy / g.s + WelcomeSpec.TAG_Y - layout.size.height / 2f)
                drawText(layout, Color(0xFF2B1A12), at, alpha = ta, drawStyle = Stroke(12f, join = StrokeJoin.Round))
                drawText(layout, Color(0xFFFFF0CE), at, alpha = ta, drawStyle = Fill)
            }
            for (i in 0..2) drawPaw(Offset(g.dx + (WelcomeSpec.W / 2 + (i - 1) * 92f) * g.s, g.dy + WelcomeSpec.PAW_Y * g.s), 4.6f * g.s,
                if (WelcomeSpec.pawLit(i, t)) lit else Color(0xFFFFF4DC).copy(alpha = .28f))
        }
    }
}

/** 画面这一条（y：从上往下几成）是不是亮的 */
private fun bright(img: androidx.compose.ui.graphics.ImageBitmap, y: Float): Boolean {
    val b = img.asAndroidBitmap(); val row = (b.height * y).toInt().coerceIn(0, b.height - 1)
    return (1..24).map { android.graphics.Color.luminance(b.getPixel(b.width * it / 25, row)) }.average() > .3
}

/** 萤火虫：起点、飘多远（底图坐标） */
private val FLIES = listOf(
    floatArrayOf(194f, 936f, 90f, -180f), floatArrayOf(670f, 702f, -120f, 90f), floatArrayOf(864f, 1217f, -90f, -150f),
    floatArrayOf(367f, 1357f, 150f, -90f), floatArrayOf(130f, 562f, 120f, 120f), floatArrayOf(560f, 1130f, 60f, -130f),
)
