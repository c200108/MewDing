package com.mengding.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp

/**
 * 奶油气泡、漫画贴纸、清新线条三种风格的图标（像素风的在 PixelArt.kt）。
 * 每个图标是 48×48 画布上的几层矢量，颜色写成一个字符，画的时候按「风格 + 界面主题 + 深浅色」查调色板，
 * 所以五套主题共用同一套画法，只换主题色。三种风格同一件东西各画各的：
 *   奶油：没有描边，胖胖的软糖块，右下一圈暗边、左上一点高光
 *   漫画：粗墨线 + 平涂 + 网点，外面一圈白色裁边，像从贴纸纸上撕下来的
 *   线条：炭灰细线，线头故意断开一点，主题色块往右下错开一点，像套色没对准的印刷
 */
internal class VLayer(
    val d: String, val color: Char, val stroke: Float = 0f, val alpha: Float = 1f,
    /** 只留下 d 减去「d 平移 cut」的那一圈：用来画暗边、亮边 */
    private val cut: Offset? = null,
    /** 只留下落在 clip 里面的部分 */
    private val clip: String? = null,
    private val rot: Triple<Float, Float, Float>? = null,
) {
    val path: Path by lazy {
        var p = parse(d)
        cut?.let { c ->
            val moved = Path().apply { addPath(parse(d), c) }
            p = Path().apply { op(p, moved, PathOperation.Difference) }
        }
        clip?.let { c -> p = Path().apply { op(p, parse(c), PathOperation.Intersect) } }
        rot?.let { (deg, x, y) ->
            val m = Matrix(); m.translate(x, y); m.rotateZ(deg); m.translate(-x, -y)
            p.transform(m)
        }
        p
    }
    fun rotated(deg: Float, x: Float, y: Float) = VLayer(d, color, stroke, alpha, cut, clip, Triple(deg, x, y))
    private fun parse(s: String) = PathParser().parsePathString(s).toPath()
}

internal class VArt(vararg parts: Any) {
    @Suppress("UNCHECKED_CAST")
    val layers: List<VLayer> = parts.flatMap { if (it is VLayer) listOf(it) else it as List<VLayer> }
}

/** 同一件东西在三种风格里的画法 */
internal class StyleIcon(val cream: VArt, val comic: VArt, val line: VArt) {
    fun of(k: MdKind) = when (k) { MdKind.COMIC -> comic; MdKind.LINE -> line; else -> cream }
}

// ---------------- 画图小工具 ----------------

private fun n(v: Float) = ((v * 100).toInt() / 100f).toString()
private fun fil(c: Char, d: String, a: Float = 1f) = VLayer(d, c, alpha = a)
private fun lin(c: Char, w: Float, d: String, a: Float = 1f) = VLayer(d, c, stroke = w, alpha = a)
private fun rim(c: Char, d: String, dx: Float = -2.6f, dy: Float = -3f, a: Float = 1f) = VLayer(d, c, cut = Offset(dx, dy), alpha = a)
private fun ins(c: Char, d: String, clip: String, a: Float = 1f) = VLayer(d, c, clip = clip, alpha = a)
private fun rot(deg: Float, x: Float, y: Float, vararg l: VLayer) = l.map { it.rotated(deg, x, y) }
private fun el(x: Float, y: Float, rx: Float, ry: Float = rx) =
    "M${n(x - rx)} ${n(y)}A${n(rx)} ${n(ry)} 0 1 0 ${n(x + rx)} ${n(y)}A${n(rx)} ${n(ry)} 0 1 0 ${n(x - rx)} ${n(y)}Z"
private fun rr(x: Float, y: Float, w: Float, h: Float, r: Float) =
    "M${n(x + r)} ${n(y)}H${n(x + w - r)}A${n(r)} ${n(r)} 0 0 1 ${n(x + w)} ${n(y + r)}V${n(y + h - r)}A${n(r)} ${n(r)} 0 0 1 ${n(x + w - r)} ${n(y + h)}" +
        "H${n(x + r)}A${n(r)} ${n(r)} 0 0 1 ${n(x)} ${n(y + h - r)}V${n(y + r)}A${n(r)} ${n(r)} 0 0 1 ${n(x + r)} ${n(y)}Z"
private fun paw(x: Float, y: Float, s: Float): String {
    fun p(a: Float, b: Float) = "${n(x + a * s)} ${n(y + b * s)}"
    return "M${p(0f, -1.6f)}C${p(3f, -1.6f)} ${p(6f, 1.6f)} ${p(6f, 4.2f)}C${p(6f, 6.4f)} ${p(4.1f, 7.1f)} ${p(2.4f, 6.6f)}" +
        "C${p(1.5f, 6.3f)} ${p(.8f, 6.1f)} ${p(0f, 6.1f)}C${p(-.8f, 6.1f)} ${p(-1.5f, 6.3f)} ${p(-2.4f, 6.6f)}" +
        "C${p(-4.1f, 7.1f)} ${p(-6f, 6.4f)} ${p(-6f, 4.2f)}C${p(-6f, 1.6f)} ${p(-3f, -1.6f)} ${p(0f, -1.6f)}Z" +
        el(x - 6.5f * s, y - 1.4f * s, 1.9f * s, 2.4f * s) + el(x - 2.5f * s, y - 5f * s, 2f * s, 2.7f * s) +
        el(x + 2.5f * s, y - 5f * s, 2f * s, 2.7f * s) + el(x + 6.5f * s, y - 1.4f * s, 1.9f * s, 2.4f * s)
}
private fun heart(x: Float, y: Float, s: Float): String {
    fun p(a: Float, b: Float) = "${n(x + a * s)} ${n(y + b * s)}"
    return "M${p(0f, 10f)}C${p(-6f, 5.6f)} ${p(-10f, 1.6f)} ${p(-10f, -3.2f)}C${p(-10f, -6.6f)} ${p(-7.5f, -9f)} ${p(-4.7f, -9f)}" +
        "C${p(-2.7f, -9f)} ${p(-.9f, -7.8f)} ${p(0f, -5.8f)}C${p(.9f, -7.8f)} ${p(2.7f, -9f)} ${p(4.7f, -9f)}" +
        "C${p(7.5f, -9f)} ${p(10f, -6.6f)} ${p(10f, -3.2f)}C${p(10f, 1.6f)} ${p(6f, 5.6f)} ${p(0f, 10f)}Z"
}
/** 圆头五角星 */
private fun star(x: Float, y: Float, r: Float, inner: Float = 0.52f): String {
    val sb = StringBuilder()
    for (i in 0 until 10) {
        val a = Math.PI * i / 5 - Math.PI / 2; val q = if (i % 2 == 0) r else r * inner
        sb.append(if (i == 0) "M" else "L").append(n(x + (q * Math.cos(a)).toFloat())).append(' ').append(n(y + (q * Math.sin(a)).toFloat()))
    }
    return sb.append('Z').toString()
}
/** 四角闪光 */
private fun spark(x: Float, y: Float, r: Float) =
    "M${n(x)} ${n(y - r)}Q${n(x + r * .16f)} ${n(y - r * .16f)} ${n(x + r)} ${n(y)}Q${n(x + r * .16f)} ${n(y + r * .16f)} ${n(x)} ${n(y + r)}" +
        "Q${n(x - r * .16f)} ${n(y + r * .16f)} ${n(x - r)} ${n(y)}Q${n(x - r * .16f)} ${n(y - r * .16f)} ${n(x)} ${n(y - r)}Z"
/** 网点：从左上到右下越来越大 */
private fun dots(x0: Float, y0: Float, x1: Float, y1: Float, step: Float = 3f, r0: Float = .3f, r1: Float = 1.25f): String {
    val sb = StringBuilder(); var row = 0; var y = y0
    while (y <= y1) {
        var x = x0 + if (row % 2 == 0) 0f else step / 2
        while (x <= x1) {
            val f = ((x - x0) / (x1 - x0) + (y - y0) / (y1 - y0)) / 2
            val r = r0 + (r1 - r0) * f
            if (r > .35f) sb.append(el(x, y, r))
            x += step
        }
        y += step * .87f; row++
    }
    return sb.toString()
}

// ---------------- 轮廓（三种风格共用的大形，细节各画各的） ----------------

