package com.mengding.app.ui

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalContext
import com.mengding.app.AppLang
import com.mengding.app.R
import com.mengding.app.data.Settings
import com.mengding.app.logic.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 每种界面风格各自记着配色和欢迎页（settings.styleColor、styleWelcome，风格 → 代号），换风格时跟着换回来。
 * 没选过配色的用 1.3.1 以前的「界面主题」（settings.uiTheme，现在只读）；认不出的代号退回薄荷绿、第一张欢迎页。
 */
object StyleLook {
    fun color(s: Settings, style: String): UiTheme = Themes.of(s.styleColor[style] ?: s.uiTheme)
    fun setColor(s: Settings, style: String, key: String): Settings = s.copy(styleColor = s.styleColor + (style to key))

    fun welcome(s: Settings, style: String): Welcome = Welcomes.of(style).let { l -> l.firstOrNull { it.key == s.styleWelcome[style] } ?: l.first() }
    fun setWelcome(s: Settings, style: String, key: String): Settings = s.copy(styleWelcome = s.styleWelcome + (style to key))
}

/** 贴在底图上的一张透明图：中英文各一张，左上角 (x, y) 和宽高都按底图（1080×2340）的坐标 */
class Decal(val zh: Int, val en: Int, val zhBox: Box, val enBox: Box = zhBox) {
    data class Box(val x: Float, val y: Float, val w: Float, val h: Float)
    val id: Int get() = if (AppLang.current == AppLang.EN) en else zh
    val box: Box get() = if (AppLang.current == AppLang.EN) enBox else zhBox
}

/** 地上的一个爪印：中心和宽度（底图坐标） */
data class Step(val x: Float, val y: Float, val w: Float)

/** 踩在画里的爪印长什么样：顺时针转几度、竖着压扁几成；color 为 null 用当前配色；multiply：正片叠底，墨线透得出来 */
data class StepLook(val angle: Float, val squash: Float, val color: Color? = null, val alpha: Float = .85f, val multiply: Boolean = false)

/**
 * 动法。PIXEL：木牌一格一格弹出来，标语、爪印排在它下面。其余的标题在上面、爪印一步一步踩在画里：
 * WRITE 标题从上往下写出来，STAMP 像盖章一样落下来，BRUSH 从左往右刷出来。tagFrom、tagFor：标语图几毫秒开始淡入、用多久
 */
enum class Motion(val tagFrom: Int = 0, val tagFor: Int = 1) { PIXEL, WRITE(720, 400), STAMP(620, 300), BRUSH(750, 400) }

/**
 * 一张欢迎页，位置都自己带着。scene：整屏底图（1080×2340，不带字），sign：标题（像素风是木牌），tag：标语图（null = 用界面字体写在木牌下面）；
 * textTop..textBottom：标题标语那一块占的上下范围，屏幕矮胖时靠它保证不被切掉；steps：踩在底图上的爪印，永远和底图一起动。
 * base：图还没解码出来时铺的底色，和底图的主调接近，免得闪一下白。
 */
data class Welcome(val key: String, val nameZh: String, val base: Color, val scene: Int, val sign: Decal, val tag: Decal? = null,
                   val motion: Motion = Motion.PIXEL, val textTop: Float = 1540f, val textBottom: Float = 2280f, val steps: List<Step> = emptyList(), val stepLook: StepLook = StepLook(0f, 1f), val zoom: Float = .09f, val fireflies: Boolean = false) {
    val name: String get() = tr(nameZh)
}

