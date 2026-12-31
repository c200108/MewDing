package com.mengding.app.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.DashPathEffect
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 摇杆的四种样子（1.4.0），照界面风格选。坐标单位：1 = 底座半径的 1/52，圆心是原点，y 向下。
 * 底座、四个箭头、圆钮先各画成一张小图，拖动时只贴图，不在每一帧里重画、不新建对象。
 * r = 底座半径（像素）；绿色都从主题色 [mint] 推出来。
 */
internal class JoystickArt(kind: MdKind, private val mint: Color, r: Float) {
    /** 一张图和它左上角离圆心多远（整数像素，贴的时候不糊） */
    private class Sprite(val bmp: Bitmap, val dx: Int, val dy: Int) { val img: ImageBitmap = bmp.asImageBitmap() }

    private val u = r / 52f
    private val comic = kind == MdKind.COMIC
    /** 像素风一格是几个像素；0 = 不是像素风 */
    private val cell = if (kind == MdKind.PIXEL) (2 * u).roundToInt().coerceAtLeast(1) else 0

    private val main = mint.toArgb()
    private val dark = lerp(mint, Color.Black, .2f).toArgb()
    private fun light(f: Float) = lerp(mint, Color.White, f).toArgb()

    /** 爪印：四个脚趾和掌心。要放在 init 前面，画圆钮时就用到 */
    private val paw: List<Path> = listOf(
        toe(-6.6f, -1.6f, 3.0f, -.45), toe(6.6f, -1.6f, 3.0f, .45), toe(-2.5f, -5.6f, 3.1f, -.12), toe(2.5f, -5.6f, 3.1f, .12),
        Path().apply {
            moveTo(0f, -.6f); cubicTo(3.2f, -.6f, 6.2f, 3.2f, 5.6f, 5.8f); cubicTo(5.1f, 8f, 2.4f, 7.4f, 0f, 7f)
            cubicTo(-2.4f, 7.4f, -5.1f, 8f, -5.6f, 5.8f); cubicTo(-6.2f, 3.2f, -3.2f, -.6f, 0f, -.6f); close()
        },
    )

    /** 下标 0 = 没推，1 = 正在推 */
    private val base: List<Sprite>
    private val knob: List<Sprite>
    /** 上、右、下、左，每个方向 [没亮, 亮] */
    private val arrows: List<List<Sprite>>

    init {
        val two = listOf(false, true)
        when (kind) {
            MdKind.LINE -> { base = two.map(::lineBase); arrows = sides { i, lit -> arrow(i) { lineArrow(lit) } }; knob = two.map(::lineKnob) }
            MdKind.COMIC -> { base = two.map { comicBase(it) }; arrows = sides { i, lit -> arrow(i) { comicArrow(lit) } }; knob = comicKnob().let { listOf(it, it) } }
            MdKind.PIXEL -> { base = two.map(::pixelBase); arrows = sides(::pixelArrow); knob = pixelKnob().let { listOf(it, it) } }
            MdKind.CREAM -> { base = two.map(::creamBase); arrows = sides { i, lit -> arrow(i) { creamArrow(lit) } }; knob = two.map(::creamKnob) }
        }
    }

