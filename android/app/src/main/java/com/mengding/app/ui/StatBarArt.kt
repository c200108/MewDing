package com.mengding.app.ui

import android.graphics.BitmapShader
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.ui.draw.CacheDrawScope
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.vector.PathParser
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 体力 / 饱食 / 水分条的四种画法。高度是 12 格（漫画下面多一格投影），一格 = 高度 / 12，宽有多少格看实际宽度。
 * 不动的部分（槽、颜色、描边、反光）按尺寸和数值先画成两张小图；会流动的花纹是一小块循环贴图，
 * 每帧只挪一下贴图的位置，不重新算图形。
 */
internal object StatBarArt {
    const val LAP = 168_000          // 四种花纹的周期都能整除它，时钟绕回来时花纹不跳

    /** 花纹几毫秒走完几格 */
    fun period(k: MdKind): Pair<Float, Int> = when (k) { MdKind.LINE -> 3.6f to 1600; MdKind.CREAM -> 28f to 7000; MdKind.COMIC -> 13f to 1500; MdKind.PIXEL -> 0f to 2400 }

    /** 花纹此刻往右挪了几格；dir < 0 往左 */
    fun shift(k: MdKind, ms: Float, dir: Int): Float = period(k).let { (step, ms0) -> dir * step * (ms % ms0) / ms0 }

    /** 像素：第 i 格此刻多亮（0..0.6），一格接一格亮过去；涨的时候往右，掉的时候往左 */
    fun spark(i: Int, lit: Int, ms: Float, dir: Int): Float {
        val wait = (if (dir > 0) i else lit - 1 - i) * 120f
        val t = ((ms - wait) % 2400 + 2400) % 2400 / 2400f
        return .6f * when { t < .1f -> 0f; t < .15f -> (t - .1f) / .05f; t < .22f -> (.22f - t) / .07f; else -> 0f }
    }

    /** 像素：12 格里亮几格。只要还有就至少亮一格 */
    fun cells(value: Float): Int = if (value <= 0f) 0 else (value / 100 * 12).roundToInt().coerceIn(1, 12)

    class Look(val fill: Color, val ink: Color, val track: Color, val groove: Color)
}

private fun path(d: String): Path = PathParser().parsePathString(d).toPath()

private fun CacheDrawScope.picture(w: Int, h: Int, draw: DrawScope.() -> Unit): ImageBitmap = ImageBitmap(w.coerceAtLeast(1), h.coerceAtLeast(1)).also {
    CanvasDrawScope().draw(this, layoutDirection, Canvas(it), Size(it.width.toFloat(), it.height.toFloat()), draw)
}