object Welcomes {
    private val board = Decal.Box(0f, 1540f, 1080f, 520f)
    private val pixel = listOf(
        Welcome("night", "小镇夜灯", Color(0xFF16202E), R.drawable.welcome_pixel_night, Decal(R.drawable.welcome_pixel_sign_night_zh, R.drawable.welcome_pixel_sign_night_en, board), fireflies = true),
        Welcome("day", "小镇早晨", Color(0xFF3C6B2C), R.drawable.welcome_pixel_day, Decal(R.drawable.welcome_pixel_sign_day_zh, R.drawable.welcome_pixel_sign_day_en, board)),
        Welcome("north", "光圈启程", Color(0xFF33463A), R.drawable.welcome_pixel_north, Decal(R.drawable.welcome_pixel_sign_night_zh, R.drawable.welcome_pixel_sign_night_en, board)),
    )
    private val line = listOf(
        Welcome("steps", "石阶小镇", Color(0xFFFAF6EE), R.drawable.welcome_line_steps,
            Decal(R.drawable.welcome_line_sign_zh, R.drawable.welcome_line_sign_en, Decal.Box(60f, 270f, 420f, 900f), Decal.Box(40f, 330f, 900f, 300f)),
            Decal(R.drawable.welcome_line_tag_zh, R.drawable.welcome_line_tag_en, Decal.Box(400f, 300f, 170f, 360f), Decal.Box(74f, 620f, 800f, 90f)),
            Motion.WRITE, textTop = 270f, textBottom = 870f, steps = listOf(Step(612f, 2186f, 82f), Step(520f, 2108f, 68f), Step(432f, 2024f, 56f)), stepLook = StepLook(-14f, .58f, multiply = true), zoom = .035f),
        Welcome("rain", "檐下躲雨", Color(0xFFFAF7EA), R.drawable.welcome_line_rain,
            Decal(R.drawable.welcome_line_rain_sign_zh, R.drawable.welcome_line_rain_sign_en, Decal.Box(60f, 270f, 420f, 900f), Decal.Box(40f, 330f, 900f, 300f)),
            Decal(R.drawable.welcome_line_tag_zh, R.drawable.welcome_line_tag_en, Decal.Box(400f, 300f, 170f, 360f), Decal.Box(74f, 620f, 800f, 90f)),
            Motion.WRITE, textTop = 270f, textBottom = 870f, steps = listOf(Step(430f, 2212f, 64f), Step(545f, 2190f, 58f), Step(652f, 2165f, 52f)), stepLook = StepLook(62f, .58f, multiply = true), zoom = .035f),
        Welcome("bridge", "桥头", Color(0xFFFCF9EF), R.drawable.welcome_line_bridge,
            Decal(R.drawable.welcome_line_bridge_sign_zh, R.drawable.welcome_line_bridge_sign_en, Decal.Box(110f, 380f, 860f, 460f), Decal.Box(50f, 430f, 980f, 340f)),
            Decal(R.drawable.welcome_line_bridge_tag_zh, R.drawable.welcome_line_bridge_tag_en, Decal.Box(290f, 860f, 640f, 90f), Decal.Box(210f, 800f, 800f, 90f)),
            Motion.BRUSH, textTop = 380f, textBottom = 960f, steps = listOf(Step(585f, 2212f, 62f), Step(508f, 2142f, 56f), Step(437f, 2080f, 50f)), stepLook = StepLook(-48f, .58f, multiply = true), zoom = .035f),
    )
    private val comic = listOf(
        Welcome("ridge", "屋脊小镇", Color(0xFFD9A441), R.drawable.welcome_comic_ridge,
            Decal(R.drawable.welcome_comic_sign_zh, R.drawable.welcome_comic_sign_en, Decal.Box(90f, 330f, 900f, 540f), Decal.Box(20f, 370f, 1040f, 460f)),
            Decal(R.drawable.welcome_comic_tag_zh, R.drawable.welcome_comic_tag_en, Decal.Box(190f, 880f, 700f, 100f), Decal.Box(140f, 850f, 800f, 100f)),
            Motion.STAMP, textTop = 330f, textBottom = 980f, steps = listOf(Step(158f, 2254f, 60f), Step(258f, 2226f, 56f), Step(360f, 2196f, 52f)),
            stepLook = StepLook(60f, .62f, Color(0xFFFAF0D8), .95f), zoom = .035f),
        Welcome("night", "巷口夜灯", Color(0xFF0D1623), R.drawable.welcome_comic_night,
            Decal(R.drawable.welcome_comic_night_sign_zh, R.drawable.welcome_comic_night_sign_en, Decal.Box(90f, 330f, 900f, 540f), Decal.Box(20f, 370f, 1040f, 460f)),
            Decal(R.drawable.welcome_comic_night_tag_zh, R.drawable.welcome_comic_night_tag_en, Decal.Box(190f, 880f, 700f, 100f), Decal.Box(140f, 850f, 800f, 100f)),
            Motion.STAMP, textTop = 330f, textBottom = 980f, steps = listOf(Step(560f, 2312f, 54f), Step(632f, 2288f, 50f), Step(700f, 2262f, 46f)),
            stepLook = StepLook(55f, .6f, Color(0xFFB8362E), .9f), zoom = .035f),
        Welcome("harbor", "海边码头", Color(0xFF6D9C9C), R.drawable.welcome_comic_harbor,
            Decal(R.drawable.welcome_comic_harbor_sign_zh, R.drawable.welcome_comic_harbor_sign_en, Decal.Box(90f, 330f, 900f, 540f), Decal.Box(20f, 370f, 1040f, 460f)),
            Decal(R.drawable.welcome_comic_tag_zh, R.drawable.welcome_comic_tag_en, Decal.Box(190f, 880f, 700f, 100f), Decal.Box(140f, 850f, 800f, 100f)),
            Motion.STAMP, textTop = 330f, textBottom = 980f, steps = listOf(Step(440f, 2262f, 66f), Step(538f, 2206f, 60f), Step(626f, 2152f, 54f)),
            stepLook = StepLook(50f, .6f, Color(0xFFBE4032), .9f), zoom = .035f),
    )
    private val cream = listOf(
        Welcome("cottage", "桥边小屋", Color(0xFFF5ECDB), R.drawable.welcome_cream_cottage,
            Decal(R.drawable.welcome_cream_sign_zh, R.drawable.welcome_cream_sign_en, Decal.Box(50f, 330f, 860f, 520f), Decal.Box(40f, 370f, 1000f, 420f)),
            Decal(R.drawable.welcome_cream_tag_zh, R.drawable.welcome_cream_tag_en, Decal.Box(104f, 860f, 640f, 100f), Decal.Box(84f, 800f, 760f, 100f)),
            Motion.BRUSH, textTop = 330f, textBottom = 960f, steps = listOf(Step(509f, 2133f, 52f), Step(592f, 2094f, 47f), Step(700f, 2068f, 43f)),
            stepLook = StepLook(40f, .6f, Color(0xFF7A563E), .8f), zoom = .035f),
        Welcome("lake", "湖边长椅", Color(0xFFF4EEDC), R.drawable.welcome_cream_lake,
            Decal(R.drawable.welcome_cream_sign_zh, R.drawable.welcome_cream_sign_en, Decal.Box(50f, 300f, 860f, 520f), Decal.Box(40f, 340f, 1000f, 420f)),
            Decal(R.drawable.welcome_cream_lake_tag_zh, R.drawable.welcome_cream_lake_tag_en, Decal.Box(104f, 830f, 640f, 100f), Decal.Box(84f, 770f, 760f, 100f)),
            Motion.BRUSH, textTop = 300f, textBottom = 930f, steps = listOf(Step(300f, 2286f, 52f), Step(388f, 2246f, 48f), Step(470f, 2206f, 44f)),
            stepLook = StepLook(55f, .6f, Color(0xFF7A563E), .8f), zoom = .035f),
        Welcome("florist", "花店门前", Color(0xFFF4EFE1), R.drawable.welcome_cream_florist,
            Decal(R.drawable.welcome_cream_sign_zh, R.drawable.welcome_cream_sign_en, Decal.Box(180f, 215f, 860f, 520f), Decal.Box(40f, 270f, 1000f, 420f)),
            Decal(R.drawable.welcome_cream_lake_tag_zh, R.drawable.welcome_cream_lake_tag_en, Decal.Box(450f, 712f, 640f, 100f), Decal.Box(290f, 650f, 760f, 100f)),
            Motion.BRUSH, textTop = 215f, textBottom = 812f, steps = listOf(Step(655f, 1948f, 38f), Step(580f, 1976f, 41f), Step(500f, 1998f, 44f)),
            stepLook = StepLook(-58f, .6f, Color(0xFF7A563E), .8f), zoom = .035f),
    )