private const val BAG = "M12.4 17H35.6C37.4 17 38.8 18.2 39 20L41 36.6C41.4 40 39.2 42 36 42H12C8.8 42 6.6 40 7 36.6L9 20C9.2 18.2 10.6 17 12.4 17Z"
private const val CAT = "M9.6 15.6C9.2 9.6 11.6 7 15 9.4L20.2 13.2C22.6 12.6 25.4 12.6 27.8 13.2L33 9.4C36.4 7 38.8 9.6 38.4 15.6L38.8 21.4C41 25 41.4 28.6 40.4 32C38.4 38.6 32 42 24 42C16 42 9.6 38.6 7.6 32C6.6 28.6 7 25 9.2 21.4Z"
private const val EARS_IN = "M12.4 16.4C12.2 12.8 13.2 11.6 15 12.9L18.2 15.2C15.8 16.2 14 17.4 12.7 19ZM35.6 16.4C35.8 12.8 34.8 11.6 33 12.9L29.8 15.2C32.2 16.2 34 17.4 35.3 19Z"
private const val PAD = "M15.5 13.5H32.5C40 13.5 43 19 44.6 27.6C46 35 44.4 39 40.4 39C37.2 39 35.4 36.8 33.6 34.2C32.6 32.8 31.6 32.2 30 32.2H18C16.4 32.2 15.4 32.8 14.4 34.2C12.6 36.8 10.8 39 7.6 39C3.6 39 2 35 3.4 27.6C5 19 8 13.5 15.5 13.5Z"
private const val ROOF = "M21.2 6.6C22.8 5.2 25.2 5.2 26.8 6.6L43 20.4C45.6 22.6 44.2 26.4 41 26.4H7C3.8 26.4 2.4 22.6 5 20.4Z"
private const val DROP = "M24 4.6C25 4.6 25.8 5.2 26.6 6.4C32.4 14.6 38.4 21.4 38.4 29.2C38.4 37 32 43.2 24 43.2C16 43.2 9.6 37 9.6 29.2C9.6 21.4 15.6 14.6 21.4 6.4C22.2 5.2 23 4.6 24 4.6Z"
private const val BOWL = "M6.6 23H41.4C43 23 44 24.2 43.7 25.8C42.2 34 36.4 40.4 28 40.4H20C11.6 40.4 5.8 34 4.3 25.8C4 24.2 5 23 6.6 23Z"
private const val RICE = "M8.6 24C7.6 18.6 11 15.6 14.6 15.8C16 11.4 20.4 9.6 24 10.6C28 9 33 11.4 33.8 15.6C38 15.6 40.6 19 39.4 24Z"
private const val MOON = "M27.6 7C16.4 5.4 6.2 13.8 6.2 25C6.2 35 14.2 42.4 24 42.4C32 42.4 38.8 37.6 41.4 30.8C42 29.2 40.8 28.2 39.4 28.8C37.6 29.6 35.6 30 33.6 29.8C25.8 29.4 20.6 23 21.2 16C21.4 13.4 23.4 11.2 27.4 9.8C29.2 9.2 29.2 7.2 27.6 7Z"
private const val BELL = "M24 7.4C16.6 7.4 12.6 13 12.6 20C12.6 27 9.4 29.8 7.6 32.6C6.4 34.6 7.4 36.6 9.8 36.6H38.2C40.6 36.6 41.6 34.6 40.4 32.6C38.6 29.8 35.4 27 35.4 20C35.4 13 31.4 7.4 24 7.4Z"
private const val HORN = "M8.2 17.4H14L21.6 10.8C23.8 8.8 26.6 10 26.6 13V35C26.6 38 23.8 39.2 21.6 37.2L14 30.6H8.2C6.4 30.6 5 29.2 5 27.4V20.6C5 18.8 6.4 17.4 8.2 17.4Z"
private const val PIN = "M24 4C15.4 4 8.8 10.6 8.8 19C8.8 28.4 17.4 36.6 21.6 42C23 43.8 25 43.8 26.4 42C30.6 36.6 39.2 28.4 39.2 19C39.2 10.6 32.6 4 24 4Z"
private const val CUP = "M12.4 16H35.6L33.4 39C33.1 41.6 31.2 43.2 28.8 43.2H19.2C16.8 43.2 14.9 41.6 14.6 39Z"
private const val SHIRT = "M17.4 8C19 11 21 12.2 24 12.2C27 12.2 29 11 30.6 8L40.8 13C42.6 14 43.2 15.8 42.4 17.6L39.8 23.4C39 25 37.2 25.6 35.6 24.8L34.6 24.4V37.6C34.6 40 33 41.6 30.6 41.6H17.4C15 41.6 13.4 40 13.4 37.6V24.4L12.4 24.8C10.8 25.6 9 25 8.2 23.4L5.6 17.6C4.8 15.8 5.4 14 7.2 13Z"
private const val SOIL = "M4.6 38C8 34.6 15 33.4 24 33.4C33 33.4 40 34.6 43.4 38C45.2 40.8 43.4 43.4 40 43.4H8C4.6 43.4 2.8 40.8 4.6 38Z"
private const val CARROT = "M12.6 38C10.4 25.6 13.6 16.8 24 16.8C34.4 16.8 37.6 25.6 35.4 38Z"
private const val LEAF_M = "M24 19C17.8 14.2 17.8 7.4 24 2.8C30.2 7.4 30.2 14.2 24 19Z"
private const val LEAF_L = "M23.4 19.4C14.2 20.4 8.4 15.8 7.6 7.4C16.2 6.8 22.6 11 23.4 19.4Z"
private const val LEAF_R = "M24.6 19.4C33.8 20.4 39.6 15.8 40.4 7.4C31.8 6.8 25.4 11 24.6 19.4Z"
private val HEART by lazy { heart(24f, 25f, 1.78f) }
private val STAR by lazy { star(24f, 25.6f, 17f, .56f) }
private val CAL = rr(7f, 10f, 34f, 32f, 9f)
private val CAL_C = rr(7f, 10f, 34f, 31f, 6f)
private val SHEET = rr(8f, 5f, 28f, 37f, 6f)
private val WALL = "M10 22H38V37C38 40 36 42 33 42H15C12 42 10 40 10 37Z"
private val DOOR = "M19 42V34.4C19 31.4 21.2 29.4 24 29.4C26.8 29.4 29 31.4 29 34.4V42Z"
private const val SMILE = "M20.8 30.6C21.6 32.6 23.4 32.6 24 31C24.6 32.6 26.4 32.6 27.2 30.6"

/** 铅笔：竖着画好再转 40° */
private fun pencil(style: Char): List<VLayer> {
    val shaft = "M29 17H37V34L33 41L29 34Z"; val tip = "M29 34H37L33 41Z"
    return when (style) {
        'c' -> rot(38f, 33f, 29f, fil('y', rr(29f, 13.6f, 8f, 22f, 2f)), fil('Y', "M34.4 15H37V34.6H34.4Z"), fil('p', rr(29f, 10.6f, 8f, 6f, 2.6f)), fil('w', "M29 15.6H37V18H29Z", .9f),
            fil('c', tip), fil('B', "M31.4 38.2H34.6L33 41.4Z"))
        'm' -> rot(38f, 33f, 29f, fil('r', rr(29f, 11.6f, 8f, 8f, 2.4f)), fil('y', shaft), fil('c', tip), fil('k', "M31.4 38.2H34.6L33 41Z"),
            lin('k', 2.4f, rr(29f, 11.6f, 8f, 8f, 2.4f)), lin('k', 2.4f, shaft), lin('k', 2f, "M29 34H37"))
        else -> rot(38f, 33f, 29f, fil('w', "M29.6 13H36.4V34L33 41L29.6 34Z"), lin('k', 1.9f, "M29.4 30V14.4C29.4 13 30.2 12.4 31.4 12.4H34.6C35.8 12.4 36.6 13 36.6 14.4V34L33 41L29.4 34.6"), lin('k', 1.7f, "M29.6 18H36.4"))
    }
}

private fun lineEye(x: Float) = "M${n(x)} 25.4V26.6"