/** 返回每帧要画的东西。ms：现在的时钟；dir：0 不动，1 在涨，-1 在掉 */
internal fun CacheDrawScope.statBar(k: MdKind, value: Float, look: StatBarArt.Look, dir: Int): DrawScope.(Float) -> Unit {
    val comic = k == MdKind.COMIC
    val pixel = k == MdKind.PIXEL
    val iw = ceil(size.width).toInt(); val ih = ceil(size.height).toInt()
    // 像素一格必须是整数个屏幕像素，不然边会糊
    val u = (size.height / if (comic) 13f else 12f).let { if (pixel) it.toInt().coerceAtLeast(1).toFloat() else it }
    val cols = size.width / u - if (comic) 2.6f else 0f
    val f = (value / 100f).coerceIn(0f, 1f)
    val deep = lerp(look.fill, Color.Black, .24f)
    if (pixel) return pixelBar(iw, ih, u, cols.toInt(), value, look, deep, dir)

    val w = if (f == 0f) 0f else (cols * f).coerceAtLeast(if (comic) 12f else 6f).coerceAtMost(cols)
    val e = cols - 5
    // 涂颜色的那一块
    val body: Path = when (k) {
        MdKind.LINE -> path("M4 1.2H${w - 3}q3 .3 3 4.8t-3 4.9H4Q1.2 10.5 1.2 6T4 1.2Z")
        MdKind.CREAM -> Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(0f, .5f, w, 11.5f, CornerRadius(5.5f))) }
        else -> if (w > cols - 6) path("M4 1H${cols - 1}l-3 10H1Z") else path("M4 1H${w}l-2.5 3 3 1.5-4 5.5H1Z")
    }
    val below = picture(iw, ih) { scale(u, u, Offset.Zero) {
        when (k) {
            MdKind.LINE -> {
                drawPath(path(outline(cols, e)), look.track)
                if (w > 0f) clipPath(body) { drawRect(look.fill, size = Size(w, 12f), alpha = .32f) }
            }
            MdKind.CREAM -> {
                drawRoundRect(look.track, Offset(0f, .5f), Size(cols, 11f), CornerRadius(5.5f))
                drawPath(path("M1 5.5A5 5 0 0 1 6 1H${cols - 6}a5 5 0 0 1 5 4.5A5.5 4 0 0 0 ${cols - 6} 3H6a5.5 4 0 0 0-5 2.5Z"), look.groove)
                if (w > 0f) drawPath(body, Brush.verticalGradient(0f to lerp(look.fill, Color.White, .2f), .55f to look.fill, 1f to deep, startY = .5f, endY = 11.5f))
            }
            else -> {
                drawPath(path("M6 2.6H${cols + 1.5f}L${cols - 2} 13H2.5Z"), look.ink)
                drawPath(path("M4 1H${cols - 1}l-3 10H1Z"), look.track)
                if (w > 0f) clipPath(body) {
                    drawRect(look.fill, size = Size(w + 1, 12f))
                    var y = 7.7f; while (y < 12f) { var x = 1.2f; while (x < w) { drawCircle(deep, .95f, Offset(x, y), alpha = .8f); x += 3.2f }; y += 3.2f }
                }
            }
        }
    } }
    // 循环花纹：横着刚好一个周期，左右两边接得上
    val (step, _) = StatBarArt.period(k)
    val tile = picture(ceil(step * u).toInt(), ih) { scale(size.width / step, u, Offset.Zero) {
        for (n in -2..3) when (k) {
            MdKind.LINE -> drawPath(path("M${n * step} 11.5q2.5-5 5.5-11"), look.fill, style = Stroke(1.7f, cap = StrokeCap.Round))
            MdKind.CREAM -> for (j in 0..1) drawCircle(Color.White, 1.1f + ((n + j + 6) % 3) * .35f, Offset(n * step + j * 14 + 4, if (j == 0) 5.5f else 8f), alpha = .55f)
            else -> drawPath(path("M${n * step} 11l5-10h4.5l-5 10Z"), Color.White, alpha = .5f)
        }
    } }
    val above = picture(iw, ih) { scale(u, u, Offset.Zero) {
        when (k) {
            MdKind.LINE -> {
                drawPath(path(outline(cols, e)), look.ink, style = Stroke(1f))
                if (w > 0f && w < cols - 3) drawPath(path("M${w} 1.5q.8 4.5-.1 9"), look.ink, style = Stroke(1f))
            }
            MdKind.CREAM -> if (w > 14f) {
                drawLine(Color.White, Offset(5.5f, 3.4f), Offset(w - 8, 3.4f), 2f, StrokeCap.Round, alpha = .75f)
                drawCircle(Color.White, 1f, Offset(w - 4.5f, 3.6f), alpha = .85f)
            }
            else -> {
                if (w > 0f) drawPath(body, look.ink, style = Stroke(1.3f, join = StrokeJoin.Round))
                drawPath(path("M4 1H${cols - 1}l-3 10H1Z"), look.ink, style = Stroke(1.9f, join = StrokeJoin.Round))
            }
        }
    } }
    val area = android.graphics.Path(body.asAndroidPath()).apply { transform(Matrix().apply { setScale(u, u) }) }
    val shader = BitmapShader(tile.asAndroidBitmap(), Shader.TileMode.REPEAT, Shader.TileMode.CLAMP)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).also { it.shader = shader }
    val at = Matrix()
    val lap = tile.width.toFloat()
    return { ms ->
        drawImage(below)
        if (w > 0f) {
            at.setTranslate(StatBarArt.shift(k, ms, dir) / step * lap, 0f); shader.setLocalMatrix(at); paint.shader = shader
            drawIntoCanvas { it.nativeCanvas.drawPath(area, paint) }
        }
        drawImage(above)
    }
}

/** 线条风的手画外框 */
private fun outline(cols: Float, e: Float) =
    "M5 .9Q${cols * .4f} .2 $e .8q4.3 .4 4.3 5.1T$e 11.2Q${cols / 2} 11.7 5 11.1 .7 10.7 .8 6T5 .9Z"

/** 像素：木框里 12 格能量 */
private fun CacheDrawScope.pixelBar(iw: Int, ih: Int, u: Float, cols: Int, value: Float, look: StatBarArt.Look, deep: Color, dir: Int): DrawScope.(Float) -> Unit {
    val lit = StatBarArt.cells(value)
    val inner = cols - 8
    // 12 格平分里面的宽度，每格之间空一格；都落在整格上
    fun left(i: Int) = 4 + (inner + 1) * i / 12
    val pic = picture(iw, ih) { scale(u, u, Offset.Zero) {
        fun box(c: Color, x: Int, y: Int, w: Int, h: Int) = drawRect(c, Offset(x.toFloat(), y.toFloat()), Size(w.toFloat(), h.toFloat()))
        val n = cols
        box(look.ink, 2, 0, n - 4, 12); box(look.ink, 1, 1, n - 2, 10); box(look.ink, 0, 2, n, 8)
        box(look.track, 2, 1, n - 4, 10); box(look.track, 1, 2, n - 2, 8); box(lerp(look.track, Color.White, .3f), 2, 1, n - 4, 1)
        box(look.groove, 3, 2, n - 6, 8)
        for (i in 0 until 12) {
            val x = left(i); val w = left(i + 1) - x - 1
            if (i < lit) { box(look.fill, x, 3, w, 6); box(lerp(look.fill, Color.White, .5f), x, 3, w, 2); box(deep, x, 8, w, 1) }
            else box(Color(0xFF33251F), x, 3, w, 6)
        }
    } }
    return { ms ->
        drawImage(pic)
        if (dir != 0) for (i in 0 until lit) {
            val a = StatBarArt.spark(i, lit, ms, dir)
            if (a > .02f) drawRect(Color.White, Offset(left(i) * u, 3 * u), Size((left(i + 1) - left(i) - 1) * u, 6 * u), alpha = a)
        }
    }
}