    fun of(style: String): List<Welcome> = when (style) { "pixel" -> pixel; "line" -> line; "comic" -> comic; else -> cream }
}

/** 欢迎页的画布尺寸，木牌、标语、爪印的位置都按它算 */
internal object WelcomeSpec {
    const val W = 1080f
    const val H = 2340f
    const val TAG_Y = 2116f
    const val PAW_Y = 2245f
    const val MS = 1800

    /** 铺满、居中裁：底图坐标 × s + (dx, dy) = 屏幕坐标 */
    data class Fit(val s: Float, val dx: Float, val dy: Float)

    fun cover(w: Float, h: Float): Fit = maxOf(w / W, h / H).let { Fit(it, (w - W * it) / 2, (h - H * it) / 2) }

    /**
     * 木牌、标语、爪印这一组：平时和底图同一个变换。屏幕比底图矮胖、或底下有三个按键的导航栏，
     * 爪印会被切掉时整组往上挪；横屏、平板太扁的再缩小。
     */
    fun below(p: Welcome, w: Float, h: Float, bottomInset: Float): Fit {
        val f = cover(w, h)
        val s = minOf(f.s, h * .55f / (p.textBottom - p.textTop))
        val dx = (w - W * s) / 2
        val natural = if (s == f.s) f.dy else h - p.textBottom * s
        return Fit(s, dx, minOf(natural, h - bottomInset - p.textBottom * s - 8f * s))
    }