internal object StyleIcons {
    /** 底栏 今日 */
    val Today = StyleIcon(
        VArt(fil('c', CAL), rim('C', CAL), ins('t', "M0 0H48V20.6H0Z", CAL), ins('T', "M0 18.4H48V20.6H0Z", CAL, .55f),
            fil('Y', rr(13.6f, 5.4f, 5f, 10f, 2.5f)), fil('Y', rr(29.4f, 5.4f, 5f, 10f, 2.5f)), fil('y', rr(13.6f, 5.4f, 3.4f, 9f, 1.7f)), fil('y', rr(29.4f, 5.4f, 3.4f, 9f, 1.7f)),
            fil('p', paw(24f, 30.6f, .92f)), lin('w', 1.8f, "M10.4 16.4C10.6 14.6 11.4 13.6 12 13.2", .85f)),
        VArt(fil('w', CAL_C), ins('t', "M0 0H48V20H0Z", CAL_C), ins('T', dots(20f, 11f, 42f, 20f, 2.8f, .2f, 1.1f), "M7 10H41V20H7Z"), ins('C', dots(20f, 24f, 41f, 41f, 3f), CAL_C),
            lin('k', 2.7f, CAL_C), lin('k', 2.4f, "M7 20H41"), fil('w', rr(13.4f, 5.4f, 5f, 9.4f, 2.5f)), lin('k', 2.3f, rr(13.4f, 5.4f, 5f, 9.4f, 2.5f)),
            fil('w', rr(29.6f, 5.4f, 5f, 9.4f, 2.5f)), lin('k', 2.3f, rr(29.6f, 5.4f, 5f, 9.4f, 2.5f)), fil('r', heart(24f, 30.6f, .72f)), lin('k', 2.2f, heart(24f, 30.6f, .72f))),
        VArt(fil('h', rr(10f, 14f, 34f, 30.4f, 5f)), lin('k', 1.9f, "M41 27V15.6C41 12.6 39.4 11 36.4 11H11.6C8.6 11 7 12.6 7 15.6V36.4C7 39.4 8.6 41 11.6 41H36.4C39.4 41 41 39.4 41 36.4V33"),
            lin('k', 1.9f, "M7.4 20H33M36.6 20H40.6"), lin('k', 1.9f, "M16 7V14.4M32 7V14.4"), lin('k', 1.7f, "M18.6 30.6L22.6 34.4L30 26.4")),
    )
    /** 底栏 经期 */
    val Period = StyleIcon(
        VArt(fil('p', heart(24f, 24.6f, 1.86f)), rim('P', heart(24f, 24.6f, 1.86f)), fil('w', "M24 17.4C27 21.4 29.4 24 29.4 27A5.4 5.4 0 0 1 18.6 27C18.6 24 21 21.4 24 17.4Z", .92f),
            lin('w', 2.4f, "M10 17.4C10.4 14.8 11.8 13 14 12.2", .85f)),
        VArt(fil('p', heart(24f, 24.6f, 1.82f)), ins('P', dots(18f, 16f, 42f, 42f, 3f, .1f, 1.3f), heart(24f, 24.6f, 1.82f)), lin('k', 2.7f, heart(24f, 24.6f, 1.82f)),
            fil('w', "M24 17C27 21 29.4 23.8 29.4 26.8A5.4 5.4 0 0 1 18.6 26.8C18.6 23.8 21 21 24 17Z"), lin('k', 2.2f, "M24 17C27 21 29.4 23.8 29.4 26.8A5.4 5.4 0 0 1 18.6 26.8C18.6 23.8 21 21 24 17Z"),
            lin('w', 2.4f, "M10.6 18C11 15.4 12.4 13.6 14.4 12.8")),
        VArt(fil('q', heart(26.4f, 27f, 1.78f)), lin('k', 1.9f, "M36.6 32.4C33 36.4 28.8 39.8 24 43C13 35.4 5.6 28.4 5.6 18.8C5.6 12.6 10.2 8.2 15.4 8.2C19 8.2 22.4 10.4 24 14C25.6 10.4 29 8.2 32.6 8.2C37.8 8.2 42.4 12.6 42.4 18.8C42.4 22.4 41.2 25.8 39.2 28.8"),
            lin('k', 1.7f, "M11.4 18.6C11.4 16 12.8 14.2 15 13.6")),
    )
    /** 底栏 商店 */
    val Shop = StyleIcon(
        VArt(lin('b', 3.6f, "M16.6 21V14.6C16.6 10.4 19.8 7.4 24 7.4C28.2 7.4 31.4 10.4 31.4 14.6V21"), fil('y', BAG), rim('Y', BAG), fil('w', paw(24f, 30f, .98f)),
            lin('w', 2f, "M12 24.4L12.6 21.4C12.8 20.6 13.2 20.2 13.8 20", .85f)),
        VArt(lin('k', 5.6f, "M16.8 20V14.4C16.8 10.4 20 7.4 24 7.4C28 7.4 31.2 10.4 31.2 14.4V20"), lin('r', 1.6f, "M16.8 20V14.4C16.8 10.4 20 7.4 24 7.4C28 7.4 31.2 10.4 31.2 14.4V20"),
            fil('y', BAG), ins('Y', dots(18f, 20f, 41f, 42f, 3f, .1f, 1.35f), BAG), lin('k', 2.7f, BAG), fil('k', paw(24f, 30.2f, .92f)), lin('w', 2.2f, "M12.4 25L12.9 21.6")),
        VArt(fil('h', "M17 20H36.6C38.4 20 39.4 20.8 39.6 22.4L41.8 40C42.2 43 40.6 44.8 37.8 44.8H15C12 44.8 10.6 43 11 40L13.2 23.4C13.6 21 14.6 20 17 20Z"), lin('k', 1.9f, "M17 21.4V14.6C17 10.6 20 7.6 24 7.6C28 7.6 31 10.6 31 14.6V21.4"),
            lin('k', 1.9f, "M39.6 28L38.4 19.4C38.2 17.8 37.2 17 35.6 17H12.4C10.8 17 9.8 17.8 9.6 19.4L7.2 37.4C6.8 40.2 8.4 42 11.2 42H36.8C39.6 42 41.2 40.2 40.8 37.4L40.2 33"),
            lin('k', 1.7f, "M18.6 29.4C19.6 33 22 34.8 24 34.8C26 34.8 28.4 33 29.4 29.4")),
    )
    /** 底栏 我的：猫脸 */
    val Me = StyleIcon(
        VArt(fil('o', CAT), rim('O', CAT), fil('q', EARS_IN), fil('O', "M22.6 13H25.4V18.4C25.4 20 22.6 20 22.6 18.4ZM17.6 14.4L20 14.2L20.4 17.6C20.4 18.8 18.8 19 18.4 17.8ZM30.4 14.4L28 14.2L27.6 17.6C27.6 18.8 29.2 19 29.6 17.8Z", .9f),
            fil('c', el(24f, 32.4f, 7.4f, 5.4f)), fil('B', el(16.4f, 26f, 2.2f, 2.7f)), fil('B', el(31.6f, 26f, 2.2f, 2.7f)), fil('w', el(17.1f, 25f, .8f)), fil('w', el(32.3f, 25f, .8f)),
            fil('P', el(24f, 29.4f, 1.8f, 1.3f)), lin('B', 1.5f, SMILE), fil('p', el(11.8f, 31f, 2.6f, 1.7f), .8f), fil('p', el(36.2f, 31f, 2.6f, 1.7f), .8f)),
        VArt(fil('o', CAT), fil('q', EARS_IN), fil('c', el(24f, 32.6f, 7.4f, 5.2f)), ins('O', dots(22f, 22f, 42f, 42f, 3f, .1f, 1.2f), CAT), fil('k', "M22.8 13H25.2V18.6H22.8ZM17.8 14H20L20.2 17.8H18.4ZM30.2 14H28L27.8 17.8H29.6Z"),
            lin('k', 2.7f, CAT), fil('k', el(16.4f, 26f, 2.3f, 2.9f)), fil('k', el(31.6f, 26f, 2.3f, 2.9f)), fil('w', el(17.2f, 24.9f, .9f)), fil('w', el(32.4f, 24.9f, .9f)),
            fil('k', el(24f, 29.3f, 1.9f, 1.4f)), lin('k', 1.9f, SMILE), fil('p', el(11.8f, 31.4f, 2.6f, 1.7f)), fil('p', el(36.2f, 31.4f, 2.6f, 1.7f))),
        VArt(fil('h', "M12 17C11.6 11 14 9.4 17 11.6L22 15.4C24.8 14.8 27.6 14.8 30.4 15.4L35.4 11.6C38.4 9.4 40.8 11 40.4 17L41 23.4C43 27 43.4 30.6 42.4 34C40.6 40.4 34 44 26.4 44C18.6 44 12 40.4 10.2 34C9.2 30.6 9.6 27 11.6 23.4Z"),
            lin('k', 1.9f, "M36.6 37.6C33.6 40.6 29 42 24 42C16 42 9.6 38.6 7.6 32C6.6 28.6 7 25 9.2 21.4L9.6 15.6C9.2 9.6 11.6 7 15 9.4L20.2 13.2C22.6 12.6 25.4 12.6 27.8 13.2L33 9.4C36.4 7 38.8 9.6 38.4 15.6L38.8 21.4C41 25 41.4 28.6 40.4 32"),
            lin('k', 2.4f, lineEye(17f) + lineEye(31f)), lin('k', 1.7f, SMILE), lin('k', 1.5f, "M4 27.4L9.4 28.4M4.6 32.6L9.6 31.8M44 27.4L38.6 28.4M43.4 32.6L38.4 31.8")),
    )
    /** 便签 */
    val Notes = StyleIcon(
        VArt(rot(-6f, 22f, 24f, fil('c', SHEET), rim('C', SHEET), fil('t', rr(13.4f, 13f, 13f, 3f, 1.5f)), fil('C', rr(13.4f, 20f, 17f, 2.8f, 1.4f)), fil('C', rr(13.4f, 26.4f, 14f, 2.8f, 1.4f)), fil('C', rr(13.4f, 32.8f, 9f, 2.8f, 1.4f))),
            pencil('c')),
        VArt(rot(-6f, 22f, 24f, fil('w', SHEET), ins('C', dots(12f, 18f, 36f, 42f, 3f, .1f, 1.2f), SHEET), lin('k', 2.7f, SHEET), lin('k', 2.2f, "M14 14H26M14 21H30M14 28H24")), pencil('m')),
        VArt(rot(-5f, 22f, 24f, fil('h', rr(11.4f, 8f, 27f, 36f, 4f)), lin('k', 1.9f, "M36 20V10C36 7 34.4 5.4 31.4 5.4H12.6C9.6 5.4 8 7 8 10V37C8 40 9.6 41.6 12.6 41.6H26"), lin('k', 1.7f, "M14 14H25M14 21H29M14 28H22")), pencil('l')),
    )
    /** 解压游戏 */
    val Games = StyleIcon(
        VArt(fil('t', PAD), rim('T', PAD), fil('w', "M13.4 18.6H17.8V22.2H21.4V26.6H17.8V30.2H13.4V26.6H9.8V22.2H13.4Z"), fil('p', el(33f, 19.8f, 2.4f)), fil('y', el(37.4f, 24.2f, 2.4f)), fil('w', el(28.6f, 24.2f, 2.4f), .92f), fil('u', el(33f, 28.6f, 2.4f)),
            lin('w', 2.2f, "M8.4 21.6C9.2 19 10.4 17.2 12.6 16.8", .8f)),
        VArt(fil('t', PAD), ins('T', dots(16f, 18f, 46f, 39f, 3f, .1f, 1.35f), PAD), lin('k', 2.7f, PAD), fil('w', "M13.4 18.4H17.8V22H21.4V26.4H17.8V30H13.4V26.4H9.8V22H13.4Z"), lin('k', 2f, "M13.4 18.4H17.8V22H21.4V26.4H17.8V30H13.4V26.4H9.8V22H13.4Z"),
            fil('y', el(33f, 20f, 2.9f)), lin('k', 1.9f, el(33f, 20f, 2.9f)), fil('r', el(37f, 26.6f, 2.9f)), lin('k', 1.9f, el(37f, 26.6f, 2.9f)), fil('w', el(28.8f, 26.6f, 2.9f)), lin('k', 1.9f, el(28.8f, 26.6f, 2.9f)),
            lin('w', 2.2f, "M7.8 21.4C8.6 19 9.8 17.4 11.6 16.9")),
        VArt(fil('h', "M18 16H35C42.4 16 45.4 21.4 47 30C48.4 37.4 46.8 41.4 42.8 41.4C39.6 41.4 37.8 39.2 36 36.6C35 35.2 34 34.6 32.4 34.6H20.4C18.8 34.6 17.8 35.2 16.8 36.6C15 39.2 13.2 41.4 10 41.4C6 41.4 4.4 37.4 5.8 30C7.4 21.4 10.6 16 18 16Z"),
            lin('k', 1.9f, "M20.4 13.5H32.5C40 13.5 43 19 44.6 27.6C46 35 44.4 39 40.4 39C37.2 39 35.4 36.8 33.6 34.2C32.6 32.8 31.6 32.2 30 32.2H18C16.4 32.2 15.4 32.8 14.4 34.2C12.6 36.8 10.8 39 7.6 39C3.6 39 2 35 3.4 27.6C4.8 20 7.4 14.8 13.4 13.8"),
            lin('k', 1.9f, "M15.6 19.4V28M11.3 23.7H19.9"), lin('k', 1.8f, el(33.6f, 20.6f, 1.9f)), lin('k', 1.8f, el(33.6f, 27.2f, 1.9f)), fil('k', el(29.6f, 23.9f, 1.2f)), fil('k', el(37.8f, 23.9f, 1.2f))),
    )
    /** 宠物部屋 */
    val Room = StyleIcon(
        VArt(fil('c', WALL), rim('C', WALL), fil('b', DOOR), rim('B', DOOR, 2f, 1.6f, .6f), fil('y', el(27f, 36.4f, 1.1f)), fil('p', "M11 15.4L10.4 7.6C10.2 5.6 12 4.8 13.4 6L20 11Z"), fil('p', "M37 15.4L37.6 7.6C37.8 5.6 36 4.8 34.6 6L28 11Z"),
            fil('p', ROOF), rim('P', ROOF), fil('w', paw(24f, 18f, .62f), .95f), lin('w', 2.2f, "M9.6 21.4L14 17.6", .8f)),
        VArt(fil('w', WALL), ins('C', dots(14f, 26f, 38f, 42f, 3f, .1f, 1.3f), WALL), lin('k', 2.7f, WALL), fil('y', DOOR), lin('k', 2.3f, DOOR), fil('k', el(26.4f, 36.6f, 1.1f)),
            fil('r', "M11 15.8L10.4 7.4C10.2 5.4 12 4.6 13.4 5.8L20 11Z"), lin('k', 2.5f, "M11 15.8L10.4 7.4C10.2 5.4 12 4.6 13.4 5.8L20 11Z"), fil('r', "M37 15.8L37.6 7.4C37.8 5.4 36 4.6 34.6 5.8L28 11Z"), lin('k', 2.5f, "M37 15.8L37.6 7.4C37.8 5.4 36 4.6 34.6 5.8L28 11Z"),
            fil('r', ROOF), ins('R', dots(20f, 10f, 44f, 26f, 3f, .1f, 1.2f), ROOF), lin('k', 2.7f, ROOF), fil('w', paw(24f, 18.4f, .6f)), lin('w', 2f, "M9.4 21.8L13.4 18.4")),
        VArt(fil('h', rr(13.4f, 25f, 27.6f, 19.6f, 4f)), lin('k', 1.9f, "M4.4 23.2L21.6 7.8C23.2 6.4 24.8 6.4 26.4 7.8L43.6 23.2"), lin('k', 1.9f, "M10 25V37.4C10 40.4 11.6 42 14.6 42H33.4C36.4 42 38 40.4 38 37.4V28.6"),
            lin('k', 1.9f, "M12.4 15.4V8.4L17.4 11.6M35.6 15.4V8.4L30.6 11.6"), lin('k', 1.8f, "M19.4 41.6V34.6C19.4 31.6 21.4 29.8 24 29.8C26.6 29.8 28.6 31.6 28.6 34.6V41.6"), fil('k', paw(24f, 21.6f, .46f))),
    )
    /** 提醒设置：双铃闹钟 */
    val Remind = StyleIcon(
        VArt(lin('b', 3.6f, "M13.6 39L10.6 43M34.4 39L37.4 43"), fil('y', "M6 17.4C4 12.6 6.6 7 12 6.2C14.8 5.8 17.2 6.8 18.8 8.6Z"), fil('y', "M42 17.4C44 12.6 41.4 7 36 6.2C33.2 5.8 30.8 6.8 29.2 8.6Z"), rim('Y', "M42 17.4C44 12.6 41.4 7 36 6.2C33.2 5.8 30.8 6.8 29.2 8.6Z", -2.4f, -1.6f), lin('b', 3f, "M24 10V6.4"),
            fil('u', el(24f, 25.6f, 17f)), rim('U', el(24f, 25.6f, 17f)), fil('c', el(24f, 25.6f, 12.2f)), lin('B', 2.8f, "M24 18.6V26L29 28.6"), fil('p', el(24f, 25.8f, 1.9f)), lin('w', 2.2f, "M10.6 20.6C11.4 17.8 12.8 15.6 14.8 14", .8f)),
        VArt(lin('k', 4f, "M14 38.6L10.6 43M34 38.6L37.4 43"), fil('y', "M6.4 17.8C4.4 12.8 6.6 7 12 6.4C14.8 6 17.4 7 19 9Z"), lin('k', 2.5f, "M6.4 17.8C4.4 12.8 6.6 7 12 6.4C14.8 6 17.4 7 19 9Z"), fil('y', "M41.6 17.8C43.6 12.8 41.4 7 36 6.4C33.2 6 30.6 7 29 9Z"), lin('k', 2.5f, "M41.6 17.8C43.6 12.8 41.4 7 36 6.4C33.2 6 30.6 7 29 9Z"),
            lin('k', 3f, "M24 9V5.6"), fil('u', el(24f, 25.6f, 16.4f)), ins('U', dots(16f, 18f, 41f, 42f, 3f, .1f, 1.4f), el(24f, 25.6f, 16.4f)), lin('k', 2.7f, el(24f, 25.6f, 16.4f)), fil('w', el(24f, 25.6f, 11.4f)), lin('k', 2.3f, el(24f, 25.6f, 11.4f)), lin('k', 2.6f, "M24 19V26L28.6 28.4")),
        VArt(fil('h', el(26.4f, 28f, 15.4f)), lin('k', 1.9f, "M39.4 21C41 28.4 37.4 36.4 30 39.6C22.6 42.6 13.8 39.6 9.8 32.4C5.8 25 8 16 14.8 11.6C21.4 7.6 29.6 8.8 34.8 14"),
            lin('k', 1.9f, "M7.4 13.4C6.8 10 8.8 7 12 6.6M40.6 13.4C41.2 10 39.2 7 36 6.6"), lin('k', 1.9f, "M13.4 38.6L10.4 42.6M34.6 38.6L37.6 42.6"), lin('k', 1.9f, "M24 17V26L29.6 29.2")),
    )
    /** 喝水 */
    val Water = StyleIcon(
        VArt(fil('u', DROP), rim('U', DROP), lin('w', 3f, "M15.6 30.6C15.8 34 17.8 36.4 20.6 37.4", .85f)),
        VArt(fil('u', DROP), ins('U', dots(16f, 16f, 40f, 43f, 3f, .1f, 1.4f), DROP), lin('k', 2.7f, DROP), lin('w', 2.8f, "M15 30.4C15.2 33.8 17 36.2 19.8 37.4")),
        VArt(fil('i', "M26.4 8.6C32.4 16.8 40 24 40 32A13.6 13.6 0 0 1 12.8 32C12.8 24 20.4 16.8 26.4 8.6Z"), lin('k', 1.9f, "M34.4 19.4C36.8 22.6 38.4 25.8 38.4 29.2C38.4 37 32 43.2 24 43.2C16 43.2 9.6 37 9.6 29.2C9.6 21 17.4 13.8 24 4.8C26.2 8 28.6 11 30.8 14"), lin('k', 1.7f, "M15.6 30.4C16 33.8 18 36 20.8 37")),
    )
    /** 吃饭 / 喂食：一碗米饭 */
    val Meal = StyleIcon(
        VArt(fil('c', RICE), rim('C', RICE, 0f, -2.6f), fil('p', BOWL), rim('P', BOWL), fil('P', rr(16f, 38.6f, 16f, 4.4f, 2.2f)), fil('w', heart(24f, 31.4f, .5f), .95f), lin('w', 2.2f, "M9 28C9.8 30.8 11 32.8 12.8 34.4", .8f), lin('w', 1.8f, "M18 15.6C19 14.4 20.4 13.8 21.8 13.8", .9f)),
        VArt(fil('w', RICE), lin('k', 2.5f, RICE), lin('k', 1.9f, "M18 17.6L19.4 16.6M25.4 15.4L27 15.8M31.4 19.4L32.4 18.4"), fil('p', rr(16.6f, 38f, 14.8f, 5f, 2f)), lin('k', 2.4f, rr(16.6f, 38f, 14.8f, 5f, 2f)), fil('r', BOWL), ins('R', dots(16f, 23f, 44f, 41f, 3f, .1f, 1.4f), BOWL), lin('k', 2.7f, BOWL),
            fil('w', heart(24f, 31.4f, .5f)), lin('w', 2.2f, "M9.4 28.4C10 30.6 11 32.4 12.4 33.8")),
        VArt(fil('q', "M7.6 26H46C45 35 39.4 43.2 30 43.2H22C13.4 43.2 8.6 35 7.6 26Z"), lin('k', 1.9f, "M43.4 26.6C42 34.4 36.2 40.4 28 40.4H20C11.6 40.4 5.8 34 4.4 25.6C4.2 24 5 23 6.6 23H38.4"), lin('k', 1.9f, "M9.4 22.6C9 18.4 11.4 15.8 14.6 15.8C16 11.4 20.4 9.6 24 10.6C28 9 33 11.4 33.8 15.6C36.8 15.6 38.8 17.4 39.2 20.2"), lin('k', 1.7f, "M19 17.4L20.6 16.4M27.4 17.2L29 18")),
    )
    /** 饮水：带吸管的杯子 */
    val Cup = StyleIcon(
        VArt(lin('p', 3f, "M25.4 15L28 5.6L34.6 4.4"), fil('w', CUP), ins('y', "M0 22H48V48H0Z", CUP), ins('Y', "M29.4 22H48V48H26.8Z", CUP), rim('C', CUP, -2f, 0f, .5f), fil('t', rr(9.6f, 12.4f, 28.8f, 6f, 3f)), fil('w', el(20f, 32f, 1.9f), .9f), fil('w', el(25.4f, 37f, 1.4f), .9f), fil('w', el(22.6f, 26.6f, 1.2f), .9f)),
        VArt(lin('k', 5f, "M25.4 15L28 5.8L34 4.8"), lin('w', 1.4f, "M25.4 15L28 5.8L34 4.8"), fil('w', CUP), ins('y', "M0 22H48V48H0Z", CUP), ins('Y', dots(18f, 22f, 36f, 43f, 3f, .1f, 1.3f), CUP), lin('k', 2.7f, CUP), lin('k', 2f, "M13.4 22H34.6"), fil('u', rr(9.6f, 12f, 28.8f, 6.4f, 3f)), lin('k', 2.5f, rr(9.6f, 12f, 28.8f, 6.4f, 3f))),
        VArt(fil('i', "M16.4 24H38.6L37 41.6C36.8 44.2 35.2 45.8 32.6 45.8H22.4C19.8 45.8 18.2 44.2 18 41.6Z"), lin('k', 1.9f, "M25 13.4L27.6 5.6L34 4.6"), lin('k', 1.9f, "M9.6 15.4H38.4M12.4 15.4L14.6 39C14.9 41.6 16.8 43.2 19.2 43.2H28.8C31.2 43.2 33.1 41.6 33.4 39L34.8 24.4"), lin('k', 1.7f, "M13.2 24.6C17 22.6 20 26.6 24 24.8")),
    )
    /** 换装：T 恤 */
    val Shirt = StyleIcon(
        VArt(fil('t', SHIRT), rim('T', SHIRT), ins('w', "M14 4H34C33 12 29.4 15.8 24 15.8C18.6 15.8 15 12 14 4Z", SHIRT, .92f), fil('w', heart(24f, 27f, .62f), .95f)),
        VArt(fil('t', SHIRT), ins('T', dots(16f, 14f, 42f, 42f, 3f, .1f, 1.4f), SHIRT), lin('k', 2.7f, SHIRT), fil('y', star(24f, 26.6f, 7.4f)), lin('k', 2.1f, star(24f, 26.6f, 7.4f))),
        VArt(fil('h', "M19.8 11C22 14 24 14.8 26.6 14.8C29.4 14.8 31.4 14 33.4 11L43.4 16.2C45 17 45.6 18.6 44.8 20.4L42.4 26C41.6 27.6 40 28.2 38.4 27.4L37.4 27V40.2C37.4 42.6 35.8 44.2 33.4 44.2H20.2C17.8 44.2 16.2 42.6 16.2 40.2V27L15.2 27.4C13.6 28.2 11.8 27.6 11 26L8.6 20.4C7.8 18.6 8.4 17 10 16.2Z"), lin('k', 1.9f, "M34.6 31V37.6C34.6 40 33 41.6 30.6 41.6H17.4C15 41.6 13.4 40 13.4 37.6V24.4L12.4 24.8C10.8 25.6 9 25 8.2 23.4L5.6 17.6C4.8 15.8 5.4 14 7.2 13L17.4 8C19 11 21 12.2 24 12.2C27 12.2 29 11 30.6 8L40.8 13C42.6 14 43.2 15.8 42.4 17.6L39.8 23.4C39 25 37.2 25.6 35.6 24.8L34.6 24.4V26.8")),
    )
    /** 睡觉 */
    val Sleep = StyleIcon(
        VArt(fil('v', MOON), rim('V', MOON), lin('B', 1.9f, "M12.4 26.4C13.2 28 15.2 28 16 26.4"), fil('p', el(18.6f, 31f, 2.2f, 1.5f), .85f), fil('y', star(35f, 13.8f, 5.6f, .58f)), lin('y', 3f, star(35f, 13.8f, 5.6f, .58f)), fil('y', star(42f, 24f, 1.9f, .6f)), lin('y', 1.8f, star(42f, 24f, 1.9f, .6f))),
        VArt(fil('y', MOON), ins('Y', dots(8f, 16f, 42f, 43f, 3f, .1f, 1.3f), MOON), lin('k', 2.7f, MOON), lin('k', 2.2f, "M12 26.6C12.8 28.4 15.2 28.4 16 26.6"), fil('u', star(35f, 13.8f, 7f)), lin('k', 2.3f, star(35f, 13.8f, 7f))),
        VArt(fil('j', "M30.4 10C19.2 9 9 17 9 28C9 38 17 45.4 26.8 45.4C34.8 45.4 41.6 40.6 44.2 33.8C32 36 23.6 27.4 24 19C24.2 16 26.4 12.4 30.4 10Z"), lin('k', 1.9f, "M41.4 30.8C38.8 37.6 32 42.4 24 42.4C14.2 42.4 6.2 35 6.2 25C6.2 13.8 16.4 5.6 27.4 7C22 9.6 20.8 13.4 21.2 17.4C21.8 23.6 26.6 28.6 33.4 29.4"), lin('k', 1.7f, "M35 8.6V16.6M31 12.6H39M41.4 19.6V23.6M39.4 21.6H43.4")),
    )
    /** 今日小任务的铃铛 */
    val Bell = StyleIcon(
        VArt(fil('Y', el(24f, 38.6f, 4.6f)), fil('y', el(24f, 6.6f, 3f)), fil('y', BELL), rim('Y', BELL), lin('w', 2.8f, "M17 21C17 16.4 18.6 13.6 21 12.4", .9f)),
        VArt(fil('Y', el(24f, 38.4f, 4.4f)), lin('k', 2.8f, el(24f, 38.4f, 4.4f)), fil('y', BELL), lin('k', 3f, BELL), lin('k', 3.4f, "M24 7V4.4"), lin('w', 3f, "M17.4 21.4C17.4 17.4 18.8 14.6 20.8 13.4")),
        VArt(fil('j', "M26.8 11C19.4 11 15.4 16.4 15.4 23C15.4 30 12.2 32.8 10.4 35.6C9.2 37.6 10.2 39.4 12.6 39.4H41C43.4 39.4 44.4 37.6 43.2 35.6C41.4 32.8 38.2 30 38.2 23C38.2 16.4 34.2 11 26.8 11Z"), lin('k', 2.2f, "M35.4 17.4C34.2 11.4 30.2 7.4 24 7.4C16.6 7.4 12.6 13 12.6 20C12.6 27 9.4 29.8 7.6 32.6C6.4 34.6 7.4 36.6 9.8 36.6H38.2C40.6 36.6 41.6 34.6 40.4 32.6C38.6 29.8 35.8 27.4 35.4 22"), lin('k', 2.2f, "M20.4 41C22 43 26 43 27.6 41M24 7V4.4")),
    )
    /** 今日心情：爱心 */
    val Mood = StyleIcon(
        VArt(fil('p', HEART), rim('P', HEART), lin('w', 3f, "M12.6 18.4C13 15.6 14.6 14 17 13.4", .9f)),
        VArt(fil('r', HEART), ins('R', dots(8f, 16f, 42f, 42f, 3f, .1f, 1.3f), HEART), lin('k', 3f, HEART), lin('w', 3f, "M12.4 20C12.4 17 14 15 16.4 14.4")),
        VArt(fil('q', heart(26.8f, 27.4f, 1.72f)), lin('k', 2.1f, "M39.6 24.2C36.6 31.4 30.8 36.6 24 41.4C13.8 34 6.8 27 6.8 18.8C6.8 13 11 9 16 9C19.4 9 22.4 11 24 14.4C25.6 11 28.6 9 32 9C37 9 41.2 13 41.2 18.8")),
    )
    /** 陪你专注：星星 */
    val Focus = StyleIcon(
        VArt(fil('y', STAR), lin('y', 5f, STAR), rim('Y', STAR), lin('w', 2.8f, "M17.6 20.4C18.6 18.8 20 16.4 21 14.4", .9f)),
        VArt(lin('k', 7.6f, STAR), fil('y', STAR), lin('y', 2.6f, STAR), ins('Y', dots(10f, 18f, 40f, 40f, 3f, .1f, 1.3f), STAR), lin('w', 2.8f, "M17.6 21C18.6 19.4 20 17 21 15")),
        VArt(fil('j', star(26.8f, 28.4f, 19f, .5f)), lin('k', 2.1f, star(24f, 25.6f, 19f, .5f))),
    )
    /** 图鉴：放大镜 */
    val Dex = StyleIcon(
        VArt(lin('O', 7.4f, "M31 31L40 40"), lin('o', 4.4f, "M31 30.400L39.400 38.800"), fil('U', el(20.6f, 20.6f, 15f)), fil('w', el(20.6f, 20.6f, 10.8f)), fil('u', el(20.6f, 20.6f, 10.8f), .45f), lin('w', 2.8f, "M13.8 20C14 16.800 16.400 14.400 19.400 14", .95f)),
        VArt(lin('k', 9f, "M32 32L40 40"), lin('o', 4.4f, "M32 32L40 40"), fil('u', el(20.6f, 20.6f, 14.6f)), lin('k', 3f, el(20.6f, 20.6f, 14.6f)), fil('w', el(20.6f, 20.6f, 9.8f)), lin('k', 2.4f, el(20.6f, 20.6f, 9.8f)), lin('U', 2.6f, "M15 20.600C15.200 17.600 17.200 15.600 20 15.200")),
        VArt(fil('i', el(23.4f, 23.4f, 13.6f)), lin('k', 2.1f, "M30.800 11.400C28.200 8.600 24.600 7 20.600 7C13 7 7 13 7 20.600C7 28.200 13 34.200 20.600 34.200C28.200 34.200 34.200 28.200 34.200 20.600C34.200 18.600 33.800 16.600 33 14.900"), lin('k', 2.1f, "M30.800 30.800L41 41"), lin('k', 1.8f, "M13.600 20C14 16.800 16.400 14.400 19.400 14")),
    )
    /** 农场：地里冒头的胡萝卜 */
    val Farm = StyleIcon(
        VArt(fil('t', LEAF_L), fil('t', LEAF_R), rim('T', LEAF_R, -2f, -1.8f), fil('t', LEAF_M), rim('T', LEAF_M, -2.2f, -.6f), fil('o', CARROT), rim('O', CARROT, -3f, 0f), lin('O', 2.2f, "M15.8 29H20.6M25.6 25H29"), lin('w', 2.6f, "M17 23.6C17.8 21.8 19 20.8 20.6 20.2", .85f),
            fil('b', SOIL), rim('B', SOIL, -1.4f, -3f, .55f), lin('w', 2.2f, "M9 38.4C10.2 37.4 11.6 37 13.4 36.6", .5f)),
        VArt(fil('t', LEAF_L), lin('k', 2.5f, LEAF_L), fil('t', LEAF_R), ins('T', dots(26f, 8f, 40f, 20f, 2.6f, .3f, 1.2f), LEAF_R), lin('k', 2.5f, LEAF_R), fil('t', LEAF_M), lin('k', 2.5f, LEAF_M), fil('o', CARROT), ins('O', dots(18f, 19f, 35f, 36f, 3f, .1f, 1.4f), CARROT), lin('k', 2.7f, CARROT), lin('k', 2.2f, "M16.4 28.6H20.4M26.4 24.6H29.4"),
            fil('b', SOIL), lin('k', 2.7f, SOIL), lin('w', 2.2f, "M9.6 38.8C10.8 37.8 12 37.4 13.6 37.2"), lin('k', 2f, "M22 38.8H25M31.4 38H34")),
        VArt(fil('h', "M26.6 21.4C20.4 16.6 20.4 9.8 26.6 5.2C32.8 9.8 32.8 16.6 26.6 21.4ZM26 21.8C16.8 22.8 11 18.2 10.2 9.8C18.8 9.2 25.2 13.4 26 21.8ZM27.2 21.8C36.4 22.8 42.2 18.2 43 9.8C34.4 9.2 28 13.4 27.2 21.8Z"), fil('j', "M15.4 35.4C13.8 26 17.6 19.6 26.6 19.6C36 19.6 39.8 26 38.4 36.6C30 34.8 22 34.6 15.4 35.4Z"),
            lin('k', 1.9f, "M28.2 13.4C29.2 9.2 27.6 5.6 24 2.8C17.8 7.4 17.8 14 23.6 18.6"), lin('k', 1.9f, "M18.2 9.8C15.4 7.8 11.8 7.2 7.6 7.4C8.3 14.6 12.6 19 19.4 19.5"), lin('k', 1.9f, "M29.8 9.8C32.6 7.8 36.2 7.2 40.4 7.4C39.7 14.6 35.4 19 28.6 19.5"),
            lin('k', 1.9f, "M12.2 33.4C11.2 24 15.2 18.9 24 18.9C32.8 18.9 36.8 24 35.9 32.6"), lin('k', 1.7f, "M16.6 28.4H20.8M27.6 25H30.6"),
            lin('k', 1.9f, "M39.4 35.4C41.2 36 42.6 37 43.4 38C45.2 40.8 43.4 43.4 40 43.4H8C4.6 43.4 2.8 40.8 4.6 38C8 34.6 15 33.4 23 33.4C27.6 33.4 31.6 33.7 35 34.3"), lin('k', 1.7f, "M13.6 38.8H16.6M23.4 39.2H27")),
    )
    /** 睡前陪伴：月亮和音符 */
    val Soothe = StyleIcon(
        VArt(fil('u', MOON), rim('U', MOON), fil('P', el(32.4f, 21.4f, 4f, 3.2f)), lin('P', 2.8f, "M35.200 21V9.600C38.400 9.800 41 11.600 42 14.600")),
        VArt(fil('u', MOON), ins('U', dots(8f, 16f, 42f, 43f, 3f, .1f, 1.3f), MOON), lin('k', 2.7f, MOON), fil('r', el(32.4f, 21.4f, 4.4f, 3.6f)), lin('k', 2.3f, el(32.4f, 21.4f, 4.4f, 3.6f)), lin('k', 2.8f, "M36 21V8.600C39.200 8.800 41.800 10.600 42.800 13.600")),
        VArt(fil('i', "M30.4 10C19.2 9 9 17 9 28C9 38 17 45.4 26.8 45.4C34.8 45.4 41.6 40.6 44.2 33.8C32 36 23.6 27.4 24 19C24.2 16 26.4 12.4 30.4 10Z"), lin('k', 1.9f, "M41.4 30.8C38.8 37.6 32 42.4 24 42.4C14.2 42.4 6.2 35 6.2 25C6.2 13.8 16.4 5.6 27.4 7C22 9.6 20.8 13.4 21.2 17.4C21.8 23.6 26.6 28.6 33.4 29.4"), lin('k', 1.8f, el(33f, 21.6f, 3.2f, 2.6f)), lin('k', 1.8f, "M36.200 21.400V8.800C39.400 9 41.600 10.800 42.600 13.600")),
    )
    /** 相框里的小喇叭 */
    val Sound = StyleIcon(
        VArt(fil('t', HORN), rim('T', HORN), lin('t', 3.6f, "M32.6 17.6C36 21.4 36 26.6 32.6 30.4M38.4 12.6C44.4 19.4 44.4 28.6 38.4 35.4")),
        VArt(fil('t', HORN), lin('k', 3f, HORN), lin('k', 3f, "M32.6 17.6C36 21.4 36 26.6 32.6 30.4M38.4 12.6C44.4 19.4 44.4 28.6 38.4 35.4")),
        VArt(fil('h', "M11.4 20.4H17.4L25.4 13.6C27.6 11.8 30 13 30 15.8V37.4C30 40.2 27.6 41.4 25.4 39.6L17.4 33.4H11.4C9.4 33.4 8 32 8 30V23.8C8 21.8 9.4 20.4 11.4 20.4Z"), lin('k', 2.2f, "M26.6 28V35C26.6 38 23.8 39.2 21.6 37.2L14 30.6H8.2C6.4 30.6 5 29.2 5 27.4V20.6C5 18.8 6.4 17.4 8.2 17.4H14L21.6 10.8C23.8 8.8 26.6 10 26.6 13V22"), lin('k', 2.2f, "M32.6 17.6C36 21.4 36 26.6 32.6 30.4M38.4 12.6C44.4 19.4 44.4 28.6 38.4 35.4")),
    )
    val Mute = StyleIcon(
        VArt(fil('g', HORN), rim('G', HORN), lin('G', 3.6f, "M33 19L42 29M42 19L33 29")),
        VArt(fil('w', HORN), lin('k', 3f, HORN), lin('k', 3f, "M33 19L42 29M42 19L33 29")),
        VArt(lin('k', 2.2f, "M26.6 28V35C26.6 38 23.8 39.2 21.6 37.2L14 30.6H8.2C6.4 30.6 5 29.2 5 27.4V20.6C5 18.8 6.4 17.4 8.2 17.4H14L21.6 10.8C23.8 8.8 26.6 10 26.6 13V22"), lin('k', 2.2f, "M33 19L42 29M42 19L33 29")),
    )
    /** 场景铭牌的定位点 */
    val Pin = StyleIcon(
        VArt(fil('p', PIN), rim('P', PIN), fil('w', el(24f, 19f, 6.4f))),
        VArt(fil('r', PIN), lin('k', 3.4f, PIN), fil('w', el(24f, 19f, 6f)), lin('k', 3f, el(24f, 19f, 6f))),
        VArt(fil('q', "M27.4 7C19 7 13 13 13 21C13 30 21.6 38 27.4 45.4C33 38 41.8 30 41.8 21C41.8 13 35.6 7 27.4 7Z"), lin('k', 2.6f, "M36.4 28.4C33 33.6 28.8 38.4 24 43.4C19 37.4 8.8 28.4 8.8 19C8.8 10.6 15.4 4 24 4C32.6 4 39.2 10.6 39.2 19C39.2 20.8 38.8 22.4 38.2 24"), lin('k', 2.6f, el(24f, 19f, 5.4f))),
    )
    /** 萌点金币 */
    val Coin = StyleIcon(
        VArt(fil('y', el(24f, 24f, 19f)), rim('Y', el(24f, 24f, 19f)), lin('Y', 2f, el(24f, 24f, 13.6f), .8f), fil('p', heart(24f, 24.4f, .84f)), rim('P', heart(24f, 24.4f, .84f), -1.4f, -1.6f), lin('w', 2.6f, "M9.6 19.4C10.8 15.6 13 12.8 16 11", .95f)),
        VArt(fil('y', el(24f, 24f, 18.6f)), ins('Y', dots(14f, 14f, 43f, 43f, 3f, .1f, 1.4f), el(24f, 24f, 18.6f)), lin('k', 3f, el(24f, 24f, 18.6f)), fil('r', heart(24f, 24.6f, .86f)), lin('k', 2.6f, heart(24f, 24.6f, .86f)), lin('w', 2.6f, "M10.4 19.6C11.4 16.4 13.2 13.8 15.8 12")),
        VArt(fil('j', el(26.6f, 26.6f, 17.4f)), lin('k', 2.1f, "M41.4 18.4C43.8 26 41 34.8 33.4 39.4C25 44.2 13.8 41.4 8.6 33C3.4 24.4 6 13.6 14.4 8.6C22 4.2 31.6 5.8 37.4 12.4"), lin('k', 2f, heart(24f, 24.4f, .8f))),
    )
}