    /** 没带宠物时整个是灰的：拼成一张，半透明时不会一层叠一层 */
    private val off: Sprite by lazy {
        val gray = Paint().apply { colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) }) }
        val half = ceil(57 * u).toInt()
        val b = Bitmap.createBitmap(half * 2, half * 2, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        (listOf(base[0]) + arrows.map { it[0] } + knob[0]).forEach { c.drawBitmap(it.bmp, (half + it.dx).toFloat(), (half + it.dy).toFloat(), gray) }
        Sprite(b, -half, -half)
    }

    /** v = 发给场景的方向（y 向上） */
    fun draw(scope: DrawScope, v: Offset, enabled: Boolean) = with(scope) {
        val cx = center.x.roundToInt(); val cy = center.y.roundToInt()
        fun put(s: Sprite, x: Float = 0f, y: Float = 0f, alpha: Float = 1f) = drawImage(s.img, Offset(cx + s.dx + x, cy + s.dy + y), alpha)
        if (!enabled) { put(off, alpha = .62f); return@with }
        val x = v.x; val y = -v.y
        val on = if (hypot(x, y) > .05f) 1 else 0
        put(base[on])
        for (i in 0 until 4) put(arrows[i][if (JoystickMath.lit(v, i)) 1 else 0])
        if (comic && on == 1) {
            // 身后三道速度线
            val back = kotlin.math.atan2(y, x) + PI.toFloat()
            for (k in -1..1) {
                val a = back + k * .34f; val dx = cos(a) * u; val dy = sin(a) * u
                val from = if (k == 0) 3f else 6f; val to = if (k == 0) 15f else 13f
                drawLine(Color.White, Offset(cx + dx * from, cy + dy * from), Offset(cx + dx * to, cy + dy * to), 2 * u, StrokeCap.Round)
            }
        }
        // 像素风一格一格地走，和底座的格子对齐
        if (cell > 0) put(knob[on], ((x * TRAVEL * u / cell).roundToInt() * cell).toFloat(), ((y * TRAVEL * u / cell).roundToInt() * cell).toFloat())
        else put(knob[on], x * TRAVEL * u, y * TRAVEL * u)
    }

    // ---------------- 画图的小工具 ----------------

    /** 画一张以 (cx, cy) 为中心、半边长 half 的小图；里面用单位坐标画 */
    private fun bake(half: Float, cx: Float = 0f, cy: Float = 0f, draw: Canvas.() -> Unit): Sprite {
        val dx = floor((cx - half) * u).toInt(); val dy = floor((cy - half) * u).toInt()
        val n = ceil(half * 2 * u).toInt() + 1
        val b = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888)
        Canvas(b).apply { translate(-dx.toFloat(), -dy.toFloat()); scale(u, u) }.draw()
        return Sprite(b, dx, dy)
    }

    private fun sides(f: (Int, Boolean) -> Sprite) = List(4) { i -> listOf(f(i, false), f(i, true)) }
    /** 箭头都按「上」画，转到第 i 个方向 */
    private fun arrow(i: Int, draw: Canvas.() -> Unit): Sprite =
        bake(10f, JoystickMath.DIRS[i].x * 46, -JoystickMath.DIRS[i].y * 46) { rotate(90f * i); draw() }

    private fun fill(c: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = c; strokeJoin = Paint.Join.ROUND }
    private fun line(c: Int, w: Float) = fill(c).apply { style = Paint.Style.STROKE; strokeWidth = w; strokeCap = Paint.Cap.ROUND }
    private fun Int.alpha(a: Float) = (this and 0xFFFFFF) or ((a * 255).roundToInt() shl 24)

    private fun Canvas.disc(r: Float, c: Int, x: Float = 0f, y: Float = 0f) = drawCircle(x, y, r, fill(c))
    private fun Canvas.ring(r0: Float, r1: Float, c: Int) = drawPath(Path().apply {
        fillType = Path.FillType.EVEN_ODD; addCircle(0f, 0f, r1, Path.Direction.CW); addCircle(0f, 0f, r0, Path.Direction.CW)
    }, fill(c))

    /** 手画的圆：半径轻轻起伏 */
    private fun wobble(r: Float, j: Float, n: Int = 120, seed: Int = 1) = Path().apply {
        for (i in 0 until n) {
            val a = i * 2 * PI / n; val q = r + j * (sin(a * 3 + seed) + .6 * sin(a * 5 + seed * 2.1))
            val x = (cos(a) * q).toFloat(); val y = (sin(a) * q).toFloat()
            if (i == 0) moveTo(x, y) else lineTo(x, y)
        }
        close()
    }
    private fun chevron(r: Float, s: Float) = Path().apply { moveTo(-s, -r + s * .62f); lineTo(0f, -r - s * .38f); lineTo(s, -r + s * .62f) }

    private fun toe(x: Float, y: Float, ry: Float, turn: Double) = Path().apply {
        addOval(RectF(x - 2.3f, y - ry, x + 2.3f, y + ry), Path.Direction.CW)
        transform(Matrix().apply { setRotate(Math.toDegrees(turn).toFloat(), x, y) })
    }
    private fun Canvas.paw(x: Float, y: Float, s: Float, inside: Int?, edge: Int? = null, w: Float = 0f) {
        save(); translate(x, y); scale(s, s)
        val f = inside?.let { fill(it) }; val l = edge?.let { line(it, w / s) }
        paw.forEach { p -> f?.let { drawPath(p, it) }; l?.let { drawPath(p, it) } }
        restore()
    }

    // ---------------- 清新线条 ----------------

    private fun lineBase(on: Boolean) = bake(54f) {
        disc(50f, WHITE.alpha(if (on) .34f else .24f))
        ring(43.4f, 50.4f, 0xEDFFFDF8.toInt())
        drawPath(wobble(50.4f, .22f), line(PENCIL, 1.1f))
        drawPath(wobble(43.4f, .2f, seed = 4), line(PENCIL, .8f))
        drawCircle(0f, 0f, 39.8f, line(0xFFF0A884.toInt(), 1f).apply { strokeCap = Paint.Cap.BUTT; pathEffect = DashPathEffect(floatArrayOf(3.6f, 3f), 0f) })
        val tick = line(0xFFB9B4AE.toInt(), .8f)
        for (i in 0 until 4) for (k in -1..1) {
            save(); rotate(45f + 90 * i + Math.toDegrees(k * .09).toFloat())
            drawLine(0f, -45.4f, 0f, if (k == 0) -48.2f else -47.6f, tick); restore()
        }
    }
    private fun Canvas.lineArrow(lit: Boolean) {
        if (lit) disc(3.1f, main, 0f, -46.9f)
        drawPath(chevron(46.6f, if (lit) 1.7f else 2.1f), line(if (lit) WHITE else PENCIL, 1.15f))
    }
    private fun lineKnob(on: Boolean) = bake(23f) {
        disc(18.4f, light(.6f), 1.6f, 1.9f)
        val edge = wobble(18.6f, .2f, 72, 2)
        drawPath(edge, fill(if (on) light(.9f) else 0xFFFFFDF8.toInt())); drawPath(edge, line(PENCIL, 1.3f))
        paw(0f, -.2f, 1.12f, light(.6f)); paw(-.7f, -.9f, 1.12f, null, PENCIL, 1.05f)
    }

    // ---------------- 奶油气泡 ----------------

    private fun creamBase(on: Boolean) = bake(55f) {
        disc(50.5f, 0x38785028, 0f, 2.2f)
        disc(42f, 0xFFFFF7E8.toInt().alpha(if (on) .4f else .3f))
        // 花边圈
        val lace = fill(0xFFE9BE85.toInt())
        for (i in 0 until 28) { val a = i * 2 * PI / 28; drawCircle((cos(a) * 48).toFloat(), (sin(a) * 48).toFloat(), 3.1f, lace) }
        ring(40.5f, 48.6f, BISCUIT); ring(42.3f, 47.2f, MILK)
        for (i in 0 until 4) for (k in -2..2) { save(); rotate(45f + 90 * i + Math.toDegrees(k * .15).toFloat()); disc(.95f, BISCUIT, 0f, -44.8f); restore() }
    }
    private fun Canvas.creamArrow(lit: Boolean) {
        disc(5.4f, if (lit) main else MILK, 0f, -44.8f)
        drawCircle(0f, -44.8f, 5.4f, line(if (lit) light(.47f) else BISCUIT, 1.2f))
        val p = Path().apply { moveTo(0f, -47.4f); lineTo(2.7f, -43.3f); lineTo(-2.7f, -43.3f); close() }
        val c = if (lit) WHITE else 0xFFC98F4E.toInt()
        drawPath(p, fill(c)); drawPath(p, line(c, 1.3f))
    }
    /** 按下去往下沉一点 */
    private fun creamKnob(on: Boolean) = bake(24f) {
        val y = if (on) .8f else 0f
        disc(19.2f, dark, 0f, 2.6f); disc(19.2f, light(.14f), 0f, y); disc(15.4f, light(.06f), 0f, y)
        paw(0f, if (on) .6f else -.2f, 1.18f, MILK)
    }

    // ---------------- 漫画贴纸 ----------------

    private fun comicBase(on: Boolean) = bake(55f) {
        disc(43f, 0xFFFFFAEC.toInt().alpha(if (on) .36f else .26f))
        save(); clipPath(Path().apply { addCircle(0f, 0f, 43f, Path.Direction.CW) })
        val dot = fill(COMIC_INK.alpha(.17f))
        for (j in 0..20) for (i in 0..20) {
            val x = -45 + i * 4.4f; val y = -45 + j * 4.4f; val q = (x + y + 20) / 65
            if (q > 0) drawCircle(x + j % 2 * 2.2f, y, min(1.5f, .4f + q), dot)
        }
        restore()
        save(); translate(1.9f, 2.3f); ring(43.5f, 50.2f, COMIC_INK); restore()
        ring(41.2f, 50.4f, COMIC_INK); ring(43.3f, 48.3f, 0xFFFBDE7C.toInt())
    }
    private fun Canvas.comicArrow(lit: Boolean) {
        val p = Path().apply { moveTo(0f, -51.6f); lineTo(7.4f, -40.2f); quadTo(0f, -42f, -7.4f, -40.2f); close() }
        drawPath(p, line(COMIC_INK, 2.1f)); drawPath(p, fill(if (lit) 0xFFFF7B62.toInt() else WHITE))
    }
    private fun comicKnob() = bake(24f) {
        val edge = wobble(19.6f, .3f, 72, 5)
        save(); translate(1.7f, 2.2f); drawPath(edge, fill(COMIC_INK)); restore()
        drawPath(edge, fill(COMIC_INK)); disc(17.4f, WHITE); disc(15.6f, main)
        save(); clipPath(Path().apply { addCircle(0f, 0f, 15.6f, Path.Direction.CW) })
        val dot = fill(lerp(Color(main), Color.Black, .5f).toArgb().alpha(.4f))
        for (j in 0..4) for (i in 0..11) {
            val x = -16 + i * 2.8f; val y = 2 + j * 2.8f
            if (x + y > 9) drawCircle(x + (j + 1) % 2 * 1.4f, y, .75f, dot)
        }
        restore()
        paw(0f, -.2f, 1.12f, WHITE, COMIC_INK, 1.5f)
    }

    // ---------------- 像素游戏 ----------------

    /** 一格一个点画好，再整倍放大：格子之间不会有缝。(x0, y0) = 左上角是第几格 */
    private fun pixels(x0: Int, y0: Int, w: Int, h: Int, color: (Int, Int) -> Int): Sprite {
        val small = Bitmap.createBitmap(IntArray(w * h) { color(x0 + it % w, y0 + it / w) }, w, h, Bitmap.Config.ARGB_8888)
        return Sprite(if (cell == 1) small else Bitmap.createScaledBitmap(small, w * cell, h * cell, false), x0 * cell, y0 * cell)
    }

    private fun pixelBase(on: Boolean) = pixels(-27, -27, 54, 54) { x, y ->
        val d = hypot(x + .5f, y + .5f)
        when {
            d < 20.6f -> 0xFFECCE96.toInt().alpha((if (on) .34f else .24f) + if (y.mod(6) == 0) .12f else 0f)
            d < 21.6f -> BARK
            d < 22.6f -> if (y < 0) WOOD else 0xFFB87F48.toInt()
            d < 24.2f -> 0xFF9A6236.toInt()
            d < 25.2f -> if (y < 0) 0xFFC48C54.toInt() else WOOD
            d < 26.2f -> BARK
            else -> 0
        }
    }
    /** 木牌箭头，按「上」写，转到第 i 个方向 */
    private fun pixelArrow(i: Int, lit: Boolean): Sprite {
        val dots = HashMap<Pair<Int, Int>, Int>()
        SIGN.forEachIndexed { j, row -> row.forEachIndexed { k, ch ->
            val x = k - 5; val y = j - 27
            val at = when (i) { 0 -> x to y; 1 -> -y - 1 to x; 2 -> -x - 1 to -y - 1; else -> y to -x - 1 }
            when (ch) { 'k' -> dots[at] = BARK; 'f' -> dots[at] = if (lit) main else 0xFFF3DDB0.toInt(); 'a' -> dots[at] = if (lit) WHITE else WOOD }
        } }
        val x0 = dots.keys.minOf { it.first }; val y0 = dots.keys.minOf { it.second }
        return pixels(x0, y0, dots.keys.maxOf { it.first } - x0 + 1, dots.keys.maxOf { it.second } - y0 + 1) { x, y -> dots[x to y] ?: 0 }
    }
    private fun pixelKnob(): Sprite {
        val edge = lerp(Color(main), Color.Black, .68f).toArgb(); val hi = light(.4f)
        return pixels(-11, -11, 22, 24) { x, y ->
            val d = hypot(x + .5f, y + .5f)
            when {
                PAW.getOrNull(y + 3)?.getOrNull(x + 5) == 'w' -> 0xFFFFF6DE.toInt()
                d < 8.2f -> main
                d < 9.3f -> if (x + y < -3) hi else if (x + y > 4) dark else main
                d < 10.3f || hypot(x + .5f, y - 1.5f) < 10.3f -> edge
                else -> 0
            }
        }
    }

    private companion object {
        /** 推到头时圆钮离圆心多远（单位），再远就盖住箭头了 */
        const val TRAVEL = 24
        const val WHITE = -1
        const val PENCIL = 0xFF4A4A55.toInt()
        const val COMIC_INK = 0xFF3A2A2A.toInt()
        const val BISCUIT = 0xFFEFCB97.toInt()
        const val MILK = 0xFFFFF4DF.toInt()
        const val BARK = 0xFF3B2115.toInt()
        const val WOOD = 0xFF7A4A28.toInt()
        val SIGN = listOf(".kkkkkkkk.", "kffffffffk", "kfffaafffk", "kffaaaaffk", "kfaaaaaafk", "kffffffffk", ".kkkkkkkk.")
        val PAW = listOf("..ww..ww..", "..ww..ww..", "ww..ww..ww", "ww.wwww.ww", "..wwwwww..", "..wwwwww..", "..ww..ww..")
    }
}