    /** 标题在上面的（PIXEL 以外）：平时和底图同一个变换；上边会被切掉或压到状态栏时往下挪，横屏、平板太扁的缩小、靠左放。爪印不归它管 */
    fun above(p: Welcome, w: Float, h: Float, topInset: Float): Fit {
        val f = cover(w, h)
        val s = minOf(f.s, h * .45f / (p.textBottom - p.textTop))
        return Fit(s, if (s == f.s) f.dx else 0f, maxOf(if (s == f.s) f.dy else -h, topInset + (24f - p.textTop) * s))
    }

    /** 木牌弹出来：0.12 秒起、用 0.5 秒、分 7 格走。返回往下偏几成（木牌高度的比例）和透明度 */
    fun signAt(ms: Int): Pair<Float, Float> {
        val t = ((ms - 120) / 500f).coerceIn(0f, 1f)
        val p = (t * 7).toInt() / 7f
        val y = if (p < .72f) .7f - .73f * (p / .72f) else -.03f * (1 - (p - .72f) / .28f)
        return y to (p / .25f).coerceIn(0f, 1f)
    }

    /** 标语：0.72 秒起，分 3 格显出来 */
    fun tagAt(ms: Int): Float = (((ms - 720) / 250f).coerceIn(0f, 1f) * 3).toInt() / 3f

    fun pawLit(i: Int, ms: Int): Boolean = ms >= 900 + i * 300

    /** 标题像写字一样从上往下显出来：0.12 秒起、用 0.55 秒，返回露出几成 */
    fun writeAt(ms: Int): Float = 1f - (1f - ((ms - 120) / 550f).coerceIn(0f, 1f)).let { it * it }

    /** 标题从左往右刷出来：0.12 秒起、用 0.6 秒，返回露出几成 */
    fun brushAt(ms: Int): Float = 1f - (1f - ((ms - 120) / 600f).coerceIn(0f, 1f)).let { it * it }

    /** 标题盖章：0.15 秒起、用 0.34 秒，从 1.35 倍、歪 3 度落到 0.97 倍再回正 */
    data class Stamp(val scale: Float, val angle: Float, val alpha: Float)
    fun stampAt(ms: Int): Stamp {
        val p = ((ms - 150) / 340f).coerceIn(0f, 1f)
        val k = (p / .78f).coerceAtMost(1f).let { it * it * (3 - 2 * it) }
        return Stamp(if (p < .78f) 1.35f - .38f * k else .97f + .03f * (p - .78f) / .22f, 3f * (1 - k), (p / .55f).coerceAtMost(1f))
    }

    /** 标语图淡入 */
    fun fadeAt(m: Motion, ms: Int): Float = ((ms - m.tagFrom) / m.tagFor.toFloat()).coerceIn(0f, 1f)

    /** 第 i 个踩在画里的爪印显出几成：0.9、1.2、1.5 秒依次落下 */
    fun stepAt(i: Int, ms: Int): Float = ((ms - 900 - i * 300) / 160f).coerceIn(0f, 1f)

    /** 底图从 1 + by 倍慢慢缩回 1 */
    fun zoomAt(ms: Int, by: Float): Float = 1f + by * (1 - (ms / MS.toFloat()).coerceIn(0f, 1f)).let { it * it * it }
}

/** 图片放到后台解码，解出来之前返回 null。sample：缩小几倍解码（选择页的小图用） */
@Composable
internal fun rememberRaw(id: Int?, sample: Int = 1): ImageBitmap? {
    val ctx = LocalContext.current
    val bmp by produceState<ImageBitmap?>(null, id, sample) { value = id?.let { withContext(Dispatchers.Default) { decodeRaw(ctx, it, sample) } } }
    return bmp
}

private fun decodeRaw(ctx: Context, id: Int, sample: Int): ImageBitmap? = try {
    BitmapFactory.decodeResource(ctx.resources, id, BitmapFactory.Options().apply { inSampleSize = sample; inScaled = false })?.asImageBitmap()
} catch (e: OutOfMemoryError) { null }