// ---------------- 调色板 ----------------

internal data class VPal(val map: Map<Char, Color>, val sticker: Color?)

internal object StylePal {
    private fun l(v: Long) = Color(v)
    /** 三种风格的固定色（主题色、线色另外填） */
    private val cream = mapOf(
        'p' to l(0xFFFF9FB4), 'P' to l(0xFFEF7C98), 'q' to l(0xFFFFC4CF), 'y' to l(0xFFFFCF66), 'Y' to l(0xFFEFA93C), 'c' to l(0xFFFFF6E6), 'C' to l(0xFFF0D9B8),
        'b' to l(0xFFB57F5E), 'B' to l(0xFF6E4636), 'w' to l(0xFFFFFFFF), 'u' to l(0xFF8FCBF5), 'U' to l(0xFF62A9E0), 'v' to l(0xFFC3B1F2), 'V' to l(0xFF9D87DA),
        'o' to l(0xFFFFC487), 'O' to l(0xFFF0A05A), 'g' to l(0xFFD9CDC2), 'G' to l(0xFFB5A598),
    )
    private val comic = mapOf(
        'p' to l(0xFFFF9EB3), 'P' to l(0xFFF0708C), 'q' to l(0xFFFFC0CB), 'y' to l(0xFFFFD850), 'Y' to l(0xFFF2AC1E), 'c' to l(0xFFFFF3D9), 'C' to l(0xFFEBD3AC),
        'r' to l(0xFFFF6F61), 'R' to l(0xFFD94A3E), 'w' to l(0xFFFFFFFF), 'u' to l(0xFF78C6F6), 'U' to l(0xFF3F9ADB), 'o' to l(0xFFFFB45C), 'O' to l(0xFFEE8A2C), 'k' to l(0xFF3B2A2A), 'b' to l(0xFFC98A5C),
    )
    fun of(k: MdKind, ui: UiTheme, dark: Boolean, off: Boolean = false, plain: Boolean = false): VPal {
        val t = ui.primary; val deep = ui.primaryDeep
        return when (k) {
            MdKind.COMIC -> {
                var m = comic + mapOf('t' to lerp(t, Color.White, .22f), 'T' to deep)
                if (off) m = m.mapValues { (c, v) -> if (c == 'k') l(if (dark) 0xFF7C8783 else 0xFFB3A69E) else if (c == 'w' && !dark) v else l(if (dark) 0xFF36443F else 0xFFF3ECE4) }
                VPal(m, if (off) null else Color.White)
            }
            MdKind.LINE -> {
                val ink = if (dark) l(0xFFEDE6EA) else l(0xFF4B4048)
                val f = if (dark) .55f else 0f
                fun tone(v: Long) = lerp(Color(v), l(0xFF243230), f)
                val m = mapOf('k' to if (off) lerp(ink, if (dark) l(0xFF243230) else Color.White, .62f) else ink, 'w' to if (dark) l(0xFF243230) else Color.White,
                    'h' to (if (dark) lerp(ui.darkPrimary, l(0xFF243230), .55f) else lerp(t, Color.White, .58f)), 'q' to tone(0xFFFFC2CE), 'i' to tone(0xFFB9DDF8), 'j' to tone(0xFFFFE08A))
                VPal(if (off || plain) m.mapValues { (c, v) -> if (c in "hqij") Color.Transparent else v } else m, null)
            }
            else -> {
                var m = cream + mapOf('t' to lerp(t, Color.White, .18f), 'T' to lerp(t, deep, .55f), 's' to ui.primarySoft)
                if (off) m = m.mapValues { (c, v) -> if (c == 'w') v.copy(alpha = .5f) else lerp(if (dark) l(0xFF44524E) else l(0xFFEDE2D6), v, .06f) }
                VPal(m, null)
            }
        }
    }
}

/** 把图标画进当前画布（铺满较短的一边）。sticker：先画一圈白色裁边 */
internal fun DrawScope.drawVArt(art: VArt, pal: VPal, sticker: Boolean) =
    withTransform({ translate((size.width - size.minDimension) / 2, (size.height - size.minDimension) / 2) }) { drawVArt(art, pal, size.minDimension, sticker) }

/** 从左上角开始画，边长 side 像素 */
internal fun DrawScope.drawVArt(art: VArt, pal: VPal, side: Float, sticker: Boolean = false) {
    val s = side / 48f
    withTransform({ scale(s, s, Offset.Zero) }) {
        val edge = pal.sticker
        if (sticker && edge != null) {
            art.layers.forEach { l ->
                drawPath(l.path, Color(0xFF3B2A2A).copy(alpha = .16f), style = Stroke(l.stroke + 7.4f, cap = StrokeCap.Round, join = StrokeJoin.Round), alpha = 1f)
            }
            art.layers.forEach { l -> drawPath(l.path, edge, style = Stroke(l.stroke + 6f, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
        }
        art.layers.forEach { l ->
            val c = pal.map[l.color] ?: Color.Magenta
            if (c.alpha == 0f) return@forEach
            if (l.stroke > 0f) drawPath(l.path, c, alpha = l.alpha, style = Stroke(l.stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
            else drawPath(l.path, c, alpha = l.alpha)
        }
    }
}

/** 当前风格的图标。off = 没点亮（灰）；plain = 线条风只留线、不填色；sticker = 漫画风带白裁边；dark = 按深色底配色（场景小牌一直是浅底，传 false） */
@Composable
internal fun StyleIconView(icon: StyleIcon, desc: String?, size: Dp, modifier: Modifier = Modifier, off: Boolean = false, plain: Boolean = false, sticker: Boolean = true,
                           dark: Boolean = isSystemInDarkTheme()) {
    val k = Md.kind
    val ui = LocalUiTheme.current
    val pal = remember(k, ui.key, dark, off, plain) { StylePal.of(k, ui, dark, off, plain) }
    val art = icon.of(k)
    val box = modifier.size(size).then(if (desc != null) Modifier.semantics { contentDescription = desc } else Modifier)
    // 漫画贴纸的白裁边是一层层粗圆头描边，显卡每帧都要重算，一页十来个图标能把帧拖慢好几倍：先按实际像素画成小图，之后只贴图
    if (sticker && pal.sticker != null) Spacer(box.drawWithCache {
        val side = this.size.minDimension
        val pad = kotlin.math.ceil(side * 5f / 48f).toInt() + 1   // 白边和阴影会伸出图标的框
        val n = kotlin.math.ceil(side).toInt() + pad * 2
        val img = androidx.compose.ui.graphics.ImageBitmap(n, n)
        androidx.compose.ui.graphics.drawscope.CanvasDrawScope().draw(this, layoutDirection, androidx.compose.ui.graphics.Canvas(img), Size(n.toFloat(), n.toFloat())) {
            translate(pad.toFloat(), pad.toFloat()) { drawVArt(art, pal, side, true) }
        }
        val at = Offset((this.size.width - side) / 2 - pad, (this.size.height - side) / 2 - pad)
        onDrawBehind { drawImage(img, at) }
    }) else Canvas(box) { drawVArt(art, pal, sticker) }
}