internal val FULL = Decal.Box(0f, 0f, WelcomeSpec.W, WelcomeSpec.H)

/** 按 fit 画一张底图坐标系里的图。down、across：从上往下、从左往右露出几成 */
internal fun DrawScope.drawWelcomeImage(bmp: ImageBitmap, fit: WelcomeSpec.Fit, b: Decal.Box, alpha: Float = 1f, down: Float = 1f, across: Float = 1f) =
    translate(fit.dx + b.x * fit.s, fit.dy + b.y * fit.s) {
        if (down < 1f || across < 1f) clipRect(0f, 0f, b.w * fit.s * across, b.h * fit.s * down) { drawDecal(bmp, fit.s, b, alpha) } else drawDecal(bmp, fit.s, b, alpha)
    }

/** 标题在上面的那几种：标题按各自的动法出现，标语淡入 */
internal fun DrawScope.drawTitle(w: Welcome, sign: ImageBitmap, tag: ImageBitmap?, g: WelcomeSpec.Fit, ms: Int) {
    val b = w.sign.box
    when (w.motion) {
        Motion.STAMP -> WelcomeSpec.stampAt(ms).let { st ->
            val mid = Offset(g.dx + (b.x + b.w / 2) * g.s, g.dy + (b.y + b.h / 2) * g.s)
            if (st.alpha > 0f) rotate(st.angle, mid) { scale(st.scale, mid) { drawWelcomeImage(sign, g, b, st.alpha) } }
        }
        Motion.BRUSH -> WelcomeSpec.brushAt(ms).let { if (it > 0f) drawWelcomeImage(sign, g, b, across = it) }
        else -> WelcomeSpec.writeAt(ms).let { if (it > 0f) drawWelcomeImage(sign, g, b, down = it) }
    }
    if (tag != null) WelcomeSpec.fadeAt(w.motion, ms).let { if (it > 0f) drawWelcomeImage(tag, g, w.tag!!.box, it) }
}

private fun DrawScope.drawDecal(bmp: ImageBitmap, s: Float, b: Decal.Box, alpha: Float) =
    scale(b.w * s / bmp.width, b.h * s / bmp.height, Offset.Zero) { drawImage(bmp, Offset.Zero, alpha = alpha) }

/** 踩在画里的圆爪印（50×50 里的四个脚趾和掌心）：先转再竖着压扁，看 [StepLook]。shown：显出几成 */
private val PALM by lazy { PathParser().parsePathString("M25 22c7 0 13 8 13 14 0 5-4 7-7 6-4-1-8-1-12 0-4 1-7-1-7-6 0-6 6-14 13-14z").toPath() }

internal fun DrawScope.drawStep(p: Step, look: StepLook, fit: WelcomeSpec.Fit, lit: Color, shown: Float) {
    val color = look.color ?: lit
    val alpha = look.alpha * shown
    val blend = if (look.multiply) BlendMode.Multiply else BlendMode.SrcOver
    translate(fit.dx + p.x * fit.s, fit.dy + p.y * fit.s) {
        val u = p.w / 50f * fit.s
        scale(u, u * look.squash, Offset.Zero) {
            rotate(look.angle, Offset.Zero) {
                translate(-25f, -25f) {
                    drawPath(PALM, color, alpha, blendMode = blend)
                    for ((x, y) in listOf(4f to 16.5f, 13.8f to 5.5f, 25.8f to 5.5f, 36f to 16.5f)) {
                        val toe = if (y > 10f) Size(10f, 13f) else Size(10.4f, 14f)
                        drawOval(color, Offset(x, y), toe, alpha, blendMode = blend)
                    }
                }
            }
        }
    }
}

/** 像素爪印，11×8 格 */
private val PAW = listOf(
    "..xx...xx..",
    "..xx...xx..",
    "xx.......xx",
    "xx..xxx..xx",
    "...xxxxx...",
    "..xxxxxxx..",
    "..xxxxxxx..",
    "..xxx.xxx..",
)

internal fun DrawScope.drawPaw(center: Offset, cell: Float, color: Color) {
    val x0 = center.x - 5.5f * cell; val y0 = center.y - 4f * cell
    PAW.forEachIndexed { y, r -> r.forEachIndexed { x, c -> if (c == 'x') drawRect(color, Offset(x0 + x * cell, y0 + y * cell), Size(cell + .5f, cell + .5f)) } }
}
